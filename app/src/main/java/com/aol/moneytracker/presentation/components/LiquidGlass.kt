package com.aol.moneytracker.presentation.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Snapshot of the content that sits behind the glass. Android has no "backdrop filter", so the
 * content is recorded into a [GraphicsLayer] and replayed (blurred and refracted) by the glass.
 */
class GlassBackdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var position by mutableStateOf(Offset.Zero)
    internal var coordinates: LayoutCoordinates? = null
}

@Composable
fun rememberGlassBackdrop(): GlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdrop(layer) }
}

/**
 * Marks a composable as the source the glass samples from. [background] fills transparent areas,
 * unless [fill] says no: it shows on screen too, so it has to step aside when something drawn
 * underneath is to be seen.
 */
fun Modifier.glassBackdrop(
    backdrop: GlassBackdrop,
    background: Color,
    fill: () -> Boolean = { true }
): Modifier =
    this
        .onGloballyPositioned {
            backdrop.coordinates = it
            backdrop.position = it.positionOnScreen()
        }
        .drawWithContent {
            backdrop.layer.record {
                if (fill()) drawRect(background)
                this@drawWithContent.drawContent()
            }
            drawLayer(backdrop.layer)
        }

/** One glass body. Bodies closer than the merge distance flow into each other. */
class GlassShape(
    val rect: Rect,
    val radius: Float,
    val tint: Color,
    // [radius] is the top left corner; the others only differ on joined buttons.
    val topRight: Float = radius,
    val bottomRight: Float = radius,
    val bottomLeft: Float = radius
)

/** Light that wells up under the finger and spreads across the glass around it. */
class GlassGlow(val center: Offset, val radius: Float, val strength: Float)

const val MaxGlassShapes = 6

/** Glass is clear with a light blur, never frosted; a list of text gets a touch more. */
val GlassBlur = 3.dp
val GlassMenuBlur = 4.dp

/**
 * The GPU is shared: while the voice panel is open, the glass behind it sits under a dark scrim and
 * is hardly seen, yet each piece would still bend and blur the whole page every frame. So while
 * this is [level] 1 the glass elsewhere is drawn as a plain body, and it flows back when voice closes.
 */
object GlassBudget {
    /** 0 is the full glass, 1 the plain body; in between the two cross-fade. */
    var level by mutableStateOf(0f)
}

/** True inside the voice panel, whose own glass is the one being looked at and stays in full. */
val LocalGlassExempt = androidx.compose.runtime.compositionLocalOf { false }

@Composable
fun rememberLiquidGlassRenderer(): LiquidGlassRenderer {
    val light = MaterialTheme.colorScheme.background.luminance() >= 0.5f
    val exempt = LocalGlassExempt.current
    return remember(light, exempt) { LiquidGlassRenderer(light, exempt) }
}

/**
 * Liquid Glass material: a clear body whose thick rim bends what lies beneath, a specular edge and a soft shadow, computed from the
 * smooth union of up to [MaxGlassShapes] rounded rectangles so they merge and split like liquid.
 * On a light theme a white edge would vanish into the white around it, so there the body is
 * milkier, bends less and is drawn round with a fine slate line.
 * Needs Android 13; older versions get a plain translucent fill.
 */
class LiquidGlassRenderer(private val light: Boolean = false, private val exempt: Boolean = false) {
    private val shader: Any? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) RuntimeShader(LIQUID_GLASS_AGSL) else null

    fun DrawScope.drawGlass(
        backdrop: GlassBackdrop,
        glassLayer: GraphicsLayer,
        originInRoot: Offset,
        shapes: List<GlassShape>,
        indicator: GlassShape,
        mergeDistance: Float,
        rim: Color,
        glow: GlassGlow,
        blur: Dp = GlassBlur,
        shadow: Boolean = true,
        // How far the first body reaches for the others, when it should hold back from them.
        firstMergeDistance: Float = mergeDistance
    ) {
        val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        // The plain body fades in over the full glass, so the change is never a jump.
        val plain = if (!modern) 1f else if (exempt) 0f else GlassBudget.level
        if (modern && plain < 1f) {
            drawLiquid(backdrop, glassLayer, originInRoot, shapes, indicator, mergeDistance, rim, glow, blur, shadow, firstMergeDistance)
        }
        if (plain > 0f) {
            (shapes + indicator).forEach {
                val outline = RoundRect(
                    rect = it.rect,
                    topLeft = CornerRadius(it.radius),
                    topRight = CornerRadius(it.topRight),
                    bottomRight = CornerRadius(it.bottomRight),
                    bottomLeft = CornerRadius(it.bottomLeft)
                )
                drawPath(
                    path = Path().apply { addRoundRect(outline) },
                    color = it.tint.copy(alpha = maxOf(it.tint.alpha, 0.94f) * plain)
                )
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun DrawScope.drawLiquid(
        backdrop: GlassBackdrop,
        glassLayer: GraphicsLayer,
        originInRoot: Offset,
        shapes: List<GlassShape>,
        indicator: GlassShape,
        mergeDistance: Float,
        rim: Color,
        glow: GlassGlow,
        frost: Dp,
        shadow: Boolean,
        firstMergeDistance: Float
    ) {
        val runtime = shader as RuntimeShader
        val rects = FloatArray(MaxGlassShapes * 4)
        val radii = FloatArray(MaxGlassShapes * 4)
        val tints = FloatArray(MaxGlassShapes * 4)
        shapes.take(MaxGlassShapes).forEachIndexed { i, shape ->
            rects[i * 4] = shape.rect.center.x
            rects[i * 4 + 1] = shape.rect.center.y
            rects[i * 4 + 2] = shape.rect.width / 2f
            rects[i * 4 + 3] = shape.rect.height / 2f
            val most = shape.rect.minDimension / 2f
            radii[i * 4] = minOf(shape.radius, most)
            radii[i * 4 + 1] = minOf(shape.topRight, most)
            radii[i * 4 + 2] = minOf(shape.bottomRight, most)
            radii[i * 4 + 3] = minOf(shape.bottomLeft, most)
            tints[i * 4] = shape.tint.red
            tints[i * 4 + 1] = shape.tint.green
            tints[i * 4 + 2] = shape.tint.blue
            tints[i * 4 + 3] = shape.tint.alpha
        }

        runtime.setFloatUniform("uSize", size.width, size.height)
        runtime.setFloatUniform("uDensity", density)
        // A canvas no larger than its body has no room for a shadow: it would show as a box.
        runtime.setFloatUniform("uShadow", if (!shadow) 0f else if (light) 0.07f else 0.11f)
        // The curved rim is as deep as the body allows; its bend is what reads as glass.
        val thickest = shapes.maxOfOrNull { it.rect.minDimension } ?: 0f
        val bevel = minOf(22.dp.toPx(), thickest * 0.36f).coerceAtLeast(1f)
        runtime.setFloatUniform("uBevel", bevel)
        runtime.setFloatUniform("uBend", bevel * if (light) 0.9f else 1.7f)
        runtime.setFloatUniform("uLight", if (light) 1f else 0f)
        runtime.setFloatUniform("uMerge", maxOf(mergeDistance, 1f))
        runtime.setFloatUniform("uFirstMerge", maxOf(firstMergeDistance, 1f))
        runtime.setFloatUniform("uRect", rects)
        runtime.setFloatUniform("uRadius", radii)
        runtime.setFloatUniform("uTint", tints)
        runtime.setFloatUniform(
            "uIndicator",
            indicator.rect.center.x,
            indicator.rect.center.y,
            indicator.rect.width / 2f,
            indicator.rect.height / 2f
        )
        runtime.setFloatUniform(
            "uIndicatorTint",
            indicator.tint.red,
            indicator.tint.green,
            indicator.tint.blue,
            indicator.tint.alpha
        )
        runtime.setFloatUniform("uGlow", glow.center.x, glow.center.y, maxOf(glow.radius, 1f), glow.strength)
        runtime.setFloatUniform("uRim", rim.red, rim.green, rim.blue, rim.alpha)

        // Uniforms are copied when the effect is created, so it is rebuilt on every draw.
        val blurRadius = frost.toPx().coerceAtLeast(0.5f)
        val blur = RenderEffect.createBlurEffect(blurRadius, blurRadius, Shader.TileMode.CLAMP)
        val lens = RenderEffect.createRuntimeShaderEffect(runtime, "content")
        glassLayer.renderEffect = RenderEffect.createChainEffect(lens, blur).asComposeRenderEffect()

        val shift = backdrop.position - originInRoot
        glassLayer.record {
            translate(shift.x, shift.y) { drawLayer(backdrop.layer) }
        }
        drawLayer(glassLayer)
    }
}

private const val LIQUID_GLASS_AGSL = """
uniform shader content;
uniform float2 uSize;
uniform float uDensity;
uniform float uMerge;
uniform float uFirstMerge;
uniform float uShadow;
uniform float uBevel;
uniform float uBend;
uniform float uLight;
uniform float4 uRect[6];
uniform float4 uRadius[6];
uniform float4 uTint[6];
uniform float4 uIndicator;
uniform float4 uIndicatorTint;
uniform float4 uRim;
uniform float4 uGlow;

// Corner radii run top left, top right, bottom right, bottom left.
float roundBox(float2 p, float4 r, float4 corners) {
    float2 side = p.x < r.x ? float2(corners.x, corners.w) : float2(corners.y, corners.z);
    float radius = p.y < r.y ? side.x : side.y;
    float2 q = abs(p - r.xy) - r.zw + radius;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
}

float melt(float d, float next, float reach) {
    float h = clamp(0.5 + 0.5 * (next - d) / reach, 0.0, 1.0);
    return mix(next, d, h) - reach * h * (1.0 - h);
}

// The first body joins last, so it can keep its own reach towards all the others.
float field(float2 p) {
    float d = 100000.0;
    for (int i = 1; i < 6; i++) {
        if (uRect[i].z > 0.5) {
            d = melt(d, roundBox(p, uRect[i], uRadius[i]), uMerge);
        }
    }
    if (uRect[0].z > 0.5) {
        d = melt(d, roundBox(p, uRect[0], uRadius[0]), uFirstMerge);
    }
    return d;
}

float4 tintAt(float2 p) {
    float4 sum = float4(0.0);
    float total = 0.0001;
    for (int i = 0; i < 6; i++) {
        if (uRect[i].z > 0.5) {
            float w = exp(-max(roundBox(p, uRect[i], uRadius[i]), 0.0) / (3.0 * uDensity));
            sum += uTint[i] * w;
            total += w;
        }
    }
    return sum / total;
}

float3 sampleAt(float2 p) {
    return float3(content.eval(clamp(p, float2(0.5), uSize - 0.5)).rgb);
}

half4 main(float2 xy) {
    float d = field(xy);
    float shadowField = field(xy - float2(0.0, 5.0 * uDensity));
    float shadow = uShadow * (1.0 - smoothstep(0.0, 11.0 * uDensity, max(shadowField, 0.0)));
    if (d > 1.0) {
        return half4(0.0, 0.0, 0.0, shadow);
    }

    float bevel = uBevel;
    float2 n = float2(0.0);
    float edge = 0.0;
    if (d > -bevel) {
        float e = 1.5;
        float2 g = float2(
            field(xy + float2(e, 0.0)) - field(xy - float2(e, 0.0)),
            field(xy + float2(0.0, e)) - field(xy - float2(0.0, e)));
        n = g / max(length(g), 0.0001);
        edge = 1.0 - clamp(-d / bevel, 0.0, 1.0);
    }

    // Refraction: the rim is a quarter circle in section, so the bend rises steeply towards the
    // very edge and drags whatever passes underneath along with it, like a bead of water.
    float2 bend = -n * (1.0 - sqrt(max(1.0 - edge * edge, 0.0))) * uBend;
    float split = mix(0.10, 0.03, uLight);
    float3 color = float3(
        sampleAt(xy + bend * (1.0 + split)).r,
        sampleAt(xy + bend).g,
        sampleAt(xy + bend * (1.0 - split)).b);

    float luma = dot(color, float3(0.2126, 0.7152, 0.0722));
    color = mix(float3(luma), color, 1.35);

    // Milk over what lies beneath, or dark text shows through and muddies the glass.
    color = mix(color, float3(1.0), 0.55 * uLight);

    float4 tint = tintAt(xy);
    color = mix(color, tint.rgb, tint.a);

    if (uIndicator.z > 0.5) {
        float ind = roundBox(xy, uIndicator, float4(min(uIndicator.z, uIndicator.w)));
        float inside = 1.0 - smoothstep(-1.0, 1.0, ind);
        color = mix(color, uIndicatorTint.rgb, inside * uIndicatorTint.a);
        float ring = inside * (1.0 - smoothstep(0.0, 1.0 * uDensity, -ind));
        float top = clamp((uIndicator.y - xy.y) / uIndicator.w, 0.0, 1.0);
        color += uRim.rgb * ring * uRim.a * (0.15 + 0.45 * top);
    }

    float reach = length(xy - uGlow.xy) / uGlow.z;
    color += float3(uGlow.w * exp(-reach * reach * 2.2));

    float light = abs(dot(n, normalize(float2(-0.55, -0.83))));
    float rim = 1.0 - smoothstep(0.0, 1.0 * uDensity, -d);
    color += uRim.rgb * uRim.a * (rim * (0.2 + 0.8 * light * light) + edge * edge * edge * 0.05);

    // A hairline of shade keeps the glass edge readable over white content.
    color *= 1.0 - 0.09 * (1.0 - smoothstep(0.0, 1.2 * uDensity, -d)) * (1.0 - light);

    float line = 1.0 - smoothstep(0.8 * uDensity, 1.6 * uDensity, -d);
    color = mix(color, float3(0.39, 0.45, 0.55), 0.42 * uLight * line);

    float cover = 1.0 - smoothstep(-1.0, 1.0, d);
    return half4(half3(clamp(color, 0.0, 1.0) * cover), cover + shadow * (1.0 - cover));
}
"""
