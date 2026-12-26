package com.alex.neonplaneta

import android.content.Context
import android.widget.LinearLayout

/** "El libro desplegable": touch the book and the page turns; the next scene rises from it. */
class BookWallpaperService : SceneWallpaperService() {
    override val prefix = "book_"
    override val listensToMusic = true
    override val missMeansNext = true

    override fun createRenderer(ctx: Context) = BookRenderer(ctx)

    override fun createWidgets(ctx: Context, music: MusicTracker, weather: WeatherSource, agenda: AgendaSource): Map<String, InkWidget> {
        BookWidget.init(ctx)
        return linkedMapOf(
            Prefs.P_MUSIC to BookMusic(music), Prefs.P_WEATHER to BookWeather(ctx, weather), Prefs.P_AGENDA to BookAgenda(ctx, agenda),
            Prefs.P_SYSTEM to BookSystem(ctx), Prefs.P_SKY to BookSky(ctx), Prefs.P_SCREEN to BookScreen(ScreenTimeSource(ctx)),
            Prefs.P_REMIND to BookReminders(ctx),
        )
    }

    override fun tag(w: InkWidget, index: Int) = BookWidget.SPREADS.indexOfFirst { it.first == w.key }.coerceAtLeast(0)
    override fun onShown(r: SceneRenderer, hiddenMs: Long) { if (hiddenMs > 1500L) (r as BookRenderer).hello() }

    override fun hit(r: SceneRenderer, x: Float, y: Float): Hit {
        val p = BookRenderer.onPage(x, y)
        if (p != null && p[1] > 225f) return Hit.Widget(p[0], p[1])
        // the scene stands up well above its page
        return if (p != null || (y > 170f && y < 1440f && x > 60f && x < 1380f)) Hit.Next else Hit.Scene
    }
}

class BookSettingsActivity : SceneSettingsActivity() {
    override val prefix = "book_"
    override val theme = Theme(0xFFF7EEDC.toInt(), 0xFF2E2A33.toInt(), 0xFF4F4650.toInt(), 0xFF7B6E72.toInt(), 0xFFC2402F.toInt(), 0xFFDCCDB2.toInt(), "fonts/Caprasimo.ttf")
    override val title = "El libro desplegable"
    override val thumb get() = R.drawable.book_thumb
    override val service = BookWallpaperService::class.java
    override val how = "Toca la maqueta: la página pasa y se levanta otra escena de papel. Los datos están impresos en las páginas."
    override val icons = "Los iconos son los de tu móvil: colócalos abajo, sobre la mesa."
    override val listTitle = "Páginas"
    override val listNote = "Marca las que quieres ver y ordénalas con las flechas."
    override fun extras(col: LinearLayout) {
        col.addView(switchRow("Escena viva", "Las nubes, la lluvia y las figuras se mecen (gasta algo más de batería)", "ambient", true))
    }
}
