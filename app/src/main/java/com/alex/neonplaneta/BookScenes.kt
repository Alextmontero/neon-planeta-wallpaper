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

/** A castle over its village, under the sky of the moment: a balloon, clouds with rain on threads, a sun that turns. */
class WeatherPop(val hour: String, val date: String, val place: String?, val now: WidgetData.Now?, val phase: Double) : PopUp(Set) {
    object Set : Spread("tiempo") {
        val sky = art(1.84f, 1.40f, den = 470f); val mount = art(1.86f, 0.76f, den = 520f)
        val rays = art(0.62f, 0.62f, -0.31f, 520f); val face = art(0.42f, 0.42f, -0.21f, 640f)
        val cloudA = art(0.60f, 0.34f, -0.11f, 540f); val cloudB = art(0.42f, 0.25f, -0.08f, 540f); val rain = art(0.44f, 0.44f, -0.44f, 520f)
        val bank = art(1.02f, 0.125f, den = 560f); val bankSide = art(0.50f, 0.125f, den = 420f); val bankTop = art(1.02f, 0.50f, den = 420f)
        val keep = art(0.26f, 0.60f, den = 620f); val keepTop = art(0.33f, 0.385f, den = 560f)
        val tower = art(side(0.072f, 6), 0.50f, den = 620f); val towerTop = art(side(0.098f, 6), 0.275f, den = 560f); val high = art(side(0.060f, 6), 0.86f, den = 560f); val highTop = art(side(0.086f, 6), 0.292f, den = 560f)
        val wall = art(0.40f, 0.25f, den = 620f); val gate = art(0.26f, 0.32f, den = 640f)
        val flag = art(0.15f, 0.20f, 0f, 520f, x = -0.008f)
        val front = List(3) { art(0.19f, 0.26f, den = 640f) }; val side = List(3) { art(0.16f, 0.15f, den = 520f) }; val roof = List(3) { art(0.21f, 0.182f, den = 520f) }
        val pine = art(0.20f, 0.36f, den = 520f); val tree = art(0.24f, 0.32f, den = 520f)
        val balloon = art(0.36f, 0.56f, den = 620f)
        val letters = art(1.20f, 0.31f, den = 640f); val bush = art(1.92f, 0.12f, den = 480f)
        init {
            vee(sky, 0.55f, 0.13f)
            stand(rays, 0.46f, 0.50f, 1.02f, g = group(TURN) { spin = 0.10f; late = 0.75f }).also { it.whole = true; it.pinX = 0f; it.pinZ = 0f }
            stand(face, 0.46f, 0.475f, 1.02f, g = group(BOB) { late = 0.75f; amp = 0.3f }).whole = true
            vee(mount, 0.44f, 0.12f)
            // the castle: a keep set cornerwise on the spine, turrets, and the wall with its gate
            block(bank, bankSide, bankTop, 0f, 0.19f, 1.02f, 0.50f, 0.12f); val b = 0.12f
            val g = group(tall = 0.6f); ring(keep, 0f, 0.25f, b, 0.13f, 0.13f, 0.60f, 4, g, PIF / 4); ring(keepTop, 0f, 0.25f, b + 0.555f, 0.165f, 0f, 0.35f, 4, g, PIF / 4)
            for ((x, y) in listOf(-0.40f to 0.16f, 0.40f to 0.16f)) { val q = group(tall = 0.5f); ring(tower, x, y, b, 0.072f, 0.072f, 0.46f, 6, q, PIF / 6); ring(towerTop, x, y, b + 0.45f, 0.098f, 0f, 0.257f, 6, q, PIF / 6) }
            for ((x, y) in listOf(-0.20f to 0.40f, 0.23f to 0.38f)) { val q = group(tall = 0.8f); val z = b + if (x < 0) 0f else -0.16f; ring(high, x, y, z, 0.060f, 0.060f, 0.86f, 6, q, PIF / 6); ring(highTop, x, y, z + 0.845f, 0.086f, 0f, 0.28f, 6, q, PIF / 6) }
            val w = group(tall = 0.3f); stand(wall, -0.225f, 0.075f, b, -0.36f, w); stand(wall, 0.225f, 0.075f, b, 0.36f, w); stand(gate, 0f, 0.012f, b, g = w)
            for ((x, y, z) in listOf(v(0f, 0.25f, 0.895f), v(-0.40f, 0.16f, 0.70f), v(0.40f, 0.16f, 0.70f), v(-0.20f, 0.40f, 1.115f), v(0.23f, 0.38f, 0.955f))) stand(flag, x, y, z + b, g = group(SWAY) { ax = x; ay = y; amp = 0.9f }).also { it.both = true; it.whole = true }
            // the village at its feet
            for ((i, q) in listOf(floatArrayOf(-0.70f, 0.13f, 0.35f), floatArrayOf(-0.52f, -0.02f, 0.12f), floatArrayOf(-0.86f, -0.03f, 0.25f), floatArrayOf(0.68f, 0.14f, -0.30f), floatArrayOf(0.54f, -0.03f, -0.16f), floatArrayOf(0.85f, 0.00f, -0.28f)).withIndex()) house(front[i % 3], side[i % 3], roof[(i + 1) % 3], q[0], q[1], 0.19f, 0.16f, 0.15f, 0.11f, q[2])
            for (q in listOf(v(-0.60f, 0.30f, 0f), v(-0.86f, 0.30f, 0f), v(0.58f, 0.29f, 0f), v(0.88f, 0.27f, 0f), v(-0.37f, 0.02f, 0f), v(0.70f, 0.02f, 0f))) slices(pine, q[0], q[1], 0f, 2, 0.4f + q[0])
            slices(tree, -0.69f, -0.03f, 0f, 2, 0.5f); slices(tree, 0.38f, 0.01f, 0f, 2, 0.3f)
            for ((i, q) in listOf(v(-0.60f, 0.40f, 1.18f), v(-0.10f, 0.46f, 1.45f), v(0.78f, 0.22f, 0.86f)).withIndex()) {
                val c = group(DRIFT) { late = 0.10f }; val a = if (i % 2 == 0) cloudA else cloudB; stand(a, q[0], q[1], q[2], g = c).whole = true; stand(if (i % 2 == 0) cloudB else cloudA, q[0] + (if (i == 2) -0.13f else 0.15f), q[1] + 0.07f, q[2] + 0.07f, g = c).whole = true
                stand(rain, q[0], q[1] + 0.035f, q[2] - 0.03f, g = group(SWING, tall = 0.4f)).also { it.whole = true; it.pinX = 0f; it.pinZ = 0f }
            }
            slices(balloon, -0.66f, 0.02f, 0.62f, 3, 0.2f, group(BOB) { ax = -0.66f; ay = 0.02f; spin = 0.30f; late = 0.55f; amp = 1.3f })
            vee(bush, -0.115f, -0.05f); vee(letters, -0.19f, -0.05f)
            done()
        }
    }
    private val kind = now?.let { Icons.kindFor(it.code) } ?: Icons.Kind.PARTLY
    private val day = now?.day ?: true
    private val wet = kind == Icons.Kind.RAIN || kind == Icons.Kind.STORM; private val snow = kind == Icons.Kind.SNOW
    private val grass = if (snow) k(0xFFDDE8EE) else if (day) k(0xFF86AF5C) else k(0xFF47705F)
    private fun dim(c: Int) = if (day) c else Paper.mix(c, k(0xFF32406B), 0.34f)

    override fun page(p: Paper) {
        ground(p, Paper.mix(grass, k(0xFFBFD9D6), 0.30f), grass)
        p.line(p.path { moveTo(0f, 20f); cubicTo(-30f, 120f, 60f, 160f, 0f, 300f) }, 110f, Paper.mix(grass, k(0xFFF0DDB4), 0.75f)); p.line(p.path { moveTo(-900f, 130f); cubicTo(-500f, 60f, -300f, 150f, 0f, 110f); cubicTo(300f, 90f, 500f, 150f, 900f, 110f) }, 46f, Paper.mix(grass, k(0xFFF0DDB4), 0.6f))
        val ink = k(0xFF2F6E8E); p.panels(ink)
        if (place == null || now == null) {
            p.text(if (place == null) "Elige tu ciudad" else "Mirando el cielo…", -500f, 500f, Paper.title, 98f, ink, C, 820f); p.text(if (place == null) "en los ajustes del fondo" else place, -500f, 640f, Paper.medium, 76f, Paper.SOFT, C, 820f)
            p.text(date, 500f, 560f, Paper.title, 110f, ink, C); return
        }
        val tw = p.text("${now.temp}°", -900f, 505f, Paper.title, 250f, tint(now.temp), tall = 1.15f)
        val room = 800f - tw - 30f
        p.text(place, -100f, 385f, Paper.title, 86f, ink, R, room, 58f); p.text(date, -100f, 485f, Paper.bold, 72f, Paper.SOFT, R, room, 54f)
        p.line(-890f, 575f, -110f, 575f, 5f, ink)
        val r = if (now.hi != null && now.lo != null) "${now.hi}° / ${now.lo}°" else ""; val rw = if (r.isEmpty()) 0f else p.text(r, -100f, 715f, Paper.bold, 84f, Paper.SOFT, R)
        p.text(Icons.describe(now.code), -895f, 715f, Paper.title, 98f, Paper.RED, L, 790f - rw - 20f, 62f)
        now.slots.take(4).forEachIndexed { i, s -> val x = 165f + i * 223f
            if (i > 0) p.line(x - 111f, 330f, x - 111f, 730f, 3f, 0x442F6E8E)
            p.text("${s.hour} h", x, 385f, Paper.bold, 70f, Paper.SOFT, C, 210f); p.icon(Icons.kindFor(s.code), s.day, x, 510f, 82f); p.text("${s.temp}°", x + 8f, 730f, Paper.title, 116f, align = C, room = 215f) }
    }
    private fun tint(t: Int) = when { t < 8 -> k(0xFF2F6FA8); t < 18 -> k(0xFF2D8B80); t < 28 -> k(0xFFD9772B); else -> k(0xFFC93B2B) }

    private fun stone(p: Paper, w: Float, h: Float, teeth: Int, col: Int, seed: Int) {
        val b = p.path { moveTo(-w / 2, 20f); lineTo(-w / 2, -h); val s = w / (teeth * 2 - 1); for (i in 0 until teeth) { val x = -w / 2 + i * 2 * s; lineTo(x, -h); lineTo(x + s, -h); lineTo(x + s, -h + s * 0.9f); if (i < teeth - 1) lineTo(x + 2 * s, -h + s * 0.9f) }; lineTo(w / 2, 20f); close() }
        p.glue(b, col); p.bricks(-w / 2, -h, w / 2, 20f, col, seed = seed)
    }
    private fun spire(p: Paper, w: Float, h: Float, col: Int, d: Float) { p.flat(p.poly(-w / 2, 2f, 0f, -h, w / 2, 2f), col); p.tiles(-w / 2, -h, w / 2, 0f, col, d); p.line(p.path { moveTo(-w / 2, 0f); lineTo(w / 2, 0f) }, 12f, k(0xFFE8BE5A), true) }

    override fun cut(p: Paper, a: Art) {
        val s = Set; val wall = dim(k(0xFFF0E2C6)); val blue = dim(k(0xFF2F6FA0)); val red = dim(k(0xFFC2503B))
        val grey = when (kind) { Icons.Kind.STORM -> k(0xFF69718A); Icons.Kind.RAIN -> k(0xFFB4C0CE); Icons.Kind.CLOUD, Icons.Kind.FOG -> k(0xFFD3DAE0); else -> k(0xFFF6F4EE) }
        when (a) {
            s.sky -> {
                val (x, y, rim) = when { !day -> Triple(0xFF2C3A6B, 0xFF36477F, 0xFFE2B65A); kind == Icons.Kind.STORM -> Triple(0xFF55617F, 0xFF66738F, 0xFF3E4966); kind == Icons.Kind.RAIN -> Triple(0xFF7FA3B8, 0xFF93B4C5, 0xFFF1ECDD); snow -> Triple(0xFFA9C4D4, 0xFFBDD3DF, 0xFFFFFFFF); kind == Icons.Kind.CLOUD || kind == Icons.Kind.FOG -> Triple(0xFF9DB8C6, 0xFFB0C7D2, 0xFFF4F0E4); else -> Triple(0xFF58AECB, 0xFF76C2D8, 0xFFFFF3D6) }
                p.fan(915f, 1385f, k(x), k(y), k(rim))
                if (!day && !wet) { val r = Random(7); for (i in 0..34) { val t = r.nextFloat() * PIF; val q = 0.45f + r.nextFloat() * 0.34f; p.glue(p.star(cos(t) * 915f * q, -200f - sin(t) * 1150f * q, 12f + r.nextFloat() * 20f), k(0xFFF9DE8C), 0.4f) } }
                if (day && kind == Icons.Kind.RAIN) for ((i, q) in listOf(0xFFD9604C, 0xFFEBA23E, 0xFFF3D264, 0xFF7DB46A, 0xFF4F93C0).withIndex()) p.line(p.path { addArc(RectF(-640f + i * 46f, -1090f + i * 46f, 640f - i * 46f, 190f - i * 46f), 180f, 180f) }, 44f, k(q), true)
            }
            s.rays -> if (sunny()) { p.glue(p.path { for (i in 0 until 18) { val t = i * PIF / 9; val r = if (i % 2 == 0) 300f else 248f; moveTo(cos(t - 0.15f) * 170f, sin(t - 0.15f) * 170f); lineTo(cos(t) * r, sin(t) * r); lineTo(cos(t + 0.15f) * 170f, sin(t + 0.15f) * 170f); close() }; addCircle(0f, 0f, 178f, Path.Direction.CW) }, k(0xFFE8932E)); p.hole(p.circle(0f, 0f, 120f)) }
                else if (!day && !wet) p.glue(p.path { for (i in 0 until 24) { val t = i * PIF / 12; addCircle(cos(t) * 268f, sin(t) * 268f, 15f, Path.Direction.CW) } }, k(0xFFE9C468), 0.5f)
            s.face -> if (sunny()) { p.glue(p.circle(0f, 0f, 196f), k(0xFFF5B93C)); p.glue(p.circle(0f, 0f, 162f), k(0xFFF9CF63))
                for (q in intArrayOf(-1, 1)) { p.flat(p.circle(q * 62f, -26f, 17f), k(0xFF9A5B1E)); p.flat(p.circle(q * 100f, 30f, 28f), k(0xFFF2A145)) }; p.line(p.path { moveTo(-62f, 38f); quadTo(0f, 100f, 62f, 38f) }, 14f, k(0xFF9A5B1E)) }
                else if (!day && !wet) p.moon(0f, 0f, 198f, phase, false)
            s.mount -> {
                val far = if (snow) k(0xFFB9CEDB) else dim(k(0xFF7FA9B8)); val mid = if (snow) k(0xFFD2E0E8) else dim(k(0xFF5F9484))
                for ((x, h, w) in listOf(Triple(-690f, 560f, 330f), Triple(-330f, 700f, 360f), Triple(180f, 640f, 340f), Triple(560f, 730f, 370f), Triple(840f, 470f, 260f))) {
                    p.glue(p.path { moveTo(x - w, 20f); lineTo(x - w * 0.42f, -h * 0.58f); lineTo(x - w * 0.24f, -h * 0.66f); lineTo(x, -h); lineTo(x + w * 0.26f, -h * 0.68f); lineTo(x + w * 0.46f, -h * 0.55f); lineTo(x + w, 20f); close() }, far)
                    p.glue(p.path { moveTo(x - w * 0.26f, -h * 0.70f); lineTo(x, -h - 4f); lineTo(x + w * 0.27f, -h * 0.70f); lineTo(x + w * 0.14f, -h * 0.76f); lineTo(x + w * 0.05f, -h * 0.67f); lineTo(x - w * 0.06f, -h * 0.76f); lineTo(x - w * 0.15f, -h * 0.66f); close() }, dim(k(0xFFFBFAF4)), 0.6f)
                    p.wash(p.poly(x, -h, x + w * 0.26f, -h * 0.68f, x + w, 20f, x + 30f, 20f), -h, 0f, 0x22203050, 0x18203050)
                }
                p.glue(p.hills(-930f, 930f) { 250f + 80f * sin(it * 0.0052f + 1f) + 26f * sin(it * 0.013f) }, mid); p.glue(p.hills(-930f, 930f) { 150f + 50f * sin(it * 0.0047f + 3.4f) }, Paper.mix(mid, grass, 0.55f))
            }
            s.cloudA, s.cloudB -> { val w = a.w * 1000f / 2 - 14f; if (kind != Icons.Kind.CLEAR || a === s.cloudB) { val b = p.cloud(0f, 70f, w); p.glue(b, if (a === s.cloudA) Paper.tone(grey, 0.94f) else grey); p.c.save(); p.c.clipPath(b); p.flat(p.cloud(-w * 0.10f, 70f - w * 0.10f, w * 0.80f), Paper.tone(grey, 1.35f)); p.c.restore() } }
            s.rain -> if (wet || snow) { val r = Random(5)
                for (i in 0..3) { val x = -160f + i * 106f; val end = 330f + r.nextFloat() * 80f; p.line(x, 0f, x, end - 30f, 4f, k(0xFFF3EFE6)); var y = 90f + r.nextFloat() * 60f; var n = i
                    while (y < end) { if (snow) p.line(p.path { for (q in 0..2) { val t = q * PIF / 3 + 0.3f; moveTo(x - cos(t) * 23f, y - sin(t) * 23f); lineTo(x + cos(t) * 23f, y + sin(t) * 23f) } }, 9f, Color.WHITE)
                        else p.glue(p.path { moveTo(x, y - 36f); cubicTo(x + 8f, y - 16f, x + 22f, y - 4f, x + 20f, y + 11f); cubicTo(x + 18f, y + 31f, x - 18f, y + 31f, x - 20f, y + 11f); cubicTo(x - 22f, y - 4f, x - 8f, y - 16f, x, y - 36f); close() }, if (n % 2 == 0) k(0xFF2F7FC0) else k(0xFF6FB6E4), 0.6f); y += 92f; n++ } }
                if (kind == Icons.Kind.STORM) p.glue(p.poly(40f, 0f, -70f, 210f, 0f, 210f, -60f, 420f, 110f, 160f, 30f, 160f, 110f, 0f), k(0xFFF7C843)) }
            s.keep -> { stone(p, 260f, 595f, 4, wall, 3); p.glue(p.box(-132f, -520f, 132f, -500f), Paper.tone(wall, 0.82f), 0.6f); for (q in intArrayOf(-1, 1)) p.window(q * 58f, -400f, 38f, 76f, !day || wet, arch = true); p.window(0f, -230f, 50f, 104f, true, arch = true)
                p.glue(p.path { moveTo(-34f, -470f); lineTo(34f, -470f); lineTo(34f, -330f); lineTo(0f, -300f); lineTo(-34f, -330f); close() }, red, 0.6f); p.flat(p.star(0f, -400f, 24f), k(0xFFF3CB62)) }
            s.bank -> { p.flat(p.box(-510f, -125f, 510f, 10f), Paper.tone(grass, 0.86f)); p.bricks(-510f, -70f, 510f, 10f, k(0xFFB9AE98), 34f, 4)
                for (x in listOf(-430f, -300f, -170f, 180f, 310f, 440f)) p.bushAt(x, 0f, 62f, Paper.tone(grass, 0.98f)); p.flat(p.poly(-62f, 10f, -44f, -125f, 44f, -125f, 62f, 10f), k(0xFFE7D6B2)); for (q in 1..4) p.line(-62f + q * 4f, 8f - q * 27f, 62f - q * 4f, 8f - q * 27f, 5f, k(0xFFBFA77C)) }
            s.bankSide -> p.flat(p.box(-250f, -125f, 250f, 10f), Paper.tone(grass, 0.86f))
            s.bankTop -> { p.flat(p.box(-510f, -500f, 510f, 0f), Paper.tone(grass, 1.08f)); p.flat(p.poly(-46f, 0f, -40f, -90f, 40f, -90f, 46f, 0f), k(0xFFE7D6B2)) }
            s.keepTop -> spire(p, 330f, 383f, blue, 34f); s.towerTop -> spire(p, a.w * 1000, 273f, red, 22f); s.highTop -> spire(p, a.w * 1000, 290f, blue, 20f)
            s.tower -> { val w = a.w * 1000; p.flat(p.box(-w / 2, -500f, w / 2, 20f), wall); p.bricks(-w / 2, -500f, w / 2, 20f, wall, 22f, 5); p.window(0f, -330f, 22f, 60f, true, arch = true); p.flat(p.box(-w / 2, -420f, w / 2, -404f), Paper.tone(wall, 0.8f)) }
            s.high -> { val w = a.w * 1000; val c = Paper.tone(wall, 0.95f); p.flat(p.box(-w / 2, -860f, w / 2, 20f), c); p.bricks(-w / 2, -860f, w / 2, 20f, c, 22f, 8); p.window(0f, -720f, 22f, 60f, true, arch = true); p.flat(p.box(-w / 2, -800f, w / 2, -786f), Paper.tone(wall, 0.78f)) }
            s.wall -> { stone(p, 400f, 245f, 7, Paper.tone(wall, 0.97f), 11); for (q in -1..1) p.flat(p.box(q * 110f - 7f, -150f, q * 110f + 7f, -90f, 6f), k(0xFF4A4550)) }
            s.gate -> { stone(p, 256f, 312f, 4, Paper.tone(wall, 1.12f), 12)
                p.glue(p.path { moveTo(-74f, 20f); lineTo(-74f, -110f); arcTo(RectF(-74f, -184f, 74f, -36f), 180f, 180f); lineTo(74f, 20f); close() }, k(0xFF7A5238)); p.flat(p.path { moveTo(-56f, 20f); lineTo(-56f, -106f); arcTo(RectF(-56f, -162f, 56f, -50f), 180f, 180f); lineTo(56f, 20f); close() }, k(0xFF3A2A28)); for (q in -2..2) p.line(q * 22f, -150f + abs(q) * 10f, q * 22f, -52f, 6f, k(0xFFB9A98C)); p.line(-54f, -92f, 54f, -92f, 6f, k(0xFFB9A98C))
                p.glue(p.path { moveTo(-24f, -240f); lineTo(24f, -240f); lineTo(24f, -206f); quadTo(20f, -186f, 0f, -178f); quadTo(-20f, -186f, -24f, -206f); close() }, red, 0.5f) }
            s.flag -> { p.line(0f, 10f, 0f, -190f, 9f, k(0xFFB98A46)); p.flag(2f, -188f, 128f, if (day) red else k(0xFFE0694F)) }
            in s.front -> { val i = s.front.indexOf(a); val c = dim(listOf(k(0xFFF5DDB0), k(0xFFEFC8B0), k(0xFFE7E0CC))[i]); val b = p.poly(-95f, 10f, -95f, -150f, 0f, -260f, 95f, -150f, 95f, 10f); p.flat(b, c); val t = k(0xFF8A5B3B); for (q in intArrayOf(-1, 1)) { p.line(q * 91f, 10f, q * 91f, -148f, 9f, t); p.line(q * 92f, -148f, 0f, -252f, 9f, t) }; p.line(-92f, -146f, 92f, -146f, 8f, t)
                p.window(-44f, -62f, 40f, 46f, !day || wet || i == 1); p.window(0f, -166f, 30f, 36f, !day); p.glue(p.box(14f, -88f, 64f, 10f, 6f), dim(listOf(k(0xFF2F7F8C), k(0xFFB5432F), k(0xFF5E7E3C))[i]), 0.5f); p.flat(p.circle(54f, -40f, 5f), k(0xFFF6D27A)) }
            in s.side -> { val i = s.side.indexOf(a); val c = dim(listOf(k(0xFFF5DDB0), k(0xFFEFC8B0), k(0xFFE7E0CC))[i]); p.flat(p.box(-80f, -150f, 80f, 10f), c); p.line(-80f, -146f, 80f, -146f, 9f, k(0xFF8A5B3B)); p.window(0f, -50f, 44f, 50f, !day || wet) }
            in s.roof -> { val i = s.roof.indexOf(a); val c = if (snow) k(0xFFF4F8FA) else listOf(red, dim(k(0xFFD98B3F)), dim(k(0xFF8E4A5E)))[i]; p.flat(p.box(-105f, -182f, 105f, 2f), c); p.tiles(-105f, -182f, 105f, 0f, c, 28f) }
            s.pine -> p.pine(0f, 0f, 340f, if (snow) k(0xFF9DBBB4) else dim(k(0xFF3F7F5E))); s.tree -> p.tree(0f, 0f, 330f, if (snow) k(0xFFDCE8EC) else dim(k(0xFF7DAA4C)), 3)
            s.balloon -> if (kind != Icons.Kind.STORM) {
                val b = p.path { moveTo(-34f, -118f); cubicTo(-60f, -200f, -170f, -260f, -170f, -380f); cubicTo(-170f, -490f, -90f, -550f, 0f, -550f); cubicTo(90f, -550f, 170f, -490f, 170f, -380f); cubicTo(170f, -260f, 60f, -200f, 34f, -118f); close() }
                p.glue(b, k(0xFFD9533F)); p.c.save(); p.c.clipPath(b); for (q in listOf(0.62f to 0xFFF6EBD2, 0.30f to 0xFFE9A63A)) p.flat(p.path { val m = q.first; moveTo(-34f * m, -110f); cubicTo(-60f * m, -200f, -170f * m, -260f, -170f * m, -380f); cubicTo(-170f * m, -490f, -90f * m, -560f, 0f, -560f); cubicTo(90f * m, -560f, 170f * m, -490f, 170f * m, -380f); cubicTo(170f * m, -260f, 60f * m, -200f, 34f * m, -110f); close() }, k(q.second)); p.flat(p.box(-190f, -400f, 190f, -366f), k(0xFF2F7F8C)); p.c.restore()
                for (q in intArrayOf(-1, 1)) p.line(q * 32f, -120f, q * 26f, -64f, 5f, k(0xFF6B4A35)); p.glue(p.box(-36f, -122f, 36f, -106f, 5f), k(0xFF2F7F8C), 0.4f); p.glue(p.path { moveTo(-34f, -66f); lineTo(34f, -66f); lineTo(26f, -4f); lineTo(-26f, -4f); close() }, k(0xFFC48B52), 0.6f); p.line(-31f, -46f, 31f, -46f, 5f, k(0xFF9C6A3A)); p.line(-28f, -26f, 28f, -26f, 5f, k(0xFF9C6A3A)) }
            s.letters -> { val w = p.pen(Paper.title, 300f).measureText(hour); p.flat(p.box(-w / 2 - 20f, -40f, w / 2 + 20f, 20f, 24f), Paper.CREAM); p.letters(hour, 0f, -34f, 300f, k(0xFFC2402F), 42f, 1.02f) }
            s.bush -> p.bush(-930f, 1860f, if (snow) k(0xFFE6EEF2) else dim(k(0xFF5F9A48)))
        }
    }
    private fun sunny() = day && kind != Icons.Kind.STORM && kind != Icons.Kind.FOG && kind != Icons.Kind.CLOUD
}
