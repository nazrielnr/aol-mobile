package com.aol.moneytracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.aol.moneytracker.data.local.entity.WalletEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WalletDao {
    @Query("SELECT * FROM wallets ORDER BY sortOrder ASC, createdAt ASC")
    fun observeAll(): Flow<List<WalletEntity>>

    @Query("SELECT * FROM wallets ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getAll(): List<WalletEntity>

    @Query("SELECT * FROM wallets WHERE id = :walletId LIMIT 1")
    suspend fun getById(walletId: String): WalletEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(wallet: WalletEntity)

    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun update(wallet: WalletEntity)

    @Query("SELECT COUNT(*) FROM wallets")
    suspend fun count(): Int

    @Query("SELECT MAX(sortOrder) FROM wallets")
    suspend fun maxSortOrder(): Int?

    @Query("UPDATE wallets SET isBalanceHidden = :hidden WHERE id = :walletId")
    suspend fun setBalanceHidden(walletId: String, hidden: Boolean)

    @Query("UPDATE transactions SET walletId = NULL WHERE walletId = :walletId")
    suspend fun detachSourceTransactions(walletId: String)

    @Query("UPDATE transactions SET toWalletId = NULL WHERE toWalletId = :walletId")
    suspend fun detachDestinationTransfers(walletId: String)

    @Query("DELETE FROM wallets WHERE id = :walletId")
    suspend fun deleteById(walletId: String)

    /**
     * Deleting a wallet must not leave dangling references behind. Transactions
     * are kept (they are history) but lose the reference to the deleted wallet.
     */
    @Transaction
    suspend fun deleteCascade(walletId: String) {
        detachSourceTransactions(walletId)
        detachDestinationTransfers(walletId)
        deleteById(walletId)
    }
}
