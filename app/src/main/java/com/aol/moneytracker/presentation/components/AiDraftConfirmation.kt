package com.aol.moneytracker.presentation.components

import com.aol.moneytracker.ai.PendingChange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import android.os.Build
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.composed
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import android.content.Context
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import com.aol.moneytracker.util.CurrencyFormatter
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.aol.moneytracker.AddTransactionActivity
import com.aol.moneytracker.MoneyTrackerApp
import com.aol.moneytracker.R
import com.aol.moneytracker.ai.AssistantStatus
import com.aol.moneytracker.ai.TransactionDraft
import kotlinx.coroutines.delay
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.presentation.screens.wallet.WalletStateHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The assistant's five colours: the ring round its droplet and the fill of its loading indicator. */
fun aiRainbow(isDark: Boolean): List<androidx.compose.ui.graphics.Color> = (
    if (isDark) listOf(0xFF60A5FA, 0xFF38BDF8, 0xFFFB7185, 0xFFFBBF24, 0xFF4ADE80)
    else listOf(0xFF3B82F6, 0xFF0284C7, 0xFFE11D48, 0xFFD97706, 0xFF15803D)
    ).map { androidx.compose.ui.graphics.Color(it) }

/** The words under the spinner for what the assistant is doing. */
@Composable
fun assistantStatusText(status: AssistantStatus): String = stringResource(
    when (status) {
        AssistantStatus.THINKING -> R.string.ai_status_thinking
        AssistantStatus.STILL_THINKING -> R.string.ai_status_still_thinking
        AssistantStatus.CHECKING_WALLETS -> R.string.ai_status_wallets
        AssistantStatus.SEARCHING_HISTORY -> R.string.ai_status_history
        AssistantStatus.CRUNCHING_NUMBERS -> R.string.ai_status_numbers
        AssistantStatus.PREPARING_TRANSACTION -> R.string.ai_status_preparing
        AssistantStatus.PREPARING_CHANGE -> R.string.ai_status_change
        AssistantStatus.READING_RECEIPT -> R.string.ai_status_receipt
        AssistantStatus.WRITING -> R.string.ai_status_writing
    }
)

/**
 * While the assistant only "thinks", the words come and go: none at first, then "Thinking…",
 * then "Still thinking…". A tool's own status replaces them at once.
 */
@Composable
fun rememberCyclingStatus(active: Boolean, reported: AssistantStatus?): AssistantStatus? {
    var shown by remember { mutableStateOf<AssistantStatus?>(null) }
    LaunchedEffect(active, reported) {
        if (!active) {
            shown = null
            return@LaunchedEffect
        }
        val idle = reported == null || reported == AssistantStatus.THINKING
        if (!idle) {
            shown = reported
            return@LaunchedEffect
        }
        // The spinner is seen alone first: the words only come after a moment, even when the
        // assistant reports "thinking" at once. Words already showing are swapped without a gap.
        if (shown == null) {
            delay(1100)
        }
        shown = AssistantStatus.THINKING
        while (true) {
            delay(2800)
            shown = AssistantStatus.STILL_THINKING
            delay(3200)
            shown = null
            delay(1000)
            shown = AssistantStatus.THINKING
        }
    }
    return shown
}

/** Writes a transaction the user confirmed, the same way the manual form does. */
object AiTransactionSaver {
    fun save(context: Context, transaction: Transaction, onSaved: (Boolean) -> Unit = {}) {
        val app = context.applicationContext as MoneyTrackerApp
        if (transaction.isTransfer && transaction.walletId != null && transaction.toWalletId != null &&
            !WalletStateHolder.canTransfer(transaction.walletId, transaction.toWalletId, transaction.amount)
        ) {
            Toast.makeText(context, R.string.error_transfer_insufficient_balance, Toast.LENGTH_SHORT).show()
            onSaved(false)
            return
        }
        app.applicationScope.launch {
            val id = runCatching {
                withContext(Dispatchers.IO) { app.repository.insertTransaction(transaction) }
            }.getOrNull()
            if (id != null) {
                WalletStateHolder.applyTransactionEffect(app, transaction.copy(id = id))
                Toast.makeText(app, app.getString(R.string.snackbar_transaction_saved, transaction.title), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(app, R.string.error_transaction_save_failed, Toast.LENGTH_SHORT).show()
            }
            onSaved(id != null)
        }
    }
}

/**
 * The confirmation sheet, once per draft the assistant proposed. Several drafts come one after
 * another ("1 dari 2"); closing the sheet drops the rest.
 */
@Composable
fun AiDraftConfirmation(
    drafts: List<TransactionDraft>,
    onRetry: (() -> Unit)?,
    onFinished: (handled: Boolean) -> Unit
) {
    // Several at once are pages of one sheet, swiped or stepped through, and saved together at the end.
    if (drafts.size > 1) {
        AiDraftPagerSheet(drafts, onRetry, onFinished)
        return
    }
    val context = LocalContext.current
    var index by remember(drafts) { mutableIntStateOf(0) }
    var handled by remember(drafts) { mutableStateOf(false) }
    val draft = drafts.getOrNull(index) ?: return
    // The sheet reports being closed before it hands over the user's choice, so a close is only final if
    // no confirm or edit follows it; otherwise the next draft would never get its turn.
    var closing by remember(drafts) { mutableStateOf(false) }
    LaunchedEffect(closing) {
        if (closing) {
            withFrameNanos { }
            if (closing) onFinished(handled)
        }
    }
    val next: () -> Unit = {
        closing = false
        handled = true
        if (index + 1 < drafts.size) index++ else onFinished(true)
    }
    val note = remember(draft) { TransactionRichMetaCodec.encode(draft.items, null, draft.note) }
    key(draft) {
        TransactionConfirmationBottomSheet(
            title = draft.title,
            amount = draft.amount,
            type = draft.type,
            categoryId = draft.categoryId,
            note = note,
            walletId = draft.walletId,
            toWalletId = draft.toWalletId,
            dateMillis = draft.dateMillis,
            sheetTitle = if (drafts.size > 1) {
                context.getString(R.string.ai_confirm_count, index + 1, drafts.size)
            } else null,
            onDismiss = { closing = true },
            onRetryClick = onRetry,
            onEditDetails = { updated ->
                AddTransactionActivity.startCreateFrom(context, updated.copy(walletId = updated.walletId ?: draft.walletId))
                next()
            },
            onConfirmSave = { updated ->
                AiTransactionSaver.save(context, updated)
                next()
            }
        )
    }
}

/** What the user did with the proposed changes. */
enum class ChangeOutcome { APPLIED, PARTLY_FAILED, CANCELLED }

/**
 * The confirmation for changes that are not a new transaction: editing or deleting records,
 * wallets, subscriptions, categories. Nothing is touched until the user slides right.
 */
@Composable
fun AiChangeConfirmation(
    changes: List<PendingChange>,
    onRetry: (() -> Unit)?,
    onFinished: (ChangeOutcome) -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as MoneyTrackerApp
    var finished by remember(changes) { mutableStateOf(false) }
    // Sliding either way closes the sheet, and the sheet reports being closed too; only the slide decides.
    var decided by remember(changes) { mutableStateOf(false) }
    val finish: (ChangeOutcome) -> Unit = { outcome ->
        if (!finished) {
            finished = true
            onFinished(outcome)
        }
    }
    val colors = MaterialTheme.colorScheme
    StandardModalBottomSheet(
        onDismissRequest = { if (!decided) finish(ChangeOutcome.CANCELLED) },
        title = stringResource(R.string.ai_change_title),
        actions = {
            if (onRetry != null) {
                ModalTopBarButton(
                    icon = Icons.Outlined.Refresh,
                    onClick = { decided = true; closeFor { finished = true; onRetry() } },
                    contentDescription = stringResource(R.string.voice_action_retry)
                )
            }
        },
        footer = {
            SlideToConfirm(
                toRight = SlideAction(stringResource(R.string.ai_change_apply)) {
                    decided = true
                    dismiss {
                        app.applicationScope.launch {
                            val results = changes.map { change -> runCatching { change.apply(context) }.getOrDefault(false) }
                            val allOk = results.all { it }
                            Toast.makeText(
                                app,
                                if (allOk) R.string.ai_change_done else R.string.ai_change_failed,
                                Toast.LENGTH_SHORT
                            ).show()
                            finish(if (allOk) ChangeOutcome.APPLIED else ChangeOutcome.PARTLY_FAILED)
                        }
                    }
                },
                toLeft = SlideAction(stringResource(R.string.ai_change_cancel), Icons.Outlined.Close) {
                    decided = true
                    dismiss { finish(ChangeOutcome.CANCELLED) }
                },
                description = stringResource(R.string.ai_change_hint),
                surface = SheetColors.container,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(22.dp), modifier = Modifier.padding(bottom = 12.dp)) {
            changes.forEach { change -> ChangeCard(change) }
        }
    }
}


/**
 * Several proposed transactions in one sheet: pages to swipe through like a launcher's home screens, dots
 * for where the user is, and Previous / Next in place of the slider until the last page, where sliding
 * right saves them all.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AiDraftPagerSheet(
    proposed: List<TransactionDraft>,
    onRetry: (() -> Unit)?,
    onFinished: (handled: Boolean) -> Unit
) {
    val context = LocalContext.current
    // A draft taken to the edit form leaves the sheet (it is saved there), so the rest stay to be confirmed.
    val remaining = remember(proposed) { androidx.compose.runtime.mutableStateListOf<TransactionDraft>().apply { addAll(proposed) } }
    val drafts: List<TransactionDraft> = remaining
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val pager = androidx.compose.foundation.pager.rememberPagerState { remaining.size }
    val types = remember(proposed) { androidx.compose.runtime.mutableStateMapOf<Int, com.aol.moneytracker.domain.model.TransactionType>() }
    var editing by remember(proposed) { mutableStateOf<TransactionDraft?>(null) }
    var finishedAll by remember(proposed) { mutableStateOf(false) }
    /** Takes page [index] out of the sheet once it is dealt with, keeping what was chosen on the later pages. */
    fun drop(index: Int) {
        if (index !in remaining.indices) return
        val moved = (index until remaining.size - 1).associateWith { types[it + 1] }
        remaining.removeAt(index)
        types.remove(remaining.size)
        moved.forEach { (k, v) -> if (v != null) types[k] = v else types.remove(k) }
        if (remaining.isEmpty()) finishedAll = true
    }
    /**
     * Runs [action] on page [index] (save, discard), then slides to the page beside it before this one is
     * taken out, so the sheet moves on instead of the page vanishing under the user.
     */
    var busy by remember(proposed) { mutableStateOf(false) }
    // The sheet's own way out (it slides down), set from inside the sheet where it is known.
    val closeSheet = remember(proposed) { arrayOfNulls<() -> Unit>(1) }
    fun leave(index: Int, action: () -> Unit = {}) {
        if (busy || index !in remaining.indices) return
        busy = true
        action()
        if (remaining.size == 1) {
            // Nothing left to move on to: the sheet closes the way a sheet does, not by being removed.
            closeSheet[0]?.invoke() ?: run { finishedAll = true }
            return
        }
        scope.launch {
            val target = when {
                index + 1 < remaining.size -> index + 1
                index > 0 -> index - 1
                else -> null
            }
            if (target != null) pager.animateScrollToPage(target)
            drop(index)
            busy = false
        }
    }
    // The edit form saves the draft it was given. Only then does the page leave; backing out keeps it here.
    val editor = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val draft = editing
        editing = null
        if (result.resultCode == android.app.Activity.RESULT_OK && draft != null) leave(remaining.indexOf(draft))
    }
    LaunchedEffect(finishedAll) { if (finishedAll) onFinished(true) }
    WalletStateHolder.ensureInitialized(context)
    val colors = MaterialTheme.colorScheme
    // What the user switched on a page (income or expense) is kept as they move between pages.
    val names = drafts.map { com.aol.moneytracker.domain.model.Category.findCategory(it.categoryId, it.type).label() }
    val wallet = WalletStateHolder.wallets.firstOrNull()
    val shownAt = remember(proposed) { System.currentTimeMillis() }
    val transactions = drafts.mapIndexed { i, d ->
        val type = types[i] ?: d.type
        val chosen = WalletStateHolder.wallets.firstOrNull { it.id == d.walletId } ?: wallet
        val isTransfer = d.categoryId.equals("transfer", ignoreCase = true)
        Transaction(
            id = 0L,
            title = d.title,
            amount = d.amount,
            type = type,
            categoryId = if (isTransfer) "transfer" else com.aol.moneytracker.domain.model.Category.findCategory(d.categoryId, type).id,
            categoryName = names[i],
            dateMillis = d.dateMillis ?: shownAt,
            note = TransactionRichMetaCodec.encode(d.items, null, d.note),
            walletId = chosen?.id,
            toWalletId = if (isTransfer) d.toWalletId else null
        )
    }
    // Sliding or closing finishes it; the sheet reports being closed too, and only the slide decides.
    var decided by remember(proposed) { mutableStateOf(false) }
    val last = pager.currentPage >= drafts.size - 1

    StandardModalBottomSheet(
        onDismissRequest = { if (!decided) onFinished(false) },
        title = stringResource(R.string.ai_confirm_count, pager.currentPage.coerceAtMost(drafts.size - 1) + 1, drafts.size),
        actions = {
            if (onRetry != null) {
                ModalTopBarButton(
                    icon = Icons.Outlined.Refresh,
                    onClick = { decided = true; closeFor { onRetry() } },
                    contentDescription = stringResource(R.string.voice_action_retry)
                )
            }
        },
        footer = {
            SideEffect { closeSheet[0] = { decided = true; dismiss { onFinished(true) } } }
            // One footer for every page, so nothing in it moves while the pages are swiped. Many
            // proposals are confirmed with buttons: Edit acts on the page in view and returns here once saved.
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PageDots(count = drafts.size, current = pager.currentPage)
                // One proposal at a time: each button acts on the page in view and the page then leaves.
                SheetButtons(
                    LiquidButton(
                        label = stringResource(R.string.ai_confirm_discard),
                        icon = null,
                        containerColor = SheetColors.card,
                        contentColor = colors.onSurface,
                        onClick = { leave(pager.currentPage.coerceIn(0, drafts.size - 1)) }
                    ),
                    LiquidButton(
                        label = stringResource(R.string.ai_confirm_edit),
                        icon = Icons.Outlined.Edit,
                        containerColor = SheetColors.card,
                        contentColor = colors.onSurface,
                        onClick = {
                            val index = pager.currentPage.coerceIn(0, drafts.size - 1)
                            val shown = transactions[index]
                            editing = drafts[index]
                            editor.launch(AddTransactionActivity.intentFrom(context, shown.copy(walletId = shown.walletId ?: drafts[index].walletId)))
                        }
                    ),
                    LiquidButton(
                        label = stringResource(R.string.ai_confirm_save_one),
                        icon = null,
                        containerColor = colors.primaryContainer,
                        contentColor = colors.onPrimaryContainer,
                        prominent = true,
                        onClick = {
                            val index = pager.currentPage.coerceIn(0, drafts.size - 1)
                            leave(index) { AiTransactionSaver.save(context, transactions[index]) }
                        }
                    )
                )
            }
        }
    ) {
        // Each page is as tall as its own content. The sheet takes the height of the page in view and
        // eases to the next one's as it is swiped, so a short page is not stretched to the longest.
        val pageHeights = remember(proposed) { androidx.compose.runtime.mutableStateMapOf<Int, Int>() }
        fun idOf(i: Int) = System.identityHashCode(remaining[i])
        val density = androidx.compose.ui.platform.LocalDensity.current
        val sheetHeight = run {
            val from = pager.currentPage
            val fraction = pager.currentPageOffsetFraction
            val to = (from + if (fraction >= 0f) 1 else -1).coerceIn(0, (drafts.size - 1).coerceAtLeast(0))
            val a = remaining.getOrNull(from)?.let { pageHeights[idOf(from)] }
            val b = remaining.getOrNull(to)?.let { pageHeights[idOf(to)] }
            if (a == null || b == null) null
            else androidx.compose.ui.util.lerp(a.toFloat(), b.toFloat(), kotlin.math.abs(fraction).coerceIn(0f, 1f))
        }
        androidx.compose.foundation.pager.HorizontalPager(
            state = pager,
            beyondViewportPageCount = drafts.size,
            // A page keeps its place when another one is taken out.
            key = { remaining.getOrNull(it)?.let { _ -> idOf(it) } ?: it },
            pageSpacing = 16.dp,
            verticalAlignment = Alignment.Top,
            contentPadding = PaddingValues(horizontal = SheetSideGutter),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (sheetHeight != null) Modifier.height(with(density) { sheetHeight.toDp() }) else Modifier)
                // Reaches out over the sheet's side padding; the page at rest still sits inside it.
                .reachSides(SheetSideGutter)
                .sideBlur(SheetSideGutter)
        ) { page ->
            if (page >= transactions.size) return@HorizontalPager
            Box(
                Modifier
                    .wrapContentHeight(Alignment.Top, unbounded = true)
                    .onSizeChanged { pageHeights[idOf(page)] = it.height }
            ) {
                TransactionSheetBody(
                    effectiveTransaction = transactions[page],
                    isConfirmationMode = true,
                    onTypeSelected = { types[page] = it }
                )
            }
        }
    }
}

/** The launcher's page dots: the current page is a longer pill. */
@Composable
private fun PageDots(count: Int, current: Int) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { i ->
            val on = i == current
            val width by androidx.compose.animation.core.animateDpAsState(
                if (on) 22.dp else 8.dp,
                androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 500f),
                label = "dotWidth"
            )
            val color by androidx.compose.animation.animateColorAsState(
                if (on) colors.primary else colors.onSurface.copy(alpha = 0.28f),
                label = "dotColor"
            )
            Box(
                Modifier
                    .padding(horizontal = 3.dp)
                    .size(width = width, height = 8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}


/** The sheet's side padding, which a page at rest keeps clear. */
private val SheetSideGutter = 20.dp

/** Lets this box reach [by] past its parent's width on both sides. */
private fun Modifier.reachSides(by: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, constraints ->
    val extra = by.roundToPx()
    val placeable = measurable.measure(
        constraints.copy(minWidth = constraints.maxWidth + extra * 2, maxWidth = constraints.maxWidth + extra * 2)
    )
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

/**
 * A page sliding out past the sheet's side melts away: blurred and fading the nearer it gets to the
 * edge, none of it where a page rests. Without the blur shader (before Android 13) it only fades.
 */
private fun Modifier.sideBlur(edge: androidx.compose.ui.unit.Dp): Modifier = composed {
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) android.graphics.RuntimeShader(SideBlurAgsl) else null }
    graphicsLayer {
        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
        if (shader != null && Build.VERSION.SDK_INT >= 33) {
            shader.setFloatUniform("uSize", size.width, size.height)
            shader.setFloatUniform("uEdge", edge.toPx())
            shader.setFloatUniform("uRadius", 16.dp.toPx())
            renderEffect = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
                .asComposeRenderEffect()
        }
    }.then(
        if (shader == null) Modifier.drawWithContent {
            drawContent()
            drawRect(
                brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                    0f to androidx.compose.ui.graphics.Color.Transparent,
                    (edge.toPx() / size.width) to androidx.compose.ui.graphics.Color.Black,
                    1f - (edge.toPx() / size.width) to androidx.compose.ui.graphics.Color.Black,
                    1f to androidx.compose.ui.graphics.Color.Transparent
                ),
                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
            )
        } else Modifier
    )
}

private const val SideBlurAgsl = """
uniform shader content;
uniform float2 uSize;
uniform float uEdge;
uniform float uRadius;

half4 main(float2 xy) {
    float dist = min(xy.x, uSize.x - xy.x);
    float t = 1.0 - smoothstep(0.0, uEdge, dist);
    float radius = uRadius * t;
    half4 sum = half4(0.0);
    float total = 0.0;
    if (radius < 0.5) {
        return content.eval(xy);
    }
    for (int i = -8; i <= 8; i++) {
        float at = float(i) / 8.0;
        float weight = exp(-4.0 * at * at);
        float2 p = float2(clamp(xy.x + at * radius, 0.5, uSize.x - 0.5), xy.y);
        sum += content.eval(p) * weight;
        total += weight;
    }
    return (sum / total) * (1.0 - 0.85 * t);
}
"""
