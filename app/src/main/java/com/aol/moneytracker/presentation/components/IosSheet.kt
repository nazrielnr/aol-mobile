package com.aol.moneytracker.presentation.components

import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.first

private val SheetCorner = 32.dp
private val SheetTopGap = 12.dp
private val SheetMaxWidth = 640.dp


/**
 * A bottom sheet with iOS motion. It draws in its own full-screen window and moves on one spring,
 * so opening, dragging and closing carry the same speed from one into the next.
 */
@Composable
internal fun IosSheet(
    state: StandardModalSheetState,
    title: String,
    containerColor: Color,
    dismissible: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = { state.dismiss() },
        properties = DialogProperties(
            // Back is handled inside, so the sheet can follow the gesture.
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            // Left on: switched off, Compose sizes the window to the content and it stops short of
            // the system bars. SheetWindow stretches it to the whole screen instead.
            usePlatformDefaultWidth = true,
            decorFitsSystemWindows = false
        )
    ) {
        val darkPage = containerColor.luminance() < 0.5f
        val edge = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        SheetWindow(darkPage)

        PredictiveBackHandler(enabled = dismissible) { events ->
            state.startDrag()
            try {
                events.collect { state.backBy(it.progress) }
                state.dismiss()
            } catch (e: CancellationException) {
                state.cancelBack()
                throw e
            }
        }

        LaunchedEffect(state) {
            snapshotFlow { state.sheetHeight }.first { it > 0f }
            // Let the first, costly frames of the content pass before anything moves.
            withFrameNanos { }
            withFrameNanos { }
            state.present()
        }

        Box(Modifier.fillMaxSize()) {
            val dim = if (darkPage) 0.48f else 0.24f
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind { drawRect(Color.Black, alpha = dim * state.progress) }
                    .pointerInput(state, dismissible) {
                        detectTapGestures { if (dismissible) state.dismiss() }
                    }
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(top = SheetTopGap)
                    .imePadding(),
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = SheetMaxWidth)
                        .fillMaxWidth()
                        .onSizeChanged { state.updateSheetHeight(it.height) }
                        .graphicsLayer {
                            // Waits with one pixel showing, so its first draw is paid for before it moves.
                            translationY = if (state.presented) state.dragOffset else size.height - 1f
                            val scale =
                                1f - StandardModalSheetDefaults.BackShrink * state.backProgress
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        }
                        // Carries the sheet's colour on below it, so a pull upwards shows no gap.
                        .drawBehind {
                            drawRect(
                                color = containerColor,
                                topLeft = Offset(0f, size.height - 1f),
                                size = Size(size.width, 160.dp.toPx())
                            )
                        }
                        .clip(RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner))
                        .background(containerColor)
                        // The sheet has the page's colour, so a line round it sets it apart. It runs
                        // on past the bottom, where the clip cuts it off.
                        .drawWithContent {
                            drawContent()
                            val line = 0.5.dp.toPx()
                            val corner = SheetCorner.toPx()
                            drawRoundRect(
                                color = edge,
                                topLeft = Offset(line / 2f, line / 2f),
                                size = Size(size.width - line, size.height + corner),
                                cornerRadius = CornerRadius(corner - line / 2f),
                                style = Stroke(line)
                            )
                        }
                        // Touches on the sheet must not reach the scrim behind it.
                        .pointerInput(Unit) { detectTapGestures { } }
                        .semantics {
                            paneTitle = title
                            if (dismissible) dismiss { state.dismiss(); true }
                        }
                ) {
                    CompositionLocalProvider(LocalContentColor provides contentColorFor(containerColor)) {
                        content()
                    }
                }
            }
        }
    }
}

/** Strips the dialog window of its own dim and animation and lets it cover the system bars. */
@Composable
private fun SheetWindow(darkPage: Boolean) {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: return

    DisposableEffect(window) {
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setWindowAnimations(0)
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Without this the system paints its own black bar behind the clock.
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        @Suppress("DEPRECATION")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        @Suppress("DEPRECATION")
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        // Reaches up beside the camera hole too, so the dim covers the status bar.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply {
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        onDispose { }
    }
    LaunchedEffect(window, darkPage) {
        val bars = WindowCompat.getInsetsController(window, view)
        bars.isAppearanceLightStatusBars = !darkPage
        bars.isAppearanceLightNavigationBars = !darkPage
    }
}
