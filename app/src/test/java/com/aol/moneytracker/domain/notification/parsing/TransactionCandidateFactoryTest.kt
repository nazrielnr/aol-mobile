package com.aol.moneytracker.domain.notification.parsing

import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.CandidateStatus
import com.aol.moneytracker.domain.model.CapturedNotification
import com.aol.moneytracker.domain.model.ParseConfidence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionCandidateFactoryTest {

    private val postedAt = 1_700_000_000_000L

    private fun notification(
        text: String = "Pembayaran Rp 25.000 di KFC berhasil",
        postedAtMillis: Long = postedAt,
        signature: String = "sig-1"
    ): CapturedNotification = CapturedNotification(
        packageName = "com.example.bank",
        sourceKey = "bca",
        appLabel = "Bank BCA",
        text = text,
        postedAtMillis = postedAtMillis,
        capturedAtMillis = postedAtMillis,
        contentSignature = signature
    )

    private fun parsed(
        kind: CandidateKind = CandidateKind.EXPENSE,
        amount: Long = 25_000L,
        description: String? = "KFC"
    ): NotificationParseResult.Parsed = NotificationParseResult.Parsed(
        parserId = "bank.generic.v1",
        kind = kind,
        confidence = ParseConfidence.HIGH,
        amount = amount,
        description = description,
        reference = "ABC12345",
        occurredAtMillis = postedAt,
        preview = "Pembayaran Rp 25.000 di KFC berhasil"
    )

    @Test
    fun `parsed notification becomes a pending confirmable candidate`() {
        val candidate = TransactionCandidateFactory.fromParsed(
            notification = notification(),
            capturedNotificationId = 7L,
            parsed = parsed(),
            suggestedWalletId = "bca",
            createdAtMillis = postedAt + 1000L
        )

        assertEquals(7L, candidate.capturedNotificationId)
        assertEquals("bca", candidate.sourceKey)
        assertEquals("Bank BCA", candidate.sourceLabel)
        assertEquals(CandidateKind.EXPENSE, candidate.kind)
        assertEquals(CandidateStatus.PENDING, candidate.status)
        assertEquals(ParseConfidence.HIGH, candidate.confidence)
        assertEquals(25_000L, candidate.amount)
        assertEquals("KFC", candidate.description)
        assertEquals("ABC12345", candidate.reference)
        assertEquals("bca", candidate.suggestedWalletId)
        assertEquals("bank.generic.v1", candidate.parserId)
        assertEquals(postedAt + 1000L, candidate.createdAtMillis)
        assertTrue(candidate.isConfirmable)
    }

    @Test
    fun `fingerprint matches the shared dedupe rule`() {
        val candidate = TransactionCandidateFactory.fromParsed(
            notification = notification(),
            capturedNotificationId = 7L,
            parsed = parsed(),
            suggestedWalletId = null,
            createdAtMillis = postedAt
        )

        val expected = CandidateFingerprint.compute(
            sourceKey = "bca",
            kind = CandidateKind.EXPENSE,
            amount = 25_000L,
            description = "KFC",
            reference = "ABC12345",
            occurredAtMillis = postedAt
        )
        assertEquals(expected, candidate.fingerprint)
    }

    @Test
    fun `same parsed transaction from a reposted notification shares a fingerprint`() {
        val first = TransactionCandidateFactory.fromParsed(
            notification = notification(signature = "sig-1"),
            capturedNotificationId = 7L,
            parsed = parsed(),
            suggestedWalletId = null,
            createdAtMillis = postedAt
        )
        val reposted = TransactionCandidateFactory.fromParsed(
            notification = notification(signature = "sig-2", postedAtMillis = postedAt + 60_000L),
            capturedNotificationId = 8L,
            parsed = parsed(),
            suggestedWalletId = null,
            createdAtMillis = postedAt + 60_000L
        )

        assertEquals(first.fingerprint, reposted.fingerprint)
    }

    @Test
    fun `transfer candidates are stored but not confirmable`() {
        val candidate = TransactionCandidateFactory.fromParsed(
            notification = notification(text = "Top up berhasil Rp 50.000"),
            capturedNotificationId = 9L,
            parsed = parsed(kind = CandidateKind.TRANSFER, amount = 50_000L, description = null),
            suggestedWalletId = "gopay",
            createdAtMillis = postedAt
        )

        assertEquals(CandidateKind.TRANSFER, candidate.kind)
        assertFalse(candidate.isConfirmable)
    }

    @Test
    fun `unknown direction candidates are stored but not confirmable`() {
        val candidate = TransactionCandidateFactory.fromParsed(
            notification = notification(text = "Transaksi berhasil Rp 25.000"),
            capturedNotificationId = 10L,
            parsed = parsed(kind = CandidateKind.UNKNOWN, description = null),
            suggestedWalletId = null,
            createdAtMillis = postedAt
        )

        assertEquals(CandidateKind.UNKNOWN, candidate.kind)
        assertFalse(candidate.isConfirmable)
    }

    @Test
    fun `unparsed notification becomes a dismiss-only unknown candidate`() {
        val candidate = TransactionCandidateFactory.fromUnparsed(
            notification = notification(text = "Pembayaran berhasil tanpa nominal"),
            capturedNotificationId = 11L,
            unparsed = NotificationParseResult.Unparsed(
                parserId = "bank.generic.v1",
                reason = UnparsedReason.NO_AMOUNT,
                preview = "Pembayaran berhasil tanpa nominal"
            ),
            createdAtMillis = postedAt
        )

        assertEquals(CandidateKind.UNKNOWN, candidate.kind)
        assertEquals(ParseConfidence.NONE, candidate.confidence)
        assertEquals(CandidateStatus.PENDING, candidate.status)
        assertNull(candidate.amount)
        assertNull(candidate.description)
        assertNull(candidate.reference)
        assertNull(candidate.suggestedWalletId)
        assertEquals(postedAt, candidate.occurredAtMillis)
        assertFalse(candidate.isConfirmable)
    }

    @Test
    fun `unparsed reposts inside the same window share a fingerprint`() {
        val unparsed = NotificationParseResult.Unparsed(
            parserId = "bank.generic.v1",
            reason = UnparsedReason.AMBIGUOUS_AMOUNT,
            preview = "Transaksi berhasil Rp 25.000 dan Rp 35.000"
        )
        val first = TransactionCandidateFactory.fromUnparsed(
            notification = notification(signature = "sig-a", postedAtMillis = postedAt),
            capturedNotificationId = 12L,
            unparsed = unparsed,
            createdAtMillis = postedAt
        )
        val second = TransactionCandidateFactory.fromUnparsed(
            notification = notification(signature = "sig-b", postedAtMillis = postedAt - 30_000L),
            capturedNotificationId = 13L,
            unparsed = unparsed,
            createdAtMillis = postedAt
        )

        assertEquals(first.fingerprint, second.fingerprint)
    }
}
