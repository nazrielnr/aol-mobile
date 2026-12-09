package com.aol.moneytracker.data.repository

import androidx.room.withTransaction
import com.aol.moneytracker.data.local.dao.TransactionCandidateDao
import com.aol.moneytracker.data.local.dao.TransactionDao
import com.aol.moneytracker.data.local.dao.WalletDao
import com.aol.moneytracker.data.local.database.AppDatabase
import com.aol.moneytracker.data.local.entity.TransactionCandidateEntity
import com.aol.moneytracker.data.local.entity.TransactionEntity
import com.aol.moneytracker.domain.model.CandidateStatus
import com.aol.moneytracker.domain.model.TransactionCandidate
import com.aol.moneytracker.domain.notification.parsing.CandidateLedgerMapper
import com.aol.moneytracker.domain.repository.CandidateConfirmationRequest
import com.aol.moneytracker.domain.repository.CandidateConfirmationResult
import com.aol.moneytracker.domain.repository.TransactionCandidateRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TransactionCandidateRepositoryImpl(
    private val database: AppDatabase,
    private val candidateDao: TransactionCandidateDao,
    private val transactionDao: TransactionDao,
    private val walletDao: WalletDao
) : TransactionCandidateRepository {

    override fun observePending(): Flow<List<TransactionCandidate>> {
        return candidateDao.observePending().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observePendingCount(): Flow<Int> = candidateDao.observePendingCount()

    override suspend fun insert(candidate: TransactionCandidate): Long {
        val id = candidateDao.insertIgnore(TransactionCandidateEntity.fromDomain(candidate))
        if (id > 0L) {
            candidateDao.pruneDecided(System.currentTimeMillis() - DECIDED_RETENTION_MILLIS)
        }
        return id
    }

    override suspend fun reject(candidateId: Long): Boolean {
        return candidateDao.markRejectedIfPending(
            id = candidateId,
            decidedAtMillis = System.currentTimeMillis()
        ) > 0
    }

    override suspend fun confirm(
        request: CandidateConfirmationRequest
    ): CandidateConfirmationResult {
        return database.withTransaction {
            val entity = candidateDao.getById(request.candidateId)
                ?: return@withTransaction CandidateConfirmationResult.NotFound
            val candidate = entity.toDomain()

            if (candidate.status != CandidateStatus.PENDING) {
                return@withTransaction CandidateConfirmationResult.AlreadyProcessed
            }
            if (!candidate.isConfirmable) {
                return@withTransaction CandidateConfirmationResult.NotConfirmable
            }
            if (walletDao.getById(request.walletId) == null) {
                return@withTransaction CandidateConfirmationResult.WalletNotFound
            }

            val transaction = CandidateLedgerMapper.build(
                candidate = candidate,
                walletId = request.walletId,
                categoryId = request.categoryId,
                categoryName = request.categoryName,
                title = request.title,
                note = request.note
            ) ?: return@withTransaction CandidateConfirmationResult.NotConfirmable

            // Claim the candidate first. The conditional update makes a second
            // confirmation attempt inside or outside this transaction a no-op.
            val claimed = candidateDao.markConfirmedIfPending(
                id = candidate.id,
                decidedAtMillis = System.currentTimeMillis()
            )
            if (claimed == 0) {
                return@withTransaction CandidateConfirmationResult.AlreadyProcessed
            }

            val transactionId = transactionDao.insert(TransactionEntity.fromDomain(transaction))
            candidateDao.attachTransaction(candidate.id, transactionId)

            CandidateConfirmationResult.Confirmed(transactionId)
        }
    }

    companion object {
        /** Decided candidates are kept for history and debugging for 90 days. */
        const val DECIDED_RETENTION_MILLIS = 90L * 24L * 60L * 60L * 1000L
    }
}
