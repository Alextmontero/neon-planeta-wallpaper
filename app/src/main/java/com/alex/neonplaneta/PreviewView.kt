package com.alex.neonplaneta

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.SystemClock
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Small live preview of the monitor for the settings screen: loops through the enabled widgets
 * with the chosen transition style, duration and colour theme.
 */
class PreviewView(ctx: Context) : GLSurfaceView(ctx) {
    val renderer = PreviewRenderer(ctx)

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 0, 0)
        holder.setFormat(PixelFormat.RGBA_8888)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
}

class PreviewRenderer(private val ctx: Context) : GLSurfaceView.Renderer {
    @Volatile var settings: Settings = Settings.load(ctx)
    @Volatile var pagesDirty = true

    private val gl = GlKit()
    private val music = MusicTracker(ctx)
    private val panels = createPanels(ctx, music, WeatherSource(ctx), AgendaSource(ctx))
    private var pages: List<Panel> = emptyList()

    private var width = 1
    private var bgTex = 0
    private var emptyTex = 0
    private var uiA = 0; private var photoA = 0; private var hasA = false
    private var uiB = 0; private var photoB = 0; private var hasB = false
    private var cur = 0
    private var cycleStart = 0L
    private var restart = true

    init {
        Neon.init(ctx)
    }

    override fun onSurfaceCreated(g: GL10?, c: EGLConfig?) {
        gl.init()
        val ids = GlKit.genTextures(6)
        bgTex = ids[0]; emptyTex = ids[1]; uiA = ids[2]; photoA = ids[3]; uiB = ids[4]; photoB = ids[5]
        GlKit.uploadAndRecycle(bgTex, BitmapFactory.decodeResource(ctx.resources, R.drawable.preview_bg))
        GlKit.uploadAndRecycle(emptyTex, GlKit.emptyBitmap())
        restart = true
    }

    override fun onSurfaceChanged(g: GL10?, w: Int, h: Int) {
        width = w
        GLES20.glViewport(0, 0, w, h)
        restart = true
    }

    override fun onDrawFrame(g: GL10?) {
        val set = settings
        val now = SystemClock.elapsedRealtime()
        if (pagesDirty) {
            pagesDirty = false
            pages = Prefs.enabled(ctx).mapNotNull { panels[it] }
            cur = 0
            restart = true
        }
        if (pages.isEmpty()) return
        val theme = set.theme
        gl.setTheme(!theme.identity, theme.colA, theme.colB)

        val transMs = set.transMs.coerceIn(200, 3000)
        val cycle = HOLD_MS + transMs
        if (restart || now - cycleStart >= cycle) {
            if (!restart) cur = (cur + 1) % pages.size
            restart = false
            cycleStart = now
            hasA = paint(pages[cur], uiA, photoA)
            hasB = paint(pages[(cur + 1) % pages.size], uiB, photoB)
        }
        val t = now - cycleStart
        val p = if (t < HOLD_MS || pages.size < 2) 0f else ((t - HOLD_MS) / transMs.toFloat()).coerceIn(0f, 1f)

        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        val b = set.bright
        gl.drawTex(bgTex, -1f, 1f, 1f, -1f, floatArrayOf(b, b, b, 1f), true)

        val m = Layout.CARD_MARGIN
        val x0 = Layout.CARD_X - m; val y0 = Layout.CARD_Y - m
        val x1 = Layout.CARD_X + Layout.CARD_W + m; val y1 = Layout.CARD_Y + Layout.CARD_H + m
        if (p <= 0f) {
            if (hasA) gl.drawTex(photoA, nx(x0), ny(y0), nx(x1), ny(y1), GlKit.WHITE, false)
            gl.drawTex(uiA, nx(x0), ny(y0), nx(x1), ny(y1), GlKit.WHITE, true)
        } else {
            val style = Styles.index(set.style)
            val tsec = (now % 100_000L) / 1000f
            val w = Layout.CARD_W + 2 * m; val h = Layout.CARD_H + 2 * m
            if (hasA || hasB) gl.drawTrans(if (hasA) photoA else emptyTex, if (hasB) photoB else emptyTex,
                nx(x0), ny(y0), nx(x1), ny(y1), style, p, tsec, w, h, m, false)
            gl.drawTrans(uiA, uiB, nx(x0), ny(y0), nx(x1), ny(y1), style, p, tsec, w, h, m, true)
        }
    }

    private fun paint(panel: Panel, ui: Int, photo: Int): Boolean {
        val scale = width / VIEW_W
        val i = pages.indexOf(panel)
        GlKit.paintPanel(panel, i, pages.size, scale, false)?.let { GlKit.uploadAndRecycle(ui, it) }
        val ph = GlKit.paintPanel(panel, i, pages.size, scale, true) ?: return false
        GlKit.uploadAndRecycle(photo, ph)
        return true
    }

    // the preview shows the design area (60, 230) – (1380, 1110), the same crop as preview_bg
    private fun nx(x: Float) = (x - VIEW_X) / VIEW_W * 2f - 1f
    private fun ny(y: Float) = 1f - (y - VIEW_Y) / VIEW_H * 2f

    companion object {
        const val VIEW_X = 60f
        const val VIEW_Y = 230f
        const val VIEW_W = 1320f
        const val VIEW_H = 880f
        private const val HOLD_MS = 1300L
    }
}
