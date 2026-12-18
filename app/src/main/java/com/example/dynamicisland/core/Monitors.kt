package com.example.dynamicisland.core

import android.Manifest
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.dynamicisland.data.Cfg
import com.example.dynamicisland.util.BatteryInfo
import com.example.dynamicisland.util.Haptics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * كل مراقبات النظام: مكالمات، شحن، سماعات، بلوتوث، صامت، كاميرا/مايك،
 * خطوات، كليب بورد، صلاة، طقس، سخونة. بتتسجل من خدمة Accessibility.
 */
class IslandMonitors(private val ctx: Context) {
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
    private var started = false

    private var telCb: TelephonyCallback? = null
    private var lastCallState = TelephonyManager.CALL_STATE_IDLE
    private val camUnavail = HashSet<String>()
    private var camCb: CameraManager.AvailabilityCallback? = null
    private var micCb: AudioManager.AudioRecordingCallback? = null
    private var micActive = false
    private var sensorListener: SensorEventListener? = null
    private var clipListener: ClipboardManager.OnPrimaryClipChangedListener? = null
    private var receiverOn = false
    private var lastHeat = 0L
    private var lastRain = 0L
    private var lastAnnounce = 0L

    fun start() {
        if (started) return
        started = true
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        registerReceivers()
        registerTelephony()
        registerCameraMic()
        registerSteps()
        registerClipboard()
        scope.launch {
            IslandBus.media.collect { m ->
                if (m?.playing == true && Cfg.value.modVisualizer) VisualizerEngine.start(ctx) else VisualizerEngine.stop()
            }
        }
        scope.launch { ticker() }
        scope.launch { weatherLoop() }
    }

    /** بعد منح أذونات جديدة. */
    fun restart() {
        stop()
        start()
    }

    fun stop() {
        started = false
        try {
            if (receiverOn) ctx.unregisterReceiver(receiver)
        } catch (_: Exception) {
        }
        receiverOn = false
        try {
            telCb?.let { ctx.getSystemService(TelephonyManager::class.java).unregisterTelephonyCallback(it) }
        } catch (_: Exception) {
        }
        telCb = null
        try {
            camCb?.let { ctx.getSystemService(CameraManager::class.java).unregisterAvailabilityCallback(it) }
        } catch (_: Exception) {
        }
        camCb = null
        try {
            micCb?.let { ctx.getSystemService(AudioManager::class.java).unregisterAudioRecordingCallback(it) }
        } catch (_: Exception) {
        }
        micCb = null
        try {
            sensorListener?.let { ctx.getSystemService(SensorManager::class.java).unregisterListener(it) }
        } catch (_: Exception) {
        }
        sensorListener = null
        try {
            clipListener?.let { ctx.getSystemService(ClipboardManager::class.java).removePrimaryClipChangedListener(it) }
        } catch (_: Exception) {
        }
        clipListener = null
        VisualizerEngine.stop()
        scope.cancel()
    }

    private fun granted(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    @Suppress("DEPRECATION")
    private fun appLabel(pkg: String): String = try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) {
        pkg
    }

    // ---------------- شحن / سماعات / بلوتوث / صامت ----------------

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val s = Cfg.value
            when (i.action) {
                Intent.ACTION_POWER_CONNECTED -> if (s.modCharge) {
                    scope.launch {
                        delay(1500)
                        val b = BatteryInfo.read(ctx)
                        IslandBus.postTransient(
                            TransientData("plug", "⚡", "جاري الشحن ${b.level}%", String.format(Locale.US, "%.1f W", b.watt)),
                            4000
                        )
                    }
                }
                Intent.ACTION_POWER_DISCONNECTED -> if (s.modCharge) {
                    IslandBus.postTransient(TransientData("plug", "🔌", "تم فصل الشاحن", "${BatteryInfo.read(ctx).level}%"))
                }
                AudioManager.ACTION_HEADSET_PLUG -> if (s.modHeadset && i.getIntExtra("state", 0) == 1) {
                    IslandBus.postTransient(TransientData("head", "🎧", "سماعة سلكية متصلة"))
                }
                BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED -> if (s.modHeadset) {
                    val dev = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    val name = try {
                        dev?.name
                    } catch (_: SecurityException) {
                        null
                    } ?: "جهاز بلوتوث"
                    val audio = try {
                        dev?.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
                    } catch (_: SecurityException) {
                        false
                    }
                    val on = i.action == BluetoothDevice.ACTION_ACL_CONNECTED
                    IslandBus.postTransient(
                        TransientData("bt", if (audio) "🎧" else "🔵", name, if (on) "متصل" else "انفصل")
                    )
                }
                AudioManager.RINGER_MODE_CHANGED_ACTION -> if (s.modRinger) {
                    val m = i.getIntExtra(AudioManager.EXTRA_RINGER_MODE, -1)
                    val (e, t) = when (m) {
                        AudioManager.RINGER_MODE_SILENT -> "🔕" to "صامت"
                        AudioManager.RINGER_MODE_VIBRATE -> "📳" to "اهتزاز"
                        AudioManager.RINGER_MODE_NORMAL -> "🔔" to "رنين"
                        else -> return
                    }
                    IslandBus.postTransient(TransientData("ring", e, t), 2500)
                }
            }
        }
    }

    private fun registerReceivers() {
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(AudioManager.ACTION_HEADSET_PLUG)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
        }
        try {
            ctx.registerReceiver(receiver, f, Context.RECEIVER_EXPORTED)
            receiverOn = true
        } catch (_: Exception) {
        }
    }

    // ---------------- المكالمات ----------------

    private fun registerTelephony() {
        if (!granted(Manifest.permission.READ_PHONE_STATE)) return
        try {
            val tm = ctx.getSystemService(TelephonyManager::class.java)
            val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) {
                    onCall(state)
                }
            }
            telCb = cb
            tm.registerTelephonyCallback(ContextCompat.getMainExecutor(ctx), cb)
        } catch (_: Exception) {
        }
    }

    private fun onCall(state: Int) {
        if (state == TelephonyManager.CALL_STATE_OFFHOOK && lastCallState != TelephonyManager.CALL_STATE_OFFHOOK) {
            IslandBus.callStart.value = SystemClock.elapsedRealtime()
        }
        if (state == TelephonyManager.CALL_STATE_RINGING) IslandBus.callStart.value = 0L
        if (state == TelephonyManager.CALL_STATE_IDLE) {
            IslandBus.callInfo.value = null
            IslandBus.callStart.value = 0L
        }
        lastCallState = state
        IslandBus.callState.value = state
    }

    // ---------------- كاميرا / مايك ----------------

    private fun registerCameraMic() {
        try {
            val cm = ctx.getSystemService(CameraManager::class.java)
            val cb = object : CameraManager.AvailabilityCallback() {
                override fun onCameraUnavailable(cameraId: String) {
                    camUnavail.add(cameraId)
                    updatePrivacy()
                }

                override fun onCameraAvailable(cameraId: String) {
                    camUnavail.remove(cameraId)
                    updatePrivacy()
                }
            }
            camCb = cb
            cm.registerAvailabilityCallback(cb, handler)
        } catch (_: Exception) {
        }
        try {
            val am = ctx.getSystemService(AudioManager::class.java)
            val cb = object : AudioManager.AudioRecordingCallback() {
                override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) {
                    micActive = !configs.isNullOrEmpty()
                    updatePrivacy()
                }
            }
            micCb = cb
            am.registerAudioRecordingCallback(cb, handler)
        } catch (_: Exception) {
        }
    }

    private fun updatePrivacy() {
        val cam = camUnavail.isNotEmpty()
        val mic = micActive && !IslandBus.selfRecording
        if (!Cfg.value.modPrivacy || (!cam && !mic)) {
            IslandBus.privacy.value = null
            return
        }
        IslandBus.privacy.value = PrivacyData(cam, mic, appLabel(IslandBus.foregroundPkg.value))
    }

    // ---------------- الخطوات ----------------

    private fun registerSteps() {
        if (!granted(Manifest.permission.ACTIVITY_RECOGNITION)) return
        try {
            val sm = ctx.getSystemService(SensorManager::class.java)
            val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
            val l = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    onSteps(e.values[0])
                }

                override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            }
            sensorListener = l
            sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        } catch (_: Exception) {
        }
    }

    private fun onSteps(total: Float) {
        val sp = ctx.getSharedPreferences("steps", Context.MODE_PRIVATE)
        val day = InfoRepo.dayKey(System.currentTimeMillis())
        var base = sp.getFloat("base", -1f)
        var carry = sp.getInt("carry", 0)
        val last = sp.getInt("last", 0)
        if (sp.getInt("day", 0) != day || base < 0f) {
            base = total
            carry = 0
        } else if (total < base) {
            carry = last
            base = 0f
        }
        val today = carry + (total - base).toInt()
        sp.edit().putInt("day", day).putFloat("base", base).putInt("carry", carry).putInt("last", today).apply()
        IslandBus.steps.value = today
    }

    // ---------------- الكليب بورد ----------------

    private fun registerClipboard() {
        try {
            val cm = ctx.getSystemService(ClipboardManager::class.java)
            val l = ClipboardManager.OnPrimaryClipChangedListener { onClip() }
            clipListener = l
            cm.addPrimaryClipChangedListener(l)
        } catch (_: Exception) {
        }
    }

    private fun onClip() {
        val s = Cfg.value
        if (!s.modClipboard) return
        try {
            val cm = ctx.getSystemService(ClipboardManager::class.java)
            val clip = cm.primaryClip ?: return
            if (clip.itemCount == 0) return
            val sensitive = clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE", false) == true
            if (sensitive) return
            val t = clip.getItemAt(0).coerceToText(ctx)?.toString()?.trim().orEmpty()
            if (t.isBlank() || t == Store.clips.value.firstOrNull()) return
            Store.addClip(t)
            IslandBus.postTransient(TransientData("clip", "📋", "تم النسخ", t.take(60)), 2000)
            if (s.autoTranslate && !Translate.isArabic(t)) {
                Translate.translate(t) { r ->
                    if (r != null) IslandBus.postTransient(TransientData("tr", "🌐", r.take(90), "ترجمة"), 6000)
                }
            }
        } catch (_: Exception) {
        }
    }

    // ---------------- صلاة / سخونة / طقس ----------------

    private suspend fun ticker() {
        InfoRepo.refreshPrayer(ctx)
        while (true) {
            try {
                prayerTick()
                healthTick()
            } catch (_: Exception) {
            }
            delay(15_000)
        }
    }

    private fun prayerTick() {
        if (!Cfg.value.modPrayer) {
            IslandBus.prayerSoon.value = null
            return
        }
        val now = System.currentTimeMillis()
        val key = InfoRepo.dayKey(now)
        val d = IslandBus.prayer.value?.takeIf { it.dayKey == key } ?: run {
            InfoRepo.refreshPrayer(ctx)
            IslandBus.prayer.value
        } ?: return
        val names = d.names + "الفجر"
        val times = d.times + d.tomorrowFajr
        var soon: PrayerSoon? = null
        for (i in times.indices) {
            val t = times[i]
            if (now >= t && now < t + 90_000) {
                soon = PrayerSoon(names[i], t, true)
                break
            }
            if (t > now) {
                if (t - now <= 10 * 60_000L) soon = PrayerSoon(names[i], t, false)
                break
            }
        }
        IslandBus.prayerSoon.value = soon
        if (soon != null && soon.now && soon.atMs != lastAnnounce) {
            lastAnnounce = soon.atMs
            Haptics.pulse(ctx)
        }
    }

    private fun healthTick() {
        val s = Cfg.value
        if (!s.modHeat) return
        val b = BatteryInfo.read(ctx)
        val now = System.currentTimeMillis()
        if (b.tempC >= 42f && now - lastHeat > 10 * 60_000L) {
            lastHeat = now
            IslandBus.postTransient(
                TransientData("heat", "🔥", "الموبايل سخن", String.format(Locale.US, "%.1f°C", b.tempC)),
                6000
            )
        }
    }

    private suspend fun weatherLoop() {
        while (true) {
            if (Cfg.value.modWeather) {
                try {
                    InfoRepo.refreshWeather(ctx)
                    val w = IslandBus.weather.value
                    val now = System.currentTimeMillis()
                    if (w != null && w.rainChance >= 60 && now - lastRain > 3 * 3_600_000L) {
                        lastRain = now
                        IslandBus.postTransient(TransientData("rain", "🌧", "احتمال مطر ${w.rainChance}%", "خلال ساعتين"), 6000)
                    }
                } catch (_: Exception) {
                }
            }
            delay(30 * 60_000L)
        }
    }
}
