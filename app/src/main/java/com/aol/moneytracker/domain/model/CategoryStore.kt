package com.aol.moneytracker.domain.model

import android.content.Context
import com.aol.moneytracker.R
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * The categories people add themselves. They sit beside the built-in ones; a transaction keeps only
 * the category's id, so removing one makes its transactions read as "Lainnya" and loses nothing.
 */
object CategoryStore {

    /** The icons a category can wear (the same set the built-in ones use). */
    val icons = listOf(
        "restaurant", "directions_car", "shopping_bag", "receipt_long", "sports_esports",
        "medical_services", "school", "account_balance_wallet", "card_giftcard", "trending_up",
        "laptop_mac", "storefront", "savings", "more_horiz"
    )

    private const val PREFS = "custom_categories"
    private const val KEY = "list"
    private var context: Context? = null
    private val _customs = MutableStateFlow<List<Category>>(emptyList())
    val customs: StateFlow<List<Category>> = _customs.asStateFlow()

    fun init(context: Context) {
        this.context = context.applicationContext
        val raw = this.context!!.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        _customs.value = decode(raw)
    }

    /** The id a category of this name gets; the assistant relies on knowing it before it exists. */
    fun idFor(name: String): String {
        val slug = name.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_')
        return "c_" + slug.ifBlank { "kategori" }.take(32)
    }

    fun find(name: String, type: TransactionType): Category? =
        _customs.value.firstOrNull { it.type == type && it.customName.equals(name.trim(), ignoreCase = true) }

    /** Adds a category; returns the existing one when the name is taken. */
    fun add(name: String, type: TransactionType, iconKey: String): Category {
        find(name, type)?.let { return it }
        val category = Category(
            id = idFor(name),
            name = name.trim(),
            nameRes = R.string.category_other,
            type = type,
            iconKey = iconKey.takeIf { it in icons } ?: "more_horiz",
            customName = name.trim()
        )
        save(_customs.value.filterNot { it.id == category.id } + category)
        return category
    }

    fun rename(id: String, name: String): Boolean {
        val current = _customs.value.firstOrNull { it.id == id } ?: return false
        save(_customs.value.map { if (it.id == id) current.copy(name = name.trim(), customName = name.trim()) else it })
        return true
    }

    fun remove(id: String): Boolean {
        if (_customs.value.none { it.id == id }) return false
        save(_customs.value.filterNot { it.id == id })
        return true
    }

    private fun save(list: List<Category>) {
        _customs.value = list
        context?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putString(KEY, encode(list))?.apply()
    }

    private fun encode(list: List<Category>) = JSONArray().apply {
        list.forEach {
            put(JSONObject().put("id", it.id).put("name", it.customName).put("type", it.type.name).put("icon", it.iconKey))
        }
    }.toString()

    private fun decode(raw: String?): List<Category> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val name = o.optString("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                Category(
                    id = o.optString("id"),
                    name = name,
                    nameRes = R.string.category_other,
                    type = runCatching { TransactionType.valueOf(o.optString("type")) }.getOrDefault(TransactionType.EXPENSE),
                    iconKey = o.optString("icon").takeIf { it in icons } ?: "more_horiz",
                    customName = name
                )
            }
        }.getOrDefault(emptyList())
    }
}
