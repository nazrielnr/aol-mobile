package com.aol.moneytracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.aol.moneytracker.data.local.entity.TransactionCandidateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionCandidateDao {

    @Query(
        "SELECT * FROM transaction_candidates WHERE status = 'PENDING' " +
            "ORDER BY occurredAtMillis DESC, id DESC"
    )
    fun observePending(): Flow<List<TransactionCandidateEntity>>

    @Query("SELECT COUNT(*) FROM transaction_candidates WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(candidate: TransactionCandidateEntity): Long

    @Query("SELECT * FROM transaction_candidates WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TransactionCandidateEntity?

    @Query(
        "UPDATE transaction_candidates SET status = 'CONFIRMED', decidedAtMillis = :decidedAtMillis " +
            "WHERE id = :id AND status = 'PENDING'"
    )
    suspend fun markConfirmedIfPending(id: Long, decidedAtMillis: Long): Int

    @Query("UPDATE transaction_candidates SET transactionId = :transactionId WHERE id = :id")
    suspend fun attachTransaction(id: Long, transactionId: Long)

    @Query(
        "UPDATE transaction_candidates SET status = 'REJECTED', decidedAtMillis = :decidedAtMillis " +
            "WHERE id = :id AND status = 'PENDING'"
    )
    suspend fun markRejectedIfPending(id: Long, decidedAtMillis: Long): Int

    @Query(
        "DELETE FROM transaction_candidates " +
            "WHERE status != 'PENDING' AND decidedAtMillis IS NOT NULL AND decidedAtMillis < :cutoff"
    )
    suspend fun pruneDecided(cutoff: Long)

    @Query("SELECT COUNT(*) FROM transaction_candidates WHERE status = 'PENDING'")
    suspend fun countPending(): Int

    @Query(
        "SELECT * FROM transaction_candidates WHERE status = 'PENDING' AND amount = :amount " +
            "AND occurredAtMillis >= :sinceMillis AND id != :excludeId"
    )
    suspend fun findRecentPendingWithAmount(
        amount: Long,
        sinceMillis: Long,
        excludeId: Long
    ): List<TransactionCandidateEntity>

    @Query(
        "SELECT * FROM transaction_candidates WHERE status = 'PENDING' " +
            "AND amount BETWEEN :minAmount AND :maxAmount " +
            "AND occurredAtMillis >= :sinceMillis AND id != :excludeId"
    )
    suspend fun findRecentPendingInAmountRange(
        minAmount: Long,
        maxAmount: Long,
        sinceMillis: Long,
        excludeId: Long
    ): List<TransactionCandidateEntity>

    @Query("UPDATE transaction_candidates SET kind = :kind WHERE id = :id AND status = 'PENDING'")
    suspend fun updateKindIfPending(id: Long, kind: String): Int

    @Query(
        "UPDATE transaction_candidates SET status = 'CONFIRMED', decidedAtMillis = :decidedAtMillis, " +
            "transactionId = :transactionId WHERE id = :id AND status = 'PENDING'"
    )
    suspend fun markConfirmedWithTransaction(id: Long, transactionId: Long, decidedAtMillis: Long): Int
}
