package com.aol.moneytracker.presentation.screens.home

import com.aol.moneytracker.domain.model.FinancialSummary
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** What Home shows for a chosen month. Free of Android, so it can be unit tested. */
object HomePeriod {

    /** The transactions of [month], or all of them when it is null. */
    fun transactionsIn(all: List<Transaction>, month: YearMonth?, zone: ZoneId): List<Transaction> =
        if (month == null) all
        else all.filter { YearMonth.from(Instant.ofEpochMilli(it.dateMillis).atZone(zone)) == month }

    /** Transfers only move money between the user's own wallets, so they count as neither. */
    fun summaryOf(transactions: List<Transaction>): FinancialSummary {
        val counted = transactions.filterNot { it.isTransfer }
        return FinancialSummary(
            totalIncome = counted.filter { it.type == TransactionType.INCOME }.sumOf { it.amount },
            totalExpense = counted.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        )
    }
}
