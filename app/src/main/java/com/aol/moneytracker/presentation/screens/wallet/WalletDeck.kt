package com.aol.moneytracker.presentation.screens.wallet

import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlinx.coroutines.Job
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.zIndex
import com.aol.moneytracker.presentation.components.EmptyStateView
import com.aol.moneytracker.presentation.components.groupNudge
import com.aol.moneytracker.presentation.components.ControlHeight
import com.aol.moneytracker.presentation.components.ButtonGroupGap
import com.aol.moneytracker.presentation.components.GroupEndShape
import com.aol.moneytracker.presentation.components.GroupStartShape
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import com.aol.moneytracker.presentation.components.SupportsProgressiveBlur
import com.aol.moneytracker.presentation.components.TopFadeScrim
import com.aol.moneytracker.presentation.components.glassBackdrop
import com.aol.moneytracker.presentation.components.rememberGlassBackdrop
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.view.HapticFeedbackConstants
import com.aol.moneytracker.AddWalletActivity
import com.aol.moneytracker.R
import com.aol.moneytracker.TransferWalletActivity
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.presentation.components.LocalGlassBackdrop
import com.aol.moneytracker.presentation.components.TransactionDetailBottomSheet
import com.aol.moneytracker.presentation.components.WalletPass
import com.aol.moneytracker.presentation.components.PrintedLogoCentre
import com.aol.moneytracker.presentation.components.WalletPassRatio
import com.aol.moneytracker.presentation.components.WalletPassShape
import com.aol.moneytracker.presentation.components.liquidTouch
import com.aol.moneytracker.util.BalanceVisibility
import com.aol.moneytracker.util.LanguageManager
import com.aol.moneytracker.presentation.components.GroupMiddleShape
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Space between the tops of two stacked cards: exactly the top strip of a card. */
private val SidePadding = 20.dp
// The most a pinned card leaves showing above the one that slid over it, and the room kept under
// the pile for the navigation bar.
private val PileEdge = 8.dp
private val PileFootroom = 112.dp

internal val LiftSpring = spring<Float>(dampingRatio = 0.9f, stiffness = 300f, visibilityThreshold = 0.001f)

/** How much further than the next card the rest go, to be wholly off the screen. */
private val AwayExtra = 48.dp

/**
 * A block between the header and the deck. It scrolls away as the cards come up, so the pile still
 * has the whole page. Its height is fixed, as the cards are placed from it.
 */
class DeckSection(val height: Dp, val content: @Composable () -> Unit)

/**
 * The wallet as a deck of cards. Tapping a card lifts it out of the deck while the others drop away;
 * swiping it sideways moves to the next wallet; tapping it, dragging it down or going back puts it in
 * the deck again.
 *
 * One number drives the whole move: `lift`, 0 for the deck and 1 for a single open card.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen(
    modifier: Modifier = Modifier,
    transactions: List<Transaction> = emptyList(),
    isActive: Boolean = true,
    section: DeckSection? = null,
    onAdd: (() -> Unit)? = null,
    scroll: ScrollState = rememberScrollState(),
    onCardOpenChange: (Boolean) -> Unit = {},
    onDeleteTransaction: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    remember {
        WalletStateHolder.ensureInitialized(context)
        true
    }
    val wallets = WalletStateHolder.wallets

    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val openIndex = wallets.indexOfFirst { it.id == openId }
    val lift = remember { Animatable(if (openId == null) 0f else 1f) }
    // What passes under the header is blurred there. Recorded only where that can be drawn.
    val deckBackdrop = rememberGlassBackdrop()
    val scrolled by remember(scroll) { derivedStateOf { scroll.value > 4 } }
    val collapse = remember { HeaderCollapse() }
    // Which card the deck fans out around; it glides when a tap redirects a move half way.
    val focus = remember { Animatable(openIndex.coerceAtLeast(0).toFloat()) }
    var closing by remember { mutableStateOf(false) }
    var closeJob by remember { mutableStateOf<Job?>(null) }
    var openJob by remember { mutableStateOf<Job?>(null) }

    // Grouped ahead of the tap: doing it as the card opened cost the first frames of the move.
    val language by LanguageManager.currentLanguage.collectAsState()
    val walletIds = wallets.map { it.id }
    val histories by produceState<Map<String, WalletDays>?>(null, transactions, walletIds, language) {
        value = withContext(Dispatchers.Default) { walletHistories(context, transactions) }
    }

    var detailTransaction by remember { mutableStateOf<Transaction?>(null) }
    var transactionToDelete by remember { mutableStateOf<Transaction?>(null) }

    val isOpen = openId != null && openIndex >= 0
    val reportOpen by rememberUpdatedState(onCardOpenChange)
    LaunchedEffect(isOpen, closing) { reportOpen(isOpen && !closing) }
    // The open card takes the touches only once it has all but arrived. Until then, and while it
    // is on its way back, the deck stays on top so that another card can be tapped right away.
    val settled by remember { derivedStateOf { lift.value >= 0.98f } }
    val openOnTop = settled && !closing

    fun open(id: String) {
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        // A tap takes over from whatever move is running, it never has to wait for it.
        closeJob?.cancel()
        closing = false
        val index = wallets.indexOfFirst { it.id == id }.toFloat()
        val fromDeck = lift.value <= 0.001f
        val fresh = openId == null
        openJob?.cancel()
        openId = id
        collapse.px = 0f
        openJob = scope.launch {
            if (fromDeck) focus.snapTo(index)
            // Building the open page takes one long frame. A move started before it would skip
            // most of the way, so the card sets off once the page is there.
            if (fresh) repeat(2) { withFrameNanos { } }
            if (!fromDeck) launch { focus.animateTo(index, LiftSpring) }
            lift.animateTo(1f, LiftSpring)
        }
    }

    fun close() {
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        closeJob?.cancel()
        openJob?.cancel()
        closing = true
        closeJob = scope.launch {
            // The card unfolds before it goes back, so it leaves as the card it returns as.
            if (collapse.px > 0f) collapse.animateTo(0f)
            lift.animateTo(0f, LiftSpring)
            openId = null
            closing = false
        }
    }

    PredictiveBackHandler(enabled = isActive && isOpen) { events ->
        val folded = collapse.px
        openJob?.cancel()
        try {
            // The card follows the back gesture part of the way before it is let go.
            events.collect {
                if (folded > 0f) collapse.px = folded * (1f - it.progress)
                else lift.snapTo(1f - it.progress * 0.4f)
            }
            close()
        } catch (cancelled: CancellationException) {
            scope.launch { collapse.animateTo(folded) }
            scope.launch { lift.animateTo(1f, LiftSpring) }
            throw cancelled
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            // Cards wait beside the page, which would otherwise draw them over the next tab.
            .clipToBounds()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val viewportHeight = maxHeight
        val cardWidth = maxWidth - SidePadding * 2
        val cardHeight = cardWidth / WalletPassRatio
        // What shows of a stacked card grows with it, so its logo stays in the middle of that strip.
        val stackPeek = cardWidth * (PrintedLogoCentre * 2f)
        // The header ends here and the section starts, with the deck under it.
        val sectionTop = statusBarHeight + 88.dp
        // Where the cards gather, and where they start without a section.
        val pinTop = statusBarHeight + 112.dp
        val stackTop = if (section == null) pinTop else sectionTop + section.height
        val openTop = statusBarHeight + 76.dp
        // The first card never moves. The others scroll up onto it, each sliding over the one
        // before and leaving only its edge showing. Every card keeps an edge, so with many wallets
        // the edges close up for the last card to still fit on screen.
        val pileRoom = (viewportHeight - pinTop - cardHeight - PileFootroom).coerceAtLeast(0.dp)
        val pileEdge = minOf(PileEdge, pileRoom / maxOf(wallets.lastIndex, 1))
        fun pinY(index: Int): Dp = pinTop + pileEdge * index

        if (wallets.isEmpty()) {
            if (WalletStateHolder.isLoaded) {
                Column(Modifier.fillMaxSize()) {
                    if (section != null) {
                        Spacer(Modifier.height(sectionTop))
                        section.content()
                    }
                    EmptyWallet(onAdd = { AddWalletActivity.start(context) })
                }
            }
            return@BoxWithConstraints
        }

        // The deck. It scrolls as a whole, so the open card is placed relative to the scroll.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (SupportsProgressiveBlur) {
                        // The page of an open card comes in under the deck, so while there is
                        // one the deck must not paint over it.
                        Modifier.glassBackdrop(
                            deckBackdrop,
                            MaterialTheme.colorScheme.background,
                            fill = { openId == null }
                        )
                    } else {
                        Modifier
                    }
                )
                .verticalScroll(scroll, enabled = !isOpen || closing)
        ) {
            // Just far enough for the last card to reach the pile.
            val last = wallets.lastIndex
            val travelRoom = (stackTop + stackPeek * last - pinY(last)).coerceAtLeast(0.dp)
            Spacer(Modifier.height(viewportHeight + travelRoom))

            // Where a card rests in the deck, in the scrolled content.
            fun Density.restY(index: Int): Float =
                maxOf((stackTop + stackPeek * index).toPx(), scroll.value + pinY(index).toPx())

            if (section != null) {
                Box(
                    Modifier
                        .padding(top = sectionTop)
                        .height(section.height)
                        .graphicsLayer { alpha = (1f - lift.value * 1.6f).coerceIn(0f, 1f) }
                ) {
                    CompositionLocalProvider(LocalGlassBackdrop provides null) { section.content() }
                }
            }

            wallets.forEachIndexed { index, wallet ->
                val selected = wallet.id == openId
                // Cards leave sideways a little sooner than the chosen one arrives.
                fun travel() = (lift.value * 1.35f).coerceAtMost(1f)
                // 1 for the cards beyond the neighbours, which are never seen beside the open one.
                fun far() = ((index - focus.value).absoluteValue - 1f).coerceIn(0f, 1f)
                WalletCardFor(
                    wallet = wallet,
                    // Sweeps the card the deck fans around. Tied to the focus, not to which card is
                    // chosen, so a tap on another card half way does not make the light jump.
                    // A card down to its edge in the pile casts no shadow: dozens of them, one
                    // on another, were most of the drawing on a slow phone.
                    raised = {
                        index == last || with(density) {
                            restY(index + 1) - restY(index) > pileEdge.toPx() + 1f
                        }
                    },
                    // The light never reaches cards further out, so they are spared the redraw.
                    sheen = {
                        val away = index - focus.value
                        if (away.absoluteValue > 1.5f) -1f else -0.5f + 2.2f * (lift.value - away)
                    },
                    modifier = Modifier
                        .padding(horizontal = SidePadding)
                        .offset {
                            val from = restY(index)
                            val to = scroll.value + openTop.toPx()
                            // The neighbours go to exactly where swiping will find them. The rest
                            // slide straight out, all the same distance, so the deck parts as one.
                            val side = (index - focus.value).coerceIn(-1f, 1f)
                            val reach = cardWidth.toPx() + AwayExtra.toPx() * far()
                            IntOffset(
                                (side * reach * travel()).roundToInt(),
                                (from + (to - from) * lift.value * (1f - far())).roundToInt()
                            )
                        }
                        .graphicsLayer {
                            // The pager takes over once the cards have arrived.
                            alpha = if (lift.value >= 0.999f) 0f else 1f
                            val away = (index - focus.value).coerceIn(-1f, 1f) * travel()
                            scaleX = 1f - 0.07f * away.absoluteValue
                            scaleY = scaleX
                            rotationY = away * 10f
                            cameraDistance = 16f * this.density
                        }
                        // Under the pile only a strip of a card shows, so only that is painted:
                        // whole cards stacked on one another made scrolling and opening stutter.
                        .drawWithContent {
                            val beside = (index - focus.value).absoluteValue <= 1.5f &&
                                lift.value > 0.001f
                            val showing =
                                if (index < last && !beside) restY(index + 1) - restY(index)
                                else size.height
                            // Past the next card's rounded corners, and room for the shadow.
                            val bottom = showing + 32.dp.toPx()
                            if (bottom >= size.height) {
                                drawContent()
                            } else {
                                val spill = 24.dp.toPx()
                                clipRect(-spill, -spill, size.width + spill, bottom) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                        }
                        .fillMaxWidth()
                        .liquidTouch(WalletPassShape, pull = false)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClickLabel = stringResource(R.string.wallet_open_card)
                        ) { if (!openOnTop) open(wallet.id) }
                )
            }
        }

        TopFadeScrim(
            modifier = Modifier.graphicsLayer { alpha = (1f - lift.value * 1.6f).coerceIn(0f, 1f) },
            height = pinTop,
            isScrolled = scrolled,
            backdrop = deckBackdrop
        )

        // Flat buttons: glass here would sample a capture that contains itself.
        CompositionLocalProvider(LocalGlassBackdrop provides null) {
            DeckHeader(
                total = BalanceVisibility.format(wallets.sumOf { it.balance }),
                onToggleBalance = {
                    if (lift.value < 0.5f) BalanceVisibility.toggle(context)
                },
                canTransfer = wallets.size >= 2,
                onTransfer = { if (lift.value < 0.5f) TransferWalletActivity.start(context) },
                onAdd = {
                    if (lift.value < 0.5f) onAdd?.invoke() ?: AddWalletActivity.start(context)
                },
                modifier = Modifier
                    .padding(top = statusBarHeight + 16.dp)
                    .graphicsLayer {
                        alpha = (1f - lift.value * 1.6f).coerceIn(0f, 1f)
                        translationY = -24.dp.toPx() * lift.value
                    }
            )
        }

        if (isOpen) {
            // Flat controls here: this page is itself part of what the navigation glass captures.
            CompositionLocalProvider(LocalGlassBackdrop provides null) {
                Box(Modifier.fillMaxSize().zIndex(if (openOnTop) 1f else -1f)) {
                OpenWallet(
                    wallets = wallets,
                    openIndex = openIndex,
                    onOpenIndex = { index ->
                        val id = wallets.getOrNull(index)?.id
                        // A swipe, not a tap: the deck behind follows at once.
                        if (id != null && id != openId) {
                            openId = id
                            scope.launch { focus.snapTo(index.toFloat()) }
                        }
                    },
                    lift = lift,
                    collapse = collapse,
                    histories = histories,
                    statusBarHeight = statusBarHeight,
                    openTop = openTop,
                    cardWidth = cardWidth,
                    viewportHeight = viewportHeight,
                    onClose = { close() },
                    onLiftBack = { scope.launch { lift.animateTo(1f, LiftSpring) } },
                    onTransaction = { detailTransaction = it }
                )
                }
            }
        }
    }

    detailTransaction?.let { transaction ->
        TransactionDetailBottomSheet(
            transaction = transaction,
            onDismiss = { detailTransaction = null },
            onDeleteClick = {
                detailTransaction = null
                transactionToDelete = it
            }
        )
    }

    transactionToDelete?.let { tx ->
        AlertDialog(
            onDismissRequest = { transactionToDelete = null },
            title = { Text(stringResource(R.string.dialog_delete_transaction_title)) },
            text = { Text(stringResource(R.string.dialog_delete_transaction_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTransaction(tx.id)
                        transactionToDelete = null
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { transactionToDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
internal fun WalletCardFor(
    wallet: WalletItem,
    sheen: () -> Float,
    modifier: Modifier,
    compact: (() -> Float)? = null,
    raised: () -> Boolean = { true }
) {
    val context = LocalContext.current
    val category = wallet.customType ?: stringResource(wallet.typeRes)
    WalletPass(
        providerKey = wallet.providerKey,
        title = wallet.customLabelOrNull(context) ?: wallet.officialBankName(context),
        balance = BalanceVisibility.format(wallet.balance),
        footerStart = wallet.customAccountNumber
            ?.takeIf { wallet.showAccountNumberOnCard && it.isNotBlank() },
        footerEnd = category.takeIf { wallet.showCategoryOnCard && it.isNotBlank() },
        design = wallet.cardDesign,
        name = wallet.customLabelOrNull(context),
        sheen = sheen,
        compact = compact,
        raised = raised,
        modifier = modifier
    )
}

@Composable
private fun DeckHeader(
    total: String,
    canTransfer: Boolean,
    onToggleBalance: () -> Unit,
    onTransfer: () -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SidePadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.wallet_total_balance_all),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            // A long total steps down in size until it fits beside the buttons.
            var totalSize by remember(total) {
                mutableStateOf(if (total.length > 12) 28.sp else 32.sp)
            }
            Text(
                text = total,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = totalSize
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                onTextLayout = { if (it.hasVisualOverflow && totalSize > 18.sp) totalSize *= 0.92f }
            )
        }
        RoundButton(
            icon = if (BalanceVisibility.hidden) Icons.Outlined.VisibilityOff
            else Icons.Outlined.Visibility,
            label = stringResource(
                if (BalanceVisibility.hidden) R.string.wallet_show_balance
                else R.string.wallet_hide_balance
            ),
            onClick = onToggleBalance,
            shape = GroupStartShape
        )
        Spacer(Modifier.width(ButtonGroupGap))
        // A transfer needs two accounts, so the button only exists then.
        if (canTransfer) {
            RoundButton(
                icon = Icons.Default.SwapHoriz,
                label = stringResource(R.string.wallet_action_transfer),
                onClick = onTransfer,
                shape = GroupMiddleShape
            )
            Spacer(Modifier.width(ButtonGroupGap))
        }
        RoundButton(
            icon = Icons.Default.Add,
            label = stringResource(R.string.mine_add_title),
            onClick = onAdd,
            shape = GroupEndShape
        )
    }
}

@Composable
internal fun RoundButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    shape: Shape = CircleShape,
    nudge: Dp = groupNudge(shape)
) {
    Surface(
        onClick = onClick,
        shape = shape,
        color = Color.Transparent,
        modifier = Modifier
            .size(ControlHeight)
            .liquidTouch(shape, glass = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.offset(x = nudge).size(20.dp)
            )
        }
    }
}

@Composable
private fun EmptyWallet(onAdd: () -> Unit) {
    EmptyStateView(
        title = stringResource(R.string.wallet_empty_title),
        message = stringResource(R.string.wallet_empty_message),
        modifier = Modifier.fillMaxSize(),
        icon = Icons.Outlined.AccountBalance,
        actionLabel = stringResource(R.string.wallet_action_new_account),
        onAction = onAdd,
        verticalArrangement = Arrangement.Center
    )
}
