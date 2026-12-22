package com.aol.moneytracker.presentation.screens.notification

import com.aol.moneytracker.presentation.components.categoryLabel
import com.aol.moneytracker.presentation.components.SmoothShape
import com.aol.moneytracker.presentation.components.EmptyStateView
import com.aol.moneytracker.presentation.components.ControlHeight
import com.aol.moneytracker.presentation.components.liquidTouch
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aol.moneytracker.MoneyTrackerApp
import com.aol.moneytracker.R
import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.Category
import com.aol.moneytracker.domain.model.ParseConfidence
import com.aol.moneytracker.domain.model.TransactionCandidate
import com.aol.moneytracker.domain.model.WalletWithBalance
import com.aol.moneytracker.domain.notification.parsing.CandidateLedgerMapper
import com.aol.moneytracker.domain.repository.CandidateConfirmationRequest
import com.aol.moneytracker.domain.repository.CandidateConfirmationResult
import com.aol.moneytracker.presentation.components.FinLogoCircleBadge
import com.aol.moneytracker.presentation.components.StandardModalBottomSheet
import com.aol.moneytracker.presentation.components.UniversalSubScreenScaffold
import com.aol.moneytracker.presentation.screens.wallet.resolveOfficialBankName
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.CurrencyFormatter
import com.aol.moneytracker.util.DateFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.aol.moneytracker.presentation.components.SheetButtons
import com.aol.moneytracker.presentation.components.SheetColors
import com.aol.moneytracker.presentation.components.SheetGroup
import com.aol.moneytracker.presentation.components.SheetHero
import com.aol.moneytracker.presentation.components.SheetRow
import com.aol.moneytracker.presentation.components.LiquidButton
import com.aol.moneytracker.presentation.components.FormIcon
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DeleteOutline

/**
 * Review queue for parsed notification candidates.
 *
 * Nothing on this screen writes to the ledger until the user taps the explicit
 * confirmation button inside the detail sheet.
 */
@Composable
fun CandidateReviewScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    initialCandidateId: Long? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val app = remember(context) { context.applicationContext as? MoneyTrackerApp }

    val pendingFlow = remember(app) {
        app?.transactionCandidateRepository?.observePending()
            ?: flowOf<List<TransactionCandidate>>(emptyList())
    }
    val pending by pendingFlow.collectAsState(initial = emptyList())

    val walletsFlow = remember(app) {
        app?.walletRepository?.observeWalletsWithBalance()
            ?: flowOf<List<WalletWithBalance>>(emptyList())
    }
    val wallets by walletsFlow.collectAsState(initial = emptyList())

    var sheetCandidate by remember { mutableStateOf<TransactionCandidate?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    // Opened from the confirmation notification: show that candidate's sheet once.
    var initialHandled by remember { mutableStateOf(initialCandidateId == null) }
    LaunchedEffect(pending, initialCandidateId) {
        if (!initialHandled) {
            pending.firstOrNull { it.id == initialCandidateId }?.let {
                sheetCandidate = it
                initialHandled = true
            }
        }
    }

    val rejectCandidate: (TransactionCandidate) -> Unit = { candidate ->
        val targetApp = app
        if (targetApp != null) {
            scope.launch {
                val rejected = withContext(Dispatchers.IO) {
                    runCatching { targetApp.transactionCandidateRepository.reject(candidate.id) }
                        .getOrDefault(false)
                }
                com.aol.moneytracker.notification.CandidateNotifier.cancel(context, candidate.id)
                if (rejected) {
                    Toast.makeText(context, R.string.candidate_rejected, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, R.string.candidate_confirm_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val listState = rememberLazyListState()

    UniversalSubScreenScaffold(
        title = stringResource(R.string.candidate_queue_title),
        onBackClick = onBackClick,
        modifier = modifier,
        isScrolledOverride = listState.canScrollBackward
    ) { contentPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = contentPadding.calculateTopPadding() + 4.dp,
                bottom = contentPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "queue_header") {
                QueueHeader(pendingCount = pending.size)
            }

            if (pending.isEmpty()) {
                item(key = "queue_empty") {
                    EmptyQueue()
                }
            } else {
                items(items = pending, key = { it.id }) { candidate ->
                    CandidateCard(
                        candidate = candidate,
                        walletLabel = suggestedWalletLabel(candidate, wallets),
                        onReview = { sheetCandidate = candidate },
                        onReject = { rejectCandidate(candidate) }
                    )
                }
            }
        }
    }

    val selected = sheetCandidate
    if (selected != null) {
        CandidateConfirmSheet(
            candidate = selected,
            wallets = wallets,
            isSubmitting = isSubmitting,
            onDismiss = { if (!isSubmitting) sheetCandidate = null },
            onReject = {
                if (!isSubmitting) {
                    rejectCandidate(selected)
                    sheetCandidate = null
                }
            },
            onConfirm = { walletId ->
                val targetApp = app ?: return@CandidateConfirmSheet
                isSubmitting = true
                scope.launch {
                    val categoryId = CandidateLedgerMapper.suggestedCategoryId(
                        kind = selected.kind,
                        description = selected.description
                    )
                    val categoryName = Category.displayName(context, categoryId)

                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            targetApp.transactionCandidateRepository.confirm(
                                CandidateConfirmationRequest(
                                    candidateId = selected.id,
                                    walletId = walletId,
                                    categoryId = categoryId,
                                    categoryName = categoryName
                                )
                            )
                        }.getOrElse { CandidateConfirmationResult.Failed }
                    }

                    isSubmitting = false
                    sheetCandidate = null
                    com.aol.moneytracker.notification.CandidateNotifier.cancel(context, selected.id)

                    val message = when (result) {
                        is CandidateConfirmationResult.Confirmed -> R.string.candidate_confirmed
                        CandidateConfirmationResult.NotConfirmable -> R.string.candidate_not_confirmable
                        CandidateConfirmationResult.WalletNotFound -> R.string.candidate_no_wallet
                        CandidateConfirmationResult.AlreadyProcessed,
                        CandidateConfirmationResult.NotFound,
                        CandidateConfirmationResult.Failed -> R.string.candidate_confirm_failed
                    }
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

@Composable
private fun QueueHeader(pendingCount: Int) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.candidate_queue_subtitle),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.candidate_count_format, pendingCount),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            ),
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun EmptyQueue() {
    EmptyStateView(
        title = stringResource(R.string.candidate_empty),
        message = stringResource(R.string.candidate_empty_hint),
        icon = Icons.Outlined.Inbox
    )
}

@Composable
private fun CandidateCard(
    candidate: TransactionCandidate,
    walletLabel: String?,
    onReview: () -> Unit,
    onReject: () -> Unit
) {
    val amountColor = when (candidate.kind) {
        CandidateKind.INCOME, CandidateKind.REFUND -> MoneyTrackerTheme.colors.income
        CandidateKind.EXPENSE -> MoneyTrackerTheme.colors.expense
        CandidateKind.TRANSFER, CandidateKind.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = SmoothShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FinLogoCircleBadge(idOrName = candidate.sourceKey, size = 34.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = candidate.sourceLabel
                            ?: candidate.sourceKey?.let { resolveOfficialBankName(it) }
                            ?: stringResource(R.string.candidate_source_unknown),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = DateFormatter.formatFriendly(candidate.occurredAtMillis),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ConfidenceBadge(confidence = candidate.confidence)
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = amountLabel(candidate),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp
                    ),
                    color = amountColor,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.weight(1f))
                KindBadge(kind = candidate.kind)
            }

            val description = candidate.description
            if (!description.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val preview = candidate.notificationPreview
            if (!preview.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (walletLabel != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = walletLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onReject,
                    shape = CircleShape,
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(ControlHeight).liquidTouch(CircleShape)
                ) {
                    Text(
                        text = stringResource(R.string.candidate_reject),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    )
                }

                Button(
                    onClick = onReview,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(ControlHeight).liquidTouch(CircleShape)
                ) {
                    Text(
                        text = stringResource(R.string.candidate_review),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    )
                }
            }

            if (!candidate.isConfirmable && candidate.amount != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.candidate_not_confirmable),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun ConfidenceBadge(confidence: ParseConfidence) {
    val color = when (confidence) {
        ParseConfidence.HIGH -> MoneyTrackerTheme.colors.income
        ParseConfidence.MEDIUM -> MaterialTheme.colorScheme.primary
        ParseConfidence.LOW -> MaterialTheme.colorScheme.tertiary
        ParseConfidence.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(shape = CircleShape, color = color.copy(alpha = 0.12f)) {
        Text(
            text = stringResource(confidenceLabelRes(confidence)),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp
            ),
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun KindBadge(kind: CandidateKind) {
    val color = when (kind) {
        CandidateKind.INCOME, CandidateKind.REFUND -> MoneyTrackerTheme.colors.income
        CandidateKind.EXPENSE -> MoneyTrackerTheme.colors.expense
        CandidateKind.TRANSFER, CandidateKind.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(shape = CircleShape, color = color.copy(alpha = 0.10f)) {
        Text(
            text = stringResource(kindLabelRes(kind)),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.5.sp
            ),
            color = color,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun CandidateConfirmSheet(
    candidate: TransactionCandidate,
    wallets: List<WalletWithBalance>,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onReject: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var selectedWalletId by remember(candidate.id) {
        val suggested = candidate.suggestedWalletId
            ?.takeIf { id -> wallets.any { it.wallet.id == id } }
        mutableStateOf(suggested)
    }

    val categoryId = CandidateLedgerMapper.suggestedCategoryId(candidate.kind, candidate.description)
    val categoryName = categoryLabel(categoryId)

    StandardModalBottomSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.candidate_confirm_title),
        footer = {
            SheetButtons(
                LiquidButton(
                    label = stringResource(R.string.action_cancel),
                    icon = Icons.Default.Close,
                    containerColor = SheetColors.card,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    enabled = !isSubmitting,
                    onClick = onDismiss
                ),
                LiquidButton(
                    label = stringResource(R.string.candidate_confirm_action),
                    icon = Icons.Default.Check,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    enabled = selectedWalletId != null && !isSubmitting && candidate.isConfirmable,
                    prominent = true,
                    onClick = { selectedWalletId?.let(onConfirm) }
                )
            )
        }
    ) {
        val amountColor = if (candidate.kind == CandidateKind.EXPENSE) {
            MoneyTrackerTheme.colors.expense
        } else if (candidate.amount != null) {
            MoneyTrackerTheme.colors.income
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
        SheetHero(
            label = candidate.sourceLabel ?: stringResource(R.string.candidate_source_unknown),
            amount = amountLabel(candidate),
            amountColor = amountColor
        )

        val reference = candidate.reference
        val description = candidate.description
        val details = listOfNotNull(
            stringResource(R.string.candidate_date_label) to
                DateFormatter.formatFriendly(candidate.occurredAtMillis),
            stringResource(R.string.candidate_category_label) to categoryName,
            reference?.takeIf { it.isNotBlank() }?.let {
                stringResource(R.string.candidate_reference_label) to it
            },
            description?.takeIf { it.isNotBlank() }?.let {
                stringResource(R.string.candidate_description_label) to it
            },
            candidate.notificationPreview?.takeIf { it.isNotBlank() }?.let {
                stringResource(R.string.candidate_preview_label) to it
            },
            stringResource(R.string.candidate_confidence_label) to
                stringResource(confidenceLabelRes(candidate.confidence))
        )
        SheetGroup {
            details.forEachIndexed { index, (label, value) ->
                SheetRow(
                    title = value,
                    titleMaxLines = 4,
                    subtitle = label,
                    first = index == 0,
                    last = index == details.lastIndex
                )
            }
        }

        if (candidate.kind == CandidateKind.TRANSFER || !candidate.isConfirmable) {
            Text(
                text = stringResource(
                    if (candidate.kind == CandidateKind.TRANSFER) {
                        R.string.candidate_transfer_not_supported
                    } else {
                        R.string.candidate_not_confirmable
                    }
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }

        SheetGroup(label = stringResource(R.string.candidate_wallet_label)) {
            if (wallets.isEmpty()) {
                SheetRow(title = stringResource(R.string.candidate_no_wallets), titleMaxLines = 3)
            } else {
                wallets.forEachIndexed { index, walletWithBalance ->
                    val wallet = walletWithBalance.wallet
                    SheetRow(
                        title = resolveOfficialBankName(wallet.providerKey, wallet.customName),
                        first = index == 0,
                        last = index == wallets.lastIndex,
                        selected = wallet.id == selectedWalletId,
                        onClick = { if (!isSubmitting) selectedWalletId = wallet.id },
                        leading = { FinLogoCircleBadge(idOrName = wallet.providerKey, size = 36.dp) }
                    )
                }
            }
        }

        if (candidate.isConfirmable) {
            Text(
                text = stringResource(R.string.candidate_wallet_help),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }

        SheetGroup {
            SheetRow(
                title = stringResource(R.string.candidate_reject),
                onClick = { if (!isSubmitting) onReject() },
                leading = { FormIcon(Icons.Outlined.DeleteOutline, MaterialTheme.colorScheme.error) }
            )
        }
    }
}

@Composable
private fun amountLabel(candidate: TransactionCandidate): String {
    val amount = candidate.amount
    if (amount == null) return stringResource(R.string.candidate_amount_unknown)

    val formatted = CurrencyFormatter.formatRupiah(amount)
    return when (candidate.kind) {
        CandidateKind.INCOME, CandidateKind.REFUND -> "+ $formatted"
        CandidateKind.EXPENSE -> "- $formatted"
        CandidateKind.TRANSFER, CandidateKind.UNKNOWN -> formatted
    }
}

private fun suggestedWalletLabel(
    candidate: TransactionCandidate,
    wallets: List<WalletWithBalance>
): String? {
    val walletId = candidate.suggestedWalletId ?: return null
    val wallet = wallets.firstOrNull { it.wallet.id == walletId }?.wallet ?: return null
    return resolveOfficialBankName(wallet.providerKey, wallet.customName)
}

private fun confidenceLabelRes(confidence: ParseConfidence): Int = when (confidence) {
    ParseConfidence.HIGH -> R.string.candidate_confidence_high
    ParseConfidence.MEDIUM -> R.string.candidate_confidence_medium
    ParseConfidence.LOW -> R.string.candidate_confidence_low
    ParseConfidence.NONE -> R.string.candidate_confidence_none
}

private fun kindLabelRes(kind: CandidateKind): Int = when (kind) {
    CandidateKind.EXPENSE -> R.string.candidate_kind_expense
    CandidateKind.INCOME -> R.string.candidate_kind_income
    CandidateKind.REFUND -> R.string.candidate_kind_refund
    CandidateKind.TRANSFER -> R.string.candidate_kind_transfer
    CandidateKind.UNKNOWN -> R.string.candidate_kind_unknown
}
