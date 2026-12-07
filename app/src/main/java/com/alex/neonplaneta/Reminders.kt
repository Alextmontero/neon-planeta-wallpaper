package com.alex.neonplaneta

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class Reminder(val id: Long, val text: String, val due: Long)   // due = 0: no date

/** Reminders kept in the shared preferences; alarms fire a notification at the due time. */
object ReminderStore {
    private const val KEY = "reminders"
    const val CHANNEL = "recordatorios"

    /** Soonest due first; reminders without a date at the end, oldest first. */
    fun all(ctx: Context): List<Reminder> {
        val list = ArrayList<Reminder>()
        try {
            val arr = JSONArray(Prefs.of(ctx).getString(KEY, "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(Reminder(o.getLong("id"), o.getString("text"), o.optLong("due", 0L)))
            }
        } catch (_: Exception) { }
        return list.sortedWith(compareBy<Reminder>({ it.due == 0L }, { if (it.due == 0L) it.id else it.due }))
    }

    private fun save(ctx: Context, list: List<Reminder>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("text", it.text).put("due", it.due)) }
        val p = Prefs.of(ctx)
        p.edit().putString(KEY, arr.toString()).putInt("rem_ver", p.getInt("rem_ver", 0) + 1).apply()
    }

    fun version(ctx: Context) = Prefs.of(ctx).getInt("rem_ver", 0)

    fun add(ctx: Context, text: String, due: Long) {
        val r = Reminder(System.currentTimeMillis(), text, due)
        save(ctx, all(ctx) + r)
        schedule(ctx, r)
    }

    fun complete(ctx: Context, id: Long) {
        save(ctx, all(ctx).filter { it.id != id })
        cancel(ctx, id)
        (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(code(id))
    }

    private fun code(id: Long) = (id % Int.MAX_VALUE).toInt()

    private fun alarmIntent(ctx: Context, r: Reminder?, id: Long): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_FIRE).putExtra("id", id)
        if (r != null) i.putExtra("text", r.text)
        return PendingIntent.getBroadcast(ctx, code(id), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun schedule(ctx: Context, r: Reminder) {
        if (r.due <= System.currentTimeMillis()) return
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // a short window instead of an exact alarm: no special permission needed, may arrive a few minutes late
        am.setWindow(AlarmManager.RTC_WAKEUP, r.due, 5 * 60_000L, alarmIntent(ctx, r, r.id))
    }

    private fun cancel(ctx: Context, id: Long) {
        (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(alarmIntent(ctx, null, id))
    }

    fun rescheduleAll(ctx: Context) = all(ctx).forEach { schedule(ctx, it) }

    fun notify(ctx: Context, id: Long, text: String) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Recordatorios", NotificationManager.IMPORTANCE_HIGH))
        val done = PendingIntent.getBroadcast(ctx, code(id) xor 0x5A5A,
            Intent(ctx, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_DONE).putExtra("id", id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("Recordatorio")
            .setContentText(text)
            .setColor(0xFFFF4FD8.toInt())
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(
                Icon.createWithResource(ctx, android.R.drawable.checkbox_on_background), "Hecho", done).build())
            .build()
        try { nm.notify(code(id), n) } catch (_: SecurityException) { }
    }

    /** "hoy 13:30", "mañana 17:00", "lun 10:00", "14 dic 10:00" */
    fun whenText(ctx: Context, due: Long): String {
        if (due == 0L) return "sin fecha"
        val es = Locale("es", "ES")
        val time = SimpleDateFormat(if (DateFormat.is24HourFormat(ctx)) "H:mm" else "h:mm a", es).format(Date(due))
        val now = Calendar.getInstance()
        val d = Calendar.getInstance().apply { timeInMillis = due }
        val days = dayIndex(d) - dayIndex(now)
        val day = when {
            days == 0 -> "hoy"
            days == 1 -> "mañana"
            days == -1 -> "ayer"
            days in 2..6 -> SimpleDateFormat("EEE", es).format(Date(due)).trimEnd('.')
            else -> SimpleDateFormat("d MMM", es).format(Date(due)).replace(".", "")
        }
        return "$day $time"
    }

    private fun dayIndex(c: Calendar) = c.get(Calendar.YEAR) * 400 + c.get(Calendar.DAY_OF_YEAR)
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra("id", -1L)
        when (intent.action) {
            ACTION_FIRE -> {
                val r = ReminderStore.all(ctx).firstOrNull { it.id == id } ?: return
                ReminderStore.notify(ctx, r.id, r.text)
                Prefs.of(ctx).edit().putInt("rem_ver", ReminderStore.version(ctx) + 1).apply()   // repaint (now overdue)
            }
            ACTION_DONE -> if (id >= 0) ReminderStore.complete(ctx, id)
        }
    }

    companion object {
        const val ACTION_FIRE = "com.alex.neonplaneta.REMINDER_FIRE"
        const val ACTION_DONE = "com.alex.neonplaneta.REMINDER_DONE"
    }
}

/** Alarms are lost on reboot: put them back. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) ReminderStore.rescheduleAll(ctx)
    }
}

// ===================================================================== widget

class ReminderPanel(private val ctx: Context) : Panel(Prefs.P_REMIND) {
    override fun stamp() = minuteStamp() * 10_000L + ReminderStore.version(ctx)

    override fun draw(c: Canvas) {
        val list = ReminderStore.all(ctx)
        Neon.drawTop(c, "RECORDATORIOS", 60f, 45f, Neon.text(Neon.mont600, 34f, Neon.CYAN))
        val count = if (list.isEmpty()) "nada pendiente" else "${list.size} pendiente${if (list.size > 1) "s" else ""}"
        Neon.drawTop(c, count, W - 60f, 45f, Neon.text(Neon.medium, 30f, Neon.DIM, Paint.Align.RIGHT))

        if (list.isEmpty()) {
            c.drawText("Todo hecho", W / 2, 310f, Neon.text(Neon.semi, 56f, Neon.WHITE, Paint.Align.CENTER))
            c.drawText("Toca abajo para añadir un recordatorio", W / 2, 375f, Neon.text(Neon.regular, 34f, Neon.DIM, Paint.Align.CENTER))
        }
        val now = System.currentTimeMillis()
        val palette = intArrayOf(Neon.CYAN, Neon.AMBER, Neon.VIOLET, Neon.GREEN)
        val title = Neon.text(Neon.semi, 44f, Neon.WHITE)
        list.take(ROWS).forEachIndexed { i, r ->
            val y = ROW_Y + i * ROW_H
            val late = r.due in 1..now
            val col = if (late) RED else palette[i % palette.size]
            c.drawRoundRect(RectF(60f, y + 8f, 100f, y + 48f), 10f, 10f, Neon.stroke(col, 4f, 10f))
            val label = if (late) "vencido · " + ReminderStore.whenText(ctx, r.due) else ReminderStore.whenText(ctx, r.due)
            val lp = Neon.text(Neon.medium, 30f, col, Paint.Align.RIGHT)
            Neon.drawTop(c, label, W - 60f, y + 12f, lp)
            val maxW = W - 60f - lp.measureText(label) - 40f - 130f
            Neon.drawTop(c, TextUtils.ellipsize(r.text, title, maxW, TextUtils.TruncateAt.END).toString(), 130f, y, title)
        }
        if (list.size > ROWS) {
            Neon.drawTop(c, "+ ${list.size - ROWS} más", 130f, ROW_Y + ROWS * ROW_H - 18f, Neon.text(Neon.medium, 28f, Neon.DIM))
        }

        // "add" button (opens the input window)
        val r = RectF(60f, ADD_TOP, W - 60f, ADD_BOTTOM)
        c.drawRoundRect(r, 40f, 40f, Neon.fill(0xC8140E2E.toInt()))
        c.drawRoundRect(r, 40f, 40f, Neon.stroke(Neon.CYAN, 4f, 14f))
        c.drawText("+  Añadir recordatorio", W / 2, r.centerY() + 14f, Neon.text(Neon.semi, 40f, Neon.WHITE, Paint.Align.CENTER))
    }

    override fun onTap(ctx: Context, x: Float, y: Float): Boolean {
        if (y in ADD_TOP - 10f..ADD_BOTTOM + 10f) {
            Launch.activity(ctx, Intent(ctx, ReminderActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
            return true
        }
        // tick a reminder's box to complete it
        if (x < 170f) {
            val list = ReminderStore.all(ctx)
            for (i in 0 until minOf(ROWS, list.size)) {
                val top = ROW_Y + i * ROW_H
                if (y in top - 10f..top + 70f) {
                    ReminderStore.complete(ctx, list[i].id)
                    return true
                }
            }
        }
        return false
    }

    companion object {
        private const val W = 1140f
        private const val ROWS = 4
        private const val ROW_Y = 115f
        private const val ROW_H = 112f
        private const val ADD_TOP = 585f
        private const val ADD_BOTTOM = 675f
        private const val RED = 0xFFFF5A6E.toInt()
    }
}

// ===================================================================== input window

/** Small floating window: text, a date & time button and Aceptar. */
class ReminderActivity : Activity() {
    private var due = 0L
    private lateinit var input: EditText
    private lateinit var dateText: TextView
    private var waitingPermission = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        due = savedInstanceState?.getLong("due") ?: 0L

        val root = FrameLayout(this).apply {
            setBackgroundColor(0xB3000000.toInt())
            setOnClickListener { finish() }
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(0xF20B0718.toInt())
                setStroke(dp(2), 0xFF7DF9FF.toInt())
            }
            isClickable = true   // taps inside don't close
        }
        card.addView(TextView(this).apply {
            text = "Nuevo recordatorio"
            textSize = 17f
            setTextColor(0xFF7DF9FF.toInt())
            setPadding(dp(2), 0, 0, dp(8))
        })

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        input = EditText(this).apply {
            hint = "¿Qué tienes que recordar?"
            setHintTextColor(0xFF7A7396.toInt())
            setTextColor(Color.WHITE)
            textSize = 17f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_DONE
            backgroundTintList = android.content.res.ColorStateList.valueOf(0xFF966EFF.toInt())
            setOnEditorActionListener { _, _, _ -> accept(); true }
        }
        row.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(pill("📅", 0xFF966EFF.toInt()) { pickDate() }, LinearLayout.LayoutParams(dp(50), dp(46)).apply { marginStart = dp(8) })
        row.addView(pill("Aceptar", 0xFFFF4FD8.toInt()) { accept() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(46)).apply { marginStart = dp(8) })
        card.addView(row)

        dateText = TextView(this).apply {
            textSize = 14f
            setPadding(dp(2), dp(10), 0, 0)
            setOnClickListener { if (due != 0L) { due = 0L; showDate() } else pickDate() }
        }
        card.addView(dateText)
        showDate()

        root.addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            .apply { setMargins(dp(16), 0, dp(16), 0) })
        setContentView(root)
        input.requestFocus()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("due", due)
    }

    private fun showDate() {
        if (due == 0L) {
            dateText.text = "Sin fecha · toca 📅 para elegir día y hora"
            dateText.setTextColor(0xFF9C93B8.toInt())
        } else {
            dateText.text = "⏰ ${ReminderStore.whenText(this, due)}    ✕ quitar"
            dateText.setTextColor(0xFFFFBE5A.toInt())
        }
    }

    private fun pickDate() {
        val c = Calendar.getInstance()
        if (due != 0L) c.timeInMillis = due
        DatePickerDialog(this, android.R.style.Theme_DeviceDefault_Dialog_Alert, { _, y, m, d ->
            val t = Calendar.getInstance()
            val defH = if (due != 0L) c.get(Calendar.HOUR_OF_DAY) else (t.get(Calendar.HOUR_OF_DAY) + 1) % 24
            val defM = if (due != 0L) c.get(Calendar.MINUTE) else 0
            TimePickerDialog(this, android.R.style.Theme_DeviceDefault_Dialog_Alert, { _, h, min ->
                due = Calendar.getInstance().apply {
                    set(y, m, d, h, min, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                showDate()
            }, defH, defM, DateFormat.is24HourFormat(this)).show()
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun accept() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) {
            input.error = "Escribe algo"
            return
        }
        ReminderStore.add(this, text, due)
        if (due > 0L && Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            waitingPermission = true
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 9)
        } else finish()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (waitingPermission) finish()
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun pill(label: String, color: Int, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 16f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setPadding(dp(14), 0, dp(14), 0)
        background = GradientDrawable().apply {
            cornerRadius = dp(23).toFloat()
            setColor(0xFF1A1033.toInt())
            setStroke(dp(2), color)
        }
        setOnClickListener { onClick() }
    }
}
