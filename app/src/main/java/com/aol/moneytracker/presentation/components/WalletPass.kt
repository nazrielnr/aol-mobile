package com.aol.moneytracker.presentation.components

import androidx.compose.ui.util.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import kotlinx.coroutines.launch

/** Where the built-in pictures draw the middle of their logo, as a share of the card's width. */
const val PrintedLogoCentre = 100f / 960f

/** Width over height of a bank card. */
const val WalletPassRatio = 1.586f

val WalletPassShape = SmoothShape(20.dp)

/** A fully folded card is only its logo, this wide, in the middle of a strip this tall. */
val WalletPassFoldedLogo = 42.dp
val WalletPassFoldedHeight = 48.dp

/** The card surface on its way into the circle behind the logo. */
private class FoldingShape(private val fold: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        with(density) {
            val logo = WalletPassFoldedLogo.toPx()
            val top = (WalletPassFoldedHeight.toPx() - logo) / 2f
            val radius = lerp(20.dp.toPx(), logo / 2f, fold)
            Outline.Rounded(
                RoundRect(
                    left = 0f,
                    top = lerp(0f, top, fold),
                    right = lerp(size.width, logo, fold),
                    bottom = lerp(size.height, top + logo, fold),
                    cornerRadius = CornerRadius(radius)
                )
            )
        }
}

/**
 * The face of a wallet card. Everything needed to tell cards apart sits in the top strip, because
 * that is all that stays visible while the cards are stacked.
 *
 * [sheen] moves a band of light across the card: at -0.5 or less and 1.7 or more it is wholly off
 * the card, as the band is slanted and wide. It is read
 * while drawing, so animating it does not recompose.
 *
 * A [design] may dress the card in a picture. A built-in picture already carries its bank's logo, so
 * the badge and the name are left off, and [name] (what the user called the wallet) moves to the foot.
 *
 * [compact] runs to 1 as the card folds away: the surface draws into the logo, which moves to the
 * left edge, and the words fade.
 */
@Composable
fun WalletPass(
    providerKey: String,
    title: String,
    balance: String,
    modifier: Modifier = Modifier,
    footerStart: String? = null,
    footerEnd: String? = null,
    design: String? = null,
    name: String? = null,
    sheen: () -> Float = { -1f },
    compact: (() -> Float)? = null,
    raised: () -> Boolean = { true }
) {
    val context = LocalContext.current
    val folded = compact ?: { 0f }
    val colors = MoneyTrackerTheme.colors
    val ink = colors.onWalletCard
    val gradient = remember(providerKey, colors.isDark) {
        FinLogoMapping.resolveCardGradient(context, providerKey, colors.isDark)
    }

    val face = remember(design, providerKey) { CardDesigns.face(context, design, providerKey) }
    val art = face?.art
    // A picture painted with another bank's logo still has to say whose wallet this is.
    val printedName = art != null && art.providerKey ==
        remember(providerKey) { FinLogoMapping.resolveInstitution(providerKey).id }
    val logoPrinted = art != null
    val topInk = face?.topInk ?: ink
    val startInk = face?.bottomStartInk ?: ink
    val endInk = face?.bottomEndInk ?: ink
    val start = listOfNotNull(
        name.takeIf { printedName },
        title.takeIf { logoPrinted && !printedName },
        footerStart
    ).joinToString("\n").ifEmpty { null }

    val words = Modifier.graphicsLayer { alpha = (1f - folded() * 2f).coerceIn(0f, 1f) }

    Box(
        modifier = modifier
            .aspectRatio(WalletPassRatio)
            .graphicsLayer {
                val fold = folded()
                shape = FoldingShape(fold)
                clip = true
                shadowElevation = if (raised()) 14.dp.toPx() * (1f - fold) else 0f
            }
            .background(Brush.linearGradient(gradient))
            .drawBehind {
                if (face != null) {
                    drawImage(
                        image = face.image,
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                        filterQuality = FilterQuality.Medium
                    )
                    // A picture the user brought may be busy where the words go.
                    if (art == null) {
                        drawRect(
                            Brush.verticalGradient(
                                listOf(
                                    (if (topInk == Color.White) Color.Black else Color.White)
                                        .copy(alpha = 0.45f),
                                    Color.Transparent
                                ),
                                endY = size.height * 0.45f
                            )
                        )
                        val under = if (startInk == Color.White) Color.Black else Color.White
                        drawRect(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, under.copy(alpha = 0.45f)),
                                startY = size.height * 0.65f
                            )
                        )
                    }
                }
                // Soft light from the top corner and a shade in the opposite one give the card depth.
                if (face == null) {
                    drawRect(
                        Brush.radialGradient(
                            listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                            center = Offset(size.width * 0.85f, -size.height * 0.1f),
                            radius = size.width * 0.75f
                        )
                    )
                    drawRect(
                        Brush.radialGradient(
                            listOf(Color.Black.copy(alpha = 0.20f), Color.Transparent),
                            center = Offset(0f, size.height * 1.2f),
                            radius = size.width * 0.8f
                        )
                    )
                }
                val at = sheen()
                if (at > -0.5f && at < 1.7f) {
                    val x = size.width * at
                    drawRect(
                        Brush.linearGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent),
                            start = Offset(x - size.width * 0.3f, 0f),
                            end = Offset(x + size.width * 0.3f, size.height * 0.5f)
                        )
                    )
                }
            }
            .drawWithContent {
                drawContent()
                val fold = folded()
                if (fold < 1f) {
                    // Twice the width, as the clip takes the outer half.
                    drawOutline(
                        outline = FoldingShape(fold).createOutline(size, layoutDirection, this),
                        brush = Brush.verticalGradient(
                            listOf(ink.copy(alpha = 0.40f), ink.copy(alpha = 0.06f))
                        ),
                        alpha = 1f - fold,
                        style = Stroke(2.dp.toPx())
                    )
                }
            }
            .semantics { if (logoPrinted) contentDescription = title }
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // A printed card that never folds has no use for the badge, so none is built: a deck of
            // them would otherwise read an icon for every wallet only to hide it.
            if (logoPrinted && compact == null) {
                Spacer(Modifier.size(34.dp))
            } else {
                FinLogoCircleBadge(
                    idOrName = providerKey,
                    size = 34.dp,
                    borderWidth = 1.dp,
                    borderColor = ink.copy(alpha = 0.35f),
                    modifier = Modifier.graphicsLayer {
                        val fold = folded()
                        // Its centre rests 35 by 33 dp into the card.
                        val half = WalletPassFoldedLogo / 2
                        translationX = (half - 35.dp).toPx() * fold
                        translationY = (WalletPassFoldedHeight / 2 - 33.dp).toPx() * fold
                        val scale = lerp(1f, WalletPassFoldedLogo / 34.dp, fold)
                        scaleX = scale
                        scaleY = scale
                        // Over a printed logo the badge only shows up as the card folds into it.
                        alpha = if (logoPrinted) (fold * 2f - 1f).coerceIn(0f, 1f) else 1f
                    }
                )
            }
            Spacer(Modifier.width(12.dp))
            if (logoPrinted) {
                Spacer(Modifier.weight(1f))
            } else {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = topInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).then(words)
                )
            }
            Spacer(Modifier.width(12.dp))
            if (!logoPrinted) BalanceText(balance, topInk, words)
        }

        // A printed logo grows with the card, so the balance is placed by the card's width too:
        // level with the logo on every screen size.
        if (logoPrinted) {
            BalanceText(
                balance = balance,
                color = topInk,
                modifier = words
                    .align(Alignment.TopEnd)
                    .layout { measurable, constraints ->
                        val text = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                        val centre = constraints.maxWidth * PrintedLogoCentre
                        layout(text.width, text.height) {
                            text.place(0, (centre - text.height / 2f).roundToInt())
                        }
                    }
                    .padding(end = 18.dp)
            )
        }

        if (start != null || footerEnd != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .then(words),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(Modifier.weight(1f)) {
                    start?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 1.5.sp
                            ),
                            color = startInk.copy(alpha = 0.9f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                footerEnd?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelMedium,
                        color = endInk.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BalanceText(balance: String, color: Color, modifier: Modifier) {
    Text(
        text = balance,
        style = MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.Bold,
            // A long balance steps down, leaving the name room.
            fontSize = if (balance.length > 12) 14.sp else 16.sp
        ),
        color = color,
        maxLines = 1,
        modifier = modifier
    )
}

/** Leans the card towards a resting finger, like picking it up by that corner. */
@Composable
fun Modifier.cardTilt(): Modifier {
    val tilt = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()
    return this
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val at = Offset(
                    (down.position.x / size.width - 0.5f) * 2f,
                    (down.position.y / size.height - 0.5f) * 2f
                )
                scope.launch { tilt.animateTo(at, spring(dampingRatio = 0.7f, stiffness = 400f)) }
                do {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    // A swipe or a scroll took the finger over, so the card lays flat again.
                } while (event.changes.any { it.pressed && !it.isConsumed })
                scope.launch { tilt.animateTo(Offset.Zero, spring(dampingRatio = 0.45f, stiffness = 300f)) }
            }
        }
        .graphicsLayer {
            cameraDistance = 14f * density
            rotationY = tilt.value.x * 6f
            rotationX = -tilt.value.y * 8f
        }
}
