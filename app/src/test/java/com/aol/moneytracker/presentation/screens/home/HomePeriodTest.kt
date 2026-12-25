package com.aol.moneytracker.presentation.screens.home

import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class HomePeriodTest {

    private val zone = ZoneId.of("Asia/Jakarta")

    private fun transaction(id: Long, at: LocalDateTime, type: TransactionType, amount: Long, category: String = "food") =
        Transaction(
            id = id,
            title = "t$id",
            amount = amount,
            type = type,
            categoryId = category,
            categoryName = category,
            dateMillis = at.atZone(zone).toInstant().toEpochMilli()
        )

    private val all = listOf(
        transaction(1, LocalDateTime.of(2026, 11, 30, 23, 59), TransactionType.EXPENSE, 10_000),
        transaction(2, LocalDateTime.of(2026, 12, 1, 0, 0), TransactionType.EXPENSE, 20_000),
        transaction(3, LocalDateTime.of(2026, 12, 15, 12, 0), TransactionType.INCOME, 50_000, "salary"),
        transaction(4, LocalDateTime.of(2026, 12, 16, 12, 0), TransactionType.EXPENSE, 99_000, "transfer")
    )

    @Test
    fun `a month keeps only its own transactions`() {
        assertEquals(listOf(2L, 3L, 4L), HomePeriod.transactionsIn(all, YearMonth.of(2026, 12), zone).map { it.id })
        assertEquals(listOf(1L), HomePeriod.transactionsIn(all, YearMonth.of(2026, 11), zone).map { it.id })
    }

    @Test
    fun `no month means everything`() {
        assertEquals(all, HomePeriod.transactionsIn(all, null, zone))
    }

    @Test
    fun `transfers are neither income nor expense`() {
        val summary = HomePeriod.summaryOf(HomePeriod.transactionsIn(all, YearMonth.of(2026, 12), zone))
        assertEquals(50_000L, summary.totalIncome)
        assertEquals(20_000L, summary.totalExpense)
    }
}
