package com.aol.moneytracker.ai

import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.presentation.components.PurchasedItem
import java.util.Calendar
import java.util.Locale

/**
 * Reads a receipt without a model. Expects the OCR rows the camera builds: one printed line per
 * row, columns joined with " | ", so a name and its price stay together.
 */
object ReceiptParser {

    private val priceAtEnd = Regex("""(?:rp\.?\s*)?(\d{1,3}(?:[.,]\d{3})+|\d{3,})(?:[.,]00)?\s*$""", RegexOption.IGNORE_CASE)
    private val totalWords = listOf("grand total", "total bayar", "total belanja", "total", "jumlah", "tagihan", "amount due", "netto")
    private val skipWords = listOf(
        "subtotal", "sub total", "pajak", "ppn", "tax", "service", "diskon", "discount", "potongan", "tunai", "cash",
        "kembali", "kembalian", "change", "bayar", "dibayar", "payment", "debit", "kredit", "credit", "qris", "dpp",
        "total", "jumlah", "tagihan", "item", "qty", "telp", "tel", "npwp", "kasir", "cashier", "member", "poin", "point"
    )
    /**
     * Rows that add up the discount or the change: "Total Diskon", "Total Anda Hemat", "Diskon Total".
     * A total that only mentions a discount is still what was paid: "Total (Diskon 10%)", "Total setelah diskon".
     */
    private val notPaid = Regex(
        """\b(?:total|jumlah)[\s|:]+(?:anda\s+)?(?:diskon|discount|potongan|hemat|kembali)|""" +
            """^(?!.*\b(?:setelah|sesudah|stlh|after)\b).*\b(?:diskon|discount|potongan|hemat|kembali)\w*\b.*\b(?:total|jumlah)\b"""
    )
    private val merchantSkip = listOf("struk", "receipt", "invoice", "tanggal", "date", "alamat", "jl.", "jl ", "jalan", "kasir", "telp", "no.", "npwp", "www", "http")

    fun parse(ocr: String, data: FinanceSnapshot): TransactionDraft? {
        val rows = ocr.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (rows.isEmpty()) return null

        val merchant = rows.take(6).firstOrNull { row ->
            val letters = row.count(Char::isLetter)
            letters >= 3 && row.length in 3..40 && merchantSkip.none { row.contains(it, true) } && priceAtEnd.find(row) == null
        }?.replace(" | ", " ")?.trim().orEmpty()

        // The total: the price on a "total" row, the last one wins over "subtotal" as it sits lower.
        val total = rows.mapNotNull { row ->
            val lower = row.lowercase(Locale.ROOT)
            val hint = totalWords.firstOrNull { lower.contains(it) } ?: return@mapNotNull null
            if (lower.contains("sub")) return@mapNotNull null
            if (notPaid.containsMatchIn(lower)) return@mapNotNull null
            priceIn(row)?.let { hint to it }
        }.let { found ->
            found.firstOrNull { it.first == "grand total" || it.first == "total bayar" }?.second ?: found.lastOrNull()?.second
        }

        val items = rows.mapNotNull { row ->
            val lower = row.lowercase(Locale.ROOT)
            if (skipWords.any { lower.contains(it) }) return@mapNotNull null
            val match = priceAtEnd.find(row) ?: return@mapNotNull null
            val price = digits(match.groupValues[1]) ?: return@mapNotNull null
            var name = row.substring(0, match.range.first).replace("|", " ").trim()
            var qty = 1
            Regex("""^(\d{1,2})\s*[xX@]?\s+""").find(name)?.let { qty = it.groupValues[1].toInt(); name = name.substring(it.range.last + 1) }
            Regex("""\s(\d{1,2})\s*[xX]\s*(?:\d[\d.,]*)?\s*$""").find(name)?.let { qty = it.groupValues[1].toInt(); name = name.substring(0, it.range.first) }
            name = name.replace(Regex("""\s+\d[\d.,]*\s*$"""), "").trim()
            if (name.count(Char::isLetter) < 2) return@mapNotNull null
            PurchasedItem(name.lowercase().replaceFirstChar { it.titlecase() }, qty, (price / qty.coerceAtLeast(1)).coerceAtLeast(0))
        }.distinct()

        val amount = total ?: items.sumOf { it.subtotal }.takeIf { it > 0 } ?: return null
        val wallet = rows.firstNotNullOfOrNull { row ->
            if (Regex("""(?i)\b(qris|debit|kartu|card|e-?wallet|gopay|ovo|dana|shopeepay|tunai|cash)\b""").containsMatchIn(row)) data.findWalletIn(row) else null
        } ?: data.primaryWallet
        val title = merchant.ifBlank { "Belanja" }.let { m ->
            if (m == m.uppercase()) m.lowercase().split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.titlecase() } } else m
        }
        return TransactionDraft(
            type = TransactionType.EXPENSE,
            title = title,
            amount = amount,
            categoryId = LocalAssistant.categoryFor("$title ${items.joinToString(" ") { it.name }}", TransactionType.EXPENSE),
            walletId = wallet?.id,
            dateMillis = dateIn(rows) ?: System.currentTimeMillis(),
            items = items.filter { total == null || it.subtotal <= total }
        )
    }

    private fun priceIn(row: String): Long? = priceAtEnd.find(row)?.groupValues?.get(1)?.let(::digits)

    private fun digits(raw: String): Long? {
        val grouped = Regex("""\d{1,3}(?:[.,]\d{3})+""").matches(raw)
        return (if (grouped) raw.filter(Char::isDigit) else raw).toLongOrNull()?.takeIf { it >= 100 }
    }

    private fun dateIn(rows: List<String>): Long? {
        val dmy = Regex("""\b(\d{1,2})[/.-](\d{1,2})[/.-](\d{2,4})\b""")
        val ymd = Regex("""\b(\d{4})-(\d{1,2})-(\d{1,2})\b""")
        // The time is usually printed beside the date, otherwise on a row of its own.
        val clock = Regex("""\b([01]?\d|2[0-3])[:.]([0-5]\d)(?::[0-5]\d)?\b""")
        fun timeIn(row: String, after: Int): Pair<Int, Int>? =
            (clock.find(row, after) ?: rows.firstNotNullOfOrNull { clock.find(it)?.takeIf { _ -> it != row } })
                ?.let { it.groupValues[1].toInt() to it.groupValues[2].toInt() }
        for (row in rows) {
            ymd.find(row)?.let { m ->
                return at(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt(), timeIn(row, m.range.last + 1))
            }
            dmy.find(row)?.let { m ->
                var year = m.groupValues[3].toInt()
                if (year < 100) year += 2000
                return at(year, m.groupValues[2].toInt(), m.groupValues[1].toInt(), timeIn(row, m.range.last + 1))
            }
        }
        return null
    }

    private fun at(year: Int, month: Int, day: Int, time: Pair<Int, Int>?): Long? {
        if (month !in 1..12 || day !in 1..31 || year !in 2000..2100) return null
        val cal = Calendar.getInstance()
        val today = Calendar.getInstance()
        cal.set(year, month - 1, day, time?.first ?: 12, time?.second ?: 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val sameDay = cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
        if (sameDay) return if (time != null && !cal.after(today)) cal.timeInMillis else System.currentTimeMillis()
        if (cal.after(today)) return null
        return cal.timeInMillis
    }
}
