package com.example.dynamicisland.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.example.dynamicisland.core.IslandBus
import com.example.dynamicisland.core.IslandMonitors
import com.example.dynamicisland.core.Store
import com.example.dynamicisland.core.TimerEngine
import com.example.dynamicisland.data.Cfg
import com.example.dynamicisland.overlay.OverlayController

/**
 * قلب المشروع: الجزيرة والمراقبات بتعيش هنا مش في Activity،
 * فقفل التطبيق أو مسحه من Recents مالوش تأثير، والسيستم نفسه بيرجّع الخدمة لو وقعت.
 */
class IslandAccessibilityService : AccessibilityService() {
    private var controller: OverlayController? = null
    var monitors: IslandMonitors? = null
        private set

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Cfg.init(applicationContext)
        Store.init(applicationContext)
        TimerEngine.init(applicationContext)
        controller?.hide()
        controller = OverlayController(this).also { it.show() }
        monitors?.stop()
        monitors = IslandMonitors(applicationContext).also { it.start() }
        KeepAliveService.start(this)
        WatchdogWorker.schedule(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        val cls = e.className?.toString().orEmpty()
        if (pkg == packageName || pkg == "com.android.systemui") return
        if (pkg.contains("inputmethod") || pkg.contains("keyboard")) return
        if (cls.startsWith("android.widget.") || cls.startsWith("android.view.") ||
            cls.startsWith("android.inputmethodservice")
        ) return
        IslandBus.foregroundPkg.value = pkg
    }

    override fun onInterrupt() {}

    fun refreshMonitors() {
        monitors?.restart()
    }

    private fun teardown() {
        controller?.hide()
        controller = null
        monitors?.stop()
        monitors = null
        instance = null
    }

    override fun onUnbind(intent: Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    companion object {
        @Volatile
        var instance: IslandAccessibilityService? = null
    }
}
