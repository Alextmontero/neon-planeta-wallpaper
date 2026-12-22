package com.alex.neonplaneta

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Widgets woven into the rug: 1120 x 1000, big plain shapes in wool colours inside a kilim border. */
object Rug {
    const val W = 1120f
    const val H = 1000f
    const val L = 138f
    const val R = 982f
    const val CX = 560f
    const val CREAM = 0xFFF1E4C6.toInt()
    const val OCHRE = 0xFFE3A63C.toInt()
    const val BRICK = 0xFFB8432A.toInt()
    const val BLUE = 0xFF27486B.toInt()
    const val GREEN = 0xFF2F5A44.toInt()
    const val WINE = 0xFF6E1F2C.toInt()
    const val NIGHT = 0xFF1C2447.toInt()
    const val COAL = 0xFF33302F.toInt()
    const val RUST = 0xFF97472A.toInt()
    const val TEAL = 0xFF215A5E.toInt()

    lateinit var bold: Typeface
    lateinit var plain: Typeface
    fun init(ctx: Context) {
        if (::bold.isInitialized) return
        bold = Typeface.createFromAsset(ctx.assets, "fonts/Fraunces-Bold.ttf")
        plain = Typeface.createFromAsset(ctx.assets, "fonts/Fraunces-Medium.ttf")
    }

    fun text(size: Float, color: Int = CREAM, align: Paint.Align = Paint.Align.LEFT, heavy: Boolean = true) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = if (heavy) bold else plain; textSize = size; this.color = color; textAlign = align }

    private fun tri(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, p: Paint) =
        c.drawPath(Path().apply { moveTo(x0, y0); lineTo(x1, y1); lineTo(x2, y2); close() }, p)

    /** The field and its border: a band of diamonds between two rows of teeth. */
    fun ground(c: Canvas, field: Int, a: Int, b: Int) {
        c.drawColor(CREAM)
        val pf = Ink.fill(field); val pa = Ink.fill(a); val pb = Ink.fill(b); val pc = Ink.fill(CREAM)
        c.drawRect(14f, 14f, W - 14f, H - 14f, pa)
        c.drawRect(24f, 24f, W - 24f, H - 24f, pc)
        c.drawRect(98f, 98f, W - 98f, H - 98f, pf)
        val nx = 22; val ny = 20
        fun band(n: Int, len: Float, put: (Float, Float) -> FloatArray) {
            val s = len / n
            for (i in 0 until n) {
                val m = (i + 0.5f) * s
                fun q(u: Float, v: Float) = put(24f + m + u * s, v)
                val d = arrayOf(q(-0.42f, 61f), q(0f, 40f), q(0.42f, 61f), q(0f, 82f))
                c.drawPath(Path().apply { moveTo(d[0][0], d[0][1]); for (k in 1..3) lineTo(d[k][0], d[k][1]); close() }, if (i % 2 == 0) pa else pb)
                val e = arrayOf(q(-0.17f, 61f), q(0f, 52f), q(0.17f, 61f), q(0f, 70f))
                c.drawPath(Path().apply { moveTo(e[0][0], e[0][1]); for (k in 1..3) lineTo(e[k][0], e[k][1]); close() }, pc)
                val t = arrayOf(q(-0.5f, 98f), q(0f, 84f), q(0.5f, 98f)); tri(c, t[0][0], t[0][1], t[1][0], t[1][1], t[2][0], t[2][1], pf)
                val o = arrayOf(q(-0.5f, 24f), q(0f, 37f), q(0.5f, 24f)); tri(c, o[0][0], o[0][1], o[1][0], o[1][1], o[2][0], o[2][1], pb)
            }
        }
        band(nx, W - 48f) { u, v -> floatArrayOf(u, v) }
        band(nx, W - 48f) { u, v -> floatArrayOf(u, H - v) }
        band(ny, H - 48f) { u, v -> floatArrayOf(v, u) }
        band(ny, H - 48f) { u, v -> floatArrayOf(W - v, u) }
        for (x in floatArrayOf(24f, W - 98f)) for (y in floatArrayOf(24f, H - 98f)) {
            c.drawRect(x, y, x + 74f, y + 74f, pb)
            c.drawPath(Path().apply { moveTo(x + 37f, y + 8f); lineTo(x + 66f, y + 37f); lineTo(x + 37f, y + 66f); lineTo(x + 8f, y + 37f); close() }, pc)
            c.drawPath(Path().apply { moveTo(x + 37f, y + 22f); lineTo(x + 52f, y + 37f); lineTo(x + 37f, y + 52f); lineTo(x + 22f, y + 37f); close() }, pa)
        }
    }

    /** A row of small diamonds, instead of a line. */
    fun rule(c: Canvas, y: Float, color: Int, x0: Float = L, x1: Float = R) {
        val n = ((x1 - x0) / 26f).toInt(); val s = (x1 - x0) / n; val p = Ink.fill(color)
        for (i in 0 until n) { val x = x0 + (i + 0.5f) * s; c.drawPath(Path().apply { moveTo(x - 9f, y); lineTo(x, y - 7f); lineTo(x + 9f, y); lineTo(x, y + 7f); close() }, p) }
    }

    fun bar(c: Canvas, x0: Float, x1: Float, y: Float, h: Float, frac: Float, color: Int, back: Int) {
        c.drawRect(x0, y, x1, y + h, Ink.fill(back)); c.drawRect(x0, y, x0 + (x1 - x0) * frac.coerceIn(0f, 1f), y + h, Ink.fill(color))
    }

    fun message(c: Canvas, title: String, sub: String) {
        val a = text(96f, CREAM, Paint.Align.CENTER); c.drawText(Ink.shrink(title, a, R - L, 60f), CX, 500f, a)
        val b = text(58f, OCHRE, Paint.Align.CENTER, false); c.drawText(Ink.shrink(sub, b, R - L, 44f), CX, 590f, b)
    }

    fun weatherIcon(c: Canvas, code: Int, day: Boolean, cx: Float, cy: Float, s: Float) {
        fun sun(x: Float, y: Float, r: Float) {
            if (day) {
                val p = Ink.fill(OCHRE)
                for (k in 0 until 12) { val a = k * Math.PI.toFloat() / 6; c.drawPath(Path().apply { moveTo(x + cos(a) * r * 1.65f, y + sin(a) * r * 1.65f); lineTo(x + cos(a - 0.2f) * r * 1.12f, y + sin(a - 0.2f) * r * 1.12f); lineTo(x + cos(a + 0.2f) * r * 1.12f, y + sin(a + 0.2f) * r * 1.12f); close() }, p) }
                c.drawCircle(x, y, r, p); c.drawCircle(x, y, r * 0.62f, Ink.fill(BRICK))
            } else {
                val m = Path().apply { addCircle(x, y, r * 1.2f, Path.Direction.CW) }
                m.op(Path().apply { addCircle(x + r * 0.6f, y - r * 0.35f, r, Path.Direction.CW) }, Path.Op.DIFFERENCE); c.drawPath(m, Ink.fill(OCHRE))
            }
        }
        fun cloud(x: Float, y: Float, k: Float, col: Int) {
            val p = Ink.fill(col); c.drawCircle(x - k * 0.5f, y, k * 0.42f, p); c.drawCircle(x, y - k * 0.28f, k * 0.56f, p); c.drawCircle(x + k * 0.55f, y, k * 0.40f, p); c.drawRect(x - k * 0.5f, y, x + k * 0.55f, y + k * 0.41f, p)
        }
        val soft = 0xFFC9D2D6.toInt()
        when (Icons.kindFor(code)) {
            Icons.Kind.CLEAR -> sun(cx, cy, s * 0.52f)
            Icons.Kind.PARTLY -> { sun(cx + s * 0.32f, cy - s * 0.30f, s * 0.40f); cloud(cx - s * 0.12f, cy + s * 0.22f, s * 0.92f, CREAM) }
            Icons.Kind.CLOUD -> { cloud(cx + s * 0.25f, cy - s * 0.25f, s * 0.75f, soft); cloud(cx - s * 0.12f, cy + s * 0.18f, s * 0.95f, CREAM) }
            Icons.Kind.FOG -> for (k in -2..2) c.drawRect(cx - s * (if (k % 2 == 0) 0.85f else 0.65f), cy + k * s * 0.30f - s * 0.07f, cx + s * (if (k % 2 == 0) 0.65f else 0.85f), cy + k * s * 0.30f + s * 0.07f, Ink.fill(if (k % 2 == 0) CREAM else soft))
            Icons.Kind.RAIN -> { cloud(cx, cy - s * 0.22f, s, CREAM); for (k in -1..1) c.drawLine(cx + k * s * 0.42f + s * 0.06f, cy + s * 0.42f, cx + k * s * 0.42f - s * 0.10f, cy + s * 0.92f, Ink.line(0xFF7FB4D6.toInt(), s * 0.12f)) }
            Icons.Kind.SNOW -> { cloud(cx, cy - s * 0.22f, s, CREAM); for (k in -1..1) { val x = cx + k * s * 0.44f; val y = cy + s * (0.62f + 0.14f * abs(k)); c.drawPath(Path().apply { moveTo(x, y - s * 0.15f); lineTo(x + s * 0.15f, y); lineTo(x, y + s * 0.15f); lineTo(x - s * 0.15f, y); close() }, Ink.fill(CREAM)) } }
            Icons.Kind.STORM -> { cloud(cx, cy - s * 0.22f, s, soft); c.drawPath(Path().apply { moveTo(cx + s * 0.14f, cy + s * 0.05f); lineTo(cx - s * 0.24f, cy + s * 0.55f); lineTo(cx, cy + s * 0.55f); lineTo(cx - s * 0.12f, cy + s * 0.98f); lineTo(cx + s * 0.30f, cy + s * 0.38f); lineTo(cx + s * 0.05f, cy + s * 0.38f); close() }, Ink.fill(OCHRE)) }
        }
    }
}

class RugWeather(private val ctx: Context, private val src: WeatherSource) : InkWidget(Prefs.P_WEATHER) {
    override fun stamp() = minute() * 1000 + src.version
    override fun tick() = src.tick()
    override fun draw(c: Canvas) {
        Rug.ground(c, Rug.BLUE, Rug.BRICK, Rug.OCHRE)
        val now = Calendar.getInstance()
        val t = Rug.text(330f, Rug.CREAM, Paint.Align.CENTER)
        c.drawText(SimpleDateFormat(if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm", Ink.ES).format(now.time), Rug.CX, 392f, t)
        val d = Rug.text(70f, Rug.OCHRE, Paint.Align.CENTER)
        c.drawText(Ink.shrink(SimpleDateFormat("EEEE, d 'de' MMMM", Ink.ES).format(now.time), d, Rug.R - Rug.L, 50f), Rug.CX, 494f, d)
        Rug.rule(c, 540f, Rug.CREAM)
        val place = Prefs.place(ctx); val w = WidgetData.weather(src.raw, 3)
        if (place == null || w == null) {
            c.drawText(if (place == null) "Elige tu ciudad" else "Mirando el cielo…", Rug.CX, 690f, Rug.text(82f, Rug.CREAM, Paint.Align.CENTER))
            c.drawText(if (place == null) "en los ajustes del fondo" else place.name, Rug.CX, 780f, Rug.text(58f, Rug.OCHRE, Paint.Align.CENTER, false)); return
        }
        Rug.weatherIcon(c, w.code, w.day, 238f, 672f, 104f)
        c.drawText("${w.temp}°", 366f, 730f, Rug.text(180f))
        val s = Rug.text(56f, Rug.CREAM, Paint.Align.LEFT, false)
        c.drawText(Ink.shrink("${Icons.describe(w.code)} · ${place.name}", s, 530f, 42f), Rug.L, 826f, s)
        w.slots.forEachIndexed { i, q ->
            val y = 646f + i * 84f
            c.drawText("${q.hour} h", 716f, y, Rug.text(60f, Rug.OCHRE)); c.drawText("${q.temp}°", Rug.R, y, Rug.text(68f, Rug.CREAM, Paint.Align.RIGHT))
        }
    }
}

class RugMusic(private val music: MusicTracker) : InkWidget(Prefs.P_MUSIC) {
    private var artSrc: android.graphics.Bitmap? = null
    private var art: android.graphics.Bitmap? = null
    override fun stamp(): Long { val s = music.snapshot(); return music.version * 1_000_000L + (music.positionMs() / 1000) * 2 + if (s.playing) 1 else 0 }
    override fun draw(c: Canvas) {
        Rug.ground(c, Rug.WINE, Rug.OCHRE, Rug.TEAL)
        val s = music.snapshot()
        if (!s.hasSession) { Rug.message(c, "Sin música", "pon algo a sonar"); return }
        if (s.art !== artSrc) {
            artSrc = s.art
            // the cover, knotted: as many stitches as the rug has
            art = s.art?.let { a -> try { val m = min(a.width, a.height); android.graphics.Bitmap.createScaledBitmap(android.graphics.Bitmap.createBitmap(a, (a.width - m) / 2, (a.height - m) / 2, m, m), 52, 52, true) } catch (_: Exception) { null } }
        }
        val a = art
        val x0 = if (a != null) 470f else Rug.L
        if (a != null) { c.drawRect(Rug.L, 150f, Rug.L + 292f, 442f, Ink.fill(Rug.CREAM)); c.drawBitmap(a, null, RectF(Rug.L + 14f, 164f, Rug.L + 278f, 428f), Paint()) }
        val t = Rug.text(96f)
        val title = s.title.ifEmpty { "Sin título" }
        if (t.measureText(title) > Rug.R - x0) t.textSize = 78f
        val ls = Ink.lines(title, t, Rug.R - x0, 2)
        ls.forEachIndexed { i, l -> c.drawText(l, x0, (if (ls.size > 1) 236f else 280f) + i * 86f, t) }
        val b = Rug.text(62f, Rug.OCHRE, Paint.Align.LEFT, false)
        c.drawText(Ink.shrink(s.artist, b, Rug.R - x0, 46f), x0, if (ls.size > 1) 412f else 372f, b)
        val f = if (s.durationMs > 0) music.positionMs().toFloat() / s.durationMs else 0f
        Rug.bar(c, Rug.L, Rug.R, 520f, 30f, f, Rug.OCHRE, 0xFF4A121C.toInt())
        c.drawText(WidgetData.mmss(music.positionMs()), Rug.L, 616f, Rug.text(56f, Rug.CREAM))
        if (s.durationMs > 0) c.drawText(WidgetData.mmss(s.durationMs), Rug.R, 616f, Rug.text(56f, Rug.CREAM, Paint.Align.RIGHT))
        val y = 760f; val p = Ink.fill(Rug.CREAM)
        for (g in intArrayOf(-1, 1)) for (o in intArrayOf(0, 1)) { val x = Rug.CX + g * (250f + o * 52f); c.drawPath(Path().apply { moveTo(x + g * 30f, y); lineTo(x - g * 24f, y - 46f); lineTo(x - g * 24f, y + 46f); close() }, p) }
        c.drawPath(Path().apply { moveTo(Rug.CX - 112f, y); lineTo(Rug.CX, y - 112f); lineTo(Rug.CX + 112f, y); lineTo(Rug.CX, y + 112f); close() }, Ink.fill(Rug.OCHRE))
        val k = Ink.fill(Rug.WINE)
        if (s.playing) { c.drawRect(Rug.CX - 34f, y - 42f, Rug.CX - 10f, y + 42f, k); c.drawRect(Rug.CX + 10f, y - 42f, Rug.CX + 34f, y + 42f, k) }
        else c.drawPath(Path().apply { moveTo(Rug.CX - 24f, y - 42f); lineTo(Rug.CX + 42f, y); lineTo(Rug.CX - 24f, y + 42f); close() }, k)
    }
    override fun onTap(ctx: Context, x: Float, y: Float): Boolean {
        if (!music.snapshot().hasSession) return false
        if (y > 630f) when { x < Rug.CX - 140f -> music.previous(); x > Rug.CX + 140f -> music.next(); else -> music.playPause() }
        else if (y < 460f) music.openApp() else return false
        return true
    }
}

class RugAgenda(private val ctx: Context, private val src: AgendaSource) : InkWidget(Prefs.P_AGENDA) {
    override fun stamp() = minute() * 1000 + src.version + if (src.hasPermission()) 500 else 0
    override fun tick() = src.tick()
    override fun onShown() = src.invalidate()
    override fun onTap(ctx: Context, x: Float, y: Float): Boolean { WidgetData.openCalendar(ctx); return true }
    override fun draw(c: Canvas) {
        Rug.ground(c, Rug.GREEN, Rug.BRICK, Rug.OCHRE)
        val now = System.currentTimeMillis()
        c.drawText("Hoy", Rug.L, 226f, Rug.text(112f)); c.drawText(SimpleDateFormat("EEEE d", Ink.ES).format(Date(now)), Rug.R, 222f, Rug.text(60f, Rug.OCHRE, Paint.Align.RIGHT))
        Rug.rule(c, 268f, Rug.CREAM)
        if (!src.hasPermission()) { Rug.message(c, "Sin calendario", "permítelo en los ajustes"); return }
        val evs = src.today.filter { it.end > now || it.allDay }.take(5)
        if (evs.isEmpty()) Rug.message(c, "Nada más por hoy", "día libre")
        val step = if (evs.size > 4) 98f else 112f
        // long titles take a second line while there is room for it
        var y = 362f; var room = 446f - (evs.size - 1) * step
        evs.forEachIndexed { i, e ->
            val col = if (i == 0) Rug.OCHRE else Rug.CREAM
            val hp = Rug.text(68f, col); val hour = if (e.allDay) "Hoy" else Ink.hm(ctx, e.begin); c.drawText(hour, Rug.L, y, hp)
            val x = max(Rug.L + 206f, Rug.L + hp.measureText(hour) + 28f); val t = Rug.text(72f, col, Paint.Align.LEFT, i == 0)
            val w = Rug.R - x
            if (t.measureText(e.title) * 56f / 72f > w && room >= 66f) {
                t.textSize = 60f; Ink.lines(e.title, t, w, 2).forEachIndexed { k, l -> if (k > 0) { y += 66f; room -= 66f }; c.drawText(l, x, y, t) }
            } else c.drawText(Ink.shrink(e.title, t, w, 46f), x, y, t)
            y += step
        }
        src.tomorrow?.let { val t = Rug.text(54f, Rug.OCHRE, Paint.Align.CENTER, false); c.drawText(Ink.shrink("Mañana ${if (it.allDay) "" else Ink.hm(ctx, it.begin)} ${it.title}", t, Rug.R - Rug.L, 42f), Rug.CX, 862f, t) }
    }
}

class RugReminders(private val ctx: Context) : InkWidget(Prefs.P_REMIND) {
    override fun stamp() = minute() * 10_000L + ReminderStore.version(ctx)
    override fun draw(c: Canvas) {
        Rug.ground(c, Rug.RUST, Rug.BLUE, Rug.OCHRE)
        val list = ReminderStore.all(ctx)
        c.drawText("Pendiente", Rug.L, 226f, Rug.text(108f)); c.drawText(if (list.isEmpty()) "todo hecho" else "${list.size}", Rug.R, 222f, Rug.text(72f, Rug.OCHRE, Paint.Align.RIGHT))
        Rug.rule(c, 268f, Rug.CREAM)
        if (list.isEmpty()) Rug.message(c, "Nada por hacer", "a dormir la siesta")
        val end = WidgetData.endOfDay()
        list.take(ROWS).forEachIndexed { i, r ->
            val y = Y0 + i * DY
            c.drawRect(Rug.L, y - 32f, Rug.L + 64f, y + 32f, Ink.fill(Rug.CREAM)); c.drawRect(Rug.L + 13f, y - 19f, Rug.L + 51f, y + 19f, Ink.fill(Rug.RUST))
            val t = Rug.text(68f); c.drawText(Ink.shrink(r.text, t, Rug.R - Rug.L - 96f, 44f), Rug.L + 96f, y + if (r.due > 0) 2f else 22f, t)
            if (r.due > 0) c.drawText(ReminderStore.whenText(ctx, r.due), Rug.L + 96f, y + 54f, Rug.text(48f, if (r.due <= end) Rug.OCHRE else Rug.CREAM, Paint.Align.LEFT, false))
        }
        c.drawText("+  Añadir", Rug.CX, 866f, Rug.text(74f, Rug.OCHRE, Paint.Align.CENTER))
    }
    override fun onTap(ctx: Context, x: Float, y: Float): Boolean {
        if (y > 790f) { WidgetData.addReminder(ctx); return true }
        val list = ReminderStore.all(ctx); val i = floor((y - (Y0 - DY / 2)) / DY).toInt()
        if (x < Rug.L + 100f && i in 0 until min(ROWS, list.size)) { ReminderStore.complete(ctx, list[i].id); return true }
        return false
    }
    companion object { const val ROWS = 4; const val Y0 = 346f; const val DY = 122f }
}

class RugScreen(private val src: ScreenTimeSource) : InkWidget(Prefs.P_SCREEN) {
    override fun stamp() = src.version * 10L + if (src.hasPermission()) 1 else 0
    override fun tick() = src.tick()
    override fun onShown() = src.invalidate()
    override fun draw(c: Canvas) {
        Rug.ground(c, Rug.TEAL, Rug.OCHRE, Rug.BRICK)
        if (!src.hasPermission()) { Rug.message(c, "Sin acceso al uso", "permítelo en los ajustes"); return }
        c.drawText("Pantalla hoy", Rug.CX, 200f, Rug.text(62f, Rug.OCHRE, Paint.Align.CENTER))
        val t = Rug.text(158f, Rug.CREAM, Paint.Align.CENTER); c.drawText(Ink.shrink(Ink.dur(src.todayMs), t, Rug.R - Rug.L, 100f), Rug.CX, 346f, t)
        val avg = src.weekAvgMs
        if (avg > 0) { val p = ((src.todayMs - avg) * 100 / avg).toInt(); c.drawText("${abs(p)} % ${if (p >= 0) "más" else "menos"} que tu media", Rug.CX, 422f, Rug.text(54f, Rug.CREAM, Paint.Align.CENTER, false)) }
        val apps = src.top.take(4); val top = apps.firstOrNull()?.ms?.coerceAtLeast(1L) ?: 1L
        apps.forEachIndexed { i, a ->
            val y = 512f + i * 96f; val d = Ink.dur(a.ms); val dp = Rug.text(52f, Rug.OCHRE, Paint.Align.RIGHT); c.drawText(d, Rug.R, y, dp)
            val l = Rug.text(58f); c.drawText(Ink.fit(a.label, l, Rug.R - Rug.L - dp.measureText(d) - 26f), Rug.L, y, l)
            Rug.bar(c, Rug.L, Rug.R, y + 14f, 20f, a.ms / top.toFloat(), if (i == 0) Rug.OCHRE else Rug.CREAM, 0xFF143C40.toInt())
        }
        c.drawText("${src.unlocks} desbloqueos", Rug.CX, 882f, Rug.text(52f, Rug.CREAM, Paint.Align.CENTER, false))
    }
}

class RugSky(private val ctx: Context) : InkWidget(Prefs.P_SKY) {
    override fun stamp() = minute()
    override fun draw(c: Canvas) {
        Rug.ground(c, Rug.NIGHT, Rug.OCHRE, Rug.TEAL)
        val s = WidgetData.sky(ctx)
        val r = kotlin.random.Random(9); val st = Ink.fill(0xFF8FA0D0.toInt())
        repeat(34) { val x = 120f + r.nextFloat() * 880f; val y = 120f + r.nextFloat() * 760f; val k = 5f + r.nextFloat() * 5f
            if ((x > 470f && y in 190f..480f) || (y > 560f && (x < 370f || x > 440f)) || (x > 660f && y > 550f)) return@repeat     // never on the letters
            c.drawPath(Path().apply { moveTo(x, y - k); lineTo(x + k, y); lineTo(x, y + k); lineTo(x - k, y); close() }, st) }
        val cx = 306f; val cy = 318f; val R = 150f
        val disc = Path().apply { addCircle(cx, cy, R, Path.Direction.CW) }
        val k = cos(2 * Math.PI * s.phase).toFloat(); val right = (s.phase < 0.5) != s.south
        val lit = Path().apply { addArc(RectF(cx - R, cy - R, cx + R, cy + R), if (right) -90f else 90f, 180f); close() }
        lit.op(Path().apply { addOval(RectF(cx - R * abs(k), cy - R, cx + R * abs(k), cy + R), Path.Direction.CW) }, if (k < 0) Path.Op.UNION else Path.Op.DIFFERENCE)
        c.drawPath(disc, Ink.fill(0xFF36406E.toInt())); c.drawPath(lit, Ink.fill(Rug.CREAM))
        c.save(); c.clipPath(lit); val sea = Ink.fill(0xFFD5C39B.toInt())
        for (m in arrayOf(floatArrayOf(-0.30f, -0.42f, 0.32f, 0.26f), floatArrayOf(0.20f, -0.34f, 0.22f, 0.18f), floatArrayOf(0.40f, -0.04f, 0.25f, 0.19f), floatArrayOf(-0.58f, 0.02f, 0.24f, 0.36f), floatArrayOf(-0.20f, 0.30f, 0.24f, 0.17f)))
            c.drawOval(RectF(cx + (m[0] - m[2]) * R, cy + (m[1] - m[3]) * R, cx + (m[0] + m[2]) * R, cy + (m[1] + m[3]) * R), sea)
        c.restore()
        val t = Rug.text(86f); val ls = Ink.lines(s.name, t, Rug.R - 500f, 2); ls.forEachIndexed { i, l -> c.drawText(l, 500f, 290f + i * 88f, t) }
        c.drawText("${s.lit} % de luz", 500f, 290f + ls.size * 88f - 4f, Rug.text(60f, Rug.OCHRE, Paint.Align.LEFT, false))
        Rug.rule(c, 540f, Rug.OCHRE)
        c.drawText("sale", 700f, 624f, Rug.text(54f, Rug.OCHRE, Paint.Align.RIGHT, false)); c.drawText("se pone", Rug.R, 624f, Rug.text(54f, Rug.OCHRE, Paint.Align.RIGHT, false))
        for ((i, q) in listOf(Triple("Sol", s.sunRise, s.sunSet), Triple("Luna", s.moonRise, s.moonSet)).withIndex()) {
            val y = 726f + i * 110f; c.drawText(q.first, Rug.L, y, Rug.text(84f)); c.drawText(q.second, 700f, y, Rug.text(84f, Rug.CREAM, Paint.Align.RIGHT)); c.drawText(q.third, Rug.R, y, Rug.text(84f, Rug.CREAM, Paint.Align.RIGHT))
        }
    }
}

class RugSystem(private val ctx: Context) : InkWidget(Prefs.P_SYSTEM) {
    override fun stamp() = minute()
    override fun draw(c: Canvas) {
        Rug.ground(c, Rug.COAL, Rug.BRICK, Rug.TEAL)
        val s = WidgetData.system(ctx)
        val low = s.level <= 20 && !s.charging
        val t = Rug.text(230f, if (low) 0xFFE8674A.toInt() else Rug.CREAM, Paint.Align.CENTER); c.drawText("${s.level} %", Rug.CX, 340f, t)
        // ten woven blocks of charge
        for (i in 0 until 10) { val x = Rug.L + i * (Rug.R - Rug.L) / 10f; c.drawRect(x + 5f, 392f, x + (Rug.R - Rug.L) / 10f - 5f, 452f, Ink.fill(if (i * 10 < s.level) (if (low) Rug.BRICK else Rug.OCHRE) else 0xFF4C4744.toInt())) }
        val sub = if (s.charging) (if (s.fullInMs > 0) "Cargando · lleno en ${Ink.dur(s.fullInMs)}" else "Cargando") else if (low) "El gato y yo tenemos sueño" else "Batería"
        val b = Rug.text(58f, Rug.OCHRE, Paint.Align.CENTER, false); c.drawText(Ink.shrink("$sub · ${s.temp}°", b, Rug.R - Rug.L, 44f), Rug.CX, 540f, b)
        for ((i, q) in listOf(Triple("Espacio", s.diskUsed, s.diskTotal), Triple("Memoria", s.ramUsed, s.ramTotal)).withIndex()) {
            val y = 668f + i * 134f; c.drawText(q.first, Rug.L, y, Rug.text(70f))
            c.drawText(if (i == 0) "%.0f de %.0f GB".format(Ink.ES, q.second, q.third) else "%.1f de %.0f GB".format(Ink.ES, q.second, q.third), Rug.R, y, Rug.text(58f, Rug.CREAM, Paint.Align.RIGHT, false))
            Rug.bar(c, Rug.L, Rug.R, y + 20f, 30f, q.second / q.third, if (q.second / q.third > 0.9f) Rug.BRICK else 0xFF5FA3A6.toInt(), 0xFF4C4744.toInt())
        }
    }
}
