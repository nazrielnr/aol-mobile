package com.aol.moneytracker.presentation.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

/** The blur shader needs Android 13. */
internal val SupportsProgressiveBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/** How strong the blur is at the top edge. */
private val ProgressiveBlurRadius = 18.dp

/** The share of the height, from the top, that stays at full strength. */
private const val SolidFraction = 0.4f

/**
 * Draws what [backdrop] holds behind this box, blurred most at the top and sharpening to nothing at
 * the bottom edge, so content passing under a header melts away with no line where it starts.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
internal fun Modifier.progressiveBlur(backdrop: GlassBackdrop): Modifier {
    val layer = rememberGraphicsLayer()
    var position by remember { mutableStateOf(Offset.Zero) }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // One shader per pass: a blur across, then a blur down, costs far less than both at once.
    val across = remember { RuntimeShader(PROGRESSIVE_BLUR_AGSL) }
    val down = remember { RuntimeShader(PROGRESSIVE_BLUR_AGSL) }

    return this
        .onGloballyPositioned {
            coordinates = it
            position = it.positionOnScreen()
        }
        .drawWithCache {
            val radius = ProgressiveBlurRadius.toPx()
            listOf(across to Offset(1f, 0f), down to Offset(0f, 1f)).forEach { (shader, axis) ->
                shader.setFloatUniform("uSize", size.width, size.height)
                shader.setFloatUniform("uAxis", axis.x, axis.y)
                shader.setFloatUniform("uRadius", radius)
                shader.setFloatUniform("uSolid", SolidFraction)
            }
            layer.renderEffect = RenderEffect.createChainEffect(
                RenderEffect.createRuntimeShaderEffect(down, "content"),
                RenderEffect.createRuntimeShaderEffect(across, "content")
            ).asComposeRenderEffect()
            val area = IntSize(ceil(size.width).toInt(), ceil(size.height).toInt())

            onDrawBehind {
                // Voice is open: the page is dimmed behind it, so the header goes without its blur.
                val fade = 1f - GlassBudget.level
                if (fade <= 0f) return@onDrawBehind
                // Worked out between the two boxes themselves: screen positions go stale while a
                // sheet slides, and this box may first appear long after the backdrop was placed.
                val source = backdrop.coordinates
                val own = coordinates
                // Read on every path: coordinates are not state, so without this the drawing would
                // keep the old offset when the content moves.
                val moved = backdrop.position - position
                val shift = if (source?.isAttached == true && own?.isAttached == true) {
                    own.localPositionOf(source, Offset.Zero)
                } else {
                    moved
                }
                layer.record(size = area) {
                    translate(shift.x, shift.y) { drawLayer(backdrop.layer) }
                }
                layer.alpha = fade
                drawLayer(layer)
            }
        }
}

private const val PROGRESSIVE_BLUR_AGSL = """
uniform shader content;
uniform float2 uSize;
uniform float2 uAxis;
uniform float uRadius;
uniform float uSolid;

half4 main(float2 xy) {
    // The recorded page is larger than this box. Without this its edge pixels are smeared on
    // outwards, down the page and across onto the neighbouring tab.
    if (xy.x < 0.0 || xy.y < 0.0 || xy.x > uSize.x || xy.y > uSize.y) {
        return half4(0.0);
    }
    float radius = uRadius * (1.0 - smoothstep(uSolid * uSize.y, uSize.y, xy.y));
    if (radius < 0.5) {
        return content.eval(xy);
    }
    half4 sum = half4(0.0);
    float total = 0.0;
    // 17 taps, not 49: the blur is a smooth bell, so the extra samples only cost GPU time.
    for (int i = -8; i <= 8; i++) {
        float at = float(i) / 8.0;
        float weight = exp(-4.0 * at * at);
        float2 p = clamp(xy + uAxis * at * radius, float2(0.5), uSize - 0.5);
        sum += content.eval(p) * weight;
        total += weight;
    }
    return sum / total;
}
"""
