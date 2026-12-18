package com.example.dynamicisland.core

import java.net.HttpURLConnection
import java.net.URL

object Http {
    fun get(url: String): String? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "DynamicIsland/1.0 (Android)")
        if (c.responseCode in 200..299) c.inputStream.bufferedReader().use { it.readText() } else null
    } catch (_: Exception) {
        null
    }
}
