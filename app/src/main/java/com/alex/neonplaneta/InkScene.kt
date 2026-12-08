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
 *  - the pond is a real water surface (wave equation, see WaterSim): every impact digs a small crater whose
 *    rings, trailing ripples and interferences bend the reflections and the widget; the first wave washes
 *    the next widget in.
 */
class InkAnim(private val sameWidget: Boolean, val sim: WaterSim) {
    class Drop(var x: Float, var y: Float, var vx: Float, var vy: Float, val floor: Float, val size: Float, val light: Boolean)

    companion object {
        const val G = 12000f                // px/s^2: about 1 m = 1250 px in this painting
        const val SURFACE = InkScene.DROP_Y
        private const val KW = 640f         // water torque (deg/s^2 when full)
        private const val KB = 300f         // back-end torque
        private const val DAMP = 6f
        private const val K_OUT = 5f
        private const val PHI0 = 3f         // tilt at which water starts to spill over the lip
        private const val RESTITUTION = 0.28f
        const val TW = 0.62f                // oldest water still in the air (s)
    }

    var t = 0f; private set
    private var tilt = 0f                   // degrees, positive = mouth down
    private var omega = 0f
    var volume = 1f; private set
    private var resting = false
    private var rate = 0f
    private var jitterAmp = 0f
    private var jitterStart = -1f
    val flow: Float get() = min(1f, rate / 2.3f)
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
    val drops = ArrayList<Drop>()
    private val rnd = java.util.Random()

    // the front of the first wave, which washes in the next widget
    var revealing = false; private set
    var frontX = 0f; private set
    var frontDown = SURFACE; private set
    var frontUp = SURFACE; private set
    var revealCx = InkScene.DROP_X; private set
    var swapped = false; private set
    var swapNow = false

    val splash: Float get() = if (impact < 0) 0f else max(landFlow, tailFade)

    val done: Boolean get() = resting && (swapped || sameWidget) && drops.isEmpty() &&
        sim.calm && t - lastFlowTime > TW + 0.1f

    fun step(dtRaw: Float) {
        val dt = dtRaw.coerceIn(0f, 0.05f)
        swapNow = false
        val n = max(1, (dt / (1f / 240f)).toInt())
        val hstep = dt / n
        repeat(n) { physics(hstep) }
        t += dt
        record()
        water(dt)
        sim.step(dt)
        if (revealing) {
            frontX += WaterSim.speedX(SURFACE) * dt
            frontDown += WaterSim.speedY(frontDown) * dt
            frontUp = max(InkScene.WY - 400f, frontUp - WaterSim.speedY(frontUp) * dt)
            if (!swapped && !sameWidget && revealQ(InkScene.WX, InkScene.WY + InkScene.WH) < 0.8f &&
                revealQ(InkScene.WX + InkScene.WW, InkScene.WY + InkScene.WH) < 0.8f &&
                revealQ(InkScene.WX + InkScene.WW, InkScene.WY) < 0.8f) {
                swapped = true; swapNow = true
            }
        }
    }

    /** Normalised distance of a point from the first wave's front (1 = on the front, < 1 = already passed). */
    fun revealQ(x: Float, y: Float): Float {
        if (!revealing) return 9f
        val dx = (x - revealCx) / max(1f, frontX)
        val dy = if (y >= SURFACE) (y - SURFACE) / max(1f, frontDown - SURFACE) else (SURFACE - y) / max(1f, SURFACE - frontUp)
        return kotlin.math.sqrt(dx * dx + dy * dy) + 0.05f * sin(x * 0.021f + y * 0.013f) + 0.03f * sin(x * 0.057f - y * 0.031f)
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
            jitterAmp = min(0.3f, hit * 0.003f)
            jitterStart = t
            if (omega < 12f) { omega = 0f; resting = true }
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
            sim.impulse(landX, SURFACE, 30f, 7f)
            burst(18, 1f)
            revealing = true
            revealCx = landX
        }
        if (impact >= 0 && tailTime < 0) {
            if (landFlow > 0.06f) {
                // the falling water keeps hammering the surface, a little unevenly
                val k = dt * 60f
                sim.impulse(landX + (rnd.nextFloat() - 0.5f) * 16f, SURFACE, 16f, (0.8f + 0.6f * rnd.nextFloat()) * landFlow * k)
                var acc = dt * 40f * landFlow
                while (acc > 0f) { if (rnd.nextFloat() < acc) burst(1, 0.5f + 0.5f * landFlow); acc -= 1f }
            } else if (t > impact + 0.25f) {
                tailTime = t
                sim.impulse(landX, SURFACE, 22f, 2.4f)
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
                sim.impulse(d.x, d.floor, 6f + d.size * 0.6f, 0.25f + d.size * 0.06f)
                di.remove()
            }
        }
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

/** What keeps the painting alive between pours: birds crossing the sky now and then, a touch on the water. */
class InkAmbient {
    class Bird(var x: Float, var y: Float, val vx: Float, val size: Float, val phase: Float, val flap: Float)

    var t = 0f; private set
    val birds = ArrayList<Bird>()
    private var nextFlock = 5f
    private var nextTouch = 4f
    private val rnd = java.util.Random()

    fun step(dt: Float, sim: WaterSim) {
        t += dt
        if (t >= nextFlock && birds.isEmpty()) {
            // a small flock comes in from one side, loosely in formation, crosses and leaves
            val dir = if (rnd.nextBoolean()) 1f else -1f
            val n = 1 + rnd.nextInt(4)
            val y0 = 470f + rnd.nextFloat() * 380f
            val speed = 110f + rnd.nextFloat() * 70f
            val size = 0.75f + rnd.nextFloat() * 0.4f
            for (i in 0 until n) {
                val back = i * (55f + rnd.nextFloat() * 30f)
                birds.add(Bird(
                    if (dir > 0) -60f - back else InkScene.DW + 60f + back,
                    y0 + (i % 2) * 28f + (rnd.nextFloat() - 0.5f) * 30f + i * 10f,
                    dir * speed * (0.95f + rnd.nextFloat() * 0.1f), size * (0.9f + rnd.nextFloat() * 0.2f),
                    rnd.nextFloat() * 6.28f, 2.2f + rnd.nextFloat() * 0.8f,
                ))
            }
            nextFlock = t + 22f + rnd.nextFloat() * 38f
        }
        val it = birds.iterator()
        while (it.hasNext()) {
            val b = it.next()
            b.x += b.vx * dt
            b.y += kotlin.math.sin(t * 0.7f + b.phase) * 9f * dt
            if (b.x < -200f || b.x > InkScene.DW + 200f) it.remove()
        }
        if (sim.ambient > 0.01f && t >= nextTouch) {
            // something lightly touches the water: a tiny ring here and there
            sim.impulse(60f + rnd.nextFloat() * 820f, 2060f + rnd.nextFloat() * 820f, 6f, 0.5f + rnd.nextFloat() * 0.4f)
            nextTouch = t + 3f + rnd.nextFloat() * 6f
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
        const val TREE_X = 0f; const val TREE_Y = 610f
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
    private val tree = load(ctx, R.drawable.jp_tree)
    val sim = WaterSim()
    val ambient = InkAmbient()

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

    private val waterBmp: Bitmap = Bitmap.createBitmap(plate, 0, WaterSim.Y0.toInt(), plate.width, WaterSim.NY * WaterSim.CELL.toInt())
    private val shadeBmp: Bitmap = Bitmap.createBitmap(WaterSim.NX, WaterSim.NY, Bitmap.Config.ARGB_8888)
    private val shadeRect = RectF(0f, WaterSim.Y0, DW, WaterSim.Y0 + WaterSim.NY * WaterSim.CELL)
    private val wMW = 64
    private val wMH = 50
    private val waterVerts = FloatArray((wMW + 1) * (wMH + 1) * 2)
    private val meshColors = IntArray((MW + 1) * (MH + 1))
    private val sl = FloatArray(2)
    private val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val KR = 55f            // how strongly the waves bend what is seen through/on the water

    private val treeVerts = FloatArray(15 * 17 * 2)
    private val birdPath = android.graphics.Path()
    private val birdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6201812.toInt(); style = Paint.Style.FILL }

    /** The pine sways from its trunk (off the left edge): tips move most, needles flutter a little. */
    private fun drawTree(c: Canvas, at: Float) {
        if (at == 0f) { c.drawBitmap(tree, TREE_X, TREE_Y, bmpPaint); return }
        val w = tree.width.toFloat()
        val h = tree.height.toFloat()
        val gust = 0.7f + 0.3f * sin(0.13f * at) + 0.15f * sin(0.37f * at + 1f)
        var k = 0
        for (j in 0..16) {
            val v = j * h / 16
            for (i in 0..14) {
                val u = i * w / 14
                val reach = (u / w).pow(1.5f)
                val sway = (7f * sin(0.95f * at + v * 0.004f) * gust + 1.4f * sin(2.6f * at + u * 0.04f + v * 0.03f)) * reach
                treeVerts[k++] = TREE_X + u + sway
                treeVerts[k++] = TREE_Y + v - 0.22f * sway * reach + 0.8f * sin(1.9f * at + u * 0.05f) * reach
            }
        }
        c.drawBitmapMesh(tree, 14, 16, treeVerts, 0, null, 0, bmpPaint)
    }

    /** An ink bird: two curved wings that beat, now and then holding still to glide. */
    private fun drawBird(c: Canvas, b: InkAmbient.Bird, at: Float) {
        val L = 26f * b.size
        val glide = ((sin(at * 0.5f + b.phase) - 0.5f) * 2f).coerceIn(0f, 1f)
        val beat = sin(at * b.flap * 6.283f + b.phase) * (1f - 0.85f * glide)
        val tipY = -L * 0.12f + L * 0.5f * beat
        val p = birdPath
        p.reset()
        val dir = if (b.vx > 0) 1f else -1f
        p.moveTo(b.x - dir * L * 0.08f, b.y)
        for (s in floatArrayOf(-1f, 1f)) {
            p.moveTo(b.x, b.y)
            p.quadTo(b.x + s * L * 0.45f, b.y - L * 0.32f + tipY * 0.4f, b.x + s * L, b.y + tipY)
            p.quadTo(b.x + s * L * 0.42f, b.y - L * 0.14f + tipY * 0.45f, b.x + dir * L * 0.06f, b.y + L * 0.1f)
            p.close()
        }
        c.drawPath(p, birdPaint)
        c.drawCircle(b.x + dir * L * 0.05f, b.y + L * 0.05f, L * 0.09f, birdPaint)
    }

    fun draw(c: Canvas, a: InkAnim?, wobble: Float) {
        c.drawBitmap(plate, 0f, 0f, bmpPaint)
        val angle = a?.angle ?: 0f
        val t = a?.t ?: 0f
        val at = if (sim.ambient > 0.01f) ambient.t else 0f
        for (b in ambient.birds) drawBird(c, b, ambient.t)
        drawTree(c, at)
        val live = sim.live

        // the pond surface, bent by the waves
        if (live) {
            var k = 0
            val w = waterBmp.width.toFloat()
            val h = waterBmp.height.toFloat()
            for (j in 0..wMH) {
                val y = WaterSim.Y0 + j * h / wMH
                for (i in 0..wMW) {
                    val x = i * w / wMW
                    sim.slope(x, y, sl)
                    waterVerts[k++] = x - KR * sl[0]
                    waterVerts[k++] = y - KR * sl[1] * 0.6f
                }
            }
            c.drawBitmapMesh(waterBmp, wMW, wMH, waterVerts, 0, null, 0, bmpPaint)
        }

        // widgets: the first wave washes the next one in
        if (a != null && a.revealing && !a.swapped) {
            drawWidget(c, cur, a, sim, wobble, old = true)
            drawWidget(c, next, a, sim, wobble, old = false)
        } else {
            drawWidget(c, cur, null, sim, wobble, old = true)
        }

        // glints and shadows of the waves on top of everything in the water
        if (live) {
            sim.shade(shadeBmp)
            c.drawBitmap(shadeBmp, null, shadeRect, bmpPaint)
        }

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

    private fun argb(a: Int, r: Int, g: Int, b: Int) = (a.coerceIn(0, 255) shl 24) or (r shl 16) or (g shl 8) or b

    /** Fade of the new widget at a point: 0 before the first wave reaches it, 1 once it has passed. */
    private fun newAmount(a: InkAnim, x: Float, y: Float) = ((1.1f - a.revealQ(x, y)) / 0.3f).coerceIn(0f, 1f)

    private fun drawWidget(c: Canvas, slot: Slot, a: InkAnim?, sim: WaterSim, wobble: Float, old: Boolean) {
        if (slot.key.isEmpty()) return
        val fading = a != null
        val centre = if (a != null) newAmount(a, WX + WW / 2f, WY + WH / 2f) else 0f
        val calmFade = if (!fading) 1f else if (old) 1f - centre else centre
        slot.calm?.let {
            if (calmFade > 0.01f) {
                calmPaint.alpha = (255 * 0.62f * calmFade).toInt()
                c.drawBitmap(it, null, calmRect, calmPaint)
            }
        }
        val live = sim.live
        val cx = WW / 2f
        var k = 0
        var ci = 0
        var anyVisible = !fading
        for (j in 0..MH) {
            val v = j * WH / MH.toFloat()
            val tt = v / WH
            val scale = 0.94f + 0.06f * tt
            for (i in 0..MW) {
                val u = i * WW / MW.toFloat()
                var x = cx + (u - cx) * scale
                var y = v * (0.97f + 0.03f * tt) + 8f * (1 - tt)
                if (wobble != 0f) {          // only when "agua en movimiento" is on: still water otherwise
                    x += 0.9f * sin(v / 15f + wobble * 0.9f)
                    y += 0.4f * sin(u / 40f + wobble * 0.6f)
                }
                x += WX; y += WY
                if (fading && a != null) {
                    val n = newAmount(a, x, y)
                    val alpha = if (old) 1f - n else n
                    if (alpha > 0.01f) anyVisible = true
                    meshColors[ci++] = ((255 * alpha).toInt() shl 24) or 0xFFFFFF
                }
                if (live) {
                    sim.slope(x, y, sl)
                    x -= KR * sl[0]
                    y -= KR * sl[1] * 0.6f
                }
                meshVerts[k++] = x
                meshVerts[k++] = y
            }
        }
        if (!anyVisible) return
        inkPaint.alpha = 255
        c.drawBitmapMesh(slot.bmp, MW, MH, meshVerts, 0, if (fading) meshColors else null, 0, inkPaint)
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
                width = (22f + 36f * fl) * kotlin.math.sqrt(v0 / sp).coerceIn(0.45f, 1f) * 1.8f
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
        listOf(plate, tube, post, stream, splashBmp, tree, cur.bmp, next.bmp, waterBmp, shadeBmp).forEach { it.recycle() }
        cur.calm?.recycle(); next.calm?.recycle()
    }
}
