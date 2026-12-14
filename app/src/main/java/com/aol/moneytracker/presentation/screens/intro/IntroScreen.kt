package com.aol.moneytracker.presentation.screens.intro

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.animation.Crossfade
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.boundsInRoot
import com.aol.moneytracker.presentation.components.LiquidSwitcher
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aol.moneytracker.R
import com.aol.moneytracker.presentation.components.GlassBackdrop
import com.aol.moneytracker.presentation.components.GlassGlow
import com.aol.moneytracker.presentation.components.GlassShape
import com.aol.moneytracker.presentation.components.LocalGlassBackdrop
import com.aol.moneytracker.presentation.components.glassBackdrop
import com.aol.moneytracker.presentation.components.liquidTouch
import com.aol.moneytracker.presentation.components.rememberGlassBackdrop
import com.aol.moneytracker.presentation.components.rememberLiquidGlassRenderer
import com.aol.moneytracker.presentation.theme.Motion
import com.aol.moneytracker.util.AppLanguage
import com.aol.moneytracker.util.LanguageManager
import kotlinx.coroutines.Job
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** How far the glass sheet is up: 0 down out of sight, 1 all the way up. Moved by a finger or a spring. */
private class SheetState(up: Float) {
    var progress by mutableFloatStateOf(up)
    /** The sheet's height when up, in pixels: how far a finger has to travel to raise it. */
    var height by mutableFloatStateOf(1f)
    var settling: Job? = null
}

/**
 * The first thing a new user sees: a wall of what the app keeps drifting by, a promise, and a glass
 * sheet to pull up over the wall, with the way in on it. A swipe anywhere moves the sheet with the
 * finger, and lets go into a spring that keeps the finger's speed.
 */
@Composable
fun IntroScreen(
    darkTheme: Boolean,
    started: Boolean,
    onDone: (startButton: Rect) -> Unit,
    // From the press on, while the app is got ready and opens over it: the start button says so,
    // and everything else holds still.
    loading: Boolean = false
) {
    val paused = loading
    val colors = MaterialTheme.colorScheme
    val page = if (darkTheme) colors.background else Color.White
    val scope = rememberCoroutineScope()
    var restsUp by rememberSaveable { mutableStateOf(false) }
    val sheet = remember { SheetState(if (restsUp) 1f else 0f) }

    fun settle(up: Boolean, velocity: Float = 0f) {
        restsUp = up
        sheet.settling?.cancel()
        sheet.settling = scope.launch {
            animate(sheet.progress, if (up) 1f else 0f, velocity, Motion.Sheet) { value, _ ->
                sheet.progress = value
            }
        }
    }
    BackHandler(enabled = restsUp && !loading) { settle(up = false) }

    // Which way the finger was last going: a slow release still goes the way it was heading.
    var heading by remember { mutableFloatStateOf(0f) }
    val dragging = rememberDraggableState { delta ->
        if (delta != 0f) heading = delta
        sheet.progress = (sheet.progress - delta / sheet.height).coerceIn(0f, 1f)
    }
    val backdrop = rememberGlassBackdrop()
    val density = LocalDensity.current
    var titleHeight by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(page)
            .draggable(
                state = dragging,
                orientation = Orientation.Vertical,
                enabled = !loading,
                onDragStarted = { sheet.settling?.cancel() },
                onDragStopped = { pxPerSecond ->
                    // Upwards is negative on screen and positive for the sheet.
                    val speed = -pxPerSecond / sheet.height
                    val up = when {
                        speed > 0.8f -> true
                        speed < -0.8f -> false
                        // Let go slowly: past a fifth of the way, it carries on the way it was going.
                        heading < 0f -> sheet.progress > 0.2f
                        else -> sheet.progress > 0.8f
                    }
                    settle(up, speed)
                }
            )
    ) {
        val screen = with(density) { maxHeight.toPx() }
        val restBottom = with(density) { 150.dp.toPx() }
        val sheetTop = { screen - sheet.progress * sheet.height }

        // What the glass sees: the wall, and the page rising over its foot while the sheet is down.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassBackdrop(backdrop, page)
        ) {
            Wash(darkTheme)
            if (started) {
                val gap = with(density) { 40.dp.toPx() }
                val gone = with(density) { -140.dp.toPx() }
                val lift = with(density) { 70.dp.toPx() }
                Collage(
                    page = page,
                    // The page holds under the title until the sheet is nearly there to take over.
                    clearFromBottom = {
                        val p = sheet.progress
                        Motion.lerp(restBottom + titleHeight + gap, gone, p * p * p)
                    },
                    rise = { sheet.progress * lift },
                    paused = paused
                )
            }
        }

        GlassSheet(
            backdrop = backdrop,
            darkTheme = darkTheme,
            top = sheetTop,
            height = { sheet.height }
        )

        // The way in, riding on the sheet. The sheet floats clear of the screen's edges.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(0, sheetTop().roundToInt()) }
                .onSizeChanged { sheet.height = it.height.toFloat().coerceAtLeast(1f) }
                .padding(start = SheetGap, end = SheetGap, bottom = SheetGap)
                .navigationBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .background(colors.onSurface.copy(alpha = 0.22f), CircleShape)
            )
            // Room for the title, which settles here as the sheet comes up.
            Spacer(modifier = Modifier.height(with(density) { 24.dp + titleHeight.toDp() + 18.dp }))
            WayIn(onDone = onDone, loading = loading)
        }

        // The title: over the foot of the wall while the sheet is down, at the top of the sheet once up.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { titleHeight = it.height.toFloat() }
                .offset {
                    val resting = screen - restBottom - titleHeight
                    val onSheet = screen - sheet.height + 38.dp.toPx()
                    IntOffset(0, Motion.lerp(resting, onSheet, sheet.progress).roundToInt())
                }
        ) {
            Wordmark()
            Spacer(modifier = Modifier.height(10.dp))
            Headline(darkTheme, paused)
        }

        CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
            SwipeHint(
                darkTheme = darkTheme,
                onClick = { settle(up = true) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 40.dp)
                    .graphicsLayer {
                        val gone = Motion.phase(sheet.progress, 0f, 0.3f)
                        alpha = 1f - gone
                        translationY = gone * 24.dp.toPx()
                    }
            )
        }
    }
}

/** How far the sheet floats in from the sides and the bottom of the screen. */
private val SheetGap = 10.dp

/**
 * The sheet itself: frosted glass over the wall. What lies under it is blurred well past reading,
 * bent at the rim, and dusted with a fine grain, the way frosted glass catches light. Drawn across
 * the whole screen, so the rim and its shadow are never cut off.
 */
@Composable
private fun GlassSheet(backdrop: GlassBackdrop, darkTheme: Boolean, top: () -> Float, height: () -> Float) {
    val renderer = rememberLiquidGlassRenderer()
    val layer = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    val page = MaterialTheme.colorScheme.background
    // Enough of the page in the glass to keep words on it easy to read.
    val tint = if (darkTheme) page.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.38f)
    val rim = Color.White.copy(alpha = if (darkTheme) 0.3f else 0.7f)
    val frost = if (darkTheme) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.015f)))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.15f)))
    }
    val grain = remember { ShaderBrush(ImageShader(grainTile(), TileMode.Repeated, TileMode.Repeated)) }
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionOnScreen() }
    ) {
        val y = top()
        if (y >= size.height - 0.5f) return@Canvas
        val gap = SheetGap.toPx()
        val corner = 36.dp.toPx()
        val body = Rect(gap, y, size.width - gap, y + height() - gap)
        with(renderer) {
            drawGlass(
                backdrop = backdrop,
                glassLayer = layer,
                originInRoot = origin,
                shapes = listOf(GlassShape(rect = body, radius = corner, tint = tint)),
                indicator = GlassShape(Rect.Zero, 0f, Color.Transparent),
                mergeDistance = 1f,
                rim = rim,
                glow = GlassGlow(Offset.Zero, 1f, 0f),
                blur = 36.dp
            )
        }
        val outline = Path().apply { addRoundRect(RoundRect(body, CornerRadius(corner))) }
        clipPath(outline) {
            drawRect(frost, topLeft = body.topLeft, size = body.size)
            drawRect(grain, topLeft = body.topLeft, size = body.size, alpha = if (darkTheme) 0.05f else 0.035f)
        }
    }
}

/** Light and dark specks at random strengths: the grain of frosted glass, tiled. */
private fun grainTile(): ImageBitmap {
    val side = 128
    val random = kotlin.random.Random(7)
    val pixels = IntArray(side * side) {
        val shade = if (random.nextBoolean()) 0xFFFFFF else 0x000000
        (random.nextInt(256) shl 24) or shade
    }
    return android.graphics.Bitmap.createBitmap(pixels, side, side, android.graphics.Bitmap.Config.ARGB_8888)
        .asImageBitmap()
}

/** A faint wash of the brand colours behind the wall. */
@Composable
private fun Wash(darkTheme: Boolean) {
    val strength = if (darkTheme) 0.22f else 0.16f
    Canvas(modifier = Modifier.fillMaxSize()) {
        val r = size.maxDimension * 0.6f
        drawRect(
            Brush.radialGradient(
                listOf(ArthaBlue.copy(alpha = strength), Color.Transparent),
                center = Offset(0f, 0f),
                radius = r
            )
        )
        drawRect(
            Brush.radialGradient(
                listOf(ArthaGreen.copy(alpha = strength), Color.Transparent),
                center = Offset(size.width, size.height * 0.35f),
                radius = r
            )
        )
    }
}

@Composable
private fun Wordmark() {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = "artha",
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
        )
        ArthaMark(modifier = Modifier.padding(start = 2.dp, top = 1.dp).size(10.dp))
    }
}

/** The variable font at true weights; the app's family does not reach them. */
@OptIn(ExperimentalTextApi::class)
private val HeadlineFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(750))),
)

@OptIn(ExperimentalTextApi::class)
private val LabelFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
)

@Composable
private fun Headline(darkTheme: Boolean, paused: Boolean) {
    val style = MaterialTheme.typography.displaySmall.copy(
        fontFamily = HeadlineFamily,
        fontSize = 40.sp,
        lineHeight = 44.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        textAlign = TextAlign.Center
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(R.string.intro_headline_1) + "\n" + stringResource(R.string.intro_headline_2),
            style = style,
            color = MaterialTheme.colorScheme.onSurface
        )
        RollingPhrase(
            phrases = stringArrayResource(R.array.intro_rolling).toList(),
            paused = paused,
            style = style,
            // One clear colour: mint on dark, a deeper green on white, both easy to read.
            color = if (darkTheme) Color(0xFF60A5FA) else Color(0xFF2563EB)
        )
    }
}

/** How long each phrase stays before the next rolls in. */
private const val PhraseHoldMillis = 2200L
/** How long one letter takes to roll, and how far behind the letter before it it starts. */
private const val LetterRollMillis = 560f
private const val LetterStaggerMillis = 32f

/**
 * One line of [phrases], taking turns. The current phrase rolls up out of the line letter by
 * letter while the next one rolls up into it, each letter a beat behind the one before. The
 * letters are drawn from one laid-out line, so they keep the font's own spacing between them.
 */
@Composable
private fun RollingPhrase(phrases: List<String>, style: TextStyle, color: Color, paused: Boolean) {
    if (phrases.isEmpty()) return
    val measurer = rememberTextMeasurer()
    var index by remember(phrases) { mutableIntStateOf(0) }
    var leaving by remember(phrases) { mutableStateOf<String?>(null) }
    val clock = remember { Animatable(0f) }
    val longest = phrases.maxOf { it.length }
    val total = LetterRollMillis + LetterStaggerMillis * (longest - 1)

    // A roll under way when it is paused still finishes: only the next one waits.
    val holding by rememberUpdatedState(paused)
    LaunchedEffect(phrases) {
        if (phrases.size < 2) return@LaunchedEffect
        while (true) {
            delay(PhraseHoldMillis)
            if (holding) {
                snapshotFlow { holding }.first { !it }
                continue
            }
            leaving = phrases[index]
            index = (index + 1) % phrases.size
            clock.snapTo(0f)
            clock.animateTo(total, tween(total.toInt(), easing = LinearEasing))
            leaving = null
        }
    }

    val current = phrases[index]
    val lineHeight = with(LocalDensity.current) { style.lineHeight.toDp() }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(lineHeight)
            .semantics { contentDescription = current }
    ) {
        val t = if (leaving == null) total else clock.value
        clipRect {
            leaving?.let { rollLetters(measurer.measure(it, style), color, t, out = true) }
            rollLetters(measurer.measure(current, style), color, t, out = false)
        }
    }
}

/**
 * Draws [line] letter by letter at [millis] into the roll: rising out of the line if [out], rising
 * into it if not. Each letter is the line drawn through a window the width of that letter.
 */
private fun DrawScope.rollLetters(line: TextLayoutResult, color: Color, millis: Float, out: Boolean) {
    val left = (size.width - line.size.width) / 2f
    val top = (size.height - line.size.height) / 2f
    val text = line.layoutInput.text
    for (i in text.indices) {
        if (text[i].isWhitespace()) continue
        val start = i * LetterStaggerMillis
        val p = Motion.easeInOut(Motion.phase(millis, start, start + LetterRollMillis))
        val shift = if (out) -p else 1f - p
        val alpha = if (out) 1f - p else p
        if (alpha <= 0.001f) continue
        val box = line.getBoundingBox(i)
        // Up to where the next letter begins, so nothing of this one is cut off.
        val right = if (i + 1 < text.length) line.getBoundingBox(i + 1).left else box.right + size.height
        translate(left, top + shift * size.height) {
            clipRect(box.left - if (i == 0) size.height else 0f, -size.height, right, size.height * 2f) {
                drawText(line, color = color, alpha = alpha)
            }
        }
    }
}

/** A glass pill that says the sheet below can be pulled up. */
@Composable
private fun SwipeHint(darkTheme: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Surface(
        onClick = onClick,
        shape = shape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .height(48.dp)
            .liquidTouch(shape, glass = if (darkTheme) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.3f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 20.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowUp,
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.intro_swipe),
                // Trimmed to the letters, so it centres on the arrow and not on its own line gap.
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = LabelFamily,
                    fontWeight = FontWeight.SemiBold,
                    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
                )
            )
        }
    }
}

/**
 * The way in, on the sheet. [onDone] is told where the start button is, so the app can open out of
 * it; while [loading], the button says the app is being got ready and nothing here can be changed.
 */
@Composable
private fun WayIn(onDone: (Rect) -> Unit, loading: Boolean) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val language by LanguageManager.currentLanguage.collectAsState()
    val languages = AppLanguage.entries
    val names = languages.map { if (it == AppLanguage.INDONESIAN) "Bahasa Indonesia" else "English" }
    var startBounds by remember { mutableStateOf(Rect.Zero) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp)
    ) {
        Text(
            text = stringResource(R.string.intro_body),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        LiquidSwitcher(
            descriptions = names,
            selectedIndex = languages.indexOf(language).coerceAtLeast(0),
            onSelect = { if (!loading) LanguageManager.setLanguage(context, languages[it]) },
            surface = colors.background,
            height = 48.dp,
            modifier = Modifier.fillMaxWidth()
        ) { index, color ->
            Text(
                text = names[index],
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = LabelFamily, fontWeight = FontWeight.SemiBold),
                color = color,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        val startShape = RoundedCornerShape(18.dp)
        Surface(
            onClick = { if (!loading) onDone(startBounds) },
            shape = startShape,
            color = colors.onSurface,
            contentColor = colors.surface,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .onGloballyPositioned { startBounds = it.boundsInRoot() }
                .liquidTouch(startShape)
        ) {
            val label = MaterialTheme.typography.titleMedium.copy(fontFamily = LabelFamily, fontWeight = FontWeight.SemiBold)
            Crossfade(targetState = loading, animationSpec = tween(220), label = "start") { busy ->
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    if (busy) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                color = colors.surface,
                                trackColor = colors.surface.copy(alpha = 0.2f),
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(text = stringResource(R.string.intro_loading), style = label)
                        }
                    } else {
                        Text(text = stringResource(R.string.intro_start), style = label)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.intro_local),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant.copy(alpha = 0.8f)
        )
    }
}

// ---------------------------------------------------------------- the wall

private sealed interface Piece
private class CardPiece(@DrawableRes val image: Int) : Piece
private class TxPiece(val icon: ImageVector, val tint: Color, val title: Int, val amount: String, val income: Boolean) : Piece
private data object DonutPiece : Piece
private data object BudgetPiece : Piece
private data object BarsPiece : Piece

private val Coffee = Color(0xFFF59E0B)
private val Fuel = Color(0xFFEF4444)
private val Shop = Color(0xFFEC4899)
private val Pay = Color(0xFF10B981)
private val Move = Color(0xFF3B82F6)

private val Lanes = listOf(
    listOf(
        CardPiece(R.drawable.card_bca),
        TxPiece(Icons.Outlined.LocalCafe, Coffee, R.string.intro_sample_coffee, "−Rp 28rb", false),
        CardPiece(R.drawable.card_gopay),
        BudgetPiece,
        CardPiece(R.drawable.card_jago)
    ),
    listOf(
        DonutPiece,
        CardPiece(R.drawable.card_mandiri),
        TxPiece(Icons.Outlined.Payments, Pay, R.string.intro_sample_salary, "+Rp 8,5 jt", true),
        CardPiece(R.drawable.card_dana),
        BarsPiece
    ),
    listOf(
        CardPiece(R.drawable.card_bri),
        TxPiece(Icons.Outlined.LocalGasStation, Fuel, R.string.intro_sample_fuel, "−Rp 50rb", false),
        CardPiece(R.drawable.card_ovo),
        TxPiece(Icons.Outlined.SwapHoriz, Move, R.string.intro_sample_transfer, "Rp 1 jt", false),
        CardPiece(R.drawable.card_seabank),
        TxPiece(Icons.Outlined.ShoppingBag, Shop, R.string.intro_sample_groceries, "−Rp 412rb", false)
    ),
    listOf(
        CardPiece(R.drawable.card_bni),
        BudgetPiece,
        CardPiece(R.drawable.card_blu),
        TxPiece(Icons.Outlined.LocalCafe, Coffee, R.string.intro_sample_coffee, "−Rp 28rb", false),
        CardPiece(R.drawable.card_shopeepay),
        DonutPiece
    )
)

/**
 * Four lanes of pieces, tilted, drifting past each other, fading into the page from
 * [clearFromBottom] (pixels) down, and lifted by [rise] (pixels) as the sheet comes up.
 */
@Composable
private fun Collage(page: Color, clearFromBottom: () -> Float, rise: () -> Float, paused: Boolean) {
    // One clock for all lanes, which stops while [paused]: a still wall need not be drawn again.
    val drift = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(paused) {
        if (paused) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            drift.floatValue += (now - last) / 1_000_000f
            last = now
        }
    }
    val speeds = listOf(46_000f, 38_000f, 52_000f, 42_000f)
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(900)) }
    val shown = reveal.value
    Box(modifier = Modifier.fillMaxSize()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = -10f
                    val scale = 1.22f + 0.12f * (1f - shown)
                    scaleX = scale
                    scaleY = scale
                    alpha = shown
                    translationY = -size.height * 0.12f - rise()
                }
        ) {
            Lanes.forEachIndexed { lane, pieces ->
                Lane(
                    pieces = pieces,
                    phase = { (drift.floatValue / speeds[lane]) % 1f },
                    downwards = lane % 2 == 1,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }
        // The page rises over the wall so the words below sit on a clear ground.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val clear = size.height - clearFromBottom()
            if (clear - 130.dp.toPx() >= size.height) return@Canvas
            drawRect(
                Brush.verticalGradient(
                    0f to page.copy(alpha = 0f),
                    0.6f to page.copy(alpha = 0.9f),
                    1f to page,
                    startY = clear - 130.dp.toPx(),
                    endY = clear
                )
            )
            drawRect(page, topLeft = Offset(0f, clear))
        }
    }
}

/** One lane: its pieces three times over, slid by [phase] so it loops without a seam. */
@Composable
private fun Lane(pieces: List<Piece>, phase: () -> Float, downwards: Boolean, modifier: Modifier) {
    Layout(
        modifier = modifier,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) { pieces.forEach { PieceView(it) } }
            }
        }
    ) { measurables, constraints ->
        val column = measurables.first().measure(
            constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        )
        layout(constraints.maxWidth, constraints.maxHeight) {
            val once = column.height / 3f
            val p = phase()
            val y = if (downwards) -once + p * once else -p * once
            column.place(0, y.roundToInt())
        }
    }
}

private val PieceLabel: TextStyle
    @Composable get() = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, lineHeight = 14.sp)

private val PieceValue: TextStyle
    @Composable get() = MaterialTheme.typography.labelLarge.copy(
        fontFamily = LabelFamily,
        fontSize = 12.sp,
        lineHeight = 15.sp
    )

@Composable
private fun PieceView(piece: Piece) {
    val shape = RoundedCornerShape(14.dp)
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    // Glass panes: see-through on dark, where a shadow would only show through them as a smudge.
    val modifier = Modifier
        .fillMaxWidth()
        .shadow(
            if (dark) 0.dp else 6.dp,
            shape,
            ambientColor = Color.Black.copy(alpha = 0.18f),
            spotColor = Color.Black.copy(alpha = 0.18f)
        )
        .clip(shape)
    val pane = Modifier
        .background(
            if (dark) {
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.05f)))
            } else {
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.78f)))
            }
        )
        .border(
            1.dp,
            if (dark) {
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.05f)))
            } else {
                Brush.verticalGradient(listOf(Color.White, Color(0xFF0F172A).copy(alpha = 0.06f)))
            },
            shape
        )
    when (piece) {
        is CardPiece -> Image(
            painter = painterResource(piece.image),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .aspectRatio(1.586f)
                .border(1.dp, Color.White.copy(alpha = if (dark) 0.18f else 0.45f), shape)
        )

        is TxPiece -> Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = modifier
                .then(pane)
                .padding(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .background(piece.tint.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
            ) {
                Icon(piece.icon, contentDescription = null, tint = piece.tint, modifier = Modifier.size(18.dp))
            }
            Text(
                text = stringResource(piece.title),
                style = PieceLabel,
                color = colors.onSurface,
                maxLines = 1
            )
            Text(
                text = piece.amount,
                style = PieceValue,
                softWrap = false,
                color = if (piece.income) Pay else colors.onSurface,
                maxLines = 1
            )
        }

        DonutPiece -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = modifier
                .then(pane)
                .padding(10.dp)
        ) {
            val parts = listOf(0.34f to Coffee, 0.22f to Shop, 0.18f to Fuel, 0.26f to Move)
            Canvas(modifier = Modifier.size(64.dp)) {
                var start = -90f
                val stroke = 10.dp.toPx()
                parts.forEach { (share, color) ->
                    drawArc(
                        color = color,
                        startAngle = start + 3f,
                        sweepAngle = share * 360f - 6f,
                        useCenter = false,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                    )
                    start += share * 360f
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.intro_sample_month),
                style = PieceLabel,
                maxLines = 1,
                color = colors.onSurfaceVariant
            )
            Text(
                text = "Rp 4,2 jt",
                style = PieceValue,
                color = colors.onSurface
            )
        }

        BudgetPiece -> Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = modifier
                .then(pane)
                .padding(12.dp)
        ) {
            Text(
                text = stringResource(R.string.intro_sample_budget),
                style = PieceLabel,
                color = colors.onSurface,
                maxLines = 1
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .background(colors.surfaceContainerHigh, CircleShape)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(8.dp)
                        .background(arthaGradient(), CircleShape)
                )
            }
            Text(
                text = "72%",
                style = PieceValue,
                color = colors.onSurface
            )
        }

        BarsPiece -> Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = modifier
                .then(pane)
                .padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.AutoMirrored.Outlined.TrendingUp,
                    contentDescription = null,
                    tint = Pay,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.intro_sample_week),
                    style = PieceLabel,
                    color = colors.onSurface,
                    maxLines = 1
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.height(54.dp)
            ) {
                listOf(0.4f, 0.65f, 0.3f, 0.85f, 0.55f, 1f, 0.7f).forEachIndexed { i, h ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(h)
                            .background(
                                if (i == 5) ArthaBlue else colors.onSurface.copy(alpha = 0.12f),
                                RoundedCornerShape(4.dp)
                            )
                    )
                }
            }
        }
    }
}
