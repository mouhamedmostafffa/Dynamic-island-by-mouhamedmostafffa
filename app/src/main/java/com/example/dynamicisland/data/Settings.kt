package com.example.dynamicisland.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.lang.reflect.Modifier

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "island_settings")

/** أكشنات الإيماءات */
object GA {
    const val NONE = 0
    const val TOGGLE = 1
    const val OPEN_APP = 2
    const val DISMISS = 3
    const val PLAY = 4
    const val NEXT = 5
    const val SOURCE = 6
    const val CYCLE = 7
    const val DASH = 8
    val names = listOf(
        "بدون", "توسيع/تصغير", "فتح التطبيق", "إغلاق", "تشغيل/إيقاف الميديا",
        "الأغنية التالية", "فتح مصدر الحدث", "تبديل بين الأحداث", "لوحة الأدوات"
    )
}

/** كل القياسات بالـ dp */
data class IslandSettings(
    var enabled: Boolean = true,
    // الشكل: 0 كبسولة، 1 مستطيل مدوّر، 2 دايرة، 3 ملتصقة بالنوتش، 4 مخصص
    var shape: Int = 0,
    var cornerRadius: Int = 24,
    var customTop: Int = 8,
    var customBottom: Int = 28,
    var idleW: Int = 110,
    var idleH: Int = 32,
    var compactW: Int = 210,
    var compactH: Int = 38,
    var expandedW: Int = 340,
    var expandedH: Int = 180,
    var offsetX: Int = 0,
    var offsetY: Int = 8,
    var opacity: Float = 1f,
    var bgColor: Int = 0xFF000000.toInt(),
    var accent: Int = 0xFF4DA3FF.toInt(),
    // الإيماءات
    var gTap: Int = GA.TOGGLE,
    var gLong: Int = GA.OPEN_APP,
    var gDouble: Int = GA.NONE,
    var gSwipeUp: Int = GA.DISMISS,
    var gSwipeDown: Int = GA.DASH,
    var gSwipeSide: Int = GA.CYCLE,
    // الإخفاء
    var hideFullscreen: Boolean = true,
    var hideLandscape: Boolean = true,
    var appRule: Int = 0,          // 0 بدون، 1 إخفاء في المختارة، 2 إظهار في المختارة فقط
    var appList: String = "",
    // الموديولات
    var modCall: Boolean = true,
    var modMedia: Boolean = true,
    var modNotif: Boolean = true,
    var modTimer: Boolean = true,
    var modPrivacy: Boolean = true,
    var modRec: Boolean = true,
    var modCharge: Boolean = true,
    var modHeadset: Boolean = true,
    var modRinger: Boolean = true,
    var modHeat: Boolean = true,
    var modPrayer: Boolean = true,
    var modWeather: Boolean = true,
    var modClipboard: Boolean = true,
    var modLyrics: Boolean = true,
    var modVisualizer: Boolean = true,
    var modQuickReply: Boolean = true,
    var autoTranslate: Boolean = false,
    // قيم
    var focusMin: Int = 25,
    var breakMin: Int = 5,
    var notifSeconds: Int = 5,
    var quickReplies: String = "تمام 👍|ثواني وأرد|مشغول دلوقتي|شكراً",
    // الموقع والصلاة
    var useGps: Boolean = true,
    var lat: Float = 30.0444f,
    var lon: Float = 31.2357f,
    var prayerMethod: Int = 0,     // 0 مصرية، 1 أم القرى، 2 رابطة العالم، 3 كراتشي
)

fun IslandSettings.toJson(): String {
    val o = JSONObject()
    for (f in IslandSettings::class.java.declaredFields) {
        if (Modifier.isStatic(f.modifiers) || f.isSynthetic) continue
        f.isAccessible = true
        o.put(f.name, f.get(this))
    }
    return o.toString()
}

fun settingsFromJson(json: String?): IslandSettings {
    val s = IslandSettings()
    if (json.isNullOrBlank()) return s
    val o = try {
        JSONObject(json)
    } catch (_: Exception) {
        return s
    }
    for (f in IslandSettings::class.java.declaredFields) {
        if (Modifier.isStatic(f.modifiers) || f.isSynthetic || !o.has(f.name)) continue
        f.isAccessible = true
        try {
            val t = f.type
            if (t == Int::class.javaPrimitiveType) f.setInt(s, o.getInt(f.name))
            else if (t == Boolean::class.javaPrimitiveType) f.setBoolean(s, o.getBoolean(f.name))
            else if (t == Float::class.javaPrimitiveType) f.setFloat(s, o.getDouble(f.name).toFloat())
            else if (t == String::class.java) f.set(s, o.getString(f.name))
        } catch (_: Exception) {
        }
    }
    return s
}

class SettingsRepo(context: Context) {
    private val store = context.applicationContext.dataStore

    val flow: Flow<IslandSettings> = store.data.map { p -> settingsFromJson(p[K_JSON]) }

    suspend fun save(s: IslandSettings) {
        store.edit { p -> p[K_JSON] = s.toJson() }
    }

    private companion object {
        val K_JSON = stringPreferencesKey("json")
    }
}

/** نسخة مشتركة من الإعدادات يقرأها أي جزء في التطبيق. */
object Cfg {
    val flow = MutableStateFlow(IslandSettings())
    val value: IslandSettings get() = flow.value

    private var started = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun init(ctx: Context) {
        if (started) return
        started = true
        val repo = SettingsRepo(ctx)
        scope.launch { repo.flow.collect { flow.value = it } }
    }

    fun save(ctx: Context, s: IslandSettings) {
        flow.value = s
        val repo = SettingsRepo(ctx)
        scope.launch { repo.save(s) }
    }
}
