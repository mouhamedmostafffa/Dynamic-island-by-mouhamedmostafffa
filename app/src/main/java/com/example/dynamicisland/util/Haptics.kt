package com.example.dynamicisland.util

import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager

object Haptics {
    fun pulse(ctx: Context, pattern: LongArray = longArrayOf(0, 120, 80, 120)) {
        try {
            val v = ctx.getSystemService(VibratorManager::class.java).defaultVibrator
            v.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } catch (_: Exception) {
        }
    }
}
