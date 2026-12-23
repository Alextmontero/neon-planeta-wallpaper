package com.alex.neonplaneta

import android.content.Context
import android.content.SharedPreferences
import android.widget.LinearLayout

/** "El gato": touch it and it comes down to turn the rug over; the other side has the next widget. */
class CatWallpaperService : SceneWallpaperService() {
    override val prefix = "cat_"
    override val listensToMusic = true
    override val missMeansNext = true

    override fun createRenderer(ctx: Context) = CatRenderer(ctx)

    override fun createWidgets(ctx: Context, music: MusicTracker, weather: WeatherSource, agenda: AgendaSource): Map<String, InkWidget> {
        Rug.init(ctx)
        return linkedMapOf(
            Prefs.P_MUSIC to RugMusic(music), Prefs.P_WEATHER to RugWeather(ctx, weather), Prefs.P_AGENDA to RugAgenda(ctx, agenda),
            Prefs.P_SYSTEM to RugSystem(ctx), Prefs.P_SKY to RugSky(ctx), Prefs.P_SCREEN to RugScreen(ScreenTimeSource(ctx)),
            Prefs.P_REMIND to RugReminders(ctx),
        )
    }

    override fun applyPrefs(r: SceneRenderer, p: SharedPreferences) {
        r as CatRenderer
        r.coat = CatColours.coat(p); r.wall = CatColours.wall(p); r.floor = CatColours.floor(p); r.wood = CatColours.shelf(p); r.repainted()
    }

    override fun hit(r: SceneRenderer, x: Float, y: Float): Hit {
        if ((r as CatRenderer).onCat(x, y)) return Hit.Next
        val g = CatRenderer.onRug(x, y) ?: return Hit.Scene
        r.touch(x, y)
        return Hit.Widget(g[0], g[1])
    }
}

class CatSettingsActivity : SceneSettingsActivity() {
    override val prefix = "cat_"
    override val theme = Theme(0xFFF3EAD7.toInt(), 0xFF2B2320.toInt(), 0xFF55473C.toInt(), 0xFF7E6E5E.toInt(), 0xFFA8472A.toInt(), 0xFFD8C9AF.toInt(), "fonts/Fraunces-Bold.ttf")
    override val title = "El gato"
    override val thumb get() = R.drawable.cat_thumb
    override val service = CatWallpaperService::class.java
    override val how = "Toca al gato o su ovillo: le da un zarpazo y la lana teje otro widget en la alfombra. De vez en cuando te dará una sorpresa. Toca la habitación y mirará hacia allí."
    override val icons = "Los iconos son los de tu móvil: colócalos arriba, sobre las baldas."
    override val listTitle = "Alfombras"
    override val listNote = "Marca las que quieres ver y ordénalas con las flechas."
    private val preview by lazy { CatColours.Preview(this) }
    private fun repaint() { picture.setImageBitmap(preview.draw(prefs)) }
    override fun colours(col: LinearLayout) {
        repaint()
        col.addView(dabs("Gato", "coat", CatColours.coatOrder.map { i -> val c = CatColours.coats[i]; Choice(i, c.name, c.dots, CatColours.kind(i)) }, false) { repaint() })
        col.addView(dabs("Pared", "wall", CatColours.walls.mapIndexed { i, c -> Choice(i, c.name, intArrayOf(CatColours.shown(c.c)), 0) }, true) { repaint() })
        col.addView(dabs("Suelo", "floor", CatColours.floors.mapIndexed { i, c -> Choice(i, c.name, intArrayOf(CatColours.shown(c.c)), 0) }, true) { repaint() })
        col.addView(switchRow("Baldas a juego con el suelo", "Cambian de madera a la vez", "match", false) { repaint() })
    }
    override fun extras(col: LinearLayout) {
        col.addView(switchRow("Gato despierto", "Pasea, salta, se asea y duerme por su cuenta (gasta algo más de batería)", "ambient", true))
    }
}
