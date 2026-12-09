package com.aol.moneytracker.domain.model

data class Transaction(
    val id: Long = 0,
    val title: String,
    val amount: Long,
    val type: TransactionType,
    val categoryId: String,
    val categoryName: String,
    val dateMillis: Long,
    val note: String = "",
    /** Wallet this transaction belongs to (source wallet for transfers). */
    val walletId: String? = null,
    /** Destination wallet for transfers; `null` for regular transactions. */
    val toWalletId: String? = null
) {
    val isTransfer: Boolean
        get() = categoryId.equals("transfer", ignoreCase = true)
}
