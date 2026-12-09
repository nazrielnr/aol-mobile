package com.aol.moneytracker.presentation.screens.wallet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WalletTransferPolicyTest {

    @Test
    fun `rejects transfer route with same or blank wallet`() {
        assertFalse(WalletTransferPolicy.hasDistinctWallets("ovo", "ovo"))
        assertFalse(WalletTransferPolicy.hasDistinctWallets("", "ovo"))
        assertTrue(WalletTransferPolicy.hasDistinctWallets("ovo", "bca"))
    }

    @Test
    fun `rejects zero amount`() {
        val result = WalletTransferPolicy.apply(fromBalance = 1_000L, toBalance = 500L, amount = 0L)

        assertFalse(result.success)
        assertEquals(1_000L, result.fromBalance)
        assertEquals(500L, result.toBalance)
    }

    @Test
    fun `rejects negative amount`() {
        val result = WalletTransferPolicy.apply(fromBalance = 1_000L, toBalance = 500L, amount = -100L)

        assertFalse(result.success)
        assertEquals(1_000L, result.fromBalance)
        assertEquals(500L, result.toBalance)
    }

    @Test
    fun `rejects amount greater than source balance`() {
        val result = WalletTransferPolicy.apply(fromBalance = 1_000L, toBalance = 500L, amount = 1_001L)

        assertFalse(result.success)
        assertEquals(1_000L, result.fromBalance)
        assertEquals(500L, result.toBalance)
    }

    @Test
    fun `allows transferring the exact source balance`() {
        val result = WalletTransferPolicy.apply(fromBalance = 1_000L, toBalance = 500L, amount = 1_000L)

        assertTrue(result.success)
        assertEquals(0L, result.fromBalance)
        assertEquals(1_500L, result.toBalance)
    }

    @Test
    fun `moves amount from source to destination`() {
        val result = WalletTransferPolicy.apply(fromBalance = 5_000L, toBalance = 1_000L, amount = 1_500L)

        assertTrue(result.success)
        assertEquals(3_500L, result.fromBalance)
        assertEquals(2_500L, result.toBalance)
    }
}
