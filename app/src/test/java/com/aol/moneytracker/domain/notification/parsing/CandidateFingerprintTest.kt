package com.aol.moneytracker.domain.notification.parsing

import com.aol.moneytracker.domain.model.CandidateKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CandidateFingerprintTest {

    private val baseTime = 1_700_000_000_000L

    private fun compute(
        sourceKey: String? = "bca",
        kind: CandidateKind = CandidateKind.EXPENSE,
        amount: Long? = 25_000L,
        description: String? = "KFC",
        reference: String? = null,
        occurredAtMillis: Long = baseTime
    ): String = CandidateFingerprint.compute(
        sourceKey = sourceKey,
        kind = kind,
        amount = amount,
        description = description,
        reference = reference,
        occurredAtMillis = occurredAtMillis
    )

    @Test
    fun `identical inputs produce identical fingerprints`() {
        assertEquals(compute(), compute())
    }

    @Test
    fun `fingerprint is a lowercase sha-256 digest`() {
        val fingerprint = compute()

        assertEquals(64, fingerprint.length)
        assertTrue(fingerprint.all { it in "0123456789abcdef" })
    }

    @Test
    fun `reference makes the timestamp irrelevant`() {
        val first = compute(reference = "ABC12345", occurredAtMillis = baseTime)
        val reposted = compute(
            reference = "abc12345",
            occurredAtMillis = baseTime + 10 * 60 * 1000L
        )

        assertEquals(first, reposted)
    }

    @Test
    fun `reposts without reference at the same event time collapse`() {
        assertEquals(compute(occurredAtMillis = baseTime), compute(occurredAtMillis = baseTime))
    }

    @Test
    fun `same payment repeated minutes later stays distinct`() {
        // Seen on a device: two GoPay -> KROM Rp1.000 transfers at 19:50:09 and
        // 19:54:45 fell in one five-minute bucket and the second was dropped.
        val first = compute(occurredAtMillis = baseTime)
        val later = compute(occurredAtMillis = baseTime + 4 * 60_000L + 36_000L)

        assertNotEquals(first, later)
    }

    @Test
    fun `different amounts are never merged`() {
        assertNotEquals(compute(amount = 25_000L), compute(amount = 35_000L))
    }

    @Test
    fun `different merchant text is normalized and compared`() {
        assertEquals(compute(description = "KFC"), compute(description = "  kfc!! "))
    }

    @Test
    fun `different merchants stay distinct`() {
        assertNotEquals(compute(description = "KFC"), compute(description = "McDonald's"))
    }

    @Test
    fun `different sources stay distinct`() {
        assertNotEquals(compute(sourceKey = "bca"), compute(sourceKey = "mandiri"))
    }

    @Test
    fun `kind is part of the identity`() {
        assertNotEquals(
            compute(kind = CandidateKind.EXPENSE),
            compute(kind = CandidateKind.INCOME)
        )
    }

    @Test
    fun `missing description and amount are handled`() {
        val first = compute(description = null, amount = null)
        val second = compute(description = null, amount = null)

        assertEquals(first, second)
    }
}
