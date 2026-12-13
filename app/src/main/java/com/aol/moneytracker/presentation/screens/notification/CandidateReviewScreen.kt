package com.aol.moneytracker.presentation.screens.notification

import com.aol.moneytracker.presentation.components.ControlHeight
import androidx.compose.ui.graphics.Color
import com.aol.moneytracker.presentation.components.liquidTouch
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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

/**
 * Review queue for parsed notification candidates.
 *
 * Nothing on this screen writes to the ledger until the user taps the explicit
 * confirmation button inside the detail sheet.
 */
@Composable
fun CandidateReviewScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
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

    val rejectCandidate: (TransactionCandidate) -> Unit = { candidate ->
        val targetApp = app
        if (targetApp != null) {
            scope.launch {
                val rejected = withContext(Dispatchers.IO) {
                    runCatching { targetApp.transactionCandidateRepository.reject(candidate.id) }
                        .getOrDefault(false)
                }
                if (rejected) {
                    Toast.makeText(context, R.string.candidate_rejected, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, R.string.candidate_confirm_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    UniversalSubScreenScaffold(
        title = stringResource(R.string.candidate_queue_title),
        onBackClick = onBackClick,
        modifier = modifier
    ) { contentPadding ->
        LazyColumn(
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
                    val categoryName = context.getString(Category.getCategoryNameRes(categoryId))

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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 56.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Outlined.Inbox,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            modifier = Modifier.size(56.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.candidate_empty),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.candidate_empty_hint),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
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
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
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
    val categoryName = stringResource(Category.getCategoryNameRes(categoryId))

    StandardModalBottomSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.candidate_confirm_title),
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSubmitting,
                    shape = CircleShape,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer),
                    border = null,
                    modifier = Modifier
                        .weight(1f)
                        .height(ControlHeight).liquidTouch(
                            CircleShape,
                            glass = if (!isSubmitting) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f)
                        )
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }

                Button(
                    onClick = { selectedWalletId?.let(onConfirm) },
                    enabled = selectedWalletId != null && !isSubmitting && candidate.isConfirmable,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = Color.Transparent,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .weight(1.35f)
                        .height(ControlHeight).liquidTouch(
                            CircleShape,
                            glass = if (selectedWalletId != null && !isSubmitting && candidate.isConfirmable) MaterialTheme.colorScheme.primary.copy(alpha = 0.88f) else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f)
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.candidate_confirm_action),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    )
                }
            }
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FinLogoCircleBadge(idOrName = candidate.sourceKey, size = 34.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = candidate.sourceLabel ?: stringResource(R.string.candidate_source_unknown),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.weight(1f))
                KindBadge(kind = candidate.kind)
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = amountLabel(candidate),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp
                ),
                color = if (candidate.kind == CandidateKind.EXPENSE) {
                    MoneyTrackerTheme.colors.expense
                } else if (candidate.amount != null) {
                    MoneyTrackerTheme.colors.income
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            Spacer(modifier = Modifier.height(12.dp))

            DetailRow(
                label = stringResource(R.string.candidate_source_label),
                value = candidate.sourceLabel ?: candidate.sourceKey ?: "-"
            )
            DetailRow(
                label = stringResource(R.string.candidate_date_label),
                value = DateFormatter.formatFriendly(candidate.occurredAtMillis)
            )
            DetailRow(
                label = stringResource(R.string.candidate_category_label),
                value = categoryName
            )
            val reference = candidate.reference
            if (!reference.isNullOrBlank()) {
                DetailRow(
                    label = stringResource(R.string.candidate_reference_label),
                    value = reference
                )
            }
            val description = candidate.description
            if (!description.isNullOrBlank()) {
                DetailRow(
                    label = stringResource(R.string.candidate_description_label),
                    value = description
                )
            }
            DetailRow(
                label = stringResource(R.string.candidate_confidence_label),
                value = stringResource(confidenceLabelRes(candidate.confidence))
            )

            val preview = candidate.notificationPreview
            if (!preview.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = stringResource(R.string.candidate_preview_label),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.5.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = preview,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (candidate.kind == CandidateKind.TRANSFER) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.candidate_transfer_not_supported),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp, lineHeight = 16.sp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.9f)
                )
            } else if (!candidate.isConfirmable) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.candidate_not_confirmable),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp, lineHeight = 16.sp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.9f)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = stringResource(R.string.candidate_wallet_label),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (wallets.isEmpty()) {
                Text(
                    text = stringResource(R.string.candidate_no_wallets),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    wallets.forEach { walletWithBalance ->
                        val wallet = walletWithBalance.wallet
                        val isSelected = wallet.id == selectedWalletId
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidTouch(RoundedCornerShape(16.dp))
                                .clickable {
                                    if (!isSubmitting) selectedWalletId = wallet.id
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FinLogoCircleBadge(idOrName = wallet.providerKey, size = 26.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = resolveOfficialBankName(wallet.providerKey, wallet.customName),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 12.5.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (candidate.isConfirmable) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.candidate_wallet_help),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            TextButton(
                onClick = onReject,
                enabled = !isSubmitting,
                modifier = Modifier.align(Alignment.Start).liquidTouch(CircleShape)
            ) {
                Text(
                    text = stringResource(R.string.candidate_reject),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    ),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 12.5.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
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
