package com.example.dynamicisland.ui

import android.app.AlarmManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.TrafficStats
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dynamicisland.core.Calc
import com.example.dynamicisland.core.InfoRepo
import com.example.dynamicisland.core.IslandBus
import com.example.dynamicisland.core.Store
import com.example.dynamicisland.core.Translate
import com.example.dynamicisland.data.IslandSettings
import com.example.dynamicisland.util.BatteryInfo
import com.example.dynamicisland.util.SysStats
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Grey = Color(0xFFAAAAAA)

/** لوحة الأدوات: بتفتح من الجزيرة الخاملة (ضغطة) أو بسحب لتحت. */
@Composable
internal fun Dashboard(s: IslandSettings) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("⏱", "🧮", "📊", "☁️", "📋", "📝")
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Column(Modifier.fillMaxSize().padding(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { i, t ->
                    Text(
                        t, fontSize = 20.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (i == tab) Color(s.accent).copy(alpha = 0.35f) else Color.Transparent)
                            .clickable { tab = i }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    "✕", fontSize = 18.sp, color = Grey,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { IslandBus.collapse() }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { TimerPanel(s, big = true) }
                    1 -> CalcPanel(s)
                    2 -> SystemPanel()
                    3 -> InfoPanel()
                    4 -> ClipPanel()
                    5 -> NotesPanel(s)
                }
            }
        }
    }
}

// ---------------- الحاسبة ----------------

@Composable
private fun CalcPanel(s: IslandSettings) {
    var expr by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    val rows = listOf(
        listOf("C", "⌫", "%", "÷"),
        listOf("7", "8", "9", "×"),
        listOf("4", "5", "6", "−"),
        listOf("1", "2", "3", "+"),
        listOf("0", ".", "="),
    )
    fun press(k: String) {
        when (k) {
            "C" -> {
                expr = ""
                result = ""
            }
            "⌫" -> expr = expr.dropLast(1)
            "=" -> {
                val r = Calc.eval(expr)
                if (r != null) {
                    result = Calc.fmt(r)
                    expr = result
                } else {
                    result = "خطأ"
                }
            }
            else -> {
                expr += k
                result = ""
            }
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            if (result.isNotEmpty()) result else expr.ifEmpty { "0" },
            fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)
        )
        rows.forEach { r ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                r.forEach { k ->
                    val op = k in listOf("÷", "×", "−", "+", "=")
                    Box(
                        Modifier
                            .weight(if (k == "0") 2f else 1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (op) Color(s.accent) else Color(0xFF2C2C2E))
                            .clickable { press(k) },
                        contentAlignment = Alignment.Center
                    ) { Text(k, fontSize = 17.sp) }
                }
            }
        }
    }
}

// ---------------- النظام ----------------

private fun speed(b: Long): String =
    if (b >= 1_000_000) String.format(Locale.US, "%.1f MB/s", b / 1_000_000.0)
    else String.format(Locale.US, "%.0f KB/s", b / 1000.0)

@Composable
private fun SystemPanel() {
    val ctx = LocalContext.current
    var rx by remember { mutableStateOf(0L) }
    var tx by remember { mutableStateOf(0L) }
    var batt by remember { mutableStateOf(BatteryInfo.read(ctx)) }
    var ram by remember { mutableStateOf(SysStats.ram(ctx)) }
    var cpu by remember { mutableIntStateOf(-1) }

    LaunchedEffect(Unit) {
        var pRx = TrafficStats.getTotalRxBytes()
        var pTx = TrafficStats.getTotalTxBytes()
        var pT = SystemClock.elapsedRealtime()
        while (true) {
            delay(1000)
            val t = SystemClock.elapsedRealtime()
            val r = TrafficStats.getTotalRxBytes()
            val x = TrafficStats.getTotalTxBytes()
            val dt = (t - pT).coerceAtLeast(1) / 1000.0
            rx = if (r >= 0 && pRx >= 0) ((r - pRx) / dt).toLong().coerceAtLeast(0) else 0
            tx = if (x >= 0 && pTx >= 0) ((x - pTx) / dt).toLong().coerceAtLeast(0) else 0
            pRx = r
            pTx = x
            pT = t
            batt = BatteryInfo.read(ctx)
            ram = SysStats.ram(ctx)
            cpu = SysStats.cpu()
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("⬇ ${speed(rx)}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text("⬆ ${speed(tx)}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            (if (batt.charging) "⚡ " else "🔋 ") + "${batt.level}%" +
                (if (batt.charging) "  •  " + String.format(Locale.US, "%.1f W", batt.watt) else "") +
                "  •  🌡 " + String.format(Locale.US, "%.1f°C", batt.tempC),
            fontSize = 14.sp
        )
        if (batt.tempC >= 42f) Text("⚠️ الموبايل سخن", color = Color(0xFFFF9F0A), fontSize = 13.sp)
        val used = ram.first / 1_073_741_824.0
        val total = ram.second / 1_073_741_824.0
        Text(String.format(Locale.US, "🧠 RAM  %.1f / %.1f GB", used, total), fontSize = 14.sp)
        Bar(if (total > 0) (used / total).toFloat() else 0f)
        Text(if (cpu >= 0) "⚙️ CPU (تقريبي)  $cpu%" else "⚙️ CPU  غير متاح على الجهاز", fontSize = 14.sp)
        if (cpu >= 0) Bar(cpu / 100f)
    }
}

@Composable
private fun Bar(f: Float) {
    Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33FFFFFF))) {
        Box(
            Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp))
                .background(if (f > 0.85f) Color(0xFFFF453A) else Color(0xFF34C759))
        )
    }
}

// ---------------- طقس / صلاة / خطوات / منبه ----------------

@Composable
private fun InfoPanel() {
    val ctx = LocalContext.current
    val w by IslandBus.weather.collectAsState()
    val pr by IslandBus.prayer.collectAsState()
    val steps by IslandBus.steps.collectAsState()
    val wall by rememberWall(1000)
    val tf = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val alarm = remember(wall / 60_000) {
        ctx.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val ww = w
        if (ww != null) {
            Text(
                "${InfoRepo.weatherEmoji(ww.code)}  ${ww.temp}°C" +
                    (if (ww.rainChance >= 30) "   🌧 مطر ${ww.rainChance}%" else ""),
                fontSize = 18.sp, fontWeight = FontWeight.Bold
            )
        } else {
            Text("☁️ الطقس: بيتحمّل... (محتاج إنترنت)", fontSize = 13.sp, color = Grey)
        }
        val p = pr
        if (p != null) {
            val all = p.times + p.tomorrowFajr
            val nextIdx = all.indexOfFirst { it > wall }.let { if (it < 0) 0 else it }
            p.names.forEachIndexed { i, n ->
                val hl = i == nextIdx
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .background(if (hl) Color(0x33FFFFFF) else Color.Transparent)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("🕌 $n", fontSize = 14.sp, fontWeight = if (hl) FontWeight.Bold else FontWeight.Normal)
                    Text(
                        tf.format(Date(p.times[i])) + if (hl) "  (${fmtLong(p.times[i] - wall)})" else "",
                        fontSize = 14.sp
                    )
                }
            }
            if (nextIdx == 5) {
                Text("القادم: الفجر ${fmtLong(p.tomorrowFajr - wall)}", fontSize = 12.sp, color = Grey)
            }
        }
        Text("👣 $steps خطوة اليوم", fontSize = 14.sp)
        Text(
            if (alarm != null) "⏰ المنبه القادم: " + SimpleDateFormat("EEE h:mm a", Locale.getDefault()).format(Date(alarm))
            else "⏰ مفيش منبه قادم",
            fontSize = 14.sp
        )
    }
}

private fun fmtLong(ms: Long): String {
    val m = (ms.coerceAtLeast(0) / 60_000)
    return if (m >= 60) "${m / 60}س ${m % 60}د" else "${m}د"
}

// ---------------- الكليب بورد + الترجمة ----------------

@Composable
private fun ClipPanel() {
    val ctx = LocalContext.current
    val clips by Store.clips.collectAsState()
    val tr = remember { mutableStateMapOf<String, String>() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("آخر ما نسخته", fontSize = 13.sp, color = Grey)
            if (clips.isNotEmpty()) Text("مسح", fontSize = 13.sp, color = Color(0xFFFF453A), modifier = Modifier.clickable { Store.clearClips() })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (clips.isEmpty()) Text("لسه مفيش حاجة منسوخة", fontSize = 13.sp, color = Grey)
            clips.take(12).forEach { c ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF2C2C2E)).padding(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            c, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).clickable {
                                try {
                                    ctx.getSystemService(ClipboardManager::class.java)
                                        .setPrimaryClip(ClipData.newPlainText("clip", c))
                                } catch (_: Exception) {
                                }
                            }
                        )
                        Text(
                            "🌐", fontSize = 18.sp,
                            modifier = Modifier.clickable {
                                tr[c] = "..."
                                Translate.translate(c) { r -> tr[c] = r ?: "تعذّرت الترجمة (محتاج إنترنت أول مرة)" }
                            }.padding(start = 8.dp)
                        )
                    }
                    val t = tr[c]
                    if (t != null) Text(t, fontSize = 13.sp, color = Color(0xFF4DA3FF))
                }
            }
        }
    }
}

// ---------------- الملاحظات ----------------

object NotePlayer {
    private var mp: MediaPlayer? = null
    private var path: String? = null

    fun toggle(p: String) {
        try {
            val cur = mp
            if (cur != null && path == p) {
                cur.release()
                mp = null
                path = null
                return
            }
            cur?.release()
            val m = MediaPlayer()
            m.setDataSource(p)
            m.prepare()
            m.setOnCompletionListener {
                it.release()
                mp = null
                path = null
            }
            m.start()
            mp = m
            path = p
        } catch (_: Exception) {
            mp = null
            path = null
        }
    }
}

private fun launch(ctx: Context, cls: Class<*>, mode: String? = null) {
    try {
        val i = Intent(ctx, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (mode != null) i.putExtra("mode", mode)
        ctx.startActivity(i)
        IslandBus.collapse()
    } catch (_: Exception) {
    }
}

@Composable
private fun NotesPanel(s: IslandSettings) {
    val ctx = LocalContext.current
    val notes by Store.notes.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("🎙 تسجيل صوتي", Color(s.accent)) { launch(ctx, RecordActivity::class.java) }
            Pill("✏️ ملاحظة") { launch(ctx, QuickInputActivity::class.java, "note") }
        }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (notes.isEmpty()) Text("مفيش ملاحظات", fontSize = 13.sp, color = Grey)
            notes.forEach { n ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF2C2C2E)).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val a = n.audio
                    if (a != null) {
                        Text("▶ 🎤 تسجيل صوتي", fontSize = 13.sp, modifier = Modifier.weight(1f).clickable { NotePlayer.toggle(a) })
                    } else {
                        Text(n.text, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("✕", color = Color(0xFFFF453A), fontSize = 16.sp, modifier = Modifier.clickable { Store.deleteNote(n.id) })
                }
            }
        }
    }
}
