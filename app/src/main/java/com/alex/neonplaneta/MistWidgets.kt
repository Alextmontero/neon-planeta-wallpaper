package com.alex.neonplaneta

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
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

/**
 * The finger. Whatever it writes keeps, in the green channel, the moment at which it was written (0..1), so that the
 * glass can show the page being written stroke by stroke. Pages of 1180 x 1040, transparent where the mist stays.
 */
class Finger(private val c: Canvas, private val total: Float) {
    companion object {
        const val W = 1180f; const val H = 1040f; const val CX = W / 2
        lateinit var font: Typeface
        fun init(ctx: Context) { if (!::font.isInitialized) font = Typeface.createFromAsset(ctx.assets, "fonts/Itim.ttf") }
        fun paint(size: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font; textSize = size }
    }
    /** How much has been written, in letters. */
    var done = 0f; private set

    private fun moment(at: Float): Int = Color.rgb(255, (255 * (at / total)).toInt().coerceIn(0, 255), 0)
    private fun shade(p: Paint, x0: Float, x1: Float, letters: Float) {
        p.shader = LinearGradient(x0, 0f, max(x1, x0 + 1f), 0f, moment(done), moment(done + letters), Shader.TileMode.CLAMP); done += letters
    }

    fun text(s: String, x: Float, y: Float, size: Float, align: Paint.Align = Paint.Align.LEFT, room: Float = W, least: Float = size * 0.7f) {
        val p = paint(size); val t = Ink.shrink(s, p, room, least); val w = p.measureText(t)
        val x0 = when (align) { Paint.Align.LEFT -> x; Paint.Align.RIGHT -> x - w; else -> x - w / 2 }
        shade(p, x0, x0 + w, t.length.toFloat() + 0.5f)
        // a fingertip is thicker than a pen
        p.style = Paint.Style.FILL_AND_STROKE; p.strokeWidth = if (p.textSize > 200f) 6f else 5f; p.strokeJoin = Paint.Join.ROUND
        c.drawText(t, x0, y, p)
    }
    fun width(s: String, size: Float) = paint(size).measureText(s)

    fun stroke(path: Path, w: Float, letters: Float = 2f) {
        val b = RectF(); path.computeBounds(b, true)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        shade(p, b.left, b.right, letters); c.drawPath(path, p)
    }
    fun fill(path: Path, letters: Float = 2f) {
        val b = RectF(); path.computeBounds(b, true)
        val p = Paint(Paint.ANTI_ALIAS_FLAG); shade(p, b.left, b.right, letters); c.drawPath(path, p)
    }
    fun line(x0: Float, y0: Float, x1: Float, y1: Float, w: Float, letters: Float = 1.5f) = stroke(Path().apply { moveTo(x0, y0); quadTo((x0 + x1) / 2, (y0 + y1) / 2 + (x1 - x0) * 0.006f, x1, y1) }, w, letters)

    /** A bar as one would draw it: a thin line for the whole, a thick one for the part. */
    fun bar(x0: Float, x1: Float, y: Float, k: Float, w: Float = 26f) {
        line(x0, y, x1, y, 7f, 1f); val e = x0 + (x1 - x0) * k.coerceIn(0f, 1f); if (e > x0 + 4f) line(x0, y, e, y, w, 2f)
    }

    fun message(title: String, sub: String) { text(title, CX, 520f, 120f, Paint.Align.CENTER); text(sub, CX, 640f, 84f, Paint.Align.CENTER) }

    fun weather(code: Int, day: Boolean, cx: Float, cy: Float, s: Float) {
        val w = s * 0.15f
        fun sun(x: Float, y: Float, r: Float) {
            if (day) {
                stroke(Path().apply { addCircle(x, y, r, Path.Direction.CW) }, w)
                stroke(Path().apply { for (k in 0 until 8) { val a = k * Math.PI.toFloat() / 4; moveTo(x + cos(a) * r * 1.45f, y + sin(a) * r * 1.45f); lineTo(x + cos(a) * r * 1.85f, y + sin(a) * r * 1.85f) } }, w)
            } else stroke(Path().apply { addArc(RectF(x - r * 1.1f, y - r * 1.1f, x + r * 1.1f, y + r * 1.1f), -60f, -245f); quadTo(x + r * 0.05f, y + r * 0.25f, x + r * 0.55f, y - r * 0.95f) }, w)
        }
        fun cloud(x: Float, y: Float, k: Float) = stroke(Path().apply {
            moveTo(x - k * 0.62f, y + k * 0.36f)
            cubicTo(x - k * 1.10f, y + k * 0.30f, x - k * 0.98f, y - k * 0.28f, x - k * 0.52f, y - k * 0.18f)
            cubicTo(x - k * 0.42f, y - k * 0.78f, x + k * 0.36f, y - k * 0.76f, x + k * 0.40f, y - k * 0.20f)
            cubicTo(x + k * 0.92f, y - k * 0.34f, x + k * 1.02f, y + k * 0.36f, x + k * 0.58f, y + k * 0.36f); close()
        }, w, 3f)
        when (Icons.kindFor(code)) {
            Icons.Kind.CLEAR -> sun(cx, cy, s * 0.50f)
            Icons.Kind.PARTLY -> { sun(cx + s * 0.46f, cy - s * 0.52f, s * 0.26f); cloud(cx - s * 0.10f, cy + s * 0.22f, s * 0.86f) }
            Icons.Kind.CLOUD -> cloud(cx, cy + s * 0.10f, s)
            Icons.Kind.FOG -> for (k in -1..1) stroke(Path().apply { val y = cy + k * s * 0.42f; moveTo(cx - s * 0.8f, y); cubicTo(cx - s * 0.3f, y - s * 0.24f, cx + s * 0.3f, y + s * 0.24f, cx + s * 0.8f, y) }, w)
            Icons.Kind.RAIN -> { cloud(cx, cy - s * 0.20f, s * 0.9f); for (k in -1..1) line(cx + k * s * 0.40f + s * 0.06f, cy + s * 0.42f, cx + k * s * 0.40f - s * 0.08f, cy + s * 0.84f, w, 1f) }
            Icons.Kind.SNOW -> { cloud(cx, cy - s * 0.20f, s * 0.9f); for (k in -1..1) { val x = cx + k * s * 0.42f; val y = cy + s * (0.60f + 0.10f * abs(k)); stroke(Path().apply { for (q in 0 until 3) { val a = q * Math.PI.toFloat() / 3 + 0.5f; moveTo(x - cos(a) * s * 0.13f, y - sin(a) * s * 0.13f); lineTo(x + cos(a) * s * 0.13f, y + sin(a) * s * 0.13f) } }, w * 0.6f, 1f) } }
            Icons.Kind.STORM -> { cloud(cx, cy - s * 0.20f, s * 0.9f); stroke(Path().apply { moveTo(cx + s * 0.10f, cy + s * 0.24f); lineTo(cx - s * 0.16f, cy + s * 0.58f); lineTo(cx + s * 0.12f, cy + s * 0.58f); lineTo(cx - s * 0.10f, cy + s * 0.94f) }, w) }
        }
    }
}

/** A page of the window: written once to know how long it takes, and then in earnest. */
abstract class MistWidget(key: String) : InkWidget(key) {
    protected abstract fun write(f: Finger)
    override fun draw(c: Canvas) {
        val dry = Finger(Canvas(), 1e6f); write(dry)
        write(Finger(c, max(1f, dry.done)))
    }
    protected val R = Paint.Align.RIGHT; protected val C = Paint.Align.CENTER; protected val L = Paint.Align.LEFT
}

class MistWeather(private val ctx: Context, private val src: WeatherSource) : MistWidget(Prefs.P_WEATHER) {
    override fun stamp() = minute() * 1000 + src.version
    override fun tick() = src.tick()
    override fun write(f: Finger) {
        val now = Calendar.getInstance()
        f.text(SimpleDateFormat(if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm", Ink.ES).format(now.time), Finger.CX, 330f, 410f, C)
        f.text(SimpleDateFormat("EEEE, d 'de' MMMM", Ink.ES).format(now.time), Finger.CX, 470f, 104f, C, 1140f, 80f)
        val place = Prefs.place(ctx); val w = WidgetData.weather(src.raw, 3)
        if (place == null || w == null) {
            f.text(if (place == null) "Elige tu ciudad" else "Mirando el cielo…", Finger.CX, 720f, 110f, C)
            f.text(if (place == null) "en los ajustes del fondo" else place.name, Finger.CX, 840f, 80f, C); return
        }
        f.weather(w.code, w.day, 150f, 690f, 120f)
        f.text("${w.temp}°", 320f, 772f, 230f)
        f.text(Icons.describe(w.code), 20f, 906f, 92f, L, 650f, 64f)
        f.text(place.name, 20f, 1010f, 84f, L, 650f, 60f)
        w.slots.forEachIndexed { i, q -> val y = 680f + i * 130f; f.text("${q.hour} h", 760f, y, 96f); f.text("${q.temp}°", 1160f, y, 104f, R) }
    }
}

class MistMusic(private val music: MusicTracker) : MistWidget(Prefs.P_MUSIC) {
    // the finger does not rewrite the page every second: the position moves on every ten
    override fun stamp(): Long { val s = music.snapshot(); return music.version * 1_000_000L + (music.positionMs() / 10_000) * 2 + if (s.playing) 1 else 0 }
    override fun write(f: Finger) {
        val s = music.snapshot()
        if (!s.hasSession) { f.message("Sin música", "pon algo a sonar"); return }
        val title = s.title.ifEmpty { "Sin título" }
        val p = Finger.paint(150f); if (p.measureText(title) > 1140f) p.textSize = 124f
        val ls = Ink.lines(title, p, 1140f, 2)
        ls.forEachIndexed { i, l -> f.text(l, Finger.CX, (if (ls.size > 1) 190f else 270f) + i * 150f, p.textSize, C, 1160f) }
        if (s.artist.isNotEmpty()) f.text(s.artist, Finger.CX, if (ls.size > 1) 470f else 410f, 96f, C, 1140f, 70f)
        f.bar(30f, 1150f, 590f, if (s.durationMs > 0) music.positionMs().toFloat() / s.durationMs else 0f, 30f)
        if (s.durationMs > 0) f.text(WidgetData.mmss(s.durationMs), 1150f, 700f, 72f, R)
        val y = 860f
        for (g in intArrayOf(-1, 1)) f.stroke(Path().apply { for (o in 0..1) { val x = Finger.CX + g * (300f + o * 74f); moveTo(x - g * 28f, y - 50f); lineTo(x + g * 26f, y); lineTo(x - g * 28f, y + 50f) } }, 20f)
        f.stroke(Path().apply { addCircle(Finger.CX, y, 124f, Path.Direction.CW) }, 18f)
        if (s.playing) f.stroke(Path().apply { moveTo(Finger.CX - 30f, y - 46f); lineTo(Finger.CX - 30f, y + 46f); moveTo(Finger.CX + 30f, y - 46f); lineTo(Finger.CX + 30f, y + 46f) }, 26f)
        else f.stroke(Path().apply { moveTo(Finger.CX - 28f, y - 50f); lineTo(Finger.CX + 48f, y); lineTo(Finger.CX - 28f, y + 50f); close() }, 20f)
    }
    override fun onTap(ctx: Context, x: Float, y: Float): Boolean {
        if (!music.snapshot().hasSession) return false
        if (y > 720f) when { x < Finger.CX - 170f -> music.previous(); x > Finger.CX + 170f -> music.next(); else -> music.playPause() }
        else if (y < 480f) music.openApp() else return false
        return true
    }
}

class MistAgenda(private val ctx: Context, private val src: AgendaSource) : MistWidget(Prefs.P_AGENDA) {
    override fun stamp() = minute() * 1000 + src.version + if (src.hasPermission()) 500 else 0
    override fun tick() = src.tick()
    override fun onShown() = src.invalidate()
    override fun onTap(ctx: Context, x: Float, y: Float): Boolean { WidgetData.openCalendar(ctx); return true }
    override fun write(f: Finger) {
        val now = System.currentTimeMillis()
        f.text("Hoy", 0f, 170f, 210f); f.text(SimpleDateFormat("EEEE d", Ink.ES).format(Date(now)), 1160f, 160f, 100f, R)
        if (!src.hasPermission()) { f.message("Sin calendario", "permítelo en los ajustes"); return }
        val evs = src.today.filter { it.end > now || it.allDay }.take(4)
        if (evs.isEmpty()) f.message("Nada más por hoy", "día libre")
        // long titles take a second line while there is room for it
        val step = 150f; var y = 350f; var room = 560f - (evs.size - 1) * step
        evs.forEach { e ->
            val hour = if (e.allDay) "Hoy" else Ink.hm(ctx, e.begin); f.text(hour, 0f, y, 100f)
            val x = max(270f, f.width(hour, 100f) + 40f); val w = 1165f - x; val p = Finger.paint(100f)
            if (p.measureText(e.title) * 0.80f > w && room >= 96f) {
                p.textSize = 90f; Ink.lines(e.title, p, w, 2).forEachIndexed { k, l -> if (k > 0) { y += 96f; room -= 96f }; f.text(l, x, y, 90f, L, w + 6f) }
            } else f.text(e.title, x, y, 100f, L, w, 74f)
            y += step
        }
        src.tomorrow?.let { f.text("Mañana ${if (it.allDay) "" else Ink.hm(ctx, it.begin)} ${it.title}", 0f, 1010f, 82f, L, 1160f, 64f) }
    }
}

class MistReminders(private val ctx: Context) : MistWidget(Prefs.P_REMIND) {
    override fun stamp() = minute() * 10_000L + ReminderStore.version(ctx)
    override fun write(f: Finger) {
        val list = ReminderStore.all(ctx)
        f.text("Pendiente", 0f, 150f, 170f); f.text(if (list.isEmpty()) "todo hecho" else "${list.size}", 1160f, 145f, if (list.isEmpty()) 92f else 140f, R)
        if (list.isEmpty()) f.message("Nada por hacer", "mira llover")
        list.take(ROWS).forEachIndexed { i, r ->
            val y = Y0 + i * DY
            f.stroke(Path().apply { addRoundRect(RectF(8f, y - 42f, 92f, y + 42f), 16f, 16f, Path.Direction.CW) }, 13f)
            f.text(r.text, 140f, y + if (r.due > 0) 8f else 34f, 98f, L, 1020f, 72f)
            if (r.due > 0) f.text(ReminderStore.whenText(ctx, r.due), 140f, y + 82f, 70f, L, 1020f)
        }
        f.text("+ Añadir", Finger.CX, 1015f, 104f, C)
    }
    override fun onTap(ctx: Context, x: Float, y: Float): Boolean {
        if (y > 915f) { WidgetData.addReminder(ctx); return true }
        val list = ReminderStore.all(ctx); val i = floor((y - (Y0 - DY / 2)) / DY).toInt()
        if (x < 130f && i in 0 until min(ROWS, list.size)) { ReminderStore.complete(ctx, list[i].id); return true }
        return false
    }
    companion object { const val ROWS = 4; const val Y0 = 286f; const val DY = 172f }
}

class MistScreen(private val src: ScreenTimeSource) : MistWidget(Prefs.P_SCREEN) {
    override fun stamp() = src.version * 10L + if (src.hasPermission()) 1 else 0
    override fun tick() = src.tick()
    override fun onShown() = src.invalidate()
    override fun write(f: Finger) {
        if (!src.hasPermission()) { f.message("Sin acceso al uso", "permítelo en los ajustes"); return }
        f.text("Hoy, de pantalla", Finger.CX, 90f, 92f, C)
        f.text(Ink.dur(src.todayMs), Finger.CX, 290f, 210f, C, 1160f, 140f)
        val avg = src.weekAvgMs
        if (avg > 0) { val p = ((src.todayMs - avg) * 100 / avg).toInt(); f.text("${abs(p)} % ${if (p >= 0) "más" else "menos"} que tu media", Finger.CX, 400f, 80f, C) }
        val apps = src.top.take(4); val top = apps.firstOrNull()?.ms?.coerceAtLeast(1L) ?: 1L
        apps.forEachIndexed { i, a ->
            val y = 530f + i * 128f; val d = Ink.dur(a.ms); f.text(a.label, 0f, y, 84f, L, 1130f - f.width(d, 80f), 66f); f.text(d, 1160f, y, 80f, R)
            f.bar(6f, 1154f, y + 38f, a.ms / top.toFloat(), 20f)
        }
        f.text("${src.unlocks} desbloqueos", Finger.CX, 1030f, 74f, C)
    }
}

class MistSky(private val ctx: Context) : MistWidget(Prefs.P_SKY) {
    override fun stamp() = minute()
    override fun write(f: Finger) {
        val s = WidgetData.sky(ctx); val cx = 220f; val cy = 230f; val r = 190f
        val k = cos(2 * Math.PI * s.phase).toFloat(); val right = (s.phase < 0.5) != s.south
        val lit = Path().apply { addArc(RectF(cx - r, cy - r, cx + r, cy + r), if (right) -90f else 90f, 180f); close() }
        lit.op(Path().apply { addOval(RectF(cx - r * abs(k), cy - r, cx + r * abs(k), cy + r), Path.Direction.CW) }, if (k < 0) Path.Op.UNION else Path.Op.DIFFERENCE)
        // the lit part is what the mist keeps: the finger rubs out the dark one
        val dark = Path().apply { addCircle(cx, cy, r, Path.Direction.CW); op(lit, Path.Op.DIFFERENCE) }
        f.stroke(Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }, 14f, 3f); f.fill(dark, 5f)
        val p = Finger.paint(118f); val ls = Ink.lines(s.name, p, 640f, 2)
        ls.forEachIndexed { i, l -> f.text(l, 480f, (if (ls.size > 1) 170f else 220f) + i * 124f, 118f, L, 680f) }
        f.text("${s.lit} % de luz", 480f, (if (ls.size > 1) 170f else 220f) + ls.size * 124f - 4f, 88f)
        f.text("sale", 780f, 590f, 78f, R); f.text("se pone", 1160f, 590f, 78f, R)
        for ((i, q) in listOf(Triple("Sol", s.sunRise, s.sunSet), Triple("Luna", s.moonRise, s.moonSet)).withIndex()) {
            val y = 740f + i * 170f; f.text(q.first, 0f, y, 124f); f.text(q.second, 780f, y, 124f, R); f.text(q.third, 1160f, y, 124f, R)
        }
    }
}

class MistSystem(private val ctx: Context) : MistWidget(Prefs.P_SYSTEM) {
    override fun stamp() = minute()
    override fun write(f: Finger) {
        val s = WidgetData.system(ctx)
        f.text("${s.level} %", Finger.CX, 290f, 330f, C)
        // a battery drawn with the finger
        f.stroke(Path().apply { addRoundRect(RectF(140f, 350f, 1010f, 480f), 34f, 34f, Path.Direction.CW); moveTo(1044f, 390f); lineTo(1044f, 440f) }, 14f, 4f)
        val x1 = 186f + (964f - 186f) * s.level / 100f; f.line(186f, 415f, max(190f, x1), 415f, 62f, 4f)
        val sub = if (s.charging) (if (s.fullInMs > 0) "Llena en ${Ink.dur(s.fullInMs)}" else "Cargando") else "Batería"
        f.text("$sub · ${s.temp}°", Finger.CX, 600f, 86f, C, 1140f, 64f)
        for ((i, q) in listOf(Triple("Espacio", s.diskUsed, s.diskTotal), Triple("Memoria", s.ramUsed, s.ramTotal)).withIndex()) {
            val y = 750f + i * 170f; f.text(q.first, 0f, y, 98f)
            f.text(if (i == 0) "%.0f de %.0f GB".format(Ink.ES, q.second, q.third) else "%.1f de %.0f GB".format(Ink.ES, q.second, q.third), 1160f, y, 86f, R)
            f.bar(10f, 1150f, y + 48f, q.second / q.third, 28f)
        }
    }
}
