package com.alex.neonplaneta

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** What can be painted in the cat's room, and with what. Paints are linear reflectances, like the ones in the picture. */
object CatColours {
    class Paint3(val name: String, val c: FloatArray)
    class Coat(val name: String, val c: FloatArray, val mark: FloatArray, val iris: FloatArray, val dots: IntArray)

    /** The number a colour of one's own is kept under. */
    const val OWN = -1
    private val WALL = floatArrayOf(.1175f, .2525f, .2225f)
    private val FLOOR = floatArrayOf(.215f, .089f, .037f)
    private val SHELF = floatArrayOf(.240f, .110f, .045f)

    // the first of each is the one in the picture
    val walls = listOf(
        Paint3("Verde azulado", WALL), Paint3("Salvia", floatArrayOf(.190f, .300f, .160f)), Paint3("Azul", floatArrayOf(.130f, .215f, .370f)),
        Paint3("Azul noche", floatArrayOf(.045f, .065f, .130f)), Paint3("Lavanda", floatArrayOf(.330f, .270f, .430f)), Paint3("Rosa palo", floatArrayOf(.560f, .290f, .255f)),
        Paint3("Terracota", floatArrayOf(.440f, .175f, .095f)), Paint3("Mostaza", floatArrayOf(.560f, .340f, .090f)), Paint3("Crema", floatArrayOf(.660f, .520f, .330f)),
        Paint3("Gris", floatArrayOf(.300f, .300f, .295f)),
    )
    val floors = listOf(
        Paint3("Nogal", FLOOR), Paint3("Miel", floatArrayOf(.400f, .180f, .055f)), Paint3("Roble claro", floatArrayOf(.470f, .255f, .098f)), Paint3("Cerezo", floatArrayOf(.240f, .055f, .028f)),
        Paint3("Ceniza", floatArrayOf(.285f, .205f, .140f)), Paint3("Blanco", floatArrayOf(.670f, .500f, .335f)), Paint3("Ébano", floatArrayOf(.055f, .032f, .022f)),
    )
    /** In the order in which they were added: the number is what is remembered. */
    val coats = listOf(
        Coat("Naranja", floatArrayOf(.52f, .215f, .060f, .255f, .070f, .014f, .80f, .70f, .58f, .42f, .17f, .14f), floatArrayOf(1f, 1f, 0f, 0f), floatArrayOf(.42f, .36f, .05f), intArrayOf(0xFFE8964A.toInt(), 0xFFB4571C.toInt())),
        Coat("Gris atigrado", floatArrayOf(.200f, .205f, .215f, .030f, .029f, .031f, .70f, .66f, .60f, .30f, .15f, .13f), floatArrayOf(1f, 1f, 0f, 0f), floatArrayOf(.30f, .42f, .09f), intArrayOf(0xFFA6A8AE.toInt(), 0xFF46464A.toInt())),
        Coat("Blanco y negro", floatArrayOf(.018f, .016f, .016f, .010f, .009f, .009f, .80f, .76f, .70f, .40f, .18f, .16f), floatArrayOf(0f, 1.2f, 0f, 0f), floatArrayOf(.34f, .46f, .10f), intArrayOf(0xFF2B2828.toInt(), 0xFFF1ECE3.toInt())),
        Coat("Negro", floatArrayOf(.020f, .016f, .014f, .010f, .008f, .008f, .020f, .016f, .014f, .10f, .05f, .05f), floatArrayOf(0f, 0f, 0f, 0f), floatArrayOf(.60f, .42f, .04f), intArrayOf(0xFF2B2726.toInt(), 0xFF2B2726.toInt())),
        Coat("Marrón atigrado", floatArrayOf(.165f, .092f, .044f, .026f, .015f, .010f, .66f, .56f, .44f, .30f, .13f, .10f), floatArrayOf(1f, .55f, 0f, 0f), floatArrayOf(.40f, .40f, .07f), intArrayOf(0xFF9A7448.toInt(), 0xFF41301F.toInt())),
        Coat("Crema", floatArrayOf(.62f, .40f, .215f, .44f, .23f, .10f, .84f, .78f, .68f, .62f, .30f, .25f), floatArrayOf(.85f, 1f, 0f, 0f), floatArrayOf(.50f, .34f, .05f), intArrayOf(0xFFF0D2A8.toInt(), 0xFFD9A56C.toInt())),
        Coat("Siamés", floatArrayOf(.68f, .55f, .41f, .050f, .030f, .022f, .74f, .64f, .50f, .12f, .06f, .05f), floatArrayOf(0f, 0f, 1f, 0f), floatArrayOf(.10f, .30f, .62f), intArrayOf(0xFFEEDFC8.toInt(), 0xFF513A2E.toInt())),
        Coat("Gris azulado", floatArrayOf(.112f, .128f, .155f, .08f, .09f, .11f, .16f, .18f, .21f, .16f, .11f, .12f), floatArrayOf(0f, 0f, 0f, 0f), floatArrayOf(.26f, .48f, .10f), intArrayOf(0xFF7E8794.toInt(), 0xFF7E8794.toInt())),
        Coat("Blanco", floatArrayOf(.76f, .73f, .68f, .60f, .56f, .50f, .84f, .82f, .78f, .66f, .32f, .28f), floatArrayOf(0f, 1f, 0f, 0f), floatArrayOf(.16f, .40f, .52f), intArrayOf(0xFFF6F2EA.toInt(), 0xFFF6F2EA.toInt())),
        Coat("Tricolor", floatArrayOf(.78f, .74f, .67f, .3f, .2f, .1f, .82f, .78f, .71f, .62f, .28f, .24f), floatArrayOf(0f, 1f, 0f, 1f), floatArrayOf(.44f, .38f, .06f), intArrayOf(0xFFF4EFE6.toInt(), 0xFFE0924A.toInt(), 0xFF2E2A28.toInt())),
    )
    /** How they are shown: browns and oranges first. */
    val coatOrder = listOf(0, 4, 5, 1, 7, 6, 9, 2, 3, 8)

    private fun lin(v: Int) = (v / 255f).let { if (it <= 0.04045f) it / 12.92f else ((it + 0.055f) / 1.055f).pow(2.4f) }
    private fun srgb(v: Float) = v.coerceIn(0f, 1f).let { ((if (it <= 0.0031308f) it * 12.92f else 1.055f * it.pow(1 / 2.4f) - 0.055f) * 255f).roundToInt() }
    /** As it looks on the wall, in full light. */
    fun shown(c: FloatArray) = Color.rgb(srgb(c[0] * 1.2f), srgb(c[1] * 1.2f), srgb(c[2] * 1.2f))

    private fun paint(p: SharedPreferences, key: String, list: List<Paint3>): FloatArray {
        val i = p.getInt(key, 0)
        if (i != OWN) return list[i.coerceIn(0, list.size - 1)].c
        val own = p.getInt(key + "_own", shown(list[0].c))
        // no paint is quite black, nor quite white
        return floatArrayOf(Color.red(own), Color.green(own), Color.blue(own)).map { (lin(it.toInt()) / 1.2f).coerceIn(0.02f, 0.72f) }.toFloatArray()
    }
    private fun over(c: FloatArray, base: FloatArray) = FloatArray(3) { c[it] / base[it] }
    /** By how much to multiply what is in the picture. */
    fun wall(p: SharedPreferences) = over(paint(p, "cat_wall", walls), WALL)
    fun floor(p: SharedPreferences) = over(paint(p, "cat_floor", floors), FLOOR)
    fun shelf(p: SharedPreferences) = if (p.getBoolean("cat_match", false)) over(paint(p, "cat_floor", floors), SHELF).let { r -> if (p.getInt("cat_floor", 0) == 0) floatArrayOf(1f, 1f, 1f) else r } else floatArrayOf(1f, 1f, 1f)
    fun coat(p: SharedPreferences) = p.getInt("cat_coat", 0).coerceIn(0, coats.size - 1)

    /** A small picture of the room as it is going to look. */
    class Preview(ctx: Context) {
        private val bare: Bitmap = BitmapFactory.decodeResource(ctx.resources, R.drawable.cat_bare, BitmapFactory.Options().apply { inScaled = false })
        private val cats: Bitmap = BitmapFactory.decodeResource(ctx.resources, R.drawable.cat_coats, BitmapFactory.Options().apply { inScaled = false })
        private val w = bare.width; private val h = bare.height
        private val mask = IntArray(w * h).also { m ->
            // like the mask of the scene, but with the rug and the ball left out
            BitmapFactory.decodeResource(ctx.resources, R.drawable.cat_paint, BitmapFactory.Options().apply { inScaled = false }).getPixels(m, 0, w, 0, 0, w, h)
        }
        private val src = IntArray(w * h).also { bare.getPixels(it, 0, w, 0, 0, w, h) }
        private val toLin = FloatArray(256) { lin(it) }
        private val toS = IntArray(4097) { srgb(it / 4096f) }

        fun draw(p: SharedPreferences): Bitmap {
            val wa = wall(p); val fl = floor(p); val sh = shelf(p); val out = IntArray(w * h)
            for (i in out.indices) {
                val m = mask[i]; val r = (m shr 16 and 255) / 255f; val g = (m shr 8 and 255) / 255f; val b = (m and 255) / 255f
                val kw = r * (1 - g); val kf = g * (1 - r); val c = src[i]
                fun ch(s: Int, k: Int) = toS[(toLin[c shr s and 255] * (1 + (wa[k] - 1) * kw) * (1 + (fl[k] - 1) * kf) * (1 + (sh[k] - 1) * b) * 4096f).toInt().coerceIn(0, 4096)]
                out[i] = 0xFF000000.toInt() or (ch(16, 0) shl 16) or (ch(8, 1) shl 8) or ch(0, 2)
            }
            val res = Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true)
            val cw = cats.width / coats.size; val k = coat(p); val q = Canvas(res)
            q.drawBitmap(cats, Rect(k * cw, 0, (k + 1) * cw, cats.height), Rect(CAT_X, CAT_Y, CAT_X + cw, CAT_Y + cats.height), null)
            return res
        }
    }
    /** Where the strip of cats goes on the small picture. */
    private const val CAT_X = 64; private const val CAT_Y = 304

    /** A dab of colour to choose: plain, or with the marks of a coat. */
    class Dab(ctx: Context, private val colours: IntArray, private val kind: Int, private val ring: Int, private val line: Int) : View(ctx) {
        var on = false; set(v) { field = v; isSelected = v; invalidate() }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val clip = Path(); private val box = RectF()
        override fun onDraw(c: Canvas) {
            val cx = width / 2f; val cy = height / 2f; val r = min(cx, cy); val d = resources.displayMetrics.density; val s = r - 6 * d
            p.style = Paint.Style.FILL
            clip.reset(); clip.addCircle(cx, cy, s, Path.Direction.CW)
            c.save(); c.clipPath(clip)
            c.drawColor(colours[0])
            when (kind) {
                STRIPES -> { p.color = colours[1]; for (i in -1..1) { box.set(cx + i * s * 0.62f - s * 0.13f, cy - s, cx + i * s * 0.62f + s * 0.13f, cy + s * 0.55f); c.save(); c.rotate(12f, cx, cy); c.drawRoundRect(box, s * 0.13f, s * 0.13f, p); c.restore() } }
                HALF -> { p.color = colours[1]; c.drawRect(cx - s, cy + s * 0.18f, cx + s, cy + s, p) }
                POINTS -> { p.color = colours[1]; c.drawCircle(cx, cy + s * 0.35f, s * 0.55f, p) }
                PATCHES -> { p.color = colours[1]; c.drawCircle(cx - s * 0.45f, cy - s * 0.35f, s * 0.62f, p); p.color = colours[2]; c.drawCircle(cx + s * 0.55f, cy + s * 0.40f, s * 0.55f, p) }
                PLUS -> { p.shader = android.graphics.SweepGradient(cx, cy, intArrayOf(0xFFE05A4A.toInt(), 0xFFE8B84A.toInt(), 0xFF6FB36A.toInt(), 0xFF4A92C8.toInt(), 0xFF9A6CC0.toInt(), 0xFFE05A4A.toInt()), null); c.drawCircle(cx, cy, s, p); p.shader = null }
            }
            c.restore()
            p.style = Paint.Style.STROKE; p.color = line; p.strokeWidth = d; c.drawCircle(cx, cy, s, p)
            if (on) { p.color = ring; p.strokeWidth = 2.5f * d; c.drawCircle(cx, cy, r - 2 * d, p) }
        }
        companion object { const val PLAIN = 0; const val STRIPES = 1; const val HALF = 2; const val POINTS = 3; const val PATCHES = 4; const val PLUS = 5 }
    }
    fun kind(i: Int) = when (i) { 0, 1, 4, 5 -> Dab.STRIPES; 2 -> Dab.HALF; 6 -> Dab.POINTS; 9 -> Dab.PATCHES; else -> Dab.PLAIN }
}
