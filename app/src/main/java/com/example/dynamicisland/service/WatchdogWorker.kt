package com.example.dynamicisland.service

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.dynamicisland.util.Health
import java.util.concurrent.TimeUnit

/** طبقة الحماية 6: كل 15 دقيقة يتأكد إن الخدمات شغالة ويرجّعها. */
class WatchdogWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val c = applicationContext
        if (!Health.isKeepAliveRunning(c)) KeepAliveService.start(c)
        if (Health.isNotifListenerEnabled(c)) {
            try {
                NotificationListenerService.requestRebind(
                    ComponentName(c, IslandNotificationListener::class.java)
                )
            } catch (_: Exception) {
            }
        }
        return Result.success()
    }

    companion object {
        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<WatchdogWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                "island_watchdog", ExistingPeriodicWorkPolicy.UPDATE, req
            )
        }
    }
}
