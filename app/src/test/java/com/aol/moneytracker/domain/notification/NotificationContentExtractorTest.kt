package com.aol.moneytracker.domain.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationContentExtractorTest {

    private val source = NotificationSource(
        key = "bca",
        displayName = "Bank BCA",
        packageNames = setOf("com.bca")
    )

    private fun input(
        title: String? = "Transaksi Berhasil",
        text: String? = "Pembayaran Rp 25.000 di Merchant",
        bigText: String? = null,
        subText: String? = null,
        postedAtMillis: Long = 1_700_000_000_000L,
        notificationKey: String? = "0|com.bca|1|null|10001"
    ) = NotificationCaptureInput(
        packageName = "com.bca",
        title = title,
        text = text,
        bigText = bigText,
        subText = subText,
        notificationCategory = "msg",
        channelId = "transactions",
        postedAtMillis = postedAtMillis,
        notificationKey = notificationKey
    )

    @Test
    fun `creates a draft with normalised text fields`() {
        val draft = NotificationContentExtractor.createDraft(
            input = input(
                title = "  Transaksi   Berhasil ",
                text = "\nPembayaran\tRp 25.000  di Merchant\n",
                bigText = "  Detail   transaksi  ",
                subText = " BCA "
            ),
            source = source,
            capturedAtMillis = 1_700_000_000_500L
        )

        assertNotNull(draft)
        val created = draft!!
        assertEquals("com.bca", created.packageName)
        assertEquals("bca", created.sourceKey)
        assertEquals("Bank BCA", created.appLabel)
        assertEquals("Transaksi Berhasil", created.title)
        assertEquals("Pembayaran Rp 25.000 di Merchant", created.text)
        assertEquals("Detail transaksi", created.bigText)
        assertEquals("BCA", created.subText)
        assertEquals(1_700_000_000_000L, created.postedAtMillis)
        assertEquals(1_700_000_000_500L, created.capturedAtMillis)
    }

    @Test
    fun `drops notifications without any usable text`() {
        val draft = NotificationContentExtractor.createDraft(
            input = input(title = "   ", text = null, bigText = "\n", subText = ""),
            source = source,
            capturedAtMillis = 1L
        )

        assertNull(draft)
    }

    @Test
    fun `truncates oversized fields`() {
        val longText = "x".repeat(NotificationContentExtractor.MAX_FIELD_LENGTH + 250)

        val draft = NotificationContentExtractor.createDraft(
            input = input(title = longText),
            source = source,
            capturedAtMillis = 1L
        )

        assertNotNull(draft)
        assertEquals(
            NotificationContentExtractor.MAX_FIELD_LENGTH,
            draft!!.title?.length
        )    }

    @Test
    fun `uses capture time when post time is missing`() {
        val draft = NotificationContentExtractor.createDraft(
            input = input(postedAtMillis = 0L),
            source = source,
            capturedAtMillis = 123_456L
        )

        assertEquals(123_456L, draft?.postedAtMillis)
    }

    @Test
    fun `signature is stable for identical content`() {
        val first = NotificationContentExtractor.createDraft(input(), source, 1L)
        val second = NotificationContentExtractor.createDraft(input(), source, 99L)

        assertEquals(first?.contentSignature, second?.contentSignature)
    }

    @Test
    fun `signature changes when normalised content changes`() {
        val first = NotificationContentExtractor.createDraft(input(text = "Pembayaran Rp 25.000"), source, 1L)
        val second = NotificationContentExtractor.createDraft(input(text = "Pembayaran Rp 35.000"), source, 1L)

        assertNotEquals(first?.contentSignature, second?.contentSignature)
    }

    @Test
    fun `keyless notifications are separated by post time`() {
        val first = NotificationContentExtractor.buildContentSignature(
            packageName = "com.bca",
            notificationKey = null,
            postedAtMillis = 1_000L,
            title = "Transfer",
            text = "Rp 10.000",
            bigText = null,
            subText = null
        )
        val second = NotificationContentExtractor.buildContentSignature(
            packageName = "com.bca",
            notificationKey = null,
            postedAtMillis = 2_000L,
            title = "Transfer",
            text = "Rp 10.000",
            bigText = null,
            subText = null
        )

        assertNotEquals(first, second)
    }

    @Test
    fun `keyed notifications ignore post time for duplicate suppression`() {
        val first = NotificationContentExtractor.buildContentSignature(
            packageName = "com.bca",
            notificationKey = "same-key",
            postedAtMillis = 1_000L,
            title = "Transfer",
            text = "Rp 10.000",
            bigText = null,
            subText = null
        )
        val second = NotificationContentExtractor.buildContentSignature(
            packageName = "com.bca",
            notificationKey = "same-key",
            postedAtMillis = 9_999L,
            title = "Transfer",
            text = "Rp 10.000",
            bigText = null,
            subText = null
        )

        assertEquals(first, second)
    }
}
