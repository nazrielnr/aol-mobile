package com.aol.moneytracker.util

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** One switch for every balance. They are shown unless the user hid them. */
object BalanceVisibility {
    private const val PREFS_NAME = "money_tracker_prefs"
    private const val KEY_HIDDEN = "balances_hidden"

    const val Mask = "Rp ••••••"

    var hidden by mutableStateOf(false)
        private set

    fun init(context: Context) {
        hidden = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_HIDDEN, false)
    }

    fun toggle(context: Context) {
        hidden = !hidden
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_HIDDEN, hidden).apply()
    }

    fun format(amount: Long): String = if (hidden) Mask else CurrencyFormatter.formatRupiah(amount)
}
