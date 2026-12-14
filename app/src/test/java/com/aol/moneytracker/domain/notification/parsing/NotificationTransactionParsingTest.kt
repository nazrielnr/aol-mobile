package com.aol.moneytracker.domain.notification.parsing

import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.CapturedNotification
import com.aol.moneytracker.domain.model.ParseConfidence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * End-to-end parser behaviour on recognisable Indonesian banking / e-wallet
 * notification wording.
 */
class NotificationTransactionParsingTest {

    private val postedAt = LocalDateTime.of(2025, 3, 12, 15, 0)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

    private fun notification(
        text: String,
        sourceKey: String = "bca",
        title: String? = null
    ): CapturedNotification = CapturedNotification(
        packageName = "com.example.bank",
        sourceKey = sourceKey,
        appLabel = "Bank Contoh",
        title = title,
        text = text,
        postedAtMillis = postedAt,
        capturedAtMillis = postedAt,
        contentSignature = "sig-" + text.hashCode()
    )

    private fun parsed(text: String, sourceKey: String = "bca"): NotificationParseResult.Parsed {
        val result = NotificationParserRegistry.parse(notification(text, sourceKey))
        assertTrue("Expected Parsed but was $result", result is NotificationParseResult.Parsed)
        return result as NotificationParseResult.Parsed
    }

    private fun unparsed(text: String): NotificationParseResult.Unparsed {
        val result = NotificationParserRegistry.parse(notification(text))
        assertTrue("Expected Unparsed but was $result", result is NotificationParseResult.Unparsed)
        return result as NotificationParseResult.Unparsed
    }

    private fun ignored(text: String): NotificationParseResult.Ignored {
        val result = NotificationParserRegistry.parse(notification(text))
        assertTrue("Expected Ignored but was $result", result is NotificationParseResult.Ignored)
        return result as NotificationParseResult.Ignored
    }

    @Test
    fun `parses expense with merchant and high confidence`() {
        val result = parsed("Pembayaran Rp 25.000 di KFC berhasil")

        assertEquals(CandidateKind.EXPENSE, result.kind)
        assertEquals(25_000L, result.amount)
        assertEquals("KFC", result.description)
        assertEquals(ParseConfidence.HIGH, result.confidence)
    }

    @Test
    fun `parses income from incoming transfer`() {
        val result = parsed("Dana masuk Rp 100.000 dari Budi")

        assertEquals(CandidateKind.INCOME, result.kind)
        assertEquals(100_000L, result.amount)
        assertEquals("Budi", result.description)
    }

    @Test
    fun `OVO source parses existing explicit incoming transfer wording as income`() {
        // Reuses the established parser fixture wording; no OVO-specific live
        // notification sample is present in this repository.
        val result = parsed("Dana masuk Rp 100.000 dari Budi", sourceKey = "ovo")

        assertEquals(CandidateKind.INCOME, result.kind)
        assertEquals(100_000L, result.amount)
        assertEquals("Budi", result.description)
        assertTrue(result.isConfirmable())
    }

    @Test
    fun `explicit incoming money evidence outranks a top up mention`() {
        val result = parsed("Top up berhasil. Dana masuk Rp 100.000 dari Budi", sourceKey = "ovo")

        assertEquals(CandidateKind.INCOME, result.kind)
        assertEquals(100_000L, result.amount)
        assertEquals("Budi", result.description)
    }

    @Test
    fun `parses verified OVO merchant top up notification as confirmable income`() {
        val result = parsed(
            "Top up sebesar Rp20.000 melalui merchant OVO telah berhasil",
            sourceKey = "ovo"
        )

        assertEquals(CandidateKind.INCOME, result.kind)
        assertEquals(20_000L, result.amount)
        assertEquals("ovo.v1", result.parserId)
        assertTrue(result.isConfirmable())
    }

    @Test
    fun `ordinary OVO top up without verified merchant wording stays transfer`() {
        val result = parsed("Top up berhasil Rp 50.000", sourceKey = "ovo")

        assertEquals(CandidateKind.TRANSFER, result.kind)
        assertFalse(result.isConfirmable())
    }

    @Test
    fun `parses refund and keeps the merchant`() {
        val result = parsed("Refund dari Tokopedia sebesar Rp 25.000")

        assertEquals(CandidateKind.REFUND, result.kind)
        assertEquals(25_000L, result.amount)
        assertEquals("Tokopedia", result.description)
    }

    @Test
    fun `classifies top up as transfer`() {
        val result = parsed("Top up berhasil Rp 50.000", sourceKey = "gopay")

        assertEquals(CandidateKind.TRANSFER, result.kind)
        assertEquals(50_000L, result.amount)
        assertFalse("Transfers need a destination wallet", result.isConfirmable())
    }

    @Test
    fun `expense amount is preferred over the remaining balance`() {
        val result = parsed("Pembayaran Rp 25.000 berhasil. Saldo Rp 75.000")

        assertEquals(25_000L, result.amount)
        assertEquals(CandidateKind.EXPENSE, result.kind)
    }

    @Test
    fun `extracts reference when the notification exposes one`() {
        val result = parsed("Pembayaran Rp 25.000 di KFC berhasil. Ref: ABC12345")

        assertEquals("ABC12345", result.reference)
    }

    @Test
    fun `extracts explicit numeric transaction date`() {
        val result = parsed("Pembayaran Rp 25.000 di KFC pada 12/03/2025 14:30")

        val expected = LocalDateTime.of(2025, 3, 12, 14, 30)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        assertEquals(expected, result.occurredAtMillis)
    }

    @Test
    fun `falls back to post time for implausible dates`() {
        val result = parsed("Pembayaran Rp 25.000 di KFC pada 01/01/1999")

        assertEquals(postedAt, result.occurredAtMillis)
    }

    @Test
    fun `bank confirmation without direction is a low confidence outflow`() {
        // Banks word incoming money as received; a bare "transaksi berhasil" is a debit.
        val result = parsed("Transaksi berhasil Rp 25.000")

        assertEquals(CandidateKind.EXPENSE, result.kind)
        assertEquals(ParseConfidence.LOW, result.confidence)
        assertTrue(result.isConfirmable())
    }

    @Test
    fun `amount without direction from an unknown source stays unknown`() {
        val result = NotificationParserRegistry.parse(notification("Transaksi berhasil Rp 25.000", sourceKey = "other"))
        assertTrue(result is NotificationParseResult.Parsed)
        result as NotificationParseResult.Parsed

        assertEquals(CandidateKind.UNKNOWN, result.kind)
        assertEquals(ParseConfidence.LOW, result.confidence)
        assertFalse(result.isConfirmable())
    }

    @Test
    fun `ignores otp notifications`() {
        val result = ignored("Kode OTP Anda 123456. Jangan bagikan kode ini kepada siapa pun.")

        assertEquals(IgnoreReason.ONE_TIME_PASSWORD, result.reason)
    }

    @Test
    fun `ignores security and login notifications`() {
        val result = ignored("Login baru terdeteksi di perangkat baru. Segera ganti PIN Anda.")

        assertEquals(IgnoreReason.SECURITY, result.reason)
    }

    @Test
    fun `ignores promotional notifications`() {
        val result = ignored("Promo spesial! Diskon 50% untuk transaksi pertamamu. Klik link sekarang.")

        assertEquals(IgnoreReason.PROMOTIONAL, result.reason)
    }

    @Test
    fun `still parses a real transaction that mentions cashback`() {
        val result = parsed("Pembayaran Rp 25.000 di KFC berhasil, cashback Rp 2.000")

        assertEquals(CandidateKind.EXPENSE, result.kind)
        assertEquals(25_000L, result.amount)
    }

    @Test
    fun `ignores promotional wording that mentions an amount`() {
        val result = ignored("Promo! Dapatkan cashback Rp 50.000 untuk pembayaran pertamamu.")

        assertEquals(IgnoreReason.PROMOTIONAL, result.reason)
    }

    @Test
    fun `ignores balance-only notifications`() {
        val result = ignored("Saldo Anda Rp 1.250.000")

        assertEquals(IgnoreReason.BALANCE_ONLY, result.reason)
    }

    @Test
    fun `ignores unrelated notifications`() {
        val result = ignored("Selamat ulang tahun! Semoga harimu menyenangkan.")

        assertEquals(IgnoreReason.NON_FINANCIAL, result.reason)
    }

    @Test
    fun `financial wording without an amount stays unparsed`() {
        val result = unparsed("Pembayaran berhasil tanpa nominal")

        assertEquals(UnparsedReason.NO_AMOUNT, result.reason)
    }

    @Test
    fun `dates are not mistaken for transaction amounts`() {
        val result = unparsed("Pembayaran berhasil pada 12/03/2025")

        assertEquals(UnparsedReason.NO_AMOUNT, result.reason)
    }

    @Test
    fun `balance-only amount is not used as a transaction amount`() {
        val result = unparsed("Pembayaran berhasil. Saldo Rp 75.000")

        assertEquals(UnparsedReason.NO_AMOUNT, result.reason)
    }

    @Test
    fun `several unrelated amounts stay ambiguous`() {
        val result = unparsed("Transaksi berhasil Rp 25.000 dan Rp 35.000")

        assertEquals(UnparsedReason.AMBIGUOUS_AMOUNT, result.reason)
    }

    @Test
    fun `empty notification is ignored`() {
        val result = NotificationParserRegistry.parse(
            CapturedNotification(
                packageName = "com.example.bank",
                sourceKey = "bca",
                postedAtMillis = postedAt,
                capturedAtMillis = postedAt,
                contentSignature = "sig-empty"
            )
        )

        assertTrue(result is NotificationParseResult.Ignored)
    }

    @Test
    fun `unknown allowlist source falls back to the generic parser`() {
        val result = parsed("Pembayaran Rp 10.000 di Warung berhasil", sourceKey = "some_new_bank")

        assertEquals("generic.v1", result.parserId)
        assertEquals(CandidateKind.EXPENSE, result.kind)
    }

    @Test
    fun `preview is bounded and keeps the captured wording`() {
        val longText = "Pembayaran Rp 25.000 di KFC berhasil. " + "x".repeat(400)
        val result = parsed(longText)

        assertNotNull(result.preview)
        assertTrue(result.preview.length <= 180)
        assertNull(result.reference)
    }

    private fun NotificationParseResult.Parsed.isConfirmable(): Boolean {
        return amount > 0L && (
            kind == CandidateKind.EXPENSE ||
                kind == CandidateKind.INCOME ||
                kind == CandidateKind.REFUND
            )
    }
}
