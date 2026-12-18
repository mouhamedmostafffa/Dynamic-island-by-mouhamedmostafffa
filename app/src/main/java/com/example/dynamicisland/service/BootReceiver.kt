package com.example.dynamicisland.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** طبقة الحماية 5: بعد إعادة التشغيل أو تحديث التطبيق. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        KeepAliveService.start(context)
        WatchdogWorker.schedule(context)
    }
}
