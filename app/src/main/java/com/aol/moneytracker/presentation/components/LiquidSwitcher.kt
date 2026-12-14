package com.aol.moneytracker.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.aol.moneytracker.presentation.navigation.drawRestingPill
import com.aol.moneytracker.presentation.navigation.rubber
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Room around the capsule for the lens, which grows past it, and for the lens's shadow. */
private val Overflow = 16.dp
private val Inset = 3.dp

/** A press shorter than this is a tap, which leaves the lens down. */
private const val HoldToLiftMillis = 150L

/**
 * A small version of the bottom navigation for choosing one of a few: a capsule whose selection is a
 * droplet. A tap sends the droplet across; holding lifts it into a glass lens that rides under the
 * finger, and letting go picks whatever it is over.
 *
 * [item] draws one choice in the colour it is given. It is drawn twice, as it looks outside the
 * droplet and as it looks inside it. [surface] is the colour behind the whole control.
 *
 * A [round] droplet is a circle at rest, for choices that are only an icon. [dropColor] fills it
 * then, with [onDropColor] on it.
 */
@Composable
fun LiquidSwitcher(
    descriptions: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    surface: Color,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    round: Boolean = false,
    dropColor: Color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f),
    onDropColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    item: @Composable (index: Int, color: Color) -> Unit
) {
    val count = descriptions.size
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val renderer = rememberLiquidGlassRenderer()
    val backdrop = rememberGlassBackdrop()
    val glassLayer = rememberGraphicsLayer()
    val cyanLayer = rememberGraphicsLayer()
    val pinkLayer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val select by rememberUpdatedState(onSelect)
    val selected by rememberUpdatedState(selectedIndex)

    var origin by remember { mutableStateOf(Offset.Zero) }
    var held by remember { mutableStateOf(false) }
    var glowAt by remember { mutableStateOf(Offset.Zero) }
    // Where the droplet is, counted in choices.
    val at = remember { Animatable(selectedIndex.toFloat()) }
    val pull = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val lift by animateFloatAsState(
        targetValue = if (held) 1f else 0f,
        animationSpec = if (held) spring(dampingRatio = 0.6f, stiffness = 380f)
        else spring(dampingRatio = 1f, stiffness = 700f),
        label = "switcherLift"
    )
    val glow by animateFloatAsState(if (held) 1f else 0f, label = "switcherGlow")

    LaunchedEffect(selectedIndex, held) {
        if (!held) at.animateTo(selectedIndex.toFloat(), spring(dampingRatio = 0.86f, stiffness = 260f))
    }

    val trackTint = colors.surfaceContainerHigh
    val trackLine = colors.outlineVariant.copy(alpha = 0.6f)
    val rim = Color.White.copy(alpha = if (isDark) 0.22f else 0.45f)

    // Everything is drawn in a box larger than the control by the room the lens needs.
    fun androidx.compose.ui.unit.Density.track(size: Size): Rect {
        val room = Overflow.toPx()
        return Rect(room, room, size.width - room, size.height - room)
    }

    fun androidx.compose.ui.unit.Density.drop(size: Size): Rect {
        val track = track(size)
        val inset = Inset.toPx()
        val slot = (track.width - inset * 2) / count
        val raised = lift.coerceAtLeast(0f)
        val stretch = (abs(at.velocity) / 14f).coerceAtMost(1f)
        val tall = (track.height - inset * 2) * (1f - 0.1f * stretch + 0.42f * raised)
        val width = if (round) {
            (track.height - inset * 2) * (1f + 0.3f * stretch + 0.42f * raised)
        } else {
            slot * (1f + 0.3f * stretch) + minOf(slot * 0.22f, 12.dp.toPx()) * raised
        }
        val centre = Offset(track.left + inset + slot * (at.value + 0.5f), track.center.y)
        return Rect(Offset(centre.x - width / 2f, centre.y - tall / 2f), Size(width, tall))
    }

    fun Rect.outline() = Path().apply {
        addRoundRect(RoundRect(this@outline, CornerRadius(this@outline.height / 2f)))
    }

    @Composable
    fun Choices(color: Color, semantic: Boolean) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(Overflow)
                .padding(horizontal = Inset),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(count) { index ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(
                            if (semantic) Modifier.semantics(mergeDescendants = true) {
                                contentDescription = descriptions[index]
                                this.selected = index == selectedIndex
                                role = Role.Tab
                                onClick { select(index); true }
                            } else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    item(index, color)
                }
            }
        }
    }

    Box(
        modifier = modifier
            .height(height)
            .layout { measurable, constraints ->
                val room = Overflow.roundToPx()
                val placeable = measurable.measure(constraints.offset(room * 2, room * 2))
                layout(placeable.width - room * 2, placeable.height - room * 2) {
                    placeable.place(-room, -room)
                }
            }
            .graphicsLayer {
                translationX = pull.value.x
                translationY = pull.value.y
            }
            .pointerInput(count) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val room = Overflow.toPx()
                    val left = room + Inset.toPx()
                    val slot = (size.width - left * 2) / count
                    val inTrack = down.position.x in room..(size.width - room) &&
                        down.position.y in room..(size.height - room)
                    if (!inTrack) return@awaitEachGesture

                    fun under(x: Float) = ((x - left) / slot - 0.5f).coerceIn(0f, count - 1f)
                    var x = down.position.x
                    fun follow(stiffness: Float) {
                        scope.launch {
                            at.animateTo(under(x), spring(dampingRatio = 0.8f, stiffness = stiffness))
                        }
                    }
                    glowAt = down.position
                    val hold = scope.launch {
                        delay(HoldToLiftMillis)
                        held = true
                        follow(520f)
                    }
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            x = change.position.x
                            val moved = change.position - down.position
                            if (!change.pressed) {
                                change.consume()
                                select(
                                    if (held) under(x).roundToInt()
                                    else ((x - left) / slot).toInt().coerceIn(0, count - 1)
                                )
                                break
                            }
                            if (!held) {
                                // Something else, the list scrolling, has taken the finger over.
                                if (change.isConsumed) break
                                if (moved.getDistance() <= viewConfiguration.touchSlop) continue
                                if (abs(moved.y) > abs(moved.x)) break
                                held = true
                            }
                            change.consume()
                            glowAt = change.position
                            follow(900f)
                            scope.launch {
                                pull.animateTo(
                                    Offset(rubber(moved.x, 6.dp.toPx()), rubber(moved.y, 5.dp.toPx())),
                                    spring(dampingRatio = 0.75f, stiffness = 700f)
                                )
                            }
                        }
                    } finally {
                        hold.cancel()
                        held = false
                        scope.launch {
                            pull.animateTo(Offset.Zero, spring(dampingRatio = 0.8f, stiffness = 500f))
                        }
                    }
                }
            }
    ) {
        // The capsule and its plain choices, which is also what the lens looks through.
        Box(
            modifier = Modifier
                .height(height + Overflow * 2)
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
                    clipPath(drop(size).outline(), ClipOp.Difference) { this@drawWithContent.drawContent() }
                }
        ) {
            Choices(colors.onSurfaceVariant, semantic = true)
        }
        // The droplet: flat at rest, the same blue turns into liquid glass while it is held.
        Box(
            modifier = Modifier
                .matchParentSize()
                .onGloballyPositioned { origin = it.positionOnScreen() }
                .drawBehind {
                    val drop = drop(size)
                    val glassy = lift.coerceIn(0f, 1f)
                    if (glassy < 0.99f) drawRestingPill(drop, dropColor, 1f - glassy)
                    if (glassy > 0.01f) {
                        glassLayer.alpha = glassy
                        with(renderer) {
                            drawGlass(
                                backdrop = backdrop,
                                glassLayer = glassLayer,
                                originInRoot = origin,
                                shapes = listOf(
                                    GlassShape(drop, drop.height / 2f, dropColor.copy(alpha = if (round) 0.18f else 0.45f))
                                ),
                                indicator = GlassShape(Rect.Zero, 0f, Color.Transparent),
                                mergeDistance = 1f,
                                rim = rim,
                                glow = GlassGlow(glowAt, 60.dp.toPx(), glow * if (isDark) 0.12f else 0.3f)
                            )
                        }
                    }
                }
        )
        // The choices again, as they look inside the droplet, magnified while it is a lens.
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithContent {
                    val drop = drop(size)
                    val glassy = lift.coerceIn(0f, 1f)
                    // As in the navigation: colours split towards the rim of the lens and not at
                    // its middle. Spreading each copy from the middle does exactly that.
                    fun GraphicsLayer.fringe(colour: Color) {
                        record { this@drawWithContent.drawContent() }
                        colorFilter = ColorFilter.tint(colour)
                        alpha = 0.6f * glassy
                    }
                    if (glassy > 0.01f) {
                        cyanLayer.fringe(Color(0xFF4FE3FF))
                        pinkLayer.fringe(Color(0xFFFF5FA2))
                    }
                    clipPath(drop.outline()) {
                        scale(1f + 0.22f * glassy, pivot = drop.center) {
                            // Words reach far from the middle, so they are spread by less.
                            val spread = (if (round) 0.09f else 0.03f) * glassy
                            if (glassy > 0.01f) {
                                scale(1f + spread, pivot = drop.center) { drawLayer(cyanLayer) }
                                scale(1f - spread, pivot = drop.center) { drawLayer(pinkLayer) }
                            }
                            this@drawWithContent.drawContent()
                        }
                    }
                }
        ) {
            // The lens is pale whatever filled the droplet, so what is on it darkens as it lifts.
            Choices(
                lerp(onDropColor, colors.onPrimaryContainer, lift.coerceIn(0f, 1f)),
                semantic = false
            )
        }
    }
}
