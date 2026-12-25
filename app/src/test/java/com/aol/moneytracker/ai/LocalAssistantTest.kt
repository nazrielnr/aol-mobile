package com.aol.moneytracker.ai

import com.aol.moneytracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAssistantTest {

    private val data = FinanceSnapshot(
        wallets = listOf(
            AiWallet("bca", "bca", "Bank BCA", "Rekening Utama", 1_000_000),
            AiWallet("bni", "bni", "Bank BNI", "Tabungan", 500_000),
            AiWallet("gopay", "gopay", "GoPay", "Kebutuhan Harian", 100_000),
            AiWallet("cash", "cash", "Dompet Tunai", "Pegangan Harian", 50_000)
        ),
        transactions = emptyList()
    )

    @Test
    fun `two dishes bought together become one food transaction with items`() {
        val drafts = LocalAssistant.parseTransactions("habis makan nasi padang 10.000 dan es teh 5.000", data)
        assertEquals(1, drafts.size)
        val d = drafts.single()
        assertEquals(15_000L, d.amount)
        assertEquals("food", d.categoryId)
        assertEquals(TransactionType.EXPENSE, d.type)
        assertEquals(listOf("Nasi padang", "Es teh"), d.items.map { it.name })
        assertEquals("Nasi padang & es teh", d.title)
        assertEquals("bca", d.walletId)
    }

    @Test
    fun `a named bank becomes the wallet`() {
        val d = LocalAssistant.parseTransactions("beli bensin 20 ribu pakai BNI", data).single()
        assertEquals(20_000L, d.amount)
        assertEquals("transport", d.categoryId)
        assertEquals("bni", d.walletId)
        assertEquals("Bensin", d.title)
    }

    @Test
    fun `transfer between own wallets`() {
        val d = LocalAssistant.parseTransactions("transfer BCA ke BNI 250 ribu", data).single()
        assertTrue(d.isTransfer)
        assertEquals("bca", d.walletId)
        assertEquals("bni", d.toWalletId)
        assertEquals(250_000L, d.amount)
    }

    @Test
    fun `transfer with dari and ke in any order`() {
        val d = LocalAssistant.parseTransactions("kirim 1,5 juta ke gopay dari bni", data).single()
        assertTrue(d.isTransfer)
        assertEquals("bni", d.walletId)
        assertEquals("gopay", d.toWalletId)
        assertEquals(1_500_000L, d.amount)
    }

    @Test
    fun `spoken numbers are read`() {
        assertEquals("25000 buat parkir", LocalAssistant.wordsToDigits("dua puluh lima ribu buat parkir"))
        assertEquals("1500000", LocalAssistant.wordsToDigits("satu setengah juta"))
        assertEquals("15000", LocalAssistant.wordsToDigits("lima belas ribu"))
        assertEquals("1100000", LocalAssistant.wordsToDigits("sejuta seratus ribu"))
    }

    @Test
    fun `different kinds of spending become separate transactions`() {
        val drafts = LocalAssistant.parseTransactions("bayar listrik 200rb terus beli kopi 25rb", data)
        assertEquals(2, drafts.size)
        assertEquals("bills", drafts[0].categoryId)
        assertEquals(200_000L, drafts[0].amount)
        assertEquals("food", drafts[1].categoryId)
        assertEquals(25_000L, drafts[1].amount)
    }

    @Test
    fun `income is recognised`() {
        val d = LocalAssistant.parseTransactions("gajian 5 juta masuk ke BCA", data).single()
        assertEquals(TransactionType.INCOME, d.type)
        assertEquals("salary", d.categoryId)
        assertEquals(5_000_000L, d.amount)
    }

    @Test
    fun `a question has no transaction`() {
        assertTrue(LocalAssistant.parseTransactions("pengeluaranku bulan ini berapa", data).isEmpty())
    }

    @Test
    fun `receipt rows give merchant items and total`() {
        val ocr = """
            KOPI KENANGAN
            Jl. Thamrin No.1
            14/12/2026 10:21
            Kenangan Mantan L | 29.000
            Croissant Butter | 25.000
            Subtotal | 54.000
            Total | 54.000
            QRIS GoPay | 54.000
        """.trimIndent()
        val d = ReceiptParser.parse(ocr, data)!!
        assertEquals("Kopi Kenangan", d.title)
        assertEquals(54_000L, d.amount)
        assertEquals(listOf("Kenangan mantan l", "Croissant butter"), d.items.map { it.name })
        assertEquals("food", d.categoryId)
        assertEquals("gopay", d.walletId)
    }

    @Test
    fun `receipt date keeps the printed time`() {
        val ocr = """
            WARUNG BU SRI
            03/02/2025 18:45
            Nasi goreng | 20.000
            Total | 20.000
        """.trimIndent()
        val d = ReceiptParser.parse(ocr, data)!!
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = d.dateMillis }
        assertEquals(2025, cal.get(java.util.Calendar.YEAR))
        assertEquals(java.util.Calendar.FEBRUARY, cal.get(java.util.Calendar.MONTH))
        assertEquals(3, cal.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(18, cal.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(45, cal.get(java.util.Calendar.MINUTE))
    }

    @Test
    fun `buying a gift is spending`() {
        val d = LocalAssistant.parseTransactions("beli hadiah ulang tahun 100 ribu", data).single()
        assertEquals(TransactionType.EXPENSE, d.type)
        assertEquals(100_000L, d.amount)
    }

    @Test
    fun `receiving a gift or cashback is still income`() {
        listOf("dapat hadiah 100 ribu", "cashback 5 ribu", "dapat cashback bayar gopay 5 ribu").forEach { said ->
            assertEquals(said, TransactionType.INCOME, LocalAssistant.parseTransactions(said, data).single().type)
        }
    }

    @Test
    fun `money coming back from spending is income`() {
        listOf(
            "refund belanja tokopedia 50 ribu", "cashback bayar gopay 5 ribu", "bonus belanja 25 ribu", "belanja dapat cashback 5 ribu"
        ).forEach { said ->
            assertEquals(said, TransactionType.INCOME, LocalAssistant.parseTransactions(said, data).single().type)
        }
    }

    @Test
    fun `a total that only mentions a discount is the amount paid`() {
        listOf("Total (Diskon 10%)", "Total termasuk diskon", "Total stlh diskon", "Setelah diskon total").forEach { row ->
            val ocr = "TOKO MAJU\nBeras | 60.000\nSubtotal | 60.000\n$row | 54.000\nTunai | 60.000"
            assertEquals(row, 54_000L, ReceiptParser.parse(ocr, data)!!.amount)
        }
    }

    @Test
    fun `a row that adds up the discount or the change is not the amount paid`() {
        listOf("Total Diskon", "Jumlah Potongan", "Total Anda Hemat", "Diskon Total", "Total Kembalian").forEach { row ->
            val ocr = "TOKO MAJU\nBeras | 60.000\nTotal | 55.000\nTunai | 60.000\n$row | 5.000"
            assertEquals(row, 55_000L, ReceiptParser.parse(ocr, data)!!.amount)
        }
    }

    @Test
    fun `a total discount below the total is not the amount paid`() {
        val ocr = """
            TOKO MAJU
            Beras | 60.000
            Total | 55.000
            Tunai | 60.000
            Total Diskon | 5.000
        """.trimIndent()
        assertEquals(55_000L, ReceiptParser.parse(ocr, data)!!.amount)
    }

    @Test
    fun `the total after discount is the amount paid`() {
        val ocr = """
            TOKO MAJU
            Beras | 60.000
            Total | 60.000
            Total setelah diskon | 55.000
        """.trimIndent()
        assertEquals(55_000L, ReceiptParser.parse(ocr, data)!!.amount)
    }
}
