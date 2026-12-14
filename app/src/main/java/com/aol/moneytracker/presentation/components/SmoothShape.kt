package com.aol.moneytracker.presentation.components

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/**
 * A rectangle whose corners ease into its sides (a squircle). A plain rounded corner jumps from
 * straight to curved; this one starts bending earlier, over about half as much again as [radius].
 */
data class SmoothShape(private val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { radius.toPx() }
        // The length of side each corner takes, and how close its handles sit to the true corner.
        val p = minOf(r * 1.528f, size.minDimension / 2f)
        val k = p * 0.18f
        val w = size.width
        val h = size.height
        return Outline.Generic(
            Path().apply {
                moveTo(p, 0f)
                lineTo(w - p, 0f)
                cubicTo(w - k, 0f, w, k, w, p)
                lineTo(w, h - p)
                cubicTo(w, h - k, w - k, h, w - p, h)
                lineTo(p, h)
                cubicTo(k, h, 0f, h - k, 0f, h - p)
                lineTo(0f, p)
                cubicTo(0f, k, k, 0f, p, 0f)
                close()
            }
        )
    }
}
