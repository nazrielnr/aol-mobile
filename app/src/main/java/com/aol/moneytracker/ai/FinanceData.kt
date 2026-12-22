package com.aol.moneytracker.ai

import android.content.Context
import com.aol.moneytracker.MoneyTrackerApp
import com.aol.moneytracker.domain.model.Category
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.presentation.components.PurchasedItem
import com.aol.moneytracker.presentation.components.TransactionRichMetaCodec
import com.aol.moneytracker.presentation.screens.wallet.WalletStateHolder
import com.aol.moneytracker.presentation.screens.wallet.bankWithCustomBracket
import com.aol.moneytracker.presentation.screens.wallet.resolveOfficialBankName
import com.aol.moneytracker.presentation.screens.wallet.walletInfoTopLabel
import kotlinx.coroutines.flow.first

/** A wallet as the assistant sees it. */
data class AiWallet(
    val id: String,
    val providerKey: String,
    val name: String,
    val label: String,
    val balance: Long
) {
    /** Words a person might say for this wallet. */
    val aliases: List<String> by lazy {
        val key = providerKey.lowercase().substringBefore("_")
        val base = mutableListOf(key, name.lowercase(), resolveOfficialBankName(providerKey).lowercase())
        when (key) {
            "cash", "tunai" -> base += listOf("tunai", "cash", "dompet", "uang tunai", "uang cash", "kas")
            "gopay" -> base += listOf("go pay", "gojek pay")
            "shopee-pay", "shopeepay" -> base += listOf("shopeepay", "shopee pay", "spay")
            "blu-bca", "blu" -> base += listOf("blu")
            "cimb-niaga", "cimb" -> base += listOf("cimb", "cimb niaga")
            "linkaja" -> base += listOf("link aja")
        }
        base.map { it.removePrefix("bank ").trim() }.filter { it.length >= 2 }.distinct()
    }
}

/** Everything the assistant may read, captured once per question. */
class FinanceSnapshot(
    val wallets: List<AiWallet>,
    val transactions: List<Transaction>,
    val subscriptions: List<com.aol.moneytracker.domain.model.Subscription> = emptyList()
) {
    val primaryWallet: AiWallet? get() = wallets.firstOrNull()

    fun wallet(id: String?): AiWallet? = id?.let { wanted ->
        wallets.firstOrNull { it.id.equals(wanted, true) }
            ?: wallets.firstOrNull { it.providerKey.equals(wanted, true) }
            ?: findWalletIn(wanted)
    }

    /** The wallet named in [text], the longest alias winning ("bca" loses to "blu bca"). */
    fun findWalletIn(text: String): AiWallet? {
        val lower = " ${text.lowercase()} "
        return wallets
            .flatMap { w -> w.aliases.map { alias -> w to alias } }
            .filter { (_, alias) -> Regex("(?<![a-z0-9])${Regex.escape(alias)}(?![a-z0-9])").containsMatchIn(lower) }
            .maxByOrNull { it.second.length }
            ?.first
    }

    companion object {
        suspend fun load(context: Context): FinanceSnapshot {
            val app = context.applicationContext as MoneyTrackerApp
            WalletStateHolder.ensureInitialized(app)
            val wallets = WalletStateHolder.wallets.toList().map { item ->
                AiWallet(
                    id = item.id,
                    providerKey = item.providerKey,
                    name = item.bankWithCustomBracket(context),
                    label = item.walletInfoTopLabel(context),
                    balance = item.balance
                )
            }
            val transactions = runCatching { app.repository.getAllTransactions().first() }.getOrDefault(emptyList())
            val subscriptions = runCatching {
                app.database.subscriptionDao().observeAll().first().map { it.toDomain() }
            }.getOrDefault(emptyList())
            return FinanceSnapshot(wallets, transactions, subscriptions)
        }
    }
}

/** A transaction the assistant wants the user to confirm. */
data class TransactionDraft(
    val type: TransactionType,
    val title: String,
    val amount: Long,
    val categoryId: String,
    val walletId: String?,
    val toWalletId: String? = null,
    val dateMillis: Long = System.currentTimeMillis(),
    val items: List<PurchasedItem> = emptyList(),
    val note: String = ""
) {
    val isTransfer: Boolean get() = categoryId == "transfer"

    fun toTransaction(context: Context): Transaction {
        val category = Category.findCategory(categoryId, type)
        return Transaction(
            title = title,
            amount = amount,
            type = if (isTransfer) TransactionType.EXPENSE else type,
            categoryId = category.id,
            categoryName = category.customName ?: context.getString(category.nameRes),
            dateMillis = dateMillis,
            note = TransactionRichMetaCodec.encode(if (isTransfer) emptyList() else items, null, note),
            walletId = walletId,
            toWalletId = if (isTransfer) toWalletId else null
        )
    }
}
