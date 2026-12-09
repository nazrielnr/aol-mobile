package com.aol.moneytracker.domain.notification.parsing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationAmountParserTest {

    @Test
    fun `parses rupiah with dot thousand separators`() {
        val result = NotificationAmountParser.extract("Pembayaran sebesar Rp 25.000 berhasil")
        assertEquals(AmountParseStatus.FOUND, result.status)
        assertEquals(25_000L, result.amount)
    }

    @Test
    fun `parses compact and dotted currency prefixes`() {
        assertEquals(1_250_000L, NotificationAmountParser.extract("Nominal: Rp1.250.000").amount)
        assertEquals(25_000L, NotificationAmountParser.extract("Total Rp. 25000").amount)
        assertEquals(2_500_000L, NotificationAmountParser.extract("IDR 2.500.000 diterima").amount)
    }

    @Test
    fun `drops decimal cents`() {
        val result = NotificationAmountParser.extract("Pembayaran Rp 25.000,00 berhasil")
        assertEquals(25_000L, result.amount)
    }

    @Test
    fun `ignores balance-only amount`() {
        assertEquals(
            AmountParseStatus.MISSING,
            NotificationAmountParser.extract("Saldo Anda Rp 1.250.000").status
        )
        assertEquals(
            AmountParseStatus.MISSING,
            NotificationAmountParser.extract("Sisa saldo: Rp 75.000").status
        )
    }

    @Test
    fun `prefers transaction amount over balance`() {
        val result = NotificationAmountParser.extract(
            "Pembayaran Rp 25.000 berhasil. Saldo Rp 75.000"
        )
        assertEquals(25_000L, result.amount)
    }

    @Test
    fun `uses the labelled amount when several remain`() {
        val result = NotificationAmountParser.extract(
            "Nominal Rp 50.000 dengan biaya Rp 2.500"
        )
        assertEquals(50_000L, result.amount)
    }

    @Test
    fun `flags unrelated amounts as ambiguous`() {
        val result = NotificationAmountParser.extract("Transaksi Rp 25.000 dan Rp 35.000")
        assertEquals(AmountParseStatus.AMBIGUOUS, result.status)
        assertNull(result.amount)
    }

    @Test
    fun `accepts repeated equal amounts`() {
        val result = NotificationAmountParser.extract(
            "Pembayaran Rp 25.000, total Rp 25.000"
        )
        assertEquals(25_000L, result.amount)
    }

    @Test
    fun `returns missing for blank or absent text`() {
        assertEquals(AmountParseStatus.MISSING, NotificationAmountParser.extract(null).status)
        assertEquals(AmountParseStatus.MISSING, NotificationAmountParser.extract("").status)
        assertEquals(
            AmountParseStatus.MISSING,
            NotificationAmountParser.extract("Pembayaran berhasil tanpa nominal").status
        )
    }

    @Test
    fun `rejects zero and implausible amounts`() {
        assertEquals(
            AmountParseStatus.MISSING,
            NotificationAmountParser.extract("Pembayaran Rp 0").status
        )
        assertEquals(
            AmountParseStatus.MISSING,
            NotificationAmountParser.extract("Pembayaran Rp 9.999.999.999.999").status
        )
    }

    @Test
    fun `normalises numeric formats`() {
        assertEquals(1_250_000L, NotificationAmountParser.parseNumeric("1.250.000"))
        assertEquals(25_000L, NotificationAmountParser.parseNumeric("25.000,75"))
        assertEquals(25_000L, NotificationAmountParser.parseNumeric("25,000"))
        assertEquals(25_000L, NotificationAmountParser.parseNumeric("25000"))
        assertNull(NotificationAmountParser.parseNumeric("abc"))
    }
}
