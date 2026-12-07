package com.alex.neonplaneta

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import com.alex.neonplaneta.Neon.AMBER
import com.alex.neonplaneta.Neon.CYAN
import com.alex.neonplaneta.Neon.DIM
import com.alex.neonplaneta.Neon.GREEN
import com.alex.neonplaneta.Neon.LILAC
import com.alex.neonplaneta.Neon.PINK
import com.alex.neonplaneta.Neon.VIOLET
import com.alex.neonplaneta.Neon.WHITE
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt

private val ES = Locale("es", "ES")
private const val W = 1140f   // Layout.CARD_W

/** A page of the monitor. draw() paints in card-local coordinates (0..1140 x 0..735). */
abstract class Panel(val key: String) {
    /** Changes whenever the panel must be repainted. */
    abstract fun stamp(): Long
    abstract fun draw(c: Canvas)
    open fun tick() {}
    open fun onShown() {}

    /** Panels with photos (album art) paint them in a separate layer that colour themes leave untouched. */
    open val hasPhoto: Boolean get() = false
    open fun drawPhoto(c: Canvas) {}

    /** A tap inside the card (card-local coordinates, main thread). Returns true if handled. */
    open fun onTap(ctx: Context, x: Float, y: Float): Boolean = false

    protected fun minuteStamp() = System.currentTimeMillis() / 60_000L
}

private fun ellipsize(s: String, p: TextPaint, w: Float) = TextUtils.ellipsize(s, p, w, TextUtils.TruncateAt.END).toString()

private fun hm(ctx: Context, ms: Long): String =
    SimpleDateFormat(if (DateFormat.is24HourFormat(ctx)) "H:mm" else "h:mm a", ES).format(Date(ms))

private fun message(c: Canvas, title: String, sub: String) {
    c.drawText(title, W / 2, 330f, Neon.text(Neon.semi, 52f, WHITE, Paint.Align.CENTER))
    c.drawText(sub, W / 2, 400f, Neon.text(Neon.regular, 36f, DIM, Paint.Align.CENTER))
}

// ===================================================================== 0. Música

class MusicPanel(ctx: Context, private val music: MusicTracker) : Panel(Prefs.P_MUSIC) {
    private val painter = CardPainter(ctx)
    override fun stamp(): Long {
        val s = music.snapshot()
        return music.version * 1_000_000L + (music.positionMs() / 1000) * 2 + if (s.playing) 1 else 0
    }
    override val hasPhoto: Boolean get() = music.snapshot().art != null
    override fun draw(c: Canvas) = painter.draw(c, music.snapshot(), music.positionMs(), CardPainter.UI)
    override fun drawPhoto(c: Canvas) = painter.draw(c, music.snapshot(), music.positionMs(), CardPainter.PHOTO)

    override fun onTap(ctx: Context, x: Float, y: Float): Boolean {
        fun near(cx: Float, r: Float) = Math.hypot((x - cx).toDouble(), (y - Layout.CTRL_Y).toDouble()) <= r
        when {
            near(Layout.PLAY_X, 100f) -> music.playPause()
            near(Layout.PREV_X, 95f) -> music.previous()
            near(Layout.NEXT_X, 95f) -> music.next()
            x in Layout.COVER_X..(Layout.COVER_X + Layout.COVER_S) && y in Layout.COVER_Y..(Layout.COVER_Y + Layout.COVER_S) -> music.openApp()
            else -> return false
        }
        return true
    }
}

/** Every available panel, keyed by its Prefs key. */
fun createPanels(ctx: Context, music: MusicTracker, weather: WeatherSource, agenda: AgendaSource): Map<String, Panel> =
    linkedMapOf(
        Prefs.P_MUSIC to MusicPanel(ctx, music),
        Prefs.P_WEATHER to WeatherPanel(ctx, weather),
        Prefs.P_AGENDA to AgendaPanel(ctx, agenda),
        Prefs.P_SYSTEM to SystemPanel(ctx),
        Prefs.P_SKY to SkyPanel(ctx),
        Prefs.P_SCREEN to ScreenPanel(ctx, ScreenTimeSource(ctx)),
        Prefs.P_REMIND to ReminderPanel(ctx),
    )

// ===================================================================== 1. Reloj y tiempo

class WeatherPanel(private val ctx: Context, private val src: WeatherSource) : Panel(Prefs.P_WEATHER) {
    override fun stamp() = minuteStamp() * 1000 + src.version
    override fun tick() = src.tick()

    override fun draw(c: Canvas) {
        val now = Calendar.getInstance()
        val is24 = DateFormat.is24HourFormat(ctx)
        val clock = SimpleDateFormat(if (is24) "HH:mm" else "h:mm", ES).format(now.time)
        val big = Neon.text(Neon.mont600, 170f, WHITE, glow = 14f).apply { setShadowLayer(16f, 0f, 0f, 0x8828A0C8.toInt()) }
        Neon.drawTop(c, clock, 60f, 20f, big)
        val date = SimpleDateFormat("EEEE, d 'de' MMMM", ES).format(now.time)
        Neon.drawTop(c, date, 66f, 210f, Neon.text(Neon.regular, 40f, LILAC))

        val place = Prefs.place(ctx)
        val raw = src.raw
        if (place == null || raw == null) {
            val t = Neon.text(Neon.medium, 32f, DIM, Paint.Align.RIGHT)
            c.drawText(if (place == null) "Elige tu ciudad" else "Cargando el tiempo…", W - 60f, 150f, t)
            c.drawText(if (place == null) "en la app Neon Planeta" else place.name, W - 60f, 195f, t)
            return
        }
        try {
            drawWeather(c, raw, place, now)
        } catch (_: Exception) {
            c.drawText("Sin datos del tiempo", W - 60f, 150f, Neon.text(Neon.medium, 32f, DIM, Paint.Align.RIGHT))
        }
    }

    private fun drawWeather(c: Canvas, raw: org.json.JSONObject, place: Prefs.Place, now: Calendar) {
        val cur = raw.getJSONObject("current")
        val code = cur.getInt("weather_code")
        val day = cur.optInt("is_day", 1) == 1
        Icons.draw(c, code, day, W - 250f, 110f, 85f, 6f)
        Neon.drawTop(c, "${cur.getDouble("temperature_2m").roundToInt()}°", W - 60f, 165f,
            Neon.text(Neon.mont700, 60f, WHITE, Paint.Align.RIGHT))
        val sub = Neon.text(Neon.medium, 30f, DIM, Paint.Align.RIGHT)
        Neon.drawTop(c, ellipsize("${Icons.describe(code)} · ${place.name}", sub, 560f), W - 60f, 238f, sub)
        c.drawLine(60f, 300f, W - 60f, 300f, Neon.stroke(0x8C6E5AC8.toInt(), 2f, 0f))

        // hourly forecast: next six 3-hour slots
        val hourly = raw.getJSONObject("hourly")
        val times = hourly.getJSONArray("time")
        val temps = hourly.getJSONArray("temperature_2m")
        val codes = hourly.getJSONArray("weather_code")
        val days = hourly.getJSONArray("is_day")
        val probs = hourly.optJSONArray("precipitation_probability")
        val nowKey = SimpleDateFormat("yyyy-MM-dd'T'HH:00", Locale.US).format(now.time)
        var i0 = 0
        for (i in 0 until times.length()) if (times.getString(i) == nowKey) { i0 = i; break }
        val slots = ArrayList<Int>()
        var i = i0 + 1
        while (i < times.length() && slots.size < 6) {
            if (times.getString(i).substring(11, 13).toInt() % 3 == 0) { slots.add(i); i += 3 } else i++
        }
        val step = (W - 120f) / 6f
        val lab = Neon.text(Neon.medium, 26f, DIM, Paint.Align.CENTER)
        val tp = Neon.text(Neon.semi, 46f, WHITE, Paint.Align.CENTER)
        slots.forEachIndexed { k, idx ->
            val x = 60f + step * (k + 0.5f)
            Neon.drawTop(c, times.getString(idx).substring(11, 13) + "h", x, 325f, lab)
            Icons.draw(c, codes.getInt(idx), days.getInt(idx) == 1, x, 410f, 38f, 4f)
            Neon.drawTop(c, "${temps.getDouble(idx).roundToInt()}°", x, 460f, tp)
        }

        // bottom line: rain, wind and next sunrise / sunset
        val rain = probs?.optInt(i0, 0) ?: 0
        val wind = cur.optDouble("wind_speed_10m", 0.0).roundToInt()
        val daily = raw.getJSONObject("daily")
        val rises = daily.getJSONArray("sunrise")
        val sets = daily.getJSONArray("sunset")
        val nowStr = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).format(now.time)
        val sunText = when {
            nowStr < rises.getString(0) -> "Sale el sol ${rises.getString(0).substring(11)}"
            nowStr < sets.getString(0) -> "Se pone el sol ${sets.getString(0).substring(11)}"
            rises.length() > 1 -> "Sale el sol ${rises.getString(1).substring(11)}"
            else -> ""
        }
        Neon.drawTop(c, "Lluvia $rain%   ·   Viento $wind km/h   ·   $sunText", 60f, 590f, Neon.text(Neon.medium, 30f, DIM))
    }
}

// ===================================================================== 2. Agenda

class AgendaPanel(private val ctx: Context, private val src: AgendaSource) : Panel(Prefs.P_AGENDA) {
    override fun stamp() = minuteStamp() * 1000 + src.version + if (src.hasPermission()) 500 else 0
    override fun tick() = src.tick()
    override fun onShown() = src.invalidate()

    override fun onTap(ctx: Context, x: Float, y: Float): Boolean {
        val uri = android.provider.CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
            .appendPath(System.currentTimeMillis().toString()).build()
        Launch.activity(ctx, Intent(Intent.ACTION_VIEW, uri))
        return true
    }

    override fun draw(c: Canvas) {
        val now = Calendar.getInstance()
        Neon.drawTop(c, "HOY", 60f, 50f, Neon.text(Neon.mont600, 34f, CYAN))
        val dayName = SimpleDateFormat("EEEE d", ES).format(now.time).replaceFirstChar { it.uppercase() }
        Neon.drawTop(c, dayName, 60f, 95f, Neon.text(Neon.semi, 60f, WHITE))
        drawMonth(c, now)

        if (!src.hasPermission()) {
            val t = Neon.text(Neon.medium, 32f, DIM)
            Neon.drawTop(c, "Permite el calendario", 60f, 230f, t)
            Neon.drawTop(c, "en la app Neon Planeta", 60f, 275f, t)
            return
        }
        val evs = src.today
        val title = Neon.text(Neon.semi, 46f, WHITE)
        val sub = Neon.text(Neon.medium, 30f, DIM)
        if (evs.isEmpty()) {
            Neon.drawTop(c, "Nada más por hoy", 95f, 230f, title)
            Neon.drawTop(c, "Disfruta del día", 95f, 292f, sub)
            c.drawRoundRect(RectF(60f, 230f, 68f, 330f), 4f, 4f, Neon.fill(CYAN, 12f))
        }
        var y = 195f
        val palette = intArrayOf(CYAN, AMBER, PINK)
        evs.take(3).forEachIndexed { k, e ->
            val color = if (e.color != 0) (e.color or 0xFF000000.toInt()) else palette[k % 3]
            c.drawRoundRect(RectF(60f, y, 68f, y + 108f), 4f, 4f, Neon.fill(Neon.lerp(color, WHITE, 0.25f), 12f))
            Neon.drawTop(c, ellipsize(e.title, title, 520f), 95f, y + 6f, title)
            var line = if (e.allDay) "Todo el día" else "${hm(ctx, e.begin)} – ${hm(ctx, e.end)}"
            if (e.location.isNotBlank()) line += "   ·   ${e.location}"
            Neon.drawTop(c, ellipsize(line, sub, 520f), 95f, y + 68f, sub)
            y += 135f
        }
        val extra = evs.size - 3
        val tm = src.tomorrow
        val foot = Neon.text(Neon.medium, 30f, VIOLET)
        when {
            extra > 0 -> Neon.drawTop(c, "+ $extra evento${if (extra > 1) "s" else ""} más hoy", 60f, 610f, foot)
            tm != null -> {
                val t = if (tm.allDay) "Todo el día" else hm(ctx, tm.begin)
                Neon.drawTop(c, ellipsize("Mañana  ·  $t ${tm.title}", foot, 600f), 60f, 610f, foot)
            }
        }
    }

    private fun drawMonth(c: Canvas, now: Calendar) {
        val gx = W - 430f; val gy = 70f; val cs = 56f
        Neon.drawTop(c, SimpleDateFormat("LLLL", ES).format(now.time).uppercase(ES), gx + cs * 3.5f, gy,
            Neon.text(Neon.mont600, 34f, LILAC, Paint.Align.CENTER))
        val head = Neon.text(Neon.medium, 26f, DIM, Paint.Align.CENTER)
        "LMXJVSD".forEachIndexed { i, ch -> Neon.drawTop(c, ch.toString(), gx + cs * (i + 0.5f), gy + 70f, head) }
        val first = (now.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
        val offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7      // Monday = 0
        val total = now.getActualMaximum(Calendar.DAY_OF_MONTH)
        val today = now.get(Calendar.DAY_OF_MONTH)
        val busy = if (src.hasPermission()) src.busyDays else emptySet()
        val rowH = if (offset + total > 35) 52f else 62f
        val numOn = Neon.text(Neon.medium, 30f, WHITE, Paint.Align.CENTER)
        val numOff = Neon.text(Neon.medium, 30f, 0xFF6E6E96.toInt(), Paint.Align.CENTER)
        for (d in 1..total) {
            val cell = offset + d - 1
            val x = gx + cs * (cell % 7 + 0.5f)
            val yy = gy + 125f + (cell / 7) * rowH
            if (d == today) c.drawOval(RectF(x - 25f, yy - 6f, x + 25f, yy + 44f), Neon.stroke(CYAN, 4f))
            Neon.drawTop(c, d.toString(), x, yy, if (d >= today) numOn else numOff)
            if (d in busy && d != today) c.drawCircle(x, yy + 50f, 4f, Neon.fill(PINK, 6f))
        }
    }
}

// ===================================================================== 3. Sistema

private class G(val label: String, val frac: Float, val value: String, val sub: String, val c0: Int, val c1: Int)

class SystemPanel(private val ctx: Context) : Panel(Prefs.P_SYSTEM) {
    private val history = FloatArray(40)
    private var lastRx = -1L
    private var lastTx = -1L
    private var lastSample = 0L
    private var rxSpeed = 0f
    private var txSpeed = 0f
    private var tickStamp = 0L

    override fun stamp() = tickStamp

    override fun tick() {
        val t = SystemClock.elapsedRealtime()
        if (t - lastSample < 2000) return
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        if (lastRx >= 0 && rx >= lastRx && tx >= lastTx) {
            val dt = (t - lastSample) / 1000f
            rxSpeed = (rx - lastRx) / dt
            txSpeed = (tx - lastTx) / dt
            System.arraycopy(history, 1, history, 0, history.size - 1)
            history[history.size - 1] = rxSpeed
        }
        lastRx = rx; lastTx = tx; lastSample = t
        tickStamp++
    }

    override fun draw(c: Canvas) {
        Neon.drawTop(c, "SISTEMA  //  ${android.os.Build.MODEL.uppercase()}", 60f, 45f, Neon.text(Neon.mont600, 34f, CYAN))

        val bat = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bat?.let { it.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100f / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1) } ?: 0f
        val temp = (bat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val status = bat?.getIntExtra(BatteryManager.EXTRA_STATUS, 0) ?: 0
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val batSub = if (charging) {
            val left = bm.computeChargeTimeRemaining()
            if (left > 0) "Lleno en ${dur(left)}" else "Cargando"
        } else "Sin cargar"

        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        val thermal = when (pm.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE, PowerManager.THERMAL_STATUS_LIGHT -> "Normal"
            PowerManager.THERMAL_STATUS_MODERATE -> "Templado"
            else -> "Caliente"
        }

        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val totalGb = ceil(mi.totalMem / 1e9).toFloat()
        val usedGb = (mi.totalMem - mi.availMem) / 1e9f

        val st = StatFs(Environment.getDataDirectory().path)
        val stTotal = st.totalBytes / 1e9f
        val stUsed = (st.totalBytes - st.availableBytes) / 1e9f

        val gauges = listOf(
            G("BATERÍA", level / 100f, "${level.roundToInt()}%", batSub, GREEN, CYAN),
            G("TEMP.", (temp / 50f).coerceIn(0f, 1f), "${temp.roundToInt()}°", thermal, CYAN, VIOLET),
            G("RAM", usedGb / totalGb, String.format(ES, "%.1f", usedGb), "de ${totalGb.roundToInt()} GB", VIOLET, PINK),
            G("ALMACÉN", stUsed / stTotal, "${(stUsed / stTotal * 100).roundToInt()}%", "${stUsed.roundToInt()}/${stTotal.roundToInt()} GB", PINK, AMBER),
        )
        val step = (W - 80f) / 4f
        val vp = Neon.text(Neon.mont700, 60f, WHITE, Paint.Align.CENTER)
        val lp = Neon.text(Neon.mont600, 34f, LILAC, Paint.Align.CENTER)
        val sp = Neon.text(Neon.medium, 26f, DIM, Paint.Align.CENTER)
        gauges.forEachIndexed { i, g ->
            val cx = 40f + step * (i + 0.5f); val cy = 245f
            Neon.ring(c, cx, cy, 98f, g.frac, g.c0, g.c1, 14f)
            Neon.drawTop(c, g.value, cx, cy - 34f, vp)
            Neon.drawTop(c, g.label, cx, cy + 128f, lp)
            Neon.drawTop(c, g.sub, cx, cy + 172f, sp)
        }

        val y = 480f
        c.drawLine(60f, y, W - 60f, y, Neon.stroke(0x8C6E5AC8.toInt(), 2f, 0f))
        val mono = Neon.text(android.graphics.Typeface.MONOSPACE, 28f, 0xFFB4C8EB.toInt())
        Neon.drawTop(c, "${netName()}   ▲ ${speed(txSpeed)}   ▼ ${speed(rxSpeed)}", 60f, y + 30f, mono)
        Neon.drawTop(c, "ENCENDIDO  ${uptime()}", 60f, y + 80f, mono)

        // download speed history
        val max = (history.maxOrNull() ?: 0f).coerceAtLeast(50_000f)
        val x0 = 160f; val x1 = W - 60f; val base = y + 190f
        val path = Path()
        history.forEachIndexed { i, v ->
            val px = x0 + i * (x1 - x0) / (history.size - 1)
            val py = base - v / max * 55f
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        c.drawPath(path, Neon.stroke(CYAN, 4f, 10f))
        Neon.drawTop(c, "RED", 60f, base - 40f, Neon.text(Neon.medium, 26f, DIM))
    }

    private fun netName(): String {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "SIN CONEXIÓN"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WI-FI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "DATOS"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
            else -> "RED"
        }
    }

    private fun speed(bps: Float) = when {
        bps >= 1_000_000f -> String.format(ES, "%.1f MB/s", bps / 1_000_000f)
        else -> "${(bps / 1000f).roundToInt()} KB/s"
    }

    private fun uptime(): String {
        val m = SystemClock.elapsedRealtime() / 60_000L
        val d = m / 1440; val h = (m / 60) % 24; val mm = m % 60
        return if (d > 0) "$d d %02d h".format(h) else "$h h %02d min".format(mm)
    }

    private fun dur(ms: Long): String {
        val m = ms / 60_000L
        return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
    }
}

// ===================================================================== 5. Cielo y luna

class SkyPanel(private val ctx: Context) : Panel(Prefs.P_SKY) {
    override fun stamp() = minuteStamp()

    override fun draw(c: Canvas) {
        Neon.drawTop(c, "CIELO DE ESTA NOCHE", 60f, 45f, Neon.text(Neon.mont600, 34f, CYAN))
        val now = System.currentTimeMillis()
        val phase = Astro.phase(now)
        val place = Prefs.place(ctx)
        drawMoon(c, 240f, 370f, 160f, phase, (place?.lat ?: 40.0) < 0)

        val tx = 520f
        Neon.drawTop(c, Astro.phaseName(phase), tx, 125f, Neon.text(Neon.semi, 60f, WHITE))
        val illum = (Astro.illumination(phase) * 100).roundToInt()
        val toFull = ((0.5 - phase + 1) % 1.0) * Astro.SYNODIC
        val toNew = ((1.0 - phase) % 1.0) * Astro.SYNODIC
        val next = if (phase < 0.5) "Llena ${inDays(toFull)}" else "Nueva ${inDays(toNew)}"
        Neon.drawTop(c, "Iluminada $illum%  ·  $next", tx, 198f, Neon.text(Neon.medium, 30f, LILAC))

        if (place == null) {
            val t = Neon.text(Neon.medium, 32f, DIM)
            Neon.drawTop(c, "Elige tu ciudad en la app", tx, 320f, t)
            Neon.drawTop(c, "para ver salidas y puestas", tx, 365f, t)
            return
        }
        val sun = Astro.events(false, place.lat, place.lon, now)
        val moon = Astro.events(true, place.lat, place.lon, now)
        val rows = listOf(
            Triple("Sale el sol", sun.firstOrNull { it.rise }?.atMs, AMBER),
            Triple("Se pone el sol", sun.firstOrNull { !it.rise }?.atMs, PINK),
            Triple("Sale la luna", moon.firstOrNull { it.rise }?.atMs, CYAN),
            Triple("Se pone la luna", moon.firstOrNull { !it.rise }?.atMs, VIOLET),
        )
        val lab = Neon.text(Neon.regular, 40f, 0xFFD2D2EB.toInt())
        val dayP = Neon.text(Neon.medium, 28f, DIM, Paint.Align.RIGHT)
        val valP = Neon.text(Neon.semi, 46f, WHITE, Paint.Align.RIGHT)
        var y = 290f
        val today = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        for ((label, at, color) in rows) {
            c.drawCircle(tx + 8f, y + 24f, 8f, Neon.fill(color, 10f))
            Neon.drawTop(c, label, tx + 40f, y, lab)
            if (at == null) {
                Neon.drawTop(c, "—", W - 60f, y, valP)
            } else {
                val time = hm(ctx, at)
                Neon.drawTop(c, time, W - 60f, y, valP)
                val day = Calendar.getInstance().apply { timeInMillis = at }.get(Calendar.DAY_OF_YEAR)
                val tag = when (day) { today -> "hoy"; else -> "mañana" }
                Neon.drawTop(c, tag, W - 72f - valP.measureText(time), y + 12f, dayP)
            }
            y += 78f
        }
    }

    private fun inDays(d: Double): String {
        val n = d.roundToInt()
        return when (n) { 0 -> "hoy"; 1 -> "mañana"; else -> "en $n días" }
    }

    /** Lit part: half disc + half ellipse terminator; waxing lit on the right (northern hemisphere). */
    private fun drawMoon(c: Canvas, cx: Float, cy: Float, r: Float, phase: Double, south: Boolean) {
        c.drawCircle(cx, cy, r + 6f, Neon.stroke(0xFF466EA0.toInt(), 4f, 16f))
        c.drawCircle(cx, cy, r, Neon.fill(0xFF191937.toInt()))
        val k = cos(2 * Math.PI * phase).toFloat()            // 1 new … -1 full
        val rx = r * abs(k)
        val waxing = phase < 0.5
        val p = Path()
        p.moveTo(cx, cy - r)
        p.arcTo(RectF(cx - r, cy - r, cx + r, cy + r), -90f, 180f)        // right half, top → bottom
        val ell = RectF(cx - rx, cy - r, cx + rx, cy + r)
        if (k > 0) p.arcTo(ell, 90f, -180f) else p.arcTo(ell, 90f, 180f)  // back to the top
        p.close()
        c.save()
        if (waxing == south) c.scale(-1f, 1f, cx, cy)
        val lit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(cx + r * 0.2f, cy - r * 0.2f, r * 1.3f, 0xFFF0F4FF.toInt(), 0xFFAAB9E6.toInt(), Shader.TileMode.CLAMP)
            setShadowLayer(18f, 0f, 0f, 0x88C8DCFF.toInt())
        }
        if (phase > 0.0339 && phase < 0.966) c.drawPath(p, lit)
        c.restore()
    }
}
