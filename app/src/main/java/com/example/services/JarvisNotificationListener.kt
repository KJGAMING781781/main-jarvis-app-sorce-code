package com.example.services

import android.app.Notification
import android.app.PendingIntent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.JarvisApplication
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class CapturedNotification(
    val appName: String,
    val title: String,
    val text: String,
    val timestamp: Long
)

object NotificationInboxBus {
    private val _recentNotifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
    val recentNotifications: StateFlow<List<CapturedNotification>> = _recentNotifications.asStateFlow()

    fun updateFromActive(items: List<CapturedNotification>) {
        _recentNotifications.value = items
    }
}

class JarvisNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        syncActiveNotifications()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        syncActiveNotifications()
        sbn?.let { inspectPotentialIncomingCall(it) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        syncActiveNotifications()
        if (sbn?.notification?.category == Notification.CATEGORY_CALL) {
            clearCachedCallActions()
        }
    }

    private fun inspectPotentialIncomingCall(sbn: StatusBarNotification) {
        val notif = sbn.notification ?: return
        if (notif.category != Notification.CATEGORY_CALL) return

        val actions = notif.actions.orEmpty()
        var answerIntent: PendingIntent? = null
        var rejectIntent: PendingIntent? = null
        actions.forEach { action ->
            val label = action.title?.toString()?.lowercase(Locale.ROOT).orEmpty()
            when {
                label.contains("answer") || label.contains("accept") || label.contains("receive") -> {
                    answerIntent = action.actionIntent
                }
                label.contains("decline") || label.contains("reject") || label.contains("dismiss") -> {
                    rejectIntent = action.actionIntent
                }
            }
        }
        if (answerIntent != null || rejectIntent != null) {
            cachedAnswerIntent = answerIntent
            cachedRejectIntent = rejectIntent
            val title = notif.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
            val text = notif.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
            val looksIncoming = text?.contains("incoming", ignoreCase = true) == true ||
                (answerIntent != null && rejectIntent != null)
            if (looksIncoming) {
                val app = applicationContext as? JarvisApplication
                app?.incomingCallCoordinator?.onCallRingingDetected(
                    source = "notification_listener",
                    rawPhoneNumber = null,
                    fallbackDisplayName = title
                )
            }
        }
    }

    private fun syncActiveNotifications() {
        runCatching {
            val list = activeNotifications.orEmpty()
                .filter { it.packageName != packageName }
                .take(10)
                .mapNotNull { sbn ->
                    val extras = sbn.notification?.extras ?: return@mapNotNull null
                    val title = extras.getCharSequence("android.title")?.toString().orEmpty()
                    val text = extras.getCharSequence("android.text")?.toString().orEmpty()
                    if (title.isBlank() && text.isBlank()) return@mapNotNull null
                    CapturedNotification(
                        appName = sbn.packageName.substringAfterLast('.'),
                        title = title,
                        text = text,
                        timestamp = sbn.postTime
                    )
                }
            NotificationInboxBus.updateFromActive(list)
        }
    }

    companion object {
        @Volatile
        private var cachedAnswerIntent: PendingIntent? = null

        @Volatile
        private var cachedRejectIntent: PendingIntent? = null

        fun clearCachedCallActions() {
            cachedAnswerIntent = null
            cachedRejectIntent = null
        }

        fun triggerIncomingCallAction(answer: Boolean): Boolean {
            val pending = if (answer) cachedAnswerIntent else cachedRejectIntent
            return runCatching {
                pending?.send()
                pending != null
            }.getOrDefault(false)
        }
    }
}

