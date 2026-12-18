package com.example.dynamicisland.core

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle

object Reply {
    fun send(ctx: Context, action: Notification.Action?, text: String): Boolean {
        val a = action ?: return false
        val inputs = a.remoteInputs ?: return false
        return try {
            val i = Intent()
            val b = Bundle()
            for (ri in inputs) b.putCharSequence(ri.resultKey, text)
            RemoteInput.addResultsToIntent(inputs, i, b)
            a.actionIntent.send(ctx, 0, i)
            true
        } catch (_: Exception) {
            false
        }
    }
}
