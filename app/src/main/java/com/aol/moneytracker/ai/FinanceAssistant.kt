package com.aol.moneytracker.ai

import android.content.Context
import com.aol.moneytracker.domain.model.Category
import com.aol.moneytracker.domain.model.CategoryStore
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.util.AppLanguage
import com.aol.moneytracker.util.LanguageManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** What the assistant is busy with, for the line under the spinner. */
enum class AssistantStatus {
    THINKING,
    STILL_THINKING,
    CHECKING_WALLETS,
    SEARCHING_HISTORY,
    CRUNCHING_NUMBERS,
    PREPARING_TRANSACTION,
    PREPARING_CHANGE,
    READING_RECEIPT,
    WRITING
}

/** One shortcut button the assistant offers when a request could mean several things. */
data class AssistantChoice(val label: String, val reply: String, val hint: String? = null, val icon: String? = null)

sealed interface AssistantEvent {
    /** [status] null: spin without words. */
    data class Status(val status: AssistantStatus?) : AssistantEvent
    data class TextDelta(val text: String) : AssistantEvent
    data class Proposal(val drafts: List<TransactionDraft>, val message: String) : AssistantEvent
    /**
     * Changes to the user's data (edit, delete, wallets, subscriptions, categories) waiting for a
     * confirmation. [then] are transactions to confirm after them, which may use a category made by them.
     */
    /** The assistant is unsure and offers shortcuts; each option sends its [AssistantChoice.reply] when tapped. */
    data class Blocks(val blocks: List<UiBlock>) : AssistantEvent
    data class Choices(val question: String, val options: List<AssistantChoice>) : AssistantEvent
    data class Changes(
        val changes: List<PendingChange>,
        val then: List<TransactionDraft>,
        val message: String
    ) : AssistantEvent
    data class Answer(val text: String) : AssistantEvent
    data class Failure(val message: String) : AssistantEvent
}

/**
 * The finance assistant. One session keeps the conversation, so a follow-up ("yang kemarin
 * berapa?") is understood. It asks the LLM when one is set up, letting it read the ledger through
 * [FinanceTools]; without one, or when the network is down, [LocalAssistant] answers instead.
 */
class AssistantSession(context: Context) {

    private val context = context.applicationContext
    private val messages = JSONArray()
    private var offlineNoted = false
    private var pendingNote: String? = null

    /**
     * What the user did with what was proposed ("saved", "cancelled", "wants to redo"). It rides along
     * with their next message, so a correction ("no, it was 20 thousand") is understood in context.
     */
    fun reportOutcome(note: String) {
        pendingNote = listOfNotNull(pendingNote, note).joinToString(" ")
    }

    fun ask(userText: String): Flow<AssistantEvent> = channelFlow {
        send(AssistantEvent.Status(null))
        val data = FinanceSnapshot.load(context)
        val config = AiSettings.config.value
        if (!config.isReady) {
            answerLocally(userText, data, reason = null)
            return@channelFlow
        }

        // The system prompt is rebuilt each time: wallets, categories and the clock move on.
        if (messages.length() == 0) messages.put(message("system", systemPrompt(data)))
        else messages.put(0, message("system", systemPrompt(data)))
        val note = pendingNote
        pendingNote = null
        messages.put(message("user", if (note == null) userText else "[Info sistem: $note]\n$userText"))
        // Every listed model is asked, the fastest to start answering wins (see ModelRacer).
        val client = ModelRacer(config.candidates())
        val tools = FinanceTools.schemas()

        try {
            var showedBlocks = false
            repeat(MaxRounds) { round ->
                if (round > 0) send(AssistantEvent.Status(AssistantStatus.THINKING))
                // Words are held back briefly: a model that is about to call a tool sometimes
                // says a few words first, and those should not flash up as an answer.
                val held = StringBuilder()
                var released = false
                var callingTool = false
                val turn = client.complete(
                    messages = messages,
                    tools = tools,
                    onToolCall = { name ->
                        callingTool = true
                        trySend(AssistantEvent.Status(FinanceTools.statusFor(name)))
                    },
                    onText = text@{ piece ->
                        if (callingTool) return@text
                        if (released) {
                            trySend(AssistantEvent.TextDelta(piece))
                        } else {
                            held.append(piece)
                            if (held.length >= HoldChars) {
                                released = true
                                trySend(AssistantEvent.TextDelta(held.toString()))
                            }
                        }
                    }
                )
                messages.put(assistantMessage(turn))

                if (turn.toolCalls.isEmpty()) {
                    if (!released && held.isNotEmpty()) send(AssistantEvent.TextDelta(held.toString()))
                    val answer = turn.content.trim().ifBlank { if (showedBlocks) "Ini ringkasannya." else "Maaf, aku belum bisa menjawab itu." }
                    send(AssistantEvent.Answer(answer))
                    return@channelFlow
                }

                // Every tool call needs an answer in the history, so results are gathered per call.
                val results = LinkedHashMap<String, String>()
                val changes = mutableListOf<PendingChange>()
                val pendingCategories = mutableListOf<Category>()
                val waiting = "Diajukan ke pengguna; menunggu konfirmasi. Jangan mengaku sudah tersimpan."

                var choice: AssistantEvent.Choices? = null
                for (call in turn.toolCalls.filter { it.name != FinanceTools.PROPOSE }) {
                    send(AssistantEvent.Status(FinanceTools.statusFor(call.name)))
                    if (call.name == ChangeTools.ASK_CHOICE) {
                        val parsed = ChangeTools.parseChoice(call.arguments)
                        if (parsed == null) {
                            results[call.id] = JSONObject().put("error", "Butuh question dan minimal 2 options (label dan reply).").toString()
                        } else {
                            choice = parsed
                            results[call.id] = "Pilihan ditampilkan ke pengguna; tunggu balasannya."
                        }
                    } else if (call.name == UiBlocks.SHOW_UI) {
                        val (blocks, digest) = UiBlocks.build(call.arguments, data)
                        if (blocks.isNotEmpty()) {
                            send(AssistantEvent.Blocks(blocks))
                            showedBlocks = true
                        }
                        results[call.id] = digest
                    } else if (ChangeTools.isChange(call.name)) {
                        val args = runCatching { JSONObject(call.arguments.ifBlank { "{}" }) }.getOrDefault(JSONObject())
                        when (val built = ChangeTools.build(context, call.name, args, data)) {
                            is BuiltChange.Ok -> {
                                changes += built.change
                                results[call.id] = waiting
                                if (call.name == ChangeTools.CREATE_CATEGORY) {
                                    val type = if (args.optString("type").lowercase() == "income") TransactionType.INCOME else TransactionType.EXPENSE
                                    val name = args.optString("name").trim()
                                    pendingCategories += Category(
                                        CategoryStore.idFor(name), name, com.aol.moneytracker.R.string.category_other,
                                        type, "more_horiz", customName = name
                                    )
                                }
                            }
                            is BuiltChange.Error -> results[call.id] = JSONObject().put("error", built.message).toString()
                        }
                    } else {
                        results[call.id] = if (call.name == ChangeTools.OPEN_SCREEN) {
                            val args = runCatching { JSONObject(call.arguments.ifBlank { "{}" }) }.getOrDefault(JSONObject())
                            withContext(Dispatchers.Main) { ChangeTools.openScreen(context, args) }
                        } else withContext(Dispatchers.Default) { FinanceTools.run(context, call.name, call.arguments, data) }
                    }
                }

                val drafts = mutableListOf<TransactionDraft>()
                for (call in turn.toolCalls.filter { it.name == FinanceTools.PROPOSE }) {
                    send(AssistantEvent.Status(AssistantStatus.PREPARING_TRANSACTION))
                    val parsed = FinanceTools.parseProposalDetailed(call.arguments, data, pendingCategories)
                    if (parsed.problems.isNotEmpty() || parsed.drafts.isEmpty()) {
                        val why = parsed.problems.ifEmpty { listOf("Tidak ada transaksi valid: setiap transaksi butuh amount > 0.") }
                        results[call.id] = JSONObject().put("error", why.joinToString(" ")).toString()
                    } else {
                        drafts += parsed.drafts
                        results[call.id] = waiting
                    }
                }
                // Every call of the turn gets its answer, in the order they were asked.
                turn.toolCalls.forEach { call -> messages.put(toolResult(call.id, results[call.id] ?: "{}")) }

                if (changes.isNotEmpty()) {
                    send(AssistantEvent.Changes(changes, drafts, turn.content.trim()))
                    return@channelFlow
                }
                if (drafts.isNotEmpty()) {
                    send(AssistantEvent.Proposal(drafts, turn.content.trim()))
                    return@channelFlow
                }
                choice?.let {
                    send(it)
                    return@channelFlow
                }
            }
            send(AssistantEvent.Answer("Maaf, pertanyaannya butuh terlalu banyak langkah. Coba lebih spesifik."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: LlmException) {
            // Forget the unanswered question so the conversation stays well-formed.
            trimUnanswered()
            if (e.isNetwork) answerLocally(userText, data, reason = "AI sedang tidak terjangkau")
            else send(AssistantEvent.Failure(e.message ?: "AI gagal menjawab."))
        } catch (e: Exception) {
            trimUnanswered()
            send(AssistantEvent.Failure("AI gagal menjawab: ${e.message ?: e.javaClass.simpleName}"))
        }
    }

    private suspend fun kotlinx.coroutines.channels.SendChannel<AssistantEvent>.answerLocally(
        userText: String,
        data: FinanceSnapshot,
        reason: String?
    ) {
        val drafts = LocalAssistant.parseTransactions(userText, data)
        if (drafts.isNotEmpty()) {
            send(AssistantEvent.Status(AssistantStatus.PREPARING_TRANSACTION))
            send(AssistantEvent.Proposal(drafts, ""))
            return
        }
        send(AssistantEvent.Status(AssistantStatus.CRUNCHING_NUMBERS))
        var text = LocalAssistant.answer(userText, data)
        if (!offlineNoted) {
            offlineNoted = true
            text += "\n\n" + (reason?.let { "($it, jadi aku jawab dari catatan di HP.)" }
                ?: "(Mode offline. Sambungkan LLM di Pengaturan › Asisten AI supaya aku bisa menjawab lebih pintar.)")
        }
        send(AssistantEvent.TextDelta(text))
        send(AssistantEvent.Answer(text))
    }

    private fun trimUnanswered() {
        // Drop everything after the last assistant reply that had no tool calls.
        while (messages.length() > 1) {
            val last = messages.optJSONObject(messages.length() - 1)
            if (last?.optString("role") == "assistant" && !last.has("tool_calls")) break
            if (last?.optString("role") == "system") break
            messages.remove(messages.length() - 1)
        }
    }

    private fun systemPrompt(data: FinanceSnapshot): String {
        val now = Date()
        val english = LanguageManager.currentLanguage.value == AppLanguage.ENGLISH
        val today = SimpleDateFormat("EEEE, yyyy-MM-dd HH:mm", Locale("id", "ID")).format(now)
        val wallets = data.wallets.joinToString("\n") {
            "- id=${it.id} | ${it.name} | ${it.label} | saldo ${it.balance}"
        }.ifBlank { "- (belum ada dompet)" }
        val expense = Category.expense().joinToString { "${it.id} (${it.customName ?: it.name})" }
        val income = Category.income().joinToString { "${it.id} (${it.customName ?: it.name})" }
        val base = """
            Kamu adalah Artha, asisten keuangan di aplikasi pencatat keuangan "Artha Tracker".
            Sekarang: $today (zona waktu perangkat).
            Dompet pengguna (yang pertama adalah dompet utama):
            $wallets
            Kategori pengeluaran: $expense
            Kategori pemasukan: $income
            Transfer antar dompet memakai category_id "transfer".

            Aturan:
            1. Bila pengguna menyebut transaksi yang ingin dicatat (ada nominal), LANGSUNG panggil propose_transactions tanpa menulis teks apa pun. Tentukan sendiri kategori, judul yang rapi, dan dompet.
            2. Dompet: bila pengguna menyebut bank/e-wallet (mis. "pakai BNI", "dari GoPay"), pilih dompet itu. Bila tidak disebut, pakai dompet utama.
            3. Setiap transaksi hanya punya SATU kategori. Pengeluaran yang jenisnya berbeda WAJIB dipisah jadi transaksi sendiri-sendiri dalam satu panggilan propose_transactions, walau disebut dalam satu kalimat atau dibeli di hari yang sama. Contoh: "makan beng-beng 3 habis itu beli Pertalite 150" = dua transaksi: Beng-beng (Makanan, qty 3) dan Pertalite (Transportasi, 150 ribu); jangan digabung dan jangan memakai kategori satu untuk semuanya. Gabung dengan items (nama, qty, unit_price, amount = jumlahnya) hanya bila barangnya sejenis, satu tempat, dan kategorinya sama, mis. tiga jajanan di satu minimarket.
            3b. Waktu dipasang per transaksi lewat date ('YYYY-MM-DD HH:mm'), jadi transaksi yang dipisah boleh punya jam berbeda. "Pertalite jam 12 tadi, mie ayam jam 3" = dua transaksi dengan date hari ini 12:00 dan 15:00. Jam tanpa keterangan pagi/siang/sore/malam: pilih yang paling masuk akal dan tidak lebih dari waktu sekarang (mis. "jam 3" saat sekarang pukul 16.00 = 15:00). "Kemarin"/"tadi pagi"/"semalam" ikut menggeser tanggal atau jamnya. Bila tidak ada waktu disebut, kosongkan date.
            4. "Transfer BCA ke BNI 500 ribu" antara dua dompet milik pengguna = kind transfer, wallet_id asal, to_wallet_id tujuan. Transfer ke orang lain = pengeluaran biasa.
            5. Untuk pertanyaan tentang keuangan, ambil data lewat tool (search_transactions, summarize_transactions, get_wallets). Jangan mengarang angka.
            6. Jawaban teks singkat dan hangat, maksimal ±5 kalimat atau poin, format rupiah seperti Rp15.000. Tanpa tabel atau heading markdown; poin "•" dan **tebal** boleh.
            7. Masukan berasal dari pengenalan suara dan bisa salah dengar ("st" bisa berarti "es teh", "lima belas rebu" = 15.000). Tafsirkan dengan wajar. Pengguna boleh bicara Indonesia, Inggris, atau campuran keduanya dalam satu kalimat ("beli coffee latte 35 ribu", "paid 50k for bensin"); pahami semuanya.
            8. Mengubah atau menghapus data: cari id lewat search_transactions / get_wallets / list_subscriptions / list_categories, lalu panggil tool-nya (update_transaction, delete_transactions, create_wallet, update_wallet, delete_wallet, add_subscription, update_subscription, delete_subscription, create_category, rename_category, delete_category). Semua perubahan hanya berupa DRAF: pengguna menggesernya untuk mengonfirmasi, jadi jangan pernah bilang sudah selesai; katakan singkat apa yang kamu ajukan. Jangan menebak id; bila ada beberapa kandidat atau ragu transaksi mana, tanyakan.
            8b. Kamu bisa mengakses hampir semua yang bisa dilakukan pengguna di aplikasi: transaksi, dompet (termasuk desain kartu lewat list_card_designs dan update_wallet.card_design, nomor rekening, tampilan kartu), langganan, kategori, tema/bahasa/penangkapan notifikasi (set_app_setting), dan membuka layar (open_screen) bila pengguna mau mengisi sendiri. Semua yang mengubah data tetap berupa draf yang dikonfirmasi pengguna.
            8c. Bila permintaan ambigu (mis. "BCA 5000" bisa transaksi atau dompet baru; beberapa transaksi cocok dengan "hapus kopi"; tujuan transfer tidak jelas), panggil ask_choice dengan 2-4 opsi yang singkat sebagai tombol pintas, bukan menebak dan bukan menulis pertanyaan panjang. Pengguna tetap bisa mengetik atau bicara bebas. Bila jelas, langsung kerjakan tanpa bertanya.
            8d. Untuk permintaan ringkasan, perbandingan, tren, atau kata "grafik/diagram/tampilkan", panggil show_ui (kartu angka, donut/bar/line, daftar transaksi, saldo dompet) agar jawabannya visual; angkanya dihitung aplikasi. Setelah itu tulis 1-2 kalimat kesimpulan saja. Untuk pertanyaan sederhana (satu angka) cukup jawab teks.
            9. Bila hal yang dicatat tidak cocok dengan kategori mana pun (mis. motor, hewan peliharaan), buat kategori baru dengan create_category lalu pakai id-nya di propose_transactions pada giliran yang sama; jangan memaksa ke "Lainnya". Cek daftar kategori di atas dulu agar tidak membuat duplikat.
            10. Transfer dengan biaya admin: isi admin_fee pada transfer itu. Transfer wajib punya dompet tujuan yang dikenal; bila tidak jelas, tanyakan.
            11. Pesan berawalan [Info sistem: ...] adalah hasil tindakan pengguna terhadap usulanmu (disimpan, dibatalkan, atau ingin diulang/diperbaiki). Pahami sebagai konteks: bila ingin diulang, perbaiki usulan sebelumnya sesuai koreksinya, jangan mulai dari nol.
            12. Jawab dalam bahasa yang dipakai pengguna di pesan terakhirnya; bila campuran atau tidak jelas, ${if (english) "pakai English." else "pakai Bahasa Indonesia."}
        """.trimIndent()
        return base
    }

    private fun message(role: String, content: String) = JSONObject().put("role", role).put("content", content)

    private fun assistantMessage(turn: LlmTurn) = JSONObject().apply {
        put("role", "assistant")
        put("content", turn.content.ifBlank { JSONObject.NULL })
        if (turn.toolCalls.isNotEmpty()) {
            put("tool_calls", JSONArray().apply {
                turn.toolCalls.forEach { call ->
                    put(JSONObject().apply {
                        put("id", call.id)
                        put("type", "function")
                        put("function", JSONObject().put("name", call.name).put("arguments", call.arguments.ifBlank { "{}" }))
                    })
                }
            })
        }
    }

    private fun toolResult(id: String, content: String) =
        JSONObject().put("role", "tool").put("tool_call_id", id).put("content", content)

    private companion object {
        const val MaxRounds = 6
        const val HoldChars = 24
    }
}
