package com.example.dynamicisland.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** كلمات متزامنة من LRCLIB (مجاني). */
object Lyrics {
    private val cache = HashMap<String, List<LrcLine>>()
    private val tsRegex = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?\\]")

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun str(o: JSONObject, k: String): String = if (o.isNull(k)) "" else o.optString(k, "")

    suspend fun fetch(title: String, artist: String, durMs: Long): List<LrcLine> {
        val key = "$artist|$title"
        cache[key]?.let { return it }
        val res = withContext(Dispatchers.IO) {
            try {
                val sec = (durMs / 1000).toInt()
                val q = "track_name=" + enc(title) + "&artist_name=" + enc(artist) +
                    (if (sec > 0) "&duration=$sec" else "")
                var synced = ""
                val body = Http.get("https://lrclib.net/api/get?$q")
                if (body != null) synced = str(JSONObject(body), "syncedLyrics")
                if (synced.isBlank()) {
                    val sb = Http.get("https://lrclib.net/api/search?q=" + enc("$artist $title"))
                    if (sb != null) {
                        val arr = JSONArray(sb)
                        for (i in 0 until arr.length()) {
                            val s = str(arr.getJSONObject(i), "syncedLyrics")
                            if (s.isNotBlank()) {
                                synced = s
                                break
                            }
                        }
                    }
                }
                parse(synced)
            } catch (_: Exception) {
                emptyList<LrcLine>()
            }
        }
        if (res.isNotEmpty()) cache[key] = res
        return res
    }

    private fun parse(lrc: String): List<LrcLine> {
        val out = ArrayList<LrcLine>()
        for (line in lrc.lines()) {
            val stamps = tsRegex.findAll(line).toList()
            if (stamps.isEmpty()) continue
            val text = line.substring(stamps.last().range.last + 1).trim()
            for (m in stamps) {
                val mm = m.groupValues[1].toLong()
                val ss = m.groupValues[2].toLong()
                val fr = m.groupValues[3]
                val frMs = if (fr.isEmpty()) 0L else (fr.padEnd(3, '0').take(3).toLong())
                out.add(LrcLine(mm * 60_000 + ss * 1000 + frMs, text))
            }
        }
        out.sortBy { it.ms }
        return out
    }
}
