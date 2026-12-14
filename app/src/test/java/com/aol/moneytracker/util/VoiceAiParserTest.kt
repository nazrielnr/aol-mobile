package com.aol.moneytracker.util

import com.aol.moneytracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for the pure (no-network) parts of [VoiceAiParser]: prompt building and
 * the model response envelope / JSON handling.
 */
class VoiceAiParserTest {

    // ------------------------------------------------------------------
    // parseModelJson
    // ------------------------------------------------------------------

    @Test
    fun `parses a clean expense answer`() {
        val parsed = VoiceAiParser.parseModelJson(
            """{"title":"Makan bakso","amount":25000,"type":"EXPENSE","categoryId":"food"}""",
            spokenText = "makan bakso dua puluh lima ribu"
        )!!

        assertEquals("Makan bakso", parsed.title)
        assertEquals(25_000L, parsed.amount)
        assertEquals(TransactionType.EXPENSE, parsed.type)
        assertEquals("food", parsed.categoryId)
    }

    @Test
    fun `parses income and converts spoken amounts`() {
        val parsed = VoiceAiParser.parseModelJson(
            """{"title":"Gaji bulanan","amount":1500000,"type":"INCOME","categoryId":"salary"}""",
            spokenText = "gaji bulanan satu koma lima juta"
        )!!

        assertEquals(TransactionType.INCOME, parsed.type)
        assertEquals("salary", parsed.categoryId)
        assertEquals(1_500_000L, parsed.amount)
    }

    @Test
    fun `strips a markdown fence around the answer`() {
        val fenced = "```json\n" +
            """{"title":"Bensin","amount":20000,"type":"EXPENSE","categoryId":"transport"}""" +
            "\n```"
        val parsed = VoiceAiParser.parseModelJson(fenced, spokenText = "isi bensin 20 ribu")

        assertEquals("transport", parsed?.categoryId)
        assertEquals(20_000L, parsed?.amount)
    }

    @Test
    fun `unknown category id falls back to other_expense`() {
        val parsed = VoiceAiParser.parseModelJson(
            """{"title":"Hal aneh","amount":5000,"type":"EXPENSE","categoryId":"hutang_pokok"}""",
            spokenText = "bayar hutang"
        )!!

        assertEquals("other_expense", parsed.categoryId)
    }

    @Test
    fun `unknown income category falls back to other_income`() {
        val parsed = VoiceAiParser.parseModelJson(
            """{"title":"Transfer masuk","amount":100000,"type":"INCOME","categoryId":"food"}""",
            spokenText = "transfer masuk 100 ribu"
        )!!

        assertEquals("other_income", parsed.categoryId)
    }

    @Test
    fun `missing type defaults to expense`() {
        val parsed = VoiceAiParser.parseModelJson(
            """{"title":"Kopi","amount":18000,"categoryId":"food"}""",
            spokenText = "beli kopi 18 ribu"
        )!!

        assertEquals(TransactionType.EXPENSE, parsed.type)
    }

    @Test
    fun `blank title falls back to the transcript`() {
        val parsed = VoiceAiParser.parseModelJson(
            """{"title":"","amount":9000,"type":"EXPENSE","categoryId":"food"}""",
            spokenText = "beli gorengan"
        )!!

        assertEquals("beli gorengan", parsed.title)
    }

    @Test
    fun `negative amount is clamped to zero`() {
        val parsed = VoiceAiParser.parseModelJson(
            """{"title":"Refund","amount":-5,"type":"INCOME","categoryId":"bonus"}""",
            spokenText = "refund"
        )!!

        assertEquals(0L, parsed.amount)
    }

    @Test
    fun `garbage json returns null so the caller falls back to regex`() {
        assertNull(VoiceAiParser.parseModelJson("bukan json sama sekali", spokenText = "apa aja"))
        assertNull(VoiceAiParser.parseModelJson("", spokenText = "apa aja"))
    }

    // ------------------------------------------------------------------
    // extractTransaction (Gemini envelope)
    // ------------------------------------------------------------------

    @Test
    fun `walks the gemini response envelope`() {
        val inner = """{"title":"Parkir","amount":2000,"type":"EXPENSE","categoryId":"transport"}"""
        val envelope = """
            {
              "candidates": [
                {
                  "content": { "parts": [ { "text": ${org.json.JSONObject.quote(inner)} } ] },
                  "finishReason": "STOP"
                }
              ]
            }
        """.trimIndent()

        val parsed = VoiceAiParser.extractTransaction(envelope, spokenText = "parkir motor 2 ribu")

        assertEquals("Parkir", parsed?.title)
        assertEquals(2_000L, parsed?.amount)
    }

    @Test
    fun `malformed envelope returns null`() {
        assertNull(VoiceAiParser.extractTransaction("""{"error": {"code": 400}}""", spokenText = "x"))
    }

    // ------------------------------------------------------------------
    // buildPrompt / buildRequestBody
    // ------------------------------------------------------------------

    @Test
    fun `prompt embeds the transcript and the allowed category ids`() {
        val prompt = VoiceAiParser.buildPrompt("kopi susu 25 ribu")

        assertTrue(prompt.contains("kopi susu 25 ribu"))
        assertTrue(prompt.contains("food"))
        assertTrue(prompt.contains("other_income"))
        assertTrue(prompt.contains("transport"))
        assertFalse(prompt.contains("categoryId must be one of these exact ids.\n              For EXPENSE: transfer"))
    }

    @Test
    fun `request body is valid json with json response mime type`() {
        val body = org.json.JSONObject(VoiceAiParser.buildRequestBody("beli Ayam Geprek 15rb"))

        val parts = body.getJSONArray("contents").getJSONObject(0)
            .getJSONArray("parts")
        assertTrue(parts.getJSONObject(0).getString("text").contains("Ayam Geprek"))
        assertEquals(
            "application/json",
            body.getJSONObject("generationConfig").getString("responseMimeType")
        )
    }
}
