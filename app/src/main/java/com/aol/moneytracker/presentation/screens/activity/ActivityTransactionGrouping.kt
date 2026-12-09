package com.aol.moneytracker.presentation.screens.activity

import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal data class ActivityDateGroup(
    val date: LocalDate,
    val transactions: List<Transaction>,
    val totalIncome: Long,
    val totalExpense: Long
)

/** Groups ledger rows by their transaction timestamp in the device's local timezone. */
internal object ActivityTransactionGrouping {

    fun group(
        transactions: List<Transaction>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<ActivityDateGroup> {
        return transactions
            .groupBy { transaction ->
                Instant.ofEpochMilli(transaction.dateMillis).atZone(zoneId).toLocalDate()
            }
            .map { (date, datedTransactions) ->
                val sorted = datedTransactions.sortedWith(
                    compareByDescending<Transaction> { it.dateMillis }
                        .thenByDescending { it.id }
                )
                ActivityDateGroup(
                    date = date,
                    transactions = sorted,
                    totalIncome = sorted.sumOf {
                        if (!it.isTransfer && it.type == TransactionType.INCOME) it.amount else 0L
                    },
                    totalExpense = sorted.sumOf {
                        if (!it.isTransfer && it.type == TransactionType.EXPENSE) it.amount else 0L
                    }
                )
            }
            .sortedByDescending(ActivityDateGroup::date)
    }
}
