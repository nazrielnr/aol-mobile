package com.aol.moneytracker.data.local.database

/**
 * Pure helpers used by the Room 2 -> 3 migration.
 *
 * The previous schema stored wallet linkage inside `categoryName`. These helpers
 * decode that legacy metadata so the migration can backfill the new `walletId`
 * and `toWalletId` columns without losing attribution.
 */
object WalletMigrationSupport {

    private const val WALLET_PREFIX = "@wallet:"
    private const val TRANSFER_PREFIX = "@transfer:"

    data class WalletReferences(
        val sourceWalletId: String?,
        val destinationWalletId: String?
    )

    fun parseReferences(categoryId: String?, categoryName: String?): WalletReferences? {
        val name = categoryName?.trim().orEmpty()
        if (name.startsWith(WALLET_PREFIX)) {
            val walletId = name.removePrefix(WALLET_PREFIX).substringBefore("|")
            return WalletReferences(
                sourceWalletId = walletId.takeIf { it.isNotBlank() },
                destinationWalletId = null
            )
        }
        if (name.startsWith(TRANSFER_PREFIX)) {
            val parts = name.removePrefix(TRANSFER_PREFIX).split("|")
            return WalletReferences(
                sourceWalletId = parts.getOrNull(0)?.takeIf { it.isNotBlank() },
                destinationWalletId = parts.getOrNull(1)?.takeIf { it.isNotBlank() }
            )
        }
        // Legacy transfer format: "providerKey|From → To" cannot be mapped to
        // reliable wallet ids, so it is deliberately left unattributed.
        return null
    }

    /**
     * The old UI showed in-memory hardcoded balances. To keep the same numbers
     * visible after the upgrade, the opening balance is shifted by the net
     * ledger effect that is being newly attributed:
     * `opening = displayed - ledgerDelta`.
     */
    fun openingBalanceToPreserveDisplayedBalance(
        displayedBalance: Long,
        ledgerDelta: Long
    ): Long = displayedBalance - ledgerDelta
}
