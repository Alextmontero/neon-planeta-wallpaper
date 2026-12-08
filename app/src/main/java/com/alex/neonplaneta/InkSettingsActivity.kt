package com.alex.neonplaneta

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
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

/** Settings of "Tinta y bambú": which widgets float in the pond, their order and the animation. */
class InkSettingsActivity : Activity() {

    private val prefs by lazy { Prefs.of(this) }
    private lateinit var widgetList: LinearLayout
    private val serif by lazy { Typeface.createFromAsset(assets, "fonts/CrimsonText-Bold.ttf") }
    private val serifIt by lazy { Typeface.createFromAsset(assets, "fonts/CrimsonText-Italic.ttf") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = PAPER
        window.navigationBarColor = PAPER
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(30), dp(22), dp(48))
        }
        val titleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        titleRow.addView(TextView(this).apply {
            text = "‹"; textSize = 34f; gravity = Gravity.CENTER; setTextColor(INK)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(44), dp(48)))
        titleRow.addView(TextView(this).apply { text = "Tinta y bambú"; textSize = 30f; typeface = serif; setTextColor(INK) })
        col.addView(titleRow)

        // preview + apply
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(12), 0, 0) }
        top.addView(ImageView(this).apply {
            setImageResource(R.drawable.jp_thumb)
            scaleType = ImageView.ScaleType.CENTER_CROP
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, dp(14).toFloat())
            }
            clipToOutline = true
        }, LinearLayout.LayoutParams(dp(110), dp(236)))
        val side = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), 0, 0, 0) }
        side.addView(text("Toca la caña de bambú: baja, suelta el agua y el charco cambia de widget.", 15f, SOFT))
        side.addView(text("Los iconos son los de tu móvil: colócalos en la esquina de abajo a la derecha.", 13f, GREY).apply { setPadding(0, dp(10), 0, 0) })
        side.addView(button("Aplicar fondo") {
            Catalog.ALL.firstOrNull { it.service == InkWallpaperService::class.java }?.let { Catalog.apply(this, it) }
        })
        top.addView(side, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(top)

        col.addView(header("Widgets del charco"))
        col.addView(note("Marca los que quieres ver y ordénalos con las flechas. Cada toque en la caña pasa al siguiente."))
        widgetList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(widgetList)
        rebuildWidgets()

        col.addView(header("Animación"))
        col.addView(slider("Velocidad", 15, ((prefs.getFloat("jp_speed", 1f) - 0.5f) * 10).toInt(),
            { "%.1f×".format(Locale("es", "ES"), 0.5f + it / 10f) }) { prefs.edit().putFloat("jp_speed", 0.5f + it / 10f).apply() })
        col.addView(switchRow("Paisaje vivo", "El agua se mece, el pino se mueve con el viento y pasan pájaros (gasta algo más de batería)", "jp_ambient", true))
        col.addView(switchRow("Música al darle al play", "Pasa al widget de música", "jp_music_on_play", true))
        col.addView(autoRow())

        col.addView(header("Permisos y ciudad"))
        col.addView(note("La música, el calendario, la ciudad y el tiempo de pantalla se comparten con Neon Planeta."))
        col.addView(button("Abrir permisos y ciudad") {
            startActivity(Intent(this, SetupActivity::class.java).putExtra(SetupActivity.EXTRA_FROM_GALLERY, true))
        })

        setContentView(ScrollView(this).apply { setBackgroundColor(PAPER); addView(col) })
    }

    private fun rebuildWidgets() {
        widgetList.removeAllViews()
        val order = Prefs.order(this, PREFIX).toMutableList()
        order.forEachIndexed { i, key ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(CheckBox(this).apply {
                text = "${i + 1}.  ${Prefs.NAMES[key]}"
                textSize = 17f
                setTextColor(INK)
                buttonTintList = ColorStateList.valueOf(RED)
                isChecked = Prefs.isOn(this@InkSettingsActivity, key, PREFIX)
                setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("${PREFIX}on_$key", on).apply() }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            fun arrow(label: String, enabled: Boolean, move: Int) = TextView(this).apply {
                text = label; textSize = 18f; gravity = Gravity.CENTER
                setTextColor(if (enabled) INK else 0x40000000)
                isEnabled = enabled
                background = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setStroke(dp(1), if (enabled) GREY else 0x30000000) }
                setOnClickListener {
                    val j = i + move
                    val t = order[i]; order[i] = order[j]; order[j] = t
                    Prefs.setOrder(this@InkSettingsActivity, order, PREFIX)
                    rebuildWidgets()
                }
            }
            row.addView(arrow("▲", i > 0, -1), LinearLayout.LayoutParams(dp(44), dp(40)).apply { marginEnd = dp(8) })
            row.addView(arrow("▼", i < order.size - 1, 1), LinearLayout.LayoutParams(dp(44), dp(40)))
            widgetList.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(6) })
        }
    }

    private fun autoRow(): View {
        val sub = text("", 13f, RED)
        fun show() { sub.text = "Cada ${prefs.getInt("jp_auto_min", 5)} min  ›  (toca para cambiar)" }
        sub.setOnClickListener {
            val steps = Gestures.AUTO_MIN
            val i = steps.indexOf(prefs.getInt("jp_auto_min", 5))
            prefs.edit().putInt("jp_auto_min", steps[(i + 1) % steps.size]).apply()
            show()
        }
        show()
        return switchRow("Cambiar de widget solo", "", "jp_auto", false, sub)
    }

    private fun slider(label: String, max: Int, value: Int, fmt: (Int) -> String, onChange: (Int) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(10), 0, 0) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val v = text(fmt(value.coerceIn(0, max)), 15f, GREY)
        top.addView(text(label, 16f, INK), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(v)
        box.addView(top)
        box.addView(SeekBar(this).apply {
            this.max = max
            progress = value.coerceIn(0, max)
            progressTintList = ColorStateList.valueOf(RED)
            progressBackgroundTintList = ColorStateList.valueOf(0xFFCFC4B2.toInt())
            thumbTintList = ColorStateList.valueOf(INK)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    v.text = fmt(p)
                    if (fromUser) onChange(p)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })
        return box
    }

    private fun switchRow(label: String, sub: String, key: String, def: Boolean, subView: TextView? = null): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(10), 0, dp(10)) }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(label, 16f, INK))
        texts.addView(subView ?: text(sub, 13f, GREY))
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Switch(this).apply {
            isChecked = prefs.getBoolean(key, def)
            thumbTintList = ColorStateList.valueOf(RED)
            trackTintList = ColorStateList.valueOf(0xFFCFC4B2.toInt())
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(key, on).apply() }
        })
        return row
    }

    private fun text(s: String, sp: Float, color: Int) = TextView(this).apply {
        text = s; textSize = sp; setTextColor(color); setPadding(0, dp(2), 0, dp(2))
    }

    private fun note(s: String) = text(s, 13f, GREY)

    private fun header(s: String) = TextView(this).apply {
        text = s; textSize = 22f; typeface = serifIt; setTextColor(RED); setPadding(0, dp(26), 0, dp(4))
    }

    private fun button(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 16f
        gravity = Gravity.CENTER
        setTextColor(PAPER)
        setTypeface(typeface, Typeface.BOLD)
        background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(INK) }
        setPadding(dp(16), dp(13), dp(16), dp(13))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) }
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    companion object {
        const val PREFIX = "jp_"
        private const val PAPER = 0xFFF1EADC.toInt()
        private const val INK = 0xFF1E1713.toInt()
        private const val SOFT = 0xFF4A3F36.toInt()
        private const val GREY = 0xFF7D7164.toInt()
        private const val RED = 0xFFA8281E.toInt()
    }
}
