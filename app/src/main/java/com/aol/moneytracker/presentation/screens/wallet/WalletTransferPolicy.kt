package com.aol.moneytracker.presentation.screens.wallet

/**
 * Pure arithmetic for moving money between two wallet balances.
 *
 * Kept free of Android/Compose dependencies so the transfer rules can be
 * covered by fast JVM unit tests. [WalletStateHolder] uses the same rules to
 * validate a transfer before the ledger row is written; the actual balances are
 * then derived from Room, not mutated in memory.
 */
object WalletTransferPolicy {

    fun hasDistinctWallets(fromWalletId: String, toWalletId: String): Boolean =
        fromWalletId.isNotBlank() && toWalletId.isNotBlank() && fromWalletId != toWalletId

    data class Result(
        val success: Boolean,
        val fromBalance: Long,
        val toBalance: Long
    )

    /**
     * Applies [amount] from [fromBalance] to [toBalance].
     *
     * A transfer is rejected when the amount is not positive or when the source
     * balance is insufficient. Rejected transfers leave both balances unchanged.
     */
    fun apply(fromBalance: Long, toBalance: Long, amount: Long): Result {
        if (amount <= 0L || fromBalance < amount) {
            return Result(success = false, fromBalance = fromBalance, toBalance = toBalance)
        }
        return Result(
            success = true,
            fromBalance = fromBalance - amount,
            toBalance = toBalance + amount
        )
    }
}
