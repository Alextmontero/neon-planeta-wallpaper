package com.alex.neonplaneta

import android.app.WallpaperManager
import android.content.Context
import android.content.SharedPreferences
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.SurfaceHolder
import kotlin.math.hypot
import kotlin.math.max

/**
 * "Tinta y bambú": the painted pond with the shishi-odoshi. Tap the cane and it dips, pours, and the first wave
 * brings the next widget. The GL thread draws ([InkRenderer]); widgets are painted on a worker thread.
 */
class InkWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = InkEngine()

    inner class InkEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {

        /** GLSurfaceView that renders into the wallpaper's surface instead of a window. */
        inner class EngineGLSurfaceView(context: Context) : GLSurfaceView(context) {
            override fun getHolder(): SurfaceHolder = surfaceHolder
            fun destroy() = super.onDetachedFromWindow()
        }

        private val ctx: Context get() = this@InkWallpaperService
        private val main = Handler(Looper.getMainLooper())
        private val thread = HandlerThread("ink-widgets").apply { start() }
        private val work = Handler(thread.looper)
        private val prefs by lazy { Prefs.of(ctx) }

        private var glView: EngineGLSurfaceView? = null
        private lateinit var renderer: InkRenderer
        private lateinit var music: MusicTracker

        // worker thread only
        private lateinit var widgets: Map<String, InkWidget>
        private var keys: List<String> = listOf(Prefs.P_MUSIC)
        private var index = 0
        private var nextIndex = 0
        private var shownKey = ""
        private var shownStamp = Long.MIN_VALUE
        private var switching = false
        private var nextStamp = 0L
        private var lastAuto = SystemClock.elapsedRealtime()
        private var wasPlaying = false

        private var visible = false
        private var looping = false
        private var lastNs = 0L
        private var awakeUntil = 0L
        private var surfaceW = 1
        private var surfaceH = 1

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            Ink.init(ctx)
            music = MusicTracker(ctx)
            widgets = createInkWidgets(ctx, music, WeatherSource(ctx), AgendaSource(ctx))
            renderer = InkRenderer(ctx).apply {
                alive = prefs.getBoolean("jp_ambient", true)
                speed = prefs.getFloat("jp_speed", 1f).coerceIn(0.5f, 2f)
                onPoured = { work.post { poured() } }
            }
            glView = EngineGLSurfaceView(ctx).apply {
                setEGLContextClientVersion(3)
                setEGLConfigChooser(false)
                preserveEGLContextOnPause = true
                setRenderer(renderer)
                renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
            }
            prefs.registerOnSharedPreferenceChangeListener(this)
            music.start()
            work.post {
                keys = Prefs.enabled(ctx, "jp_")
                refresh(force = true)
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceW = width
            surfaceH = height
            wake()
        }

        /** The system lost our picture (new window, rotation...): GLSurfaceView does not hear this one by itself. */
        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            super.onSurfaceRedrawNeeded(holder)
            wake()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            this.visible = visible
            work.removeCallbacks(tick)
            if (visible) {
                music.start()
                glView?.onResume()
                work.post { cur()?.onShown(); refresh(force = true) }
                work.post(tick)
                lastNs = 0L
                wake()
            } else {
                Choreographer.getInstance().removeFrameCallback(frame)
                looping = false
                renderer.finishPour()
                glView?.onPause()
            }
        }

        override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
            when {
                key == null -> {}
                key == "jp_order" || key.startsWith("jp_on_") -> work.post {
                    val now = keys.getOrNull(index)
                    keys = Prefs.enabled(ctx, "jp_")
                    index = keys.indexOf(now).coerceAtLeast(0)
                    refresh(force = true)
                }
                key == "rem_ver" || key == "lat" -> work.post { refresh(force = true) }
                key == "jp_ambient" -> { renderer.alive = prefs.getBoolean(key, true); wake() }
                key == "jp_speed" -> renderer.speed = prefs.getFloat(key, 1f).coerceIn(0.5f, 2f)
            }
        }

        // ------------------------------------------------------------------ frames (main thread)

        /** On the display's own beat: 60 fps while the cane pours, 30 for the quiet life, none when still. */
        private val frame = object : Choreographer.FrameCallback {
            override fun doFrame(now: Long) {
                looping = false
                if (!visible) return
                val every = if (renderer.lively) 15_000_000L else 31_000_000L
                if (now - lastNs >= every) {
                    lastNs = now
                    renderer.frameNs = now
                    glView?.requestRender()
                }
                if (!renderer.idle || SystemClock.uptimeMillis() < awakeUntil) loop()
            }
        }

        private fun loop() {
            if (looping || !visible) return
            looping = true
            Choreographer.getInstance().postFrameCallback(frame)
        }

        /** Draws for a while even if nothing moves, so that whatever changed surely reaches the screen. */
        private fun wake() {
            awakeUntil = SystemClock.uptimeMillis() + 1500L
            renderer.wake()
            loop()
        }

        // ------------------------------------------------------------------ widgets (worker thread)

        private fun cur(): InkWidget? = keys.getOrNull(index)?.let { widgets[it] }

        private val tick = object : Runnable {
            override fun run() {
                if (!visible) return
                if (switching) {
                    // the one arriving may still be fetching what it has to say
                    keys.getOrNull(nextIndex)?.let { widgets[it] }?.let {
                        val s = it.stamp()
                        if (s != nextStamp) { nextStamp = s; renderer.paint(next = true) { c -> it.draw(c) } }
                    }
                } else {
                    cur()?.tick()
                    if (keys.size > 1) widgets[keys[(index + 1) % keys.size]]?.tick()     // ready before its turn
                    refresh(force = false)
                    automation()
                }
                work.postDelayed(this, 1000L)
            }
        }

        /** Repaints the widget on show if what it says has changed. */
        private fun refresh(force: Boolean) {
            if (switching) return
            val key = keys.getOrNull(index) ?: return
            val w = widgets[key] ?: return
            val s = w.stamp()
            if (!force && shownKey == key && shownStamp == s) return
            renderer.paint(next = false) { w.draw(it) }
            shownKey = key
            shownStamp = s
            main.post { wake() }
        }

        private fun automation() {
            val playing = music.snapshot().playing
            if (playing && !wasPlaying && prefs.getBoolean("jp_music_on_play", true)) {
                val i = keys.indexOf(Prefs.P_MUSIC)
                if (i >= 0 && i != index) pourTo(i)
            }
            wasPlaying = playing
            if (prefs.getBoolean("jp_auto", false) && keys.size > 1) {
                val every = prefs.getInt("jp_auto_min", 5) * 60_000L
                if (SystemClock.elapsedRealtime() - lastAuto > every) pourTo(-1)
            }
        }

        private fun pourTo(target: Int) {
            if (switching) return
            lastAuto = SystemClock.elapsedRealtime()
            nextIndex = if (target >= 0) target else if (keys.size > 1) (index + 1) % keys.size else index
            val w = keys.getOrNull(nextIndex)?.let { widgets[it] } ?: return
            w.onShown()
            w.tick()
            switching = true
            nextStamp = w.stamp()
            renderer.paint(next = true) { w.draw(it) }
            renderer.startPour()
            main.post { wake() }
        }

        private fun poured() {
            switching = false
            index = nextIndex.coerceIn(0, max(0, keys.size - 1))
            refresh(force = true)
        }

        // ------------------------------------------------------------------ taps

        /** Taps on empty home-screen space are forwarded by the launcher. */
        override fun onCommand(action: String?, x: Int, y: Int, z: Int, extras: Bundle?, resultRequested: Boolean): Bundle? {
            if (action == WallpaperManager.COMMAND_TAP) {
                val s = max(surfaceW / InkGeo.DW, surfaceH / InkGeo.DH)
                tap((x - (surfaceW - InkGeo.DW * s) / 2f) / s, (y - (surfaceH - InkGeo.DH * s) / 2f) / s)
            }
            return super.onCommand(action, x, y, z, extras, resultRequested)
        }

        private fun tap(x: Float, y: Float) {
            if (renderer.pouring) return
            if (onCane(x, y)) { work.post { pourTo(-1) }; return }
            if (x < InkGeo.WX || y < InkGeo.WY || x > InkGeo.WX + InkGeo.WW || y > InkGeo.WY + InkGeo.WH) return
            work.post {
                if (switching) return@post
                val w = cur() ?: return@post
                main.post {
                    if (w.onTap(ctx, x - InkGeo.WX, y - InkGeo.WY)) work.postDelayed({ refresh(force = true) }, 250L)
                }
            }
        }

        private fun onCane(x: Float, y: Float): Boolean {
            if (x in 990f..1115f && y in 1450f..1920f) return true
            val ax = 431f; val ay = 1298f                // mouth and back end at rest
            val vx = 1230f - ax; val vy = 1755f - ay
            val t = (((x - ax) * vx + (y - ay) * vy) / (vx * vx + vy * vy)).coerceIn(0f, 1f)
            return hypot(x - (ax + vx * t), y - (ay + vy * t)) < 120f
        }

        override fun onDestroy() {
            visible = false
            Choreographer.getInstance().removeFrameCallback(frame)
            prefs.unregisterOnSharedPreferenceChangeListener(this)
            work.removeCallbacksAndMessages(null)
            thread.quitSafely()
            glView?.destroy()
            glView = null
            music.release()
            super.onDestroy()
        }
    }
}
