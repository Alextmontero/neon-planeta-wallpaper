package com.alex.neonplaneta

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Water on a window. Drops land, sit still while the glass holds them, and run when they get too heavy: they
 * swallow the ones in their way, leave a string of beads behind, lose weight and stop again.
 * Lengths in design pixels (1440 x 3088, y down). Plain arithmetic, no Android in it.
 */
class RainSim(seed: Int = 1) {
    companion object { const val W = 1440f; const val H = 3088f; const val MAX = 900; private const val CELL = 72f; private const val GX = 21; private const val GY = 44 }

    class Drop { @JvmField var x = 0f; @JvmField var y = 0f; @JvmField var r = 0f; @JvmField var vx = 0f; @JvmField var vy = 0f
        /** Longer than wide when it runs or when two have just joined. */
        @JvmField var long = 0f; @JvmField var lv = 0f
        @JvmField var seed = 0f; @JvmField var age = 0f; @JvmField var next = 0f; @JvmField var grow = 1f; @JvmField var runs = false; @JvmField var fuel = 0f
        @JvmField var dead = false }

    /** How hard it rains: 0 not at all, 1 properly, 2 a storm. */
    var rain = 0.7f
    /** Where the writing is: only small drops stay there. */
    var x0 = 130f; var x1 = 1310f; var y0 = 330f; var y1 = 1560f

    private val rnd = Random(seed)
    val drops = ArrayList<Drop>(MAX)
    /** What wiped the mist since the last frame: from, to, half width, strength. */
    val wipes = ArrayList<FloatArray>()
    private val cells = Array(GX * GY) { ArrayList<Drop>(8) }
    private var debt = 0f; private var t = 0f
    var fastest = 0f; private set

    private fun noise(x: Float, y: Float, s: Int): Float {
        val a = Drift.at(x, s); val i = kotlin.math.floor(y).toInt(); val f = y - i; val k = f * f * (3 - 2 * f)
        return a * 0.4f + (Drift.at(x * 1.7f + i * 7.3f, s + 3) * (1 - k) + Drift.at(x * 1.7f + (i + 1) * 7.3f, s + 3) * k) * 0.7f
    }
    fun inText(x: Float, y: Float) = x > x0 && x < x1 && y > y0 && y < y1

    fun add(x: Float, y: Float, r: Float): Drop? {
        if (drops.size >= MAX) return null
        val d = Drop(); d.x = x; d.y = y; d.r = r; d.seed = rnd.nextFloat(); d.next = y + r * 2; d.grow = 0.35f; d.lv = -6f; drops.add(d); return d
    }

    /** A window that has been in the rain for a while. */
    fun settle() { drops.clear(); val keep = rain; for (i in 0 until 420) land(); rain = keep; for (d in drops) { d.grow = 1f; d.lv = 0f; d.age = 9f }; for (i in 0 until 240) step(1 / 30f); wipes.clear() }

    private fun land() {
        val x = rnd.nextFloat() * W; val y = rnd.nextFloat() * (H + 60f) - 60f
        val q = rnd.nextFloat()
        // many small ones, few large
        var r = 3.5f + 6f * rnd.nextFloat() + (if (q > 0.66f) 9f * rnd.nextFloat() else 0f) + (if (q > 0.93f) 11f * rnd.nextFloat() else 0f)
        if (inText(x, y)) { if (rnd.nextFloat() < 0.45f) return; r = min(r, 9f) }
        add(x, y, r)
    }

    /** A drop that sets off from here with water for a short run. */
    fun drip(x: Float, y: Float, r: Float, fuel: Float) { add(x, y, r)?.let { it.runs = true; it.fuel = fuel; it.vy = 20f; it.grow = 0.8f } }

    fun step(dt0: Float) {
        val dt = min(dt0, 0.05f); t += dt; fastest = 0f
        debt += dt * rain * 21f
        while (debt >= 1f) { debt -= 1f; land() }
        for (c in cells) c.clear()
        for (d in drops) cell(d.x, d.y)?.add(d)
        val n = drops.size
        for (i in 0 until n) { val d = drops[i]; if (!d.dead) move(d, dt) }
        drops.removeAll { it.dead }
    }

    private fun cell(x: Float, y: Float): ArrayList<Drop>? { val i = (x / CELL).toInt(); val j = ((y + 40f) / CELL).toInt(); return if (i < 0 || j < 0 || i >= GX || j >= GY) null else cells[j * GX + i] }

    private fun move(d: Drop, dt: Float) {
        d.age += dt
        d.grow += (1f - d.grow) * min(1f, dt * 14f)
        // the outline trembles when something hits it and calms down
        val w = 2 * 3.1416f * (9f * (12f / max(5f, d.r)).pow(0.6f)).coerceIn(4.5f, 13f)
        val rest = if (d.vy > 4f) min(0.55f, d.vy / 900f + 0.10f) else 0.06f
        d.lv += (-(w * w) * (d.long - rest) - 2 * 0.22f * w * d.lv) * dt; d.long = (d.long + d.lv * dt).coerceIn(-0.35f, 0.9f)
        if (d.r < 8f && !d.runs) { d.r -= dt * (0.10f + 0.10f * d.seed); if (d.r < 2.2f) { d.dead = true; return } } else if (!d.runs) d.r -= dt * 0.035f

        // the glass is not equally clean everywhere: here it holds the drop, a little further on it lets go
        val hold = 18.5f + 8f * noise(d.x / 95f, d.y / 120f, 21) + (if (inText(d.x, d.y)) 3f else if (d.y < y0 && d.x > x0 - 30f && d.x < x1 + 30f) 9f else 0f)
        val pull = d.r - hold * (if (d.runs) 0.74f else 1f)
        val top = if (d.fuel > 0f) 120f + 60f * noise(d.x / 60f, d.y / 70f, 5) else if (pull > 0f) min(980f, 34f * pull.pow(1.25f) + 26f) * (0.72f + 0.5f * (noise(d.x / 40f, d.y / 90f, 33) * 0.5f + 0.5f)) else 0f
        if (!d.runs && pull > 0f && d.age > 0.25f && !inText(d.x, d.y)) { d.runs = true; d.next = d.y + d.r }
        if (d.runs) {
            // it starts slowly, stretching, and brakes sooner than it speeds up
            d.vy += (top - d.vy) * (1 - exp(-dt * (if (top > d.vy) 3.4f else 7f)))
            // it wanders, and leans towards the water it finds near
            var lean = noise(d.x / 120f + d.seed * 9f, d.y / 150f, 44) * 0.42f
            var best = 1e9f
            for (j in 0..1) for (i in -1..1) cell(d.x + i * CELL, d.y + j * CELL)?.let { c -> for (o in c) if (o !== d && !o.dead && o.y > d.y) { val dx = o.x - d.x; val dy = o.y - d.y; if (abs(dx) < d.r + o.r + 26f && dy < 90f) { val q = dx * dx + dy * dy; if (q < best) { best = q; lean = lean * 0.4f + (dx / (dy + 24f)).coerceIn(-0.8f, 0.8f) * 0.7f } } } }
            d.vx += (lean * d.vy - d.vx) * min(1f, dt * 7f)
            val ox = d.x; val oy = d.y
            d.x += d.vx * dt; d.y += d.vy * dt
            if (d.vy > 2f) wipes.add(floatArrayOf(ox, oy - d.r * 0.2f, d.x, d.y, d.r * (if (d.fuel > 0f) 0.85f else 0.95f), if (inText(d.x, d.y)) 0.55f else 1f))
            if (d.fuel > 0f) { d.fuel -= d.vy * dt; if (d.fuel <= 0f) { d.fuel = 0f; d.runs = false; d.vy = 0f; d.vx = 0f; d.lv = 5f } }
            // the string of beads it leaves
            if (d.y > d.next && d.r > 6f) {
                val b = d.r * (0.13f + 0.20f * rnd.nextFloat() * rnd.nextFloat() + 0.05f)
                if (b > 1.9f && drops.size < MAX) { val q = Drop(); q.x = ox + (rnd.nextFloat() - 0.5f) * d.r * 0.5f; q.y = d.y - d.r * 1.45f; q.r = b; q.seed = rnd.nextFloat(); q.grow = 0.6f; q.long = 0.3f; q.next = q.y + 9f; drops.add(q) }
                d.r = max(3f, (d.r * d.r * d.r - b * b * b * 2.2f - d.r * d.r * 0.10f).coerceAtLeast(27f).pow(1f / 3))
                d.next = d.y + d.r * (0.55f + 2.1f * rnd.nextFloat())
            }
            if (d.fuel <= 0f && top <= 0f && d.vy < 3f) { d.runs = false; d.vy = 0f; d.vx = 0f; d.lv += 3f }
            fastest = max(fastest, d.vy)
            if (d.y > H + 70f) { d.dead = true; return }
        }
        // whoever touches joins
        if (d.r > 5f || d.runs) for (j in -1..1) for (i in -1..1) cell(d.x + i * CELL, d.y + j * CELL)?.let { c ->
            for (o in c) if (o !== d && !o.dead && o.r <= d.r && (o.age > 0.12f)) {
                val dx = o.x - d.x; val dy = o.y - d.y; val s = (d.r + o.r) * 0.84f
                if (dx * dx + dy * dy < s * s && !(d.runs && dy < -d.r * 0.9f)) {
                    val a = d.r * d.r * d.r; val b = o.r * o.r * o.r; val k = b / (a + b)
                    val was = d.r * d.grow; d.r = (a + b).pow(1f / 3); if (inText(d.x, d.y) && !d.runs) d.r = min(d.r, 13f)
                    d.grow = min(1f, was / d.r)      // it swells into its new size
                    if (!d.runs) { d.x += dx * k; d.y += dy * k }
                    d.lv += (if (abs(dy) > abs(dx)) 1f else -0.8f) * 16f * sqrt(k)
                    d.age = max(d.age, 0.2f); o.dead = true
                }
            }
        }
    }
}
