package com.aol.moneytracker.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SubscriptionTest {
    private fun subscription(cycle: BillingCycle, firstDue: String, amount: Long = 120_000) =
        Subscription("id", "Netflix", amount, cycle, LocalDate.parse(firstDue), null, 0L)

    private fun next(cycle: BillingCycle, firstDue: String, today: String) =
        subscription(cycle, firstDue).nextDue(LocalDate.parse(today)).toString()

    @Test
    fun aDateStillAheadIsTheNextBill() {
        assertEquals("2026-12-20", next(BillingCycle.MONTHLY, "2026-12-20", "2026-12-14"))
        assertEquals("2026-12-14", next(BillingCycle.MONTHLY, "2026-12-14", "2026-12-14"))
    }

    @Test
    fun aPastDateRollsForwardByItsCycle() {
        assertEquals("2027-01-05", next(BillingCycle.MONTHLY, "2026-10-05", "2026-12-14"))
        assertEquals("2026-12-15", next(BillingCycle.WEEKLY, "2026-12-01", "2026-12-14"))
        assertEquals("2027-03-01", next(BillingCycle.YEARLY, "2025-03-01", "2026-12-14"))
    }

    @Test
    fun theThirtyFirstComesBackAfterAShortMonth() {
        assertEquals("2027-02-28", next(BillingCycle.MONTHLY, "2027-01-31", "2027-02-01"))
        assertEquals("2027-03-31", next(BillingCycle.MONTHLY, "2027-01-31", "2027-03-01"))
    }

    @Test
    fun everyCycleIsWeighedPerMonth() {
        assertEquals(520_000, subscription(BillingCycle.WEEKLY, "2026-12-01").monthlyAmount)
        assertEquals(120_000, subscription(BillingCycle.MONTHLY, "2026-12-01").monthlyAmount)
        assertEquals(10_000, subscription(BillingCycle.YEARLY, "2026-12-01").monthlyAmount)
    }
}
