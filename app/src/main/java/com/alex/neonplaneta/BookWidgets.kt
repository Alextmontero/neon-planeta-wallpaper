package com.alex.neonplaneta

import android.content.Context
import android.graphics.Canvas
import android.graphics.Typeface
import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import kotlin.math.abs
import kotlin.math.floor

/** A spread of the book: gathers what there is to tell and has it cut, painted and printed. Taps in page units. */
abstract class BookWidget(key: String) : InkWidget(key) {
    protected abstract fun page(): PopUp
    override fun draw(c: Canvas) = page().paint(c)
    protected fun day(pattern: String, ms: Long = System.currentTimeMillis()): String = SimpleDateFormat(pattern, Ink.ES).format(Date(ms))

    companion object {
        fun init(ctx: Context) {
            val a = ctx.assets
            Paper.title = Typeface.createFromAsset(a, "fonts/Caprasimo.ttf"); Paper.bold = Typeface.createFromAsset(a, "fonts/Fraunces-Bold.ttf"); Paper.medium = Typeface.createFromAsset(a, "fonts/Fraunces-Medium.ttf")
        }
        val SPREADS by lazy { listOf(Prefs.P_WEATHER to WeatherPop.SPREAD, Prefs.P_AGENDA to AgendaPop.SPREAD, Prefs.P_MUSIC to MusicPop.SPREAD, Prefs.P_REMIND to RemindPop.SPREAD, Prefs.P_SKY to SkyPop.SPREAD, Prefs.P_SCREEN to ScreenPop.SPREAD, Prefs.P_SYSTEM to SystemPop.SPREAD) }
    }
}

class BookWeather(private val ctx: Context, private val src: WeatherSource) : BookWidget(Prefs.P_WEATHER) {
    override fun stamp() = minute() * 1000 + src.version
    override fun tick() = src.tick()
    override fun page() = WeatherPop(day(if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm"), day("EEE d MMM").replace(".", ""), Prefs.place(ctx)?.name, WidgetData.weather(src.raw, 4), Astro.phase(System.currentTimeMillis()))
}

class BookMusic(private val music: MusicTracker) : BookWidget(Prefs.P_MUSIC) {
    // the page is printed anew every five seconds, not every one
    override fun stamp(): Long { val s = music.snapshot(); return music.version * 1_000_000L + (music.positionMs() / 5_000) * 2 + if (s.playing) 1 else 0 }
    override fun page(): PopUp { val s = music.snapshot(); return MusicPop(s.hasSession, s.title.ifEmpty { "Sin título" }, s.artist, s.art, s.playing, if (s.durationMs > 0) music.positionMs().toFloat() / s.durationMs else 0f, if (s.durationMs > 0) WidgetData.mmss(s.durationMs) else "") }
    override fun onTap(ctx: Context, x: Float, y: Float): Boolean {
        if (!music.snapshot().hasSession) return false
        if (y > MusicPop.BY - 240f) { when { x < -230f -> music.previous(); x > 230f -> music.next(); else -> music.playPause() }; return true }
        if (y < 780f) { music.openApp(); return true }
        return false
    }
}

class BookAgenda(private val ctx: Context, private val src: AgendaSource) : BookWidget(Prefs.P_AGENDA) {
    override fun stamp() = minute() * 1000 + src.version + if (src.hasPermission()) 500 else 0
    override fun tick() = src.tick()
    override fun onShown() = src.invalidate()
    override fun onTap(ctx: Context, x: Float, y: Float): Boolean { if (y < 170f) return false; WidgetData.openCalendar(ctx); return true }
    override fun page(): PopUp {
        val now = System.currentTimeMillis(); val c = Calendar.getInstance()
        val evs = if (src.hasPermission()) src.today.filter { it.end > now || it.allDay }.take(4) else emptyList()
        return AgendaPop(day("EEEE d"), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE),
            evs.map { AgendaPop.Item(if (it.allDay) "Hoy" else Ink.hm(ctx, it.begin).replace(" ", ""), it.title, !it.allDay && it.begin - now < 3_600_000L) },
            src.tomorrow?.takeIf { src.hasPermission() }?.let { "Mañana ${if (it.allDay) "" else Ink.hm(ctx, it.begin) + " "}${it.title}" },
            if (!src.hasPermission()) "Sin calendario" to "Permítelo en los ajustes" else if (evs.isEmpty()) "Nada más por hoy" to "Día libre" else null)
    }
}

class BookReminders(private val ctx: Context) : BookWidget(Prefs.P_REMIND) {
    override fun stamp() = minute() * 10_000L + ReminderStore.version(ctx)
    override fun page(): PopUp { val all = ReminderStore.all(ctx); val now = System.currentTimeMillis(); return RemindPop(all.take(RemindPop.ROWS).map { RemindPop.Item(it.text, if (it.due > 0) ReminderStore.whenText(ctx, it.due) else "", it.due in 1 until now) }, all.size) }
    override fun onTap(ctx: Context, x: Float, y: Float): Boolean {
        if (y > 1345f && abs(x) < 480f) { WidgetData.addReminder(ctx); return true }
        val all = ReminderStore.all(ctx); val i = floor((y - (RemindPop.Y0 - RemindPop.DY / 2)) / RemindPop.DY).toInt()
        if (x < -640f && i in 0 until minOf(RemindPop.ROWS, all.size)) { ReminderStore.complete(ctx, all[i].id); return true }
        return false
    }
}

class BookSky(private val ctx: Context) : BookWidget(Prefs.P_SKY) {
    override fun stamp() = minute()
    override fun page(): PopUp { val s = WidgetData.sky(ctx); return SkyPop(s.phase, s.name, s.lit, s.south, s.sunRise to s.sunSet, s.moonRise to s.moonSet) }
}

class BookScreen(private val src: ScreenTimeSource) : BookWidget(Prefs.P_SCREEN) {
    override fun stamp() = src.version * 10L + if (src.hasPermission()) 1 else 0
    override fun tick() = src.tick()
    override fun onShown() = src.invalidate()
    override fun page(): PopUp {
        val days = src.days.map { it.first + 43_200_000L to it.second } + (System.currentTimeMillis() to src.todayMs)
        val week = days.takeLast(7).map { day("EEEEE", it.first).uppercase(Ink.ES) to it.second / 3_600_000f }
        val avg = src.weekAvgMs; val p = if (avg > 0) ((src.todayMs - avg) * 100 / avg).toInt() else 0; val top = src.top.firstOrNull()?.ms?.coerceAtLeast(1L) ?: 1L
        return ScreenPop(Ink.dur(src.todayMs), if (avg > 0) "${abs(p)} % ${if (p >= 0) "más" else "menos"} que tu media" else "", p < 0, List(7 - week.size) { "" to 0f } + week,
            src.top.take(4).map { Triple(it.label, Ink.dur(it.ms), it.ms / top.toFloat()) }, src.unlocks, !src.hasPermission())
    }
}

class BookSystem(private val ctx: Context) : BookWidget(Prefs.P_SYSTEM) {
    override fun stamp() = minute()
    override fun page(): PopUp { val s = WidgetData.system(ctx); return SystemPop(s.level, s.charging, if (s.charging) (if (s.fullInMs > 0) "Llena en ${Ink.dur(s.fullInMs)}" else "Cargando") else "de batería", s.temp, s.diskUsed to s.diskTotal, s.ramUsed to s.ramTotal) }
}
