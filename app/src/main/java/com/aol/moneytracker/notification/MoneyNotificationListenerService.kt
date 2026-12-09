package com.aol.moneytracker.notification

import android.app.Notification
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.aol.moneytracker.MoneyTrackerApp
import com.aol.moneytracker.domain.notification.NotificationCaptureInput
import com.aol.moneytracker.domain.notification.NotificationContentExtractor
import com.aol.moneytracker.domain.notification.NotificationSourceRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Captures notifications posted by allowlisted banking / e-wallet packages.
 *
 * Responsibilities are intentionally narrow:
 * - read a few text fields from the posted notification,
 * - ignore unsupported packages and non-informative content,
 * - hand the snapshot to the application-level repository on a background
 *   dispatcher.
 *
 * It never parses transactions, never touches wallet balances, and never logs
 * notification content.
 */
class MoneyNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val safeSbn = sbn ?: return

        // Fast exits before touching notification content.
        if (!NotificationCapturePreferences.isEnabled()) return
        val source = NotificationSourceRegistry.find(safeSbn.packageName) ?: return
        val app = applicationContext as? MoneyTrackerApp ?: return

        val notification: Notification = safeSbn.notification ?: return
        val extras: Bundle = notification.extras ?: Bundle.EMPTY

        val input = NotificationCaptureInput(
            packageName = safeSbn.packageName,
            title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
            notificationCategory = notification.category,
            channelId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                notification.channelId
            } else {
                null
            },
            postedAtMillis = safeSbn.postTime,
            notificationKey = safeSbn.key
        )

        val captured = NotificationContentExtractor.createDraft(
            input = input,
            source = source,
            capturedAtMillis = System.currentTimeMillis()
        ) ?: return

        // Keep the callback light: extraction is cheap, ingest (parse + store)
        // happens on IO via the application-level use case.
        app.applicationScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { app.notificationIngestUseCase.ingest(captured) }
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationAccessManager.refresh(this)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        NotificationAccessManager.refresh(this)
    }
}
