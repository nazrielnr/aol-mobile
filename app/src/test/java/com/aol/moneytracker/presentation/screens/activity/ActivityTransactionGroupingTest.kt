package com.aol.moneytracker.presentation.screens.activity

import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ActivityTransactionGroupingTest {

    private val zone = ZoneId.of("Asia/Jakarta")

    private fun timestamp(date: LocalDate, hour: Int, minute: Int) = date
        .atTime(hour, minute)
        .atZone(zone)
        .toInstant()
        .toEpochMilli()

    private fun transaction(
        id: Long,
        title: String,
        dateMillis: Long,
        type: TransactionType = TransactionType.EXPENSE,
        categoryId: String = "food",
        amount: Long = 1_000L
    ) = Transaction(
        id = id,
        title = title,
        amount = amount,
        type = type,
        categoryId = categoryId,
        categoryName = categoryId,
        dateMillis = dateMillis
    )

    @Test
    fun `empty ledger produces no date groups`() {
        assertTrue(ActivityTransactionGrouping.group(emptyList(), zone).isEmpty())
    }

    @Test
    fun `groups by local transaction date and sorts dates and rows descending`() {
        val firstDate = LocalDate.of(2026, 11, 30)
        val secondDate = LocalDate.of(2026, 12, 1)
        val rows = listOf(
            transaction(1, "Lunch", timestamp(firstDate, 12, 15)),
            transaction(2, "Coffee", timestamp(firstDate, 8, 0)),
            transaction(3, "Salary", timestamp(secondDate, 9, 0), TransactionType.INCOME, "salary")
        )

        val groups = ActivityTransactionGrouping.group(rows, zone)

        assertEquals(listOf(secondDate, firstDate), groups.map { it.date })
        assertEquals(listOf("Lunch", "Coffee"), groups[1].transactions.map { it.title })
        assertEquals(timestamp(secondDate, 9, 0), groups[0].transactions.first().dateMillis)
    }

    @Test
    fun `groups use local timezone boundary from transaction timestamp`() {
        val justAfterLocalMidnight = java.time.Instant.parse("2026-11-30T17:30:00Z").toEpochMilli()
        val justBeforeLocalMidnight = java.time.Instant.parse("2026-11-30T16:30:00Z").toEpochMilli()

        val groups = ActivityTransactionGrouping.group(
            listOf(
                transaction(1, "Dec 1 local", justAfterLocalMidnight),
                transaction(2, "Nov 30 local", justBeforeLocalMidnight)
            ),
            zone
        )

        assertEquals(listOf(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 11, 30)), groups.map { it.date })
    }

    @Test
    fun `daily summary separates income expense and excludes transfers`() {
        val date = LocalDate.of(2026, 12, 1)
        val groups = ActivityTransactionGrouping.group(
            listOf(
                transaction(1, "Salary", timestamp(date, 9, 0), TransactionType.INCOME, "salary", 5_000_000L),
                transaction(2, "Food", timestamp(date, 12, 0), TransactionType.EXPENSE, "food", 25_000L),
                transaction(3, "Wallet move", timestamp(date, 14, 0), TransactionType.EXPENSE, "transfer", 500_000L)
            ),
            zone
        ).single()

        assertEquals(5_000_000L, groups.totalIncome)
        assertEquals(25_000L, groups.totalExpense)
        assertEquals(3, groups.transactions.size)
    }

    @Test
    fun `re-grouping after edit or delete reflects latest ledger rows`() {
        val dayOne = LocalDate.of(2026, 12, 1)
        val dayTwo = LocalDate.of(2026, 11, 30)
        val income = transaction(1, "Pay", timestamp(dayOne, 9, 0), TransactionType.INCOME, "salary", 100_000L)
        val initial = ActivityTransactionGrouping.group(listOf(income), zone)
        val edited = ActivityTransactionGrouping.group(
            listOf(income.copy(dateMillis = timestamp(dayTwo, 9, 0), amount = 150_000L)),
            zone
        )
        val deleted = ActivityTransactionGrouping.group(emptyList(), zone)

        assertEquals(dayOne, initial.single().date)
        assertEquals(100_000L, initial.single().totalIncome)
        assertEquals(dayTwo, edited.single().date)
        assertEquals(150_000L, edited.single().totalIncome)
        assertTrue(deleted.isEmpty())
    }
}
