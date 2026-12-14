package com.aol.moneytracker.domain.notification.parsing

import java.util.Locale

enum class AmountParseStatus {
    FOUND,
    MISSING,
    AMBIGUOUS
}

/**
 * Outcome of looking for a transaction amount inside notification text.
 *
 * [amount] is only set when [status] is [AmountParseStatus.FOUND].
 */
data class AmountParseResult(
    val status: AmountParseStatus,
    val amount: Long? = null
) {
    companion object {
        val Missing = AmountParseResult(AmountParseStatus.MISSING)
        val Ambiguous = AmountParseResult(AmountParseStatus.AMBIGUOUS)

        fun found(amount: Long) = AmountParseResult(AmountParseStatus.FOUND, amount)
    }
}

/**
 * Extracts Rupiah amounts from notification text.
 *
 * Deliberately conservative:
 * - only amounts explicitly prefixed with `Rp` / `IDR` are considered, which
 *   avoids matching dates and times;
 * - amounts clearly attached to a balance (`Saldo Rp ...`, `Sisa ...`) are
 *   ignored so a balance-only notification is never read as a transaction;
 * - when several unrelated amounts remain and none carries a transaction label
 *   (`Nominal`, `Jumlah`, `Total`, ...), the result is [AmountParseStatus.AMBIGUOUS]
 *   instead of guessing.
 */
object NotificationAmountParser {

    private const val MAX_AMOUNT = 1_000_000_000_000L

    /** Balance words may appear further away from the number they describe. */
    private const val BALANCE_WINDOW = 48

    /**
     * A label only applies to the amount it directly precedes. Keeping this
     * window short stops an earlier `Nominal` from claiming a later fee amount.
     */
    private const val LABEL_WINDOW = 20

    private val AMOUNT_PATTERN = Regex(
        pattern = """(?i)(?:\brp\.?|\bidr\.?)\s*(\d[\d.,]*)""",
        option = RegexOption.IGNORE_CASE
    )

    private val AMOUNT_LABELS = listOf(
        "nominal",
        "jumlah",
        "total",
        "sebesar",
        "senilai",
        "amount",
        "tagihan",
        "pembayaran",
        "pembelian",
        "transfer",
        "debit",
        "kredit",
        "bayar"
    )

    private val BALANCE_WORDS = listOf("saldo", "sisa", "balance")

    fun extract(text: String?): AmountParseResult {
        if (text.isNullOrBlank()) return AmountParseResult.Missing

        val matches = AMOUNT_PATTERN.findAll(text).mapNotNull { match ->
            val value = parseNumeric(match.groupValues[1]) ?: return@mapNotNull null
            if (value <= 0L || value > MAX_AMOUNT) return@mapNotNull null
            AmountMatch(value = value, start = match.range.first)
        }.toList()

        if (matches.isEmpty()) return AmountParseResult.Missing

        val transactionAmounts = matches.filterNot { isBalanceAmount(text, it.start) }
        if (transactionAmounts.isEmpty()) return AmountParseResult.Missing

        if (transactionAmounts.size == 1) {
            return AmountParseResult.found(transactionAmounts.single().value)
        }

        val labelled = transactionAmounts.filter { hasAmountLabel(text, it.start) }
        if (labelled.size == 1) {
            return AmountParseResult.found(labelled.single().value)
        }
        if (labelled.isNotEmpty() && labelled.map { it.value }.distinct().size == 1) {
            return AmountParseResult.found(labelled.first().value)
        }
        if (transactionAmounts.map { it.value }.distinct().size == 1) {
            return AmountParseResult.found(transactionAmounts.first().value)
        }

        return AmountParseResult.Ambiguous
    }

    private fun isBalanceAmount(text: String, matchStart: Int): Boolean {
        val window = contextWindow(text, matchStart, BALANCE_WINDOW)
        return BALANCE_WORDS.any { window.contains(it) }
    }

    private fun hasAmountLabel(text: String, matchStart: Int): Boolean {
        val window = contextWindow(text, matchStart, LABEL_WINDOW)
        return AMOUNT_LABELS.any { window.contains(it) }
    }

    private fun contextWindow(text: String, matchStart: Int, windowSize: Int): String {
        val start = (matchStart - windowSize).coerceAtLeast(0)
        return text.substring(start, matchStart).lowercase(Locale.ROOT)
    }

    /**
     * Converts an Indonesian-formatted number string into a whole Rupiah value.
     * Handles `1.250.000`, `1.250.000,00`, `25,000`, and `25000`.
     */
    internal fun parseNumeric(raw: String): Long? {
        var value = raw.trim().trimEnd('.', ',')
        if (value.isEmpty()) return null
        if (value.any { !it.isDigit() && it != '.' && it != ',' }) return null

        val hasDot = value.contains('.')
        val hasComma = value.contains(',')
        value = when {
            hasDot && hasComma -> {
                val lastDot = value.lastIndexOf('.')
                val lastComma = value.lastIndexOf(',')
                if (lastComma > lastDot) {
                    value.substring(0, lastComma)
                } else {
                    value.substring(0, lastDot)
                }
            }

            hasDot -> {
                val parts = value.split('.')
                if (parts.size > 1 && parts.drop(1).all { it.length == 3 }) {
                    value.replace(".", "")
                } else {
                    value.substring(0, value.indexOf('.'))
                }
            }

            hasComma -> {
                val parts = value.split(',')
                if (parts.size > 1 && parts.drop(1).all { it.length == 3 }) {
                    value.replace(",", "")
                } else {
                    value.substring(0, value.indexOf(','))
                }
            }

            else -> value
        }

        return value.filter { it.isDigit() }.toLongOrNull()
    }

    private data class AmountMatch(val value: Long, val start: Int)
}
