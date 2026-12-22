package com.aol.moneytracker.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme

/**
 * The edge of the app's liquid glass without its lens, so it costs the GPU a few strokes. It copies
 * what the navbar and the add buttons draw: a one dp white rim of the same strength (0.22 on dark,
 * 0.45 on light) that is dimmest across the top and bottom and brightest at the top left and bottom
 * right where the light lands, and on a light theme the same fine slate line just inside it.
 */
@Composable
fun Modifier.glassEdge(shape: Shape): Modifier {
    val dark = MoneyTrackerTheme.colors.isDark
    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val line = 1.dp.toPx()
        // The rim colour of the navbar glass.
        val rimAlpha = if (dark) 0.22f else 0.45f
        val fill = if (dark) {
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.035f)))
        } else {
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.62f), Color.White.copy(alpha = 0.28f)))
        }
        // The glass shader lights a rim by 0.2 + 0.8 * l², l being how squarely the edge faces the light
        // at the top left. Edges that face away from it keep the 0.2 floor and the others reach 1.
        val base = Color.White.copy(alpha = rimAlpha * 0.5f)
        val lit = Brush.linearGradient(
            0f to Color.White.copy(alpha = rimAlpha * 0.5f),
            0.38f to Color.Transparent,
            0.62f to Color.Transparent,
            1f to Color.White.copy(alpha = rimAlpha * 0.5f),
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        )
        val slate = Color(0xFF64748B).copy(alpha = 0.34f)
        val shade = Color.Black.copy(alpha = 0.16f)
        onDrawBehind {
            drawOutline(outline, fill)
            when (outline) {
                is Outline.Rounded -> {
                    val r = outline.roundRect
                    // Each corner keeps its own radius, so a bubble with one tight corner stays one.
                    fun ring(inset: Float, width: Float, brush: Brush?, color: Color?) {
                        fun c(v: CornerRadius) = CornerRadius((v.x - inset).coerceAtLeast(0f), (v.y - inset).coerceAtLeast(0f))
                        val inner = Outline.Rounded(
                            androidx.compose.ui.geometry.RoundRect(
                                r.left + inset, r.top + inset, r.right - inset, r.bottom - inset,
                                c(r.topLeftCornerRadius), c(r.topRightCornerRadius),
                                c(r.bottomRightCornerRadius), c(r.bottomLeftCornerRadius)
                            )
                        )
                        if (brush != null) drawOutline(inner, brush, style = Stroke(width))
                        else if (color != null) drawOutline(inner, color, style = Stroke(width))
                    }
                    // The glass shader also darkens the inner hairline where the edge faces away from the light.
                    if (dark) ring(line * 1.25f, line * 0.9f, null, shade) else ring(line * 1.2f, line * 0.9f, null, slate)
                    ring(line / 2f, line, null, base)
                    ring(line / 2f, line, lit, null)
                }
                else -> {
                    drawOutline(outline, base, style = Stroke(line))
                    drawOutline(outline, lit, style = Stroke(line))
                }
            }
        }
    }
}
