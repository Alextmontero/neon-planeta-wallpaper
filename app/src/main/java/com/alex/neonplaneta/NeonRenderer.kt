package com.alex.neonplaneta

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.BatteryManager
import android.os.SystemClock
import android.view.Surface
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Draws, every video frame (only while visible):
 *  1. the planet video (hardware decoded, colour theme + brightness applied in the shader),
 *  2. the current monitor panel (bitmaps repainted only when their content changes),
 *  3. for the music panel: progress fill, knob and visualizer bars,
 *  4. transitions between panels (5 styles) and the radial widget menu.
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
    @Volatile private var jumpRequested = -1
    @Volatile private var lastFrameRequest = 0L
    private var appliedSpeed = 1f

    private val gl = GlKit()
    private var width = 1
    private var height = 1

    // ---- video
    private var videoTex = 0
    private var surfaceTexture: SurfaceTexture? = null
    private var surface: Surface? = null
    private var player: MediaPlayer? = null
    @Volatile private var prepared = false
    private val texMatrix = FloatArray(16)

    // ---- textures
    private var uiCur = 0
    private var photoCur = 0
    private var uiNext = 0
    private var photoNext = 0
    private var hasPhotoCur = false
    private var hasPhotoNext = false
    private var emptyTex = 0
    private var barTex = 0
    private var dotTex = 0
    private var gradTex = 0
    private var ringTex = 0
    private val bubbleTex = HashMap<String, Int>()

    // ---- settings (live: the setup screen writes, we listen)
    @Volatile var settings: Settings = Settings.load(ctx)
        private set
    @Volatile private var speedDirty = false
    @Volatile private var pagesDirty = false
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        settings = Settings.load(ctx)
        if (key == "speed") speedDirty = true
        if (key == "order" || key?.startsWith("on_") == true) pagesDirty = true
    }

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
    private var transMs = 700
    private var transStyle = 0

    // ---- radial menu
    @Volatile private var menuOpenedAt = -1L
    @Volatile private var menuClosingAt = -1L

    // ---- theme colours (smoothly animated, e.g. when the album cover changes)
    private var curA = Theme.ALL[0].colA
    private var curB = Theme.ALL[0].colB
    private var coverVersion = -1
    private var coverA = curA
    private var coverB = curB

    // ---- automation
    private var lastSwitchAt = SystemClock.elapsedRealtime()
    private var wasPlaying: Boolean? = null
    @Volatile private var saverActive = false
    private var lastBatteryCheck = 0L

    init {
        Neon.init(ctx)
        allPanels = createPanels(ctx, music, weather, agenda)
        pages = loadPages()
        val saved = Prefs.of(ctx).getString("page", Prefs.P_MUSIC)
        index = pages.indexOfFirst { it.key == saved }.coerceAtLeast(0)
        Prefs.of(ctx).registerOnSharedPreferenceChangeListener(prefListener)
    }

    private fun loadPages() = Prefs.enabled(ctx).mapNotNull { allPanels[it] }

    private val transitioning: Boolean get() = transStart >= 0

    /** True when the music card is fully on screen (so its buttons can be tapped). */
    val isMusicPage: Boolean get() = current.key == Prefs.P_MUSIC && !transitioning && !menuOpen
    val isAgendaPage: Boolean get() = current.key == Prefs.P_AGENDA && !transitioning && !menuOpen
    val menuOpen: Boolean get() = menuOpenedAt >= 0 && menuClosingAt < 0

    /** Forwards a tap inside the monitor to the current widget (card-local coordinates). */
    fun tapCard(x: Float, y: Float): Boolean {
        if (transitioning || menuOpen) return false
        val handled = try { current.onTap(ctx, x, y) } catch (_: Exception) { false }
        if (handled) { cardDirty = true; requestRender() }
        return handled
    }

    // ---------------------------------------------------------------- commands (main thread)

    fun requestSwitch() {
        if (pages.size < 2) return
        switchRequested = true
        requestRender()
    }

    fun jumpTo(i: Int) {
        closeMenu()
        if (i in pages.indices && i != index) {
            jumpRequested = i
            requestRender()
        }
    }

    fun toggleMenu() {
        if (menuOpen) closeMenu() else if (pages.size > 1) {
            menuOpenedAt = SystemClock.elapsedRealtime()
            menuClosingAt = -1L
            requestRender()
        }
    }

    fun closeMenu() {
        if (menuOpen) {
            menuClosingAt = SystemClock.elapsedRealtime()
            requestRender()
        }
    }

    /** -1: nothing hit; otherwise the page index of the bubble under (x, y) in design pixels. */
    fun menuHit(x: Float, y: Float): Int {
        val n = pages.size
        for (k in 0 until n) {
            val (bx, by) = bubblePos(k, n)
            if (hypot(x - bx, y - by) <= BUBBLE_R + 15f) return k
        }
        return -1
    }

    private fun bubblePos(k: Int, n: Int): Pair<Float, Float> {
        val step = if (n > 1) minOf(40.0, 200.0 / (n - 1)) else 0.0
        val ang = Math.toRadians(-90.0 + (k - (n - 1) / 2.0) * step)
        return (Layout.PLANET_X + cos(ang) * MENU_R).toFloat() to (Layout.PLANET_Y + sin(ang) * MENU_R).toFloat()
    }

    // ---------------------------------------------------------------- lifecycle

    fun onVisible(v: Boolean) {
        visible = v
        playIfAllowed()
        if (!v) {
            bands.enable(false)
            menuOpenedAt = -1L; menuClosingAt = -1L
        } else {
            agenda.invalidate()
            cardDirty = true
            requestRender()
        }
    }

    private fun playIfAllowed() {
        val p = player ?: return
        if (!prepared) return
        try {
            if (visible && !saverActive) p.start() else p.pause()
        } catch (_: IllegalStateException) { }
    }

    fun release() {
        Prefs.of(ctx).unregisterOnSharedPreferenceChangeListener(prefListener)
        bands.enable(false)
        try { player?.release() } catch (_: Exception) { }
        player = null
        surface?.release(); surface = null
        surfaceTexture?.release(); surfaceTexture = null
    }

    override fun onSurfaceCreated(gl10: GL10?, config: EGLConfig?) {
        gl.init()
        val ids = GlKit.genTextures(11)
        videoTex = ids[0]; uiCur = ids[1]; photoCur = ids[2]; uiNext = ids[3]; photoNext = ids[4]
        emptyTex = ids[5]; barTex = ids[6]; dotTex = ids[7]; gradTex = ids[8]; ringTex = ids[9]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTex)
        GlKit.setParams(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
        GlKit.uploadAndRecycle(emptyTex, GlKit.emptyBitmap())
        GlKit.uploadAndRecycle(barTex, GlKit.barBitmap())
        GlKit.uploadAndRecycle(dotTex, GlKit.dotBitmap())
        GlKit.uploadAndRecycle(gradTex, GlKit.gradientBitmap())
        GlKit.uploadAndRecycle(ringTex, GlKit.ringBitmap())
        bubbleTex.clear()
        val bt = GlKit.genTextures(Prefs.ALL.size)
        Prefs.ALL.forEachIndexed { i, key ->
            bubbleTex[key] = bt[i]
            GlKit.uploadAndRecycle(bt[i], bubbleBitmap(key))
        }
        cardDirty = true
        transStart = -1L

        // video player (recreated if the GL context was lost)
        try { player?.release() } catch (_: Exception) { }
        prepared = false
        surface?.release()
        surfaceTexture?.release()
        val st = SurfaceTexture(videoTex)
        st.setOnFrameAvailableListener {
            frameAvailable = true
            // every video frame is drawn at 30/60 fps; at 15 fps every other one
            // (updateTexImage always latches the newest frame, so skipping never stalls the video)
            val fps = settings.fps
            val now = SystemClock.uptimeMillis()
            if (fps >= 30 || now - lastFrameRequest >= 1000L / fps * 3 / 4) {
                lastFrameRequest = now
                requestRender()
            }
        }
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
            setOnPreparedListener {
                prepared = true
                appliedSpeed = 1f
                speedDirty = settings.speed != 1f
                playIfAllowed()
                requestRender()
            }
            prepareAsync()
        }
    }

    override fun onSurfaceChanged(gl10: GL10?, w: Int, h: Int) {
        width = w; height = h
        GLES20.glViewport(0, 0, w, h)
        cardDirty = true
    }

    // ---------------------------------------------------------------- frame

    override fun onDrawFrame(gl10: GL10?) {
        val now = SystemClock.elapsedRealtime()
        val st = surfaceTexture
        if (frameAvailable && st != null) {
            frameAvailable = false
            try {
                st.updateTexImage()
                st.getTransformMatrix(texMatrix)
            } catch (_: Exception) { }
        }
        val set = settings

        if (speedDirty && prepared) {
            speedDirty = false
            val want = set.speed.coerceIn(0.25f, 3f)
            if (want != appliedSpeed) {
                try {
                    val p = player
                    if (p != null) {
                        p.playbackParams = p.playbackParams.setSpeed(want)
                        appliedSpeed = want
                        playIfAllowed()
                    }
                } catch (_: Exception) { }
            }
        }

        if (pagesDirty && !transitioning) {
            pagesDirty = false
            val keep = current.key
            pages = loadPages()
            index = pages.indexOfFirst { it.key == keep }.coerceAtLeast(0)
            cardDirty = true
        }

        for (pg in pages) pg.tick()
        val snap = music.snapshot()
        checkBattery(now, set)
        automation(now, set, snap.playing)
        updateTheme(set, snap)

        // start a transition (next page or a page picked in the menu)
        val jump = jumpRequested
        if ((switchRequested || jump >= 0) && !transitioning && pages.size > 1) {
            val target = if (jump in pages.indices) jump else (index + 1) % pages.size
            if (target != index) startTransition(target, now, set)
        }
        switchRequested = false
        jumpRequested = -1

        val p = if (transitioning) ((now - transStart) / transMs.toFloat()).coerceIn(0f, 1f) else 1f
        if (transitioning && p >= 1f) {
            var t = uiCur; uiCur = uiNext; uiNext = t
            t = photoCur; photoCur = photoNext; photoNext = t
            hasPhotoCur = hasPhotoNext
            index = transTo
            paintedKey = current.key
            paintedStamp = current.stamp()
            transStart = -1L
            Prefs.of(ctx).edit().putString("page", current.key).apply()
        }

        // repaint the current panel only when something visible on it changed
        if (!transitioning) {
            val panel = current
            val stamp = panel.stamp()
            if (cardDirty || panel.key != paintedKey || stamp != paintedStamp) {
                hasPhotoCur = paintInto(panel, uiCur, photoCur)
                paintedKey = panel.key; paintedStamp = stamp
                cardDirty = false
            }
        }

        val musicShown = current.key == Prefs.P_MUSIC && !transitioning
        bands.enable(visible && snap.playing && musicShown)
        bands.tick()

        // ---- draw
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glDisable(GLES20.GL_BLEND)
        gl.drawVideo(videoTex, texMatrix, set.bright)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        val m = Layout.CARD_MARGIN
        val x0 = Layout.CARD_X - m; val y0 = Layout.CARD_Y - m
        val x1 = Layout.CARD_X + Layout.CARD_W + m; val y1 = Layout.CARD_Y + Layout.CARD_H + m
        if (!transitioning) {
            if (hasPhotoCur) tex(photoCur, x0, y0, x1, y1, GlKit.WHITE, false)
            tex(uiCur, x0, y0, x1, y1, GlKit.WHITE, true)
            if (musicShown) drawMusicDynamic(snap)
        } else {
            val tsec = (now % 100_000L) / 1000f
            val w = Layout.CARD_W + 2 * m; val h = Layout.CARD_H + 2 * m
            if (hasPhotoCur || hasPhotoNext) {
                gl.drawTrans(if (hasPhotoCur) photoCur else emptyTex, if (hasPhotoNext) photoNext else emptyTex,
                    ndcX(x0), ndcY(y0), ndcX(x1), ndcY(y1), transStyle, p, tsec, w, h, m, false)
            }
            gl.drawTrans(uiCur, uiNext, ndcX(x0), ndcY(y0), ndcX(x1), ndcY(y1), transStyle, p, tsec, w, h, m, true)

            // planet pulse + a spark running up the cable
            if (p < 0.6f) {
                val q = p / 0.6f
                val r = Layout.PLANET_R + 40f + 220f * q
                val a = (1f - q) * 0.9f
                tex(ringTex, Layout.PLANET_X - r, Layout.PLANET_Y - r, Layout.PLANET_X + r, Layout.PLANET_Y + r,
                    floatArrayOf(a, a, a, a), true)
            }
            if (p < 0.35f) {
                val q = p / 0.35f
                val y = Layout.CABLE_BOTTOM - (Layout.CABLE_BOTTOM - Layout.CABLE_TOP) * q
                tex(dotTex, Layout.PLANET_X - 30f, y - 30f, Layout.PLANET_X + 30f, y + 30f, GlKit.WHITE, false)
            }
        }

        val menuAnimating = drawMenu(now)

        if (transitioning || menuAnimating || (visible && set.fps >= 60)) requestRender()
    }

    private fun startTransition(target: Int, now: Long, set: Settings) {
        transTo = target
        val next = pages[target]
        next.onShown()
        hasPhotoNext = paintInto(next, uiNext, photoNext)
        transStyle = Styles.index(set.style)
        transMs = set.transMs.coerceIn(200, 3000)
        transStart = now
        lastSwitchAt = now
    }

    /** Paints a panel's layers into the given textures; returns whether it has a photo layer. */
    private fun paintInto(panel: Panel, ui: Int, photo: Int): Boolean {
        val scale = width / Layout.DW
        val i = pages.indexOf(panel)
        GlKit.paintPanel(panel, i, pages.size, scale, false)?.let { GlKit.uploadAndRecycle(ui, it) }
        val ph = GlKit.paintPanel(panel, i, pages.size, scale, true) ?: return false
        GlKit.uploadAndRecycle(photo, ph)
        return true
    }

    private fun drawMusicDynamic(snap: MusicTracker.Snapshot) {
        val pos = music.positionMs()
        val dur = snap.durationMs
        val p = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        val tx = Layout.sx(Layout.TRACK_X)
        val ty = Layout.sy(Layout.TRACK_Y)
        if (p > 0.002f) tex(gradTex, tx, ty, tx + Layout.TRACK_L * p, ty + Layout.TRACK_H, GlKit.WHITE, true)
        val kx = tx + Layout.TRACK_L * p
        val ky = ty + Layout.TRACK_H / 2f
        tex(dotTex, kx - 32f, ky - 32f, kx + 32f, ky + 32f, GlKit.WHITE, true)

        val t = SystemClock.elapsedRealtime() / 1000f
        for (k in 0 until AudioBands.BANDS) {
            val level = when {
                !snap.playing -> 0f
                bands.active -> bands.levels[k]
                else -> 0.45f + 0.35f * sin(t * 2.2f + k * 0.8f)   // no mic permission: gentle wave
            }
            val h = Layout.BAR_MIN + (Layout.BAR_MAX - Layout.BAR_MIN) * level
            val bx = Layout.sx(Layout.BARS_X + k * Layout.BARS_STEP)
            val by1 = Layout.sy(Layout.BARS_BOTTOM)
            val by0 = by1 - h
            val my = 21f * (h / 158f).coerceAtLeast(0.35f)
            tex(barTex, bx - 21f, by0 - my, bx + Layout.BAR_W + 21f, by1 + my, if (k % 2 == 0) CYAN else PINK, true)
        }
    }

    /** Radial menu around the planet; returns true while it is animating. */
    private fun drawMenu(now: Long): Boolean {
        val opened = menuOpenedAt
        if (opened < 0) return false
        val closing = menuClosingAt
        if (closing < 0 && now - opened > 6000) { menuClosingAt = now; return true }   // auto-close
        val n = pages.size
        var animating = false
        val fade = if (closing >= 0) (1f - (now - closing) / 160f) else 1f
        if (fade <= 0f) { menuOpenedAt = -1L; menuClosingAt = -1L; return false }
        if (closing >= 0) animating = true
        for (k in 0 until n) {
            val tk = ((now - opened - k * 45L) / 240f).coerceIn(0f, 1f)
            if (tk < 1f) animating = true
            if (tk <= 0f) continue
            val back = 1f + 2.2f * (tk - 1f) * (tk - 1f) * (tk - 1f) + 1.2f * (tk - 1f) * (tk - 1f)  // ease-out-back
            val s = back * (if (k == index) 1.12f else 1f)
            val (bx, by) = bubblePos(k, n)
            val r = 110f * s
            val a = fade * tk.coerceAtMost(1f) * (if (k == index) 1f else 0.85f)
            val texId = bubbleTex[pages[k].key] ?: continue
            tex(texId, bx - r, by - r, bx + r, by + r, floatArrayOf(a, a, a, a), true)
        }
        return animating
    }

    private fun bubbleBitmap(key: String): Bitmap {
        val b = Bitmap.createBitmap(220, 220, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val color = when (key) {
            Prefs.P_MUSIC -> Neon.PINK
            Prefs.P_WEATHER -> Neon.AMBER
            Prefs.P_AGENDA -> Neon.CYAN
            Prefs.P_SYSTEM -> Neon.GREEN
            Prefs.P_SCREEN -> Neon.VIOLET
            Prefs.P_REMIND -> Neon.WHITE
            else -> Neon.LILAC
        }
        c.drawCircle(110f, 110f, 78f, Neon.fill(0xF00E0A1E.toInt()))
        c.drawCircle(110f, 110f, 78f, Neon.stroke(color, 6f, 16f))
        val st = Neon.stroke(color, 6f, 10f)
        when (key) {
            Prefs.P_MUSIC -> {
                c.drawCircle(90f, 132f, 14f, st); c.drawCircle(132f, 124f, 14f, st)
                c.drawPath(Path().apply { moveTo(104f, 132f); lineTo(104f, 78f); lineTo(146f, 70f); lineTo(146f, 124f) }, st)
            }
            Prefs.P_WEATHER -> Icons.draw(c, 2, true, 110f, 112f, 44f, 6f)
            Prefs.P_AGENDA -> {
                c.drawRoundRect(RectF(76f, 80f, 144f, 144f), 10f, 10f, st)
                c.drawLine(76f, 100f, 144f, 100f, st)
                for (yy in listOf(116f, 132f)) for (xx in listOf(92f, 110f, 128f)) c.drawCircle(xx, yy, 3f, Neon.fill(color))
            }
            Prefs.P_SYSTEM -> {
                c.drawArc(RectF(74f, 74f, 146f, 146f), 135f, 270f, false, Neon.stroke(Neon.TRACK, 7f, 0f))
                c.drawArc(RectF(74f, 74f, 146f, 146f), 135f, 190f, false, st)
                c.drawLine(110f, 110f, 128f, 92f, st)
            }
            Prefs.P_SCREEN -> {
                c.drawRoundRect(RectF(86f, 70f, 134f, 150f), 10f, 10f, st)
                c.drawLine(102f, 138f, 118f, 138f, st)
            }
            Prefs.P_REMIND -> {
                c.drawRoundRect(RectF(78f, 80f, 108f, 110f), 6f, 6f, st)
                c.drawLine(84f, 95f, 92f, 103f, st); c.drawLine(92f, 103f, 104f, 86f, st)
                c.drawLine(120f, 95f, 146f, 95f, st)
                c.drawRoundRect(RectF(78f, 120f, 108f, 150f), 6f, 6f, st)
                c.drawLine(120f, 135f, 146f, 135f, st)
            }
            else -> Icons.moon(c, 108f, 110f, 34f, 6f)
        }
        return b
    }

    // ---------------------------------------------------------------- automation / theme

    private fun automation(now: Long, set: Settings, playing: Boolean) {
        val was = wasPlaying
        wasPlaying = playing
        if (set.musicOnPlay && was == false && playing && visible && current.key != Prefs.P_MUSIC) {
            val mi = pages.indexOfFirst { it.key == Prefs.P_MUSIC }
            if (mi >= 0) jumpRequested = mi
        }
        if (set.autoRotate && visible && !transitioning && !menuOpen && pages.size > 1 &&
            now - lastSwitchAt > set.autoMin * 60_000L
        ) switchRequested = true
    }

    private fun checkBattery(now: Long, set: Settings) {
        if (now - lastBatteryCheck < 30_000L && lastBatteryCheck != 0L) return
        lastBatteryCheck = now
        val bat = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bat?.let { it.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1) } ?: 100
        val status = bat?.getIntExtra(BatteryManager.EXTRA_STATUS, 0) ?: 0
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val active = set.saver && level < 20 && !charging
        if (active != saverActive) {
            saverActive = active
            playIfAllowed()
        }
    }

    private fun updateTheme(set: Settings, snap: MusicTracker.Snapshot) {
        val theme = set.theme
        if (theme.identity) {
            gl.setTheme(false, curA, curB)
            curA = theme.colA; curB = theme.colB
            return
        }
        var ta = theme.colA
        var tb = theme.colB
        if (theme.fromCover) {
            if (music.version != coverVersion) {
                coverVersion = music.version
                val (a, b) = Theme.coverColors(snap.art)
                coverA = a; coverB = b
            }
            ta = coverA; tb = coverB
        }
        curA = approach(curA, ta)
        curB = approach(curB, tb)
        if (curA != ta || curB != tb) requestRender()
        gl.setTheme(true, curA, curB)
    }

    // ---------------------------------------------------------------- helpers

    /** One smoothing step towards a target colour that always ends exactly on it. */
    private fun approach(c: Int, t: Int): Int {
        fun ch(v: Int, sh: Int) = (v shr sh) and 0xFF
        fun step(sh: Int): Int {
            val a = ch(c, sh); val d = ch(t, sh) - a
            if (Math.abs(d) <= 3) return a + d
            return a + (d * 0.12f).toInt().let { if (it == 0) Integer.signum(d) else it }
        }
        return (0xFF shl 24) or (step(16) shl 16) or (step(8) shl 8) or step(0)
    }

    private fun ndcX(x: Float) = x / Layout.DW * 2f - 1f
    private fun ndcY(y: Float) = 1f - y / Layout.DH * 2f

    private fun tex(t: Int, x0: Float, y0: Float, x1: Float, y1: Float, tint: FloatArray, themed: Boolean) =
        gl.drawTex(t, ndcX(x0), ndcY(y0), ndcX(x1), ndcY(y1), tint, themed)

    companion object {
        private const val MENU_R = 430.0
        private const val BUBBLE_R = 80f
        private val CYAN = floatArrayOf(125 / 255f, 249 / 255f, 1f, 1f)
        private val PINK = floatArrayOf(1f, 79 / 255f, 216 / 255f, 1f)

        @Suppress("unused") private val unusedColor = Color.WHITE
    }
}
