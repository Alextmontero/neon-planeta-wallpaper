package com.alex.neonplaneta

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES30 as G
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * "Lluvia en la ventana": a wet street out of focus behind a misted pane. The page is written in the mist with a
 * finger; drops land, join and run down, each one a small lens with the whole street upside down in it.
 */
class RainRenderer(ctx: Context) : SceneRenderer(ctx, "rain", 1180, 1040) {

    companion object {
        const val X = 130f; const val Y = 262f
        private const val CW = 720; private const val CH = 1544        // the street
        private const val MW = 360; private const val MH = 772         // the mist
        private val DOWN = floatArrayOf(2f / DW, 2f / DH, -1f, -1f)    // design units -> a texture with the same y
    }

    /** How hard it should rain, and what else is going on out there. Told by the service. */
    @Volatile var wet = 0.6f
    @Volatile var storm = false
    @Volatile var snow = false

    override val neverBlack = true
    private val sim = RainSim(System.nanoTime().toInt()).apply { x0 = X; x1 = X + 1180f; y0 = Y; y1 = Y + 1040f }
    private val rnd = Random(System.nanoTime())
    private var dayNow = -1f; private var life = 1f; private var calm = 0f
    private var turn = -1f; private var puff = 0f
    private var nextDrip = 3f; private var drips = 4
    private var clearDebt = 0f; private var beadDebt = 0f
    private var flash = 0f; private var nextFlash = 8f; private var again = 0
    private var beat = 0f
    private val marks = ArrayList<FloatArray>()
    private val feet = arrayOf(FloatArray(0), FloatArray(0))
    private val later = ConcurrentLinkedQueue<Pair<Boolean, FloatArray>>()

    private var cityTex = 0; private var cityFbo = 0; private var mistTex = 0; private var mistFbo = 0
    private var dropVao = IntArray(2); private var wipeVao = IntArray(2); private var lampVao = IntArray(2)

    override val lively get() = switching || sim.fastest > 25f || turn >= 0f || flash > 0.02f

    override fun setup() {
        prog("city", "quad.vert", "city.frag")
        prog("glass", "quad.vert", "glass.frag")
        prog("fade", "quad.vert", "fade.frag")
        tryProg("wipe", "wipe.vert", "wipe.frag")
        tryProg("drop", "drop.vert", "drop.frag")
        tryProg("lamp", "lamp.vert", "lamp.frag")
        for (n in listOf("lights", "sky")) { texs[n] = tex("$n.webp"); texs[n + "_s"] = tex("${n}_s.webp", mip = true) }
        texs["lut"] = lut("lut.png")
        dropVao = instanced(1 to 4, 2 to 2); wipeVao = instanced(1 to 4, 2 to 2); lampVao = instanced(1 to 4, 2 to 4)
        target(CW, CH, 8).let { cityTex = it[0]; cityFbo = it[1] }
        target(MW, MH, 1).let { mistTex = it[0]; mistFbo = it[1] }
        G.glClearColor(0f, 0f, 0f, 0f); G.glClear(G.GL_COLOR_BUFFER_BIT)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0)
        if (sim.drops.isEmpty()) { sim.rain = max(0.3f, wet); sim.settle() }
    }

    private fun target(w: Int, h: Int, levels: Int): IntArray {
        val t = newTex(mip = levels > 1); val f = IntArray(1)
        G.glTexStorage2D(G.GL_TEXTURE_2D, levels, G.GL_RGBA8, w, h)
        G.glGenFramebuffers(1, f, 0); G.glBindFramebuffer(G.GL_FRAMEBUFFER, f[0])
        G.glFramebufferTexture2D(G.GL_FRAMEBUFFER, G.GL_COLOR_ATTACHMENT0, G.GL_TEXTURE_2D, t, 0)
        val st = G.glCheckFramebufferStatus(G.GL_FRAMEBUFFER); if (st != G.GL_FRAMEBUFFER_COMPLETE) note("lienzo ${w}x$h incompleto ($st)")
        return intArrayOf(t, f[0])
    }

    /** The lowest points of the strokes: that is where the water gathers and drips from. */
    override fun painted(next: Boolean, page: Bitmap) {
        val w = 236; val h = 208
        val s = Bitmap.createScaledBitmap(page, w, h, true); val px = IntArray(w * h); s.getPixels(px, 0, w, 0, 0, w, h)
        val o = ArrayList<Float>()
        fun ink(x: Int, y: Int) = x in 0 until w && y in 0 until h && (px[y * w + x] ushr 24) > 120
        for (y in 0 until h - 1) for (x in 1 until w - 1) if (ink(x, y) && !ink(x, y + 1) && !ink(x - 1, y + 1) && !ink(x + 1, y + 1) && ink(x - 1, y) && ink(x + 1, y) && !ink(x - 3, y) && !ink(x + 3, y)) {
            // and only where nothing written lies further down, so that the water never runs over it
            var free = true; var v = y + 3; while (free && v < h) { for (u in -7..7) if (ink(x + u, v)) free = false; v += 2 }
            if (free) { o.add(X + (x + 0.5f) * 5f); o.add(Y + (y + 1) * 5f) }
        }
        later.add(next to o.toFloatArray())
    }

    // ================================================================= life

    override fun beginSwitch() { turn = 0f; calm = 0f; puff = 0f }
    override fun skipSwitch() { turn = -1f }
    override fun still() = !alive && calm > 2f && turn < 0f && abs(dayNow - day) < 0.002f

    override fun touched(x: Float, y: Float) {
        calm = 0f
        // the mark of a fingertip, and a little water that it gathered
        val a = rnd.nextFloat() * 0.8f - 0.4f
        marks.add(floatArrayOf(x - 12f, y - 6f, x + 14f, y + 10f + a * 10f, 46f, 1f))
        for (d in sim.drops) { val dx = d.x - x; val dy = d.y - y; if (dx * dx + dy * dy < 62f * 62f) d.dead = true }
        sim.drip(x + a * 30f, y + 50f, 9.5f, 140f + rnd.nextFloat() * 240f)
    }

    override fun step(dt: Float) {
        life += ((if (alive) 1f else 0f) - life) * min(1f, dt * 1.6f)
        dayNow = if (dayNow < 0f) day else dayNow + (day - dayNow).coerceIn(-dt * 0.4f, dt * 0.4f)
        calm += dt
        while (true) { val q = later.poll() ?: break; if (q.first) feet[1] = q.second else feet[0] = q.second }
        sim.wipes.clear()
        if (marks.isNotEmpty()) { sim.wipes.addAll(marks); marks.clear() }
        val go = alive || !still()
        if (go) {
            sim.rain += ((if (alive) wet else 0f) - sim.rain) * min(1f, dt * 0.25f)
            val n = if (dt > 0.02f) 2 else 1; repeat(n) { sim.step(dt / n) }
        }
        if (turn >= 0f) {
            turn += dt * speed
            puff = min(1f, turn / 0.5f)
            if (written() >= 1.02f) { turn = -1f; feet[0] = feet[1]; drips = 3 + rnd.nextInt(3); nextDrip = time + 0.4f; endSwitch() }
        } else {
            puff *= exp(-dt * 0.7f)
            // now and then a stroke lets go of a drop
            if (alive && time > nextDrip) {
                val f = feet[0]
                if (f.size >= 2) { val i = rnd.nextInt(f.size / 2) * 2; sim.drip(f[i], f[i + 1] + 4f, 6.5f + rnd.nextFloat() * 2.5f, 40f + rnd.nextFloat() * rnd.nextFloat() * 260f) }
                nextDrip = if (--drips > 0) time + 0.3f + rnd.nextFloat() * 1.4f else { drips = 1; time + 9f + rnd.nextFloat() * 22f }
            }
        }
        val b = bands?.takeIf { it.active && playing }
        val to = if (b != null) ((b.levels[0] + b.levels[1]) * 0.75f - 0.3f).coerceIn(0f, 1f) else 0f
        beat += (to - beat) * min(1f, dt * (if (to > beat) 16f else 5f))
        // lightning: one or two flashes close together
        flash *= exp(-dt * 9f)
        if (storm && alive && time > nextFlash) {
            flash = 0.7f + rnd.nextFloat() * 0.6f
            if (again == 0) { again = rnd.nextInt(3); nextFlash = time + if (again > 0) 0.08f + rnd.nextFloat() * 0.12f else 9f + rnd.nextFloat() * 25f } else { again--; nextFlash = time + if (again > 0) 0.10f else 9f + rnd.nextFloat() * 25f }
        }
    }

    private fun written() = (turn - 0.62f) / 1.35f
    private fun key(k: Float, a: FloatArray, b: FloatArray, c: FloatArray) = FloatArray(a.size) { if (k < 0.5f) a[it] + (b[it] - a[it]) * k * 2 else b[it] + (c[it] - b[it]) * (k * 2 - 1) }

    // ================================================================= picture

    override fun draw() {
        // night, dusk, day: lights and sky; colour of the sky; density and light of the mist; how dark the strokes
        val mix = key(dayNow, floatArrayOf(1f, 0f), floatArrayOf(0.85f, 0.28f), floatArrayOf(0.05f, 0.85f))
        val tint = key(dayNow, floatArrayOf(0.5f, 0.66f, 1.2f), floatArrayOf(0.55f, 0.72f, 1.25f), floatArrayOf(1f, 1f, 1f))
        val fog = key(dayNow, floatArrayOf(0.92f, 0.46f, 0.475f, 0.51f, 0.54f), floatArrayOf(0.92f, 0.36f, 0.39f, 0.46f, 0.45f), floatArrayOf(0.92f, 0.40f, 0.42f, 0.44f, 0.30f))
        G.glDisable(G.GL_DEPTH_TEST)
        street(mix, tint)
        mist()
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0); G.glViewport(0, 0, sw, sh); G.glDisable(G.GL_BLEND)
        var p = use("glass")
        bind(p, "uCity", 0, cityTex); bind(p, "uMist", 1, mistTex); bind(p, "uCur", 2, curTex); bind(p, "uNext", 3, nextTex)
        G.glUniform4f(p["uBox"], X, Y, 1f / ww, 1f / wh)
        G.glUniform4f(p["uPen"], if (turn >= 0f) written().coerceIn(0f, 1.05f) else 0f, if (turn >= 0f) turn * 2300f + 1f else -1f, 720f, 860f)
        G.glUniform4f(p["uFog"], fog[0], fog[1], fog[2], fog[3]); G.glUniform1f(p["uDeep"], fog[4]); G.glUniform1f(p["uPuff"], puff); G.glUniform1f(p["uT"], time)
        rect(p, 0f, 0f, DW, DH)
        if (has("drop")) {
            G.glEnable(G.GL_BLEND); G.glBlendFunc(G.GL_ONE, G.GL_ONE_MINUS_SRC_ALPHA)
            p = use("drop")
            bind(p, "uLights", 0, texs["lights_s"]!!); bind(p, "uSky", 1, texs["sky_s"]!!); bind(p, "uLut", 2, texs["lut"]!!, G.GL_TEXTURE_3D)
            G.glUniform4fv(p["uView"], 1, view, 0); G.glUniform4f(p["uMix"], mix[0], mix[1], flash, beat); G.glUniform3f(p["uTint"], tint[0], tint[1], tint[2])
            fb.clear(); var n = 0
            for (d in sim.drops) { if (n >= RainSim.MAX) break; fb.put(d.x).put(d.y).put(d.r * d.grow).put(d.long).put(if (d.vy > 1f) d.vx / d.vy * min(1f, d.vy / 80f) else 0f).put(d.seed); n++ }
            send(dropVao, 6, n)
        }
    }

    private fun send(v: IntArray, each: Int, n: Int) {
        if (n == 0) return
        fb.position(0)
        G.glBindVertexArray(v[0]); G.glBindBuffer(G.GL_ARRAY_BUFFER, v[1])
        G.glBufferData(G.GL_ARRAY_BUFFER, n * each * 4, fb, G.GL_STREAM_DRAW)
        G.glDrawArraysInstanced(G.GL_TRIANGLE_STRIP, 0, 4, n)
    }

    private fun over(p: Prog) { G.glUniform4fv(p["uView"], 1, DOWN, 0); G.glUniform4f(p["uRect"], 0f, 0f, DW, DH); G.glBindVertexArray(vao); G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 4) }

    /** The street, its cars and what falls in front of it, out of focus. */
    private fun street(mix: FloatArray, tint: FloatArray) {
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, cityFbo); G.glViewport(0, 0, CW, CH); G.glDisable(G.GL_BLEND)
        var p = use("city")
        bind(p, "uLights", 0, texs["lights"]!!); bind(p, "uSky", 1, texs["sky"]!!); bind(p, "uLut", 2, texs["lut"]!!, G.GL_TEXTURE_3D)
        G.glUniform4f(p["uMix"], mix[0], mix[1], flash, beat); G.glUniform3f(p["uTint"], tint[0], tint[1], tint[2]); G.glUniform1f(p["uT"], time)
        over(p)
        if (has("lamp")) {
            G.glEnable(G.GL_BLEND); G.glBlendFunc(G.GL_ONE, G.GL_ONE_MINUS_SRC_COLOR)
            p = use("lamp"); G.glUniform4fv(p["uView"], 1, DOWN, 0)
            fb.clear(); var n = 0
            fun lamp(x: Float, y: Float, w: Float, h: Float, r: Float, g: Float, b: Float, soft: Float) { fb.put(x).put(y).put(w).put(h).put(r).put(g).put(b).put(soft); n++ }
            val dim = 1f - 0.65f * dayNow
            for (i in 0 until 11) {
                val away = i % 2 == 1; val len = 250f; val v = 4.5f + 2f * ((i * 0.618f) % 1f)
                val far = (i * 41.7f + time * v * (if (away) 1f else -1f)).mod(len) + 8f
                val lane = (if (away) 1f else -1f) * (if (i % 3 == 0) 5.2f else 2.2f)
                val k = min(1f, (far - 8f) / 14f) * min(1f, (len - far) / 60f) * dim
                for (side in 0..1) {
                    val x = 720f + 1800f * ((lane + (side - 0.5f) * 1.24f + 1.2f) / far - 0.01f)
                    val e = min(1f, 900f / (far * far)) * 0.9f * k + 0.10f * k
                    val r = 1f; val g = if (away) 0.07f else 0.93f; val b = if (away) 0.04f else 0.80f
                    lamp(x, 1717f + 1800f * 12.8f / far, 42f, 42f, r * e, g * e, b * e, 0f)
                    lamp(x, 1737f + 1800f * 14.4f / far, 26f, 60f + 1500f / far, r * e * 0.35f, g * e * 0.35f, b * e * 0.35f, 1f)
                }
            }
            if (snow) for (i in 0 until 70) {
                val h = (i * 0.6180f) % 1f; val s = 0.5f + ((i * 0.377f) % 1f)
                lamp((h * 1600f + 60f * sin(time * 0.5f * s + i)).mod(1600f) - 80f, ((i * 217.3f) + time * 150f * s).mod(DH + 120f) - 60f, 15f * s + 5f, 15f * s + 5f, 0.34f, 0.36f, 0.40f, 1f)
            } else if (sim.rain > 0.2f) for (i in 0 until min(44, (sim.rain * 26f).toInt())) {
                // rain on its way down: hardly more than a hint
                val s = 0.8f + ((i * 0.377f) % 1f) * 0.6f; val lap = floor((i * 0.713f) + time * 0.85f * s)
                val y = ((i * 0.713f + time * 0.85f * s) - lap) * (DH + 700f) - 350f; val x = ((i * 0.618f + lap * 0.371f) % 1f) * 1500f - 30f
                val a = 0.055f + 0.05f * dayNow; lamp(x, y, 5f, 190f * s, a, a * 1.02f, a * 1.08f, 1f)
            }
            send(lampVao, 8, n)
        }
        G.glActiveTexture(G.GL_TEXTURE0); G.glBindTexture(G.GL_TEXTURE_2D, cityTex); G.glGenerateMipmap(G.GL_TEXTURE_2D)
    }

    /** The mist comes back little by little; drops and fingers take it away. */
    private fun mist() {
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, mistFbo); G.glViewport(0, 0, MW, MH)
        G.glEnable(G.GL_BLEND)
        val dt = 1f / 60f * (if (lively) 1f else 2f)
        clearDebt += dt * (if (turn >= 0f) 420f else 7.5f); beadDebt += dt * 13f
        val a = floor(clearDebt); val b = floor(beadDebt); clearDebt -= a; beadDebt -= b
        if (a > 0f || b > 0f) {
            G.glBlendEquation(G.GL_FUNC_REVERSE_SUBTRACT); G.glBlendFunc(G.GL_ONE, G.GL_ONE)
            val p = use("fade"); G.glUniform4f(p["uFade"], a / 255f, b / 255f, 0f, 0f); over(p)
        }
        if (has("wipe") && sim.wipes.isNotEmpty()) {
            G.glBlendEquation(G.GL_MAX)
            val p = use("wipe"); G.glUniform4fv(p["uView"], 1, DOWN, 0)
            fb.clear(); val n = min(sim.wipes.size, 1200); for (i in 0 until n) fb.put(sim.wipes[i])
            send(wipeVao, 6, n)
        }
        G.glBlendEquation(G.GL_FUNC_ADD)
    }
}
