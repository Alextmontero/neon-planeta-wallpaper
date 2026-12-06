package com.alex.neonplaneta

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.alex.neonplaneta.Layout.CARD_H
import com.alex.neonplaneta.Layout.CARD_W
import kotlin.math.max

/**
 * Paints the static part of the "Neon Music" card (design C) into a bitmap:
 * blurred cover background, neon border, cover, title, artist, times, progress track and buttons.
 * Progress fill, knob and visualizer bars are drawn by the GL renderer every frame.
 */
class CardPainter(ctx: Context) {

    private val semi = Typeface.createFromAsset(ctx.assets, "fonts/FiraSans-SemiBold.ttf")
    private val regular = Typeface.createFromAsset(ctx.assets, "fonts/FiraSans-Regular.ttf")
    private val medium = Typeface.createFromAsset(ctx.assets, "fonts/FiraSans-Medium.ttf")

    private var blurSource: Bitmap? = null
    private var blurred: Bitmap? = null

    private val filter = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /**
     * Paints in card-local coordinates (the canvas is already scaled and offset by the margin).
     * layer: PHOTO = blurred cover background + cover (never recoloured by themes), UI = everything else.
     */
    fun draw(c: Canvas, s: MusicTracker.Snapshot, positionMs: Long, layer: Int = ALL) {
        val photo = layer != UI
        val ui = layer != PHOTO

        val card = RectF(0f, 0f, CARD_W, CARD_H)
        val radius = 44f
        val clip = Path().apply { addRoundRect(card, radius, radius, Path.Direction.CW) }
        val art = s.art

        // --- background: the cover itself, heavily blurred and darkened (or a plain dark card)
        if ((photo && art != null) || (ui && art == null)) {
            c.save()
            c.clipPath(clip)
            if (art != null) {
                c.drawBitmap(blurredFor(art), null, card, filter)
                c.drawColor(0x8C0A0614.toInt())
            } else {
                c.drawColor(0xFF1A0F33.toInt())
            }
            c.drawColor(0x66060312)
            c.restore()
        }

        val coverR = RectF(Layout.COVER_X, Layout.COVER_Y, Layout.COVER_X + Layout.COVER_S, Layout.COVER_Y + Layout.COVER_S)
        if (photo && art != null) {
            val shader = BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val k = max(coverR.width() / art.width, coverR.height() / art.height)
            val m = Matrix()
            m.setScale(k, k)
            m.postTranslate(coverR.left + (coverR.width() - art.width * k) / 2f, coverR.top + (coverR.height() - art.height * k) / 2f)
            shader.setLocalMatrix(m)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
            c.drawRoundRect(coverR, 26f, 26f, p)
        }
        if (!ui) return

        // --- neon border
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = 0xFF966EFF.toInt()
            setShadowLayer(18f, 0f, 0f, 0xFFB04CFF.toInt())
        }
        c.drawRoundRect(card, radius, radius, border)

        // --- cover frame glow (the picture itself is in the photo layer)
        if (art != null) {
            val ringP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 3f; color = 0x887DF9FF.toInt()
                setShadowLayer(20f, 0f, 0f, 0x997DF9FF.toInt())
            }
            c.drawRoundRect(coverR, 26f, 26f, ringP)
        } else {
            val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF2A1450.toInt()
                setShadowLayer(22f, 0f, 0f, 0x997DF9FF.toInt())
            }
            c.drawRoundRect(coverR, 26f, 26f, glow)
            val note = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF7DF9FF.toInt(); textSize = 150f; textAlign = Paint.Align.CENTER
                setShadowLayer(18f, 0f, 0f, 0xAA7DF9FF.toInt())
            }
            c.drawText("♪", coverR.centerX(), coverR.centerY() + 52f, note)
        }

        // --- title / artist
        val textW = CARD_W - Layout.TEXT_X - 50f
        val titleP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = semi; textSize = 58f; color = 0xFFF0F6FF.toInt() }
        val artistP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = regular; textSize = 40f; color = 0xFFE6D2FF.toInt() }
        val title = if (s.hasSession) s.title.ifBlank { "Sin título" } else "Sin música"
        val artist = if (s.hasSession) s.artist else "Pon algo en Spotify"
        c.drawText(TextUtils.ellipsize(title, titleP, textW, TextUtils.TruncateAt.END).toString(), Layout.TEXT_X, 68f + 54f, titleP)
        c.drawText(TextUtils.ellipsize(artist, artistP, textW, TextUtils.TruncateAt.END).toString(), Layout.TEXT_X, 150f + 37f, artistP)

        // --- progress track (fill + knob come from the renderer)
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x46FFFFFF }
        c.drawRoundRect(
            RectF(Layout.TRACK_X, Layout.TRACK_Y, Layout.TRACK_X + Layout.TRACK_L, Layout.TRACK_Y + Layout.TRACK_H),
            4f, 4f, track
        )

        // --- times
        val timeP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = medium; textSize = 28f; color = 0xFFDCE1F5.toInt() }
        c.drawText(fmt(positionMs), Layout.TRACK_X, Layout.TRACK_Y + 30f + 26f, timeP)
        timeP.textAlign = Paint.Align.RIGHT
        c.drawText(fmt(s.durationMs), Layout.TRACK_X + Layout.TRACK_L, Layout.TRACK_Y + 30f + 26f, timeP)

        // --- controls
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 6f; color = Color.WHITE
            setShadowLayer(18f, 0f, 0f, 0xCCFFFFFF.toInt())
        }
        c.drawCircle(Layout.PLAY_X, Layout.CTRL_Y, 66f, ring)
        val icon = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            setShadowLayer(12f, 0f, 0f, 0x99FFFFFF.toInt())
        }
        c.drawPath(iconPath(if (s.playing) PAUSE else PLAY, Layout.PLAY_X, Layout.CTRL_Y, 56f), icon)
        c.drawPath(iconPath(PREV, Layout.PREV_X, Layout.CTRL_Y, 64f), icon)
        c.drawPath(iconPath(NEXT, Layout.NEXT_X, Layout.CTRL_Y, 64f), icon)
    }

    /** Cheap, smooth blur: downscale hard, then upscale twice with bilinear filtering. */
    private fun blurredFor(art: Bitmap): Bitmap {
        val cached = blurred
        if (art === blurSource && cached != null) return cached
        val tiny = Bitmap.createScaledBitmap(art, 24, 16, true)
        val mid = Bitmap.createScaledBitmap(tiny, 96, 62, true)
        val out = Bitmap.createScaledBitmap(mid, 285, 184, true)
        blurSource = art
        blurred = out
        return out
    }

    private fun fmt(ms: Long): String {
        val t = (ms / 1000).coerceAtLeast(0)
        return "%02d:%02d".format(t / 60, t % 60)
    }

    /** Icon polygons authored in a 100 x 100 box, centred at (cx, cy) with the given size. */
    private fun iconPath(polys: Array<FloatArray>, cx: Float, cy: Float, size: Float): Path {
        val k = size / 100f
        val ox = cx - size / 2f
        val oy = cy - size / 2f
        val p = Path()
        for (poly in polys) {
            p.moveTo(ox + poly[0] * k, oy + poly[1] * k)
            var i = 2
            while (i < poly.size) {
                p.lineTo(ox + poly[i] * k, oy + poly[i + 1] * k); i += 2
            }
            p.close()
        }
        return p
    }

    companion object {
        const val ALL = 0
        const val PHOTO = 1
        const val UI = 2
        private val PLAY = arrayOf(floatArrayOf(28f, 12f, 88f, 50f, 28f, 88f))
        private val PAUSE = arrayOf(
            floatArrayOf(18f, 10f, 40f, 10f, 40f, 90f, 18f, 90f),
            floatArrayOf(60f, 10f, 82f, 10f, 82f, 90f, 60f, 90f),
        )
        private val NEXT = arrayOf(
            floatArrayOf(6f, 14f, 48f, 50f, 6f, 86f),
            floatArrayOf(44f, 14f, 86f, 50f, 44f, 86f),
            floatArrayOf(86f, 14f, 97f, 14f, 97f, 86f, 86f, 86f),
        )
        private val PREV = arrayOf(
            floatArrayOf(94f, 14f, 52f, 50f, 94f, 86f),
            floatArrayOf(56f, 14f, 14f, 50f, 56f, 86f),
            floatArrayOf(3f, 14f, 14f, 14f, 14f, 86f, 3f, 86f),
        )
    }
}
