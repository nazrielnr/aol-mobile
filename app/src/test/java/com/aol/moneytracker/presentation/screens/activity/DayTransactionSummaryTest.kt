package com.aol.moneytracker.presentation.screens.activity

import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DayTransactionSummaryTest {

    private fun transaction(type: TransactionType, categoryId: String, amount: Long) = Transaction(
        title = "Test",
        amount = amount,
        type = type,
        categoryId = categoryId,
        categoryName = categoryId,
        dateMillis = 1L
    )

    @Test
    fun `transfer counts as an activity but not as income or expense`() {
        val summary = DayTransactionSummary(false, false, 0L, 0L, 0)
            .include(transaction(TransactionType.EXPENSE, "transfer", 25_000L))

        assertEquals(1, summary.count)
        assertFalse(summary.hasIncome)
        assertFalse(summary.hasExpense)
        assertEquals(0L, summary.totalIncome)
        assertEquals(0L, summary.totalExpense)
    }

    @Test
    fun `income and expense update their own calendar totals`() {
        val summary = DayTransactionSummary(false, false, 0L, 0L, 0)
            .include(transaction(TransactionType.INCOME, "salary", 100_000L))
            .include(transaction(TransactionType.EXPENSE, "food", 20_000L))

        assertEquals(2, summary.count)
        assertEquals(100_000L, summary.totalIncome)
        assertEquals(20_000L, summary.totalExpense)
    }
}
