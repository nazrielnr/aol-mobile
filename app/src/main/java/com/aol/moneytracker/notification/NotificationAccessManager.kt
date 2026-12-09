package com.aol.moneytracker.notification

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tracks whether Android has granted this app notification-listener access.
 *
 * The OS is the single source of truth; no permission is stored in app
 * preferences. [refresh] is called when the app starts and whenever a screen
 * resumes so returning from Android settings updates the UI.
 */
object NotificationAccessManager {

    private val _hasAccess = MutableStateFlow(false)
    val hasAccess: StateFlow<Boolean> = _hasAccess.asStateFlow()

    fun isAccessGranted(context: Context): Boolean {
        return runCatching {
            NotificationManagerCompat
                .getEnabledListenerPackages(context.applicationContext)
                .contains(context.packageName)
        }.getOrDefault(false)
    }

    fun refresh(context: Context) {
        _hasAccess.value = isAccessGranted(context)
    }

    /**
     * Opens the system screen where the user can grant or revoke listener
     * access. Falls back to general settings if the OEM does not expose the
     * dedicated screen.
     */
    fun openSettings(context: Context) {
        val appContext = context.applicationContext
        val listenerSettings = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { appContext.startActivity(listenerSettings) }.isSuccess) {
            return
        }
        runCatching {
            appContext.startActivity(
                Intent(Settings.ACTION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
