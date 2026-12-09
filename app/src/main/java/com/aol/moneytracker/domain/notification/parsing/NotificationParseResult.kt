package com.aol.moneytracker.domain.notification.parsing

import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.ParseConfidence

/**
 * Result of running one notification through a source parser.
 *
 * - [Parsed] means an amount and a plausible direction were identified.
 * - [Unparsed] means the notification looked financial but a required piece was
 *   missing or ambiguous. It is stored as an `UNKNOWN` candidate for review and
 *   can never be confirmed into the ledger.
 * - [Ignored] means the notification is not a transaction at all (OTP, promo,
 *   security alert, balance-only, or unrelated content) and is not stored.
 */
sealed interface NotificationParseResult {

    data class Parsed(
        val parserId: String,
        val kind: CandidateKind,
        val confidence: ParseConfidence,
        val amount: Long,
        val description: String?,
        val reference: String?,
        val occurredAtMillis: Long,
        val preview: String
    ) : NotificationParseResult

    data class Unparsed(
        val parserId: String,
        val reason: UnparsedReason,
        val preview: String
    ) : NotificationParseResult

    data class Ignored(
        val reason: IgnoreReason
    ) : NotificationParseResult
}
