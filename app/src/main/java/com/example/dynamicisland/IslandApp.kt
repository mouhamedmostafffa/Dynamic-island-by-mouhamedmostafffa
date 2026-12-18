package com.example.dynamicisland

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.example.dynamicisland.core.Store
import com.example.dynamicisland.core.TimerEngine
import com.example.dynamicisland.data.Cfg

class IslandApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Cfg.init(this)
        Store.init(this)
        TimerEngine.init(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "تشغيل الجزيرة", NotificationManager.IMPORTANCE_MIN).apply {
                description = "إشعار صامت يحافظ على بقاء الجزيرة شغالة"
                setShowBadge(false)
            }
        )
    }

    companion object {
        const val CHANNEL = "keepalive"
    }
}
