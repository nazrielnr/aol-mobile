package com.aol.moneytracker.domain.repository

import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.TransactionCandidate
import kotlinx.coroutines.flow.Flow

/**
 * Storage and confirmation for parsed transaction candidates.
 *
 * Candidates live outside the ledger. [confirm] is the only method that writes
 * to `transactions`, and it requires an explicit user action.
 */
interface TransactionCandidateRepository {

    fun observePending(): Flow<List<TransactionCandidate>>

    fun observePendingCount(): Flow<Int>

    /** Stores a candidate; exact duplicates return `-1`. */
    suspend fun insert(candidate: TransactionCandidate): Long

    /** Dismisses a pending candidate. Returns `false` if it was already handled. */
    suspend fun reject(candidateId: Long): Boolean

    /**
     * Atomically inserts the ledger row and marks the candidate confirmed.
     * Repeating the call for the same candidate cannot create a second row.
     */
    suspend fun confirm(request: CandidateConfirmationRequest): CandidateConfirmationResult

    suspend fun getById(candidateId: Long): TransactionCandidate?

    /** Pending candidates with exactly [amount], created at or after [sinceMillis]. */
    suspend fun findRecentPendingWithAmount(
        amount: Long,
        sinceMillis: Long,
        excludeId: Long
    ): List<TransactionCandidate>

    /** Pending candidates with an amount in [minAmount]..[maxAmount]. */
    suspend fun findRecentPendingInAmountRange(
        minAmount: Long,
        maxAmount: Long,
        sinceMillis: Long,
        excludeId: Long
    ): List<TransactionCandidate>

    /** Re-classifies a still pending candidate. Returns `false` if it was already handled. */
    suspend fun updateKind(candidateId: Long, kind: CandidateKind): Boolean

    /**
     * Marks a pending candidate confirmed by a ledger row the user saved
     * themselves (the "Edit" path). Returns `false` if it was already handled.
     */
    suspend fun markConfirmedWithTransaction(candidateId: Long, transactionId: Long): Boolean

    /**
     * Records the two legs of an own-account transfer as one wallet-to-wallet
     * transfer row and marks both candidates confirmed, atomically.
     */
    suspend fun confirmTransfer(request: CandidateTransferRequest): CandidateConfirmationResult

    /**
     * Records one candidate as a transfer between two of the user's wallets,
     * for when only one side of the movement sent a notification.
     */
    suspend fun confirmAsTransfer(
        candidateId: Long,
        fromWalletId: String,
        toWalletId: String,
        title: String,
        categoryName: String
    ): CandidateConfirmationResult
}

data class CandidateTransferRequest(
    val outCandidateId: Long,
    val inCandidateId: Long,
    val fromWalletId: String,
    val toWalletId: String,
    val title: String,
    val categoryName: String,
    /** Used when the sender paid more than arrived (admin fee). */
    val feeTitle: String = "Biaya admin transfer",
    val feeCategoryName: String = "Lainnya"
)

data class CandidateConfirmationRequest(
    val candidateId: Long,
    val walletId: String,
    val categoryId: String,
    val categoryName: String,
    val title: String? = null,
    val note: String? = null
)

sealed interface CandidateConfirmationResult {
    data class Confirmed(val transactionId: Long) : CandidateConfirmationResult
    data object AlreadyProcessed : CandidateConfirmationResult
    data object NotFound : CandidateConfirmationResult
    data object NotConfirmable : CandidateConfirmationResult
    data object WalletNotFound : CandidateConfirmationResult
    data object Failed : CandidateConfirmationResult
}
