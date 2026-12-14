package com.aol.moneytracker.presentation.navigation

import com.aol.moneytracker.presentation.components.GlassMenuBlur
import com.aol.moneytracker.presentation.components.GlassBlur
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.geometry.RoundRect
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aol.moneytracker.R
import com.aol.moneytracker.presentation.components.GlassBackdrop
import com.aol.moneytracker.presentation.components.GlassGlow
import com.aol.moneytracker.presentation.components.GlassShape
import com.aol.moneytracker.presentation.components.rememberLiquidGlassRenderer
import com.aol.moneytracker.presentation.components.MaxGlassShapes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.sign
import kotlin.math.sin
import androidx.compose.ui.geometry.lerp as lerpRect

/** One action of the (+) menu; it pours out of the button as its own glass pill. */
class FabMenuItem(
    val label: String,
    val icon: ImageVector,
    val containerColor: Color,
    val contentColor: Color,
    val onClick: () -> Unit
)

private val PillHeight = 64.dp
private val FabSize = 60.dp
private val Gap = 10.dp
private val SideMargin = 16.dp
private val BottomMargin = 14.dp
private val MaxGroupWidth = 500.dp

private val ArcItemSize = 58.dp
/** How much the option under the finger swells. */
private const val ArcHoverGrow = 0.18f

/**
 * Where the held menu's options sit, from the centre of the (+) button: up, up-left and left, in the
 * order of the menu items. All stay clear above the capsule.
 */
private val ArcOffsets = listOf(
    DpOffset(0.dp, (-132).dp),
    DpOffset((-66).dp, (-114).dp),
    DpOffset((-114).dp, (-66).dp)
)

/**
 * The option a finger held at [fromButton] points to, by direction alone, so it need not land on the
 * button itself. Null near the (+), which is how a choice is called off.
 */
fun Density.arcOptionAt(fromButton: Offset): Int? {
    if (fromButton.getDistance() < 46.dp.toPx()) return null
    val degrees = Math.toDegrees(atan2(-fromButton.y, fromButton.x).toDouble())
    return when {
        degrees < 0.0 && degrees > -165.0 -> null
        degrees < 0.0 -> 2
        degrees < 65.0 -> null
        degrees < 105.0 -> 0
        degrees < 135.0 -> 1
        else -> 2
    }
}

/** Tall enough for the open menu, so every glass body lives in the same liquid surface. */
private val SurfaceHeight = 300.dp

/** Bodies closer than this flow together. Constant, so shapes never balloon while moving. */
private val MergeDistance = 16.dp
private val DropletSeed = 34.dp
/** A press shorter than this is a tap, which leaves the lens down. */
private const val HoldToLiftMillis = 150L
/** How far out a menu item must be before it takes taps. */
private const val MenuItemReady = 0.85f
/** Time between one menu item setting off and the next. */
private const val MenuStaggerMillis = 22L

private val TabGlide = spring<Float>(dampingRatio = 0.86f, stiffness = 260f)

/** How far the capsule can be tugged, however far the finger goes. */
private val MaxPullX = 14.dp
private val MaxPullY = 12.dp

/** Follows the finger closely at first, then resists more and more. */
internal fun rubber(distance: Float, limit: Float): Float =
    distance.sign * limit * (1f - 1f / (abs(distance) * 0.45f / limit + 1f))

/** Distance between the screen's end edge and the (+) button. */
@Composable
fun liquidBarEndInset(): Dp {
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    return maxOf(SideMargin, (screenWidth - MaxGroupWidth) / 2)
}

/**
 * Material 3 Expressive navigation on Liquid Glass: a capsule with the four tabs and a separate
 * squircle (+) button. Both, plus the menu pills, share one glass surface so they merge and split.
 * The selected tab is a droplet that stretches while the pager moves.
 */
@Composable
fun FloatingBottomBar(
    pagerState: PagerState,
    backdrop: GlassBackdrop,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
    isExpanded: Boolean = false,
    isMenuOpen: Boolean = false,
    menuItems: List<FabMenuItem> = emptyList(),
    isArcOpen: Boolean = false,
    arcHovered: Int? = null,
    onDragStart: () -> Unit = {},
    onDragMove: (Offset) -> Unit = {},
    onDragEnd: (Boolean) -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    val destinations = remember { NavDestination.items }
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f

    val renderer = rememberLiquidGlassRenderer()
    val outlined = destinations.map { rememberVectorPainter(it.unselectedIcon) }
    val filled = destinations.map { rememberVectorPainter(it.selectedIcon) }
    val glassLayer = rememberGraphicsLayer()
    val dropLayer = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    var fabPressed by remember { mutableStateOf(false) }

    // Finger on the capsule: the selected droplet lifts into a lens and rides under the finger.
    var pillTouched by remember { mutableStateOf(false) }
    val finger = remember { Animatable(0f) }
    // Rubber-band offset of the whole capsule while it is being dragged.
    val pull = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var glowAt by remember { mutableStateOf(Offset.Zero) }
    // The tab just chosen. Until the pager arrives, the pill follows the finger's animation instead
    // of the pager, which would pull it back towards the page being left.
    var anchorTab by remember { mutableIntStateOf(-1) }
    val density = LocalDensity.current
    val lift by animateFloatAsState(
        targetValue = if (pillTouched) 1f else 0f,
        animationSpec = if (pillTouched) spring(dampingRatio = 0.6f, stiffness = 380f)
        else spring(dampingRatio = 1f, stiffness = 700f),
        label = "dropletLift"
    )
    val glow by animateFloatAsState(
        targetValue = if (pillTouched || fabPressed) 1f else 0f,
        animationSpec = tween(if (pillTouched || fabPressed) 110 else 420),
        label = "touchGlow"
    )

    // The button splits off the capsule when the screen first appears.
    val split = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(250)
        split.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 140f))
    }
    val expand by animateFloatAsState(
        targetValue = if (isExpanded) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 650f),
        label = "fabMorph"
    )
    val press by animateFloatAsState(
        targetValue = if (fabPressed) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "fabPress"
    )
    val itemProgress = remember(menuItems.size) { List(menuItems.size) { Animatable(0f) } }
    LaunchedEffect(isMenuOpen, menuItems.size) {
        // Let the menu be measured before anything starts to move towards it.
        withFrameNanos { }
        itemProgress.forEachIndexed { index, progress ->
            launch {
                // Item nearest the button leaves first and returns last.
                val order = if (isMenuOpen) itemProgress.lastIndex - index else index
                // Turned round in mid-flight it goes straight away, or it would hang there waiting.
                val atRest = progress.value == 0f || progress.value == 1f
                if (atRest) delay(order * MenuStaggerMillis)
                progress.animateTo(
                    if (isMenuOpen) 1f else 0f,
                    if (isMenuOpen) spring(dampingRatio = 0.76f, stiffness = 520f)
                    else spring(dampingRatio = 1f, stiffness = 900f),
                    // Keeps the velocity of an interrupted flight.
                    initialVelocity = progress.velocity
                )
            }
        }
    }
    // The held menu: droplets leaving the button for their places on the arc.
    val arcProgress = remember { List(ArcOffsets.size) { Animatable(0f) } }
    LaunchedEffect(isArcOpen) {
        arcProgress.forEachIndexed { index, progress ->
            launch {
                if (isArcOpen && progress.value == 0f) delay(index * 18L)
                progress.animateTo(
                    if (isArcOpen) 1f else 0f,
                    if (isArcOpen) spring(dampingRatio = 0.72f, stiffness = 600f)
                    else spring(dampingRatio = 1f, stiffness = 1100f),
                    initialVelocity = progress.velocity
                )
            }
        }
    }
    val arcHover = List(ArcOffsets.size) { index ->
        animateFloatAsState(
            targetValue = if (arcHovered == index) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.6f, stiffness = 700f),
            label = "arcHover"
        )
    }
    val arcVisible by remember(arcProgress) {
        derivedStateOf { arcProgress.any { it.value > 0.01f } }
    }
    val menuVisible by remember(itemProgress) {
        derivedStateOf { itemProgress.any { it.value > 0.01f } }
    }
    val itemBounds = remember { mutableStateMapOf<Int, Rect>() }

    val pillTint = colors.surfaceContainerHigh.copy(alpha = if (isDark) 0.30f else 0.55f)
    val menuTint = colors.surfaceContainerHigh.copy(alpha = if (isDark) 0.62f else 0.56f)
    // The held arc has no items of its own here, so it opens the button on its own clock.
    val heldOpen by animateFloatAsState(
        targetValue = if (isExpanded && !isMenuOpen) 1f else 0f,
        animationSpec = tween(160),
        label = "fabHeldOpen"
    )
    // How far the button has given its colour away: it follows the items, so the blue returns only
    // as they flow back in.
    fun openness(): Float =
        maxOf(heldOpen, itemProgress.maxOfOrNull { it.value } ?: 0f).coerceIn(0f, 1f)
    val fabRestColor = colors.primary.copy(alpha = 0.66f)
    val fabOpenColor = colors.surfaceContainerHighest.copy(alpha = 0.45f)
    val fabIcon = rememberVectorPainter(Icons.Default.Add)
    val fabDescription = stringResource(if (isExpanded) R.string.cd_close_menu else R.string.cd_add_transaction)
    val indicatorTint = colors.primaryContainer.copy(alpha = 0.88f)
    val rim = Color.White.copy(alpha = if (isDark) 0.22f else 0.45f)

    val currentOnAddClick by rememberUpdatedState(onAddClick)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragMove by rememberUpdatedState(onDragMove)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    val endInset = liquidBarEndInset()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(SurfaceHeight)
    ) {
        val pillStart = endInset
        val pillWidth = maxWidth - endInset * 2 - FabSize - Gap
        val pillTop = SurfaceHeight - BottomMargin - PillHeight
        val fabLeft = maxWidth - endInset - FabSize
        val fabTop = pillTop + (PillHeight - FabSize) / 2

        // The capsule as it is being tugged: the leading end travels further, so it stretches.
        fun Density.pulledPill(): Rect {
            val tug = pull.value
            val grow = 0.02f * lift
            val left = pillStart.toPx() + tug.x * (if (tug.x < 0f) 1f else 0.25f)
            val right = (pillStart + pillWidth).toPx() + tug.x * (if (tug.x > 0f) 1f else 0.25f)
            val squeeze = abs(tug.x) * 0.12f
            val height = PillHeight.toPx()
            return Rect(left, pillTop.toPx() + tug.y + squeeze, right, pillTop.toPx() + tug.y + height - squeeze)
                .let { Rect(it.left - it.width * grow / 2f, it.top - it.height * grow / 2f, it.right + it.width * grow / 2f, it.bottom + it.height * grow / 2f) }
        }

        // Centre of the selected droplet: between pages, or under the finger while touched.
        fun Density.dropLocalX(): Float {
            val inner = 6.dp.toPx()
            val tabWidth = (pillWidth.toPx() - inner * 2) / destinations.size
            val position = pagerState.currentPage + pagerState.currentPageOffsetFraction
            val rest = inner + tabWidth * (position + 0.5f)
            return if (anchorTab >= 0) finger.value else rest + (finger.value - rest) * lift.coerceIn(0f, 1f)
        }

        fun Density.dropCenterX(pill: Rect): Float = pill.left + dropLocalX() * (pill.width / pillWidth.toPx())

        fun Density.fingerSpeed(): Float {
            val tabWidth = (pillWidth.toPx() - 12.dp.toPx()) / destinations.size
            val speed = (abs(finger.velocity) / (tabWidth * 14f)).coerceAtMost(1f)
            return if (anchorTab >= 0) speed else speed * lift.coerceIn(0f, 1f)
        }

        // The button gives way by as much as the capsule's end moves towards it.
        fun Density.fabShift(): Float =
            (pulledPill().right - (pillStart + pillWidth).toPx()).coerceAtLeast(0f)

        fun Density.dropRect(pill: Rect): Rect {
            val position = pagerState.currentPage + pagerState.currentPageOffsetFraction
            val between = position - floor(position)
            val raised = lift.coerceAtLeast(0f)
            val tabWidth = (pill.width - 12.dp.toPx()) / destinations.size
            // A pill on its own way to a tab stretches with its own speed, not with the pages
            // scrolling beneath it, which would keep it wobbling after it has arrived.
            val paging = if (anchorTab >= 0) 0f else sin(Math.PI.toFloat() * between) * (1f - raised.coerceAtMost(1f))
            val stretch = maxOf(paging, fingerSpeed())
            val width = tabWidth * (1f + 0.3f * stretch + 0.22f * raised)
            val height = (PillHeight - 10.dp).toPx() * (1f - 0.1f * stretch + 0.42f * raised)
            return Rect(Offset(dropCenterX(pill) - width / 2f, pill.center.y - height / 2f), Size(width, height))
        }

        fun select(index: Int) {
            val center = with(density) {
                val inner = 6.dp.toPx()
                inner + (pillWidth.toPx() - inner * 2) / destinations.size * (index + 0.5f)
            }
            val from = with(density) { dropLocalX() }
            coroutineScope.launch {
                finger.snapTo(from)
                anchorTab = index
                launch { finger.animateTo(center, spring(dampingRatio = 1f, stiffness = 420f)) }
                try {
                    pagerState.animateScrollToPage(index, animationSpec = TabGlide)
                } finally {
                    if (anchorTab == index) anchorTab = -1
                }
            }
        }

        // Where the pill is, in tabs, so the icons always light up together with it.
        val pillPosition: () -> Float = {
            val inner = with(density) { 6.dp.toPx() }
            val tabWidth = with(density) { (pillWidth.toPx() - inner * 2) / destinations.size }
            val underFinger = (finger.value - inner) / tabWidth - 0.5f
            val page = pagerState.currentPage + pagerState.currentPageOffsetFraction
            if (anchorTab >= 0) underFinger else page + (underFinger - page) * lift.coerceIn(0f, 1f)
        }

        // Glass surface: every value below is read in the draw phase, so motion never recomposes.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { origin = it.positionOnScreen() }
                .drawBehind {
                    val pill = pulledPill()
                    val splitValue = split.value
                    val tucked = (1f - splitValue) * (FabSize + Gap).toPx()
                    val fab = Rect(
                        Offset(fabLeft.toPx() - tucked + fabShift(), fabTop.toPx()),
                        Size(FabSize.toPx(), FabSize.toPx())
                    )
                    val fabRadius = 20.dp.toPx() + (fab.width / 2f - 20.dp.toPx()) * expand.coerceIn(0f, 1f)

                    val fabColor = lerp(fabRestColor, fabOpenColor, openness())
                    val shapes = mutableListOf(
                        GlassShape(pill, pill.height / 2f, pillTint),
                        GlassShape(fab, fabRadius, lerp(fabColor, Color.White, 0.16f * press.coerceIn(0f, 1f)))
                    )
                    arcProgress.forEachIndexed { index, progress ->
                        val p = progress.value
                        val item = menuItems.getOrNull(index)
                        if (item != null && p > 0.01f) {
                            val to = ArcOffsets[index]
                            val center = fab.center + Offset(to.x.toPx(), to.y.toPx()) * p
                            val hover = arcHover[index].value
                            val seed = DropletSeed.toPx()
                            val across = (seed + (ArcItemSize.toPx() - seed) * p) * (1f + ArcHoverGrow * hover)
                            shapes += GlassShape(
                                Rect(Offset(center.x - across / 2f, center.y - across / 2f), Size(across, across)),
                                across / 2f,
                                lerp(
                                    lerp(fabColor, menuTint, p.coerceIn(0f, 1f)),
                                    item.contentColor.copy(alpha = 0.94f),
                                    hover.coerceIn(0f, 1f)
                                )
                            )
                        }
                    }
                    itemProgress.forEachIndexed { index, progress ->
                        val p = progress.value
                        val target = itemBounds[index]
                        if (target != null && p > 0.01f) {
                            // A droplet travels out first, then spreads into its pill.
                            val spread = (p * p * (3f - 2f * p.coerceAtMost(1f))).coerceAtLeast(0f)
                            val seed = DropletSeed.toPx()
                            val center = fab.center + (target.center - fab.center) * p
                            val width = seed + (target.width - seed) * spread
                            val height = seed + (target.height - seed) * spread
                            val rect = Rect(
                                Offset(center.x - width / 2f, center.y - height / 2f),
                                Size(width, height)
                            )
                            shapes += GlassShape(rect, height / 2f, lerp(fabColor, menuTint, p.coerceIn(0f, 1f)))
                        }
                    }

                    // Bodies only reach for each other while something is on the move. At rest the
                    // capsule and the button keep their own clean outlines.
                    val barMoving = maxOf(1f - splitValue, abs(pull.value.x) / MaxPullX.toPx())
                        .coerceIn(0f, 1f)
                    val menuMoving = ((itemProgress + arcProgress).maxOfOrNull { 4f * it.value * (1f - it.value) } ?: 0f)
                        .coerceIn(0f, 1f)
                    fun reach(moving: Float) = 1.dp.toPx() + (MergeDistance - 1.dp).toPx() * moving
                    // The capsule is no part of the menu, so the menu's motion does not pull at it.
                    val mergeDistance = reach(maxOf(barMoving, menuMoving))
                    val capsuleReach = reach(barMoving)

                    with(renderer) {
                        drawGlass(
                            backdrop = backdrop,
                            glassLayer = glassLayer,
                            originInRoot = origin,
                            shapes = shapes,
                            indicator = GlassShape(Rect.Zero, 0f, Color.Transparent),
                            mergeDistance = mergeDistance,
                            firstMergeDistance = capsuleReach,
                            rim = rim,
                            glow = GlassGlow(glowAt, 70.dp.toPx() + 60.dp.toPx() * glow, glow * if (isDark) 0.12f else 0.40f),
                            // Frosted while it carries the menu's words, clear again once they are gone.
                            blur = lerpDp(
                                GlassBlur,
                                GlassMenuBlur,
                                ((itemProgress + arcProgress).maxOfOrNull { it.value } ?: 0f).coerceIn(0f, 1f)
                            )
                        )
                    }

                    // The blue highlight of the selected tab. Touching lifts it off the capsule; it is
                    // drawn over the glass so it can grow past the capsule's edge with a single outline.
                    val raised = lift.coerceAtLeast(0f)
                    val dropRect = dropRect(pill)
                    val dropHeight = dropRect.height
                    // Flat at rest, the same blue turns into liquid glass while it is held. Both share
                    // one outline, so the hand-over never shows a double edge.
                    val glassy = raised.coerceAtMost(1f)
                    if (glassy < 0.99f) drawRestingPill(dropRect, indicatorTint, 1f - glassy)
                    if (glassy > 0.01f) {
                        dropLayer.alpha = glassy
                        with(renderer) {
                            drawGlass(
                                backdrop = backdrop,
                                glassLayer = dropLayer,
                                originInRoot = origin,
                                shapes = listOf(GlassShape(dropRect, dropHeight / 2f, indicatorTint.copy(alpha = 0.45f))),
                                indicator = GlassShape(Rect.Zero, 0f, Color.Transparent),
                                mergeDistance = 1f,
                                rim = rim,
                                glow = GlassGlow(glowAt, 70.dp.toPx(), 0.16f * glassy)
                            )
                        }
                    }
                }
        )

        // Tabs. Touch is read on a box that never moves; only its contents are tugged.
        Box(
            modifier = Modifier
                .offset(x = pillStart, y = pillTop)
                .width(pillWidth)
                .height(PillHeight)
                .pointerInput(pillStart, pillTop) {
                    // Watches the finger without consuming, so taps and drags keep working.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val surface = Offset(pillStart.toPx(), pillTop.toPx())
                        val inner = 6.dp.toPx()
                        val half = (size.width - inner * 2) / destinations.size / 2f
                        fun clampX(x: Float) = x.coerceIn(inner + half, size.width - inner - half)
                        glowAt = surface + down.position
                        coroutineScope.launch {
                            pull.animateTo(Offset.Zero, spring(dampingRatio = 1f, stiffness = 900f))
                        }
                        var raised = false
                        fun raise(x: Float) {
                            if (raised) return
                            raised = true
                            val from = dropLocalX()
                            anchorTab = -1
                            pillTouched = true
                            coroutineScope.launch {
                                finger.snapTo(from)
                                finger.animateTo(x, spring(dampingRatio = 0.78f, stiffness = 520f))
                            }
                        }
                        val hold = coroutineScope.launch {
                            delay(HoldToLiftMillis)
                            raise(clampX(down.position.x))
                        }
                        try {
                            while (true) {
                                val change = awaitPointerEvent(PointerEventPass.Initial).changes
                                    .firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                if (change.position != change.previousPosition) {
                                    glowAt = surface + change.position
                                    val moved = change.position - down.position
                                    if (moved.getDistance() > viewConfiguration.touchSlop) {
                                        raise(clampX(change.position.x))
                                    }
                                    val tug = Offset(
                                        rubber(moved.x, MaxPullX.toPx()),
                                        rubber(moved.y, MaxPullY.toPx())
                                    )
                                    coroutineScope.launch {
                                        pull.animateTo(tug, spring(dampingRatio = 0.75f, stiffness = 700f))
                                    }
                                    if (raised) coroutineScope.launch {
                                        finger.animateTo(
                                            clampX(change.position.x),
                                            spring(dampingRatio = 0.8f, stiffness = 900f)
                                        )
                                    }
                                }
                            }
                        } finally {
                            hold.cancel()
                            pillTouched = false
                            // Let go: the capsule eases home with one soft give.
                            coroutineScope.launch {
                                pull.animateTo(Offset.Zero, spring(dampingRatio = 0.8f, stiffness = 500f))
                            }
                        }
                    }
                }
                .pointerInput(Unit) {
                    var dragged = 0
                    detectDragGestures(
                        onDragEnd = { select(dragged) },
                        onDragCancel = { select(dragged) }
                    ) { change, _ ->
                        change.consume()
                        val inner = 6.dp.toPx()
                        val tabWidth = (size.width - inner * 2) / destinations.size
                        val closest = ((change.position.x - inner) / tabWidth).toInt()
                            .coerceIn(0, destinations.lastIndex)
                        dragged = closest
                        if (pagerState.targetPage != closest) {
                            coroutineScope.launch { pagerState.animateScrollToPage(closest, animationSpec = TabGlide) }
                        }
                    }
                }
        ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val pill = pulledPill()
                    translationX = pill.center.x - (pillStart + pillWidth / 2).toPx()
                    translationY = pill.center.y - (pillTop + PillHeight / 2).toPx()
                    val zoom = 1f + 0.02f * lift
                    scaleX = zoom
                    scaleY = zoom
                }
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            destinations.forEachIndexed { index, destination ->
                NavTabButton(
                    destination = destination,
                    index = index,
                    position = pillPosition,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = { select(index) }
                )
            }
        }
        }

        // Icons, seen through the droplet: filled and magnified inside it, outlined outside, so an
        // icon changes shape exactly where the glass edge crosses it.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val pill = pulledPill()
                    val drop = dropRect(pill)
                    val glassy = lift.coerceIn(0f, 1f)
                    val outlineOfDrop = Path().apply {
                        addRoundRect(RoundRect(drop, CornerRadius(drop.height / 2f, drop.height / 2f)))
                    }
                    val inner = 6.dp.toPx()
                    val tabWidth = (pillWidth.toPx() - inner * 2) / destinations.size
                    val iconSize = Size(26.dp.toPx(), 26.dp.toPx())
                    fun centre(index: Int) = Offset(
                        pill.left + (inner + tabWidth * (index + 0.5f)) * (pill.width / pillWidth.toPx()),
                        pill.center.y
                    )
                    fun paint(painter: Painter, at: Offset, color: Color) {
                        translate(at.x - iconSize.width / 2f, at.y - iconSize.height / 2f) {
                            with(painter) { draw(iconSize, colorFilter = ColorFilter.tint(color)) }
                        }
                    }

                    clipPath(outlineOfDrop, ClipOp.Difference) {
                        outlined.forEachIndexed { index, painter -> paint(painter, centre(index), colors.onSurface) }
                    }
                    clipPath(outlineOfDrop) {
                        scale(1f + 0.3f * glassy, pivot = drop.center) {
                            filled.forEachIndexed { index, painter ->
                                val at = centre(index)
                                // Colours split towards the rim of a lens and not at its middle.
                                if (glassy > 0.01f) {
                                    val fringe = (at - drop.center) * (0.07f * glassy)
                                    paint(painter, at + fringe, Color(0xFF4FE3FF).copy(alpha = 0.6f * glassy))
                                    paint(painter, at - fringe, Color(0xFFFF5FA2).copy(alpha = 0.6f * glassy))
                                }
                                paint(painter, at, colors.onPrimaryContainer)
                            }
                        }
                    }
                }
        )

        // (+) button: tap opens the menu, hold and drag opens the arc.
        Box(
            modifier = Modifier
                .offset(x = fabLeft, y = fabTop)
                .size(FabSize)
                .clip(CircleShape)
                .pointerInput(Unit) {
                    val touchSlop = viewConfiguration.touchSlop
                    val holdTimeoutMs = 180L
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        fabPressed = true
                        glowAt = Offset((fabLeft + FabSize / 2).toPx(), (fabTop + FabSize / 2).toPx())
                        val center = Offset(size.width / 2f, size.height / 2f)
                        var isHoldActive = false
                        var isGestureDone = false
                        var maxDistance = 0f

                        val holdJob = coroutineScope.launch {
                            delay(holdTimeoutMs)
                            if (!isGestureDone && !isHoldActive) {
                                isHoldActive = true
                                currentOnDragStart()
                            }
                        }

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break

                                if (!change.pressed) {
                                    change.consume()
                                    isGestureDone = true
                                    holdJob.cancel()
                                    if (isHoldActive) {
                                        currentOnDragEnd(maxDistance > touchSlop)
                                    } else {
                                        currentOnAddClick()
                                    }
                                    break
                                }

                                val dist = (change.position - down.position).getDistance()
                                if (dist > maxDistance) maxDistance = dist

                                if (!isHoldActive && dist > touchSlop) {
                                    holdJob.cancel()
                                    isHoldActive = true
                                    currentOnDragStart()
                                }

                                if (isHoldActive) {
                                    change.consume()
                                    currentOnDragMove(change.position - center)
                                }
                            }
                        } finally {
                            isGestureDone = true
                            fabPressed = false
                            holdJob.cancel()
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .semantics { contentDescription = fabDescription }
                    .graphicsLayer {
                        val tugged = pull.value.x
                        val widening = pillWidth.toPx() * 0.01f * lift
                        translationX = -(1f - split.value) * (FabSize + Gap).toPx() +
                            (tugged * (if (tugged > 0f) 1f else 0.25f) + widening).coerceAtLeast(0f)
                        alpha = split.value.coerceIn(0f, 1f)
                        rotationZ = 45f * expand
                    }
                    .drawBehind {
                        // Changes over quickly: halfway between, the plus would vanish into the button.
                        val turned = ((openness() - 0.2f) / 0.25f).coerceIn(0f, 1f)
                        val tint = lerp(colors.onPrimary, colors.onSurface, turned)
                        with(fabIcon) { draw(size, colorFilter = ColorFilter.tint(tint)) }
                    }
            )
        }

        // The held menu's icons and the name of the option under the finger.
        if (isArcOpen || arcVisible) {
            menuItems.take(ArcOffsets.size).forEachIndexed { index, item ->
                val to = ArcOffsets[index]
                val ready by remember(index, arcProgress) {
                    derivedStateOf { arcProgress[index].value > MenuItemReady }
                }
                val tint by animateColorAsState(
                    targetValue = if (arcHovered == index) item.containerColor else item.contentColor,
                    animationSpec = tween(120),
                    label = "arcTint"
                )
                Box(
                    modifier = Modifier
                        .offset(
                            x = fabLeft + FabSize / 2 - ArcItemSize / 2 + to.x,
                            y = fabTop + FabSize / 2 - ArcItemSize / 2 + to.y
                        )
                        .size(ArcItemSize)
                        .graphicsLayer {
                            val p = arcProgress[index].value
                            translationX = -to.x.toPx() * (1f - p)
                            translationY = -to.y.toPx() * (1f - p)
                            alpha = ((p - 0.3f) / 0.6f).coerceIn(0f, 1f)
                            val zoom = (0.7f + 0.3f * p) * (1f + ArcHoverGrow * arcHover[index].value)
                            scaleX = zoom
                            scaleY = zoom
                        }
                        .clip(CircleShape)
                        .semantics { contentDescription = item.label }
                        .then(
                            if (isArcOpen && ready) Modifier.clickable(onClick = item.onClick)
                            else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .graphicsLayer { alpha = 1f - arcHover[index].value.coerceIn(0f, 1f) }
                            .clip(CircleShape)
                            .drawBehind { drawRect(item.containerColor) }
                    )
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // One name, above the arc, where the thumb never covers it.
            val named = arcHovered?.let { menuItems.getOrNull(it) }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = endInset, bottom = BottomMargin + PillHeight / 2 + 176.dp)
                    .graphicsLayer {
                        val p = arcProgress.first().value.coerceIn(0f, 1f)
                        alpha = p
                        translationY = 12.dp.toPx() * (1f - p)
                    }
                    .clip(CircleShape)
                    .background(colors.surfaceContainerHighest.copy(alpha = 0.96f))
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            ) {
                Text(
                    text = named?.label ?: stringResource(R.string.speed_dial_hint),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (named != null) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (named != null) colors.onSurface else colors.onSurfaceVariant
                )
            }
        }

        // Menu contents; their glass is drawn by the shared surface above.
        if (isMenuOpen || menuVisible) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = endInset, bottom = BottomMargin + PillHeight + 14.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                menuItems.forEachIndexed { index, item ->
                    // Items set off from on top of the (+) button. Until one is nearly in place it
                    // takes no taps, so a second tap on the button does not land on Voice.
                    val ready by remember(index, itemProgress) {
                        derivedStateOf { (itemProgress.getOrNull(index)?.value ?: 0f) > MenuItemReady }
                    }
                    // The outer box reports the resting position; only the inner row moves.
                    Box(
                        modifier = Modifier.onGloballyPositioned { coords ->
                            val parent = coords.parentLayoutCoordinates ?: return@onGloballyPositioned
                            val bounds = coords.boundsInParent().translate(parent.boundsInParent().topLeft)
                            if (itemBounds[index] != bounds) itemBounds[index] = bounds
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .graphicsLayer {
                                    val p = itemProgress.getOrNull(index)?.value ?: 0f
                                    val target = itemBounds[index]
                                    if (target != null) {
                                        val fabCenter = Offset(
                                            (fabLeft + FabSize / 2).toPx(),
                                            (fabTop + FabSize / 2).toPx()
                                        )
                                        translationX = (fabCenter.x - target.center.x) * (1f - p)
                                        translationY = (fabCenter.y - target.center.y) * (1f - p)
                                    }
                                    // Contents come into focus as the glass takes shape.
                                    alpha = ((p - 0.3f) / 0.6f).coerceIn(0f, 1f)
                                    val zoom = 0.8f + 0.2f * p
                                    scaleX = zoom
                                    scaleY = zoom
                                    val blur = (1f - p).coerceIn(0f, 1f) * 14.dp.toPx()
                                    renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blur > 0.5f) {
                                        BlurEffect(blur, blur, TileMode.Decal)
                                    } else {
                                        null
                                    }
                                }
                                .clip(CircleShape)
                                // Left off, not disabled: a disabled one still swallows the touch.
                                .then(
                                    if (isMenuOpen && ready) Modifier.clickable(onClick = item.onClick)
                                    else Modifier
                                )
                                .padding(start = 10.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .drawBehind { drawRect(item.containerColor) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = item.contentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavTabButton(
    destination: NavDestination,
    index: Int,
    position: () -> Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tabTitle = stringResource(destination.titleRes)
    val currentPosition by rememberUpdatedState(position)
    val isSelected by remember(index) {
        derivedStateOf { abs(currentPosition() - index) < 0.5f }
    }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .semantics {
                contentDescription = tabTitle
                selected = isSelected
                role = Role.Tab
            }
    )
}

/** The selected tab's highlight when nothing touches it. */
internal fun DrawScope.drawRestingPill(rect: Rect, color: Color, alpha: Float) {
    val radius = CornerRadius(rect.height / 2f, rect.height / 2f)
    drawRoundRect(color = color.copy(alpha = color.alpha * alpha), topLeft = rect.topLeft, size = rect.size, cornerRadius = radius)
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.1f * alpha),
            0.45f to Color.White.copy(alpha = 0.02f * alpha),
            1f to Color.White.copy(alpha = 0.05f * alpha),
            startY = rect.top,
            endY = rect.bottom
        ),
        topLeft = rect.topLeft,
        size = rect.size,
        cornerRadius = radius,
        style = Stroke(width = 1.dp.toPx())
    )
}
