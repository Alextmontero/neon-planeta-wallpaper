package com.alex.neonplaneta

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** The channels of the 80s set: 1024 x 768 pages in a terminal typeface, with pictures made of big pixels. */
object Tv {
    const val W = 1024f
    const val H = 768f
    const val L = 104f
    const val R = 920f
    const val WHITE = 0xFFF2F4FF.toInt()
    const val YELLOW = 0xFFFFE66B.toInt()
    const val AMBER = 0xFFFFB14A.toInt()
    const val PINK = 0xFFFF7FB4.toInt()
    const val CYAN = 0xFF7FE7FF.toInt()
    const val GREEN = 0xFF9FF0B8.toInt()
    const val RED = 0xFFFF6A55.toInt()

    lateinit var font: Typeface
    fun init(ctx: Context) { if (!::font.isInitialized) font = Typeface.createFromAsset(ctx.assets, "fonts/VT323.ttf") }

    fun text(size: Float, color: Int = WHITE, align: Paint.Align = Paint.Align.LEFT) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font; textSize = size; this.color = color; textAlign = align }

    fun up(s: String) = s.uppercase(Ink.ES)

    fun back(c: Canvas, inner: Int, outer: Int) = c.drawRect(0f, 0f, W, H, Paint().apply {
        shader = RadialGradient(W / 2, H * 0.45f, W * 0.62f, inner, outer, Shader.TileMode.CLAMP)
    })

    fun header(c: Canvas, channel: Int, right: String, color: Int) {
        c.drawText("CANAL $channel", L, 108f, text(56f, color))
        c.drawText(up(right), R, 108f, text(56f, color, Paint.Align.RIGHT))
    }

    fun rule(c: Canvas, y: Float, color: Int) = c.drawRect(L, y, R, y + 6f, Ink.fill(color))

    fun bar(c: Canvas, x0: Float, x1: Float, y: Float, h: Float, frac: Float, color: Int) {
        c.drawRect(x0, y, x1, y + h, Ink.fill(0x33FFFFFF))
        c.drawRect(x0, y, x0 + (x1 - x0) * frac.coerceIn(0f, 1f), y + h, Ink.fill(color))
    }

    fun message(c: Canvas, title: String, sub: String, color: Int) {
        val a = text(110f, WHITE, Paint.Align.CENTER)
        c.drawText(Ink.shrink(up(title), a, R - L, 70f), W / 2, 400f, a)
        val b = text(60f, color, Paint.Align.CENTER)
        c.drawText(Ink.shrink(up(sub), b, R - L, 44f), W / 2, 480f, b)
    }

    /** A picture of w x h big pixels; [f] gives the colour of each one, 0 for none. */
    inline fun pixels(c: Canvas, x: Float, y: Float, px: Float, w: Int, h: Int, f: (Int, Int) -> Int) {
        val p = Paint()
        for (j in 0 until h) for (i in 0 until w) {
            val k = f(i, j)
            if (k != 0) { p.color = k; c.drawRect(x + i * px, y + j * px, x + (i + 1) * px, y + (j + 1) * px, p) }
        }
    }

    fun weatherIcon(c: Canvas, code: Int, day: Boolean, x: Float, y: Float, px: Float) {
        val kind = Icons.kindFor(code)
        fun disc(i: Int, j: Int, cx: Float, cy: Float, r: Float) = (i + 0.5f - cx) * (i + 0.5f - cx) + (j + 0.5f - cy) * (j + 0.5f - cy) < r * r
        fun cloud(i: Int, j: Int, dx: Int, dy: Int): Boolean {
            val a = i - dx; val b = j - dy
            return disc(a, b, 4.5f, 6.5f, 3.4f) || disc(a, b, 9f, 5f, 4.5f) || disc(a, b, 14f, 6.8f, 3.2f) || (b in 6..9 && a in 4..14)
        }
        fun orb(i: Int, j: Int, cx: Float, cy: Float, r: Float): Int {
            if (day) {
                if (disc(i, j, cx, cy, r)) return AMBER.let { if (disc(i, j, cx - 0.6f, cy - 0.6f, r - 1.2f)) 0xFFFFD54A.toInt() else it }
                val dx = i + 0.5f - cx; val dy = j + 0.5f - cy
                val d = sqrt(dx * dx + dy * dy)
                val ray = min(min(abs(dx), abs(dy)), abs(abs(dx) - abs(dy)) * 0.8f) < 0.75f
                return if (d > r + 1.3f && d < r + 3.6f && ray) 0xFFFFD54A.toInt() else 0
            }
            return if (disc(i, j, cx, cy, r + 0.6f) && !disc(i, j, cx + r * 0.55f, cy - r * 0.35f, r * 0.92f)) 0xFFFFF0B8.toInt() else 0
        }
        val grey = 0xFFDDE6F5.toInt(); val dark = 0xFF9DB0CC.toInt()
        val t = when (kind) { Icons.Kind.CLEAR -> 0; Icons.Kind.PARTLY -> 1; Icons.Kind.CLOUD -> 2; Icons.Kind.FOG -> 3; Icons.Kind.RAIN -> 4; Icons.Kind.SNOW -> 5; Icons.Kind.STORM -> 6 }
        pixels(c, x, y, px, 20, 18) { i, j ->
            when (t) {
                0 -> orb(i, j, 10f, 9f, 5f)
                1 -> if (cloud(i, j, 1, 7)) (if (j > 14) dark else grey) else orb(i, j, 12.5f, 6f, 3.8f)
                2 -> if (cloud(i, j, 0, 5)) (if (j > 12) dark else grey) else if (cloud(i, j, 3, 1)) dark else 0
                3 -> if (j % 4 == 1 && i > (j / 4) % 2 * 2 && i < 18 + (j / 4) % 2 * 2) grey else 0
                4 -> if (cloud(i, j, 1, 0)) (if (j > 7) dark else grey) else if (j in 11..16 && (i + j / 2) % 5 == 1 && i in 4..16) CYAN else 0
                5 -> if (cloud(i, j, 1, 0)) (if (j > 7) dark else grey) else if ((j == 12 && i % 6 == 4) || (j == 15 && i % 6 == 1 && i > 2)) WHITE else 0
                else -> if (j in 9..17 && (i == 11 - (j - 9) / 2 + (if (j > 12) 2 else 0) || i == 12 - (j - 9) / 2 + (if (j > 12) 2 else 0))) YELLOW else if (cloud(i, j, 1, 0)) (if (j > 7) 0xFF6E7F9C.toInt() else dark) else 0
            }
        }
    }
}

/** A widget that knows which channel it is on. */
abstract class TvWidget(key: String) : InkWidget(key) { var channel = 1 }

class TvMusic(private val music: MusicTracker) : TvWidget(Prefs.P_MUSIC) {
    val live get() = music.snapshot().hasSession

    override fun stamp(): Long {
        val s = music.snapshot()
        return music.version * 1_000_000L + (music.positionMs() / 1000) * 2 + if (s.playing) 1 else 0
    }

    override fun draw(c: Canvas) {
        val s = music.snapshot()
        Tv.back(c, 0xFF4E1658.toInt(), 0xFF1D0729.toInt())
        Tv.header(c, channel, "música", Tv.PINK)
        if (!s.hasSession) { Tv.message(c, "Sin música", "pon algo a sonar", Tv.AMBER); return }
        // the equaliser between y 130 and 388 is drawn live by the tube
        val t = Tv.text(112f, Tv.WHITE, Paint.Align.CENTER)
        c.drawText(Ink.shrink(Tv.up(s.title.ifEmpty { "Sin título" }), t, Tv.R - Tv.L, 66f), Tv.W / 2, 478f, t)
        val a = Tv.text(64f, Tv.AMBER, Paint.Align.CENTER)
        c.drawText(Ink.shrink(Tv.up(s.artist), a, Tv.R - Tv.L, 48f), Tv.W / 2, 540f, a)
        val frac = if (s.durationMs > 0) music.positionMs().toFloat() / s.durationMs else 0f
        c.drawText(WidgetData.mmss(music.positionMs()), Tv.L, 604f, Tv.text(52f))
        if (s.durationMs > 0) c.drawText(WidgetData.mmss(s.durationMs), Tv.R, 604f, Tv.text(52f, Tv.WHITE, Paint.Align.RIGHT))
        Tv.bar(c, Tv.L + 130f, Tv.R - 130f, 578f, 18f, frac, Tv.YELLOW)
        val y = 640f
        fun arrow(x: Float, dir: Int) = Tv.pixels(c, x - 36f, y, 8f, 9, 9) { i, j ->
            val k = if (dir > 0) i else 8 - i
            if (k < 7 && abs(j - 4) <= 4 - k * 4 / 6 || k in 7..8) Tv.WHITE else 0
        }
        arrow(Tv.W / 2 - 200f, -1); arrow(Tv.W / 2 + 200f, 1)
        Tv.pixels(c, Tv.W / 2 - 36f, y, 8f, 9, 9) { i, j ->
            if (s.playing) (if (i in 1..3 || i in 5..7) Tv.YELLOW else 0) else if (i > 0 && abs(j - 4) <= 4 - (i - 1) * 4 / 7) Tv.YELLOW else 0
        }
    }

    override fun onTap(ctx: Context, x: Float, y: Float): Boolean {
        if (!music.snapshot().hasSession) return false
        if (y > 560f) {
            when {
                x < Tv.W / 2 - 110f -> music.previous()
                x > Tv.W / 2 + 110f -> music.next()
                else -> music.playPause()
            }
        } else music.openApp()
        return true
    }
}

class TvWeather(private val ctx: Context, private val src: WeatherSource) : TvWidget(Prefs.P_WEATHER) {
    override fun stamp() = System.currentTimeMillis() / 1000L * 100 + src.version % 100
    override fun tick() = src.tick()

    override fun draw(c: Canvas) {
        val now = Calendar.getInstance()
        Tv.back(c, 0xFF1F34A0.toInt(), 0xFF0B1350.toInt())
        Tv.header(c, channel, SimpleDateFormat("EEE d MMM", Ink.ES).format(now.time).replace(".", ""), Tv.CYAN)
        val h = SimpleDateFormat(if (DateFormat.is24HourFormat(ctx)) "HH" else "h", Ink.ES).format(now.time)
        val m = SimpleDateFormat("mm", Ink.ES).format(now.time)
        val t = Tv.text(352f, Tv.WHITE, Paint.Align.RIGHT)
        c.drawText(h, Tv.W / 2 - 46f, 372f, t)
        t.textAlign = Paint.Align.LEFT
        c.drawText(m, Tv.W / 2 + 46f, 372f, t)
        if (now.get(Calendar.SECOND) % 2 == 0) { t.textAlign = Paint.Align.CENTER; c.drawText(":", Tv.W / 2, 358f, t) }

        val place = Prefs.place(ctx)
        val w = WidgetData.weather(src.raw, 3)
        if (place == null || w == null) {
            val p = Tv.text(64f, Tv.YELLOW, Paint.Align.CENTER)
            c.drawText(if (place == null) "ELIGE TU CIUDAD EN AJUSTES" else "SINTONIZANDO EL TIEMPO...", Tv.W / 2, 540f, p)
            return
        }
        Tv.weatherIcon(c, w.code, w.day, 124f, 424f, 9f)
        c.drawText("${w.temp}°", 330f, 530f, Tv.text(172f, 0xFFFFD54A.toInt()))
        val d = Tv.text(54f, Tv.GREEN)
        c.drawText(Ink.shrink(Tv.up(Icons.describe(w.code)), d, 330f, 40f), 330f, 590f, d)
        // the next hours, in a column
        w.slots.forEachIndexed { i, s ->
            val y = 458f + i * 66f
            c.drawText("${s.hour}H", 676f, y, Tv.text(60f, Tv.CYAN))
            c.drawText("${s.temp}°", Tv.R, y, Tv.text(60f, Tv.WHITE, Paint.Align.RIGHT))
        }
        val f = Tv.text(50f, Tv.CYAN, Paint.Align.CENTER)
        val range = if (w.hi != null) "  ·  MÁX ${w.hi}°  MÍN ${w.lo}°" else ""
        c.drawText(Ink.shrink(Tv.up(place.name) + range, f, 640f, 38f), Tv.W / 2, 690f, f)
    }
}

class TvAgenda(private val ctx: Context, private val src: AgendaSource) : TvWidget(Prefs.P_AGENDA) {
    override fun stamp() = minute() * 1000 + src.version + if (src.hasPermission()) 500 else 0
    override fun tick() = src.tick()
    override fun onShown() = src.invalidate()
    override fun onTap(ctx: Context, x: Float, y: Float): Boolean { WidgetData.openCalendar(ctx); return true }

    override fun draw(c: Canvas) {
        val now = System.currentTimeMillis()
        Tv.back(c, 0xFF0E6353.toInt(), 0xFF052A25.toInt())
        Tv.header(c, channel, "hoy " + SimpleDateFormat("EEE d", Ink.ES).format(Date(now)).replace(".", ""), 0xFF9FF0D0.toInt())
        Tv.rule(c, 134f, 0xFF9FF0D0.toInt())
        if (!src.hasPermission()) { Tv.message(c, "Sin calendario", "permítelo en los ajustes", Tv.YELLOW); return }
        val evs = src.today.filter { it.end > now || it.allDay }.take(5)
        if (evs.isEmpty()) Tv.message(c, "Nada más hoy", "fin de la emisión", Tv.YELLOW)
        // long titles take a second line while there is room for it
        var y = 226f; var room = 414f - (evs.size - 1) * 88f
        evs.forEachIndexed { i, e ->
            val col = if (i == 0) Tv.YELLOW else Tv.WHITE
            val hp = Tv.text(84f, col)
            val hour = if (e.allDay) "HOY" else Ink.hm(ctx, e.begin)
            c.drawText(hour, Tv.L, y, hp)
            val x = max(Tv.L + 216f, Tv.L + hp.measureText(hour) + 34f)
            val t = Tv.text(84f, col)
            val w = Tv.R - x; val title = Tv.up(e.title)
            if (t.measureText(title) * 60f / 84f > w && room >= 62f) {
                t.textSize = 70f; Ink.lines(title, t, w, 2).forEachIndexed { k, l -> if (k > 0) { y += 62f; room -= 62f }; c.drawText(l, x, y, t) }
            } else c.drawText(Ink.shrink(title, t, w, 56f), x, y, t)
            y += 88f
        }
        src.tomorrow?.let {
            val t = Tv.text(52f, 0xFF9FF0D0.toInt(), Paint.Align.CENTER)
            c.drawText(Ink.shrink(Tv.up("mañana ${if (it.allDay) "" else Ink.hm(ctx, it.begin)} ${it.title}"), t, 660f, 40f), Tv.W / 2, 692f, t)
        }
    }
}

class TvReminders(private val ctx: Context) : TvWidget(Prefs.P_REMIND) {
    override fun stamp() = minute() * 10_000L + ReminderStore.version(ctx)

    override fun draw(c: Canvas) {
        val list = ReminderStore.all(ctx)
        Tv.back(c, 0xFF6B3A10.toInt(), 0xFF2A1404.toInt())
        Tv.header(c, channel, if (list.isEmpty()) "todo hecho" else "pendiente ${list.size}", Tv.AMBER)
        Tv.rule(c, 134f, Tv.AMBER)
        if (list.isEmpty()) Tv.message(c, "Nada por hacer", "a descansar", Tv.AMBER)
        val end = WidgetData.endOfDay()
        list.take(ROWS).forEachIndexed { i, r ->
            val y = Y0 + i * DY
            Tv.pixels(c, Tv.L, y - 30f, 6f, 8, 8) { a, b -> if (a == 0 || b == 0 || a == 7 || b == 7) Tv.WHITE else 0 }
            val t = Tv.text(74f)
            c.drawText(Ink.shrink(Tv.up(r.text), t, Tv.R - Tv.L - 74f, 54f), Tv.L + 74f, y + if (r.due > 0) 2f else 18f, t)
            if (r.due > 0) c.drawText(Tv.up(ReminderStore.whenText(ctx, r.due)), Tv.L + 74f, y + 46f, Tv.text(48f, if (r.due <= end) Tv.YELLOW else Tv.AMBER))
        }
        c.drawText("+ AÑADIR", Tv.W / 2, 696f, Tv.text(66f, Tv.YELLOW, Paint.Align.CENTER))
    }

    override fun onTap(ctx: Context, x: Float, y: Float): Boolean {
        if (y > 632f) { WidgetData.addReminder(ctx); return true }
        val list = ReminderStore.all(ctx)
        val i = floor((y - (Y0 - DY / 2f)) / DY).toInt()
        if (x < Tv.L + 90f && i in 0 until min(ROWS, list.size)) { ReminderStore.complete(ctx, list[i].id); return true }
        return false
    }

    companion object { const val ROWS = 4; const val Y0 = 208f; const val DY = 112f }
}

class TvScreen(private val src: ScreenTimeSource) : TvWidget(Prefs.P_SCREEN) {
    override fun stamp() = src.version * 10L + if (src.hasPermission()) 1 else 0
    override fun tick() = src.tick()
    override fun onShown() = src.invalidate()

    override fun draw(c: Canvas) {
        Tv.back(c, 0xFF7A1F2B.toInt(), 0xFF2C070D.toInt())
        Tv.header(c, channel, "audiencia de hoy", 0xFFFFB0A6.toInt())
        if (!src.hasPermission()) { Tv.message(c, "Sin acceso al uso", "permítelo en los ajustes", Tv.YELLOW); return }
        c.drawText(Tv.up(Ink.dur(src.todayMs)), Tv.L, 236f, Tv.text(142f))
        val avg = src.weekAvgMs
        if (avg > 0) {
            val pct = ((src.todayMs - avg) * 100 / avg).toInt()
            c.drawText("${if (pct >= 0) "+" else "-"}${abs(pct)}%", Tv.R, 196f, Tv.text(84f, if (pct > 0) Tv.YELLOW else Tv.GREEN, Paint.Align.RIGHT))
            c.drawText("SOBRE TU MEDIA", Tv.R, 240f, Tv.text(42f, 0xFFFFB0A6.toInt(), Paint.Align.RIGHT))
        }
        val apps = src.top.take(4)
        val top = apps.firstOrNull()?.ms?.coerceAtLeast(1L) ?: 1L
        apps.forEachIndexed { i, a ->
            val y = 326f + i * 86f
            val d = Tv.up(Ink.dur(a.ms))
            val dp = Tv.text(58f, 0xFFFFB0A6.toInt(), Paint.Align.RIGHT)
            c.drawText(d, Tv.R, y, dp)
            val t = Tv.text(66f)
            c.drawText(Ink.fit(Tv.up(a.label), t, Tv.R - Tv.L - dp.measureText(d) - 30f), Tv.L, y, t)
            Tv.bar(c, Tv.L, Tv.R, y + 14f, 14f, a.ms / top.toFloat(), if (i == 0) Tv.YELLOW else Tv.RED)
        }
        c.drawText("DESBLOQUEOS: ${src.unlocks}", Tv.W / 2, 700f, Tv.text(54f, 0xFFFFB0A6.toInt(), Paint.Align.CENTER))
    }
}

class TvSky(private val ctx: Context) : TvWidget(Prefs.P_SKY) {
    override fun stamp() = minute()

    override fun draw(c: Canvas) {
        val s = WidgetData.sky(ctx)
        Tv.back(c, 0xFF1B2350.toInt(), 0xFF05071C.toInt())
        val r = kotlin.random.Random(4)
        val star = Paint()
        repeat(60) { star.color = Color.argb(70 + r.nextInt(150), 220, 230, 255); val x = floor(r.nextFloat() * 128) * 8; val y = floor(r.nextFloat() * 96) * 8; c.drawRect(x, y, x + 4f, y + 4f, star) }
        Tv.header(c, channel, "esta noche", 0xFFB9C4FF.toInt())
        // the moon in big pixels, lit as it is tonight
        val n = 26
        val k = cos(2 * Math.PI * s.phase).toFloat()
        val right = (s.phase < 0.5) != s.south
        Tv.pixels(c, 122f, 160f, 11f, n, n) { i, j ->
            val x = (i + 0.5f) / n * 2 - 1; val y = (j + 0.5f) / n * 2 - 1
            if (x * x + y * y > 1f) 0 else {
                val edge = k * sqrt(max(0f, 1 - y * y))
                val lit = if (right) x > edge else x < -edge
                val sea = Sea.any { (x - it[0]) * (x - it[0]) / (it[2] * it[2]) + (y - it[1]) * (y - it[1]) / (it[3] * it[3]) < 1f }
                if (lit) (if (sea) 0xFFCFC9B4.toInt() else 0xFFFFF6D8.toInt()) else 0xFF2A3266.toInt()
            }
        }
        val a = Tv.text(84f, 0xFFFFF0B8.toInt())
        c.drawText(Ink.shrink(Tv.up(s.name), a, Tv.R - 450f, 52f), 450f, 250f, a)
        c.drawText("ILUMINADA ${s.lit}%", 450f, 322f, Tv.text(62f, 0xFFB9C4FF.toInt()))
        c.drawText("SALE", 700f, 520f, Tv.text(50f, 0xFFB9C4FF.toInt(), Paint.Align.RIGHT))
        c.drawText("SE PONE", Tv.R, 520f, Tv.text(50f, 0xFFB9C4FF.toInt(), Paint.Align.RIGHT))
        for ((i, q) in listOf(Triple("SOL", s.sunRise, s.sunSet), Triple("LUNA", s.moonRise, s.moonSet)).withIndex()) {
            val y = 600f + i * 80f
            c.drawText(q.first, Tv.L + 60f, y, Tv.text(80f, if (i == 0) Tv.YELLOW else Tv.WHITE))
            c.drawText(q.second, 700f, y, Tv.text(80f, Tv.WHITE, Paint.Align.RIGHT))
            c.drawText(q.third, Tv.R, y, Tv.text(80f, Tv.WHITE, Paint.Align.RIGHT))
        }
    }

    private companion object {
        val Sea = arrayOf(floatArrayOf(-0.30f, -0.42f, 0.32f, 0.26f), floatArrayOf(0.20f, -0.34f, 0.22f, 0.18f), floatArrayOf(0.40f, -0.04f, 0.25f, 0.19f),
            floatArrayOf(-0.58f, 0.02f, 0.24f, 0.36f), floatArrayOf(-0.20f, 0.30f, 0.24f, 0.17f))
    }
}

class TvSystem(private val ctx: Context) : TvWidget(Prefs.P_SYSTEM) {
    override fun stamp() = minute()

    override fun draw(c: Canvas) {
        val s = WidgetData.system(ctx)
        Tv.back(c, 0xFF3A3F46.toInt(), 0xFF121418.toInt())
        Tv.header(c, channel, "carta de ajuste", 0xFFC9D2DE.toInt())
        // the colour bars of a test card make the battery
        val bars = intArrayOf(0xFFE9E9E9.toInt(), 0xFFE7E03A.toInt(), 0xFF3FD8DE.toInt(), 0xFF45D35A.toInt(), 0xFFDB4BD0.toInt(), 0xFFE0453A.toInt(), 0xFF3C55E0.toInt())
        val x0 = Tv.L; val x1 = Tv.R - 26f; val y0 = 150f; val y1 = 330f
        val end = x0 + (x1 - x0) * s.level / 100f
        for ((i, col) in bars.withIndex()) {
            val a = x0 + (x1 - x0) * i / 7f; val b = x0 + (x1 - x0) * (i + 1) / 7f
            c.drawRect(a, y0, b, y1, Ink.fill((col and 0xFFFFFF) or 0x2E000000))
            if (end > a) c.drawRect(a, y0, min(b, end), y1, Ink.fill(col))
        }
        c.drawRect(RectF(x0 - 8f, y0 - 8f, x1 + 8f, y1 + 8f), Paint().apply { style = Paint.Style.STROKE; strokeWidth = 8f; color = Tv.WHITE })
        c.drawRect(x1 + 8f, 205f, x1 + 26f, 275f, Ink.fill(Tv.WHITE))
        val big = Tv.text(168f, Tv.WHITE)
        c.drawText("${s.level}%", Tv.L, 464f, big)
        val sub = if (s.charging) (if (s.fullInMs > 0) "CARGANDO · LLENO EN ${Tv.up(Ink.dur(s.fullInMs))}" else "CARGANDO") else if (s.level <= 20) "ENCHÚFAME" else "BATERÍA"
        val x = Tv.L + big.measureText("${s.level}%") + 34f
        val t = Tv.text(64f, if (s.level <= 20 && !s.charging) Tv.RED else Tv.GREEN)
        c.drawText(Ink.shrink(sub, t, Tv.R - x, 40f), x, 418f, t)
        c.drawText("${s.temp}° · ${Tv.up(s.thermal)}", x, 466f, Tv.text(52f, 0xFFC9D2DE.toInt()))
        for ((i, r) in listOf(Triple("DISCO", s.diskUsed, s.diskTotal), Triple("MEMORIA", s.ramUsed, s.ramTotal)).withIndex()) {
            val y = 556f + i * 92f
            c.drawText(r.first, Tv.L, y, Tv.text(64f))
            c.drawText(if (i == 0) "%.0f/%.0f GB".format(Locale.US, r.second, r.third) else "%.1f/%.0f GB".format(Ink.ES, r.second, r.third), Tv.R, y, Tv.text(60f, 0xFFC9D2DE.toInt(), Paint.Align.RIGHT))
            Tv.bar(c, Tv.L, Tv.R, y + 14f, 16f, r.second / r.third, if (r.second / r.third > 0.9f) Tv.RED else Tv.CYAN)
        }
    }
}
