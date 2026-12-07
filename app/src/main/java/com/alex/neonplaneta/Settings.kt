package com.alex.neonplaneta

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color

/** Colour theme: neon accents remapped to colA (cyan family) and colB (violet / pink family). */
data class Theme(val key: String, val name: String, val colA: Int, val colB: Int) {
    val identity: Boolean get() = key == "neon"
    val fromCover: Boolean get() = key == "portada"

    companion object {
        val ALL = listOf(
            Theme("neon", "Neón", 0xFF7DF9FF.toInt(), 0xFFB04CFF.toInt()),
            Theme("sith", "Sith", 0xFFFF3C28.toInt(), 0xFFFF961E.toInt()),
            Theme("matrix", "Matrix", 0xFF28FF78.toInt(), 0xFFAAFF3C.toInt()),
            Theme("atardecer", "Atardecer", 0xFFFFB43C.toInt(), 0xFFFF3CAA.toInt()),
            Theme("hielo", "Hielo", 0xFFC8EBFF.toInt(), 0xFF508CFF.toInt()),
            Theme("portada", "Portada", 0xFFFFC85A.toInt(), 0xFFFF4696.toInt()),
        )

        fun of(key: String?) = ALL.firstOrNull { it.key == key } ?: ALL[0]

        /** Two dominant vivid hues of an album cover (falls back to the neon pair). */
        fun coverColors(art: Bitmap?): Pair<Int, Int> {
            if (art == null) return ALL[0].colA to ALL[0].colB
            val small = Bitmap.createScaledBitmap(art, 32, 32, true)
            val bins = FloatArray(36)
            val hsv = FloatArray(3)
            for (y in 0 until 32) for (x in 0 until 32) {
                Color.colorToHSV(small.getPixel(x, y), hsv)
                if (hsv[1] < 0.3f || hsv[2] < 0.25f) continue
                bins[(hsv[0] / 10f).toInt().coerceIn(0, 35)] += hsv[1] * hsv[2]
            }
            if (small !== art) small.recycle()
            val b1 = bins.indices.maxByOrNull { bins[it] } ?: 0
            if (bins[b1] <= 0f) return ALL[0].colA to ALL[0].colB
            fun dist(a: Int, b: Int) = minOf(Math.abs(a - b), 36 - Math.abs(a - b))
            val b2 = bins.indices.filter { dist(it, b1) >= 5 }.maxByOrNull { bins[it] }
            val h1 = b1 * 10f + 5f
            val h2 = if (b2 != null && bins[b2] > bins[b1] * 0.12f) b2 * 10f + 5f else (h1 + 50f) % 360f
            return Color.HSVToColor(floatArrayOf(h1, 0.72f, 1f)) to Color.HSVToColor(floatArrayOf(h2, 0.72f, 1f))
        }
    }
}

object Styles {
    val KEYS = listOf("crt", "glitch", "scan", "pixels", "warp")
    val NAMES = mapOf("crt" to "CRT", "glitch" to "Glitch", "scan" to "Escáner", "pixels" to "Píxeles", "warp" to "Hiperespacio")
    fun index(key: String) = KEYS.indexOf(key).coerceAtLeast(0)
}

object Gestures {
    val TAP = listOf("next" to "Siguiente widget", "menu" to "Menú de widgets", "none" to "Nada")
    val DOUBLE = listOf("menu" to "Menú de widgets", "next" to "Siguiente widget", "none" to "Nada")
    val AUTO_MIN = listOf(1, 5, 15, 30)
}

/** Snapshot of everything the user can customise. */
data class Settings(
    val theme: Theme,
    val style: String,
    val transMs: Int,
    val speed: Float,
    val bright: Float,
    val fps: Int,
    val tap: String,
    val doubleTap: String,
    val autoRotate: Boolean,
    val autoMin: Int,
    val musicOnPlay: Boolean,
    val saver: Boolean,
) {
    companion object {
        val FPS_STEPS = listOf(15, 30, 60)

        fun load(ctx: Context): Settings {
            val p = Prefs.of(ctx)
            return Settings(
                theme = Theme.of(p.getString("theme", "neon")),
                style = p.getString("trans_style", "crt") ?: "crt",
                transMs = p.getInt("trans_ms", 700),
                speed = p.getFloat("speed", 1f),
                bright = p.getFloat("bright", 1f),
                fps = p.getInt("fps", 30).let { if (it in FPS_STEPS) it else 30 },
                tap = p.getString("g_tap", "next") ?: "next",
                doubleTap = p.getString("g_double", "menu") ?: "menu",
                autoRotate = p.getBoolean("auto_rotate", false),
                autoMin = p.getInt("auto_min", 5),
                musicOnPlay = p.getBoolean("music_on_play", true),
                saver = p.getBoolean("saver", true),
            )
        }
    }
}
