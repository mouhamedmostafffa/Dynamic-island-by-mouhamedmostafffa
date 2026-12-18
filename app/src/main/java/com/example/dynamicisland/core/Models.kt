package com.example.dynamicisland.core

import android.app.Notification
import android.app.PendingIntent
import android.graphics.Bitmap

data class NotifData(
    val key: String,
    val pkg: String,
    val appName: String,
    val title: String,
    val text: String,
    val icon: Bitmap?,
    val intent: PendingIntent?,
    val reply: Notification.Action? = null,
)

data class MediaData(
    val pkg: String,
    val title: String,
    val artist: String,
    val art: Bitmap?,
    val playing: Boolean,
    val pos: Long,
    val posTime: Long,
    val speed: Float,
    val duration: Long,
)

data class CallInfo(val key: String, val name: String, val answer: PendingIntent?, val decline: PendingIntent?)
data class PrivacyData(val cam: Boolean, val mic: Boolean, val app: String)
data class RecData(val key: String, val since: Long, val stop: PendingIntent?, val open: PendingIntent?)
data class TransientData(val id: String, val emoji: String, val title: String, val sub: String = "")
data class PrayerSoon(val name: String, val atMs: Long, val now: Boolean)
data class WeatherData(val temp: Int, val code: Int, val rainChance: Int, val updated: Long)
data class PrayerDay(val dayKey: Int, val names: List<String>, val times: List<Long>, val tomorrowFajr: Long)
data class Note(val id: Long, val text: String, val audio: String?)
data class LrcLine(val ms: Long, val text: String)
