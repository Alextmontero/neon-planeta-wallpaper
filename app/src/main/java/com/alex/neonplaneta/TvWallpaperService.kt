package com.alex.neonplaneta

import android.content.Context
import android.content.SharedPreferences

/** "Tele de los 80": turn the tuner and the next channel comes in through the static. */
class TvWallpaperService : SceneWallpaperService() {
    override val prefix = "tv_"

    override fun createRenderer(ctx: Context) = TvRenderer(ctx)

    override fun createWidgets(ctx: Context, music: MusicTracker, weather: WeatherSource, agenda: AgendaSource): Map<String, InkWidget> {
        Tv.init(ctx)
        return linkedMapOf(
            Prefs.P_MUSIC to TvMusic(music), Prefs.P_WEATHER to TvWeather(ctx, weather), Prefs.P_AGENDA to TvAgenda(ctx, agenda),
            Prefs.P_SYSTEM to TvSystem(ctx), Prefs.P_SKY to TvSky(ctx), Prefs.P_SCREEN to TvScreen(ScreenTimeSource(ctx)),
            Prefs.P_REMIND to TvReminders(ctx),
        )
    }

    /** 1 = the tube draws the live equaliser over this page. */
    override fun tag(w: InkWidget, index: Int): Int {
        (w as TvWidget).channel = index + 1
        return if (w is TvMusic && w.live) 1 else 0
    }

    override fun applyPrefs(r: SceneRenderer, p: SharedPreferences) { (r as TvRenderer).on = !p.getBoolean("tv_off", false) }

    override fun onShown(r: SceneRenderer, hiddenMs: Long) { if (hiddenMs > 20_000L) (r as TvRenderer).coldStart() }

    override fun hit(r: SceneRenderer, x: Float, y: Float): Hit {
        val tv = r as TvRenderer
        fun power(off: Boolean) = Prefs.of(this).edit().putBoolean("tv_off", off).apply()
        return when {
            TvRenderer.onPower(x, y) -> { power(tv.on); Hit.None }
            TvRenderer.onTuner(x, y) -> if (tv.on) Hit.Next else { power(false); Hit.None }
            else -> {
                val g = TvRenderer.onGlass(x, y)
                if (g != null) (if (tv.on) Hit.Widget(g[0], g[1]) else { power(false); Hit.None })
                else if (TvRenderer.onCabinet(x, y) && tv.on) Hit.Scene else Hit.None
            }
        }
    }
}
