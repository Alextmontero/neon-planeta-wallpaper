package com.alex.neonplaneta

import android.content.Context
import android.content.SharedPreferences
import android.widget.LinearLayout

/** "Lluvia en la ventana": touch the writing and the glass mists over; the next page is written with a finger. */
class RainWallpaperService : SceneWallpaperService() {
    override val prefix = "rain_"
    override val missMeansNext = true
    override val listensToMusic = true

    private var sky: WeatherSource? = null

    override fun createRenderer(ctx: Context) = RainRenderer(ctx)

    override fun createWidgets(ctx: Context, music: MusicTracker, weather: WeatherSource, agenda: AgendaSource): Map<String, InkWidget> {
        Finger.init(ctx); sky = weather
        return linkedMapOf(
            Prefs.P_MUSIC to MistMusic(music), Prefs.P_WEATHER to MistWeather(ctx, weather), Prefs.P_AGENDA to MistAgenda(ctx, agenda),
            Prefs.P_SYSTEM to MistSystem(ctx), Prefs.P_SKY to MistSky(ctx), Prefs.P_SCREEN to MistScreen(ScreenTimeSource(ctx)),
            Prefs.P_REMIND to MistReminders(ctx),
        )
    }

    /** What falls outside the real window falls on this one. */
    private fun outside(r: RainRenderer, p: SharedPreferences) {
        sky?.tick()
        val code = WidgetData.weather(sky?.raw, 1)?.code
        val kind = code?.let { Icons.kindFor(it) }
        r.storm = kind == Icons.Kind.STORM; r.snow = kind == Icons.Kind.SNOW
        r.wet = when (kind) {
            Icons.Kind.STORM -> 1.9f
            Icons.Kind.RAIN -> if (code in 51..57 || code == 61 || code == 80) 0.95f else 1.45f
            Icons.Kind.SNOW -> 0.35f
            else -> if (p.getInt("rain_when", 0) == 1) 0.05f else 0.55f
        }
    }

    override fun applyPrefs(r: SceneRenderer, p: SharedPreferences) = outside(r as RainRenderer, p)
    override fun onShown(r: SceneRenderer, hiddenMs: Long) = outside(r as RainRenderer, Prefs.of(this))

    override fun hit(r: SceneRenderer, x: Float, y: Float): Hit {
        val u = x - RainRenderer.X; val v = y - RainRenderer.Y
        return if (u > -60f && u < 1240f && v > -80f && v < 1100f) Hit.Widget(u, v) else Hit.Scene
    }
}

class RainSettingsActivity : SceneSettingsActivity() {
    override val prefix = "rain_"
    override val theme = Theme(0xFF141B24.toInt(), 0xFFEAF1F7.toInt(), 0xFFB9C7D4.toInt(), 0xFF8496A6.toInt(), 0xFF8FC4E8.toInt(), 0xFF2C3946.toInt(), "fonts/Itim.ttf")
    override val title = "Lluvia en la ventana"
    override val thumb get() = R.drawable.rain_thumb
    override val service = RainWallpaperService::class.java
    override val how = "Toca lo escrito: el cristal se empaña y un dedo escribe otro widget. Toca el resto del cristal y dejarás tu huella."
    override val icons = "Los iconos son los de tu móvil: colócalos abajo, sobre las luces de la calle."
    override val listTitle = "Lo que se escribe"
    override val listNote = "Marca lo que quieres ver y ordénalo con las flechas."
    override fun extras(col: LinearLayout) {
        col.addView(choice("Lluvia", "when", listOf("Siempre, más si llueve", "Solo si llueve fuera")))
        col.addView(switchRow("Ventana viva", "Gotas que caen y coches que pasan (gasta algo más de batería)", "ambient", true))
    }
}
