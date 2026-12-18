package com.example.dynamicisland.ui

import android.content.Context
import android.content.Intent
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dynamicisland.core.CallInfo
import com.example.dynamicisland.core.IslandBus
import com.example.dynamicisland.core.LrcLine
import com.example.dynamicisland.core.Lyrics
import com.example.dynamicisland.core.MediaData
import com.example.dynamicisland.core.Reply
import com.example.dynamicisland.core.TimerEngine
import com.example.dynamicisland.core.TimerKind
import com.example.dynamicisland.core.TimerStatus
import com.example.dynamicisland.data.IslandSettings

private val Grey = Color(0xFFAAAAAA)

// =============== الحجم المصغّر ===============

@Composable
internal fun CompactView(id: String, mini: Boolean, s: IslandSettings) {
    when (id) {
        "call" -> CallCompact(mini)
        "timer" -> TimerCompact(mini)
        "notif" -> NotifCompact(mini)
        "transient" -> TransientCompact(mini)
        "prayer" -> PrayerCompact(mini)
        "privacy" -> PrivacyCompact(mini)
        "rec" -> RecCompact(mini)
        "media" -> MediaCompact(mini)
    }
}

@Composable
private fun CRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxSize().padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
private fun CText(t: String, mini: Boolean, modifier: Modifier = Modifier) {
    Text(
        t, color = Color.White, fontSize = if (mini) 11.sp else 12.sp, maxLines = 1,
        overflow = TextOverflow.Ellipsis, modifier = modifier
    )
}

@Composable
private fun CallCompact(mini: Boolean) {
    val st by IslandBus.callState.collectAsState()
    val info by IslandBus.callInfo.collectAsState()
    val start by IslandBus.callStart.collectAsState()
    val now by rememberNow()
    val label = if (st == TelephonyManager.CALL_STATE_RINGING) (info?.name?.ifBlank { null } ?: "مكالمة واردة")
    else if (start > 0) fmt(now - start) else "مكالمة"
    CRow {
        Text("📞", fontSize = 14.sp)
        Spacer(Modifier.width(6.dp))
        CText(label, mini, Modifier.weight(1f))
        Text("●", color = Color(0xFF34C759), fontSize = 10.sp)
    }
}

private fun timerEmoji(k: TimerKind, done: Boolean) = when {
    done -> "✅"
    k == TimerKind.FOCUS -> "🍅"
    k == TimerKind.BREAK -> "☕"
    else -> "⏱"
}

@Composable
private fun TimerCompact(mini: Boolean) {
    val t by TimerEngine.state.collectAsState()
    val now by rememberNow(500)
    val e = TimerEngine.elapsedAt(t, now)
    val shown = if (t.kind == TimerKind.STOPWATCH) e else t.totalMs - e
    CRow {
        Text(timerEmoji(t.kind, t.status == TimerStatus.DONE), fontSize = 14.sp)
        Spacer(Modifier.width(6.dp))
        CText(if (t.status == TimerStatus.DONE) "انتهى" else fmt(shown), mini, Modifier.weight(1f))
    }
}

@Composable
private fun NotifCompact(mini: Boolean) {
    val n by IslandBus.notif.collectAsState()
    n?.let {
        CRow {
            Thumb(it.icon, if (mini) 16.dp else 20.dp, 6.dp)
            Spacer(Modifier.width(8.dp))
            CText(it.title.ifBlank { it.appName }, mini, Modifier.weight(1f))
        }
    }
}

@Composable
private fun TransientCompact(mini: Boolean) {
    val t by IslandBus.transient.collectAsState()
    t?.let {
        CRow {
            Text(it.emoji, fontSize = 14.sp)
            Spacer(Modifier.width(6.dp))
            CText(it.title, mini, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PrayerCompact(mini: Boolean) {
    val p by IslandBus.prayerSoon.collectAsState()
    val wall by rememberWall()
    p?.let {
        CRow {
            Text("🕌", fontSize = 14.sp)
            Spacer(Modifier.width(6.dp))
            CText(if (it.now) "حان وقت ${it.name}" else "${it.name} ${fmt(it.atMs - wall)}", mini, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PrivacyCompact(mini: Boolean) {
    val p by IslandBus.privacy.collectAsState()
    p?.let {
        CRow {
            if (it.cam) Text("🟢", fontSize = 10.sp)
            if (it.mic) Text("🟠", fontSize = 10.sp)
            Spacer(Modifier.width(6.dp))
            CText(if (it.cam && it.mic) "كاميرا + مايك" else if (it.cam) "الكاميرا" else "المايك", mini, Modifier.weight(1f))
        }
    }
}

@Composable
private fun RecCompact(mini: Boolean) {
    val r by IslandBus.rec.collectAsState()
    val now by rememberNow()
    r?.let {
        CRow {
            Text("🔴", fontSize = 11.sp)
            Spacer(Modifier.width(6.dp))
            CText(fmt(now - it.since), mini, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MediaCompact(mini: Boolean) {
    val m by IslandBus.media.collectAsState()
    m?.let {
        CRow {
            Thumb(it.art, if (mini) 18.dp else 22.dp, 6.dp)
            Spacer(Modifier.weight(1f))
            Bars(it.playing)
        }
    }
}

// =============== الحجم الموسّع ===============

@Composable
internal fun ExpandedView(id: String, s: IslandSettings) {
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        when (id) {
            "call" -> CallExpanded()
            "timer" -> TimerExpanded(s)
            "notif" -> NotifExpanded(s)
            "transient" -> TransientExpanded()
            "prayer" -> PrayerExpanded()
            "privacy" -> PrivacyExpanded()
            "rec" -> RecExpanded()
            "media" -> MediaExpanded(s)
        }
    }
}

private fun answerCall(ctx: Context, info: CallInfo?) {
    try {
        ctx.getSystemService(TelecomManager::class.java).acceptRingingCall()
    } catch (_: Exception) {
        try {
            info?.answer?.send()
        } catch (_: Exception) {
        }
    }
}

private fun endCall(ctx: Context, info: CallInfo?) {
    try {
        val ok = ctx.getSystemService(TelecomManager::class.java).endCall()
        if (!ok) info?.decline?.send()
    } catch (_: Exception) {
        try {
            info?.decline?.send()
        } catch (_: Exception) {
        }
    }
}

@Composable
private fun CallExpanded() {
    val ctx = LocalContext.current
    val st by IslandBus.callState.collectAsState()
    val info by IslandBus.callInfo.collectAsState()
    val start by IslandBus.callStart.collectAsState()
    val now by rememberNow()
    val ringing = st == TelephonyManager.CALL_STATE_RINGING
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("📞", fontSize = 30.sp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    info?.name?.ifBlank { null } ?: "مكالمة", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (ringing) "مكالمة واردة..." else if (start > 0) fmt(now - start) else "جارية",
                    fontSize = 13.sp, color = Grey
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            if (ringing) {
                BigBtn("رفض", Color(0xFFFF3B30)) { endCall(ctx, info) }
                BigBtn("رد", Color(0xFF34C759)) { answerCall(ctx, info) }
            } else {
                BigBtn("إنهاء", Color(0xFFFF3B30)) { endCall(ctx, info) }
            }
        }
    }
}

@Composable
private fun TimerExpanded(s: IslandSettings) {
    Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
        TimerPanel(s, big = false)
    }
}

@Composable
private fun NotifExpanded(s: IslandSettings) {
    val ctx = LocalContext.current
    val n by IslandBus.notif.collectAsState()
    val data = n ?: return
    val replies = s.quickReplies.split('|').map { it.trim() }.filter { it.isNotEmpty() }
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(data.icon, 34.dp, 10.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(data.appName, color = Grey, fontSize = 11.sp, maxLines = 1)
                Text(
                    data.title, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            if (data.intent != null) {
                Text(
                    "فتح", color = Color(s.accent), fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            try {
                                data.intent.send()
                            } catch (_: Exception) {
                            }
                            IslandBus.collapse()
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        Text(
            data.text, color = Color(0xFFDDDDDD), fontSize = 13.sp,
            maxLines = if (data.reply != null) 2 else 4, overflow = TextOverflow.Ellipsis
        )
        if (data.reply != null) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                replies.forEach { r ->
                    Pill(r) { if (Reply.send(ctx, data.reply, r)) IslandBus.collapse() }
                }
                Pill("✏️") {
                    IslandBus.replyAction = data.reply
                    IslandBus.replyTitle = data.title
                    try {
                        ctx.startActivity(
                            Intent(ctx, QuickInputActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("mode", "reply")
                        )
                    } catch (_: Exception) {
                    }
                    IslandBus.collapse()
                }
            }
        }
    }
}

@Composable
private fun TransientExpanded() {
    val t by IslandBus.transient.collectAsState()
    t?.let {
        Row(Modifier.fillMaxSize().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(it.emoji, fontSize = 42.sp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(it.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (it.sub.isNotEmpty()) Text(it.sub, fontSize = 13.sp, color = Grey, maxLines = 2)
            }
        }
    }
}

@Composable
private fun PrayerExpanded() {
    val p by IslandBus.prayerSoon.collectAsState()
    val wall by rememberWall()
    p?.let {
        Row(Modifier.fillMaxSize().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🕌", fontSize = 42.sp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    if (it.now) "حان وقت صلاة ${it.name}" else "صلاة ${it.name}",
                    fontSize = 18.sp, fontWeight = FontWeight.Bold
                )
                if (!it.now) Text("باقي ${fmt(it.atMs - wall)}", fontSize = 15.sp, color = Grey)
            }
        }
    }
}

@Composable
private fun PrivacyExpanded() {
    val p by IslandBus.privacy.collectAsState()
    p?.let {
        Row(Modifier.fillMaxSize().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (it.cam) "📷" else "🎙", fontSize = 40.sp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    if (it.cam && it.mic) "الكاميرا والمايك شغالين" else if (it.cam) "الكاميرا شغالة" else "المايك شغال",
                    fontSize = 17.sp, fontWeight = FontWeight.Bold
                )
                Text("غالبًا بواسطة: ${it.app}", fontSize = 13.sp, color = Grey, maxLines = 1)
            }
        }
    }
}

@Composable
private fun RecExpanded() {
    val r by IslandBus.rec.collectAsState()
    val now by rememberNow()
    r?.let {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🔴", fontSize = 26.sp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("تسجيل الشاشة", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(fmt(now - it.since), fontSize = 15.sp, color = Grey)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                BigBtn("إيقاف التسجيل", Color(0xFFFF3B30)) {
                    try {
                        it.stop?.send()
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaExpanded(s: IslandSettings) {
    val m by IslandBus.media.collectAsState()
    val data: MediaData = m ?: return
    val now by rememberNow(300)
    val pos = if (data.playing) data.pos + ((now - data.posTime) * data.speed).toLong() else data.pos
    val frac = if (data.duration > 0) (pos.toFloat() / data.duration).coerceIn(0f, 1f) else 0f
    val ctrl = IslandBus.mediaController

    val lines by produceState<List<LrcLine>>(emptyList(), data.title, data.artist) {
        value = if (s.modLyrics) Lyrics.fetch(data.title, data.artist, data.duration) else emptyList()
    }
    val line = if (lines.isEmpty()) "" else lines.lastOrNull { it.ms <= pos + 250 }?.text.orEmpty()

    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(data.art, 48.dp, 10.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    data.title, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(data.artist, color = Grey, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Bars(data.playing)
        }
        Text(
            if (line.isNotBlank()) line else if (lines.isEmpty() && s.modLyrics) "" else "♪",
            color = Color(s.accent), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().height(18.dp)
        )
        Box(
            Modifier.fillMaxWidth().height(3.dp)
                .clip(RoundedCornerShape(2.dp)).background(Color(0x40FFFFFF))
        ) {
            Box(
                Modifier.fillMaxWidth(frac).fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp)).background(Color.White)
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            CtrlBtn("⏮") { ctrl?.transportControls?.skipToPrevious() }
            CtrlBtn(if (data.playing) "⏸" else "▶") {
                if (data.playing) ctrl?.transportControls?.pause() else ctrl?.transportControls?.play()
            }
            CtrlBtn("⏭") { ctrl?.transportControls?.skipToNext() }
        }
    }
}

// =============== لوحة المؤقت (مشتركة مع الداشبورد) ===============

@Composable
internal fun TimerPanel(s: IslandSettings, big: Boolean) {
    val t by TimerEngine.state.collectAsState()
    val now by rememberNow(250)
    val e = TimerEngine.elapsedAt(t, now)
    val countdown = t.kind != TimerKind.STOPWATCH
    val shown = if (countdown) (t.totalMs - e).coerceAtLeast(0) else e
    val running = t.status == TimerStatus.RUNNING
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            when (t.kind) {
                TimerKind.FOCUS -> "🍅 تركيز"
                TimerKind.BREAK -> "☕ استراحة"
                TimerKind.STOPWATCH -> "⏱ ستوب واتش"
            } + if (t.status == TimerStatus.DONE) " — انتهى" else "",
            fontSize = 13.sp, color = Grey
        )
        Text(fmt(shown), fontSize = if (big) 46.sp else 36.sp, fontWeight = FontWeight.Bold)
        if (countdown) {
            val f = if (t.totalMs > 0) (e.toFloat() / t.totalMs).coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth(0.8f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x40FFFFFF))) {
                Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(Color(s.accent)))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(if (running) "⏸ إيقاف مؤقت" else "▶ ابدأ", Color(s.accent), Color.White) {
                if (running) TimerEngine.pause() else TimerEngine.start()
            }
            Pill("⟲ إعادة") { TimerEngine.reset() }
        }
        if (big) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("🍅 تركيز") { TimerEngine.select(TimerKind.FOCUS, s.focusMin * 60_000L) }
                Pill("☕ راحة") { TimerEngine.select(TimerKind.BREAK, s.breakMin * 60_000L) }
                Pill("⏱ ستوب") { TimerEngine.select(TimerKind.STOPWATCH, 0L) }
            }
        }
    }
}
