package com.aol.moneytracker.presentation.components

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toIntSize

class LiquidButton(
    val label: String,
    val icon: ImageVector?,
    val containerColor: Color,
    val contentColor: Color,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    /** The main action keeps its colour nearly solid, so it stands out from the clear glass. */
    val prominent: Boolean = false
)

/**
 * Material 3 Expressive button group made of liquid. Pressing lights a button up without resizing it;
 * a held button can be tugged around, flowing into its neighbour when pulled close, and springs back.
 */
@Composable
fun LiquidButtonRow(
    buttons: List<LiquidButton>,
    surfaceColor: Color,
    modifier: Modifier = Modifier,
    buttonHeight: Dp = ControlHeight,
    gap: Dp = 12.dp
) {
    val renderer = rememberLiquidGlassRenderer()
    // Over content that was captured the buttons are clear glass; otherwise the surface is flat.
    val captured = LocalGlassBackdrop.current
    val flat = rememberGlassBackdrop()
    val backdrop = captured ?: flat
    var origin by remember { mutableStateOf(Offset.Zero) }
    val glassLayer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val states = remember(buttons.size) { List(buttons.size) { LiquidTouchState() } }
    val current by rememberUpdatedState(buttons)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val rim = Color.White.copy(alpha = if (isDark) 0.22f else 0.45f)
    val disabledBody = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f)
    val disabledContent = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)

    val sideRoom = 4.dp
    val topRoom = 8.dp
    // The canvas reaches past the row so a pulled button is not cut off.
    val bleed = 16.dp

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(buttonHeight + topRoom * 2)
    ) {
        val width = (maxWidth - sideRoom * 2 - gap * (buttons.size - 1)) / buttons.size

        Box(
            modifier = Modifier
                .layout { measurable, constraints ->
                    val extra = bleed.roundToPx()
                    val w = constraints.maxWidth
                    val h = (buttonHeight + topRoom * 2).roundToPx()
                    val placeable = measurable.measure(Constraints.fixed(w + extra * 2, h + extra * 2))
                    layout(w, h) { placeable.place(-extra, -extra) }
                }
                .onGloballyPositioned { origin = it.positionOnScreen() }
                .drawBehind {
                    val extra = bleed.toPx()
                    // The sheet behind is a flat colour, so that is all the glass has to sample.
                    if (captured == null) flat.layer.record(size = size.toIntSize()) { drawRect(surfaceColor) }
                    var strongest = 0f
                    var lit = Offset.Zero
                    val shapes = current.mapIndexed { index, button ->
                        val state = states.getOrNull(index)
                        val light = state?.light?.value ?: 0f
                        val pulled = state?.pull?.value ?: Offset.Zero
                        val left = (sideRoom + (width + gap) * index).toPx()
                        val rect = Rect(
                            Offset(left + extra, topRoom.toPx() + extra) + pulled,
                            Size(width.toPx(), buttonHeight.toPx())
                        )
                        if (light > strongest) {
                            strongest = light
                            lit = rect.topLeft + (state?.finger ?: Offset.Zero)
                        }
                        val body = when {
                            !button.enabled -> disabledBody
                            button.prominent -> button.containerColor.copy(alpha = 0.88f)
                            captured == null -> button.containerColor
                            else -> button.containerColor.copy(alpha = 0.55f)
                        }
                        val tint = lerp(body, Color.White.copy(alpha = body.alpha), 0.10f * light)
                        GlassShape(rect, rect.height / 2f, tint)
                    }
                    with(renderer) {
                        drawGlass(
                            backdrop = backdrop,
                            glassLayer = glassLayer,
                            originInRoot = if (captured == null) Offset.Zero else origin,
                            shapes = shapes,
                            indicator = GlassShape(Rect.Zero, 0f, Color.Transparent),
                            mergeDistance = 16.dp.toPx(),
                            rim = rim,
                            glow = GlassGlow(lit, 80.dp.toPx(), 0.18f * strongest),
                            blur = GlassBlur
                        )
                    }
                }
        )

        buttons.forEachIndexed { index, button ->
            val left = sideRoom + (width + gap) * index
            Box(
                modifier = Modifier
                    .offset(x = left, y = topRoom)
                    .size(width, buttonHeight)
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        if (!button.enabled) disabled()
                        onClick { current[index].let { if (it.enabled) it.onClick() }; true }
                    }
                    .liquidGestures(states[index], scope, pull = true)
                    .pointerInput(index) {
                        awaitEachGesture {
                            awaitFirstDown()
                            val up = waitForUpOrCancellation()
                            if (up != null) {
                                up.consume()
                                current[index].let { if (it.enabled) it.onClick() }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.graphicsLayer {
                        translationX = states[index].pull.value.x
                        translationY = states[index].pull.value.y
                    },
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val content = if (button.enabled) button.contentColor else disabledContent
                    if (button.icon != null) {
                        Icon(
                            imageVector = button.icon,
                            contentDescription = null,
                            tint = content,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Text(
                        text = button.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        ),
                        color = content,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
