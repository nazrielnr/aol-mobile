package com.aol.moneytracker.notification

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * User-controlled capture switch, independent from the Android notification
 * access grant. When disabled, [MoneyNotificationListenerService] drops every
 * callback without reading or storing its content.
 */
object NotificationCapturePreferences {

    private const val PREFS_NAME = "notification_capture_prefs"
    private const val KEY_ENABLED = "capture_enabled"

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    @Volatile
    private var cachedEnabled: Boolean = true

    fun init(context: Context) {
        val value = preferences(context).getBoolean(KEY_ENABLED, true)
        cachedEnabled = value
        _enabled.value = value
    }

    /**
     * Safe to call from the listener callback: reads a cached value, never disk.
     */
    fun isEnabled(): Boolean = cachedEnabled

    fun setEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        cachedEnabled = enabled
        _enabled.value = enabled
    }

    private fun preferences(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
