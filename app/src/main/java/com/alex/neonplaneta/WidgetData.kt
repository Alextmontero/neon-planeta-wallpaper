package com.alex.neonplaneta

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What the widgets say, free of how each wallpaper draws it. */
object WidgetData {

    class Slot(val hour: String, val temp: Int, val code: Int, val day: Boolean)
    class Now(val temp: Int, val code: Int, val day: Boolean, val hi: Int?, val lo: Int?, val slots: List<Slot>)

    fun weather(raw: JSONObject?, max: Int = 4): Now? {
        if (raw == null) return null
        return try {
            val cur = raw.getJSONObject("current")
            val hourly = raw.getJSONObject("hourly")
            val times = hourly.getJSONArray("time")
            val temps = hourly.getJSONArray("temperature_2m")
            val codes = hourly.optJSONArray("weather_code")
            val days = hourly.optJSONArray("is_day")
            val key = SimpleDateFormat("yyyy-MM-dd'T'HH:00", Locale.US).format(Date())
            var i0 = 0
            var lo = Double.MAX_VALUE; var hi = -Double.MAX_VALUE
            for (i in 0 until times.length()) {
                val t = times.getString(i)
                if (t == key) i0 = i
                if (t.startsWith(key.substring(0, 10))) { lo = min(lo, temps.getDouble(i)); hi = max(hi, temps.getDouble(i)) }
            }
            val slots = ArrayList<Slot>()
            var i = i0 + 1
            while (i < times.length() && slots.size < max) {
                val h = times.getString(i).substring(11, 13)
                if (h.toInt() % 3 == 0) {
                    slots.add(Slot(h, temps.getDouble(i).roundToInt(), codes?.optInt(i) ?: 0, (days?.optInt(i, 1) ?: 1) == 1))
                    i += 3
                } else i++
            }
            Now(cur.getDouble("temperature_2m").roundToInt(), cur.getInt("weather_code"), cur.optInt("is_day", 1) == 1,
                if (hi > lo) hi.roundToInt() else null, if (hi > lo) lo.roundToInt() else null, slots)
        } catch (_: Exception) { null }
    }

    class System(val level: Int, val charging: Boolean, val fullInMs: Long, val temp: Int, val thermal: String,
                 val diskUsed: Float, val diskTotal: Float, val ramUsed: Float, val ramTotal: Float)

    fun system(ctx: Context): System {
        val bat = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bat?.let { it.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1) } ?: 0
        val status = bat?.getIntExtra(BatteryManager.EXTRA_STATUS, 0) ?: 0
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val st = StatFs(Environment.getDataDirectory().path)
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        val thermal = when (pm.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE, PowerManager.THERMAL_STATUS_LIGHT -> "normal"
            PowerManager.THERMAL_STATUS_MODERATE -> "templado"
            else -> "caliente"
        }
        return System(level, charging, if (charging) bm.computeChargeTimeRemaining() else -1L,
            ((bat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f).roundToInt(), thermal,
            (st.totalBytes - st.availableBytes) / 1e9f, st.totalBytes / 1e9f, (mi.totalMem - mi.availMem) / 1e9f, mi.totalMem / 1e9f)
    }

    class Sky(val phase: Double, val name: String, val lit: Int, val south: Boolean, val sunRise: String, val sunSet: String,
              val moonRise: String, val moonSet: String, val hasPlace: Boolean)

    fun sky(ctx: Context): Sky {
        val now = java.lang.System.currentTimeMillis()
        val p = Prefs.place(ctx)
        val lat = p?.lat ?: 40.4
        val lon = p?.lon ?: -3.7
        val sun = Astro.events(false, lat, lon, now)
        val moon = Astro.events(true, lat, lon, now)
        fun first(e: List<Astro.Event>, rise: Boolean) = e.firstOrNull { it.rise == rise }?.let { Ink.hm(ctx, it.atMs) } ?: "--"
        val phase = Astro.phase(now)
        return Sky(phase, Astro.phaseName(phase), (Astro.illumination(phase) * 100).roundToInt(), lat < 0,
            first(sun, true), first(sun, false), first(moon, true), first(moon, false), p != null)
    }

    fun endOfDay(): Long = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59) }.timeInMillis

    fun openCalendar(ctx: Context) {
        val uri = android.provider.CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
            .appendPath(java.lang.System.currentTimeMillis().toString()).build()
        Launch.activity(ctx, Intent(Intent.ACTION_VIEW, uri))
    }

    fun addReminder(ctx: Context) = Launch.activity(ctx, Intent(ctx, ReminderActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))

    fun mmss(ms: Long): String { val s = (ms / 1000).toInt(); return "%d:%02d".format(s / 60, s % 60) }
}
