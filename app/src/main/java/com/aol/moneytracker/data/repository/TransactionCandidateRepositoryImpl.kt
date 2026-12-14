package com.aol.moneytracker.data.repository

import androidx.room.withTransaction
import com.aol.moneytracker.data.local.dao.TransactionCandidateDao
import com.aol.moneytracker.data.local.dao.TransactionDao
import com.aol.moneytracker.data.local.dao.WalletDao
import com.aol.moneytracker.data.local.database.AppDatabase
import com.aol.moneytracker.data.local.entity.TransactionCandidateEntity
import com.aol.moneytracker.data.local.entity.TransactionEntity
import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.CandidateStatus
import com.aol.moneytracker.domain.model.TransactionCandidate
import com.aol.moneytracker.domain.notification.parsing.CandidateLedgerMapper
import com.aol.moneytracker.domain.notification.parsing.CandidateReconciler
import com.aol.moneytracker.domain.repository.CandidateConfirmationRequest
import com.aol.moneytracker.domain.repository.CandidateConfirmationResult
import com.aol.moneytracker.domain.repository.CandidateTransferRequest
import com.aol.moneytracker.domain.repository.TransactionCandidateRepository
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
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

    override suspend fun getById(candidateId: Long): TransactionCandidate? {
        return candidateDao.getById(candidateId)?.toDomain()
    }

    override suspend fun findRecentPendingWithAmount(
        amount: Long,
        sinceMillis: Long,
        excludeId: Long
    ): List<TransactionCandidate> {
        return candidateDao.findRecentPendingWithAmount(amount, sinceMillis, excludeId)
            .map { it.toDomain() }
    }

    override suspend fun findRecentPendingInAmountRange(
        minAmount: Long,
        maxAmount: Long,
        sinceMillis: Long,
        excludeId: Long
    ): List<TransactionCandidate> {
        return candidateDao.findRecentPendingInAmountRange(minAmount, maxAmount, sinceMillis, excludeId)
            .map { it.toDomain() }
    }

    override suspend fun updateKind(candidateId: Long, kind: CandidateKind): Boolean {
        return candidateDao.updateKindIfPending(candidateId, kind.name) > 0
    }

    override suspend fun markConfirmedWithTransaction(
        candidateId: Long,
        transactionId: Long
    ): Boolean {
        return candidateDao.markConfirmedWithTransaction(
            id = candidateId,
            transactionId = transactionId,
            decidedAtMillis = System.currentTimeMillis()
        ) > 0
    }

    override suspend fun confirmTransfer(
        request: CandidateTransferRequest
    ): CandidateConfirmationResult {
        return database.withTransaction {
            val outCandidate = candidateDao.getById(request.outCandidateId)?.toDomain()
                ?: return@withTransaction CandidateConfirmationResult.NotFound
            val inCandidate = candidateDao.getById(request.inCandidateId)?.toDomain()
                ?: return@withTransaction CandidateConfirmationResult.NotFound
            if (outCandidate.status != CandidateStatus.PENDING || inCandidate.status != CandidateStatus.PENDING) {
                return@withTransaction CandidateConfirmationResult.AlreadyProcessed
            }
            // The receiving leg is what arrived; anything extra the sender paid
            // is an admin fee, recorded as its own expense on the sending wallet.
            val sent = outCandidate.amount
            val amount = inCandidate.amount
            if (sent == null || amount == null || amount <= 0L) {
                return@withTransaction CandidateConfirmationResult.NotConfirmable
            }
            val fee = sent - amount
            if (fee < 0L || fee > CandidateReconciler.MAX_TRANSFER_FEE) {
                return@withTransaction CandidateConfirmationResult.NotConfirmable
            }
            if (request.fromWalletId == request.toWalletId ||
                walletDao.getById(request.fromWalletId) == null ||
                walletDao.getById(request.toWalletId) == null
            ) {
                return@withTransaction CandidateConfirmationResult.WalletNotFound
            }

            val now = System.currentTimeMillis()
            if (candidateDao.markConfirmedIfPending(outCandidate.id, now) == 0 ||
                candidateDao.markConfirmedIfPending(inCandidate.id, now) == 0
            ) {
                // Rolls the whole transaction back, including the first claim.
                throw IllegalStateException("transfer candidate already processed")
            }

            // Same shape as a transfer made in TransferWalletActivity.
            val transfer = Transaction(
                title = request.title.take(120),
                amount = amount,
                type = TransactionType.EXPENSE,
                categoryId = "transfer",
                categoryName = request.categoryName,
                dateMillis = outCandidate.occurredAtMillis,
                note = listOfNotNull(outCandidate.sourceLabel, inCandidate.sourceLabel)
                    .joinToString(" → ")
                    .take(240),
                walletId = request.fromWalletId,
                toWalletId = request.toWalletId
            )
            val transactionId = transactionDao.insert(TransactionEntity.fromDomain(transfer))
            if (fee > 0L) {
                transactionDao.insert(
                    TransactionEntity.fromDomain(
                        Transaction(
                            title = request.feeTitle.take(120),
                            amount = fee,
                            type = TransactionType.EXPENSE,
                            categoryId = "other_expense",
                            categoryName = request.feeCategoryName,
                            dateMillis = outCandidate.occurredAtMillis,
                            note = transfer.note,
                            walletId = request.fromWalletId,
                            toWalletId = null
                        )
                    )
                )
            }
            candidateDao.attachTransaction(outCandidate.id, transactionId)
            candidateDao.attachTransaction(inCandidate.id, transactionId)
            CandidateConfirmationResult.Confirmed(transactionId)
        }
    }

    override suspend fun confirmAsTransfer(
        candidateId: Long,
        fromWalletId: String,
        toWalletId: String,
        title: String,
        categoryName: String
    ): CandidateConfirmationResult {
        return database.withTransaction {
            val candidate = candidateDao.getById(candidateId)?.toDomain()
                ?: return@withTransaction CandidateConfirmationResult.NotFound
            if (candidate.status != CandidateStatus.PENDING) {
                return@withTransaction CandidateConfirmationResult.AlreadyProcessed
            }
            val amount = candidate.amount
            if (amount == null || amount <= 0L) {
                return@withTransaction CandidateConfirmationResult.NotConfirmable
            }
            if (fromWalletId == toWalletId ||
                walletDao.getById(fromWalletId) == null ||
                walletDao.getById(toWalletId) == null
            ) {
                return@withTransaction CandidateConfirmationResult.WalletNotFound
            }
            if (candidateDao.markConfirmedIfPending(candidate.id, System.currentTimeMillis()) == 0) {
                return@withTransaction CandidateConfirmationResult.AlreadyProcessed
            }
            val transfer = Transaction(
                title = title.take(120),
                amount = amount,
                type = TransactionType.EXPENSE,
                categoryId = "transfer",
                categoryName = categoryName,
                dateMillis = candidate.occurredAtMillis,
                note = candidate.notificationPreview.orEmpty().take(240),
                walletId = fromWalletId,
                toWalletId = toWalletId
            )
            val transactionId = transactionDao.insert(TransactionEntity.fromDomain(transfer))
            candidateDao.attachTransaction(candidate.id, transactionId)
            CandidateConfirmationResult.Confirmed(transactionId)
        }
    }

    companion object {
        /** Decided candidates are kept for history and debugging for 90 days. */
        const val DECIDED_RETENTION_MILLIS = 90L * 24L * 60L * 60L * 1000L
    }
}
