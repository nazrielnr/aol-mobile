package com.aol.moneytracker.util

import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

data class MonthPeriodOption(
    /** Stable value used to preserve selection when labels/locales change. */
    val key: String,
    val label: String
)

object MonthPeriodOptions {

    fun recentMonths(
        current: YearMonth,
        count: Int = 12,
        locale: Locale = Locale.getDefault()
    ): List<MonthPeriodOption> {
        require(count > 0) { "count must be positive" }
        val formatter = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
        return (0 until count).map { offset ->
            val month = current.minusMonths(offset.toLong())
            MonthPeriodOption(
                key = month.toString(),
                label = formatter.format(month).replaceFirstChar { first ->
                    if (first.isLowerCase()) first.titlecase(locale) else first.toString()
                }
            )
        }
    }

    const val ALL_PERIODS_KEY = "all-periods"
}
