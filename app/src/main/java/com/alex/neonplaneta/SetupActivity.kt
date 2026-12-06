package com.alex.neonplaneta

import android.Manifest
import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/** Setup: music access, visualizer, city (weather + sky), calendar, which widgets, set as wallpaper. */
class SetupActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var placeText: TextView
    private lateinit var cityInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(40), dp(24), dp(40))
            setBackgroundColor(BG)
        }
        col.addView(text("Neon Planeta", 30f, 0xFF7DF9FF.toInt()))
        col.addView(text("Fondo animado con monitor de widgets. Toca el planeta para cambiar de widget.", 15f, 0xFFB9A6E8.toInt()))
        status = text("", 15f, Color.WHITE).apply { setPadding(0, dp(20), 0, dp(8)) }
        col.addView(status)

        // --- music
        col.addView(header("Música"))
        col.addView(button("Dar acceso a la música") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        col.addView(note("Activa \"Neon Planeta (música)\". Si Android dice que es un ajuste restringido: " +
            "abre la info de la app > menú ⋮ > \"Permitir ajustes restringidos\" y vuelve a intentarlo."))
        col.addView(button("Info de la app (ajustes restringidos)") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })
        col.addView(button("Permitir el visualizador") { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1) })
        col.addView(note("Android lo llama permiso de micrófono: solo analiza la música que suena, no graba nada."))

        // --- city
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
            backgroundTintList = ColorStateList.valueOf(0xFF966EFF.toInt())
            setOnEditorActionListener { _, _, _ -> searchCity(); true }
        }
        row.addView(cityInput, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(button("Buscar", wide = false) { searchCity() })
        col.addView(row)

        // --- calendar
        col.addView(header("Agenda"))
        col.addView(button("Permitir el calendario") { requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), 2) })
        col.addView(note("Lee los eventos de los calendarios del móvil (Samsung, Google…). Tocar la agenda abre tu calendario."))

        // --- widgets
        col.addView(header("Widgets del monitor"))
        val prefs = Prefs.of(this)
        for (key in Prefs.ALL) {
            col.addView(CheckBox(this).apply {
                text = Prefs.NAMES[key]
                textSize = 16f
                setTextColor(Color.WHITE)
                buttonTintList = ColorStateList.valueOf(0xFF7DF9FF.toInt())
                isChecked = prefs.getBoolean("on_$key", true)
                setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("on_$key", on).apply() }
            })
        }
        col.addView(note("Se aplica al volver a la pantalla de inicio."))

        col.addView(header("Fondo de pantalla"))
        col.addView(button("Poner como fondo de pantalla") { setWallpaper() })

        setContentView(ScrollView(this).apply { setBackgroundColor(BG); addView(col) })
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 3 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) useMyLocation()
        updateStatus()
    }

    private fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun updateStatus() {
        val listeners = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: ""
        fun line(ok: Boolean, s: String) = (if (ok) "✅ " else "⬜ ") + s
        status.text = listOf(
            line(listeners.contains(packageName), "Acceso a la música"),
            line(granted(Manifest.permission.RECORD_AUDIO), "Visualizador real"),
            line(Prefs.place(this) != null, "Ciudad"),
            line(granted(Manifest.permission.READ_CALENDAR), "Calendario"),
        ).joinToString("\n")
        val place = Prefs.place(this)
        placeText.text = if (place != null) "📍 ${place.name}" else "Sin ciudad todavía"
    }

    // ---------------------------------------------------------------- location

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

    // ---------------------------------------------------------------- wallpaper

    private fun setWallpaper() {
        val component = ComponentName(this, NeonWallpaperService::class.java)
        try {
            startActivity(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component))
        } catch (_: Exception) {
            startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
        }
    }

    // ---------------------------------------------------------------- ui helpers

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun text(s: String, sp: Float, color: Int) = TextView(this).apply {
        text = s
        textSize = sp
        setTextColor(color)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun note(s: String) = text(s, 13f, 0xFF9C93B8.toInt())

    private fun header(s: String) = text(s, 19f, 0xFFFF4FD8.toInt()).apply { setPadding(0, dp(26), 0, dp(2)) }

    private fun button(label: String, wide: Boolean = true, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 16f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(0xFF1A1033.toInt())
            setStroke(dp(2), 0xFF966EFF.toInt())
        }
        layoutParams = LinearLayout.LayoutParams(
            if (wide) LinearLayout.LayoutParams.MATCH_PARENT else LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12); if (!wide) marginStart = dp(10) }
        setPadding(dp(16), dp(14), dp(16), dp(14))
        setOnClickListener { onClick() }
    }

    companion object {
        private const val BG = 0xFF05030C.toInt()
    }
}
