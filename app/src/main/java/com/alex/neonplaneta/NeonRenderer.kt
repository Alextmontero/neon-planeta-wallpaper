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
import kotlin.math.sin

/**
 * Draws, every video frame (~30 fps, only while visible):
 *  1. the planet video (full screen, hardware decoded),
 *  2. the music card bitmap (repainted only when the song/state changes or once per second),
 *  3. progress fill + knob, smooth every frame,
 *  4. the 8 visualizer bars, smooth every frame.
 */
class NeonRenderer(
    private val ctx: Context,
    private val music: MusicTracker,
    private val bands: AudioBands,
) : GLSurfaceView.Renderer {

    var requestRender: () -> Unit = {}

    @Volatile private var visible = false
    @Volatile private var frameAvailable = false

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
    private var barTex = 0
    private var dotTex = 0
    private var gradTex = 0

    private val painter = CardPainter(ctx)
    private var paintedVersion = -1
    private var paintedSecond = -1L
    private var paintedPlaying = false
    private var cardDirty = true

    private val quad: FloatBuffer = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    // ---------------------------------------------------------------- lifecycle

    fun onVisible(v: Boolean) {
        visible = v
        try {
            if (v) player?.start() else player?.pause()
        } catch (_: IllegalStateException) { }
        if (!v) bands.enable(false)
        if (v) { cardDirty = true; requestRender() }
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

        val ids = IntArray(5)
        GLES20.glGenTextures(5, ids, 0)
        videoTex = ids[0]; cardTex = ids[1]; barTex = ids[2]; dotTex = ids[3]; gradTex = ids[4]

        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTex)
        setParams(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
        upload(barTex, makeBarTexture())
        upload(dotTex, makeDotTexture())
        upload(gradTex, makeGradient())
        cardDirty = true
        paintedVersion = -1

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

        val snap = music.snapshot()
        val pos = music.positionMs()

        // visualizer only while visible and playing
        bands.enable(visible && snap.playing)
        bands.tick()

        // repaint the card bitmap only when something visible on it changed
        val second = pos / 1000
        if (cardDirty || music.version != paintedVersion || second != paintedSecond || snap.playing != paintedPlaying) {
            val bmp = painter.paint(width / Layout.DW, snap, pos)
            upload(cardTex, bmp)
            bmp.recycle()
            paintedVersion = music.version; paintedSecond = second; paintedPlaying = snap.playing
            cardDirty = false
        }

        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        // 1. video
        GLES20.glDisable(GLES20.GL_BLEND)
        drawVideo()

        // 2..4 overlays (premultiplied alpha)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        val m = Layout.CARD_MARGIN
        drawTex(cardTex, Layout.CARD_X - m, Layout.CARD_Y - m,
            Layout.CARD_X + Layout.CARD_W + m, Layout.CARD_Y + Layout.CARD_H + m, WHITE)

        // progress fill + knob
        val dur = snap.durationMs
        val p = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        val tx = Layout.sx(Layout.TRACK_X)
        val ty = Layout.sy(Layout.TRACK_Y)
        if (p > 0.002f) {
            drawTex(gradTex, tx, ty, tx + Layout.TRACK_L * p, ty + Layout.TRACK_H, WHITE)
        }
        val kx = tx + Layout.TRACK_L * p
        val ky = ty + Layout.TRACK_H / 2f
        drawTex(dotTex, kx - 32f, ky - 32f, kx + 32f, ky + 32f, WHITE)

        // visualizer bars
        val t = SystemClock.elapsedRealtime() / 1000f
        for (k in 0 until AudioBands.BANDS) {
            val level = when {
                !snap.playing -> 0f
                bands.active -> bands.levels[k]
                // no microphone permission: gentle animated wave so the bars still move smoothly
                else -> 0.45f + 0.35f * sin(t * 2.2f + k * 0.8f)
            }
            val h = Layout.BAR_MIN + (Layout.BAR_MAX - Layout.BAR_MIN) * level
            val x0 = Layout.sx(Layout.BARS_X + k * Layout.BARS_STEP)
            val y1 = Layout.sy(Layout.BARS_BOTTOM)
            val y0 = y1 - h
            // the bar texture has a 21 px glow margin around an 18 px wide bar
            val mx = 21f
            val my = 21f * (h / 158f).coerceAtLeast(0.35f)
            drawTex(barTex, x0 - mx, y0 - my, x0 + Layout.BAR_W + mx, y1 + my, if (k % 2 == 0) CYAN else PINK)
        }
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
        // full screen; video texture coords have (0,0) at the bottom-left
        quad.clear()
        quad.put(floatArrayOf(-1f, -1f, 0f, 0f, 1f, -1f, 1f, 0f, -1f, 1f, 0f, 1f, 1f, 1f, 1f, 1f))
        bindQuad(progOes)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    /** Draws a texture into a rectangle given in design pixels; bitmap row 0 is the top. */
    private fun drawTex(tex: Int, x0: Float, y0: Float, x1: Float, y1: Float, tint: FloatArray) {
        GLES20.glUseProgram(prog2d)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(prog2d, "sTex"), 0)
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(prog2d, "uTint"), 1, tint, 0)
        val l = ndcX(x0); val r = ndcX(x1); val top = ndcY(y0); val bot = ndcY(y1)
        quad.clear()
        quad.put(floatArrayOf(l, bot, 0f, 1f, r, bot, 1f, 1f, l, top, 0f, 0f, r, top, 1f, 0f))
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
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            setShadowLayer(12f, 0f, 0f, 0xBBFFFFFF.toInt())
        }
        c.drawRoundRect(RectF(21f, 21f, 39f, 179f), 9f, 9f, p)
        return b
    }

    private fun makeDotTexture(): Bitmap {
        val b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            setShadowLayer(14f, 0f, 0f, 0xCCFFFFFF.toInt())
        }
        c.drawCircle(32f, 32f, 13f, p)
        return b
    }

    private fun makeGradient(): Bitmap {
        val b = Bitmap.createBitmap(256, 8, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 256f, 0f, 0xFF7DF9FF.toInt(), 0xFFFF4FD8.toInt(), Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(RectF(0f, 0f, 256f, 8f), 4f, 4f, p)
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
