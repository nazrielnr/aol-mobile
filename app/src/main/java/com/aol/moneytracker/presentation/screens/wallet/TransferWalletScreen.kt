package com.aol.moneytracker.presentation.screens.wallet

import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aol.moneytracker.R
import com.aol.moneytracker.presentation.components.UniversalSubScreenScaffold
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.CurrencyFormatter
import com.aol.moneytracker.presentation.components.AmountHero
import com.aol.moneytracker.presentation.components.QuickAmounts
import com.aol.moneytracker.presentation.components.WalletPickerSheet
import com.aol.moneytracker.presentation.components.FormSubmitButton
import com.aol.moneytracker.presentation.components.WalletTiles
import com.aol.moneytracker.presentation.components.WalletTile
import com.aol.moneytracker.presentation.components.FormList
import com.aol.moneytracker.presentation.components.ListTextRow
import androidx.compose.material.icons.outlined.Description

@Composable
fun TransferWalletScreen(
    wallets: List<WalletItem>,
    onBackClick: () -> Unit,
    onConfirmTransfer: (
        fromWallet: WalletItem,
        toWallet: WalletItem,
        amount: Long,
        note: String
    ) -> Unit
) {
    val context = LocalContext.current
    val appColors = MoneyTrackerTheme.colors

    var fromWalletId by remember(wallets) {
        mutableStateOf(wallets.firstOrNull()?.id.orEmpty())
    }
    var toWalletId by remember(wallets) {
        mutableStateOf(wallets.getOrNull(1)?.id ?: wallets.firstOrNull()?.id.orEmpty())
    }

    val fromWallet = wallets.firstOrNull { it.id == fromWalletId } ?: wallets.first()
    val toWallet = wallets.firstOrNull { it.id == toWalletId }
        ?: wallets.firstOrNull { it.id != fromWallet.id }
        ?: wallets.first()

    var isSelectingSource by remember { mutableStateOf(false) }
    var isSelectingDestination by remember { mutableStateOf(false) }

    var rawAmount by remember { mutableStateOf("") }
    var transferNote by remember { mutableStateOf("") }

    val parsedAmount = CurrencyFormatter.parseAmount(rawAmount)
    val isInsufficientBalance = parsedAmount > 0L && parsedAmount > fromWallet.balance
    val isSameAccount = fromWallet.id == toWallet.id
    val canSubmit = parsedAmount > 0L && !isSameAccount && !isInsufficientBalance
    val listState = rememberLazyListState()

    UniversalSubScreenScaffold(
        title = stringResource(R.string.wallet_transfer_title),
        onBackClick = onBackClick,
        isScrolledOverride = listState.canScrollBackward,
        bottomBar = { bottomInset ->
            FormSubmitButton(
                text = stringResource(
                    when {
                        parsedAmount <= 0L -> R.string.form_need_amount
                        isInsufficientBalance -> R.string.form_need_balance
                        isSameAccount -> R.string.form_need_accounts
                        else -> R.string.wallet_transfer_submit
                    }
                ),
                enabled = canSubmit,
                bottomInset = bottomInset
            ) {
                onConfirmTransfer(fromWallet, toWallet, parsedAmount, transferNote.trim())
            }
        }
    ) { contentPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                AmountHero(
                    raw = rawAmount,
                    onRawChange = { rawAmount = it },
                    label = stringResource(R.string.wallet_transfer_amount_label),
                    color = MaterialTheme.colorScheme.onSurface,
                    error = if (isInsufficientBalance) {
                        stringResource(
                            R.string.error_insufficient_balance,
                            fromWallet.bankWithCustomBracket(context),
                            CurrencyFormatter.formatRupiah(parsedAmount - fromWallet.balance)
                        )
                    } else null,
                    autoFocus = true,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }

            item {
                val quick = listOf("+100rb" to 100_000L, "+500rb" to 500_000L, "+1jt" to 1_000_000L)
                    .map { (label, delta) ->
                        label to {
                            rawAmount = (CurrencyFormatter.parseAmount(rawAmount) + delta)
                                .coerceAtMost(999_999_999_999L).toString()
                        }
                    }
                val everything = stringResource(R.string.filter_all_amount) to {
                    rawAmount = if (fromWallet.balance > 0L) fromWallet.balance.toString() else ""
                }
                QuickAmounts(quick + everything)
            }

            item {
                WalletTiles(
                    onSwap = {
                        val temp = fromWalletId
                        fromWalletId = toWalletId
                        toWalletId = temp
                    },
                    from = { tile ->
                        WalletTile(
                            role = stringResource(R.string.transfer_from_label),
                            wallet = fromWallet,
                            balance = fromWallet.balance,
                            projected = if (parsedAmount > 0L) {
                                (fromWallet.balance - parsedAmount).coerceAtLeast(0L)
                            } else null,
                            projectedColor = appColors.expense,
                            onClick = { isSelectingSource = true },
                            modifier = tile
                        )
                    },
                    to = { tile ->
                        WalletTile(
                            role = stringResource(R.string.transfer_to_label),
                            wallet = toWallet,
                            balance = toWallet.balance,
                            projected = if (parsedAmount > 0L) toWallet.balance + parsedAmount else null,
                            projectedColor = appColors.income,
                            onClick = { isSelectingDestination = true },
                            modifier = tile
                        )
                    }
                )
            }

            item {
                FormList {
                    ListTextRow(
                        value = transferNote,
                        onValueChange = { transferNote = it },
                        icon = Icons.Outlined.Description,
                        placeholder = stringResource(R.string.wallet_note_optional)
                    )
                }
            }
        }
    }

    if (isSelectingSource) {
        WalletPickerSheet(
            title = stringResource(R.string.pick_account_from),
            wallets = wallets,
            selectedWalletId = fromWallet.id,
            onSelect = { picked ->
                if (picked.id == toWalletId) {
                    toWalletId = fromWalletId
                }
                fromWalletId = picked.id
            },
            onDismiss = { isSelectingSource = false }
        )
    }

    if (isSelectingDestination) {
        WalletPickerSheet(
            title = stringResource(R.string.pick_account_to),
            wallets = wallets,
            selectedWalletId = toWallet.id,
            onSelect = { picked ->
                if (picked.id == fromWalletId) {
                    fromWalletId = toWalletId
                }
                toWalletId = picked.id
            },
            onDismiss = { isSelectingDestination = false }
        )
    }
}
