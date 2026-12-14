package com.aol.moneytracker.presentation.screens.intro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.aol.moneytracker.R
import com.aol.moneytracker.presentation.theme.Motion
import com.aol.moneytracker.presentation.theme.Motion.easeInOut
import com.aol.moneytracker.presentation.theme.Motion.phase
import kotlinx.coroutines.delay
import kotlin.math.ln
import kotlin.math.roundToInt

// The opening, in milliseconds. The mark is already there, as the system splash showed it; each part
// after that hands its speed on to the next, so it never stops dead and starts again:
//    0 –        the mark, plain, where the system splash left it, and at once a glow blooms behind it
//  300          the glow has opened: the app behind is built now (see SplashOverlay's onBuildApp)
//  420 –  700   both draw back, gathering speed and then easing to rest, and the mark takes its colours
//  700 –        from rest it grows, faster each frame, until it covers the screen; on the way it
//               becomes a window onto the app, which is pulled forward and settles into place.
private const val GLOW_START = 0f
private const val BACK_START = 420f
private const val BACK_END = 700f
private const val BUILD_AT = 300f
private const val ZOOM_START = BACK_END

/** Each frame of the zoom ends up 1.37 times the last, as in Luma's: e^(k·ms). */
private val ZOOM_RATE = ln(1.37f) / 16.67f
/** The zoom gathers that pace over this long, from rest. */
private const val ZOOM_RAMP = 150f

/** The size the mark draws back to, against its full size. */
private const val SMALL = 0.42f

/** From here the mark is a window, not a shape: by then it is about as wide as the screen. */
private val WINDOW_AT = ZOOM_START + Motion.compoundMillis(12f, ZOOM_RATE, ZOOM_RAMP)

/** After this the app takes touches again, while it finishes settling. */
private val TOUCHABLE_AT = WINDOW_AT + 120f
val SPLASH_MILLIS = WINDOW_AT + 800f

/**
 * The app behind: held a little back until the window opens, then pulled forward with the zoom's
 * speed, a touch past where it belongs, and let settle.
 */
fun splashLift(millis: Float): Float =
    if (millis < WINDOW_AT) 0.92f
    else Motion.springAt(
        millis - WINDOW_AT,
        from = 0.92f,
        to = 1f,
        dampingRatio = 0.7f,
        stiffness = 120f,
        velocity = 1.1f
    )

/**
 * Plays the opening over the app. [clock] is the time into it, in milliseconds, kept by the caller
 * so the app behind can move in step.
 */
@Composable
fun SplashOverlay(
    darkTheme: Boolean,
    systemSplashGone: Boolean,
    clock: MutableFloatState,
    // Called once the glow has opened and hardly moves: the moment to build the app, which holds up
    // a frame or two, where a still screen hides it.
    onBuildApp: () -> Unit,
    onFinished: () -> Unit
) {
    val build by rememberUpdatedState(onBuildApp)
    // Not before the system's own splash has gone, or the glow blooms unseen under it. Where
    // the system shows none (a warm start), it never says so, hence the time limit.
    var waited by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(700)
        waited = true
    }
    LaunchedEffect(systemSplashGone || waited) {
        if (!systemSplashGone && !waited) return@LaunchedEffect
        // Frame by frame, never more than a frame and a half at once: on a busy start the opening
        // slows a little instead of skipping parts of itself.
        var last = withFrameNanos { it }
        var asked = false
        while (clock.floatValue < SPLASH_MILLIS) {
            val now = withFrameNanos { it }
            clock.floatValue = (clock.floatValue + ((now - last) / 1_000_000f).coerceAtMost(25f))
                .coerceAtMost(SPLASH_MILLIS)
            if (!asked && clock.floatValue >= BUILD_AT) {
                asked = true
                build()
            }
            last = now
        }
        onFinished()
    }

    val background = colorResource(
        if (darkTheme) R.color.window_background_dark else R.color.window_background_light
    )
    // The mark before it takes its colours: light on dark, ink on light.
    val plain = if (darkTheme) Color.White else Color(0xFF111827)
    val glow: ImageBitmap = ImageBitmap.imageResource(R.drawable.splash_glow)

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            // Its own layer, so the window can be cut through it to the app below.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (clock.floatValue < TOUCHABLE_AT) down.consume()
                }
            }
    ) {
        val t = clock.floatValue
        // By now the window is far wider than the screen: nothing of the cover is left to draw.
        if (t >= WINDOW_AT + 300f) return@Canvas
        val full = 72.dp.toPx() / 100f
        val back = easeInOut(phase(t, BACK_START, BACK_END))

        // One scale from first frame to last, each part leaving off at the speed the next begins.
        // Full size at first: the size the system splash drew it at (see splash_mark_*).
        val scale = when {
            t < BACK_START -> 1f
            t < ZOOM_START -> Motion.lerp(1f, SMALL, back)
            else -> SMALL * Motion.compound(t - ZOOM_START, ZOOM_RATE, ZOOM_RAMP)
        }
        val unit = full * scale
        // Everything is drawn about the middle of the mark, so it never shifts.
        val origin = center - Offset(50f, 50f) * unit

        drawRect(background)

        // The glow springs open, holds, and goes back in with the mark.
        if (t >= GLOW_START && t < BACK_END) {
            val bloom = Motion.springAt(t - GLOW_START, 0f, 1f, dampingRatio = 0.85f, stiffness = 200f)
            val size = 230.dp.toPx() * (0.2f + 0.8f * bloom) * (1f - 0.7f * back)
            val alpha = (bloom * 1.6f).coerceAtMost(1f) * (1f - back)
            if (size > 1f) {
                drawImage(
                    glow,
                    dstOffset = IntOffset((center.x - size / 2f).roundToInt(), (center.y - size / 2f).roundToInt()),
                    dstSize = IntSize(size.roundToInt(), size.roundToInt()),
                    alpha = alpha
                )
            }
        }

        if (scale <= 0.001f) return@Canvas
        val brush = arthaGradient(origin + Offset(10f, 10f) * unit, origin + Offset(90f, 90f) * unit)
        if (t < WINDOW_AT) {
            // The plain mark gives way to the coloured one over the second half of drawing back.
            val colour = easeInOut(phase(t, (BACK_START + BACK_END) / 2f, BACK_END + 40f))
            if (colour < 1f) drawArthaMark(origin, unit, SolidColor(plain), alpha = 1f - colour)
            if (colour > 0f) drawArthaMark(origin, unit, brush, alpha = colour)
        } else {
            // The window: the mark's outline cut out of the cover, its colour thinning to the app.
            drawArthaHull(origin, unit, SolidColor(Color.Black), blendMode = BlendMode.Clear)
            val tint = 1f - Motion.easeOut(phase(t, WINDOW_AT, WINDOW_AT + 180f))
            if (tint > 0f) drawArthaMark(origin, unit, brush, alpha = tint)
        }
    }
}
