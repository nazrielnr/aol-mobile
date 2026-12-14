package com.aol.moneytracker.domain.notification.parsing

import com.aol.moneytracker.domain.model.CapturedNotification
import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.CandidateStatus
import com.aol.moneytracker.domain.model.ParseConfidence
import com.aol.moneytracker.domain.model.TransactionCandidate

/**
 * Converts parser output into a storable candidate.
 *
 * Kept pure so duplicate fingerprints and defaults can be unit-tested without a
 * database.
 */
object TransactionCandidateFactory {

    fun fromParsed(
        notification: CapturedNotification,
        capturedNotificationId: Long,
        parsed: NotificationParseResult.Parsed,
        suggestedWalletId: String?,
        createdAtMillis: Long
    ): TransactionCandidate {
        return TransactionCandidate(
            capturedNotificationId = capturedNotificationId,
            sourceKey = notification.sourceKey,
            sourceLabel = notification.appLabel,
            kind = parsed.kind,
            status = CandidateStatus.PENDING,
            confidence = parsed.confidence,
            amount = parsed.amount,
            description = parsed.description,
            reference = parsed.reference,
            occurredAtMillis = parsed.occurredAtMillis,
            suggestedWalletId = suggestedWalletId,
            notificationPreview = parsed.preview,
            parserId = parsed.parserId,
            fingerprint = CandidateFingerprint.compute(
                sourceKey = notification.sourceKey,
                kind = parsed.kind,
                amount = parsed.amount,
                description = parsed.description,
                reference = parsed.reference,
                occurredAtMillis = parsed.occurredAtMillis
            ),
            createdAtMillis = createdAtMillis
        )
    }

    /**
     * An ambiguous financial notification is kept as an `UNKNOWN` card so the
     * user can still see that something arrived and dismiss it, but it can never
     * be confirmed into the ledger.
     */
    fun fromUnparsed(
        notification: CapturedNotification,
        capturedNotificationId: Long,
        unparsed: NotificationParseResult.Unparsed,
        createdAtMillis: Long
    ): TransactionCandidate {
        return TransactionCandidate(
            capturedNotificationId = capturedNotificationId,
            sourceKey = notification.sourceKey,
            sourceLabel = notification.appLabel,
            kind = CandidateKind.UNKNOWN,
            status = CandidateStatus.PENDING,
            confidence = ParseConfidence.NONE,
            amount = null,
            description = null,
            reference = null,
            occurredAtMillis = notification.postedAtMillis,
            suggestedWalletId = null,
            notificationPreview = unparsed.preview,
            parserId = unparsed.parserId,
            fingerprint = CandidateFingerprint.compute(
                sourceKey = notification.sourceKey,
                kind = CandidateKind.UNKNOWN,
                amount = null,
                description = unparsed.preview.take(60),
                reference = null,
                // No amount, so CandidateReconciler cannot fold reposts of an
                // unreadable notification: bucket its time instead.
                occurredAtMillis = notification.postedAtMillis / UNPARSED_REPOST_WINDOW_MILLIS *
                    UNPARSED_REPOST_WINDOW_MILLIS
            ),
            createdAtMillis = createdAtMillis
        )
    }

    private const val UNPARSED_REPOST_WINDOW_MILLIS = 5L * 60L * 1000L
}
