package com.aol.moneytracker.data.repository

import androidx.room.withTransaction
import com.aol.moneytracker.data.local.dao.TransactionDao
import com.aol.moneytracker.data.local.dao.WalletDao
import com.aol.moneytracker.data.local.database.AppDatabase
import com.aol.moneytracker.data.local.entity.WalletEntity
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.Wallet
import com.aol.moneytracker.domain.model.WalletWithBalance
import com.aol.moneytracker.domain.repository.WalletRepository
import com.aol.moneytracker.domain.wallet.WalletBalanceCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

class WalletRepositoryImpl(
    private val database: AppDatabase,
    private val walletDao: WalletDao,
    private val transactionDao: TransactionDao
) : WalletRepository {

    override fun observeWalletsWithBalance(): Flow<List<WalletWithBalance>> {
        return combine(
            walletDao.observeAll(),
            transactionDao.getAllTransactions()
        ) { wallets, transactions ->
            withBalances(wallets.map { it.toDomain() }, transactions.map { it.toDomain() })
        }.flowOn(Dispatchers.Default)
    }

    override suspend fun getWalletsWithBalance(): List<WalletWithBalance> {
        val wallets = walletDao.getAll().map { it.toDomain() }
        val transactions = transactionDao.getAllOnce().map { it.toDomain() }
        return withBalances(wallets, transactions)
    }

    override suspend fun getWalletWithBalance(walletId: String): WalletWithBalance? {
        return getWalletsWithBalance().firstOrNull { it.wallet.id == walletId }
    }

    override suspend fun ensureDefaultWallets() {
        // New installs start empty; users create their own accounts.
    }

    override suspend fun insertWallet(wallet: Wallet) {
        database.withTransaction {
            val nextOrder = (walletDao.maxSortOrder() ?: -1) + 1
            walletDao.insert(
                WalletEntity.fromDomain(wallet).copy(
                    sortOrder = nextOrder,
                    createdAt = System.currentTimeMillis()
                )
            )
        }
    }

    override suspend fun updateWallet(wallet: Wallet, desiredCurrentBalance: Long) {
        val existing = walletDao.getById(wallet.id) ?: return
        val currentDerivedBalance = getWalletWithBalance(wallet.id)?.balance ?: existing.openingBalance
        val adjustedOpening = WalletBalanceCalculator.adjustedOpeningBalance(
            currentOpeningBalance = existing.openingBalance,
            currentDerivedBalance = currentDerivedBalance,
            desiredBalance = desiredCurrentBalance
        )
        walletDao.update(
            WalletEntity.fromDomain(wallet).copy(
                openingBalance = adjustedOpening,
                sortOrder = existing.sortOrder,
                createdAt = existing.createdAt
            )
        )
    }

    override suspend fun setBalanceHidden(walletId: String, hidden: Boolean) {
        walletDao.setBalanceHidden(walletId, hidden)
    }

    override suspend fun deleteWallet(walletId: String): Boolean {
        return database.withTransaction {
            if (walletDao.count() <= 1) {
                false
            } else {
                walletDao.deleteCascade(walletId)
                true
            }
        }
    }

    private fun withBalances(
        wallets: List<Wallet>,
        transactions: List<Transaction>
    ): List<WalletWithBalance> {
        val balances = WalletBalanceCalculator.balances(wallets, transactions)
        return wallets.map { wallet ->
            WalletWithBalance(
                wallet = wallet,
                balance = balances[wallet.id] ?: wallet.openingBalance
            )
        }
    }
}
