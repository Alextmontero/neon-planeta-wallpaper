package com.alex.neonplaneta

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as SysSettings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/** Two tabs: "Inicio" (permissions, city, set wallpaper) and "Personalizar" (look, gestures, widgets). */
class SetupActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var placeText: TextView
    private lateinit var cityInput: EditText
    private lateinit var homePage: View
    private lateinit var customPage: View
    private lateinit var tabHome: TextView
    private lateinit var tabCustom: TextView
    private lateinit var preview: PreviewView
    private lateinit var widgetList: LinearLayout
    private val swatches = ArrayList<Pair<String, TextView>>()
    private val styleChips = ArrayList<Pair<String, TextView>>()
    private var customShown = false
    private var resumed = false

    private val prefs by lazy { Prefs.of(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            setPadding(0, dp(28), 0, 0)
        }
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(4), dp(24), dp(10))
        }
        titleRow.addView(TextView(this).apply {
            text = "‹"
            textSize = 34f
            gravity = Gravity.CENTER
            setTextColor(LIGHT)
            setOnClickListener { goBack() }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        titleRow.addView(text("Neon Planeta", 28f, CYAN))
        root.addView(titleRow)

        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(20), 0, dp(20), dp(6)) }
        tabHome = tab("Inicio") { showTab(false) }
        tabCustom = tab("Personalizar") { showTab(true) }
        tabs.addView(tabHome, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(6) })
        tabs.addView(tabCustom, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginStart = dp(6) })
        root.addView(tabs)

        val frame = FrameLayout(this)
        homePage = scroll(buildHome())
        customPage = scroll(buildCustom())
        frame.addView(homePage)
        frame.addView(customPage)
        root.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        showTab(savedInstanceState?.getBoolean("custom") ?: false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("custom", customShown)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        updateStatus()
        if (customShown) preview.onResume()
    }

    override fun onPause() {
        super.onPause()
        resumed = false
        if (customShown) preview.onPause()
    }

    private fun showTab(custom: Boolean) {
        val wasShown = customShown
        customShown = custom
        homePage.visibility = if (custom) View.GONE else View.VISIBLE
        customPage.visibility = if (custom) View.VISIBLE else View.GONE
        styleTab(tabHome, !custom)
        styleTab(tabCustom, custom)
        if (resumed) {
            if (custom && !wasShown) preview.onResume()
            if (!custom && wasShown) preview.onPause()
        }
    }

    // ================================================================= tab 1: Inicio

    private fun buildHome(): View {
        val col = column()
        col.addView(text("Fondo animado con monitor de widgets. Toca el planeta para cambiar de widget.", 15f, LILAC))
        status = text("", 15f, Color.WHITE).apply { setPadding(0, dp(16), 0, dp(4)) }
        col.addView(status)

        col.addView(header("Música"))
        col.addView(button("Dar acceso a la música") {
            startActivity(Intent(SysSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        col.addView(note("Activa \"Neon Planeta (música)\". Si Android dice que es un ajuste restringido: " +
            "abre la info de la app > menú ⋮ > \"Permitir ajustes restringidos\" y vuelve a intentarlo."))
        col.addView(button("Info de la app (ajustes restringidos)") {
            startActivity(Intent(SysSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })
        col.addView(button("Permitir el visualizador") { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1) })
        col.addView(note("Android lo llama permiso de micrófono: solo analiza la música que suena, no graba nada."))

        col.addView(header("Ciudad (tiempo y cielo)"))
        placeText = text("", 15f, Color.WHITE)
        col.addView(placeText)
        col.addView(button("Usar mi ubicación") { useMyLocation() })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        cityInput = EditText(this).apply {
            hint = "O escribe una ciudad…"
            setHintTextColor(0xFF7A7396.toInt())
            setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            backgroundTintList = ColorStateList.valueOf(VIOLET_UI)
            setOnEditorActionListener { _, _, _ -> searchCity(); true }
        }
        row.addView(cityInput, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(button("Buscar", wide = false) { searchCity() })
        col.addView(row)

        col.addView(header("Agenda"))
        col.addView(button("Permitir el calendario") { requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), 2) })
        col.addView(note("Lee los eventos de los calendarios del móvil (Samsung, Google…). Tocar la agenda abre tu calendario."))

        col.addView(header("Tiempo de pantalla"))
        col.addView(button("Permitir acceso al uso") {
            try {
                startActivity(Intent(SysSettings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                startActivity(Intent(SysSettings.ACTION_USAGE_ACCESS_SETTINGS))
            }
        })
        col.addView(note("Activa Mis Fondos en la lista. Solo se usa para mostrar cuánto usas cada app; no sale del móvil."))

        col.addView(header("Fondo de pantalla"))
        col.addView(button("Poner como fondo de pantalla") { setWallpaper() })
        col.addView(note("El aspecto, los gestos y los widgets se cambian en la pestaña Personalizar."))
        return col
    }

    // ================================================================= tab 2: Personalizar

    private fun buildCustom(): View {
        val col = column()
        val s = Settings.load(this)

        // --- colour theme
        col.addView(header("Tema de color"))
        val themeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (t in Theme.ALL) {
            val item = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            val sw = TextView(this).apply {
                gravity = Gravity.CENTER
                text = if (t.fromCover) "♪" else ""
                textSize = 20f
                setTextColor(Color.WHITE)
                setOnClickListener {
                    prefs.edit().putString("theme", t.key).apply()
                    refreshSwatches(); refreshPreview()
                }
            }
            swatches.add(t.key to sw)
            item.addView(sw, LinearLayout.LayoutParams(dp(46), dp(46)))
            item.addView(text(t.name, 11f, DIM).apply { gravity = Gravity.CENTER })
            themeRow.addView(item, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        col.addView(themeRow)
        col.addView(note("\"Portada\" toma los colores de la canción que está sonando."))
        refreshSwatches()

        // --- transition: style chips beside the live preview, then the duration
        col.addView(header("Transición"))
        val trRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val chips = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (key in Styles.KEYS) {
            val chip = TextView(this).apply {
                text = Styles.NAMES[key]
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(dp(8), dp(7), dp(8), dp(7))
                setOnClickListener {
                    prefs.edit().putString("trans_style", key).apply()
                    refreshChips(); refreshPreview()
                }
            }
            styleChips.add(key to chip)
            chips.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(5) })
        }
        trRow.addView(chips, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f))
        val previewFrame = object : FrameLayout(this) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val w = MeasureSpec.getSize(widthMeasureSpec)
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec((w / 1.5f).toInt(), MeasureSpec.EXACTLY))
            }
        }.apply {
            background = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(Color.BLACK); setStroke(dp(2), VIOLET_UI) }
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        preview = PreviewView(this)
        previewFrame.addView(preview)
        trRow.addView(previewFrame, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.5f).apply { marginStart = dp(12) })
        col.addView(trRow)
        refreshChips()

        col.addView(slider("Duración", 12, (s.transMs - 300) / 100, { "%.1f s".format(Locale("es", "ES"), (300 + it * 100) / 1000f) }) {
            prefs.edit().putInt("trans_ms", 300 + it * 100).apply(); refreshPreview()
        })

        // --- planet
        col.addView(header("Planeta"))
        col.addView(slider("Velocidad de giro", 15, ((s.speed - 0.5f) * 10).toInt(), { "%.1f×".format(Locale("es", "ES"), 0.5f + it / 10f) }) {
            prefs.edit().putFloat("speed", 0.5f + it / 10f).apply()
        })
        col.addView(slider("Brillo del fondo", 14, ((s.bright * 100 - 30) / 5).toInt(), { "${30 + it * 5} %" }) {
            prefs.edit().putFloat("bright", (30 + it * 5) / 100f).apply(); refreshPreview()
        })
        val fpsIdx = Settings.FPS_STEPS.indexOf(s.fps).let { if (it < 0) 1 else it }
        col.addView(slider("Fotogramas", Settings.FPS_STEPS.size - 1, fpsIdx, { "${Settings.FPS_STEPS[it]} fps" }) {
            prefs.edit().putInt("fps", Settings.FPS_STEPS[it]).apply()
        })
        col.addView(note("Menos fotogramas = menos batería. 60 fps solo hace más suaves las barras y las transiciones."))

        // --- gestures
        col.addView(header("Gestos"))
        col.addView(choiceRow("Toque en el planeta", "g_tap", "next", Gestures.TAP))
        col.addView(choiceRow("Doble toque en el planeta", "g_double", "menu", Gestures.DOUBLE))
        col.addView(note("Para el doble toque, desactiva en Samsung: Ajustes > Funciones avanzadas > Movimientos y gestos > " +
            "\"Doble toque para apagar la pantalla\". Con el menú abierto, toca un widget para ir a él."))

        // --- automatic
        col.addView(header("Automático"))
        col.addView(autoRotateRow(s))
        col.addView(switchRow("Música al darle al play", "Salta al widget de música", "music_on_play", true))
        col.addView(switchRow("Ahorro de batería", "Pausa la animación por debajo del 20 %", "saver", true))

        // --- widgets: on/off + order
        col.addView(header("Widgets del monitor"))
        col.addView(note("Marca los que quieres ver y ordénalos con las flechas."))
        widgetList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(widgetList)
        rebuildWidgetList()
        return col
    }

    private fun refreshPreview() {
        if (::preview.isInitialized) preview.renderer.settings = Settings.load(this)
    }

    private fun refreshSwatches() {
        val cur = prefs.getString("theme", "neon")
        for ((key, v) in swatches) {
            val t = Theme.of(key)
            v.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(t.colA, t.colB)).apply {
                cornerRadius = dp(12).toFloat()
                if (key == cur) setStroke(dp(3), Color.WHITE)
            }
            v.alpha = if (key == cur) 1f else 0.75f
        }
    }

    private fun refreshChips() {
        val cur = prefs.getString("trans_style", "crt")
        for ((key, v) in styleChips) {
            val on = key == cur
            v.background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(if (on) 0xFF281650.toInt() else Color.TRANSPARENT)
                setStroke(dp(if (on) 2 else 1), if (on) CYAN else 0xFF6E5AAA.toInt())
            }
            v.setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    private fun rebuildWidgetList() {
        widgetList.removeAllViews()
        val order = Prefs.order(this).toMutableList()
        order.forEachIndexed { i, key ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(CheckBox(this).apply {
                text = "${i + 1}.  ${Prefs.NAMES[key]}"
                textSize = 16f
                setTextColor(Color.WHITE)
                buttonTintList = ColorStateList.valueOf(CYAN)
                isChecked = Prefs.isOn(this@SetupActivity, key)
                setOnCheckedChangeListener { _, on ->
                    prefs.edit().putBoolean("on_$key", on).apply()
                    preview.renderer.pagesDirty = true
                }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            fun arrow(label: String, enabled: Boolean, move: Int) = TextView(this).apply {
                text = label
                textSize = 18f
                gravity = Gravity.CENTER
                setTextColor(if (enabled) CYAN else 0xFF3A3556.toInt())
                isEnabled = enabled
                background = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setStroke(dp(1), if (enabled) 0xFF6E5AAA.toInt() else 0xFF2A2540.toInt()) }
                setOnClickListener {
                    val j = i + move
                    val tmp = order[i]; order[i] = order[j]; order[j] = tmp
                    Prefs.setOrder(this@SetupActivity, order)
                    preview.renderer.pagesDirty = true
                    rebuildWidgetList()
                }
            }
            row.addView(arrow("▲", i > 0, -1), LinearLayout.LayoutParams(dp(44), dp(40)).apply { marginEnd = dp(8) })
            row.addView(arrow("▼", i < order.size - 1, 1), LinearLayout.LayoutParams(dp(44), dp(40)))
            widgetList.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(6) })
        }
    }

    private fun slider(label: String, max: Int, value: Int, fmt: (Int) -> String, onChange: (Int) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(10), 0, 0) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val valueText = text(fmt(value.coerceIn(0, max)), 15f, DIM)
        top.addView(text(label, 15f, LIGHT), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(valueText)
        box.addView(top)
        box.addView(SeekBar(this).apply {
            this.max = max
            progress = value.coerceIn(0, max)
            progressTintList = ColorStateList.valueOf(PINK)
            progressBackgroundTintList = ColorStateList.valueOf(0xFF2D3255.toInt())
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    valueText.text = fmt(p)
                    if (fromUser) onChange(p)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })
        return box
    }

    private fun choiceRow(label: String, key: String, def: String, options: List<Pair<String, String>>): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, dp(12))
        }
        val value = text("", 15f, CYAN)
        fun show() {
            val cur = prefs.getString(key, def)
            value.text = (options.firstOrNull { it.first == cur }?.second ?: options[0].second) + "  ›"
        }
        row.addView(text(label, 15f, LIGHT), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(value)
        row.setOnClickListener {
            val cur = prefs.getString(key, def)
            val i = options.indexOfFirst { it.first == cur }
            prefs.edit().putString(key, options[(i + 1) % options.size].first).apply()
            show()
        }
        show()
        return row
    }

    private fun switchRow(label: String, sub: String, key: String, def: Boolean, subView: TextView? = null): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(10), 0, dp(10)) }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(label, 15f, LIGHT))
        texts.addView(subView ?: text(sub, 13f, DIM))
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Switch(this).apply {
            isChecked = prefs.getBoolean(key, def)
            thumbTintList = ColorStateList.valueOf(CYAN)
            trackTintList = ColorStateList.valueOf(0xFF3A2A70.toInt())
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(key, on).apply() }
        })
        return row
    }

    private fun autoRotateRow(s: Settings): View {
        val sub = text("", 13f, CYAN)
        fun show() { sub.text = "Cada ${prefs.getInt("auto_min", s.autoMin)} min  ›  (toca para cambiar)" }
        sub.setOnClickListener {
            val cur = prefs.getInt("auto_min", 5)
            val i = Gestures.AUTO_MIN.indexOf(cur)
            prefs.edit().putInt("auto_min", Gestures.AUTO_MIN[(i + 1) % Gestures.AUTO_MIN.size]).apply()
            show()
        }
        show()
        return switchRow("Rotar widgets solos", "", "auto_rotate", false, sub)
    }

    // ================================================================= status / permissions

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 3 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) useMyLocation()
        updateStatus()
    }

    private fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun usageGranted(): Boolean = try {
        val ops = getSystemService(APP_OPS_SERVICE) as android.app.AppOpsManager
        ops.unsafeCheckOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName) ==
            android.app.AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) { false }

    private fun updateStatus() {
        val listeners = SysSettings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: ""
        fun line(ok: Boolean, s: String) = (if (ok) "✅ " else "⬜ ") + s
        status.text = listOf(
            line(listeners.contains(packageName), "Acceso a la música"),
            line(granted(Manifest.permission.RECORD_AUDIO), "Visualizador real"),
            line(Prefs.place(this) != null, "Ciudad"),
            line(granted(Manifest.permission.READ_CALENDAR), "Calendario"),
            line(usageGranted(), "Tiempo de pantalla"),
        ).joinToString("\n")
        val place = Prefs.place(this)
        placeText.text = if (place != null) "📍 ${place.name}" else "Sin ciudad todavía"
    }

    // ================================================================= location

    private fun useMyLocation() {
        if (!granted(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 3)
            return
        }
        placeText.text = "Buscando tu ubicación…"
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        try {
            val last = providers.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
                .maxByOrNull { it.time }
            if (last != null && System.currentTimeMillis() - last.time < 6 * 3_600_000L) {
                gotLocation(last); return
            }
            if (Build.VERSION.SDK_INT >= 30) {
                val provider = providers.firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
                    ?: LocationManager.NETWORK_PROVIDER
                lm.getCurrentLocation(provider, null, mainExecutor) { loc ->
                    when {
                        loc != null -> gotLocation(loc)
                        last != null -> gotLocation(last)
                        else -> placeText.text = "No pude obtener la ubicación. Escribe tu ciudad."
                    }
                }
            } else if (last != null) {
                gotLocation(last)
            } else {
                placeText.text = "No pude obtener la ubicación. Escribe tu ciudad."
            }
        } catch (_: SecurityException) {
            placeText.text = "Sin permiso de ubicación"
        }
    }

    private fun gotLocation(loc: Location) {
        Thread {
            var name = "Mi ubicación"
            try {
                if (Geocoder.isPresent()) {
                    @Suppress("DEPRECATION")
                    val a = Geocoder(this, Locale("es", "ES")).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()
                    name = a?.locality ?: a?.subAdminArea ?: a?.adminArea ?: name
                }
            } catch (_: Exception) { }
            Prefs.setPlace(this, name, loc.latitude, loc.longitude)
            runOnUiThread { updateStatus() }
        }.start()
    }

    private fun searchCity() {
        val q = cityInput.text.toString().trim()
        if (q.isEmpty()) return
        placeText.text = "Buscando \"$q\"…"
        Thread {
            val msg = try {
                val url = "https://geocoding-api.open-meteo.com/v1/search?count=1&language=es&format=json&name=" +
                    URLEncoder.encode(q, "UTF-8")
                val res = JSONObject(Http.get(url)).optJSONArray("results")
                if (res == null || res.length() == 0) "No encontré \"$q\""
                else {
                    val r = res.getJSONObject(0)
                    Prefs.setPlace(this, r.getString("name"), r.getDouble("latitude"), r.getDouble("longitude"))
                    null
                }
            } catch (_: Exception) {
                "Sin conexión, prueba otra vez"
            }
            runOnUiThread {
                updateStatus()
                if (msg != null) placeText.text = msg
            }
        }.start()
    }

    private fun setWallpaper() {
        Catalog.ALL.firstOrNull { it.service == NeonWallpaperService::class.java }?.let { Catalog.apply(this, it) }
    }

    /** Opened from the gallery: just close. Opened from the system wallpaper picker: show the collection. */
    private fun goBack() {
        if (!intent.getBooleanExtra(EXTRA_FROM_GALLERY, false) && isTaskRoot) {
            startActivity(Intent(this, GalleryActivity::class.java))
        }
        finish()
    }

    // ================================================================= ui helpers

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun column() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(24), dp(8), dp(24), dp(48))
    }

    private fun scroll(v: View) = ScrollView(this).apply { setBackgroundColor(BG); addView(v) }

    private fun text(s: String, sp: Float, color: Int) = TextView(this).apply {
        text = s
        textSize = sp
        setTextColor(color)
        setPadding(0, dp(3), 0, dp(3))
    }

    private fun note(s: String) = text(s, 13f, 0xFF9C93B8.toInt())

    private fun header(s: String) = text(s, 19f, PINK).apply { setPadding(0, dp(24), 0, dp(4)) }

    private fun tab(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 16f
        gravity = Gravity.CENTER
        setOnClickListener { onClick() }
    }

    private fun styleTab(v: TextView, on: Boolean) {
        v.setTextColor(if (on) Color.WHITE else DIM)
        v.setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
        v.background = GradientDrawable().apply {
            cornerRadius = dp(23).toFloat()
            setColor(if (on) 0xFF281650.toInt() else 0xFF0E0A1E.toInt())
            setStroke(dp(if (on) 2 else 1), if (on) CYAN else 0xFF3A3060.toInt())
        }
    }

    private fun button(label: String, wide: Boolean = true, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 16f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(0xFF1A1033.toInt())
            setStroke(dp(2), VIOLET_UI)
        }
        layoutParams = LinearLayout.LayoutParams(
            if (wide) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12); if (!wide) marginStart = dp(10) }
        setPadding(dp(16), dp(14), dp(16), dp(14))
        setOnClickListener { onClick() }
    }

    companion object {
        const val EXTRA_FROM_GALLERY = "from_gallery"
        private const val BG = 0xFF05030C.toInt()
        private const val CYAN = 0xFF7DF9FF.toInt()
        private const val PINK = 0xFFFF4FD8.toInt()
        private const val LILAC = 0xFFB9A6E8.toInt()
        private const val DIM = 0xFF96A0C8.toInt()
        private const val LIGHT = 0xFFD2D2EB.toInt()
        private const val VIOLET_UI = 0xFF966EFF.toInt()
    }
}
