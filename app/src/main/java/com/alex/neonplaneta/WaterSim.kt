package com.alex.neonplaneta

import android.graphics.Bitmap
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The pond's surface as a height field solved with the damped wave equation on a screen-space grid.
 * Perspective is built into the wave speed: on screen, waves travel faster near the viewer and are
 * squashed vertically far away, so every disturbance spreads as a ring seen from the shore.
 * Impacts dig a small crater; the ring trains, their trailing ripples and the interference between
 * them all come out of the simulation itself.
 */
class WaterSim {
    companion object {
        const val X0 = 0f
        const val Y0 = 1990f
        const val CELL = 9f
        const val NX = 160            // 1440 px
        const val NY = 122            // 1098 px, down to the bottom of the screen
        private const val C = 700f    // wave speed on screen at the impact line (px/s)
        private const val HORIZON_Y = InkScene.DROP_Y

        /** On-screen size factor of the water at height y (nearer = bigger). */
        fun scaleAt(y: Float) = (1f + (y - HORIZON_Y) / 900f).coerceIn(0.6f, 2.4f)
        /** How squashed a circle on the water looks at height y. */
        fun ratioAt(y: Float) = (0.33f + (y - HORIZON_Y) / 1400f * 0.55f).coerceIn(0.2f, 0.85f)
        fun speedX(y: Float) = C * scaleAt(y)
        fun speedY(y: Float) = C * scaleAt(y) * ratioAt(y)

        /** The water's edge: water is above/left of this line; the bottom right (where the icons go) is land. */
        private val SHORE = floatArrayOf(
            1440f, 1990f, 1440f, 2120f, 1150f, 2150f, 1080f, 2260f, 1040f, 2420f, 990f, 2490f,
            930f, 2600f, 880f, 2730f, 850f, 2880f, 830f, 3088f, 0f, 3088f, 0f, 1990f,
        )

        private fun inWater(x: Float, y: Float): Boolean {
            var inside = false
            val n = SHORE.size / 2
            var j = n - 1
            for (i in 0 until n) {
                val xi = SHORE[i * 2]; val yi = SHORE[i * 2 + 1]
                val xj = SHORE[j * 2]; val yj = SHORE[j * 2 + 1]
                if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
                j = i
            }
            return inside
        }
    }

    private var h = FloatArray(NX * NY)
    private var hp = FloatArray(NX * NY)
    private val cx2 = FloatArray(NY)
    private val cy2 = FloatArray(NY)
    private val edge = FloatArray(NX * NY)
    private val water = BooleanArray(NX * NY)
    private val wet = FloatArray(NX * NY)          // softened water mask, so the gentle swell fades out at the shore
    private var active = false

    /** Gentle swell that is always there (0 = off). Analytic: it never needs simulating. */
    var ambient = 0f
    var ambientT = 0f
    private val ak = floatArrayOf(0.010f, 0.022f, -0.018f, 0.012f, 0.006f, 0.035f)   // kx, kz per component
    private val aw = floatArrayOf(0.85f, 1.25f, 1.7f)
    private val aa = floatArrayOf(3.0f, 1.8f, 1.0f)
    private val maxC: Float
    var energy = 0f; private set

    init {
        var m = 0f
        for (j in 0 until NY) {
            val y = Y0 + (j + 0.5f) * CELL
            val sx = speedX(y) / CELL
            val sy = speedY(y) / CELL
            cx2[j] = sx * sx
            cy2[j] = sy * sy
            m = max(m, max(sx, sy))
        }
        maxC = m
        // open lake: waves fade out at the sides and the bottom instead of bouncing back;
        // the far shore (top row) stays a reflecting edge
        for (j in 0 until NY) for (i in 0 until NX) {
            val k = j * NX + i
            water[k] = inWater(X0 + (i + 0.5f) * CELL, Y0 + (j + 0.5f) * CELL)
            // the lake goes on past the left and bottom edges of the screen: waves leave there instead of bouncing
            val dOpen = min(i, NY - 1 - j).toFloat()
            edge[k] = if (water[k]) (0.9f + 0.1f * (dOpen / 8f).coerceIn(0f, 1f)) * (0.97f + 0.03f * (j / 6f).coerceIn(0f, 1f)) else 0f
        }
        for (j in 0 until NY) for (i in 0 until NX) {
            var sum = 0f; var n = 0
            for (dj in -3..3) for (di in -3..3) {
                val jj = j + dj; val ii = i + di
                if (jj in 0 until NY && ii in 0 until NX) { if (water[jj * NX + ii]) sum += 1f; n++ }
            }
            wet[j * NX + i] = if (water[j * NX + i]) sum / n else 0f
        }
    }

    fun step(dt: Float) {
        ambientT += dt
        if (dt <= 0f || !active) return
        val n = max(1, ceil(dt * maxC / 0.55f).toInt())
        val s = dt / n
        val damp = exp(-s * 1.5f)
        repeat(n) { sub(s, damp) }
        // both time levels get the same filter: filtering only one would pump energy in and blow up
        smooth(h, 0.06f)
        smooth(hp, 0.06f)
        if (energy < 0.004f || energy > 40f || energy.isNaN()) {   // settled (or, never again, out of control)
            h.fill(0f); hp.fill(0f); energy = 0f; active = false
        }
    }

    /** Takes the fine, jittery ripples out quickly, like the water's own viscosity does. */
    private fun smooth(a: FloatArray, beta: Float) {
        for (j in 1 until NY - 1) {
            var k = j * NX + 1
            var left = a[k - 1]
            for (i in 1 until NX - 1) {
                val c = a[k]
                if (water[k]) {
                    val avg = (left + a[k + 1] + a[k - NX] + a[k + NX]) * 0.25f
                    a[k] = c + beta * (avg - c)
                }
                left = c
                k++
            }
        }
    }

    private fun sub(dt: Float, damp: Float) {
        val dt2 = dt * dt
        var e = 0f
        for (j in 1 until NY - 1) {
            val ax = cx2[j] * dt2
            val ay = cy2[j] * dt2
            var k = j * NX + 1
            for (i in 1 until NX - 1) {
                val c = h[k]
                val lap = ax * (h[k - 1] + h[k + 1] - 2f * c) + ay * (h[k - NX] + h[k + NX] - 2f * c)
                // land cells stay at rest (edge = 0), so the shore reflects the waves
                val v = (2f * c - hp[k] + lap) * damp * edge[k]
                hp[k] = v
                val a = if (v < 0) -v else v
                if (a > e) e = a
                k++
            }
        }
        val t = h; h = hp; hp = t
        energy = e
    }

    /** A crater: pushes the water down at (x, y) over an ellipse that follows the perspective. */
    fun impulse(x: Float, y: Float, radius: Float, amount: Float) {
        active = true
        val ci = ((x - X0) / CELL)
        val cj = ((y - Y0) / CELL)
        val rx = max(1.2f, radius * scaleAt(y) / CELL)
        val ry = max(1.0f, radius * scaleAt(y) * ratioAt(y) / CELL)
        val i0 = max(1, (ci - rx * 2).toInt()); val i1 = min(NX - 2, (ci + rx * 2).toInt())
        val j0 = max(1, (cj - ry * 2).toInt()); val j1 = min(NY - 2, (cj + ry * 2).toInt())
        for (j in j0..j1) for (i in i0..i1) {
            val dx = (i - ci) / rx
            val dy = (j - cj) / ry
            val d2 = dx * dx + dy * dy
            if (d2 > 4f || !water[j * NX + i]) continue
            // dip in the middle, small lip around it
            val v = amount * (exp(-d2 * 1.6f) - 0.25f * exp(-(sqrt(d2) - 1.3f) * (sqrt(d2) - 1.3f) * 4f))
            h[j * NX + i] -= v
        }
    }

    /** Surface slope at a screen point (bilinear), in height units per pixel. No allocations: called thousands of times a frame. */
    fun slope(x: Float, y: Float, out: FloatArray) {
        val fx = (x - X0) / CELL - 0.5f
        val fy = (y - Y0) / CELL - 0.5f
        if (fx < 1f || fy < 1f || fx > NX - 3f || fy > NY - 3f) { out[0] = 0f; out[1] = 0f; return }
        val i = fx.toInt(); val j = fy.toInt()
        val u = fx - i; val v = fy - j
        val k00 = j * NX + i
        val k10 = k00 + 1
        val k01 = k00 + NX
        val k11 = k01 + 1
        val gx00 = h[k00 + 1] - h[k00 - 1]; val gx10 = h[k10 + 1] - h[k10 - 1]
        val gx01 = h[k01 + 1] - h[k01 - 1]; val gx11 = h[k11 + 1] - h[k11 - 1]
        val gy00 = h[k00 + NX] - h[k00 - NX]; val gy10 = h[k10 + NX] - h[k10 - NX]
        val gy01 = h[k01 + NX] - h[k01 - NX]; val gy11 = h[k11 + NX] - h[k11 - NX]
        val s = 0.5f / CELL
        out[0] = ((gx00 * (1 - u) + gx10 * u) * (1 - v) + (gx01 * (1 - u) + gx11 * u) * v) * s
        out[1] = ((gy00 * (1 - u) + gy10 * u) * (1 - v) + (gy01 * (1 - u) + gy11 * u) * v) * s
        val w = wet[k00] * ambient
        if (w > 0.01f) {
            val sc = scaleAt(y)
            val X = (x - 720f) / sc
            val Z = (y - HORIZON_Y) / (sc * ratioAt(y))
            val g = w * gust()
            for (c in 0 until 3) {
                val kx = ak[c * 2]; val kz = ak[c * 2 + 1]
                val cs = kotlin.math.cos(kx * X + kz * Z - aw[c] * ambientT) * aa[c] * g
                out[0] += cs * kx
                out[1] += cs * kz * 0.8f
            }
        }
    }

    private fun gust() = 0.8f + 0.2f * kotlin.math.sin(0.17f * ambientT)

    private val px = IntArray(NX * NY)

    private val cosA = FloatArray(3)
    private val sinA = FloatArray(3)

    /** Light and shade of the waves: crests facing the sky glint, the backs of the waves darken. */
    fun shade(into: Bitmap) {
        val amb = ambient * gust()
        for (j in 1 until NY - 1) {
            val y = Y0 + (j + 0.5f) * CELL
            val sc = scaleAt(y)
            val Z = (y - HORIZON_Y) / (sc * ratioAt(y))
            // phases along the row advance by a constant step: rotate instead of calling cos() per cell
            var c0 = 0f; var s0 = 0f; var c1 = 0f; var s1 = 0f; var c2 = 0f; var s2 = 0f
            var d0c = 1f; var d0s = 0f; var d1c = 1f; var d1s = 0f; var d2c = 1f; var d2s = 0f
            if (amb > 0.01f) {
                val x0 = (X0 + 1.5f * CELL - 720f) / sc
                for (c in 0 until 3) {
                    val ph = ak[c * 2] * x0 + ak[c * 2 + 1] * Z - aw[c] * ambientT
                    val dp = ak[c * 2] * CELL / sc
                    cosA[c] = kotlin.math.cos(ph); sinA[c] = kotlin.math.sin(ph)
                    when (c) {
                        0 -> { c0 = cosA[0]; s0 = sinA[0]; d0c = kotlin.math.cos(dp); d0s = kotlin.math.sin(dp) }
                        1 -> { c1 = cosA[1]; s1 = sinA[1]; d1c = kotlin.math.cos(dp); d1s = kotlin.math.sin(dp) }
                        else -> { c2 = cosA[2]; s2 = sinA[2]; d2c = kotlin.math.cos(dp); d2s = kotlin.math.sin(dp) }
                    }
                }
            }
            var k = j * NX + 1
            for (i in 1 until NX - 1) {
                var sx = h[k + 1] - h[k - 1]
                var sy = h[k + NX] - h[k - NX]
                if (amb > 0.01f) {
                    val w = wet[k] * amb * 2f * CELL * 0.5f
                    if (w > 0f) {
                        val a0 = c0 * aa[0]; val a1 = c1 * aa[1]; val a2 = c2 * aa[2]
                        sx += w * (a0 * ak[0] + a1 * ak[2] + a2 * ak[4])
                        sy += w * 0.8f * (a0 * ak[1] + a1 * ak[3] + a2 * ak[5])
                    }
                    var t = c0 * d0c - s0 * d0s; s0 = s0 * d0c + c0 * d0s; c0 = t
                    t = c1 * d1c - s1 * d1s; s1 = s1 * d1c + c1 * d1s; c1 = t
                    t = c2 * d2c - s2 * d2s; s2 = s2 * d2c + c2 * d2s; c2 = t
                }
                val l = (-0.35f * sx - 0.95f * sy) * 0.55f
                px[k] = if (!water[k]) 0 else if (l > 0f) {
                    val a = (min(1f, l) * 160f).toInt()
                    (a shl 24) or 0xF6F2E9
                } else {
                    val a = (min(1f, -l) * 120f).toInt()
                    (a shl 24) or 0x3A3028
                }
                k++
            }
        }
        into.setPixels(px, 0, NX, 0, 0, NX, NY)
    }

    /** No impact waves left (the gentle swell does not count). */
    val calm: Boolean get() = !active || energy < 0.015f
    /** Anything to draw on the water at all. */
    val live: Boolean get() = active || ambient > 0.01f
}
