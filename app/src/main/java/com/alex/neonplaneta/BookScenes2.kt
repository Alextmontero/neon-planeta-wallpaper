package com.alex.neonplaneta

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val PIF = PI.toFloat()
private fun k(v: Long) = v.toInt()

/** The square of an old town: a clock tower that keeps the time, and a house for every appointment. */
class AgendaPop(val day: String, val hour: Int, val minute: Int, val items: List<Item>, val tomorrow: String?, val note: Pair<String, String>?) : PopUp(Set) {
    class Item(val time: String, val title: String, val soon: Boolean)
    object Set : Spread("agenda") {
        val COLOURS = intArrayOf(0xFFC94F3D.toInt(), 0xFF2F7F8C.toInt(), 0xFFD98F2E.toInt(), 0xFF7B5A94.toInt())
        val sky = art(1.84f, 1.36f, den = 450f); val town = art(1.86f, 0.60f, den = 520f)
        val shaft = art(0.36f, 0.64f, den = 620f); val dial = art(0.40f, 0.40f, den = 760f); val dialSide = art(0.40f, 0.40f, den = 420f); val ledge = art(0.44f, 0.44f, den = 220f); val rim = art(0.44f, 0.035f, den = 420f)
        val belfry = art(0.30f, 0.17f, den = 520f); val spire = art(0.37f, 0.435f, den = 520f); val vane = art(0.16f, 0.20f, den = 520f, x = -0.08f)
        val front = List(4) { art(0.26f, 0.47f, den = 620f) }; val lights = List(4) { art(0.26f, 0.47f, den = 260f, glow = true) }; val side = List(4) { art(0.22f, 0.36f, den = 360f) }; val roof = List(4) { art(0.264f, 0.205f, den = 420f) }
        val tree = art(0.22f, 0.32f, den = 520f); val lamp = art(0.09f, 0.30f, den = 620f); val bird = art(0.13f, 0.09f, -0.045f, 620f)
        val tram = art(0.40f, 0.19f, den = 620f); val tramSide = art(0.13f, 0.19f, den = 420f); val tramTop = art(0.40f, 0.13f, den = 320f)
        val letters = art(1.50f, 0.27f, den = 560f)
        val HX = floatArrayOf(-0.76f, -0.45f, 0.45f, 0.76f); val HY = floatArrayOf(0.17f, 0.25f, 0.25f, 0.17f); val HT = floatArrayOf(0.30f, 0.16f, -0.16f, -0.30f)
        init {
            vee(sky, 0.55f, 0.13f); vee(town, 0.46f, 0.12f)
            val y = 0.26f; val g = group(tall = 0.9f)
            block(shaft, shaft, ledge, 0f, y, 0.36f, 0.36f, 0.64f, g = g)
            block(rim, rim, ledge, 0f, y, 0.44f, 0.44f, 0.035f, z = 0.62f, g = g); block(dial, dialSide, ledge, 0f, y, 0.40f, 0.40f, 0.40f, z = 0.65f, g = g); block(rim, rim, ledge, 0f, y, 0.44f, 0.44f, 0.035f, z = 1.04f, g = g)
            block(belfry, belfry, ledge, 0f, y, 0.30f, 0.30f, 0.17f, z = 1.07f, g = g); ring(spire, 0f, y, 1.235f, 0.185f, 0f, 0.394f, 4, g)
            stand(vane, 0f, y, 1.61f, g = group(SWAY) { ay = y; amp = 1.6f }).also { it.both = true; it.whole = true }
            for (i in 0..3) { val q = house(front[i], side[i], roof[i], HX[i], HY[i], 0.26f, 0.22f, 0.34f, 0.13f, HT[i]); val c = cos(HT[i]); val s = sin(HT[i]); stand(lights[i], HX[i] + s * 0.11f, HY[i] - c * 0.11f, 0f, HT[i], q) }
            for ((x, d) in listOf(-0.215f to -0.02f, 0.215f to -0.02f, -0.935f to 0.0f, 0.935f to 0.0f)) slices(tree, x, d, 0f, 2, 0.4f + x)
            for (x in floatArrayOf(-0.605f, 0.605f)) slices(lamp, x, 0.055f, 0f, 2, 0.35f)
            // the tram goes round the square, always along the street
            val t = group(DRIFT, tall = 0.2f) { amp = 9f }; block(tram, tramSide, tramTop, 0f, -0.115f, 0.40f, 0.13f, 0.19f, g = t)
            for ((i, q) in listOf(v(-0.42f, 0.10f, 1.22f), v(-0.58f, 0.20f, 1.34f), v(0.46f, 0.16f, 1.30f), v(0.62f, 0.05f, 1.12f)).withIndex()) stand(bird, q[0], q[1], q[2], 0.2f * (i - 1.5f), group(BOB) { ax = 0f; ay = 0.26f; spin = 0.16f; amp = 1.4f; late = 0.3f }).also { it.both = true; it.whole = true }
            vee(letters, -0.205f, -0.05f)
            done()
        }
        /** Windows of a house: x, foot, width, height. */
        val WIN = listOf(floatArrayOf(-72f, -196f, 58f, 78f), floatArrayOf(72f, -196f, 58f, 78f), floatArrayOf(-80f, -60f, 52f, 72f), floatArrayOf(80f, -60f, 52f, 72f), floatArrayOf(0f, -352f, 48f, 58f))
    }
    private val dark = hour < 7 || hour >= 20

    override fun page(p: Paper) {
        ground(p, k(0xFFC9B99C), k(0xFFD8C7A6)); val r = Random(3); for (q in 0..150) { val y = -640f + r.nextFloat() * 1480f; val x = -980f + r.nextFloat() * 1960f; p.flat(p.box(x, y, x + 52f, y + 26f, 9f), if (q % 2 == 0) k(0xFFBCAA8B) else k(0xFFDCCDB0)) }
        p.flat(p.box(-1000f, 62f, 1000f, 196f), k(0xFF8C8F98)); for (y in floatArrayOf(92f, 160f)) p.line(-1000f, y, 1000f, y, 7f, k(0xFF5B5F6B))
        val ink = k(0xFF7B5A94); p.panels(ink)
        if (note != null) { if (tomorrow == null) { p.text(note.first, -500f, 565f, Paper.title, 100f, ink, C, 820f); p.text(note.second, 500f, 562f, Paper.bold, 84f, Paper.SOFT, C, 820f, 50f); return }
            p.text(note.first, -500f, 500f, Paper.title, 100f, ink, C, 820f); p.text(note.second, -500f, 640f, Paper.medium, 78f, Paper.SOFT, C, 820f); p.text("Mañana", 500f, 490f, Paper.title, 96f, ink, C); p.text(tomorrow.removePrefix("Mañana "), 500f, 640f, Paper.bold, 74f, Paper.SOFT, C, 830f, 50f); return }
        items.take(4).forEachIndexed { i, e -> val x0 = if (i < 2) -905f else 95f; val y = if (i % 2 == 0) 392f else 672f; val col = Set.COLOURS[i]
            p.flat(p.poly(x0 - 6f, y - 40f, x0 + 42f, y - 92f, x0 + 90f, y - 40f), col); p.flat(p.box(x0 + 8f, y - 42f, x0 + 76f, y + 12f), col); p.flat(p.box(x0 + 30f, y - 24f, x0 + 54f, y + 12f), if (e.soon) k(0xFFF6BE45) else Paper.CREAM)
            p.text(e.time, x0 + 115f, y, Paper.title, 98f, if (e.soon) Paper.RED else Paper.INK, room = 420f); if (e.soon) p.text("pronto", x0 + 810f, y - 8f, Paper.medium, 58f, Paper.RED, R)
            p.text(e.title, x0, y + 100f, Paper.bold, 76f, Paper.SOFT, room = 812f, least = 56f)
            if (i % 2 == 0 && (items.size > i + 1 || i == 2)) p.line(x0, 534f, x0 + 812f, 534f, 4f, Paper.mix(ink, Paper.CREAM, 0.55f)) }
        if (tomorrow != null && items.size < 4) { val y = if (items.size < 3) 420f else 640f; p.text("Mañana", 95f, y, Paper.title, 82f, ink); p.text(tomorrow.removePrefix("Mañana "), 95f, y + 105f, Paper.bold, 72f, Paper.SOFT, room = 812f, least = 52f) }
    }

    private fun clock(p: Paper, y: Float, r: Float) {
        p.glue(p.circle(0f, y, r * 1.17f), k(0xFFC9973F)); p.glue(p.circle(0f, y, r), if (dark) k(0xFFFFE9A8) else k(0xFFFFF8E6))
        for (q in 0 until 12) { val t = q * PIF / 6; val l = if (q % 3 == 0) 0.70f else 0.80f; p.line(sin(t) * r * l, y - cos(t) * r * l, sin(t) * r * 0.90f, y - cos(t) * r * 0.90f, if (q % 3 == 0) 14f else 8f, Paper.INK) }
        val m = minute * PIF / 30; val h = (hour % 12 + minute / 60f) * PIF / 6
        p.line(0f, y, sin(h) * r * 0.50f, y - cos(h) * r * 0.50f, 20f, Paper.INK); p.line(0f, y, sin(m) * r * 0.76f, y - cos(m) * r * 0.76f, 12f, Paper.INK); p.flat(p.circle(0f, y, 16f), Paper.RED)
    }

    override fun cut(p: Paper, a: Art) {
        val s = Set; val stone = k(0xFFEBD5AC); val gold = k(0xFFD9A441); val slate = k(0xFF3F6E86)
        when (a) {
            s.sky -> { if (dark) p.fan(915f, 1345f, k(0xFF2B3566), k(0xFF374480), k(0xFFE2B65A)) else p.fan(915f, 1345f, k(0xFFF0A65C), k(0xFFF6BE7A), k(0xFFFFF0D2)); val r = Random(4); if (dark) for (i in 0..26) { val t = r.nextFloat() * PIF; val q = 0.5f + r.nextFloat() * 0.28f; p.glue(p.star(cos(t) * 915f * q, -200f - sin(t) * 1100f * q, 12f + r.nextFloat() * 18f), k(0xFFF9DE8C), 0.4f) }
                else for ((x, y, w) in listOf(Triple(-420f, -760f, 170f), Triple(390f, -900f, 190f), Triple(520f, -620f, 130f))) p.glue(p.cloud(x, y, w), k(0xFFFFE9CF)) }
            s.town -> { var x = -930f; var i = 0; while (x < 930f) { val w = 105f + (i * 47 % 70); val h = 300f + (i * 71 % 150); val c = Paper.mix(listOf(k(0xFFD8896A), k(0xFF7FA7AE), k(0xFFE0B26A), k(0xFFA88BB0))[i % 4], if (dark) k(0xFF3A4674) else k(0xFFF3C894), 0.45f)
                p.glue(p.path { moveTo(x, 20f); lineTo(x, -h); when (i % 3) { 0 -> lineTo(x + w / 2, -h - 95f); 1 -> { lineTo(x + 22f, -h - 62f); lineTo(x + w - 22f, -h - 62f) } else -> { lineTo(x + w * 0.3f, -h); lineTo(x + w * 0.3f, -h - 50f); lineTo(x + w * 0.7f, -h - 50f); lineTo(x + w * 0.7f, -h) } }; lineTo(x + w, -h); lineTo(x + w, 20f); close() }, c)
                for (yy in 0..3) for (xx in intArrayOf(-1, 1)) p.flat(p.box(x + w / 2 + xx * w * 0.22f - 11f, -h + 34f + yy * 74f, x + w / 2 + xx * w * 0.22f + 11f, -h + 68f + yy * 74f, 3f), if ((i + yy + xx) % 3 == 0 || dark) k(0xFFFFD27A) else Paper.tone(c, 0.75f)); x += w - 6f; i++ } }
            s.shaft -> { p.flat(p.box(-180f, -780f, 180f, 10f), stone); p.bricks(-180f, -780f, 180f, 10f, stone, 30f, 6); for (q in intArrayOf(-1, 1)) p.glue(p.box(q * 160f - 22f, -780f, q * 160f + 22f, 10f), Paper.tone(stone, 0.90f), 0.6f)
                for (y in floatArrayOf(-545f, -372f)) for (q in intArrayOf(-1, 1)) p.window(q * 58f, y + 60f, 54f, 120f, true, arch = true)
                p.glue(p.path { moveTo(-84f, 20f); lineTo(-84f, -150f); arcTo(RectF(-84f, -234f, 84f, -66f), 180f, 180f); lineTo(84f, 20f); close() }, gold); p.flat(p.path { moveTo(-62f, 20f); lineTo(-62f, -148f); arcTo(RectF(-62f, -208f, 62f, -88f), 180f, 180f); lineTo(62f, 20f); close() }, k(0xFF6A4030)); p.line(0f, -206f, 0f, 10f, 6f, k(0xFF4B2C22)) }
            s.dial, s.dialSide -> { p.flat(p.box(-200f, -400f, 200f, 10f), Paper.tone(stone, 1.15f)); p.line(p.box(-184f, -386f, 184f, -14f, 10f), 9f, gold); for (x in intArrayOf(-1, 1)) for (y in floatArrayOf(-352f, -48f)) p.flat(p.star(x * 150f, y, 26f), gold); clock(p, -200f, 140f) }
            s.ledge -> p.flat(p.box(-230f, -450f, 230f, 10f), k(0xFFC2A675)); s.rim -> { p.flat(p.box(-220f, -40f, 220f, 10f), gold); for (x in -7..7) p.flat(p.circle(x * 30f, -14f, 8f), Paper.tone(gold, 0.75f)) }
            s.belfry -> { p.flat(p.box(-150f, -170f, 150f, 10f), stone); for (x in -1..1) { p.flat(p.path { moveTo(x * 92f - 33f, 0f); lineTo(x * 92f - 33f, -92f); arcTo(RectF(x * 92f - 33f, -134f, x * 92f + 33f, -68f), 180f, 180f); lineTo(x * 92f + 33f, 0f); close() }, k(0xFF4A3B46)) }; p.glue(p.path { moveTo(-32f, -26f); quadTo(-22f, -40f, -20f, -70f); quadTo(0f, -112f, 20f, -70f); quadTo(22f, -40f, 32f, -26f); close() }, gold, 0.5f); p.flat(p.circle(0f, -20f, 8f), Paper.tone(gold, 0.7f)) }
            s.spire -> { p.flat(p.poly(-185f, 2f, 0f, -433f, 185f, 2f), slate); p.tiles(-185f, -433f, 185f, 0f, slate, 32f); p.line(-184f, -2f, 184f, -2f, 14f, gold); p.window(0f, -90f, 46f, 70f, true, arch = true) }
            s.vane -> { p.line(0f, 10f, 0f, -190f, 8f, k(0xFF4A4550)); p.glue(p.poly(-70f, -118f, 20f, -118f, 20f, -138f, 74f, -108f, 20f, -78f, 20f, -98f, -70f, -98f, -52f, -108f), gold, 0.5f); p.glue(p.circle(0f, -188f, 12f), gold, 0.4f) }
            in s.front -> { val i = s.front.indexOf(a); val e = items.getOrNull(i); val col = s.COLOURS[i]; val wall = Paper.mix(col, k(0xFFFFF1D8), if (e == null) 0.72f else 0.42f)
                p.flat(p.poly(-130f, 10f, -130f, -340f, 0f, -470f, 130f, -340f, 130f, 10f), wall); for (q in intArrayOf(-1, 1)) p.line(q * 128f, -338f, 0f, -464f, 13f, k(0xFFFFF8EA)); p.line(-128f, -336f, 128f, -336f, 9f, k(0xFFFFF8EA))
                for (w in s.WIN) p.window(w[0], w[1], w[2], w[3], dark && i % 2 == 0)
                p.glue(p.path { moveTo(-34f, 10f); lineTo(-34f, -82f); arcTo(RectF(-34f, -116f, 34f, -48f), 180f, 180f); lineTo(34f, 10f); close() }, Paper.tone(col, 0.62f), 0.6f); p.flat(p.circle(20f, -44f, 6f), k(0xFFF6D27A))
                if (e != null) { p.glue(p.box(-112f, -182f, 112f, -106f, 14f), Paper.CREAM, 0.8f); p.text(e.time, 0f, -121f, Paper.title, 72f, if (e.soon) Paper.RED else Paper.INK, C, 208f, 44f, 1f) } }
            in s.lights -> if (items.getOrNull(s.lights.indexOf(a))?.soon == true) for (w in s.WIN) p.flat(p.box(w[0] - w[2] / 2, w[1] - w[3], w[0] + w[2] / 2, if (w[1] == -60f || w[1] == -352f) w[1] else w[1], 3f), k(0xFFFFB648))
            in s.side -> { val i = s.side.indexOf(a); val wall = Paper.mix(s.COLOURS[i], k(0xFFFFF1D8), if (items.getOrNull(i) == null) 0.72f else 0.42f); p.flat(p.box(-110f, -360f, 110f, 10f), wall); for (y in floatArrayOf(-190f, -54f)) p.window(0f, y, 56f, 76f, dark) }
            in s.roof -> { val c = Paper.tone(s.COLOURS[s.roof.indexOf(a)], 0.86f); p.flat(p.box(-140f, -210f, 140f, 4f), c); p.tiles(-140f, -210f, 140f, 0f, c, 28f) }
            s.tree -> { p.tree(0f, 0f, 330f, k(0xFF7DA04C), 6) }
            s.lamp -> { val c = k(0xFF38404E); p.line(0f, 10f, 0f, -215f, 10f, c); p.glue(p.box(-15f, -40f, 15f, 10f, 5f), c, 0.4f); p.glue(p.poly(-34f, -214f, -24f, -272f, 24f, -272f, 34f, -214f), k(0xFFFFDC8A), 0.5f); p.line(-34f, -214f, 34f, -214f, 8f, c); p.glue(p.poly(-30f, -270f, 0f, -296f, 30f, -270f), c, 0.4f) }
            s.bird -> p.glue(p.path { moveTo(-60f, 4f); quadTo(-30f, -44f, 0f, -4f); quadTo(26f, -46f, 60f, -8f); quadTo(26f, -14f, 6f, 22f); quadTo(-18f, 0f, -60f, 4f); close() }, k(0xFFFFFAEE), 0.6f)
            s.tram -> { val red = k(0xFFD0432F); p.flat(p.box(-200f, -168f, 200f, -14f, 16f), red); p.flat(p.box(-196f, -84f, 196f, -58f), k(0xFFFFF3DC)); for (q in -3..2) p.window(q * 60f + 30f, -92f, 44f, 58f, true); p.flat(p.box(-200f, -190f, 200f, -166f, 8f), k(0xFFFFF3DC)); for (q in intArrayOf(-1, 1)) { p.flat(p.circle(q * 118f, -16f, 22f), k(0xFF38404E)); p.flat(p.circle(q * 118f, -16f, 9f), k(0xFFB9BFC8)) }; p.text("7", 0f, -20f, Paper.title, 50f, k(0xFFFFF3DC), C, tall = 1f) }
            s.tramSide -> { p.flat(p.box(-65f, -190f, 65f, -14f, 10f), k(0xFFD0432F)); p.window(0f, -92f, 84f, 58f, true) }
            s.tramTop -> p.flat(p.box(-200f, -140f, 200f, 0f), k(0xFFFFF3DC))
            s.letters -> { val t = day.replaceFirstChar { it.uppercase() }; val pen = p.pen(Paper.title, 236f); val w0 = pen.measureText(t); val z = min(236f, 236f * 1400f / w0); val w = w0 * z / 236f; p.flat(p.box(-w / 2 - 20f, -36f, w / 2 + 20f, 20f, 24f), Paper.CREAM); p.letters(t, 0f, -44f, z, k(0xFF7B5A94), 38f, 1.02f) }
        }
    }
}

/** A roundabout that goes round with the music: horses, bulbs, organ pipes that rise with the notes. */
class MusicPop(val on: Boolean, val title: String, val artist: String, val art: Bitmap?, val playing: Boolean, val done: Float, val total: String) : PopUp(Set) {
    object Set : Spread("musica") {
        val sky = art(1.84f, 1.40f, den = 450f)
        val pipes = List(5) { art(0.30f, 0.62f + 0.13f * it, den = 440f) }
        val base = art(side(0.53f, 12), 0.11f, den = 520f); val floor = art(1.10f, 1.10f, den = 340f, x = -0.55f)
        val roof = art(side(0.55f, 12), 0.61f, den = 560f); val frill = art(side(0.55f, 12), 0.15f, -0.15f, 600f); val drum = art(side(0.19f, 6), 0.74f, den = 520f); val top = art(0.24f, 0.34f, den = 520f)
        val horse = List(3) { art(0.34f, 0.74f, -0.20f, 620f) }; val star = art(0.18f, 0.18f, -0.09f, 520f); val note = List(2) { art(0.17f, 0.24f, -0.12f, 560f) }
        val cover = art(0.44f, 0.50f, den = 640f); val prop = art(0.12f, 0.44f, den = 300f)
        val bunting = art(1.80f, 0.20f, den = 480f); val grass = art(1.92f, 0.10f, den = 420f)
        const val CY = 0.32f
        init {
            vee(sky, 0.60f, 0.10f)
            for (i in 0..4) for (q in intArrayOf(-1, 1)) stand(pipes[i], q * (0.13f + 0.185f * i), 0.545f - 0.02f * i, -0.10f, g = group(BEAT, tall = 0.7f) { band = i % 2; amp = 0.16f })
            // everything on the platform turns with it
            fun turn(move: Int = SPIN, b: Group.() -> Unit = {}) = group(move, tall = 0.6f) { ay = CY; spin = 0.32f; b() }
            val g = turn(); val z0 = 0.11f
            ring(base, 0f, CY, 0f, 0.53f, 0.53f, 0.11f, 12, g); flat(floor, 0f, CY - 0.55f, z0, g).whole = true
            ring(drum, 0f, CY, z0, 0.19f, 0.19f, 0.74f, 6, g)
            for (i in 0 until 6) { val a = i * PIF / 3 + 0.3f; stand(horse[i % 3], sin(a) * 0.40f, CY - cos(a) * 0.40f, z0 + 0.24f, a, turn(RIDE)).also { it.both = true; it.whole = true } }
            val zr = z0 + 0.86f; ring(frill, 0f, CY, zr, 0.55f, 0.55f, 0.15f, 12, g); for (p in pieces.takeLast(12)) { p.shell = false; p.both = true }
            ring(roof, 0f, CY, zr, 0.55f, 0.04f, 0.33f, 12, g); slices(top, 0f, CY, zr + 0.30f, 2, 0f, g)
            for ((i, q) in listOf(v(-0.84f, 0.20f, 1.12f), v(0.82f, 0.26f, 1.20f), v(-0.56f, 0.40f, 1.42f), v(0.52f, 0.42f, 1.46f)).withIndex()) stand(note[i % 2], q[0], q[1], q[2], g = group(BOB) { late = 0.3f; amp = 1.8f; ax = q[0]; ay = q[1] }).also { it.both = true; it.whole = true }
            vee(grass, -0.20f, -0.04f)
            done()
        }
    }
    override fun page(p: Paper) {
        ground(p, k(0xFF7FB0A0), k(0xFF92BF8E)); p.flat(p.path { addOval(RectF(-760f, -720f, 760f, 330f), Path.Direction.CW) }, k(0xFFE9D3A2))
        val ink = k(0xFFA8362F); p.panels(ink)
        if (!on) { p.text("Sin música", -500f, 500f, Paper.title, 130f, align = C, room = 820f); p.text("Pon algo y el tiovivo arranca", -500f, 640f, Paper.medium, 72f, Paper.SOFT, C, 830f, 50f) }
        else {
            // the sleeve on the left, the words beside it
            val r = RectF(-905f, 300f, -575f, 738f); p.flat(p.box(r.left - 12f, r.top - 14f, r.right + 12f, r.bottom + 14f, 14f), Paper.tone(ink, 0.9f)); if (art != null) p.picture(art, r) else sleeve(p, r)
            val q = p.pen(Paper.title, 80f); val ls = p.words(title, q, 440f); val y0 = if (ls.size > 1) 380f else 440f
            ls.forEachIndexed { i, l -> p.text(l, -535f, y0 + i * 102f, Paper.title, if (ls.size > 1) 80f else 92f, ink, room = 442f, least = 58f) }
            p.text(artist, -535f, y0 + (ls.size - 1) * 102f + 98f, Paper.bold, 66f, Paper.SOFT, room = 432f, least = 48f)
            if (total.isNotEmpty()) p.text(total, -105f, 735f, Paper.medium, 60f, Paper.SOFT, R)
        }
        p.bar(110f, 890f, 716f, if (on) done else 0f, ink, 34f)
        val by = BY; for (g in intArrayOf(-1, 1)) { val x = 500f + g * 270f; p.flat(p.poly(x - g * 52f, by - 74f, x, by, x - g * 52f, by + 74f), Paper.INK); p.flat(p.poly(x, by - 74f, x + g * 52f, by, x, by + 74f), Paper.INK) }
        p.flat(p.path { addOval(RectF(386f, by - 146f, 614f, by + 146f), Path.Direction.CW) }, ink)
        if (playing) for (g in intArrayOf(-1, 1)) p.flat(p.box(500f + g * 32f - 17f, by - 66f, 500f + g * 32f + 17f, by + 66f, 7f), Paper.CREAM) else p.flat(p.poly(464f, by - 76f, 566f, by, 464f, by + 76f), Paper.CREAM)
    }
    companion object { const val BY = 470f }
    // it only goes round while there is music
    init { Set.pace = if (playing) 1f else 0f }
    private fun sleeve(p: Paper, r: RectF) { p.flat(p.box(r.left, r.top, r.right, r.bottom), k(0xFFE9A63A)); p.c.save(); p.c.translate(r.centerX(), r.centerY()); p.c.scale(1f, r.height() / r.width()); val q = r.width() * 0.44f; p.glue(p.circle(0f, 0f, q), k(0xFF26242C)); for (x in floatArrayOf(0.85f, 0.7f, 0.55f)) p.line(p.circle(0f, 0f, q * x), 3f, k(0xFF45424E)); p.glue(p.circle(0f, 0f, q * 0.36f), k(0xFFD0432F)); p.flat(p.circle(0f, 0f, 9f), Paper.CREAM); p.c.restore() }

    override fun cut(p: Paper, a: Art) {
        val s = Set; val red = k(0xFFCB3F34); val cream = k(0xFFFFF1D6); val gold = k(0xFFE2AE48); val teal = k(0xFF2F8C94)
        when (a) {
            s.sky -> { p.fan(915f, 1385f, k(0xFF4B3B78), k(0xFF5D4A92), gold); val r = Random(6); for (i in 0..36) { val t = 0.1f + r.nextFloat() * 2.9f; val q = 0.42f + r.nextFloat() * 0.36f; p.glue(p.star(cos(t) * 915f * q, -200f - sin(t) * 1150f * q, 12f + r.nextFloat() * 22f), k(0xFFFFE39A), 0.4f) } }
            in s.pipes -> { val i = s.pipes.indexOf(a); val h = a.h * 1000f; for (q in intArrayOf(-1, 1, 0)) { val x = q * 74f; val t = h - 20f - abs(q) * 70f; val c = listOf(gold, k(0xFFE9C06A))[(i + q + 2) % 2]; p.glue(p.path { moveTo(x - 44f, 20f); lineTo(x - 44f, -t + 34f); quadTo(x, -t - 22f, x + 44f, -t + 34f); lineTo(x + 44f, 20f); close() }, c); p.flat(p.path { addOval(RectF(x - 34f, -t + 8f, x + 34f, -t + 38f), Path.Direction.CW) }, Paper.tone(c, 0.55f)); p.flat(p.box(x - 30f, -t + 80f, x - 16f, 0f, 7f), Paper.tone(c, 1.45f)); p.flat(p.path { moveTo(x - 24f, -t * 0.55f); lineTo(x + 24f, -t * 0.55f); lineTo(x, -t * 0.55f - 74f); close() }, Paper.tone(c, 0.5f)) } }
            s.base -> { val w = a.w * 500f + 2f; p.flat(p.box(-w, -112f, w, 10f), red); p.flat(p.box(-w, -112f, w, -94f), gold); p.flat(p.box(-w, -14f, w, 10f), gold); p.glue(p.star(0f, -54f, 34f), k(0xFFFFE39A), 0.6f); for (q in intArrayOf(-1, 1)) p.flat(p.circle(q * w * 0.62f, -54f, 11f), cream) }
            s.floor -> { p.flat(p.path { for (i in 0 until 12) { val t = (i + 0.5f) * PIF / 6; val x = sin(t) * 549f; val y = -550f - cos(t) * 549f; if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }, k(0xFFD9A066)); for (r in floatArrayOf(490f, 270f)) p.line(p.circle(0f, -550f, r), 14f, k(0xFFB97E48), true); for (i in 0 until 12) { val t = i * PIF / 6; p.line(sin(t) * 270f, -550f - cos(t) * 270f, sin(t) * 490f, -550f - cos(t) * 490f, 8f, k(0xFFB97E48)) } }
            s.roof -> { val w = a.w * 500f; val u = w * 0.04f / 0.55f; val hh = a.h * 1000f - 2f; val c = p.path { moveTo(-w - 1f, 2f); lineTo(-u, -hh); lineTo(u, -hh); lineTo(w + 1f, 2f); close() }; p.flat(c, cream); p.flat(p.path { moveTo(-w - 1f, 2f); lineTo(-u, -hh); lineTo(0f, -hh); lineTo(0f, 2f); close() }, red); p.line(-w, -3f, w, -3f, 14f, gold); for (q in floatArrayOf(-0.5f, 0.5f)) p.glue(p.circle(q * w, -52f, 15f), k(0xFFFFE39A), 0.4f) }
            s.frill -> { val w = a.w * 500f; val b = p.path { moveTo(-w - 1f, 0f); lineTo(-w - 1f, 92f); arcTo(RectF(-w - 1f, 40f, 0f, 142f), 180f, -180f); arcTo(RectF(0f, 40f, w + 1f, 142f), 180f, -180f); lineTo(w + 1f, 0f); close() }; p.glue(b, teal, 0.7f); p.flat(p.box(-w, 0f, w, 24f), gold); for (q in floatArrayOf(-0.5f, 0.5f)) { p.glue(p.circle(q * w, 74f, 24f), cream, 0.5f); p.flat(p.circle(q * w, 74f, 13f), red) } }
            s.drum -> { val w = a.w * 500f + 1f; p.flat(p.box(-w, -740f, w, 10f), cream); p.line(p.box(-w + 14f, -724f, w - 14f, -14f, 10f), 9f, gold); val r = RectF(-w + 28f, -400f, w - 28f, -400f + 2 * w - 56f); if (art != null) p.picture(art, r) else sleeve(p, r); for (y in floatArrayOf(-640f, -490f, -130f)) p.glue(p.star(0f, y, 30f), red, 0.5f) }
            s.top -> { p.line(0f, 10f, 0f, -330f, 12f, gold); p.glue(p.circle(0f, -60f, 38f), gold); p.flag(6f, -326f, 104f, red); p.glue(p.circle(0f, -330f, 13f), gold, 0.4f) }
            in s.horse -> { val i = s.horse.indexOf(a); val c = listOf(cream, k(0xFFE9B7A0), k(0xFFB8CFD8))[i]; val m = listOf(red, k(0xFF7B4A8C), teal)[i]; val f = 1f
                p.line(0f, 200f, 0f, -540f, 15f, gold); for (y in -26..10) p.line(-6f, y * 20f - 6f, 6f, y * 20f + 6f, 5f, k(0xFFB9822E))
                // tail, legs, body, neck and head
                p.glue(p.path { moveTo(-104f, -40f); cubicTo(-170f, -50f, -160f, 30f, -150f, 70f); cubicTo(-130f, 40f, -120f, 10f, -92f, -4f); close() }, m, 0.7f)
                for ((x0, x1, y1) in listOf(Triple(-70f, -118f, 96f), Triple(-46f, -30f, 112f), Triple(50f, 34f, 100f), Triple(74f, 128f, 74f))) p.glue(p.path { moveTo(x0 - 22f, 10f); lineTo(x1 - 11f, y1); lineTo(x1 + 15f, y1); lineTo(x0 + 24f, 10f); close() }, Paper.tone(c, 0.92f), 0.6f)
                p.glue(p.path { moveTo(-112f, -20f); cubicTo(-110f, -74f, -40f, -58f, 20f, -58f); cubicTo(50f, -70f, 62f, -110f, 78f, -146f); lineTo(86f, -176f); lineTo(102f, -152f); cubicTo(130f, -140f, 150f, -112f, 158f, -92f); cubicTo(156f, -76f, 138f, -72f, 124f, -80f); cubicTo(112f, -84f, 108f, -70f, 108f, -40f); cubicTo(108f, 20f, 70f, 40f, 0f, 38f); cubicTo(-70f, 40f, -112f, 30f, -112f, -20f); close() }, c)
                p.glue(p.path { moveTo(84f, -168f); cubicTo(50f, -160f, 30f, -110f, 14f, -64f); cubicTo(40f, -62f, 60f, -90f, 72f, -112f); cubicTo(74f, -130f, 80f, -140f, 90f, -148f); close() }, m, 0.6f); p.flat(p.circle(112f, -116f, 7f), Paper.INK)
                p.glue(p.path { moveTo(-56f, -64f); quadTo(-10f, -40f, 36f, -66f); lineTo(30f, 6f); quadTo(-10f, 22f, -50f, 6f); close() }, m, 0.7f); p.line(p.path { moveTo(-50f, 2f); quadTo(-10f, 16f, 30f, 2f) }, 8f, gold); p.line(p.path { moveTo(104f, -78f); lineTo(140f, -98f); moveTo(104f, -78f); lineTo(60f, -40f) }, 6f, gold); p.glue(p.star(72f, -18f, 20f), gold, 0.4f) }
            s.star -> p.glue(p.star(0f, 0f, 84f), k(0xFFFFE39A))
            in s.note -> { val c = if (a === s.note[0]) gold else k(0xFFF07A5E); p.glue(p.path { addOval(RectF(-72f, 44f, 2f, 100f), Path.Direction.CW); addRect(-15f, -104f, 2f, 74f, Path.Direction.CW); if (a === s.note[1]) { addOval(RectF(4f, 24f, 76f, 80f), Path.Direction.CW); addRect(59f, -114f, 76f, 54f, Path.Direction.CW); moveTo(-15f, -96f); lineTo(76f, -116f); lineTo(76f, -76f); lineTo(-15f, -56f); close() } else { moveTo(-8f, -104f); quadTo(8f, -50f, 52f, -32f); quadTo(62f, -4f, 40f, 24f); quadTo(46f, -16f, -8f, -42f); close() } }, c) }
            s.grass -> p.bush(-930f, 1860f, k(0xFF5C9468), 8)
        }
    }
}
