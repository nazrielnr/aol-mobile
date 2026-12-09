package com.aol.moneytracker.domain.wallet

import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.domain.model.Wallet
import org.junit.Assert.assertEquals
import org.junit.Test

class WalletBalanceCalculatorTest {

    private fun wallet(id: String, opening: Long = 0L) = Wallet(
        id = id,
        providerKey = id,
        openingBalance = opening
    )

    private fun expense(walletId: String?, amount: Long) = Transaction(
        title = "Expense",
        amount = amount,
        type = TransactionType.EXPENSE,
        categoryId = "food",
        categoryName = "Food",
        dateMillis = 1L,
        walletId = walletId
    )

    private fun income(walletId: String?, amount: Long) = Transaction(
        title = "Income",
        amount = amount,
        type = TransactionType.INCOME,
        categoryId = "salary",
        categoryName = "Salary",
        dateMillis = 1L,
        walletId = walletId
    )

    private fun transfer(fromId: String?, toId: String?, amount: Long) = Transaction(
        title = "Transfer",
        amount = amount,
        type = TransactionType.EXPENSE,
        categoryId = "transfer",
        categoryName = "Transfer",
        dateMillis = 1L,
        walletId = fromId,
        toWalletId = toId
    )

    @Test
    fun `expense decreases the wallet balance`() {
        val id = "bca"
        val result = WalletBalanceCalculator.balance(
            openingBalance = 1_000_000L,
            walletId = id,
            transactions = listOf(expense(id, 250_000L))
        )

        assertEquals(750_000L, result)
    }

    @Test
    fun `income increases the wallet balance`() {
        val id = "bca"
        val result = WalletBalanceCalculator.balance(
            openingBalance = 1_000_000L,
            walletId = id,
            transactions = listOf(income(id, 500_000L))
        )

        assertEquals(1_500_000L, result)
    }

    @Test
    fun `transfer decreases source and increases destination`() {
        val wallets = listOf(wallet("bca", 1_000_000L), wallet("mandiri", 200_000L))
        val transactions = listOf(transfer("bca", "mandiri", 300_000L))

        val balances = WalletBalanceCalculator.balances(wallets, transactions)

        assertEquals(700_000L, balances["bca"])
        assertEquals(500_000L, balances["mandiri"])
    }

    @Test
    fun `removing a transaction reverses its effect`() {
        val id = "bca"
        val row = expense(id, 250_000L)

        val withRow = WalletBalanceCalculator.balance(1_000_000L, id, listOf(row))
        val deleted = WalletBalanceCalculator.balance(1_000_000L, id, emptyList())

        assertEquals(750_000L, withRow)
        assertEquals(1_000_000L, deleted)
    }

    @Test
    fun `editing the amount changes the derived balance`() {
        val id = "bca"
        val original = expense(id, 250_000L)
        val edited = original.copy(amount = 400_000L)

        val before = WalletBalanceCalculator.balance(1_000_000L, id, listOf(original))
        val after = WalletBalanceCalculator.balance(1_000_000L, id, listOf(edited))

        assertEquals(750_000L, before)
        assertEquals(600_000L, after)
    }

    @Test
    fun `editing income amount recalculates selected wallet balance`() {
        val id = "ovo"
        val original = income(id, 100_000L)
        val edited = original.copy(amount = 150_000L)

        assertEquals(1_100_000L, WalletBalanceCalculator.balance(1_000_000L, id, listOf(original)))
        assertEquals(1_150_000L, WalletBalanceCalculator.balance(1_000_000L, id, listOf(edited)))
    }

    @Test
    fun `deleting income restores opening balance`() {
        val id = "ovo"
        val withIncome = WalletBalanceCalculator.balance(1_000_000L, id, listOf(income(id, 100_000L)))
        val afterDelete = WalletBalanceCalculator.balance(1_000_000L, id, emptyList())

        assertEquals(1_100_000L, withIncome)
        assertEquals(1_000_000L, afterDelete)
    }

    @Test
    fun `reassigning income moves its balance effect to the newly selected wallet`() {
        val wallets = listOf(wallet("bca", 100_000L), wallet("ovo", 50_000L))
        val before = income("bca", 20_000L)
        val after = before.copy(walletId = "ovo")

        val beforeBalances = WalletBalanceCalculator.balances(wallets, listOf(before))
        val afterBalances = WalletBalanceCalculator.balances(wallets, listOf(after))

        assertEquals(120_000L, beforeBalances["bca"])
        assertEquals(50_000L, beforeBalances["ovo"])
        assertEquals(100_000L, afterBalances["bca"])
        assertEquals(70_000L, afterBalances["ovo"])
    }

    @Test
    fun `editing and deleting transfer recomputes both wallet balances`() {
        val wallets = listOf(wallet("bca", 500_000L), wallet("ovo", 100_000L))
        val original = transfer("bca", "ovo", 50_000L)
        val edited = original.copy(amount = 75_000L)

        val originalBalances = WalletBalanceCalculator.balances(wallets, listOf(original))
        val editedBalances = WalletBalanceCalculator.balances(wallets, listOf(edited))
        val deletedBalances = WalletBalanceCalculator.balances(wallets, emptyList())

        assertEquals(450_000L, originalBalances["bca"])
        assertEquals(150_000L, originalBalances["ovo"])
        assertEquals(425_000L, editedBalances["bca"])
        assertEquals(175_000L, editedBalances["ovo"])
        assertEquals(500_000L, deletedBalances["bca"])
        assertEquals(100_000L, deletedBalances["ovo"])
    }

    @Test
    fun `transactions without a wallet id do not affect wallets`() {
        val wallets = listOf(wallet("bca", 1_000_000L))
        val transactions = listOf(expense(null, 250_000L), income(null, 100_000L))

        val balances = WalletBalanceCalculator.balances(wallets, transactions)

        assertEquals(1_000_000L, balances["bca"])
    }

    @Test
    fun `balances may go negative instead of being clamped`() {
        val id = "bca"
        val result = WalletBalanceCalculator.balance(
            openingBalance = 100_000L,
            walletId = id,
            transactions = listOf(expense(id, 150_000L))
        )

        assertEquals(-50_000L, result)
    }

    @Test
    fun `editing a wallet balance shifts opening balance so derived matches desired`() {
        val currentOpening = 500_000L
        val currentDerived = 750_000L
        val desired = 1_000_000L

        val newOpening = WalletBalanceCalculator.adjustedOpeningBalance(
            currentOpeningBalance = currentOpening,
            currentDerivedBalance = currentDerived,
            desiredBalance = desired
        )

        assertEquals(750_000L, newOpening)
        // derived = newOpening + (currentDerived - currentOpening)
        assertEquals(desired, newOpening + (currentDerived - currentOpening))
    }
}
