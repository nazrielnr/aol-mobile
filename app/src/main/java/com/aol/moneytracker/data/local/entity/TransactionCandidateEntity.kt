package com.aol.moneytracker.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.CandidateStatus
import com.aol.moneytracker.domain.model.ParseConfidence
import com.aol.moneytracker.domain.model.TransactionCandidate
import java.util.Locale

/**
 * Locally stored, reviewable transaction candidate.
 *
 * Kept in its own table so parsed content never mixes with the ledger. The two
 * unique indices enforce idempotency:
 * - `capturedNotificationId` stops one notification from being parsed twice;
 * - `fingerprint` stops reposted/updated notifications from duplicating a
 *   candidate (see `CandidateFingerprint`).
 */
@Entity(
    tableName = "transaction_candidates",
    indices = [
        Index(value = ["capturedNotificationId"], unique = true),
        Index(value = ["fingerprint"], unique = true),
        Index(value = ["status"])
    ]
)
data class TransactionCandidateEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val capturedNotificationId: Long,
    val sourceKey: String? = null,
    val sourceLabel: String? = null,
    val kind: String,
    val status: String,
    val confidence: String,
    val amount: Long? = null,
    val description: String? = null,
    val reference: String? = null,
    val occurredAtMillis: Long,
    val suggestedWalletId: String? = null,
    val notificationPreview: String? = null,
    val parserId: String,
    val fingerprint: String,
    val createdAtMillis: Long,
    val decidedAtMillis: Long? = null,
    val transactionId: Long? = null
) {
    fun toDomain(): TransactionCandidate = TransactionCandidate(
        id = id,
        capturedNotificationId = capturedNotificationId,
        sourceKey = sourceKey,
        sourceLabel = sourceLabel,
        kind = kind.toEnumOrDefault(CandidateKind.UNKNOWN),
        status = status.toEnumOrDefault(CandidateStatus.PENDING),
        confidence = confidence.toEnumOrDefault(ParseConfidence.NONE),
        amount = amount,
        description = description,
        reference = reference,
        occurredAtMillis = occurredAtMillis,
        suggestedWalletId = suggestedWalletId,
        notificationPreview = notificationPreview,
        parserId = parserId,
        fingerprint = fingerprint,
        createdAtMillis = createdAtMillis,
        decidedAtMillis = decidedAtMillis,
        transactionId = transactionId
    )

    companion object {
        fun fromDomain(domain: TransactionCandidate): TransactionCandidateEntity =
            TransactionCandidateEntity(
                id = domain.id,
                capturedNotificationId = domain.capturedNotificationId,
                sourceKey = domain.sourceKey,
                sourceLabel = domain.sourceLabel,
                kind = domain.kind.name,
                status = domain.status.name,
                confidence = domain.confidence.name,
                amount = domain.amount,
                description = domain.description,
                reference = domain.reference,
                occurredAtMillis = domain.occurredAtMillis,
                suggestedWalletId = domain.suggestedWalletId,
                notificationPreview = domain.notificationPreview,
                parserId = domain.parserId,
                fingerprint = domain.fingerprint,
                createdAtMillis = domain.createdAtMillis,
                decidedAtMillis = domain.decidedAtMillis,
                transactionId = domain.transactionId
            )

        private inline fun <reified T : Enum<T>> String.toEnumOrDefault(fallback: T): T {
            return runCatching { enumValueOf<T>(uppercase(Locale.ROOT)) }.getOrDefault(fallback)
        }
    }
}
