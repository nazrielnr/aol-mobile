package com.aol.moneytracker.domain.model

/**
 * What the parser believes the notification represents.
 *
 * This is a *candidate* classification only. It never affects wallet balances
 * or the transaction ledger until the user explicitly confirms it.
 */
enum class CandidateKind {
    EXPENSE,
    INCOME,
    REFUND,
    TRANSFER,
    UNKNOWN
}

/** Review-queue lifecycle of a candidate. */
enum class CandidateStatus {
    PENDING,
    CONFIRMED,
    REJECTED
}

/** How strongly the parser trusts its own reading of the notification. */
enum class ParseConfidence {
    HIGH,
    MEDIUM,
    LOW,
    NONE
}

/**
 * A structured transaction candidate derived from one captured notification.
 *
 * Stored separately from [Transaction]. `capturedNotificationId` references the
 * raw notification row so the user can trace where a candidate came from, while
 * [notificationPreview] keeps a short, bounded excerpt so the card is still
 * understandable after the raw notification is pruned.
 */
data class TransactionCandidate(
    val id: Long = 0L,
    val capturedNotificationId: Long,
    val sourceKey: String? = null,
    val sourceLabel: String? = null,
    val kind: CandidateKind = CandidateKind.UNKNOWN,
    val status: CandidateStatus = CandidateStatus.PENDING,
    val confidence: ParseConfidence = ParseConfidence.NONE,
    val amount: Long? = null,
    val description: String? = null,
    val reference: String? = null,
    val occurredAtMillis: Long,
    val suggestedWalletId: String? = null,
    val notificationPreview: String? = null,
    val parserId: String = "none",
    /** Stable digest used to suppress reposted duplicates. See `CandidateFingerprint`. */
    val fingerprint: String,
    val createdAtMillis: Long,
    val decidedAtMillis: Long? = null,
    val transactionId: Long? = null
) {
    /**
     * Only outflows/inflows/refunds with an identified amount can become ledger
     * rows. Transfers need a destination wallet that the notification does not
     * reliably provide, so they stay review-only in this phase.
     */
    val isConfirmable: Boolean
        get() = status == CandidateStatus.PENDING &&
            amount != null &&
            amount > 0L &&
            (kind == CandidateKind.EXPENSE ||
                kind == CandidateKind.INCOME ||
                kind == CandidateKind.REFUND)
}
