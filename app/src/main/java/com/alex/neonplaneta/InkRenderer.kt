package com.alex.neonplaneta

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.opengl.GLES30 as G
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * "Tinta y bambú" on the GPU. Each frame: the pond is stepped (if anything touched it), the scene above the
 * shore is drawn small for its mirror image, then full size, then the water per pixel, then what is in front.
 * Shaders and layers live in assets/ink.
 */
class InkRenderer(private val ctx: Context) : GLSurfaceView.Renderer {

    private class Prog(val id: Int) {
        private val u = HashMap<String, Int>()
        operator fun get(n: String) = u.getOrPut(n) { G.glGetUniformLocation(id, n) }
    }

    companion object {
        private const val TAG = "InkRenderer"
        private const val N = 384                       // cells per side of the simulated pond
        private const val SUB = 1f / 360f               // fixed step: far inside the stable range
        private const val MIR_Y0 = 560f
        private const val MIR_Y1 = 2112f
        private const val MIR_W = 720
        private const val MIR_H = 776
        private const val ROWS = 60
        private const val COLS = 6
    }

    // ---- shared with the engine (set there, read on the GL thread)
    @Volatile var alive = true                          // "Paisaje vivo"
    @Volatile var speed = 1f
    @Volatile var frameNs = 0L
    /** The new widget has fully replaced the old one. */
    var onPoured: (() -> Unit)? = null

    /** Nothing moves and nothing will until someone asks for it. */
    @Volatile var idle = false; private set
    @Volatile var pouring = false; private set
    /** Something quick is on screen: worth the full 60 frames. */
    val lively get() = pouring || simLeft > 1.5f

    private val life = InkLife()
    private var pour: InkPour? = null
    private var lifeAmt = 1f

    private val progs = HashMap<String, Prog>()
    private val texs = HashMap<String, Int>()
    private var ready = false
    private var fresh = false
    private var vao = 0
    private var streamVao = 0; private var streamBuf = 0
    private var dropVao = 0; private var dropBuf = 0
    private val sim = IntArray(2); private val simFbo = IntArray(2)
    private var cur = 0
    private var simOk = false
    @Volatile private var simLeft = 0f
    private var simAcc = 0f
    private var mirror = 0; private var mirrorFbo = 0
    private val wid = IntArray(2)
    @Volatile private var shown = 0

    /** A widget painted by the engine, waiting to be sent to the GPU on the next frame. */
    private class Sheet { val bmp: Bitmap = Bitmap.createBitmap(InkGeo.WW, InkGeo.WH, Bitmap.Config.ARGB_8888); var dirty = false }
    private val sheets = arrayOf(Sheet(), Sheet())
    @Volatile private var askPour = false
    @Volatile private var askFinish = false
    private var lastNs = 0L
    private var sw = 1; private var sh = 1
    private val view = FloatArray(4)
    private val screenView = FloatArray(4)
    private val mirrorView = floatArrayOf(2f / InkGeo.DW, 2f / (MIR_Y1 - MIR_Y0), -1f, -2f * MIR_Y0 / (MIR_Y1 - MIR_Y0) - 1f)
    private val fb: FloatBuffer = ByteBuffer.allocateDirect(4 * 7 * 6 * ROWS * COLS).order(ByteOrder.nativeOrder()).asFloatBuffer()

    // ================================================================= setup

    private fun asset(name: String) = ctx.assets.open("ink/$name").use { it.readBytes() }

    private fun shader(type: Int, name: String, common: String): Int {
        val s = G.glCreateShader(type)
        G.glShaderSource(s, common + "\n" + String(asset(name)))
        G.glCompileShader(s)
        val ok = IntArray(1)
        G.glGetShaderiv(s, G.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) throw IllegalStateException("$name: ${G.glGetShaderInfoLog(s)}")
        return s
    }

    private fun prog(key: String, vert: String, frag: String, common: String) {
        val p = G.glCreateProgram()
        G.glAttachShader(p, shader(G.GL_VERTEX_SHADER, vert, common))
        G.glAttachShader(p, shader(G.GL_FRAGMENT_SHADER, frag, common))
        G.glLinkProgram(p)
        val ok = IntArray(1)
        G.glGetProgramiv(p, G.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) throw IllegalStateException("$key: ${G.glGetProgramInfoLog(p)}")
        progs[key] = Prog(p)
    }

    private fun tex(name: String, mip: Boolean = false, repeat: Boolean = false): Int {
        val o = BitmapFactory.Options().apply { inPremultiplied = false; inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val raw = asset(name)
        val b = BitmapFactory.decodeByteArray(raw, 0, raw.size, o)
        val id = newTex(mip, repeat)
        // copied by hand: colours must reach the GPU exactly as stored, never premultiplied
        val buf = ByteBuffer.allocateDirect(b.byteCount).order(ByteOrder.nativeOrder())
        b.copyPixelsToBuffer(buf)
        buf.position(0)
        G.glTexImage2D(G.GL_TEXTURE_2D, 0, G.GL_RGBA, b.width, b.height, 0, G.GL_RGBA, G.GL_UNSIGNED_BYTE, buf)
        if (mip) G.glGenerateMipmap(G.GL_TEXTURE_2D)
        b.recycle()
        return id
    }

    private fun newTex(mip: Boolean, repeat: Boolean = false): Int {
        val t = IntArray(1)
        G.glGenTextures(1, t, 0)
        G.glBindTexture(G.GL_TEXTURE_2D, t[0])
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MIN_FILTER, if (mip) G.GL_LINEAR_MIPMAP_LINEAR else G.GL_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MAG_FILTER, G.GL_LINEAR)
        val w = if (repeat) G.GL_REPEAT else G.GL_CLAMP_TO_EDGE
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_WRAP_S, w)
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_WRAP_T, w)
        return t[0]
    }

    private fun fbo(t: Int): Int {
        val f = IntArray(1)
        G.glGenFramebuffers(1, f, 0)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, f[0])
        G.glFramebufferTexture2D(G.GL_FRAMEBUFFER, G.GL_COLOR_ATTACHMENT0, G.GL_TEXTURE_2D, t, 0)
        return f[0]
    }

    private fun vertexArray(stride: Int, vararg attr: IntArray): IntArray {
        val a = IntArray(1); val b = IntArray(1)
        G.glGenVertexArrays(1, a, 0)
        G.glGenBuffers(1, b, 0)
        G.glBindVertexArray(a[0])
        G.glBindBuffer(G.GL_ARRAY_BUFFER, b[0])
        var off = 0
        for ((i, n) in attr.map { it[0] to it[1] }) {
            G.glEnableVertexAttribArray(i)
            G.glVertexAttribPointer(i, n, G.GL_FLOAT, false, stride, off)
            off += n * 4
        }
        return intArrayOf(a[0], b[0])
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        ready = false
        progs.clear(); texs.clear()
        lastNs = 0L
        try {
            setup()
            ready = true
            fresh = true
        } catch (e: Exception) {
            Log.e(TAG, "setup failed", e)
        }
        val err = G.glGetError()
        Log.i(TAG, "ready=$ready sim=$simOk err=$err ${G.glGetString(G.GL_RENDERER)}")
    }

    private fun setup() {
        val common = String(asset("common.glsl"))
        for (p in listOf("back", "tree", "cane", "sprite", "water")) prog(p, "quad.vert", "$p.frag", common)
        prog("stream", "stream.vert", "stream.frag", common)
        prog("drop", "drop.vert", "drop.frag", common)
        prog("leaf", "leaf.vert", "leaf.frag", common)
        for (p in listOf("siminit", "lap", "sim")) prog(p, "full.vert", "$p.frag", common)

        texs["plate"] = tex("plate.webp")
        for (n in listOf("life", "water", "line", "post", "tree")) texs[n] = tex("$n.png")
        for (n in listOf("cane", "birds", "leaves")) texs[n] = tex("$n.png", mip = true)
        texs["grain"] = tex("grain.png", mip = true, repeat = true)
        for (i in 0..1) {
            wid[i] = newTex(mip = true)
            synchronized(sheets[i]) { sheets[i].dirty = true }       // a new context starts empty: send them again
        }

        val quad = floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)
        val q = vertexArray(8, intArrayOf(0, 2))
        vao = q[0]
        fb.clear(); fb.put(quad).position(0)
        G.glBufferData(G.GL_ARRAY_BUFFER, 32, fb, G.GL_STATIC_DRAW)
        vertexArray(28, intArrayOf(0, 4), intArrayOf(1, 3)).let { streamVao = it[0]; streamBuf = it[1] }
        vertexArray(24, intArrayOf(1, 4), intArrayOf(2, 2)).let { dropVao = it[0]; dropBuf = it[1] }
        G.glVertexAttribDivisor(1, 1)
        G.glVertexAttribDivisor(2, 1)
        G.glBindBuffer(G.GL_ARRAY_BUFFER, q[1])
        G.glEnableVertexAttribArray(0)
        G.glVertexAttribPointer(0, 2, G.GL_FLOAT, false, 8, 0)

        // the pond: half-float state, ping-pong
        simOk = true
        for (i in 0..1) {
            sim[i] = newTex(mip = false)
            G.glTexStorage2D(G.GL_TEXTURE_2D, 1, G.GL_RGBA16F, N, N)
            simFbo[i] = fbo(sim[i])
            if (G.glCheckFramebufferStatus(G.GL_FRAMEBUFFER) != G.GL_FRAMEBUFFER_COMPLETE) { simOk = false; continue }
            G.glViewport(0, 0, N, N)
            G.glDisable(G.GL_BLEND)
            val p = use("siminit")
            bind(p, "uMask", 0, texs["water"]!!)
            unitQuad()
        }
        cur = 0; simLeft = 0f

        mirror = newTex(mip = true)
        G.glTexStorage2D(G.GL_TEXTURE_2D, 5, G.GL_RGBA8, MIR_W, MIR_H)
        mirrorFbo = fbo(mirror)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        sw = max(w, 1); sh = max(h, 1)
        val s = max(sw / InkGeo.DW, sh / InkGeo.DH)      // cover the screen, centred
        val ox = (sw - InkGeo.DW * s) / 2f
        val oy = (sh - InkGeo.DH * s) / 2f
        screenView[0] = 2f * s / sw; screenView[1] = -2f * s / sh
        screenView[2] = 2f * ox / sw - 1f; screenView[3] = 1f - 2f * oy / sh
    }

    // ================================================================= asked by the engine (any thread)

    /** Paints the widget on show, or ([next]) the one that the next pour will bring. */
    fun paint(next: Boolean, draw: (Canvas) -> Unit) {
        val sheet = sheets[if (next) 1 - shown else shown]
        synchronized(sheet) {
            sheet.bmp.eraseColor(0)
            draw(Canvas(sheet.bmp))
            sheet.dirty = true
        }
    }

    fun startPour() { askPour = true; pouring = true; idle = false }

    /** Skips to the end of a pour (the screen went away in the middle of one). */
    fun finishPour() { if (pouring) askFinish = true }

    fun wake() { idle = false }

    private fun takeRequests() {
        for (i in 0..1) synchronized(sheets[i]) {
            if (sheets[i].dirty) {
                G.glBindTexture(G.GL_TEXTURE_2D, wid[i])
                GLUtils.texImage2D(G.GL_TEXTURE_2D, 0, sheets[i].bmp, 0)
                G.glGenerateMipmap(G.GL_TEXTURE_2D)
                sheets[i].dirty = false
            }
        }
        if (askPour) { askPour = false; if (pour == null) pour = InkPour() }
        if (askFinish) { askFinish = false; endPour() }
    }

    private fun endPour() {
        if (pour == null) return
        pour = null
        shown = 1 - shown
        pouring = false
        onPoured?.invoke()
    }

    // ================================================================= frame

    private fun use(n: String): Prog { val p = progs[n]!!; G.glUseProgram(p.id); return p }

    private fun bind(p: Prog, name: String, unit: Int, t: Int) {
        G.glActiveTexture(G.GL_TEXTURE0 + unit)
        G.glBindTexture(G.GL_TEXTURE_2D, t)
        G.glUniform1i(p[name], unit)
    }

    private fun unitQuad() { G.glBindVertexArray(vao); G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 4) }

    private fun rect(p: Prog, x: Float, y: Float, w: Float, h: Float, px: Float = 0f, py: Float = 0f, a: Float = 0f) {
        G.glUniform4fv(p["uView"], 1, view, 0)
        G.glUniform4f(p["uRect"], x, y, w, h)
        G.glUniform4f(p["uTurn"], px, py, cos(a), sin(a))
        unitQuad()
    }

    override fun onDrawFrame(gl: GL10?) {
        if (!ready) { G.glClearColor(0.93f, 0.90f, 0.85f, 1f); G.glClear(G.GL_COLOR_BUFFER_BIT); return }
        val now = frameNs
        val dt = if (lastNs == 0L || now <= lastNs) 1f / 60f else ((now - lastNs) / 1e9f).coerceAtMost(0.05f)
        lastNs = now
        G.glActiveTexture(G.GL_TEXTURE0)
        takeRequests()
        advance(dt)

        G.glEnable(G.GL_BLEND)
        G.glBlendFunc(G.GL_ONE, G.GL_ONE_MINUS_SRC_ALPHA)
        System.arraycopy(mirrorView, 0, view, 0, 4)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, mirrorFbo)
        G.glViewport(0, 0, MIR_W, MIR_H)
        above(MIR_Y0, MIR_Y1)
        inFront()
        G.glBindTexture(G.GL_TEXTURE_2D, mirror)
        G.glGenerateMipmap(G.GL_TEXTURE_2D)

        System.arraycopy(screenView, 0, view, 0, 4)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0)
        G.glViewport(0, 0, sw, sh)
        above(0f, InkGeo.DH)
        water()
        leaves()
        inFront()
        if (fresh) { fresh = false; Log.i(TAG, "first frame ${sw}x$sh err=${G.glGetError()}") }
    }

    private fun advance(dt: Float) {
        val target = if (alive) 1f else 0f
        lifeAmt += (target - lifeAmt) * min(1f, dt * 1.6f)
        if (!alive && lifeAmt < 0.004f) lifeAmt = 0f
        if (alive || lifeAmt > 0f || life.birds.isNotEmpty() || pour != null) life.step(dt, alive)
        val hits = ArrayList<InkHit>(life.hits)
        pour?.let { p ->
            val before = p.impact
            p.step(dt * speed)
            hits.addAll(p.hits)
            if (before < 0f && p.impact >= 0f) life.push(InkGeo.worldX(p.landX, InkGeo.LAND_Y), 0f)
            if (p.done) endPour()
        }
        if (simOk) pond(dt, hits)
        idle = !alive && lifeAmt == 0f && !pouring && simLeft <= 0f && life.birds.isEmpty()
    }

    private val hitBuf = FloatArray(48)

    private fun pond(dt: Float, hits: List<InkHit>) {
        if (hits.isNotEmpty()) simLeft = 6f
        if (simLeft <= 0f) return
        simLeft -= dt
        simAcc += dt
        val n = min(24, floor(simAcc / SUB).toInt())
        simAcc -= n * SUB
        val cell = 2100f / N
        val c2 = (430f / cell).pow(2)
        G.glDisable(G.GL_BLEND)
        G.glViewport(0, 0, N, N)
        for (i in 0 until n) {
            var p = use("lap")
            G.glBindFramebuffer(G.GL_FRAMEBUFFER, simFbo[1 - cur])
            bind(p, "uS", 0, sim[cur])
            unitQuad()
            cur = 1 - cur
            p = use("sim")
            G.glUniform1f(p["uDt"], SUB)
            G.glUniform1f(p["uC2"], c2)
            G.glUniform1f(p["uB"], c2 * 0.9f)
            G.glUniform1f(p["uNu"], 14f)
            val k = if (i == 0) min(12, hits.size) else 0
            G.glUniform1i(p["uN"], k)
            if (k > 0) {
                for (j in 0 until k) {
                    val h = hits[j]
                    hitBuf[j * 4] = (InkGeo.worldX(h.x, h.y) + 1050f) / 2100f * N
                    hitBuf[j * 4 + 1] = (InkGeo.worldZ(h.y) + 820f) / 2140f * N
                    hitBuf[j * 4 + 2] = max(1.6f, h.r / sqrt(InkGeo.persp(h.y)) / cell)
                    hitBuf[j * 4 + 3] = h.push
                }
                G.glUniform4fv(p["uHit"], k, hitBuf, 0)
            }
            G.glBindFramebuffer(G.GL_FRAMEBUFFER, simFbo[1 - cur])
            bind(p, "uS", 0, sim[cur])
            unitQuad()
            cur = 1 - cur
        }
    }

    /** Painting, birds and pine: everything behind the cane. */
    private fun above(y0: Float, y1: Float) {
        var p = use("back")
        bind(p, "uPlate", 0, texs["plate"]!!)
        bind(p, "uLife", 1, texs["life"]!!)
        G.glUniform1f(p["uT"], life.t)
        G.glUniform1f(p["uWind"], lifeAmt)
        rect(p, 0f, y0, InkGeo.DW, y1 - y0)

        if (life.birds.isNotEmpty()) {
            p = use("sprite")
            bind(p, "uTex", 0, texs["birds"]!!)
            G.glUniform1f(p["uAlpha"], 0.9f)
            for (b in life.birds) {
                val f = life.birdFrame(b)
                val u = (f % 8) / 8f
                G.glUniform4f(p["uCell"], if (b.dir > 0) u else u + 0.125f, (f / 8) * 0.5f, if (b.dir > 0) 0.125f else -0.125f, 0.5f)
                val w = 192f * b.s; val h = 160f * b.s
                rect(p, b.x - w / 2f, b.y - h / 2f, w, h)
            }
        }
        p = use("tree")
        bind(p, "uTex", 0, texs["tree"]!!)
        G.glUniform1f(p["uT"], life.t)
        G.glUniform1f(p["uWind"], lifeAmt)
        rect(p, 0f, 610f, 416f, 592f)
    }

    /** Cane, post and falling water. */
    private fun inFront() {
        val pr = pour
        val th = pr?.theta ?: (InkGeo.REST_DEG * (Math.PI.toFloat() / 180f))
        val s = InkGeo.CANE_SCALE
        var p = use("cane")
        bind(p, "uTex", 0, texs["cane"]!!)
        G.glUniform1f(p["uT"], life.t)
        G.glUniform1f(p["uFill"], pr?.fill ?: 0f)
        G.glUniform1f(p["uTiltRad"], th)
        rect(p, InkGeo.PIVOT_X - 1130f * s, InkGeo.PIVOT_Y - 120f * s, 1500f * s, 340f * s, InkGeo.PIVOT_X, InkGeo.PIVOT_Y, th)
        p = use("sprite")
        bind(p, "uTex", 0, texs["post"]!!)
        G.glUniform4f(p["uCell"], 0f, 0f, 1f, 1f)
        G.glUniform1f(p["uAlpha"], 1f)
        rect(p, 996f, 1458f, 116f, 372f)
        if (pr != null) {
            if (pr.wet) stream(pr)
            if (pr.drops.isNotEmpty()) drops(pr)
        }
    }

    private val row = Array(ROWS + 1) { FloatArray(10) }    // x, y, nx, ny, half width, birth, flow, speed, age, state
    private val smp = FloatArray(5)

    private fun stream(pr: InkPour) {
        for (j in 0..ROWS) {
            val r = row[j]
            val age = j / ROWS.toFloat() * InkPour.AIR
            r[9] = 0f
            if (!pr.sample(pr.t - age, smp)) continue
            val vx = smp[2]
            val vy = smp[3] + InkPour.G * age
            val v = hypot(vx, vy)
            val v0 = max(150f, hypot(smp[2], smp[3]))
            val y = smp[1] + smp[3] * age + 0.5f * InkPour.G * age * age
            r[0] = smp[0] + smp[2] * age
            r[1] = min(y, InkGeo.LAND_Y + 4f)
            r[2] = -vy / v; r[3] = vx / v
            r[4] = (9f + 37f * smp[4]) * max(0.62f, (v0 / v).pow(0.28f))
            r[5] = pr.t - age; r[6] = smp[4]; r[7] = v; r[8] = age
            r[9] = if (y > InkGeo.LAND_Y + 4f) 2f else 1f
        }
        fb.clear()
        var n = 0
        for (j in 0 until ROWS) {
            val a = row[j]; val b = row[j + 1]
            if (a[9] != 1f || b[9] == 0f) continue
            for (i in 0 until COLS) {
                val u = i / COLS.toFloat() * 2f - 1f
                val w = (i + 1) / COLS.toFloat() * 2f - 1f
                vert(a, u); vert(b, u); vert(a, w); vert(a, w); vert(b, u); vert(b, w)
                n += 6
            }
        }
        if (n == 0) return
        fb.position(0)
        val p = use("stream")
        bind(p, "uPlate", 0, texs["plate"]!!)
        G.glUniform4fv(p["uView"], 1, view, 0)
        G.glBindVertexArray(streamVao)
        G.glBindBuffer(G.GL_ARRAY_BUFFER, streamBuf)
        G.glBufferData(G.GL_ARRAY_BUFFER, n * 28, fb, G.GL_STREAM_DRAW)
        G.glDrawArrays(G.GL_TRIANGLES, 0, n)
    }

    private fun vert(r: FloatArray, u: Float) {
        fb.put(r[0] + r[2] * r[4] * u).put(r[1] + r[3] * r[4] * u).put(u).put(r[8]).put(r[5]).put(r[6]).put(r[7])
    }

    private fun drops(pr: InkPour) {
        fb.clear()
        for (d in pr.drops) fb.put(d.x).put(d.y).put(d.vx).put(d.vy).put(d.r).put(0.96f)
        fb.position(0)
        val p = use("drop")
        G.glUniform4fv(p["uView"], 1, view, 0)
        G.glBindVertexArray(dropVao)
        G.glBindBuffer(G.GL_ARRAY_BUFFER, dropBuf)
        G.glBufferData(G.GL_ARRAY_BUFFER, pr.drops.size * 24, fb, G.GL_STREAM_DRAW)
        G.glDrawArraysInstanced(G.GL_TRIANGLE_STRIP, 0, 4, pr.drops.size)
    }

    private fun water() {
        val pr = pour
        val p = use("water")
        bind(p, "uMask", 0, texs["water"]!!)
        bind(p, "uSim", 1, sim[cur])
        bind(p, "uMirror", 2, mirror)
        bind(p, "uLine", 3, texs["line"]!!)
        bind(p, "uGrain", 4, texs["grain"]!!)
        bind(p, "uPlate", 5, texs["plate"]!!)
        bind(p, "uCur", 6, wid[shown])
        bind(p, "uNext", 7, wid[1 - shown])
        G.glUniform1f(p["uT"], life.t)
        G.glUniform1f(p["uLife"], lifeAmt)
        G.glUniform1f(p["uSimOn"], if (simOk && simLeft > 0f) 1f else 0f)
        G.glUniform4f(p["uMir"], MIR_Y0, MIR_Y1, 0f, 0f)
        G.glUniform4f(p["uWid"], InkGeo.WX, InkGeo.WY, InkGeo.WW.toFloat(), InkGeo.WH.toFloat())
        G.glUniform4f(p["uMix"], pr?.front ?: 0f, 0f, 0f, if (pr != null && pr.impact >= 0f) 1f else 0f)
        G.glUniform3f(p["uHit"], if (pr != null) InkGeo.worldX(pr.landX, InkGeo.LAND_Y) else 0f, 0f, pr?.foam ?: 0f)
        rect(p, 0f, 1960f, InkGeo.DW, 1128f)
    }

    private fun leaves() {
        val p = use("leaf")
        bind(p, "uTex", 0, texs["leaves"]!!)
        bind(p, "uSim", 1, sim[cur])
        G.glUniform4fv(p["uView"], 1, view, 0)
        G.glUniform1f(p["uT"], life.t * lifeAmt)
        G.glBindVertexArray(vao)
        for (l in life.leaves) {
            G.glUniform4f(p["uCell"], l.cell / 3f, 0f, 1f / 3f, 1f)
            G.glUniform4f(p["uLeaf"], l.x, l.z, l.a, l.s)
            val s = 1f / (1f - l.z / InkGeo.FOCAL)
            for (shade in 1 downTo 0) {
                G.glUniform1f(p["uShade"], shade.toFloat())
                G.glUniform1f(p["uLift"], if (shade == 1) l.s * s * 0.20f else 0f)
                G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 4)
            }
        }
    }
}
