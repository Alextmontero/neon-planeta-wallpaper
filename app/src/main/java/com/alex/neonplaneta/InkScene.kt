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

/**
 * The pour, simulated rather than keyframed: the cane is a damped spring (heavy dip, springy return),
 * the water falls with gravity and its tail detaches, drops fly out of the splash and every impact
 * starts a ring that spreads over the water in perspective. The first ring washes in the next widget.
 */
class InkAnim(private val sameWidget: Boolean) {
    class Ring(val born: Float, val x: Float, val y: Float, val strength: Float, val seed: Float, val scale: Float)
    class Drop(var x: Float, var y: Float, var vx: Float, var vy: Float, val floor: Float, val size: Float, val light: Boolean)

    var t = 0f; private set
    var angle = 0f; private set
    private var vel = 0f
    private var returning = false
    var flowStart = -1f; private set
    var flowStop = -1f; private set
    private var impact = -1f
    private var tailImpact = -1f
    private var lastRing = 0f
    private var dropAcc = 0f
    val rings = ArrayList<Ring>()
    val drops = ArrayList<Drop>()
    var revealRing: Ring? = null; private set
    var swapped = false; private set
    var swapNow = false            // set for one step when the new widget has fully washed in
    private val rnd = java.util.Random()

    companion object {
        const val G_FALL = 15.4f          // stream: fraction of the fall per s^2 (about 0.36 s to reach the pond)
        const val DROP_G = 2400f
        const val REVEAL_DONE = 700f
        fun ringRadius(age: Float, scale: Float) = (20f + 760f * (1f - exp(-age / 0.75f))) * scale
    }

    val headF: Float get() = if (flowStart < 0) 0f else min(1f, 0.5f * G_FALL * (t - flowStart) * (t - flowStart))
    val tailF: Float get() = if (flowStop < 0) 0f else min(1f, 0.5f * G_FALL * (t - flowStop) * (t - flowStop))
    /** 0..1 thickness of the stream. */
    val flow: Float get() {
        if (flowStart < 0) return 0f
        val up = ((t - flowStart) / 0.14f).coerceIn(0f, 1f)
        val down = if (flowStop < 0) 1f else (1f - (t - flowStop) / 0.25f).coerceIn(0.25f, 1f)
        return up * down
    }
    val waterVisible: Boolean get() = flowStart >= 0 && tailF < 1f
    val splash: Float get() = when {
        impact < 0 -> 0f
        tailImpact >= 0 -> (1f - (t - tailImpact) / 0.35f).coerceIn(0f, 1f) * 0.8f
        else -> (0.6f + 0.4f * flow) * ((t - impact) / 0.08f).coerceIn(0f, 1f)
    }

    val done: Boolean get() = (swapped || sameWidget) && returning && abs(angle) < 0.08f && abs(vel) < 0.3f &&
        drops.isEmpty() && rings.all { t - it.born > 3.0f } && tailF >= 1f

    fun step(dtRaw: Float) {
        val dt = dtRaw.coerceIn(0f, 0.05f)
        t += dt
        swapNow = false
        // --- the cane: a heavy, softly damped dip; a springy return that bounces and settles
        if (!returning && t > 1.2f) returning = true
        val (target, k, c) = when {
            !returning -> Triple(-15f + if (flowStart >= 0) 0.7f * sin(t * 7f) else 0f, 40f, 9f)
            else -> Triple(0f, 120f, 9.5f)
        }
        val acc = k * (target - angle) - c * vel
        vel += acc * dt
        angle += vel * dt

        // --- water
        if (flowStart < 0 && angle < -7f) flowStart = t
        if (flowStart >= 0 && flowStop < 0 && returning && angle > -8f) flowStop = t
        if (impact < 0 && flowStart >= 0 && headF >= 1f) {
            impact = t
            val r = Ring(t, InkScene.DROP_X, InkScene.DROP_Y, 1f, rnd.nextFloat() * 6f, 1f)
            rings.add(r); revealRing = r; lastRing = t
            burst(16, 1f)
        }
        if (impact >= 0 && tailImpact < 0 && flowStop >= 0 && tailF >= 1f) {
            tailImpact = t
            rings.add(Ring(t, InkScene.DROP_X + 6f, InkScene.DROP_Y, 0.6f, rnd.nextFloat() * 6f, 0.8f))
            burst(8, 0.6f)
        }
        val pouring = impact >= 0 && tailImpact < 0
        if (pouring && t - lastRing > 0.17f) {
            lastRing = t
            rings.add(Ring(t, InkScene.DROP_X + (rnd.nextFloat() - 0.5f) * 14f, InkScene.DROP_Y, 0.35f * flow, rnd.nextFloat() * 6f, 0.55f))
        }
        if (pouring) {
            dropAcc += dt * 34f * flow
            while (dropAcc > 1f) { dropAcc -= 1f; burst(1, 0.7f) }
        }
        val di = drops.iterator()
        while (di.hasNext()) {
            val d = di.next()
            d.vy += DROP_G * dt
            d.x += d.vx * dt
            d.y += d.vy * dt
            if (d.vy > 0 && d.y > d.floor) {
                if (d.size > 5f) rings.add(Ring(t, d.x, d.floor, 0.18f, rnd.nextFloat() * 6f, 0.22f))
                di.remove()
            }
        }
        rings.removeAll { t - it.born > 4f }

        // --- the first ring washes the new widget in
        if (!swapped && !sameWidget) {
            val r = revealRing
            if (r != null && ringRadius(t - r.born, r.scale) > REVEAL_DONE) { swapped = true; swapNow = true }
        }
    }

    private fun burst(n: Int, power: Float) {
        repeat(n) {
            val floor = InkScene.DROP_Y + rnd.nextFloat() * 30f
            drops.add(Drop(
                InkScene.DROP_X + (rnd.nextFloat() - 0.5f) * 30f, InkScene.DROP_Y - 4f,
                (rnd.nextFloat() - 0.5f) * 520f * power, -(250f + rnd.nextFloat() * 520f) * power,
                floor, 3f + rnd.nextFloat() * 6f, rnd.nextBoolean(),
            ))
        }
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
            0f, 0f, 0f, 3.2f, 0f,
        )))
    }
    private val meshVerts = FloatArray((MW + 1) * (MH + 1) * 2)
    private val streamVerts = FloatArray((SW_COLS + 1) * (SW_ROWS + 1) * 2)
    private val streamColors = IntArray((SW_COLS + 1) * (SW_ROWS + 1))
    private val ringLight = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5f }
    private val ringDark = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5f }
    private val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; strokeCap = Paint.Cap.ROUND }
    private val wRect = RectF(WX, WY, WX + WW, WY + WH)
    private val calmRect = RectF(WX - 40f, WY - 30f, WX + WW + 40f, WY + WH + 40f)

    fun paint(slot: Slot, w: InkWidget) {
        slot.bmp.eraseColor(0)
        w.draw(Canvas(slot.bmp))
        // cheap blur: shrink twice with filtering, it is stretched back when drawn
        val a = Bitmap.createScaledBitmap(slot.bmp, WW / 10, WH / 10, true)
        val b = Bitmap.createScaledBitmap(a, WW / 30, WH / 30, true)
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

    private val clip = android.graphics.Path()

    fun draw(c: Canvas, a: InkAnim?, wobble: Float) {
        c.drawBitmap(plate, 0f, 0f, bmpPaint)
        val angle = a?.angle ?: 0f
        val t = a?.t ?: 0f
        val rings = a?.rings ?: emptyList()

        // widgets: the old one outside the spreading ring, the new one inside it
        val reveal = a?.revealRing
        if (a != null && reveal != null && !a.swapped) {
            ringPath(clip, reveal, t, 1.0f)
            c.save(); c.clipOutPath(clip)
            drawWidget(c, cur, 1f, rings, t, wobble)
            c.restore()
            c.save(); c.clipPath(clip)
            drawWidget(c, next, 1f, rings, t, wobble)
            c.restore()
        } else {
            drawWidget(c, cur, 1f, rings, t, wobble)
        }
        for (r in rings) drawRing(c, r, t)

        val lip = rotate(LIP_X, LIP_Y, angle)
        if (a != null && a.waterVisible) drawStream(c, lip, a)
        if (a != null && a.splash > 0f) {
            val sp = a.splash
            bmpPaint.alpha = (255 * min(1f, sp * 1.2f)).toInt()
            c.save()
            c.scale(1f + 0.05f * sin(t * 23f), 0.65f + 0.5f * sp + 0.08f * sin(t * 31f), DROP_X, DROP_Y + 20f)
            c.drawBitmap(splashBmp, SPLASH_X, SPLASH_Y, bmpPaint)
            c.restore()
            bmpPaint.alpha = 255
        }
        if (a != null) for (d in a.drops) {
            dropPaint.color = if (d.light) 0xE6F2EEE4.toInt() else 0xCC4A4036.toInt()
            c.drawOval(d.x - d.size * 0.5f, d.y - d.size * 0.7f, d.x + d.size * 0.5f, d.y + d.size * 0.7f, dropPaint)
        }
        c.save()
        c.rotate(angle, PIVOT_X, PIVOT_Y)
        c.drawBitmap(tube, TUBE_X, TUBE_Y, bmpPaint)
        c.restore()
        c.drawBitmap(post, POST_X, POST_Y, bmpPaint)
    }

    private val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun rotate(x: Float, y: Float, deg: Float): Pair<Float, Float> {
        val a = Math.toRadians(deg.toDouble())
        val dx = x - PIVOT_X
        val dy = y - PIVOT_Y
        return Pair((PIVOT_X + dx * cos(a) - dy * sin(a)).toFloat(), (PIVOT_Y + dx * sin(a) + dy * cos(a)).toFloat())
    }

    // water plane in perspective: Z grows towards the viewer, nearer parts look bigger and lower
    private val persD = 900f
    private val persK = 0.3f

    private fun ringPoint(r: InkAnim.Ring, R: Float, th: Float, wob: Float): Pair<Float, Float> {
        val rr = R * (1f + 0.035f * sin(3 * th + r.seed) + 0.02f * sin(7 * th + r.seed * 2 + wob))
        val X = rr * cos(th)
        val Z = (rr * sin(th)).coerceAtMost(persD * 0.8f)
        val s = 1f / (1f - Z / persD)
        return Pair(r.x + X * s, r.y + Z * persK * s)
    }

    private fun ringPath(p: android.graphics.Path, r: InkAnim.Ring, t: Float, grow: Float) {
        val age = t - r.born
        val R = InkAnim.ringRadius(age, r.scale) * grow
        p.reset()
        val n = 64
        for (i in 0..n) {
            val (x, y) = ringPoint(r, R, (i / n.toFloat()) * 2f * Math.PI.toFloat(), age * 2f)
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
    }

    private val ringTmp = android.graphics.Path()

    private fun drawRing(c: Canvas, r: InkAnim.Ring, t: Float) {
        val age = t - r.born
        if (age < 0f) return
        val R = InkAnim.ringRadius(age, r.scale)
        val fade = r.strength * exp(-age / 1.25f) * (1f - R / 900f).coerceIn(0f, 1f)
        if (fade < 0.02f) return
        ringPath(ringTmp, r, t, 1f)
        ringLight.strokeWidth = 2.5f + 3.5f * fade
        ringLight.color = argb((200 * fade).toInt(), 246, 242, 233)
        c.drawPath(ringTmp, ringLight)
        ringPath(ringTmp, r, t, 1.03f)
        ringDark.strokeWidth = 2f + 3f * fade
        ringDark.color = argb((150 * fade).toInt(), 58, 48, 40)
        c.drawPath(ringTmp, ringDark)
    }

    private fun argb(a: Int, r: Int, g: Int, b: Int) = (a.coerceIn(0, 255) shl 24) or (r shl 16) or (g shl 8) or b

    private fun drawWidget(c: Canvas, slot: Slot, fade: Float, rings: List<InkAnim.Ring>, t: Float, wobble: Float) {
        if (fade <= 0.01f || slot.key.isEmpty()) return
        slot.calm?.let {
            calmPaint.alpha = (255 * 0.62f * fade).toInt()
            c.drawBitmap(it, null, calmRect, calmPaint)
        }
        val cx = WW / 2f
        var k = 0
        for (j in 0..MH) {
            val v = j * WH / MH.toFloat()
            val tt = v / WH
            val scale = 0.94f + 0.06f * tt
            for (i in 0..MW) {
                val u = i * WW / MW.toFloat()
                var x = cx + (u - cx) * scale
                var y = v * (0.97f + 0.03f * tt) + 8f * (1 - tt)
                x += 0.9f * sin(v / 15f + wobble * 0.9f)
                y += 0.4f * sin(u / 40f + wobble * 0.6f)
                x += WX; y += WY
                for (r in rings) {
                    val age = t - r.born
                    val amp = 20f * r.strength * exp(-age / 1.1f)
                    if (amp < 0.3f) continue
                    val dx = x - r.x
                    val dy = y - r.y
                    // distance on the water plane (undo the perspective)
                    val Z = if (dy > 0) dy / (persK + dy / persD) else dy / persK
                    val X = dx * (1f - Z.coerceAtMost(persD * 0.8f) / persD)
                    val d = hypot(X, Z) + 1e-3f
                    val R = InkAnim.ringRadius(age, r.scale)
                    val q = (d - R) / 48f
                    val wave = amp * exp(-q * q) * sin((d - R) / 13f)
                    val len = hypot(dx, dy) + 1e-3f
                    x += wave * dx / len
                    y += wave * dy / len * 0.6f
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
                val tq = (y - y0) / (y1 - y0)
                return STREAM_PTS[i * 2] + (STREAM_PTS[i * 2 + 2] - STREAM_PTS[i * 2]) * tq
            }
        }
        return STREAM_PTS[(n - 1) * 2]
    }

    /** The painted stream: it falls with gravity from the moved mouth, sways, thins, and its tail drops away. */
    private fun drawStream(c: Canvas, lip: Pair<Float, Float>, a: InkAnim) {
        val (lx, ly) = lip
        val h = stream.height.toFloat()
        val w = stream.width.toFloat()
        val head = a.headF
        val tail = a.tailF
        val thick = 0.45f + 0.55f * a.flow
        val t = a.t
        var k = 0
        var ci = 0
        for (j in 0..SW_ROWS) {
            val v = j * h / SW_ROWS
            val ysrc = STREAM_Y + v
            val f = (ysrc - LIP_Y) / (DROP_Y - LIP_Y)
            val fc = f.coerceIn(0f, 1f)
            val yout = ly + f * (DROP_Y - ly)
            val sway = (5f * sin(fc * 9f - t * 14f) + 2.5f * sin(fc * 23f - t * 25f)) * fc
            val cxNew = lx + (DROP_X - lx) * (1 - (1 - fc).pow(2.2f)) + sway
            val oc = oldCenter(ysrc)
            val headA = ((head - f) / 0.05f + 1f).coerceIn(0f, 1f)
            val tailA = if (a.flowStop >= 0) ((f - tail) / 0.05f).coerceIn(0f, 1f) else 1f
            val alpha = (headA * tailA * (0.75f + 0.25f * a.flow)).coerceIn(0f, 1f)
            val col = ((255 * alpha).toInt() shl 24) or 0xFFFFFF
            for (i in 0..SW_COLS) {
                val sx = STREAM_X + i * w / SW_COLS
                streamVerts[k++] = cxNew + (sx - oc) * thick
                streamVerts[k++] = yout
                streamColors[ci++] = col
            }
        }
        c.drawBitmapMesh(stream, SW_COLS, SW_ROWS, streamVerts, 0, streamColors, 0, bmpPaint)
        // light dashes running down the water
        fun pt(q: Float): Pair<Float, Float> {
            val sway = (5f * sin(q * 9f - t * 14f) + 2.5f * sin(q * 23f - t * 25f)) * q
            return Pair(lx + (DROP_X - lx) * (1 - (1 - q).pow(2.2f)) + sway, ly + q * (DROP_Y - ly))
        }
        for (n in 0 until 14) {
            val f = ((n / 14f + t * 1.5f) % 1f)
            val lo = if (a.flowStop >= 0) tail else 0f
            if (f < lo + 0.02f || f > min(head, 0.97f)) continue
            val (x0, y0) = pt(f)
            val (x1, y1) = pt(min(1f, f + 0.035f))
            val o = ((n % 3) - 1) * 6f * thick
            dash.strokeWidth = 3f + 2f * a.flow
            dash.color = argb((170 * a.flow).toInt(), 244, 240, 230)
            c.drawLine(x0 + o, y0, x1 + o, y1, dash)
        }
        // the falling head and the detached tail end in a few loose drops
        if (head < 1f) {
            val (hx, hy) = pt(head)
            dropPaint.color = 0xCCF2EEE4.toInt()
            c.drawOval(hx - 9f, hy - 5f, hx + 9f, hy + 12f, dropPaint)
        }
        if (a.flowStop >= 0 && tail < 1f) {
            val (tx, ty) = pt(tail)
            dropPaint.color = 0xB3F2EEE4.toInt()
            c.drawOval(tx - 5f, ty - 10f, tx + 5f, ty + 4f, dropPaint)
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
