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
 * The pour, simulated from the real mechanism of a shishi-odoshi:
 *  - the cane is a rigid body on a pivot: the water's weight (moving towards the mouth as it tilts) fights the
 *    weight of the back end, so it tips slowly at first and then faster and faster;
 *  - water spills from the lip as a real jet (each bit of water keeps the speed it left with and falls with
 *    gravity), it comes out in one gush that dies away as the cane empties;
 *  - once empty, the heavy back end falls back by gravity and hits its stop with a dry knock and a short bounce;
 *  - every impact on the pond starts a train of rings that grows in number as it spreads, strongest near
 *    the impact; the first one washes the next widget in.
 */
class InkAnim(private val sameWidget: Boolean) {
    class Ring(val born: Float, val x: Float, val y: Float, val strength: Float, val seed: Float)
    class Drop(var x: Float, var y: Float, var vx: Float, var vy: Float, val floor: Float, val size: Float, val light: Boolean)

    companion object {
        const val G = 12000f                // px/s^2: about 1 m = 1250 px in this painting
        const val SURFACE = InkScene.DROP_Y
        private const val KW = 700f         // water torque (deg/s^2 when full)
        private const val KB = 300f         // back-end torque
        private const val DAMP = 3.5f
        private const val K_OUT = 13f
        private const val PHI0 = 3f         // tilt at which water starts to spill over the lip
        private const val RESTITUTION = 0.28f
        const val REVEAL_DONE = 700f
        const val TW = 0.62f                // oldest water still in the air (s)
        fun ringSpeed(strength: Float) = 260f + 140f * strength
    }

    var t = 0f; private set
    private var tilt = 0f                   // degrees, positive = mouth down
    private var omega = 0f
    var volume = 1f; private set
    private var resting = false
    private var rate = 0f
    private var jitterAmp = 0f
    private var jitterStart = -1f
    val flow: Float get() = min(1f, rate / 3.6f)
    /** Canvas rotation of the cane (negative = mouth down). */
    val angle: Float get() {
        val j = if (jitterStart >= 0) jitterAmp * exp(-(t - jitterStart) / 0.07f) * sin(2f * Math.PI.toFloat() * 26f * (t - jitterStart)) else 0f
        return -(tilt + j)
    }

    // history of the lip: time, x, y, vx, vy, flow
    private val hist = ArrayList<FloatArray>()
    private var lastFlowTime = -10f
    var landX = InkScene.DROP_X; private set
    var landFlow = 0f; private set
    private var impact = -1f
    private var tailTime = -1f
    private var tailFade = 0f
    private var nextPourRing = 0f
    private var dropAcc = 0f
    private var lastRing = -10f
    val rings = ArrayList<Ring>()
    val drops = ArrayList<Drop>()
    var revealRing: Ring? = null; private set
    var swapped = false; private set
    var swapNow = false
    private val rnd = java.util.Random()

    val splash: Float get() = if (impact < 0) 0f else max(landFlow, tailFade)

    val done: Boolean get() = resting && (swapped || sameWidget) && drops.isEmpty() &&
        t - lastRing > 3.0f && t - lastFlowTime > TW + 0.1f

    fun step(dtRaw: Float) {
        val dt = dtRaw.coerceIn(0f, 0.05f)
        swapNow = false
        val n = max(1, (dt / (1f / 240f)).toInt())
        val hstep = dt / n
        repeat(n) { physics(hstep) }
        t += dt
        record()
        water(dt)
        if (!swapped && !sameWidget) {
            val r = revealRing
            if (r != null && ringSpeed(r.strength) * (t - r.born) > REVEAL_DONE) { swapped = true; swapNow = true }
        }
    }

    private fun physics(h: Float) {
        rate = 0f
        if (tilt > PHI0 && volume > 0f) {
            rate = K_OUT * volume * ((tilt - PHI0) / 12f).pow(1.3f)
            volume = max(0f, volume - rate * h)
        }
        if (resting) return
        val a = KW * volume * (0.6f + tilt / 20f) - KB - DAMP * omega
        omega += a * h
        tilt += omega * h
        if (tilt < 0f && omega < 0f) {
            val hit = -omega
            tilt = 0f
            omega = RESTITUTION * hit
            jitterAmp = min(0.6f, hit * 0.006f)
            jitterStart = t
            if (omega < 12f) { omega = 0f; resting = volume < 0.05f }
        }
    }

    /** Where the lip is for a cane rotation (canvas degrees). */
    private fun lip(angleDeg: Float): Pair<Float, Float> {
        val a = Math.toRadians(angleDeg.toDouble())
        val dx = InkScene.LIP_X - InkScene.PIVOT_X
        val dy = InkScene.LIP_Y - InkScene.PIVOT_Y
        return Pair((InkScene.PIVOT_X + dx * cos(a) - dy * sin(a)).toFloat(), (InkScene.PIVOT_Y + dx * sin(a) + dy * cos(a)).toFloat())
    }

    private fun record() {
        val (lx, ly) = lip(angle)
        val f = flow
        // the water spills outwards over the lip; its speed wavers a little, like a real pour
        val vx = -(150f + 200f * f) + 18f * sin(t * 13f) + 9f * sin(t * 29f + 1f)
        val vy = 60f + 40f * f
        hist.add(floatArrayOf(t, lx, ly, vx, vy, f))
        if (f > 0.02f) lastFlowTime = t
        while (hist.size > 2 && t - hist[0][0] > 1.2f) hist.removeAt(0)
    }

    /** Interpolated lip state at time b into out[0..4] = x, y, vx, vy, flow. False if b is outside the history. */
    fun sample(b: Float, out: FloatArray): Boolean {
        if (hist.isEmpty() || b < hist[0][0] || b > t) return false
        var lo = 0
        var hi = hist.size - 1
        while (hi - lo > 1) {
            val mid = (lo + hi) / 2
            if (hist[mid][0] <= b) lo = mid else hi = mid
        }
        val p = hist[lo]
        val q = hist[hi]
        val k = if (q[0] > p[0]) ((b - p[0]) / (q[0] - p[0])).coerceIn(0f, 1f) else 0f
        for (i in 0 until 5) out[i] = p[i + 1] + (q[i + 1] - p[i + 1]) * k
        return true
    }

    private val tmp = FloatArray(5)

    private fun fallTime(ly: Float, vy: Float): Float {
        val d = max(0f, SURFACE - ly)
        return (-vy + kotlin.math.sqrt(vy * vy + 2f * G * d)) / G
    }

    private fun water(dt: Float) {
        // the water landing right now left the lip one fall-time ago
        val last = hist.last()
        var a = fallTime(last[2], last[4])
        if (sample(t - a, tmp)) {
            a = fallTime(tmp[1], tmp[3])
            if (sample(t - a, tmp)) {
                landFlow = tmp[4]
                landX = tmp[0] + tmp[2] * a
            }
        } else landFlow = 0f

        if (impact < 0 && landFlow > 0.08f) {
            impact = t
            val r = addRing(landX, 1f)
            revealRing = r
            burst(18, 1f)
            nextPourRing = t + 0.08f
        }
        if (impact >= 0 && tailTime < 0) {
            if (landFlow > 0.06f) {
                if (t >= nextPourRing) {
                    addRing(landX + (rnd.nextFloat() - 0.5f) * 18f, (0.3f + 0.3f * rnd.nextFloat()) * landFlow)
                    nextPourRing = t + 0.05f + rnd.nextFloat() * 0.12f
                }
                dropAcc += dt * 40f * landFlow
                while (dropAcc > 1f) { dropAcc -= 1f; burst(1, 0.5f + 0.5f * landFlow) }
            } else if (t > impact + 0.25f) {
                tailTime = t
                addRing(landX, 0.45f)
                burst(8, 0.6f)
                tailFade = 0.6f
            }
        }
        if (tailTime >= 0) tailFade = max(0f, 0.6f - (t - tailTime) / 0.35f)

        val di = drops.iterator()
        while (di.hasNext()) {
            val d = di.next()
            d.vy += G * dt
            d.x += d.vx * dt
            d.y += d.vy * dt
            if (d.vy > 0 && d.y > d.floor) {
                if (d.size > 5f) addRing(d.x, 0.14f, d.floor)
                di.remove()
            }
        }
        rings.removeAll { t - it.born > 4.5f }
    }

    private fun addRing(x: Float, strength: Float, y: Float = SURFACE): Ring {
        val r = Ring(t, x, y, strength, rnd.nextFloat() * 6f)
        rings.add(r)
        lastRing = t
        return r
    }

    private fun burst(n: Int, power: Float) {
        repeat(n) {
            drops.add(Drop(
                landX + (rnd.nextFloat() - 0.5f) * 30f, SURFACE - 4f,
                (rnd.nextFloat() - 0.5f) * 800f * power, -(500f + rnd.nextFloat() * 800f) * power,
                SURFACE + rnd.nextFloat() * 26f, 3f + rnd.nextFloat() * 6f, rnd.nextFloat() < 0.65f,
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
        private const val SW_COLS = 4; private const val SW_ROWS = 48
        private const val TILE_P = 370f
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
    private val stream = load(ctx, R.drawable.jp_stream_tile)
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

        if (a != null) drawStream(c, a)
        if (a != null && a.splash > 0.02f) {
            val sp = a.splash
            val sx = a.landX - DROP_X
            bmpPaint.alpha = (255 * min(1f, sp * 1.3f)).toInt()
            c.save()
            c.translate(sx, 0f)
            c.scale(0.8f + 0.25f * sp + 0.05f * sin(t * 23f), 0.45f + 0.65f * sp + 0.1f * sin(t * 37f), DROP_X, DROP_Y + 20f)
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
        val R = (InkAnim.ringSpeed(r.strength) * age + 6f) * grow
        p.reset()
        val n = 64
        for (i in 0..n) {
            val (x, y) = ringPoint(r, R, (i / n.toFloat()) * 2f * Math.PI.toFloat(), age * 2f)
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
    }

    private val ringTmp = android.graphics.Path()

    /** A ring train: the leading crest plus more crests behind it as it spreads, strongest near the impact. */
    private fun drawRing(c: Canvas, r: InkAnim.Ring, t: Float) {
        val age = t - r.born
        if (age < 0f) return
        val r0 = InkAnim.ringSpeed(r.strength) * age + 6f
        val base = r.strength * exp(-age / 1.0f) / (1f + r0 / 350f)
        if (base < 0.015f) return
        val n = min(5, 1 + (age * 6f).toInt())
        val sp = 14f + 12f * age
        for (i in 0 until n) {
            val R = r0 - i * sp
            if (R < 3f) continue
            val amp = base * (0.45f + 0.55f * (i + 1) / n)
            ringPathR(ringTmp, r, R, age)
            ringLight.strokeWidth = 1.8f + 3.2f * amp
            ringLight.color = argb((235 * amp).toInt(), 246, 242, 233)
            c.drawPath(ringTmp, ringLight)
            ringPathR(ringTmp, r, R + sp * 0.35f, age)
            ringDark.strokeWidth = 1.5f + 2.6f * amp
            ringDark.color = argb((170 * amp).toInt(), 58, 48, 40)
            c.drawPath(ringTmp, ringDark)
        }
    }

    private fun ringPathR(p: android.graphics.Path, r: InkAnim.Ring, R: Float, age: Float) {
        p.reset()
        val n = 56
        for (i in 0..n) {
            val (x, y) = ringPoint(r, R, (i / n.toFloat()) * 2f * Math.PI.toFloat(), age * 2f)
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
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
                    if (r.strength < 0.12f) continue
                    val age = t - r.born
                    val r0 = InkAnim.ringSpeed(r.strength) * age + 6f
                    val amp = 16f * r.strength * exp(-age / 1.0f) / (1f + r0 / 350f)
                    if (amp < 0.3f) continue
                    val dx = x - r.x
                    val dy = y - r.y
                    // distance on the water plane (undo the perspective)
                    val Z = if (dy > 0) dy / (persK + dy / persD) else dy / persK
                    val X = dx * (1f - Z.coerceAtMost(persD * 0.8f) / persD)
                    val d = hypot(X, Z) + 1e-3f
                    val nCr = min(5, 1 + (age * 6f).toInt())
                    val sp = 14f + 12f * age
                    val behind = r0 - d
                    if (behind < -sp || behind > nCr * sp + sp) continue
                    val env = ((behind + sp) / sp).coerceIn(0f, 1f) * ((nCr * sp + sp - behind) / sp).coerceIn(0f, 1f)
                    val wave = amp * env * sin(2f * Math.PI.toFloat() * behind / sp)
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

    private val smp = FloatArray(5)

    /**
     * The jet: every row of the (flowing) texture is a bit of water that left the lip at some moment and has
     * been falling since, so the jet bends with the cane, thins as it speeds up and its tail drops away.
     */
    private fun drawStream(c: Canvas, a: InkAnim) {
        val t = a.t
        val h2 = stream.height.toFloat()            // two periods of the tile
        val w = stream.width.toFloat()
        val k = TILE_P / InkAnim.TW                   // texture px per second of water age
        val phase = TILE_P - ((t * k) % TILE_P)
        var any = false
        var vi = 0
        var ci = 0
        for (j in 0..SW_ROWS) {
            val v = j * h2 / SW_ROWS
            var age = (v - phase) / k
            var alpha = 1f
            if (age < 0f || age > InkAnim.TW) alpha = 0f
            age = age.coerceIn(0f, InkAnim.TW)
            var x = 0f; var y = 0f; var tx = 0f; var ty = 1f; var width = 1f
            if (a.sample(t - age, smp)) {
                val fl = smp[4]
                if (fl < 0.02f) alpha = 0f
                x = smp[0] + smp[2] * age
                y = smp[1] + smp[3] * age + 0.5f * InkAnim.G * age * age
                val vx = smp[2]
                val vy = smp[3] + InkAnim.G * age
                val sp = hypot(vx, vy)
                tx = vx / sp; ty = vy / sp
                val v0 = max(80f, hypot(smp[2], smp[3]))
                width = (18f + 30f * fl) * kotlin.math.sqrt(v0 / sp).coerceIn(0.45f, 1f) * 1.8f
                if (y > InkAnim.SURFACE + 6f) { alpha = 0f; y = InkAnim.SURFACE + 6f }
                alpha *= (0.7f + 0.3f * fl)
            } else alpha = 0f
            if (alpha > 0f) any = true
            val nx = -ty
            val ny = tx
            val col = ((255 * alpha.coerceIn(0f, 1f)).toInt() shl 24) or 0xFFFFFF
            for (i in 0..SW_COLS) {
                val o = (i / SW_COLS.toFloat() - 0.5f) * width
                streamVerts[vi++] = x + nx * o
                streamVerts[vi++] = y + ny * o
                streamColors[ci++] = col
            }
        }
        if (any) c.drawBitmapMesh(stream, SW_COLS, SW_ROWS, streamVerts, 0, streamColors, 0, bmpPaint)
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
