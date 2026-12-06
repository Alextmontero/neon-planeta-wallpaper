package com.alex.neonplaneta

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.os.SystemClock
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.sin

/**
 * Draws, every video frame (~30 fps, only while visible):
 *  1. the planet video (full screen, hardware decoded),
 *  2. the current monitor panel (a bitmap repainted only when its content changes),
 *  3. for the music panel: progress fill, knob and visualizer bars, smooth every frame,
 *  4. the "CRT" transition when the planet is tapped.
 */
class NeonRenderer(
    private val ctx: Context,
    private val music: MusicTracker,
    private val bands: AudioBands,
) : GLSurfaceView.Renderer {

    var requestRender: () -> Unit = {}

    @Volatile private var visible = false
    @Volatile private var frameAvailable = false
    @Volatile private var switchRequested = false

    private var width = 1
    private var height = 1

    private var videoTex = 0
    private var surfaceTexture: SurfaceTexture? = null
    private var surface: Surface? = null
    private var player: MediaPlayer? = null
    private val texMatrix = FloatArray(16)

    private var progOes = 0
    private var prog2d = 0

    private var cardTex = 0
    private var nextTex = 0
    private var barTex = 0
    private var dotTex = 0
    private var gradTex = 0
    private var lineTex = 0
    private var ringTex = 0

    // ---- panels
    private val weather = WeatherSource(ctx)
    private val agenda = AgendaSource(ctx)
    private val allPanels: Map<String, Panel>
    @Volatile var pages: List<Panel>
        private set
    @Volatile var index = 0
        private set
    val current: Panel get() = pages[index.coerceIn(0, pages.size - 1)]

    private var paintedKey = ""
    private var paintedStamp = Long.MIN_VALUE
    private var cardDirty = true

    // ---- transition
    @Volatile private var transStart = -1L
    private var transTo = 0
    private var swapped = false
    private var squashY = 1f
    private var bright = 1f

    private val quad: FloatBuffer = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    init {
        Neon.init(ctx)
        allPanels = linkedMapOf(
            Prefs.P_MUSIC to MusicPanel(ctx, music),
            Prefs.P_WEATHER to WeatherPanel(ctx, weather),
            Prefs.P_AGENDA to AgendaPanel(ctx, agenda),
            Prefs.P_SYSTEM to SystemPanel(ctx),
            Prefs.P_SKY to SkyPanel(ctx),
        )
        pages = loadPages()
        val saved = Prefs.of(ctx).getString("page", Prefs.P_MUSIC)
        index = pages.indexOfFirst { it.key == saved }.coerceAtLeast(0)
    }

    private fun loadPages() = Prefs.enabled(ctx).mapNotNull { allPanels[it] }

    /** True when the music card is fully on screen (so its buttons can be tapped). */
    val isMusicPage: Boolean get() = current.key == Prefs.P_MUSIC && transStart < 0
    val isAgendaPage: Boolean get() = current.key == Prefs.P_AGENDA && transStart < 0

    // ---------------------------------------------------------------- lifecycle

    fun onVisible(v: Boolean) {
        visible = v
        try {
            if (v) player?.start() else player?.pause()
        } catch (_: IllegalStateException) { }
        if (!v) bands.enable(false)
        if (v) {
            // pick up changes made in the setup screen (enabled widgets)
            val keep = current.key
            val fresh = loadPages()
            if (fresh.map { it.key } != pages.map { it.key }) {
                pages = fresh
                index = fresh.indexOfFirst { it.key == keep }.coerceAtLeast(0)
            }
            agenda.invalidate()
            cardDirty = true
            requestRender()
        }
    }

    /** Called from the main thread when the planet is tapped. */
    fun requestSwitch() {
        if (pages.size < 2) return
        switchRequested = true
        requestRender()
    }

    fun release() {
        bands.enable(false)
        try { player?.release() } catch (_: Exception) { }
        player = null
        surface?.release(); surface = null
        surfaceTexture?.release(); surfaceTexture = null
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        progOes = buildProgram(VS_OES, FS_OES)
        prog2d = buildProgram(VS_2D, FS_2D)

        val ids = IntArray(8)
        GLES20.glGenTextures(8, ids, 0)
        videoTex = ids[0]; cardTex = ids[1]; nextTex = ids[2]; barTex = ids[3]
        dotTex = ids[4]; gradTex = ids[5]; lineTex = ids[6]; ringTex = ids[7]

        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTex)
        setParams(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
        upload(barTex, makeBarTexture())
        upload(dotTex, makeDotTexture())
        upload(gradTex, makeGradient())
        upload(lineTex, makeLineTexture())
        upload(ringTex, makeRingTexture())
        cardDirty = true
        transStart = -1L

        // video player (recreated if the GL context was lost)
        try { player?.release() } catch (_: Exception) { }
        surface?.release()
        surfaceTexture?.release()
        val st = SurfaceTexture(videoTex)
        st.setOnFrameAvailableListener { frameAvailable = true; requestRender() }
        surfaceTexture = st
        val sf = Surface(st)
        surface = sf
        player = MediaPlayer().apply {
            val afd = ctx.resources.openRawResourceFd(R.raw.planeta)
            setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            setSurface(sf)
            isLooping = true
            setVolume(0f, 0f)
            setOnPreparedListener { if (visible) it.start() }
            prepareAsync()
        }
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w; height = h
        GLES20.glViewport(0, 0, w, h)
        cardDirty = true
    }

    // ---------------------------------------------------------------- frame

    override fun onDrawFrame(gl: GL10?) {
        val st = surfaceTexture
        if (frameAvailable && st != null) {
            frameAvailable = false
            try {
                st.updateTexImage()
                st.getTransformMatrix(texMatrix)
            } catch (_: Exception) { }
        }

        // data sources refresh themselves in the background
        for (pg in pages) pg.tick()

        // start a transition
        if (switchRequested) {
            switchRequested = false
            if (transStart < 0 && pages.size > 1) {
                transTo = (index + 1) % pages.size
                val next = pages[transTo]
                next.onShown()
                uploadPanel(nextTex, next)          // painted now, revealed half-way
                transStart = SystemClock.elapsedRealtime()
                swapped = false
            }
        }

        val p = if (transStart >= 0) ((SystemClock.elapsedRealtime() - transStart) / TRANS_MS.toFloat()).coerceIn(0f, 1f) else 1f

        if (transStart >= 0 && p >= 0.5f && !swapped) {
            val t = cardTex; cardTex = nextTex; nextTex = t
            index = transTo
            paintedKey = current.key
            paintedStamp = current.stamp()
            swapped = true
            Prefs.of(ctx).edit().putString("page", current.key).apply()
        }

        // repaint the panel bitmap only when something visible on it changed
        if (transStart < 0 || swapped) {
            val panel = current
            val stamp = panel.stamp()
            if (cardDirty || panel.key != paintedKey || stamp != paintedStamp) {
                uploadPanel(cardTex, panel)
                paintedKey = panel.key; paintedStamp = stamp
                cardDirty = false
            }
        }

        val snap = music.snapshot()
        val musicShown = current.key == Prefs.P_MUSIC
        bands.enable(visible && snap.playing && musicShown)
        bands.tick()

        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        // 1. video
        GLES20.glDisable(GLES20.GL_BLEND)
        drawVideo()

        // 2.. overlays (premultiplied alpha)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        // transition: squash the old panel into a line, then open the new one
        var lineAlpha = 0f
        var lineW = 0f
        var showCard = true
        when {
            transStart < 0 -> { squashY = 1f; bright = 1f }
            p < 0.35f -> {
                val q = p / 0.35f
                squashY = 1f - 0.985f * q * q
                bright = 1f + 1.6f * q
                lineAlpha = q; lineW = Layout.CARD_W
            }
            p < 0.5f -> {
                val q = (p - 0.35f) / 0.15f
                showCard = false
                lineAlpha = 1f; lineW = Layout.CARD_W * (1f - 0.45f * sin(q * Math.PI.toFloat()))
            }
            else -> {
                val q = (p - 0.5f) / 0.5f
                val e = 1f - (1f - q) * (1f - q) * (1f - q)
                squashY = 0.015f + 0.985f * e
                bright = 2.6f - 1.6f * e
                lineAlpha = 1f - q; lineW = Layout.CARD_W
            }
        }

        if (showCard) {
            val m = Layout.CARD_MARGIN
            drawTex(cardTex, Layout.CARD_X - m, Layout.CARD_Y - m,
                Layout.CARD_X + Layout.CARD_W + m, Layout.CARD_Y + Layout.CARD_H + m, WHITE, true)
            if (musicShown) drawMusicDynamic(snap)
        }
        if (lineAlpha > 0f) {
            val cy = Layout.CARD_Y + Layout.CARD_H / 2f
            val a = floatArrayOf(lineAlpha, lineAlpha, lineAlpha, lineAlpha)
            drawTex(lineTex, Layout.DW / 2 - lineW / 2 - 40f, cy - 40f, Layout.DW / 2 + lineW / 2 + 40f, cy + 40f, a, false)
        }

        // planet pulse + a spark running up the cable
        if (transStart >= 0) {
            if (p < 0.6f) {
                val q = p / 0.6f
                val r = Layout.PLANET_R + 40f + 220f * q
                val a = (1f - q) * 0.9f
                drawTex(ringTex, Layout.PLANET_X - r, Layout.PLANET_Y - r, Layout.PLANET_X + r, Layout.PLANET_Y + r,
                    floatArrayOf(a * 0.5f, a, a, a), false)
            }
            if (p < 0.35f) {
                val q = p / 0.35f
                val y = Layout.CABLE_BOTTOM - (Layout.CABLE_BOTTOM - Layout.CABLE_TOP) * q
                drawTex(dotTex, Layout.PLANET_X - 30f, y - 30f, Layout.PLANET_X + 30f, y + 30f, WHITE, false)
            }
            if (p >= 1f) {
                transStart = -1L
                squashY = 1f; bright = 1f
            }
            requestRender()     // keep animating at display rate
        }
    }

    private fun drawMusicDynamic(snap: MusicTracker.Snapshot) {
        val pos = music.positionMs()
        val dur = snap.durationMs
        val p = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        val tx = Layout.sx(Layout.TRACK_X)
        val ty = Layout.sy(Layout.TRACK_Y)
        if (p > 0.002f) drawTex(gradTex, tx, ty, tx + Layout.TRACK_L * p, ty + Layout.TRACK_H, WHITE, true)
        val kx = tx + Layout.TRACK_L * p
        val ky = ty + Layout.TRACK_H / 2f
        drawTex(dotTex, kx - 32f, ky - 32f, kx + 32f, ky + 32f, WHITE, true)

        val t = SystemClock.elapsedRealtime() / 1000f
        for (k in 0 until AudioBands.BANDS) {
            val level = when {
                !snap.playing -> 0f
                bands.active -> bands.levels[k]
                else -> 0.45f + 0.35f * sin(t * 2.2f + k * 0.8f)   // no mic permission: gentle wave
            }
            val h = Layout.BAR_MIN + (Layout.BAR_MAX - Layout.BAR_MIN) * level
            val x0 = Layout.sx(Layout.BARS_X + k * Layout.BARS_STEP)
            val y1 = Layout.sy(Layout.BARS_BOTTOM)
            val y0 = y1 - h
            val mx = 21f
            val my = 21f * (h / 158f).coerceAtLeast(0.35f)
            drawTex(barTex, x0 - mx, y0 - my, x0 + Layout.BAR_W + mx, y1 + my, if (k % 2 == 0) CYAN else PINK, true)
        }
    }

    // ---------------------------------------------------------------- panel painting

    private fun uploadPanel(tex: Int, panel: Panel) {
        val scale = width / Layout.DW
        val bw = max(2, ((Layout.CARD_W + 2 * Layout.CARD_MARGIN) * scale).toInt())
        val bh = max(2, ((Layout.CARD_H + 2 * Layout.CARD_MARGIN) * scale).toInt())
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(scale, scale)
        c.translate(Layout.CARD_MARGIN, Layout.CARD_MARGIN)
        try {
            panel.draw(c)
        } catch (_: Exception) { }
        Neon.dots(c, pages.indexOf(panel), pages.size)
        upload(tex, bmp)
        bmp.recycle()
    }

    // ---------------------------------------------------------------- drawing helpers

    private fun ndcX(x: Float) = x / Layout.DW * 2f - 1f
    private fun ndcY(y: Float) = 1f - y / Layout.DH * 2f

    private fun drawVideo() {
        GLES20.glUseProgram(progOes)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTex)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(progOes, "uTex"), 1, false, texMatrix, 0)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(progOes, "sTex"), 0)
        quad.clear()
        quad.put(floatArrayOf(-1f, -1f, 0f, 0f, 1f, -1f, 1f, 0f, -1f, 1f, 0f, 1f, 1f, 1f, 1f, 1f))
        bindQuad(progOes)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    /**
     * Draws a texture into a rectangle given in design pixels; bitmap row 0 is the top.
     * squashable: follows the transition (vertical squash around the monitor centre + brightening).
     */
    private fun drawTex(tex: Int, x0: Float, y0: Float, x1: Float, y1: Float, tint: FloatArray, squashable: Boolean) {
        var top = y0
        var bot = y1
        var tt = tint
        if (squashable && (squashY != 1f || bright != 1f)) {
            val cy = Layout.CARD_Y + Layout.CARD_H / 2f
            top = cy + (y0 - cy) * squashY
            bot = cy + (y1 - cy) * squashY
            tt = floatArrayOf(tint[0] * bright, tint[1] * bright, tint[2] * bright, tint[3])
        }
        GLES20.glUseProgram(prog2d)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(prog2d, "sTex"), 0)
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(prog2d, "uTint"), 1, tt, 0)
        val l = ndcX(x0); val r = ndcX(x1); val t = ndcY(top); val b = ndcY(bot)
        quad.clear()
        quad.put(floatArrayOf(l, b, 0f, 1f, r, b, 1f, 1f, l, t, 0f, 0f, r, t, 1f, 0f))
        bindQuad(prog2d)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun bindQuad(prog: Int) {
        val aPos = GLES20.glGetAttribLocation(prog, "aPos")
        val aUv = GLES20.glGetAttribLocation(prog, "aUv")
        quad.position(0)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glEnableVertexAttribArray(aPos)
        quad.position(2)
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glEnableVertexAttribArray(aUv)
        quad.position(0)
    }

    private fun setParams(target: Int) {
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    private fun upload(tex: Int, bmp: Bitmap) {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        setParams(GLES20.GL_TEXTURE_2D)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
    }

    // ---------------------------------------------------------------- generated textures

    private fun makeBarTexture(): Bitmap {
        val b = Bitmap.createBitmap(60, 200, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; setShadowLayer(12f, 0f, 0f, 0xBBFFFFFF.toInt()) }
        Canvas(b).drawRoundRect(RectF(21f, 21f, 39f, 179f), 9f, 9f, p)
        return b
    }

    private fun makeDotTexture(): Bitmap {
        val b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; setShadowLayer(14f, 0f, 0f, 0xCCFFFFFF.toInt()) }
        Canvas(b).drawCircle(32f, 32f, 13f, p)
        return b
    }

    private fun makeGradient(): Bitmap {
        val b = Bitmap.createBitmap(256, 8, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 256f, 0f, 0xFF7DF9FF.toInt(), 0xFFFF4FD8.toInt(), Shader.TileMode.CLAMP)
        }
        Canvas(b).drawRoundRect(RectF(0f, 0f, 256f, 8f), 4f, 4f, p)
        return b
    }

    /** Bright horizontal capsule with a soft glow (the "CRT line"), 40 px margin each side. */
    private fun makeLineTexture(): Bitmap {
        val b = Bitmap.createBitmap(600, 80, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE6F5FF.toInt(); setShadowLayer(22f, 0f, 0f, 0xEE9BE6FF.toInt()) }
        Canvas(b).drawRoundRect(RectF(40f, 34f, 560f, 46f), 6f, 6f, p)
        return b
    }

    private fun makeRingTexture(): Bitmap {
        val b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 5f; color = Color.WHITE
            setShadowLayer(12f, 0f, 0f, 0xDDFFFFFF.toInt())
        }
        Canvas(b).drawCircle(128f, 128f, 108f, p)
        return b
    }

    // ---------------------------------------------------------------- shaders

    private fun buildProgram(vs: String, fs: String): Int {
        fun compile(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type)
            GLES20.glShaderSource(s, src)
            GLES20.glCompileShader(s)
            return s
        }
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glLinkProgram(p)
        return p
    }

    companion object {
        private const val TRANS_MS = 700L
        private val WHITE = floatArrayOf(1f, 1f, 1f, 1f)
        private val CYAN = floatArrayOf(125 / 255f, 249 / 255f, 1f, 1f)
        private val PINK = floatArrayOf(1f, 79 / 255f, 216 / 255f, 1f)

        private val VS_OES = """
            attribute vec4 aPos;
            attribute vec2 aUv;
            uniform mat4 uTex;
            varying vec2 vUv;
            void main() {
                gl_Position = aPos;
                vUv = (uTex * vec4(aUv, 0.0, 1.0)).xy;
            }
        """.trimIndent()
        private val FS_OES = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vUv;
            uniform samplerExternalOES sTex;
            void main() {
                gl_FragColor = texture2D(sTex, vUv);
            }
        """.trimIndent()
        private val VS_2D = """
            attribute vec4 aPos;
            attribute vec2 aUv;
            varying vec2 vUv;
            void main() {
                gl_Position = aPos;
                vUv = aUv;
            }
        """.trimIndent()
        private val FS_2D = """
            precision mediump float;
            varying vec2 vUv;
            uniform sampler2D sTex;
            uniform vec4 uTint;
            void main() {
                gl_FragColor = texture2D(sTex, vUv) * uTint;
            }
        """.trimIndent()
    }
}
