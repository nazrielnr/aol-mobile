package com.aol.moneytracker.domain.notification.parsing

import com.aol.moneytracker.domain.model.CapturedNotification
import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.ParseConfidence
import java.util.Locale

/**
 * A parser responsible for one family of banking / e-wallet applications.
 *
 * A parser is resolved by the exact source key (`NotificationSource.key`), never
 * by display name. Adding a new institution-specific parser is therefore a
 * matter of registering another [SourceNotificationParser] whose
 * [supportedSourceKeys] contains that key; it takes precedence over the generic
 * fallback.
 */
interface SourceNotificationParser {
    val id: String
    val supportedSourceKeys: Set<String>
    fun parse(notification: CapturedNotification): NotificationParseResult
}

/**
 * Declarative configuration for a keyword-based parser.
 *
 * Institution profiles only add signals; they never loosen the shared amount and
 * text rules. This keeps the recognised patterns honest: if a notification does
 * not match a known phrase it stays unparsed instead of being guessed.
 */
data class NotificationParserProfile(
    val id: String,
    val sourceKeys: Set<String>,
    val extraExpenseSignals: List<String> = emptyList(),
    val extraIncomeSignals: List<String> = emptyList(),
    val extraTopUpIncomeSignals: List<String> = emptyList(),
    /** Treat a confirmed transaction with no direction cue as money going out. */
    val unknownTransactionIsOutflow: Boolean = false
)

/**
 * Shared parser implementation. All institution profiles use the same
 * conservative grammar, so behaviour is consistent and testable.
 */
class KeywordNotificationParser(
    private val profile: NotificationParserProfile
) : SourceNotificationParser {

    override val id: String = profile.id

    override val supportedSourceKeys: Set<String> =
        profile.sourceKeys.map { it.trim().lowercase(Locale.ROOT) }.toSet()

    override fun parse(notification: CapturedNotification): NotificationParseResult {
        val text = NotificationTextAnalyzer.combine(notification)
        val preview = NotificationTextAnalyzer.preview(notification)
        val extraSignals = profile.extraExpenseSignals +
            profile.extraIncomeSignals +
            profile.extraTopUpIncomeSignals

        if (text.isBlank()) {
            return NotificationParseResult.Ignored(IgnoreReason.NON_FINANCIAL)
        }

        NotificationTextAnalyzer.detectIgnore(text, extraSignals)?.let { reason ->
            return NotificationParseResult.Ignored(reason)
        }

        if (!NotificationTextAnalyzer.hasTransactionSignal(text, extraSignals)) {
            return NotificationParseResult.Ignored(IgnoreReason.NON_FINANCIAL)
        }

        val detected = NotificationTextAnalyzer.detectDirection(
            text = text,
            extraExpenseSignals = profile.extraExpenseSignals,
            extraIncomeSignals = profile.extraIncomeSignals,
            extraTopUpIncomeSignals = profile.extraTopUpIncomeSignals
        )
        val inferredOutflow = detected == ParsedDirection.UNKNOWN &&
            profile.unknownTransactionIsOutflow &&
            NotificationTextAnalyzer.isCompletedTransaction(text)
        val direction = if (inferredOutflow) ParsedDirection.EXPENSE else detected

        val amountResult = NotificationAmountParser.extract(text)
        val amount = when (amountResult.status) {
            AmountParseStatus.MISSING -> return NotificationParseResult.Unparsed(
                parserId = id,
                reason = UnparsedReason.NO_AMOUNT,
                preview = preview
            )

            AmountParseStatus.AMBIGUOUS -> return NotificationParseResult.Unparsed(
                parserId = id,
                reason = UnparsedReason.AMBIGUOUS_AMOUNT,
                preview = preview
            )

            AmountParseStatus.FOUND -> amountResult.amount
                ?: return NotificationParseResult.Unparsed(
                    parserId = id,
                    reason = UnparsedReason.NO_AMOUNT,
                    preview = preview
                )
        }

        val kind = when (direction) {
            ParsedDirection.EXPENSE -> CandidateKind.EXPENSE
            ParsedDirection.INCOME -> CandidateKind.INCOME
            ParsedDirection.REFUND -> CandidateKind.REFUND
            ParsedDirection.TRANSFER -> CandidateKind.TRANSFER
            ParsedDirection.UNKNOWN -> CandidateKind.UNKNOWN
        }

        val description = NotificationTextAnalyzer.extractDescription(text, direction)
        val confidence = when {
            kind == CandidateKind.UNKNOWN -> ParseConfidence.LOW
            inferredOutflow -> ParseConfidence.LOW
            description != null -> ParseConfidence.HIGH
            else -> ParseConfidence.MEDIUM
        }

        return NotificationParseResult.Parsed(
            parserId = id,
            kind = kind,
            confidence = confidence,
            amount = amount,
            description = description,
            reference = NotificationTextAnalyzer.extractReference(text),
            occurredAtMillis = NotificationTextAnalyzer.extractOccurredAt(
                text = text,
                fallbackMillis = notification.postedAtMillis
            ),
            preview = preview
        )
    }
}
