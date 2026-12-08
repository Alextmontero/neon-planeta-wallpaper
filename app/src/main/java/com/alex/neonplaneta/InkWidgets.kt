package com.alex.neonplaneta

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Widgets of the "Tinta y bambú" wallpaper, painted in sepia ink on a transparent 700x780 layer
 * that the scene lays into the pond (multiply blend, perspective, ripples).
 */
object Ink {
    const val INK = 0xFF15100C.toInt()
    const val SOFT = 0xFF3A3029.toInt()
    const val GREY = 0xFF5E5348.toInt()
    const val FAINT = 0x6015100C
    const val RED = 0xFFA8281E.toInt()
    const val W = 700f
    const val H = 780f
    const val CX = 340f
    val ES = Locale("es", "ES")

    lateinit var bold: Typeface
    lateinit var italic: Typeface
    lateinit var regular: Typeface

    fun init(ctx: Context) {
        if (::bold.isInitialized) return
        val a = ctx.assets
        bold = Typeface.createFromAsset(a, "fonts/CrimsonText-Bold.ttf")
        italic = Typeface.createFromAsset(a, "fonts/CrimsonText-Italic.ttf")
        regular = Typeface.createFromAsset(a, "fonts/CrimsonText-Regular.ttf")
    }

    fun text(tf: Typeface, size: Float, color: Int = INK, align: Paint.Align = Paint.Align.CENTER) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = size; this.color = color; textAlign = align }

    fun line(color: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = w; this.color = color
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }

    fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = color }

    fun fit(s: String, p: TextPaint, w: Float) = TextUtils.ellipsize(s, p, w, TextUtils.TruncateAt.END).toString()

    fun hm(ctx: Context, ms: Long): String =
        SimpleDateFormat(if (DateFormat.is24HourFormat(ctx)) "H:mm" else "h:mm a", ES).format(Date(ms))

    fun dur(ms: Long): String {
        val m = (ms / 60_000L).toInt()
        return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
    }

    /** A brush line: slightly uneven, a little thicker in the middle. */
    fun brush(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, w: Float, color: Int) {
        val p = line(color, w)
        c.drawLine(x0, y0, x1, y1, p)
        p.strokeWidth = w * 1.35f
        val mx = (x0 + x1) / 2
        val my = (y0 + y1) / 2
        c.drawLine(x0 + (mx - x0) * 0.4f, y0 + (my - y0) * 0.4f, x1 - (x1 - mx) * 0.4f, y1 - (y1 - my) * 0.4f, p)
    }

    fun message(c: Canvas, title: String, sub: String) {
        c.drawText(title, CX, 360f, text(bold, 58f))
        c.drawText(sub, CX, 425f, text(italic, 40f, SOFT))
    }

    /** Weather in ink: red sun, brush clouds, slanted rain. */
    fun weatherIcon(c: Canvas, code: Int, day: Boolean, cx: Float, cy: Float, s: Float) {
        fun clouds() {
            brush(c, cx - s * 0.75f, cy + s * 0.25f, cx + s * 0.75f, cy + s * 0.25f, s * 0.16f, INK)
            brush(c, cx - s * 0.4f, cy - s * 0.05f, cx + s * 0.45f, cy - s * 0.05f, s * 0.12f, INK)
        }
        fun sun(x: Float, y: Float, r: Float) {
            if (day) c.drawCircle(x, y, r, fill(RED))
            else {
                val moon = Path().apply { addCircle(x, y, r, Path.Direction.CW) }
                moon.op(Path().apply { addCircle(x + r * 0.5f, y - r * 0.3f, r * 0.85f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
                c.drawPath(moon, fill(INK))
            }
        }
        when (Icons.kindFor(code)) {
            Icons.Kind.CLEAR -> sun(cx, cy, s * 0.5f)
            Icons.Kind.PARTLY -> { sun(cx + s * 0.25f, cy - s * 0.25f, s * 0.42f); clouds() }
            Icons.Kind.CLOUD -> clouds()
            Icons.Kind.FOG -> for (k in -1..1) brush(c, cx - s * 0.7f, cy + k * s * 0.3f, cx + s * 0.7f, cy + k * s * 0.3f, s * 0.07f, GREY)
            Icons.Kind.RAIN -> { clouds(); for (k in -1..1) c.drawLine(cx + k * s * 0.4f, cy + s * 0.5f, cx + k * s * 0.4f - s * 0.15f, cy + s * 0.9f, line(INK, s * 0.07f)) }
            Icons.Kind.SNOW -> { clouds(); for (k in -1..1) c.drawCircle(cx + k * s * 0.4f, cy + s * 0.7f, s * 0.07f, fill(INK)) }
            Icons.Kind.STORM -> {
                clouds()
                val bolt = Path().apply {
                    moveTo(cx + s * 0.1f, cy + s * 0.35f); lineTo(cx - s * 0.2f, cy + s * 0.7f)
                    lineTo(cx + s * 0.1f, cy + s * 0.7f); lineTo(cx - s * 0.15f, cy + s * 1.05f)
                }
                c.drawPath(bolt, line(RED, s * 0.08f))
            }
        }
    }
}

/** Album art turned into sepia ink with a touch of red and brushy edges. */
object InkArt {
    fun convert(src: Bitmap, size: Int): Bitmap {
        val side = min(src.width, src.height)
        val crop = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        val b = Bitmap.createScaledBitmap(crop, size, size, true)
        val px = IntArray(size * size)
        b.getPixels(px, 0, size, 0, 0, size, size)
        val rnd = Random(5)
        val jit = FloatArray(16 * 4) { rnd.nextFloat() * 14f }   // edge jitter along the four sides
        fun edgeJit(t: Float, side: Int): Float {
            val f = t * 15f
            val i = f.toInt().coerceIn(0, 14)
            val k = f - i
            return jit[side * 16 + i] * (1 - k) + jit[side * 16 + i + 1] * k
        }
        val ink = Ink.INK
        val red = Ink.RED
        for (y in 0 until size) for (x in 0 until size) {
            val c = px[y * size + x]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val bl = c and 0xFF
            val lum = 0.3f * r + 0.59f * g + 0.11f * bl
            val redness = ((r - bl) / 120f).coerceIn(0f, 1f) * (lum / 140f).coerceIn(0f, 1f)
            val amt = ((1 - lum / 230f).coerceIn(0f, 1f)).let { Math.pow(it.toDouble(), 0.8).toFloat() }
            val tx = x / size.toFloat()
            val ty = y / size.toFloat()
            val keep = min(min(((x - edgeJit(ty, 0)) / 4f), ((size - 1 - x - edgeJit(ty, 1)) / 4f)),
                min(((y - edgeJit(tx, 2)) / 4f), ((size - 1 - y - edgeJit(tx, 3)) / 4f))).coerceIn(0f, 1f)
            val a = ((amt + redness).coerceIn(0f, 1f) * keep * 255).toInt()
            fun mix(s: Int) = (((ink shr s) and 0xFF) * (1 - redness) + ((red shr s) and 0xFF) * redness).toInt()
            px[y * size + x] = (a shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
        }
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, size, 0, 0, size, size)
        return out
    }
}

abstract class InkWidget(val key: String) {
    abstract fun stamp(): Long
    abstract fun draw(c: Canvas)
    open fun tick() {}
    open fun onShown() {}
    /** Tap in widget-local coordinates (0..700 x 0..780). */
    open fun onTap(ctx: Context, x: Float, y: Float): Boolean = false
    protected fun minute() = System.currentTimeMillis() / 60_000L
}

// ===================================================================== Música

class InkMusic(private val ctx: Context, private val music: MusicTracker) : InkWidget(Prefs.P_MUSIC) {
    private var artSrc: Bitmap? = null
    private var artInk: Bitmap? = null

    override fun stamp(): Long {
        val s = music.snapshot()
        return music.version * 1_000_000L + (music.positionMs() / 1000) * 2 + if (s.playing) 1 else 0
    }

    override fun draw(c: Canvas) {
        val s = music.snapshot()
        val cx = Ink.CX
        if (!s.hasSession) {
            c.drawCircle(cx, 170f, 95f, Ink.line(Ink.INK, 10f))
            Ink.message(c, "Sin música", "Pon algo a sonar")
            return
        }
        if (s.art !== artSrc) {
            artSrc = s.art
            artInk = s.art?.let { try { InkArt.convert(it, 220) } catch (_: Exception) { null } }
        }
        val art = artInk
        if (art != null) c.drawBitmap(art, cx - 110f, 50f, null)
        else c.drawCircle(cx, 160f, 95f, Ink.line(Ink.INK, 10f))

        val title = Ink.text(Ink.bold, 64f)
        c.drawText(Ink.fit(s.title.ifEmpty { "Sin título" }, title, 620f), cx, 365f, title)
        val artist = Ink.text(Ink.italic, 46f, Ink.SOFT)
        c.drawText(Ink.fit(s.artist, artist, 600f), cx, 425f, artist)

        val y = 488f
        val frac = if (s.durationMs > 0) (music.positionMs().toFloat() / s.durationMs).coerceIn(0f, 1f) else 0f
        c.drawLine(cx - 250f, y, cx + 250f, y, Ink.line(Ink.FAINT, 4f))
        val x = cx - 250f + 500f * frac
        c.drawLine(cx - 250f, y, x, y, Ink.line(Ink.RED, 9f))
        c.drawCircle(x, y, 13f, Ink.fill(Ink.RED))
        val t = Ink.text(Ink.regular, 34f, Ink.SOFT, Paint.Align.LEFT)
        c.drawText(mmss(music.positionMs()), cx - 250f, y + 50f, t)
        if (s.durationMs > 0) c.drawText(mmss(s.durationMs), cx + 250f, y + 50f, Ink.text(Ink.regular, 34f, Ink.SOFT, Paint.Align.RIGHT))

        val cy = CTRL_Y
        val f = Ink.fill(Ink.INK)
        for (sgn in intArrayOf(-1, 1)) {
            for (o in intArrayOf(0, 30)) {
                val bx = cx + sgn * (150f + o) - sgn * 15f
                val p = Path().apply {
                    moveTo(bx + sgn * 16f, cy); lineTo(bx - sgn * 16f, cy - 26f); lineTo(bx - sgn * 16f, cy + 26f); close()
                }
                c.drawPath(p, f)
            }
        }
        c.drawCircle(cx, cy, 56f, Ink.line(Ink.INK, 7f))
        if (s.playing) {
            c.drawRect(cx - 17f, cy - 24f, cx - 7f, cy + 24f, f)
            c.drawRect(cx + 7f, cy - 24f, cx + 17f, cy + 24f, f)
        } else {
            val p = Path().apply { moveTo(cx - 14f, cy - 24f); lineTo(cx + 24f, cy); lineTo(cx - 14f, cy + 24f); close() }
            c.drawPath(p, f)
        }
    }

    override fun onTap(ctx: Context, x: Float, y: Float): Boolean {
        if (!music.snapshot().hasSession) return false
        if (y in CTRL_Y - 90f..CTRL_Y + 90f) {
            when {
                x < Ink.CX - 90f -> music.previous()
                x > Ink.CX + 90f -> music.next()
                else -> music.playPause()
            }
            return true
        }
        if (y < 300f) { music.openApp(); return true }
        return false
    }

    private fun mmss(ms: Long): String {
        val s = (ms / 1000).toInt()
        return "%d:%02d".format(s / 60, s % 60)
    }

    companion object { const val CTRL_Y = 640f }
}

// ===================================================================== Reloj y tiempo

class InkWeather(private val ctx: Context, private val src: WeatherSource) : InkWidget(Prefs.P_WEATHER) {
    override fun stamp() = minute() * 1000 + src.version
    override fun tick() = src.tick()

    override fun draw(c: Canvas) {
        val now = Calendar.getInstance()
        val clock = SimpleDateFormat(if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm", Ink.ES).format(now.time)
        c.drawText(clock, Ink.CX, 175f, Ink.text(Ink.bold, 150f))
        c.drawText(SimpleDateFormat("EEEE, d 'de' MMMM", Ink.ES).format(now.time), Ink.CX, 240f, Ink.text(Ink.italic, 44f, Ink.SOFT))
        Ink.brush(c, Ink.CX - 200f, 290f, Ink.CX + 200f, 290f, 3f, Ink.FAINT)

        val place = Prefs.place(ctx)
        val raw = src.raw
        if (place == null || raw == null) {
            c.drawText(if (place == null) "Elige tu ciudad" else "Cargando el tiempo…", Ink.CX, 420f, Ink.text(Ink.bold, 50f))
            c.drawText(if (place == null) "en los ajustes del fondo" else place.name, Ink.CX, 480f, Ink.text(Ink.italic, 38f, Ink.SOFT))
            return
        }
        try {
            val cur = raw.getJSONObject("current")
            val code = cur.getInt("weather_code")
            val day = cur.optInt("is_day", 1) == 1
            val temp = "${cur.getDouble("temperature_2m").roundToInt()}°"
            c.drawText(temp, Ink.CX + 20f, 440f, Ink.text(Ink.bold, 120f, Ink.INK, Paint.Align.RIGHT))
            Ink.weatherIcon(c, code, day, Ink.CX + 140f, 385f, 80f)
            val sub = Ink.text(Ink.italic, 42f, Ink.SOFT)
            c.drawText(Ink.fit("${Icons.describe(code)} · ${place.name}", sub, 620f), Ink.CX, 505f, sub)

            val hourly = raw.getJSONObject("hourly")
            val times = hourly.getJSONArray("time")
            val temps = hourly.getJSONArray("temperature_2m")
            val nowKey = SimpleDateFormat("yyyy-MM-dd'T'HH:00", Locale.US).format(now.time)
            var i0 = 0
            for (i in 0 until times.length()) if (times.getString(i) == nowKey) { i0 = i; break }
            var lo = Double.MAX_VALUE
            var hi = -Double.MAX_VALUE
            val today = nowKey.substring(0, 10)
            for (i in 0 until times.length()) if (times.getString(i).startsWith(today)) {
                lo = min(lo, temps.getDouble(i)); hi = max(hi, temps.getDouble(i))
            }
            if (hi > lo) c.drawText("máx ${hi.roundToInt()}°  ·  mín ${lo.roundToInt()}°", Ink.CX, 555f, Ink.text(Ink.regular, 36f, Ink.GREY))
            val slots = ArrayList<Int>()
            var i = i0 + 1
            while (i < times.length() && slots.size < 4) {
                if (times.getString(i).substring(11, 13).toInt() % 3 == 0) { slots.add(i); i += 3 } else i++
            }
            slots.forEachIndexed { k, idx ->
                val x = Ink.CX - 225f + k * 150f
                c.drawText(times.getString(idx).substring(11, 13) + " h", x, 640f, Ink.text(Ink.regular, 36f, Ink.GREY))
                c.drawText("${temps.getDouble(idx).roundToInt()}°", x, 700f, Ink.text(Ink.bold, 54f))
            }
        } catch (_: Exception) {
            c.drawText("Sin datos del tiempo", Ink.CX, 440f, Ink.text(Ink.italic, 44f, Ink.SOFT))
        }
    }
}

// ===================================================================== Agenda

class InkAgenda(private val ctx: Context, private val src: AgendaSource) : InkWidget(Prefs.P_AGENDA) {
    override fun stamp() = minute() * 1000 + src.version + if (src.hasPermission()) 500 else 0
    override fun tick() = src.tick()
    override fun onShown() = src.invalidate()

    override fun onTap(ctx: Context, x: Float, y: Float): Boolean {
        val uri = android.provider.CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
            .appendPath(System.currentTimeMillis().toString()).build()
        Launch.activity(ctx, Intent(Intent.ACTION_VIEW, uri))
        return true
    }

    override fun draw(c: Canvas) {
        val now = System.currentTimeMillis()
        c.drawText("Hoy", 70f, 110f, Ink.text(Ink.bold, 64f, Ink.INK, Paint.Align.LEFT))
        c.drawText(SimpleDateFormat("EEEE d", Ink.ES).format(Date(now)), 630f, 108f, Ink.text(Ink.italic, 42f, Ink.SOFT, Paint.Align.RIGHT))
        Ink.brush(c, 70f, 140f, 630f, 140f, 3f, Ink.FAINT)
        if (!src.hasPermission()) {
            Ink.message(c, "Sin calendario", "Permítelo en los ajustes del fondo")
            return
        }
        val evs = src.today.filter { it.end > now || it.allDay }.take(5)
        if (evs.isEmpty()) {
            c.drawText("Nada más por hoy", Ink.CX, 330f, Ink.text(Ink.italic, 50f, Ink.SOFT))
        }
        val title = Ink.text(Ink.regular, 44f)
        evs.forEachIndexed { i, e ->
            val y = 220f + i * 88f
            val next = i == 0 && !e.allDay
            if (next) c.drawLine(52f, y - 36f, 52f, y + 6f, Ink.line(Ink.RED, 9f))
            c.drawText(if (e.allDay) "todo el día" else Ink.hm(ctx, e.begin), 70f, y, Ink.text(Ink.regular, 34f, Ink.GREY, Paint.Align.LEFT))
            c.drawText(Ink.fit(e.title, title, 410f), 230f, y, title)
        }
        src.tomorrow?.let {
            val t = Ink.text(Ink.italic, 38f, Ink.SOFT)
            c.drawText(Ink.fit("Mañana · ${if (it.allDay) "todo el día" else Ink.hm(ctx, it.begin)}  ${it.title}", t, 600f), Ink.CX, 720f, t)
        }
    }
}

// ===================================================================== Recordatorios

class InkReminders(private val ctx: Context) : InkWidget(Prefs.P_REMIND) {
    override fun stamp() = minute() * 10_000L + ReminderStore.version(ctx)

    override fun draw(c: Canvas) {
        val list = ReminderStore.all(ctx)
        c.drawText("Pendiente", 70f, 110f, Ink.text(Ink.bold, 64f, Ink.INK, Paint.Align.LEFT))
        c.drawText(if (list.isEmpty()) "todo hecho" else "${list.size}", 630f, 108f, Ink.text(Ink.italic, 42f, Ink.SOFT, Paint.Align.RIGHT))
        Ink.brush(c, 70f, 140f, 630f, 140f, 3f, Ink.FAINT)
        if (list.isEmpty()) c.drawText("Nada por hacer", Ink.CX, 330f, Ink.text(Ink.italic, 50f, Ink.SOFT))
        val now = System.currentTimeMillis()
        val endOfDay = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59) }.timeInMillis
        val tp = Ink.text(Ink.regular, 44f, Ink.INK, Paint.Align.LEFT)
        list.take(ROWS).forEachIndexed { i, r ->
            val y = ROW_Y + i * ROW_H
            c.drawRect(RectF(70f, y - 34f, 108f, y + 4f), Ink.line(Ink.INK, 5f))
            val hot = r.due in 1..endOfDay
            val wp = Ink.text(Ink.regular, 32f, if (hot || r.due in 1..now) Ink.RED else Ink.GREY, Paint.Align.RIGHT)
            val label = ReminderStore.whenText(ctx, r.due)
            c.drawText(label, 630f, y, wp)
            c.drawText(Ink.fit(r.text, tp, 630f - wp.measureText(label) - 40f - 135f), 135f, y, tp)
        }
        Ink.brush(c, 120f, ADD_Y - 60f, 580f, ADD_Y - 60f, 3f, Ink.FAINT)
        c.drawText("+  Añadir recordatorio", Ink.CX, ADD_Y, Ink.text(Ink.italic, 44f, Ink.SOFT))
    }

    override fun onTap(ctx: Context, x: Float, y: Float): Boolean {
        if (y > ADD_Y - 60f) {
            Launch.activity(ctx, Intent(ctx, ReminderActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
            return true
        }
        val list = ReminderStore.all(ctx)
        val i = ((y - (ROW_Y - 60f)) / ROW_H).toInt()
        if (x < 150f && i in 0 until min(ROWS, list.size)) {
            ReminderStore.complete(ctx, list[i].id)
            return true
        }
        return false
    }

    companion object {
        const val ROWS = 5
        const val ROW_Y = 220f
        const val ROW_H = 86f
        const val ADD_Y = 715f
    }
}

// ===================================================================== Tiempo de pantalla

class InkScreen(private val ctx: Context, private val src: ScreenTimeSource) : InkWidget(Prefs.P_SCREEN) {
    override fun stamp() = src.version * 10L + if (src.hasPermission()) 1 else 0
    override fun tick() = src.tick()
    override fun onShown() = src.invalidate()

    override fun draw(c: Canvas) {
        c.drawText("Tiempo de pantalla hoy", Ink.CX, 80f, Ink.text(Ink.italic, 42f, Ink.SOFT))
        if (!src.hasPermission()) {
            Ink.message(c, "Sin acceso al uso", "Permítelo en los ajustes del fondo")
            return
        }
        c.drawText(Ink.dur(src.todayMs), Ink.CX, 200f, Ink.text(Ink.bold, 100f))
        val avg = src.weekAvgMs
        val sub = if (avg > 0) {
            val pct = ((src.todayMs - avg) * 100 / avg).toInt()
            "Media semanal ${Ink.dur(avg)} · ${if (pct >= 0) "+" else "−"}${abs(pct)} %"
        } else "Media semanal: calculando…"
        c.drawText(sub, Ink.CX, 260f, Ink.text(Ink.regular, 36f, Ink.GREY))
        val apps = src.top.take(4)
        val maxMs = apps.firstOrNull()?.ms?.coerceAtLeast(1L) ?: 1L
        val lp = Ink.text(Ink.regular, 42f, Ink.INK, Paint.Align.LEFT)
        apps.forEachIndexed { i, a ->
            val y = 350f + i * 92f
            val d = Ink.dur(a.ms)
            val dp = Ink.text(Ink.regular, 34f, Ink.SOFT, Paint.Align.RIGHT)
            c.drawText(d, 630f, y, dp)
            c.drawText(Ink.fit(a.label, lp, 560f - dp.measureText(d) - 70f), 70f, y, lp)
            c.drawLine(70f, y + 22f, 630f, y + 22f, Ink.line(Ink.FAINT, 5f))
            c.drawLine(70f, y + 22f, 70f + 560f * a.ms / maxMs, y + 22f, Ink.line(if (i == 0) Ink.RED else Ink.INK, 7f))
        }
        c.drawText("Desbloqueos hoy: ${src.unlocks}", Ink.CX, 735f, Ink.text(Ink.italic, 38f, Ink.SOFT))
    }
}

// ===================================================================== Cielo y luna

class InkSky(private val ctx: Context) : InkWidget(Prefs.P_SKY) {
    override fun stamp() = minute()

    override fun draw(c: Canvas) {
        val now = System.currentTimeMillis()
        val phase = Astro.phase(now)
        val place = Prefs.place(ctx)
        val south = (place?.lat ?: 40.0) < 0
        moon(c, Ink.CX, 210f, 140f, phase, south)
        c.drawText(Astro.phaseName(phase), Ink.CX, 440f, Ink.text(Ink.bold, 56f))
        c.drawText("Iluminada ${(Astro.illumination(phase) * 100).roundToInt()} %", Ink.CX, 495f, Ink.text(Ink.italic, 42f, Ink.SOFT))
        val lat = place?.lat ?: 40.4
        val lon = place?.lon ?: -3.7
        fun next(moon: Boolean, rise: Boolean) = Astro.events(moon, lat, lon, now).firstOrNull { it.rise == rise }?.let { Ink.hm(ctx, it.atMs) } ?: "—"
        val t = Ink.text(Ink.regular, 38f, Ink.INK)
        c.drawText("Sale la luna ${next(true, true)}  ·  se pone ${next(true, false)}", Ink.CX, 590f, t)
        c.drawCircle(Ink.CX - 250f, 653f, 12f, Ink.fill(Ink.RED))
        c.drawText("Amanece ${next(false, true)}  ·  anochece ${next(false, false)}", Ink.CX + 15f, 665f, t)
        if (place == null) c.drawText("Elige tu ciudad en los ajustes", Ink.CX, 735f, Ink.text(Ink.italic, 34f, Ink.GREY))
    }

    /** Ink disc with the unlit part shaded; the lit part stays the colour of the water. */
    private fun moon(c: Canvas, cx: Float, cy: Float, r: Float, phase: Double, south: Boolean) {
        val disc = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        val waxing = phase < 0.5
        val rightLit = if (south) !waxing else waxing
        val k = cos(2 * Math.PI * phase).toFloat()          // 1 new, -1 full
        val half = Path().apply {
            addArc(RectF(cx - r, cy - r, cx + r, cy + r), if (rightLit) -90f else 90f, 180f)
            close()
        }
        val ell = Path().apply { addOval(RectF(cx - r * abs(k), cy - r, cx + r * abs(k), cy + r), Path.Direction.CW) }
        val lit = Path(half)
        if (k < 0) lit.op(ell, Path.Op.UNION) else lit.op(ell, Path.Op.DIFFERENCE)
        val dark = Path(disc).apply { op(lit, Path.Op.DIFFERENCE) }
        c.drawPath(dark, Ink.fill(0xD81E1713.toInt()))
        c.drawCircle(cx, cy, r, Ink.line(Ink.INK, 6f))
    }
}

// ===================================================================== Sistema

class InkSystem(private val ctx: Context) : InkWidget(Prefs.P_SYSTEM) {
    override fun stamp() = minute()

    override fun draw(c: Canvas) {
        c.drawText("Sistema", Ink.CX, 80f, Ink.text(Ink.italic, 42f, Ink.SOFT))
        val bat = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bat?.let { it.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1) } ?: 0
        val status = bat?.getIntExtra(BatteryManager.EXTRA_STATUS, 0) ?: 0
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val temp = (bat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        c.drawText("$level %", Ink.CX, 210f, Ink.text(Ink.bold, 120f, if (level <= 20 && !charging) Ink.RED else Ink.INK))
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val sub = if (charging) {
            val left = bm.computeChargeTimeRemaining()
            if (left > 0) "Cargando · lleno en ${Ink.dur(left)}" else "Cargando"
        } else "Batería"
        c.drawText(sub, Ink.CX, 270f, Ink.text(Ink.italic, 42f, Ink.SOFT))

        val st = StatFs(Environment.getDataDirectory().path)
        val total = st.totalBytes / 1e9f
        val used = total - st.availableBytes / 1e9f
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val ramT = mi.totalMem / 1e9f
        val ramU = (mi.totalMem - mi.availMem) / 1e9f
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        val thermal = when (pm.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE, PowerManager.THERMAL_STATUS_LIGHT -> "normal"
            PowerManager.THERMAL_STATUS_MODERATE -> "templado"
            else -> "caliente"
        }
        row(c, 380f, "Almacenamiento", "%.0f de %.0f GB".format(Ink.ES, used, total), used / total)
        row(c, 500f, "Memoria", "%.1f de %.0f GB".format(Ink.ES, ramU, ramT), ramU / ramT)
        c.drawText("Temperatura %.0f° · %s".format(Ink.ES, temp, thermal), Ink.CX, 650f, Ink.text(Ink.regular, 40f, Ink.INK))
    }

    private fun row(c: Canvas, y: Float, label: String, value: String, frac: Float) {
        c.drawText(label, 70f, y, Ink.text(Ink.regular, 42f, Ink.INK, Paint.Align.LEFT))
        c.drawText(value, 630f, y, Ink.text(Ink.regular, 36f, Ink.SOFT, Paint.Align.RIGHT))
        c.drawLine(70f, y + 28f, 630f, y + 28f, Ink.line(Ink.FAINT, 6f))
        c.drawLine(70f, y + 28f, 70f + 560f * frac.coerceIn(0f, 1f), y + 28f, Ink.line(if (frac > 0.9f) Ink.RED else Ink.INK, 8f))
    }
}

fun createInkWidgets(ctx: Context, music: MusicTracker, weather: WeatherSource, agenda: AgendaSource): Map<String, InkWidget> =
    linkedMapOf(
        Prefs.P_MUSIC to InkMusic(ctx, music),
        Prefs.P_WEATHER to InkWeather(ctx, weather),
        Prefs.P_AGENDA to InkAgenda(ctx, agenda),
        Prefs.P_SYSTEM to InkSystem(ctx),
        Prefs.P_SKY to InkSky(ctx),
        Prefs.P_SCREEN to InkScreen(ctx, ScreenTimeSource(ctx)),
        Prefs.P_REMIND to InkReminders(ctx),
    )
