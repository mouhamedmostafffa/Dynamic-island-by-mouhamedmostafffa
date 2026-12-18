package com.example.dynamicisland.util

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.io.File
import kotlin.math.abs

data class BattInfo(val level: Int, val charging: Boolean, val tempC: Float, val watt: Float)

object BatteryInfo {
    fun read(ctx: Context): BattInfo {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val temp = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val mv = i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val bm = ctx.getSystemService(BatteryManager::class.java)
        val raw = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val a = if (raw == Int.MIN_VALUE) 0L else abs(raw).toLong()
        // بعض الأجهزة بتقرأ بالـ mA بدل µA
        val ua = if (a in 1..19999) a * 1000 else a
        val watt = (ua / 1_000_000.0 * (mv / 1000.0)).toFloat()
        val pct = if (scale > 0) level * 100 / scale else level
        return BattInfo(pct, plugged != 0 || status == BatteryManager.BATTERY_STATUS_CHARGING, temp, watt)
    }
}

object SysStats {
    fun ram(ctx: Context): Pair<Long, Long> {
        val am = ctx.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        return (mi.totalMem - mi.availMem) to mi.totalMem
    }

    /** تقريب: متوسط (التردد الحالي ÷ الأقصى) لكل الأنوية، لأن /proc/stat ممنوع من أندرويد 8. */
    fun cpu(): Int {
        var sum = 0.0
        var n = 0
        for (i in 0 until Runtime.getRuntime().availableProcessors()) {
            try {
                val cur = File("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq").readText().trim().toDouble()
                val max = File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq").readText().trim().toDouble()
                if (max > 0) {
                    sum += cur / max
                    n++
                }
            } catch (_: Exception) {
            }
        }
        return if (n == 0) -1 else (sum / n * 100).toInt().coerceIn(0, 100)
    }
}
