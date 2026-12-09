package com.aol.moneytracker.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class DefaultWalletsTest {
    @Test
    fun newlySeededWalletsStartWithZeroBalance() {
        assertEquals(4, DefaultWallets.all.size)
        assertEquals(listOf(0L, 0L, 0L, 0L), DefaultWallets.all.map { it.openingBalance })
    }

    @Test
    fun legacyBalanceValuesRemainAvailableOnlyForUpgradePreservation() {
        DefaultWallets.all.forEach { wallet ->
            assertNotNull(DefaultWallets.legacyDisplayedBalance(wallet.id))
        }
        assertEquals(null, DefaultWallets.legacyDisplayedBalance("user-created-wallet"))
    }
}
