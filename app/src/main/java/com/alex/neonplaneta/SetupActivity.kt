package com.alex.neonplaneta

import android.Manifest
import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Three steps: music access, visualizer permission, set as wallpaper. */
class SetupActivity : Activity() {

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(40), dp(24), dp(24))
            setBackgroundColor(0xFF05030C.toInt())
        }
        col.addView(text("Neon Planeta", 30f, 0xFF7DF9FF.toInt()))
        col.addView(text("Fondo animado con reproductor y visualizador", 15f, 0xFFB9A6E8.toInt()))
        status = text("", 15f, Color.WHITE).apply { setPadding(0, dp(20), 0, dp(12)) }
        col.addView(status)

        col.addView(button("1 · Dar acceso a la música") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        col.addView(text(
            "Activa \"Neon Planeta (música)\". Si Android dice que es un ajuste restringido: " +
                "abre la info de la app (botón de abajo) > menú ⋮ > \"Permitir ajustes restringidos\" y vuelve a intentarlo.",
            13f, 0xFF9C93B8.toInt()
        ))
        col.addView(button("Info de la app (ajustes restringidos)") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })
        col.addView(button("2 · Permitir el visualizador") {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        })
        col.addView(text(
            "Android pide el permiso de micrófono para analizar la música que suena. No se graba nada.",
            13f, 0xFF9C93B8.toInt()
        ))
        col.addView(button("3 · Poner como fondo de pantalla") { setWallpaper() })

        setContentView(ScrollView(this).apply { setBackgroundColor(0xFF05030C.toInt()); addView(col) })
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        updateStatus()
    }

    private fun updateStatus() {
        val listeners = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: ""
        val musicOk = listeners.contains(packageName)
        val micOk = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        status.text = buildString {
            append(if (musicOk) "✅ Acceso a la música\n" else "⬜ Acceso a la música\n")
            append(if (micOk) "✅ Visualizador real" else "⬜ Visualizador real (sin él, las barras hacen una onda suave)")
        }
    }

    private fun setWallpaper() {
        val component = ComponentName(this, NeonWallpaperService::class.java)
        try {
            startActivity(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component))
        } catch (_: Exception) {
            startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
        }
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun text(s: String, sp: Float, color: Int) = TextView(this).apply {
        text = s
        textSize = sp
        setTextColor(color)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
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
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(14) }
        setPadding(dp(12), dp(14), dp(12), dp(14))
        setOnClickListener { onClick() }
    }
}
