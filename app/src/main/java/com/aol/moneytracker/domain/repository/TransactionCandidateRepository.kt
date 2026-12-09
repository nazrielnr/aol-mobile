package com.aol.moneytracker.domain.repository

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
}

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
