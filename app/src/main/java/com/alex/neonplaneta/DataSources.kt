package com.alex.neonplaneta

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/** One background thread for all network / database work, so the GL thread never blocks. */
object Bg {
    val exec = Executors.newSingleThreadExecutor()
}

// ===================================================================== weather (Open-Meteo, no key)

class WeatherSource(private val ctx: Context) {
    @Volatile var raw: JSONObject? = null
    @Volatile var version = 0
    @Volatile private var busy = false
    private var fetchedAt = 0L
    private var lastAttempt = 0L
    private var forPlace: Prefs.Place? = null

    init {
        // last good forecast survives restarts
        val p = Prefs.of(ctx)
        p.getString("weather_json", null)?.let {
            try {
                raw = JSONObject(it)
                fetchedAt = p.getLong("weather_at", 0L)
                forPlace = Prefs.place(ctx)
            } catch (_: Exception) { }
        }
    }

    /** Called often while visible; refreshes every 30 min (retry after 5 min on failure). */
    fun tick() {
        val place = Prefs.place(ctx) ?: return
        val now = System.currentTimeMillis()
        val moved = place != forPlace
        val stale = raw == null || moved || now - fetchedAt > 30 * 60_000L
        if (!stale || busy) return
        if (!moved && now - lastAttempt < 5 * 60_000L) return
        busy = true
        lastAttempt = now
        Bg.exec.execute {
            try {
                val tz = URLEncoder.encode(TimeZone.getDefault().id, "UTF-8")
                val url = String.format(
                    Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                        "&current=temperature_2m,weather_code,is_day,wind_speed_10m" +
                        "&hourly=temperature_2m,weather_code,is_day,precipitation_probability" +
                        "&daily=sunrise,sunset&timezone=%s&forecast_days=3",
                    place.lat, place.lon, tz
                )
                val text = Http.get(url)
                val json = JSONObject(text)
                raw = json
                fetchedAt = System.currentTimeMillis()
                forPlace = place
                version++
                Prefs.of(ctx).edit().putString("weather_json", text).putLong("weather_at", fetchedAt).apply()
            } catch (_: Exception) {
            } finally {
                busy = false
            }
        }
    }
}

object Http {
    fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        c.setRequestProperty("User-Agent", "NeonPlaneta/1.0")
        try {
            if (c.responseCode != 200) throw IllegalStateException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}

// ===================================================================== calendar

class AgendaSource(private val ctx: Context) {
    data class Ev(val title: String, val begin: Long, val end: Long, val allDay: Boolean, val location: String, val color: Int)

    @Volatile var today: List<Ev> = emptyList()
    @Volatile var tomorrow: Ev? = null
    @Volatile var busyDays: Set<Int> = emptySet()
    @Volatile var version = 0
    @Volatile private var busy = false
    private var lastQuery = 0L

    private var permChecked = 0L
    @Volatile private var perm = false

    /** Cached: the real check is an IPC call, far too slow to run every frame. */
    fun hasPermission(): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - permChecked > 10_000L || permChecked == 0L) {
            permChecked = now
            perm = ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        }
        return perm
    }

    fun invalidate() { lastQuery = 0L; permChecked = 0L }

    fun tick() {
        if (!hasPermission() || busy) return
        val now = System.currentTimeMillis()
        if (now - lastQuery < 5 * 60_000L) return
        busy = true
        lastQuery = now
        Bg.exec.execute {
            try { query() } catch (_: Exception) { } finally { busy = false }
        }
    }

    private fun query() {
        val cal = Calendar.getInstance()
        val now = cal.timeInMillis
        val todayKey = dayKey(cal)
        val tomorrowCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        val tomorrowKey = dayKey(tomorrowCal)

        val monthStart = (cal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val monthEnd = (monthStart.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
        // also cover tomorrow when today is the last day of the month
        val rangeEnd = maxOf(monthEnd.timeInMillis, tomorrowCal.timeInMillis + 86_400_000L)

        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, monthStart.timeInMillis - 86_400_000L)
            ContentUris.appendId(it, rangeEnd)
        }.build()
        val proj = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.DISPLAY_COLOR,
        )
        val todayList = ArrayList<Ev>()
        var tomorrowFirst: Ev? = null
        val days = HashSet<Int>()
        val month = cal.get(Calendar.MONTH)
        val year = cal.get(Calendar.YEAR)
        val local = Calendar.getInstance()
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"))

        ctx.contentResolver.query(uri, proj, "${CalendarContract.Instances.VISIBLE}=1", null,
            "${CalendarContract.Instances.BEGIN} ASC")?.use { cur ->
            while (cur.moveToNext()) {
                val ev = Ev(
                    cur.getString(0) ?: "(Sin título)",
                    cur.getLong(1), cur.getLong(2), cur.getInt(3) == 1,
                    cur.getString(4) ?: "", cur.getInt(5)
                )
                // all-day events are stored in UTC midnights
                val c0 = if (ev.allDay) utc else local
                c0.timeInMillis = ev.begin
                val endMs = if (ev.allDay) ev.end - 1 else maxOf(ev.begin, ev.end - 1)
                // mark every day of the current month the event touches
                val walker = c0.clone() as Calendar
                var guard = 0
                while (walker.timeInMillis <= endMs && guard < 62) {
                    if (walker.get(Calendar.MONTH) == month && walker.get(Calendar.YEAR) == year) days.add(walker.get(Calendar.DAY_OF_MONTH))
                    walker.add(Calendar.DAY_OF_YEAR, 1); guard++
                }
                val beginKey = dayKey(c0)
                c0.timeInMillis = endMs
                val endKey = dayKey(c0)
                if (beginKey <= todayKey && endKey >= todayKey && (ev.allDay || ev.end > now)) todayList.add(ev)
                if (tomorrowFirst == null && beginKey == tomorrowKey) tomorrowFirst = ev
            }
        }
        // timed events first in time order, all-day ones after
        today = todayList.sortedWith(compareBy({ it.allDay }, { it.begin }))
        tomorrow = tomorrowFirst
        busyDays = days
        version++
    }

    private fun dayKey(c: Calendar) = c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
}

// ===================================================================== astronomy (low precision, offline)

object Astro {
    private const val RAD = PI / 180.0
    const val SYNODIC = 29.530588853

    private fun days(ms: Long) = ms / 86_400_000.0 + 2440587.5 - 2451545.0

    private fun norm(a: Double) = a - 360.0 * floor(a / 360.0)

    /** Returns (right ascension, declination) in degrees. */
    private fun sun(d: Double): Pair<Double, Double> {
        val g = norm(357.529 + 0.98560028 * d) * RAD
        val q = norm(280.459 + 0.98564736 * d)
        val l = (q + 1.915 * sin(g) + 0.020 * sin(2 * g)) * RAD
        val e = (23.439 - 0.00000036 * d) * RAD
        val ra = atan2(cos(e) * sin(l), cos(l)) / RAD
        val dec = asin(sin(e) * sin(l)) / RAD
        return ra to dec
    }

    private fun moon(d: Double): Pair<Double, Double> {
        val l = norm(218.316 + 13.176396 * d)
        val m = norm(134.963 + 13.064993 * d) * RAD
        val f = norm(93.272 + 13.229350 * d) * RAD
        val lam = (l + 6.289 * sin(m)) * RAD
        val bet = (5.128 * sin(f)) * RAD
        val e = 23.4397 * RAD
        val ra = atan2(sin(lam) * cos(e) - tan(bet) * sin(e), cos(lam)) / RAD
        val dec = asin(sin(bet) * cos(e) + cos(bet) * sin(e) * sin(lam)) / RAD
        return ra to dec
    }

    private fun altitude(radec: Pair<Double, Double>, d: Double, lat: Double, lon: Double): Double {
        val lst = norm(280.46061837 + 360.98564736629 * d + lon)
        val h = (lst - radec.first) * RAD
        val dec = radec.second * RAD
        val phi = lat * RAD
        return asin(sin(phi) * sin(dec) + cos(phi) * cos(dec) * cos(h)) / RAD
    }

    data class Event(val rise: Boolean, val atMs: Long)

    /** Rise/set times of the sun (moon = false) or the moon in [fromMs, fromMs + hours]. */
    fun events(moon: Boolean, lat: Double, lon: Double, fromMs: Long, hours: Int = 48): List<Event> {
        val h0 = if (moon) 0.125 else -0.833
        val step = 10 * 60_000L
        val out = ArrayList<Event>()
        var prevT = fromMs
        var prev = alt(moon, prevT, lat, lon) - h0
        var t = fromMs + step
        val end = fromMs + hours * 3_600_000L
        while (t <= end) {
            val cur = alt(moon, t, lat, lon) - h0
            if ((prev < 0) != (cur < 0)) {
                val f = prev / (prev - cur)
                out.add(Event(cur > 0, prevT + ((t - prevT) * f).toLong()))
            }
            prev = cur; prevT = t; t += step
        }
        return out
    }

    private fun alt(moon: Boolean, ms: Long, lat: Double, lon: Double): Double {
        val d = days(ms)
        return altitude(if (moon) moon(d) else sun(d), d, lat, lon)
    }

    /** Height of the sun over the horizon, in degrees. */
    fun sunAltitude(ms: Long, lat: Double, lon: Double) = alt(false, ms, lat, lon)

    /** Moon phase as a fraction of the synodic month: 0 = new, 0.5 = full. */
    fun phase(ms: Long): Double {
        val jd = ms / 86_400_000.0 + 2440587.5
        val age = (jd - 2451550.1) % SYNODIC
        return (if (age < 0) age + SYNODIC else age) / SYNODIC
    }

    fun illumination(phase: Double) = (1 - cos(2 * PI * phase)) / 2

    fun phaseName(p: Double) = when {
        p < 0.0339 -> "Luna nueva"
        p < 0.216 -> "Luna creciente"
        p < 0.284 -> "Cuarto creciente"
        p < 0.466 -> "Gibosa creciente"
        p < 0.534 -> "Luna llena"
        p < 0.716 -> "Gibosa menguante"
        p < 0.784 -> "Cuarto menguante"
        p < 0.966 -> "Luna menguante"
        else -> "Luna nueva"
    }
}
