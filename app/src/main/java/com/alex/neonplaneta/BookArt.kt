package com.alex.neonplaneta

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * A piece of card that stands on the book. [d]: how far from the spine it is glued, in pages of 2.0 x 1.6 (the far
 * page, or the near one if [near]); [x], [z], [w], [h]: what it covers in its own plane; [move]: how it lives.
 */
class Cut(val d: Float, val x: Float, val w: Float, val h: Float, val z: Float = 0f, val move: Int = STAND, val near: Boolean = false, val glow: Boolean = false, val den: Float = 600f, val band: Int = 0) {
    companion object { const val STAND = 0; const val SWING = 1; const val TURN = 2; const val DRIFT = 3; const val BOB = 4; const val WAVE = 5; const val BEAT = 6 }
    /** Where it is painted in the sheet, in pixels. */
    var ax = 0f; var ay = 0f; var aw = 0f; var ah = 0f
}

/** The cut-outs of one spread and their places in the sheet: near page, far page and, below, the pieces. */
class Spread(val name: String, vararg c: Cut) {
    val cuts = c.toList()
    /** How much smaller than asked they had to be painted to fit. */
    val fit: Float
    init { var k = 1f; while (!pack(k)) k *= 0.97f; fit = k }
    private fun pack(k: Float): Boolean {
        // each piece goes as high up as it fits, the widest first; the far page leaves a corner free
        val cell = 8; val sky = FloatArray(W / cell) { if (it * cell < FAR_W) TOP else NEAR_H }
        for (q in cuts.sortedWith(compareByDescending<Cut> { if (it.w * it.den > 700f) 1 else 0 }.thenByDescending { it.h * it.den })) {
            q.aw = q.w * q.den * k; q.ah = q.h * q.den * k
            val n = kotlin.math.ceil((q.aw + 14f) / cell).toInt(); var at = -1; var best = 1e9f
            for (x in 0..sky.size - n) { var y = 0f; for (i in 0 until n) y = max(y, sky[x + i]); if (y < best) { best = y; at = x } }
            if (at < 0 || best + q.ah + 14f > H) return false
            q.ax = at * cell + 7f; q.ay = best + 7f; for (i in 0 until n) sky[at + i] = best + q.ah + 14f
        }
        return true
    }
    companion object {
        const val W = 1440; const val H = 2304
        const val NEAR_H = 820f; const val FAR_W = 720f; const val FAR_H = 300f; const val TOP = 820f + 300f
    }
}

/** Paper, scissors and glue. Everything is measured in thousandths of a page unit: x from -1000 to 1000, up is -y. */
class Paper(val c: Canvas) {
    companion object {
        lateinit var title: Typeface; lateinit var bold: Typeface; lateinit var medium: Typeface
        const val INK = 0xFF2E2A33.toInt(); const val SOFT = 0xFF5C5058.toInt(); const val RED = 0xFFC2402F.toInt()
        const val CREAM = 0xFFF7EEDC.toInt()
        fun tone(col: Int, k: Float): Int = if (k < 1f) Color.rgb((Color.red(col) * k).toInt(), (Color.green(col) * k).toInt(), (Color.blue(col) * k).toInt())
            else { val q = k - 1f; Color.rgb((Color.red(col) + (255 - Color.red(col)) * q).toInt(), (Color.green(col) + (255 - Color.green(col)) * q).toInt(), (Color.blue(col) + (255 - Color.blue(col)) * q).toInt()) }
        fun mix(a: Int, b: Int, k: Float) = Color.rgb((Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt())
    }
    private val f = Paint(Paint.ANTI_ALIAS_FLAG)
    private val over = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    private val out = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)

    fun path(b: Path.() -> Unit) = Path().apply(b)
    fun circle(x: Float, y: Float, r: Float) = path { addCircle(x, y, r, Path.Direction.CW) }
    fun box(x0: Float, y0: Float, x1: Float, y1: Float, r: Float = 0f) = path { if (r > 0) addRoundRect(RectF(x0, y0, x1, y1), r, r, Path.Direction.CW) else addRect(RectF(x0, y0, x1, y1), Path.Direction.CW) }
    fun poly(vararg v: Float) = path { moveTo(v[0], v[1]); for (i in 2 until v.size step 2) lineTo(v[i], v[i + 1]); close() }
    /** The outline of a row of hills between [x0] and [x1], down to the ground. */
    fun hills(x0: Float, x1: Float, y: (Float) -> Float) = path { moveTo(x0, 20f); var x = x0; while (x < x1) { lineTo(x, -y(x)); x += 12f }; lineTo(x1, -y(x1)); lineTo(x1, 20f); close() }

    fun flat(p: Path, col: Int) { f.reset2(); f.color = col; c.drawPath(p, f) }
    private fun Paint.reset2() { shader = null; xfermode = null; style = Paint.Style.FILL; strokeWidth = 0f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    /** One more piece glued on top: it throws a soft little shadow on what is under it, and shows a light edge. */
    fun glue(p: Path, col: Int, lift: Float = 1f) {
        f.reset2(); f.xfermode = over; f.color = 0x17000000; f.style = Paint.Style.FILL_AND_STROKE
        for (i in 1..4) { f.strokeWidth = i * 5f * lift; c.save(); c.translate(3.5f * lift, 5.5f * lift); c.drawPath(p, f); c.restore() }
        f.reset2(); f.color = tone(col, 1.28f); c.save(); c.translate(-2.2f, -2.6f); c.drawPath(p, f); c.restore()
        f.color = col; c.drawPath(p, f)
    }
    /** Colour that darkens towards the ground, as if it had been brushed. */
    fun wash(p: Path, y0: Float, y1: Float, a: Int, b: Int) { f.reset2(); f.xfermode = over; f.color = Color.WHITE; f.shader = LinearGradient(0f, y0, 0f, y1, a, b, Shader.TileMode.CLAMP); c.drawPath(p, f); f.reset2() }
    fun hole(p: Path) { f.reset2(); f.xfermode = out; f.color = Color.BLACK; c.drawPath(p, f); f.reset2() }
    fun line(p: Path, w: Float, col: Int, only: Boolean = false) { f.reset2(); if (only) f.xfermode = over; f.style = Paint.Style.STROKE; f.strokeWidth = w; f.color = col; c.drawPath(p, f); f.reset2() }
    fun line(x0: Float, y0: Float, x1: Float, y1: Float, w: Float, col: Int) = line(path { moveTo(x0, y0); lineTo(x1, y1) }, w, col)
    fun picture(b: Bitmap, r: RectF) { f.reset2(); f.color = Color.WHITE; val k = min(b.width, b.height); c.drawBitmap(b, android.graphics.Rect((b.width - k) / 2, (b.height - k) / 2, (b.width + k) / 2, (b.height + k) / 2), r, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)) }

    // ---- words
    fun pen(t: Typeface, size: Float, col: Int = INK) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = t; textSize = size; color = col }
    fun fit(s: String, p: TextPaint, room: Float, least: Float): String {
        val m = p.measureText(s); if (m > room) p.textSize = max(least, p.textSize * room / m * 0.995f)
        if (p.measureText(s) <= room) return s
        var n = s.length; while (n > 1 && p.measureText(s, 0, n) + p.measureText("…") > room) n--
        return s.substring(0, n).trimEnd() + "…"
    }
    fun words(s: String, p: TextPaint, room: Float): List<String> {
        if (p.measureText(s) <= room) return listOf(s)
        var cut = 0; for (i in s.indices) if (s[i] == ' ' && p.measureText(s, 0, i) <= room) cut = i
        return if (cut == 0) listOf(fit(s, p, room, p.textSize)) else listOf(s.substring(0, cut), fit(s.substring(cut + 1), p, room, p.textSize))
    }
    /** Printed words. The page is seen at a slant, so they are set a little taller than usual. */
    fun text(s: String, x: Float, y: Float, t: Typeface, size: Float, col: Int = INK, align: Paint.Align = Paint.Align.LEFT, room: Float = 1780f, least: Float = size * 0.72f, tall: Float = 1.2f): Float {
        val p = pen(t, size, col); val q = fit(s, p, room, least); val w = p.measureText(q)
        c.save(); c.translate(when (align) { Paint.Align.LEFT -> x; Paint.Align.RIGHT -> x - w; else -> x - w / 2 }, y); c.scale(1f, tall); c.drawText(q, 0f, 0f, p); c.restore(); return w
    }
    /** Letters cut out of card, with a white border that holds them together. */
    fun letters(s: String, cx: Float, base: Float, size: Float, col: Int, rim: Float = 26f, tall: Float = 1.12f) {
        val p = pen(title, size, Color.WHITE); val w = p.measureText(s)
        c.save(); c.translate(cx - w / 2, base); c.scale(1f, tall)
        p.style = Paint.Style.FILL_AND_STROKE; p.strokeWidth = rim; p.strokeJoin = Paint.Join.ROUND; p.color = CREAM; c.drawText(s, 0f, 0f, p)
        p.style = Paint.Style.FILL; p.strokeWidth = 0f; p.color = 0x2A000000; for (i in 1..3) c.drawText(s, i * 1.7f, i * 2.6f, p)
        p.color = tone(col, 1.25f); c.drawText(s, -2f, -2.4f, p); p.color = col; c.drawText(s, 0f, 0f, p); c.restore()
    }

    // ---- things
    fun cloud(cx: Float, cy: Float, s: Float): Path = path {
        addRoundRect(RectF(cx - s, cy - s * 0.30f, cx + s, cy + s * 0.16f), s * 0.22f, s * 0.22f, Path.Direction.CW)
        op(circle(cx - s * 0.42f, cy - s * 0.30f, s * 0.36f), Path.Op.UNION); op(circle(cx + s * 0.10f, cy - s * 0.46f, s * 0.46f), Path.Op.UNION); op(circle(cx + s * 0.58f, cy - s * 0.24f, s * 0.30f), Path.Op.UNION)
    }
    fun pine(x: Float, y: Float, h: Float, col: Int) {
        glue(box(x - h * 0.05f, y - h * 0.22f, x + h * 0.05f, y + 4f), 0xFF6B4A35.toInt(), 0.5f)
        for (i in 0..2) { val b = y - h * (0.14f + i * 0.25f); val w = h * (0.34f - i * 0.075f); glue(path { moveTo(x - w, b); quadTo(x, b + h * 0.06f, x + w, b); lineTo(x, b - h * 0.38f); close() }, tone(col, 0.92f + i * 0.10f), 0.7f) }
    }
    fun tree(x: Float, y: Float, h: Float, col: Int, seed: Int = 1) {
        val r = Random(seed)
        glue(path { moveTo(x - h * 0.055f, y + 4f); lineTo(x - h * 0.03f, y - h * 0.55f); lineTo(x + h * 0.03f, y - h * 0.55f); lineTo(x + h * 0.055f, y + 4f); close() }, 0xFF7A5238.toInt(), 0.5f)
        for (i in 0..3) { val q = h * (0.30f - i * 0.045f); glue(circle(x + (r.nextFloat() - 0.5f) * h * 0.30f * (if (i == 0) 0f else 1f), y - h * (0.58f + i * 0.075f), q), tone(col, 0.90f + i * 0.09f), 0.7f) }
    }
    fun bush(x: Float, w: Float, col: Int, seed: Int = 3) { val r = Random(seed); var q = x; while (q < x + w) { val k = 34f + r.nextFloat() * 42f; glue(path { addArc(RectF(q - k, -k, q + k, k), 180f, 180f); lineTo(q + k, 12f); lineTo(q - k, 12f); close() }, tone(col, 0.86f + r.nextFloat() * 0.3f), 0.6f); q += k * 1.15f } }
    fun star(x: Float, y: Float, r: Float) = path { for (i in 0 until 10) { val a = i * PI.toFloat() / 5 - PI.toFloat() / 2; val k = if (i % 2 == 0) r else r * 0.46f; if (i == 0) moveTo(x + cos(a) * k, y + sin(a) * k) else lineTo(x + cos(a) * k, y + sin(a) * k) }; close() }

    /** The moon as it is today: the lit part in pale card over the dark disc. */
    fun moon(cx: Float, cy: Float, r: Float, phase: Double, south: Boolean) {
        glue(circle(cx, cy, r), 0xFF4A5274.toInt())
        val k = cos(2 * PI * phase).toFloat(); val right = (phase < 0.5) != south
        val lit = path { addArc(RectF(cx - r, cy - r, cx + r, cy + r), if (right) -90f else 90f, 180f); close() }
        lit.op(path { addOval(RectF(cx - r * abs(k), cy - r, cx + r * abs(k), cy + r), Path.Direction.CW) }, if (k < 0) Path.Op.UNION else Path.Op.DIFFERENCE)
        glue(lit, 0xFFFFF0C2.toInt()); c.save(); c.clipPath(lit)
        for (q in listOf(floatArrayOf(-0.35f, -0.30f, 0.20f), floatArrayOf(0.30f, 0.10f, 0.26f), floatArrayOf(-0.10f, 0.48f, 0.15f), floatArrayOf(0.42f, -0.46f, 0.12f), floatArrayOf(-0.62f, 0.18f, 0.10f))) flat(circle(cx + q[0] * r, cy + q[1] * r, q[2] * r), 0xFFF1DDA2.toInt())
        c.restore()
    }

    fun icon(kind: Icons.Kind, day: Boolean, cx: Float, cy: Float, s: Float) {
        fun sun(x: Float, y: Float, r: Float) { if (day) { flat(path { for (i in 0 until 12) { val a = i * PI.toFloat() / 6; moveTo(x + cos(a - 0.12f) * r * 1.12f, y + sin(a - 0.12f) * r * 1.12f); lineTo(x + cos(a) * r * 1.62f, y + sin(a) * r * 1.62f); lineTo(x + cos(a + 0.12f) * r * 1.12f, y + sin(a + 0.12f) * r * 1.12f); close() } }, 0xFFE0912B.toInt()); flat(circle(x, y, r), 0xFFF0AE36.toInt()) }
            else { val m = circle(x, y, r * 1.15f); m.op(circle(x + r * 0.62f, y - r * 0.35f, r), Path.Op.DIFFERENCE); flat(m, 0xFF7E86B8.toInt()) } }
        val grey = 0xFF8C9BAE.toInt(); val blue = 0xFF3E7FB8.toInt()
        when (kind) {
            Icons.Kind.CLEAR -> sun(cx, cy, s * 0.52f)
            Icons.Kind.PARTLY -> { sun(cx + s * 0.34f, cy - s * 0.30f, s * 0.38f); flat(cloud(cx - s * 0.08f, cy + s * 0.42f, s * 0.74f), grey) }
            Icons.Kind.CLOUD -> flat(cloud(cx, cy + s * 0.24f, s * 0.88f), grey)
            Icons.Kind.FOG -> for (k in -1..1) line(path { val y = cy + k * s * 0.44f; moveTo(cx - s * 0.7f, y); cubicTo(cx - s * 0.3f, y - s * 0.24f, cx + s * 0.3f, y + s * 0.24f, cx + s * 0.7f, y) }, s * 0.15f, grey)
            Icons.Kind.RAIN -> { flat(cloud(cx, cy, s * 0.84f), grey); for (k in -1..1) line(cx + k * s * 0.44f + s * 0.05f, cy + s * 0.42f, cx + k * s * 0.44f - s * 0.07f, cy + s * 0.82f, s * 0.14f, blue) }
            Icons.Kind.SNOW -> { flat(cloud(cx, cy, s * 0.84f), grey); for (k in -1..1) flat(star(cx + k * s * 0.44f, cy + s * 0.62f, s * 0.19f), blue) }
            Icons.Kind.STORM -> { flat(cloud(cx, cy, s * 0.84f), 0xFF6C7488.toInt()); flat(poly(cx + s * 0.12f, cy + s * 0.18f, cx - s * 0.28f, cy + s * 0.62f, cx - s * 0.02f, cy + s * 0.62f, cx - s * 0.14f, cy + s * 0.98f, cx + s * 0.28f, cy + s * 0.48f, cx + s * 0.02f, cy + s * 0.48f), 0xFFE0912B.toInt()) }
        }
    }

    // ---- the printed page (0,0 at the middle of the spine, y towards the reader, down to 1600)
    fun frame(col: Int) {
        line(box(-930f, 130f, 930f, 1530f, 40f), 9f, col); line(box(-905f, 155f, 905f, 1505f, 26f), 4f, col)
        for (sx in intArrayOf(-1, 1)) for (y in floatArrayOf(142f, 1518f)) { flat(star(sx * 917f, y, 40f), CREAM); flat(star(sx * 917f, y, 27f), col) }
    }
    fun rule(y: Float, col: Int, half: Float = 780f) { line(-half, y, -40f, y, 6f, col); line(40f, y, half, y, 6f, col); flat(star(0f, y, 22f), col) }
    fun bar(x0: Float, x1: Float, y: Float, k: Float, col: Int, h: Float = 44f) {
        flat(box(x0, y - h / 2, x1, y + h / 2, h / 2), 0xFFE3D5BC.toInt()); val e = x0 + (x1 - x0) * k.coerceIn(0f, 1f); if (e > x0 + h) flat(box(x0, y - h / 2, e, y + h / 2, h / 2), col)
    }
}

/** What a page tells: [near] is the printed page, [far] the painted ground under the scene, [cut] each piece of card. */
abstract class PopUp(val spread: Spread) {
    abstract fun near(p: Paper)
    abstract fun far(p: Paper)
    abstract fun cut(p: Paper, i: Int)

    fun paint(c: Canvas) {
        val p = Paper(c)
        c.save(); c.clipRect(0f, 0f, Spread.W.toFloat(), Spread.NEAR_H); c.scale(Spread.W / 2000f, Spread.NEAR_H / 1600f); c.drawColor(Paper.CREAM); c.translate(1000f, 0f); near(p); c.restore()
        // the far page: 0,0 at the middle of the spine, -y away from it
        c.save(); c.translate(0f, Spread.NEAR_H); c.clipRect(0f, 0f, Spread.FAR_W, Spread.FAR_H); c.scale(Spread.FAR_W / 2000f, Spread.FAR_H / 1600f); c.drawColor(Paper.CREAM); c.translate(1000f, 1600f); far(p); c.restore()
        spread.cuts.forEachIndexed { i, q ->
            c.save(); c.translate(q.ax, q.ay); c.clipRect(0f, 0f, q.aw, q.ah); c.scale(q.aw / q.w / 1000f, q.aw / q.w / 1000f); c.translate(-q.x * 1000f, (q.z + q.h) * 1000f); cut(p, i); c.restore()
        }
    }
    protected fun ground(p: Paper, a: Int, b: Int) { val r = p.box(-1000f, -1600f, 1000f, 0f); p.flat(r, a); p.wash(r, -1600f, 0f, a, b) }
    protected val R = Paint.Align.RIGHT; protected val C = Paint.Align.CENTER; protected val L = Paint.Align.LEFT
}

// ===================================================================== the seven spreads

/** Card clouds with rain on threads over a village, and the temperature standing in front. */
class WeatherPop(val hour: String, val date: String, val place: String?, val now: WidgetData.Now?, val phase: Double) : PopUp(SPREAD) {
    companion object {
        val SPREAD = Spread("tiempo",
            Cut(0.98f, -0.95f, 1.90f, 0.50f, den = 520f), Cut(0.66f, 0.22f, 0.56f, 0.56f, 0.38f, Cut.TURN),
            Cut(0.60f, -0.96f, 1.92f, 0.44f, den = 560f),
            Cut(0.44f, -0.90f, 0.86f, 0.46f, 0.68f, Cut.DRIFT), Cut(0.34f, 0.04f, 0.86f, 0.46f, 0.78f, Cut.DRIFT),
            Cut(0.445f, -0.80f, 0.30f, 0.46f, 0.30f, Cut.SWING), Cut(0.445f, -0.42f, 0.30f, 0.44f, 0.32f, Cut.SWING),
            Cut(0.345f, 0.14f, 0.30f, 0.44f, 0.42f, Cut.SWING), Cut(0.345f, 0.52f, 0.30f, 0.46f, 0.40f, Cut.SWING),
            Cut(0.13f, -0.62f, 1.24f, 0.46f), Cut(0.06f, -0.97f, 1.94f, 0.13f, near = true, den = 560f))
    }
    private val kind = now?.let { Icons.kindFor(it.code) } ?: Icons.Kind.PARTLY
    private val day = now?.day ?: true
    private val grass = if (kind == Icons.Kind.SNOW) 0xFFDDE8EE.toInt() else if (day) 0xFF7FA65A.toInt() else 0xFF47705F.toInt()

    override fun far(p: Paper) { ground(p, Paper.mix(grass, 0xFFBFD9D6.toInt(), 0.35f), grass); p.line(p.path { moveTo(-60f, 20f); cubicTo(-160f, -300f, 420f, -420f, 200f, -760f); cubicTo(120f, -900f, 300f, -1000f, 260f, -1100f) }, 90f, Paper.mix(grass, 0xFFEBD9A9.toInt(), 0.75f)) }

    override fun near(p: Paper) {
        val ink = 0xFF2F6E8E.toInt(); p.frame(ink)
        val w = p.text(hour, -830f, 470f, Paper.title, 310f, tall = 1.2f)
        p.text(date, 830f, 325f, Paper.bold, 128f, Paper.SOFT, R, 1660f - w - 60f, 84f)
        if (place == null || now == null) {
            p.text(if (place == null) "Elige tu ciudad" else "Mirando el cielo…", 0f, 900f, Paper.title, 170f, align = C)
            p.text(if (place == null) "en los ajustes del fondo" else place, 0f, 1090f, Paper.medium, 120f, Paper.SOFT, C); return
        }
        p.text(place, 830f, 475f, Paper.title, 112f, ink, R, 1660f - w - 60f, 72f)
        val r = if (now.hi != null && now.lo != null) "${now.hi}° / ${now.lo}°" else ""
        val rw = if (r.isEmpty()) 0f else p.text(r, 830f, 680f, Paper.bold, 124f, Paper.SOFT, R)
        p.text(Icons.describe(now.code), -830f, 680f, Paper.title, 140f, Paper.RED, L, 1640f - rw)
        p.rule(790f, ink)
        now.slots.take(4).forEachIndexed { i, s ->
            val x = -630f + i * 420f
            p.text("${s.hour} h", x, 950f, Paper.bold, 104f, Paper.SOFT, C); p.icon(Icons.kindFor(s.code), s.day, x, 1115f, 130f); p.text("${s.temp}°", x + 14f, 1420f, Paper.title, 158f, align = C)
        }
    }

    private fun sheet(p: Paper, cx: Float, top: Float, seed: Int) {
        val r = Random(seed)
        for (i in 0..2) {
            val x = cx + (i - 1) * 96f; var y = top + 90f + r.nextFloat() * 70f; val end = y + 90f * 2 + 30f
            p.line(x, top, x, min(end, top + 420f), 5f, 0xFFF3EFE6.toInt())
            for (k in 0..2) { if (y > top + 400f) break
                if (kind == Icons.Kind.SNOW) { p.line(p.path { for (q in 0..2) { val a = q * PI.toFloat() / 3 + 0.3f; moveTo(x - cos(a) * 27f, y - sin(a) * 27f); lineTo(x + cos(a) * 27f, y + sin(a) * 27f) } }, 11f, Color.WHITE) }
                else p.glue(p.path { moveTo(x, y - 38f); cubicTo(x + 8f, y - 18f, x + 24f, y - 4f, x + 22f, y + 12f); cubicTo(x + 20f, y + 34f, x - 20f, y + 34f, x - 22f, y + 12f); cubicTo(x - 24f, y - 4f, x - 8f, y - 18f, x, y - 38f); close() }, if (k % 2 == 0) 0xFF3F86C0.toInt() else 0xFF6FB0DC.toInt(), 0.6f)
                y += 105f }
        }
    }

    override fun cut(p: Paper, i: Int) {
        val far = if (day) 0xFF9DBFC4.toInt() else 0xFF4B5F86.toInt(); val mid = if (kind == Icons.Kind.SNOW) 0xFFEAF1F4.toInt() else if (day) 0xFF6E9A55.toInt() else 0xFF365E58.toInt()
        val grey = when (kind) { Icons.Kind.STORM -> 0xFF69718A.toInt(); Icons.Kind.RAIN -> 0xFFB4C0CE.toInt(); Icons.Kind.CLOUD, Icons.Kind.FOG -> 0xFFD3DAE0.toInt(); else -> 0xFFF6F4EE.toInt() }
        val full = kind != Icons.Kind.CLEAR
        when (i) {
            0 -> { p.glue(p.hills(-950f, 950f) { 330f + 110f * sin(it * 0.0052f + 1f) + 40f * sin(it * 0.013f) }, far); p.glue(p.hills(-950f, 950f) { 220f + 90f * sin(it * 0.0047f + 3.4f) + 24f * sin(it * 0.017f) }, Paper.mix(far, mid, 0.45f)) }
            1 -> if (day) {
                val x = 500f; val y = -660f
                if (kind == Icons.Kind.CLEAR || kind == Icons.Kind.PARTLY || kind == Icons.Kind.RAIN || kind == Icons.Kind.CLOUD) {
                    p.glue(p.path { for (k in 0 until 16) { val a = k * PI.toFloat() / 8; val r = if (k % 2 == 0) 272f else 222f; moveTo(x + cos(a - 0.17f) * 150f, y + sin(a - 0.17f) * 150f); lineTo(x + cos(a) * r, y + sin(a) * r); lineTo(x + cos(a + 0.17f) * 150f, y + sin(a + 0.17f) * 150f); close() } ; addCircle(x, y, 158f, Path.Direction.CW) }, 0xFFE8932E.toInt())
                    p.glue(p.circle(x, y, 150f), 0xFFF5B93C.toInt()); p.glue(p.circle(x, y, 112f), 0xFFF9CF63.toInt())
                }
            } else if (kind != Icons.Kind.STORM && kind != Icons.Kind.FOG) p.moon(500f, -660f, 200f, phase, false)
            2 -> {
                p.glue(p.hills(-960f, 960f) { 150f + 60f * sin(it * 0.0041f + 0.4f) }, mid)
                val roof = listOf(0xFFC2543D, 0xFFD98B3F, 0xFFA8473F, 0xFFCB6B4A)
                for (k in 0..4) { val x = -560f + k * 200f + (k % 2) * 26f; val w = 74f + (k * 37 % 30); val b = -105f - 26f * sin(k * 1.7f); val h = 84f + (k * 53 % 46); p.glue(p.box(x - w, b - h, x + w, b + 40f), Paper.tone(0xFFF3E3C4.toInt(), if (day) 1f else 0.80f)); p.glue(p.poly(x - w - 16f, b - h + 6f, x, b - h - 84f, x + w + 16f, b - h + 6f), roof[k % 4].toInt()); for (q in intArrayOf(-1, 1)) p.flat(p.box(x + q * 34f - 15f, b - h + 28f, x + q * 34f + 15f, b - h + 64f, 4f), if (day) 0xFF6C8CA0.toInt() else 0xFFFFCB5E.toInt()) }
                p.pine(-830f, -120f, 300f, 0xFF3F7059.toInt()); p.pine(-700f, -100f, 220f, 0xFF4D8262.toInt()); p.pine(620f, -90f, 250f, 0xFF3F7059.toInt()); p.pine(760f, -110f, 310f, 0xFF4D8262.toInt()); p.pine(880f, -110f, 220f, 0xFF3F7059.toInt())
                p.glue(p.hills(-960f, 960f) { 78f + 30f * sin(it * 0.006f + 2f) }, Paper.tone(mid, 0.9f))
            }
            3 -> if (full) { p.glue(p.cloud(-500f, -770f, 360f), Paper.tone(grey, 0.93f)); p.glue(p.cloud(-560f, -735f, 250f), grey) } else for (q in listOf(floatArrayOf(-700f, -900f, 80f), floatArrayOf(-500f, -990f, 60f), floatArrayOf(-440f, -850f, 50f))) p.line(p.path { moveTo(q[0] - q[2], q[1] - q[2] * 0.25f); quadTo(q[0] - q[2] * 0.4f, q[1] - q[2] * 0.6f, q[0], q[1]); quadTo(q[0] + q[2] * 0.4f, q[1] - q[2] * 0.6f, q[0] + q[2], q[1] - q[2] * 0.25f) }, 17f, 0xFF4A4550.toInt())
            4 -> if (full && kind != Icons.Kind.PARTLY) { p.glue(p.cloud(470f, -870f, 370f), grey); p.glue(p.cloud(560f, -835f, 240f), Paper.tone(grey, 1.35f)) } else p.glue(p.cloud(700f, -900f, 170f), grey)
            5, 6 -> if (kind == Icons.Kind.RAIN || kind == Icons.Kind.SNOW || kind == Icons.Kind.STORM) sheet(p, if (i == 5) -650f else -270f, -760f, i)
            7, 8 -> if (kind == Icons.Kind.STORM && i == 8) p.glue(p.poly(720f, -850f, 560f, -620f, 660f, -620f, 590f, -420f, 800f, -690f, 690f, -690f, 790f, -850f), 0xFFF7C843.toInt()) else if (kind == Icons.Kind.RAIN || kind == Icons.Kind.SNOW || kind == Icons.Kind.STORM) sheet(p, if (i == 7) 290f else 670f, -860f, i)
            9 -> {
                val t = now?.temp; val col = when { t == null -> Paper.SOFT; t < 8 -> 0xFF2F6FA8.toInt(); t < 18 -> 0xFF2D8B80.toInt(); t < 28 -> 0xFFD9772B.toInt(); else -> 0xFFC93B2B.toInt() }
                p.flat(p.box(-420f, -46f, 420f, 20f, 30f), Paper.CREAM); p.letters(if (t == null) "?" else "$t°", 26f, -38f, 430f, col, 44f, 1f)
            }
            10 -> { p.bush(-950f, 1900f, if (kind == Icons.Kind.SNOW) 0xFFE6EEF2.toInt() else if (day) 0xFF5F8F4C.toInt() else 0xFF3A6455.toInt()) }
        }
    }
}

/** A street in which every house is an appointment: its windows light up when the hour comes. */
class AgendaPop(val day: String, val hour: Int, val minute: Int, val items: List<Item>, val tomorrow: String?, val note: Pair<String, String>?) : PopUp(SPREAD) {
    class Item(val time: String, val title: String, val soon: Boolean)
    companion object {
        val COLOURS = intArrayOf(0xFFC94F3D.toInt(), 0xFF2F7F8C.toInt(), 0xFFD98F2E.toInt(), 0xFF7B5A94.toInt())
        val SPREAD = Spread("agenda", Cut(0.98f, -0.95f, 1.90f, 0.56f, den = 480f), Cut(0.70f, -0.20f, 0.40f, 0.89f, den = 700f),
            Cut(0.42f, -0.97f, 0.48f, 0.70f), Cut(0.50f, -0.49f, 0.48f, 0.64f), Cut(0.44f, 0.01f, 0.48f, 0.72f), Cut(0.52f, 0.49f, 0.48f, 0.66f),
            Cut(0.412f, -0.97f, 0.48f, 0.50f, glow = true, den = 360f), Cut(0.492f, -0.49f, 0.48f, 0.50f, glow = true, den = 360f), Cut(0.432f, 0.01f, 0.48f, 0.50f, glow = true, den = 360f), Cut(0.512f, 0.49f, 0.48f, 0.50f, glow = true, den = 360f),
            Cut(0.16f, -0.96f, 1.92f, 0.36f), Cut(0.06f, -0.97f, 1.94f, 0.12f, near = true, den = 560f))
        private val HX = floatArrayOf(-730f, -250f, 250f, 730f); private val HH = floatArrayOf(400f, 350f, 420f, 370f)
        /** Windows of house [k]: x0, y0, x1, y1. */
        fun windows(k: Int): List<RectF> { val x = HX[k]; val h = HH[k]; val o = ArrayList<RectF>(); for (a in intArrayOf(-1, 1)) { o.add(RectF(x + a * 98f - 42f, -h + 36f, x + a * 98f + 42f, -h + 136f)); o.add(RectF(x + a * 112f - 40f, -118f, x + a * 112f + 40f, -28f)) }; return o }
    }
    override fun far(p: Paper) { ground(p, 0xFF9DBB8A.toInt(), 0xFF8AA57C.toInt()); p.flat(p.box(-1000f, -420f, 1000f, -150f), 0xFFC9BBA6.toInt()); p.flat(p.box(-1000f, -330f, 1000f, 0f), 0xFF7F8593.toInt()); for (k in 0..9) p.flat(p.box(-960f + k * 200f, -90f, -850f + k * 200f, -66f), 0xFFF3EBD9.toInt()) }
    override fun near(p: Paper) {
        val ink = 0xFF7B5A94.toInt(); p.frame(ink)
        p.text("Hoy", -830f, 420f, Paper.title, 260f, ink); p.text(day, 830f, 400f, Paper.bold, 128f, Paper.SOFT, R, 1000f)
        if (note != null) { p.text(note.first, 0f, 860f, Paper.title, 170f, align = C); p.text(note.second, 0f, 1050f, Paper.medium, 122f, Paper.SOFT, C) }
        val n = items.size; val step = if (n > 3) 222f else 250f
        items.forEachIndexed { i, e ->
            val y = 650f + i * step; val x = -775f
            p.flat(p.poly(x - 72f, y - 62f, x, y - 138f, x + 72f, y - 62f), COLOURS[i]); p.flat(p.box(x - 52f, y - 66f, x + 52f, y + 14f), COLOURS[i]); p.flat(p.box(x - 20f, y - 42f, x + 20f, y + 14f), if (e.soon) 0xFFF6BE45.toInt() else Paper.CREAM)
            val w = p.text(e.time, -660f, y, Paper.title, 132f, if (e.soon) Paper.RED else Paper.INK); 
            val x1 = -660f + max(330f, w + 45f); val room = 830f - x1; val q = p.pen(Paper.bold, 128f)
            if (n <= 3 && q.measureText(e.title) * 0.8f > room) { q.textSize = 104f; p.words(e.title, q, room).forEachIndexed { k, l -> p.text(l, x1, y - 50f + k * 118f, Paper.bold, 104f, room = room + 4f) } }
            else p.text(e.title, x1, y, Paper.bold, 128f, room = room, least = 100f)
        }
        if (tomorrow != null && n < 4) p.text(tomorrow, 0f, 1455f, Paper.medium, 104f, Paper.SOFT, C, 1640f, 84f)
    }
    override fun cut(p: Paper, i: Int) {
        when (i) {
            0 -> { var x = -950f; var k = 0; while (x < 950f) { val w = 110f + (k * 47 % 80); val h = 240f + (k * 71 % 190); p.glue(p.path { moveTo(x, 20f); lineTo(x, -h); if (k % 3 == 0) lineTo(x + w / 2, -h - 90f) else if (k % 3 == 1) { lineTo(x + 24f, -h - 60f); lineTo(x + w - 24f, -h - 60f) }; lineTo(x + w, -h); lineTo(x + w, 20f); close() }, if (k % 2 == 0) 0xFFA9BECB.toInt() else 0xFF93AABB.toInt()); x += w - 8f; k++ } }
            1 -> {
                p.glue(p.box(-130f, -640f, 130f, 20f), 0xFFE6CFA4.toInt()); p.glue(p.box(-160f, -660f, 160f, -625f), 0xFFB98A56.toInt()); p.glue(p.poly(-170f, -655f, 0f, -880f, 170f, -655f), 0xFF8D4A3C.toInt())
                p.glue(p.circle(0f, -500f, 122f), 0xFF8D6A45.toInt()); p.glue(p.circle(0f, -500f, 104f), 0xFFFFF8E6.toInt())
                for (k in 0 until 12) { val a = k * PI.toFloat() / 6; p.line(sin(a) * 84f, -500f - cos(a) * 84f, sin(a) * 94f, -500f - cos(a) * 94f, 8f, Paper.INK) }
                val m = minute * PI.toFloat() / 30; val h = (hour % 12 + minute / 60f) * PI.toFloat() / 6
                p.line(0f, -500f, sin(h) * 50f, -500f - cos(h) * 50f, 17f, Paper.INK); p.line(0f, -500f, sin(m) * 78f, -500f - cos(m) * 78f, 11f, Paper.INK); p.flat(p.circle(0f, -500f, 13f), Paper.RED)
            }
            in 2..5 -> {
                val k = i - 2; val x = HX[k]; val h = HH[k]; val e = items.getOrNull(k)
                if (e == null) { p.tree(x - 60f, 0f, 520f - k * 20f, 0xFF6F9F5B.toInt(), k + 2); p.tree(x + 120f, 0f, 380f, 0xFF8AB06A.toInt(), k + 7); return }
                val col = COLOURS[k]; val wall = Paper.mix(col, 0xFFFFF1D8.toInt(), 0.62f)
                p.glue(p.box(x + 92f, -h - 190f, x + 142f, -h), Paper.tone(col, 0.75f)); p.glue(p.box(x - 190f, -h, x + 190f, 20f), wall)
                p.glue(p.path { moveTo(x - 226f, -h + 10f); lineTo(x - 130f, -h - 190f); quadTo(x, -h - 215f, x + 130f, -h - 190f); lineTo(x + 226f, -h + 10f); close() }, col)
                for (r in 1..2) p.line(p.path { val y = -h + 10f - r * 66f; val w = 226f - r * 32f; moveTo(x - w, y); var q = -w; while (q < w - 5f) { quadTo(x + q + 18f, y + 24f, x + q + 36f, y); q += 36f } }, 6f, Paper.tone(col, 0.80f), true)
                windows(k).forEachIndexed { q, r -> p.glue(p.box(r.left - 11f, r.top - 11f, r.right + 11f, r.bottom + 11f, 8f), 0xFFFFF8EA.toInt(), 0.6f); p.flat(p.box(r.left, r.top, r.right, r.bottom, 4f), if (e.soon) 0xFFFFC95A.toInt() else 0xFF52677C.toInt()); p.line(r.centerX(), r.top, r.centerX(), r.bottom, 7f, 0xFFFFF8EA.toInt()); p.line(r.left, r.centerY(), r.right, r.centerY(), 7f, 0xFFFFF8EA.toInt()) }
                p.glue(p.path { moveTo(x - 40f, 20f); lineTo(x - 40f, -86f); quadTo(x, -134f, x + 40f, -86f); lineTo(x + 40f, 20f); close() }, Paper.tone(col, 0.62f)); p.flat(p.circle(x + 24f, -44f, 7f), 0xFFF6D27A.toInt())
                // the sign with the hour
                p.glue(p.box(x - 196f, -h * 0.5f - 72f, x + 196f, -h * 0.5f + 48f, 18f), Paper.CREAM); p.text(e.time, x, -h * 0.5f + 32f, Paper.title, 118f, if (e.soon) Paper.RED else Paper.INK, C, 370f, 80f, 1f)
            }
            in 6..9 -> { val k = i - 6; if (items.getOrNull(k)?.soon == true) for (r in windows(k)) p.flat(p.box(r.left, r.top, r.right, r.bottom, 4f), 0xFFFFB648.toInt()) }
            10 -> {
                for (x in floatArrayOf(-495f, 0f, 490f)) { p.glue(p.box(x - 9f, -290f, x + 9f, 20f), 0xFF3C4350.toInt(), 0.5f); p.glue(p.box(x - 20f, -50f, x + 20f, 20f, 6f), 0xFF3C4350.toInt(), 0.5f); p.glue(p.poly(x - 36f, -286f, x - 26f, -336f, x + 26f, -336f, x + 36f, -286f), 0xFF3C4350.toInt()); p.flat(p.poly(x - 24f, -290f, x - 18f, -326f, x + 18f, -326f, x + 24f, -290f), 0xFFFFD98A.toInt()) }
                p.flat(p.box(-960f, -26f, 960f, 20f), 0xFFB7A78F.toInt())
                // someone walks the dog
                p.glue(p.path { moveTo(-262f, -22f); lineTo(-250f, -120f); quadTo(-232f, -176f, -206f, -120f); lineTo(-196f, -22f); close() }, 0xFF2F7F8C.toInt()); p.glue(p.circle(-229f, -184f, 30f), 0xFFF0C7A0.toInt()); p.glue(p.path { addArc(RectF(-262f, -224f, -196f, -160f), 180f, 180f); close() }, 0xFFC94F3D.toInt())
                p.glue(p.path { moveTo(-130f, -24f); lineTo(-130f, -74f); lineTo(-62f, -74f); lineTo(-50f, -104f); lineTo(-14f, -92f); lineTo(-18f, -68f); lineTo(-42f, -62f); lineTo(-46f, -24f); lineTo(-62f, -24f); lineTo(-66f, -48f); lineTo(-112f, -48f); lineTo(-114f, -24f); close() }, 0xFF8A5A3A.toInt()); p.line(-206f, -96f, -56f, -84f, 5f, Paper.INK)
            }
            11 -> p.bush(-950f, 1900f, 0xFF5E8C54.toInt(), 9)
        }
    }
}

/** A paper theatre: the record on stage, waves that rise with the music, and notes on threads. */
class MusicPop(val on: Boolean, val title: String, val artist: String, val art: Bitmap?, val playing: Boolean, val k: Float, val total: String) : PopUp(SPREAD) {
    companion object {
        val SPREAD = Spread("musica", Cut(0.74f, -0.78f, 1.56f, 0.70f, den = 340f), Cut(0.62f, -0.76f, 1.52f, 0.34f, move = Cut.WAVE, den = 400f, band = 0), Cut(0.54f, -0.76f, 1.52f, 0.28f, move = Cut.WAVE, den = 420f, band = 1),
            Cut(0.42f, -0.32f, 0.64f, 0.64f, 0.17f, Cut.BEAT, den = 680f), Cut(0.36f, -0.70f, 0.32f, 0.56f, 0.34f, Cut.SWING, den = 470f), Cut(0.36f, 0.38f, 0.32f, 0.56f, 0.34f, Cut.SWING, den = 470f),
            Cut(0.28f, -0.97f, 1.94f, 1.16f, den = 700f), Cut(0.12f, -0.80f, 1.60f, 0.12f, den = 560f))
        const val BY = 1270f
    }
    override fun far(p: Paper) { ground(p, 0xFF8A5B3B.toInt(), 0xFFB07A4C.toInt()); for (k in 0..12) p.line(-1000f + k * 166f, -1600f, -1000f + k * 166f, 0f, 7f, 0xFF7A4D30.toInt()) }
    override fun near(p: Paper) {
        val ink = 0xFFA8362F.toInt(); p.frame(ink)
        if (!on) { p.text("Sin música", 0f, 700f, Paper.title, 230f, align = C); p.text("Pon algo y se levanta el telón", 0f, 900f, Paper.medium, 124f, Paper.SOFT, C); return }
        val q = p.pen(Paper.title, 200f); if (q.measureText(title) > 1660f) q.textSize = 164f
        val ls = p.words(title, q, 1660f); val y0 = if (ls.size > 1) 370f else 440f
        ls.forEachIndexed { i, l -> p.text(l, 0f, y0 + i * 210f, Paper.title, q.textSize, ink, C, 1700f) }
        p.text(artist, 0f, if (ls.size > 1) 745f else 660f, Paper.bold, 130f, Paper.SOFT, C, 1640f, 96f)
        p.bar(-810f, 810f, 890f, k, ink, 40f); if (total.isNotEmpty()) p.text(total, 810f, 1030f, Paper.bold, 92f, Paper.SOFT, R)
        for (g in intArrayOf(-1, 1)) { val x = g * 420f; p.flat(p.poly(x - g * 88f, BY - 92f, x, BY, x - g * 88f, BY + 92f), Paper.INK); p.flat(p.poly(x, BY - 92f, x + g * 88f, BY, x, BY + 92f), Paper.INK) }
        p.flat(p.circle(0f, BY, 182f), ink)
        if (playing) for (g in intArrayOf(-1, 1)) p.flat(p.box(g * 46f - 25f, BY - 80f, g * 46f + 25f, BY + 80f, 10f), Paper.CREAM) else p.flat(p.poly(-54f, BY - 92f, 98f, BY, -54f, BY + 92f), Paper.CREAM)
    }
    private fun note(p: Paper, x: Float, y: Float, top: Float, col: Int, two: Boolean) {
        p.line(x, top, x, y - 96f, 4f, 0xFFF3EFE6.toInt())
        p.glue(p.path { addOval(RectF(x - 58f, y - 30f, x + 18f, y + 26f), Path.Direction.CW); addRect(x, y - 130f, x + 17f, y, Path.Direction.CW)
            if (two) { addOval(RectF(x + 42f, y - 46f, x + 118f, y + 10f), Path.Direction.CW); addRect(x + 100f, y - 150f, x + 117f, y - 16f, Path.Direction.CW); moveTo(x, y - 130f); lineTo(x + 117f, y - 156f); lineTo(x + 117f, y - 116f); lineTo(x, y - 90f); close() }
            else { moveTo(x + 8f, y - 130f); quadTo(x + 26f, y - 80f, x + 66f, y - 66f); quadTo(x + 74f, y - 40f, x + 52f, y - 12f); quadTo(x + 58f, y - 50f, x + 8f, y - 74f); close() } }, col)
    }
    override fun cut(p: Paper, i: Int) {
        when (i) {
            0 -> { val r = p.box(-780f, -700f, 780f, 20f); p.glue(r, 0xFF2B3560.toInt()); p.wash(r, -700f, 0f, 0xFF232B52.toInt(), 0xFF6A5C96.toInt()); val q = Random(5); for (k in 0..26) p.glue(p.star(-740f + q.nextFloat() * 1480f, -670f + q.nextFloat() * 400f, 12f + q.nextFloat() * 16f), 0xFFF7DE95.toInt(), 0.4f) }
            1 -> p.glue(p.hills(-760f, 760f) { 210f + 62f * sin(it * 0.0165f) }, 0xFF3F6FA8.toInt())
            2 -> { p.glue(p.hills(-760f, 760f) { 150f + 54f * sin(it * 0.0165f + 2.2f) }, 0xFF5E9BC8.toInt()); p.line(p.path { var x = -760f; moveTo(x, -128f - 54f * sin(x * 0.0165f + 2.2f)); while (x < 760f) { x += 12f; lineTo(x, -128f - 54f * sin(x * 0.0165f + 2.2f)) } }, 9f, 0xFFBFE0F0.toInt(), true) }
            3 -> {
                p.glue(p.box(-310f, -800f, 310f, -180f, 26f), 0xFFE9C877.toInt()); p.glue(p.box(-282f, -772f, 282f, -208f, 12f), 0xFFFFFAEE.toInt())
                if (art != null) p.picture(art, RectF(-262f, -752f, 262f, -228f)) else {
                    p.flat(p.box(-262f, -752f, 262f, -228f), 0xFFC94F3D.toInt()); p.glue(p.circle(0f, -490f, 226f), 0xFF26242C.toInt()); for (r in listOf(200f, 170f, 140f, 110f)) p.line(p.circle(0f, -490f, r), 4f, 0xFF45424E.toInt()); p.glue(p.circle(0f, -490f, 82f), 0xFFF0AE36.toInt()); p.flat(p.circle(0f, -490f, 13f), Paper.CREAM)
                }
            }
            4 -> { note(p, -590f, -640f, -900f, 0xFFF0AE36.toInt(), false); note(p, -500f, -440f, -900f, 0xFF6FC0B4.toInt(), true) }
            5 -> { note(p, 490f, -460f, -900f, 0xFFF0AE36.toInt(), true); note(p, 600f, -660f, -900f, 0xFFE57B62.toInt(), false) }
            6 -> {
                val gold = 0xFFDDAA4C.toInt(); val red = 0xFFB5322C.toInt()
                val a = p.box(-960f, -960f, 960f, 20f, 20f); a.op(p.path { moveTo(-700f, 40f); lineTo(-700f, -700f); quadTo(-690f, -900f, 0f, -905f); quadTo(690f, -900f, 700f, -700f); lineTo(700f, 40f); close() }, Path.Op.DIFFERENCE)
                p.glue(a, 0xFFE8D2A2.toInt()); for (s in intArrayOf(-1, 1)) { p.glue(p.box(s * 835f - 70f, -880f, s * 835f + 70f, -70f, 8f), 0xFFD8B87C.toInt()); for (q in -1..1) p.line(s * 835f + q * 36f, -850f, s * 835f + q * 36f, -100f, 8f, 0xFFB9945A.toInt()); p.glue(p.box(s * 835f - 100f, -80f, s * 835f + 100f, 20f), gold); p.glue(p.box(s * 835f - 100f, -920f, s * 835f + 100f, -860f), gold) }
                // the curtains, gathered at the sides
                for (s in intArrayOf(-1, 1)) for (q in 3 downTo 0) { val x = s * (715f - q * 46f); p.glue(p.path { moveTo(s * 735f, -920f); lineTo(x - s * 60f, -920f); cubicTo(x - s * 76f, -640f, x - s * 10f, -480f, s * 668f, -400f); cubicTo(x, -300f, x - s * 10f, -120f, x - s * 14f, -6f); lineTo(s * 735f, -6f); close() }, Paper.tone(red, 0.80f + 0.09f * (3 - q))) }
                for (s in intArrayOf(-1, 1)) p.glue(p.box(s * 688f - 52f, -430f, s * 688f + 52f, -384f, 20f), gold)
                for (q in 0..6) p.glue(p.path { val x = -780f + q * 223f; moveTo(x, -960f); lineTo(x + 223f, -960f); cubicTo(x + 210f, -790f, x + 14f, -790f, x, -960f); close() }, if (q % 2 == 0) red else Paper.tone(red, 0.84f))
                p.glue(p.path { moveTo(-970f, -930f); lineTo(-970f, -985f); lineTo(-420f, -985f); quadTo(-300f, -1130f, 0f, -1140f); quadTo(300f, -1130f, 420f, -985f); lineTo(970f, -985f); lineTo(970f, -930f); close() }, gold); p.glue(p.star(0f, -1035f, 66f), 0xFFFFF3CF.toInt()); for (s in intArrayOf(-1, 1)) p.line(p.path { moveTo(s * 110f, -1010f); quadTo(s * 230f, -1070f, s * 300f, -990f) }, 12f, 0xFFA87830.toInt())
            }
            7 -> { p.flat(p.box(-800f, -30f, 800f, 20f), 0xFF6B3F28.toInt()); for (q in 0..8) p.glue(p.path { val x = -720f + q * 180f; addArc(RectF(x - 58f, -108f, x + 58f, 20f), 180f, 180f); close() }, 0xFFE9C877.toInt()) }
        }
    }
}

/** The things to do, hung out to dry between two trees. */
class RemindPop(val items: List<Item>, val total: Int) : PopUp(SPREAD) {
    class Item(val text: String, val due: String, val late: Boolean)
    companion object {
        const val ROWS = 4; const val Y0 = 590f; const val DY = 212f
        val COLOURS = intArrayOf(0xFFE7685A.toInt(), 0xFF4C9FB0.toInt(), 0xFFEFB23F.toInt(), 0xFF8C6BAA.toInt())
        private val NX = floatArrayOf(-0.60f, -0.20f, 0.20f, 0.60f); private val NZ = floatArrayOf(0.765f, 0.735f, 0.735f, 0.765f)
        val SPREAD = Spread("pendiente", Cut(0.98f, -0.95f, 1.90f, 0.46f, den = 500f), Cut(0.56f, -1.00f, 0.52f, 1.02f, den = 600f), Cut(0.56f, 0.48f, 0.52f, 1.02f, den = 600f), Cut(0.50f, -0.82f, 1.64f, 0.16f, 0.71f, den = 620f),
            *Array(4) { Cut(0.49f, NX[it] - 0.18f, 0.36f, 0.50f, NZ[it] - 0.46f, Cut.SWING) }, Cut(0.18f, -0.95f, 1.90f, 0.34f), Cut(0.06f, -0.97f, 1.94f, 0.12f, near = true, den = 560f))
    }
    override fun far(p: Paper) { ground(p, 0xFFA9C98A.toInt(), 0xFF8DB46A.toInt()); val r = Random(4); for (k in 0..40) p.flat(p.circle(-980f + r.nextFloat() * 1960f, -r.nextFloat() * 1500f, 14f), if (k % 3 == 0) 0xFFF6D66B.toInt() else 0xFFF8F3E4.toInt()) }
    override fun near(p: Paper) {
        val ink = 0xFF3C7D6B.toInt(); p.frame(ink)
        p.text("Pendiente", -830f, 390f, Paper.title, 200f, ink); p.text(if (total == 0) "todo hecho" else "$total", 830f, 390f, Paper.title, if (total == 0) 124f else 200f, Paper.RED, R)
        if (items.isEmpty()) { p.text("Nada por hacer", 0f, 830f, Paper.title, 180f, align = C); p.text("Disfruta del jardín", 0f, 1010f, Paper.medium, 124f, Paper.SOFT, C) }
        items.take(ROWS).forEachIndexed { i, r ->
            val y = Y0 + i * DY; p.line(p.box(-830f, y - 80f, -720f, y + 60f, 22f), 17f, COLOURS[i])
            p.text(r.text, -660f, y + if (r.due.isEmpty()) 34f else -30f, Paper.bold, 114f, room = 1490f, least = 94f)
            if (r.due.isNotEmpty()) p.text(r.due, -660f, y + 60f, Paper.medium, 80f, if (r.late) Paper.RED else Paper.SOFT, room = 1490f)
        }
        p.flat(p.box(-330f, 1385f, 330f, 1500f, 50f), ink); p.text("+ Añadir", 0f, 1478f, Paper.title, 98f, Paper.CREAM, C, tall = 1.1f)
    }
    override fun cut(p: Paper, i: Int) {
        when (i) {
            0 -> { p.glue(p.hills(-950f, 950f) { 320f + 80f * sin(it * 0.0044f + 2f) }, 0xFFA8CDC7.toInt()); p.glue(p.hills(-950f, 950f) { 210f + 70f * sin(it * 0.0056f + 0.3f) }, 0xFF9CC48E.toInt()) }
            1 -> p.tree(-745f, 0f, 900f, 0xFF6B9C58.toInt(), 4)
            2 -> p.tree(745f, 0f, 900f, 0xFF7FAE5E.toInt(), 8)
            3 -> p.line(p.path { moveTo(-810f, -850f); quadTo(0f, -690f, 810f, -850f) }, 13f, 0xFF7A5B40.toInt())
            in 4..7 -> {
                val k = i - 4; val r = items.getOrNull(k) ?: return; val x = NX[k] * 1000f; val y = -NZ[k] * 1000f; val col = COLOURS[k]
                p.glue(p.path { moveTo(x - 160f, y + 10f); lineTo(x + 160f, y + 10f); lineTo(x + 160f, y + 380f); lineTo(x + 92f, y + 446f); lineTo(x - 160f, y + 446f); close() }, Paper.mix(col, 0xFFFFFBF0.toInt(), 0.45f)); p.glue(p.poly(x + 160f, y + 380f, x + 92f, y + 446f, x + 96f, y + 384f), Paper.tone(col, 0.85f))
                val q = p.pen(Paper.title, 86f); val ws = r.text.split(' ').filter { it.isNotEmpty() }; val o = ArrayList<String>(); var cur = ""
                for (w in ws) { val t = if (cur.isEmpty()) w else "$cur $w"; if (q.measureText(t) <= 285f) cur = t else { if (cur.isNotEmpty()) o.add(cur); cur = w }; if (o.size == 3) break }; if (cur.isNotEmpty() && o.size < 3) o.add(cur)
                o.take(3).forEachIndexed { n, l -> p.text(l, x, y + 138f + n * 100f, Paper.title, 86f, Paper.INK, Paint.Align.CENTER, 292f, 58f, 1.05f) }
                for (s in intArrayOf(-1, 1)) p.glue(p.box(x + s * 96f - 14f, y - 26f, x + s * 96f + 14f, y + 54f, 9f), 0xFFE2BE84.toInt(), 0.7f)
            }
            8 -> { p.flat(p.box(-950f, -20f, 950f, 20f), 0xFF7FA65A.toInt()); p.bush(-930f, 300f, 0xFF6E9A55.toInt(), 5); p.bush(620f, 300f, 0xFF6E9A55.toInt(), 6)
                p.glue(p.path { moveTo(250f, -130f); lineTo(500f, -130f); lineTo(470f, 20f); lineTo(280f, 20f); close() }, 0xFFC48B52.toInt()); for (k in 0..3) p.line(258f + k * 6f, -104f + k * 32f, 492f - k * 6f, -104f + k * 32f, 7f, 0xFF9C6A3A.toInt()); p.glue(p.path { moveTo(262f, -128f); quadTo(300f, -210f, 350f, -150f); quadTo(400f, -220f, 488f, -128f); close() }, 0xFFF7F1E3.toInt()); p.glue(p.box(240f, -146f, 510f, -112f, 14f), 0xFFD7A268.toInt())
                for (k in 0..6) { val x = -560f + k * 105f; val h = 90f + (k * 37 % 60); p.line(x, 10f, x + 8f, -h, 9f, 0xFF5E8C46.toInt()); p.glue(p.path { for (q in 0..4) { val a = q * 1.2566f; addCircle(x + 8f + cos(a) * 22f, -h + sin(a) * 22f, 17f, Path.Direction.CW) } }, COLOURS[k % 4], 0.6f); p.flat(p.circle(x + 8f, -h, 13f), 0xFFFFF0B5.toInt()) } }
            9 -> p.bush(-950f, 1900f, 0xFF6E9E52.toInt(), 12)
        }
    }
}

/** Today's moon over an observatory, with stars on threads. */
class SkyPop(val phase: Double, val name: String, val lit: Int, val south: Boolean, val sun: Pair<String, String>, val moon: Pair<String, String>) : PopUp(SPREAD) {
    companion object {
        val SPREAD = Spread("cielo", Cut(0.98f, -0.95f, 1.90f, 0.58f, den = 480f), Cut(0.60f, -0.34f, 0.68f, 0.66f, 0.33f, Cut.TURN, den = 700f), Cut(0.56f, -0.92f, 0.46f, 0.76f, 0.27f, Cut.SWING, den = 560f), Cut(0.50f, 0.42f, 0.46f, 0.80f, 0.29f, Cut.SWING, den = 560f),
            Cut(0.40f, -0.96f, 1.92f, 0.56f, den = 600f), Cut(0.395f, 0.30f, 0.44f, 0.56f, glow = true, den = 360f), Cut(0.18f, -0.96f, 1.92f, 0.34f, den = 600f), Cut(0.06f, -0.97f, 1.94f, 0.12f, near = true, den = 560f))
    }
    override fun far(p: Paper) { ground(p, 0xFF31456B.toInt(), 0xFF3B6070.toInt()); val r = Random(2); for (k in 0..60) p.flat(p.circle(-980f + r.nextFloat() * 1960f, -r.nextFloat() * 1580f, 7f + r.nextFloat() * 8f), 0xFFB9CDE4.toInt()) }
    override fun near(p: Paper) {
        val ink = 0xFF3A4F86.toInt(); p.frame(ink)
        p.text(name, 0f, 400f, Paper.title, 200f, ink, C, 1660f, 140f); p.text("$lit % de luz", 0f, 580f, Paper.bold, 124f, Paper.SOFT, C)
        p.rule(690f, ink); p.text("sale", 170f, 850f, Paper.medium, 108f, Paper.SOFT, C); p.text("se pone", 650f, 850f, Paper.medium, 108f, Paper.SOFT, C)
        for ((i, q) in listOf(Triple("Sol", sun.first, sun.second), Triple("Luna", moon.first, moon.second)).withIndex()) {
            val y = 1080f + i * 270f; if (i == 0) p.icon(Icons.Kind.CLEAR, true, -730f, y - 60f, 130f) else p.icon(Icons.Kind.CLEAR, false, -740f, y - 60f, 160f)
            p.text(q.first, -590f, y, Paper.title, 176f); p.text(q.second, 170f, y, Paper.title, 164f, Paper.RED, C, 420f); p.text(q.third, 650f, y, Paper.title, 164f, ink, C, 420f)
        }
    }
    override fun cut(p: Paper, i: Int) {
        when (i) {
            0 -> { p.glue(p.path { moveTo(-950f, 20f); var x = -950f; var k = 0; while (x < 950f) { lineTo(x, -230f - (k * 61 % 90)); x += 120f; lineTo(min(x, 950f), -430f - (k * 83 % 130)); x += 120f; k++ }; lineTo(950f, -260f); lineTo(950f, 20f); close() }, 0xFF50649A.toInt()); p.glue(p.hills(-950f, 950f) { 220f + 60f * sin(it * 0.006f) + 20f * sin(it * 0.02f) }, 0xFF43578A.toInt()) }
            1 -> p.moon(0f, -660f, 318f, phase, south)
            2, 3 -> { val x0 = if (i == 2) -690f else 650f; val top = if (i == 2) -1030f else -1090f; val r = Random(i + 1); p.glue(p.cloud(x0, top + 170f, 165f), 0xFF6C7DB4.toInt()); for (k in -2..2) { val x = x0 + k * 72f; val y = top + 130f + ((k + 2) * 197 % 480) + r.nextFloat() * 60f; p.line(x, top + 180f, x, y + 80f, 4f, 0xFFE9E4D6.toInt()); p.glue(p.star(x, y + 80f, 36f + (k + 2) * 5f % 17f), if (k % 2 == 0) 0xFFF7D57A.toInt() else 0xFFFFF1C4.toInt(), 0.7f) } }
            4 -> {
                p.glue(p.hills(-960f, 960f) { 160f + 90f * sin(it * 0.0036f - 0.2f) }, 0xFF2F5560.toInt())
                p.glue(p.box(390f, -400f, 650f, -150f), 0xFFE9DFC8.toInt()); p.glue(p.path { addArc(RectF(372f, -548f, 668f, -252f), 180f, 180f); close() }, 0xFFC9C3B4.toInt()); p.flat(p.poly(470f, -404f, 440f, -528f, 500f, -546f, 540f, -404f), 0xFF26324E.toInt()); p.glue(p.poly(480f, -440f, 380f, -545f, 408f, -556f, 512f, -455f), 0xFFC2402F.toInt()); p.glue(p.box(376f, -412f, 664f, -388f), 0xFFA89F8C.toInt())
                p.glue(p.path { moveTo(490f, -150f); lineTo(490f, -250f); quadTo(520f, -286f, 550f, -250f); lineTo(550f, -150f); close() }, 0xFF6C4A38.toInt()); for (s in intArrayOf(-1, 1)) p.flat(p.box(520f + s * 86f - 20f, -330f, 520f + s * 86f + 20f, -276f, 5f), 0xFFFFC95A.toInt())
                p.pine(-800f, -80f, 330f, 0xFF2D5B57.toInt()); p.pine(-650f, -70f, 260f, 0xFF376A62.toInt()); p.pine(820f, -190f, 260f, 0xFF2D5B57.toInt())
            }
            5 -> for (s in intArrayOf(-1, 1)) p.flat(p.box(520f + s * 86f - 20f, -330f, 520f + s * 86f + 20f, -276f, 5f), 0xFFFFB648.toInt())
            6 -> { p.glue(p.hills(-960f, 960f) { 70f + 24f * sin(it * 0.007f + 1f) }, 0xFF274A4E.toInt()); for (k in 0..8) { val x = -880f + k * 215f; if (k != 4) p.pine(x, -40f, 180f + (k * 67 % 90), if (k % 2 == 0) 0xFF2A5650.toInt() else 0xFF35685C.toInt()) }
                // two who came to look
                for (s in intArrayOf(0, 1)) { val x = -70f + s * 90f; p.glue(p.path { moveTo(x - 34f, -50f); quadTo(x - 30f, -150f, x, -150f); quadTo(x + 30f, -150f, x + 34f, -50f); close() }, if (s == 0) 0xFFC94F3D.toInt() else 0xFFE0A33A.toInt()); p.glue(p.circle(x, -172f, 27f), 0xFFF0C7A0.toInt()) } }
            7 -> p.bush(-950f, 1900f, 0xFF2F5C54.toInt(), 15)
        }
    }
}

/** The week as a row of towers, as tall as the hours spent looking at the phone. */
class ScreenPop(val today: String, val note: String, val less: Boolean, val week: List<Pair<String, Float>>, val apps: List<Triple<String, String, Float>>, val unlocks: Int, val lack: Boolean) : PopUp(SPREAD) {
    companion object {
        private val D = floatArrayOf(0.50f, 0.58f, 0.52f, 0.60f, 0.50f, 0.57f, 0.40f)
        val SPREAD = Spread("pantalla", Cut(0.98f, -0.95f, 1.90f, 0.58f, den = 460f), *Array(7) { Cut(D[it], -0.955f + it * 0.273f, 0.272f, 0.92f, den = 620f) }, Cut(0.392f, -0.955f + 6 * 0.273f, 0.272f, 0.92f, glow = true, den = 360f),
            Cut(0.18f, -0.96f, 1.92f, 0.26f, den = 600f), Cut(0.06f, -0.97f, 1.94f, 0.12f, near = true, den = 560f))
        val COLOURS = intArrayOf(0xFF5B8FA8.toInt(), 0xFF7FAE9C.toInt(), 0xFFE0B35A.toInt(), 0xFF8E7BB0.toInt(), 0xFF6AA0B8.toInt(), 0xFFD98B5A.toInt(), 0xFFC2402F.toInt())
        const val FULL = 700f
    }
    override fun far(p: Paper) { ground(p, 0xFFA7B4A0.toInt(), 0xFF8C98A0.toInt()); p.flat(p.box(-1000f, -300f, 1000f, 0f), 0xFF767D8C.toInt()); for (k in 0..9) p.flat(p.box(-960f + k * 200f, -110f, -850f + k * 200f, -86f), 0xFFF3EBD9.toInt()) }
    override fun near(p: Paper) {
        val ink = 0xFF35677F.toInt(); p.frame(ink)
        if (lack) { p.text("Sin acceso al uso", 0f, 760f, Paper.title, 180f, align = C); p.text("Permítelo en los ajustes del fondo", 0f, 950f, Paper.medium, 112f, Paper.SOFT, C); return }
        p.text("Hoy", -830f, 330f, Paper.bold, 120f, Paper.SOFT); p.text(today, -830f, 555f, Paper.title, 220f, ink, L, 1000f, 150f)
        p.text(note, 830f, 330f, Paper.bold, 104f, if (less) 0xFF3C7D6B.toInt() else Paper.RED, R, 1250f, 80f); p.text("$unlocks", 830f, 480f, Paper.title, 130f, align = R); p.text("desbloqueos", 830f, 580f, Paper.medium, 82f, Paper.SOFT, R)
        apps.take(4).forEachIndexed { i, a -> val y = 755f + i * 205f; val w = p.text(a.second, 830f, y, Paper.title, 104f, Paper.SOFT, R); p.text(a.first, -830f, y, Paper.bold, 116f, room = 1600f - w, least = 92f); p.bar(-830f, 830f, y + 62f, a.third, COLOURS[i * 2 % 7], 34f) }
    }
    override fun cut(p: Paper, i: Int) {
        val top = max(1f, week.maxOfOrNull { it.second } ?: 1f)
        fun height(k: Int) = 120f + FULL * 0.98f * ((week.getOrNull(k)?.second ?: 0f) / top)
        fun lights(k: Int, x: Float, h: Float, f: (RectF, Int) -> Unit) { var y = -h + 50f; var n = 0; while (y < -165f) { for (c in -1..1) f(RectF(x + c * 62f - 19f, y, x + c * 62f + 19f, y + 44f), n++ + k * 5); y += 78f } }
        when (i) {
            0 -> { var x = -950f; var k = 0; while (x < 950f) { val w = 90f + (k * 47 % 90); val h = 260f + (k * 91 % 280); p.glue(p.box(x, -h, min(950f, x + w), 20f), if (k % 2 == 0) 0xFFB4C2CC.toInt() else 0xFF9FB1BF.toInt()); x += w - 6f; k++ } }
            in 1..7 -> {
                val k = i - 1; val x = -955f + k * 273f + 136f; val h = height(k); val col = COLOURS[k]
                if (k % 2 == 0) p.glue(p.box(x - 60f, -h - 40f, x + 60f, -h + 10f), Paper.tone(col, 0.82f)) else { p.line(x, -h - 60f, x, -h, 9f, Paper.tone(col, 0.7f)); p.glue(p.box(x - 84f, -h - 20f, x + 84f, -h + 10f), Paper.tone(col, 0.82f)) }
                p.glue(p.box(x - 110f, -h, x + 110f, 20f), col); p.glue(p.box(x - 118f, -h, x + 118f, -h + 22f), Paper.tone(col, 1.2f))
                lights(k, x, h) { r, n -> p.flat(p.box(r.left, r.top, r.right, r.bottom, 5f), if (k == 6) 0xFFFFC95A.toInt() else if (n * 7 % 5 < 2) 0xFFFCEBC0.toInt() else Paper.tone(col, 0.66f)) }
                p.glue(p.box(x - 92f, -134f, x + 92f, 20f, 10f), Paper.CREAM); p.text(week.getOrNull(k)?.first ?: "", x, -26f, Paper.title, 112f, if (k == 6) Paper.RED else Paper.INK, C, 170f, 60f, 1f)
            }
            8 -> lights(6, -955f + 6 * 273f + 136f, height(6)) { r, n -> if (n % 4 != 1) p.flat(p.box(r.left, r.top, r.right, r.bottom, 5f), 0xFFFFB648.toInt()) }
            9 -> { p.flat(p.box(-960f, -18f, 960f, 20f), 0xFFB7A78F.toInt())
                // the tram
                p.glue(p.box(-560f, -196f, 40f, -30f, 34f), 0xFFC94F3D.toInt()); p.glue(p.box(-560f, -96f, 40f, -30f, 14f), 0xFFF3E3C4.toInt()); for (k in 0..4) p.flat(p.box(-522f + k * 110f, -172f, -438f + k * 110f, -106f, 12f), 0xFFD6EAF0.toInt()); for (x in floatArrayOf(-450f, -350f, -170f, -70f)) p.glue(p.circle(x, -26f, 26f), 0xFF35333C.toInt(), 0.5f); p.line(p.path { moveTo(-330f, -196f); lineTo(-260f, -240f); lineTo(-190f, -196f) }, 8f, 0xFF35333C.toInt())
                p.tree(-760f, 0f, 240f, 0xFF6F9F5B.toInt(), 3); p.tree(300f, 0f, 230f, 0xFF7FAE5E.toInt(), 5); p.tree(560f, 0f, 250f, 0xFF6F9F5B.toInt(), 9) }
            10 -> p.bush(-950f, 1900f, 0xFF5E8C54.toInt(), 19)
        }
    }
}

/** A balloon that floats as high as the battery is full. */
class SystemPop(val level: Int, val charging: Boolean, val sub: String, val temp: Int, val disk: Pair<Float, Float>, val ram: Pair<Float, Float>) : PopUp(SPREAD) {
    companion object {
        val SPREAD = Spread("sistema", Cut(0.98f, -0.95f, 1.90f, 0.58f, den = 480f), Cut(0.80f, -0.92f, 0.70f, 0.30f, 0.48f, Cut.DRIFT, den = 560f), Cut(0.42f, -0.36f, 0.72f, 1.17f, 0f, Cut.BOB, den = 660f), Cut(0.415f, -0.12f, 0.24f, 0.90f, 0f, Cut.BOB, glow = true, den = 330f),
            Cut(0.33f, 0.36f, 0.58f, 0.28f, 0.82f, Cut.DRIFT, den = 600f), Cut(0.24f, -0.96f, 1.92f, 0.34f, den = 600f), Cut(0.06f, -0.97f, 1.94f, 0.12f, near = true, den = 560f))
    }
    /** Where the basket hangs. */
    private val z = 90f + 300f * level / 100f
    override fun far(p: Paper) { ground(p, 0xFF9CC3C6.toInt(), 0xFF93B971.toInt()); p.line(p.path { moveTo(-1000f, -700f); cubicTo(-400f, -900f, 200f, -500f, 1000f, -760f) }, 120f, 0xFF6FA9C0.toInt()) }
    override fun near(p: Paper) {
        val ink = 0xFF2D7D86.toInt(); p.frame(ink)
        val w = p.text("$level %", -830f, 480f, Paper.title, 320f, if (level < 20 && !charging) Paper.RED else ink, tall = 1.15f)
        p.text(sub, 830f, 340f, Paper.bold, 122f, Paper.INK, R, 1600f - w, 88f); p.text("$temp grados", 830f, 480f, Paper.medium, 110f, Paper.SOFT, R)
        p.rule(620f, ink)
        for ((i, q) in listOf(Triple("Espacio", disk, 0), Triple("Memoria", ram, 1)).withIndex()) {
            val y = 850f + i * 350f; p.text(q.first, -830f, y, Paper.title, 146f)
            p.text(if (i == 0) "%.0f de %.0f GB".format(java.util.Locale("es", "ES"), q.second.first, q.second.second) else "%.1f de %.0f GB".format(java.util.Locale("es", "ES"), q.second.first, q.second.second), 830f, y, Paper.bold, 116f, Paper.SOFT, R)
            p.bar(-830f, 830f, y + 105f, q.second.first / max(0.1f, q.second.second), if (i == 0) 0xFFD98F2E.toInt() else 0xFF7B5A94.toInt(), 62f)
        }
    }
    override fun cut(p: Paper, i: Int) {
        when (i) {
            0 -> { p.glue(p.path { moveTo(-950f, 20f); lineTo(-950f, -240f); lineTo(-640f, -520f); lineTo(-420f, -300f); lineTo(-160f, -460f); lineTo(180f, -230f); lineTo(520f, -560f); lineTo(950f, -210f); lineTo(950f, 20f); close() }, 0xFF8AA9C4.toInt()); p.flat(p.poly(-640f, -516f, -735f, -432f, -680f, -404f, -640f, -436f, -600f, -400f, -545f, -424f), 0xFFF6F4EE.toInt()); p.flat(p.poly(520f, -556f, 424f, -462f, 478f, -434f, 524f, -470f, 580f, -430f, 634f, -462f), 0xFFF6F4EE.toInt()); p.glue(p.hills(-950f, 950f) { 170f + 60f * sin(it * 0.005f + 1f) }, 0xFF9CC48E.toInt()) }
            1 -> p.glue(p.cloud(-570f, -540f, 260f), 0xFFF6F4EE.toInt())
            2 -> {
                val low = level < 20; val red = if (low) 0xFFC2402F.toInt() else 0xFFE0693F.toInt(); val r = 338f; val cy = -(z + 430f)
                fun gore(k: Float) = p.path { val a = r * k; moveTo(0f, cy - r); cubicTo(a * 1.30f, cy - r, a * 1.36f, cy + r * 0.32f, a * 0.24f, cy + r * 1.0f); lineTo(-a * 0.24f, cy + r * 1.0f); cubicTo(-a * 1.36f, cy + r * 0.32f, -a * 1.30f, cy - r, 0f, cy - r); close() }
                for (s in intArrayOf(-1, 1)) p.line(s * 66f, cy + r * 0.97f, s * 42f, -z - 4f, 7f, 0xFF7A5B40.toInt())
                p.glue(gore(1f), red); p.glue(gore(0.74f), 0xFFF6E7C6.toInt()); p.glue(gore(0.44f), red); p.glue(gore(0.16f), 0xFFF6E7C6.toInt())
                p.glue(p.box(-84f, cy + r * 0.94f, 84f, cy + r * 1.03f, 10f), 0xFF8D6A45.toInt())
                p.glue(p.box(-276f, cy - 104f, 276f, cy + 76f, 60f), Paper.CREAM); p.text("$level %", 0f, cy + 42f, Paper.title, 170f, if (low) Paper.RED else Paper.INK, C, 500f, 100f, 1f)
                p.glue(p.path { moveTo(-62f, -z); lineTo(62f, -z); lineTo(50f, -z + 84f); lineTo(-50f, -z + 84f); close() }, 0xFFB57E48.toInt()); p.line(-56f, -z + 28f, 56f, -z + 28f, 6f, 0xFF8A5C32.toInt()); p.line(-53f, -z + 56f, 53f, -z + 56f, 6f, 0xFF8A5C32.toInt()); p.glue(p.box(-70f, -z - 10f, 70f, -z + 14f, 10f), 0xFFD7A268.toInt())
            }
            3 -> if (charging) { val y = -(z + 54f); p.flat(p.path { moveTo(0f, y - 66f); cubicTo(34f, y - 22f, 30f, y + 22f, 0f, y + 22f); cubicTo(-30f, y + 22f, -34f, y - 22f, 0f, y - 66f); close() }, 0xFFFFA437.toInt()) }
            4 -> p.glue(p.cloud(650f, -870f, 230f), 0xFFFFFDF6.toInt())
            5 -> { p.glue(p.hills(-960f, 960f) { 66f + 34f * sin(it * 0.0052f + 2.6f) }, 0xFF7FA65A.toInt()); p.tree(-800f, -40f, 280f, 0xFF6F9F5B.toInt(), 3); p.tree(-620f, -40f, 220f, 0xFF8AB06A.toInt(), 5); p.pine(780f, -50f, 280f, 0xFF4D8262.toInt()); p.pine(640f, -50f, 220f, 0xFF3F7059.toInt()); p.glue(p.box(300f, -190f, 316f, -40f), 0xFF7A5B40.toInt(), 0.5f); p.glue(p.poly(312f, -190f, 450f, -168f, 450f, -140f, 312f, -116f), 0xFFE0693F.toInt()) }
            6 -> p.bush(-950f, 1900f, 0xFF6E9E52.toInt(), 23)
        }
    }
}
