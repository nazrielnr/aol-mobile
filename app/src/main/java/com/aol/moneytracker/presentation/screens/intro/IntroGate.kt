package com.aol.moneytracker.presentation.screens.intro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.aol.moneytracker.presentation.theme.Motion

/**
 * The intro until it is done, then the app. Pressing start gets the app ready first, while the
 * button says so, and then opens it out of the button: the button grows to fill the screen, its
 * colour thins away to the app inside, and the intro dims behind it.
 *
 * [intro] is handed what to call with the start button's bounds. [onIntroDone] is called once the
 * app has fully opened, to remember that the intro was seen.
 */
@Composable
fun IntroGate(
    introSeen: Boolean,
    onIntroDone: () -> Unit,
    // Told what to call with the start button's bounds, and whether the app is being got ready and
    // opened (from the press on): it should then show it is loading and otherwise hold still.
    intro: @Composable (onStart: (startButton: Rect) -> Unit, loading: Boolean) -> Unit,
    home: @Composable () -> Unit
) {
    // Where start was pressed, from the press on; the opening starts once the app is ready.
    var pressed by remember { mutableStateOf<Rect?>(null) }
    var from by remember { mutableStateOf<Rect?>(null) }
    val open = remember { Animatable(0f) }
    val cover = MaterialTheme.colorScheme.onSurface
    // The app is built out of sight once start is pressed, while the button shows it loading, so
    // the opening has every frame to itself.
    var warm by remember { mutableStateOf(introSeen) }
    // The intro as it was when start was pressed. Drawing the live intro and the app together costs
    // several times what either does alone, so the app opens over this picture of it instead.
    val introLayer = rememberGraphicsLayer()
    var still by remember { mutableStateOf<ImageBitmap?>(null) }
    // Its first drawing is the slow one, so it is drawn once while loading, out of sight under the
    // intro, and then put away again until it opens.
    var priming by remember { mutableStateOf(false) }

    LaunchedEffect(pressed) {
        val bounds = pressed ?: return@LaunchedEffect
        val began = withFrameNanos { it }
        // Built: its pages and data come in over the next frames.
        warm = true
        awaitCalm(began, minMillis = LoadingMinMillis)
        // Drawn once, out of sight.
        priming = true
        repeat(2) { withFrameNanos { } }
        priming = false
        awaitCalm(withFrameNanos { it }, minMillis = 0)
        // The intro as it stands now, to open over.
        still = runCatching { introLayer.toImageBitmap() }.getOrNull()
        from = bounds
        // Placed for the opening, still hidden behind the button's own colour.
        repeat(2) { withFrameNanos { } }
        open.animateTo(1f, spring(dampingRatio = 1f, stiffness = 190f, visibilityThreshold = 0.001f))
        onIntroDone()
        from = null
        still = null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val opening = from
        val isOpening = !introSeen && opening != null
        if (introSeen || warm || opening != null) {
            val showing = introSeen || opening != null
            // Everything that changes from frame to frame below is a layer property, so the app is
            // drawn once and only clipped and covered after that.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // Under the intro while it waits, over it while it opens.
                    .zIndex(if (isOpening) 1f else 0f)
                    .then(if (isOpening) Modifier.openingFrom(opening!!, open) else Modifier)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // Built but not placed while it waits: placed, it would be drawn under the
                        // intro on every frame the intro moves.
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) {
                                if (showing || priming) placeable.place(0, 0)
                            }
                        }
                ) {
                    home()
                }
                if (isOpening) {
                    // The button's own colour, thinning to show the app it opens into.
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                alpha = 1f - Motion.easeInOut(Motion.phase(open.value, 0.05f, 0.55f))
                            }
                            .background(cover)
                    )
                }
            }
        }
        if (!introSeen) {
            Box(modifier = Modifier.fillMaxSize()) {
                val picture = still
                val pictured = isOpening && picture != null
                // Kept while the app opens over its picture, only not placed: taking it down is slow,
                // and is left for when the app has opened and holds still.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) {
                                if (!pictured) placeable.place(0, 0)
                            }
                        }
                        .drawWithContent {
                            introLayer.record { this@drawWithContent.drawContent() }
                            drawLayer(introLayer)
                        }
                ) {
                    intro({ bounds -> if (pressed == null) pressed = bounds }, pressed != null)
                }
                if (pictured) {
                    Image(
                        bitmap = picture!!,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds
                    )
                }
                if (isOpening) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer { alpha = 0.5f * open.value }
                            .background(Color.Black)
                    )
                }
            }
        }
    }
}

// Loading shows for at least this long, so it reads as a step and not a flicker; and the app is
// waited for no longer than the second, however slow the device is.
private const val LoadingMinMillis = 650L
private const val LoadingMaxMillis = 2500L

/**
 * Waits until frames come evenly again (the work in them is done), counted from [began], but at
 * least [minMillis] and at most [LoadingMaxMillis] from it.
 */
private suspend fun awaitCalm(began: Long, minMillis: Long) {
    var last = began
    var calm = 0
    while (true) {
        val now = withFrameNanos { it }
        calm = if (now - last < CalmFrameNanos) calm + 1 else 0
        last = now
        val waited = (now - began) / 1_000_000
        if ((waited >= minMillis && calm >= 6) || waited >= LoadingMaxMillis) return
    }
}

// A frame no later than this after the one before counts as an even one.
private const val CalmFrameNanos = 30_000_000L

/** Shows only the part of the app inside the button as it grows from [from] to the whole screen. */
private fun Modifier.openingFrom(from: Rect, open: Animatable<Float, *>): Modifier =
    graphicsLayer {
        val p = open.value
        val window = Rect(
            left = Motion.lerp(from.left, 0f, p),
            top = Motion.lerp(from.top, 0f, p),
            right = Motion.lerp(from.right, size.width, p),
            bottom = Motion.lerp(from.bottom, size.height, p)
        )
        val corner = Motion.lerp(18.dp.toPx(), 0f, p).coerceAtLeast(0f)
        shape = object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
                Outline.Rounded(RoundRect(window, CornerRadius(corner)))
        }
        clip = true
    }
