package com.alex.neonplaneta

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * The ball of yarn. Hit by the cat it rolls over the rug from side to side, and the thread it leaves is woven at once
 * into the next rug; then it goes round by the floor and comes to rest where it was. No two of its ways are the same.
 * Metres, like the room. No Android in here.
 */
class Yarn(private val rnd: Random) {
    companion object {
        const val R = 0.042f
        const val HX = 0.508f; const val HY = 5.49f
        /** Rows of the table that says where the ball crosses the rug. */
        const val ROWS = 33
        const val POINTS = 90
        private const val SLACK = 0.44f            // what trails behind it at rest
        private const val LAG = 0.115f
        private const val LONG = Room.RUG_FAR - Room.RUG_NEAR
    }

    var at = V3(HX, HY, R); private set
    var rot = Quat.of(0.4f, 0.9f, 0.3f); private set
    /** How far the new rug has got, in lengths of the rug, or below zero when nothing is being woven. */
    var weave = -1f; private set
    val lag get() = LAG
    /** Across the rug (0..1), for each row from the wall to us. */
    val path = FloatArray(ROWS)
    val rolling get() = s < whole
    private var woven = false
    fun takeWoven(): Boolean { val d = woven; woven = false; return d }

    // the way, as points with the length up to each; over the rug also the row
    private var px = FloatArray(0); private var py = FloatArray(0); private var pl = FloatArray(0); private var pv = FloatArray(0)
    private var s = 0f; private var whole = 0f         // where the ball is along the way, and its end
    private var rug = 0f                               // length at which it leaves the rug
    private var past = 0f                              // of all the ways before, so that the thread keeps its waves
    private var pace = 0f; private var clock = 0f; private var left = 0f; private var back = 0f
    private var loose = SLACK

    /** The thread, ready to draw: x, y, z, side, length; two of these for each point. */
    val strip = FloatArray(POINTS * 2 * 5)

    init { lay(true); s = whole; put(); at = V3(HX, HY, R); thread() }

    private fun lay(first: Boolean) {
        val tx = ArrayList<Float>(); val ty = ArrayList<Float>(); val tv = ArrayList<Float>()
        if (!first) for (i in px.indices) if (pl[i] > whole - SLACK - 0.05f) { tx.add(px[i]); ty.add(py[i]); tv.add(-1f) }
        val lead = tx.size
        val v0 = (Room.RUG_FAR - HY) / LONG; val x0 = HX / Room.RUG_X * 0.5f + 0.5f
        val amp = 0.36f + rnd.nextFloat() * 0.05f; val f0 = 0.55f + rnd.nextFloat() * 0.25f; val turns = 4f
        val a1 = (rnd.nextFloat() - 0.5f) * 0.5f; val a2 = (rnd.nextFloat() - 0.5f) * 0.05f
        fun across(v: Float): Float {
            val u = ((v - v0) / (1.02f - v0)).coerceIn(0f, 1f)
            val f = f0 + (turns * PI.toFloat() - f0) * (u + 0.05f * a1 * sin(u * 2 * PI.toFloat()))
            val k = (1f - u / 0.22f).coerceAtLeast(0f).let { it * it * (3 - 2 * it) }
            return 0.5f + (amp + a2 * sin(u * 9f)) * cos(f) + (x0 - 0.5f - amp * cos(f0)) * k
        }
        for (i in 0 until ROWS) path[i] = across(i / (ROWS - 1f))
        val n = 150
        for (i in 0..n) { val v = v0 + (1.02f - v0) * i / n; tx.add((across(v) * 2 - 1) * Room.RUG_X); ty.add(Room.RUG_FAR - v * LONG); tv.add(v) }
        // off the rug and round by the right, up to its corner
        val e = tx.size - 1; val ex = tx[e]; val ey = ty[e]; val dx = ex - tx[e - 3]; val dy = ey - ty[e - 3]; val d = hypot(dx, dy)
        val bx = 0.60f + rnd.nextFloat() * 0.04f; val by = 4.35f
        for (i in 1..120) {
            val t = i / 120f; val q = 1 - t
            val c0 = q * q * q; val c1 = 3 * q * q * t; val c2 = 3 * q * t * t; val c3 = t * t * t
            tx.add(c0 * ex + c1 * (ex + dx / d * 0.42f) + c2 * bx + c3 * HX); ty.add(c0 * ey + c1 * (ey + dy / d * 0.42f - 0.10f) + c2 * by + c3 * HY); tv.add(-1f)
        }
        past += whole - (if (first) 0f else { var q = 0f; for (i in 1 until lead) q += hypot(tx[i] - tx[i - 1], ty[i] - ty[i - 1]); q })
        px = tx.toFloatArray(); py = ty.toFloatArray(); pv = tv.toFloatArray(); pl = FloatArray(px.size)
        for (i in 1 until px.size) pl[i] = pl[i - 1] + hypot(px[i] - px[i - 1], py[i] - py[i - 1])
        s = if (lead > 0) pl[lead - 1] else 0f; rug = pl[e]; whole = pl[px.size - 1]
    }

    private fun find(q: Float): Int { var a = 0; var b = pl.size - 1; while (b - a > 1) { val m = (a + b) / 2; if (pl[m] <= q) a = m else b = m }; return a }
    private fun share(i: Int, q: Float) = ((q - pl[i]) / (pl[i + 1] - pl[i]).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
    private fun put(z: Float = 0f) { val i = find(s); val k = share(i, s); at = V3(px[i] + (px[i + 1] - px[i]) * k, py[i] + (py[i + 1] - py[i]) * k, R + z) }

    /** The paw has reached it. [sec] is what it takes to cross the rug. */
    fun hit(sec: Float) {
        lay(false); left = s; weave = 0f; clock = 0f; woven = false
        pace = (rug - s) / sec; back = -1f
    }

    /** Everything done, ball at home. */
    fun settle() { s = whole; weave = -1f; woven = false; loose = SLACK; put(); thread() }

    fun step(dt: Float) {
        if (!rolling && weave < 0f) return
        clock += dt
        val was = at
        if (s < rug) {
            // the blow is still in it at first
            val u = (s - left) / (rug - left)
            s = min(rug, s + pace * (1.22f - 0.44f * u) * dt)
            if (s >= rug) back = clock
        } else if (rolling) {
            // slower and slower
            val L = whole - rug; val v0 = pace * 0.78f; val T = 2.1f * L / v0; val u = min(1f, (clock - back) / T)
            s = rug + L * (1 - (1 - u).pow(2.1f)); if (u >= 1f) s = whole
        }
        val hop = 0.034f * sin((clock / 0.20f).coerceIn(0f, 1f) * PI.toFloat()) * (if (weave >= 0f) 1f else 0f)
        put(hop + (if (kotlin.math.abs(at.x) < Room.RUG_X && s < rug) 0.0085f else 0f))
        val dx = at.x - was.x; val dy = at.y - was.y; val d = hypot(dx, dy)
        if (d > 1e-6f) { val a = d / R; val h = sin(a / 2) / d; val q = Quat(cos(a / 2), -dy * h, dx * h, 0f) * rot; val n = 1f / kotlin.math.sqrt(q.w * q.w + q.x * q.x + q.y * q.y + q.z * q.z); rot = Quat(q.w * n, q.x * n, q.y * n, q.z * n) }
        if (weave >= 0f) {
            val i = find(s)
            if (s < rug) weave = pv[i].coerceAtLeast(0f).let { v -> v + (pv[i + 1] - pv[i]).coerceIn(0f, 0.1f) * share(i, s) }.coerceAtLeast(weave)
            else weave += dt * 0.85f / ((rug - left) / pace)
            if (weave > 1.04f + LAG) { weave = -1f; woven = true }
        }
        loose += ((if (s < rug) 0.62f else SLACK) - loose) * min(1f, dt * 3f)
        thread()
    }

    private fun thread() {
        var k = 0
        for (i in 0 until POINTS) {
            val q = (s - loose * i / (POINTS - 1f)).coerceAtLeast(0f)
            val j = find(q); val h = share(j, q); val dx = px[j + 1] - px[j]; val dy = py[j + 1] - py[j]; val d = hypot(dx, dy).coerceAtLeast(1e-6f)
            val nx = -dy / d; val ny = dx / d
            // it does not lie straight: slack waves that stay where they fell
            val a = s - q; val soft = (a / 0.12f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }; val r = q + past
            val w = soft * (0.013f * sin(r * 21f) + 0.008f * sin(r * 34f + 1.3f))
            val x = px[j] + dx * h + nx * w; val y = py[j] + dy * h + ny * w
            val tip = max(0f, 1f - i / (POINTS - 1f)); val half = 0.0042f * min(1f, 0.35f + tip * 9f)
            // the end hangs from the ball
            val z = 0.004f + (R * 0.7f + at.z - R) * (1f - (a / 0.03f).coerceIn(0f, 1f)) + (if (kotlin.math.abs(x) < Room.RUG_X && y > Room.RUG_NEAR && y < Room.RUG_FAR) 0.0085f else 0f)
            for (side in intArrayOf(-1, 1)) { strip[k++] = x + nx * half * 2.2f * side; strip[k++] = y + ny * half * 2.2f * side; strip[k++] = z; strip[k++] = side.toFloat(); strip[k++] = r }
        }
    }
}
