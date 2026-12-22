package com.aol.moneytracker.ai

import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.util.CurrencyFormatter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Visual answers. The model only picks a kind of block and which data it should show; every number is
 * computed here from the ledger, so a chart can never carry an invented figure.
 */
sealed interface UiBlock {
    val title: String
}

data class StatBlock(
    override val title: String,
    val value: Long,
    val isCount: Boolean,
    val caption: String,
    /** Change against the period before, in percent; null when it was not asked or cannot be told. */
    val deltaPercent: Int?,
    /** Whether a rise is good news (income) or bad (spending). */
    val risingIsGood: Boolean
) : UiBlock

enum class ChartKind { BAR, DONUT, LINE }

/** [ask] is what is sent when the slice is tapped, to dig into it. */
data class ChartSlice(val label: String, val value: Long, val ask: String?)

data class ChartBlock(
    override val title: String,
    val kind: ChartKind,
    val slices: List<ChartSlice>,
    val isIncome: Boolean
) : UiBlock {
    val total: Long get() = slices.sumOf { it.value }
}

data class TransactionsBlock(override val title: String, val items: List<Transaction>) : UiBlock

data class WalletsBlock(override val title: String, val wallets: List<AiWallet>) : UiBlock

object UiBlocks {
    const val SHOW_UI = "show_ui"
    private const val MaxBlocks = 4
    private const val Day = 86_400_000L

    fun schema(): JSONObject {
        val item = JSONObject().apply {
            put("type", "object")
            put("properties", JSONObject().apply {
                put("type", FinanceTools.enumOf("stat", "chart", "transactions", "wallets"))
                put("title", FinanceTools.str("Judul singkat blok."))
                put("metric", FinanceTools.enumOf("expense", "income", "net", "count"))
                put("compare", JSONObject().put("type", "boolean").put("description", "stat: bandingkan dengan periode sebelumnya yang sama panjang (butuh from_date dan to_date)."))
                put("chart_kind", FinanceTools.enumOf("bar", "donut", "line"))
                put("group_by", FinanceTools.enumOf("category", "wallet", "title", "day", "week", "month"))
                put("tx_type", FinanceTools.enumOf("expense", "income"))
                put("from_date", FinanceTools.str("Tanggal awal YYYY-MM-DD (inklusif)."))
                put("to_date", FinanceTools.str("Tanggal akhir YYYY-MM-DD (inklusif)."))
                put("category_id", FinanceTools.str("Filter id kategori."))
                put("wallet_id", FinanceTools.str("Filter id dompet."))
                put("query", FinanceTools.str("Filter kata di judul/catatan."))
                put("sort", FinanceTools.enumOf("newest", "largest"))
                put("limit", FinanceTools.num("transactions: jumlah baris (maks 8)."))
            })
            put("required", JSONArray(listOf("type", "title")))
        }
        return FinanceTools.tool(
            SHOW_UI,
            "Tampilkan jawaban visual di panel: kartu angka (stat), grafik (chart: donut untuk porsi per kategori/dompet, " +
                "bar untuk perbandingan, line untuk tren per hari/minggu/bulan), daftar transaksi, atau saldo dompet. " +
                "Aplikasi menghitung angkanya dari data pengguna; kamu cukup memilih jenis dan filter. " +
                "Pakai bila pengguna minta ringkasan, perbandingan, tren, 'grafik', 'diagram', atau 'tampilkan'. " +
                "Maksimal 4 blok. Setelahnya tulis 1-2 kalimat kesimpulan saja, jangan mengulang semua angka.",
            JSONObject().put("blocks", JSONObject().put("type", "array").put("items", item)),
            required = listOf("blocks")
        )
    }

    /** The blocks asked for, and a digest the model reads to write its conclusion. */
    fun build(arguments: String, data: FinanceSnapshot): Pair<List<UiBlock>, String> {
        val arr = runCatching { JSONObject(arguments).optJSONArray("blocks") }.getOrNull()
            ?: return emptyList<UiBlock>() to JSONObject().put("error", "Butuh array blocks.").toString()
        val blocks = mutableListOf<UiBlock>()
        val digest = JSONArray()
        for (i in 0 until minOf(arr.length(), MaxBlocks)) {
            val spec = arr.optJSONObject(i) ?: continue
            val block = runCatching { make(spec, data) }.getOrNull() ?: continue
            blocks += block
            digest.put(describe(block))
        }
        if (blocks.isEmpty()) return blocks to JSONObject().put("error", "Tidak ada blok yang valid.").toString()
        return blocks to JSONObject().put("shown_to_user", digest).toString()
    }

    private fun make(spec: JSONObject, data: FinanceSnapshot): UiBlock? {
        val title = spec.optString("title").trim().ifBlank { "Ringkasan" }.take(48)
        return when (spec.optString("type")) {
            "stat" -> stat(spec, title, data)
            "chart" -> chart(spec, title, data)
            "transactions" -> {
                val limit = spec.optInt("limit", 5).coerceIn(1, 8)
                val found = FinanceTools.matching(spec.also { it.remove("type") }, data)
                val sorted = if (spec.optString("sort") == "largest") found.sortedByDescending { it.amount }
                else found.sortedByDescending { it.dateMillis }
                TransactionsBlock(title, sorted.take(limit))
            }
            "wallets" -> WalletsBlock(title, data.wallets)
            else -> null
        }
    }

    private fun filtered(spec: JSONObject, data: FinanceSnapshot, type: String?): List<Transaction> {
        val copy = JSONObject(spec.toString())
        copy.remove("type")
        if (type != null) copy.put("type", type) else spec.optString("tx_type").takeIf { it.isNotBlank() }?.let { copy.put("type", it) }
        return FinanceTools.matching(copy, data).filter { !it.isTransfer }
    }

    private fun stat(spec: JSONObject, title: String, data: FinanceSnapshot): StatBlock {
        val metric = spec.optString("metric", "expense")
        fun value(list: List<Transaction>): Long = when (metric) {
            "income" -> list.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
            "net" -> list.sumOf { if (it.type == TransactionType.INCOME) it.amount else -it.amount }
            "count" -> list.size.toLong()
            else -> list.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        }
        val current = value(filtered(spec, data, null))
        var delta: Int? = null
        var caption = period(spec)
        if (spec.optBoolean("compare")) {
            val from = FinanceTools.parseDayStart(spec.optString("from_date"))
            val to = FinanceTools.parseDayEnd(spec.optString("to_date"))
            if (from != null && to != null && to > from) {
                val length = to - from + 1
                val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val before = JSONObject(spec.toString())
                    .put("from_date", fmt.format(Date(from - length)))
                    .put("to_date", fmt.format(Date(from - 1)))
                val previous = value(filtered(before, data, null))
                if (previous != 0L) delta = ((current - previous) * 100.0 / kotlin.math.abs(previous)).toInt()
                caption = "dibanding periode sebelumnya"
            }
        }
        return StatBlock(title, current, metric == "count", caption, delta, risingIsGood = metric == "income" || metric == "net")
    }

    private fun chart(spec: JSONObject, title: String, data: FinanceSnapshot): ChartBlock {
        val expense = spec.optString("tx_type") != "income"
        val list = filtered(spec, data, if (expense) "expense" else "income")
        val group = spec.optString("group_by", "category")
        val timeline = group == "day" || group == "week" || group == "month"
        val kind = when (spec.optString("chart_kind")) {
            "donut" -> ChartKind.DONUT
            "line" -> ChartKind.LINE
            "bar" -> ChartKind.BAR
            else -> if (timeline) ChartKind.LINE else ChartKind.DONUT
        }
        val noun = if (expense) "pengeluaran" else "pemasukan"
        val range = period(spec).takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
        val slices: List<ChartSlice>
        if (timeline) {
            val cal = Calendar.getInstance()
            val key = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val label = SimpleDateFormat(if (group == "month") "MMM yy" else "d MMM", Locale.getDefault())
            val grouped = list.groupBy {
                cal.timeInMillis = it.dateMillis
                when (group) {
                    "week" -> { cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek) }
                    "month" -> { cal.set(Calendar.DAY_OF_MONTH, 1) }
                }
                key.format(cal.time)
            }
            slices = grouped.entries.sortedBy { it.key }.takeLast(14).map { (k, v) ->
                ChartSlice(label.format(key.parse(k)!!), v.sumOf { it.amount }, null)
            }
        } else {
            val grouped = when (group) {
                "wallet" -> list.groupBy { data.wallet(it.walletId)?.name ?: "Tanpa dompet" }
                "title" -> list.groupBy { it.title.trim().replaceFirstChar { c -> c.uppercase() } }
                else -> list.groupBy { it.categoryName }
            }
            val sorted = grouped.entries.map { it.key to it.value.sumOf { t -> t.amount } }.sortedByDescending { it.second }
            val keep = if (kind == ChartKind.DONUT) 5 else 7
            val top = sorted.take(keep).map { (label, sum) ->
                ChartSlice(label, sum, if (group == "title") null else "Rincian $noun \"$label\"$range")
            }
            val rest = sorted.drop(keep).sumOf { it.second }
            slices = if (rest > 0) top + ChartSlice("Lain-lain", rest, null) else top
        }
        return ChartBlock(title, kind, slices, isIncome = !expense)
    }

    private fun period(spec: JSONObject): String {
        val from = spec.optString("from_date").take(10)
        val to = spec.optString("to_date").take(10)
        val fmt = SimpleDateFormat("d MMM yyyy", Locale.getDefault())
        fun nice(raw: String) = FinanceTools.parseDayStart(raw)?.let { fmt.format(Date(it)) } ?: raw
        return when {
            from.isNotBlank() && to.isNotBlank() -> if (from == to) nice(from) else "${nice(from)} – ${nice(to)}"
            from.isNotBlank() -> "sejak ${nice(from)}"
            to.isNotBlank() -> "sampai ${nice(to)}"
            else -> ""
        }
    }

    private fun describe(block: UiBlock): JSONObject = JSONObject().apply {
        put("title", block.title)
        when (block) {
            is StatBlock -> {
                put("type", "stat"); put("value", block.value)
                block.deltaPercent?.let { put("change_vs_previous_percent", it) }
            }
            is ChartBlock -> {
                put("type", "chart/${block.kind.name.lowercase()}"); put("total", block.total)
                put("items", JSONArray().also { a -> block.slices.forEach { a.put(JSONObject().put("label", it.label).put("value", it.value)) } })
            }
            is TransactionsBlock -> {
                put("type", "transactions"); put("count", block.items.size)
                put("total", block.items.sumOf { it.amount })
            }
            is WalletsBlock -> put("type", "wallets")
        }
    }

    fun rupiah(amount: Long): String = CurrencyFormatter.formatRupiah(amount)
}
