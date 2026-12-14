package com.aol.moneytracker.util

import android.content.Context

/** Whether the introduction has been seen, so it is shown once. */
object IntroPreferences {
    private const val PREFS_NAME = "money_tracker_prefs"
    private const val KEY_SEEN = "intro_seen"

    fun isSeen(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_SEEN, false)

    fun markSeen(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_SEEN, true).apply()
    }
}
