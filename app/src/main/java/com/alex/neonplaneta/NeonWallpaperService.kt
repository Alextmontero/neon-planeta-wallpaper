package com.alex.neonplaneta

import android.app.ActivityOptions
import android.app.PendingIntent
import android.app.WallpaperManager
import android.content.Intent
import android.os.Build
import android.provider.CalendarContract
import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import kotlin.math.hypot

class NeonWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = NeonEngine()

    inner class NeonEngine : Engine() {

        /** GLSurfaceView that renders into the wallpaper's surface instead of a window. */
        inner class EngineGLSurfaceView(context: Context) : GLSurfaceView(context) {
            override fun getHolder(): SurfaceHolder = surfaceHolder
            fun destroy() = super.onDetachedFromWindow()
        }

        private var glView: EngineGLSurfaceView? = null
        private lateinit var music: MusicTracker
        private lateinit var bands: AudioBands
        private lateinit var renderer: NeonRenderer
        private var surfaceW = 1
        private var surfaceH = 1

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            val ctx = this@NeonWallpaperService
            music = MusicTracker(ctx)
            bands = AudioBands(ctx)
            renderer = NeonRenderer(ctx, music, bands)
            val view = EngineGLSurfaceView(ctx)
            view.setEGLContextClientVersion(2)
            view.preserveEGLContextOnPause = true
            view.setRenderer(renderer)
            view.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
            renderer.requestRender = { glView?.requestRender() }
            glView = view
            music.start()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceW = width
            surfaceH = height
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            if (visible) {
                music.start()                 // picks up permissions granted meanwhile
                glView?.onResume()
                renderer.onVisible(true)
            } else {
                renderer.onVisible(false)     // pauses the video and the visualizer
                glView?.onPause()
            }
        }

        override fun onCommand(action: String?, x: Int, y: Int, z: Int, extras: Bundle?, resultRequested: Boolean): Bundle? {
            if (action == WallpaperManager.COMMAND_TAP) handleTap(x.toFloat(), y.toFloat())
            return super.onCommand(action, x, y, z, extras, resultRequested)
        }

        private val main = Handler(Looper.getMainLooper())
        private var lastPlanetTap = 0L
        private val pendingSingle = Runnable { planetAction(renderer.settings.tap) }

        /** Taps on empty home-screen space are forwarded by the launcher. */
        private fun handleTap(px: Float, py: Float) {
            val x = px / surfaceW * Layout.DW
            val y = py / surfaceH * Layout.DH

            // radial menu open: pick a widget, or close it
            if (renderer.menuOpen) {
                val k = renderer.menuHit(x, y)
                if (k >= 0) renderer.jumpTo(k) else renderer.closeMenu()
                return
            }

            // the planet: single tap / double tap actions from the settings
            if (hypot(x - Layout.PLANET_X, y - Layout.PLANET_Y) <= Layout.PLANET_R + 40f) {
                val set = renderer.settings
                val now = SystemClock.uptimeMillis()
                if (set.doubleTap == "none") {
                    planetAction(set.tap)
                } else if (now - lastPlanetTap < DOUBLE_TAP_MS) {
                    main.removeCallbacks(pendingSingle)
                    lastPlanetTap = 0L
                    planetAction(set.doubleTap)
                } else {
                    lastPlanetTap = now
                    main.removeCallbacks(pendingSingle)
                    main.postDelayed(pendingSingle, DOUBLE_TAP_MS)
                }
                return
            }

            val inCard = x in Layout.CARD_X..(Layout.CARD_X + Layout.CARD_W) &&
                y in Layout.CARD_Y..(Layout.CARD_Y + Layout.CARD_H)
            if (renderer.isAgendaPage && inCard) {
                openCalendar()
                return
            }
            if (!renderer.isMusicPage) return
            val cy = Layout.sy(Layout.CTRL_Y)
            fun near(cx: Float, r: Float) = hypot(x - cx, y - cy) <= r
            val coverL = Layout.sx(Layout.COVER_X)
            val coverT = Layout.sy(Layout.COVER_Y)
            when {
                near(Layout.sx(Layout.PLAY_X), 100f) -> music.playPause()
                near(Layout.sx(Layout.PREV_X), 95f) -> music.previous()
                near(Layout.sx(Layout.NEXT_X), 95f) -> music.next()
                x in coverL..(coverL + Layout.COVER_S) && y in coverT..(coverT + Layout.COVER_S) -> music.openApp()
            }
        }

        private fun planetAction(action: String) {
            when (action) {
                "next" -> renderer.requestSwitch()
                "menu" -> renderer.toggleMenu()
            }
        }

        private fun openCalendar() {
            val ctx = this@NeonWallpaperService
            val uri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
                .appendPath(System.currentTimeMillis().toString()).build()
            val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                val pi = PendingIntent.getActivity(ctx, 7, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val opts = if (Build.VERSION.SDK_INT >= 34) {
                    ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                        .toBundle()
                } else null
                pi.send(ctx, 0, null, null, null, null, opts)
            } catch (_: Exception) {
                try { startActivity(intent) } catch (_: Exception) { }
            }
        }

        override fun onDestroy() {
            main.removeCallbacks(pendingSingle)
            renderer.release()
            glView?.destroy()
            glView = null
            music.release()
            super.onDestroy()
        }
    }

    companion object {
        private const val DOUBLE_TAP_MS = 320L
    }
}
