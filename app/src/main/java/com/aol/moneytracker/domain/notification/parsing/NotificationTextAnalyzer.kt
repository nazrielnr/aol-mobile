package com.aol.moneytracker.domain.notification.parsing

import com.aol.moneytracker.domain.model.CapturedNotification
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

/** Direction inferred from notification wording. */
enum class ParsedDirection {
    EXPENSE,
    INCOME,
    REFUND,
    TRANSFER,
    UNKNOWN
}

/** Why a notification was deliberately not turned into a candidate at all. */
enum class IgnoreReason {
    ONE_TIME_PASSWORD,
    SECURITY,
    PROMOTIONAL,
    BALANCE_ONLY,
    NON_FINANCIAL
}

/** Why a financial-looking notification could not be parsed into a candidate. */
enum class UnparsedReason {
    NO_AMOUNT,
    AMBIGUOUS_AMOUNT
}

/**
 * Android-free text analysis shared by every source parser.
 *
 * Every signal list is intentionally narrow and phrase-based. A notification
 * only needs to match a recognisable pattern; anything else is treated as
 * non-financial instead of being guessed.
 */
object NotificationTextAnalyzer {

    private const val MAX_PREVIEW_LENGTH = 180

    private val WHITESPACE = Regex("\\s+")

    private val OTP_SIGNALS = listOf(
        "otp",
        "one time password",
        "one-time password",
        "kode verifikasi",
        "kode verifikasi anda",
        "verification code",
        "jangan bagikan kode",
        "jangan berikan kode",
        "secret code",
        "kode rahasia"
    )

    private val SECURITY_SIGNALS = listOf(
        "password",
        "kata sandi",
        "pin anda",
        "pin baru",
        "ganti pin",
        "ubah pin",
        "login",
        "log in",
        "masuk ke akun",
        "perangkat baru",
        "akun diblokir",
        "kartu diblokir",
        "blokir kartu",
        "keamanan akun",
        "aktivasi akun",
        "verifikasi wajah",
        "face verification"
    )

    private val PROMO_SIGNALS = listOf(
        "promo",
        "promosi",
        "penawaran",
        "diskon",
        "voucher",
        "undian",
        "berhadiah",
        "cashback",
        "klik link",
        "syarat dan ketentuan",
        "s&k",
        "berlaku hingga",
        "kesempatan",
        "menangkan",
        "special offer",
        "limited offer"
    )

    private val COMPLETION_SIGNALS = listOf(
        "berhasil masuk",
        "telah masuk",
        "telah dikreditkan",
        "dana masuk",
        "cashback diterima",
        "cashback masuk",
        "berhasil diklaim"
    )

    /**
     * Wording that only appears once a transaction has actually completed.
     * A promo can mention "pembayaran" or an amount, so it may only be ignored
     * as promotional when none of these confirmation phrases is present.
     */
    private val CONFIRMATION_SIGNALS = listOf(
        "berhasil",
        "sukses",
        "successful",
        "telah diterima",
        "telah didebit",
        "telah dikreditkan",
        "has been debited",
        "has been credited"
    )

    private val BALANCE_SIGNALS = listOf(
        "saldo",
        "sisa saldo",
        "saldo anda",
        "saldo tersedia",
        "saldo terakhir",
        "remaining balance",
        "your balance"
    )

    private val REFUND_SIGNALS = listOf(
        "refund",
        "pengembalian dana",
        "dana dikembalikan",
        "pembatalan transaksi",
        "transaksi dibatalkan",
        "reversal",
        "void"
    )

    private val TOPUP_SIGNALS = listOf(
        "top up",
        "topup",
        "isi ulang",
        "isi saldo"
    )

    private val INCOME_SIGNALS = listOf(
        "dana masuk",
        "transfer masuk",
        "telah dikreditkan",
        "dikreditkan ke rekening",
        "kredit rp",
        "anda menerima",
        "kamu menerima",
        "menerima dana",
        "uang masuk",
        "pemasukan",
        "gaji",
        "bonus",
        "bunga",
        "dividen",
        "cashback masuk",
        "cashback diterima",
        "incoming transfer",
        "you received",
        "udah masuk",
        "sudah masuk",
        "telah menerima",
        "baru saja menerima",
        "berhasil menerima",
        "diterima dari",
        "kiriman dari",
        "kamu terima",
        "anda terima"
    )

    /** Explicit receipt phrases outrank a generic top-up mention. */
    private val EXPLICIT_RECEIPT_SIGNALS = listOf(
        "transfer masuk",
        "anda menerima",
        "kamu menerima",
        "menerima dana",
        "dana masuk",
        "dana diterima",
        "telah dikreditkan",
        "dikreditkan ke rekening",
        "uang masuk",
        "incoming transfer",
        "you received",
        "telah menerima",
        "baru saja menerima",
        "berhasil menerima",
        "menerima transfer",
        "menerima uang",
        "diterima dari",
        "kiriman dari",
        "kamu terima",
        "anda terima"
    )

    private val EXPENSE_SIGNALS = listOf(
        "pembayaran",
        "pembelian",
        "membayar",
        "dibayar",
        "debit rp",
        "telah didebit",
        "didebit dari",
        "transfer ke",
        "kirim ke",
        "dikirim ke",
        "penarikan",
        "tarik tunai",
        "pengeluaran",
        "payment",
        "you have paid",
        "udah dikirim",
        "sudah dikirim",
        "telah dikirim",
        "kamu kirim",
        "anda kirim",
        "telah dibayar",
        "udah dibayar",
        "berhasil dibayar",
        "pembayaran ke",
        "bayar tagihan",
        "transfer keluar",
        "qris"
    )

    private val TRANSACTION_SIGNALS = (
        REFUND_SIGNALS +
            TOPUP_SIGNALS +
            INCOME_SIGNALS +
            EXPENSE_SIGNALS +
            listOf(
                "transaksi berhasil",
                "transaksi sebesar",
                "transaksi rp",
                "transaksi anda",
                "pembayaran berhasil",
                "pembayaran sebesar",
                "pembayaran rp",
                "pembelian berhasil",
                "transfer berhasil",
                "transaksi berhasil diproses",
                "berhasil dikirim",
                "berhasil diterima",
                "kamu telah membayar",
                "anda telah membayar",
                "top up berhasil",
                "topup berhasil",
                "isi ulang berhasil",
                "payment successful",
                "transaction successful"
            )
        ).distinct()

    private val AT_PATTERN = Regex(
        """(?i)\b(?:di|at)\s+([A-Za-z0-9][A-Za-z0-9 .&'’\-]{1,60})"""
    )
    private val TO_PATTERN = Regex(
        """(?i)\b(?:ke|kepada|to)\s+(?:rekening\s+|rek\s+|akun\s+)?([A-Za-z0-9][A-Za-z0-9 .&'’\-]{1,60})"""
    )
    private val FROM_PATTERN = Regex(
        """(?i)\b(?:dari|from)\s+([A-Za-z0-9][A-Za-z0-9 .&'’\-]{1,60})"""
    )
    /** "Top up Rp10.000 via BCA ..." / "Top up via KROM": where top-up money came from. */
    private val VIA_PATTERN = Regex(
        """(?i)\b(?:via|melalui|dari)\s+([A-Za-z0-9][A-Za-z0-9 .&'’\-]{1,60})"""
    )
    private val MERCHANT_PATTERN = Regex(
        """(?i)\b(?:merchant|toko|nama\s+merchant)\s*[:\-]\s*([A-Za-z0-9][A-Za-z0-9 .&'’\-]{1,60})"""
    )

    private val REFERENCE_PATTERN = Regex(
        """(?i)\b(?:ref(?:erence)?|no\.?\s*ref(?:erensi)?|nomor\s*referensi|""" +
            """kode\s*transaksi|transaction\s*id|id\s*transaksi|nomor\s*transaksi)""" +
            """\s*[:#]?\s*([A-Za-z0-9][A-Za-z0-9\-_.]{3,31})"""
    )

    private val NUMERIC_DATE_PATTERN = Regex(
        """(?i)\b(?:tanggal|tgl|date|pada)\s*[:\-]?\s*""" +
            """(\d{1,2})[/\-.](\d{1,2})[/\-.](\d{2,4})""" +
            """(?:\s*[,•]?\s*(?:pukul|jam)?\s*(\d{1,2}):(\d{2})(?::(\d{2}))?)?"""
    )

    private val MONTH_NAME_DATE_PATTERN = Regex(
        """(?i)\b(?:tanggal|tgl|date|pada)\s*[:\-]?\s*""" +
            """(\d{1,2})\s+(jan|feb|mar|apr|mei|jun|jul|agu|agt|sep|okt|nov|des)[a-z]*\s+""" +
            """(\d{4})(?:\s*[,•]?\s*(?:pukul|jam)?\s*(\d{1,2}):(\d{2})(?::(\d{2}))?)?"""
    )

    private val MONTH_NUMBERS = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "mei" to 5, "jun" to 6,
        "jul" to 7, "agu" to 8, "agt" to 8, "sep" to 9, "okt" to 10, "nov" to 11, "des" to 12
    )

    private const val DATE_SANITY_BACKWARD_MILLIS = 7L * 24L * 60L * 60L * 1000L
    private const val DATE_SANITY_FORWARD_MILLIS = 24L * 60L * 60L * 1000L

    private val DESCRIPTION_STOP_PHRASES = listOf(
        " udah ",
        " sudah ",
        " telah ",
        " pada ",
        " tanggal ",
        " tgl ",
        " pukul ",
        " jam ",
        " dengan ",
        " sebesar ",
        " senilai ",
        " berhasil",
        " ref ",
        " nomor ",
        " melalui ",
        " menggunakan ",
        " untuk ",
        " di ",
        " ke "
    )

    private val REJECTED_DESCRIPTIONS = setOf(
        "rekening", "rekening anda", "akun", "akun anda", "aplikasi", "aplikasi kami",
        "bank", "bank anda", "tanggal", "saldo", "anda", "kamu", "saya", "merchant",
        "toko", "nomor", "no", "ref", "rp", "idr"
    )

    private val REJECTED_DESCRIPTION_PREFIXES = listOf(
        "aplikasi ", "rekening ", "akun ", "nomor ", "kartu ", "melalui "
    )

    /** Joins the text fields we care about, avoiding exact duplicates. */
    fun combine(notification: CapturedNotification): String {
        return listOf(
            notification.title,
            notification.bigText,
            notification.text,
            notification.subText
        )
            .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
            .distinct()
            .joinToString("\n")
    }

    fun collapse(text: String): String = text.replace(WHITESPACE, " ").trim()

    /** Short, bounded excerpt stored with the candidate for the review queue. */
    fun preview(notification: CapturedNotification): String {
        return collapse(combine(notification)).take(MAX_PREVIEW_LENGTH)
    }

    fun detectIgnore(text: String, extraSignals: List<String> = emptyList()): IgnoreReason? {
        if (text.isBlank()) return IgnoreReason.NON_FINANCIAL
        val lower = collapse(text).lowercase(Locale.ROOT)

        if (containsAny(lower, OTP_SIGNALS)) return IgnoreReason.ONE_TIME_PASSWORD
        if (containsAny(lower, SECURITY_SIGNALS)) return IgnoreReason.SECURITY

        val promotional = containsAny(lower, PROMO_SIGNALS)
        if (promotional &&
            !containsAny(lower, COMPLETION_SIGNALS) &&
            !containsAny(lower, CONFIRMATION_SIGNALS)
        ) {
            return IgnoreReason.PROMOTIONAL
        }

        if (containsAny(lower, BALANCE_SIGNALS) && !hasTransactionSignal(lower, extraSignals)) {
            return IgnoreReason.BALANCE_ONLY
        }

        return null
    }

    fun hasTransactionSignal(text: String, extraSignals: List<String> = emptyList()): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase(Locale.ROOT)
        return containsAny(lower, TRANSACTION_SIGNALS) || containsAny(lower, extraSignals)
    }

    private val COMPLETED_WORDS = listOf("berhasil", "sukses", "successful", "telah diproses")
    private val TRANSACTION_NOUNS = listOf("transaksi", "pembayaran", "transfer", "transaction", "payment")

    /** "Transaksi ... telah berhasil" style confirmation with no direction word. */
    fun isCompletedTransaction(text: String): Boolean {
        val lower = collapse(text).lowercase(Locale.ROOT)
        return containsAny(lower, COMPLETED_WORDS) && containsAny(lower, TRANSACTION_NOUNS)
    }

    fun detectDirection(
        text: String,
        extraExpenseSignals: List<String> = emptyList(),
        extraIncomeSignals: List<String> = emptyList(),
        extraTopUpIncomeSignals: List<String> = emptyList()
    ): ParsedDirection {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            containsAny(lower, REFUND_SIGNALS) -> ParsedDirection.REFUND
            containsAny(lower, EXPLICIT_RECEIPT_SIGNALS) ->
                ParsedDirection.INCOME
            containsAny(lower, TOPUP_SIGNALS) && containsAny(lower, extraTopUpIncomeSignals) ->
                ParsedDirection.INCOME
            containsAny(lower, TOPUP_SIGNALS) -> ParsedDirection.TRANSFER
            containsAny(lower, INCOME_SIGNALS) || containsAny(lower, extraIncomeSignals) ->
                ParsedDirection.INCOME
            containsAny(lower, EXPENSE_SIGNALS) || containsAny(lower, extraExpenseSignals) ->
                ParsedDirection.EXPENSE
            else -> ParsedDirection.UNKNOWN
        }
    }

    fun extractDescription(text: String, direction: ParsedDirection): String? {
        if (text.isBlank()) return null
        val patterns = when (direction) {
            ParsedDirection.EXPENSE ->
                listOf(TO_PATTERN, AT_PATTERN, MERCHANT_PATTERN)
            ParsedDirection.REFUND ->
                listOf(FROM_PATTERN, TO_PATTERN, AT_PATTERN, MERCHANT_PATTERN)
            ParsedDirection.INCOME ->
                listOf(FROM_PATTERN, AT_PATTERN, MERCHANT_PATTERN)
            ParsedDirection.TRANSFER ->
                listOf(FROM_PATTERN, VIA_PATTERN, TO_PATTERN, AT_PATTERN, MERCHANT_PATTERN)
            ParsedDirection.UNKNOWN ->
                listOf(AT_PATTERN, TO_PATTERN, FROM_PATTERN, MERCHANT_PATTERN)
        }

        patterns.forEach { pattern ->
            val match = pattern.find(text) ?: return@forEach
            val cleaned = cleanDescription(match.groupValues[1])
            if (cleaned != null) return cleaned
        }
        return null
    }

    fun extractReference(text: String): String? {
        val match = REFERENCE_PATTERN.find(text) ?: return null
        return match.groupValues[1].trim().takeIf { it.length >= 4 }
    }

    /**
     * Parses a date/time when the notification states one explicitly. Falls back
     * to the notification post time when the date is missing or implausible.
     */
    fun extractOccurredAt(text: String, fallbackMillis: Long): Long {
        if (text.isBlank()) return fallbackMillis

        NUMERIC_DATE_PATTERN.find(text)?.let { match ->
            val first = match.groupValues[1].toIntOrNull()
            val second = match.groupValues[2].toIntOrNull()
            val year = normalizeYear(match.groupValues[3].toIntOrNull())
            if (first != null && second != null && year != null) {
                val (day, month) = normalizeDayMonth(first, second)
                if (day != null && month != null) {
                    buildMillis(
                        year = year,
                        month = month,
                        day = day,
                        hour = match.groupValues[4].toIntOrNull() ?: 0,
                        minute = match.groupValues[5].toIntOrNull() ?: 0,
                        second = match.groupValues[6].toIntOrNull() ?: 0
                    )?.let { parsed -> return validateWindow(parsed, fallbackMillis) }
                }
            }
        }

        MONTH_NAME_DATE_PATTERN.find(text)?.let { match ->
            val day = match.groupValues[1].toIntOrNull()
            val month = MONTH_NUMBERS[match.groupValues[2].lowercase(Locale.ROOT)]
            val year = match.groupValues[3].toIntOrNull()
            if (day != null && month != null && year != null) {
                buildMillis(
                    year = year,
                    month = month,
                    day = day,
                    hour = match.groupValues[4].toIntOrNull() ?: 0,
                    minute = match.groupValues[5].toIntOrNull() ?: 0,
                    second = match.groupValues[6].toIntOrNull() ?: 0
                )?.let { parsed -> return validateWindow(parsed, fallbackMillis) }
            }
        }

        return fallbackMillis
    }

    private fun cleanDescription(raw: String): String? {
        var value = raw.substringBefore('\n')
        DESCRIPTION_STOP_PHRASES.forEach { phrase ->
            val index = value.lowercase(Locale.ROOT).indexOf(phrase)
            if (index >= 0) {
                value = value.substring(0, index)
            }
        }
        value = collapse(value).trim('.', ',', ';', ':', '|', '•', '-', ' ')
        if (value.length !in 3..60) return null
        if (value.all { it.isDigit() }) return null

        val normalized = value.lowercase(Locale.ROOT)
        if (normalized in REJECTED_DESCRIPTIONS) return null
        if (REJECTED_DESCRIPTION_PREFIXES.any { normalized.startsWith(it) }) return null

        return value
    }

    private fun normalizeYear(year: Int?): Int? {
        return when {
            year == null -> null
            year in 0..99 -> 2000 + year
            year in 2000..2100 -> year
            else -> null
        }
    }

    private fun normalizeDayMonth(first: Int, second: Int): Pair<Int?, Int?> {
        if (first in 1..31 && second in 1..12) return first to second
        if (second in 1..31 && first in 1..12) return second to first
        return null to null
    }

    private fun buildMillis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int
    ): Long? {
        if (hour !in 0..23 || minute !in 0..59 || second !in 0..59) return null
        return runCatching {
            LocalDateTime.of(year, month, day, hour, minute, second)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }.getOrNull()
    }

    private fun validateWindow(parsedMillis: Long, fallbackMillis: Long): Long {
        val earliest = fallbackMillis - DATE_SANITY_BACKWARD_MILLIS
        val latest = fallbackMillis + DATE_SANITY_FORWARD_MILLIS
        return if (parsedMillis in earliest..latest) parsedMillis else fallbackMillis
    }

    private fun containsAny(haystack: String, needles: List<String>): Boolean {
        return needles.any { needle -> needle.isNotBlank() && haystack.contains(needle) }
    }
}
