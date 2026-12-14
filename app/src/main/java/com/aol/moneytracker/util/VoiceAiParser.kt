package com.aol.moneytracker.util

import android.util.Log
import com.aol.moneytracker.domain.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * AI-powered parsing of a spoken transaction.
 *
 * The old [VoiceParser] matches hardcoded keywords with regex, so phrases the
 * author never anticipated ("traktir temen", "isi bensin pertamax") only work
 * when a keyword happens to hit. This parser sends the raw transcript to the
 * Gemini API and asks for a structured JSON transaction, understanding natural
 * Indonesian and English phrasing, slang, and spoken number words
 * ("dua puluh lima ribu").
 *
 * Pure cloud call: if there is no API key, no network, or the response cannot
 * be understood, [parse] returns null and the caller falls back to
 * [VoiceParser] so the voice feature never dies.
 */
object VoiceAiParser {

    private const val TAG = "VoiceAiParser"
    private const val MODEL = "gemini-3.8-flash"
    private const val ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"
    private const val TIMEOUT_MS = 10_000

    /** Category ids the app actually knows, from [com.aol.moneytracker.domain.model.Category]. */
    private const val EXPENSE_CATEGORY_IDS = "food, transport, shopping, bills, entertainment, health, education, other_expense"
    private const val INCOME_CATEGORY_IDS = "salary, bonus, investment, freelance, business, other_income"

    /**
     * Sends the transcript to Gemini and returns the parsed transaction,
     * or null when the AI route is unavailable (no key / offline / bad response).
     */
    suspend fun parse(spokenText: String, apiKey: String): ParsedVoiceTransaction? {
        if (apiKey.isBlank() || spokenText.isBlank()) return null
        return withContext(Dispatchers.IO) {
            runCatching { callGemini(spokenText, apiKey) }
                .onFailure { Log.w(TAG, "AI voice parse failed, falling back to regex", it) }
                .getOrNull()
        }
    }

    private fun callGemini(spokenText: String, apiKey: String): ParsedVoiceTransaction? {
        val connection = URL("$ENDPOINT?key=$apiKey").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(buildRequestBody(spokenText).toByteArray()) }

            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) return null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return extractTransaction(body, spokenText)
        } finally {
            connection.disconnect()
        }
    }

    /** Visible for testing. */
    fun buildRequestBody(spokenText: String): String {
        return JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", buildPrompt(spokenText)))
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0)
                    .put("responseMimeType", "application/json")
            )
        }.toString()
    }

    /** Visible for testing. */
    fun buildPrompt(spokenText: String): String {
        return """
            You parse a spoken personal-finance entry and reply with JSON ONLY.
            Spoken text (may be Indonesian or English, casual or formal):
            "$spokenText"

            Return exactly this shape:
            {"title":"short transaction title","amount":12345,"type":"EXPENSE or INCOME","categoryId":"..."}

            Rules:
            - amount is the value in Indonesian Rupiah as a plain integer. Convert spoken amounts:
              "dua puluh lima ribu" -> 25000, "1.5 juta" -> 1500000, "50 ribuan" -> 50000.
              If no amount is spoken, use 0.
            - type is EXPENSE unless the words clearly mean money coming in (gaji, bonus, dibayar, terima transfer, income).
            - categoryId must be one of these exact ids.
              For EXPENSE: $EXPENSE_CATEGORY_IDS
              For INCOME: $INCOME_CATEGORY_IDS
              Pick the closest one; use the "other_*" id when unsure.
            - title: a short, clean label (max ~40 chars), e.g. "Makan bakso", "Bensin Pertamax". No amount in the title.
            - No markdown, no explanation: JSON only.
        """.trimIndent()
    }

    /** Visible for testing. Walks the Gemini response envelope down to the JSON payload. */
    fun extractTransaction(responseBody: String, spokenText: String): ParsedVoiceTransaction? {
        return runCatching {
            val text = JSONObject(responseBody)
                .getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
            parseModelJson(text, spokenText)
        }.getOrNull()
    }

    /** Visible for testing. Parses the model's JSON answer, validating every field. */
    fun parseModelJson(modelJson: String, spokenText: String): ParsedVoiceTransaction? {
        return runCatching {
            // Tolerate the model wrapping its answer in a ```json fence despite instructions.
            val cleaned = modelJson.trim()
                .removePrefix("```json").removePrefix("```")
                .removeSuffix("```")
                .trim()
            val json = JSONObject(cleaned)

            val title = json.optString("title").trim()
                .ifBlank { spokenText.ifBlank { "Transaksi Suara" } }
            val amount = json.optLong("amount", 0L).coerceAtLeast(0L)

            val isIncome = json.optString("type").equals("INCOME", ignoreCase = true)
            val type = if (isIncome) TransactionType.INCOME else TransactionType.EXPENSE
            val allowed = if (isIncome) {
                INCOME_CATEGORY_IDS.split(", ").toSet()
            } else {
                EXPENSE_CATEGORY_IDS.split(", ").toSet()
            }
            val categoryId = json.optString("categoryId").trim().takeIf { it in allowed }
                ?: if (isIncome) "other_income" else "other_expense"

            ParsedVoiceTransaction(
                title = title,
                amount = amount,
                type = type,
                categoryId = categoryId,
                categoryName = "" // The confirmation sheet resolves the display name from the id.
            )
        }.getOrNull()
    }
}
