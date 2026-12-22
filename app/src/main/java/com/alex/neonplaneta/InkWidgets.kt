package com.alex.neonplaneta

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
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
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Widgets of the "Tinta y bambú" wallpaper, painted in sepia ink on a transparent 700x780 layer
 * that floats on the pond. Nothing is smaller than 40 px here (about 2.3 mm on the phone).
 */
object Ink {
    const val INK = 0xFF120D09.toInt()
    const val SOFT = 0xFF2F2620.toInt()
    const val GREY = 0xFF4D433A.toInt()
    const val FAINT = 0x57120D09
    const val RED = 0xFFA5231A.toInt()
    const val W = 700f
    const val H = 780f
    const val CX = 350f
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

    /** Like [fit], but a long text first gets a little smaller (down to [least]) before losing its end. */
    fun shrink(s: String, p: TextPaint, w: Float, least: Float): String {
        val m = p.measureText(s)
        if (m > w) p.textSize = max(least, p.textSize * w / m * 0.995f)
        return fit(s, p, w)
    }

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

    /** [s] in one or two lines no wider than [w], cut between words. */
    fun lines(s: String, p: TextPaint, w: Float, max: Int): List<String> {
        if (max < 2 || p.measureText(s) <= w) return listOf(fit(s, p, w))
        var cut = 0
        for (i in s.indices) if (s[i] == ' ' && p.measureText(s, 0, i) <= w) cut = i
        if (cut == 0) return listOf(fit(s, p, w))
        return listOf(s.substring(0, cut), fit(s.substring(cut + 1), p, w))
    }

    fun message(c: Canvas, title: String, sub: String) {
        c.drawText(title, CX, 370f, text(bold, 66f))
        c.drawText(sub, CX, 438f, text(italic, 46f, SOFT))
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
        val jit = FloatArray(16 * 4) { rnd.nextFloat() * 7f }   // hand-cut edge along the four sides
        fun edgeJit(t: Float, side: Int): Float {
            val f = t * 6f
            val i = f.toInt().coerceIn(0, 5)
            val k = (f - i).let { it * it * (3 - 2 * it) }
            return jit[side * 16 + i] * (1 - k) + jit[side * 16 + i + 1] * k
        }
        // stretched so that a pale or a dark cover still reads as black on paper
        val hist = IntArray(256)
        for (c in px) hist[(0.3f * ((c shr 16) and 0xFF) + 0.59f * ((c shr 8) and 0xFF) + 0.11f * (c and 0xFF)).toInt().coerceIn(0, 255)]++
        fun level(share: Float): Float { var n = 0; for (i in 0..255) { n += hist[i]; if (n >= share * px.size) return i.toFloat() }; return 255f }
        val lo = min(level(0.04f), 90f)
        val hi = max(level(0.96f), lo + 90f)
        val ink = Ink.INK
        val red = Ink.RED
        for (y in 0 until size) for (x in 0 until size) {
            val c = px[y * size + x]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val bl = c and 0xFF
            val lum = 0.3f * r + 0.59f * g + 0.11f * bl
            val redness = ((r - bl) / 120f).coerceIn(0f, 1f) * (lum / 140f).coerceIn(0f, 1f)
            val amt = ((1 - (lum - lo) / (hi - lo)).coerceIn(0f, 1f)).let { Math.pow(it.toDouble(), 0.8).toFloat() }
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
            artInk = s.art?.let { try { InkArt.convert(it, 240) } catch (_: Exception) { null } }
        }
        val art = artInk
        if (art != null) c.drawBitmap(art, cx - 120f, 36f, null)
        else c.drawCircle(cx, 160f, 95f, Ink.line(Ink.INK, 10f))

        val title = Ink.text(Ink.bold, 72f)
        c.drawText(Ink.shrink(s.title.ifEmpty { "Sin título" }, title, 660f, 52f), cx, 358f, title)
        val artist = Ink.text(Ink.italic, 50f, Ink.SOFT)
        c.drawText(Ink.shrink(s.artist, artist, 620f, 42f), cx, 420f, artist)

        val y = 484f
        val frac = if (s.durationMs > 0) (music.positionMs().toFloat() / s.durationMs).coerceIn(0f, 1f) else 0f
        c.drawLine(cx - 270f, y, cx + 270f, y, Ink.line(Ink.FAINT, 5f))
        val x = cx - 270f + 540f * frac
        c.drawLine(cx - 270f, y, x, y, Ink.line(Ink.RED, 10f))
        c.drawCircle(x, y, 14f, Ink.fill(Ink.RED))
        c.drawText(mmss(music.positionMs()), cx - 270f, y + 54f, Ink.text(Ink.regular, 42f, Ink.SOFT, Paint.Align.LEFT))
        if (s.durationMs > 0) c.drawText(mmss(s.durationMs), cx + 270f, y + 54f, Ink.text(Ink.regular, 42f, Ink.SOFT, Paint.Align.RIGHT))

        val cy = CTRL_Y
        val f = Ink.fill(Ink.INK)
        for (sgn in intArrayOf(-1, 1)) {
            for (o in intArrayOf(0, 32)) {
                val bx = cx + sgn * (168f + o) - sgn * 15f
                val p = Path().apply {
                    moveTo(bx + sgn * 18f, cy); lineTo(bx - sgn * 18f, cy - 29f); lineTo(bx - sgn * 18f, cy + 29f); close()
                }
                c.drawPath(p, f)
            }
        }
        c.drawCircle(cx, cy, 62f, Ink.line(Ink.INK, 8f))
        if (s.playing) {
            c.drawRect(cx - 19f, cy - 26f, cx - 7f, cy + 26f, f)
            c.drawRect(cx + 7f, cy - 26f, cx + 19f, cy + 26f, f)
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

    companion object { const val CTRL_Y = 652f }
}

// ===================================================================== Reloj y tiempo

class InkWeather(private val ctx: Context, private val src: WeatherSource) : InkWidget(Prefs.P_WEATHER) {
    override fun stamp() = minute() * 1000 + src.version
    override fun tick() = src.tick()

    override fun draw(c: Canvas) {
        val now = Calendar.getInstance()
        val clock = SimpleDateFormat(if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm", Ink.ES).format(now.time)
        c.drawText(clock, Ink.CX, 160f, Ink.text(Ink.bold, 176f))
        c.drawText(SimpleDateFormat("EEEE, d 'de' MMMM", Ink.ES).format(now.time), Ink.CX, 228f, Ink.text(Ink.italic, 50f, Ink.SOFT))
        Ink.brush(c, Ink.CX - 220f, 272f, Ink.CX + 220f, 272f, 4f, Ink.FAINT)

        val place = Prefs.place(ctx)
        val raw = src.raw
        if (place == null || raw == null) {
            c.drawText(if (place == null) "Elige tu ciudad" else "Cargando el tiempo…", Ink.CX, 420f, Ink.text(Ink.bold, 60f))
            c.drawText(if (place == null) "en los ajustes del fondo" else place.name, Ink.CX, 484f, Ink.text(Ink.italic, 46f, Ink.SOFT))
            return
        }
        try {
            val cur = raw.getJSONObject("current")
            val code = cur.getInt("weather_code")
            val day = cur.optInt("is_day", 1) == 1
            val temp = "${cur.getDouble("temperature_2m").roundToInt()}°"
            c.drawText(temp, Ink.CX + 10f, 420f, Ink.text(Ink.bold, 136f, Ink.INK, Paint.Align.RIGHT))
            Ink.weatherIcon(c, code, day, Ink.CX + 140f, 368f, 86f)
            val sub = Ink.text(Ink.italic, 50f, Ink.SOFT)
            c.drawText(Ink.fit("${Icons.describe(code)} · ${place.name}", sub, 660f), Ink.CX, 492f, sub)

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
            if (hi > lo) c.drawText("máx ${hi.roundToInt()}°  ·  mín ${lo.roundToInt()}°", Ink.CX, 550f, Ink.text(Ink.regular, 44f, Ink.SOFT))
            val slots = ArrayList<Int>()
            var i = i0 + 1
            while (i < times.length() && slots.size < 4) {
                if (times.getString(i).substring(11, 13).toInt() % 3 == 0) { slots.add(i); i += 3 } else i++
            }
            slots.forEachIndexed { k, idx ->
                val x = Ink.CX - 240f + k * 160f
                c.drawText(times.getString(idx).substring(11, 13) + " h", x, 636f, Ink.text(Ink.regular, 42f, Ink.GREY))
                c.drawText("${temps.getDouble(idx).roundToInt()}°", x, 700f, Ink.text(Ink.bold, 62f))
            }
        } catch (_: Exception) {
            c.drawText("Sin datos del tiempo", Ink.CX, 440f, Ink.text(Ink.italic, 48f, Ink.SOFT))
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
        c.drawText("Hoy", L, 104f, Ink.text(Ink.bold, 76f, Ink.INK, Paint.Align.LEFT))
        c.drawText(SimpleDateFormat("EEEE d", Ink.ES).format(Date(now)), R, 102f, Ink.text(Ink.italic, 48f, Ink.SOFT, Paint.Align.RIGHT))
        Ink.brush(c, L, 140f, R, 140f, 4f, Ink.FAINT)
        if (!src.hasPermission()) {
            Ink.message(c, "Sin calendario", "Permítelo en los ajustes del fondo")
            return
        }
        val evs = src.today.filter { it.end > now || it.allDay }.take(5)
        if (evs.isEmpty()) c.drawText("Nada más por hoy", Ink.CX, 340f, Ink.text(Ink.italic, 56f, Ink.SOFT))
        val tp = Ink.text(Ink.regular, 52f, Ink.INK, Paint.Align.LEFT)
        var spare = 6 - evs.size                     // room for that many second lines
        var y = 226f
        evs.forEachIndexed { i, e ->
            val hp = Ink.text(Ink.bold, 46f, if (i == 0) Ink.RED else Ink.SOFT, Paint.Align.LEFT)
            val hour = if (e.allDay) "Hoy" else Ink.hm(ctx, e.begin)
            c.drawText(hour, L, y, hp)
            val x = max(L + 146f, L + hp.measureText(hour) + 24f)       // the title starts after the hour, whatever its width
            tp.textSize = 52f
            if (tp.measureText(e.title) > R - x) tp.textSize = 46f
            val title = Ink.lines(e.title, tp, R - x, if (spare > 0) 2 else 1)
            title.forEachIndexed { k, l -> c.drawText(l, x, y + k * 54f, tp) }
            if (i == 0) c.drawLine(L - 20f, y - 40f, L - 20f, y + 8f + (title.size - 1) * 54f, Ink.line(Ink.RED, 10f))
            if (title.size > 1) { spare--; y += 54f }
            y += 86f
        }
        src.tomorrow?.let {
            val t = Ink.text(Ink.italic, 44f, Ink.SOFT)
            c.drawText(Ink.fit("Mañana · ${if (it.allDay) "" else Ink.hm(ctx, it.begin) + "  "}${it.title}", t, 640f), Ink.CX, 724f, t)
        }
    }

    private companion object { const val L = 50f; const val R = 660f }
}

// ===================================================================== Recordatorios

class InkReminders(private val ctx: Context) : InkWidget(Prefs.P_REMIND) {
    override fun stamp() = minute() * 10_000L + ReminderStore.version(ctx)

    override fun draw(c: Canvas) {
        val list = ReminderStore.all(ctx)
        c.drawText("Pendiente", 40f, 104f, Ink.text(Ink.bold, 76f, Ink.INK, Paint.Align.LEFT))
        c.drawText(if (list.isEmpty()) "todo hecho" else "${list.size}", 660f, 102f, Ink.text(Ink.italic, 48f, Ink.SOFT, Paint.Align.RIGHT))
        Ink.brush(c, 40f, 140f, 660f, 140f, 4f, Ink.FAINT)
        if (list.isEmpty()) c.drawText("Nada por hacer", Ink.CX, 340f, Ink.text(Ink.italic, 56f, Ink.SOFT))
        val endOfDay = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59) }.timeInMillis
        val tp = Ink.text(Ink.regular, 50f, Ink.INK, Paint.Align.LEFT)
        list.take(ROWS).forEachIndexed { i, r ->
            val mid = ROW_Y + i * ROW_H
            c.drawRect(RectF(42f, mid - 23f, 88f, mid + 23f), Ink.line(Ink.INK, 6f))
            val dated = r.due > 0L
            tp.textSize = 50f
            c.drawText(Ink.shrink(r.text, tp, 660f - 116f, 43f), 116f, mid + if (dated) -2f else 16f, tp)
            if (dated) c.drawText(ReminderStore.whenText(ctx, r.due), 116f, mid + 42f,
                Ink.text(Ink.italic, 42f, if (r.due <= endOfDay) Ink.RED else Ink.SOFT, Paint.Align.LEFT))
        }
        Ink.brush(c, 120f, ADD_Y - 62f, 580f, ADD_Y - 62f, 4f, Ink.FAINT)
        c.drawText("+  Añadir recordatorio", Ink.CX, ADD_Y, Ink.text(Ink.italic, 50f, Ink.INK))
    }

    override fun onTap(ctx: Context, x: Float, y: Float): Boolean {
        if (y > ADD_Y - 60f) {
            Launch.activity(ctx, Intent(ctx, ReminderActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
            return true
        }
        val list = ReminderStore.all(ctx)
        val i = floor((y - (ROW_Y - ROW_H / 2f)) / ROW_H).toInt()
        if (x < 150f && i in 0 until min(ROWS, list.size)) {
            ReminderStore.complete(ctx, list[i].id)
            return true
        }
        return false
    }

    companion object {
        const val ROWS = 4
        const val ROW_Y = 212f
        const val ROW_H = 116f
        const val ADD_Y = 728f
    }
}

// ===================================================================== Tiempo de pantalla

class InkScreen(private val ctx: Context, private val src: ScreenTimeSource) : InkWidget(Prefs.P_SCREEN) {
    override fun stamp() = src.version * 10L + if (src.hasPermission()) 1 else 0
    override fun tick() = src.tick()
    override fun onShown() = src.invalidate()

    override fun draw(c: Canvas) {
        c.drawText("Tiempo de pantalla hoy", Ink.CX, 62f, Ink.text(Ink.italic, 48f, Ink.SOFT))
        if (!src.hasPermission()) {
            Ink.message(c, "Sin acceso al uso", "Permítelo en los ajustes del fondo")
            return
        }
        c.drawText(Ink.dur(src.todayMs), Ink.CX, 176f, Ink.text(Ink.bold, 116f))
        val avg = src.weekAvgMs
        val sub = if (avg > 0) {
            val pct = ((src.todayMs - avg) * 100 / avg).toInt()
            "Media ${Ink.dur(avg)} · ${if (pct >= 0) "+" else "−"}${abs(pct)} %"
        } else "Media semanal: calculando…"
        c.drawText(sub, Ink.CX, 240f, Ink.text(Ink.regular, 46f, Ink.SOFT))
        val apps = src.top.take(4)
        val maxMs = apps.firstOrNull()?.ms?.coerceAtLeast(1L) ?: 1L
        val lp = Ink.text(Ink.regular, 50f, Ink.INK, Paint.Align.LEFT)
        apps.forEachIndexed { i, a ->
            val y = 330f + i * 98f
            val d = Ink.dur(a.ms)
            val dp = Ink.text(Ink.bold, 44f, Ink.SOFT, Paint.Align.RIGHT)
            c.drawText(d, 660f, y, dp)
            c.drawText(Ink.fit(a.label, lp, 620f - dp.measureText(d) - 24f), 40f, y, lp)
            c.drawLine(42f, y + 24f, 658f, y + 24f, Ink.line(Ink.FAINT, 5f))
            c.drawLine(42f, y + 24f, 42f + 616f * a.ms / maxMs, y + 24f, Ink.line(if (i == 0) Ink.RED else Ink.INK, 9f))
        }
        c.drawText("Desbloqueos hoy: ${src.unlocks}", Ink.CX, 740f, Ink.text(Ink.italic, 46f, Ink.SOFT))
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
        moon(c, Ink.CX, 170f, 126f, phase, south)
        c.drawText(Astro.phaseName(phase), Ink.CX, 396f, Ink.text(Ink.bold, 66f))
        c.drawText("Iluminada ${(Astro.illumination(phase) * 100).roundToInt()} %", Ink.CX, 456f, Ink.text(Ink.italic, 50f, Ink.SOFT))
        val lat = place?.lat ?: 40.4
        val lon = place?.lon ?: -3.7
        fun next(moon: Boolean, rise: Boolean) = Astro.events(moon, lat, lon, now).firstOrNull { it.rise == rise }?.let { Ink.hm(ctx, it.atMs) } ?: "—"
        Ink.brush(c, 130f, 500f, 570f, 500f, 4f, Ink.FAINT)
        val label = Ink.text(Ink.italic, 48f, Ink.SOFT, Paint.Align.LEFT)
        val hour = Ink.text(Ink.bold, 54f, Ink.INK, Paint.Align.RIGHT)
        fun row(y: Float, name: String, up: String, down: String) {
            c.drawText(name, 60f, y, label)
            c.drawText(up, 430f, y, hour)
            c.drawText(down, 640f, y, hour)
        }
        val small = Ink.text(Ink.italic, 42f, Ink.GREY, Paint.Align.RIGHT)
        c.drawText("sale", 430f, 562f, small)
        c.drawText("se pone", 640f, 562f, small)
        row(626f, "Sol", next(false, true), next(false, false))
        row(694f, "Luna", next(true, true), next(true, false))
        if (place == null) c.drawText("Elige tu ciudad en los ajustes", Ink.CX, 760f, Ink.text(Ink.italic, 42f, Ink.GREY))
    }

    /** The way ink painters do it: the night is washed in around the moon, whose lit part is bare paper. */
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
        val wash = Ink.fill(0xC01E1713.toInt()).apply { maskFilter = BlurMaskFilter(16f, BlurMaskFilter.Blur.NORMAL) }
        c.drawPath(Path().apply {
            addOval(RectF(cx - r * 1.24f, cy - r * 1.16f, cx + r * 1.16f, cy + r * 1.18f), Path.Direction.CW)
            addOval(RectF(cx - r * 1.12f, cy - r * 1.20f, cx + r * 1.26f, cy + r * 1.12f), Path.Direction.CW)
        }, wash)
        c.drawCircle(cx, cy, r, Ink.fill(0xFFF7F0E3.toInt()))
        c.save()
        c.clipPath(disc)
        val sea = Ink.fill(0x2E3A3029).apply { maskFilter = BlurMaskFilter(9f, BlurMaskFilter.Blur.NORMAL) }
        for (m in SEAS) c.drawOval(RectF(cx + (m[0] - m[2]) * r, cy + (m[1] - m[3]) * r, cx + (m[0] + m[2]) * r, cy + (m[1] + m[3]) * r), sea)
        c.drawPath(dark, Ink.fill(0xEC1A130F.toInt()).apply { maskFilter = BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL) })
        c.restore()
    }

    private companion object {
        /** The dark plains of the moon, roughly where they are: x, y, half width, half height (in radii). */
        val SEAS = arrayOf(floatArrayOf(-0.30f, -0.42f, 0.32f, 0.26f), floatArrayOf(0.20f, -0.34f, 0.22f, 0.18f), floatArrayOf(0.40f, -0.04f, 0.25f, 0.19f),
            floatArrayOf(-0.58f, 0.02f, 0.24f, 0.36f), floatArrayOf(-0.20f, 0.30f, 0.24f, 0.17f), floatArrayOf(0.62f, 0.20f, 0.11f, 0.15f))
    }
}

// ===================================================================== Batería y sistema

class InkSystem(private val ctx: Context) : InkWidget(Prefs.P_SYSTEM) {
    override fun stamp() = minute()

    override fun draw(c: Canvas) {
        c.drawText("Batería", Ink.CX, 62f, Ink.text(Ink.italic, 48f, Ink.SOFT))
        val bat = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bat?.let { it.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1) } ?: 0
        val status = bat?.getIntExtra(BatteryManager.EXTRA_STATUS, 0) ?: 0
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val temp = (bat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        c.drawText("$level %", Ink.CX, 196f, Ink.text(Ink.bold, 140f, if (level <= 20 && !charging) Ink.RED else Ink.INK))
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val sub = if (charging) {
            val left = bm.computeChargeTimeRemaining()
            if (left > 0) "Cargando · lleno en ${Ink.dur(left)}" else "Cargando"
        } else "En uso"
        c.drawText(sub, Ink.CX, 262f, Ink.text(Ink.italic, 48f, Ink.SOFT))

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
        row(c, 378f, "Almacenamiento", "%.0f de %.0f GB".format(Ink.ES, used, total), used / total)
        row(c, 508f, "Memoria", "%.1f de %.0f GB".format(Ink.ES, ramU, ramT), ramU / ramT)
        c.drawText("Temperatura %.0f° · %s".format(Ink.ES, temp, thermal), Ink.CX, 660f, Ink.text(Ink.regular, 50f, Ink.INK))
    }

    private fun row(c: Canvas, y: Float, label: String, value: String, frac: Float) {
        c.drawText(label, 40f, y, Ink.text(Ink.regular, 50f, Ink.INK, Paint.Align.LEFT))
        c.drawText(value, 660f, y, Ink.text(Ink.bold, 44f, Ink.SOFT, Paint.Align.RIGHT))
        c.drawLine(42f, y + 32f, 658f, y + 32f, Ink.line(Ink.FAINT, 6f))
        c.drawLine(42f, y + 32f, 42f + 616f * frac.coerceIn(0f, 1f), y + 32f, Ink.line(if (frac > 0.9f) Ink.RED else Ink.INK, 10f))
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
