package com.alex.neonplaneta

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import kotlin.math.cos
import kotlin.math.sin

/** Shared colours, fonts and paint helpers for every monitor panel (same look as the mockups). */
object Neon {
    const val CYAN = 0xFF7DF9FF.toInt()
    const val VIOLET = 0xFFB04CFF.toInt()
    const val PINK = 0xFFFF4FD8.toInt()
    const val WHITE = 0xFFF0F6FF.toInt()
    const val LILAC = 0xFFC4A0FF.toInt()
    const val DIM = 0xFF96A0C8.toInt()
    const val AMBER = 0xFFFFBE5A.toInt()
    const val GREEN = 0xFF78FFAA.toInt()
    const val TRACK = 0xFF2D3255.toInt()

    lateinit var semi: Typeface
    lateinit var regular: Typeface
    lateinit var medium: Typeface
    lateinit var mont500: Typeface
    lateinit var mont600: Typeface
    lateinit var mont700: Typeface

    fun init(ctx: Context) {
        if (::semi.isInitialized) return
        val a = ctx.assets
        semi = Typeface.createFromAsset(a, "fonts/FiraSans-SemiBold.ttf")
        regular = Typeface.createFromAsset(a, "fonts/FiraSans-Regular.ttf")
        medium = Typeface.createFromAsset(a, "fonts/FiraSans-Medium.ttf")
        fun mont(w: Int): Typeface = try {
            Typeface.Builder(a, "fonts/Montserrat.ttf").setFontVariationSettings("'wght' $w").build()
        } catch (_: Exception) {
            Typeface.DEFAULT_BOLD
        }
        mont500 = mont(500); mont600 = mont(600); mont700 = mont(700)
    }

    fun text(tf: Typeface, size: Float, color: Int, align: Paint.Align = Paint.Align.LEFT, glow: Float = 0f) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf; textSize = size; this.color = color; textAlign = align
            if (glow > 0f) setShadowLayer(glow, 0f, 0f, withAlpha(color, 0xAA))
        }

    fun stroke(color: Int, width: Float, glow: Float = 14f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = width; this.color = color
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        if (glow > 0f) setShadowLayer(glow, 0f, 0f, withAlpha(color, 0xCC))
    }

    fun fill(color: Int, glow: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL; this.color = color
        if (glow > 0f) setShadowLayer(glow, 0f, 0f, withAlpha(color, 0xCC))
    }

    fun withAlpha(c: Int, a: Int) = (c and 0x00FFFFFF) or (a shl 24)

    fun lerp(c0: Int, c1: Int, t: Float): Int {
        fun ch(c: Int, s: Int) = (c shr s) and 0xFF
        fun mix(s: Int) = (ch(c0, s) + (ch(c1, s) - ch(c0, s)) * t).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    /** Text drawn with its top at y (like the mockups), instead of its baseline. */
    fun drawTop(c: Canvas, s: String, x: Float, y: Float, p: TextPaint) {
        c.drawText(s, x, y - p.ascent() * 0.86f, p)
    }

    /** Ring gauge with a gradient arc from 12 o'clock. */
    fun ring(c: Canvas, cx: Float, cy: Float, r: Float, frac: Float, c0: Int, c1: Int, w: Float) {
        val box = RectF(cx - r, cy - r, cx + r, cy + r)
        c.drawArc(box, 0f, 360f, false, stroke(TRACK, w, 0f))
        val sweep = 360f * frac.coerceIn(0f, 1f)
        val n = 48
        for (k in 0 until n) {
            val a0 = -90f + sweep * k / n
            val p = stroke(lerp(c0, c1, k / n.toFloat()), w, 10f).apply { strokeCap = Paint.Cap.BUTT }
            c.drawArc(box, a0, sweep / n + 0.6f, false, p)
        }
    }

    /** Page indicator under the panel content (card-local coordinates). */
    fun dots(c: Canvas, index: Int, count: Int) {
        if (count < 2) return
        val y = 716f
        val cx = Layout.CARD_W / 2f
        for (k in 0 until count) {
            val x = cx + (k - (count - 1) / 2f) * 34f
            if (k == index) c.drawRoundRect(RectF(x - 16f, y - 6f, x + 16f, y + 6f), 6f, 6f, fill(CYAN, 10f))
            else c.drawCircle(x, y, 6f, fill(0xC87878AA.toInt()))
        }
    }
}

/** Line-style weather icons (centre cx, cy; s = half size). */
object Icons {
    enum class Kind { CLEAR, PARTLY, CLOUD, FOG, RAIN, SNOW, STORM }

    fun kindFor(code: Int) = when (code) {
        0 -> Kind.CLEAR
        1, 2 -> Kind.PARTLY
        3 -> Kind.CLOUD
        45, 48 -> Kind.FOG
        in 51..67, in 80..82 -> Kind.RAIN
        in 71..77, 85, 86 -> Kind.SNOW
        in 95..99 -> Kind.STORM
        else -> Kind.CLOUD
    }

    fun describe(code: Int) = when (code) {
        0 -> "Despejado"
        1 -> "Casi despejado"
        2 -> "Poco nuboso"
        3 -> "Nublado"
        45, 48 -> "Niebla"
        51, 53, 55 -> "Llovizna"
        56, 57 -> "Llovizna helada"
        61 -> "Lluvia débil"
        63 -> "Lluvia"
        65 -> "Lluvia fuerte"
        66, 67 -> "Lluvia helada"
        71, 73, 75 -> "Nieve"
        77 -> "Granizo fino"
        80, 81, 82 -> "Chubascos"
        85, 86 -> "Chubascos de nieve"
        95 -> "Tormenta"
        96, 99 -> "Tormenta con granizo"
        else -> "—"
    }

    fun draw(c: Canvas, code: Int, day: Boolean, cx: Float, cy: Float, s: Float, w: Float) {
        when (kindFor(code)) {
            Kind.CLEAR -> if (day) sun(c, cx, cy, s, w) else moon(c, cx, cy, s * 0.8f, w)
            Kind.PARTLY -> {
                val cloud = cloudPath(cx + s * 0.25f, cy + s * 0.3f, s * 0.75f)
                c.save()
                c.clipOutPath(cloud)
                if (day) sun(c, cx - s * 0.35f, cy - s * 0.3f, s * 0.6f, w) else moon(c, cx - s * 0.35f, cy - s * 0.3f, s * 0.5f, w)
                c.restore()
                c.drawPath(cloud, Neon.stroke(Neon.CYAN, w))
            }
            Kind.CLOUD -> c.drawPath(cloudPath(cx, cy, s), Neon.stroke(Neon.CYAN, w))
            Kind.FOG -> {
                val p = Neon.stroke(Neon.DIM, w)
                for (k in -1..1) c.drawLine(cx - s * (0.9f - 0.15f * (k + 1)), cy + k * s * 0.45f, cx + s * 0.9f, cy + k * s * 0.45f, p)
            }
            Kind.RAIN -> {
                c.drawPath(cloudPath(cx, cy - s * 0.25f, s * 0.85f), Neon.stroke(Neon.CYAN, w))
                val p = Neon.stroke(0xFF5AB4FF.toInt(), w)
                for (k in -1..1) c.drawLine(cx + k * s * 0.4f, cy + s * 0.55f, cx + k * s * 0.4f - s * 0.15f, cy + s * 0.95f, p)
            }
            Kind.SNOW -> {
                c.drawPath(cloudPath(cx, cy - s * 0.25f, s * 0.85f), Neon.stroke(Neon.CYAN, w))
                val p = Neon.fill(Neon.WHITE, 8f)
                for (k in -1..1) c.drawCircle(cx + k * s * 0.4f, cy + s * 0.75f, w * 1.1f, p)
            }
            Kind.STORM -> {
                c.drawPath(cloudPath(cx, cy - s * 0.25f, s * 0.85f), Neon.stroke(Neon.CYAN, w))
                val bolt = Path().apply {
                    moveTo(cx + s * 0.1f, cy + s * 0.35f); lineTo(cx - s * 0.2f, cy + s * 0.7f)
                    lineTo(cx + s * 0.1f, cy + s * 0.7f); lineTo(cx - s * 0.15f, cy + s * 1.05f)
                }
                c.drawPath(bolt, Neon.stroke(Neon.AMBER, w))
            }
        }
    }

    fun sun(c: Canvas, cx: Float, cy: Float, r: Float, w: Float) {
        val p = Neon.stroke(Neon.AMBER, w)
        c.drawCircle(cx, cy, r * 0.45f, p)
        for (i in 0 until 8) {
            val t = Math.toRadians(i * 45.0)
            c.drawLine(
                cx + (cos(t) * r * 0.7f).toFloat(), cy + (sin(t) * r * 0.7f).toFloat(),
                cx + (cos(t) * r).toFloat(), cy + (sin(t) * r).toFloat(), p
            )
        }
    }

    fun moon(c: Canvas, cx: Float, cy: Float, r: Float, w: Float) {
        val outer = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        val bite = Path().apply { addCircle(cx + r * 0.55f, cy - r * 0.3f, r * 0.85f, Path.Direction.CW) }
        outer.op(bite, Path.Op.DIFFERENCE)
        c.drawPath(outer, Neon.stroke(Neon.AMBER, w))
    }

    fun cloudPath(cx: Float, cy: Float, s: Float): Path {
        val p = Path().apply { addCircle(cx - s * 0.5f, cy + s * 0.15f, s * 0.42f, Path.Direction.CW) }
        p.op(Path().apply { addCircle(cx + s * 0.05f, cy - s * 0.15f, s * 0.55f, Path.Direction.CW) }, Path.Op.UNION)
        p.op(Path().apply { addCircle(cx + s * 0.55f, cy + s * 0.2f, s * 0.38f, Path.Direction.CW) }, Path.Op.UNION)
        p.op(Path().apply { addRoundRect(RectF(cx - s * 0.5f, cy + s * 0.15f, cx + s * 0.55f, cy + s * 0.58f), 0f, 0f, Path.Direction.CW) }, Path.Op.UNION)
        return p
    }
}

/** Small settings store shared by the setup screen and the wallpaper (same process). */
object Prefs {
    const val P_MUSIC = "music"
    const val P_WEATHER = "weather"
    const val P_AGENDA = "agenda"
    const val P_SYSTEM = "system"
    const val P_SKY = "sky"
    const val P_SCREEN = "screen"
    const val P_REMIND = "remind"
    val ALL = listOf(P_MUSIC, P_WEATHER, P_AGENDA, P_SYSTEM, P_SKY, P_SCREEN, P_REMIND)
    val NAMES = mapOf(
        P_MUSIC to "Música", P_WEATHER to "Reloj y tiempo", P_AGENDA to "Agenda",
        P_SYSTEM to "Sistema", P_SKY to "Cielo y luna",
        P_SCREEN to "Tiempo de pantalla", P_REMIND to "Recordatorios"
    )

    fun of(ctx: Context): SharedPreferences = ctx.getSharedPreferences("neon", Context.MODE_PRIVATE)

    /** All widget keys in the user's order (new ones appended at the end). */
    fun order(ctx: Context, prefix: String = ""): List<String> {
        val saved = (of(ctx).getString(prefix + "order", "") ?: "").split(",").filter { it in ALL }
        return (saved + ALL.filter { it !in saved }).distinct()
    }

    fun setOrder(ctx: Context, keys: List<String>, prefix: String = "") {
        of(ctx).edit().putString(prefix + "order", keys.joinToString(",")).apply()
    }

    fun isOn(ctx: Context, key: String, prefix: String = "") = of(ctx).getBoolean("${prefix}on_$key", true)

    /** Widgets to show, in order. */
    fun enabled(ctx: Context, prefix: String = ""): List<String> {
        val list = order(ctx, prefix).filter { isOn(ctx, it, prefix) }
        return list.ifEmpty { listOf(P_MUSIC) }
    }

    data class Place(val name: String, val lat: Double, val lon: Double)

    fun place(ctx: Context): Place? {
        val p = of(ctx)
        if (!p.contains("lat")) return null
        return Place(p.getString("place", "") ?: "", p.getFloat("lat", 0f).toDouble(), p.getFloat("lon", 0f).toDouble())
    }

    fun setPlace(ctx: Context, name: String, lat: Double, lon: Double) {
        of(ctx).edit().putString("place", name).putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).apply()
    }
}

/** Opens an activity from the wallpaper (allowed to start from the background where Android permits it). */
object Launch {
    fun activity(ctx: Context, intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            val pi = PendingIntent.getActivity(ctx, intent.hashCode(), intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val opts = if (Build.VERSION.SDK_INT >= 34) {
                ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                    .toBundle()
            } else null
            pi.send(ctx, 0, null, null, null, null, opts)
        } catch (_: Exception) {
            try { ctx.startActivity(intent) } catch (_: Exception) { }
        }
    }
}
