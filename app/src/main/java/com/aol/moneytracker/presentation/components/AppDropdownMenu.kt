package com.aol.moneytracker.presentation.components

import androidx.compose.ui.unit.lerp
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import android.view.WindowManager
import android.content.Context
import kotlin.math.roundToInt
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.translate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.spring
import android.os.Build
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.geometry.Rect
import android.os.SystemClock
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme

private const val TAG = "DROPDOWN_TRACE"

/**
 * Universal Reusable Global Dropdown Menu:
 * - Fluid, continuous open & close animation (scale + fade + subtle vertical slide) that can
 *   reverse smoothly mid-flight when tapped rapidly.
 * - Full 360-degree (top, bottom, left, right) multi-layer feathered RoundRect shadow with
 *   generous Popup bleed padding so no side is ever clipped and no sharp corner box ever appears.
 * - Built-in Logcat tracing ("DROPDOWN_TRACE") for trigger taps, outside dismiss, and item selection.
 */
@Composable
fun <T> AppDropdownMenu(
    items: List<T>,
    selectedItem: T,
    onItemSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    dropdownName: String = "SelectorDropdown",
    itemLabel: (T) -> String = { it.toString() },
    itemIcon: (@Composable (item: T, isSelected: Boolean) -> Unit)? = null,
    triggerLeadingIcon: (@Composable () -> Unit)? = null,
    triggerShape: Shape = CircleShape,
    triggerHeight: Dp = ControlHeight,
    triggerMinWidth: Dp = 0.dp,
    triggerStartPadding: Dp? = null,
    triggerEndPadding: Dp = 12.dp,
    triggerContentSpacing: Dp = 5.dp,
    triggerContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    triggerBorderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
    menuAlignment: Alignment = Alignment.TopEnd,
    menuWidth: Dp = 196.dp,
    glassTrigger: Boolean = false
) {
    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "arrowRotation"
    )

    val triggerFace: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(
                start = (triggerStartPadding ?: if (triggerLeadingIcon != null) 10.dp else 14.dp) +
                    groupNudge(triggerShape),
                end = triggerEndPadding - groupNudge(triggerShape)
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (triggerMinWidth > 0.dp) {
                Arrangement.SpaceBetween
            } else {
                Arrangement.spacedBy(triggerContentSpacing)
            }
        ) {
            if (triggerLeadingIcon != null) {
                triggerLeadingIcon()
            }

            Text(
                text = itemLabel(selectedItem),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (triggerHeight >= ControlHeight) 14.sp else 12.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = if (triggerMinWidth > 0.dp) {
                    Modifier.padding(end = triggerContentSpacing)
                } else {
                    Modifier
                }
            )

            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(if (triggerHeight >= ControlHeight) 18.dp else 16.dp)
                    .graphicsLayer { rotationZ = arrowRotation }
            )
        }
    }

    AppDropdownContainer(
        expanded = expanded,
        onExpandedChange = { newExpanded ->
            expanded = newExpanded
        },
        dropdownName = dropdownName,
        menuAlignment = menuAlignment,
        menuWidth = menuWidth,
        modifier = modifier,
        triggerShape = triggerShape,
        triggerTint = if (glassTrigger) triggerContainerColor.copy(alpha = 0.92f) else triggerContainerColor,
        triggerOutline = if (glassTrigger) Color.Unspecified else triggerBorderColor,
        face = triggerFace,
        trigger = { onToggle ->
            Surface(
                onClick = onToggle,
                shape = triggerShape,
                color = if (glassTrigger) Color.Transparent else triggerContainerColor,
                border = if (glassTrigger) null else BorderStroke(1.dp, triggerBorderColor),
                modifier = Modifier
                    .height(triggerHeight)
                    .then(
                        if (triggerMinWidth > 0.dp) {
                            Modifier.widthIn(min = triggerMinWidth)
                        } else {
                            Modifier
                        }
                    )
                    .liquidTouch(
                        triggerShape,
                        glass = if (glassTrigger) triggerContainerColor.copy(alpha = 0.92f) else Color.Unspecified
                    )
            ) {
                triggerFace()
            }
        }
    ) { closeDropdown ->
        items.forEach { item ->
            val isSelected = item == selectedItem

            val itemBgColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                Color.Transparent
            }

            val contentColor = if (isSelected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            }

            Surface(
                onClick = {
                    Log.d(TAG, "[$dropdownName] Item selected: '${itemLabel(item)}' -> closing")
                    closeDropdown()
                    onItemSelected(item)
                },
                shape = RoundedCornerShape(14.dp),
                color = itemBgColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp).liquidTouch(RoundedCornerShape(14.dp), pull = false)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (itemIcon != null) {
                        itemIcon(item, isSelected)
                    }
                    Text(
                        text = itemLabel(item),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 14.sp
                        ),
                        color = contentColor
                    )
                }
            }
        }
    }
}

/**
 * Global Dropdown Action Item for custom dropdowns like the Profile Menu in [GlobalTopBar].
 */
@Composable
fun AppDropdownActionItem(
    label: String,
    leadingIcon: @Composable () -> Unit,
    onClick: () -> Unit,
    isHighlighted: Boolean = false
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isHighlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            Color.Transparent
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp).liquidTouch(RoundedCornerShape(14.dp), pull = false)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            leadingIcon()
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 14.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * Global Dropdown Container used by both [AppDropdownMenu] and the Profile Dropdown in [GlobalTopBar].
 *
 * Solves:
 * 1. All-around 360° shadow (top, bottom, left, right):
 *    Draws a 14-layer feathered RoundRect shadow extending 16.dp above the top edge, 18.dp on left/right,
 *    and 20.dp below the bottom edge inside a 26.dp top / 28.dp horizontal / 32.dp bottom padded Popup.
 * 2. Smooth open AND close animation without offscreen hardware layer artifacts:
 *    Animates a continuous [Animatable] `progress` (0f <-> 1f) that modulates shadow alpha directly
 *    in Canvas (no offscreen layer clipping box!) and smoothly animates scale + fade + slide on both open and close.
 * 3. Instant rapid-tap response:
 *    Sets `PopupProperties(focusable = expanded)` so the moment `expanded` becomes `false`, the closing
 *    Popup stops intercepting touches, allowing immediate re-opening and mid-flight animation reversal.
 */
@Composable
fun AppDropdownContainer(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    dropdownName: String,
    modifier: Modifier = Modifier,
    triggerShape: Shape = CircleShape,
    menuAlignment: Alignment = Alignment.TopStart,
    menuWidth: Dp = 240.dp,
    triggerTint: Color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
    triggerOutline: Color = Color.Unspecified,
    face: @Composable () -> Unit = {},
    trigger: @Composable (onToggle: () -> Unit) -> Unit,
    content: @Composable ColumnScope.(closeDropdown: () -> Unit) -> Unit
) {
    val density = LocalDensity.current
    val shadowPadHorizontal = 28.dp
    val shadowPadTop = 26.dp
    val shadowPadBottom = 32.dp

    val backdrop = LocalMenuBackdrop.current ?: LocalGlassBackdrop.current
    // A glass trigger samples what lies behind it, without itself. While the body still sits on
    // the trigger it samples the same, or it would bend the trigger's own words and outline.
    val restBackdrop = if (triggerOutline == Color.Unspecified) LocalGlassBackdrop.current ?: backdrop else backdrop
    var lastDismissUptimeMs by remember { mutableLongStateOf(0L) }
    var tapCount by remember { mutableIntStateOf(0) }
    // What was last asked for. Two quick taps can both land before [expanded] is recomposed.
    val asked = remember { booleanArrayOf(expanded) }
    SideEffect { asked[0] = expanded }
    var openedUptimeMs by remember { mutableLongStateOf(0L) }
    val changeExpanded by rememberUpdatedState(onExpandedChange)
    val setExpanded: (Boolean) -> Unit = remember {
        { next: Boolean ->
            asked[0] = next
            if (next) openedUptimeMs = SystemClock.uptimeMillis()
            changeExpanded(next)
        }
    }

    // 0 is the trigger, 1 the open card: the one grows out of the other and can reverse mid-flight.
    val progressAnim = remember { Animatable(0f) }
    var isPopupMounted by remember { mutableStateOf(false) }
    // The trigger's bounds in the popup's own coordinates, where the card starts from.
    var triggerRect by remember { mutableStateOf(Rect.Zero) }
    // Which way the card grows from the trigger: 1 down, -1 up.
    var opensToward by remember { mutableStateOf(1f) }
    // How far the trigger is knocked off its place, in pixels. The card starts from the same spot,
    // so the two stay one body while it moves.
    val nudge = remember { Animatable(0f) }
    val positionProvider = remember(menuAlignment, density) {
        with(density) {
            MorphPositionProvider(
                alignment = menuAlignment,
                padSide = shadowPadHorizontal.roundToPx(),
                padTop = shadowPadTop.roundToPx(),
                padBottom = shadowPadBottom.roundToPx(),
                margin = 8.dp.roundToPx(),
                onPlaced = { rect, direction ->
                    triggerRect = rect
                    opensToward = direction
                }
            )
        }
    }

    var isPopupDrawing by remember { mutableStateOf(false) }

    if (expanded && !isPopupMounted) {
        isPopupMounted = true
    }

    LaunchedEffect(expanded) {
        if (expanded) {
            isPopupMounted = true
            Log.d(
                TAG,
                "[$dropdownName] Animating OPEN from progress=${"%.2f".format(progressAnim.value)} -> 1.0"
            )
            launch {
                // The popup has to be placed before the direction is known.
                withFrameNanos { }
                nudge.animateTo(0f, NudgeSpring, initialVelocity = opensToward * with(density) { NudgeSpeed.toPx() })
            }
            // Lands a little past its size, then settles, like a drop of water.
            progressAnim.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 320f, visibilityThreshold = 0.001f))
        } else if (isPopupMounted) {
            Log.d(
                TAG,
                "[$dropdownName] Animating CLOSE from progress=${"%.2f".format(progressAnim.value)} -> 0.0"
            )
            // The card flows back with some weight: as it arrives the trigger gives way a little
            // past its place and eases back.
            launch {
                snapshotFlow { progressAnim.value }.first { it <= 0.3f }
                nudge.animateTo(0f, NudgeSpring, initialVelocity = -opensToward * with(density) { NudgeSpeed.toPx() })
            }
            progressAnim.animateTo(0f, spring(dampingRatio = 1f, stiffness = 420f, visibilityThreshold = 0.002f))
            isPopupMounted = false
            isPopupDrawing = false
            Log.d(TAG, "[$dropdownName] Popup UNMOUNTED after smooth close")
        }
    }

    Box(modifier = modifier) {
        // The trigger is what turns into the card, so the two swap places while they have the same
        // shape and look.
        Box(
            modifier = Modifier.graphicsLayer {
                // Leaves a moment after the card arrives, so no frame shows neither.
                alpha = if (isPopupDrawing && progressAnim.value >= Handoff * 1.15f) 0f else 1f
                translationY = nudge.value
            }
        ) {
            trigger {
                val now = SystemClock.uptimeMillis()
                val sinceDismiss = now - lastDismissUptimeMs
                tapCount++
                // Guard against same-gesture ACTION_DOWN (onDismissRequest) + ACTION_UP (onClick) double-fire
                if (!asked[0] && sinceDismiss in 0L..75L) {
                    Log.d(
                        TAG,
                        "[$dropdownName] Trigger onClick #$tapCount IGNORED (just closed by onDismissRequest ${sinceDismiss}ms ago)"
                    )
                } else {
                    val nextState = !asked[0]
                    Log.d(
                        TAG,
                        "[$dropdownName] Trigger onClick #$tapCount: expanded $expanded -> $nextState (sinceDismiss=${sinceDismiss}ms)"
                    )
                    setExpanded(nextState)
                }
            }
        }

        if (isPopupMounted) {
            Popup(
                popupPositionProvider = positionProvider,
                onDismissRequest = onDismiss@{
                    // A closing card still hears touches around it. Counting one as a dismissal
                    // would throw away the tap that is reopening the menu.
                    if (!asked[0]) return@onDismiss
                    lastDismissUptimeMs = SystemClock.uptimeMillis()
                    Log.d(
                        TAG,
                        "[$dropdownName] onDismissRequest -> closing (uptime=$lastDismissUptimeMs)"
                    )
                    setExpanded(false)
                },
                properties = PopupProperties(
                    // Only focusable while expanded == true so a closing popup NEVER blocks rapid re-open taps
                    focusable = expanded,
                    clippingEnabled = false
                )
            ) {
                val isDark = MoneyTrackerTheme.colors.isDark
                val cornerRadiusDp = 22.dp
                val containerColor = if (isDark) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                }

                // A closing card is only for show: its window lets every touch through, so the
                // trigger beneath can be tapped again straight away.
                PopupTouchable(expanded)

                var popupOrigin by remember { mutableStateOf(Offset.Zero) }
                val renderer = rememberLiquidGlassRenderer()
                val glassLayer = rememberGraphicsLayer()
                val rim = Color.White.copy(alpha = if (isDark) 0.22f else 0.5f)

                Box(
                    modifier = Modifier
                        .graphicsLayer { alpha = if (progressAnim.value >= Handoff * 0.85f) 1f else 0f }
                        // The rows take taps only from a card that has opened. Until then, and for
                        // a moment on the trigger's own place, a tap is the trigger being tapped
                        // again: it turns the card round instead of picking the first row.
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val onTrigger = triggerRect.contains(down.position)
                                val justOpened = SystemClock.uptimeMillis() - openedUptimeMs < RepeatTapMillis
                                if (asked[0] && progressAnim.value >= RowsReady && !(onTrigger && justOpened)) {
                                    return@awaitEachGesture
                                }
                                down.consume()
                                do {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    event.changes.forEach { it.consume() }
                                } while (event.changes.any { it.pressed })
                                if (onTrigger) setExpanded(!asked[0])
                            }
                        }
                        .onGloballyPositioned {
                            popupOrigin = it.positionOnScreen()
                            isPopupDrawing = true
                        }
                        .drawBehind {
                            val progress = progressAnim.value
                            val card = Rect(
                                shadowPadHorizontal.toPx(),
                                shadowPadTop.toPx(),
                                size.width - shadowPadHorizontal.toPx(),
                                size.height - shadowPadBottom.toPx()
                            )
                            val body = morph(triggerRect.translate(Offset(0f, nudge.value)), card, progress, cornerRadiusDp.toPx(), cornersOf(triggerShape, triggerRect.size, layoutDirection))
                            val radius = body.topLeftCornerRadius.x
                            val outline = Path().apply { addRoundRect(body) }
                            val rect = Rect(body.left, body.top, body.right, body.bottom)

                            // Soft all-around shadow that follows the growing body.
                            val shadow = (if (isDark) 0.22f else 0.065f) * ((progress - Handoff) / (1f - Handoff)).coerceIn(0f, 1f)
                            val open = progress.coerceIn(0f, 1f)
                            val tint = lerpColor(triggerTint, containerColor.copy(alpha = 0.92f), open)
                            if (shadow > 0.001f) {
                                val layers = 12
                                for (i in layers downTo 1) {
                                    val fraction = i.toFloat() / layers.toFloat()
                                    val spread = fraction * 12.dp.toPx()
                                    val falloff = 1f - fraction * 0.85f
                                    drawRoundRect(
                                        color = Color.Black.copy(alpha = shadow * falloff * falloff / 4.2f),
                                        topLeft = Offset(rect.left - spread, rect.top - spread + fraction * 1.5.dp.toPx()),
                                        size = Size(rect.width + spread * 2f, rect.height + spread * 2f),
                                        cornerRadius = CornerRadius(radius + spread, radius + spread)
                                    )
                                }
                            }

                            if (backdrop == null) {
                                drawPath(outline, tint.copy(alpha = maxOf(tint.alpha, 0.94f)))
                            } else {
                                with(renderer) {
                                    drawGlass(
                                        backdrop = if (progress < LeftTrigger) restBackdrop ?: backdrop else backdrop,
                                        glassLayer = glassLayer,
                                        originInRoot = popupOrigin,
                                        shapes = listOf(
                                            GlassShape(
                                                rect = rect,
                                                radius = radius,
                                                tint = tint,
                                                topRight = body.topRightCornerRadius.x,
                                                bottomRight = body.bottomRightCornerRadius.x,
                                                bottomLeft = body.bottomLeftCornerRadius.x
                                            )
                                        ),
                                        indicator = GlassShape(Rect.Zero, 0f, Color.Transparent),
                                        mergeDistance = 1f,
                                        // Starts as the trigger's own outline and becomes the card's rim.
                                        rim = if (triggerOutline == Color.Unspecified) rim
                                        else lerpColor(triggerOutline, rim, open),
                                        glow = GlassGlow(Offset.Zero, 1f, 0f),
                                        blur = lerp(GlassBlur, GlassMenuBlur, progress.coerceIn(0f, 1f))
                                    )
                                }
                            }
                        }
                        .padding(
                            start = shadowPadHorizontal,
                            end = shadowPadHorizontal,
                            top = shadowPadTop,
                            bottom = shadowPadBottom
                        )
                ) {
                    // The trigger's words and icons ride the body and melt into the list.
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                val progress = progressAnim.value
                                // Sharp and solid until the body leaves the trigger's shape.
                                val gone = ((progress - Handoff) / (0.6f - Handoff)).coerceIn(0f, 1f)
                                alpha = 1f - gone
                                val blur = gone * 6.dp.toPx()
                                renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blur > 0.5f) {
                                    BlurEffect(blur, blur, TileMode.Decal)
                                } else {
                                    null
                                }
                            }

                    ) {
                        Box(
                            modifier = Modifier.layout { measurable, constraints ->
                                // This box is the card itself, inside the popup's shadow padding.
                                val card = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
                                val from = triggerRect.translate(Offset(-shadowPadHorizontal.toPx(), nudge.value - shadowPadTop.toPx()))
                                val body = morph(from, Rect(Offset.Zero, card), progressAnim.value, cornerRadiusDp.toPx(), cornersOf(triggerShape, from.size, layoutDirection))
                                val placeable = measurable.measure(
                                    Constraints.fixed(from.width.roundToInt(), from.height.roundToInt())
                                )
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    placeable.place(
                                        (body.left + body.width / 2f - placeable.width / 2f).roundToInt(),
                                        (body.top + body.height / 2f - placeable.height / 2f).roundToInt()
                                    )
                                }
                            },
                            propagateMinConstraints = true
                        ) {
                            face()
                        }
                    }
                    Column(
                        modifier = Modifier
                            .width(menuWidth)
                            .drawWithContent {
                                // Contents are revealed by the body's edge and zoom out of the trigger.
                                val progress = progressAnim.value
                                val origin = Offset(shadowPadHorizontal.toPx(), shadowPadTop.toPx())
                                val card = Rect(origin, size)
                                val body = morph(triggerRect.translate(Offset(0f, nudge.value)), card, progress, cornerRadiusDp.toPx(), cornersOf(triggerShape, triggerRect.size, layoutDirection))
                                    .translate(-origin)
                                // Laid onto the body, so the words travel and grow with it.
                                val zoom = body.width / size.width
                                clipPath(Path().apply { addRoundRect(body) }) {
                                    translate(body.left, body.top) {
                                        scale(zoom, pivot = Offset.Zero) {
                                            this@drawWithContent.drawContent()
                                        }
                                    }
                                }
                            }
                            .graphicsLayer {
                                val progress = progressAnim.value
                                alpha = ((progress - 0.12f) / 0.7f).coerceIn(0f, 1f)
                                val blur = (1f - progress).coerceIn(0f, 1f) * 12.dp.toPx()
                                renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blur > 0.5f) {
                                    BlurEffect(blur, blur, TileMode.Decal)
                                } else {
                                    null
                                }
                            }
                            // A long list scrolls instead of running under the bottom bar.
                            .heightIn(max = 340.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        content {
                            Log.d(TAG, "[$dropdownName] Closed by menu action")
                            setExpanded(false)
                        }
                    }
                }
            }
        }
    }
}

/** Sets whether the popup's window takes touches at all. */
@Composable
private fun PopupTouchable(touchable: Boolean) {
    val view = LocalView.current
    LaunchedEffect(view, touchable) {
        val root = view.rootView
        val params = root.layoutParams as? WindowManager.LayoutParams ?: return@LaunchedEffect
        if (!root.isAttachedToWindow) return@LaunchedEffect
        params.flags = if (touchable) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        (root.context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
            .updateViewLayout(root, params)
    }
}

/** How far open the card must be before its rows take taps. */
private const val RowsReady = 0.85f

/** A second tap on the trigger's place this soon after opening is meant for the trigger. */
private const val RepeatTapMillis = 400L

/** The first and last slice of the motion, when the body still has the trigger's exact shape. */
private const val Handoff = 0.12f

/** Past this the body has clearly left the trigger and samples everything under the card. */
private const val LeftTrigger = 0.35f

/** The give of the trigger when the card leaves it or lands on it: about 3dp, with no bounce. */
private val NudgeSpeed = 130.dp
private val NudgeSpring = spring<Float>(dampingRatio = 1f, stiffness = 260f, visibilityThreshold = 0.2f)

/** How much of the travel next to the trigger is spent getting up to speed or braking. */
private const val EaseIn = 0.3f

/**
 * The body between the trigger (0) and the open card (1). It stays round as a bubble while small and
 * only squares off its corners as it lands; a progress past 1 overshoots, which reads as a wobble.
 */
private fun morph(
    from: Rect,
    to: Rect,
    rawProgress: Float,
    cardRadius: Float,
    fromCorners: RoundRect
): RoundRect {
    // Holds the trigger's exact shape through the handoff, so nothing is seen twice.
    val linear = ((rawProgress - Handoff) / (1f - Handoff)).coerceAtLeast(0f)
    // Eases into the trigger's shape, so a closing body brakes instead of stopping dead.
    val progress = if (linear < EaseIn) {
        val t = linear / EaseIn
        EaseIn * t * t * (2f - t)
    } else {
        linear
    }
    fun mix(a: Float, b: Float) = a + (b - a) * progress
    val left = mix(from.left, to.left)
    val top = mix(from.top, to.top)
    val right = mix(from.right, to.right)
    val bottom = mix(from.bottom, to.bottom)
    val round = minOf(right - left, bottom - top) / 2f
    val settle = ((progress - 0.45f) / 0.55f).coerceIn(0f, 1f)
    // A trigger joined to its neighbour has tighter corners; they swell as the body leaves it.
    val swell = (progress / 0.3f).coerceIn(0f, 1f)
    fun corner(own: CornerRadius): CornerRadius {
        val bubble = own.x + (round - own.x) * swell
        return CornerRadius((bubble + (cardRadius - bubble) * settle).coerceAtLeast(0f))
    }
    return RoundRect(
        rect = Rect(left, top, right, bottom),
        topLeft = corner(fromCorners.topLeftCornerRadius),
        topRight = corner(fromCorners.topRightCornerRadius),
        bottomRight = corner(fromCorners.bottomRightCornerRadius),
        bottomLeft = corner(fromCorners.bottomLeftCornerRadius)
    )
}

private fun Density.cornersOf(shape: Shape, size: Size, direction: LayoutDirection): RoundRect =
    (shape.createOutline(size, direction, this) as? Outline.Rounded)?.roundRect
        ?: RoundRect(Rect(Offset.Zero, size), CornerRadius(size.minDimension / 2f))

/** Lays the card over its trigger, keeping it on screen, and reports where the trigger ended up. */
private class MorphPositionProvider(
    private val alignment: Alignment,
    private val padSide: Int,
    private val padTop: Int,
    private val padBottom: Int,
    private val margin: Int,
    private val onPlaced: (Rect, Float) -> Unit
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val width = popupContentSize.width - padSide * 2
        val height = popupContentSize.height - padTop - padBottom
        val left = when (alignment) {
            Alignment.TopStart, Alignment.CenterStart, Alignment.BottomStart -> anchorBounds.left
            Alignment.TopEnd, Alignment.CenterEnd, Alignment.BottomEnd -> anchorBounds.right - width
            else -> anchorBounds.center.x - width / 2
        }.coerceIn(margin, maxOf(margin, windowSize.width - width - margin))
        val top = minOf(anchorBounds.top, windowSize.height - height - margin).coerceAtLeast(margin)
        val offset = IntOffset(left - padSide, top - padTop)
        onPlaced(
            Rect(
                (anchorBounds.left - offset.x).toFloat(),
                (anchorBounds.top - offset.y).toFloat(),
                (anchorBounds.right - offset.x).toFloat(),
                (anchorBounds.bottom - offset.y).toFloat()
            ),
            if (top + height / 2 >= anchorBounds.center.y) 1f else -1f
        )
        return offset
    }
}
