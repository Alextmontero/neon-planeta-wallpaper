package com.alex.neonplaneta

import android.app.WallpaperManager
import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Bundle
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

        /** Taps on empty home-screen space are forwarded by the launcher; map them to the card buttons. */
        private fun handleTap(px: Float, py: Float) {
            val x = px / surfaceW * Layout.DW
            val y = py / surfaceH * Layout.DH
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

        override fun onDestroy() {
            renderer.release()
            glView?.destroy()
            glView = null
            music.release()
            super.onDestroy()
        }
    }
}
