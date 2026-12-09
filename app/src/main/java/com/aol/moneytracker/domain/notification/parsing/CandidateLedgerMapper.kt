package com.aol.moneytracker.domain.notification.parsing

import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.Category
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionCandidate
import com.aol.moneytracker.domain.model.TransactionType
import java.util.Locale

/**
 * Turns a confirmed candidate into the ledger row that will be inserted.
 *
 * Pure on purpose: the repository only has to check the result, so the
 * "never insert something the parser could not identify" rule is testable.
 */
object CandidateLedgerMapper {

    fun suggestedCategoryId(kind: CandidateKind, description: String?): String {
        val text = description?.lowercase(Locale.ROOT).orEmpty()
        return when (kind) {
            CandidateKind.REFUND -> "other_income"
            CandidateKind.INCOME -> incomeCategory(text)
            CandidateKind.EXPENSE -> expenseCategory(text)
            CandidateKind.TRANSFER, CandidateKind.UNKNOWN -> "other_expense"
        }
    }

    fun build(
        candidate: TransactionCandidate,
        walletId: String,
        categoryId: String,
        categoryName: String,
        title: String? = null,
        note: String? = null
    ): Transaction? {
        if (!candidate.isConfirmable) return null
        val amount = candidate.amount ?: return null
        if (amount <= 0L) return null
        if (walletId.isBlank()) return null

        val resolvedCategoryId = categoryId.trim().ifBlank {
            suggestedCategoryId(candidate.kind, candidate.description)
        }
        // A transfer row needs a destination wallet that a notification cannot
        // provide reliably in this phase.
        if (resolvedCategoryId.equals("transfer", ignoreCase = true)) return null

        val type = when (candidate.kind) {
            CandidateKind.EXPENSE -> TransactionType.EXPENSE
            CandidateKind.INCOME, CandidateKind.REFUND -> TransactionType.INCOME
            else -> return null
        }

        val resolvedCategoryName = categoryName.trim().ifBlank {
            Category.findCategory(resolvedCategoryId, type).name
        }

        val resolvedTitle = title?.trim()?.takeIf { it.isNotEmpty() }
            ?: candidate.description?.takeIf { it.isNotBlank() }
            ?: candidate.sourceLabel?.takeIf { it.isNotBlank() }
            ?: DEFAULT_TITLE

        val resolvedNote = note?.trim()?.takeIf { it.isNotEmpty() } ?: defaultNote(candidate)

        return Transaction(
            title = resolvedTitle.take(120),
            amount = amount,
            type = type,
            categoryId = resolvedCategoryId,
            categoryName = resolvedCategoryName,
            dateMillis = candidate.occurredAtMillis,
            note = resolvedNote.take(240),
            walletId = walletId,
            toWalletId = null
        )
    }

    private fun defaultNote(candidate: TransactionCandidate): String {
        val source = candidate.sourceLabel?.takeIf { it.isNotBlank() }
        val reference = candidate.reference?.takeIf { it.isNotBlank() }
        return buildString {
            append("Dari notifikasi")
            if (source != null) append(' ').append(source)
            if (reference != null) append(" • Ref: ").append(reference)
        }
    }

    private fun incomeCategory(text: String): String = when {
        containsAny(text, listOf("gaji", "salary", "payroll")) -> "salary"
        containsAny(text, listOf("bonus", "thr", "komisi")) -> "bonus"
        containsAny(text, listOf("bunga", "dividen", "investasi", "reksadana", "saham")) -> "investment"
        containsAny(text, listOf("freelance", "proyek", "project")) -> "freelance"
        containsAny(text, listOf("usaha", "bisnis", "toko", "store")) -> "business"
        else -> "other_income"
    }

    private fun expenseCategory(text: String): String = when {
        containsAny(text, FOOD_SIGNALS) -> "food"
        containsAny(text, TRANSPORT_SIGNALS) -> "transport"
        containsAny(text, BILLS_SIGNALS) -> "bills"
        containsAny(text, SHOPPING_SIGNALS) -> "shopping"
        containsAny(text, HEALTH_SIGNALS) -> "health"
        containsAny(text, EDUCATION_SIGNALS) -> "education"
        containsAny(text, ENTERTAINMENT_SIGNALS) -> "entertainment"
        else -> "other_expense"
    }

    private fun containsAny(text: String, signals: List<String>): Boolean =
        signals.any { text.contains(it) }

    private val FOOD_SIGNALS = listOf(
        "makan", "kopi", "resto", "restoran", "cafe", "kafe", "warung", "bakery",
        "food", "gofood", "grabfood", "kuliner", "minuman", "kfc"
    )
    private val TRANSPORT_SIGNALS = listOf(
        "bensin", "fuel", "pertamina", "spbu", "parkir", "tol", "transport",
        "ojek", "gojek", "grab", "taksi", "krl", "mrt", "bus", "tiket kereta"
    )
    private val BILLS_SIGNALS = listOf(
        "listrik", "pdam", "air", "internet", "tagihan", "pulsa", "telepon",
        "wifi", "bpjs", "asuransi", "langganan", "subscription"
    )
    private val SHOPPING_SIGNALS = listOf(
        "belanja", "shop", "tokopedia", "shopee", "lazada", "market",
        "minimarket", "indomaret", "alfamart", "toko"
    )
    private val HEALTH_SIGNALS = listOf(
        "obat", "apotek", "klinik", "rumah sakit", "dokter", "vitamin", "farmasi"
    )
    private val EDUCATION_SIGNALS = listOf(
        "buku", "kursus", "sekolah", "kuliah", "pendidikan", "udemy", "course"
    )
    private val ENTERTAINMENT_SIGNALS = listOf(
        "bioskop", "nonton", "game", "spotify", "netflix", "hiburan", "konser"
    )

    private const val DEFAULT_TITLE = "Transaksi"
}
