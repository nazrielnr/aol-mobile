package com.aol.moneytracker.presentation.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.aol.moneytracker.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.text.style.TextOverflow

/**
 * Global Modal Bottom Sheet defaults & state architecture ported from Amaya reference:
 * - Locked body scroll (`blockBottomSheetBodyDrag`) so inner scrolling never accidentally drags the sheet
 * - Custom draggable handle & header with spring settle & velocity dismissal
 * - Predictive back: the sheet follows the back gesture and springs back if it is let go
 * - Responsive top corner animation when reaching the status bar
 */
object StandardModalSheetDefaults {
    val MaxHeight: Dp = 720.dp
    val ContentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 90.dp, bottom = 28.dp)
    val ContentWithFooterPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 90.dp, bottom = 96.dp)
    val HeaderHorizontalPadding: Dp = 16.dp
    val HeaderTopPadding: Dp = 8.dp
    val HeaderBottomPadding: Dp = 20.dp
    val DragHandleTopPadding: Dp = 14.dp
    val DragHandleBottomPadding: Dp = 6.dp
    val DragHandleWidth: Dp = 32.dp
    val DragHandleHeight: Dp = 4.dp
    val DragDismissVelocityThreshold: Dp = 125.dp
    const val DragDismissFraction: Float = 0.25f
    /** The header and the stretch below it over which scrolled content fades back in. */
    val HeaderScrimHeight: Dp = 120.dp
    /** How far a full back gesture lowers the sheet, as a share of its height. */
    const val BackPeekFraction: Float = 0.2f
    /** How much narrower and shorter the sheet gets over a full back gesture. */
    const val BackShrink: Float = 0.08f
    /** Spring stiffness for rising and springing back; about 0.35s to rest. */
    const val OpenStiffness: Float = 380f
    const val CloseStiffness: Float = 520f
}

@Stable
class StandardModalSheetState internal constructor(
    private val scope: CoroutineScope,
    private val onDismissRequest: () -> Unit,
    private val dismissible: Boolean,
    private val dismissVelocityThreshold: Float
) {
    private var dismissing = false
    private var motion: Job? = null
    private var pulled = 0f

    internal var sheetHeight by mutableFloatStateOf(0f)
        private set

    /** False until the sheet has been measured and started to rise. */
    internal var presented by mutableStateOf(false)
        private set

    /** How far the sheet sits below its resting place; negative while pulled above it. */
    internal var dragOffset by mutableFloatStateOf(0f)
        private set

    /** How far through a back gesture the sheet has been taken, 0 to 1. */
    internal var backProgress by mutableFloatStateOf(0f)
        private set

    /** 0 while off screen, 1 at rest. */
    internal val progress: Float
        get() = if (presented && sheetHeight > 0f) {
            (1f - dragOffset / sheetHeight).coerceIn(0f, 1f)
        } else {
            0f
        }

    internal fun present() {
        if (dismissing || presented) return
        dragOffset = sheetHeight
        presented = true
        motion = scope.launch { moveTo(0f, 0f, StandardModalSheetDefaults.OpenStiffness) }
    }

    fun dismiss(afterDismiss: (() -> Unit)? = null) = dismiss(0f, afterDismiss)

    /**
     * Lowers the sheet to make way for [next] instead of dismissing it, so whatever opened the
     * sheet stays open. [next] has to take the sheet out of composition.
     */
    fun closeFor(next: () -> Unit) = dismiss(0f, next, notify = false)

    private fun dismiss(velocity: Float, afterDismiss: (() -> Unit)?, notify: Boolean = true) {
        if (dismissing) return
        dismissing = true
        motion?.cancel()
        motion = scope.launch {
            try {
                if (presented) {
                    moveTo(sheetHeight, velocity, StandardModalSheetDefaults.CloseStiffness)
                }
            } finally {
                if (notify) onDismissRequest()
                afterDismiss?.invoke()
            }
        }
    }

    private suspend fun moveTo(target: Float, velocity: Float, stiffness: Float) {
        animate(
            initialValue = dragOffset,
            targetValue = target,
            initialVelocity = velocity,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = stiffness,
                // Coarse on the way out: the last few pixels are already off screen.
                visibilityThreshold = if (target == 0f) 0.5f else 8f
            )
        ) { value, _ -> dragOffset = value }
    }

    /** Follows the back gesture from wherever [startDrag] caught the sheet. */
    internal fun backBy(progress: Float) {
        if (!dismissible || dismissing) return
        backProgress = progress
        dragOffset = pulled + sheetHeight * StandardModalSheetDefaults.BackPeekFraction * progress
    }

    /** The back gesture was let go without going back: rise and widen again together. */
    internal fun cancelBack() {
        if (dismissing) return
        motion?.cancel()
        val fromOffset = dragOffset
        val fromProgress = backProgress
        motion = scope.launch {
            animate(
                initialValue = 1f,
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = StandardModalSheetDefaults.OpenStiffness,
                    visibilityThreshold = 0.002f
                )
            ) { left, _ ->
                dragOffset = fromOffset * left
                backProgress = fromProgress * left
            }
        }
    }

    internal fun updateSheetHeight(height: Int) {
        sheetHeight = height.toFloat()
    }

    /** Catches the sheet wherever it is, even mid-flight. */
    internal fun startDrag() {
        if (dismissing) return
        motion?.cancel()
        pulled = dragOffset
    }

    internal fun dragBy(delta: Float) {
        if (!dismissible || dismissing) return
        pulled += delta
        // Upwards it resists harder the further it goes.
        dragOffset = if (pulled >= 0f) pulled else {
            val reach = sheetHeight * 0.06f
            -reach * (1f - 1f / (-pulled * 0.55f / reach.coerceAtLeast(1f) + 1f))
        }
    }

    internal fun settleDrag(velocity: Float) {
        if (dismissing) return
        val draggedFarEnough = sheetHeight > 0f &&
            dragOffset >= sheetHeight * StandardModalSheetDefaults.DragDismissFraction
        val flungDown = velocity >= dismissVelocityThreshold
        val flungUp = velocity <= -dismissVelocityThreshold
        if (dismissible && !flungUp && (draggedFarEnough || flungDown)) {
            dismiss(velocity.coerceAtLeast(0f), null)
            return
        }

        motion?.cancel()
        motion = scope.launch {
            moveTo(0f, velocity, StandardModalSheetDefaults.OpenStiffness)
        }
    }
}

@Composable
fun rememberStandardModalSheetState(
    onDismissRequest: () -> Unit,
    dismissible: Boolean = true
): StandardModalSheetState {
    val currentOnDismissRequest = rememberUpdatedState(onDismissRequest)
    val density = LocalDensity.current
    val dismissVelocityThreshold = with(density) {
        StandardModalSheetDefaults.DragDismissVelocityThreshold.toPx()
    }
    val scope = rememberCoroutineScope()
    return remember(scope, dismissible, dismissVelocityThreshold) {
        StandardModalSheetState(
            scope = scope,
            onDismissRequest = { currentOnDismissRequest.value() },
            dismissible = dismissible,
            dismissVelocityThreshold = dismissVelocityThreshold
        )
    }
}

private val BlockBottomSheetBodyDragConnection = object : NestedScrollConnection {
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource
    ): Offset = available

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
}

@Composable
internal fun Modifier.blockBottomSheetBodyDrag(): Modifier {
    val bodyDragState = rememberDraggableState { }
    return draggable(
        state = bodyDragState,
        orientation = Orientation.Vertical
    ).nestedScroll(BlockBottomSheetBodyDragConnection)
}

class StandardModalSheetScope internal constructor(
    private val state: StandardModalSheetState
) {
    fun dismiss(afterDismiss: (() -> Unit)? = null) = state.dismiss(afterDismiss)
}

class StandardModalHeaderScope internal constructor(
    private val state: StandardModalSheetState
) {
    fun closeFor(next: () -> Unit) = state.closeFor(next)

    fun dismiss(afterDismiss: (() -> Unit)? = null) = state.dismiss(afterDismiss)
}

@Composable
fun ModalTopBarButton(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconModifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Transparent,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = modifier
            .size(ControlHeight)
            .liquidTouch(CircleShape, glass = SheetColors.card.copy(alpha = 0.45f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = iconModifier.size(19.dp)
            )
        }
    }
}

@Composable
fun StandardModalBottomSheet(
    onDismissRequest: () -> Unit,
    title: String,
    containerColor: Color = SheetColors.container,
    showCloseButton: Boolean = true,
    dismissible: Boolean = true,
    scrollable: Boolean = true,
    actions: @Composable StandardModalHeaderScope.() -> Unit = {},
    footer: (@Composable StandardModalSheetScope.() -> Unit)? = null,
    content: @Composable StandardModalSheetScope.() -> Unit
) {
    val state = rememberStandardModalSheetState(onDismissRequest, dismissible)
    val dragState = rememberDraggableState { delta -> state.dragBy(delta) }
    val dragModifier = Modifier.draggable(
        state = dragState,
        orientation = Orientation.Vertical,
        enabled = dismissible,
        onDragStarted = { state.startDrag() },
        onDragStopped = { velocity -> state.settleDrag(velocity) }
    )

    val modalBottomStickyFadeScrim = remember(containerColor) {
        Brush.verticalGradient(
            0.00f to Color.Transparent,
            0.35f to containerColor.copy(alpha = 0.45f),
            0.75f to containerColor.copy(alpha = 0.82f),
            1.00f to containerColor
        )
    }

    val modalBottomSubtleScrim = remember(containerColor) {
        Brush.verticalGradient(
            0.00f to Color.Transparent,
            0.55f to containerColor.copy(alpha = 0.68f),
            1.00f to containerColor
        )
    }

    val scrollState = rememberScrollState()
    var nestedScrolledPx by remember { mutableFloatStateOf(0f) }
    val sheetScrollTracker = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (available.y > 0.5f) {
                    nestedScrolledPx = 0f
                } else if (consumed.y != 0f) {
                    nestedScrolledPx = (nestedScrolledPx - consumed.y).coerceAtLeast(0f)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (available.y > 10f) {
                    nestedScrolledPx = 0f
                }
                return Velocity.Zero
            }
        }
    }

    val isTopScrolled = if (scrollable) {
        scrollState.canScrollBackward
    } else {
        nestedScrolledPx > 4f
    }
    IosSheet(
        state = state,
        title = title,
        containerColor = containerColor,
        dismissible = dismissible
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // The handle sits over the content, so its strip counts into the height.
                .heightIn(max = StandardModalSheetDefaults.MaxHeight + 24.dp)
                .navigationBarsPadding()
                .nestedScroll(sheetScrollTracker)
        ) {
            // A footer taller than the usual one (a pager's dots above the slider) pushes the content up
            // with it, so the last card never sits under it.
            var footerHeightPx by remember { mutableFloatStateOf(0f) }
            val footerClear = with(androidx.compose.ui.platform.LocalDensity.current) { footerHeightPx.toDp() } + 24.dp
            val effectiveContentPadding = if (footer != null) {
                StandardModalSheetDefaults.ContentWithFooterPadding.let {
                    PaddingValues(
                        start = it.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                        end = it.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                        top = it.calculateTopPadding(),
                        bottom = maxOf(it.calculateBottomPadding(), footerClear)
                    )
                }
            } else {
                StandardModalSheetDefaults.ContentPadding
            }

            val backdrop = rememberGlassBackdrop()
            val body: @Composable () -> Unit = {
                // Content is what the glass samples, so it must not reach for a capture itself.
                CompositionLocalProvider(LocalGlassBackdrop provides null) {
                    StandardModalSheetScope(state).content()
                }
            }
            // What scrolls here is what the header and footer buttons see through their glass.
            Box(modifier = Modifier.glassBackdrop(backdrop, containerColor)) {
                if (scrollable) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .blockBottomSheetBodyDrag()
                            .verticalScroll(scrollState)
                            .padding(effectiveContentPadding),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        body()
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .blockBottomSheetBodyDrag()
                    ) {
                        body()
                    }
                }
            }

            // What scrolls under the header melts into it.
            TopFadeScrim(
                modifier = Modifier.align(Alignment.TopCenter),
                height = StandardModalSheetDefaults.HeaderScrimHeight,
                isScrolled = isTopScrolled,
                color = containerColor,
                backdrop = backdrop
            )

            // Sticky Top Header: the title holds the middle, the close button sits at the end.
            CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .then(dragModifier)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                top = StandardModalSheetDefaults.DragHandleTopPadding,
                                bottom = StandardModalSheetDefaults.DragHandleBottomPadding
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(StandardModalSheetDefaults.DragHandleWidth)
                                .height(StandardModalSheetDefaults.DragHandleHeight)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = StandardModalSheetDefaults.HeaderHorizontalPadding)
                            .padding(
                                top = StandardModalSheetDefaults.HeaderTopPadding,
                                bottom = 10.dp
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier.align(Alignment.CenterStart),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StandardModalHeaderScope(state).actions()
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            // Clear of the buttons on both sides, so it stays centred.
                            modifier = Modifier.padding(horizontal = ControlHeight + 8.dp)
                        )
                        if (showCloseButton) {
                            ModalTopBarButton(
                                icon = Icons.Default.Close,
                                onClick = state::dismiss,
                                contentDescription = stringResource(R.string.action_close),
                                modifier = Modifier.align(Alignment.CenterEnd)
                            )
                        }
                    }
                }
            }

            // Sticky Bottom Footer + Gradient Fade Scrim
            if (footer != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(maxOf(94.dp, footerClear))
                        .align(Alignment.BottomCenter)
                        .background(modalBottomStickyFadeScrim)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .onSizeChanged { footerHeightPx = it.height.toFloat() }
                ) {
                    CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
                        LiquidGlassGroup { StandardModalSheetScope(state).footer() }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .align(Alignment.BottomCenter)
                        .background(modalBottomSubtleScrim)
                )
            }
        }
    }
}


/**
 * Bank / E-Wallet Selector Bottom Sheet built on Amaya's `ModelSelectorSheet` + `StandardModalBottomSheet`.
 */
@Composable
fun FinInstitutionSelectorSheet(
    category: FinCategory,
    selectedInstitutionId: String,
    onSelect: (FinInstitution) -> Unit,
    onDismiss: () -> Unit
) {
    val options = remember(category) { FinLogoMapping.byCategory(category) }
    var showSearch by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    val filtered = remember(options, query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) options else options.filter {
            it.displayName.lowercase().contains(q) || it.id.lowercase().contains(q)
        }
    }

    val sheetTitle = when (category) {
        FinCategory.EWALLET -> stringResource(R.string.pick_ewallet)
        FinCategory.BANK -> stringResource(R.string.pick_bank)
        FinCategory.EMONEY -> stringResource(R.string.pick_emoney)
        FinCategory.CASH -> stringResource(R.string.pick_cash)
    }

    StandardModalBottomSheet(
        onDismissRequest = onDismiss,
        title = sheetTitle,
        scrollable = false,
        actions = {
            ModalTopBarButton(
                icon = Icons.Default.Search,
                onClick = { showSearch = !showSearch },
                contentDescription = stringResource(R.string.cd_search_transactions)
            )
        }
    ) {
        val closeWithSelection: (FinInstitution) -> Unit = { inst ->
            dismiss { onSelect(inst) }
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = StandardModalSheetDefaults.ContentPadding,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (showSearch) {
                item {
                    Box(modifier = Modifier.padding(bottom = 12.dp)) {
                        ListTextRow(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = stringResource(
                                when (category) {
                                    FinCategory.EWALLET -> R.string.search_ewallet
                                    FinCategory.EMONEY -> R.string.search_emoney
                                    else -> R.string.search_bank
                                }
                            ),
                            icon = Icons.Default.Search
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.search_no_result),
                        modifier = Modifier.padding(24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                itemsIndexed(filtered, key = { _, inst -> inst.id }) { index, inst ->
                    SheetRow(
                        title = inst.displayName,
                        first = index == 0,
                        last = index == filtered.lastIndex,
                        selected = inst.id == selectedInstitutionId,
                        onClick = { closeWithSelection(inst) },
                        leading = { FinLogoCircleBadge(idOrName = inst.id, size = 40.dp) }
                    )
                }
            }
        }
    }
}
