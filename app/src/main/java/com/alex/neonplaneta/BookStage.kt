package com.alex.neonplaneta

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * The paper engineering of the book. It lies open sideways: x across it (the spine is x = 0, a page ends at 1),
 * y away from the reader, z up. Everything here is plain arithmetic, so that it can be rehearsed off the phone.
 */

/** Something cut out of card: [w] x [h], its lower left corner at [x], [z]. Many pieces may share one drawing. */
class Art(@JvmField val w: Float, @JvmField val h: Float, @JvmField val x: Float, @JvmField val z: Float, @JvmField val den: Float, @JvmField val glow: Boolean) {
    /** Where it is painted in the sheet, in pixels. */
    @JvmField var ax = 0f; @JvmField var ay = 0f; @JvmField var aw = 0f; @JvmField var ah = 0f
}

/** A drawing stood somewhere on the book, as it is when the book lies open: origin, way to the right, way up. */
class Piece(@JvmField val art: Art, @JvmField val group: Int, @JvmField val o: FloatArray, @JvmField val d: FloatArray, @JvmField val c: FloatArray) {
    /** Folded across the spine like a greeting card; how much its arms point away from the reader. */
    @JvmField var lean = 0f
    /** Printed on both sides; part of something closed, whose far sides need not be drawn; creased at the spine or not. */
    @JvmField var both = false; @JvmField var shell = false; @JvmField var whole = false
    @JvmField var pinX = 0f; @JvmField var pinZ = 0f
}

/** What moves together. */
class Group(@JvmField val move: Int, @JvmField val seed: Int) {
    /** Upright axis it turns about, turns in radians a second, and how far it still has to climb when the page lands. */
    @JvmField var ax = 0f; @JvmField var ay = 0f; @JvmField var spin = 0f; @JvmField var late = 0f; @JvmField var phase = 0f
    @JvmField var band = 0; @JvmField var amp = 1f; @JvmField var tall = 0.5f; @JvmField var soft = false
    /** It grows as high as this figure of [Spread.data] says, out of a full height. */
    @JvmField var bar = -1; @JvmField var full = 1f
}

/** Everything that rises from one spread, and where each drawing goes in the sheet. */
abstract class Spread(val name: String) {
    val arts = ArrayList<Art>(); val pieces = ArrayList<Piece>(); val groups = ArrayList<Group>()
    /** How much smaller than asked the drawings had to be to fit. */
    var fit = 1f; private set
    /** Figures that the model itself shows, from 0 to 1. */
    @Volatile var data = FloatArray(0)
    /** How fast what turns is turning just now. */
    @Volatile var pace = 1f

    companion object {
        const val W = 2048; const val H = 2048
        /** The printed spread takes this corner of the sheet. */
        const val PAGE_W = 1440f; const val PAGE_H = 900f
        const val Y0 = -0.85f; const val Y1 = 0.70f
        const val STAND = 0; const val SWING = 1; const val TURN = 2; const val DRIFT = 3; const val BOB = 4; const val WAVE = 5; const val BEAT = 6; const val SPIN = 7; const val SWAY = 8; const val RIDE = 9
        private const val PIF = PI.toFloat()
        fun v(x: Float, y: Float, z: Float) = floatArrayOf(x, y, z)
    }

    // ---- cutting
    protected fun art(w: Float, h: Float, z: Float = 0f, den: Float = 560f, x: Float = -w / 2, glow: Boolean = false) = Art(w, h, x, z, den, glow).also { arts.add(it) }

    // ---- glueing. Each of these makes one group, which lives and trembles as one thing
    protected fun group(move: Int = STAND, soft: Boolean = false, tall: Float = 0.5f, b: Group.() -> Unit = {}): Int { groups.add(Group(move, groups.size * 7 + 3).also { it.soft = soft; it.tall = tall }.apply(b)); return groups.size - 1 }
    private fun add(a: Art, g: Int, o: FloatArray, d: FloatArray, c: FloatArray) = Piece(a, g, o, d, c).also { pieces.add(it); it.pinX = a.x + a.w / 2; it.pinZ = a.z + a.h / 2 }

    /** A wide sheet across both pages, folded at the spine. */
    protected fun vee(a: Art, y: Float, lean: Float = 0.14f, g: Int = group(soft = true, tall = a.z + a.h)) = add(a, g, v(0f, y, 0f), v(1f, 0f, 0f), v(0f, 0f, 1f)).also { it.lean = lean }
    /** An upright sheet, turned by [turn] about its foot. */
    protected fun stand(a: Art, x: Float, y: Float, z: Float = 0f, turn: Float = 0f, g: Int = group(soft = true, tall = a.z + a.h)) = add(a, g, v(x, y, z), v(cos(turn), sin(turn), 0f), v(0f, 0f, 1f))
    /** Lying flat, face up. */
    protected fun flat(a: Art, x: Float, y: Float, z: Float, g: Int) = add(a, g, v(x, y, z), v(1f, 0f, 0f), v(0f, 1f, 0f))
    /** Sheets slotted into one another: a tree, a ball, a balloon. */
    protected fun slices(a: Art, x: Float, y: Float, z: Float, n: Int, turn: Float = 0.3f, g: Int = group(tall = a.h)) { for (i in 0 until n) stand(a, x, y, z, turn + i * PIF / n, g).also { it.both = true; it.whole = true } }

    /** A ring of [n] equal sides round an axis: a tower, a cone, a drum. [r0], [r1]: from the axis to the middle of a side, below and above. */
    protected fun ring(a: Art, x: Float, y: Float, z: Float, r0: Float, r1: Float, h: Float, n: Int, g: Int, turn: Float = 0f) {
        val l = sqrt(h * h + (r0 - r1) * (r0 - r1))
        for (i in 0 until n) { val t = turn + i * 2 * PIF / n; val nx = sin(t); val ny = -cos(t)      // outwards
            add(a, g, v(x + nx * r0, y + ny * r0, z), v(cos(t), sin(t), 0f), v(-nx * (r0 - r1) / l, -ny * (r0 - r1) / l, h / l)).shell = true }
    }
    /** Width of a side of such a ring. */
    protected fun side(r: Float, n: Int) = 2 * r * tan(PIF / n)

    /** A house: gable to the front, sides, and a roof of two slopes. [turn] about its middle. */
    protected fun house(front: Art, side: Art, roof: Art, x: Float, y: Float, w: Float, deep: Float, h: Float, rise: Float, turn: Float = 0f, z: Float = 0f, over: Float = 0.022f, g: Int = group(tall = h)): Int {
        val c = cos(turn); val s = sin(turn)
        fun at(a: Float, b: Float, q: Float) = v(x + a * c - b * s, y + a * s + b * c, z + q)
        fun way(a: Float, b: Float, q: Float) = v(a * c - b * s, a * s + b * c, q)
        val up = v(0f, 0f, 1f); val l = sqrt(w * w / 4 + rise * rise); val k = over * 1.0f; val drop = k * rise / (w / 2)
        add(front, g, at(0f, -deep / 2, 0f), way(1f, 0f, 0f), up).shell = true; add(front, g, at(0f, deep / 2, 0f), way(-1f, 0f, 0f), up).shell = true
        add(side, g, at(w / 2, 0f, 0f), way(0f, 1f, 0f), up).shell = true; add(side, g, at(-w / 2, 0f, 0f), way(0f, -1f, 0f), up).shell = true
        add(roof, g, at(w / 2 + k, 0f, h - drop), way(0f, 1f, 0f), way(-w / 2 / l, 0f, rise / l)); add(roof, g, at(-w / 2 - k, 0f, h - drop), way(0f, -1f, 0f), way(w / 2 / l, 0f, rise / l))
        return g
    }

    /** A box with a lid: front, sides and top. */
    protected fun block(front: Art, side: Art, top: Art, x: Float, y: Float, w: Float, deep: Float, h: Float, turn: Float = 0f, z: Float = 0f, g: Int = group(tall = h)): Int {
        val c = cos(turn); val s = sin(turn)
        fun at(a: Float, b: Float, q: Float) = v(x + a * c - b * s, y + a * s + b * c, z + q)
        val up = v(0f, 0f, 1f); val rt = v(c, s, 0f); val bk = v(-s, c, 0f)
        add(front, g, at(0f, -deep / 2, 0f), rt, up).shell = true; add(front, g, at(0f, deep / 2, 0f), v(-c, -s, 0f), up).shell = true
        add(side, g, at(w / 2, 0f, 0f), bk, up).shell = true; add(side, g, at(-w / 2, 0f, 0f), v(s, -c, 0f), up).shell = true
        add(top, g, at(0f, -deep / 2, h), rt, bk).shell = true
        return g
    }

    // ---- laying the drawings out
    protected fun done() { var k = 1f; while (!pack(k)) k *= 0.97f; fit = k }
    private fun pack(k: Float): Boolean {
        val cell = 8; val sky = FloatArray(W / cell) { if (it * cell < PAGE_W + 8) PAGE_H + 8 else 0f }
        for (q in arts.sortedWith(compareByDescending<Art> { if (it.w * it.den > 700f) 1 else 0 }.thenByDescending { it.h * it.den })) {
            q.aw = q.w * q.den * k; q.ah = q.h * q.den * k
            val n = ceil((q.aw + 14f) / cell).toInt(); var at = -1; var best = 1e9f
            for (x in 0..sky.size - n) { var y = 0f; for (i in 0 until n) y = max(y, sky[x + i]); if (y < best) { best = y; at = x } }
            if (at < 0 || best + q.ah + 14f > H) return false
            q.ax = at * cell + 7f; q.ay = best + 7f; for (i in 0 until n) sky[at + i] = best + q.ah + 14f
        }
        return true
    }
}

/** One piece (or half of it) as it stands now, ready to be drawn. */
class Quad {
    @JvmField val o = FloatArray(3); @JvmField val d = FloatArray(3); @JvmField val c = FloatArray(3)
    @JvmField val box = FloatArray(4); @JvmField val uv = FloatArray(4); @JvmField val all = FloatArray(4)
    @JvmField val move = FloatArray(4); @JvmField val pin = FloatArray(2)
    @JvmField var flex = 0f; @JvmField var glow = false; @JvmField var both = false; @JvmField var hidden = false; @JvmField var thick = 0.013f; @JvmField var key = 0f
}

/** A spread in motion. Angles of the two pages it stands on: 0 lies to the right, PI to the left. */
class Stage(val spread: Spread) {
    companion object { const val PIF = PI.toFloat(); const val CE = 0.69465837f; const val SE = 0.71933980f; const val DIST = 5f }
    private class State { var q = 0f; var v = 0f; var w = 0f; var wv = 0f; var turn = 0f; var up = 0f; var dx = 0f; var dz = 0f; var rot = 0f; var size = 1f; var grow = 0f }
    private val st = Array(spread.groups.size) { State().also { s -> s.turn = spread.groups[it].phase } }
    private var was = -1f; private var speed = 0f; private var pace = spread.pace
    var quads: Array<Quad>; private set
    var n = 0; private set
    val order: IntArray
    init { quads = Array(spread.pieces.size * 2) { Quad() }; order = IntArray(quads.size) { it } }

    fun kick(k: Float, rnd: () -> Float) { for ((i, s) in st.withIndex()) { val u = k * (0.7f + rnd() * 0.6f); s.v += u; s.wv += u * 0.45f * (if (i % 2 == 0) 1f else -1f) } }
    /** As it is after having been open for a while. */
    fun rest() { for ((i, s) in st.withIndex()) { s.up = 1f; val g = spread.groups[i]; if (g.bar >= 0) s.grow = spread.data.getOrElse(g.bar) { 0f }.coerceIn(0.02f, 1f) } }

    fun step(dt: Float, aL: Float, aR: Float, t: Float, life: Float, levels: FloatArray?) {
        val half = (aL - aR) / 2; if (was < 0f) was = half
        val sp = (half - was) / dt; val a = ((sp - speed) / dt).coerceIn(-60f, 60f); was = half; speed = sp
        val open = min(1f, half / (PIF / 2)); val shy = min(1f, half / 0.6f)
        pace += (spread.pace - pace) * min(1f, dt * 0.9f)
        for (i in st.indices) {
            val s = st[i]; val g = spread.groups[i]; val own = 0.85f + 0.3f * ((g.seed * 0.618f) % 1f)
            // card is stiff: it lags behind its page and rings for a moment, the tall pieces more slowly
            val o = 2 * PIF * (6.6f - 2.8f * min(1f, g.tall)) * own
            s.v += (-o * o * s.q - 2 * 0.15f * o * s.v - a * 0.50f) * dt; s.q = (s.q + s.v * dt).coerceIn(-0.30f, 0.30f)
            // what is still to climb does so when the book is nearly open, each thing in its own time
            s.up = if (open > 0.93f) min(1f, s.up + dt / (0.9f + 0.5f * ((g.seed * 0.37f) % 1f))) else min(s.up, max(0f, (open - 0.35f) / 0.58f))
            val e = s.up * s.up * (3 - 2 * s.up)
            if (g.bar >= 0) { val to = (spread.data.getOrElse(g.bar) { 0f }).coerceIn(0.02f, 1f) * (0.12f + 0.88f * e); s.grow += (to - s.grow) * min(1f, dt * 5f) }
            s.dx = 0f; s.dz = -(1 - e) * g.late; s.rot = 0f; s.size = 1f
            val lv = if (levels == null) 0.35f + 0.25f * Drift.two(t * 0.5f, 40 + g.band) * life else levels[min(g.band, levels.size - 1)].coerceIn(0f, 1.2f)
            when (g.move) {
                Spread.SWING -> { val p = 2 * PIF * (0.95f - 0.25f * g.tall) * own
                    s.wv += (-p * p * s.w - 2 * 0.085f * p * s.wv + Drift.two(t * 0.55f, g.seed + 9) * 0.62f * life + a * 0.05f * (if (g.seed % 2 == 0) 1f else -1f)) * dt; s.w = (s.w + s.wv * dt).coerceIn(-0.35f, 0.35f); s.rot = s.w * shy * g.amp }
                Spread.TURN -> { s.turn += g.spin * dt * life; s.rot = s.turn }
                Spread.DRIFT -> { s.dx = Drift.two(t * 0.10f, g.seed) * 0.05f * life * g.amp; s.dz += Drift.two(t * 0.17f, g.seed + 3) * 0.012f * life }
                Spread.BOB -> { s.dz += Drift.two(t * 0.24f, g.seed) * 0.028f * life * g.amp; s.turn += g.spin * dt * life }
                Spread.WAVE -> { s.dz += (-0.03f + 0.07f * lv + 0.014f * sin(t * 1.3f + g.seed)) * g.amp * (0.3f + 0.7f * life); s.dx = sin(t * 0.55f + g.seed) * 0.045f * life * g.amp }
                Spread.BEAT -> s.dz += (lv - 0.35f) * g.amp
                Spread.SPIN -> s.turn += g.spin * dt * life * pace
                Spread.SWAY -> s.turn = (Drift.two(t * 0.5f, g.seed) * 0.5f + 0.25f * sin(t * 2.1f + g.seed)) * life * g.amp
                Spread.RIDE -> { s.turn += g.spin * dt * life * pace; s.dz += sin(t * 2.3f + g.seed * 1.7f) * 0.022f * life * min(1f, pace) * (0.7f + lv) * g.amp }
            }
        }
        place(aL, aR, t, life)
    }

    private fun place(aL: Float, aR: Float, t: Float, life: Float) {
        val half = (aL - aR) / 2; val mid = (aL + aR) / 2; val k = cos(half); val sn = sin(half); val f = (half / (PIF / 2)).coerceIn(0f, 1f); val e = f * f * (3 - 2 * f)
        val bx = cos(mid); val bz = sin(mid); val px = sin(mid); val pz = -cos(mid)          // up between the pages, and across
        n = 0
        for (p in spread.pieces) {
            val s = st[p.group]; val g = spread.groups[p.group]; val a = p.art
            val air = (if (g.soft) Drift.two(t * 0.33f, g.seed) * 0.012f * life else 0f) * f
            // about its own axis first
            var ox = p.o[0] + (if (p.shell && g.move == Spread.DRIFT) s.dx else 0f); var oy = p.o[1]; val oz = p.o[2] + s.dz.let { if (p.c[2] < 0.99f || g.move == Spread.RIDE || g.move == Spread.BOB) it else 0f }
            val tall = g.bar < 0 || p.c[2] < 0.99f || p.o[2] > 0.01f; val oh = if (g.bar >= 0 && tall) oz - g.full * (1 - s.grow) else oz
            var dx = p.d[0]; var dy = p.d[1]; var cx = p.c[0]; var cy = p.c[1]
            if (g.move == Spread.SPIN || g.move == Spread.RIDE || g.move == Spread.BOB || g.move == Spread.SWAY) if (s.turn != 0f) {
                val c = cos(s.turn); val q = sin(s.turn); val x = ox - g.ax; val y = oy - g.ay
                ox = g.ax + x * c - y * q; oy = g.ay + x * q + y * c; val d0 = dx; dx = d0 * c - dy * q; dy = d0 * q + dy * c; val c0 = cx; cx = c0 * c - cy * q; cy = c0 * q + cy * c
            }
            val inPlane = p.c[2] >= 0.99f && g.move != Spread.RIDE && g.move != Spread.BOB
            for (sd in 0..1) {
                val right = sd == 1; var u0 = a.x; var u1 = a.x + a.w
                val vee = p.lean != 0f; val cross = vee || (!p.whole && f < 0.999f && abs(dx) > 0.2f && min(ox + dx * u0, ox + dx * u1) < -0.004f && max(ox + dx * u0, ox + dx * u1) > 0.004f)
                if (cross) { val at = if (vee) 0f else (-ox / dx).coerceIn(u0, u1); if (right == dx > 0) u0 = max(u0, at) else u1 = min(u1, at); if (u1 - u0 < 0.002f) continue }
                else if (sd == 0) continue
                val q = quads[n++]; val rs = if (cross) right else (ox + dx * (u0 + u1) / 2 + cx * a.h / 2) > 0f
                val o = q.o; val d = q.d; val c = q.c
                if (vee) {
                    val lean = k * 2.6f * (if (p.lean > 0) -1f else 1f) + s.q * 1.1f + air * 3f; val sf = sqrt(1 - p.lean * p.lean); val l = 1 / sqrt(1 + lean * lean * sf * sf); val g1 = 0.80f + 0.20f * e; val sg = if (right) 1f else -1f
                    // the arm lies on its page, square to the crease
                    val hx = px * sn * sg + bx * k; val hz = pz * sn * sg + bz * k
                    d[0] = hx * sf * sg * g1; d[1] = p.lean * sg * g1; d[2] = hz * sf * sg * g1
                    c[0] = bx * l * g1; c[1] = lean * sf * l * g1; c[2] = bz * l * g1; o[0] = 0f; o[1] = oy; o[2] = 0f
                } else {
                    val zs = (0.22f + 0.78f * e) * (1f + s.q * 0.30f * f); val xs = 0.78f + 0.22f * e; val sg = if (rs) 1f else -1f
                    // the height stays between the pages; what lies across follows the page it is glued to
                    val lx = if (p.whole && abs(p.o[0]) < 0.05f) 0f else k * sg
                    fun put(r: FloatArray, x0: Float, y: Float, z: Float) { val x = x0 * xs; val m = z * zs + x * lx; r[0] = px * sn * x + bx * m; r[1] = y; r[2] = pz * sn * x + bz * m }
                    put(o, ox, oy, oh); put(d, dx, dy, 0f); put(c, cx, cy, p.c[2])
                }
                q.box[0] = u0; q.box[1] = a.z; q.box[2] = u1 - u0; q.box[3] = a.h * (if (tall) 1f else s.grow)
                q.all[0] = a.ax / Spread.W; q.all[1] = a.ay / Spread.H; q.all[2] = a.aw / Spread.W; q.all[3] = a.ah / Spread.H
                q.uv[0] = q.all[0] + (u0 - a.x) / a.w * q.all[2]; q.uv[1] = q.all[1]; q.uv[2] = (u1 - u0) / a.w * q.all[2]; q.uv[3] = q.all[3] * (if (tall) 1f else s.grow)
                q.move[0] = if (p.shell) 0f else s.dx; q.move[1] = if (inPlane) s.dz else 0f; q.move[2] = s.rot; q.move[3] = s.size
                q.pin[0] = p.pinX; q.pin[1] = p.pinZ; q.flex = if (g.soft) (s.q * 0.55f + air) * min(1f, half / 0.5f) else 0f; q.glow = a.glow; q.both = p.both; q.thick = if (p.shell || p.c[2] < 0.99f) 0.0045f else 0.013f
                val w = (u0 + u1) / 2; val h = a.z + a.h / 2; val mx = o[0] + d[0] * w + c[0] * h; val my = o[1] + d[1] * w + c[1] * h; val mz = o[2] + d[2] * w + c[2] * h
                q.key = DIST + my * CE - mz * SE - (if (a.glow) 0.03f else 0f)
                // seen from behind?
                val nx = d[1] * c[2] - d[2] * c[1]; val ny = d[2] * c[0] - d[0] * c[2]; val nz = d[0] * c[1] - d[1] * c[0]
                q.hidden = p.shell && nx * mx + ny * (my + DIST * CE) + nz * (mz - DIST * SE) > 0f
            }
        }
        // from the far ones to the near ones; it hardly changes from one frame to the next
        var i = 0; for (j in order.indices) if (order[j] < n) order[i++] = order[j]
        if (i < n) { for (j in 0 until n) order[j] = j }
        for (x in 1 until n) { val m = order[x]; val key = quads[m].key; var y = x - 1; while (y >= 0 && quads[order[y]].key < key) { order[y + 1] = order[y]; y-- }; order[y + 1] = m }
        for (x in n until order.size) order[x] = missing(x)
    }
    // the indices not in use go at the end, so that none is ever lost
    private val seen = BooleanArray(quads.size)
    private fun missing(from: Int): Int { if (from == n) { seen.fill(false); for (j in 0 until n) seen[order[j]] = true }; for (j in seen.indices) if (!seen[j]) { seen[j] = true; return j }; return 0 }
}
