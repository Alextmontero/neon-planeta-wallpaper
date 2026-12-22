package com.alex.neonplaneta

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

/**
 * A number on its way to another the way a muscle takes it there: it starts and ends without a jolt, and it can
 * change its mind half way without losing the speed it had.
 */
class Move(@JvmField var x: Float) {
    @JvmField var v = 0f
    private var a = 0f
    @JvmField var goal = x
    private var t = 1f; private var T = 1f
    private var c0 = x; private var c1 = 0f; private var c2 = 0f; private var c3 = 0f; private var c4 = 0f; private var c5 = 0f
    val done get() = t >= T
    /** Share of the way in time, 0..1. */
    val part get() = if (T <= 0f) 1f else (t / T).coerceIn(0f, 1f)

    fun set(q: Float, vel: Float = 0f) { x = q; v = vel; a = 0f; goal = q; t = 1f; T = 1f; c0 = q; c1 = 0f; c2 = 0f; c3 = 0f; c4 = 0f; c5 = 0f }

    fun go(g: Float, sec: Float) {
        goal = g; T = sec.coerceAtLeast(0.03f); t = 0f
        val d = g - x
        c0 = x; c1 = v; c2 = a / 2
        val t2 = T * T; val t3 = t2 * T
        c3 = (20 * d - 12 * v * T - 3 * a * t2) / (2 * t3)
        c4 = (-30 * d + 16 * v * T + 3 * a * t2) / (2 * t3 * T)
        c5 = (12 * d - 6 * v * T - a * t2) / (2 * t3 * t2)
    }

    /** Moves the whole way, start and end, without disturbing it. */
    fun shift(d: Float) { x += d; goal += d; c0 += d }

    fun step(dt: Float): Float {
        if (t >= T) { x = goal; v = 0f; a = 0f; return x }
        t += dt
        if (t >= T) { x = goal; v = 0f; a = 0f; return x }
        x = c0 + t * (c1 + t * (c2 + t * (c3 + t * (c4 + t * c5))))
        v = c1 + t * (2 * c2 + t * (3 * c3 + t * (4 * c4 + t * 5 * c5)))
        a = 2 * c2 + t * (6 * c3 + t * (12 * c4 + t * 20 * c5))
        return x
    }
}

/** Something that hangs loosely from the body: it lags behind a push and swings back. */
class Loose(private val hz: Float, private val damp: Float) {
    var x = 0f; private var v = 0f
    fun push(acc: Float, dt: Float): Float {
        val w = 2 * PI.toFloat() * hz
        v += (-w * w * x - 2 * damp * w * v - acc) * dt
        x += v * dt
        return x
    }
}

/** Never quite still and never twice the same: smooth noise around zero, about -1..1. */
object Drift {
    private fun h(i: Int, s: Int): Float { var n = i * 374761393 + s * 668265263; n = (n xor (n ushr 13)) * 1274126177; n = n xor (n ushr 16); return (n and 0xFFFF) / 32767.5f - 1f }
    fun at(t: Float, seed: Int): Float {
        val i = floor(t).toInt(); val f = t - i; val k = f * f * f * (f * (f * 6 - 15) + 10)
        return h(i, seed) + (h(i + 1, seed) - h(i, seed)) * k
    }
    fun two(t: Float, seed: Int) = at(t, seed) * 0.7f + at(t * 2.3f + 11f, seed + 57) * 0.3f
}

/** One push and release, 0 outside 0..1, quicker in than out. */
fun pulse(u: Float): Float = if (u <= 0f || u >= 1f) 0f else { val q = 1f - exp(-u * 3.2f); val m = q / (1f - exp(-3.2f)); sin(m * PI.toFloat()) }
