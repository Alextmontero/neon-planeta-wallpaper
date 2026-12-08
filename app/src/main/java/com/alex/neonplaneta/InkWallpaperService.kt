package com.alex.neonplaneta

import android.app.WallpaperManager
import android.content.SharedPreferences
import android.graphics.Canvas
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.SurfaceHolder
import kotlin.math.max

/** "Tinta y bambú": the painted pond with the shishi-odoshi. Tap the cane to pour water and change widget. */
class InkWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = InkEngine()

    inner class InkEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private val ctx get() = this@InkWallpaperService
        private val thread = HandlerThread("ink-render").apply { start() }
        private val h = Handler(thread.looper)
        private val main = Handler(Looper.getMainLooper())

        private var scene: InkScene? = null
        private lateinit var music: MusicTracker
        private lateinit var widgets: Map<String, InkWidget>
        private var keys: List<String> = listOf(Prefs.P_MUSIC)
        private var index = 0
        private var nextIndex = 0

        private var visible = false
        private var animating = false
        private var anim: InkAnim? = null
        private var lastFrameNs = 0L
        private var choreo: Choreographer? = null
        private var surfaceW = 1
        private var surfaceH = 1
        private var scale = 1f
        private var offX = 0f
        private var offY = 0f
        private var lastAuto = SystemClock.elapsedRealtime()
        private var wasPlaying = false

        private val prefs by lazy { Prefs.of(ctx) }
        private val speed get() = prefs.getFloat("jp_speed", 1f).coerceIn(0.5f, 2f)
        private val wobbleOn get() = prefs.getBoolean("jp_wobble", false)

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            Ink.init(ctx)
            music = MusicTracker(ctx)
            widgets = createInkWidgets(ctx, music, WeatherSource(ctx), AgendaSource(ctx))
            keys = Prefs.enabled(ctx, "jp_")
            prefs.registerOnSharedPreferenceChangeListener(this)
            music.start()
            h.post {
                choreo = Choreographer.getInstance()
                scene = InkScene(ctx)
                refreshCurrent(force = true)
                drawNow()
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceW = width
            surfaceH = height
            h.post { drawNow() }
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            super.onSurfaceRedrawNeeded(holder)
            h.post { drawNow() }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            h.removeCallbacks(tick)
            h.post {
                choreo?.removeFrameCallback(frame)
                val a = anim
                if (a != null && !a.swapped && nextIndex != index) { scene?.swap(); index = nextIndex }
                anim = null
                animating = false
            }
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            this.visible = visible
            h.removeCallbacks(tick)
            if (visible) {
                music.start()
                curWidget()?.onShown()
                h.post(tick)
            }
        }

        override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
            if (key == null) return
            when {
                key == "jp_order" || key.startsWith("jp_on_") -> h.post {
                    val cur = keys.getOrNull(index)
                    keys = Prefs.enabled(ctx, "jp_")
                    index = keys.indexOf(cur).coerceAtLeast(0)
                    refreshCurrent(force = true)
                    drawNow()
                }
                key == "rem_ver" || key == "lat" || key == "jp_wobble" -> h.post { refreshCurrent(force = true); drawNow() }
            }
        }

        // ------------------------------------------------------------------ ticking

        private val tick = object : Runnable {
            override fun run() {
                if (!visible) return
                if (!animating) {
                    curWidget()?.tick()
                    if (refreshCurrent(force = false) || wobbleOn) drawNow()
                    automation()
                }
                h.postDelayed(this, if (wobbleOn && !animating) 66L else 1000L)
            }
        }

        private fun curWidget(): InkWidget? = keys.getOrNull(index)?.let { widgets[it] }

        private fun automation() {
            val playing = music.snapshot().playing
            if (playing && !wasPlaying && prefs.getBoolean("jp_music_on_play", true)) {
                val i = keys.indexOf(Prefs.P_MUSIC)
                if (i >= 0 && i != index) startSwitch(i)
            }
            wasPlaying = playing
            if (prefs.getBoolean("jp_auto", false) && keys.size > 1) {
                val every = prefs.getInt("jp_auto_min", 5) * 60_000L
                if (SystemClock.elapsedRealtime() - lastAuto > every) startSwitch(-1)
            }
        }

        /** Re-renders the current widget if its content changed. */
        private fun refreshCurrent(force: Boolean): Boolean {
            val s = scene ?: return false
            val key = keys.getOrNull(index) ?: return false
            val w = widgets[key] ?: return false
            if (!force && s.cur.key == key && s.cur.stamp == w.stamp()) return false
            s.paint(s.cur, w)
            return true
        }

        // ------------------------------------------------------------------ the pour

        private fun startSwitch(target: Int) {
            val s = scene ?: return
            if (animating) return
            lastAuto = SystemClock.elapsedRealtime()
            nextIndex = if (target >= 0) target else if (keys.size > 1) (index + 1) % keys.size else index
            val w = widgets[keys[nextIndex]] ?: return
            w.onShown()
            w.tick()
            s.paint(s.next, w)
            anim = InkAnim(sameWidget = nextIndex == index)
            animating = true
            lastFrameNs = 0L
            choreo?.removeFrameCallback(frame)
            choreo?.postFrameCallback(frame)
        }

        /** Runs on every vsync while the pour is animating. */
        private val frame = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val a = anim ?: return
                val dt = if (lastFrameNs == 0L) 1f / 60f else (frameTimeNanos - lastFrameNs) / 1e9f
                lastFrameNs = frameTimeNanos
                a.step(dt * speed)
                if (a.swapNow) {
                    scene?.swap()
                    index = nextIndex
                }
                if (a.done || a.t > 8f) {
                    if (!a.swapped && nextIndex != index) { scene?.swap(); index = nextIndex }
                    anim = null
                    animating = false
                    drawNow()
                    return
                }
                drawNow(a)
                choreo?.postFrameCallback(this)
            }
        }

        // ------------------------------------------------------------------ taps

        override fun onCommand(action: String?, x: Int, y: Int, z: Int, extras: Bundle?, resultRequested: Boolean): Bundle? {
            if (action == WallpaperManager.COMMAND_TAP) {
                val dx = (x - offX) / scale
                val dy = (y - offY) / scale
                h.post { handleTap(dx, dy) }
            }
            return super.onCommand(action, x, y, z, extras, resultRequested)
        }

        private fun handleTap(x: Float, y: Float) {
            val s = scene ?: return
            if (animating) return
            if (s.hitsCane(x, y)) {
                startSwitch(-1)
                return
            }
            if (s.inWidget(x, y)) {
                val w = curWidget() ?: return
                val lx = x - InkScene.WX
                val ly = y - InkScene.WY
                main.post {
                    if (w.onTap(ctx, lx, ly)) h.postDelayed({ refreshCurrent(force = true); drawNow() }, 250L)
                }
            }
        }

        // ------------------------------------------------------------------ drawing

        private fun drawNow(a: InkAnim? = null) {
            val s = scene ?: return
            val holder = surfaceHolder ?: return
            var c: Canvas? = null
            try {
                c = try { holder.lockHardwareCanvas() } catch (_: Exception) { null } ?: holder.lockCanvas()
                if (c == null) return
                scale = max(surfaceW / InkScene.DW, surfaceH / InkScene.DH)
                offX = (surfaceW - InkScene.DW * scale) / 2f
                offY = (surfaceH - InkScene.DH * scale) / 2f
                c.drawColor(0xFFEDE6D8.toInt())
                c.save()
                c.translate(offX, offY)
                c.scale(scale, scale)
                val wob = if (wobbleOn || animating) SystemClock.uptimeMillis() / 1000f else 0f
                s.draw(c, a, wob)
                c.restore()
            } catch (_: Exception) {
            } finally {
                if (c != null) try { holder.unlockCanvasAndPost(c) } catch (_: Exception) { }
            }
        }

        override fun onDestroy() {
            prefs.unregisterOnSharedPreferenceChangeListener(this)
            h.removeCallbacksAndMessages(null)
            h.post {
                choreo?.removeFrameCallback(frame)
                scene?.release()
                scene = null
                thread.quitSafely()
            }
            music.release()
            super.onDestroy()
        }
    }
}
