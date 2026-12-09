package com.aol.moneytracker.domain.repository

import com.aol.moneytracker.domain.model.Wallet
import com.aol.moneytracker.domain.model.WalletWithBalance
import kotlinx.coroutines.flow.Flow

interface WalletRepository {
    /** Persisted wallets with live, ledger-derived balances. */
    fun observeWalletsWithBalance(): Flow<List<WalletWithBalance>>

    suspend fun getWalletsWithBalance(): List<WalletWithBalance>

    suspend fun getWalletWithBalance(walletId: String): WalletWithBalance?

    /** Seeds the default wallets only when the wallet table is completely empty. */
    suspend fun ensureDefaultWallets()

    /** Creates a wallet. The entered balance becomes its opening balance. */
    suspend fun insertWallet(wallet: Wallet)

    /**
     * Updates wallet metadata and treats [desiredCurrentBalance] as the new
     * derived current balance.
     */
    suspend fun updateWallet(wallet: Wallet, desiredCurrentBalance: Long)

    suspend fun setBalanceHidden(walletId: String, hidden: Boolean)

    /**
     * Deletes a wallet and detaches any transaction references to it.
     * Returns `false` when the wallet is the last one (kept for consistency
     * with the existing UI rule that at least one wallet must remain).
     */
    suspend fun deleteWallet(walletId: String): Boolean
}
