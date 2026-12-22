package com.alex.neonplaneta

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** What the motion needs to know of a piece of card. */
class Stand(@JvmField val d: Float, @JvmField val h: Float, @JvmField val move: Int, @JvmField val near: Boolean, @JvmField val band: Int, private val seed: Int) {
    /** Angle from its page (a right angle when the book lies open), and how much more it bends towards its tip. */
    @JvmField var ang = 0f; @JvmField var flex = 0f
    /** In its own plane: slid aside, up, turned (radians) and grown. */
    @JvmField var dx = 0f; @JvmField var dz = 0f; @JvmField var rot = 0f; @JvmField var size = 1f
    private var q = 0f; private var v = 0f; private var w = 0f; private var wv = 0f
    private var was = 0f; private var speed = 0f; private var first = true
    private val hz = 7.4f - 3.6f * min(1f, h); private val own = 0.85f + 0.3f * ((seed * 0.618f) % 1f)

    fun kick(k: Float) { v += k * own; wv += k * 0.40f * (if (seed % 2 == 0) 1f else -1f) * own }

    /** [open]: the angle between the two pages it stands on; [turn]: how fast its own page is swinging round. */
    fun step(dt: Float, open: Float, t: Float, life: Float, level: Float) {
        val aim = open / 2; val s = if (first) 0f else (aim - was) / dt; val a = if (first) 0f else ((s - speed) / dt).coerceIn(-60f, 60f)
        first = false; was = aim; speed = s
        // stiff paper: it lags behind its page and rings for a moment
        val o = 2 * PI.toFloat() * hz * own
        v += (-o * o * q - 2 * 0.13f * o * v - a * 0.55f) * dt; q = (q + v * dt).coerceIn(-0.30f, 0.30f)
        val shy = min(1f, aim / 0.5f)                                  // pressed between the pages there is no room to shake
        val air = Drift.two(t * 0.33f, seed) * 0.010f * life
        ang = aim + (q * 0.35f + air) * shy; flex = (q * 0.9f + air) * shy
        dx = 0f; dz = 0f; rot = 0f; size = 1f
        when (move) {
            Cut.SWING -> {
                // hanging from threads: a little pendulum in the draught of the room, or of the page
                val p = 2 * PI.toFloat() * (0.95f - 0.35f * h) * own
                wv += (-p * p * w - 2 * 0.085f * p * wv + (Drift.two(t * 0.55f, seed + 9) * 0.62f * life) + a * 0.06f * (if (seed % 2 == 0) 1f else -1f)) * dt; w = (w + wv * dt).coerceIn(-0.35f, 0.35f)
                rot = w * shy
            }
            Cut.TURN -> rot = Drift.two(t * 0.16f, seed) * 0.13f * life
            Cut.DRIFT -> { dx = Drift.two(t * 0.10f, seed) * 0.045f * life; dz = Drift.two(t * 0.17f, seed + 3) * 0.010f * life }
            Cut.BOB -> { dz = Drift.two(t * 0.24f, 77) * 0.020f * life; dx = Drift.two(t * 0.15f, 78) * 0.030f * life; rot = Drift.two(t * 0.27f, 79) * 0.028f * life }
            Cut.WAVE -> { dz = -0.055f + 0.13f * level + 0.012f * Drift.two(t * 0.4f, seed) * life; dx = Drift.two(t * 0.30f, seed) * 0.05f * life }
            Cut.BEAT -> size = 1f + 0.035f * level
        }
    }
}

/**
 * The book in motion: the leaf that is turned, curling as paper does, the scene that folds flat behind it and the
 * one that rises from it. Angles in radians, 0 = lying towards the reader, PI = lying on the far side.
 */
class BookMotion(private val rnd: Random = Random(5)) {
    companion object { const val PIF = PI.toFloat() }
    var cur: List<Stand> = emptyList(); private set
    var next: List<Stand> = emptyList(); private set
    /** The leaf: angle at the spine, and at its free edge on the left and on the right. */
    val leaf = FloatArray(3)
    var turning = false; private set
    private var t = 0f; private var clock = rnd.nextFloat() * 500f; private var landed = false
    private var lead = 1f
    /** Time since something last moved on purpose. */
    var calm = 0f; private set

    private fun stands(s: Spread) = s.cuts.mapIndexed { i, c -> Stand(c.d, c.z + c.h, c.move, c.near, c.band, i * 7 + 3) }
    fun show(s: Spread) { cur = stands(s) }
    fun begin(s: Spread) { next = stands(s); turning = true; landed = false; t = 0f; calm = 0f; lead = if (rnd.nextInt(3) > 0) 1f else -1f; leaf.fill(0f) }
    fun end() { if (turning) { cur = next; next = emptyList(); turning = false; leaf.fill(0f) } }
    fun shiver(k: Float) { for (s in cur) s.kick(k * (0.7f + rnd.nextFloat() * 0.6f)); calm = 0f }

    private fun ease(u: Float): Float { val x = u.coerceIn(0f, 1f); return x * x * x * (x * (x * 6 - 15) + 10) }

    /** True when the leaf has come to rest. */
    fun step(dt: Float, speed: Float, life: Float, levels: FloatArray?): Boolean {
        clock += dt; calm += dt
        var over = false; var a = 0f
        if (turning) {
            t += dt * speed
            // a finger lifts the outer corner; the rest follows, and the edge is the last to lie down, on its cushion of air
            a = PIF * ease((t - 0.13f) / 1.42f)
            leaf[0] = a; leaf[1] = PIF * ease((t - 0.045f + 0.045f * lead * -1f) / 1.80f); leaf[2] = PIF * ease((t - 0.045f + 0.045f * lead) / 1.80f)
            if (!landed && t > 1.36f) { landed = true; for (s in next) s.kick(-(1.5f + rnd.nextFloat() * 1.3f)) }
            over = t > 1.92f
        }
        fun level(s: Stand) = if (levels == null) 0.35f + 0.25f * Drift.two(clock * 0.5f, 40 + s.band) * life else levels[min(s.band, levels.size - 1)].coerceIn(0f, 1.2f)
        for (s in cur) s.step(dt, if (turning) PIF - (if (s.near) a else at(s.d)) else PIF, clock, life, level(s))
        if (turning) for (s in next) s.step(dt, if (s.near) a else at(s.d), clock, life, level(s))
        return over
    }
    /** The way the leaf points at a distance [d] from the spine. */
    private fun at(d: Float) = leaf[0] + ((leaf[1] + leaf[2]) / 2 - leaf[0]) * d / 1.6f
}
