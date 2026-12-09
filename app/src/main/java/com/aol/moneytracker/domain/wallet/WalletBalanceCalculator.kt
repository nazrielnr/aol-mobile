package com.aol.moneytracker.domain.wallet

import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.domain.model.Wallet

/**
 * Pure ledger maths for wallet balances.
 *
 * The ledger is the single source of truth:
 * - normal income adds to the selected wallet,
 * - normal expense subtracts from the selected wallet,
 * - a transfer subtracts from `walletId` and adds to `toWalletId`.
 *
 * Rows without a `walletId` (legacy rows without reliable wallet attribution) are intentionally ignored
 * so historical data cannot move money out of a wallet it was never tied to.
 */
object WalletBalanceCalculator {

    const val TRANSFER_CATEGORY_ID = "transfer"

    fun isTransfer(transaction: Transaction): Boolean =
        transaction.categoryId.equals(TRANSFER_CATEGORY_ID, ignoreCase = true)

    /**
     * Applies a single transaction to [balance] for the wallet identified by
     * [walletId]. Returns the unchanged balance when the row does not belong to
     * the wallet.
     */
    fun applyToBalance(balance: Long, walletId: String, transaction: Transaction): Long {
        if (isTransfer(transaction)) {
            var result = balance
            if (transaction.walletId == walletId) {
                result -= transaction.amount
            }
            if (transaction.toWalletId == walletId) {
                result += transaction.amount
            }
            return result
        }

        if (transaction.walletId != walletId) return balance
        return when (transaction.type) {
            TransactionType.INCOME -> balance + transaction.amount
            TransactionType.EXPENSE -> balance - transaction.amount
        }
    }

    fun balance(
        openingBalance: Long,
        walletId: String,
        transactions: List<Transaction>
    ): Long {
        var balance = openingBalance
        for (transaction in transactions) {
            balance = applyToBalance(balance, walletId, transaction)
        }
        return balance
    }

    fun balances(
        wallets: List<Wallet>,
        transactions: List<Transaction>
    ): Map<String, Long> {
        return wallets.associate { wallet ->
            wallet.id to balance(wallet.openingBalance, wallet.id, transactions)
        }
    }

    /**
     * Wallet editing treats the number the user types as the *desired current*
     * balance. Because the displayed balance is `opening + ledger`, moving the
     * opening balance by the same delta makes the derived balance equal the
     * desired value without touching ledger history.
     */
    fun adjustedOpeningBalance(
        currentOpeningBalance: Long,
        currentDerivedBalance: Long,
        desiredBalance: Long
    ): Long = currentOpeningBalance + (desiredBalance - currentDerivedBalance)
}
