package com.aol.moneytracker.presentation.components

import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/** Content that sits behind floating glass such as menus. Null where nothing was captured. */
val LocalGlassBackdrop = compositionLocalOf<GlassBackdrop?> { null }

/**
 * The whole screen, for menus: they open far beyond the strip of content that the controls of a
 * header capture for themselves.
 */
val LocalMenuBackdrop = compositionLocalOf<GlassBackdrop?> { null }

/** A press this long turns into a grab: from then on the finger pulls the control around. */
private const val HoldMillis = 220L

/** Resisted travel: follows the finger at first, then gives less and less up to [max]. */
internal fun rubber(distance: Float, max: Float): Float =
    sign(distance) * max * (1f - 1f / (abs(distance) / max * 0.55f + 1f))

/**
 * State of one liquid control: how strongly it is lit, where the finger is, and how far it has been
 * pulled out of place.
 */
internal class LiquidTouchState {
    val light = Animatable(0f)
    val pull = Animatable(Offset.Zero, Offset.VectorConverter)
    var finger by mutableStateOf(Offset.Zero)

    fun press(scope: CoroutineScope, at: Offset) {
        finger = at
        scope.launch { light.animateTo(1f, tween(90)) }
    }

    fun release(scope: CoroutineScope) {
        scope.launch {
            // A quick tap still has to light up before it fades.
            if (light.value < 0.7f) light.animateTo(1f, tween(60))
            light.animateTo(0f, tween(260))
        }
        scope.launch { pull.animateTo(Offset.Zero, spring(dampingRatio = 0.62f, stiffness = 500f)) }
    }
}

/**
 * Watches the finger ahead of the control's own click handling. Nothing is consumed until a held
 * finger actually moves, so taps and scrolling keep working; once it drags, the click is called off.
 */
internal fun Modifier.liquidGestures(
    state: LiquidTouchState,
    scope: CoroutineScope,
    pull: Boolean
): Modifier = pointerInput(state, pull) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        state.press(scope, down.position)
        try {
            val slop = viewConfiguration.touchSlop
            val endedEarly = withTimeoutOrNull(HoldMillis) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed || (change.position - down.position).getDistance() > slop) break
                }
                true
            }
            if (endedEarly == null) {
                var dragging = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val travel = change.position - down.position
                    if (pull && !dragging && travel.getDistance() > slop) dragging = true
                    if (dragging) {
                        change.consume()
                        val max = 12.dp.toPx()
                        val target = Offset(rubber(travel.x, max), rubber(travel.y, max))
                        state.finger = change.position
                        scope.launch { state.pull.snapTo(target) }
                    }
                    if (!change.pressed) break
                }
            }
        } finally {
            state.release(scope)
        }
    }
}

/** The height of every button and pill, and the width of a round one: the wallet tab's size. */
val ControlHeight = 44.dp

/** The height of every screen's top bar, leaving its buttons room above what follows. */
val HeaderHeight = 64.dp

// Buttons that sit together read as one split pill: round outside, barely rounded where they meet.
val ButtonGroupGap = 3.dp
private val JoinCorner = CornerSize(8.dp)
private val OuterCorner = CornerSize(50)
val GroupStartShape = RoundedCornerShape(OuterCorner, JoinCorner, JoinCorner, OuterCorner)
val GroupMiddleShape = RoundedCornerShape(JoinCorner)
val GroupEndShape = RoundedCornerShape(JoinCorner, OuterCorner, OuterCorner, JoinCorner)

/** The end of a group while its neighbours are still arriving: round at 0, joined at 1. */
fun joiningEndShape(joined: Float): RoundedCornerShape {
    val inner = CornerSize(lerp(ControlHeight / 2, 8.dp, joined))
    return RoundedCornerShape(inner, OuterCorner, OuterCorner, inner)
}

/**
 * How far to move what a joined button holds. A round side and a flat side put the weight of the
 * shape off its middle, so content that is measured dead centre looks pushed into the round side.
 */
fun groupNudge(shape: Shape): Dp = when (shape) {
    GroupStartShape -> 2.dp
    GroupEndShape -> (-2).dp
    else -> 0.dp
}

/**
 * Liquid Glass behaviour for any control. It keeps its size when pressed: light wells up under the
 * finger instead, and a held finger can tug it out of place, from where it springs back.
 *
 * Place it after the modifiers that size the control and before the ones that paint it.
 */
@Composable
fun Modifier.liquidTouch(
    shape: Shape,
    pull: Boolean = true,
    glass: Color = Color.Unspecified
): Modifier {
    val state = remember { LiquidTouchState() }
    val scope = rememberCoroutineScope()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val group = LocalGlassGroup.current
    val body = when {
        !glass.isSpecified -> Modifier
        group != null -> Modifier.groupMember(group, shape, glass, state)
        else -> Modifier.liquidBody(shape, glass, state)
    }
    // Measured before the pull is applied: where a grouped control rests.
    val place = if (group != null && glass.isSpecified) Modifier.groupPlace(group, state) else Modifier
    return this
        .then(place)
        .liquidGestures(state, scope, pull)
        .graphicsLayer {
            translationX = state.pull.value.x
            translationY = state.pull.value.y
        }
        .then(body)
        .drawWithContent {
            drawContent()
            val light = state.light.value
            // Grouped glass is lit by its group, so the light crosses the neck without a seam.
            if (light <= 0.001f || place != Modifier) return@drawWithContent
            val path = Path().apply {
                addOutline(shape.createOutline(size, layoutDirection, this@drawWithContent))
            }
            clipPath(path) {
                drawRect(Color.White.copy(alpha = (if (isDark) 0.05f else 0.12f) * light))
                val radius = maxOf(size.height * 1.3f, 56.dp.toPx())
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(
                            Color.White.copy(alpha = (if (isDark) 0.22f else 0.50f) * light),
                            Color.Transparent
                        ),
                        center = state.finger,
                        radius = radius
                    ),
                    radius = radius,
                    center = state.finger
                )
            }
        }
        .visibleSize()
}

/**
 * A real glass body for a control that floats over content: what passes underneath shows through and
 * bends at the rim. The control itself must then paint no background of its own, and must not be part
 * of the captured content. Without a capture there is only the plain page behind, so it is glass over that.
 */
@Composable
private fun Modifier.liquidBody(shape: Shape, tint: Color, state: LiquidTouchState): Modifier {
    val captured = LocalGlassBackdrop.current
    val flat = rememberGlassBackdrop()
    val page = MaterialTheme.colorScheme.background
    val renderer = rememberLiquidGlassRenderer()
    val layer = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val rim = Color.White.copy(alpha = if (isDark) 0.22f else 0.45f)
    return this
        .onGloballyPositioned { origin = it.positionOnScreen() }
        .drawBehind {
            val body = glassShapeOf(shape, tint)
            if (captured == null) flat.layer.record(size = size.toIntSize()) { drawRect(page) }
            with(renderer) {
                drawGlass(
                    backdrop = captured ?: flat,
                    glassLayer = layer,
                    originInRoot = if (captured == null) Offset.Zero else origin + state.pull.value,
                    shapes = listOf(body),
                    indicator = GlassShape(Rect.Zero, 0f, Color.Transparent),
                    mergeDistance = 1f,
                    rim = rim,
                    glow = GlassGlow(Offset.Zero, 1f, 0f),
                    blur = GlassBlur,
                    shadow = false
                )
            }
        }
}

/**
 * Material pads small controls out to a 48 dp touch target inside their own modifiers. Measuring
 * through this keeps the glass at the size the control was given, not at the padded one.
 */
private fun Modifier.visibleSize(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

private fun DrawScope.cornerOf(shape: Shape): Float =
    when (val outline = shape.createOutline(size, layoutDirection, this)) {
        is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
        else -> if (shape == CircleShape) size.minDimension / 2f else 0f
    }

private fun DrawScope.glassShapeOf(shape: Shape, tint: Color): GlassShape {
    val rect = Rect(Offset.Zero, size)
    val outline = shape.createOutline(size, layoutDirection, this) as? Outline.Rounded
        ?: return GlassShape(rect, cornerOf(shape), tint)
    return with(outline.roundRect) {
        GlassShape(
            rect = rect,
            radius = topLeftCornerRadius.x,
            tint = tint,
            topRight = topRightCornerRadius.x,
            bottomRight = bottomRightCornerRadius.x,
            bottomLeft = bottomLeftCornerRadius.x
        )
    }
}

private class GlassMember {
    var position by mutableStateOf(Offset.Zero)
    var size by mutableStateOf(Size.Zero)
    var corner by mutableFloatStateOf(0f)
    var tint by mutableStateOf(Color.Transparent)
}

internal class GlassGroup {
    val members = mutableStateMapOf<LiquidTouchState, Any>()
}

private val LocalGlassGroup = compositionLocalOf<GlassGroup?> { null }

@Composable
private fun Modifier.groupPlace(group: GlassGroup, state: LiquidTouchState): Modifier {
    DisposableEffect(group, state) { onDispose { group.members.remove(state) } }
    return onGloballyPositioned {
        val member = group.members.getOrPut(state) { GlassMember() } as GlassMember
        member.position = it.positionOnScreen()
        member.size = it.size.toSize()
    }
}

/** A grouped control paints no glass of its own; it only says what shape and colour it is. */
private fun Modifier.groupMember(group: GlassGroup, shape: Shape, tint: Color, state: LiquidTouchState): Modifier =
    drawBehind {
        val member = group.members[state] as GlassMember? ?: return@drawBehind
        member.corner = cornerOf(shape)
        member.tint = tint
    }

/**
 * Draws the glass of every control inside as one body. At rest each keeps its own clean outline; as
 * one is tugged they stretch a neck towards each other, like the capsule and button of the navbar.
 */
@Composable
fun LiquidGlassGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val backdrop = LocalGlassBackdrop.current
    if (backdrop == null) {
        Box(modifier) { content() }
        return
    }
    val group = remember { GlassGroup() }
    val renderer = rememberLiquidGlassRenderer()
    val layer = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val rim = Color.White.copy(alpha = if (isDark) 0.22f else 0.45f)
    Box(modifier) {
        // Wider than the group, so a tugged body is not cut off at its edge.
        Box(
            modifier = Modifier
                .matchParentSize()
                .layout { measurable, constraints ->
                    val bleed = 24.dp.roundToPx()
                    val placeable = measurable.measure(
                        Constraints.fixed(constraints.maxWidth + bleed * 2, constraints.maxHeight + bleed * 2)
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-bleed, -bleed) }
                }
                .onGloballyPositioned { origin = it.positionOnScreen() }
                .drawBehind {
                    var tugged = 0f
                    var lit = Offset.Zero
                    var light = 0f
                    val shapes = group.members.entries.map { (state, value) ->
                        val member = value as GlassMember
                        val pull = state.pull.value
                        tugged = maxOf(tugged, pull.getDistance())
                        if (state.light.value > light) {
                            light = state.light.value
                            lit = member.position - origin + pull + state.finger
                        }
                        GlassShape(Rect(member.position - origin + pull, member.size), member.corner, member.tint)
                    }.filter { it.rect.width > 0f }
                    if (shapes.isEmpty()) return@drawBehind
                    val reach = (tugged / 8.dp.toPx()).coerceIn(0f, 1f)
                    with(renderer) {
                        drawGlass(
                            backdrop = backdrop,
                            glassLayer = layer,
                            originInRoot = origin,
                            shapes = shapes,
                            indicator = GlassShape(Rect.Zero, 0f, Color.Transparent),
                            mergeDistance = 1.dp.toPx() + 39.dp.toPx() * reach,
                            rim = rim,
                            glow = GlassGlow(lit, 80.dp.toPx(), 0.18f * light),
                            blur = GlassBlur,
                            shadow = false
                        )
                    }
                }
        )
        CompositionLocalProvider(LocalGlassGroup provides group) { content() }
    }
}
