package com.alex.neonplaneta

/**
 * Everything is designed on the wallpaper video's own pixel grid (1440 x 3088, Galaxy S23 Ultra QHD+)
 * and scaled to the real surface size at draw time.
 */
object Layout {
    const val DW = 1440f
    const val DH = 3088f

    // Music card inside the neon monitor (screen design coords)
    const val CARD_X = 150f
    const val CARD_Y = 300f
    const val CARD_W = 1140f
    const val CARD_H = 735f
    const val CARD_MARGIN = 40f          // extra room around the card bitmap for the glow

    // Inside the card (card-local coords)
    const val COVER_X = 50f
    const val COVER_Y = 55f
    const val COVER_S = 330f
    const val TEXT_X = 435f
    const val TRACK_X = 50f
    const val TRACK_Y = 466f
    const val TRACK_L = 1040f
    const val TRACK_H = 8f
    const val CTRL_Y = 630f
    const val PLAY_X = 570f
    const val PREV_X = 120f
    const val NEXT_X = 1020f

    // Visualizer bars (card-local): 8 bars, bottom aligned
    const val BARS_X = 435f
    const val BARS_STEP = 34f
    const val BAR_W = 18f
    const val BARS_BOTTOM = 330f
    const val BAR_MIN = 16f
    const val BAR_MAX = 100f

    // Planet in the video (tap target) and the cable that links it to the monitor
    const val PLANET_X = 720f
    const val PLANET_Y = 1580f
    const val PLANET_R = 300f
    const val CABLE_TOP = 1070f
    const val CABLE_BOTTOM = 1285f

    fun sx(localX: Float) = CARD_X + localX
    fun sy(localY: Float) = CARD_Y + localY
}
