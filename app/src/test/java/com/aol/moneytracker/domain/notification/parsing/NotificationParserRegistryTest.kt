package com.aol.moneytracker.domain.notification.parsing

import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.CapturedNotification
import com.aol.moneytracker.domain.notification.NotificationSourceRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationParserRegistryTest {

    private fun notification(text: String, sourceKey: String?): CapturedNotification =
        CapturedNotification(
            packageName = "com.example.bank",
            sourceKey = sourceKey,
            text = text,
            postedAtMillis = 1_700_000_000_000L,
            capturedAtMillis = 1_700_000_000_000L,
            contentSignature = "sig-" + text.hashCode()
        )

    @Test
    fun `bank sources resolve to the bank parser`() {
        listOf("bca", "mandiri", "bri", "bni", "bsi", "cimb", "permata", "jago", "seabank", "jenius")
            .forEach { key ->
                assertEquals(key, "bank.generic.v1", NotificationParserRegistry.forSource(key).id)
            }
    }

    @Test
    fun `e-wallet sources resolve to the e-wallet parser`() {
        listOf("gopay", "dana", "shopeepay", "linkaja", "astrapay")
            .forEach { key ->
                assertEquals(key, "ewallet.generic.v1", NotificationParserRegistry.forSource(key).id)
            }
    }

    @Test
    fun `OVO resolves to its evidence-specific parser`() {
        assertEquals("ovo.v1", NotificationParserRegistry.forSource("ovo").id)
    }

    @Test
    fun `flip resolves to its own parser`() {
        assertEquals("flip.v1", NotificationParserRegistry.forSource("flip").id)
    }

    @Test
    fun `every allowlisted source resolves to a real parser`() {
        NotificationSourceRegistry.all.forEach { source ->
            val parser = NotificationParserRegistry.forSource(source.key)
            assertTrue(
                "Source ${source.key} fell back to the generic parser",
                source.key in parser.supportedSourceKeys
            )
        }
    }

    @Test
    fun `null and blank sources fall back safely`() {
        assertSame(
            NotificationParserRegistry.forSource(null),
            NotificationParserRegistry.forSource("   ")
        )
        assertEquals("generic.v1", NotificationParserRegistry.forSource(null).id)
    }

    @Test
    fun `unknown source falls back to the generic parser`() {
        assertEquals("generic.v1", NotificationParserRegistry.forSource("future_bank").id)
    }

    @Test
    fun `source keys are matched case-insensitively`() {
        assertEquals(
            NotificationParserRegistry.forSource("bca"),
            NotificationParserRegistry.forSource("  BCA ")
        )
    }

    @Test
    fun `bank profile recognises setoran as income`() {
        val result = NotificationParserRegistry.parse(notification("Setoran Rp 500.000 diterima", "bca"))

        assertTrue(result is NotificationParseResult.Parsed)
        assertEquals(CandidateKind.INCOME, (result as NotificationParseResult.Parsed).kind)
    }

    @Test
    fun `e-wallet profile recognises kamu bayar as expense`() {
        val result = NotificationParserRegistry.parse(notification("Kamu bayar Rp 15.000 ke Warung", "dana"))

        assertTrue(result is NotificationParseResult.Parsed)
        val parsed = result as NotificationParseResult.Parsed
        assertEquals(CandidateKind.EXPENSE, parsed.kind)
        assertEquals(15_000L, parsed.amount)
    }

    @Test
    fun `flip profile recognises outbound send as expense`() {
        val result = NotificationParserRegistry.parse(
            notification("Dana telah dikirim Rp 200.000 ke Budi", "flip")
        )

        assertTrue(result is NotificationParseResult.Parsed)
        assertEquals(CandidateKind.EXPENSE, (result as NotificationParseResult.Parsed).kind)
    }

    @Test
    fun `flip profile recognises received funds as income`() {
        val result = NotificationParserRegistry.parse(
            notification("Dana diterima Rp 200.000 dari Budi", "flip")
        )

        assertTrue(result is NotificationParseResult.Parsed)
        assertEquals(CandidateKind.INCOME, (result as NotificationParseResult.Parsed).kind)
    }
}
