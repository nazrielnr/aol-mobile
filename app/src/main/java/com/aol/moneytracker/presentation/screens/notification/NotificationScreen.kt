package com.aol.moneytracker.presentation.screens.notification

import com.aol.moneytracker.presentation.components.SmoothShape
import com.aol.moneytracker.presentation.components.ControlHeight
import com.aol.moneytracker.presentation.components.liquidTouch
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aol.moneytracker.R
import com.aol.moneytracker.MoneyTrackerApp
import com.aol.moneytracker.TransactionCandidatesActivity
import com.aol.moneytracker.domain.model.Category
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.notification.NotificationAccessManager
import com.aol.moneytracker.notification.NotificationCapturePreferences
import com.aol.moneytracker.presentation.components.EmptyStateView
import com.aol.moneytracker.presentation.components.FinLogoCircleBadge
import com.aol.moneytracker.presentation.components.StandardModalBottomSheet
import com.aol.moneytracker.presentation.components.UniversalSubScreenScaffold
import com.aol.moneytracker.presentation.components.getCategoryColor
import com.aol.moneytracker.presentation.components.getCategoryIcon
import com.aol.moneytracker.presentation.screens.wallet.TransactionWalletMeta
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.AppLanguage
import com.aol.moneytracker.util.CurrencyFormatter
import com.aol.moneytracker.util.DateFormatter
import com.aol.moneytracker.util.LanguageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.aol.moneytracker.presentation.components.SheetButtons
import com.aol.moneytracker.presentation.components.SheetGroup
import com.aol.moneytracker.presentation.components.SheetHero
import com.aol.moneytracker.presentation.components.SheetRow
import com.aol.moneytracker.presentation.components.LiquidButton
import com.aol.moneytracker.presentation.components.FormIcon
import androidx.compose.material.icons.outlined.MarkEmailUnread

enum class NotificationCategory {
    TRANSACTION,
    INSIGHT,
    REMINDER
}

data class AppNotification(
    val id: String,
    val titleId: String,
    val titleEn: String,
    val messageId: String,
    val messageEn: String,
    val tagId: String,
    val tagEn: String,
    val category: NotificationCategory,
    val iconKey: String,
    val timestampMillis: Long,
    val isRead: Boolean = false,
    val amount: Long? = null,
    val transactionType: TransactionType? = null,
    val isTransfer: Boolean = false,
    val walletProviderKey: String? = null,
    val walletLabel: String? = null,
    val walletCategoryLabel: String? = null,
    val locationLabel: String? = null
) {
    fun localizedTitle(isEnglish: Boolean): String = if (isEnglish) titleEn else titleId
    fun localizedMessage(isEnglish: Boolean): String = if (isEnglish) messageEn else messageId
    fun localizedTag(isEnglish: Boolean): String = if (isEnglish) tagEn else tagId
}

/**
 * Process-wide reactive Notification State Holder.
 * Keeps the unread indicator in [com.aol.moneytracker.presentation.components.GlobalTopBar] and [NotificationScreen]
 * synchronized in real time across Activities.
 */
object NotificationStateHolder {
    val notifications = mutableStateListOf<AppNotification>()
    private var initialized = false

    val unreadCount: Int
        get() {
            ensureInitialized()
            return notifications.count { !it.isRead }
        }

    val hasUnread: Boolean
        get() = unreadCount > 0

    fun ensureInitialized() {
        if (!initialized) {
            initialized = true
        }
    }

    fun markAsRead(id: String) {
        ensureInitialized()
        val index = notifications.indexOfFirst { it.id == id }
        if (index != -1 && !notifications[index].isRead) {
            notifications[index] = notifications[index].copy(isRead = true)
        }
    }

    fun toggleReadStatus(id: String) {
        ensureInitialized()
        val index = notifications.indexOfFirst { it.id == id }
        if (index != -1) {
            val current = notifications[index]
            notifications[index] = current.copy(isRead = !current.isRead)
        }
    }

    fun markAllAsRead() {
        ensureInitialized()
        for (i in notifications.indices) {
            if (!notifications[i].isRead) {
                notifications[i] = notifications[i].copy(isRead = true)
            }
        }
    }

    fun deleteNotification(id: String) {
        ensureInitialized()
        notifications.removeAll { it.id == id }
    }

    /**
     * Automatically pushes a live unread notification whenever a new transaction or transfer is recorded.
     */
    fun onTransactionRecorded(context: Context, transaction: Transaction) {
        ensureInitialized()
        val isTransfer = transaction.categoryId.equals("transfer", ignoreCase = true)
        val formattedAmount = CurrencyFormatter.formatRupiah(transaction.amount)

        if (isTransfer) {
            val info = TransactionWalletMeta.resolveTransfer(context, transaction)
            notifications.add(
                0,
                AppNotification(
                    id = "tx_live_${System.currentTimeMillis()}",
                    titleId = transaction.title.ifBlank { "Transfer Antar Rekening" },
                    titleEn = transaction.title.ifBlank { "Account Transfer" },
                    messageId = "Transfer saldo sebesar $formattedAmount (${info.routeLabel}) berhasil diproses.",
                    messageEn = "Balance transfer of $formattedAmount (${info.routeLabel}) has been processed.",
                    tagId = "Transfer Saldo",
                    tagEn = "Transfer",
                    category = NotificationCategory.TRANSACTION,
                    iconKey = "swap_horiz",
                    timestampMillis = transaction.dateMillis,
                    isRead = false,
                    amount = transaction.amount,
                    transactionType = TransactionType.EXPENSE,
                    isTransfer = true,
                    walletProviderKey = info.fromProviderKey,
                    walletLabel = info.routeLabel,
                    walletCategoryLabel = info.fromTopWalletInfo
                )
            )
        } else {
            val info = TransactionWalletMeta.resolveNormal(context, transaction)
            val category = Category.findCategory(transaction.categoryId, transaction.type)
            val isIncome = transaction.type == TransactionType.INCOME
            notifications.add(
                0,
                AppNotification(
                    id = "tx_live_${System.currentTimeMillis()}",
                    titleId = transaction.title,
                    titleEn = transaction.title,
                    messageId = if (isIncome) {
                        "Pemasukan sebesar $formattedAmount telah ditambahkan ke ${info.bankWithCustomLabel}."
                    } else {
                        "Pengeluaran sebesar $formattedAmount dari ${info.bankWithCustomLabel} telah tercatat."
                    },
                    messageEn = if (isIncome) {
                        "Income of $formattedAmount has been added to ${info.bankWithCustomLabel}."
                    } else {
                        "Expense of $formattedAmount from ${info.bankWithCustomLabel} has been recorded."
                    },
                    tagId = if (isIncome) "Pemasukan" else "Pengeluaran",
                    tagEn = if (isIncome) "Income" else "Expense",
                    category = NotificationCategory.TRANSACTION,
                    iconKey = category.iconKey,
                    timestampMillis = transaction.dateMillis,
                    isRead = false,
                    amount = transaction.amount,
                    transactionType = transaction.type,
                    isTransfer = false,
                    walletProviderKey = info.providerKey,
                    walletLabel = info.bankWithCustomLabel,
                    walletCategoryLabel = info.topWalletInfoLabel
                )
            )
        }
    }

}

@Composable
fun NotificationScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    NotificationStateHolder.ensureInitialized()
    val notifications = NotificationStateHolder.notifications
    val unreadCount = notifications.count { !it.isRead }

    val currentLanguage by LanguageManager.currentLanguage.collectAsState()
    val isEnglish = currentLanguage == AppLanguage.ENGLISH

    var selectedNotificationForDetail by remember { mutableStateOf<AppNotification?>(null) }

    val groupedNotifications = remember(notifications.toList(), currentLanguage) {
        notifications.groupBy { DateFormatter.formatDateGroup(it.timestampMillis) }
    }

    val listState = rememberLazyListState()

    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as? MoneyTrackerApp }
    val hasAccess by NotificationAccessManager.hasAccess.collectAsState()
    val captureEnabled by NotificationCapturePreferences.enabled.collectAsState()
    // Payment confirmations are notifications; Android 13+ needs the user's OK to show them.
    val notificationPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    val capturedCount by remember(app) {
        app?.capturedNotificationRepository?.observeCount() ?: flowOf(0)
    }.collectAsState(initial = 0)
    val pendingCandidateCount by remember(app) {
        app?.transactionCandidateRepository?.observePendingCount() ?: flowOf(0)
    }.collectAsState(initial = 0)

    UniversalSubScreenScaffold(
        title = stringResource(R.string.notifications_title),
        onBackClick = onBackClick,
        isScrolledOverride = listState.canScrollBackward,
        modifier = modifier,
        actions = {
            if (unreadCount > 0) {
                Surface(
                    onClick = { NotificationStateHolder.markAllAsRead() },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.height(ControlHeight).liquidTouch(CircleShape)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DoneAll,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.notifications_mark_all_read),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    ) { contentPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding
        ) {
            // 0. Notification access onboarding / status (additive, keeps the list below unchanged)
            item(key = "notification_access_onboarding") {
                NotificationAccessOnboardingCard(
                    hasAccess = hasAccess,
                    captureEnabled = captureEnabled,
                    capturedCount = capturedCount,
                    pendingCandidateCount = pendingCandidateCount,
                    onOpenSettings = {
                        NotificationAccessManager.openSettings(context)
                    },
                    onToggleCapture = { enabled ->
                        NotificationCapturePreferences.setEnabled(context, enabled)
                        if (enabled &&
                            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                            !com.aol.moneytracker.notification.CandidateNotifier.canPost(context)
                        ) {
                            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onClearCaptured = {
                        val target = app
                        if (target != null) {
                            target.applicationScope.launch {
                                withContext(Dispatchers.IO) {
                                    target.capturedNotificationRepository.clearAll()
                                }
                            }
                        }
                    },
                    onOpenReviewQueue = {
                        TransactionCandidatesActivity.start(context)
                    }
                )
            }

            // 2. Grouped Notification Items or Empty State
            if (notifications.isEmpty()) {
                item(key = "notif_empty_state") {
                    EmptyStateView(
                        title = stringResource(R.string.notifications_empty_category),
                        message = stringResource(R.string.notifications_empty_hint),
                        icon = Icons.Outlined.Notifications
                    )
                }
            } else {
                groupedNotifications.entries.forEachIndexed { index, (dateGroup, itemsInGroup) ->
                    item(key = "header_$dateGroup") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp)
                                        .padding(top = 12.dp, bottom = 4.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                    thickness = 1.dp
                                )
                            } else {
                                Spacer(modifier = Modifier.height(4.dp))
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = 20.dp,
                                        end = 20.dp,
                                        top = 4.dp,
                                        bottom = 6.dp
                                    ),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = dateGroup,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 12.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Text(
                                    text = stringResource(
                                        R.string.notifications_count_format,
                                        itemsInGroup.size
                                    ),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    items(
                        items = itemsInGroup,
                        key = { it.id }
                    ) { notification ->
                        NotificationItemCard(
                            notification = notification,
                            isEnglish = isEnglish,
                            onClick = {
                                NotificationStateHolder.markAsRead(notification.id)
                                selectedNotificationForDetail = notification.copy(isRead = true)
                            }
                        )
                    }
                }
            }
        }
    }

    // Detail Modal Bottom Sheet
    selectedNotificationForDetail?.let { activeNotif ->
        val liveNotif = notifications.firstOrNull { it.id == activeNotif.id } ?: activeNotif
        NotificationDetailBottomSheet(
            notification = liveNotif,
            isEnglish = isEnglish,
            onDismiss = { selectedNotificationForDetail = null },
            onToggleRead = {
                NotificationStateHolder.toggleReadStatus(liveNotif.id)
                selectedNotificationForDetail = null
            },
            onDelete = {
                NotificationStateHolder.deleteNotification(liveNotif.id)
                selectedNotificationForDetail = null
            }
        )
    }
}

/**
 * Clean, human-crafted Notification Card matching `ModernTransactionCard` proportions:
 * - No cluttered colored tag pills above the title.
 * - No gaudy colored card borders.
 * - Left: 44dp squircle icon with subtle unread dot badge.
 * - Right: Title + Time on top line, natural 2-line message below, and compact wallet + amount row for transactions.
 */
@Composable
private fun NotificationItemCard(
    notification: AppNotification,
    isEnglish: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isUnread = !notification.isRead
    val accentColor = resolveNotificationAccentColor(notification)
    val leadIcon = resolveNotificationIcon(notification.iconKey)
    val cardBgColor = MaterialTheme.colorScheme.surfaceContainer

    Surface(
        onClick = onClick,
        shape = SmoothShape(18.dp),
        color = cardBgColor,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 5.dp).liquidTouch(SmoothShape(18.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Squircle Icon (44dp, RoundedCornerShape(13.dp) matching ModernTransactionCard) + Unread Dot
            Box(
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(44.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(13.dp))
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = leadIcon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }

                if (isUnread) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(cardBgColor)
                            .padding(1.5.dp)
                            .clip(CircleShape)
                            .background(MoneyTrackerTheme.colors.notificationBadge)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Row 1: Title + Timestamp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = notification.localizedTitle(isEnglish),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (isUnread) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 14.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = DateFormatter.formatTime(notification.timestampMillis),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                        )
                    )
                }

                // Row 2: Concise Message Body
                Text(
                    text = notification.localizedMessage(isEnglish),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 17.5.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                        alpha = if (isUnread) 0.92f else 0.75f
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                // Row 3: Compact Wallet & Amount Footer (only for transaction items)
                if (notification.walletProviderKey != null || notification.amount != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (notification.walletProviderKey != null && notification.walletLabel != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                FinLogoCircleBadge(
                                    idOrName = notification.walletProviderKey,
                                    size = 18.dp
                                )
                                Text(
                                    text = notification.walletLabel,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        if (notification.amount != null) {
                            val isIncome = notification.transactionType == TransactionType.INCOME
                            val prefix = when {
                                notification.isTransfer -> "\u21c4 "
                                isIncome -> "+ "
                                else -> "- "
                            }
                            val amountColor = when {
                                notification.isTransfer -> MaterialTheme.colorScheme.primary
                                isIncome -> MoneyTrackerTheme.colors.income
                                else -> MaterialTheme.colorScheme.error
                            }
                            Text(
                                text = prefix + CurrencyFormatter.formatRupiah(notification.amount),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = amountColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationDetailBottomSheet(
    notification: AppNotification,
    isEnglish: Boolean,
    onDismiss: () -> Unit,
    onToggleRead: () -> Unit,
    onDelete: () -> Unit
) {
    val accentColor = resolveNotificationAccentColor(notification)
    val leadIcon = resolveNotificationIcon(notification.iconKey)

    StandardModalBottomSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.notifications_detail_title),
        footer = {
            SheetButtons(
                LiquidButton(
                    label = stringResource(R.string.action_delete),
                    icon = Icons.Outlined.DeleteOutline,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    onClick = { dismiss { onDelete() } }
                ),
                LiquidButton(
                    label = stringResource(R.string.action_close),
                    icon = Icons.Default.Check,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    prominent = true,
                    onClick = { dismiss() }
                )
            )
        }
    ) {
        val isIncome = notification.transactionType == TransactionType.INCOME
        val amountColor = when {
            notification.isTransfer -> MaterialTheme.colorScheme.primary
            isIncome -> MoneyTrackerTheme.colors.income
            else -> MaterialTheme.colorScheme.error
        }
        val prefix = when {
            notification.isTransfer -> "\u21c4 "
            isIncome -> "+ "
            else -> "- "
        }

        SheetHero(
            label = notification.localizedTitle(isEnglish),
            amount = notification.amount?.let { prefix + CurrencyFormatter.formatRupiah(it) },
            amountColor = amountColor
        )

        SheetGroup {
            SheetRow(
                title = notification.localizedMessage(isEnglish),
                titleMaxLines = 8,
                subtitle = notification.localizedTag(isEnglish),
                last = false,
                leading = { FormIcon(leadIcon, accentColor) }
            )
            val providerKey = notification.walletProviderKey
            val walletLabel = notification.walletLabel
            if (providerKey != null && walletLabel != null) {
                val role = stringResource(
                    if (isIncome) R.string.detail_dest_account else R.string.detail_label_payment_source
                )
                val kind = notification.walletCategoryLabel
                SheetRow(
                    title = walletLabel,
                    subtitle = if (kind.isNullOrBlank()) role else "$role \u2022 $kind",
                    first = false,
                    last = false,
                    leading = { FinLogoCircleBadge(idOrName = providerKey, size = 44.dp) }
                )
            }
            val location = notification.locationLabel
            if (location != null) {
                SheetRow(
                    title = location,
                    titleMaxLines = 2,
                    subtitle = stringResource(R.string.add_tx_location_label),
                    first = false,
                    last = false,
                    leading = { FormIcon(Icons.Outlined.LocationOn) }
                )
            }
            SheetRow(
                title = DateFormatter.formatFriendly(notification.timestampMillis),
                subtitle = stringResource(R.string.detail_label_timestamp),
                first = false,
                last = false,
                leading = { FormIcon(Icons.Outlined.CalendarToday) }
            )
            SheetRow(
                title = stringResource(R.string.notification_mark_unread),
                subtitle = stringResource(R.string.notifications_detail_status),
                first = false,
                onClick = { dismiss { onToggleRead() } },
                leading = { FormIcon(Icons.Outlined.MarkEmailUnread) }
            )
        }
    }
}

@Composable
private fun resolveNotificationAccentColor(notification: AppNotification): Color {
    return when (notification.iconKey) {
        "directions_car" -> getCategoryColor("transport")
        "restaurant" -> getCategoryColor("food")
        "shopping_bag" -> getCategoryColor("shopping")
        "receipt_long" -> getCategoryColor("bills")
        "laptop_mac" -> getCategoryColor("freelance")
        "swap_horiz" -> MaterialTheme.colorScheme.primary
        "insight" -> MoneyTrackerTheme.colors.insightAccent
        "reminder" -> getCategoryColor("bonus")
        "cloud_backup" -> getCategoryColor("savings")
        else -> MaterialTheme.colorScheme.primary
    }
}

private fun resolveNotificationIcon(iconKey: String): ImageVector {
    return when (iconKey) {
        "insight" -> Icons.Outlined.TrendingUp
        "reminder" -> Icons.Outlined.Notifications
        "cloud_backup" -> Icons.Default.CloudDone
        else -> getCategoryIcon(iconKey)
    }
}
