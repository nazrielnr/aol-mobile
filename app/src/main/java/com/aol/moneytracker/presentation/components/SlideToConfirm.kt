package com.aol.moneytracker.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.aol.moneytracker.presentation.navigation.drawRestingPill
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TrackHeight = 72.dp
private val KnobSize = 60.dp
private val Inset = 6.dp

/** Room around the track for the lens, which grows past it, and for its shadow. */
private val Overflow = 16.dp

private const val HoldToLiftMillis = 150L

/** How far across the track a circle has to be let go for its action to run. */
private const val CommitAt = 0.85f

private const val Arrows = 3

private const val None = 0
private const val Right = 1
private const val Left = -1

/** One of the two ways of a [SlideToConfirm]. */
class SlideAction(
    val label: String,
    /** The mark on the left circle; a pencil unless told otherwise. */
    val icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    val onCommit: () -> Unit
)

/**
 * Two answers on one track, like an incoming call on iOS. A circle waits at each end: the one on the
 * left slides right to run [toRight], the one on the right slides left to run [toLeft], and either
 * springs back if let go short of the far end. Holding a circle lifts it into the same glass lens the
 * switchers use, which magnifies and fringes whatever it passes over. A tap does nothing, so neither
 * action can happen by accident.
 */
@Composable
fun SlideToConfirm(
    toRight: SlideAction,
    toLeft: SlideAction,
    description: String,
    surface: Color,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val haptics = LocalHapticFeedback.current
    val renderer = rememberLiquidGlassRenderer()
    val backdrop = rememberGlassBackdrop()
    val glassLayer = rememberGraphicsLayer()
    val cyanLayer = rememberGraphicsLayer()
    val pinkLayer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val rightAction by rememberUpdatedState(toRight)
    val leftAction by rememberUpdatedState(toLeft)

    var origin by remember { mutableStateOf(Offset.Zero) }
    var held by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var glowAt by remember { mutableStateOf(Offset.Zero) }
    // The circle in use, named after the way it travels, and how far along it is.
    var active by remember { mutableIntStateOf(None) }
    val progress = remember { Animatable(0f) }
    val lift by animateFloatAsState(
        targetValue = if (held) 1f else 0f,
        animationSpec = if (held) spring(dampingRatio = 0.6f, stiffness = 380f)
        else spring(dampingRatio = 1f, stiffness = 700f),
        label = "slideLift"
    )
    val shimmer by rememberInfiniteTransition(label = "slideShimmer").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 2800, easing = LinearEasing)),
        label = "slideShimmerAt"
    )

    val trackTint = colors.surfaceContainerHigh
    val trackLine = colors.outlineVariant.copy(alpha = 0.6f)
    val rim = Color.White.copy(alpha = if (isDark) 0.22f else 0.45f)

    fun Density.track(size: Size): Rect {
        val room = Overflow.toPx()
        return Rect(room, room, size.width - room, size.height - room)
    }

    fun Density.travel(width: Float) =
        width - (Overflow.toPx() + Inset.toPx()) * 2 - KnobSize.toPx()

    fun Density.centre(size: Size, side: Int): Offset {
        val track = track(size)
        val rest = Inset.toPx() + KnobSize.toPx() / 2f
        val moved = if (active == side) travel(size.width) * progress.value else 0f
        val x = if (side == Right) track.left + rest + moved else track.right - rest - moved
        return Offset(x, track.center.y)
    }

    // Always a true circle, only larger while it is held.
    fun Density.knob(size: Size, side: Int): Rect {
        val raised = if (active == side) lift.coerceAtLeast(0f) else 0f
        return Rect(centre(size, side), KnobSize.toPx() / 2f * (1f + 0.3f * raised))
    }

    fun knobColor(side: Int) = if (side == Right) colors.primary else colors.surfaceContainerHighest
    fun markColor(side: Int) = if (side == Right) colors.onPrimary else colors.onSurface

    // How far the other side has bowed out: all the way as soon as a circle is picked up.
    fun engaged() = if (done) 1f else lift.coerceIn(0f, 1f)

    fun presence(side: Int) = if (active == None || active == side) 1f else 1f - engaged()

    // Only saving is spelled out at rest; "edit" appears once its own circle is picked up.
    fun wording(side: Int) = when {
        side == Right -> presence(Right)
        active == Left -> engaged()
        else -> 0f
    }

    fun Rect.outline() = Path().apply { addOval(this@outline) }

    @Composable
    fun Hint(side: Int, label: String, color: Color) {
        Row(
            modifier = Modifier
                // A band of light running the way the circle should go.
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    // Out of the way before its circle gets to the middle.
                    val clear = if (active == side) (1f - (progress.value - 0.1f) * 4f).coerceIn(0f, 1f) else 1f
                    alpha = wording(side) * clear
                }
                .drawWithContent {
                    drawContent()
                    val at = if (side == Right) shimmer else 1f - shimmer
                    val x = -size.width + at * size.width * 3f
                    drawRect(
                        brush = Brush.linearGradient(
                            listOf(color.copy(alpha = 0.55f), color, color.copy(alpha = 0.55f)),
                            start = Offset(x - size.width / 2f, 0f),
                            end = Offset(x + size.width / 2f, 0f)
                        ),
                        blendMode = BlendMode.SrcIn
                    )
                },
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = color,
                maxLines = 1
            )
        }
    }

    /** What is written on the track, drawn once plain and once as the lens sees it. */
    @Composable
    fun Writing(color: Color) {
        // Both share the middle of the track; only one of them is ever to be read.
        Box(Modifier.fillMaxSize().padding(Overflow), contentAlignment = Alignment.Center) {
            Hint(Right, toRight.label, color)
            Hint(Left, toLeft.label, color)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(TrackHeight)
            .layout { measurable, constraints ->
                val room = Overflow.roundToPx()
                val placeable = measurable.measure(constraints.offset(room * 2, room * 2))
                layout(placeable.width - room * 2, placeable.height - room * 2) {
                    placeable.place(-room, -room)
                }
            }
            .semantics {
                contentDescription = description
                customActions = listOf(toRight, toLeft).map { action ->
                    CustomAccessibilityAction(action.label) { action.onCommit(); true }
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (done) return@awaitEachGesture
                    val whole = Size(size.width.toFloat(), size.height.toFloat())
                    val reach = KnobSize.toPx() / 2f + 10.dp.toPx()
                    // Only a circle itself can be picked up.
                    val side = listOf(Right, Left).firstOrNull {
                        val rest = Inset.toPx() + KnobSize.toPx() / 2f
                        val x = if (it == Right) track(whole).left + rest else track(whole).right - rest
                        (down.position - Offset(x, whole.height / 2f)).getDistance() <= reach
                    } ?: return@awaitEachGesture
                    down.consume()

                    val travel = travel(whole.width)
                    var target = 0f
                    var armed = false
                    active = side
                    fun lifted() {
                        held = true
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    glowAt = down.position
                    val hold = scope.launch {
                        progress.snapTo(0f)
                        delay(HoldToLiftMillis)
                        lifted()
                    }
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            val moved = change.position - down.position
                            if (!change.pressed) {
                                change.consume()
                                if (target >= CommitAt) {
                                    done = true
                                    val action = if (side == Right) rightAction else leftAction
                                    scope.launch { progress.animateTo(1f, spring(stiffness = 900f)) }
                                    action.onCommit()
                                }
                                break
                            }
                            if (!held) {
                                if (moved.getDistance() <= viewConfiguration.touchSlop) continue
                                if (abs(moved.y) > abs(moved.x)) break
                                hold.cancel()
                                lifted()
                            }
                            change.consume()
                            glowAt = change.position
                            target = (moved.x * side / travel).coerceIn(0f, 1f)
                            val reached = target >= CommitAt
                            if (reached && !armed) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            armed = reached
                            scope.launch {
                                progress.animateTo(target, spring(dampingRatio = 0.8f, stiffness = 900f))
                            }
                        }
                    } finally {
                        hold.cancel()
                        held = false
                        if (!done) {
                            scope.launch { progress.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = 300f)) }
                        }
                    }
                }
            }
    ) {
        // The track and its writing, which is also what the lens looks through.
        Box(
            modifier = Modifier
                .height(TrackHeight + Overflow * 2)
                .onGloballyPositioned {
                    backdrop.coordinates = it
                    backdrop.position = it.positionOnScreen()
                }
                .drawWithContent {
                    backdrop.layer.record {
                        drawRect(surface)
                        this@drawWithContent.drawContent()
                    }
                    drawContent()
                }
                .drawBehind {
                    val track = track(size)
                    val radius = CornerRadius(track.height / 2f)
                    drawRoundRect(trackTint, track.topLeft, track.size, radius)
                    drawRoundRect(trackLine, track.topLeft, track.size, radius, style = Stroke(1.dp.toPx()))
                }
                .drawWithContent {
                    if (held) {
                        clipPath(knob(size, active).outline(), ClipOp.Difference) { this@drawWithContent.drawContent() }
                    } else {
                        drawContent()
                    }
                }
        ) {
            Writing(colors.onSurfaceVariant)
        }
        // The circles: flat at rest, the one that is held turns into liquid glass.
        Box(
            modifier = Modifier
                .matchParentSize()
                .onGloballyPositioned { origin = it.positionOnScreen() }
                .drawBehind {
                    for (side in listOf(Right, Left)) {
                        val knob = knob(size, side)
                        val glassy = if (active == side) lift.coerceIn(0f, 1f) else 0f
                        val color = knobColor(side)
                        if (glassy < 0.99f) drawRestingPill(knob, color, (1f - glassy) * presence(side))
                        if (glassy > 0.01f) {
                            glassLayer.alpha = glassy
                            with(renderer) {
                                drawGlass(
                                    backdrop = backdrop,
                                    glassLayer = glassLayer,
                                    originInRoot = origin,
                                    shapes = listOf(GlassShape(knob, knob.height / 2f, color.copy(alpha = 0.3f))),
                                    indicator = GlassShape(Rect.Zero, 0f, Color.Transparent),
                                    mergeDistance = 1f,
                                    rim = rim,
                                    glow = GlassGlow(glowAt, 60.dp.toPx(), glassy * if (isDark) 0.12f else 0.3f)
                                )
                            }
                        }
                    }
                }
        )
        // The writing again, magnified and split into colours while it is under the lens.
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithContent {
                    val glassy = lift.coerceIn(0f, 1f)
                    if (active == None || glassy <= 0.01f) return@drawWithContent
                    val knob = knob(size, active)
                    fun GraphicsLayer.fringe(colour: Color) {
                        record { this@drawWithContent.drawContent() }
                        colorFilter = ColorFilter.tint(colour)
                        alpha = 0.6f * glassy
                    }
                    cyanLayer.fringe(Color(0xFF4FE3FF))
                    pinkLayer.fringe(Color(0xFFFF5FA2))
                    clipPath(knob.outline()) {
                        scale(1f + 0.22f * glassy, pivot = knob.center) {
                            val spread = 0.04f * glassy
                            scale(1f + spread, pivot = knob.center) { drawLayer(cyanLayer) }
                            scale(1f - spread, pivot = knob.center) { drawLayer(pinkLayer) }
                            this@drawWithContent.drawContent()
                        }
                    }
                }
        ) {
            Writing(colors.onSurface)
        }
        // What rides on each circle: the save one always points where to take it, the edit one
        // says what it is until it is picked up and then points the other way.
        for (side in listOf(Right, Left)) {
            fun pointing() = when {
                side == Right -> 1f
                active == Left -> engaged()
                else -> 0f
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        translationX = centre(size, side).x - size.width / 2f
                        alpha = presence(side)
                    },
                contentAlignment = Alignment.Center
            ) {
                // Three arrowheads in file, each born and gone at nothing, so the loop has no seam.
                repeat(Arrows) { index ->
                    Icon(
                        if (side == Right) Icons.AutoMirrored.Rounded.KeyboardArrowRight
                        else Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = null,
                        tint = markColor(side),
                        modifier = Modifier
                            .size(28.dp)
                            .graphicsLayer {
                                val phase = (shimmer + index / Arrows.toFloat()) % 1f
                                translationX = side * 26.dp.toPx() * (phase - 0.5f)
                                alpha = pointing() * sin(phase * PI).toFloat()
                            }
                    )
                }
                if (side == Left) {
                    Icon(
                        leftAction.icon ?: Icons.Outlined.Edit,
                        contentDescription = null,
                        tint = markColor(side),
                        modifier = Modifier
                            .size(26.dp)
                            .graphicsLayer { alpha = 1f - pointing() }
                    )
                }
            }
        }
    }
}
