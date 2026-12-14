package com.aol.moneytracker.presentation.screens.wallet

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import android.content.Context
import com.aol.moneytracker.MoneyTrackerApp
import com.aol.moneytracker.R
import com.aol.moneytracker.presentation.components.FinLogoMapping
import com.aol.moneytracker.domain.model.Wallet
import com.aol.moneytracker.domain.model.WalletWithBalance
import com.aol.moneytracker.util.ThemeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

data class WalletItem(
    val id: String,
    @StringRes val nameRes: Int,
    @StringRes val accountNumberRes: Int,
    val balance: Long,
    @StringRes val typeRes: Int,
    val gradientColors: List<Color>,
    val icon: ImageVector,
    val providerKey: String = id,
    val customName: String? = null,
    val customType: String? = null,
    val customAccountNumber: String? = null,
    val showCategoryOnCard: Boolean = true,
    val showAccountNumberOnCard: Boolean = true,
    val cardDesign: String? = null
)

fun WalletWithBalance.toWalletItem(context: Context): WalletItem {
    val institution = FinLogoMapping.resolveInstitution(wallet.providerKey)
    return WalletItem(
        id = wallet.id,
        nameRes = defaultNameResFor(wallet.providerKey),
        accountNumberRes = defaultAccountNumberResFor(wallet.providerKey),
        balance = balance,
        typeRes = institution.category.labelRes,
        gradientColors = FinLogoMapping.resolveCardGradient(
            context,
            wallet.providerKey,
            ThemeManager.isDarkMode.value
        ),
        icon = institution.fallbackIcon,
        providerKey = wallet.providerKey,
        customName = wallet.customName,
        customType = wallet.customType,
        customAccountNumber = wallet.customAccountNumber,
        showCategoryOnCard = wallet.showCategoryOnCard,
        showAccountNumberOnCard = wallet.showAccountNumberOnCard,
        cardDesign = wallet.cardDesign
    )
}

/**
 * Converts the UI model back into the persisted model. `balance` is the user's
 * desired *current* balance; the repository turns it into an opening-balance
 * adjustment when editing.
 */
fun WalletItem.toDomainWallet(): Wallet = Wallet(
    id = id,
    providerKey = providerKey,
    customName = customName,
    customType = customType,
    customAccountNumber = customAccountNumber,
    openingBalance = balance,
    showCategoryOnCard = showCategoryOnCard,
    showAccountNumberOnCard = showAccountNumberOnCard,
    sortOrder = 0,
    createdAt = 0L,
    cardDesign = cardDesign
)

private fun defaultNameResFor(providerKey: String): Int = when (providerKey.trim().lowercase()) {
    "bca" -> R.string.wallet_bca_name
    "mandiri" -> R.string.wallet_mandiri_name
    "gopay" -> R.string.wallet_gopay_name
    "cash", "tunai" -> R.string.wallet_cash_name
    else -> R.string.wallet_bca_name
}

private fun defaultAccountNumberResFor(providerKey: String): Int =
    when (providerKey.trim().lowercase()) {
        "mandiri" -> R.string.wallet_mandiri_number
        "gopay" -> R.string.wallet_gopay_number
        "cash", "tunai" -> R.string.wallet_cash_number
        else -> R.string.wallet_bca_number
    }

object WalletStateHolder {
    /**
     * Observable list kept for the existing Compose UI. It is populated from
     * Room and refreshed by [WalletRepository] flows; it is never the source of
     * truth for balances.
     */
    val wallets = mutableStateListOf<WalletItem>()
    private var initialized = false

    /** False until the first read is in, so an empty list is not mistaken for having no wallets. */
    var isLoaded by mutableStateOf(false)
        private set

    @Synchronized
    fun ensureInitialized(context: Context) {
        if (initialized) return
        val app = context.applicationContext as? MoneyTrackerApp ?: return
        initialized = true

        app.applicationScope.launch {
            app.walletRepository.observeWalletsWithBalance()
                .map { list -> list.map { it.toWalletItem(app) } }
                .flowOn(Dispatchers.Default)
                .collect(::show)
        }
    }

    /**
     * For screens that cannot draw their first frame without the wallets. It only has to wait when
     * the process was restored straight into one of them.
     */
    fun requireLoaded(context: Context) {
        ensureInitialized(context)
        if (isLoaded) return
        val app = context.applicationContext as? MoneyTrackerApp ?: return
        show(
            runBlocking(Dispatchers.IO) {
                app.walletRepository.getWalletsWithBalance().map { it.toWalletItem(app) }
            }
        )
    }

    private fun show(items: List<WalletItem>) {
        Snapshot.withMutableSnapshot {
            wallets.clear()
            wallets.addAll(items)
            isLoaded = true
        }
    }

    /**
     * Validation-only transfer check. The ledger row written afterwards is what
     * actually moves the balances, so there is no in-memory mutation here.
     */
    fun canTransfer(fromId: String, toId: String, amount: Long): Boolean {
        if (!WalletTransferPolicy.hasDistinctWallets(fromId, toId)) return false
        val fromWallet = wallets.firstOrNull { it.id == fromId } ?: return false
        val toWallet = wallets.firstOrNull { it.id == toId } ?: return false
        return WalletTransferPolicy.apply(
            fromBalance = fromWallet.balance,
            toBalance = toWallet.balance,
            amount = amount
        ).success
    }

    /**
     * Balances are derived from the ledger, so recording a transaction in Room
     * is enough. This hook now only keeps the notification feed in sync.
     */
    fun applyTransactionEffect(
        context: Context,
        transaction: com.aol.moneytracker.domain.model.Transaction
    ) {
        ensureInitialized(context)
        com.aol.moneytracker.presentation.screens.notification.NotificationStateHolder.onTransactionRecorded(
            context = context,
            transaction = transaction
        )
    }
}
