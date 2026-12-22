package com.alex.neonplaneta

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.opengl.GLSurfaceView
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.SurfaceHolder
import java.util.Calendar
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import kotlin.math.max

/** What a touch on a scene means. */
sealed class Hit {
    object None : Hit()
    object Next : Hit()
    /** The scene deals with it by itself. */
    object Scene : Hit()
    /** On the widget, in its own coordinates. */
    class Widget(val x: Float, val y: Float) : Hit()
}

/**
 * Engine shared by the GPU wallpapers made of one [SceneRenderer] and a set of widgets that take turns.
 * The GL thread draws, a worker thread paints widgets, the main thread keeps the beat.
 */
abstract class SceneWallpaperService : WallpaperService() {

    protected abstract val prefix: String
    protected abstract fun createRenderer(ctx: Context): SceneRenderer
    protected abstract fun createWidgets(ctx: Context, music: MusicTracker, weather: WeatherSource, agenda: AgendaSource): Map<String, InkWidget>
    protected abstract fun hit(r: SceneRenderer, x: Float, y: Float): Hit
    /** Extra number handed to the renderer along with a painted widget. */
    protected open fun tag(w: InkWidget, index: Int): Int = 0
    protected open fun applyPrefs(r: SceneRenderer, p: SharedPreferences) {}
    protected open fun onShown(r: SceneRenderer, hiddenMs: Long) {}
    protected open val listensToMusic = false
    /** A touch on a widget that has nothing to do there calls the next one. */
    protected open val missMeansNext = false

    override fun onCreateEngine(): Engine = SceneEngine()

    inner class SceneEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {

        /** GLSurfaceView that renders into the wallpaper's surface instead of a window. */
        inner class EngineGLSurfaceView(context: Context) : GLSurfaceView(context) {
            override fun getHolder(): SurfaceHolder = surfaceHolder
            fun destroy() = super.onDetachedFromWindow()
        }

        /** Opaque 8-bit colour, with depth if the scene wants it; the nearest thing if the phone has no exact match. */
        private inner class Chooser(val r: SceneRenderer) : GLSurfaceView.EGLConfigChooser {
            override fun chooseConfig(egl: EGL10, d: EGLDisplay): EGLConfig {
                fun get(c: EGLConfig, a: Int): Int { val v = IntArray(1); return if (egl.eglGetConfigAttrib(d, c, a, v)) v[0] else 0 }
                for (depth in if (r.needsDepth) intArrayOf(24, 16, 0) else intArrayOf(0)) {
                    val want = intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, depth, EGL10.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT, EGL10.EGL_RENDERABLE_TYPE, 0x40, EGL10.EGL_NONE)
                    val list = arrayOfNulls<EGLConfig>(128); val n = IntArray(1)
                    if (!egl.eglChooseConfig(d, want, list, list.size, n)) continue
                    val all = list.take(n[0]).filterNotNull().filter { get(it, EGL10.EGL_RED_SIZE) == 8 && get(it, EGL10.EGL_SAMPLES) == 0 }
                    val c = all.firstOrNull { get(it, EGL10.EGL_ALPHA_SIZE) == 0 } ?: all.firstOrNull() ?: continue
                    r.eglInfo = "EGL a${get(c, EGL10.EGL_ALPHA_SIZE)} d${get(c, EGL10.EGL_DEPTH_SIZE)} s${get(c, EGL10.EGL_STENCIL_SIZE)}"
                    return c
                }
                throw IllegalArgumentException("sin configuración EGL")
            }
        }

        private val ctx: Context get() = this@SceneWallpaperService
        private val main = Handler(Looper.getMainLooper())
        private val thread = HandlerThread("${prefix}widgets").apply { start() }
        private val work = Handler(thread.looper)
        private val prefs by lazy { Prefs.of(ctx) }

        private var glView: EngineGLSurfaceView? = null
        private lateinit var renderer: SceneRenderer
        private lateinit var music: MusicTracker
        private lateinit var bands: AudioBands

        // worker thread only
        private lateinit var widgets: Map<String, InkWidget>
        private var keys: List<String> = listOf(Prefs.P_MUSIC)
        private var index = 0
        private var nextIndex = 0
        private var shownKey = ""
        private var shownStamp = Long.MIN_VALUE
        private var nextStamp = 0L
        private var switching = false
        private var lastAuto = SystemClock.elapsedRealtime()
        private var wasPlaying = false

        private var visible = false
        private var looping = false
        private var lastNs = 0L
        private var awakeUntil = 0L
        private var hiddenAt = 0L
        private var surfaceW = 1
        private var surfaceH = 1

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            BuildInfo.watch(ctx)
            Ink.init(ctx)
            music = MusicTracker(ctx)
            bands = AudioBands(ctx)
            widgets = createWidgets(ctx, music, WeatherSource(ctx), AgendaSource(ctx))
            renderer = createRenderer(ctx).apply {
                alive = prefs.getBoolean(prefix + "ambient", true)
                speed = prefs.getFloat(prefix + "speed", 1f).coerceIn(0.5f, 2f)
                bands = this@SceneEngine.bands
                onSwitched = { work.post { switched() } }
            }
            surroundings()
            applyPrefs(renderer, prefs)
            glView = EngineGLSurfaceView(ctx).apply {
                setEGLContextClientVersion(3)
                setEGLConfigChooser(Chooser(renderer))
                preserveEGLContextOnPause = true
                setRenderer(renderer)
                renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
            }
            prefs.registerOnSharedPreferenceChangeListener(this)
            music.start()
            work.post {
                keys = Prefs.enabled(ctx, prefix)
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
                surroundings()
                onShown(renderer, if (hiddenAt == 0L) Long.MAX_VALUE else SystemClock.elapsedRealtime() - hiddenAt)
                glView?.onResume()
                work.post { cur()?.onShown(); refresh(force = true) }
                work.post(tick)
                lastNs = 0L
                wake()
            } else {
                hiddenAt = SystemClock.elapsedRealtime()
                Choreographer.getInstance().removeFrameCallback(frame)
                looping = false
                renderer.finishSwitch()
                glView?.onPause()
                work.post { bands.enable(false) }
            }
        }

        override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
            when {
                key == null -> {}
                key == prefix + "order" || key.startsWith(prefix + "on_") -> work.post {
                    val now = keys.getOrNull(index)
                    keys = Prefs.enabled(ctx, prefix)
                    index = keys.indexOf(now).coerceAtLeast(0)
                    refresh(force = true)
                }
                key == "rem_ver" || key == "lat" -> work.post { surroundings(); refresh(force = true) }
                key == prefix + "ambient" -> { renderer.alive = prefs.getBoolean(key, true); wake() }
                key == prefix + "speed" -> renderer.speed = prefs.getFloat(key, 1f).coerceIn(0.5f, 2f)
                key.startsWith(prefix) -> { surroundings(); applyPrefs(renderer, prefs); wake() }
            }
        }

        // ------------------------------------------------------------------ frames (main thread)

        /** On the display's own beat: 60 fps when something quick is going on, 30 for the quiet life, none when still. */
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

        // ------------------------------------------------------------------ the world outside

        private fun surroundings() {
            val now = System.currentTimeMillis()
            val place = Prefs.place(ctx)
            renderer.day = when (prefs.getInt(prefix + "light", 0)) {
                1 -> 0f
                2 -> 1f
                else -> if (place != null) ((Astro.sunAltitude(now, place.lat, place.lon) + 4.0) / 10.0).toFloat().coerceIn(0f, 1f)
                else {
                    val c = Calendar.getInstance()
                    val h = c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f
                    minOf((h - 7f) / 1.5f, (20f - h) / 1.5f).coerceIn(0f, 1f)
                }
            }
            ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let {
                renderer.battery = it.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1).toFloat()
                renderer.charging = it.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            }
        }

        // ------------------------------------------------------------------ widgets (worker thread)

        private fun cur(): InkWidget? = keys.getOrNull(index)?.let { widgets[it] }
        private var beats = 0

        private val tick = object : Runnable {
            override fun run() {
                if (!visible) return
                if (++beats % 30 == 0) surroundings()
                val playing = music.snapshot().playing
                renderer.playing = playing
                bands.enable(playing && (listensToMusic || keys.getOrNull(index) == Prefs.P_MUSIC || keys.getOrNull(nextIndex) == Prefs.P_MUSIC))
                if (switching) {
                    // the one arriving may still be fetching what it has to say
                    keys.getOrNull(nextIndex)?.let { widgets[it] }?.let {
                        val s = it.stamp()
                        if (s != nextStamp) { nextStamp = s; renderer.paint(true, tag(it, nextIndex)) { c -> it.draw(c) } }
                    }
                } else {
                    cur()?.tick()
                    if (keys.size > 1) widgets[keys[(index + 1) % keys.size]]?.tick()     // ready before its turn
                    refresh(force = false)
                    automation(playing)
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
            renderer.paint(false, tag(w, index)) { w.draw(it) }
            shownKey = key
            shownStamp = s
            main.post { wake() }
        }

        private fun automation(playing: Boolean) {
            if (playing && !wasPlaying && prefs.getBoolean(prefix + "music_on_play", true)) {
                val i = keys.indexOf(Prefs.P_MUSIC)
                if (i >= 0 && i != index) switchTo(i)
            }
            wasPlaying = playing
            if (prefs.getBoolean(prefix + "auto", false) && keys.size > 1) {
                val every = prefs.getInt(prefix + "auto_min", 5) * 60_000L
                if (SystemClock.elapsedRealtime() - lastAuto > every) switchTo(-1)
            }
        }

        private fun switchTo(target: Int) {
            if (switching) return
            lastAuto = SystemClock.elapsedRealtime()
            nextIndex = if (target >= 0) target else if (keys.size > 1) (index + 1) % keys.size else index
            val w = keys.getOrNull(nextIndex)?.let { widgets[it] } ?: return
            w.onShown()
            w.tick()
            switching = true
            nextStamp = w.stamp()
            renderer.paint(true, tag(w, nextIndex)) { w.draw(it) }
            renderer.startSwitch()
            main.post { wake() }
        }

        private fun switched() {
            switching = false
            index = nextIndex.coerceIn(0, max(0, keys.size - 1))
            refresh(force = true)
        }

        // ------------------------------------------------------------------ taps

        /** Taps on empty home-screen space are forwarded by the launcher. */
        override fun onCommand(action: String?, x: Int, y: Int, z: Int, extras: Bundle?, resultRequested: Boolean): Bundle? {
            if (action == WallpaperManager.COMMAND_TAP) {
                val s = max(surfaceW / SceneRenderer.DW, surfaceH / SceneRenderer.DH)
                tap((x - (surfaceW - SceneRenderer.DW * s) / 2f) / s, (y - (surfaceH - SceneRenderer.DH * s) / 2f) / s)
            }
            return super.onCommand(action, x, y, z, extras, resultRequested)
        }

        private fun tap(x: Float, y: Float) {
            when (val h = hit(renderer, x, y)) {
                Hit.None -> {}
                Hit.Next -> if (!renderer.switching) work.post { switchTo(-1) }
                Hit.Scene -> { renderer.touch(x, y); wake() }
                is Hit.Widget -> if (!renderer.switching) work.post {
                    if (switching) return@post
                    val w = cur() ?: return@post
                    main.post {
                        if (w.onTap(ctx, h.x, h.y)) work.postDelayed({ refresh(force = true) }, 250L)
                        else if (missMeansNext) work.post { switchTo(-1) }
                    }
                }
            }
        }

        override fun onDestroy() {
            visible = false
            Choreographer.getInstance().removeFrameCallback(frame)
            prefs.unregisterOnSharedPreferenceChangeListener(this)
            work.removeCallbacksAndMessages(null)
            bands.enable(false)
            thread.quitSafely()
            glView?.destroy()
            glView = null
            music.release()
            super.onDestroy()
        }
    }
}
