package com.aol.moneytracker.domain.model

/**
 * Persisted wallet account.
 *
 * [openingBalance] is the balance the wallet had before any ledger transaction
 * was recorded. The *current* balance is always derived from the ledger, never
 * stored directly, so edits/deletes stay consistent.
 */
data class Wallet(
    val id: String,
    val providerKey: String,
    val customName: String? = null,
    val customType: String? = null,
    val customAccountNumber: String? = null,
    val openingBalance: Long = 0L,
    val showCategoryOnCard: Boolean = true,
    val showAccountNumberOnCard: Boolean = true,
    val isBalanceHidden: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = 0L,
    /** How the card looks; see `CardDesigns`. Null follows the institution. */
    val cardDesign: String? = null
)

/**
 * A wallet together with its ledger-derived current balance.
 */
data class WalletWithBalance(
    val wallet: Wallet,
    val balance: Long
)
