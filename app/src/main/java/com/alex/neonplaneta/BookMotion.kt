package com.alex.neonplaneta

import kotlin.math.PI
import kotlin.random.Random

/** The book in motion: the thick leaf that is turned, the scene that folds away under it and the one that rises. */
class BookMotion(private val rnd: Random = Random(5)) {
    companion object { const val PIF = PI.toFloat() }
    var cur: Stage? = null; private set
    var next: Stage? = null; private set
    /** The leaf: angle at the spine, and at its outer edge near the reader and far from him. 0 lies to the right. */
    val leaf = FloatArray(3)
    var turning = false; private set
    private var t = 0f; private var clock = rnd.nextFloat() * 500f; private var landed = false
    /** Time since something last moved on purpose. */
    var calm = 0f; private set

    fun show(s: Spread) { cur = Stage(s).also { it.rest() } }
    fun begin(s: Spread) { next = Stage(s); turning = true; landed = false; t = 0f; calm = 0f; leaf.fill(0f) }
    fun end() { if (turning) { cur = next; next = null; turning = false; leaf.fill(0f) } }
    fun shiver(k: Float) { cur?.kick(k) { rnd.nextFloat() }; calm = 0f }

    private fun ease(u: Float): Float { val x = u.coerceIn(0f, 1f); return x * x * x * (x * (x * 6 - 15) + 10) }

    /** True when the leaf has come to rest. */
    fun step(dt: Float, speed: Float, life: Float, levels: FloatArray?): Boolean {
        clock += dt; calm += dt
        var over = false
        if (turning) {
            t += dt * speed
            // a finger lifts the corner that is nearest; stiff card gives only a little
            leaf[0] = PIF * ease((t - 0.10f) / 1.55f); leaf[1] = PIF * ease(t / 1.62f); leaf[2] = PIF * ease((t - 0.04f) / 1.66f)
            if (!landed && t > 1.42f) { landed = true; next?.kick(-(1.0f + rnd.nextFloat() * 0.7f)) { rnd.nextFloat() } }
            over = t > 1.76f
        }
        cur?.step(dt, PIF, if (turning) leaf[0] else 0f, clock, life, levels)
        if (turning) next?.step(dt, leaf[0], 0f, clock, life, levels)
        return over
    }
}
