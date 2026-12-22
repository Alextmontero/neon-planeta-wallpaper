package com.alex.neonplaneta

import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.wallpaper.WallpaperService

/**
 * One wallpaper of the collection. To add a new style: write its WallpaperService and settings
 * activity, declare both in the manifest (service with its own @xml wallpaper file), and add an
 * entry to [Catalog.ALL]. The gallery picks it up automatically.
 */
data class WallpaperStyle(
    val id: String,
    val name: String,
    val tagline: String,
    val preview: Int,
    val accent: Int,
    val service: Class<out WallpaperService>,
    val settings: Class<out Activity>,
)

object Catalog {

    val ALL = listOf(
        WallpaperStyle(
            id = "neon_planeta",
            name = "Neon Planeta",
            tagline = "Planeta neón con monitor de widgets",
            preview = R.drawable.thumb,
            accent = 0xFF7DF9FF.toInt(),
            service = NeonWallpaperService::class.java,
            settings = SetupActivity::class.java,
        ),
        WallpaperStyle(
            id = "tinta",
            name = "Tinta y bambú",
            tagline = "Toca la caña y el charco cambia",
            preview = R.drawable.jp_thumb,
            accent = 0xFFD8483A.toInt(),
            service = InkWallpaperService::class.java,
            settings = InkSettingsActivity::class.java,
        ),
        WallpaperStyle(
            id = "tele",
            name = "Tele de los 80",
            tagline = "Gira la rueda y cambia de canal",
            preview = R.drawable.tv_thumb,
            accent = 0xFFFFB14A.toInt(),
            service = TvWallpaperService::class.java,
            settings = TvSettingsActivity::class.java,
        ),
        WallpaperStyle(
            id = "gato",
            name = "El gato",
            tagline = "Tócalo y le da la vuelta a la alfombra",
            preview = R.drawable.cat_thumb,
            accent = 0xFFE08A3C.toInt(),
            service = CatWallpaperService::class.java,
            settings = CatSettingsActivity::class.java,
        ),
        WallpaperStyle(
            id = "lluvia",
            name = "Lluvia en la ventana",
            tagline = "Tus widgets, escritos en el vaho",
            preview = R.drawable.rain_thumb,
            accent = 0xFF8FC4E8.toInt(),
            service = RainWallpaperService::class.java,
            settings = RainSettingsActivity::class.java,
        ),
        WallpaperStyle(
            id = "libro",
            name = "El libro desplegable",
            tagline = "Pasa la página y la escena se levanta",
            preview = R.drawable.book_thumb,
            accent = 0xFFE0693F.toInt(),
            service = BookWallpaperService::class.java,
            settings = BookSettingsActivity::class.java,
        ),
    )

    fun isActive(ctx: Context, s: WallpaperStyle): Boolean = try {
        WallpaperManager.getInstance(ctx).wallpaperInfo?.component == ComponentName(ctx, s.service)
    } catch (_: Exception) { false }

    /** Opens the system preview of the live wallpaper, where the user confirms home / lock screen. */
    fun apply(ctx: Activity, s: WallpaperStyle) {
        try {
            ctx.startActivity(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(ctx, s.service)))
        } catch (_: Exception) {
            ctx.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
        }
    }
}
