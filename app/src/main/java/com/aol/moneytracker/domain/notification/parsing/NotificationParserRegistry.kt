package com.aol.moneytracker.domain.notification.parsing

import com.aol.moneytracker.domain.model.CapturedNotification
import java.util.Locale

/**
 * Resolves the parser that should interpret a captured notification.
 *
 * Resolution uses the allowlist source key, so a notification is only handled by
 * a parser that was explicitly configured for its package. Unknown or future
 * sources fall back to the generic parser rather than being guessed by display
 * name.
 *
 * To add institution-specific behaviour later:
 * 1. create another [SourceNotificationParser];
 * 2. add it at the front of [parsers] with its own `supportedSourceKeys`.
 */
object NotificationParserRegistry {

    private val bankSources = setOf(
        "bca",
        "mandiri",
        "bri",
        "bni",
        "bsi",
        "cimb",
        "permata",
        "jago",
        "seabank",
        "jenius"
    )

    private val eWalletSources = setOf(
        "gopay",
        "dana",
        "shopeepay",
        "linkaja",
        "astrapay"
    )

    private val ovoParser = KeywordNotificationParser(
        NotificationParserProfile(
            id = "ovo.v1",
            sourceKeys = setOf("ovo"),
            // Verified from the user's captured notification wording. This
            // exact merchant-qualified top-up wording represents money credited
            // to OVO; ordinary top-ups remain transfers.
            extraTopUpIncomeSignals = listOf("melalui merchant ovo")
        )
    )

    private val bankParser = KeywordNotificationParser(
        NotificationParserProfile(
            id = "bank.generic.v1",
            sourceKeys = bankSources,
            extraExpenseSignals = listOf(
                "transaksi debit",
                "pendebetan",
                "biaya transaksi"
            ),
            extraIncomeSignals = listOf(
                "transaksi kredit",
                "setoran",
                "bunga tabungan"
            )
        )
    )

    private val eWalletParser = KeywordNotificationParser(
        NotificationParserProfile(
            id = "ewallet.generic.v1",
            sourceKeys = eWalletSources,
            extraExpenseSignals = listOf(
                "kamu bayar",
                "anda bayar",
                "transaksi debit"
            ),
            extraIncomeSignals = listOf(
                "kamu dapat",
                "cashback masuk"
            )
        )
    )

    private val flipParser = KeywordNotificationParser(
        NotificationParserProfile(
            id = "flip.v1",
            sourceKeys = setOf("flip"),
            extraExpenseSignals = listOf(
                "dana telah dikirim",
                "dana dikirim"
            ),
            extraIncomeSignals = listOf(
                "dana diterima"
            )
        )
    )

    private val fallbackParser = KeywordNotificationParser(
        NotificationParserProfile(
            id = "generic.v1",
            sourceKeys = emptySet()
        )
    )

    /** Institution parsers first; the fallback is never listed here. */
    val parsers: List<SourceNotificationParser> = listOf(
        ovoParser,
        flipParser,
        eWalletParser,
        bankParser
    )

    fun forSource(sourceKey: String?): SourceNotificationParser {
        val normalized = sourceKey?.trim()?.lowercase(Locale.ROOT)
        if (normalized.isNullOrEmpty()) return fallbackParser
        return parsers.firstOrNull { normalized in it.supportedSourceKeys } ?: fallbackParser
    }

    fun parse(notification: CapturedNotification): NotificationParseResult {
        return forSource(notification.sourceKey).parse(notification)
    }
}
