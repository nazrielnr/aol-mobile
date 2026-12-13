package com.aol.moneytracker.presentation.screens.wallet

import androidx.compose.ui.draw.clipToBounds
import kotlinx.coroutines.Job
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.zIndex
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
import com.aol.moneytracker.presentation.components.WalletPassRatio
import com.aol.moneytracker.presentation.components.WalletPassShape
import com.aol.moneytracker.presentation.components.liquidTouch
import com.aol.moneytracker.util.CurrencyFormatter
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal const val HiddenBalance = "Rp ••••••"

/** Space between the tops of two stacked cards: exactly the top strip of a card. */
private val StackPeek = 68.dp
private val SidePadding = 20.dp

private val LiftSpring = spring<Float>(dampingRatio = 0.82f, stiffness = 220f, visibilityThreshold = 0.001f)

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
    val scroll = rememberScrollState()
    val collapse = remember { HeaderCollapse() }
    // Which card the deck fans out around; it glides when a tap redirects a move half way.
    val focus = remember { Animatable(openIndex.coerceAtLeast(0).toFloat()) }
    var closing by remember { mutableStateOf(false) }
    var closeJob by remember { mutableStateOf<Job?>(null) }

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
        openId = id
        collapse.px = 0f
        scope.launch { if (fromDeck) focus.snapTo(index) else focus.animateTo(index, LiftSpring) }
        scope.launch { lift.animateTo(1f, LiftSpring) }
    }

    fun close() {
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        closeJob?.cancel()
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
        val stackTop = statusBarHeight + 112.dp
        val openTop = statusBarHeight + 76.dp

        if (wallets.isEmpty()) {
            EmptyWallet(onAdd = { AddWalletActivity.start(context) })
            return@BoxWithConstraints
        }

        // The deck. It scrolls as a whole, so the open card is placed relative to the scroll.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scroll, enabled = !isOpen || closing)
        ) {
            val contentHeight = stackTop + StackPeek * (wallets.size - 1) + cardHeight + 120.dp
            Spacer(Modifier.height(maxOf(contentHeight, viewportHeight)))

            // Flat buttons: glass here would sample a capture that contains itself.
            CompositionLocalProvider(LocalGlassBackdrop provides null) {
                DeckHeader(
                    total = CurrencyFormatter.formatRupiah(wallets.sumOf { it.balance }),
                    canTransfer = wallets.size >= 2,
                    onTransfer = { if (lift.value < 0.5f) TransferWalletActivity.start(context) },
                    onAdd = { if (lift.value < 0.5f) AddWalletActivity.start(context) },
                    modifier = Modifier
                        .padding(top = statusBarHeight + 16.dp)
                        .graphicsLayer {
                            alpha = (1f - lift.value * 1.6f).coerceIn(0f, 1f)
                            translationY = -24.dp.toPx() * lift.value
                        }
                )
            }

            wallets.forEachIndexed { index, wallet ->
                val selected = wallet.id == openId
                val deckY = stackTop + StackPeek * index
                // Cards leave sideways a little sooner than the chosen one arrives.
                fun travel() = (lift.value * 1.35f).coerceAtMost(1f)
                WalletCardFor(
                    wallet = wallet,
                    // Sweeps the card the deck fans around. Tied to the focus, not to which card is
                    // chosen, so a tap on another card half way does not make the light jump.
                    sheen = { -0.5f + 2.2f * (lift.value - (index - focus.value)) },
                    modifier = Modifier
                        .padding(horizontal = SidePadding)
                        .offset {
                            val from = deckY.toPx()
                            val to = scroll.value + openTop.toPx()
                            // Sideways to exactly where swiping will find it.
                            IntOffset(
                                ((index - focus.value) * cardWidth.toPx() * travel()).roundToInt(),
                                (from + (to - from) * lift.value).roundToInt()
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
                    transactions = transactions,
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
    compact: () -> Float = { 0f }
) {
    val context = LocalContext.current
    val category = wallet.customType ?: stringResource(wallet.typeRes)
    WalletPass(
        providerKey = wallet.providerKey,
        title = wallet.customLabelOrNull(context) ?: wallet.officialBankName(context),
        balance = if (wallet.isBalanceHidden) {
            HiddenBalance
        } else {
            CurrencyFormatter.formatRupiah(wallet.balance)
        },
        footerStart = wallet.customAccountNumber
            ?.takeIf { wallet.showAccountNumberOnCard && it.isNotBlank() },
        footerEnd = category.takeIf { wallet.showCategoryOnCard && it.isNotBlank() },
        sheen = sheen,
        compact = compact,
        modifier = modifier
    )
}

@Composable
private fun DeckHeader(
    total: String,
    canTransfer: Boolean,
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
            Text(
                text = total,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 32.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
        // A transfer needs two accounts, so the button only exists then.
        if (canTransfer) {
            RoundButton(
                icon = Icons.Default.SwapHoriz,
                label = stringResource(R.string.wallet_action_transfer),
                onClick = onTransfer,
                shape = GroupStartShape
            )
            Spacer(Modifier.width(ButtonGroupGap))
        }
        RoundButton(
            icon = Icons.Default.Add,
            label = stringResource(R.string.wallet_action_new_account),
            onClick = onAdd,
            shape = if (canTransfer) GroupEndShape else CircleShape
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
    ) {
        Icon(
            imageVector = Icons.Outlined.AccountBalance,
            contentDescription = null,
            modifier = Modifier.size(44.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Text(
            text = stringResource(R.string.wallet_empty_title),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.wallet_empty_message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Button(modifier = Modifier.height(ControlHeight).liquidTouch(CircleShape), onClick = onAdd) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.wallet_action_new_account))
        }
    }
}
