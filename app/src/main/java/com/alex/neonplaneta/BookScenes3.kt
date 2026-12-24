package com.alex.neonplaneta

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val PIF = PI.toFloat()
private fun k(v: Long) = v.toInt()

/** The great tree: what there is to do hangs from its branches. */
class RemindPop(val items: List<Item>, val total: Int) : PopUp(Set) {
    class Item(val text: String, val due: String, val late: Boolean)
    companion object {
        const val ROWS = 5
        /** Row [i]: left edge and baseline on the page. */
        fun rowX(i: Int) = if (i < 3) -905f else 95f
        fun rowY(i: Int) = 372f + (i % 3) * 168f
        val COLOURS = intArrayOf(0xFFE7685A.toInt(), 0xFF4C9FB0.toInt(), 0xFFEFB23F.toInt(), 0xFF8C6BAA.toInt(), 0xFF6E9A55.toInt())
        private val TX = floatArrayOf(-0.72f, -0.33f, 0.33f, 0.72f); private val TY = floatArrayOf(0.06f, -0.02f, -0.02f, 0.06f); private val TZ = floatArrayOf(0.84f, 0.80f, 0.78f, 0.86f)
    }
    object Set : Spread("pendiente") {
        val sky = art(1.84f, 1.38f, den = 440f); val hills = art(1.86f, 0.44f, den = 480f)
        val trunk = art(side(0.17f, 6), 0.72f, den = 560f); val root = art(0.62f, 0.16f, den = 480f); val bough = art(1.10f, 0.52f, den = 480f)
        val leaves = List(3) { art(0.52f, 0.52f, -0.26f, 500f) }
        val front = art(0.24f, 0.32f, den = 640f); val side = art(0.20f, 0.20f, den = 520f); val roof = art(0.25f, 0.20f, den = 520f); val deck = art(0.38f, 0.06f, den = 480f); val deckTop = art(0.38f, 0.32f, den = 320f); val ladder = art(0.12f, 0.46f, den = 560f)
        val tag = List(4) { art(0.29f, 0.46f, -0.46f, 640f) }
        val swing = art(0.24f, 0.50f, -0.50f, 560f); val fence = art(0.40f, 0.14f, den = 480f); val flowers = List(2) { art(0.36f, 0.20f, den = 520f) }; val shroom = art(0.16f, 0.16f, den = 520f)
        val fly = art(0.13f, 0.12f, -0.06f, 560f); val fly2 = art(0.13f, 0.12f, -0.06f, 560f)
        val letters = art(1.56f, 0.27f, den = 560f)
        init {
            vee(sky, 0.58f, 0.12f); vee(hills, 0.50f, 0.12f)
            val y = 0.30f; val t = group(tall = 1.2f); ring(trunk, 0f, y, 0f, 0.17f, 0.085f, 0.715f, 6, t, PIF / 6); slices(root, 0f, y, 0f, 2, 0.35f, t); slices(bough, 0f, y, 0.48f, 2, 0.12f, t)
            for ((i, q) in listOf(floatArrayOf(0f, 0.36f, 1.34f), floatArrayOf(-0.32f, 0.34f, 1.20f), floatArrayOf(0.33f, 0.36f, 1.18f), floatArrayOf(-0.60f, 0.27f, 1.02f), floatArrayOf(0.61f, 0.28f, 1.02f), floatArrayOf(-0.16f, 0.16f, 1.12f), floatArrayOf(0.17f, 0.17f, 1.10f), floatArrayOf(-0.40f, 0.12f, 0.96f), floatArrayOf(0.42f, 0.12f, 0.95f)).withIndex())
                slices(leaves[i % 3], q[0], q[1], q[2], 3, 0.2f + i * 0.5f, group(SWAY, tall = 1.2f) { ax = q[0]; ay = q[1]; amp = 0.10f })
            // the house up in the branches
            val h = group(tall = 0.8f); block(deck, deck, deckTop, 0.0f, 0.10f, 0.38f, 0.30f, 0.045f, z = 0.44f, g = h); house(front, side, roof, 0.0f, 0.12f, 0.24f, 0.20f, 0.20f, 0.12f, z = 0.485f, g = h); stand(ladder, 0.12f, -0.055f, g = h)
            for (i in 0..3) stand(tag[i], TX[i], TY[i], TZ[i], g = group(SWING, tall = 0.5f)).also { it.whole = true; it.pinX = 0f; it.pinZ = 0f }
            stand(swing, -0.54f, 0.24f, 0.62f, 0.5f, group(SWING, tall = 0.6f) { amp = 1.6f }).also { it.both = true; it.whole = true; it.pinX = 0f; it.pinZ = 0f }
            for (q in intArrayOf(-1, 1)) { stand(fence, q * 0.74f, 0.30f, turn = q * -0.35f).both = true; stand(flowers[(q + 1) / 2], q * 0.62f, -0.10f, turn = q * 0.2f); stand(flowers[(1 - q) / 2], q * 0.84f, 0.02f, turn = q * -0.2f) }
            slices(shroom, -0.27f, 0.02f, 0f, 2, 0.5f); slices(shroom, 0.38f, 0.16f, 0f, 2, 0.2f)
            for ((i, q) in listOf(v(-0.52f, -0.06f, 0.44f), v(0.50f, -0.08f, 0.38f), v(0.86f, 0.10f, 1.26f)).withIndex()) for (w in intArrayOf(-1, 1)) stand(if (i == 1) fly2 else fly, q[0], q[1], q[2], w * 0.45f, group(BOB) { ax = q[0]; ay = q[1]; late = 0.2f; amp = 2.2f; spin = 0f }).also { it.both = true; it.whole = true }
            vee(letters, -0.205f, -0.05f)
            done()
        }
    }
    override fun page(p: Paper) {
        ground(p, k(0xFFA4CB7E), k(0xFF8ABA66)); val r = Random(4); for (q in 0..70) p.flat(p.circle(-980f + r.nextFloat() * 1960f, -680f + r.nextFloat() * 1500f, 9f), listOf(k(0xFFF6D66B), k(0xFFF8F3E4), k(0xFFEE8C7A))[q % 3])
        val ink = k(0xFF3C7D6B); p.panels(ink)
        if (items.isEmpty()) { p.text("Nada por hacer", -500f, 500f, Paper.title, 112f, ink, C, 820f); p.text("Disfruta del jardín", -500f, 640f, Paper.medium, 80f, Paper.SOFT, C, 820f) }
        items.take(ROWS).forEachIndexed { i, q ->
            val x = rowX(i); val y = rowY(i); p.line(p.box(x + 4f, y - 62f, x + 72f, y + 22f, 14f), 12f, COLOURS[i])
            p.text(q.text, x + 100f, y + if (q.due.isEmpty()) 12f else -16f, Paper.bold, 70f, room = 715f, least = 54f)
            if (q.due.isNotEmpty()) p.text(q.due, x + 100f, y + 48f, Paper.medium, 48f, if (q.late) Paper.RED else Paper.SOFT, room = 715f)
        }
        val by = if (items.size > 3) 704f else 565f; p.flat(p.box(230f, by - 66f, 770f, by + 66f, 46f), ink); p.text(if (total > ROWS) "+ Añadir (${total - ROWS} más)" else "+ Añadir", 500f, by + 26f, Paper.title, 72f, Paper.CREAM, C, 480f, 44f)
    }
    override fun cut(p: Paper, a: Art) {
        val s = Set; val bark = k(0xFF8A5B3E); val wood = k(0xFFCF9A5E)
        when (a) {
            s.sky -> { p.fan(915f, 1365f, k(0xFF8ECFC4), k(0xFFA9DDD0), k(0xFFFFF3D2)); for ((x, y, w) in listOf(Triple(-560f, -640f, 150f), Triple(600f, -560f, 130f))) p.glue(p.cloud(x, y, w), Color.WHITE) }
            s.hills -> { p.glue(p.hills(-930f, 930f) { 320f + 80f * sin(it * 0.0044f + 2f) }, k(0xFF9CCBB0)); p.glue(p.hills(-930f, 930f) { 200f + 60f * sin(it * 0.0056f + 0.3f) }, k(0xFF8ABF7E)); for (x in floatArrayOf(-820f, -700f, 720f, 840f)) p.pine(x, -170f, 190f, k(0xFF4D8262)) }
            s.trunk -> { val w = a.w * 500f; val b = p.path { moveTo(-w - 2f, 10f); lineTo(-w * 0.5f - 2f, -722f); lineTo(w * 0.5f + 2f, -722f); lineTo(w + 2f, 10f); close() }; p.flat(b, bark); val r = Random(3); for (i in 0..13) { val x = (r.nextFloat() - 0.5f) * 1.5f * w; val y = -r.nextFloat() * 620f; p.line(p.path { moveTo(x, y); quadTo(x + 9f, y - 40f, x * 0.92f, y - 90f) }, 6f, Paper.tone(bark, if (i % 2 == 0) 0.78f else 1.18f), true) } }
            s.root -> p.glue(p.path { moveTo(-300f, 12f); quadTo(-190f, -20f, -150f, -150f); lineTo(150f, -150f); quadTo(190f, -20f, 300f, 12f); close() }, Paper.tone(bark, 0.94f))
            s.bough -> for ((x, y, w) in listOf(Triple(-520f, -420f, 34f), Triple(500f, -440f, 34f), Triple(-300f, -500f, 26f), Triple(290f, -500f, 26f))) p.glue(p.path { moveTo(-w * 1.6f, 0f); quadTo(x * 0.35f, y * 0.35f, x - 8f, y); lineTo(x + 8f, y + 10f); quadTo(x * 0.45f, y * 0.25f, w * 1.6f, 0f); close() }, bark, 0.7f)
            in s.leaves -> { val i = s.leaves.indexOf(a); val c = listOf(k(0xFF5FA04E), k(0xFF7DB455), k(0xFF4B8F5A))[i]
                fun puff(r: Float, n: Int) = p.path { addCircle(0f, 0f, r * 0.86f, Path.Direction.CW); for (q in 0 until n) { val t = q * 2 * PIF / n; addCircle(cos(t) * r * 0.80f, sin(t) * r * 0.80f, r * 0.21f, Path.Direction.CW) } }
                p.glue(puff(250f, 14), c); p.glue(puff(182f, 12), Paper.tone(c, 1.14f), 0.8f); p.glue(puff(108f, 9), Paper.tone(c, 1.28f), 0.7f); val r = Random(i + 2); for (q in 0..6) { val t = r.nextFloat() * 6.28f; val d = 70f + r.nextFloat() * 130f; if (i != 1 || q < 3) p.glue(p.circle(cos(t) * d, sin(t) * d, 15f), if (i == 1) k(0xFFFFF1C4) else k(0xFFE8604C), 0.5f) } }
            s.front -> { p.flat(p.poly(-120f, 10f, -120f, -200f, 0f, -320f, 120f, -200f, 120f, 10f), wood); for (q in 0..5) p.line(-120f, -q * 40f - 14f, 120f, -q * 40f - 14f, 4f, Paper.tone(wood, 0.8f)); p.window(-58f, -86f, 56f, 62f, true); p.glue(p.box(22f, -136f, 90f, 10f, 30f), k(0xFFC2402F), 0.6f); p.flat(p.circle(76f, -56f, 6f), k(0xFFF6D27A)); p.glue(p.circle(0f, -226f, 26f), k(0xFFFFF8EA), 0.5f); p.flat(p.circle(0f, -226f, 18f), k(0xFFFFC95A)) }
            s.side -> { p.flat(p.box(-100f, -200f, 100f, 10f), wood); for (q in 0..5) p.line(-100f, -q * 40f - 14f, 100f, -q * 40f - 14f, 4f, Paper.tone(wood, 0.8f)); p.window(0f, -78f, 56f, 62f, true) }
            s.roof -> { p.flat(p.box(-130f, -205f, 130f, 4f), k(0xFFC2503B)); p.tiles(-130f, -205f, 130f, 0f, k(0xFFC2503B), 28f) }
            s.deck -> { p.flat(p.box(-190f, -46f, 190f, 14f), Paper.tone(bark, 1.12f)); p.line(-190f, -22f, 190f, -22f, 4f, bark) }; s.deckTop -> { p.flat(p.box(-190f, -320f, 190f, 4f), Paper.tone(wood, 0.92f)); for (q in -4..4) p.line(q * 42f, -320f, q * 42f, 0f, 4f, Paper.tone(wood, 0.72f)) }
            s.ladder -> { for (q in intArrayOf(-1, 1)) p.line(q * 38f, 10f, q * 38f, -448f, 14f, bark); for (q in 0..7) p.line(-38f, -30f - q * 54f, 38f, -30f - q * 54f, 11f, Paper.tone(bark, 1.2f)) }
            in s.tag -> { val i = s.tag.indexOf(a); p.line(0f, 0f, 0f, 90f, 5f, k(0xFFF3EFE6)); val q = items.getOrNull(i); val col = COLOURS[i]
                if (q == null) p.glue(p.path { moveTo(0f, 80f); cubicTo(70f, 110f, 78f, 200f, 0f, 236f); cubicTo(-78f, 200f, -70f, 110f, 0f, 80f); close() }, k(0xFFE8604C)) else {
                    p.glue(p.path { moveTo(-60f, 76f); lineTo(60f, 76f); lineTo(134f, 138f); lineTo(134f, 446f); lineTo(-134f, 446f); lineTo(-134f, 138f); close() }, Paper.mix(col, k(0xFFFFFBF0), 0.40f)); p.line(p.path { moveTo(-54f, 90f); lineTo(54f, 90f); lineTo(120f, 145f); lineTo(120f, 432f); lineTo(-120f, 432f); lineTo(-120f, 145f); close() }, 5f, col); p.flat(p.circle(0f, 112f, 14f), Paper.tone(col, 0.6f))
                    val pen = p.pen(Paper.title, 66f); val o = ArrayList<String>(); var cur = ""
                    for (w in q.text.split(' ').filter { it.isNotEmpty() }) { val t = if (cur.isEmpty()) w else "$cur $w"; if (pen.measureText(t) <= 222f) cur = t else { if (cur.isNotEmpty()) o.add(cur); cur = w }; if (o.size == 3) break }; if (cur.isNotEmpty() && o.size < 3) o.add(cur)
                    val y0 = 300f - (o.size - 1) * 39f + 20f; o.take(3).forEachIndexed { n, l -> p.text(l, 0f, y0 + n * 78f, Paper.title, 66f, Paper.INK, C, 226f, 40f, 1.05f) } } }
            s.swing -> { for (q in intArrayOf(-1, 1)) p.line(q * 78f, 0f, q * 78f, 440f, 7f, k(0xFFE9D7B0)); p.glue(p.box(-104f, 432f, 104f, 466f, 8f), k(0xFFC2402F)) }
            s.fence -> { for (q in -3..3) p.glue(p.path { val x = q * 56f; moveTo(x - 15f, 12f); lineTo(x - 15f, -104f); lineTo(x, -128f); lineTo(x + 15f, -104f); lineTo(x + 15f, 12f); close() }, Color.WHITE, 0.6f); for (y in floatArrayOf(-34f, -80f)) p.glue(p.box(-196f, y - 9f, 196f, y + 9f, 4f), k(0xFFF3EDE0), 0.5f) }
            in s.flowers -> { val z = s.flowers.indexOf(a); for (q in 0..6) { val x = -150f + q * 50f; val h = 90f + (q * 37 + z * 20) % 70; p.line(x, 10f, x + 6f, -h, 8f, k(0xFF4F8A45)); p.glue(p.path { for (m in 0..4) { val t = m * 1.2566f; addCircle(x + 6f + cos(t) * 19f, -h + sin(t) * 19f, 15f, Path.Direction.CW) } }, COLOURS[(q + z) % 5], 0.6f); p.flat(p.circle(x + 6f, -h, 11f), k(0xFFFFF0B5)) }; p.bush(-160f, 320f, k(0xFF5E9A4C), 3 + z) }
            s.shroom -> { p.glue(p.path { moveTo(-24f, 12f); lineTo(-18f, -80f); lineTo(18f, -80f); lineTo(24f, 12f); close() }, k(0xFFFFF3DC), 0.6f); p.glue(p.path { addArc(RectF(-76f, -152f, 76f, -8f), 180f, 180f); close() }, k(0xFFD9432F)); for ((x, y) in listOf(-36f to -104f, 8f to -124f, 42f to -98f)) p.flat(p.circle(x, y, 11f), Color.WHITE) }
            s.fly, s.fly2 -> { val c = if (a === s.fly) k(0xFFF2A03C) else k(0xFF6A8FD8); for (q in intArrayOf(-1, 1)) { p.glue(p.path { addOval(RectF(min(0f, q * 56f), -52f, max(0f, q * 56f), 6f), Path.Direction.CW) }, c, 0.5f); p.glue(p.path { addOval(RectF(min(0f, q * 40f), 0f, max(0f, q * 40f), 46f), Path.Direction.CW) }, Paper.tone(c, 1.25f), 0.5f) }; p.line(0f, -34f, 0f, 30f, 9f, Paper.INK) }
            s.letters -> word(p, if (total == 0) "Todo hecho" else if (total == 1) "1 pendiente" else "$total pendientes", k(0xFF3C7D6B), 1480f, 236f)
        }
    }
}

/** Words that stand at the front of the scene. */
internal fun word(p: Paper, t: String, col: Int, room: Float, size: Float) { val w0 = p.pen(Paper.title, size).measureText(t); val z = min(size, size * room / w0); val w = w0 * z / size; p.flat(p.box(-w / 2 - 20f, -36f, w / 2 + 20f, 20f, 24f), Paper.CREAM); p.letters(t, 0f, -44f, z, col, 38f, 1.02f) }

/** Tonight's moon with the planets going round it, over an observatory and a rocket about to leave. */
class SkyPop(val phase: Double, val name: String, val lit: Int, val south: Boolean, val sun: Pair<String, String>, val moon: Pair<String, String>) : PopUp(Set) {
    object Set : Spread("cielo") {
        val sky = art(1.84f, 1.40f, den = 470f); val hills = art(1.86f, 0.46f, den = 500f)
        val moon = art(0.80f, 0.80f, -0.40f, 640f); val halo = art(1.04f, 1.04f, -0.52f, 420f); val post = art(0.10f, 0.72f, den = 420f)
        val world = List(4) { art(0.26f, 0.26f, -0.13f, 560f) }; val band = art(0.44f, 0.44f, -0.22f, 480f)
        val wall = art(side(0.15f, 8), 0.22f, den = 560f); val dome0 = art(side(0.165f, 8), 0.125f, den = 520f); val dome1 = art(side(0.115f, 8), 0.125f, den = 520f); val tube = art(0.34f, 0.10f, -0.05f, 560f); val door = art(0.12f, 0.17f, den = 520f)
        val rocket = art(0.30f, 0.62f, den = 620f); val smoke = art(0.50f, 0.18f, den = 520f); val gantry = art(0.18f, 0.60f, den = 520f)
        val pine = art(0.18f, 0.34f, den = 480f); val tent = art(0.28f, 0.19f, den = 480f); val crew = art(0.26f, 0.20f, den = 560f); val stars = art(0.40f, 0.60f, -0.60f, 480f)
        val letters = art(1.60f, 0.27f, den = 560f)
        const val MY = 0.32f
        init {
            vee(sky, 0.58f, 0.12f); vee(hills, 0.50f, 0.12f)
            stand(post, 0f, MY + 0.02f, g = group(tall = 1f)).whole = true
            stand(halo, 0f, MY + 0.05f, 1.02f, g = group(TURN) { spin = -0.05f }).also { it.whole = true; it.pinX = 0f; it.pinZ = 0f }
            stand(moon, 0f, MY, 1.02f, g = group(tall = 1f)).whole = true
            // each planet on its own ring
            for ((i, q) in listOf(floatArrayOf(0.58f, 0.20f, 0.92f, 0.3f, 1.0f), floatArrayOf(0.74f, 0.13f, 1.12f, 2.6f, 1.35f), floatArrayOf(0.66f, 0.16f, 0.72f, 4.4f, 1.0f), floatArrayOf(0.80f, 0.10f, 1.34f, 5.6f, 0.8f)).withIndex()) {
                val g = group(SPIN, tall = 1f) { ay = MY; spin = q[1]; phase = q[3]; late = 0.25f }
                slices(world[i], q[0], MY, q[2], 3, i * 0.7f, g); if (i == 1) flat(band, q[0], MY, q[2], g).also { it.whole = true; it.both = true; it.o[1] = MY }
            }
            val g = group(tall = 0.4f); val x = -0.62f; val y = 0.10f; ring(wall, x, y, 0f, 0.15f, 0.15f, 0.22f, 8, g, PIF / 8); ring(dome0, x, y, 0.21f, 0.165f, 0.115f, 0.115f, 8, g, PIF / 8); ring(dome1, x, y, 0.325f, 0.115f, 0.0f, 0.05f, 8, g, PIF / 8); stand(door, x, y - 0.152f, g = g)
            stand(tube, x + 0.10f, y - 0.06f, 0.36f, -0.35f, group(tall = 0.3f)).also { it.both = true; it.whole = true; it.d[2] = 0f }
            stand(gantry, 0.80f, 0.14f, g = group(tall = 0.6f)).both = true; slices(rocket, 0.60f, 0.10f, 0.07f, 2, 0.35f, group(BOB, tall = 0.6f) { ax = 0.60f; ay = 0.10f; spin = 0.10f; late = 0.05f; amp = 0.6f })
            stand(smoke, 0.60f, 0.13f, g = group(DRIFT) { amp = 0.3f }); stand(smoke, 0.63f, 0.015f, g = group(DRIFT) { amp = 0.3f })
            for (q in intArrayOf(-1, 1)) stand(stars, q * 0.72f, 0.22f, 1.42f, g = group(SWING, tall = 0.7f)).also { it.whole = true; it.pinX = 0f; it.pinZ = 0f }
            for ((a, b) in listOf(-0.88f to 0.26f, -0.40f to 0.24f, -0.88f to -0.04f, 0.36f to 0.22f, 0.90f to 0.0f, -0.36f to -0.02f)) slices(pine, a, b, 0f, 2, 0.4f + a)
            stand(tent, 0.17f, 0.04f, turn = -0.1f); stand(crew, -0.10f, -0.05f); vee(letters, -0.205f, -0.05f)
            done()
        }
    }
    override fun page(p: Paper) {
        ground(p, k(0xFF2F4B70), k(0xFF35596E)); val r = Random(2); for (q in 0..90) p.flat(p.circle(-980f + r.nextFloat() * 1960f, -690f + r.nextFloat() * 1520f, 4f + r.nextFloat() * 6f), k(0xFFB9CDE4))
        val ink = k(0xFF3A4F86); p.panels(ink)
        for ((i, q) in listOf(Triple("Luna", moon.first, moon.second), Triple("Sol", sun.first, sun.second)).withIndex()) {
            val x = if (i == 0) -905f else 95f; p.icon(Icons.Kind.CLEAR, i == 1, x + 78f, 380f, if (i == 1) 88f else 116f); p.text(q.first, x + 180f, 420f, Paper.title, 98f, if (i == 1) k(0xFFD07A24) else ink)
            if (i == 0) p.text("$lit % de luz", x + 810f, 418f, Paper.bold, 62f, Paper.SOFT, R, 345f)
            p.line(x, 510f, x + 812f, 510f, 4f, ink)
            for ((n, w) in listOf("sale" to q.second, "se pone" to q.third).withIndex()) { val c = x + 205f + n * 400f; p.text(w.first, c, 598f, Paper.medium, 62f, Paper.SOFT, C); p.text(w.second, c, 738f, Paper.title, 118f, if (n == 0) Paper.RED else ink, C, 380f) }
        }
    }
    override fun cut(p: Paper, a: Art) {
        val s = Set; val gold = k(0xFFEBC165)
        when (a) {
            s.sky -> { p.fan(915f, 1385f, k(0xFF26316A), k(0xFF313E80), k(0xFFD9A94E)); val r = Random(9); for (i in 0..46) { val t = r.nextFloat() * PIF; val q = 0.36f + r.nextFloat() * 0.44f; p.glue(p.star(cos(t) * 915f * q, -200f - sin(t) * 1160f * q, 9f + r.nextFloat() * 20f), k(0xFFFFE9A8), 0.4f) }
                for (l in listOf(floatArrayOf(-640f, -420f, -560f, -560f, -600f, -700f, -480f, -800f), floatArrayOf(600f, -400f, 560f, -560f, 660f, -640f, 520f, -780f))) { p.line(p.path { moveTo(l[0], l[1]); for (q in 2 until l.size step 2) lineTo(l[q], l[q + 1]) }, 5f, k(0xFF8FA0E0)); for (q in l.indices step 2) p.glue(p.star(l[q], l[q + 1], 22f), Color.WHITE, 0.4f) } }
            s.hills -> { p.glue(p.path { moveTo(-930f, 20f); var x = -930f; var i = 0; while (x < 930f) { lineTo(x, -200f - (i * 61 % 70)); x += 120f; lineTo(min(x, 930f), -330f - (i * 83 % 110)); x += 120f; i++ }; lineTo(930f, -230f); lineTo(930f, 20f); close() }, k(0xFF4C5F9C)); p.glue(p.hills(-930f, 930f) { 170f + 50f * sin(it * 0.006f) }, k(0xFF2F5C6B)) }
            s.post -> p.line(0f, 10f, 0f, -700f, 16f, gold)
            s.halo -> { val b = p.circle(0f, 0f, 512f); b.op(p.circle(0f, 0f, 488f), Path.Op.DIFFERENCE); p.glue(b, gold, 0.6f); for (i in 0 until 12) { val t = i * PIF / 6; p.glue(if (i % 3 == 0) p.star(cos(t) * 478f, sin(t) * 478f, 38f) else p.circle(cos(t) * 482f, sin(t) * 482f, 17f), if (i % 3 == 0) k(0xFFFFE9A8) else gold, 0.6f) } }
            s.moon -> { p.glue(p.circle(0f, 0f, 392f), k(0xFF3A4576)); p.moon(0f, 0f, 366f, phase, south) }
            in s.world -> { val i = s.world.indexOf(a); val c = listOf(k(0xFFD9603F), k(0xFFE8BE78), k(0xFF4C9FC8), k(0xFF8FC6A0))[i]; val r = floatArrayOf(92f, 118f, 104f, 72f)[i]; val b = p.circle(0f, 0f, r); p.glue(b, c); p.c.save(); p.c.clipPath(b)
                when (i) { 1 -> for (q in -2..2) p.flat(p.box(-130f, q * 46f - 10f, 130f, q * 46f + 12f), Paper.tone(c, if (q % 2 == 0) 0.84f else 1.3f)); 2 -> { p.flat(p.path { moveTo(-110f, -20f); quadTo(-40f, -80f, 10f, -30f); quadTo(0f, 20f, -50f, 30f); close() }, k(0xFF6DB36A)); p.flat(p.circle(56f, 48f, 34f), k(0xFF6DB36A)) } else -> for ((x, y, q) in listOf(Triple(-30f, -26f, 20f), Triple(30f, 14f, 26f), Triple(-20f, 44f, 13f))) p.flat(p.circle(x, y, q), Paper.tone(c, 0.8f)) }; p.c.restore() }
            s.band -> { val b = p.circle(0f, 0f, 214f); b.op(p.circle(0f, 0f, 146f), Path.Op.DIFFERENCE); p.glue(b, k(0xFFF3DDA6)); p.line(p.circle(0f, 0f, 182f), 8f, k(0xFFC99B52)) }
            s.wall -> { val w = a.w * 500f + 1f; p.flat(p.box(-w, -220f, w, 10f), k(0xFFF0E6D0)); p.flat(p.box(-w, -34f, w, 10f), k(0xFFC9BCA0)); p.window(0f, -84f, 44f, 78f, true, arch = true) }
            s.door -> p.glue(p.path { moveTo(-44f, 10f); lineTo(-44f, -100f); arcTo(RectF(-44f, -148f, 44f, -60f), 180f, 180f); lineTo(44f, 10f); close() }, k(0xFFB8432F), 0.6f)
            s.dome0 -> { val w = a.w * 500f + 1f; val u = w * 0.115f / 0.165f; p.flat(p.poly(-w, 2f, -u, -124f, u, -124f, w, 2f), k(0xFF6D9CC0)); p.line(0f, 0f, 0f, -124f, 5f, k(0xFF4C7A9E)); p.line(-w, -3f, w, -3f, 12f, gold) }
            s.dome1 -> { val w = a.w * 500f + 1f; p.flat(p.poly(-w, 2f, 0f, -124f, w, 2f), k(0xFF86B2D2)) }
            s.tube -> { p.glue(p.box(-150f, -26f, 60f, 26f, 6f), k(0xFFE9E2D0)); p.glue(p.box(40f, -36f, 150f, 36f, 6f), k(0xFFC2402F)); p.flat(p.box(-150f, -26f, -128f, 26f), gold) }
            s.rocket -> { for (q in intArrayOf(-1, 1)) p.glue(p.path { moveTo(q * 60f, -210f); quadTo(q * 140f, -150f, q * 138f, -30f); lineTo(q * 62f, -80f); close() }, k(0xFFC2402F)); p.glue(p.path { moveTo(-46f, -60f); lineTo(46f, -60f); lineTo(34f, -14f); lineTo(-34f, -14f); close() }, k(0xFF5A6070)); val b = p.path { moveTo(-64f, -62f); cubicTo(-104f, -240f, -86f, -440f, 0f, -606f); cubicTo(86f, -440f, 104f, -240f, 64f, -62f); close() }; p.glue(b, k(0xFFFAF3E4)); p.c.save(); p.c.clipPath(b); p.flat(p.box(-120f, -640f, 120f, -450f), k(0xFFC2402F)); p.flat(p.box(-120f, -130f, 120f, -96f), k(0xFF2F7F8C)); p.c.restore(); p.glue(p.circle(0f, -340f, 44f), gold, 0.6f); p.flat(p.circle(0f, -340f, 31f), k(0xFF5FB4D8)); p.flat(p.circle(-10f, -350f, 10f), k(0xFFD6F0FA)) }
            s.smoke -> { val r = Random(8); for (i in 0..8) p.glue(p.circle(-200f + i * 50f, -20f - r.nextFloat() * 70f, 46f + r.nextFloat() * 18f), if (i % 2 == 0) k(0xFFF4EEE2) else k(0xFFDDD8D2), 0.7f); p.flat(p.box(-240f, -10f, 240f, 20f, 10f), k(0xFFF4EEE2)) }
            s.gantry -> { val c = k(0xFFD98F2E); for (q in intArrayOf(-1, 1)) p.line(q * 54f, 10f, q * 54f, -590f, 13f, c); for (q in 0..5) { p.line(-54f, -q * 98f - 10f, 54f, -q * 98f - 108f, 8f, c); p.line(54f, -q * 98f - 10f, -54f, -q * 98f - 108f, 8f, c); p.line(-54f, -q * 98f - 108f, 54f, -q * 98f - 108f, 8f, c) } }
            s.pine -> p.pine(0f, 0f, 320f, k(0xFF2F6C62))
            s.tent -> { p.glue(p.poly(-134f, 12f, 0f, -176f, 134f, 12f), k(0xFFE28A3A)); p.flat(p.poly(-46f, 12f, 0f, -150f, 46f, 12f), k(0xFFFFD88A)); p.line(0f, -176f, 0f, -150f, 6f, k(0xFF8A4B20)) }
            s.crew -> { for (q in 0..1) { val x = -70f + q * 78f; p.glue(p.path { moveTo(x - 30f, 12f); quadTo(x - 27f, -84f, x, -84f); quadTo(x + 27f, -84f, x + 30f, 12f); close() }, if (q == 0) k(0xFFC94F3D) else k(0xFF3F8C94), 0.7f); p.glue(p.circle(x, -104f, 25f), k(0xFFF0C7A0), 0.6f); p.glue(p.path { addArc(RectF(x - 28f, -136f, x + 28f, -80f), 180f, 180f); close() }, if (q == 0) k(0xFF5A3A2A) else gold, 0.5f) }
                p.line(82f, 10f, 96f, -70f, 7f, k(0xFF4A4550)); p.line(112f, 10f, 96f, -70f, 7f, k(0xFF4A4550)); p.line(70f, -56f, 118f, -116f, 18f, k(0xFFE9E2D0)) }
            s.stars -> { for ((i, q) in listOf(v3(-150f, 190f, 44f), v3(-50f, 420f, 34f), v3(50f, 260f, 38f), v3(150f, 520f, 46f)).withIndex()) { p.line(q[0], 0f, q[0], q[1], 4f, k(0xFFE9E4D6)); p.glue(p.star(q[0], q[1], q[2]), if (i % 2 == 0) k(0xFFF7D57A) else k(0xFFFFF1C4), 0.7f) } }
            s.letters -> word(p, name, k(0xFF3A5BA8), 1520f, 230f)
        }
    }
    private fun v3(a: Float, b: Float, c: Float) = floatArrayOf(a, b, c)
}

/** A city in which each of the last seven days is a tower, as tall as the hours it took. */
class ScreenPop(val today: String, val note: String, val less: Boolean, val week: List<Pair<String, Float>>, val apps: List<Triple<String, String, Float>>, val unlocks: Int, val lack: Boolean) : PopUp(Set) {
    companion object { val COLOURS = intArrayOf(0xFF5B8FA8.toInt(), 0xFFE0B35A.toInt(), 0xFF7FAE9C.toInt(), 0xFFD98B5A.toInt()) }
    object Set : Spread("pantalla") {
        const val FULL = 1.12f
        val sky = art(1.84f, 1.38f, den = 440f); val back = art(1.86f, 0.70f, den = 480f)
        val tower = List(4) { art(0.21f, FULL, den = 480f) }; val lid = List(4) { art(0.23f, 0.23f, den = 360f) }; val sign = List(7) { art(0.17f, 0.105f, den = 620f) }; val mast = art(0.08f, 0.22f, den = 480f); val tank = art(0.13f, 0.17f, den = 480f)
        val plate = List(7) { art(0.15f, 0.15f, den = 600f) }
        val tree = art(0.15f, 0.22f, den = 480f); val blimp = art(0.52f, 0.28f, -0.14f, 560f); val blimpTop = art(0.52f, 0.20f, -0.10f, 480f); val heli = art(0.26f, 0.17f, -0.085f, 520f); val cloud = art(0.42f, 0.22f, -0.07f, 520f)
        val car = List(2) { art(0.22f, 0.10f, den = 560f) }; val carSide = art(0.10f, 0.10f, den = 420f); val carTop = List(2) { art(0.22f, 0.10f, den = 300f) }
        val letters = art(1.56f, 0.27f, den = 560f)
        init {
            vee(sky, 0.58f, 0.12f); vee(back, 0.49f, 0.12f)
            for (i in 0..6) { val x = -0.81f + i * 0.27f; val y = if (i % 2 == 0) 0.13f else 0.21f; val m = if (i == 6) 3 else i % 3; val g = group(tall = 0.7f) { bar = i; full = FULL }
                block(tower[m], tower[m], lid[m], x, y, 0.21f, 0.21f, FULL, g = g); stand(sign[i], x, y - 0.10f, FULL, g = g); if (i % 3 == 1) slices(mast, x + 0.05f, y + 0.05f, FULL, 2, 0.3f, g) else if (i % 3 == 2) slices(tank, x + 0.01f, y + 0.03f, FULL, 2, 0.4f, g)
                stand(plate[i], x, y - 0.112f, g = group(tall = 0.2f)) }
            val u = group(BOB) { ax = -0.44f; ay = 0.30f; late = 0.2f; amp = 1.2f }; stand(blimp, -0.44f, 0.30f, 1.32f, 0.12f, u).also { it.both = true; it.whole = true }; flat(blimpTop, -0.44f, 0.30f, 1.32f, u).also { it.both = true; it.whole = true; it.d[0] = cos(0.12f); it.d[1] = sin(0.12f); it.c[0] = -sin(0.12f); it.c[1] = cos(0.12f) }; stand(heli, 0.52f, 0.06f, 1.24f, 0.2f, group(BOB) { ax = 0.52f; ay = 0.06f; late = 0.4f; amp = 2f }).also { it.both = true; it.whole = true }
            stand(cloud, 0.24f, 0.38f, 1.42f, g = group(DRIFT)).whole = true; stand(cloud, 0.82f, 0.36f, 1.10f, g = group(DRIFT)).whole = true
            for ((i, q) in listOf(-0.45f, 0.40f).withIndex()) { val t = group(DRIFT, tall = 0.1f) { amp = 8f }; block(car[i], carSide, carTop[i], q, -0.105f - i * 0.055f, 0.20f, 0.09f, 0.085f, g = t) }
            for (x in floatArrayOf(-0.675f, -0.135f, 0.135f, 0.675f)) slices(tree, x, 0.0f, 0f, 2, 0.4f + x)
            vee(letters, -0.215f, -0.05f)
            done()
        }
    }
    init { val top = max(1f, week.maxOfOrNull { it.second } ?: 1f); Set.data = FloatArray(7) { i -> if (lack) 0.35f + 0.08f * (i * 3 % 5) else 0.20f + 0.80f * (week.getOrNull(i)?.second ?: 0f) / top } }

    override fun page(p: Paper) {
        ground(p, k(0xFFAFB9A6), k(0xFF9AA79A)); p.flat(p.box(-1000f, 62f, 1000f, 214f), k(0xFF6C7382)); p.line(-1000f, 62f, 1000f, 62f, 12f, k(0xFFD8D2C4)); for (q in 0..11) p.flat(p.box(-970f + q * 170f, 132f, -880f + q * 170f, 144f), k(0xFFF3EBD9))
        val ink = k(0xFF35677F); p.panels(ink)
        if (lack) { p.text("Sin acceso al uso", -500f, 565f, Paper.title, 98f, align = C, room = 820f); p.text("Permítelo en los", 500f, 515f, Paper.bold, 80f, Paper.SOFT, C, 820f); p.text("ajustes del fondo", 500f, 625f, Paper.bold, 80f, Paper.SOFT, C, 820f); return }
        val g = if (less) k(0xFF3C7D6B) else Paper.RED
        if (note.isNotEmpty()) { val n = note.split(" que "); p.text(n[0], -905f, 400f, Paper.title, 108f, g, room = 812f); if (n.size > 1) p.text("que ${n[1]}", -905f, 500f, Paper.medium, 68f, Paper.SOFT, room = 812f) } else { p.text("Hoy", -905f, 400f, Paper.title, 108f, ink); p.text("la torre roja", -905f, 500f, Paper.medium, 68f, Paper.SOFT, room = 812f) }
        p.line(-905f, 570f, -93f, 570f, 4f, ink); val w = p.text("$unlocks", -905f, 725f, Paper.title, 128f, ink, room = 400f); p.text("desbloqueos", -905f + w + 30f, 718f, Paper.bold, 70f, Paper.SOFT, room = 780f - w)
        apps.take(4).forEachIndexed { i, a -> val y = 352f + i * 122f; val m = p.text(a.second, 908f, y, Paper.title, 60f, Paper.SOFT, R); p.text(a.first, 95f, y, Paper.bold, 64f, room = 780f - m, least = 46f); p.bar(95f, 908f, y + 38f, a.third, COLOURS[i], 20f) }
    }
    override fun cut(p: Paper, a: Art) {
        val s = Set; val tones = intArrayOf(k(0xFF5E93AE), k(0xFFE3BE77), k(0xFF7DB0A0), k(0xFFCB4634))
        when (a) {
            s.sky -> { p.fan(915f, 1365f, k(0xFFF29F7E), k(0xFFF7B795), k(0xFFFFF0D6)); p.glue(p.circle(0f, -760f, 210f), k(0xFFFFE3A0)); p.glue(p.circle(0f, -760f, 160f), k(0xFFFFEFC4), 0.7f) }
            s.back -> for (z in 0..1) { var x = -930f; var i = z; while (x < 930f) { val w = 90f + (i * 47 % 70); val h = (if (z == 0) 430f else 270f) + (i * 71 % 230); val c = if (z == 0) k(0xFFC98F9C) else k(0xFF9A7FA4); p.glue(p.box(x, -h, min(930f, x + w), 20f, 4f), c); if (i % 4 == 1) p.line(x + w / 2, -h, x + w / 2, -h - 44f, 7f, c)
                for (yy in 0..5) for (xx in 0..2) if ((yy * 7 + xx * 3 + i) % 3 != 0 && -h + 30f + yy * 42f < -20f) p.flat(p.box(x + 16f + xx * (w - 32f) / 3, -h + 24f + yy * 42f, x + 10f + (xx + 0.7f) * (w - 20f) / 3, -h + 46f + yy * 42f), k(0xFFFFDDA0)); x += w + (if (z == 0) -4f else 14f); i++ } }
            in s.tower -> { val i = s.tower.indexOf(a); val c = tones[i]; val h = Set.FULL * 1000f; p.flat(p.box(-107f, -h - 4f, 107f, 10f), c); p.flat(p.box(-107f, -h - 4f, 107f, -h + 20f), Paper.tone(c, 1.35f)); val r = Random(i + 3)
                var y = -h + 48f; var q = 0; while (y < -30f) { when (i) { 0 -> for (x in -2..2) p.flat(p.box(x * 38f - 13f, y, x * 38f + 13f, y + 34f, 3f), if (r.nextFloat() < 0.45f) k(0xFFFFD98C) else Paper.tone(c, 0.70f)); 1 -> for (x in -1..1) p.flat(p.box(x * 62f - 24f, y, x * 62f + 24f, y + 32f, 12f), if (r.nextFloat() < 0.4f) k(0xFFFFF0B8) else k(0xFF7A6A78)); 2 -> { p.flat(p.box(-92f, y, 92f, y + 26f, 4f), if (q % 3 == 1) k(0xFFFFE3A0) else k(0xFF41707E)); for (x in -2..2) p.line(x * 36f, y, x * 36f, y + 26f, 5f, c) } else -> for (x in -1..1) p.flat(p.box(x * 62f - 21f, y, x * 62f + 21f, y + 36f, 3f), k(0xFFFFE08C)) }; y += 56f; q++ } }
            in s.lid -> { val c = tones[s.lid.indexOf(a)]; p.flat(p.box(-115f, -230f, 115f, 0f), Paper.tone(c, 1.22f)); p.line(p.box(-94f, -200f, 94f, -14f), 10f, Paper.tone(c, 0.86f)) }
            in s.sign -> { val i = s.sign.indexOf(a); val v = week.getOrNull(i)?.second ?: 0f; if (!lack && v > 0f) { p.glue(p.box(-78f, -98f, 78f, 0f, 10f), if (i == 6) k(0xFFFFE9A8) else Paper.CREAM, 0.6f); p.text(if (v >= 9.95f) "%.0f h".format(ES, v) else "%.1f".format(ES, v), 0f, -22f, Paper.title, 74f, if (i == 6) Paper.RED else Paper.INK, C, 140f, 48f, 1f) } }
            in s.plate -> { val i = s.plate.indexOf(a); val d = week.getOrNull(i)?.first ?: ""; if (d.isNotEmpty()) { p.glue(p.circle(0f, -72f, 66f), if (i == 6) Paper.RED else k(0xFF3A4658)); p.text(d, 0f, -38f, Paper.title, 92f, Paper.CREAM, C, 110f, tall = 1f); p.flat(p.box(-8f, -10f, 8f, 10f), k(0xFF3A4658)) } }
            s.mast -> { p.line(0f, 10f, 0f, -190f, 10f, k(0xFF5A6070)); for (q in 1..3) p.line(-26f + q * 5f, -q * 48f, 26f - q * 5f, -q * 48f, 7f, k(0xFF5A6070)); p.glue(p.circle(0f, -196f, 14f), Paper.RED, 0.4f) }
            s.tank -> { for (q in intArrayOf(-1, 1)) p.line(q * 34f, 10f, q * 30f, -60f, 9f, k(0xFF6B4A35)); p.glue(p.box(-48f, -124f, 48f, -50f, 6f), k(0xFFA8714A), 0.6f); p.glue(p.poly(-56f, -120f, 0f, -164f, 56f, -120f), k(0xFF6B4A35), 0.6f) }
            s.tree -> p.tree(0f, 0f, 225f, k(0xFF6FA05A), 4)
            s.blimp -> { val b = p.path { addOval(RectF(-240f, -92f, 220f, 72f), Path.Direction.CW) }; p.glue(p.path { moveTo(-180f, -20f); lineTo(-254f, -88f); lineTo(-254f, 66f); close() }, k(0xFFC2402F)); p.glue(b, k(0xFFF4EBD8)); p.c.save(); p.c.clipPath(b); p.flat(p.box(-260f, -28f, 260f, 10f), k(0xFFC2402F)); p.c.restore(); p.glue(p.box(-60f, 72f, 50f, 112f, 12f), k(0xFF4F6A80), 0.6f) }
            s.blimpTop -> { val b = p.path { addOval(RectF(-240f, -72f, 220f, 72f), Path.Direction.CW) }; p.glue(p.path { moveTo(-180f, 0f); lineTo(-254f, -70f); lineTo(-254f, 70f); close() }, k(0xFFC2402F)); p.glue(b, k(0xFFF4EBD8)); p.c.save(); p.c.clipPath(b); p.flat(p.box(-260f, -18f, 260f, 18f), k(0xFFC2402F)); p.c.restore() }
            s.heli -> { p.line(-118f, -26f, -20f, -10f, 14f, k(0xFF2F7F8C)); p.glue(p.path { addOval(RectF(-52f, -40f, 78f, 50f), Path.Direction.CW) }, k(0xFF2F7F8C)); p.flat(p.path { addArc(RectF(8f, -30f, 74f, 40f), -90f, 180f); close() }, k(0xFFBFE4F0)); p.line(12f, -40f, 12f, -62f, 8f, k(0xFF3A4658)); p.line(-104f, -64f, 124f, -64f, 9f, k(0xFF3A4658)); p.line(-46f, 66f, 72f, 66f, 9f, k(0xFF3A4658)); p.glue(p.circle(-118f, -30f, 17f), k(0xFFE9A63A), 0.4f) }
            s.cloud -> p.glue(p.cloud(0f, 40f, 196f), k(0xFFFFF6E8))
            in s.car -> { val c = if (a === s.car[0]) k(0xFFE9B23A) else k(0xFF3F8C94); p.flat(p.box(-100f, -86f, 100f, -14f, 14f), c); for (q in intArrayOf(-1, 1)) { p.flat(p.box(q * 38f - 30f, -78f, q * 38f + 30f, -48f, 6f), k(0xFFBFE4F0)); p.flat(p.circle(q * 58f, -14f, 20f), k(0xFF2E323C)); p.flat(p.circle(q * 58f, -14f, 8f), k(0xFFC9CDD4)) } }
            s.carSide -> { p.flat(p.box(-46f, -86f, 46f, -12f, 10f), k(0xFFD9A441)); p.flat(p.box(-34f, -78f, 34f, -48f, 6f), k(0xFFBFE4F0)) }
            in s.carTop -> p.flat(p.box(-100f, -92f, 100f, 0f, 14f), Paper.tone(if (a === s.carTop[0]) k(0xFFE9B23A) else k(0xFF3F8C94), 1.15f))
            s.letters -> word(p, if (lack) "Tu semana" else today, k(0xFFC2402F), 1480f, 240f)
        }
    }
    private val ES = Locale("es", "ES")
}

/** A lighthouse in a paper sea: as many red bands as there is charge, and its lamp goes round. */
class SystemPop(val level: Int, val charging: Boolean, val sub: String, val temp: Int, val disk: Pair<Float, Float>, val ram: Pair<Float, Float>) : PopUp(Set) {
    object Set : Spread("sistema") {
        const val N = 8; const val LY = 0.30f
        val sky = art(1.84f, 1.38f, den = 440f); val isles = art(1.86f, 0.36f, den = 460f)
        val rock = art(side(0.40f, 8), 0.17f, den = 480f); val grass = art(0.80f, 0.80f, den = 320f, x = -0.40f)
        val shaft = art(side(0.165f, N), 0.86f, den = 600f); val deck = art(side(0.165f, N), 0.05f, den = 480f); val deckTop = art(0.36f, 0.36f, den = 320f, x = -0.18f); val rail = art(side(0.160f, N), 0.07f, den = 480f); val glass = art(side(0.092f, N), 0.17f, den = 560f); val cap = art(side(0.125f, N), 0.192f, den = 520f); val ball = art(0.08f, 0.16f, den = 480f)
        val beam = art(0.92f, 0.44f, -0.22f, 300f, x = 0f, glow = true); val door = art(0.13f, 0.18f, den = 520f)
        val front = art(0.20f, 0.25f, den = 600f); val side = art(0.17f, 0.15f, den = 480f); val roof = art(0.215f, 0.175f, den = 480f)
        val wave = List(3) { art(2.0f, 0.26f, -0.06f, 440f) }; val hull = art(0.42f, 0.17f, den = 560f); val sails = art(0.40f, 0.62f, den = 560f)
        val gull = art(0.17f, 0.10f, -0.05f, 520f); val whale = art(0.34f, 0.24f, den = 520f); val cloud = art(0.50f, 0.26f, -0.08f, 480f); val buoy = art(0.12f, 0.22f, den = 520f)
        val letters = art(0.90f, 0.31f, den = 600f)
        init {
            vee(sky, 0.58f, 0.12f); vee(isles, 0.52f, 0.12f)
            fun sea(i: Int, y: Float, a: Float) = vee(wave[i], y, 0.03f, group(WAVE, tall = 0.2f) { band = i % 2; amp = a })
            sea(0, 0.47f, 0.8f); sea(1, 0.36f, 0.8f)
            val z = 0.13f; val r = group(tall = 0.2f); ring(rock, 0f, LY, 0f, 0.40f, 0.34f, z, 8, r, PIF / 8); flat(grass, 0f, LY - 0.40f, z, r).whole = true
            val g = group(tall = 1.3f); ring(shaft, 0f, LY, z, 0.165f, 0.105f, 0.855f, N, g, PIF / N); val t = z + 0.85f
            ring(deck, 0f, LY, t, 0.12f, 0.165f, 0.035f, N, g, PIF / N); flat(deckTop, 0f, LY - 0.18f, t + 0.035f, g).whole = true; ring(rail, 0f, LY, t + 0.035f, 0.160f, 0.160f, 0.07f, N, g, PIF / N); for (p in pieces.takeLast(N)) { p.shell = false; p.both = true }
            ring(glass, 0f, LY, t + 0.035f, 0.092f, 0.092f, 0.17f, N, g, PIF / N); ring(cap, 0f, LY, t + 0.195f, 0.125f, 0f, 0.146f, N, g, PIF / N); slices(ball, 0f, LY, t + 0.32f, 2, 0f, g)
            stand(door, 0f, LY - 0.172f, z, g = g)
            for (q in 0..1) stand(beam, 0f, LY, t + 0.12f, q * PIF, group(SPIN) { ay = LY; spin = 0.42f }).also { it.both = true; it.whole = true }
            house(front, side, roof, -0.24f, LY - 0.13f, 0.20f, 0.17f, 0.15f, 0.10f, 0.35f, z)
            sea(2, 0.02f, 0.8f); sea(0, -0.07f, 0.9f)
            val b = group(BOB, tall = 0.5f) { ax = 0.63f; ay = -0.02f; amp = 1f }; stand(hull, 0.63f, -0.055f, 0.03f, 0.10f, b); stand(hull, 0.63f, 0.005f, 0.03f, -0.10f, b); stand(sails, 0.63f, -0.025f, 0.14f, 0f, b).both = true
            stand(whale, -0.66f, -0.03f, 0.10f, g = group(BOB, tall = 0.2f) { ax = -0.66f; ay = -0.03f; amp = 1.4f; late = 0.12f }).both = true
            sea(1, -0.135f, 1f)
            slices(buoy, -0.34f, -0.16f, 0.02f, 2, 0.4f, group(BOB, tall = 0.2f) { ax = -0.34f; ay = -0.16f; amp = 1.2f })
            for ((i, q) in listOf(v(-0.46f, 0.12f, 1.02f), v(0.40f, 0.10f, 1.26f), v(-0.62f, 0.34f, 1.30f)).withIndex()) stand(gull, q[0], q[1], q[2], 0.25f * (i - 1), group(BOB) { ax = q[0]; ay = q[1]; late = 0.3f; amp = 1.8f }).also { it.both = true; it.whole = true }
            stand(cloud, -0.62f, 0.40f, 1.12f, g = group(DRIFT)).whole = true; stand(cloud, 0.62f, 0.42f, 1.22f, g = group(DRIFT)).whole = true
            vee(letters, -0.205f, -0.05f)
            done()
        }
    }
    override fun page(p: Paper) {
        ground(p, k(0xFF3F94AC), k(0xFF57AFBE)); for (q in 0..60) { val x = -980f + (q * 397 % 1960); val y = -680f + (q * 211 % 1500); p.line(p.path { moveTo(x.toFloat(), y.toFloat()); quadTo(x + 28f, y - 20f, x + 56f, y.toFloat()); quadTo(x + 84f, y + 20f, x + 112f, y.toFloat()) }, 6f, k(0xFF7CC6D0)) }
        val ink = k(0xFF2D7D86); p.panels(ink)
        p.text(if (charging) sub else "Batería", -905f, 420f, Paper.title, 100f, if (level < 20 && !charging) Paper.RED else ink, room = 812f, least = 62f)
        p.bar(-905f, -93f, 520f, level / 100f, if (level < 20 && !charging) Paper.RED else k(0xFF5FA65A), 56f)
        p.text("Temperatura", -905f, 715f, Paper.bold, 70f, Paper.SOFT); p.text("$temp°", -93f, 725f, Paper.title, 118f, Paper.INK, R)
        for ((i, q) in listOf(Triple("Espacio", disk, 0), Triple("Memoria", ram, 1)).withIndex()) { val y = 400f + i * 220f
            p.text(q.first, 95f, y, Paper.title, 88f, room = 400f); p.text((if (i == 0) "%.0f" else "%.1f").format(ES, q.second.first) + " de %.0f GB".format(ES, q.second.second), 908f, y, Paper.bold, 62f, Paper.SOFT, R, 440f); p.bar(95f, 908f, y + 70f, q.second.first / max(0.1f, q.second.second), if (i == 0) k(0xFFD98F2E) else k(0xFF7B5A94), 44f) }
    }
    private val ES = Locale("es", "ES")
    init { Set.pace = if (charging) 2.4f else 1f }
    override fun cut(p: Paper, a: Art) {
        val s = Set; val red = if (level < 20 && !charging) k(0xFFE0402A) else k(0xFFD0432F); val white = k(0xFFFBF4E6); val iron = k(0xFF38485A)
        when (a) {
            s.sky -> { p.fan(915f, 1365f, k(0xFF39607F), k(0xFF477390), k(0xFFF7D9A6)); val r = Random(3); for (i in 0..26) { val t = r.nextFloat() * PIF; val q = 0.45f + r.nextFloat() * 0.35f; p.glue(p.star(cos(t) * 915f * q, -200f - sin(t) * 1100f * q, 10f + r.nextFloat() * 16f), k(0xFFFFE9A8), 0.4f) }; p.glue(p.circle(-420f, -760f, 92f), k(0xFFFFEFC4)); }
            s.isles -> { p.glue(p.hills(-930f, 930f) { 150f + 110f * sin(it * 0.0055f + 1.2f) + 50f * sin(it * 0.012f) }, k(0xFF6C8FA6)); p.glue(p.hills(-930f, 930f) { 90f + 60f * sin(it * 0.007f + 4f) }, k(0xFF4F7A8E)) }
            s.rock -> { val w = a.w * 500f; val c = k(0xFF8E8478); p.flat(p.box(-w - 1f, -170f, w + 1f, 10f), c); val r = Random(4); for (i in 0..8) { val x = -w + r.nextFloat() * 2 * w; val y = -150f + r.nextFloat() * 150f; p.flat(p.poly(x - 60f, y + 40f, x - 20f, y - 30f, x + 46f, y - 10f, x + 70f, y + 46f), Paper.tone(c, 0.86f + r.nextFloat() * 0.34f)) }; p.flat(p.box(-w - 1f, -20f, w + 1f, 10f), k(0xFFE9F4F2)) }
            s.grass -> { p.flat(p.path { for (i in 0 until 8) { val t = i * PIF / 4; val x = sin(t) * 368f; val y = -400f - cos(t) * 368f; if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }, k(0xFF86B45E)); p.flat(p.path { moveTo(-46f, -190f); lineTo(46f, -190f); lineTo(80f, 0f); lineTo(-80f, 0f); close() }, k(0xFFE7D6B2)) }
            s.shaft -> { val w = a.w * 500f + 1f; val u = w * 0.105f / 0.165f; val h = 858f; val n = 10; p.flat(p.poly(-w, 8f, -u, -h, u, -h, w, 8f), white); val b = p.poly(-w, 8f, -u, -h, u, -h, w, 8f); p.c.save(); p.c.clipPath(b)
                // ten bands: the ones that are charged are painted, the rest wait in grey
                val full = level / 10f; for (i in 0 until n) { val y1 = -i * h / n; val y0 = y1 - h / n; val c1 = if (i % 2 == 0) red else white; val c0 = if (i % 2 == 0) k(0xFFC9CDC8) else k(0xFFE6E6E0); p.flat(p.box(-200f, y0, 200f, y1 + 8f), c0); val f = (full - i).coerceIn(0f, 1f); if (f > 0f) p.flat(p.box(-200f, y1 - (y1 - y0) * f, 200f, y1 + 8f), c1) }
                p.c.restore(); p.window(0f, -300f, 34f, 62f, true, arch = true); p.window(0f, -610f, 30f, 56f, true, arch = true) }
            s.deck -> { val w = a.w * 500f + 1f; p.flat(p.box(-w, -60f, w, 10f), iron) }; s.deckTop -> p.flat(p.path { for (i in 0 until 8) { val t = (i + 0f) * PIF / 4; val x = sin(t) * 178f; val y = -180f - cos(t) * 178f; if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }, k(0xFF55677A))
            s.rail -> { val w = a.w * 500f + 1f; p.line(-w, -62f, w, -62f, 9f, iron); p.line(-w, -34f, w, -34f, 5f, iron); for (q in -1..1) p.line(q * w * 0.66f, 0f, q * w * 0.66f, -62f, 6f, iron) }
            s.glass -> { val w = a.w * 500f + 1f; p.flat(p.box(-w, -172f, w, 10f), if (level > 5 || charging) k(0xFFFFE27A) else k(0xFF8FA9B8)); p.line(-w, 0f, -w, -172f, 10f, iron); p.line(w, 0f, w, -172f, 10f, iron); p.line(-w, -86f, w, -86f, 4f, iron); p.glue(p.circle(0f, -86f, 24f), k(0xFFFFFBE0), 0.4f) }
            s.cap -> { p.flat(p.poly(-a.w * 500f - 1f, 2f, 0f, -192f, a.w * 500f + 1f, 2f), red); p.line(-a.w * 500f, -3f, a.w * 500f, -3f, 10f, k(0xFFE8BE5A)) }; s.ball -> { p.line(0f, 10f, 0f, -146f, 9f, iron); p.glue(p.circle(0f, -30f, 28f), k(0xFFE8BE5A), 0.5f) }
            s.beam -> if (level > 5 || charging) { val c = if (charging) k(0xFFFFE680) else k(0xFFFFE08A); for (q in 0..4) { val o = 0.26f - q * 0.035f; p.flat(p.poly(96f, -20f + q * 3f, 330f + q * 140f, -80f - q * 24f + q * 14f, 330f + q * 140f, 80f + q * 24f - q * 14f, 96f, 20f - q * 3f), (c and 0xFFFFFF) or ((o * 255).toInt() shl 24)) } }
            s.door -> p.glue(p.path { moveTo(-44f, 10f); lineTo(-44f, -104f); arcTo(RectF(-44f, -152f, 44f, -64f), 180f, 180f); lineTo(44f, 10f); close() }, k(0xFF2F7F8C), 0.6f)
            s.front -> { p.flat(p.poly(-100f, 10f, -100f, -150f, 0f, -250f, 100f, -150f, 100f, 10f), white); p.window(-46f, -56f, 46f, 52f, true); p.glue(p.box(14f, -98f, 66f, 10f, 6f), k(0xFF2F7F8C), 0.5f); p.window(0f, -158f, 32f, 34f, true) }
            s.side -> { p.flat(p.box(-85f, -150f, 85f, 10f), white); p.window(0f, -50f, 46f, 52f, true) }; s.roof -> { val c = k(0xFFC2603B); p.flat(p.box(-110f, -180f, 110f, 4f), c); p.tiles(-110f, -180f, 110f, 0f, c, 26f) }
            in s.wave -> { val i = s.wave.indexOf(a); val c = listOf(k(0xFF2F7F9C), k(0xFF3F97AE), k(0xFF2A7090))[i]; val b = p.path { moveTo(-1000f, 60f); lineTo(-1000f, -120f); var x = -1000f; val l = 125f; while (x < 1000f) { cubicTo(x + l * 0.35f, -130f, x + l * 0.55f, -196f, x + l * 0.95f, -186f); cubicTo(x + l * 0.80f, -170f, x + l * 0.78f, -130f, x + l, -120f); x += l }; lineTo(1000f, 60f); close() }; p.glue(b, c)
                var x = -1000f; while (x < 1000f) { p.line(p.path { moveTo(x + 40f, -124f); cubicTo(x + 60f, -150f, x + 76f, -180f, x + 112f, -182f) }, 11f, k(0xFFEAF6F4), true); x += 125f }; p.line(p.path { var q = -1000f; moveTo(q, -60f); while (q < 1000f) { quadTo(q + 31f, -84f, q + 62f, -60f); quadTo(q + 93f, -36f, q + 125f, -60f); q += 125f } }, 7f, Paper.tone(c, 1.3f), true) }
            s.hull -> { p.glue(p.path { moveTo(-200f, -150f); quadTo(-150f, -118f, 0f, -118f); quadTo(150f, -118f, 204f, -160f); quadTo(170f, -20f, 110f, 10f); lineTo(-120f, 10f); quadTo(-180f, -40f, -200f, -150f); close() }, k(0xFFA85A34)); p.line(p.path { moveTo(-186f, -104f); quadTo(0f, -70f, 184f, -108f) }, 14f, white, true); for (q in -2..2) p.flat(p.circle(q * 54f, -48f, 11f), k(0xFFFFDC8A)) }
            s.sails -> { p.line(0f, 10f, 0f, -590f, 14f, k(0xFF7A5238)); p.glue(p.path { moveTo(-14f, -70f); lineTo(-14f, -540f); quadTo(-190f, -300f, -180f, -80f); quadTo(-90f, -50f, -14f, -70f); close() }, white); p.glue(p.path { moveTo(14f, -80f); lineTo(14f, -500f); quadTo(130f, -300f, 186f, -110f); quadTo(90f, -60f, 14f, -80f); close() }, red); for (q in 1..2) p.line(p.path { moveTo(-20f, -70f - q * 130f); quadTo(-90f, -60f - q * 120f, -170f + q * 22f, -80f - q * 124f) }, 6f, k(0xFFD9CDB4), false); p.flag(2f, -604f, 92f, k(0xFFE8BE5A)) }
            s.gull -> p.glue(p.path { moveTo(-80f, 0f); quadTo(-44f, -48f, -4f, -6f); quadTo(36f, -50f, 80f, -10f); quadTo(38f, -20f, 8f, 20f); quadTo(-6f, 28f, -14f, 16f); quadTo(-40f, -16f, -80f, 0f); close() }, white, 0.7f)
            s.whale -> { p.glue(p.path { moveTo(-160f, 12f); cubicTo(-160f, -110f, -20f, -140f, 50f, -80f); cubicTo(90f, -50f, 104f, -70f, 112f, -110f); quadTo(96f, -160f, 60f, -172f); quadTo(110f, -186f, 126f, -150f); quadTo(136f, -190f, 168f, -186f); quadTo(150f, -150f, 140f, -110f); cubicTo(136f, -40f, 100f, 12f, 60f, 12f); close() }, k(0xFF3C5F86)); p.flat(p.circle(-108f, -44f, 9f), white); p.line(p.path { moveTo(-60f, -120f); quadTo(-64f, -170f, -96f, -190f); moveTo(-60f, -120f); quadTo(-58f, -176f, -28f, -196f) }, 10f, k(0xFF9ED8E4)) }
            s.cloud -> p.glue(p.cloud(0f, 50f, 236f), k(0xFFF3E9DC))
            s.buoy -> { p.glue(p.path { moveTo(-50f, 10f); lineTo(-34f, -70f); lineTo(34f, -70f); lineTo(50f, 10f); close() }, red); p.line(0f, -70f, 0f, -170f, 9f, iron); p.glue(p.circle(0f, -180f, 20f), k(0xFFFFE27A), 0.5f); p.flat(p.box(-44f, -40f, 44f, -22f), white) }
            s.letters -> word(p, "$level %", if (level < 20 && !charging) Paper.RED else k(0xFFD9772B), 840f, 290f)
        }
    }
}
