package com.example.dynamicisland.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.dynamicisland.core.IslandBus
import com.example.dynamicisland.core.InfoRepo
import com.example.dynamicisland.core.TransientData
import com.example.dynamicisland.data.Cfg
import com.example.dynamicisland.data.GA
import com.example.dynamicisland.data.ISLAND_THEMES
import com.example.dynamicisland.data.IslandSettings
import com.example.dynamicisland.data.SWATCHES
import com.example.dynamicisland.data.settingsFromJson
import com.example.dynamicisland.data.toJson
import com.example.dynamicisland.service.IslandAccessibilityService
import com.example.dynamicisland.service.KeepAliveService
import com.example.dynamicisland.service.WatchdogWorker
import com.example.dynamicisland.util.Health
import com.example.dynamicisland.util.OemHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        KeepAliveService.start(this)
        WatchdogWorker.schedule(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(Modifier.fillMaxSize()) { MainScreen() }
                }
            }
        }
    }
}

private fun Context.go(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
    } catch (_: SecurityException) {
    }
}

private data class HealthItem(val title: String, val desc: String, val ok: Boolean, val action: String, val run: () -> Unit)
private data class Perm(val name: String, val desc: String, val permission: String)

private val PERMS = listOf(
    Perm("المكالمات (حالة الهاتف)", "عرض المكالمة في الجزيرة", Manifest.permission.READ_PHONE_STATE),
    Perm("الرد وإنهاء المكالمات", "أزرار رد/رفض/إنهاء", Manifest.permission.ANSWER_PHONE_CALLS),
    Perm("الميكروفون", "التسجيل الصوتي وموجات الصوت", Manifest.permission.RECORD_AUDIO),
    Perm("النشاط البدني", "عداد الخطوات", Manifest.permission.ACTIVITY_RECOGNITION),
    Perm("الموقع التقريبي", "الطقس ومواقيت الصلاة", Manifest.permission.ACCESS_COARSE_LOCATION),
    Perm("البلوتوث", "اسم السماعة المتصلة", Manifest.permission.BLUETOOTH_CONNECT),
)

private var lastGrantedCount = -1

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen() {
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val cfg by Cfg.flow.collectAsState()
    fun update(n: IslandSettings) = Cfg.save(ctx, n)

    var tick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val o = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                tick++
                val n = PERMS.count { Health.granted(ctx, it.permission) }
                if (lastGrantedCount != -1 && n != lastGrantedCount) {
                    IslandAccessibilityService.instance?.refreshMonitors()
                }
                lastGrantedCount = n
            }
        }
        lifecycleOwner.lifecycle.addObserver(o)
        onDispose { lifecycleOwner.lifecycle.removeObserver(o) }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val multiLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        tick++
        IslandAccessibilityService.instance?.refreshMonitors()
    }

    val items = remember(tick) {
        listOf(
            HealthItem("إذن الإشعارات", "لازم عشان إشعار البقاء يظهر", Health.isNotifPermissionGranted(ctx), "اسمح") {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            HealthItem("خدمة إمكانية الوصول", "دي اللي بترسم الجزيرة وبتحميها من الإغلاق", Health.isAccessibilityEnabled(ctx), "فعّل") {
                ctx.go(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            },
            HealthItem("الوصول للإشعارات", "لعرض الإشعارات والميديا وتسجيل الشاشة", Health.isNotifListenerEnabled(ctx), "فعّل") {
                ctx.go(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            },
            HealthItem("استثناء البطارية", "عشان السيستم ميقتلش التطبيق", Health.isBatteryExempt(ctx), "استثنِ") {
                ctx.go(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
            },
            HealthItem("خدمة البقاء", "Foreground Service شغالة في الخلفية", Health.isKeepAliveRunning(ctx), "شغّل") {
                KeepAliveService.start(ctx)
                scope.launch { delay(600); tick++ }
            },
        )
    }
    val okCount = items.count { it.ok }
    val permStates = remember(tick) { PERMS.map { Health.granted(ctx, it.permission) } }

    var showApps by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Dynamic Island", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(
            if (okCount == items.size) "✅ كل الحمايات شغالة" else "⚠️ $okCount من ${items.size} جاهزين، كمّل الباقي",
            fontSize = 14.sp
        )

        // ---- Health Check ----
        items.forEach { it ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (it.ok) "✅" else "❌", fontSize = 20.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(it.title, fontWeight = FontWeight.Bold)
                        Text(it.desc, fontSize = 12.sp)
                    }
                    if (!it.ok) Button(onClick = it.run) { Text(it.action) }
                }
            }
        }

        // ---- أذونات الميزات ----
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("أذونات الميزات", fontWeight = FontWeight.Bold)
                PERMS.forEachIndexed { i, p ->
                    Text((if (permStates[i]) "✅ " else "❌ ") + p.name + " — " + p.desc, fontSize = 12.sp)
                }
                if (permStates.any { !it }) {
                    Button(onClick = {
                        multiLauncher.launch(PERMS.filter { !Health.granted(ctx, it.permission) }.map { it.permission }.toTypedArray())
                    }) { Text("اسمح بكل الأذونات") }
                }
            }
        }

        // ---- Restricted settings ----
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("الزر رمادي ومش قادر تفعّل الخدمات؟", fontWeight = FontWeight.Bold)
                Text(
                    "أندرويد 13 بيمنع الخدمات للتطبيقات من خارج المتجر. افتح معلومات التطبيق ← النقط التلاتة فوق ← Allow restricted settings، وارجع فعّل الخدمات.",
                    fontSize = 12.sp
                )
                OutlinedButton(onClick = {
                    ctx.go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                }) { Text("فتح معلومات التطبيق") }
            }
        }

        // ---- OEM ----
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("منع الموبايل من قتل التطبيق", fontWeight = FontWeight.Bold)
                Text(OemHelper.tips(), fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { OemHelper.open(ctx) }) { Text("التشغيل التلقائي") }
                    if (OemHelper.isXiaomi()) {
                        OutlinedButton(onClick = { OemHelper.openXiaomiBattery(ctx) }) { Text("توفير البطارية") }
                    }
                }
            }
        }

        // ================= الإعدادات =================
        Text("إعدادات الجزيرة", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("تفعيل الجزيرة", Modifier.weight(1f))
            Switch(checked = cfg.enabled, onCheckedChange = { update(cfg.copy(enabled = it)) })
        }

        Section("🎨 الثيمات")
        Row(Modifier.fillMaxWidth().horizontalScrollX(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ISLAND_THEMES.forEach { t ->
                FilterChip(
                    selected = false,
                    onClick = { update(cfg.copy(bgColor = t.bg, accent = t.accent, opacity = t.opacity, shape = t.shape)) },
                    label = { Text(t.name) }
                )
            }
        }

        Section("📐 الشكل")
        Row(Modifier.fillMaxWidth().horizontalScrollX(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("كبسولة", "مستطيل مدوّر", "دايرة", "ملتصقة بالنوتش", "مخصص").forEachIndexed { i, name ->
                FilterChip(selected = cfg.shape == i, onClick = { update(cfg.copy(shape = i)) }, label = { Text(name) })
            }
        }
        if (cfg.shape == 1 || cfg.shape == 3) SliderRow("استدارة الحواف", cfg.cornerRadius, 0..60) { update(cfg.copy(cornerRadius = it)) }
        if (cfg.shape == 4) {
            SliderRow("استدارة الأعلى", cfg.customTop, 0..60) { update(cfg.copy(customTop = it)) }
            SliderRow("استدارة الأسفل", cfg.customBottom, 0..60) { update(cfg.copy(customBottom = it)) }
        }
        Text("لون الخلفية", fontSize = 13.sp)
        Swatches(cfg.bgColor) { update(cfg.copy(bgColor = it)) }
        Text("لون التمييز", fontSize = 13.sp)
        Swatches(cfg.accent) { update(cfg.copy(accent = it)) }

        Section("📏 الأحجام والمكان")
        SliderRow("عرض الجزيرة (خامل)", cfg.idleW, 40..220) { update(cfg.copy(idleW = it)) }
        SliderRow("ارتفاع الجزيرة (خامل)", cfg.idleH, 20..60) { update(cfg.copy(idleH = it)) }
        SliderRow("عرض (مصغّر)", cfg.compactW, 100..360) { update(cfg.copy(compactW = it)) }
        SliderRow("ارتفاع (مصغّر)", cfg.compactH, 24..80) { update(cfg.copy(compactH = it)) }
        SliderRow("عرض (موسّع)", cfg.expandedW, 200..420) { update(cfg.copy(expandedW = it)) }
        SliderRow("ارتفاع (موسّع)", cfg.expandedH, 90..260) { update(cfg.copy(expandedH = it)) }
        SliderRow("الإزاحة الأفقية X", cfg.offsetX, -200..200) { update(cfg.copy(offsetX = it)) }
        SliderRow("الإزاحة الرأسية Y", cfg.offsetY, 0..120) { update(cfg.copy(offsetY = it)) }
        SliderRow("الشفافية %", (cfg.opacity * 100).roundToInt(), 20..100) { update(cfg.copy(opacity = it / 100f)) }

        Section("👆 الإيماءات")
        ActionPicker("ضغطة", cfg.gTap) { update(cfg.copy(gTap = it)) }
        ActionPicker("ضغط مطول", cfg.gLong) { update(cfg.copy(gLong = it)) }
        ActionPicker("دبل تاب", cfg.gDouble) { update(cfg.copy(gDouble = it)) }
        ActionPicker("سحب لفوق", cfg.gSwipeUp) { update(cfg.copy(gSwipeUp = it)) }
        ActionPicker("سحب لتحت", cfg.gSwipeDown) { update(cfg.copy(gSwipeDown = it)) }
        ActionPicker("سحب لليمين/الشمال", cfg.gSwipeSide) { update(cfg.copy(gSwipeSide = it)) }

        Section("🙈 الإخفاء")
        SwitchRow("إخفاء في الفول سكرين (فيديو/ألعاب)", cfg.hideFullscreen) { update(cfg.copy(hideFullscreen = it)) }
        SwitchRow("إخفاء في الوضع الأفقي", cfg.hideLandscape) { update(cfg.copy(hideLandscape = it)) }
        Text("قواعد التطبيقات", fontSize = 13.sp)
        Row(Modifier.fillMaxWidth().horizontalScrollX(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("بدون", "إخفاء في المختارة", "إظهار في المختارة فقط").forEachIndexed { i, n ->
                FilterChip(selected = cfg.appRule == i, onClick = { update(cfg.copy(appRule = i)) }, label = { Text(n) })
            }
        }
        if (cfg.appRule != 0) {
            val n = cfg.appList.split(',').count { it.isNotBlank() }
            OutlinedButton(onClick = { showApps = true }) { Text("اختيار التطبيقات ($n)") }
        }

        Section("🧩 الميزات")
        SwitchRow("المكالمات", cfg.modCall) { update(cfg.copy(modCall = it)) }
        SwitchRow("الميديا", cfg.modMedia) { update(cfg.copy(modMedia = it)) }
        SwitchRow("الإشعارات", cfg.modNotif) { update(cfg.copy(modNotif = it)) }
        SwitchRow("الرد السريع على الرسائل", cfg.modQuickReply) { update(cfg.copy(modQuickReply = it)) }
        SwitchRow("المؤقت / Pomodoro", cfg.modTimer) { update(cfg.copy(modTimer = it)) }
        SwitchRow("مؤشرات الكاميرا والمايك", cfg.modPrivacy) { update(cfg.copy(modPrivacy = it)) }
        SwitchRow("مؤشر تسجيل الشاشة", cfg.modRec) { update(cfg.copy(modRec = it)) }
        SwitchRow("الشحن", cfg.modCharge) { update(cfg.copy(modCharge = it)) }
        SwitchRow("السماعات والبلوتوث", cfg.modHeadset) { update(cfg.copy(modHeadset = it)) }
        SwitchRow("وضع الصامت", cfg.modRinger) { update(cfg.copy(modRinger = it)) }
        SwitchRow("تحذير السخونة", cfg.modHeat) { update(cfg.copy(modHeat = it)) }
        SwitchRow("مواقيت الصلاة", cfg.modPrayer) { update(cfg.copy(modPrayer = it)) }
        SwitchRow("الطقس وتنبيه المطر", cfg.modWeather) { update(cfg.copy(modWeather = it)) }
        SwitchRow("مدير الكليب بورد", cfg.modClipboard) { update(cfg.copy(modClipboard = it)) }
        SwitchRow("ترجمة تلقائية للنص المنسوخ", cfg.autoTranslate) { update(cfg.copy(autoTranslate = it)) }
        SwitchRow("كلمات الأغاني (إنترنت)", cfg.modLyrics) { update(cfg.copy(modLyrics = it)) }
        SwitchRow("موجات الصوت", cfg.modVisualizer) { update(cfg.copy(modVisualizer = it)) }

        Section("⚙️ قيم")
        SliderRow("مدة التركيز (دقيقة)", cfg.focusMin, 5..90) { update(cfg.copy(focusMin = it)) }
        SliderRow("مدة الراحة (دقيقة)", cfg.breakMin, 1..30) { update(cfg.copy(breakMin = it)) }
        SliderRow("مدة ظهور الإشعار (ثانية)", cfg.notifSeconds, 2..15) { update(cfg.copy(notifSeconds = it)) }
        var qr by remember(cfg.quickReplies) { mutableStateOf(cfg.quickReplies) }
        OutlinedTextField(
            value = qr, onValueChange = { qr = it; update(cfg.copy(quickReplies = it)) },
            label = { Text("ردود سريعة (افصل بينهم بـ |)") }, modifier = Modifier.fillMaxWidth()
        )

        Section("📍 الموقع والصلاة")
        SwitchRow("استخدم موقعي (GPS تقريبي)", cfg.useGps) { update(cfg.copy(useGps = it)) }
        var latT by remember(cfg.lat) { mutableStateOf(cfg.lat.toString()) }
        var lonT by remember(cfg.lon) { mutableStateOf(cfg.lon.toString()) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = latT, onValueChange = { latT = it; it.toFloatOrNull()?.let { v -> update(cfg.copy(lat = v)) } },
                label = { Text("خط العرض") }, modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true
            )
            OutlinedTextField(
                value = lonT, onValueChange = { lonT = it; it.toFloatOrNull()?.let { v -> update(cfg.copy(lon = v)) } },
                label = { Text("خط الطول") }, modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true
            )
        }
        Text("طريقة الحساب", fontSize = 13.sp)
        Row(Modifier.fillMaxWidth().horizontalScrollX(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("الهيئة المصرية", "أم القرى", "رابطة العالم", "كراتشي").forEachIndexed { i, n ->
                FilterChip(selected = cfg.prayerMethod == i, onClick = {
                    update(cfg.copy(prayerMethod = i))
                    scope.launch { delay(300); InfoRepo.refreshPrayer(ctx) }
                }, label = { Text(n) })
            }
        }

        Section("💾 نسخ احتياطي")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val cm = ctx.getSystemService(ClipboardManager::class.java)
                cm.setPrimaryClip(ClipData.newPlainText("island", cfg.toJson()))
                Toast.makeText(ctx, "اتنسخت الإعدادات", Toast.LENGTH_SHORT).show()
            }) { Text("تصدير (نسخ)") }
            OutlinedButton(onClick = {
                val cm = ctx.getSystemService(ClipboardManager::class.java)
                val t = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
                if (t.trim().startsWith("{")) {
                    update(settingsFromJson(t))
                    Toast.makeText(ctx, "تم الاستيراد", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(ctx, "الحافظة مفيهاش إعدادات", Toast.LENGTH_SHORT).show()
                }
            }) { Text("استيراد (لصق)") }
        }

        Section("🧪 تجربة")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                IslandBus.postNotif(
                    com.example.dynamicisland.core.NotifData("test", ctx.packageName, "Dynamic Island", "إشعار تجريبي", "الجزيرة شغالة ✅", null, null)
                )
            }) { Text("إشعار") }
            OutlinedButton(onClick = {
                IslandBus.postTransient(TransientData("t", "⚡", "حدث تجريبي", "تمام"), 4000)
            }) { Text("حدث") }
            OutlinedButton(onClick = { IslandBus.dashboard.value = true }) { Text("لوحة الأدوات") }
        }
        OutlinedButton(onClick = { update(IslandSettings()) }) { Text("إعادة الضبط") }
        Spacer(Modifier.padding(24.dp))
    }

    if (showApps) {
        AppPicker(
            selected = cfg.appList.split(',').filter { it.isNotBlank() }.toSet(),
            onDone = { update(cfg.copy(appList = it.joinToString(","))); showApps = false },
            onDismiss = { showApps = false }
        )
    }
}

// ---------------- عناصر مشتركة ----------------

@Composable
private fun Modifier.horizontalScrollX(): Modifier = this.horizontalScroll(rememberScrollState())

@Composable
private fun Section(t: String) {
    Text(t, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SliderRow(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 13.sp)
            Text("$value", fontSize = 13.sp)
        }
        Slider(
            value = value.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat()
        )
    }
}

@Composable
private fun Swatches(current: Int, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScrollX(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SWATCHES.forEach { c ->
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(Color(c))
                    .border(if (c == current) 3.dp else 1.dp, if (c == current) Color.White else Color.Gray, CircleShape)
                    .clickable { onPick(c) }
            )
        }
    }
}

@Composable
private fun ActionPicker(label: String, value: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp)
        Box {
            OutlinedButton(onClick = { open = true }) { Text(GA.names.getOrElse(value) { "—" }) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                GA.names.forEachIndexed { i, n ->
                    DropdownMenuItem(text = { Text(n) }, onClick = { onPick(i); open = false })
                }
            }
        }
    }
}

@Composable
private fun AppPicker(selected: Set<String>, onDone: (Set<String>) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var sel by remember { mutableStateOf(selected) }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(i, PackageManager.ResolveInfoFlags.of(0L))
                .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
                .distinctBy { it.second }
                .sortedBy { it.first.lowercase() }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onDone(sel) }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
        title = { Text("اختر التطبيقات") },
        text = {
            LazyColumn(Modifier.heightIn(max = 400.dp)) {
                items(apps) { (label, pkg) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = pkg in sel,
                            onCheckedChange = { c -> sel = if (c) sel + pkg else sel - pkg }
                        )
                        Text(label, fontSize = 14.sp)
                    }
                }
            }
        }
    )
}
