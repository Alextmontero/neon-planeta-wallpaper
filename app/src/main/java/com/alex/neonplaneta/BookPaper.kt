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
    fun text(s: String, x: Float, y: Float, t: Typeface, size: Float, col: Int = INK, align: Paint.Align = Paint.Align.LEFT, room: Float = 860f, least: Float = size * 0.72f, tall: Float = 1.30f): Float {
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
    /** The great fan at the back: rays of two tones inside a rim of scallops. */
    fun fan(rx: Float, ry: Float, a: Int, b: Int, rim: Int, y0: Float = 200f, n: Int = 15) {
        val o = path { addOval(RectF(-rx * 0.93f, -ry * 0.93f, rx * 0.93f, ry * 0.93f), Path.Direction.CW) }
        for (i in 0..n) { val t = PI.toFloat() * i / n; o.op(circle(cos(t) * rx * 0.90f, -sin(t) * ry * 0.90f, rx * 0.098f), Path.Op.UNION) }
        val low = box(-rx * 1.1f, 0f, rx * 1.1f, ry * 1.2f); o.op(low, Path.Op.DIFFERENCE); glue(o, rim)
        for ((k, q) in floatArrayOf(0.885f, 0.835f).withIndex()) { val e = path { addOval(RectF(-rx * q, -ry * q, rx * q, ry * q), Path.Direction.CW) }; e.op(low, Path.Op.DIFFERENCE); glue(e, if (k == 0) mix(rim, a, 0.55f) else a)
            if (k == 1) { c.save(); c.clipPath(e); val m = 13; for (i in 0 until m) { val t0 = PI.toFloat() * (i + 0.02f) / m; val t1 = PI.toFloat() * (i + 0.52f) / m; flat(poly(0f, -y0, cos(t0) * 3000f, -y0 - sin(t0) * 3000f, cos(t1) * 3000f, -y0 - sin(t1) * 3000f), b) }; c.restore() } }
    }
    fun bricks(x0: Float, y0: Float, x1: Float, y1: Float, col: Int, h: Float = 26f, seed: Int = 1) {
        val r = Random(seed); var y = y0; var k = 0
        while (y < y1) { var x = x0 - (if (k % 2 == 0) 0f else h); while (x < x1) { val w = h * (1.7f + r.nextFloat() * 0.5f); if (r.nextFloat() < 0.55f) { f.reset2(); f.xfermode = over; f.color = tone(col, 0.90f + r.nextFloat() * 0.22f); c.drawPath(box(max(x0, x) + 2f, y + 2f, min(x1, x + w) - 2f, min(y1, y + h) - 2f, 4f), f) }; x += w }; y += h; k++ }
        f.reset2()
    }
    /** Rows of tiles over whatever is already there. */
    fun tiles(x0: Float, y0: Float, x1: Float, y1: Float, col: Int, d: Float = 30f) {
        var y = y1; var k = 0
        while (y > y0 - d) { val p = path { var x = x0 - (if (k % 2 == 0) 0f else d / 2); while (x < x1 + d) { addArc(RectF(x, y - d * 0.5f, x + d, y + d * 0.5f), 0f, 180f); x += d } }; line(p, 4.5f, tone(col, if (k % 2 == 0) 0.76f else 0.82f), true); y -= d * 0.72f; k++ }
    }
    fun window(x: Float, y: Float, w: Float, h: Float, lit: Boolean, frame: Int = 0xFFFFF8EA.toInt(), arch: Boolean = false) {
        fun hole(g: Float) = if (arch) path { moveTo(x - w / 2 - g, y + g); lineTo(x - w / 2 - g, y - h + w / 2); arcTo(RectF(x - w / 2 - g, y - h - g, x + w / 2 + g, y - h + w + g), 180f, 180f); lineTo(x + w / 2 + g, y + g); close() } else box(x - w / 2 - g, y - h - g, x + w / 2 + g, y + g, 3f)
        glue(hole(w * 0.14f), frame, 0.45f); flat(hole(0f), if (lit) 0xFFFFC95A.toInt() else 0xFF4F6A80.toInt()); if (w > 18f) { line(x, y - h, x, y, w * 0.09f, frame); line(x - w / 2, y - h * 0.48f, x + w / 2, y - h * 0.48f, w * 0.09f, frame) }
    }
    fun flag(x: Float, y: Float, w: Float, col: Int) { glue(path { moveTo(x, y); quadTo(x + w * 0.35f, y - w * 0.20f, x + w * 0.6f, y + w * 0.04f); quadTo(x + w * 0.8f, y + w * 0.16f, x + w, y + w * 0.02f); lineTo(x + w * 0.80f, y + w * 0.34f); lineTo(x + w, y + w * 0.62f); quadTo(x + w * 0.7f, y + w * 0.76f, x + w * 0.5f, y + w * 0.60f); quadTo(x + w * 0.3f, y + w * 0.46f, x, y + w * 0.62f); close() }, col, 0.6f) }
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
    fun bushAt(x: Float, y: Float, r: Float, col: Int) = glue(path { addArc(RectF(x - r, y - r, x + r, y + r), 180f, 180f); lineTo(x + r, y + 12f); lineTo(x - r, y + 12f); close() }, col, 0.7f)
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

    // ---- the printed page (0,0 on the spine, where the scene stands; y grows towards the reader, down to 850)
    /** The two panels with what there is to read, over the painted ground. */
    fun panels(col: Int, top: Float = 235f) {
        for (s in intArrayOf(-1, 1)) { val x0 = if (s < 0) -962f else 38f; val x1 = if (s < 0) -38f else 962f
            f.reset2(); f.color = 0x30000000; c.drawPath(box(x0 + 5f, top + 9f, x1 + 7f, 826f, 34f), f)
            flat(box(x0, top, x1, 818f, 34f), CREAM); line(box(x0 + 15f, top + 17f, x1 - 15f, 801f, 24f), 5f, col); line(box(x0 + 25f, top + 28f, x1 - 25f, 790f, 16f), 2.5f, col) }
    }
    fun bar(x0: Float, x1: Float, y: Float, k: Float, col: Int, h: Float = 44f) {
        flat(box(x0, y - h / 2, x1, y + h / 2, h / 2), 0xFFE3D5BC.toInt()); val e = x0 + (x1 - x0) * k.coerceIn(0f, 1f); if (e > x0 + h) flat(box(x0, y - h / 2, e, y + h / 2, h / 2), col)
    }
}

/** What a spread tells: [page] is the print on the two open pages, [cut] each drawing of what rises from them. */
abstract class PopUp(val spread: Spread) {
    abstract fun page(p: Paper)
    abstract fun cut(p: Paper, a: Art)

    fun paint(c: Canvas) {
        val p = Paper(c)
        c.save(); c.clipRect(0f, 0f, Spread.PAGE_W, Spread.PAGE_H); c.scale(Spread.PAGE_W / 2000f, Spread.PAGE_H / 1550f); c.drawColor(Paper.CREAM); c.translate(1000f, 700f); page(p); c.restore()
        for (q in spread.arts) { c.save(); c.translate(q.ax, q.ay); c.clipRect(0f, 0f, q.aw, q.ah); c.scale(q.aw / q.w / 1000f, q.aw / q.w / 1000f); c.translate(-q.x * 1000f, (q.z + q.h) * 1000f); cut(p, q); c.restore() }
    }
    protected fun ground(p: Paper, a: Int, b: Int) { val r = p.box(-1000f, -700f, 1000f, 850f); p.flat(r, a); p.wash(r, -700f, 850f, a, b) }
    protected val R = Paint.Align.RIGHT; protected val C = Paint.Align.CENTER; protected val L = Paint.Align.LEFT
}
