package com.alex.neonplaneta

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow

/**
 * Real audio visualizer: 8 logarithmic frequency bands from Android's global output mix.
 * Only runs while the wallpaper is visible and music is playing.
 */
class AudioBands(private val ctx: Context) {

    val levels = FloatArray(BANDS)            // smoothed 0..1, read by the renderer every frame
    private val target = FloatArray(BANDS)    // raw, written by the capture callback
    private var viz: Visualizer? = null
    private val lock = Any()

    val active: Boolean get() = viz != null

    fun hasPermission() =
        ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun enable(on: Boolean) = synchronized(lock) {
        if (on == (viz != null)) return@synchronized
        if (on) {
            if (!hasPermission()) return@synchronized
            try {
                val v = Visualizer(0)
                v.setEnabled(false)
                v.setCaptureSize(Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024))
                v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer?, w: ByteArray?, rate: Int) {}
                    override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, rate: Int) {
                        if (fft != null) process(fft)
                    }
                }, Visualizer.getMaxCaptureRate(), false, true)
                v.setEnabled(true)
                viz = v
            } catch (_: Throwable) {
                viz = null
            }
        } else {
            try { viz?.setEnabled(false) } catch (_: Throwable) { }
            try { viz?.release() } catch (_: Throwable) { }
            viz = null
            target.fill(0f)
        }
    }

    private fun process(fft: ByteArray) {
        val n = fft.size / 2                  // number of frequency bins
        if (n < 16) return
        for (b in 0 until BANDS) {
            val lo = (2.0 * (n / 2.0).pow(b / BANDS.toDouble())).toInt().coerceIn(1, n - 1)
            val hi = (2.0 * (n / 2.0).pow((b + 1) / BANDS.toDouble())).toInt().coerceIn(lo + 1, n)
            var sum = 0.0
            for (k in lo until hi) {
                val re = fft[2 * k].toDouble()
                val im = fft[2 * k + 1].toDouble()
                sum += hypot(re, im)
            }
            val mag = sum / (hi - lo)
            target[b] = ((20 * log10(1 + mag)) / 42.0).toFloat().coerceIn(0f, 1f)
        }
    }

    /** Called once per rendered frame: fast attack, smooth fall. */
    fun tick() {
        for (b in 0 until BANDS) {
            val t = target[b]
            val k = if (t > levels[b]) 0.55f else 0.12f
            levels[b] += (t - levels[b]) * k
        }
    }

    companion object { const val BANDS = 8 }
}
