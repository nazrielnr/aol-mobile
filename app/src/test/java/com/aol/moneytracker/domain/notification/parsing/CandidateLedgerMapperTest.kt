package com.aol.moneytracker.domain.notification.parsing

import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.CandidateStatus
import com.aol.moneytracker.domain.model.ParseConfidence
import com.aol.moneytracker.domain.model.TransactionCandidate
import com.aol.moneytracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CandidateLedgerMapperTest {

    private fun candidate(
        kind: CandidateKind = CandidateKind.EXPENSE,
        amount: Long? = 25_000L,
        description: String? = "KFC",
        reference: String? = "REF12345",
        status: CandidateStatus = CandidateStatus.PENDING
    ): TransactionCandidate = TransactionCandidate(
        id = 1L,
        capturedNotificationId = 10L,
        sourceKey = "bca",
        sourceLabel = "Bank BCA",
        kind = kind,
        status = status,
        confidence = ParseConfidence.HIGH,
        amount = amount,
        description = description,
        reference = reference,
        occurredAtMillis = 1_700_000_000_000L,
        fingerprint = "fingerprint",
        createdAtMillis = 1_700_000_000_000L
    )

    @Test
    fun `expense candidate becomes an expense ledger row`() {
        val transaction = CandidateLedgerMapper.build(
            candidate = candidate(),
            walletId = "bca",
            categoryId = "",
            categoryName = ""
        )

        assertNotNull(transaction)
        assertEquals(TransactionType.EXPENSE, transaction!!.type)
        assertEquals("food", transaction.categoryId)
        assertEquals("Makanan & Minuman", transaction.categoryName)
        assertEquals(25_000L, transaction.amount)
        assertEquals("KFC", transaction.title)
        assertEquals("bca", transaction.walletId)
        assertNull(transaction.toWalletId)
        assertTrue(transaction.note.contains("Ref: REF12345"))
    }

    @Test
    fun `income candidate becomes an income ledger row`() {
        val transaction = CandidateLedgerMapper.build(
            candidate = candidate(kind = CandidateKind.INCOME, description = "Gaji bulanan"),
            walletId = "bca",
            categoryId = "",
            categoryName = ""
        )

        assertNotNull(transaction)
        assertEquals(TransactionType.INCOME, transaction!!.type)
        assertEquals("salary", transaction.categoryId)
    }

    @Test
    fun `refund is recorded as income`() {
        val transaction = CandidateLedgerMapper.build(
            candidate = candidate(kind = CandidateKind.REFUND, description = "Tokopedia"),
            walletId = "bca",
            categoryId = "",
            categoryName = ""
        )

        assertNotNull(transaction)
        assertEquals(TransactionType.INCOME, transaction!!.type)
        assertEquals("other_income", transaction.categoryId)
    }

    @Test
    fun `unknown and transfer candidates cannot become ledger rows`() {
        assertNull(
            CandidateLedgerMapper.build(
                candidate = candidate(kind = CandidateKind.UNKNOWN, description = null),
                walletId = "bca",
                categoryId = "",
                categoryName = ""
            )
        )
        assertNull(
            CandidateLedgerMapper.build(
                candidate = candidate(kind = CandidateKind.TRANSFER),
                walletId = "bca",
                categoryId = "",
                categoryName = ""
            )
        )
    }

    @Test
    fun `amount must be present and positive`() {
        assertNull(
            CandidateLedgerMapper.build(
                candidate = candidate(amount = null),
                walletId = "bca",
                categoryId = "",
                categoryName = ""
            )
        )
        assertNull(
            CandidateLedgerMapper.build(
                candidate = candidate(amount = 0L),
                walletId = "bca",
                categoryId = "",
                categoryName = ""
            )
        )
    }

    @Test
    fun `wallet is required`() {
        assertNull(
            CandidateLedgerMapper.build(
                candidate = candidate(),
                walletId = "   ",
                categoryId = "",
                categoryName = ""
            )
        )
    }

    @Test
    fun `transfer category is rejected even for an expense candidate`() {
        assertNull(
            CandidateLedgerMapper.build(
                candidate = candidate(),
                walletId = "bca",
                categoryId = "transfer",
                categoryName = "Transfer"
            )
        )
    }

    @Test
    fun `already decided candidates are rejected`() {
        assertNull(
            CandidateLedgerMapper.build(
                candidate = candidate(status = CandidateStatus.REJECTED),
                walletId = "bca",
                categoryId = "",
                categoryName = ""
            )
        )
    }

    @Test
    fun `explicit category and title override the suggestion`() {
        val transaction = CandidateLedgerMapper.build(
            candidate = candidate(),
            walletId = "bca",
            categoryId = "shopping",
            categoryName = "Belanja",
            title = "Makan siang",
            note = "Catatan pengguna"
        )

        assertNotNull(transaction)
        assertEquals("shopping", transaction!!.categoryId)
        assertEquals("Belanja", transaction.categoryName)
        assertEquals("Makan siang", transaction.title)
        assertEquals("Catatan pengguna", transaction.note)
    }

    @Test
    fun `title falls back to source label when no description exists`() {
        val transaction = CandidateLedgerMapper.build(
            candidate = candidate(description = null, reference = null),
            walletId = "bca",
            categoryId = "",
            categoryName = ""
        )

        assertNotNull(transaction)
        assertEquals("Bank BCA", transaction!!.title)
        assertTrue(transaction.note.startsWith("Dari notifikasi"))
    }

    @Test
    fun `expense category heuristics cover common wording`() {
        assertEquals("food", CandidateLedgerMapper.suggestedCategoryId(CandidateKind.EXPENSE, "Kopi Kenangan"))
        assertEquals("transport", CandidateLedgerMapper.suggestedCategoryId(CandidateKind.EXPENSE, "Bensin Pertamina"))
        assertEquals("bills", CandidateLedgerMapper.suggestedCategoryId(CandidateKind.EXPENSE, "Token listrik"))
        assertEquals("shopping", CandidateLedgerMapper.suggestedCategoryId(CandidateKind.EXPENSE, "Belanja di Shopee"))
        assertEquals("health", CandidateLedgerMapper.suggestedCategoryId(CandidateKind.EXPENSE, "Apotek Kimia Farma"))
        assertEquals("education", CandidateLedgerMapper.suggestedCategoryId(CandidateKind.EXPENSE, "Kursus Udemy"))
        assertEquals("entertainment", CandidateLedgerMapper.suggestedCategoryId(CandidateKind.EXPENSE, "Netflix"))
        assertEquals("other_expense", CandidateLedgerMapper.suggestedCategoryId(CandidateKind.EXPENSE, null))
    }

    @Test
    fun `income category heuristics cover common wording`() {
        assertEquals("salary", CandidateLedgerMapper.suggestedCategoryId(CandidateKind.INCOME, "Gaji bulan Maret"))
        assertEquals("bonus", CandidateLedgerMapper.suggestedCategoryId(CandidateKind.INCOME, "THR perusahaan"))
        assertEquals("investment", CandidateLedgerMapper.suggestedCategoryId(CandidateKind.INCOME, "Bunga tabungan"))
        assertEquals("freelance", CandidateLedgerMapper.suggestedCategoryId(CandidateKind.INCOME, "Proyek lepas"))
        assertEquals("business", CandidateLedgerMapper.suggestedCategoryId(CandidateKind.INCOME, "Penjualan toko"))
        assertEquals("other_income", CandidateLedgerMapper.suggestedCategoryId(CandidateKind.INCOME, null))
    }
}
