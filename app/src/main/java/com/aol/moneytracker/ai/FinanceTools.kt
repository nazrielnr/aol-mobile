package com.aol.moneytracker.ai

import com.aol.moneytracker.domain.model.Category
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.presentation.components.PurchasedItem
import com.aol.moneytracker.presentation.components.TransactionRichMetaCodec
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * The tools the model can call. They run silently: the user only sees which kind of work is
 * going on (a status line under the spinner), never the calls themselves.
 */
object FinanceTools {

    const val GET_WALLETS = "get_wallets"
    const val SEARCH = "search_transactions"
    const val SUMMARIZE = "summarize_transactions"
    const val PROPOSE = "propose_transactions"

    private val day = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val dayTime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    fun schemas(): JSONArray = JSONArray().apply {
        val changeTools = ChangeTools.schemas()
        for (i in 0 until changeTools.length()) put(changeTools.getJSONObject(i))
        put(UiBlocks.schema())
        put(tool(GET_WALLETS, "Daftar dompet/rekening pengguna beserta saldo terkini.", JSONObject()))
        put(
            tool(
                SEARCH,
                "Cari riwayat transaksi pengguna. Pakai untuk pertanyaan tentang transaksi tertentu, " +
                    "transaksi terakhir, pembelian di tempat tertentu, atau transaksi lama.",
                JSONObject().apply {
                    put("from_date", str("Tanggal awal YYYY-MM-DD (inklusif)."))
                    put("to_date", str("Tanggal akhir YYYY-MM-DD (inklusif)."))
                    put("type", enumOf("expense", "income", "transfer"))
                    put("category_id", str("Id kategori."))
                    put("wallet_id", str("Id dompet."))
                    put("query", str("Kata yang dicari di judul, catatan, atau rincian barang."))
                    put("min_amount", num("Nominal minimum dalam rupiah."))
                    put("max_amount", num("Nominal maksimum dalam rupiah."))
                    put("sort", enumOf("newest", "oldest", "largest", "smallest"))
                    put("limit", num("Jumlah maksimum hasil, bawaan 15, maksimal 50."))
                }
            )
        )
        put(
            tool(
                SUMMARIZE,
                "Ringkas transaksi dalam suatu periode: total pemasukan, pengeluaran, selisih, dan " +
                    "rincian per kelompok. Pakai untuk analitik, tren, dan perbandingan.",
                JSONObject().apply {
                    put("from_date", str("Tanggal awal YYYY-MM-DD (inklusif)."))
                    put("to_date", str("Tanggal akhir YYYY-MM-DD (inklusif)."))
                    put("group_by", enumOf("category", "wallet", "day", "week", "month", "title"))
                    put("type", enumOf("expense", "income"))
                },
                required = listOf("from_date", "to_date")
            )
        )
        put(
            tool(
                PROPOSE,
                "Ajukan satu atau lebih transaksi baru untuk dikonfirmasi pengguna sebelum disimpan. " +
                    "Panggil SEKALI dengan semua transaksi. Setiap transaksi punya SATU kategori: barang dari jenis " +
                    "berbeda (mis. makanan dan bensin) WAJIB jadi transaksi terpisah, masing-masing dengan kategorinya sendiri. " +
                    "Gabungkan dengan items hanya bila satu struk/satu tempat dan kategorinya sama (mis. 3 jajanan di minimarket). " +
                    "Transfer antar dompet milik pengguna memakai kind=transfer dengan wallet_id asal dan to_wallet_id tujuan.",
                JSONObject().apply {
                    put("transactions", JSONObject().apply {
                        put("type", "array")
                        put("items", JSONObject().apply {
                            put("type", "object")
                            put("properties", JSONObject().apply {
                                put("kind", enumOf("expense", "income", "transfer"))
                                put("title", str("Judul singkat yang rapi, mis. 'Nasi Padang & Es Teh' atau 'Transfer ke BNI'."))
                                put("amount", num("Total nominal dalam rupiah (bilangan bulat)."))
                                put("category_id", str("Id kategori dari daftar. Transfer memakai 'transfer'."))
                                put("wallet_id", str("Id dompet sumber (atau tujuan untuk pemasukan)."))
                                put("to_wallet_id", str("Id dompet tujuan, hanya untuk transfer."))
                                put("date", str("YYYY-MM-DD atau 'YYYY-MM-DD HH:mm'. Kosongkan untuk sekarang."))
                                put("note", str("Catatan atau komentar tambahan, opsional."))
                                put("admin_fee", num("Biaya admin transfer dalam rupiah, bila disebut (khusus transfer). Dicatat sebagai pengeluaran terpisah."))
                                put("items", JSONObject().apply {
                                    put("type", "array")
                                    put("items", JSONObject().apply {
                                        put("type", "object")
                                        put("properties", JSONObject().apply {
                                            put("name", str("Nama barang."))
                                            put("qty", num("Jumlah."))
                                            put("unit_price", num("Harga satuan rupiah."))
                                        })
                                        put("required", JSONArray(listOf("name")))
                                    })
                                })
                            })
                            put("required", JSONArray(listOf("kind", "title", "amount", "category_id")))
                        })
                    })
                },
                required = listOf("transactions")
            )
        )
    }

    /** What the status line says while a tool runs. */
    fun statusFor(name: String): AssistantStatus = when (name) {
        GET_WALLETS -> AssistantStatus.CHECKING_WALLETS
        SEARCH -> AssistantStatus.SEARCHING_HISTORY
        SUMMARIZE -> AssistantStatus.CRUNCHING_NUMBERS
        PROPOSE -> AssistantStatus.PREPARING_TRANSACTION
        ChangeTools.LIST_CATEGORIES, ChangeTools.LIST_SUBSCRIPTIONS, ChangeTools.LIST_CARD_DESIGNS,
        ChangeTools.GET_APP_SETTINGS, ChangeTools.OPEN_SCREEN -> AssistantStatus.CHECKING_WALLETS
        ChangeTools.ASK_CHOICE -> AssistantStatus.THINKING
        UiBlocks.SHOW_UI -> AssistantStatus.CRUNCHING_NUMBERS
        else -> if (ChangeTools.isChange(name)) AssistantStatus.PREPARING_CHANGE else AssistantStatus.THINKING
    }

    fun run(context: android.content.Context, name: String, arguments: String, data: FinanceSnapshot): String {
        val args = runCatching { JSONObject(arguments.ifBlank { "{}" }) }.getOrDefault(JSONObject())
        return runCatching {
            when (name) {
                GET_WALLETS -> wallets(data).toString()
                SEARCH -> search(args, data).toString()
                SUMMARIZE -> summarize(args, data).toString()
                else -> ChangeTools.read(context, name, data) ?: JSONObject().put("error", "Tool tidak dikenal: $name").toString()
            }
        }.getOrElse { JSONObject().put("error", it.message ?: "gagal").toString() }
    }

    // ------------------------------------------------------------------------------------------

    fun wallets(data: FinanceSnapshot) = JSONArray().apply {
        data.wallets.forEach { w ->
            put(JSONObject().apply {
                put("id", w.id)
                put("name", w.name)
                put("label", w.label)
                put("balance", w.balance)
            })
        }
    }

    /** Transactions fitting the filters of a search (also used to fill the visual blocks). */
    internal fun matching(args: JSONObject, data: FinanceSnapshot): List<Transaction> {
        val from = args.optString("from_date").let(::parseDayStart)
        val to = args.optString("to_date").let(::parseDayEnd)
        val type = args.optString("type").lowercase()
        val category = args.optString("category_id")
        val wallet = args.optString("wallet_id")
        val query = args.optString("query").lowercase().trim()
        val min = args.optLong("min_amount", 0L)
        val max = args.optLong("max_amount", Long.MAX_VALUE).takeIf { it > 0 } ?: Long.MAX_VALUE

        return data.transactions.filter { t ->
            (from == null || t.dateMillis >= from) &&
                (to == null || t.dateMillis <= to) &&
                when (type) {
                    "transfer" -> t.isTransfer
                    "expense" -> !t.isTransfer && t.type == TransactionType.EXPENSE
                    "income" -> t.type == TransactionType.INCOME
                    else -> true
                } &&
                (category.isBlank() || t.categoryId.equals(category, true)) &&
                (wallet.isBlank() || t.walletId.equals(wallet, true) || t.toWalletId.equals(wallet, true)) &&
                (query.isBlank() || searchableText(t).contains(query)) &&
                t.amount in min..max
        }
    }

    private fun search(args: JSONObject, data: FinanceSnapshot): JSONObject {
        val limit = args.optInt("limit", 15).coerceIn(1, 50)
        val matches = matching(args, data)
        val sorted = when (args.optString("sort")) {
            "oldest" -> matches.sortedBy { it.dateMillis }
            "largest" -> matches.sortedByDescending { it.amount }
            "smallest" -> matches.sortedBy { it.amount }
            else -> matches.sortedByDescending { it.dateMillis }
        }
        return JSONObject().apply {
            put("match_count", matches.size)
            put("total_amount", matches.sumOf { it.amount })
            put("transactions", JSONArray().apply { sorted.take(limit).forEach { put(describe(it, data)) } })
        }
    }

    private fun summarize(args: JSONObject, data: FinanceSnapshot): JSONObject {
        val from = parseDayStart(args.optString("from_date")) ?: 0L
        val to = parseDayEnd(args.optString("to_date")) ?: Long.MAX_VALUE
        val inRange = data.transactions.filter { it.dateMillis in from..to && !it.isTransfer }
        val type = args.optString("type").lowercase()
        val scoped = when (type) {
            "expense" -> inRange.filter { it.type == TransactionType.EXPENSE }
            "income" -> inRange.filter { it.type == TransactionType.INCOME }
            else -> inRange
        }
        val calendar = Calendar.getInstance()
        val groups = when (args.optString("group_by", "category")) {
            "wallet" -> scoped.groupBy { data.wallet(it.walletId)?.name ?: "Tanpa dompet" }
            "day" -> scoped.groupBy { day.format(Date(it.dateMillis)) }
            "week" -> scoped.groupBy {
                calendar.timeInMillis = it.dateMillis
                "${calendar.get(Calendar.YEAR)}-W${calendar.get(Calendar.WEEK_OF_YEAR)}"
            }
            "month" -> scoped.groupBy { SimpleDateFormat("yyyy-MM", Locale.US).format(Date(it.dateMillis)) }
            "title" -> scoped.groupBy { it.title.trim().lowercase() }
            else -> scoped.groupBy { it.categoryId }
        }
        val income = inRange.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val expense = inRange.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        return JSONObject().apply {
            put("from_date", args.optString("from_date"))
            put("to_date", args.optString("to_date"))
            put("total_income", income)
            put("total_expense", expense)
            put("net", income - expense)
            put("transaction_count", inRange.size)
            put("groups", JSONArray().apply {
                groups.entries
                    .map { (key, list) -> Triple(key, list.sumOf { it.amount }, list.size) }
                    .sortedByDescending { it.second }
                    .take(25)
                    .forEach { (key, total, count) ->
                        put(JSONObject().apply {
                            put("group", key)
                            put("total", total)
                            put("count", count)
                        })
                    }
            })
        }
    }

    private fun describe(t: Transaction, data: FinanceSnapshot) = JSONObject().apply {
        put("id", t.id)
        put("date", dayTime.format(Date(t.dateMillis)))
        put("title", t.title)
        put("amount", t.amount)
        put("type", if (t.isTransfer) "transfer" else t.type.name.lowercase())
        put("category_id", t.categoryId)
        data.wallet(t.walletId)?.let { put("wallet", it.name) }
        if (t.isTransfer) data.wallet(t.toWalletId)?.let { put("to_wallet", it.name) }
        val meta = TransactionRichMetaCodec.resolve(t)
        if (meta.items.isNotEmpty()) {
            put("items", meta.items.joinToString { "${it.qty}x ${it.name}" + if (it.unitPrice > 0) " @${it.unitPrice}" else "" })
        }
        if (meta.plainNote.isNotBlank()) put("note", meta.plainNote.take(120))
    }

    private fun searchableText(t: Transaction): String {
        val meta = TransactionRichMetaCodec.resolve(t)
        return (t.title + " " + meta.plainNote + " " + meta.items.joinToString(" ") { it.name }).lowercase()
    }

    // ------------------------------------------------------------------------------------------

    /** Turns the model's proposal into drafts, fixing what it got wrong instead of failing. */
    /** What came of a proposal: the drafts, or what is wrong with it so the model can put it right. */
    data class ProposalResult(val drafts: List<TransactionDraft>, val problems: List<String>)

    fun parseProposal(arguments: String, data: FinanceSnapshot): List<TransactionDraft> =
        parseProposalDetailed(arguments, data).drafts

    /**
     * Reads a proposal strictly: an unknown wallet or category, or a transfer without a known
     * destination, is reported back instead of being quietly replaced by a default.
     * [pendingCategories] are categories proposed in the same turn that do not exist yet.
     */
    fun parseProposalDetailed(
        arguments: String,
        data: FinanceSnapshot,
        pendingCategories: List<Category> = emptyList()
    ): ProposalResult {
        val root = runCatching { JSONObject(arguments) }.getOrNull() ?: return ProposalResult(emptyList(), listOf("Argumen bukan JSON yang valid."))
        val list = root.optJSONArray("transactions") ?: return ProposalResult(emptyList(), listOf("Kolom transactions tidak ada."))
        val primary = data.primaryWallet?.id
        val drafts = mutableListOf<TransactionDraft>()
        val problems = mutableListOf<String>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val label = o.optString("title").ifBlank { "transaksi ${i + 1}" }
            val kind = o.optString("kind").lowercase()
            val items = o.optJSONArray("items")?.let { arr ->
                (0 until arr.length()).mapNotNull { j ->
                    val it = arr.optJSONObject(j) ?: return@mapNotNull null
                    val name = it.optString("name").trim()
                    if (name.isBlank()) null
                    else PurchasedItem(name, it.optInt("qty", 1).coerceAtLeast(1), it.optLong("unit_price", 0L).coerceAtLeast(0L))
                }
            }.orEmpty()
            val amount = o.optLong("amount", 0L).takeIf { it > 0 } ?: items.sumOf { it.subtotal }
            if (amount <= 0L) { problems += "'$label': nominal harus > 0."; continue }

            val walletRaw = o.optString("wallet_id").takeIf { it.isNotBlank() && it != "null" }
            val wallet = if (walletRaw == null) primary else data.wallet(walletRaw)?.id
            if (wallet == null) { problems += "'$label': wallet_id '${walletRaw ?: "-"}' tidak dikenal; pakai id dari get_wallets."; continue }

            val toRaw = o.optString("to_wallet_id").takeIf { it.isNotBlank() && it != "null" }
            val toWallet = toRaw?.let { data.wallet(it)?.id }
            val wantsTransfer = kind == "transfer" || o.optString("category_id") == "transfer"
            if (wantsTransfer) {
                if (toWallet == null) { problems += "'$label': dompet tujuan transfer ${if (toRaw == null) "belum disebut" else "'$toRaw' tidak dikenal"}; pakai id dari get_wallets atau tanyakan ke pengguna."; continue }
                if (toWallet == wallet) { problems += "'$label': dompet asal dan tujuan sama."; continue }
            }

            val type = if (kind == "income") TransactionType.INCOME else TransactionType.EXPENSE
            val categoryRaw = o.optString("category_id").takeIf { it.isNotBlank() && it != "null" }
            val categoryId = when {
                wantsTransfer -> "transfer"
                categoryRaw == null -> Category.findCategory("", type).id
                else -> {
                    val c = Category.find(categoryRaw) ?: pendingCategories.firstOrNull { it.id.equals(categoryRaw, true) }
                    if (c == null) { problems += "'$label': kategori '$categoryRaw' tidak ada. Pakai id dari daftar, atau buat dulu dengan create_category."; continue }
                    if (c.type != type) { problems += "'$label': kategori '${c.id}' untuk ${c.type.name.lowercase()}, bukan ${type.name.lowercase()}."; continue }
                    c.id
                }
            }
            val date = parseDateTime(o.optString("date")) ?: System.currentTimeMillis()
            drafts += TransactionDraft(
                type = type,
                title = o.optString("title").trim().ifBlank { items.firstOrNull()?.name ?: "Transaksi" },
                amount = amount,
                categoryId = categoryId,
                walletId = wallet,
                toWalletId = if (wantsTransfer) toWallet else null,
                dateMillis = date,
                items = if (wantsTransfer) emptyList() else items,
                note = o.optString("note").takeIf { it != "null" }.orEmpty()
            )
            val fee = o.optLong("admin_fee", 0L)
            if (wantsTransfer && fee > 0) {
                drafts += TransactionDraft(
                    type = TransactionType.EXPENSE,
                    title = "Biaya admin transfer",
                    amount = fee,
                    categoryId = "bills",
                    walletId = wallet,
                    dateMillis = date
                )
            }
        }
        return ProposalResult(drafts, problems)
    }

    internal fun parseDateTime(raw: String): Long? {
        val s = raw.trim()
        if (s.isBlank() || s == "null") return null
        runCatching { return dayTime.parse(s)?.time }
        val dayStart = parseDayStart(s) ?: return null
        // A date without a time: today keeps the current time, other days sit at noon.
        val today = Calendar.getInstance()
        val that = Calendar.getInstance().apply { timeInMillis = dayStart }
        return if (today.get(Calendar.YEAR) == that.get(Calendar.YEAR) &&
            today.get(Calendar.DAY_OF_YEAR) == that.get(Calendar.DAY_OF_YEAR)
        ) System.currentTimeMillis() else dayStart + 12 * 3_600_000L
    }

    internal fun parseDayStart(raw: String): Long? =
        raw.trim().takeIf { it.length >= 10 }?.let { runCatching { day.parse(it.take(10))?.time }.getOrNull() }

    internal fun parseDayEnd(raw: String): Long? = parseDayStart(raw)?.plus(86_400_000L - 1)

    internal fun tool(name: String, description: String, properties: JSONObject, required: List<String> = emptyList()) =
        JSONObject().apply {
            put("type", "function")
            put("function", JSONObject().apply {
                put("name", name)
                put("description", description)
                put("parameters", JSONObject().apply {
                    put("type", "object")
                    put("properties", properties)
                    if (required.isNotEmpty()) put("required", JSONArray(required))
                })
            })
        }

    internal fun str(description: String) = JSONObject().put("type", "string").put("description", description)
    internal fun num(description: String) = JSONObject().put("type", "number").put("description", description)
    internal fun enumOf(vararg values: String) = JSONObject().put("type", "string").put("enum", JSONArray(values.toList()))
}
