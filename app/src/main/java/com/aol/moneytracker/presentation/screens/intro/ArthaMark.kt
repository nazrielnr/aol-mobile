package com.aol.moneytracker.presentation.screens.intro

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

/** The brand colours, from the blue of the app to the green of money coming in. */
val ArthaBlue = Color(0xFF3B5BFF)
val ArthaSky = Color(0xFF0EA5E9)
val ArthaGreen = Color(0xFF10B981)

fun arthaGradient(start: Offset = Offset.Zero, end: Offset = Offset.Infinite) =
    Brush.linearGradient(listOf(ArthaBlue, ArthaSky, ArthaGreen), start, end)

/**
 * Draws the mark, a rising "A" over a coin, the same drawing as the launcher icon. It is laid out
 * on a 100 grid whose top left is [origin], [unit] pixels to a step.
 */
fun DrawScope.drawArthaMark(
    origin: Offset,
    unit: Float,
    brush: Brush,
    alpha: Float = 1f,
    blendMode: BlendMode = BlendMode.SrcOver
) {
    fun at(x: Float, y: Float) = Offset(origin.x + x * unit, origin.y + y * unit)
    val legs = Path().apply {
        at(18f, 86f).let { moveTo(it.x, it.y) }
        at(50f, 14f).let { lineTo(it.x, it.y) }
        at(82f, 86f).let { lineTo(it.x, it.y) }
    }
    drawPath(
        legs,
        brush,
        alpha = alpha,
        style = Stroke(17f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round),
        blendMode = blendMode
    )
    drawCircle(brush, radius = 8f * unit, center = at(50f, 68f), alpha = alpha, blendMode = blendMode)
}

/**
 * The outline the mark fills: its legs with the space between them closed, a rounded triangle.
 * Solid all through, so the middle of it can be zoomed into.
 */
fun DrawScope.drawArthaHull(origin: Offset, unit: Float, brush: Brush, blendMode: BlendMode = BlendMode.SrcOver) {
    fun at(x: Float, y: Float) = Offset(origin.x + x * unit, origin.y + y * unit)
    val hull = Path().apply {
        at(18f, 86f).let { moveTo(it.x, it.y) }
        at(50f, 14f).let { lineTo(it.x, it.y) }
        at(82f, 86f).let { lineTo(it.x, it.y) }
        close()
    }
    drawPath(hull, brush, blendMode = blendMode)
    drawPath(
        hull,
        brush,
        style = Stroke(17f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round),
        blendMode = blendMode
    )
}

@Composable
fun ArthaMark(modifier: Modifier = Modifier, brush: Brush? = null) {
    Canvas(modifier = modifier) {
        val unit = size.minDimension / 100f
        val origin = Offset((size.width - 100f * unit) / 2f, (size.height - 100f * unit) / 2f)
        drawArthaMark(
            origin,
            unit,
            brush ?: arthaGradient(origin + Offset(10f, 10f) * unit, origin + Offset(90f, 90f) * unit)
        )
    }
}
