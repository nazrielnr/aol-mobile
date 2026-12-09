package com.aol.moneytracker.data.local.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WalletMigrationSupportTest {

    @Test
    fun `parses legacy normal wallet metadata`() {
        val refs = WalletMigrationSupport.parseReferences(
            categoryId = "food",
            categoryName = "@wallet:bca|bca|Bank BCA|Makanan"
        )

        assertEquals("bca", refs?.sourceWalletId)
        assertNull(refs?.destinationWalletId)
    }

    @Test
    fun `parses legacy transfer metadata`() {
        val refs = WalletMigrationSupport.parseReferences(
            categoryId = "transfer",
            categoryName = "@transfer:bca|mandiri|bca|mandiri|Bank BCA|Bank Mandiri"
        )

        assertEquals("bca", refs?.sourceWalletId)
        assertEquals("mandiri", refs?.destinationWalletId)
    }

    @Test
    fun `returns null for plain legacy rows`() {
        val refs = WalletMigrationSupport.parseReferences(
            categoryId = "food",
            categoryName = "Makanan & Minuman"
        )

        assertNull(refs)
    }

    @Test
    fun `opening balance is shifted back by the ledger delta`() {
        val opening = WalletMigrationSupport.openingBalanceToPreserveDisplayedBalance(
            displayedBalance = 14_500_000L,
            ledgerDelta = 500_000L
        )

        assertEquals(14_000_000L, opening)
    }
}
