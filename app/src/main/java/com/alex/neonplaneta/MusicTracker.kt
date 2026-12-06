package com.alex.neonplaneta

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/** Follows the active media session (Spotify, etc.): metadata, play state, position and controls. */
class MusicTracker(private val ctx: Context) {

    data class Snapshot(
        val hasSession: Boolean,
        val title: String,
        val artist: String,
        val art: Bitmap?,
        val playing: Boolean,
        val durationMs: Long,
    )

    @Volatile var version = 0
        private set

    private val main = Handler(Looper.getMainLooper())
    private val msm = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val component = ComponentName(ctx, MediaListenerService::class.java)

    @Volatile private var controller: MediaController? = null
    @Volatile private var title = ""
    @Volatile private var artist = ""
    @Volatile private var art: Bitmap? = null
    @Volatile private var duration = 0L
    @Volatile private var state: PlaybackState? = null
    private var listening = false

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            readMeta(metadata); version++
        }

        override fun onPlaybackStateChanged(s: PlaybackState?) {
            state = s; version++
        }

        override fun onSessionDestroyed() {
            attach(null)
            refresh()
        }
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list -> pick(list) }

    val playing: Boolean get() = state?.state == PlaybackState.STATE_PLAYING

    /** Safe to call repeatedly; does nothing harmful if notification access was not granted yet. */
    fun start() {
        main.post {
            try {
                if (!listening) {
                    msm.addOnActiveSessionsChangedListener(sessionsListener, component, main)
                    listening = true
                }
                pick(msm.getActiveSessions(component))
            } catch (_: SecurityException) {
                // Notification access not granted yet (see SetupActivity)
            }
        }
    }

    private fun refresh() {
        try { pick(msm.getActiveSessions(component)) } catch (_: SecurityException) { }
    }

    private fun pick(list: List<MediaController>?) {
        val best = list?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: list?.firstOrNull()
        if (best?.sessionToken != controller?.sessionToken) attach(best)
    }

    private fun attach(c: MediaController?) {
        controller?.unregisterCallback(callback)
        controller = c
        c?.registerCallback(callback, main)
        readMeta(c?.metadata)
        state = c?.playbackState
        version++
    }

    private fun readMeta(m: MediaMetadata?) {
        title = m?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
        artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: m?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
        art = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: m?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        duration = m?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
    }

    fun snapshot() = Snapshot(controller != null, title, artist, art, playing, duration)

    /** Current position, extrapolated between Android's (infrequent) position updates. */
    fun positionMs(): Long {
        val s = state ?: return 0L
        var p = s.position
        if (s.state == PlaybackState.STATE_PLAYING && s.lastPositionUpdateTime > 0) {
            p += ((SystemClock.elapsedRealtime() - s.lastPositionUpdateTime) * s.playbackSpeed).toLong()
        }
        val d = duration
        return if (d > 0) p.coerceIn(0L, d) else p.coerceAtLeast(0L)
    }

    fun playPause() {
        val c = controller ?: return
        if (playing) c.transportControls.pause() else c.transportControls.play()
    }

    fun next() { controller?.transportControls?.skipToNext() }
    fun previous() { controller?.transportControls?.skipToPrevious() }

    /** Opens the player app (only from a tap on the album cover). */
    fun openApp() {
        val c = controller ?: return
        try {
            val pi = c.sessionActivity
            if (pi != null) {
                val opts = if (Build.VERSION.SDK_INT >= 34) {
                    ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                        .toBundle()
                } else null
                pi.send(ctx, 0, null, null, null, null, opts)
                return
            }
        } catch (_: Exception) { }
        ctx.packageManager.getLaunchIntentForPackage(c.packageName)?.let {
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { ctx.startActivity(it) } catch (_: Exception) { }
        }
    }

    fun release() {
        main.post {
            controller?.unregisterCallback(callback)
            controller = null
            if (listening) {
                try { msm.removeOnActiveSessionsChangedListener(sessionsListener) } catch (_: Exception) { }
                listening = false
            }
        }
    }
}
