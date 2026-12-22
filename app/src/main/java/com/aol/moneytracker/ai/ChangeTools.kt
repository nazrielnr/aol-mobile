package com.aol.moneytracker.ai

import android.content.Context
import com.aol.moneytracker.MoneyTrackerApp
import com.aol.moneytracker.data.local.entity.toEntity
import com.aol.moneytracker.domain.model.BillingCycle
import com.aol.moneytracker.domain.model.Category
import com.aol.moneytracker.domain.model.CategoryStore
import com.aol.moneytracker.domain.model.Subscription
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.domain.model.Wallet
import com.aol.moneytracker.presentation.components.CardDesigns
import com.aol.moneytracker.presentation.components.FinLogoMapping
import com.aol.moneytracker.presentation.components.PurchasedItem
import com.aol.moneytracker.presentation.components.TransactionRichMetaCodec
import com.aol.moneytracker.presentation.screens.wallet.WalletStateHolder
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * A change to the user's data that the assistant wants made. Nothing runs until the user has
 * slid to confirm: [apply] is only called then.
 */
class PendingChange(
    val title: String,
    /** What differs, as "Label: before → after"; a line without the arrow is a plain statement. */
    val lines: List<String> = emptyList(),
    /** Deleting: shown in red. */
    val destructive: Boolean = false,
    /** What the result looks like, drawn by the confirmation sheet. */
    val preview: ChangePreview? = null,
    /** A quiet sentence under the change, e.g. what happens to related records. */
    val note: String? = null,
    val apply: suspend (Context) -> Boolean
)

/** The thing a change is about, as data; the confirmation sheet draws it the way the app does everywhere else. */
sealed interface ChangePreview {
    /** The wallet as it will be (or, for a deletion, as it was), drawn as its card. */
    data class WalletCard(val wallet: Wallet, val balance: Long) : ChangePreview
    data class SubscriptionCard(
        val name: String,
        val amount: Long,
        val cycle: BillingCycle,
        val firstDue: LocalDate,
        val walletProviderKey: String?,
        val walletName: String?
    ) : ChangePreview
    data class CategoryTag(val name: String, val iconKey: String, val income: Boolean, val categoryId: String) : ChangePreview
    data class Transactions(val items: List<Transaction>, val providerOf: Map<String, String>) : ChangePreview
    /** [on] is null for a setting that is not a switch; then [value] says what it becomes. */
    data class Setting(val key: String, val label: String, val value: String, val on: Boolean?) : ChangePreview
}

sealed interface BuiltChange {
    data class Ok(val change: PendingChange) : BuiltChange
    data class Error(val message: String) : BuiltChange
}

/**
 * The tools that change data besides adding transactions: editing and deleting transactions,
 * categories, wallets and subscriptions. Each only builds a [PendingChange].
 */
object ChangeTools {

    const val UPDATE_TRANSACTION = "update_transaction"
    const val DELETE_TRANSACTIONS = "delete_transactions"
    const val CREATE_CATEGORY = "create_category"
    const val RENAME_CATEGORY = "rename_category"
    const val DELETE_CATEGORY = "delete_category"
    const val CREATE_WALLET = "create_wallet"
    const val UPDATE_WALLET = "update_wallet"
    const val DELETE_WALLET = "delete_wallet"
    const val ADD_SUBSCRIPTION = "add_subscription"
    const val UPDATE_SUBSCRIPTION = "update_subscription"
    const val DELETE_SUBSCRIPTION = "delete_subscription"
    const val ASK_CHOICE = "ask_choice"
    const val SET_APP_SETTING = "set_app_setting"
    const val OPEN_SCREEN = "open_screen"
    const val LIST_CARD_DESIGNS = "list_card_designs"
    const val GET_APP_SETTINGS = "get_app_settings"
    const val LIST_CATEGORIES = "list_categories"
    const val LIST_SUBSCRIPTIONS = "list_subscriptions"

    private val changes = setOf(
        UPDATE_TRANSACTION, DELETE_TRANSACTIONS, CREATE_CATEGORY, RENAME_CATEGORY, DELETE_CATEGORY,
        CREATE_WALLET, UPDATE_WALLET, DELETE_WALLET, ADD_SUBSCRIPTION, UPDATE_SUBSCRIPTION, DELETE_SUBSCRIPTION,
        SET_APP_SETTING
    )

    fun isChange(name: String) = name in changes

    private val dayTime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    private fun rp(amount: Long) = "Rp" + String.format(Locale("id", "ID"), "%,d", amount)

    fun schemas(): JSONArray = JSONArray().apply {
        val t = FinanceTools
        put(t.tool(LIST_CATEGORIES, "Daftar semua kategori (bawaan dan buatan pengguna) beserta id dan jenisnya.", JSONObject()))
        put(
            t.tool(
                ASK_CHOICE,
                "Tanyakan pilihan ke pengguna sebagai tombol pintas bila permintaannya ambigu (mis. 'BCA 5000' bisa transaksi atau dompet baru, " +
                    "beberapa transaksi cocok, dompet tujuan tidak jelas). 2 sampai 4 opsi singkat. Menekan opsi mengirim 'reply' sebagai pesan pengguna. " +
                    "Hanya pakai bila memang ragu; bila jelas, langsung kerjakan.",
                JSONObject().apply {
                    put("question", t.str("Pertanyaan singkat dan ramah."))
                    put("options", JSONObject().put("type", "array").put("items", JSONObject().apply {
                        put("type", "object")
                        put("properties", JSONObject().apply {
                            put("label", t.str("Teks tombol, maks ±28 karakter."))
                            put("reply", t.str("Kalimat lengkap yang dikirim atas nama pengguna bila dipilih."))
                            put("hint", t.str("Keterangan kecil di bawah label, opsional."))
                            put("icon", t.enumOf("transaction", "income", "wallet", "subscription", "category", "edit", "delete", "settings", "other"))
                        })
                        put("required", JSONArray(listOf("label", "reply")))
                    }))
                },
                required = listOf("question", "options")
            )
        )
        put(t.tool(LIST_CARD_DESIGNS, "Daftar desain kartu dompet yang tersedia (key dan nama), untuk update_wallet.card_design.", JSONObject()))
        put(t.tool(GET_APP_SETTINGS, "Pengaturan aplikasi saat ini: tema, bahasa, penangkapan notifikasi.", JSONObject()))
        put(
            t.tool(
                OPEN_SCREEN,
                "Buka layar aplikasi untuk pengguna (tidak mengubah data). Pakai bila pengguna ingin melihat atau mengisi sendiri.",
                JSONObject().put("screen", t.enumOf(*screens.keys.toTypedArray())),
                required = listOf("screen")
            )
        )
        put(
            t.tool(
                SET_APP_SETTING, "Ubah pengaturan aplikasi (butuh konfirmasi pengguna).",
                JSONObject().apply {
                    put("setting", t.enumOf("dark_mode", "language", "notification_capture"))
                    put("value", t.str("dark_mode: on/off. language: id/en. notification_capture: on/off."))
                },
                required = listOf("setting", "value")
            )
        )
        put(t.tool(LIST_SUBSCRIPTIONS, "Daftar langganan/tagihan berulang pengguna beserta id, nominal, siklus, dan tagihan berikutnya.", JSONObject()))
        put(
            t.tool(
                UPDATE_TRANSACTION,
                "Usulkan perubahan pada SATU transaksi yang sudah ada. Dapatkan id lewat search_transactions dulu. " +
                    "Isi hanya kolom yang berubah. Pengguna harus mengonfirmasi sebelum tersimpan.",
                JSONObject().apply {
                    put("id", t.num("Id transaksi dari hasil search_transactions."))
                    put("title", t.str("Judul baru."))
                    put("amount", t.num("Nominal baru dalam rupiah."))
                    put("kind", t.enumOf("expense", "income"))
                    put("category_id", t.str("Id kategori baru."))
                    put("wallet_id", t.str("Id dompet sumber baru."))
                    put("to_wallet_id", t.str("Id dompet tujuan baru (khusus transfer)."))
                    put("date", t.str("Tanggal/waktu baru: YYYY-MM-DD atau 'YYYY-MM-DD HH:mm'."))
                    put("note", t.str("Catatan baru (mengganti yang lama)."))
                    put("items", itemsSchema(t))
                },
                required = listOf("id")
            )
        )
        put(
            t.tool(
                DELETE_TRANSACTIONS,
                "Usulkan penghapusan satu atau lebih transaksi (id dari search_transactions). Pengguna harus mengonfirmasi.",
                JSONObject().apply {
                    put("ids", JSONObject().put("type", "array").put("items", JSONObject().put("type", "number")))
                },
                required = listOf("ids")
            )
        )
        put(
            t.tool(
                CREATE_CATEGORY,
                "Buat kategori baru untuk hal yang belum punya kategori (mis. Kendaraan, Hewan Peliharaan). " +
                    "Id-nya selalu 'c_' + nama dalam huruf kecil dengan garis bawah (Hewan Peliharaan -> c_hewan_peliharaan), " +
                    "dan boleh langsung dipakai di propose_transactions pada giliran yang sama.",
                JSONObject().apply {
                    put("name", t.str("Nama kategori."))
                    put("type", t.enumOf("expense", "income"))
                    put("icon", t.enumOf(*CategoryStore.icons.toTypedArray()))
                },
                required = listOf("name", "type")
            )
        )
        put(
            t.tool(
                RENAME_CATEGORY, "Ganti nama kategori buatan pengguna (yang berawalan c_). Kategori bawaan tidak bisa diganti.",
                JSONObject().apply {
                    put("id", t.str("Id kategori, mis. c_kendaraan."))
                    put("name", t.str("Nama baru."))
                },
                required = listOf("id", "name")
            )
        )
        put(
            t.tool(
                DELETE_CATEGORY, "Hapus kategori buatan pengguna. Transaksinya tidak hilang, tampil sebagai 'Lainnya'.",
                JSONObject().put("id", t.str("Id kategori yang berawalan c_.")),
                required = listOf("id")
            )
        )
        put(
            t.tool(
                CREATE_WALLET,
                "Usulkan dompet/rekening baru. Pengguna melihat draf dan mengonfirmasi.",
                JSONObject().apply {
                    put("institution", t.str("Bank atau e-wallet, mis. 'BCA', 'GoPay', 'Tunai'."))
                    put("name", t.str("Nama tampilan khusus, opsional (mis. 'BCA Tabungan')."))
                    put("balance", t.num("Saldo awal dalam rupiah. Bawaan 0."))
                },
                required = listOf("institution")
            )
        )
        put(
            t.tool(
                UPDATE_WALLET, "Ubah nama atau saldo dompet yang ada.",
                JSONObject().apply {
                    put("id", t.str("Id dompet dari get_wallets."))
                    put("name", t.str("Nama tampilan baru."))
                    put("balance", t.num("Saldo saat ini yang diinginkan (rupiah)."))
                    put("card_design", t.str("Desain kartu: 'default' (ikut bank), 'plain' (polos), atau key dari list_card_designs."))
                    put("show_category_on_card", t.enumOf("true", "false"))
                    put("show_account_number_on_card", t.enumOf("true", "false"))
                    put("account_number", t.str("Nomor rekening yang tampil di kartu."))
                    put("type_label", t.str("Label jenis dompet, mis. 'Tabungan'."))
                    put("hide_balance", t.enumOf("true", "false"))
                },
                required = listOf("id")
            )
        )
        put(
            t.tool(
                DELETE_WALLET, "Hapus dompet. Transaksinya tetap ada tapi tidak lagi terkait dompet itu.",
                JSONObject().put("id", t.str("Id dompet.")),
                required = listOf("id")
            )
        )
        put(
            t.tool(
                ADD_SUBSCRIPTION, "Tambah langganan atau tagihan berulang (Netflix, kos, listrik).",
                JSONObject().apply {
                    put("name", t.str("Nama langganan."))
                    put("amount", t.num("Nominal per siklus (rupiah)."))
                    put("cycle", t.enumOf("weekly", "monthly", "yearly"))
                    put("first_due", t.str("Tanggal tagihan pertama/berikutnya YYYY-MM-DD."))
                    put("wallet_id", t.str("Id dompet yang membayar, opsional."))
                },
                required = listOf("name", "amount", "cycle", "first_due")
            )
        )
        put(
            t.tool(
                UPDATE_SUBSCRIPTION, "Ubah langganan yang ada (id dari list_subscriptions). Isi hanya yang berubah.",
                JSONObject().apply {
                    put("id", t.str("Id langganan."))
                    put("name", t.str("Nama baru."))
                    put("amount", t.num("Nominal baru."))
                    put("cycle", t.enumOf("weekly", "monthly", "yearly"))
                    put("first_due", t.str("Tanggal tagihan YYYY-MM-DD."))
                    put("wallet_id", t.str("Id dompet pembayar."))
                },
                required = listOf("id")
            )
        )
        put(
            t.tool(
                DELETE_SUBSCRIPTION, "Hapus langganan.",
                JSONObject().put("id", t.str("Id langganan.")),
                required = listOf("id")
            )
        )
    }

    /** Reads the options of an ask_choice call; null if it is not usable. */
    fun parseChoice(arguments: String): AssistantEvent.Choices? {
        val o = runCatching { JSONObject(arguments) }.getOrNull() ?: return null
        val question = o.optString("question").trim()
        val arr = o.optJSONArray("options") ?: return null
        val options = (0 until arr.length()).mapNotNull { i ->
            val x = arr.optJSONObject(i) ?: return@mapNotNull null
            val label = x.optString("label").trim()
            val reply = x.optString("reply").trim().ifBlank { label }
            if (label.isBlank()) null else AssistantChoice(
                label.take(40), reply,
                x.optString("hint").trim().takeIf { it.isNotBlank() && it != "null" }?.take(60),
                x.optString("icon").takeIf { it.isNotBlank() && it != "null" }
            )
        }.take(4)
        return if (question.isBlank() || options.size < 2) null else AssistantEvent.Choices(question, options)
    }

    private fun itemsSchema(t: FinanceTools) = JSONObject().apply {
        put("type", "array")
        put("items", JSONObject().apply {
            put("type", "object")
            put("properties", JSONObject().apply {
                put("name", t.str("Nama barang."))
                put("qty", t.num("Jumlah."))
                put("unit_price", t.num("Harga satuan."))
            })
            put("required", JSONArray(listOf("name")))
        })
    }

    /** Reads for the tools above that only look. */
    private val screens = linkedMapOf(
        "settings" to "Pengaturan",
        "subscriptions" to "Langganan",
        "add_wallet" to "Tambah dompet",
        "transfer_between_wallets" to "Transfer antar dompet",
        "add_transaction" to "Catat transaksi manual",
        "notifications" to "Notifikasi",
        "transaction_candidates" to "Transaksi dari notifikasi",
        "scan_receipt" to "Pindai struk"
    )

    /** Opens a screen for the user; nothing is changed, so it needs no confirmation. */
    fun openScreen(context: Context, args: JSONObject): String {
        val key = args.optString("screen")
        val label = screens[key] ?: return JSONObject().put("error", "Layar tidak dikenal: $key").toString()
        val c = context.applicationContext
        fun go(cls: Class<*>) = c.startActivity(android.content.Intent(c, cls).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        when (key) {
            "settings" -> go(com.aol.moneytracker.SettingsActivity::class.java)
            "subscriptions" -> go(com.aol.moneytracker.SubscriptionsActivity::class.java)
            "add_wallet" -> go(com.aol.moneytracker.AddWalletActivity::class.java)
            "transfer_between_wallets" -> go(com.aol.moneytracker.TransferWalletActivity::class.java)
            "add_transaction" -> go(com.aol.moneytracker.AddTransactionActivity::class.java)
            "notifications" -> go(com.aol.moneytracker.NotificationActivity::class.java)
            "transaction_candidates" -> go(com.aol.moneytracker.TransactionCandidatesActivity::class.java)
            "scan_receipt" -> go(com.aol.moneytracker.ReceiptCameraActivity::class.java)
        }
        return JSONObject().put("opened", label).toString()
    }

    private fun designLabel(design: String?): String = when {
        design == null -> "Ikut bank"
        design == CardDesigns.PLAIN -> "Polos"
        design.startsWith("file:") -> "Foto sendiri"
        else -> CardDesigns.all.firstOrNull { CardDesigns.of(it) == design }?.label ?: design
    }

    fun read(context: Context, name: String, data: FinanceSnapshot): String? = when (name) {
        LIST_CARD_DESIGNS -> JSONArray().apply {
            put(JSONObject().put("key", "default").put("label", "Ikut bank"))
            put(JSONObject().put("key", "plain").put("label", "Polos"))
            CardDesigns.all.forEach { put(JSONObject().put("key", it.key).put("label", it.label)) }
        }.toString()
        GET_APP_SETTINGS -> JSONObject()
            .put("dark_mode", com.aol.moneytracker.util.ThemeManager.isDarkMode.value)
            .put("language", com.aol.moneytracker.util.LanguageManager.currentLanguage.value.code)
            .put("notification_capture", com.aol.moneytracker.notification.NotificationCapturePreferences.isEnabled())
            .toString()
        LIST_CATEGORIES -> JSONArray().apply {
            (Category.expense() + Category.income()).forEach {
                put(JSONObject().put("id", it.id).put("name", it.customName ?: it.name)
                    .put("type", it.type.name.lowercase()).put("custom", it.isCustom))
            }
        }.toString()
        LIST_SUBSCRIPTIONS -> JSONArray().apply {
            val today = LocalDate.now()
            data.subscriptions.forEach {
                put(JSONObject().put("id", it.id).put("name", it.name).put("amount", it.amount)
                    .put("cycle", it.cycle.name.lowercase()).put("next_due", it.nextDue(today).toString())
                    .apply { data.wallet(it.walletId)?.let { w -> put("wallet", w.name) } })
            }
        }.toString()
        else -> null
    }

    suspend fun build(context: Context, name: String, args: JSONObject, data: FinanceSnapshot): BuiltChange =
        runCatching {
            when (name) {
                UPDATE_TRANSACTION -> updateTransaction(context, args, data)
                DELETE_TRANSACTIONS -> deleteTransactions(args, data)
                CREATE_CATEGORY -> createCategory(args)
                RENAME_CATEGORY -> renameCategory(args)
                DELETE_CATEGORY -> deleteCategory(args)
                CREATE_WALLET -> createWallet(context, args)
                UPDATE_WALLET -> updateWallet(context, args, data)
                DELETE_WALLET -> deleteWallet(context, args, data)
                ADD_SUBSCRIPTION -> addSubscription(args, data)
                UPDATE_SUBSCRIPTION -> updateSubscription(args, data)
                DELETE_SUBSCRIPTION -> deleteSubscription(args, data)
                SET_APP_SETTING -> setAppSetting(args)
                else -> BuiltChange.Error("Tool tidak dikenal: $name")
            }
        }.getOrElse { BuiltChange.Error(it.message ?: "Gagal menyiapkan perubahan.") }

    private fun err(message: String) = BuiltChange.Error(message)

    private fun app(context: Context) = context.applicationContext as MoneyTrackerApp

    // ---- transactions ----------------------------------------------------------------------

    private fun updateTransaction(context: Context, a: JSONObject, data: FinanceSnapshot): BuiltChange {
        val id = a.optLong("id", -1)
        val old = data.transactions.firstOrNull { it.id == id } ?: return err("Transaksi dengan id $id tidak ditemukan. Cari dulu dengan search_transactions.")
        var t = old
        val lines = mutableListOf<String>()
        a.optString("title").trim().takeIf { it.isNotBlank() && it != "null" && it != old.title }?.let {
            lines += "Judul: ${old.title} → $it"; t = t.copy(title = it)
        }
        a.optLong("amount", 0L).takeIf { it > 0 && it != old.amount }?.let {
            lines += "Nominal: ${rp(old.amount)} → ${rp(it)}"; t = t.copy(amount = it)
        }
        if (!old.isTransfer) {
            val kind = a.optString("kind").lowercase()
            val type = when (kind) { "income" -> TransactionType.INCOME; "expense" -> TransactionType.EXPENSE; else -> old.type }
            if (type != old.type) { lines += "Jenis: ${old.type.name.lowercase()} → ${type.name.lowercase()}"; t = t.copy(type = type) }
            a.optString("category_id").takeIf { it.isNotBlank() && it != "null" }?.let { raw ->
                val c = Category.find(raw) ?: return err("Kategori '$raw' tidak ada. Pakai list_categories atau buat dengan create_category.")
                if (c.type != t.type) return err("Kategori '${c.id}' untuk jenis ${c.type.name.lowercase()}, bukan ${t.type.name.lowercase()}.")
                if (c.id != old.categoryId) {
                    lines += "Kategori: ${Category.displayName(context, old.categoryId)} → ${c.customName ?: context.getString(c.nameRes)}"
                    t = t.copy(categoryId = c.id, categoryName = c.customName ?: context.getString(c.nameRes))
                }
            }
        }
        a.optString("wallet_id").takeIf { it.isNotBlank() && it != "null" }?.let { raw ->
            val w = data.wallet(raw) ?: return err("Dompet '$raw' tidak dikenal. Pakai get_wallets.")
            if (w.id != old.walletId) { lines += "Dompet: ${data.wallet(old.walletId)?.name ?: "-"} → ${w.name}"; t = t.copy(walletId = w.id) }
        }
        if (old.isTransfer) a.optString("to_wallet_id").takeIf { it.isNotBlank() && it != "null" }?.let { raw ->
            val w = data.wallet(raw) ?: return err("Dompet tujuan '$raw' tidak dikenal.")
            if (w.id == t.walletId) return err("Dompet asal dan tujuan transfer tidak boleh sama.")
            if (w.id != old.toWalletId) { lines += "Tujuan: ${data.wallet(old.toWalletId)?.name ?: "-"} → ${w.name}"; t = t.copy(toWalletId = w.id) }
        }
        a.optString("date").takeIf { it.isNotBlank() && it != "null" }?.let { raw ->
            val millis = FinanceTools.parseDateTime(raw) ?: return err("Format tanggal '$raw' salah. Pakai YYYY-MM-DD atau YYYY-MM-DD HH:mm.")
            if (millis != old.dateMillis) { lines += "Waktu: ${dayTime.format(Date(old.dateMillis))} → ${dayTime.format(Date(millis))}"; t = t.copy(dateMillis = millis) }
        }
        val hasItems = a.has("items") && !a.isNull("items")
        val hasNote = a.has("note") && !a.isNull("note")
        if (hasItems || hasNote) {
            val meta = TransactionRichMetaCodec.resolve(old)
            val items = if (hasItems) parseItems(a.optJSONArray("items")) else meta.items
            val note = if (hasNote) a.optString("note") else meta.plainNote
            val encoded = TransactionRichMetaCodec.encode(if (old.isTransfer) emptyList() else items, meta.location, note)
            if (encoded != old.note) {
                if (hasItems) lines += "Rincian barang: ${items.joinToString { "${it.qty}x ${it.name}" }.ifBlank { "dikosongkan" }}"
                if (hasNote) lines += "Catatan: ${note.ifBlank { "dikosongkan" }}"
                t = t.copy(note = encoded)
            }
        }
        if (lines.isEmpty()) return err("Tidak ada yang berbeda dari transaksi saat ini.")
        val result = t
        return BuiltChange.Ok(
            PendingChange("Ubah transaksi “${old.title}”", lines, preview = ChangePreview.Transactions(listOf(result), providers(data, listOf(result)))) { ctx ->
                val app = app(ctx)
                val ok = runCatching { withContext(Dispatchers.IO) { app.repository.updateTransaction(result) } }.isSuccess
                if (ok) WalletStateHolder.applyTransactionEffect(ctx, result)
                ok
            }
        )
    }

    private fun providers(data: FinanceSnapshot, list: List<Transaction>): Map<String, String> =
        list.flatMap { listOfNotNull(it.walletId, it.toWalletId) }.distinct()
            .mapNotNull { id -> data.wallet(id)?.let { id to it.providerKey } }.toMap()

    private fun parseItems(arr: JSONArray?): List<PurchasedItem> = (0 until (arr?.length() ?: 0)).mapNotNull { j ->
        val it = arr!!.optJSONObject(j) ?: return@mapNotNull null
        val name = it.optString("name").trim()
        if (name.isBlank()) null else PurchasedItem(name, it.optInt("qty", 1).coerceAtLeast(1), it.optLong("unit_price", 0L).coerceAtLeast(0L))
    }

    private fun deleteTransactions(a: JSONObject, data: FinanceSnapshot): BuiltChange {
        val ids = a.optJSONArray("ids") ?: return err("ids kosong.")
        val found = (0 until ids.length()).mapNotNull { i -> data.transactions.firstOrNull { it.id == ids.optLong(i, -1) } }.distinctBy { it.id }
        if (found.isEmpty()) return err("Tidak ada transaksi dengan id itu. Cari dulu dengan search_transactions.")
        return BuiltChange.Ok(
            PendingChange(
                if (found.size == 1) "Hapus transaksi" else "Hapus ${found.size} transaksi",
                emptyList(),
                destructive = true,
                preview = ChangePreview.Transactions(found, providers(data, found))
            ) { ctx ->
                val app = app(ctx)
                runCatching { withContext(Dispatchers.IO) { found.forEach { app.repository.deleteTransaction(it.id) } } }.isSuccess
            }
        )
    }

    // ---- categories --------------------------------------------------------------------------

    private fun createCategory(a: JSONObject): BuiltChange {
        val name = a.optString("name").trim()
        if (name.isBlank()) return err("Nama kategori kosong.")
        val type = if (a.optString("type").lowercase() == "income") TransactionType.INCOME else TransactionType.EXPENSE
        val builtIn = (Category.EXPENSE_CATEGORIES + Category.INCOME_CATEGORIES).firstOrNull {
            it.type == type && it.name.equals(name, ignoreCase = true)
        }
        if (builtIn != null) return err("Sudah ada kategori bawaan '${builtIn.name}' (id ${builtIn.id}). Pakai itu.")
        CategoryStore.find(name, type)?.let { return err("Kategori '${it.customName}' sudah ada, id-nya ${it.id}.") }
        val icon = a.optString("icon").takeIf { it in CategoryStore.icons } ?: "more_horiz"
        return BuiltChange.Ok(
            PendingChange("Buat kategori baru", preview = ChangePreview.CategoryTag(name, icon, type == TransactionType.INCOME, CategoryStore.idFor(name))) {
                CategoryStore.add(name, type, icon); true
            }
        )
    }

    private fun customOf(a: JSONObject): Category? = CategoryStore.customs.value.firstOrNull { it.id.equals(a.optString("id"), true) }

    private fun renameCategory(a: JSONObject): BuiltChange {
        val c = customOf(a) ?: return err("Hanya kategori buatan pengguna (id berawalan c_) yang bisa diganti namanya.")
        val name = a.optString("name").trim()
        if (name.isBlank()) return err("Nama baru kosong.")
        return BuiltChange.Ok(PendingChange("Ganti nama kategori", listOf("Nama: ${c.customName} → $name"), preview = ChangePreview.CategoryTag(name, c.iconKey, c.type == TransactionType.INCOME, c.id)) { CategoryStore.rename(c.id, name) })
    }

    private fun deleteCategory(a: JSONObject): BuiltChange {
        val c = customOf(a) ?: return err("Hanya kategori buatan pengguna (id berawalan c_) yang bisa dihapus.")
        return BuiltChange.Ok(
            PendingChange(
                "Hapus kategori", destructive = true,
                preview = ChangePreview.CategoryTag(c.customName ?: c.name, c.iconKey, c.type == TransactionType.INCOME, c.id),
                note = "Transaksi dengan kategori ini akan tampil sebagai Lainnya."
            ) {
                CategoryStore.remove(c.id)
            }
        )
    }

    // ---- wallets -----------------------------------------------------------------------------

    private fun createWallet(context: Context, a: JSONObject): BuiltChange {
        val query = a.optString("institution").trim()
        if (query.isBlank()) return err("institution kosong.")
        val institution = FinLogoMapping.resolveInstitution(query)
        val name = a.optString("name").trim().takeIf { it.isNotBlank() && it != "null" }
        val balance = a.optLong("balance", 0L).coerceAtLeast(0L)
        val wallet = Wallet(
            id = "${institution.id}_${System.currentTimeMillis()}",
            providerKey = institution.id,
            customName = name,
            openingBalance = balance
        )
        return BuiltChange.Ok(
            PendingChange("Tambah dompet baru", preview = ChangePreview.WalletCard(wallet, balance)) { ctx ->
                runCatching { withContext(Dispatchers.IO) { app(ctx).walletRepository.insertWallet(wallet) } }.isSuccess
            }
        )
    }

    private suspend fun updateWallet(context: Context, a: JSONObject, data: FinanceSnapshot): BuiltChange {
        val current = data.wallet(a.optString("id")) ?: return err("Dompet tidak dikenal. Pakai get_wallets.")
        val stored = app(context).walletRepository.getWalletWithBalance(current.id) ?: return err("Dompet tidak ditemukan.")
        val lines = mutableListOf<String>()
        var wallet = stored.wallet
        a.optString("name").trim().takeIf { it.isNotBlank() && it != "null" }?.let {
            lines += "Nama: ${current.name} → $it"; wallet = wallet.copy(customName = it)
        }
        var desired = stored.balance
        if (a.has("balance") && !a.isNull("balance")) {
            desired = a.optLong("balance").coerceAtLeast(0L)
            if (desired != stored.balance) lines += "Saldo: ${rp(stored.balance)} → ${rp(desired)}"
        }
        a.optString("card_design").trim().takeIf { it.isNotBlank() && it != "null" }?.let { raw ->
            val design: String? = when (raw.lowercase()) {
                "default", "bawaan" -> null
                "plain", "polos" -> CardDesigns.PLAIN
                else -> CardDesigns.all.firstOrNull { it.key.equals(raw, true) || it.label.equals(raw, true) }?.let { CardDesigns.of(it) }
                    ?: return err("Desain '$raw' tidak ada. Pakai key dari list_card_designs.")
            }
            if (design != wallet.cardDesign) {
                lines += "Desain kartu: ${designLabel(wallet.cardDesign)} → ${designLabel(design)}"
                wallet = wallet.copy(cardDesign = design)
            }
        }
        fun flag(key: String) = a.optString(key).lowercase().takeIf { it == "true" || it == "false" }?.toBooleanStrict()
        flag("show_category_on_card")?.takeIf { it != wallet.showCategoryOnCard }?.let {
            lines += "Jenis di kartu: ${if (it) "tampil" else "disembunyikan"}"; wallet = wallet.copy(showCategoryOnCard = it)
        }
        flag("show_account_number_on_card")?.takeIf { it != wallet.showAccountNumberOnCard }?.let {
            lines += "Nomor rekening di kartu: ${if (it) "tampil" else "disembunyikan"}"; wallet = wallet.copy(showAccountNumberOnCard = it)
        }
        flag("hide_balance")?.takeIf { it != wallet.isBalanceHidden }?.let {
            lines += "Saldo: ${if (it) "disembunyikan" else "ditampilkan"}"; wallet = wallet.copy(isBalanceHidden = it)
        }
        a.optString("account_number").trim().takeIf { it.isNotBlank() && it != "null" && it != wallet.customAccountNumber }?.let {
            lines += "Nomor rekening: ${wallet.customAccountNumber ?: "-"} → $it"; wallet = wallet.copy(customAccountNumber = it)
        }
        a.optString("type_label").trim().takeIf { it.isNotBlank() && it != "null" && it != wallet.customType }?.let {
            lines += "Jenis: ${wallet.customType ?: "-"} → $it"; wallet = wallet.copy(customType = it)
        }
        if (lines.isEmpty()) return err("Tidak ada yang berbeda dari dompet saat ini.")
        val final = wallet
        return BuiltChange.Ok(
            PendingChange("Ubah dompet ${current.name}", lines, preview = ChangePreview.WalletCard(final, desired)) { ctx ->
                runCatching { withContext(Dispatchers.IO) { app(ctx).walletRepository.updateWallet(final, desired) } }.isSuccess
            }
        )
    }

    private suspend fun deleteWallet(context: Context, a: JSONObject, data: FinanceSnapshot): BuiltChange {
        val w = data.wallet(a.optString("id")) ?: return err("Dompet tidak dikenal. Pakai get_wallets.")
        val stored = app(context).walletRepository.getWalletWithBalance(w.id) ?: return err("Dompet tidak ditemukan.")
        if (data.wallets.size <= 1) return err("Ini dompet terakhir; minimal harus ada satu dompet.")
        return BuiltChange.Ok(
            PendingChange(
                "Hapus dompet",
                destructive = true,
                preview = ChangePreview.WalletCard(stored.wallet, stored.balance),
                note = "Transaksinya tetap ada, tapi tidak lagi terkait dompet ini."
            ) { ctx -> withContext(Dispatchers.IO) { runCatching { app(ctx).walletRepository.deleteWallet(w.id) }.getOrDefault(false) } }
        )
    }

    // ---- app settings ------------------------------------------------------------------------

    private fun setAppSetting(a: JSONObject): BuiltChange {
        val value = a.optString("value").trim().lowercase()
        val on = value in setOf("on", "true", "ya", "aktif", "nyala", "dark", "gelap")
        val off = value in setOf("off", "false", "tidak", "mati", "nonaktif", "light", "terang")
        return when (a.optString("setting")) {
            "dark_mode" -> {
                if (!on && !off) return err("value harus on atau off.")
                BuiltChange.Ok(PendingChange("Ganti tema", preview = ChangePreview.Setting("dark_mode", "Tema gelap", if (on) "Nyala" else "Mati", on)) { ctx ->
                    com.aol.moneytracker.util.ThemeManager.setDarkMode(ctx, on); true
                })
            }
            "language" -> {
                val language = com.aol.moneytracker.util.AppLanguage.entries.firstOrNull {
                    value == it.code || value.startsWith(it.name.lowercase()) || (it.code == "in" && value == "id")
                } ?: return err("language harus id atau en.")
                BuiltChange.Ok(PendingChange("Ganti bahasa", preview = ChangePreview.Setting("language", "Bahasa aplikasi", language.name.lowercase().replaceFirstChar { it.uppercase() }, null)) { ctx ->
                    com.aol.moneytracker.util.LanguageManager.setLanguage(ctx, language); true
                })
            }
            "notification_capture" -> {
                if (!on && !off) return err("value harus on atau off.")
                BuiltChange.Ok(PendingChange("Penangkapan notifikasi", preview = ChangePreview.Setting("notification_capture", "Baca notifikasi bank", if (on) "Nyala" else "Mati", on)) { ctx ->
                    com.aol.moneytracker.notification.NotificationCapturePreferences.setEnabled(ctx, on); true
                })
            }
            else -> err("setting tidak dikenal.")
        }
    }

    // ---- subscriptions -----------------------------------------------------------------------

    private fun cycleOf(raw: String): BillingCycle? = when (raw.lowercase()) {
        "weekly", "mingguan" -> BillingCycle.WEEKLY
        "monthly", "bulanan" -> BillingCycle.MONTHLY
        "yearly", "tahunan" -> BillingCycle.YEARLY
        else -> null
    }

    private fun cycleLabel(c: BillingCycle) = when (c) {
        BillingCycle.WEEKLY -> "mingguan"; BillingCycle.MONTHLY -> "bulanan"; BillingCycle.YEARLY -> "tahunan"
    }

    private fun addSubscription(a: JSONObject, data: FinanceSnapshot): BuiltChange {
        val name = a.optString("name").trim()
        val amount = a.optLong("amount", 0L)
        if (name.isBlank() || amount <= 0) return err("Langganan butuh name dan amount > 0.")
        val cycle = cycleOf(a.optString("cycle")) ?: return err("cycle harus weekly, monthly, atau yearly.")
        val due = runCatching { LocalDate.parse(a.optString("first_due").take(10)) }.getOrNull() ?: return err("first_due harus YYYY-MM-DD.")
        val wallet = a.optString("wallet_id").takeIf { it.isNotBlank() && it != "null" }?.let {
            (data.wallet(it) ?: return err("Dompet '$it' tidak dikenal.")).id
        }
        val sub = Subscription(UUID.randomUUID().toString(), name, amount, cycle, due, wallet, System.currentTimeMillis())
        return BuiltChange.Ok(
            PendingChange("Tambah langganan", preview = subscriptionPreview(sub, data)) { ctx -> saveSubscription(ctx, sub) }
        )
    }

    private fun subscriptionPreview(s: Subscription, data: FinanceSnapshot): ChangePreview.SubscriptionCard {
        val w = data.wallet(s.walletId)
        return ChangePreview.SubscriptionCard(s.name, s.amount, s.cycle, s.firstDue, w?.providerKey, w?.name)
    }

    private fun subscriptionOf(a: JSONObject, data: FinanceSnapshot) =
        data.subscriptions.firstOrNull { it.id == a.optString("id") }

    private fun updateSubscription(a: JSONObject, data: FinanceSnapshot): BuiltChange {
        val old = subscriptionOf(a, data) ?: return err("Langganan tidak ditemukan. Pakai list_subscriptions.")
        var s = old
        val lines = mutableListOf<String>()
        a.optString("name").trim().takeIf { it.isNotBlank() && it != "null" && it != old.name }?.let { lines += "Nama: ${old.name} → $it"; s = s.copy(name = it) }
        a.optLong("amount", 0L).takeIf { it > 0 && it != old.amount }?.let { lines += "Nominal: ${rp(old.amount)} → ${rp(it)}"; s = s.copy(amount = it) }
        a.optString("cycle").takeIf { it.isNotBlank() && it != "null" }?.let { raw ->
            val c = cycleOf(raw) ?: return err("cycle harus weekly, monthly, atau yearly.")
            if (c != old.cycle) { lines += "Siklus: ${cycleLabel(old.cycle)} → ${cycleLabel(c)}"; s = s.copy(cycle = c) }
        }
        a.optString("first_due").takeIf { it.isNotBlank() && it != "null" }?.let { raw ->
            val d = runCatching { LocalDate.parse(raw.take(10)) }.getOrNull() ?: return err("first_due harus YYYY-MM-DD.")
            if (d != old.firstDue) { lines += "Tagihan: ${old.firstDue} → $d"; s = s.copy(firstDue = d) }
        }
        a.optString("wallet_id").takeIf { it.isNotBlank() && it != "null" }?.let { raw ->
            val w = data.wallet(raw) ?: return err("Dompet '$raw' tidak dikenal.")
            if (w.id != old.walletId) { lines += "Dompet: ${data.wallet(old.walletId)?.name ?: "-"} → ${w.name}"; s = s.copy(walletId = w.id) }
        }
        if (lines.isEmpty()) return err("Tidak ada yang berbeda dari langganan saat ini.")
        val result = s
        return BuiltChange.Ok(PendingChange("Ubah langganan ${old.name}", lines, preview = subscriptionPreview(result, data)) { ctx -> saveSubscription(ctx, result) })
    }

    private fun deleteSubscription(a: JSONObject, data: FinanceSnapshot): BuiltChange {
        val s = subscriptionOf(a, data) ?: return err("Langganan tidak ditemukan. Pakai list_subscriptions.")
        return BuiltChange.Ok(
            PendingChange("Hapus langganan", destructive = true, preview = subscriptionPreview(s, data)) { ctx ->
                runCatching { withContext(Dispatchers.IO) { app(ctx).database.subscriptionDao().deleteById(s.id) } }.isSuccess
            }
        )
    }

    private suspend fun saveSubscription(ctx: Context, s: Subscription) =
        runCatching { withContext(Dispatchers.IO) { app(ctx).database.subscriptionDao().save(s.toEntity()) } }.isSuccess
}
