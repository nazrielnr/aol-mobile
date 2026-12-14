package com.aol.moneytracker.presentation.screens.wallet

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import com.aol.moneytracker.presentation.components.TopFadeScrim
import com.aol.moneytracker.presentation.components.glassBackdrop
import com.aol.moneytracker.presentation.components.rememberGlassBackdrop
import com.aol.moneytracker.presentation.components.joiningEndShape
import com.aol.moneytracker.presentation.components.groupNudge
import com.aol.moneytracker.presentation.components.ControlHeight
import com.aol.moneytracker.presentation.components.ButtonGroupGap
import com.aol.moneytracker.presentation.components.GroupEndShape
import com.aol.moneytracker.presentation.components.GroupMiddleShape
import com.aol.moneytracker.presentation.components.GroupStartShape
import com.aol.moneytracker.presentation.components.WalletPassFoldedLogo
import com.aol.moneytracker.presentation.components.WalletPassFoldedHeight
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import android.view.HapticFeedbackConstants
import com.aol.moneytracker.AddWalletActivity
import com.aol.moneytracker.R
import com.aol.moneytracker.presentation.components.EmptyStateView
import com.aol.moneytracker.TransferWalletActivity
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.presentation.components.DayNetAmount
import com.aol.moneytracker.presentation.components.LiquidButton
import com.aol.moneytracker.presentation.components.LiquidButtonRow
import com.aol.moneytracker.presentation.components.ModernTransactionCard
import com.aol.moneytracker.presentation.components.WalletPassRatio
import com.aol.moneytracker.presentation.components.WalletPassShape
import com.aol.moneytracker.presentation.components.cardTilt
import com.aol.moneytracker.presentation.components.liquidTouch
import com.aol.moneytracker.util.BalanceVisibility
import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.first
import com.aol.moneytracker.util.DateFormatter
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * How far the open card is folded away: [px] runs from 0, the full card, to [range], the small one.
 * Scrolling drives it directly, so the header follows the finger.
 */
@Stable
internal class HeaderCollapse {
    var px by mutableFloatStateOf(0f)
    var range by mutableFloatStateOf(1f)
    private var job: Job? = null

    val fraction: Float get() = (px / range).coerceIn(0f, 1f)

    /** Takes [dy] of finger travel, upwards being negative, and returns the part it used. */
    fun drag(dy: Float): Float {
        job?.cancel()
        val before = px
        px = (px - dy).coerceIn(0f, range)
        return before - px
    }

    suspend fun animateTo(target: Float) {
        animate(px, target, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { value, _ ->
            px = value
        }
    }

    /** Never rests half way: goes where the flick points, or else to the nearer end. */
    fun settle(scope: CoroutineScope, velocityY: Float) {
        if (px <= 0f || px >= range) return
        val target = when {
            velocityY < -300f -> range
            velocityY > 300f -> 0f
            fraction > 0.5f -> range
            else -> 0f
        }
        job?.cancel()
        job = scope.launch { animateTo(target) }
    }
}

private fun mix(from: Float, to: Float, fraction: Float) = from + (to - from) * fraction

/** Position of the pager in pages, so that everything on screen can move with the finger. */
private val PagerState.position: Float get() = currentPage + currentPageOffsetFraction

/**
 * The open wallet. One pager position drives the cards, their names and balances and the history,
 * and one [HeaderCollapse] folds the card away while the history scrolls.
 */
@Composable
internal fun OpenWallet(
    wallets: List<WalletItem>,
    openIndex: Int,
    onOpenIndex: (Int) -> Unit,
    lift: Animatable<Float, *>,
    collapse: HeaderCollapse,
    histories: Map<String, WalletDays>?,
    statusBarHeight: Dp,
    openTop: Dp,
    cardWidth: Dp,
    viewportHeight: Dp,
    onClose: () -> Unit,
    onLiftBack: () -> Unit,
    onTransaction: (Transaction) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val pager = rememberPagerState(initialPage = openIndex) { wallets.size }
    LaunchedEffect(pager) {
        var last = pager.currentPage
        snapshotFlow { pager.currentPage }.collect { page ->
            if (page != last) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            last = page
            onOpenIndex(page)
        }
    }
    // Keeps the pager on the open wallet when the list of wallets changes under it.
    LaunchedEffect(openIndex) {
        if (openIndex != pager.currentPage && !pager.isScrollInProgress) pager.scrollToPage(openIndex)
    }

    val cardHeight = cardWidth / WalletPassRatio
    val compactHeight = WalletPassFoldedHeight
    // The card, the dots and the two buttons when open; only the logo strip when folded.
    val expandedTop = openTop + cardHeight + 96.dp
    val collapsedTop = openTop + compactHeight + 8.dp
    collapse.range = with(density) { (expandedTop - collapsedTop).toPx() }

    val atRest by remember { derivedStateOf { lift.value >= 0.999f } }
    val current by remember { derivedStateOf { pager.currentPage } }
    val nearby = (current - 1..current + 1).filter { it in wallets.indices }
    val folded by remember { derivedStateOf { collapse.fraction > 0.35f } }
    val unfolded by remember { derivedStateOf { collapse.fraction < 0.6f } }

    val connection = remember(collapse) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                if (available.y < 0f) Offset(0f, collapse.drag(available.y)) else Offset.Zero

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset =
                if (available.y > 0f) Offset(0f, collapse.drag(available.y)) else Offset.Zero

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (collapse.px <= 0f || collapse.px >= collapse.range) return Velocity.Zero
                collapse.settle(scope, available.y)
                return available
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                collapse.settle(scope, available.y)
                return Velocity.Zero
            }
        }
    }

    // History: one page per wallet, sliding with the finger. It runs on under the folded strip and
    // the header, where the scrim below blurs it.
    val historyBackdrop = rememberGlassBackdrop()
    val listStates = remember { mutableStateMapOf<String, LazyListState>() }
    // The pages to either side are only built once the card has landed, not while it flies.
    var landed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        snapshotFlow { atRest }.first { it }
        landed = true
    }
    HorizontalPager(
        state = pager,
        beyondViewportPageCount = if (landed) 1 else 0,
        key = { wallets.getOrNull(it)?.id ?: it },
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, (collapse.range - collapse.px).roundToInt()) }
            .graphicsLayer {
                alpha = ((lift.value - 0.7f) / 0.3f).coerceIn(0f, 1f)
                translationY = 120.dp.toPx() * (1f - lift.value)
            }
            // Until the card is fully folded, neither scrolled rows nor the backdrop's fill may show
            // above the history's edge: both would cover the bottom of the card. So this has to come
            // before glassBackdrop, to clip what that one draws.
            .drawWithContent {
                val edge = if (collapse.fraction >= 0.999f) 0f else collapsedTop.toPx()
                clipRect(top = edge) { this@drawWithContent.drawContent() }
            }
            .glassBackdrop(historyBackdrop, MaterialTheme.colorScheme.background)
            .nestedScroll(connection)
    ) { page ->
        val id = wallets.getOrNull(page)?.id ?: return@HorizontalPager
        val listState = rememberLazyListState()
        SideEffect { listStates[id] = listState }
        WalletHistory(
            walletId = id,
            listState = listState,
            topPadding = collapsedTop,
            days = histories?.let { it[id].orEmpty() },
            onOpen = { if (atRest) onTransaction(it) }
        )
    }

    val underStrip by remember(wallets) {
        derivedStateOf {
            collapse.fraction >= 0.999f &&
                listStates[wallets.getOrNull(pager.currentPage)?.id]?.canScrollBackward == true
        }
    }
    TopFadeScrim(height = collapsedTop + 40.dp, isScrolled = underStrip, backdrop = historyBackdrop)

    if (wallets.size > 1) {
        PageDots(
            pager = pager,
            count = wallets.size,
            modifier = Modifier
                .padding(top = openTop + cardHeight + 10.dp)
                .offset { IntOffset(0, -collapse.px.roundToInt()) }
                .graphicsLayer {
                    alpha = lift.value.coerceIn(0f, 1f) *
                        (1f - collapse.fraction * 3f).coerceIn(0f, 1f)
                }
        )
    }

    if (unfolded) {
        val wallet = wallets[openIndex]
        LiquidButtonRow(
            buttons = buildList {
                if (wallets.size >= 2) {
                    add(
                        LiquidButton(
                            label = stringResource(R.string.wallet_action_transfer),
                            icon = Icons.Default.SwapHoriz,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            onClick = { TransferWalletActivity.start(context) }
                        )
                    )
                }
                add(
                    LiquidButton(
                        label = stringResource(R.string.wallet_action_edit),
                        icon = Icons.Outlined.Edit,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onClick = { AddWalletActivity.startEdit(context, wallet.id) }
                    )
                )
            },
            surfaceColor = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .padding(top = openTop + cardHeight + 24.dp, start = 16.dp, end = 16.dp)
                .offset { IntOffset(0, -collapse.px.roundToInt()) }
                .graphicsLayer {
                    alpha = ((lift.value - 0.7f) / 0.3f).coerceIn(0f, 1f) *
                        (1f - collapse.fraction * 1.8f).coerceIn(0f, 1f)
                }
        )
    }

    // The cards. The box is what takes the gestures, and it shrinks along with the card.
    Box(
        modifier = Modifier
            .padding(top = openTop, start = 20.dp, end = 20.dp)
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val height = mix(cardHeight.toPx(), compactHeight.toPx(), collapse.fraction).roundToInt()
                val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                layout(placeable.width, height) { placeable.place(0, 0) }
            }
            .graphicsLayer { alpha = if (lift.value >= 0.999f) 1f else 0f }
            .scrollable(
                state = pager,
                orientation = Orientation.Horizontal,
                reverseDirection = true,
                flingBehavior = PagerDefaults.flingBehavior(pager)
            )
            .pointerInput(viewportHeight) {
                var pulled = 0f
                var last = 0f
                val range = (viewportHeight - openTop).toPx()
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onDragEnd = {
                        if (pulled > 72.dp.toPx()) {
                            onClose()
                        } else {
                            onLiftBack()
                            collapse.settle(scope, last * 1000f)
                        }
                    },
                    onDragCancel = { onLiftBack() }
                ) { change, amount ->
                    change.consume()
                    last = amount
                    // Downwards unfolds the card first; only what is left over pulls it closed.
                    val left = if (pulled > 0f) amount else amount - collapse.drag(amount)
                    if (left != 0f && collapse.px <= 0f) {
                        pulled = (pulled + left).coerceAtLeast(0f)
                        scope.launch { lift.snapTo(1f - (pulled / range).coerceAtMost(0.6f)) }
                    }
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (collapse.fraction > 0.5f) scope.launch { collapse.animateTo(0f) } else onClose()
            }
    ) {
        nearby.forEach { index ->
            val wallet = wallets[index]
            key(wallet.id) {
                Box(
                    modifier = Modifier
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .size(cardWidth, cardHeight)
                        .graphicsLayer {
                            val away = index - pager.position
                            val fold = collapse.fraction
                            val distance = away.absoluteValue.coerceAtMost(1f)
                            // Folded, the wallets trade places almost on the spot.
                            translationX = away * mix(size.width, 96.dp.toPx(), fold)
                            alpha = (1f - distance * 2f * fold).coerceIn(0f, 1f)
                        }
                ) {
                    WalletCardFor(
                        wallet = wallet,
                        // Off the card at rest on either side, so it never switches on or off
                        // in view.
                        sheen = {
                            val away = pager.position - index
                            if (away >= 0f) -0.5f + 2.2f * away else 1.7f + 2.2f * away
                        },
                        compact = { collapse.fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val away = pager.position - index
                                val open = 1f - collapse.fraction
                                val distance = away.absoluteValue.coerceAtMost(1f)
                                scaleX = 1f - 0.07f * distance * open
                                scaleY = 1f - 0.07f * distance * open
                                rotationY = away.coerceIn(-1f, 1f) * -10f * open
                                cameraDistance = 16f * this.density
                            }
                            // On the card itself, so the light under a finger travels with it.
                            .then(
                                if (unfolded) {
                                    Modifier.cardTilt().liquidTouch(WalletPassShape, pull = false)
                                } else {
                                    Modifier
                                }
                            )
                    )
                }
                // Folded, the name sits beside the logo and the balance at the far side.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .size(cardWidth, compactHeight)
                        .graphicsLayer {
                            val away = index - pager.position
                            alpha = ((collapse.fraction - 0.6f) * 2.5f).coerceIn(0f, 1f) *
                                (1f - away.absoluteValue * 2f).coerceIn(0f, 1f)
                            translationX = away * 96.dp.toPx()
                        }
                        .padding(start = WalletPassFoldedLogo + 12.dp)
                ) {
                    Text(
                        text = wallet.customLabelOrNull(context) ?: wallet.officialBankName(context),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(12.dp))
                    val balance = BalanceVisibility.format(wallet.balance)
                    Text(
                        text = balance,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = if (balance.length > 12) 18.sp else 22.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    }

    // Header: back and the eye; the actions join them as icons once their buttons are gone.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Keeps touches off the history that now runs beneath.
            .pointerInput(Unit) {}
            .padding(top = statusBarHeight + 14.dp, start = 20.dp, end = 20.dp)
            .graphicsLayer { alpha = ((lift.value - 0.5f) * 2f).coerceIn(0f, 1f) },
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupGap)
    ) {
        val wallet = wallets[openIndex]
        RoundButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            label = stringResource(R.string.action_back),
            onClick = onClose
        )
        Spacer(Modifier.weight(1f))
        // 0 while the eye stands alone, 1 once the others have docked against it.
        val joined by remember(collapse) {
            derivedStateOf { ((collapse.fraction - 0.35f) / 0.65f).coerceIn(0f, 1f) }
        }
        if (folded) {
            // They glide in level from the side and dock against the eye.
            val arrive = Modifier.graphicsLayer {
                alpha = joined
                translationX = -ControlHeight.toPx() * (1f - joined)
            }
            if (wallets.size >= 2) {
                Box(arrive) {
                    RoundButton(
                        icon = Icons.Default.SwapHoriz,
                        label = stringResource(R.string.wallet_action_transfer),
                        onClick = { TransferWalletActivity.start(context) },
                        shape = GroupStartShape
                    )
                }
            }
            Box(arrive) {
                RoundButton(
                    icon = Icons.Outlined.Edit,
                    label = stringResource(R.string.wallet_action_edit),
                    onClick = { AddWalletActivity.startEdit(context, wallet.id) },
                    shape = if (wallets.size >= 2) GroupMiddleShape else GroupStartShape
                )
            }
        }
        RoundButton(
            icon = if (BalanceVisibility.hidden) Icons.Outlined.VisibilityOff
            else Icons.Outlined.Visibility,
            label = stringResource(
                if (BalanceVisibility.hidden) R.string.wallet_show_balance
                else R.string.wallet_hide_balance
            ),
            onClick = { BalanceVisibility.toggle(context) },
            shape = joiningEndShape(joined),
            nudge = groupNudge(GroupEndShape) * joined
        )
    }
}

/** The most dots in sight at once. With more wallets the row slides along with the pager. */
private const val DotsInSight = 7

/** Dots that flow into each other as the pager moves. */
@Composable
private fun PageDots(pager: PagerState, count: Int, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        repeat(count) { index ->
            fun near() = (1f - (pager.position - index).absoluteValue).coerceIn(0f, 1f)

            // How big this dot is: 0 once it has slid out, smaller at an end that has more beyond it.
            fun shown(): Float {
                if (count <= DotsInSight) return 1f
                val last = (count - DotsInSight).toFloat()
                val start = (pager.position - DotsInSight / 2).coerceIn(0f, last)
                fun end(fromEdge: Float, beyond: Float): Float {
                    val shrunk = ((fromEdge + 1f) / 2f).coerceIn(0f, 1f)
                    return 1f - (1f - shrunk) * beyond.coerceIn(0f, 1f)
                }
                return minOf(
                    end(index - start, start),
                    end(start + DotsInSight - 1 - index, last - start)
                )
            }
            Box(
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val size = shown()
                        val width = (mix(6.dp.toPx(), 16.dp.toPx(), near()) * size).roundToInt()
                        val height = (6.dp.toPx() * size).roundToInt()
                        val slot = width + (6.dp.toPx() * size).roundToInt()
                        val line = 6.dp.roundToPx()
                        val placeable = measurable.measure(constraints.copy(width, width, height, height))
                        layout(slot, line) { placeable.place((slot - width) / 2, (line - height) / 2) }
                    }
                    .graphicsLayer { alpha = mix(0.25f, 0.85f, near()) }
                    .background(ink, CircleShape)
            )
        }
    }
}

/** A wallet's history, newest first, as (day, rows). */
internal typealias WalletDays = List<Pair<String, List<Transaction>>>

/** Every wallet's history at once. A transfer shows on both of its sides. */
internal fun walletHistories(
    context: Context,
    transactions: List<Transaction>
): Map<String, WalletDays> {
    val byWallet = HashMap<String, MutableList<Transaction>>()
    transactions.sortedByDescending { it.dateMillis }.forEach { tx ->
        val source = tx.walletId ?: TransactionWalletMeta.resolveNormal(context, tx).walletId
        byWallet.getOrPut(source) { mutableListOf() }.add(tx)
        val target = tx.toWalletId
        if (target != null && target != source) {
            byWallet.getOrPut(target) { mutableListOf() }.add(tx)
        }
    }
    return byWallet.mapValues { (_, list) ->
        list.groupBy { DateFormatter.formatDateGroup(it.dateMillis) }.toList()
    }
}

@Composable
private fun WalletHistory(
    walletId: String,
    listState: LazyListState,
    topPadding: Dp,
    days: WalletDays?,
    onOpen: (Transaction) -> Unit
) {
    // A list even when empty, so that the card can still be folded away.
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topPadding, bottom = 120.dp)
    ) {
        // Null only while it is still being grouped.
        if (days != null && days.isEmpty()) {
            item {
                EmptyStateView(
                    title = stringResource(R.string.empty_transactions_title),
                    message = stringResource(R.string.wallet_no_transactions),
                    modifier = Modifier.fillParentMaxSize()
                )
            }
        }
        days?.forEach { (day, list) ->
            item(key = "day-$day") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = day,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    DayNetAmount(
                        list.sumOf { tx ->
                            // Seen from this wallet: a transfer takes from one side and adds to the other.
                            val incoming = if (tx.isTransfer) tx.toWalletId == walletId
                            else tx.type == TransactionType.INCOME
                            if (incoming) tx.amount else -tx.amount
                        }
                    )
                }
            }
            list.forEachIndexed { index, tx ->
                item(key = tx.id) {
                    ModernTransactionCard(
                        transaction = tx,
                        onClick = { onOpen(tx) },
                        first = index == 0,
                        last = index == list.lastIndex
                    )
                }
            }
        }
    }
}
