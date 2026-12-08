package com.alex.neonplaneta

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** One moment of the tap animation. */
data class InkFrame(
    val angle: Float = 0f,        // cane rotation in degrees (negative = mouth down)
    val water: Float = 0f,        // stream opacity
    val cut: Float = 0f,          // 0..1: how much of the stream's top has already fallen
    val splash: Float = 0f,
    val ripple: Float = 0f,       // ring strength
    val phase: Float = 0f,        // ring expansion 0..1
    val fadeCur: Float = 1f,
    val fadeNext: Float = 0f,
    val time: Float = 0f,
)

/** The tap animation: the cane dips, pours, the rings dissolve the widget, the next one appears. */
object InkTimeline {
    const val END = 2.9f
    val REST = InkFrame()

    private fun ease(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    fun at(t: Float): InkFrame {
        val angle = when {
            t < 0.45f -> -13f * ease(t / 0.45f)
            t < 1.25f -> -13f + 0.6f * sin((t - 0.45f) * 9f) * (1 - (t - 0.45f) / 0.8f)
            t < 1.95f -> lerp(-13f, 1.5f, ease((t - 1.25f) / 0.7f))
            t < 2.35f -> lerp(1.5f, 0f, ease((t - 1.95f) / 0.4f))
            else -> 0f
        }
        val water = when {
            t < 0.3f -> 0f
            t < 1.75f -> min(1f, (t - 0.3f) / 0.15f)
            else -> 0f
        }
        val cut = if (t > 1.25f) ((t - 1.25f) / 0.5f).coerceIn(0f, 1f) else 0f
        val splash = when {
            t < 0.5f -> 0f
            t < 1.6f -> min(1f, (t - 0.5f) / 0.1f)
            t < 1.9f -> 1f - (t - 1.6f) / 0.3f
            else -> 0f
        }
        val phase = ((t - 0.5f) / 2.2f).coerceIn(0f, 1f)
        val ripple = when {
            t < 0.5f -> 0f
            t < 1.7f -> 1f
            else -> (1f - (t - 1.7f) / 1.1f).coerceIn(0f, 1f)
        }
        val fadeCur = when {
            t < 0.8f -> 1f
            t < 1.5f -> 1f - (t - 0.8f) / 0.7f
            else -> 0f
        }
        val fadeNext = when {
            t < 1.3f -> 0f
            t < 2.2f -> (t - 1.3f) / 0.9f
            else -> 1f
        }
        return InkFrame(angle, water, cut, splash, ripple, phase, fadeCur, fadeNext, t)
    }
}

/** Layers cut from the painting and the drawing of each frame, in design space (1440 x 3088). */
class InkScene(ctx: Context) {
    companion object {
        const val DW = 1440f
        const val DH = 3088f
        const val TUBE_X = 356f; const val TUBE_Y = 1213f
        const val POST_X = 996f; const val POST_Y = 1463f
        const val STREAM_X = 264f; const val STREAM_Y = 1359f
        const val SPLASH_X = 177f; const val SPLASH_Y = 2039f
        const val PIVOT_X = 1055f; const val PIVOT_Y = 1594f
        const val LIP_X = 420f; const val LIP_Y = 1366.5f
        const val DROP_X = 317.5f; const val DROP_Y = 2109f
        const val WX = 130f; const val WY = 2120f       // widget layer position in the pond
        const val WW = 700; const val WH = 780
        private const val MW = 20; private const val MH = 24
        private const val SW_COLS = 4; private const val SW_ROWS = 24
        private val STREAM_PTS = floatArrayOf(
            420f, 1384f, 405f, 1419f, 383.8f, 1481.5f, 361.2f, 1575.2f, 346.2f, 1669f,
            336.2f, 1794f, 328.8f, 1919f, 322.5f, 2044f, 320f, 2100.2f,
        )
        // the cane, for tap detection: mouth to back end
        const val CANE_AX = 431f; const val CANE_AY = 1298f
        const val CANE_BX = 1230f; const val CANE_BY = 1700f
    }

    private fun load(ctx: Context, id: Int): Bitmap {
        val o = BitmapFactory.Options().apply { inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        return BitmapFactory.decodeResource(ctx.resources, id, o)
    }

    private val plate = load(ctx, R.drawable.jp_plate)
    private val tube = load(ctx, R.drawable.jp_tube)
    private val post = load(ctx, R.drawable.jp_post)
    private val stream = load(ctx, R.drawable.jp_stream)
    private val splashBmp = load(ctx, R.drawable.jp_splash)

    /** A rendered widget plus the soft "calm water" mask behind it. */
    inner class Slot {
        val bmp: Bitmap = Bitmap.createBitmap(WW, WH, Bitmap.Config.ARGB_8888)
        var calm: Bitmap? = null
        var key: String = ""
        var stamp: Long = Long.MIN_VALUE
    }

    var cur = Slot()
        private set
    var next = Slot()
        private set

    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val inkPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { blendMode = BlendMode.MULTIPLY }
    private val calmPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
            0f, 0f, 0f, 0f, 236f,
            0f, 0f, 0f, 0f, 229f,
            0f, 0f, 0f, 0f, 215f,
            0f, 0f, 0f, 2.2f, 0f,
        )))
    }
    private val meshVerts = FloatArray((MW + 1) * (MH + 1) * 2)
    private val streamVerts = FloatArray((SW_COLS + 1) * (SW_ROWS + 1) * 2)
    private val streamColors = IntArray((SW_COLS + 1) * (SW_ROWS + 1))
    private val ringLight = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5f }
    private val ringDark = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5f }
    private val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; strokeCap = Paint.Cap.ROUND }
    private val wRect = RectF(WX, WY, WX + WW, WY + WH)

    fun paint(slot: Slot, w: InkWidget) {
        slot.bmp.eraseColor(0)
        w.draw(Canvas(slot.bmp))
        // cheap blur: shrink twice with filtering, it is stretched back when drawn
        val a = Bitmap.createScaledBitmap(slot.bmp, WW / 10, WH / 10, true)
        val b = Bitmap.createScaledBitmap(a, WW / 24, WH / 24, true)
        a.recycle()
        slot.calm?.recycle()
        slot.calm = b
        slot.key = w.key
        slot.stamp = w.stamp()
    }

    fun swap() {
        val t = cur; cur = next; next = t
    }

    // ------------------------------------------------------------------ frame

    fun draw(c: Canvas, f: InkFrame, wobble: Float) {
        c.drawBitmap(plate, 0f, 0f, bmpPaint)
        if (f.ripple > 0f) rings(c, f.phase, f.ripple)
        drawWidget(c, cur, f.fadeCur, f.ripple, f.phase, wobble)
        if (f.fadeNext > 0f) drawWidget(c, next, f.fadeNext, f.ripple * 0.5f, f.phase, wobble)
        val lip = rotate(LIP_X, LIP_Y, f.angle)
        if (f.water > 0f) drawStream(c, lip, f.water, f.cut, f.time)
        if (f.splash > 0f) {
            bmpPaint.alpha = (255 * f.splash).toInt()
            val s = 1f + 0.04f * sin(f.time * 22f)
            c.save()
            c.scale(s, s, DROP_X, DROP_Y)
            c.drawBitmap(splashBmp, SPLASH_X, SPLASH_Y, bmpPaint)
            c.restore()
            bmpPaint.alpha = 255
        }
        c.save()
        c.rotate(f.angle, PIVOT_X, PIVOT_Y)
        c.drawBitmap(tube, TUBE_X, TUBE_Y, bmpPaint)
        c.restore()
        c.drawBitmap(post, POST_X, POST_Y, bmpPaint)
    }

    private fun rotate(x: Float, y: Float, deg: Float): Pair<Float, Float> {
        val a = Math.toRadians(deg.toDouble())
        val dx = x - PIVOT_X
        val dy = y - PIVOT_Y
        return Pair((PIVOT_X + dx * cos(a) - dy * sin(a)).toFloat(), (PIVOT_Y + dx * sin(a) + dy * cos(a)).toFloat())
    }

    private fun rings(c: Canvas, phase: Float, strength: Float) {
        for (k in 0 until 5) {
            val r = 40f + phase * 420f - k * 70f
            if (r < 20f) continue
            val fade = strength * max(0f, 1f - r / 640f)
            ringLight.color = argb((170 * fade).toInt(), 245, 241, 232)
            ringDark.color = argb((170 * fade).toInt(), 60, 50, 42)
            c.drawOval(DROP_X - r, DROP_Y - r * 0.24f, DROP_X + r, DROP_Y + r * 0.24f, ringLight)
            val r2 = r + 7f
            c.drawOval(DROP_X - r2, DROP_Y - r2 * 0.24f, DROP_X + r2, DROP_Y + r2 * 0.24f, ringDark)
        }
    }

    private fun argb(a: Int, r: Int, g: Int, b: Int) = (a.coerceIn(0, 255) shl 24) or (r shl 16) or (g shl 8) or b

    private fun drawWidget(c: Canvas, slot: Slot, fade: Float, ripple: Float, phase: Float, wobble: Float) {
        if (fade <= 0.01f || slot.key.isEmpty()) return
        // calm, lighter water behind the ink so it reads clearly
        slot.calm?.let {
            calmPaint.alpha = (255 * 0.42f * fade).toInt()
            c.drawBitmap(it, null, wRect, calmPaint)
        }
        val cx = WW / 2f
        var k = 0
        for (j in 0..MH) {
            val v = j * WH / MH.toFloat()
            val tt = v / WH
            val scale = 0.9f + 0.1f * tt
            for (i in 0..MW) {
                val u = i * WW / MW.toFloat()
                var x = cx + (u - cx) * scale
                var y = v * (0.96f + 0.04f * tt) + 12f * (1 - tt)
                x += 1.1f * sin(v / 14f + wobble * 0.9f)
                y += 0.5f * sin(u / 40f + wobble * 0.6f)
                x += WX; y += WY
                if (ripple > 0f) {
                    val dx = x - DROP_X
                    val dy = (y - DROP_Y) / 0.32f
                    val r = hypot(dx, dy) + 1e-3f
                    val amp = 22f * ripple * exp(-abs(r - 260f * phase) / 160f)
                    val d = amp * sin(r / 26f - phase * 12f)
                    x += d * dx / r
                    y += d * dy / r * 0.32f
                }
                meshVerts[k++] = x
                meshVerts[k++] = y
            }
        }
        inkPaint.alpha = (255 * fade).toInt()
        c.drawBitmapMesh(slot.bmp, MW, MH, meshVerts, 0, null, 0, inkPaint)
    }

    private fun oldCenter(y: Float): Float {
        val n = STREAM_PTS.size / 2
        if (y <= STREAM_PTS[1]) return STREAM_PTS[0]
        for (i in 0 until n - 1) {
            val y0 = STREAM_PTS[i * 2 + 1]
            val y1 = STREAM_PTS[i * 2 + 3]
            if (y <= y1) {
                val t = (y - y0) / (y1 - y0)
                return STREAM_PTS[i * 2] + (STREAM_PTS[i * 2 + 2] - STREAM_PTS[i * 2]) * t
            }
        }
        return STREAM_PTS[(n - 1) * 2]
    }

    /** The painted stream, re-flowed so it leaves the (moved) mouth and lands at the same spot in the pond. */
    private fun drawStream(c: Canvas, lip: Pair<Float, Float>, amount: Float, cut: Float, time: Float) {
        val (lx, ly) = lip
        val h = stream.height.toFloat()
        val w = stream.width.toFloat()
        var k = 0
        var ci = 0
        for (j in 0..SW_ROWS) {
            val v = j * h / SW_ROWS
            val ysrc = STREAM_Y + v
            val f = (ysrc - LIP_Y) / (DROP_Y - LIP_Y)
            val fc = f.coerceIn(0f, 1f)
            val yout = ly + f * (DROP_Y - ly)
            val cxNew = lx + (DROP_X - lx) * (1 - (1 - fc).pow(2.2f))
            val shift = cxNew - oldCenter(ysrc)
            val a = (amount * if (cut > 0f) ((f - cut) * 8f).coerceIn(0f, 1f) else 1f)
            val col = ((255 * a).toInt().coerceIn(0, 255) shl 24) or 0xFFFFFF
            for (i in 0..SW_COLS) {
                streamVerts[k++] = STREAM_X + i * w / SW_COLS + shift
                streamVerts[k++] = yout
                streamColors[ci++] = col
            }
        }
        c.drawBitmapMesh(stream, SW_COLS, SW_ROWS, streamVerts, 0, streamColors, 0, bmpPaint)
        // light dashes running down the water, so it flows
        for (n in 0 until 12) {
            val f = ((n / 12f + time * 1.4f) % 1f)
            if (f < cut + 0.02f || f > 0.97f) continue
            fun pt(q: Float): Pair<Float, Float> {
                val y = ly + q * (DROP_Y - ly)
                return Pair(lx + (DROP_X - lx) * (1 - (1 - q).pow(2.2f)), y)
            }
            val (x0, y0) = pt(f)
            val (x1, y1) = pt(min(1f, f + 0.03f))
            val o = ((n % 3) - 1) * 7f
            dash.color = argb((180 * amount).toInt(), 244, 240, 230)
            c.drawLine(x0 + o, y0, x1 + o, y1, dash)
        }
    }

    // ------------------------------------------------------------------ taps

    fun hitsCane(x: Float, y: Float): Boolean {
        if (x in POST_X..POST_X + post.width && y in POST_Y..POST_Y + post.height) return true
        val vx = CANE_BX - CANE_AX
        val vy = CANE_BY - CANE_AY
        val t = (((x - CANE_AX) * vx + (y - CANE_AY) * vy) / (vx * vx + vy * vy)).coerceIn(0f, 1f)
        return hypot(x - (CANE_AX + vx * t), y - (CANE_AY + vy * t)) < 110f
    }

    fun inWidget(x: Float, y: Float) = wRect.contains(x, y)

    fun release() {
        listOf(plate, tube, post, stream, splashBmp, cur.bmp, next.bmp).forEach { it.recycle() }
        cur.calm?.recycle(); next.calm?.recycle()
    }
}
