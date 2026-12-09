package com.aol.moneytracker.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth
import java.util.Locale

class MonthPeriodOptionsTest {

    @Test
    fun `periods start at current month and move backward across year boundary`() {
        val options = MonthPeriodOptions.recentMonths(
            current = YearMonth.of(2027, 1),
            count = 3,
            locale = Locale.US
        )

        assertEquals(listOf("2027-01", "2026-12", "2026-11"), options.map { it.key })
        assertEquals(listOf("January 2027", "December 2026", "November 2026"), options.map { it.label })
    }

    @Test
    fun `period options support Indonesian labels and stable keys`() {
        val option = MonthPeriodOptions.recentMonths(
            current = YearMonth.of(2026, 12),
            count = 1,
            locale = Locale("in", "ID")
        ).single()

        assertEquals("2026-12", option.key)
        assertTrue(option.label.contains("2026"))
        assertTrue(option.label.contains("Desember", ignoreCase = true))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `period count must be positive`() {
        MonthPeriodOptions.recentMonths(YearMonth.of(2026, 12), count = 0)
    }
}
