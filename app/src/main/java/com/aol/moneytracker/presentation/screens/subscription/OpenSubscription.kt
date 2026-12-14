package com.aol.moneytracker.presentation.screens.subscription

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.derivedStateOf
import com.aol.moneytracker.presentation.components.EmptyStateView
import com.aol.moneytracker.presentation.components.TopFadeScrim
import com.aol.moneytracker.presentation.components.glassBackdrop
import com.aol.moneytracker.presentation.components.rememberGlassBackdrop
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import com.aol.moneytracker.MoneyTrackerApp
import com.aol.moneytracker.R
import com.aol.moneytracker.data.local.entity.SubscriptionPaymentEntity
import com.aol.moneytracker.domain.model.Subscription
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.presentation.components.LiquidButton
import com.aol.moneytracker.presentation.components.LiquidButtonRow
import com.aol.moneytracker.presentation.components.ModernTransactionCard
import com.aol.moneytracker.presentation.components.TransactionDetailBottomSheet
import com.aol.moneytracker.presentation.components.WalletPassRatio
import com.aol.moneytracker.presentation.components.WalletPickerSheet
import com.aol.moneytracker.presentation.screens.wallet.RoundButton
import com.aol.moneytracker.presentation.screens.wallet.WalletStateHolder
import com.aol.moneytracker.presentation.screens.wallet.bankWithCustomBracket
import com.aol.moneytracker.util.BalanceVisibility
import com.aol.moneytracker.util.DateFormatter
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun mix(from: Float, to: Float, fraction: Float) = from + (to - from) * fraction

/** What has been paid for each subscription, newest first. */
@Composable
internal fun rememberSubscriptionPayments(
    transactions: List<Transaction>
): Map<String, List<Transaction>> {
    val app = LocalContext.current.applicationContext as MoneyTrackerApp
    val flow = remember { app.database.subscriptionDao().observePayments() }
    val payments by flow.collectAsState(initial = emptyList())
    return remember(payments, transactions) {
        val subscriptionOf = payments.associate { it.transactionId to it.subscriptionId }
        transactions.filter { it.id in subscriptionOf }
            .sortedByDescending { it.dateMillis }
            .groupBy { subscriptionOf.getValue(it.id) }
    }
}

/**
 * The open subscription: its card grows out of the small one that was tapped, with what has been
 * paid under it. Swiping sideways moves to the next one; tapping the card, pulling the page down or
 * going back sends it home.
 */
@Composable
internal fun OpenSubscription(
    items: List<Subscription>,
    openId: String,
    headerEdge: Dp,
    onOpenId: (String) -> Unit,
    lift: Animatable<Float, *>,
    origin: (String) -> Rect?,
    histories: MutableMap<String, LazyListState>,
    payments: Map<String, List<Transaction>>,
    onClose: () -> Unit,
    onLiftBack: () -> Unit,
    onEdit: (String) -> Unit,
    onDeleteTransaction: (Long) -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as MoneyTrackerApp
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val barHeight = statusBarHeight + 70.dp
    val today = LocalDate.now()

    val openIndex = items.indexOfFirst { it.id == openId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = openIndex) { items.size }
    val latest by rememberUpdatedState(items)
    val report by rememberUpdatedState(onOpenId)
    LaunchedEffect(pager) {
        var last = pager.currentPage
        snapshotFlow { pager.currentPage }.collect { page ->
            if (page != last) latest.getOrNull(page)?.let { report(it.id) }
            last = page
        }
    }
    // An edit can move the open one along the list, which is sorted by due date.
    LaunchedEffect(openIndex) {
        if (openIndex != pager.currentPage && !pager.isScrollInProgress) pager.scrollToPage(openIndex)
    }

    var paying by rememberSaveable { mutableStateOf<String?>(null) }
    var payWallet by rememberSaveable { mutableStateOf<String?>(null) }
    var shown by remember { mutableStateOf<Transaction?>(null) }
    var deleting by remember { mutableStateOf<Transaction?>(null) }

    // Pulling down past the top takes the page back, as pulling the wallet card does.
    val close by rememberUpdatedState(onClose)
    val liftBack by rememberUpdatedState(onLiftBack)
    val pull = remember {
        object : NestedScrollConnection {
            var pulled = 0f

            private fun move(dy: Float) {
                pulled = (pulled + dy).coerceAtLeast(0f)
                val range = with(density) { 600.dp.toPx() }
                scope.launch { lift.snapTo(1f - (pulled / range).coerceAtMost(0.6f)) }
            }

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pulled <= 0f || available.y >= 0f) return Offset.Zero
                move(available.y)
                return Offset(0f, available.y)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                move(available.y)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pulled <= 0f) return Velocity.Zero
                if (pulled > with(density) { 72.dp.toPx() }) close() else liftBack()
                pulled = 0f
                return available
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cardWidth = maxWidth - 40.dp
        val cardHeight = cardWidth / WalletPassRatio

        val background = MaterialTheme.colorScheme.background
        val backdrop = rememberGlassBackdrop()
        val scrolled by remember(items) {
            derivedStateOf {
                histories[items.getOrNull(pager.currentPage)?.id]?.canScrollBackward == true
            }
        }
        // Clear where nothing is drawn, so that the page can still fade in over the deck.
        Box(Modifier.fillMaxSize().glassBackdrop(backdrop, Color.Transparent)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = (lift.value * 1.6f).coerceIn(0f, 1f) }
                .background(background)
                // Nothing underneath is to be touched.
                .pointerInput(Unit) {}
        )

        HorizontalPager(
            state = pager,
            key = { items.getOrNull(it)?.id ?: it },
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    val edge = headerEdge.toPx() * (1f - lift.value).coerceIn(0f, 1f)
                    clipRect(top = edge) { this@drawWithContent.drawContent() }
                }
                .nestedScroll(pull)
        ) { index ->
            val item = items.getOrNull(index) ?: return@HorizontalPager
            val list = rememberLazyListState()
            SideEffect { histories[item.id] = list }
            val history = payments[item.id].orEmpty()
            // Fades and rises in behind the card.
            val arriving = Modifier.graphicsLayer {
                alpha = ((lift.value - 0.6f) / 0.4f).coerceIn(0f, 1f)
                translationY = 120.dp.toPx() * (1f - lift.value)
            }

            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = barHeight + 6.dp, bottom = 120.dp)
            ) {
                item(key = "card") {
                    OpenCard(
                        item = item,
                        today = today,
                        width = cardWidth,
                        height = cardHeight,
                        progress = { if (index == pager.currentPage) lift.value else 1f },
                        origin = { origin(item.id) },
                        onClick = onClose
                    )
                }
                item(key = "actions") {
                    LiquidButtonRow(
                        buttons = listOf(
                            LiquidButton(
                                label = stringResource(R.string.subs_pay),
                                icon = Icons.Default.Check,
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                onClick = {
                                    paying = item.id
                                    payWallet = item.walletId
                                        ?.takeIf { id -> WalletStateHolder.wallets.any { it.id == id } }
                                }
                            ),
                            LiquidButton(
                                label = stringResource(R.string.wallet_action_edit),
                                icon = Icons.Outlined.Edit,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                onClick = { onEdit(item.id) }
                            )
                        ),
                        surfaceColor = MaterialTheme.colorScheme.background,
                        modifier = Modifier
                            .padding(start = 16.dp, end = 16.dp, top = 18.dp)
                            .then(arriving)
                    )
                }
                if (history.isEmpty()) {
                    item(key = "none") {
                        EmptyStateView(
                            title = stringResource(R.string.subs_history_none),
                            message = stringResource(R.string.subs_history_empty),
                            modifier = arriving
                        )
                    }
                } else {
                    item(key = "history") {
                        Row(
                            modifier = arriving
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.subs_history),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = BalanceVisibility.format(history.sumOf { it.amount }),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                history.groupBy { DateFormatter.formatDateGroup(it.dateMillis) }.forEach { (day, rows) ->
                    item(key = "day-$day") {
                        Text(
                            text = day,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = arriving.padding(start = 24.dp, top = 12.dp, bottom = 8.dp)
                        )
                    }
                    rows.forEachIndexed { position, tx ->
                        item(key = tx.id) {
                            ModernTransactionCard(
                                transaction = tx,
                                onClick = { shown = tx },
                                modifier = arriving,
                                first = position == 0,
                                last = position == rows.lastIndex
                            )
                        }
                    }
                }
            }
        }

        }

        TopFadeScrim(
            modifier = Modifier.graphicsLayer { alpha = ((lift.value - 0.5f) * 2f).coerceIn(0f, 1f) },
            height = barHeight + 24.dp,
            isScrolled = scrolled,
            backdrop = backdrop
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(barHeight)
                .graphicsLayer { alpha = ((lift.value - 0.5f) * 2f).coerceIn(0f, 1f) }
                // Keeps touches off what runs beneath.
                .pointerInput(Unit) {}
        ) {
            Box(Modifier.padding(start = 20.dp, top = statusBarHeight + 14.dp)) {
                RoundButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    label = stringResource(R.string.action_back),
                    onClick = onClose
                )
            }
        }
    }

    val payingItem = items.firstOrNull { it.id == paying }
    val wallet = WalletStateHolder.wallets.firstOrNull { it.id == payWallet }
    if (payingItem != null && wallet == null) {
        WalletPickerSheet(
            title = stringResource(R.string.subs_paid_from),
            wallets = WalletStateHolder.wallets,
            selectedWalletId = "",
            onSelect = { payWallet = it.id },
            // The sheet also dismisses itself after a pick.
            onDismiss = { if (payWallet == null) paying = null }
        )
    }
    if (payingItem != null && wallet != null) {
        val locale = LocalConfiguration.current.locales[0]
        val last = payments[payingItem.id]?.firstOrNull()
        val category = stringResource(R.string.category_bills)
        val message = stringResource(
            R.string.subs_pay_message,
            BalanceVisibility.format(payingItem.amount),
            wallet.bankWithCustomBracket(context)
        )
        val before = last?.let {
            stringResource(
                R.string.subs_pay_last,
                java.text.SimpleDateFormat("d MMMM yyyy", locale).format(java.util.Date(it.dateMillis))
            )
        }
        AlertDialog(
            onDismissRequest = { paying = null },
            title = { Text(stringResource(R.string.subs_pay_title)) },
            text = { Text(listOfNotNull(message, before).joinToString("\n\n")) },
            confirmButton = {
                TextButton(
                    onClick = {
                        paying = null
                        val transaction = Transaction(
                            title = payingItem.name,
                            amount = payingItem.amount,
                            type = TransactionType.EXPENSE,
                            categoryId = "bills",
                            categoryName = category,
                            dateMillis = System.currentTimeMillis(),
                            walletId = wallet.id
                        )
                        app.applicationScope.launch {
                            withContext(Dispatchers.IO) {
                                app.database.withTransaction {
                                    val id = app.repository.insertTransaction(transaction)
                                    app.database.subscriptionDao()
                                        .addPayment(SubscriptionPaymentEntity(id, payingItem.id))
                                }
                            }
                            WalletStateHolder.applyTransactionEffect(
                                context = app,
                                transaction = transaction
                            )
                        }
                    }
                ) { Text(stringResource(R.string.subs_pay_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { paying = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    shown?.let { transaction ->
        TransactionDetailBottomSheet(
            transaction = transaction,
            onDismiss = { shown = null },
            onDeleteClick = {
                shown = null
                deleting = it
            }
        )
    }
    deleting?.let { transaction ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.dialog_delete_transaction_title)) },
            text = { Text(stringResource(R.string.dialog_delete_transaction_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTransaction(transaction.id)
                        deleting = null
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

/**
 * The card on its way between the small one, at [progress] 0, and its place on this page, at 1.
 * The slot it sits in never changes, so the list around it holds still.
 */
@Composable
private fun OpenCard(
    item: Subscription,
    today: LocalDate,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    progress: () -> Float,
    origin: () -> Rect?,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .padding(horizontal = 20.dp)
            .size(width, height)
    ) {
        Box(
            Modifier
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .layout { measurable, _ ->
                    val t = progress()
                    val from = origin()
                    val fullWidth = width.toPx()
                    val fullHeight = height.toPx()
                    val w = if (from == null) fullWidth else mix(from.width, fullWidth, t)
                    val h = if (from == null) fullHeight else mix(from.height, fullHeight, t)
                    val placeable = measurable.measure(
                        androidx.compose.ui.unit.Constraints.fixed(w.roundToInt(), h.roundToInt())
                    )
                    layout(placeable.width, placeable.height) {
                        // Where the slot is gets read here, in the same frame. Remembered from
                        // the last layout, it was not there yet on the first one and the card
                        // flashed up in the wrong place.
                        val slot = coordinates?.positionInRoot() ?: Offset.Zero
                        val x = if (from == null) 0f else (from.left - slot.x) * (1f - t)
                        val y = if (from == null) 0f else (from.top - slot.y) * (1f - t)
                        placeable.place(x.roundToInt(), y.roundToInt())
                    }
                }
                .graphicsLayer {
                    // With no small card to grow from, it comes up with the page instead.
                    if (origin() == null) {
                        alpha = progress().coerceIn(0f, 1f)
                        translationY = 120.dp.toPx() * (1f - progress())
                    }
                }
                .clip(CardShape)
                .background(markColor(item.name))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                )
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides Color.White
            ) {
                // The small card's words give way to the full ones half way.
                SubscriptionCardFace(
                    item = item,
                    today = today,
                    modifier = Modifier.graphicsLayer {
                        alpha = if (origin() == null) 0f else (1f - progress() * 2f).coerceIn(0f, 1f)
                    }
                )
                FullFace(
                    item = item,
                    today = today,
                    modifier = Modifier.graphicsLayer {
                        alpha = if (origin() == null) 1f
                        else ((progress() - 0.5f) * 2f).coerceIn(0f, 1f)
                    }
                )
            }
        }
    }
}

@Composable
private fun FullFace(item: Subscription, today: LocalDate, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val due = item.nextDue(today)
    val wallet = WalletStateHolder.wallets.firstOrNull { it.id == item.walletId }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(item.cycle.labelRes),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1
            )
        }
        Text(
            text = BalanceVisibility.format(item.amount),
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1
        )
        Column {
            Text(
                text = stringResource(
                    R.string.subs_due_on,
                    due.format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale))
                ),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
            Text(
                text = wallet?.bankWithCustomBracket(context)
                    ?: stringResource(R.string.subs_no_wallet),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
