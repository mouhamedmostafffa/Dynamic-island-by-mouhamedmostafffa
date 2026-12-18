package com.example.dynamicisland.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** تخزين خفيف (JSON) للملاحظات وسجل الكليب بورد. */
object Store {
    private var sp: SharedPreferences? = null
    val notes = MutableStateFlow<List<Note>>(emptyList())
    val clips = MutableStateFlow<List<String>>(emptyList())

    fun init(ctx: Context) {
        if (sp != null) return
        val p = ctx.applicationContext.getSharedPreferences("island_store", Context.MODE_PRIVATE)
        sp = p
        notes.value = try {
            val a = JSONArray(p.getString("notes", "[]"))
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Note(o.getLong("id"), o.optString("text", ""), if (o.has("audio")) o.getString("audio") else null)
            }
        } catch (_: Exception) {
            emptyList()
        }
        clips.value = try {
            val a = JSONArray(p.getString("clips", "[]"))
            (0 until a.length()).map { a.getString(it) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveNotes() {
        val a = JSONArray()
        for (n in notes.value) {
            val o = JSONObject()
            o.put("id", n.id)
            o.put("text", n.text)
            if (n.audio != null) o.put("audio", n.audio)
            a.put(o)
        }
        sp?.edit()?.putString("notes", a.toString())?.apply()
    }

    private fun saveClips() {
        val a = JSONArray()
        clips.value.forEach { a.put(it) }
        sp?.edit()?.putString("clips", a.toString())?.apply()
    }

    fun addNote(n: Note) {
        notes.value = listOf(n) + notes.value
        saveNotes()
    }

    fun deleteNote(id: Long) {
        notes.value.firstOrNull { it.id == id }?.audio?.let {
            try {
                File(it).delete()
            } catch (_: Exception) {
            }
        }
        notes.value = notes.value.filter { it.id != id }
        saveNotes()
    }

    fun addClip(t: String) {
        clips.value = (listOf(t) + clips.value.filter { it != t }).take(30)
        saveClips()
    }

    fun clearClips() {
        clips.value = emptyList()
        saveClips()
    }
}
