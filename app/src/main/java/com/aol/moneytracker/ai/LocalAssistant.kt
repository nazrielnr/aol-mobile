package com.aol.moneytracker.ai

import com.aol.moneytracker.domain.model.Category
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.presentation.components.PurchasedItem
import com.aol.moneytracker.util.CurrencyFormatter
import java.util.Calendar

/**
 * The assistant without a model: good enough to record what was said and to answer the common
 * questions, so the app still works offline or before an LLM is set up.
 */
object LocalAssistant {

    // ------------------------------------------------------------------------------------------
    // Amounts

    data class Amount(val range: IntRange, val value: Long)

    private val amountRegex = Regex(
        """(?i)(rp\.?\s*)?(\d{1,3}(?:[.,]\d{3})+|\d+(?:[.,]\d+)?)\s*(juta|jt|ribu|rb|k|perak|rupiah)?(?![a-z0-9])"""
    )

    /** Every sum of money in [text], in order. Bare numbers under 100 are counts, not money. */
    fun amounts(text: String): List<Amount> = amountRegex.findAll(text).mapNotNull { m ->
        val hasRp = m.groupValues[1].isNotBlank()
        val raw = m.groupValues[2]
        val unit = m.groupValues[3].lowercase()
        val grouped = Regex("""\d{1,3}(?:[.,]\d{3})+""").matches(raw)
        val number = if (grouped) raw.filter(Char::isDigit).toDouble() else raw.replace(',', '.').toDoubleOrNull()
            ?: return@mapNotNull null
        val value = when (unit) {
            "juta", "jt" -> number * 1_000_000
            "ribu", "rb", "k" -> number * 1_000
            else -> number
        }.toLong()
        if (unit.isBlank() && !hasRp && value < 100) return@mapNotNull null
        if (value <= 0) null else Amount(m.range, value)
    }.toList()

    private val units = mapOf(
        "nol" to 0, "satu" to 1, "dua" to 2, "tiga" to 3, "empat" to 4, "lima" to 5,
        "enam" to 6, "tujuh" to 7, "delapan" to 8, "sembilan" to 9
    )
    private val startWords = setOf("sepuluh", "sebelas", "seratus", "seribu", "sejuta")
    private val numberWords = units.keys + setOf(
        "sepuluh", "sebelas", "seratus", "seribu", "sejuta", "belas", "puluh", "ratus", "ribu", "juta", "setengah"
    )

    /** "dua puluh lima ribu" → "25000", so spoken sums read like typed ones. */
    fun wordsToDigits(text: String): String {
        val tokens = Regex("""\S+""").findAll(text).toList()
        val out = StringBuilder()
        var i = 0
        var last = 0
        while (i < tokens.size) {
            val word = tokens[i].value.lowercase().trim(',', '.', '?', '!')
            // A spoken number starts with a digit word or a "se-" word; "ribu" after "20" is left
            // for the amount reader.
            if (word !in units.keys && word !in startWords) {
                i++
                continue
            }
            var j = i
            var total = 0.0
            var current = 0.0
            var pending = 0.0
            var half = false
            var lastMultiplier = 0.0
            while (j < tokens.size) {
                val w = tokens[j].value.lowercase().trim(',', '.', '?', '!')
                if (w !in numberWords) break
                when (w) {
                    in units.keys -> pending = units.getValue(w).toDouble()
                    "sepuluh" -> current += 10
                    "sebelas" -> current += 11
                    "seratus" -> current += 100
                    "belas" -> { current += 10 + pending; pending = 0.0 }
                    "puluh" -> { current += pending * 10; pending = 0.0 }
                    "ratus" -> { current += pending * 100; pending = 0.0 }
                    "setengah" -> if (lastMultiplier > 0 && current == 0.0 && pending == 0.0) {
                        total += lastMultiplier / 2
                    } else half = true
                    "seribu", "sejuta", "ribu", "juta" -> {
                        val multiplier = if (w.endsWith("ribu")) 1_000.0 else 1_000_000.0
                        val base = if (w.startsWith("se")) 1.0 else (current + pending).takeIf { it > 0 } ?: 1.0
                        total += (base + if (half) 0.5 else 0.0) * multiplier
                        current = 0.0; pending = 0.0; half = false
                        lastMultiplier = multiplier
                    }
                }
                j++
            }
            val value = total + current + pending + if (half) 0.5 else 0.0
            out.append(text, last, tokens[i].range.first)
            out.append(value.toLong().toString())
            last = tokens[j - 1].range.last + 1
            i = j
        }
        out.append(text, last, text.length)
        return out.toString()
    }

    // ------------------------------------------------------------------------------------------
    // Recording

    private val transferWords = Regex("""(?i)(?<![a-z])(transfer|tf|trf|kirim|ngirim|pindah\w*|top ?up|isi saldo|tarik tunai|setor)(?![a-z])""")
    private val separators = Regex("""(?i)\s*(?:,|;|\+|\bdan\b|\bsama\b|\bserta\b|\bterus\b|\btrus\b|\blalu\b|\bplus\b|\bhabis itu\b|\bkemudian\b)\s*""")
    private val walletLead = Regex("""(?i)\b(pakai|pake|pakek|via|lewat|dari|dengan|dgn|ke|ditransfer ke|masuk ke|bayar pakai|bayar pake)\s*$""")
    private val fillerLead = Regex(
        """(?i)^(?:(?:saya|aku|gue|gw|tadi|barusan|habis|abis|udah|sudah|baru|aja|cuma|yang|untuk|buat|nyatet|catat|catet|tolong|dong|beli|membeli|bayar|membayar|belanja|jajan)\s+)+"""
    )
    private val fillerAny = Regex("""(?i)\b(seharga|harganya|sebesar|senilai|totalnya|total|rupiah|rp\.?|perak)\b""")

    private val incomeWords = Regex("""(?i)\b(gaji|gajian|salary|bonus|thr|dapat|dapet|terima|nerima|menerima|pemasukan|income|cair|jual|jualan|refund|cashback|hadiah|dividen|untung|komisi|fee)\b""")

    private val spendingWords = Regex("""(?i)\b(beli|membeli|bayar|membayar|belanja|jajan)\b""")
    private val receivingWords = Regex("""(?i)\b(gaji|gajian|salary|dapat|dapet|terima|nerima|menerima|pemasukan|income|cair)\b""")

    /**
     * With both kinds of words the first one says what happened: "beli hadiah" spends money, "refund
     * belanja" brings it back. A word for receiving settles it wherever it stands: "belanja dapat cashback".
     */
    private fun soundsLikeIncome(text: String): Boolean {
        val income = incomeWords.find(text) ?: return false
        val spending = spendingWords.find(text) ?: return true
        return receivingWords.containsMatchIn(text) || income.range.first < spending.range.first
    }

    private val expenseKeywords: List<Pair<String, List<String>>> = listOf(
        "transport" to listOf("bensin", "pertalite", "pertamax", "solar", "parkir", "tol", "gojek", "goride", "gocar", "grab", "maxim", "ojek", "ojol", "angkot", "bus", "busway", "transjakarta", "krl", "kereta", "mrt", "lrt", "taksi", "taxi", "tiket pesawat", "servis motor", "servis mobil", "bengkel", "oli", "transport"),
        "food" to listOf("makan", "nasi", "padang", "ayam", "bakso", "mie", "mi ayam", "soto", "sate", "kopi", "teh", "es ", "jus", "boba", "susu", "roti", "kue", "snack", "jajan", "sarapan", "lunch", "dinner", "warteg", "warung", "resto", "restoran", "cafe", "kafe", "pizza", "burger", "kfc", "mcd", "starbucks", "martabak", "gorengan", "minum", "air mineral", "aqua", "gofood", "grabfood", "shopeefood", "seblak", "geprek", "pecel", "gado", "bubur", "nasgor", "indomie"),
        "bills" to listOf("listrik", "pln", "token", "pdam", "air pdam", "wifi", "internet", "indihome", "pulsa", "paket data", "kuota", "tagihan", "cicilan", "kos", "kost", "sewa", "kontrakan", "bpjs", "asuransi", "pajak", "iuran", "netflix", "spotify", "youtube premium", "langganan"),
        "shopping" to listOf("belanja", "baju", "celana", "sepatu", "tas", "jaket", "kaos", "mall", "pasar", "supermarket", "minimarket", "indomaret", "alfamart", "alfamidi", "superindo", "hypermart", "tokopedia", "shopee", "lazada", "skincare", "sabun", "shampo", "detergen", "galon", "gas elpiji", "sembako", "beras", "minyak goreng", "gula", "telur", "sayur", "buah", "elektronik", "hp ", "charger"),
        "entertainment" to listOf("bioskop", "nonton", "film", "game", "steam", "top up game", "diamond", "konser", "tiket konser", "karaoke", "liburan", "wisata", "hotel", "rekreasi", "main"),
        "health" to listOf("obat", "dokter", "apotek", "apotik", "klinik", "rumah sakit", "rs ", "vitamin", "periksa", "gigi", "masker", "sehat", "medical"),
        "education" to listOf("buku", "kursus", "les", "kuliah", "ukt", "spp", "sekolah", "seminar", "kelas", "udemy", "pelatihan", "fotokopi", "print", "alat tulis", "atk")
    )
    private val incomeKeywords: List<Pair<String, List<String>>> = listOf(
        "salary" to listOf("gaji", "gajian", "salary", "upah"),
        "bonus" to listOf("bonus", "thr", "hadiah", "cashback", "angpao", "angpau"),
        "investment" to listOf("dividen", "saham", "reksadana", "bunga", "crypto", "kripto", "emas", "investasi", "obligasi"),
        "freelance" to listOf("freelance", "proyek", "project", "klien", "client", "fee", "komisi", "honor"),
        "business" to listOf("jual", "jualan", "penjualan", "usaha", "toko", "omzet", "dagang", "untung")
    )

    fun categoryFor(text: String, type: TransactionType): String {
        val lower = " ${text.lowercase()} "
        val table = if (type == TransactionType.INCOME) incomeKeywords else expenseKeywords
        return table.firstOrNull { (_, words) -> words.any { lower.contains(if (it.endsWith(" ")) " $it" else it) } }?.first
            ?: if (type == TransactionType.INCOME) "other_income" else "other_expense"
    }

    /** Turns "habis makan nasi padang 10.000 dan es teh 5.000 pakai BNI" into drafts. */
    fun parseTransactions(spoken: String, data: FinanceSnapshot): List<TransactionDraft> {
        val text = wordsToDigits(spoken.trim())
        val all = amounts(text)
        if (all.isEmpty()) return emptyList()
        val date = dateIn(text)
        val primary = data.primaryWallet?.id

        // A move between two of the user's own wallets.
        if (transferWords.containsMatchIn(text)) {
            val route = transferRoute(text, data)
            if (route != null) {
                val (from, to) = route
                return listOf(
                    TransactionDraft(
                        type = TransactionType.EXPENSE,
                        title = "Transfer ke ${to.name}",
                        amount = all.first().value,
                        categoryId = "transfer",
                        walletId = from.id,
                        toWalletId = to.id,
                        dateMillis = date
                    )
                )
            }
        }

        val wallet = data.findWalletIn(text)
        val pieces = mutableListOf<Triple<String, Long, TransactionType>>()
        var carried = ""
        for (segment in text.split(separators).map(String::trim).filter(String::isNotBlank)) {
            val found = amounts(segment)
            if (found.isEmpty()) {
                // "nasi padang dan es teh 15 ribu": a name without a price joins the next one.
                val name = cleanName(segment, data)
                if (name.isNotBlank()) carried = if (carried.isBlank()) name else "$carried & $name"
                continue
            }
            var name = segment
            found.sortedByDescending { it.range.first }.forEach { name = name.removeRange(it.range) }
            name = cleanName(name, data)
            if (carried.isNotBlank()) {
                name = if (name.isBlank()) carried else "$carried & $name"
                carried = ""
            }
            val isIncome = soundsLikeIncome(segment) ||
                (pieces.isEmpty() && soundsLikeIncome(text) && found.size == all.size)
            pieces += Triple(name, found.sumOf { it.value }, if (isIncome) TransactionType.INCOME else TransactionType.EXPENSE)
        }
        if (pieces.isEmpty()) return emptyList()

        val transfer = transferWords.containsMatchIn(text)
        val groups = pieces.groupBy { (name, _, type) ->
            type to if (transfer) "other_expense" else categoryFor(name.ifBlank { text }, type)
        }
        return groups.map { (key, list) ->
            val (type, categoryId) = key
            val names = list.map { it.first.ifBlank { defaultTitle(type, categoryId) } }
            TransactionDraft(
                type = type,
                title = joinTitle(names).replaceFirstChar { it.titlecase() },
                amount = list.sumOf { it.second },
                categoryId = categoryId,
                walletId = wallet?.id ?: primary,
                dateMillis = date,
                items = if (list.size > 1) list.map { PurchasedItem(it.first.replaceFirstChar { c -> c.titlecase() }, 1, it.second) } else emptyList()
            )
        }
    }

    private fun transferRoute(text: String, data: FinanceSnapshot): Pair<AiWallet, AiWallet>? {
        val lower = text.lowercase()
        val fromMatch = Regex("""\bdari\s+(?:rekening\s+|bank\s+|akun\s+)?([a-z0-9 \-]{2,24}?)(?=\s+ke\b|\s+\d|$|,)""").find(lower)
        val toMatch = Regex("""\bke\s+(?:rekening\s+|bank\s+|akun\s+)?([a-z0-9 \-]{2,24}?)(?=\s+dari\b|\s+\d|\s+sebesar|\s+seharga|$|,)""").find(lower)
        val from = fromMatch?.let { data.findWalletIn(it.groupValues[1]) }
        val to = toMatch?.let { data.findWalletIn(it.groupValues[1]) }
        if (from != null && to != null && from.id != to.id) return from to to

        // Otherwise the wallets in the order they were said: "transfer BCA ke BNI", "top up gopay dari bca".
        val mentioned = data.wallets
            .flatMap { w -> w.aliases.mapNotNull { a -> Regex("(?<![a-z0-9])${Regex.escape(a)}(?![a-z0-9])").find(lower)?.let { w to it.range.first } } }
            .groupBy { it.first.id }
            .map { (_, hits) -> hits.minBy { it.second } }
            .sortedBy { it.second }
            .map { it.first }
        if (mentioned.size < 2) return null
        val topUp = Regex("""\b(top ?up|isi saldo)\b""").containsMatchIn(lower)
        return when {
            from != null -> from to (mentioned.firstOrNull { it.id != from.id } ?: return null)
            to != null -> (mentioned.firstOrNull { it.id != to.id } ?: return null) to to
            topUp -> mentioned[1] to mentioned[0]
            else -> mentioned[0] to mentioned[1]
        }
    }

    private fun cleanName(raw: String, data: FinanceSnapshot): String {
        var name = raw.lowercase()
        // Drop the wallet and the word that led to it: "pakai bni", "via gopay".
        data.wallets.flatMap { it.aliases }.sortedByDescending { it.length }.forEach { alias ->
            name = name.replace(Regex("(?:\\b(?:pakai|pake|pakek|via|lewat|dari|dengan|dgn|bayar pakai|bayar pake)\\s+)?(?:bank\\s+)?(?<![a-z0-9])${Regex.escape(alias)}(?![a-z0-9])"), " ")
        }
        name = name.replace(Regex("""\b(kemarin|tadi pagi|tadi siang|tadi sore|tadi malam|hari ini|barusan)\b"""), " ")
        name = fillerAny.replace(name, " ")
        name = name.replace(Regex("""\s+"""), " ").trim().trim(',', '.', '-', ':')
        name = walletLead.replace(name, "").trim()
        name = fillerLead.replace(name, "").trim()
        // "makan nasi padang" → "nasi padang", but "makan siang" stays.
        name = name.replace(Regex("""^makan\s+(?!siang|malam|pagi|sore)"""), "")
        return name.trim()
    }

    private fun joinTitle(names: List<String>): String = when (names.size) {
        1 -> names[0]
        2 -> "${names[0]} & ${names[1]}"
        3 -> "${names[0]}, ${names[1]} & ${names[2]}"
        else -> "${names[0]}, ${names[1]} & ${names.size - 2} lainnya"
    }

    private fun defaultTitle(type: TransactionType, categoryId: String): String {
        val category = Category.findCategory(categoryId, type)
        return if (category.id.startsWith("other")) {
            if (type == TransactionType.INCOME) "Pemasukan" else "Pengeluaran"
        } else category.name
    }

    private fun dateIn(text: String): Long {
        val lower = text.lowercase()
        val daysAgo = when {
            Regex("""\b(kemarin lusa|2 hari (lalu|yang lalu))\b""").containsMatchIn(lower) -> 2
            Regex("""\b(\d) hari (lalu|yang lalu)\b""").find(lower) != null ->
                Regex("""\b(\d) hari""").find(lower)!!.groupValues[1].toInt()
            Regex("""\bkemarin\b""").containsMatchIn(lower) -> 1
            else -> 0
        }
        return System.currentTimeMillis() - daysAgo * 86_400_000L
    }

    // ------------------------------------------------------------------------------------------
    // Answering

    /** A short answer to a question about the user's money, from the ledger alone. */
    fun answer(question: String, data: FinanceSnapshot): String {
        val lower = question.lowercase()
        val rp = CurrencyFormatter::formatRupiah

        if (Regex("""\b(saldo|uang ku|uangku|duit|balance|sisa)\b""").containsMatchIn(lower)) {
            if (data.wallets.isEmpty()) return "Belum ada dompet yang tercatat."
            val total = data.wallets.sumOf { it.balance }
            return buildString {
                append("Total saldomu ${rp(total)}.\n")
                data.wallets.forEach { append("• ${it.name}: ${rp(it.balance)}\n") }
            }.trim()
        }

        val (label, from, to) = periodIn(lower)
        val inRange = data.transactions.filter { it.dateMillis in from..to && !it.isTransfer }
        if (Regex("""\b(terakhir|barusan|terbaru)\b""").containsMatchIn(lower)) {
            val recent = data.transactions.sortedByDescending { it.dateMillis }.take(5)
            if (recent.isEmpty()) return "Belum ada transaksi yang tercatat."
            return "Transaksi terakhirmu:\n" + recent.joinToString("\n") {
                "• ${it.title} — ${rp(it.amount)}"
            }
        }
        if (inRange.isEmpty()) return "Belum ada transaksi $label."

        val expense = inRange.filter { it.type == TransactionType.EXPENSE }
        val income = inRange.filter { it.type == TransactionType.INCOME }
        val top = expense.groupBy { it.categoryId }
            .map { (id, list) -> Category.findCategory(id, TransactionType.EXPENSE).name to list.sumOf { it.amount } }
            .sortedByDescending { it.second }
            .take(3)
        val biggest = expense.maxByOrNull { it.amount }
        return buildString {
            append("Ringkasan $label:\n")
            append("• Pengeluaran ${rp(expense.sumOf { it.amount })} dari ${expense.size} transaksi\n")
            append("• Pemasukan ${rp(income.sumOf { it.amount })}\n")
            if (top.isNotEmpty()) append("• Paling banyak untuk ${top.joinToString { "${it.first} (${rp(it.second)})" }}\n")
            if (biggest != null) append("• Terbesar: ${biggest.title}, ${rp(biggest.amount)}")
        }.trim()
    }

    private fun periodIn(lower: String): Triple<String, Long, Long> {
        val cal = Calendar.getInstance()
        fun startOfDay(c: Calendar) = c.apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val now = System.currentTimeMillis()
        return when {
            "hari ini" in lower -> Triple("hari ini", startOfDay(cal), now)
            "kemarin" in lower -> {
                cal.add(Calendar.DAY_OF_YEAR, -1)
                val s = startOfDay(cal)
                Triple("kemarin", s, s + 86_400_000L - 1)
            }
            "minggu ini" in lower || "pekan ini" in lower -> {
                cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
                Triple("minggu ini", startOfDay(cal), now)
            }
            "bulan lalu" in lower -> {
                cal.add(Calendar.MONTH, -1); cal.set(Calendar.DAY_OF_MONTH, 1)
                val s = startOfDay(cal)
                cal.add(Calendar.MONTH, 1)
                Triple("bulan lalu", s, cal.timeInMillis - 1)
            }
            "tahun ini" in lower -> {
                cal.set(Calendar.DAY_OF_YEAR, 1)
                Triple("tahun ini", startOfDay(cal), now)
            }
            else -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                Triple("bulan ini", startOfDay(cal), now)
            }
        }
    }
}
