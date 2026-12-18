package com.example.dynamicisland.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import kotlin.math.hypot
import kotlin.math.pow

/**
 * موجات الصوت الحقيقية من الـ output mix. لو الجهاز منع الـ Visualizer
 * بنرجع لأنيميشن بديل (bands = null).
 */
object VisualizerEngine {
    private var viz: Visualizer? = null
    private var smooth = FloatArray(5)

    fun start(ctx: Context) {
        if (viz != null) return
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        try {
            val v = Visualizer(0)
            v.enabled = false
            v.captureSize = Visualizer.getCaptureSizeRange()[0]
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(visualizer: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}

                override fun onFftDataCapture(visualizer: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                    if (fft == null) return
                    val bins = fft.size / 2
                    val edges = intArrayOf(1, 3, 7, 14, 28, bins)
                    val out = FloatArray(5)
                    for (b in 0 until 5) {
                        var sum = 0f
                        var n = 0
                        var k = edges[b]
                        while (k < edges[b + 1] && k < bins) {
                            sum += hypot(fft[2 * k].toFloat(), fft[2 * k + 1].toFloat())
                            n++
                            k++
                        }
                        val avg = if (n > 0) sum / n else 0f
                        val level = (avg / 70f).coerceIn(0f, 1f).pow(0.7f)
                        smooth[b] = maxOf(level, smooth[b] * 0.65f)
                        out[b] = smooth[b]
                    }
                    IslandBus.bands.value = out
                }
            }, Visualizer.getMaxCaptureRate() / 2, false, true)
            v.enabled = true
            viz = v
        } catch (_: Throwable) {
            viz = null
        }
    }

    fun stop() {
        try {
            viz?.enabled = false
            viz?.release()
        } catch (_: Throwable) {
        }
        viz = null
        IslandBus.bands.value = null
    }
}
