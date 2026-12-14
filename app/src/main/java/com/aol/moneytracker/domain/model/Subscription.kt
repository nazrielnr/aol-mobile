package com.aol.moneytracker.domain.model

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class BillingCycle(val unit: ChronoUnit) {
    WEEKLY(ChronoUnit.WEEKS),
    MONTHLY(ChronoUnit.MONTHS),
    YEARLY(ChronoUnit.YEARS)
}

/** Something the user pays for again and again. It records nothing in the ledger by itself. */
data class Subscription(
    val id: String,
    val name: String,
    val amount: Long,
    val cycle: BillingCycle,
    /** The date the cycle is counted from: the first bill the user told us about. */
    val firstDue: LocalDate,
    val walletId: String?,
    val createdAt: Long
) {
    /** The first bill on or after [today]. */
    fun nextDue(today: LocalDate): LocalDate {
        if (!firstDue.isBefore(today)) return firstDue
        // Counted from the first date each time, so a bill on the 31st does not drift to the 28th.
        val passed = cycle.unit.between(firstDue, today)
        val candidate = firstDue.plus(passed, cycle.unit)
        return if (candidate.isBefore(today)) firstDue.plus(passed + 1, cycle.unit) else candidate
    }

    /** What it comes to in an average month. */
    val monthlyAmount: Long
        get() = when (cycle) {
            BillingCycle.WEEKLY -> amount * 52 / 12
            BillingCycle.MONTHLY -> amount
            BillingCycle.YEARLY -> amount / 12
        }
}
