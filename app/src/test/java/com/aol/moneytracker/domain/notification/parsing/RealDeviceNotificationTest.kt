package com.aol.moneytracker.domain.notification.parsing

import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.CapturedNotification
import com.aol.moneytracker.domain.model.TransactionCandidate
import com.aol.moneytracker.domain.notification.NotificationSourceRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.TimeZone

/**
 * Wording copied from real KROM and GoPay notifications on a device: a
 * Rp10.000 top-up KROM -> GoPay and a Rp1.000 transfer GoPay -> KROM.
 */
class RealDeviceNotificationTest {

    // The phone these came from was on WIB, and the times in the texts are read in the phone's zone.
    private val machineZone = TimeZone.getDefault()

    @Before
    fun useDeviceZone() = TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jakarta"))

    @After
    fun restoreZone() = TimeZone.setDefault(machineZone)

    private val base = 1_797_251_373_000L

    private fun notification(pkg: String, title: String, text: String, at: Long): CapturedNotification {
        val source = NotificationSourceRegistry.find(pkg)
        return CapturedNotification(
            packageName = pkg,
            sourceKey = source?.key,
            appLabel = source?.displayName,
            title = title,
            text = text,
            bigText = text,
            postedAtMillis = at,
            capturedAtMillis = at,
            contentSignature = "sig-$at"
        )
    }

    private fun parse(n: CapturedNotification): NotificationParseResult.Parsed {
        val result = NotificationParserRegistry.parse(n)
        assertTrue("Expected Parsed but was $result", result is NotificationParseResult.Parsed)
        return result as NotificationParseResult.Parsed
    }

    private fun candidate(id: Long, n: CapturedNotification): TransactionCandidate {
        val parsed = parse(n)
        return TransactionCandidateFactory.fromParsed(
            notification = n,
            capturedNotificationId = id,
            parsed = parsed,
            suggestedWalletId = null,
            createdAtMillis = n.postedAtMillis
        ).copy(id = id)
    }

    private val gopayTopUp = notification(
        "com.gojek.gopay", "Top up berhasil", "Top up Rp10.000 via KROM udah masuk.", base + 196
    )
    private val gopayReceived = notification(
        "com.gojek.gopay", "GoPay", "Anda telah menerima Tabungan by Jago sebanyak Rp10.000.", base + 533
    )
    private val kromEWallet = notification(
        "com.krom.android",
        "Transaksi Berhasil",
        "Transaksi E-Wallet pada 14-12-2026 19:29 (WIB) sebesar Rp10.000 telah berhasil. " +
            "Jika tidak melakukan transaksi ini silakan hubungi 021-5099-6920.",
        base + 6_200
    )
    private val gopaySent = notification(
        "com.gojek.gopay", "Transfer berhasil", "Rp1.000 udah dikirim ke KROM NAZRIEL NUR RIFKY.", base + 105_496
    )
    private val kromReceived = notification(
        "com.krom.android",
        "Dana Diterima",
        "Tabungan Utama baru saja menerima dana sebesar Rp1.000 dari DOMPET ANAK BANGSA.",
        base + 106_978
    )

    @Test
    fun `packages seen on the device are allowlisted`() {
        listOf(
            "com.krom.android",
            "com.gojek.gopay",
            "com.jago.digitalBanking",
            "com.bcadigital.blu",
            "id.bni.wondr",
            "id.co.bankbkemobile.digitalbank",
            "com.shopee.id",
            "com.shopeepay.id"
        ).forEach { assertTrue(it, NotificationSourceRegistry.isSupported(it)) }
    }

    @Test
    fun `each notification gets the right direction`() {
        assertEquals(CandidateKind.TRANSFER, parse(gopayTopUp).kind)
        assertEquals(CandidateKind.INCOME, parse(gopayReceived).kind)
        assertEquals(CandidateKind.EXPENSE, parse(kromEWallet).kind)
        assertEquals(CandidateKind.EXPENSE, parse(gopaySent).kind)
        assertEquals(CandidateKind.INCOME, parse(kromReceived).kind)
    }

    @Test
    fun `second GoPay notification of the same top-up is a duplicate`() {
        val topUp = candidate(1, gopayTopUp)
        val received = candidate(2, gopayReceived)
        val decision = CandidateReconciler.reconcile(received, listOf(topUp))
        assertEquals(CandidateReconciler.Decision.DuplicateOf(1, null), decision)
    }

    @Test
    fun `KROM debit pairs with the GoPay top-up as an own-account transfer`() {
        val topUp = candidate(1, gopayTopUp)
        val krom = candidate(3, kromEWallet)
        assertEquals(
            CandidateReconciler.Decision.InternalTransfer(1),
            CandidateReconciler.reconcile(krom, listOf(topUp))
        )
    }

    @Test
    fun `GoPay send and KROM receive pair as an own-account transfer`() {
        val sent = candidate(4, gopaySent)
        val received = candidate(5, kromReceived)
        assertEquals(
            CandidateReconciler.Decision.InternalTransfer(4),
            CandidateReconciler.reconcile(received, listOf(sent))
        )
    }

    @Test
    fun `different amounts or far apart events stay independent`() {
        val sent = candidate(4, gopaySent)
        val laterIncome = candidate(6, kromReceived).copy(occurredAtMillis = sent.occurredAtMillis + 60 * 60 * 1000L)
        assertEquals(
            CandidateReconciler.Decision.Independent,
            CandidateReconciler.reconcile(laterIncome, listOf(sent))
        )
        val otherAmount = candidate(7, kromReceived).copy(amount = 2_000L)
        assertEquals(
            CandidateReconciler.Decision.Independent,
            CandidateReconciler.reconcile(otherAmount, listOf(sent))
        )
    }

    @Test
    fun `two expenses in different apps are not a transfer`() {
        val sent = candidate(4, gopaySent)
        val kromSpend = candidate(8, kromEWallet).copy(amount = 1_000L, occurredAtMillis = sent.occurredAtMillis)
        assertEquals(
            CandidateReconciler.Decision.Independent,
            CandidateReconciler.reconcile(kromSpend, listOf(sent))
        )
    }

    @Test
    fun `old and new banking apps map to the same bank`() {
        assertEquals("bca", NotificationSourceRegistry.find("com.bca")?.key)
        assertEquals("bca", NotificationSourceRegistry.find("com.bca.mybca.omni.android")?.key)
        assertEquals("bni", NotificationSourceRegistry.find("src.com.bni")?.key)
        assertEquals("bni", NotificationSourceRegistry.find("id.bni.wondr")?.key)
        assertEquals("mandiri", NotificationSourceRegistry.find("id.bmri.livin")?.key)
        assertEquals("bri", NotificationSourceRegistry.find("id.co.bri.brimo")?.key)
    }

    @Test
    fun `Shopee and ShopeePay are separate sources`() {
        assertEquals("shopee", NotificationSourceRegistry.find("com.shopee.id")?.key)
        assertEquals("shopeepay", NotificationSourceRegistry.find("com.shopeepay.id")?.key)
    }

    @Test
    fun `Shopee order paid with ShopeePay is one payment, not two`() {
        val shopeePay = candidate(
            10,
            notification("com.shopeepay.id", "Pembayaran Berhasil", "Pembayaran Rp45.000 ke Shopee berhasil.", base)
        )
        val shopee = candidate(
            11,
            notification("com.shopee.id", "Pembayaran Berhasil", "Pembayaran sebesar Rp45.000 untuk pesananmu berhasil.", base + 3_000)
        )
        assertEquals(CandidateKind.EXPENSE, shopeePay.kind)
        assertEquals(CandidateKind.EXPENSE, shopee.kind)
        assertEquals(
            CandidateReconciler.Decision.DuplicateOf(10, null),
            CandidateReconciler.reconcile(shopee, listOf(shopeePay))
        )
    }

    @Test
    fun `outflow side of a paired transfer`() {
        // GoPay "dikirim ke KROM" (EXPENSE) is the leg where money left.
        assertTrue(CandidateReconciler.isOutflowSide(CandidateKind.EXPENSE, CandidateKind.INCOME))
        // KROM debit paired with a GoPay top-up: the top-up is the arriving leg.
        assertTrue(CandidateReconciler.isOutflowSide(CandidateKind.EXPENSE, CandidateKind.TRANSFER))
        assertTrue(!CandidateReconciler.isOutflowSide(CandidateKind.TRANSFER, CandidateKind.EXPENSE))
        assertTrue(!CandidateReconciler.isOutflowSide(CandidateKind.INCOME, CandidateKind.EXPENSE))
    }

    @Test
    fun `English ShopeePay top-up ignores the balance amount`() {
        val n = notification(
            "com.shopeepay.id",
            "Top-up Completed",
            "Your Top up request of Rp10.000 is successful and your current balance is Rp28.413.",
            base
        )
        val parsed = parse(n)
        assertEquals(10_000L, parsed.amount)
        assertEquals(CandidateKind.TRANSFER, parsed.kind)
    }

    @Test
    fun `GoPay to ShopeePay with a Rp1000 admin fee pairs as a transfer`() {
        val topUp = candidate(
            20,
            notification(
                "com.shopeepay.id",
                "Top-up Completed",
                "Your Top up request of Rp10.000 is successful and your current balance is Rp28.413.",
                base
            )
        )
        val sent = candidate(
            21,
            notification("com.gojek.gopay", "Transfer berhasil", "Rp11.000 udah dikirim ke SHOPEEPAY SHOPEEPAYPXXXXXX7.", base + 19_000)
        )
        assertEquals(
            CandidateReconciler.Decision.InternalTransfer(20),
            CandidateReconciler.reconcile(sent, listOf(topUp))
        )
    }

    @Test
    fun `fee gap without naming the other institution is not paired`() {
        val income = candidate(22, kromReceived).copy(amount = 10_000L, description = "BUDI")
        val sent = candidate(23, gopaySent).copy(amount = 11_000L, description = "WARUNG", occurredAtMillis = income.occurredAtMillis)
        assertEquals(
            CandidateReconciler.Decision.Independent,
            CandidateReconciler.reconcile(sent, listOf(income))
        )
    }

    @Test
    fun `top-up via BCA names BCA as the source`() {
        val topUp = candidate(
            24,
            notification("com.gojek.gopay", "Top up berhasil", "Top up Rp10.000 via BCA Automatic deposit mobile udah masuk.", base)
        )
        assertEquals("bca", CandidateReconciler.counterpartySource(topUp)?.key)
    }

    @Test
    fun `counterparty names hint at the user's other institution`() {
        assertEquals("Krom Bank", CandidateReconciler.counterpartyInstitution(candidate(4, gopaySent)))
        assertEquals("GoPay", CandidateReconciler.counterpartyInstitution(candidate(5, kromReceived)))
        assertNull(
            CandidateReconciler.counterpartyInstitution(
                candidate(4, gopaySent).copy(description = "Warung Bu Sri")
            )
        )
    }
}
