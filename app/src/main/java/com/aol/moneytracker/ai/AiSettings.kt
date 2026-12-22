package com.aol.moneytracker.ai

import android.content.Context
import android.content.SharedPreferences
import com.aol.moneytracker.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Where the assistant's LLM lives. Any OpenAI-compatible `/chat/completions` endpoint with tool
 * calling works. The build's defaults come from local.properties; the phone's Settings override them.
 */
object AiSettings {

    data class Config(
        val baseUrl: String,
        val apiKey: String,
        val model: String
    ) {
        /** One concrete model with what it needs to be called. A local server runs without a key. */
        val isUsable: Boolean
            get() = baseUrl.isNotBlank() && model.isNotBlank() &&
                (apiKey.isNotBlank() || baseUrl.contains("localhost") || baseUrl.contains("10.0.2.2") ||
                    baseUrl.contains("192.168.") || baseUrl.contains("127.0.0.1"))

        /**
         * The model field can list several models, one per line (or separated by commas). They are
         * raced and the fastest answers. An entry is `model`, or `model | endpoint | key` when it
         * lives on another provider; a missing endpoint or key is taken from this config.
         */
        fun candidates(): List<Config> = model.split('\n', ',', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { entry ->
                val parts = entry.split('|').map { it.trim() }
                val name = parts[0].ifBlank { return@mapNotNull null }
                Config(
                    baseUrl = parts.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: baseUrl,
                    apiKey = parts.getOrNull(2)?.takeIf { it.isNotEmpty() } ?: apiKey,
                    model = name
                )
            }
            .filter { it.isUsable }
            .distinctBy { Triple(it.baseUrl, it.apiKey, it.model) }

        val isReady: Boolean get() = candidates().isNotEmpty()
    }

    private const val PREFS = "ai_settings"
    private const val KEY_URL = "base_url"
    private const val KEY_KEY = "api_key"
    private const val KEY_MODEL = "model"

    private var prefs: SharedPreferences? = null
    private val _config = MutableStateFlow(defaults())
    val config: StateFlow<Config> = _config.asStateFlow()

    fun defaults() = Config(
        baseUrl = BuildConfig.AI_BASE_URL,
        apiKey = BuildConfig.AI_API_KEY,
        model = BuildConfig.AI_MODEL
    )

    fun init(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        val d = defaults()
        _config.value = Config(
            baseUrl = p.getString(KEY_URL, null)?.takeIf { it.isNotBlank() } ?: d.baseUrl,
            apiKey = p.getString(KEY_KEY, null)?.takeIf { it.isNotBlank() } ?: d.apiKey,
            model = p.getString(KEY_MODEL, null)?.takeIf { it.isNotBlank() } ?: d.model
        )
    }

    /** Blank fields fall back to the build's defaults. */
    fun update(baseUrl: String, apiKey: String, model: String) {
        prefs?.edit()
            ?.putString(KEY_URL, baseUrl.trim())
            ?.putString(KEY_KEY, apiKey.trim())
            ?.putString(KEY_MODEL, model.trim())
            ?.apply()
        val d = defaults()
        _config.value = Config(
            baseUrl = baseUrl.trim().ifBlank { d.baseUrl },
            apiKey = apiKey.trim().ifBlank { d.apiKey },
            model = model.trim().ifBlank { d.model }
        )
    }

    /** What the phone itself overrides, for the settings form. */
    fun storedOverrides(): Triple<String, String, String> {
        val p = prefs ?: return Triple("", "", "")
        return Triple(
            p.getString(KEY_URL, "").orEmpty(),
            p.getString(KEY_KEY, "").orEmpty(),
            p.getString(KEY_MODEL, "").orEmpty()
        )
    }
}
