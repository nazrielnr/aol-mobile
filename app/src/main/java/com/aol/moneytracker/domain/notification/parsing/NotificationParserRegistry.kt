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
        "blu",
        "mandiri",
        "bri",
        "bni",
        "bsi",
        "cimb",
        "permata",
        "jago",
        "seabank",
        "krom",
        "jenius",
        "bnc",
        "allo"
    )

    private val eWalletSources = setOf(
        "gopay",
        "dana",
        "shopeepay",
        "shopee",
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
                "biaya transaksi",
                "transaksi e-wallet",
                "transaksi qris",
                "transaksi kartu",
                "transaksi bi-fast",
                "transaksi bifast",
                "transfer keluar",
                "dana keluar",
                "uang keluar",
                "mutasi debit",
                "berhasil transfer",
                "berhasil bayar"
            ),
            extraIncomeSignals = listOf(
                "transaksi kredit",
                "mutasi kredit",
                "setoran",
                "bunga tabungan"
            ),
            // A bank "Transaksi ... sebesar Rp... telah berhasil" with no other
            // direction cue is an outgoing debit: incoming money is always
            // worded as received ("dana masuk", "menerima").
            unknownTransactionIsOutflow = true
        )
    )

    private val eWalletParser = KeywordNotificationParser(
        NotificationParserProfile(
            id = "ewallet.generic.v1",
            sourceKeys = eWalletSources,
            extraExpenseSignals = listOf(
                "kamu bayar",
                "anda bayar",
                "kamu udah bayar",
                "berhasil bayar",
                "transaksi debit",
                "bayar pakai",
                "bayar di",
                "bayar ke"
            ),
            extraIncomeSignals = listOf(
                "kamu dapat",
                "kamu dapet",
                "cashback masuk",
                "udah masuk ke saldo"
            ),
            unknownTransactionIsOutflow = true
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
