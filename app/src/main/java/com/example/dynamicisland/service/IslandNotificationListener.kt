package com.example.dynamicisland.service

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.graphics.drawable.toBitmap
import com.example.dynamicisland.core.CallInfo
import com.example.dynamicisland.core.IslandBus
import com.example.dynamicisland.core.MediaData
import com.example.dynamicisland.core.NotifData
import com.example.dynamicisland.core.RecData
import com.example.dynamicisland.data.Cfg

class IslandNotificationListener : NotificationListenerService() {

    private var msm: MediaSessionManager? = null
    private var current: MediaController? = null
    private val cn by lazy { ComponentName(this, IslandNotificationListener::class.java) }

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { onSessions(it) }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publishMedia()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publishMedia()
        override fun onSessionDestroyed() = refreshSessions()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Cfg.init(applicationContext)
        KeepAliveService.start(this)
        startMedia()
        try {
            activeNotifications?.forEach { handleRecOrCall(it) }
        } catch (_: Exception) {
        }
    }

    override fun onListenerDisconnected() {
        stopMedia()
        try {
            requestRebind(cn)
        } catch (_: Exception) {
        }
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        stopMedia()
        super.onDestroy()
    }

    // ---------------- الإشعارات ----------------

    private fun isScreenRec(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification ?: return false
        val p = sbn.packageName
        val ch = (n.channelId ?: "").lowercase()
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.lowercase().orEmpty()
        if (p.contains("screenrecord")) return true
        return p == "com.android.systemui" &&
            (ch.contains("record") || title.contains("record") || title.contains("تسجيل"))
    }

    private fun isCall(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification ?: return false
        if (n.category == Notification.CATEGORY_CALL) return true
        val p = sbn.packageName
        return sbn.isOngoing && (p.contains("incallui") || p.contains("dialer") || p.contains("telecom"))
    }

    private fun findAction(n: Notification, words: List<String>): PendingIntent? =
        n.actions?.firstOrNull { a ->
            val t = a.title?.toString()?.lowercase().orEmpty()
            words.any { t.contains(it) }
        }?.actionIntent

    private fun handleRecOrCall(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification ?: return false
        if (isScreenRec(sbn)) {
            val stop = findAction(n, listOf("stop", "إيقاف", "إنهاء", "ايقاف"))
                ?: n.actions?.firstOrNull()?.actionIntent ?: n.contentIntent
            val since = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - sbn.postTime)
            IslandBus.rec.value = RecData(sbn.key, since, stop, n.contentIntent)
            return true
        }
        if (isCall(sbn)) {
            val name = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            IslandBus.callInfo.value = CallInfo(
                sbn.key, name,
                findAction(n, listOf("answer", "accept", "رد", "قبول")),
                findAction(n, listOf("decline", "reject", "رفض", "dismiss"))
            )
            return true
        }
        return false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val n = sbn.notification ?: return
        if (sbn.packageName == packageName) return
        if (handleRecOrCall(sbn)) return
        val s = Cfg.value
        if (!s.modNotif) return
        if (sbn.isOngoing) return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.category == Notification.CATEGORY_TRANSPORT || n.category == Notification.CATEGORY_PROGRESS) return
        if (n.extras.getString(Notification.EXTRA_TEMPLATE)?.contains("MediaStyle") == true) return

        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val appName = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrDefault(sbn.packageName)

        val icon = runCatching {
            val d = n.getLargeIcon()?.loadDrawable(this) ?: packageManager.getApplicationIcon(sbn.packageName)
            d.toBitmap(96, 96)
        }.getOrNull()

        val reply = if (s.modQuickReply) {
            n.actions?.firstOrNull { a -> a.remoteInputs?.isNotEmpty() == true }
        } else null

        IslandBus.postNotif(NotifData(sbn.key, sbn.packageName, appName, title, text, icon, n.contentIntent, reply))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        IslandBus.clearNotif(sbn.key)
        if (IslandBus.rec.value?.key == sbn.key) IslandBus.rec.value = null
        if (IslandBus.callInfo.value?.key == sbn.key) IslandBus.callInfo.value = null
    }

    // ---------------- الميديا ----------------

    private fun startMedia() {
        try {
            val m = getSystemService(MediaSessionManager::class.java)
            msm = m
            m.addOnActiveSessionsChangedListener(sessionsListener, cn)
            onSessions(m.getActiveSessions(cn))
        } catch (_: SecurityException) {
        }
    }

    private fun stopMedia() {
        try {
            msm?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Exception) {
        }
        current?.unregisterCallback(controllerCallback)
        current = null
        IslandBus.mediaController = null
        IslandBus.media.value = null
    }

    private fun refreshSessions() {
        try {
            onSessions(msm?.getActiveSessions(cn))
        } catch (_: SecurityException) {
        }
    }

    private fun onSessions(list: List<MediaController>?) {
        val pick = list?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: list?.firstOrNull()
        if (pick?.sessionToken != current?.sessionToken) {
            current?.unregisterCallback(controllerCallback)
            current = pick
            pick?.registerCallback(controllerCallback)
            IslandBus.mediaController = pick
        }
        publishMedia()
    }

    private fun publishMedia() {
        val c = current
        val md = c?.metadata
        val st = c?.playbackState
        if (c == null || md == null || st == null ||
            st.state == PlaybackState.STATE_NONE || st.state == PlaybackState.STATE_STOPPED
        ) {
            IslandBus.media.value = null
            return
        }
        val title = md.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        if (title.isNullOrBlank()) {
            IslandBus.media.value = null
            return
        }
        val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE).orEmpty()
        val art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
        IslandBus.media.value = MediaData(
            pkg = c.packageName,
            title = title,
            artist = artist,
            art = art,
            playing = st.state == PlaybackState.STATE_PLAYING,
            pos = st.position,
            posTime = if (st.lastPositionUpdateTime > 0) st.lastPositionUpdateTime else SystemClock.elapsedRealtime(),
            speed = st.playbackSpeed,
            duration = md.getLong(MediaMetadata.METADATA_KEY_DURATION),
        )
    }
}
