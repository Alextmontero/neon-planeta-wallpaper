package com.alex.neonplaneta

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.opengl.GLES30 as G
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.os.Build
import android.os.SystemClock
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.locks.ReentrantLock
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.concurrent.withLock
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Common ground of the GPU wallpapers: programs and layers from assets/[dir], the two widget sheets (the one on
 * show and the one arriving), the clock, and the hand-over between the engine's threads and the GL thread.
 * Everything is placed in a design space of 1440 x 3088, y down, that covers the screen.
 */
abstract class SceneRenderer(protected val ctx: Context, private val dir: String, val ww: Int, val wh: Int) : GLSurfaceView.Renderer {

    protected class Prog(val id: Int) {
        private val u = HashMap<String, Int>()
        operator fun get(n: String) = u.getOrPut(n) { G.glGetUniformLocation(id, n) }
    }

    companion object { const val DW = 1440f; const val DH = 3088f; private const val TAG = "SceneRenderer"; private const val HEAD = "Este fondo no se puede dibujar en este móvil. Haz una captura de esta pantalla." }

    // ---- set by the engine
    /** Movement when nobody touches anything. */
    @Volatile var alive = true
    @Volatile var speed = 1f
    @Volatile var frameNs = 0L
    /** 0 deep night .. 1 full day. */
    @Volatile var day = 0f
    @Volatile var battery = 1f
    @Volatile var charging = false
    @Volatile var playing = false
    var bands: AudioBands? = null
    /** The arriving widget is now the one on show. */
    var onSwitched: (() -> Unit)? = null

    // ---- read by the engine
    @Volatile var switching = false; private set
    @Volatile var idle = false; private set
    abstract val lively: Boolean
    open val needsDepth = false

    // ---- for the scenes
    protected abstract fun setup()
    protected abstract fun beginSwitch()
    /** Must leave the scene as it is once a change has ended. */
    protected abstract fun skipSwitch()
    protected abstract fun step(dt: Float)
    protected abstract fun draw()
    /** Nothing moves and nothing will by itself. */
    protected abstract fun still(): Boolean
    /** A page has just been painted; still on the painter's thread. */
    protected open fun painted(next: Boolean, page: Bitmap) {}
    /** A touch on the scene itself, on the GL thread. */
    protected open fun touched(x: Float, y: Float) {}

    /** What went wrong on this phone, for the settings screen and for the wallpaper itself. */
    private val trouble = StringBuilder()
    private var frames = 0; private var dark = false
    private var oopsTex = 0; private var oopsProg = 0
    /** True for a scene that is never black everywhere: then a black picture means that something failed. */
    protected open val neverBlack = false
    @Volatile var eglInfo = ""

    private val progs = HashMap<String, Prog>()
    protected val texs = HashMap<String, Int>()
    protected var ready = false; private set
    private var fresh = false
    protected var vao = 0
    protected var quad = 0
    protected val view = FloatArray(4)
    protected var sw = 1; protected var sh = 1
    protected var time = 0f
    private var lastNs = 0L
    protected val fb: FloatBuffer = ByteBuffer.allocateDirect(4 * 8192).order(ByteOrder.nativeOrder()).asFloatBuffer()

    private inner class Sheet {
        val bmp: Bitmap = Bitmap.createBitmap(ww, wh, Bitmap.Config.ARGB_8888)
        var dirty = false
        var tag = 0
        /** What the picture on the GPU shows; it lags behind [tag] while a new one is being painted. */
        @Volatile var up = 0
        val lock = ReentrantLock()
        val mean = FloatArray(3)
    }
    private val sheets by lazy { arrayOf(Sheet(), Sheet()) }
    private val wid = IntArray(2)
    @Volatile private var shown = 0
    @Volatile private var askSwitch = false
    @Volatile private var askFinish = false
    private val touches = ConcurrentLinkedQueue<FloatArray>()

    protected val curTex get() = wid[shown]
    protected val nextTex get() = wid[1 - shown]
    protected val curTag get() = sheets[shown].up
    protected val nextTag get() = sheets[1 - shown].up
    /** Mean colour of the sheet, in linear light. */
    protected val curMean get() = sheets[shown].mean
    protected val nextMean get() = sheets[1 - shown].mean

    // ================================================================= asked by the engine (any thread)

    fun paint(next: Boolean, tag: Int = 0, draw: (Canvas) -> Unit) {
        val s = sheets[if (next) 1 - shown else shown]
        s.lock.withLock {
            s.bmp.eraseColor(0)
            draw(Canvas(s.bmp))
            s.tag = tag
            painted(next, s.bmp)
            val small = Bitmap.createScaledBitmap(s.bmp, 16, 16, true)
            var r = 0.0; var g = 0.0; var b = 0.0
            for (y in 0 until 16) for (x in 0 until 16) {
                val c = small.getPixel(x, y)
                r += (Color.red(c) / 255.0).pow(2.2); g += (Color.green(c) / 255.0).pow(2.2); b += (Color.blue(c) / 255.0).pow(2.2)
            }
            s.mean[0] = (r / 256).toFloat(); s.mean[1] = (g / 256).toFloat(); s.mean[2] = (b / 256).toFloat()
            s.dirty = true
        }
    }

    fun startSwitch() { askSwitch = true; switching = true; idle = false }
    fun finishSwitch() { if (switching) askFinish = true }
    fun touch(x: Float, y: Float) { touches.add(floatArrayOf(x, y)); idle = false }
    fun wake() { idle = false }

    // ================================================================= GL thread

    protected fun endSwitch() {
        shown = 1 - shown
        switching = false
        onSwitched?.invoke()
    }

    private fun takeRequests() {
        val change = askSwitch
        for (i in 0..1) {
            // while a page is being painted the picture goes on with the one it has; only a change, or the first frame, waits
            val s = sheets[i]; if (change || frames == 0) s.lock.lock() else if (!s.lock.tryLock()) continue
            try {
                if (s.dirty) {
                    G.glBindTexture(G.GL_TEXTURE_2D, wid[i])
                    GLUtils.texImage2D(G.GL_TEXTURE_2D, 0, s.bmp, 0)
                    G.glGenerateMipmap(G.GL_TEXTURE_2D)
                    s.dirty = false
                }
                s.up = s.tag
            } finally { s.lock.unlock() }
        }
        if (change) { askSwitch = false; beginSwitch() }
        if (askFinish) { askFinish = false; if (switching) { skipSwitch(); endSwitch() } }
        while (true) { val t = touches.poll() ?: break; touched(t[0], t[1]) }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        ready = false
        progs.clear(); texs.clear(); trouble.setLength(0)
        lastNs = 0L; frames = 0; oopsTex = 0; oopsProg = 0
        val t0 = SystemClock.uptimeMillis()
        try {
            val q = floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)
            val a = IntArray(1)
            G.glGenVertexArrays(1, a, 0); vao = a[0]
            G.glGenBuffers(1, a, 0); quad = a[0]
            G.glBindVertexArray(vao)
            G.glBindBuffer(G.GL_ARRAY_BUFFER, quad)
            fb.clear(); fb.put(q).position(0)
            G.glBufferData(G.GL_ARRAY_BUFFER, 32, fb, G.GL_STATIC_DRAW)
            G.glEnableVertexAttribArray(0)
            G.glVertexAttribPointer(0, 2, G.GL_FLOAT, false, 8, 0)
            for (i in 0..1) {
                wid[i] = newTex(mip = true)
                sheets[i].lock.withLock { sheets[i].dirty = true }     // a new context starts empty: send them again
            }
            setup()
            ready = true
            fresh = true
        } catch (e: Throwable) {
            fail("preparar", e)
        }
        val err = G.glGetError()
        if (err != 0) note("error GL $err al preparar")
        Log.i(TAG, "$dir ready=$ready err=$err ${G.glGetString(G.GL_RENDERER)}")
        setupMs = SystemClock.uptimeMillis() - t0
        report()
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        sw = max(w, 1); sh = max(h, 1)
        val s = max(sw / DW, sh / DH)
        val ox = (sw - DW * s) / 2f
        val oy = (sh - DH * s) / 2f
        view[0] = 2f * s / sw; view[1] = -2f * s / sh
        view[2] = 2f * ox / sw - 1f; view[3] = 1f - 2f * oy / sh
    }

    private var setupMs = 0L
    private var paceN = 0; private var paceMs = 0f

    protected fun note(s: String) { Log.w(TAG, "$dir: $s"); if (trouble.length < 3000) trouble.append("- ").append(s.trim().take(700)).append('\n') }

    private fun fail(where: String, e: Throwable) {
        Log.e(TAG, "$dir failed: $where", e)
        note("$where: ${e.message ?: e}" + (e.stackTrace.firstOrNull { it.className.startsWith("com.alex") }?.let { " (${it.fileName}:${it.lineNumber})" } ?: ""))
        ready = false
        if (switching) { switching = false; askSwitch = false; askFinish = false; onSwitched?.invoke() }
        report()
    }

    private fun report() {
        val s = "Fondo: $dir, app ${BuildInfo.version(ctx)}\nMóvil: ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\nGráfica: ${G.glGetString(G.GL_RENDERER)}\n${G.glGetString(G.GL_VERSION)}\n$eglInfo ${sw}x$sh, preparado en $setupMs ms, ${if (paceN > 100) "%.0f fps en movimiento, ".format(1000f / paceMs) else ""}${if (ready) "funciona" else "NO funciona"}\n" +
            (if (trouble.isEmpty()) "Sin fallos" else trouble.toString())
        Prefs.of(ctx).edit().putString("report_$dir", s).apply()
    }

    /** The wallpaper cannot be drawn: at least it tells why. */
    private fun oops() {
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0)
        G.glViewport(0, 0, sw, sh)
        G.glDisable(G.GL_DEPTH_TEST); G.glDisable(G.GL_BLEND)
        G.glClearColor(0.16f, 0.09f, 0.07f, 1f); G.glClear(G.GL_COLOR_BUFFER_BIT)
        try {
            if (oopsProg == 0) {
                fun sh(type: Int, src: String): Int { val s = G.glCreateShader(type); G.glShaderSource(s, src); G.glCompileShader(s); return s }
                oopsProg = G.glCreateProgram()
                G.glAttachShader(oopsProg, sh(G.GL_VERTEX_SHADER, "attribute vec2 aP; varying vec2 vQ; void main(){ vQ = aP; gl_Position = vec4(aP.x*2.0 - 1.0, 1.0 - aP.y*2.0, 0.0, 1.0); }"))
                G.glAttachShader(oopsProg, sh(G.GL_FRAGMENT_SHADER, "precision mediump float; varying vec2 vQ; uniform sampler2D uT; void main(){ gl_FragColor = texture2D(uT, vQ); }"))
                G.glBindAttribLocation(oopsProg, 0, "aP")
                G.glLinkProgram(oopsProg)
            }
            if (oopsTex == 0) {
                val b = Bitmap.createBitmap(720, 1544, Bitmap.Config.ARGB_8888); b.eraseColor(0xFF2A1712.toInt())
                val c = Canvas(b)
                val big = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFD9A0.toInt(); textSize = 40f }
                val small = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 23f }
                c.translate(48f, 300f)
                val h = StaticLayout.Builder.obtain(HEAD, 0, HEAD.length, big, 624).build(); h.draw(c); c.translate(0f, h.height + 30f)
                val s = Prefs.of(ctx).getString("report_$dir", "") + ""
                StaticLayout.Builder.obtain(s, 0, s.length, small, 624).build().draw(c)
                oopsTex = newTex(mip = false)
                GLUtils.texImage2D(G.GL_TEXTURE_2D, 0, b, 0)
            }
            G.glUseProgram(oopsProg)
            G.glActiveTexture(G.GL_TEXTURE0); G.glBindTexture(G.GL_TEXTURE_2D, oopsTex)
            G.glUniform1i(G.glGetUniformLocation(oopsProg, "uT"), 0)
            G.glBindVertexArray(vao); G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: Throwable) { Log.e(TAG, "oops", e) }
    }

    /** Looks at the picture just drawn, in a few places. */
    protected fun brightest(): Int {
        val px = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()); var top = 0
        for (i in 1..4) for (j in 1..7) {
            G.glReadPixels(sw * i / 5, sh * j / 8, 1, 1, G.GL_RGBA, G.GL_UNSIGNED_BYTE, px)
            for (k in 0..2) top = max(top, px.get(k).toInt() and 255)
        }
        return top
    }
    /** Draws the scene piece by piece and tells how bright each one comes out. */
    protected open fun diagnose(): String = ""

    override fun onDrawFrame(gl: GL10?) {
        if (ready) try { frame() } catch (e: Throwable) { fail("dibujar", e) }
        if (!ready) { idle = true; oops() }
    }

    private fun frame() {
        val now = frameNs
        val dt = if (lastNs == 0L || now <= lastNs) 1f / 60f else ((now - lastNs) / 1e9f).coerceAtMost(0.05f)
        // how well it keeps up when something moves, for the report
        if (lively && lastNs != 0L && now > lastNs) {
            val ms = (now - lastNs) / 1e6f
            if (ms < 200f) { paceN++; paceMs += (ms - paceMs) / min(paceN, 240) ; if (paceN % 900 == 0) report() }
        }
        lastNs = now
        time += dt
        G.glActiveTexture(G.GL_TEXTURE0)
        takeRequests()
        bands?.tick()
        step(dt)
        idle = !switching && !askSwitch && still()
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0)
        G.glViewport(0, 0, sw, sh)
        draw()
        if (frames < 12) {
            frames++
            val err = G.glGetError()
            if (err != 0 && frames < 4) note("error GL $err al dibujar")
            if (fresh) { fresh = false; Log.i(TAG, "$dir first frame ${sw}x$sh err=$err") }
            if (frames == 3) { dark = neverBlack && brightest() < 6; report() }
            if (frames == 12 && dark && brightest() < 6) { note("la imagen sale negra: " + diagnose()); ready = false; report() }
        }
    }

    // ================================================================= tools

    /** Pieces shared between shaders: a marker line and what goes in its place. */
    protected val inserts = HashMap<String, String>()

    protected fun asset(name: String) = ctx.assets.open("$dir/$name").use { it.readBytes() }

    private fun shader(type: Int, name: String): Int {
        val s = G.glCreateShader(type)
        var src = String(asset(name))
        for ((mark, text) in inserts) src = src.replace(mark, text)
        G.glShaderSource(s, String(asset("common.glsl")) + "\n" + src)
        G.glCompileShader(s)
        val ok = IntArray(1)
        G.glGetShaderiv(s, G.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) throw IllegalStateException("$name: ${G.glGetShaderInfoLog(s)}")
        return s
    }

    protected fun prog(key: String, vert: String, frag: String) {
        val p = G.glCreateProgram()
        G.glAttachShader(p, shader(G.GL_VERTEX_SHADER, vert))
        G.glAttachShader(p, shader(G.GL_FRAGMENT_SHADER, frag))
        G.glLinkProgram(p)
        val ok = IntArray(1)
        G.glGetProgramiv(p, G.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) throw IllegalStateException("$key: ${G.glGetProgramInfoLog(p)}")
        progs[key] = Prog(p)
    }

    /** A program that the scene can live without. */
    protected fun tryProg(key: String, vert: String, frag: String): Boolean = try { prog(key, vert, frag); true } catch (e: IllegalStateException) { note(e.message ?: key); false }
    protected fun has(n: String) = progs.containsKey(n)

    protected fun use(n: String): Prog { val p = progs[n]!!; G.glUseProgram(p.id); return p }

    protected fun bind(p: Prog, name: String, unit: Int, t: Int, kind: Int = G.GL_TEXTURE_2D) {
        G.glActiveTexture(G.GL_TEXTURE0 + unit)
        G.glBindTexture(kind, t)
        G.glUniform1i(p[name], unit)
    }

    protected fun rect(p: Prog, x: Float, y: Float, w: Float, h: Float) {
        G.glUniform4fv(p["uView"], 1, view, 0)
        G.glUniform4f(p["uRect"], x, y, w, h)
        G.glBindVertexArray(vao)
        G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 4)
    }

    protected fun newTex(mip: Boolean, repeat: Boolean = false): Int {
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

    /** Pixels exactly as stored: never premultiplied, never colour-managed. */
    protected fun pixels(name: String): Triple<ByteBuffer, Int, Int> {
        val o = BitmapFactory.Options().apply { inPremultiplied = false; inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val raw = asset(name)
        val b = BitmapFactory.decodeByteArray(raw, 0, raw.size, o)
        val buf = ByteBuffer.allocateDirect(b.byteCount).order(ByteOrder.nativeOrder())
        b.copyPixelsToBuffer(buf)
        buf.position(0)
        val r = Triple(buf, b.width, b.height)
        b.recycle()
        return r
    }

    protected fun tex(name: String, mip: Boolean = false, repeat: Boolean = false): Int {
        val (buf, w, h) = pixels(name)
        val id = newTex(mip, repeat)
        G.glTexImage2D(G.GL_TEXTURE_2D, 0, G.GL_RGBA, w, h, 0, G.GL_RGBA, G.GL_UNSIGNED_BYTE, buf)
        if (mip) G.glGenerateMipmap(G.GL_TEXTURE_2D)
        return id
    }

    /** A 32^3 colour table stored as a 1024 x 32 strip (one 32 x 32 tile per step of blue). */
    protected fun lut(name: String): Int {
        val (src, _, _) = pixels(name)
        val out = ByteBuffer.allocateDirect(32 * 32 * 32 * 4).order(ByteOrder.nativeOrder())
        val line = ByteArray(32 * 4)
        for (z in 0 until 32) for (y in 0 until 32) {
            src.position((y * 1024 + z * 32) * 4)
            src.get(line)
            out.put(line)
        }
        out.position(0)
        val t = IntArray(1)
        G.glGenTextures(1, t, 0)
        G.glBindTexture(G.GL_TEXTURE_3D, t[0])
        G.glTexImage3D(G.GL_TEXTURE_3D, 0, G.GL_RGBA, 32, 32, 32, 0, G.GL_RGBA, G.GL_UNSIGNED_BYTE, out)
        for (f in intArrayOf(G.GL_TEXTURE_MIN_FILTER, G.GL_TEXTURE_MAG_FILTER)) G.glTexParameteri(G.GL_TEXTURE_3D, f, G.GL_LINEAR)
        for (w in intArrayOf(G.GL_TEXTURE_WRAP_S, G.GL_TEXTURE_WRAP_T, G.GL_TEXTURE_WRAP_R)) G.glTexParameteri(G.GL_TEXTURE_3D, w, G.GL_CLAMP_TO_EDGE)
        return t[0]
    }

    /** Vertex array for instanced quads: the unit square at 0, then per-instance attributes. */
    protected fun instanced(vararg attr: Pair<Int, Int>): IntArray {
        val a = IntArray(1); val b = IntArray(1)
        G.glGenVertexArrays(1, a, 0)
        G.glGenBuffers(1, b, 0)
        G.glBindVertexArray(a[0])
        G.glBindBuffer(G.GL_ARRAY_BUFFER, b[0])
        val stride = attr.sumOf { it.second } * 4
        var off = 0
        for ((i, n) in attr) {
            G.glEnableVertexAttribArray(i)
            G.glVertexAttribPointer(i, n, G.GL_FLOAT, false, stride, off)
            G.glVertexAttribDivisor(i, 1)
            off += n * 4
        }
        G.glBindBuffer(G.GL_ARRAY_BUFFER, quad)
        G.glEnableVertexAttribArray(0)
        G.glVertexAttribPointer(0, 2, G.GL_FLOAT, false, 8, 0)
        return intArrayOf(a[0], b[0])
    }
}

/** Dust drifting through the light of a room. */
class Motes(private val n: Int, seed: Int = 7) {
    private val r = kotlin.random.Random(seed)
    private val d = Array(n) { floatArrayOf(r.nextFloat() * 1440f, r.nextFloat() * 2100f, 2f + r.nextFloat() * 4.5f, r.nextFloat() * 6.28f, r.nextFloat() * 6.28f, 0.5f + r.nextFloat()) }
    val count get() = n

    fun put(fb: FloatBuffer, t: Float) {
        for (m in d) {
            val v = m[5]
            val x = (m[0] + kotlin.math.sin(t * 0.11f * v + m[3]) * 120f + t * 5f * v).mod(1500f) - 30f
            val y = (m[1] + kotlin.math.sin(t * 0.09f * v + m[4]) * 90f - t * 3.2f * v).mod(2140f) - 20f
            val k = 0.5f + 0.5f * kotlin.math.sin(t * 0.37f * v + m[4])
            fb.put(x).put(y).put(m[2]).put(0.35f + 0.65f * k * k)
        }
    }
}

/** Version of the app and the last crash, for reports. */
object BuildInfo {
    fun version(ctx: Context): String = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?" } catch (_: Exception) { "?" }

    private var watching = false
    /** Keeps the reason of a crash, so that the settings can show it. */
    fun watch(ctx: Context) {
        if (watching) return
        watching = true
        val app = ctx.applicationContext; val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { Prefs.of(app).edit().putString("report_crash", "Cierre inesperado (app ${version(app)}, ${t.name}):\n" + Log.getStackTraceString(e).take(2500)).commit() } catch (_: Throwable) {}
            before?.uncaughtException(t, e)
        }
    }
}
