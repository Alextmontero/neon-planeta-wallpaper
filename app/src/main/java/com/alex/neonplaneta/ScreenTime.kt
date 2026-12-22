package com.alex.neonplaneta

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Process
import android.os.SystemClock
import android.text.TextUtils
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Per-app foreground time for today, the weekly average and today's unlocks (Android usage stats). */
class ScreenTimeSource(private val ctx: Context) {
    data class AppUse(val pkg: String, val label: String, val ms: Long)

    @Volatile var todayMs = 0L
    @Volatile var top: List<AppUse> = emptyList()
    @Volatile var weekAvgMs = -1L
    /** The six days before today, oldest first: when each began and what it added up to. */
    @Volatile var days: List<Pair<Long, Long>> = emptyList()
    @Volatile var unlocks = 0
    @Volatile var version = 0
    @Volatile private var busy = false
    private var lastQuery = 0L
    private var permChecked = 0L
    @Volatile private var perm = false
    private val dayCache = HashMap<Int, Long>()
    private val countable = HashMap<String, Boolean>()
    private val labels = HashMap<String, String>()
    private var homes: Set<String>? = null

    fun hasPermission(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (permChecked == 0L || now - permChecked > 10_000L) {
            permChecked = now
            perm = try {
                val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
                val mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
                if (mode == AppOpsManager.MODE_DEFAULT)
                    ctx.checkSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
                else mode == AppOpsManager.MODE_ALLOWED
            } catch (_: Exception) { false }
        }
        return perm
    }

    fun invalidate() { lastQuery = 0L; permChecked = 0L }

    /** Refreshes every 2 minutes while the wallpaper is visible. */
    fun tick() {
        if (busy || !hasPermission()) return
        val now = System.currentTimeMillis()
        if (now - lastQuery < 120_000L) return
        busy = true
        lastQuery = now
        Bg.exec.execute {
            try { query() } catch (_: Exception) { } finally { busy = false }
        }
    }

    private fun midnight(daysAgo: Int): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, -daysAgo)
    }.timeInMillis

    private fun query() {
        val start = midnight(0)
        val now = System.currentTimeMillis()
        val (perApp, unl) = usage(start, now)
        val sorted = perApp.entries.sortedByDescending { it.value }
        top = sorted.take(4).map { AppUse(it.key, label(it.key), it.value) }
        todayMs = perApp.values.sum()
        unlocks = unl

        // average of the last 7 full days (only days with any use, so a fresh install isn't skewed)
        var sum = 0L
        var used = 0
        val past = ArrayList<Pair<Long, Long>>()
        for (d in 1..7) {
            val s = midnight(d)
            val e = midnight(d - 1)
            val key = (s / 86_400_000L).toInt()
            val total = dayCache.getOrPut(key) { usage(s, e).first.values.sum() }
            if (total > 0) { sum += total; used++ }
            if (d < 7) past.add(0, s to total)
        }
        weekAvgMs = if (used > 0) sum / used else -1L
        days = past
        if (dayCache.size > 20) dayCache.keys.sorted().take(dayCache.size - 10).forEach { dayCache.remove(it) }
        version++
    }

    private fun usage(start: Long, end: Long): Pair<Map<String, Long>, Int> {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usm.queryEvents(start - 3 * 3_600_000L, end)
        val open = HashMap<String, Long>()
        val total = HashMap<String, Long>()
        var unlocks = 0
        val e = UsageEvents.Event()
        fun close(pkg: String, ts: Long) {
            val s = open.remove(pkg) ?: return
            val a = max(s, start)
            val b = min(ts, end)
            if (b > a) total[pkg] = (total[pkg] ?: 0L) + (b - a)
        }
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val ts = e.timeStamp
            val pkg = e.packageName ?: continue
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> if (!open.containsKey(pkg)) open[pkg] = ts
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> close(pkg, ts)
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> for (p in open.keys.toList()) close(p, ts)
                UsageEvents.Event.KEYGUARD_HIDDEN -> if (ts >= start) unlocks++
            }
        }
        for (p in open.keys.toList()) close(p, end)
        return total.filter { it.value > 0 && countable(it.key) } to unlocks
    }

    /** Apps with a launcher icon, excluding home screens and the system UI. */
    private fun countable(pkg: String): Boolean = countable.getOrPut(pkg) {
        val pm = ctx.packageManager
        val homeSet = homes ?: pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .map { it.activityInfo.packageName }.toSet().also { homes = it }
        pkg !in homeSet && pkg != "com.android.systemui" && pm.getLaunchIntentForPackage(pkg) != null
    }

    private fun label(pkg: String): String = labels.getOrPut(pkg) {
        try {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) { pkg.substringAfterLast('.') }
    }
}

class ScreenPanel(private val ctx: Context, private val src: ScreenTimeSource) : Panel(Prefs.P_SCREEN) {
    private val icons = HashMap<String, Bitmap?>()

    override fun stamp() = src.version * 10L + if (src.hasPermission()) 1 else 0
    override fun tick() = src.tick()
    override fun onShown() = src.invalidate()

    override val hasPhoto: Boolean get() = src.hasPermission() && src.top.isNotEmpty()

    override fun drawPhoto(c: Canvas) {
        // app icons stay in their own colours (the photo layer is never recoloured by themes)
        src.top.forEachIndexed { i, a ->
            val bmp = icons.getOrPut(a.pkg) { loadIcon(a.pkg) } ?: return@forEachIndexed
            val y = ROW_Y + i * ROW_H
            c.drawBitmap(bmp, null, RectF(TX, y - 4f, TX + 50f, y + 46f), Paint(Paint.FILTER_BITMAP_FLAG))
        }
    }

    override fun draw(c: Canvas) {
        Neon.drawTop(c, "TIEMPO DE PANTALLA", 60f, 45f, Neon.text(Neon.mont600, 34f, Neon.CYAN))
        Neon.drawTop(c, "hoy", W - 60f, 45f, Neon.text(Neon.medium, 30f, Neon.DIM, Paint.Align.RIGHT))
        if (!src.hasPermission()) {
            c.drawText("Permite el acceso al uso", W / 2, 330f, Neon.text(Neon.semi, 50f, Neon.WHITE, Paint.Align.CENTER))
            c.drawText("en la app Neon Planeta (pestaña Inicio)", W / 2, 395f, Neon.text(Neon.regular, 34f, Neon.DIM, Paint.Align.CENTER))
            return
        }
        val today = src.todayMs
        val avg = src.weekAvgMs

        // ring: today against the weekly average (full ring = your average)
        val cx = 230f; val cy = 360f
        val frac = if (avg > 0) today.toFloat() / avg else 0f
        val c1 = if (frac > 1f) Neon.PINK else Neon.VIOLET
        Neon.ring(c, cx, cy, 170f, frac.coerceAtMost(1f), Neon.CYAN, c1, 20f)
        c.drawText(dur(today), cx, cy + 10f, Neon.text(Neon.mont700, 74f, Neon.WHITE, Paint.Align.CENTER))
        c.drawText("hoy", cx, cy + 60f, Neon.text(Neon.medium, 28f, Neon.DIM, Paint.Align.CENTER))
        val avgText = if (avg > 0) "Media semanal: ${dur(avg)}" else "Media semanal: calculando…"
        Neon.drawTop(c, avgText, cx, 560f, Neon.text(Neon.medium, 30f, Neon.LILAC, Paint.Align.CENTER))
        if (avg > 0 && today > 0) {
            val diff = ((today - avg) * 100f / avg).roundToInt()
            val (t, col) = if (diff >= 0) "$diff % más que tu media" to Neon.PINK else "${-diff} % menos que tu media" to Neon.GREEN
            Neon.drawTop(c, t, cx, 605f, Neon.text(Neon.medium, 26f, col, Paint.Align.CENTER))
        }

        // top 4 apps of the day
        val apps = src.top
        if (apps.isEmpty()) {
            Neon.drawTop(c, "Aún no has usado apps hoy", TX, ROW_Y, Neon.text(Neon.medium, 32f, Neon.DIM))
        }
        val maxMs = apps.firstOrNull()?.ms?.coerceAtLeast(1L) ?: 1L
        val colors = intArrayOf(Neon.PINK, Neon.CYAN, Neon.GREEN, Neon.AMBER)
        val name = Neon.text(Neon.regular, 36f, 0xFFD7D7EB.toInt())
        apps.forEachIndexed { i, a ->
            val y = ROW_Y + i * ROW_H
            val col = colors[i % 4]
            val t = dur(a.ms)
            val tp = Neon.text(Neon.semi, 32f, col, Paint.Align.RIGHT)
            Neon.drawTop(c, t, W - 60f, y + 4f, tp)
            val nameW = W - 60f - tp.measureText(t) - 30f - (TX + 66f)
            Neon.drawTop(c, TextUtils.ellipsize(a.label, name, nameW, TextUtils.TruncateAt.END).toString(), TX + 66f, y, name)
            val bx1 = W - 60f
            c.drawRoundRect(RectF(TX, y + 58f, bx1, y + 66f), 4f, 4f, Neon.fill(Neon.TRACK))
            val fx = TX + (bx1 - TX) * (a.ms.toFloat() / maxMs)
            c.drawRoundRect(RectF(TX, y + 58f, fx, y + 66f), 4f, 4f, Neon.fill(col, 10f))
        }
        Neon.drawTop(c, "Desbloqueos hoy: ${src.unlocks}", TX, 590f, Neon.text(Neon.medium, 30f, Neon.GREEN))
    }

    private fun loadIcon(pkg: String): Bitmap? = try {
        val d = ctx.packageManager.getApplicationIcon(pkg)
        val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        d.setBounds(0, 0, 96, 96)
        d.draw(cv)
        b
    } catch (_: Exception) { null }

    companion object {
        private const val W = 1140f
        private const val TX = 480f
        private const val ROW_Y = 120f
        private const val ROW_H = 110f

        fun dur(ms: Long): String {
            val m = (ms / 60_000L).toInt()
            return if (m >= 60) "${m / 60} h %02d".format(m % 60) else "$m min"
        }
    }
}
