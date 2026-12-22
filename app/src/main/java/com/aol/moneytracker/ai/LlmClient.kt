package com.aol.moneytracker.ai

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.coroutineContext

/** [transient] marks a hiccup on the server's side (502, 503, 429...) that is worth trying again. */
class LlmException(message: String, val isNetwork: Boolean = false, val transient: Boolean = false) : Exception(message)

data class LlmToolCall(val id: String, val name: String, val arguments: String)

/** One reply from the model: what it said, and the tools it wants run. */
data class LlmTurn(val content: String, val toolCalls: List<LlmToolCall>)

/**
 * A small OpenAI-compatible chat client: streams `/chat/completions` over server-sent events and
 * puts the tool calls back together from their fragments. No SDK, so it adds nothing to the APK.
 */
class LlmClient(private val config: AiSettings.Config) {

    suspend fun complete(
        messages: JSONArray,
        tools: JSONArray?,
        onToolCall: (name: String) -> Unit = {},
        onText: (String) -> Unit
    ): LlmTurn = withContext(Dispatchers.IO) {
        val url = URL(config.baseUrl.trim().trimEnd('/', ',', ';', ' ').trimEnd('/') + "/chat/completions")
        val body = JSONObject().apply {
            put("model", config.model)
            put("messages", messages)
            put("stream", true)
            put("temperature", 0.2)
            if (tools != null && tools.length() > 0) {
                put("tools", tools)
                put("tool_choice", "auto")
            }
        }

        val connection = try {
            (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 60_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "text/event-stream")
                if (config.apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer ${config.apiKey}")
            }
        } catch (e: Exception) {
            throw LlmException("Tidak bisa menghubungi AI: ${e.message}", isNetwork = true)
        }

        // Cancelling the coroutine closes the socket, which unblocks the read below.
        val closer = coroutineContext[kotlinx.coroutines.Job]?.invokeOnCompletion {
            if (it != null) runCatching { connection.disconnect() }
        }
        try {
            try {
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
            } catch (e: Exception) {
                throw LlmException("Tidak ada koneksi ke AI.", isNetwork = true)
            }
            val code = try {
                connection.responseCode
            } catch (e: Exception) {
                throw LlmException("Tidak ada koneksi ke AI.", isNetwork = true)
            }
            if (code !in 200..299) {
                val error = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val message = runCatching {
                    JSONObject(error).optJSONObject("error")?.optString("message")
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: "HTTP $code"
                if (code == 429 || code in 500..599) {
                    throw LlmException(
                        "Server AI sedang sibuk atau bermasalah (HTTP $code). Coba lagi sebentar lagi.",
                        transient = true
                    )
                }
                throw LlmException("AI menolak permintaan: $message")
            }

            val content = StringBuilder()
            val calls = sortedMapOf<Int, Triple<StringBuilder, StringBuilder, StringBuilder>>()
            val isStream = connection.contentType?.contains("event-stream") != false
            val reader = BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8))
            reader.use {
                if (!isStream) {
                    // Some servers ignore "stream": read the whole answer at once.
                    val message = JSONObject(it.readText())
                        .optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                    message?.optString("content")?.takeIf { s -> s.isNotEmpty() && s != "null" }?.let { s ->
                        content.append(s)
                        onText(s)
                    }
                    message?.optJSONArray("tool_calls")?.let { arr -> collectToolCalls(arr, calls, onToolCall) }
                    return@use
                }
                while (true) {
                    coroutineContext.ensureActive()
                    val line = it.readLine() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    if (data.isEmpty()) continue
                    val chunk = runCatching { JSONObject(data) }.getOrNull() ?: continue
                    val delta = chunk.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta") ?: continue
                    if (delta.has("content") && !delta.isNull("content")) {
                        val piece = delta.optString("content")
                        if (piece.isNotEmpty()) {
                            content.append(piece)
                            onText(piece)
                        }
                    }
                    delta.optJSONArray("tool_calls")?.let { arr -> collectToolCalls(arr, calls, onToolCall) }
                }
            }

            LlmTurn(
                content = content.toString(),
                toolCalls = calls.values.mapIndexedNotNull { i, (id, name, args) ->
                    if (name.isBlank()) null
                    else LlmToolCall(id.toString().ifBlank { "call_$i" }, name.toString(), args.toString())
                }
            )
        } finally {
            closer?.dispose()
            runCatching { connection.disconnect() }
        }
    }

    private fun collectToolCalls(
        arr: JSONArray,
        calls: MutableMap<Int, Triple<StringBuilder, StringBuilder, StringBuilder>>,
        onToolCall: (String) -> Unit
    ) {
        for (i in 0 until arr.length()) {
            val call = arr.optJSONObject(i) ?: continue
            val index = call.optInt("index", i)
            val slot = calls.getOrPut(index) { Triple(StringBuilder(), StringBuilder(), StringBuilder()) }
            call.optString("id").takeIf { it.isNotBlank() && it != "null" }?.let { slot.first.setLength(0); slot.first.append(it) }
            val fn = call.optJSONObject("function") ?: continue
            fn.optString("name").takeIf { it.isNotBlank() && it != "null" }?.let {
                val isNew = slot.second.isEmpty()
                slot.second.setLength(0)
                slot.second.append(it)
                if (isNew) onToolCall(it)
            }
            if (fn.has("arguments") && !fn.isNull("arguments")) slot.third.append(fn.optString("arguments"))
        }
    }
}
