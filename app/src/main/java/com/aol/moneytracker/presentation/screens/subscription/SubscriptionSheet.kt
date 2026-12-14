package com.aol.moneytracker.presentation.screens.subscription

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aol.moneytracker.R
import com.aol.moneytracker.domain.model.BillingCycle
import com.aol.moneytracker.domain.model.Subscription
import com.aol.moneytracker.presentation.components.AmountHero
import com.aol.moneytracker.presentation.components.FormChip
import com.aol.moneytracker.presentation.components.FormIcon
import com.aol.moneytracker.presentation.components.LiquidButton
import com.aol.moneytracker.presentation.components.LiquidSwitcher
import com.aol.moneytracker.presentation.components.ListRow
import com.aol.moneytracker.presentation.components.ListTextRow
import com.aol.moneytracker.presentation.components.ModalTopBarButton
import com.aol.moneytracker.presentation.components.SheetButtons
import com.aol.moneytracker.presentation.components.SheetColors
import com.aol.moneytracker.presentation.components.StandardModalBottomSheet
import com.aol.moneytracker.presentation.components.WalletPickerSheet
import com.aol.moneytracker.presentation.screens.wallet.WalletStateHolder
import com.aol.moneytracker.presentation.screens.wallet.bankWithCustomBracket
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

/** Names offered as a shortcut; any other can be typed. */
private val Suggestions =
    listOf("Netflix", "Spotify", "YouTube Premium", "iCloud+", "Disney+", "ChatGPT")

private const val MillisPerDay = 86_400_000L

/** Adds a subscription, or changes [initial]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubscriptionSheet(
    initial: Subscription?,
    onDismiss: () -> Unit,
    onSave: (Subscription) -> Unit,
    onDelete: (String) -> Unit
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val shownDue = remember { (initial?.nextDue(LocalDate.now()) ?: LocalDate.now()).toEpochDay() }

    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var rawAmount by rememberSaveable { mutableStateOf(initial?.amount?.toString().orEmpty()) }
    var cycle by rememberSaveable { mutableStateOf(initial?.cycle ?: BillingCycle.MONTHLY) }
    var dueDay by rememberSaveable { mutableLongStateOf(shownDue) }
    var walletId by rememberSaveable { mutableStateOf(initial?.walletId) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var pickingWallet by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }

    val amount = rawAmount.toLongOrNull() ?: 0L
    val ready = name.isNotBlank() && amount > 0L
    val wallet = WalletStateHolder.wallets.firstOrNull { it.id == walletId }
    val saveLabel = stringResource(
        when {
            amount <= 0L -> R.string.subs_need_amount
            name.isBlank() -> R.string.subs_need_name
            else -> R.string.subs_save
        }
    )
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary

    StandardModalBottomSheet(
        onDismissRequest = onDismiss,
        title = stringResource(if (initial == null) R.string.subs_add else R.string.subs_edit),
        actions = {
            if (initial != null) {
                ModalTopBarButton(
                    icon = Icons.Outlined.Delete,
                    onClick = { confirmingDelete = true },
                    contentDescription = stringResource(R.string.subs_delete)
                )
            }
        },
        footer = {
            SheetButtons(
                LiquidButton(
                    label = saveLabel,
                    icon = null,
                    containerColor = accent,
                    contentColor = onAccent,
                    enabled = ready,
                    prominent = true,
                    onClick = {
                        onSave(
                            Subscription(
                                id = initial?.id ?: UUID.randomUUID().toString(),
                                name = name.trim(),
                                amount = amount,
                                cycle = cycle,
                                // An untouched date keeps the one the cycle is counted from.
                                firstDue = initial?.firstDue
                                    ?.takeIf { dueDay == shownDue && cycle == initial.cycle }
                                    ?: LocalDate.ofEpochDay(dueDay),
                                walletId = walletId,
                                createdAt = initial?.createdAt ?: System.currentTimeMillis()
                            )
                        )
                        dismiss()
                    }
                )
            )
        }
    ) {
        AmountHero(
            raw = rawAmount,
            onRawChange = { rawAmount = it },
            label = stringResource(R.string.subs_amount),
            color = MaterialTheme.colorScheme.onSurface,
            error = null
        )

        val cycles = BillingCycle.entries
        val cycleLabels = cycles.map { stringResource(it.labelRes) }
        LiquidSwitcher(
            descriptions = cycleLabels,
            selectedIndex = cycle.ordinal,
            onSelect = { cycle = cycles[it] },
            surface = SheetColors.container
        ) { index, color ->
            Text(
                text = cycleLabels[index],
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = color,
                maxLines = 1
            )
        }

        ListTextRow(
            value = name,
            onValueChange = { name = it.take(40) },
            placeholder = stringResource(R.string.subs_name),
            icon = Icons.Outlined.Label
        )
        if (initial == null) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Suggestions.forEach { suggestion ->
                    FormChip(
                        label = "  $suggestion  ",
                        selected = name == suggestion,
                        onClick = { name = suggestion }
                    )
                }
            }
        }

        ListRow(
            title = LocalDate.ofEpochDay(dueDay)
                .format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale)),
            subtitle = stringResource(R.string.subs_next_due),
            leading = { FormIcon(Icons.Outlined.CalendarMonth) },
            onClick = { pickingDate = true }
        )
        ListRow(
            title = wallet?.bankWithCustomBracket(context)
                ?: stringResource(R.string.subs_no_wallet),
            subtitle = stringResource(R.string.subs_paid_from),
            leading = { FormIcon(Icons.Outlined.AccountBalanceWallet) },
            onClick = { pickingWallet = true },
            trailing = {
                if (wallet != null) {
                    IconButton(onClick = { walletId = null }) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.subs_clear_wallet)
                        )
                    }
                }
            }
        )
    }

    if (pickingDate) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = dueDay * MillisPerDay)
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        picker.selectedDateMillis?.let { dueDay = Math.floorDiv(it, MillisPerDay) }
                        pickingDate = false
                    }
                ) { Text(stringResource(R.string.subs_save)) }
            },
            dismissButton = {
                TextButton(onClick = { pickingDate = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = picker)
        }
    }

    if (pickingWallet) {
        WalletPickerSheet(
            title = stringResource(R.string.subs_paid_from),
            wallets = WalletStateHolder.wallets,
            selectedWalletId = walletId.orEmpty(),
            onSelect = { walletId = it.id },
            onDismiss = { pickingWallet = false }
        )
    }

    if (confirmingDelete && initial != null) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.subs_delete)) },
            text = { Text(stringResource(R.string.subs_delete_message, initial.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDelete = false
                        onDelete(initial.id)
                        onDismiss()
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
