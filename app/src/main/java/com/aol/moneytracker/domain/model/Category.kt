package com.aol.moneytracker.domain.model

import androidx.annotation.StringRes
import com.aol.moneytracker.R

data class Category(
    val id: String,
    val name: String,
    @StringRes val nameRes: Int,
    val type: TransactionType,
    val iconKey: String,
    /** Set for a category the user (or the assistant) made; the built-in ones are named by [nameRes]. */
    val customName: String? = null
) {
    val isCustom: Boolean get() = customName != null

    companion object {
        val EXPENSE_CATEGORIES = listOf(
            Category("food", "Makanan & Minuman", R.string.category_food, TransactionType.EXPENSE, "restaurant"),
            Category("transport", "Transportasi", R.string.category_transport, TransactionType.EXPENSE, "directions_car"),
            Category("shopping", "Belanja", R.string.category_shopping, TransactionType.EXPENSE, "shopping_bag"),
            Category("bills", "Tagihan & Utilitas", R.string.category_bills, TransactionType.EXPENSE, "receipt_long"),
            Category("entertainment", "Hiburan", R.string.category_entertainment, TransactionType.EXPENSE, "sports_esports"),
            Category("health", "Kesehatan", R.string.category_health, TransactionType.EXPENSE, "medical_services"),
            Category("education", "Pendidikan", R.string.category_education, TransactionType.EXPENSE, "school"),
            Category("other_expense", "Lainnya", R.string.category_other, TransactionType.EXPENSE, "more_horiz")
        )

        val INCOME_CATEGORIES = listOf(
            Category("salary", "Gaji Pokok", R.string.category_salary, TransactionType.INCOME, "account_balance_wallet"),
            Category("bonus", "Bonus & THR", R.string.category_bonus, TransactionType.INCOME, "card_giftcard"),
            Category("investment", "Investasi", R.string.category_investment, TransactionType.INCOME, "trending_up"),
            Category("freelance", "Proyek Lepas", R.string.category_freelance, TransactionType.INCOME, "laptop_mac"),
            Category("business", "Usaha & Bisnis", R.string.category_business, TransactionType.INCOME, "storefront"),
            Category("other_income", "Lainnya", R.string.category_other, TransactionType.INCOME, "savings")
        )

        val TRANSFER_CATEGORY = Category(
            "transfer",
            "Transfer Saldo",
            R.string.wallet_action_transfer,
            TransactionType.EXPENSE,
            "swap_horiz"
        )

        /** The categories to pick from: the built-in ones, the custom ones, and "Lainnya" last. */
        fun expense(): List<Category> = withCustom(EXPENSE_CATEGORIES, TransactionType.EXPENSE)

        fun income(): List<Category> = withCustom(INCOME_CATEGORIES, TransactionType.INCOME)

        private fun withCustom(builtIn: List<Category>, type: TransactionType): List<Category> {
            val custom = CategoryStore.customs.value.filter { it.type == type }
            if (custom.isEmpty()) return builtIn
            return builtIn.dropLast(1) + custom + builtIn.last()
        }

        /** The category with this id, built in or custom, or null. */
        fun find(id: String): Category? {
            if (id.equals("transfer", ignoreCase = true)) return TRANSFER_CATEGORY
            return (EXPENSE_CATEGORIES + INCOME_CATEGORIES + CategoryStore.customs.value)
                .firstOrNull { it.id.equals(id, ignoreCase = true) }
        }

        fun findCategory(id: String, type: TransactionType): Category {
            if (id.equals("transfer", ignoreCase = true)) return TRANSFER_CATEGORY
            val list = if (type == TransactionType.INCOME) income() else expense()
            return list.firstOrNull { it.id == id } ?: list.last()
        }

        @StringRes
        fun getCategoryNameRes(id: String): Int {
            if (id.equals("transfer", ignoreCase = true)) return R.string.wallet_action_transfer
            return (EXPENSE_CATEGORIES + INCOME_CATEGORIES)
                .firstOrNull { it.id.equals(id, ignoreCase = true) }
                ?.nameRes ?: R.string.category_other
        }

        /** What to call the category with this id: a custom name, or the built-in one in the app's language. */
        fun displayName(context: android.content.Context, id: String): String =
            find(id)?.customName ?: context.getString(getCategoryNameRes(id))
    }
}
