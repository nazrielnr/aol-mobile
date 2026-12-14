package com.aol.moneytracker.presentation.components

import androidx.compose.ui.util.lerp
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

/** Width over height of a bank card. */
const val WalletPassRatio = 1.586f

val WalletPassShape = RoundedCornerShape(20.dp)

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
    sheen: () -> Float = { -1f },
    compact: () -> Float = { 0f }
) {
    val context = LocalContext.current
    val colors = MoneyTrackerTheme.colors
    val ink = colors.onWalletCard
    val gradient = remember(providerKey, colors.isDark) {
        FinLogoMapping.resolveCardGradient(context, providerKey, colors.isDark)
    }

    val words = Modifier.graphicsLayer { alpha = (1f - compact() * 2f).coerceIn(0f, 1f) }

    Box(
        modifier = modifier
            .aspectRatio(WalletPassRatio)
            .graphicsLayer {
                val fold = compact()
                shape = FoldingShape(fold)
                clip = true
                shadowElevation = 14.dp.toPx() * (1f - fold)
            }
            .background(Brush.linearGradient(gradient))
            .drawBehind {
                // Soft light from the top corner and a shade in the opposite one give the card depth.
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
                val fold = compact()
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
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FinLogoCircleBadge(
                idOrName = providerKey,
                size = 34.dp,
                borderWidth = 1.dp,
                borderColor = ink.copy(alpha = 0.35f),
                modifier = Modifier.graphicsLayer {
                    val fold = compact()
                    // Its centre rests 35 by 33 dp into the card.
                    val half = WalletPassFoldedLogo / 2
                    translationX = (half - 35.dp).toPx() * fold
                    translationY = (WalletPassFoldedHeight / 2 - 33.dp).toPx() * fold
                    val scale = lerp(1f, WalletPassFoldedLogo / 34.dp, fold)
                    scaleX = scale
                    scaleY = scale
                }
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).then(words)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = balance,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    // A long balance steps down, leaving the name room.
                    fontSize = if (balance.length > 12) 14.sp else 16.sp
                ),
                color = ink,
                maxLines = 1,
                modifier = words
            )
        }

        if (footerStart != null || footerEnd != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .then(words),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(Modifier.weight(1f)) {
                    footerStart?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 1.5.sp
                            ),
                            color = ink.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                footerEnd?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelMedium,
                        color = ink.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
            }
        }
    }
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
