package com.aol.moneytracker.util

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Bundle
import com.aol.moneytracker.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ThemeManager {
    private const val PREFS_NAME = "money_tracker_prefs"
    private const val KEY_DARK_MODE = "is_dark_mode"

    private val _isDarkMode = MutableStateFlow(false)
    val isDarkMode: StateFlow<Boolean> = _isDarkMode.asStateFlow()

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _isDarkMode.value = prefs.getBoolean(KEY_DARK_MODE, false)
        (context.applicationContext as? Application)?.registerActivityLifecycleCallbacks(windowTheme)
    }

    /**
     * Keeps what is on screen before the first frame (the splash and the bare window) in the chosen
     * theme, so a dark app does not open with a white flash.
     */
    private val windowTheme = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = paint(activity)

        // Again on the way out: the theme may have been switched since it was created.
        override fun onActivityStopped(activity: Activity) = paint(activity)

        private fun paint(activity: Activity) {
            val dark = _isDarkMode.value
            activity.window.setBackgroundDrawableResource(
                if (dark) R.color.window_background_dark else R.color.window_background_light
            )
            // The system remembers this one for the next cold start.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                activity.splashScreen.setSplashScreenTheme(
                    if (dark) R.style.Theme_MoneyTracker_Dark else R.style.Theme_MoneyTracker
                )
            }
        }

        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    fun setDarkMode(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply()
        _isDarkMode.value = enabled
    }
}
