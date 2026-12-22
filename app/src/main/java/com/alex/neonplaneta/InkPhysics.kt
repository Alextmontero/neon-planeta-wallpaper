package com.alex.neonplaneta

import java.util.Random
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Geometry of the painting, in design space (1440 x 3088, y down). The shaders use the same numbers. */
object InkGeo {
    const val DW = 1440f
    const val DH = 3088f
    const val HORIZON = 1786f
    const val FOCAL = 1700f
    const val LAND_Y = 2109f                     // where the water lands
    const val PIVOT_X = 1055f
    const val PIVOT_Y = 1594f
    const val CANE_SCALE = 1f / 1.5f             // the straightened cane texture is 1.5x
    const val REST_DEG = 30.07f                  // how far the cane leans at rest
    const val STOP_DEG = 34f                     // how far it can dip
    const val WX = 110f
    const val WY = 2130f
    const val WW = 700
    const val WH = 780

    fun persp(y: Float) = max(y - HORIZON, 60f) / (LAND_Y - HORIZON)
    fun worldX(x: Float, y: Float) = (x - 720f) / persp(y)
    fun worldZ(y: Float) = FOCAL * (1f - 1f / persp(y))
}

/** Something touching the pond: design x, y, radius and push. */
class InkHit(val x: Float, val y: Float, val r: Float, val push: Float)

/**
 * One pour of the shishi-odoshi, as a small physics model: the water's weight slides towards the mouth and tips
 * the cane faster and faster against its heavy back end; it rests on its stop while it empties; then it falls
 * back and knocks. Every bit of water keeps the speed it left the lip with and falls with gravity.
 */
class InkPour {
    class Drop(var x: Float, var y: Float, var vx: Float, var vy: Float, val floor: Float, val r: Float, val drip: Boolean)

    companion object {
        const val G = 8500f
        const val AIR = 0.62f                    // oldest water still falling (s)
        private const val LAND = InkGeo.LAND_Y
    }

    var t = 0f; private set
    var tilt = 0f; private set
    private var om = 16f
    var volume = 1f; private set
    var flow = 0f; private set
    private var resting = false
    private val hist = ArrayDeque<FloatArray>()  // t, x, y, vx, vy, flow
    private var land = 0f
    var landX = 300f; private set
    var impact = -1f; private set
    private var ended = -1f
    var front = 0f; private set                  // how far the first wave has travelled (world units)
    var foam = 0f; private set
    val drops = ArrayList<Drop>()
    val hits = ArrayList<InkHit>()
    private var drips = 0
    private var nextDrip = 0f
    private var knock = -1f
    private var knockA = 0f
    private var acc = 0f
    private val rnd = Random()
    private fun r() = rnd.nextFloat()

    /** Turn of the cane on screen, in radians. */
    val theta: Float get() {
        val j = if (knock >= 0f) knockA * exp(-(t - knock) / 0.06f) * sin(150f * (t - knock)) else 0f
        return (InkGeo.REST_DEG - tilt - j) * (PI.toFloat() / 180f)
    }

    /** Water showing inside the mouth, 0..1. */
    val fill: Float get() = if (volume > 0.01f) ((tilt - 4f) / 16f).coerceIn(0f, 1f) * volume.pow(0.4f) * 0.62f else 0f

    val wet: Boolean get() = flow > 0.004f || land > 0.004f || t < 0.2f
    val done: Boolean get() = resting && drops.isEmpty() && ended >= 0f && drips >= 6 && t - impact > 3.4f

    private val lip = FloatArray(2)
    private fun lip() {
        val th = theta
        val s = sin(th); val c = cos(th)
        val n = sqrt(72f * 72f * s * s + 84f * 84f * c * c)
        val dx = (103f + 72f * 72f * s / n - 1130f) * InkGeo.CANE_SCALE
        val dy = (193f + 84f * 84f * c / n - 120f) * InkGeo.CANE_SCALE
        lip[0] = InkGeo.PIVOT_X + dx * c - dy * s
        lip[1] = InkGeo.PIVOT_Y + dx * s + dy * c
    }

    private fun physics(h: Float) {
        val q = ((tilt - 10f) / 13f).coerceIn(0f, 1f) * max(volume, 0f).pow(0.55f)
        flow += (q - flow) * min(1f, h * 24f)
        volume = max(0f, volume - q * h * 0.95f)
        if (resting) return
        val water = 520f * volume * (0.62f + 0.75f * (tilt / InkGeo.STOP_DEG).coerceIn(0f, 1f))
        om += (water - 250f - 2.2f * om) * h
        tilt += om * h
        if (tilt > InkGeo.STOP_DEG) {
            tilt = InkGeo.STOP_DEG
            if (om > 0f) om *= -0.16f
        }
        if (tilt < 0f) {
            tilt = 0f
            val v = -om
            if (v > 25f) { knock = t; knockA = min(0.32f, v * 0.0024f) }
            om = v * 0.24f
            if (v < 14f) { om = 0f; if (volume < 0.3f) resting = true }
        }
    }

    /** What left the lip at time b: x, y, vx, vy, flow. */
    fun sample(b: Float, out: FloatArray): Boolean {
        if (hist.isEmpty() || b < hist.first()[0] || b > t) return false
        var lo = 0; var hi = hist.size - 1
        while (hi - lo > 1) { val m = (lo + hi) / 2; if (hist[m][0] <= b) lo = m else hi = m }
        val p = hist[lo]; val q = hist[hi]
        val k = if (q[0] > p[0]) ((b - p[0]) / (q[0] - p[0])).coerceIn(0f, 1f) else 0f
        for (i in 0 until 5) out[i] = p[i + 1] + (q[i + 1] - p[i + 1]) * k
        return true
    }

    private fun fall(y: Float, vy: Float) = (-vy + sqrt(vy * vy + 2f * G * max(0f, LAND - y))) / G
    private val s5 = FloatArray(5)

    fun step(dt: Float) {
        hits.clear()
        if (dt <= 0f) return
        val n = max(1, ceil(dt * 240f).toInt())
        repeat(n) { physics(dt / n) }
        t += dt
        lip()
        val f = flow; val th = theta
        val sp = (90f + 230f * f) * (1f + 0.05f * sin(t * 13f) + 0.03f * sin(t * 31f + 1f))
        hist.addLast(floatArrayOf(t, lip[0], lip[1], -sp * cos(th), -sp * sin(th) + 20f, f))
        while (hist.size > 2 && t - hist.first()[0] > 1.1f) hist.removeFirst()

        var a = fall(lip[1], 0f)
        var ok = sample(t - a, s5)
        if (ok) { a = fall(s5[1], s5[3]); ok = sample(t - a, s5) }
        land = if (ok) s5[4] else 0f
        if (ok && land > 0.03f) landX = s5[0] + s5[2] * a

        if (impact < 0f && land > 0.10f) {
            impact = t
            hit(landX, LAND, 27f, -4200f)
            burst(landX, LAND, 44, 1.15f)
        }
        if (impact >= 0f) {
            val since = t - impact
            front = 1000f * since
            if (land > 0.05f) {
                val beat = 0.55f + 0.45f * sin(since * 36f + 0.8f * sin(since * 7f))
                hit(landX + (r() - 0.5f) * 14f, LAND + (r() - 0.5f) * 4f, 15f, -95000f * dt * land * beat * (0.8f + 0.4f * r()))
                acc += dt * 210f * land
                while (acc > 1f) { acc -= 1f; burst(landX, LAND, 1, 0.45f + 0.55f * land) }
            } else if (ended < 0f && since > 0.3f) {
                ended = t
                nextDrip = t + 0.10f
            }
            val target = if (land > 0.05f) min(1f, 0.35f + land) else 0f
            foam += (target - foam) * min(1f, dt * if (land > 0.05f) 9f else 2.6f)
        }
        // the last few drips, further and further apart
        if (ended >= 0f && drips < 6 && t > nextDrip) {
            drops.add(Drop(lip[0] + (r() - 0.5f) * 8f, lip[1] + 4f, -20f * r(), 20f, LAND + 6f, 5.2f - drips * 0.35f, true))
            drips++
            nextDrip = t + 0.12f + 0.10f * drips + 0.12f * r()
        }
        var i = drops.size - 1
        while (i >= 0) {
            val d = drops[i]
            d.vy += G * dt
            d.vx *= 1f - 0.8f * dt
            d.x += d.vx * dt
            d.y += d.vy * dt
            if (d.vy > 0f && d.y > d.floor) {
                drops.removeAt(i)
                if (d.drip) { hit(d.x, d.floor, 10f, -800f); burst(d.x, d.floor, 4, 0.35f) }
                else if (d.r > 4.2f) hit(d.x, d.floor, 7f, -150f)
            }
            i--
        }
    }

    private fun hit(x: Float, y: Float, r: Float, push: Float) { if (hits.size < 12) hits.add(InkHit(x, y, r, push)) }

    private fun burst(x: Float, y: Float, n: Int, p: Float) {
        for (k in 0 until n) {
            if (drops.size >= 220) return
            val side = r() * 2f - 1f
            drops.add(Drop(x + side * 18f, y - 3f, side * (70f + 380f * r()) * p, -(260f + 1010f * r().pow(1.6f)) * p,
                y + (r() - 0.35f) * 34f, 1.8f + 5.6f * r().pow(2.4f), false))
        }
    }
}

/** What goes on by itself: cranes crossing now and then, leaves adrift, something touching the water. */
class InkLife {
    class Bird(var x: Float, var y: Float, val dir: Float, val v: Float, val s: Float, var frame: Float, val rate: Float, val p: Float, val climb: Float) { var glide = 0f }
    class Leaf(val hx: Float, val hz: Float, var a: Float, val s: Float, val cell: Int, val rx: Float, val rz: Float) { var x = hx; var z = hz; var vx = 0f; var vz = 0f }

    var t = 0f; private set
    val birds = ArrayList<Bird>()
    val leaves = listOf(
        Leaf(34f, 985f, 0.25f, 46f, 0, 9f, 34f),
        Leaf(-100f, -15f, -0.12f, 58f, 1, 330f, 26f),
        Leaf(-95f, 1238f, 0.5f, 46f, 0, 70f, 16f),
    )
    val hits = ArrayList<InkHit>()
    private var nextFlock = 5f
    private var nextTouch = 3f
    private val rnd = Random()
    private fun r() = rnd.nextFloat()

    private fun flock() {
        val dir = if (rnd.nextBoolean()) 1f else -1f
        val n = 2 + rnd.nextInt(4)
        val y0 = 400f + r() * 430f
        val size = 0.85f + r() * 0.4f
        val sp = (95f + r() * 45f) * size
        for (i in 0 until n) {                   // a loose V behind the leader
            val k = (i + 1) / 2
            val side = if (i % 2 == 1) 1f else -1f
            birds.add(Bird((if (dir > 0) -110f else 1550f) - dir * k * (105f + r() * 26f) * size, y0 + side * k * (34f + r() * 14f) * size, dir,
                sp * (0.985f + r() * 0.03f), size * (0.94f + r() * 0.12f), r() * 16f, (1.55f + r() * 0.25f) / sqrt(size), r() * 6.28f, (r() - 0.5f) * 10f))
        }
    }

    fun step(dt: Float, alive: Boolean) {
        t += dt
        hits.clear()
        if (alive && t > nextFlock && birds.isEmpty()) { flock(); nextFlock = t + 26f + r() * 34f }
        val it = birds.iterator()
        while (it.hasNext()) {
            val b = it.next()
            val want = if (sin(t * 0.55f + b.p) > 0.72f) 1f else 0f       // a few beats, then a glide
            b.glide += (want - b.glide) * min(1f, dt * 2.2f)
            b.frame = (b.frame + dt * b.rate * 16f * (1f - 0.93f * b.glide)) % 16f
            b.x += b.dir * b.v * dt
            b.y += (b.climb * 0.4f + sin(t * 0.6f + b.p) * 7f + b.glide * 5f) * dt
            if (b.x < -420f || b.x > 1860f) it.remove()
        }
        if (alive && t > nextTouch) {
            hits.add(InkHit(90f + r() * 760f, 2090f + r() * 760f, 9f, -(110f + 120f * r())))
            nextTouch = t + 3.5f + r() * 6f
        }
        for (l in leaves) {
            val gx = l.hx + l.rx * sin(t * 0.031f + l.hz)
            val gz = l.hz + l.rz * sin(t * 0.043f + l.hx)
            l.vx += ((gx - l.x) * 0.05f - l.vx * 0.55f) * dt
            l.vz += ((gz - l.z) * 0.05f - l.vz * 0.55f) * dt
            l.x += l.vx * dt
            l.z += l.vz * dt
            l.a += (0.02f * sin(t * 0.21f + l.hz) + l.vx * 0.004f) * dt
        }
    }

    /** The splash pushes the leaves away. */
    fun push(x: Float, z: Float) {
        for (l in leaves) {
            val dx = l.x - x; val dz = l.z - z
            val d = hypot(dx, dz) + 40f
            l.vx += dx / d * 2600f / (d + 160f)
            l.vz += dz / d * 2600f / (d + 160f)
        }
    }

    fun birdFrame(b: Bird) = floor(b.frame).toInt().coerceIn(0, 15)
}
