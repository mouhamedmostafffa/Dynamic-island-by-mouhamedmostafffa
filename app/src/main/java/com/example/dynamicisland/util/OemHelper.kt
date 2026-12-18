package com.example.dynamicisland.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/** شاشات الـ Autostart بتختلف من شركة للتانية، بنجرّب الأشهر وبنرجع لمعلومات التطبيق لو مفيش. */
object OemHelper {
    private fun c(pkg: String, cls: String) = Intent().setComponent(ComponentName(pkg, cls))

    private fun candidates(): List<Intent> = when (Build.MANUFACTURER.lowercase()) {
        "xiaomi", "redmi", "poco" -> listOf(
            c("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
        )
        "oppo", "realme", "oneplus" -> listOf(
            c("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            c("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
            c("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
        )
        "vivo", "iqoo" -> listOf(
            c("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            c("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
        )
        "huawei", "honor" -> listOf(
            c("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            c("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
        )
        "samsung" -> listOf(
            c("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"),
        )
        else -> emptyList()
    }

    fun tips(): String = when (Build.MANUFACTURER.lowercase()) {
        "xiaomi", "redmi", "poco" ->
            "شاومي/ريدمي: (1) الأمان ← التشغيل التلقائي ← فعّل التطبيق. (2) معلومات التطبيق ← توفير البطارية ← بدون قيود. (3) معلومات التطبيق ← أذونات أخرى ← فعّل \"عرض النوافذ المنبثقة أثناء التشغيل في الخلفية\". (4) من Recents اضغط مطولاً على التطبيق واختار القفل 🔒."
        "oppo", "realme", "oneplus" ->
            "أوبو/ريلمي: فعّل التشغيل التلقائي والتشغيل في الخلفية للتطبيق، واقفله في Recents، وخلّي البطارية بدون قيود."
        "vivo", "iqoo" ->
            "فيفو: فعّل التشغيل التلقائي والنشاط في الخلفية العالي، واقفل التطبيق في Recents."
        "huawei", "honor" ->
            "هواوي/هونر: إدارة التشغيل ← التطبيق ← اتحكم يدوي وفعّل الثلاثة (تشغيل تلقائي، تشغيل ثانوي، تشغيل في الخلفية)."
        "samsung" ->
            "سامسونج: البطارية ← حدود الاستخدام في الخلفية ← Never sleeping apps ← أضف التطبيق. واقفله في Recents."
        else ->
            "فعّل التشغيل التلقائي (لو موجود) وخلّي البطارية بدون قيود، واقفل التطبيق في Recents لو الموبايل بيقتل التطبيقات."
    }

    fun open(ctx: Context): Boolean {
        for (i in candidates()) {
            try {
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: Exception) {
            }
        }
        return try {
            ctx.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            false
        } catch (_: Exception) {
            false
        }
    }

    /** شاومي: صفحة توفير البطارية الخاصة بالتطبيق. */
    fun openXiaomiBattery(ctx: Context): Boolean = try {
        ctx.startActivity(
            Intent().setComponent(
                ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
            ).putExtra("package_name", ctx.packageName).putExtra("package_label", "Dynamic Island")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    } catch (_: Exception) {
        false
    }

    fun isXiaomi(): Boolean = Build.MANUFACTURER.lowercase() in listOf("xiaomi", "redmi", "poco")
}
