package com.aol.moneytracker.ai

import android.content.Context
import androidx.annotation.StringRes
import com.aol.moneytracker.R
import com.aol.moneytracker.domain.model.Category
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/**
 * Why a photo gave no transaction. Each has one short line of its own on the camera: the model only
 * picks which, so what the user reads is never the model's own wording.
 */
enum class ReceiptProblem(val code: String, @StringRes val message: Int) {
    NO_TEXT("no_text", R.string.camera_no_text),
    BLURRY("blurry", R.string.receipt_problem_blurry),
    NOT_RECEIPT("not_receipt", R.string.receipt_problem_not_receipt),
    NO_TOTAL("no_total", R.string.receipt_problem_no_total),
    CUT_OFF("cut_off", R.string.receipt_problem_cut_off),
    FAILED("failed", R.string.receipt_problem_failed);

    companion object {
        /** The reasons the model may give. */
        val forModel = listOf(NOT_RECEIPT, NO_TOTAL, CUT_OFF, BLURRY)
        fun of(code: String) = forModel.firstOrNull { it.code == code.trim().lowercase() }
    }
}

sealed interface ReceiptResult {
    data class Read(val draft: TransactionDraft) : ReceiptResult
    data class Unreadable(val problem: ReceiptProblem) : ReceiptResult
}

/**
 * Turns the camera's OCR rows into one transaction. Kept apart from the voice assistant: a photo is
 * not a conversation, so there is no history, no chat answer and only two things the model can do,
 * propose the transaction or say which [ReceiptProblem] stopped it.
 */
object ReceiptReader {

    private const val UNREADABLE = "report_unreadable"
    private const val MaxRounds = 2

    suspend fun read(context: Context, rows: String, onStatus: (AssistantStatus) -> Unit = {}): ReceiptResult {
        // A receipt always prints prices; text without any number is something else.
        if (rows.isBlank()) return ReceiptResult.Unreadable(ReceiptProblem.NO_TEXT)
        if (!Regex("""\d[\d.,]{2,}""").containsMatchIn(rows)) return ReceiptResult.Unreadable(ReceiptProblem.NOT_RECEIPT)

        onStatus(AssistantStatus.READING_RECEIPT)
        val data = FinanceSnapshot.load(context.applicationContext)
        val config = AiSettings.config.value
        if (!config.isReady) return readLocally(rows, data)

        val messages = JSONArray()
            .put(message("system", prompt(data)))
            .put(message("user", rows))
        val client = ModelRacer(config.candidates())
        try {
            repeat(MaxRounds) {
                val turn = client.complete(
                    messages = messages,
                    tools = tools(),
                    onToolCall = { name -> if (name == FinanceTools.PROPOSE) onStatus(AssistantStatus.PREPARING_TRANSACTION) },
                    onText = {}
                )
                val unreadable = turn.toolCalls.firstOrNull { it.name == UNREADABLE }
                if (unreadable != null) {
                    val reason = runCatching { JSONObject(unreadable.arguments).optString("reason") }.getOrDefault("")
                    return ReceiptResult.Unreadable(ReceiptProblem.of(reason) ?: ReceiptProblem.NO_TOTAL)
                }
                val propose = turn.toolCalls.firstOrNull { it.name == FinanceTools.PROPOSE }
                    ?: return readLocally(rows, data)
                val parsed = FinanceTools.parseProposalDetailed(propose.arguments, data)
                parsed.drafts.firstOrNull()?.takeIf { parsed.problems.isEmpty() }?.let { return ReceiptResult.Read(it) }

                // The proposal named something unknown: say what, and let the model try once more.
                val why = parsed.problems.ifEmpty { listOf("Tidak ada transaksi valid: amount harus > 0.") }
                messages.put(JSONObject().apply {
                    put("role", "assistant")
                    put("content", JSONObject.NULL)
                    put("tool_calls", JSONArray().put(JSONObject().apply {
                        put("id", propose.id)
                        put("type", "function")
                        put("function", JSONObject().put("name", propose.name).put("arguments", propose.arguments.ifBlank { "{}" }))
                    }))
                })
                messages.put(
                    JSONObject().put("role", "tool").put("tool_call_id", propose.id)
                        .put("content", JSONObject().put("error", why.joinToString(" ")).toString())
                )
            }
            return readLocally(rows, data)
        } catch (e: CancellationException) {
            throw e
        } catch (e: LlmException) {
            // Without the network the phone still reads what it can.
            return if (e.isNetwork) readLocally(rows, data) else ReceiptResult.Unreadable(ReceiptProblem.FAILED)
        } catch (e: Exception) {
            return ReceiptResult.Unreadable(ReceiptProblem.FAILED)
        }
    }

    private fun readLocally(rows: String, data: FinanceSnapshot): ReceiptResult =
        ReceiptParser.parse(rows, data)?.let { ReceiptResult.Read(it) }
            ?: ReceiptResult.Unreadable(ReceiptProblem.NO_TOTAL)

    private fun tools(): JSONArray {
        val all = FinanceTools.schemas()
        val out = JSONArray()
        for (i in 0 until all.length()) {
            val tool = all.getJSONObject(i)
            if (tool.getJSONObject("function").getString("name") == FinanceTools.PROPOSE) out.put(tool)
        }
        out.put(
            FinanceTools.tool(
                UNREADABLE,
                "Teks ini tidak bisa dijadikan transaksi. Pilih satu alasan.",
                JSONObject().put(
                    "reason",
                    JSONObject().put("type", "string")
                        .put("enum", JSONArray(ReceiptProblem.forModel.map { it.code }))
                        .put(
                            "description",
                            "not_receipt: bukan struk/nota/bukti bayar. no_total: struk tapi total yang dibayar tidak ada. " +
                                "cut_off: struk terpotong, bagian atas atau bawah hilang. blurry: teks kacau/acak sehingga angka tidak bisa dipercaya."
                        )
                ),
                required = listOf("reason")
            )
        )
        return out
    }

    private fun prompt(data: FinanceSnapshot): String {
        val today = SimpleDateFormat("EEEE, yyyy-MM-dd HH:mm", Locale("id", "ID")).format(Date())
        val wallets = data.wallets.joinToString("\n") { "- id=${it.id} | ${it.name} | ${it.label}" }
            .ifBlank { "- (belum ada dompet)" }
        val expense = Category.expense().joinToString { "${it.id} (${it.customName ?: it.name})" }
        val income = Category.income().joinToString { "${it.id} (${it.customName ?: it.name})" }
        return """
            Kamu membaca teks struk hasil OCR untuk aplikasi pencatat keuangan. Baris tersusun dari atas ke bawah, kolom dipisah " | ". OCR bisa salah baca huruf atau angka; tafsirkan dengan wajar.
            Sekarang: $today.
            Dompet pengguna (yang pertama adalah dompet utama):
            $wallets
            Kategori pengeluaran: $expense
            Kategori pemasukan: $income

            Panggil tepat SATU tool dan jangan menulis teks apa pun.
            - Bila ini struk dengan total: propose_transactions dengan SATU transaksi. title = nama toko/merchant yang rapi, items = barang yang dibeli (abaikan pajak, diskon, subtotal, tunai, kembalian), amount = total akhir yang dibayar, date = tanggal dan jam di struk ('YYYY-MM-DD HH:mm', kosongkan bila tidak ada), category_id = kategori yang paling cocok, wallet_id = dompet yang cocok dengan metode bayar (mis. QRIS GoPay, Debit BCA, Tunai), bila tidak jelas pakai dompet utama.
            - Bila tidak bisa: $UNREADABLE dengan alasan yang paling tepat.
        """.trimIndent()
    }

    private fun message(role: String, content: String) = JSONObject().put("role", role).put("content", content)
}
