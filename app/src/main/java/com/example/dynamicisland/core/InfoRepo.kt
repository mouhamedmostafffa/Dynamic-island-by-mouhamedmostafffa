package com.example.dynamicisland.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import com.example.dynamicisland.data.Cfg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** الطقس (Open-Meteo) ومواقيت الصلاة (Adhan أوفلاين). */
object InfoRepo {
    fun dayKey(ms: Long): Int {
        val c = Calendar.getInstance()
        c.timeInMillis = ms
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    fun location(ctx: Context): Pair<Double, Double> {
        val s = Cfg.value
        if (s.useGps && ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            try {
                val lm = ctx.getSystemService(LocationManager::class.java)
                val l = lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
                if (l != null) return l.latitude to l.longitude
            } catch (_: Exception) {
            }
        }
        return s.lat.toDouble() to s.lon.toDouble()
    }

    fun refreshPrayer(ctx: Context) {
        try {
            val (lat, lon) = location(ctx)
            val params = when (Cfg.value.prayerMethod) {
                1 -> CalculationMethod.UMM_AL_QURA.parameters
                2 -> CalculationMethod.MUSLIM_WORLD_LEAGUE.parameters
                3 -> CalculationMethod.KARACHI.parameters
                else -> CalculationMethod.EGYPTIAN.parameters
            }
            val c = Coordinates(lat, lon)
            val now = Date()
            val today = PrayerTimes(c, DateComponents.from(now), params)
            val tmr = PrayerTimes(c, DateComponents.from(Date(now.time + 86_400_000L)), params)
            IslandBus.prayer.value = PrayerDay(
                dayKey(now.time),
                listOf("الفجر", "الظهر", "العصر", "المغرب", "العشاء"),
                listOf(today.fajr.time, today.dhuhr.time, today.asr.time, today.maghrib.time, today.isha.time),
                tmr.fajr.time
            )
        } catch (_: Exception) {
        }
    }

    suspend fun refreshWeather(ctx: Context) {
        val (lat, lon) = location(ctx)
        val url = "https://api.open-meteo.com/v1/forecast?latitude=" + String.format(Locale.US, "%.4f", lat) +
            "&longitude=" + String.format(Locale.US, "%.4f", lon) +
            "&current=temperature_2m,weather_code&hourly=precipitation_probability&forecast_hours=3&timezone=auto"
        val body = withContext(Dispatchers.IO) { Http.get(url) } ?: return
        try {
            val o = JSONObject(body)
            val cur = o.getJSONObject("current")
            val hours = o.getJSONObject("hourly").getJSONArray("precipitation_probability")
            var rain = 0
            for (i in 0 until hours.length()) rain = maxOf(rain, hours.optInt(i, 0))
            IslandBus.weather.value = WeatherData(
                Math.round(cur.getDouble("temperature_2m")).toInt(),
                cur.getInt("weather_code"),
                rain,
                System.currentTimeMillis()
            )
        } catch (_: Exception) {
        }
    }

    fun weatherEmoji(code: Int): String = when (code) {
        0 -> "☀️"
        1, 2 -> "🌤"
        3 -> "☁️"
        45, 48 -> "🌫"
        in 51..67 -> "🌧"
        in 71..77 -> "❄️"
        in 80..82 -> "🌦"
        in 95..99 -> "⛈"
        else -> "🌡"
    }
}
