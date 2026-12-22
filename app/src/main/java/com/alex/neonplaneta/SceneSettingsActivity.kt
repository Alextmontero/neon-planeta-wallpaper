package com.alex.neonplaneta

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import java.util.Locale

/** Settings of the scene wallpapers: which widgets take turns, in what order, and how lively it is. */
abstract class SceneSettingsActivity : Activity() {

    class Theme(val paper: Int, val ink: Int, val soft: Int, val grey: Int, val accent: Int, val track: Int, val font: String)

    protected abstract val prefix: String
    protected abstract val theme: Theme
    protected abstract val title: String
    protected abstract val thumb: Int
    protected abstract val service: Class<*>
    protected abstract val how: String
    protected abstract val icons: String
    protected abstract val listTitle: String
    protected abstract val listNote: String
    protected open val lights = true
    /** Rows of the scene's own, under "Animación". */
    protected open fun extras(col: LinearLayout) {}

    protected val prefs by lazy { Prefs.of(this) }
    private lateinit var widgetList: LinearLayout
    private val face by lazy { Typeface.createFromAsset(assets, theme.font) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = theme.paper
        // dark clock and icons over a pale page
        if (android.graphics.Color.luminance(theme.paper) > 0.5f) { window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR }
        window.navigationBarColor = theme.paper
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(30), dp(22), dp(48)) }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(this).apply {
            text = "‹"; textSize = 34f; gravity = Gravity.CENTER; setTextColor(theme.ink); contentDescription = "Volver"
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(44), dp(48)))
        head.addView(TextView(this).apply { text = title; textSize = 32f; typeface = face; setTextColor(theme.ink) })
        col.addView(head)

        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(12), 0, 0) }
        top.addView(ImageView(this).apply {
            setImageResource(thumb)
            scaleType = ImageView.ScaleType.CENTER_CROP
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, dp(14).toFloat())
            }
            clipToOutline = true
        }, LinearLayout.LayoutParams(dp(110), dp(236)))
        val side = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), 0, 0, 0) }
        side.addView(text(how, 15f, theme.soft))
        side.addView(text(icons, 13f, theme.grey).apply { setPadding(0, dp(10), 0, 0) })
        side.addView(button("Aplicar fondo") { Catalog.ALL.firstOrNull { it.service == service }?.let { Catalog.apply(this, it) } })
        top.addView(side, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(top)

        col.addView(header(listTitle))
        col.addView(note(listNote))
        widgetList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(widgetList)
        rebuild()

        col.addView(header("Animación"))
        extras(col)
        if (lights) col.addView(choice("Luz", "light", listOf("Según la hora", "Siempre de noche", "Siempre de día")))
        col.addView(slider("Velocidad", 15, ((prefs.getFloat(prefix + "speed", 1f) - 0.5f) * 10).toInt(),
            { "%.1f×".format(Locale("es", "ES"), 0.5f + it / 10f) }) { prefs.edit().putFloat(prefix + "speed", 0.5f + it / 10f).apply() })
        col.addView(switchRow("Música al darle al play", "Pasa al widget de música", "music_on_play", true))
        col.addView(autoRow())

        col.addView(header("Permisos y ciudad"))
        col.addView(note("La música, el calendario, la ciudad y el tiempo de pantalla se comparten entre todos los fondos."))
        col.addView(button("Abrir permisos y ciudad") {
            startActivity(Intent(this, SetupActivity::class.java).putExtra(SetupActivity.EXTRA_FROM_GALLERY, true))
        })
        col.addView(header("Informe técnico"))
        val rep = listOf(prefs.getString("report_" + prefix.trimEnd('_'), null), prefs.getString("report_crash", null)).filterNotNull().joinToString("\n\n").ifEmpty { "Todavía no hay datos: abre antes la vista previa del fondo." }
        col.addView(note("Si el fondo se ve mal, copia esto y pásaselo a Claude."))
        col.addView(text(rep, 12f, theme.soft).apply { setTextIsSelectable(true) })
        col.addView(button("Copiar informe") {
            (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("informe", rep))
        })
        setContentView(ScrollView(this).apply { setBackgroundColor(theme.paper); addView(col) })
    }

    private fun rebuild() {
        widgetList.removeAllViews()
        val order = Prefs.order(this, prefix).toMutableList()
        order.forEachIndexed { i, key ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(CheckBox(this).apply {
                text = "${i + 1}.  ${Prefs.NAMES[key]}"
                textSize = 17f
                setTextColor(theme.ink)
                buttonTintList = ColorStateList.valueOf(theme.accent)
                isChecked = Prefs.isOn(this@SceneSettingsActivity, key, prefix)
                setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("${prefix}on_$key", on).apply() }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            fun arrow(label: String, enabled: Boolean, move: Int) = TextView(this).apply {
                text = label; textSize = 18f; gravity = Gravity.CENTER
                contentDescription = if (move < 0) "Subir ${Prefs.NAMES[key]}" else "Bajar ${Prefs.NAMES[key]}"
                setTextColor(if (enabled) theme.ink else (theme.ink and 0xFFFFFF) or 0x40000000)
                isEnabled = enabled
                background = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setStroke(dp(1), if (enabled) theme.grey else (theme.grey and 0xFFFFFF) or 0x40000000) }
                setOnClickListener {
                    val j = i + move
                    val t = order[i]; order[i] = order[j]; order[j] = t
                    Prefs.setOrder(this@SceneSettingsActivity, order, prefix)
                    rebuild()
                }
            }
            row.addView(arrow("▲", i > 0, -1), LinearLayout.LayoutParams(dp(44), dp(40)).apply { marginEnd = dp(8) })
            row.addView(arrow("▼", i < order.size - 1, 1), LinearLayout.LayoutParams(dp(44), dp(40)))
            widgetList.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        }
    }

    private fun autoRow(): View {
        val sub = text("", 13f, theme.accent)
        fun show() { sub.text = "Cada ${prefs.getInt(prefix + "auto_min", 5)} min  ›  (toca para cambiar)" }
        sub.setOnClickListener {
            val steps = Gestures.AUTO_MIN
            val i = steps.indexOf(prefs.getInt(prefix + "auto_min", 5))
            prefs.edit().putInt(prefix + "auto_min", steps[(i + 1) % steps.size]).apply()
            show()
        }
        show()
        return switchRow("Cambiar de widget solo", "", "auto", false, sub)
    }

    /** A row that goes round its options with each tap. */
    protected fun choice(label: String, key: String, names: List<String>): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(12), 0, dp(12)) }
        val v = text("", 15f, theme.accent)
        fun show() { v.text = names[prefs.getInt(prefix + key, 0).coerceIn(0, names.size - 1)] + "  ›" }
        show()
        row.addView(text(label, 16f, theme.ink), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(v)
        row.setOnClickListener { prefs.edit().putInt(prefix + key, (prefs.getInt(prefix + key, 0) + 1) % names.size).apply(); show() }
        return row
    }

    private fun slider(label: String, max: Int, value: Int, fmt: (Int) -> String, onChange: (Int) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(10), 0, 0) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val v = text(fmt(value.coerceIn(0, max)), 15f, theme.grey)
        top.addView(text(label, 16f, theme.ink), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(v)
        box.addView(top)
        box.addView(SeekBar(this).apply {
            this.max = max
            progress = value.coerceIn(0, max)
            progressTintList = ColorStateList.valueOf(theme.accent)
            progressBackgroundTintList = ColorStateList.valueOf(theme.track)
            thumbTintList = ColorStateList.valueOf(theme.ink)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) { v.text = fmt(p); if (fromUser) onChange(p) }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })
        return box
    }

    protected fun switchRow(label: String, sub: String, key: String, def: Boolean, subView: TextView? = null): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(10), 0, dp(10)) }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(label, 16f, theme.ink))
        texts.addView(subView ?: text(sub, 13f, theme.grey))
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Switch(this).apply {
            isChecked = prefs.getBoolean(prefix + key, def)
            contentDescription = label
            thumbTintList = ColorStateList.valueOf(theme.accent)
            trackTintList = ColorStateList.valueOf(theme.track)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(prefix + key, on).apply() }
        })
        return row
    }

    private fun text(s: String, sp: Float, color: Int) = TextView(this).apply { text = s; textSize = sp; setTextColor(color); setPadding(0, dp(2), 0, dp(2)) }
    private fun note(s: String) = text(s, 13f, theme.grey)
    private fun header(s: String) = TextView(this).apply { text = s; textSize = 24f; typeface = face; setTextColor(theme.accent); setPadding(0, dp(26), 0, dp(4)) }

    private fun button(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 16f
        gravity = Gravity.CENTER
        setTextColor(theme.paper)
        setTypeface(typeface, Typeface.BOLD)
        background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(theme.accent) }
        setPadding(dp(16), dp(13), dp(16), dp(13))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) }
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
}

class TvSettingsActivity : SceneSettingsActivity() {
    override val prefix = "tv_"
    override val theme = Theme(0xFF1C120B.toInt(), 0xFFF6E6C8.toInt(), 0xFFDCC59E.toInt(), 0xFFA98E6B.toInt(), 0xFFFFB14A.toInt(), 0xFF4A3524.toInt(), "fonts/VT323.ttf")
    override val title = "Tele de los 80"
    override val thumb get() = R.drawable.tv_thumb
    override val service = TvWallpaperService::class.java
    override val how = "Toca la rueda de la derecha para cambiar de canal. La de la izquierda apaga y enciende la tele."
    override val icons = "Los iconos son los de tu móvil: colócalos abajo, sobre el mueble."
    override val listTitle = "Canales"
    override val listNote = "Marca los que quieres ver y ordénalos con las flechas."
    override fun extras(col: LinearLayout) {
        col.addView(switchRow("Imagen viva", "Parpadeo del tubo, polvo en la luz y alguna interferencia (gasta algo más de batería)", "ambient", true))
    }
}
