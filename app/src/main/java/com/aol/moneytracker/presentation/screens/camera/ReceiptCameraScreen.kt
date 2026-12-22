package com.aol.moneytracker.presentation.screens.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FlipCameraAndroid
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.aol.moneytracker.R
import com.aol.moneytracker.ai.AssistantStatus
import com.aol.moneytracker.ai.ReceiptReader
import com.aol.moneytracker.ai.ReceiptResult
import com.aol.moneytracker.ai.TransactionDraft
import com.aol.moneytracker.presentation.components.AiDraftConfirmation
import com.aol.moneytracker.presentation.components.ModalTopBarButton
import com.aol.moneytracker.presentation.components.UniversalBackButton
import com.aol.moneytracker.presentation.components.aiRainbow
import com.aol.moneytracker.presentation.components.assistantStatusText
import com.aol.moneytracker.presentation.components.drawExpressiveLoadingIndicator
import com.aol.moneytracker.presentation.components.liquidTouch
import com.aol.moneytracker.presentation.components.rememberCyclingStatus
import com.aol.moneytracker.presentation.components.rememberExpressiveLoadingState
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text as OcrText
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Where a scan is. */
/** Where the assistant's droplet sits, from the top of the viewfinder. */
private val OrbTop = 38.dp

/** The droplet's radius, the same as the voice panel's. */
private val OrbRadius = 38.dp

private enum class ScanPhase {
    /** The live viewfinder. */
    LIVE,

    /** The photo is frozen and the scan line is reading it. */
    READING,

    /** The assistant is turning the text into a transaction. */
    THINKING,

    /** Done: the indicator becomes a tick and the sheet comes up. */
    CONFIRM,

    /** Nothing usable; the reason is in the hint. */
    FAILED
}

/** A line of text the scanner found, in the photo's pixels. */
private class FoundLine(val box: android.graphics.Rect, val text: String)

@Composable
fun ReceiptCameraScreen(
    onBackClick: () -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val isDark = MoneyTrackerTheme.colors.isDark
    val rainbow = remember(isDark) { aiRainbow(isDark) }

    var hasCameraPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
    }
    LaunchedEffect(Unit) { if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA) }

    var phase by remember { mutableStateOf(ScanPhase.LIVE) }
    var isFlashOn by remember { mutableStateOf(false) }
    var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_BACK) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var photoFits by remember { mutableStateOf(false) }
    var lines by remember { mutableStateOf<List<FoundLine>>(emptyList()) }
    var hint by remember { mutableStateOf<String?>(null) }
    var reportedStatus by remember { mutableStateOf<AssistantStatus?>(null) }
    var drafts by remember { mutableStateOf<List<TransactionDraft>>(emptyList()) }
    var sheetReady by remember { mutableStateOf(false) }
    var work by remember { mutableStateOf<Job?>(null) }
    var finderSize by remember { mutableStateOf(IntSize.Zero) }

    // Motion: the white flash of the shutter, the frame closing round the receipt, the scan line.
    val flash = remember { Animatable(0f) }
    val frame = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
    val sweep = remember { Animatable(0f) }
    // How far the read lines have flown into the assistant's droplet.
    val absorb = remember { Animatable(0f) }
    // Where the viewfinder starts on the screen, so the droplet can come from the very top of the screen.
    var finderTop by remember { mutableStateOf(0) }

    val previewView = remember {
        PreviewView(context).apply {
            // A TextureView, so the rounded corners clip it like the rest of the screen.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
    }

    LaunchedEffect(hasCameraPermission, lensFacing) {
        if (!hasCameraPermission) return@LaunchedEffect
        val provider = runCatching { cameraProvider(context) }.getOrNull() ?: return@LaunchedEffect
        val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
        if (!runCatching { provider.hasCamera(selector) }.getOrDefault(false)) {
            lensFacing = CameraSelector.LENS_FACING_BACK
            return@LaunchedEffect
        }
        val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
        runCatching {
            provider.unbindAll()
            camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
        }
    }
    DisposableEffect(Unit) {
        onDispose { runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() } }
    }
    LaunchedEffect(isFlashOn, camera) { runCatching { camera?.cameraControl?.enableTorch(isFlashOn) } }

    fun defaultFrame(size: IntSize) = Rect(
        size.width * 0.12f, size.height * 0.13f, size.width * 0.88f, size.height * 0.87f
    )
    LaunchedEffect(finderSize) {
        if (finderSize != IntSize.Zero && phase == ScanPhase.LIVE) frame.snapTo(defaultFrame(finderSize))
    }

    val backToLive: () -> Unit = {
        work?.cancel()
        photo = null
        lines = emptyList()
        hint = null
        drafts = emptyList()
        sheetReady = false
        reportedStatus = null
        phase = ScanPhase.LIVE
        scope.launch { sweep.snapTo(0f); absorb.snapTo(0f) }
        scope.launch { frame.animateTo(defaultFrame(finderSize), spring(dampingRatio = 0.8f, stiffness = 260f)) }
    }

    /** Reads [bitmap], closes the frame round the receipt, sweeps it, then asks the assistant. */
    fun scan(bitmap: Bitmap, fits: Boolean) {
        work?.cancel()
        photo = bitmap
        photoFits = fits
        lines = emptyList()
        hint = null
        phase = ScanPhase.READING
        work = scope.launch {
            // The scan line runs while the text is being read.
            val idleSweep = launch {
                while (true) {
                    sweep.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
                    sweep.animateTo(0f, tween(1100, easing = FastOutSlowInEasing))
                }
            }
            val ocr = runCatching { recognize(bitmap) }.getOrNull()
            idleSweep.cancel()
            val found = ocr?.textBlocks.orEmpty().flatMap { block ->
                block.lines.mapNotNull { line -> line.boundingBox?.let { FoundLine(it, line.text) } }
            }
            if (found.isEmpty()) {
                hint = context.getString(R.string.camera_no_text)
                phase = ScanPhase.FAILED
                return@launch
            }

            // The frame closes in on the text, then the scan line reveals each line as it passes.
            val mapper = PhotoMapper(bitmap.width, bitmap.height, finderSize, fits)
            val union = found.map { mapper.map(it.box) }.reduce { a, b ->
                Rect(min(a.left, b.left), min(a.top, b.top), max(a.right, b.right), max(a.bottom, b.bottom))
            }
            val pad = 14f * view.resources.displayMetrics.density
            val bounds = Rect(
                (union.left - pad).coerceAtLeast(pad), (union.top - pad).coerceAtLeast(pad),
                (union.right + pad).coerceAtMost(finderSize.width - pad), (union.bottom + pad).coerceAtMost(finderSize.height - pad)
            )
            lines = found
            sweep.snapTo(0f)
            absorb.snapTo(0f)
            launch { frame.animateTo(bounds, spring(dampingRatio = 0.72f, stiffness = 220f)) }
            sweep.animateTo(1f, tween(durationMillis = 1150, easing = LinearEasing))
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

            phase = ScanPhase.THINKING
            // The droplet drops in from the top and the lines of text fly into it.
            launch { absorb.animateTo(1f, tween(durationMillis = 1100, easing = LinearEasing)) }
            when (val result = ReceiptReader.read(context, receiptRows(found)) { reportedStatus = it }) {
                is ReceiptResult.Read -> {
                    drafts = listOf(result.draft)
                    phase = ScanPhase.CONFIRM
                }
                is ReceiptResult.Unreadable -> {
                    hint = context.getString(result.problem.message)
                    phase = ScanPhase.FAILED
                }
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val bitmap = withContext(Dispatchers.IO) { runCatching { decodeScaled(context, uri) }.getOrNull() }
            if (bitmap != null) scan(bitmap, fits = true)
            else {
                hint = context.getString(R.string.camera_no_text)
                phase = ScanPhase.FAILED
            }
        }
    }

    val capture: () -> Unit = capture@{
        if (phase != ScanPhase.LIVE || camera == null) return@capture
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        scope.launch {
            flash.snapTo(0.9f)
            flash.animateTo(0f, tween(durationMillis = 420, easing = FastOutSlowInEasing))
        }
        // The screen freezes on what the viewfinder shows right away; the full photo replaces it when it
        // arrives. Some cameras (emulators among them) never deliver a usable JPEG, so the frame on screen
        // is also the fallback.
        val onScreen = previewView.bitmap
        photo = onScreen
        photoFits = false
        phase = ScanPhase.READING
        work?.cancel()
        work = scope.launch {
            val idleSweep = launch {
                while (true) {
                    sweep.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
                    sweep.animateTo(0f, tween(1100, easing = FastOutSlowInEasing))
                }
            }
            val shot = imageCapture.grab() ?: onScreen
            idleSweep.cancel()
            if (shot != null) scan(shot, fits = false)
            else {
                hint = context.getString(R.string.camera_no_text)
                phase = ScanPhase.FAILED
            }
        }
    }

    // A failed scan clears itself after a moment.
    LaunchedEffect(phase, hint) {
        if (phase == ScanPhase.FAILED) {
            delay(3200)
            if (phase == ScanPhase.FAILED) backToLive()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // 1. Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                UniversalBackButton(onClick = onBackClick)
                Text(
                    text = stringResource(R.string.speed_dial_camera),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
                ModalTopBarButton(
                    icon = if (isFlashOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                    onClick = { isFlashOn = !isFlashOn },
                    contentDescription = stringResource(R.string.camera_action_flash)
                )
            }

            // 2. Viewfinder
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF0F172A), Color(0xFF1E293B), Color(0xFF0F172A))))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f), RoundedCornerShape(28.dp))
                    .onSizeChanged { finderSize = it }
                    .onGloballyPositioned { finderTop = it.positionInRoot().y.toInt() }
            ) {
                if (hasCameraPermission) {
                    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                } else {
                    PermissionPrompt(onGrant = { permissionLauncher.launch(Manifest.permission.CAMERA) })
                }

                // The frozen photo, settling in from a slight zoom.
                val frozen = photo
                androidx.compose.animation.AnimatedVisibility(
                    visible = frozen != null && phase != ScanPhase.LIVE,
                    enter = fadeIn(tween(160)) + scaleIn(initialScale = 1.04f, animationSpec = tween(380, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(220))
                ) {
                    val shown = remember(frozen) { frozen }
                    if (shown != null) {
                        Image(
                            bitmap = shown.asImageBitmap(),
                            contentDescription = null,
                            contentScale = if (photoFits) ContentScale.Fit else ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF0B1220))
                        )
                    }
                }

                ScannerOverlay(
                    phase = phase,
                    frame = { frame.value },
                    sweep = { sweep.value },
                    absorb = { absorb.value },
                    lines = lines,
                    mapper = photo?.let { PhotoMapper(it.width, it.height, finderSize, photoFits) },
                    accent = MaterialTheme.colorScheme.primary,
                    rainbow = rainbow,
                    modifier = Modifier.fillMaxSize()
                )

                // Shutter flash.
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = flash.value }
                        .background(Color.White)
                )

                // The hint at the bottom of the viewfinder.
                val hintText = when (phase) {
                    ScanPhase.LIVE -> stringResource(R.string.camera_guide_align)
                    ScanPhase.READING -> stringResource(R.string.camera_scanning)
                    ScanPhase.FAILED -> hint ?: stringResource(R.string.camera_no_text)
                    else -> null
                }
                AnimatedContent(
                    targetState = hintText,
                    transitionSpec = {
                        (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 2 }) togetherWith
                            (fadeOut(tween(140)) + slideOutVertically(tween(180)) { it / 2 })
                    },
                    label = "cameraHint",
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp, start = 24.dp, end = 24.dp)
                ) { text ->
                    if (text != null) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.5f))
                                .border(0.7.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium, fontSize = 12.5.sp),
                                color = Color.White.copy(alpha = 0.94f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // 3. Controls: gallery, shutter, and switch camera (or retake once a photo is taken).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp, vertical = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundControl(
                    icon = Icons.Outlined.PhotoLibrary,
                    description = stringResource(R.string.camera_action_gallery),
                    enabled = phase == ScanPhase.LIVE || phase == ScanPhase.FAILED,
                    onClick = {
                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                )

                val live = phase == ScanPhase.LIVE
                val shutterScale by animateFloatAsState(
                    targetValue = if (live) 1f else 0.86f,
                    animationSpec = spring(dampingRatio = 0.6f, stiffness = 400f),
                    label = "shutterScale"
                )
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .scale(shutterScale)
                        .clip(CircleShape)
                        .border(3.dp, MaterialTheme.colorScheme.primary.copy(alpha = if (live) 0.45f else 0.2f), CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (live) 1f else 0.45f))
                        .liquidTouch(CircleShape)
                        .clickable(enabled = live && hasCameraPermission, onClick = capture),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DocumentScanner,
                        contentDescription = stringResource(R.string.camera_action_shutter),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }

                AnimatedContent(
                    targetState = live,
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.7f)) togetherWith (fadeOut(tween(120)) + scaleOut(targetScale = 0.7f))
                    },
                    label = "rightControl"
                ) { isLive ->
                    if (isLive) {
                        RoundControl(
                            icon = Icons.Outlined.FlipCameraAndroid,
                            description = stringResource(R.string.camera_action_flip),
                            enabled = hasCameraPermission,
                            onClick = {
                                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                    CameraSelector.LENS_FACING_FRONT
                                } else CameraSelector.LENS_FACING_BACK
                            }
                        )
                    } else {
                        RoundControl(
                            icon = Icons.Outlined.Refresh,
                            description = stringResource(R.string.voice_action_retry),
                            enabled = phase != ScanPhase.CONFIRM,
                            onClick = backToLive
                        )
                    }
                }
            }
        }

        // The assistant's droplet, over everything, growing out of and flying back to the top of the screen.
        val orbDensity = LocalDensity.current
        val orbTop = finderTop + with(orbDensity) { OrbTop.roundToPx() }
        AiOrb(
            visible = phase == ScanPhase.THINKING || phase == ScanPhase.CONFIRM,
            done = phase == ScanPhase.CONFIRM,
            rainbow = rainbow,
            status = rememberCyclingStatus(phase == ScanPhase.THINKING, reportedStatus),
            restTop = orbTop,
            onDoneShown = {
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                sheetReady = true
            },
            pulse = {
                val a = absorb.value
                if (a <= 0f || a >= 1f) 0f else abs(sin(a * min(lines.size, 5) * PI.toFloat()))
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset { IntOffset(0, orbTop) }
        )

        // 4. The same confirmation sheet as voice and the detail view.
        if (phase == ScanPhase.CONFIRM && sheetReady && drafts.isNotEmpty()) {
            AiDraftConfirmation(
                drafts = drafts,
                onRetry = backToLive,
                onFinished = { handled -> if (handled) onDone() else backToLive() }
            )
        }
    }
}

@Composable
private fun RoundControl(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
        modifier = Modifier
            .size(52.dp)
            .liquidTouch(CircleShape)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun PermissionPrompt(onGrant: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Outlined.DocumentScanner, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.camera_permission),
            color = Color.White.copy(alpha = 0.9f),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .clickable(onClick = onGrant)
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Text(stringResource(R.string.camera_permission_grant), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * The guides over the viewfinder: a faint grid, corner brackets that close in on the receipt, a
 * scan line, and the lines of text lighting up as the scan line passes them.
 */
@Composable
private fun ScannerOverlay(
    phase: ScanPhase,
    frame: () -> Rect,
    sweep: () -> Float,
    absorb: () -> Float,
    lines: List<FoundLine>,
    mapper: PhotoMapper?,
    accent: Color,
    rainbow: List<Color>,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "scanner")
    val idleScan by infinite.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "idleScan"
    )
    val cornerPulse by infinite.animateFloat(
        initialValue = 0.65f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Reverse),
        label = "cornerPulse"
    )
    val boxes = remember(lines, mapper) { mapper?.let { m -> lines.map { m.map(it.box) } }.orEmpty() }

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val f = frame().takeIf { it.width > 0f } ?: Rect(w * 0.12f, h * 0.13f, w * 0.88f, h * 0.87f)
        val live = phase == ScanPhase.LIVE

        if (live) {
            val gridColor = Color.White.copy(alpha = 0.06f)
            drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), 1.dp.toPx())
            drawLine(gridColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), 1.dp.toPx())
            drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), 1.dp.toPx())
            drawLine(gridColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), 1.dp.toPx())
        } else {
            // Dim everything outside the frame, so the receipt stands out.
            val dim = Color.Black.copy(alpha = 0.38f)
            drawRect(dim, Offset.Zero, Size(w, f.top))
            drawRect(dim, Offset(0f, f.bottom), Size(w, h - f.bottom))
            drawRect(dim, Offset(0f, f.top), Size(f.left, f.height))
            drawRect(dim, Offset(f.right, f.top), Size(w - f.right, f.height))
        }

        drawRoundRect(
            color = Color.White.copy(alpha = 0.12f),
            topLeft = f.topLeft,
            size = f.size,
            cornerRadius = CornerRadius(20.dp.toPx()),
            style = Stroke(1.dp.toPx())
        )

        // Text lines light up as the scan line passes them.
        val scanY = when (phase) {
            ScanPhase.LIVE -> f.top + f.height * idleScan
            else -> f.top + f.height * sweep()
        }
        if (!live && boxes.isNotEmpty()) {
            val reach = 28.dp.toPx()
            val taken = absorb()
            val orb = Offset(w / 2f, (OrbTop + OrbRadius).toPx())
            val spread = 0.55f
            boxes.forEachIndexed { i, box ->
                val lit = if (phase == ScanPhase.READING) ((scanY - box.top) / reach).coerceIn(0f, 1f) else 1f
                if (lit <= 0f) return@forEachIndexed
                // Once read, each line in turn flies into the droplet, the top ones first.
                val t = (taken * (1f + spread) - spread * i / (boxes.size - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
                val e = FastOutLinearInEasing.transform(t)
                if (e >= 1f) return@forEachIndexed
                val side = if (box.center.x >= orb.x) 1f else -1f
                val cx = box.center.x + (orb.x - box.center.x) * e + side * sin(e * PI.toFloat()) * 26.dp.toPx()
                val cy = box.center.y + (orb.y - box.center.y) * e
                val shrink = 1f - 0.88f * e
                val fade = 1f - ((e - 0.7f) / 0.3f).coerceIn(0f, 1f)
                val grow = 1f + 0.06f * (1f - lit)
                val bw = (box.width * grow + 6.dp.toPx()) * shrink
                val bh = (box.height * grow + 4.dp.toPx()) * shrink
                val tl = Offset(cx - bw / 2f, cy - bh / 2f)
                val radius = CornerRadius(6.dp.toPx() * shrink)
                val color = rainbow[i % rainbow.size]
                drawRoundRect(color.copy(alpha = 0.18f * lit * fade), tl, Size(bw, bh), radius)
                drawRoundRect(color.copy(alpha = 0.6f * lit * fade), tl, Size(bw, bh), radius, style = Stroke(1.2.dp.toPx()))
            }
        }

        // Corner brackets.
        val cornerLen = (min(f.width, f.height) * 0.18f).coerceIn(18.dp.toPx(), 30.dp.toPx())
        val strokeW = 3.dp.toPx()
        val bracket = if (live) Color.White.copy(alpha = cornerPulse) else Color.White.copy(alpha = 1f - 0.75f * absorb())
        fun corner(a: Offset, b: Offset, c: Offset) {
            drawLine(bracket, a, b, strokeW, StrokeCap.Round)
            drawLine(bracket, b, c, strokeW, StrokeCap.Round)
        }
        corner(Offset(f.left, f.top + cornerLen), Offset(f.left, f.top), Offset(f.left + cornerLen, f.top))
        corner(Offset(f.right - cornerLen, f.top), Offset(f.right, f.top), Offset(f.right, f.top + cornerLen))
        corner(Offset(f.left, f.bottom - cornerLen), Offset(f.left, f.bottom), Offset(f.left + cornerLen, f.bottom))
        corner(Offset(f.right - cornerLen, f.bottom), Offset(f.right, f.bottom), Offset(f.right, f.bottom - cornerLen))

        // The scan line, with its glow.
        if (phase == ScanPhase.LIVE || phase == ScanPhase.READING) {
            val glow = 46.dp.toPx()
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, accent.copy(alpha = 0.26f), Color.Transparent),
                    startY = scanY - glow / 2f, endY = scanY + glow / 2f
                ),
                topLeft = Offset(f.left + 6.dp.toPx(), scanY - glow / 2f),
                size = Size(f.width - 12.dp.toPx(), glow)
            )
            drawLine(
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent) + rainbow + listOf(Color.Transparent),
                    startX = f.left, endX = f.right
                ),
                start = Offset(f.left + 6.dp.toPx(), scanY),
                end = Offset(f.right - 6.dp.toPx(), scanY),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * The assistant's droplet over the photo, opening and closing like the voice panel's: it grows out of the
 * top edge, the loading indicator turns inside it, a tick takes its place, and it flies off the top. The
 * status is written under it rather than inside it.
 */
@Composable
private fun AiOrb(
    visible: Boolean,
    done: Boolean,
    rainbow: List<Color>,
    status: AssistantStatus?,
    restTop: Int,
    onDoneShown: () -> Unit,
    pulse: () -> Float,
    modifier: Modifier = Modifier
) {
    // vanish: 1 while it is only a point at the top edge, 0 once grown. lift: how far it has flown off.
    val vanish = remember { Animatable(1f) }
    val spin = remember { Animatable(0f) }
    val tick = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }
    val finished by rememberUpdatedState(onDoneShown)
    var since by remember { mutableStateOf(0L) }
    LaunchedEffect(visible, done) {
        when {
            !visible -> {
                vanish.snapTo(1f); spin.snapTo(0f); tick.snapTo(0f); lift.snapTo(0f)
            }
            !done -> {
                since = System.currentTimeMillis()
                lift.snapTo(0f)
                tick.snapTo(0f)
                launch { vanish.animateTo(0f, tween(durationMillis = 300, easing = FastOutSlowInEasing)) }
                // The indicator starts once the lines of text have flown in.
                delay(750)
                spin.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f))
            }
            else -> {
                launch { vanish.animateTo(0f, tween(durationMillis = 300, easing = FastOutSlowInEasing)) }
                spin.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f))
                // Let the indicator be seen turning for a moment, however quick the answer was.
                val shown = System.currentTimeMillis() - since
                if (shown < 1700L) delay(1700L - shown)
                launch { spin.animateTo(0f, tween(durationMillis = 200, easing = FastOutLinearInEasing)) }
                delay(110)
                tick.animateTo(1f, tween(durationMillis = 230, easing = FastOutSlowInEasing))
                delay(240)
                lift.animateTo(1f, tween(durationMillis = 220, easing = FastOutLinearInEasing))
                finished()
            }
        }
    }
    val loading = rememberExpressiveLoadingState(running = visible)
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    val tickColor = MaterialTheme.colorScheme.onSurface
    val sweepColors = remember(rainbow) { rainbow + rainbow.first() }
    val tickPath = remember { Path() }
    val tickPart = remember { Path() }
    val measure = remember { PathMeasure() }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .size(OrbRadius * 2)
                .graphicsLayer {
                    // Out of the top edge on opening, back out of it on leaving.
                    translationY = -vanish.value * (restTop + OrbRadius.toPx()) -
                        lift.value * (restTop + OrbRadius.toPx() * 2f + 30.dp.toPx())
                    val s = (1f - 0.97f * vanish.value) * (1f + 0.07f * pulse())
                    scaleX = s
                    scaleY = s
                    alpha = 1f - lift.value
                }
        ) {
            val c = size.center
            val r = size.minDimension / 2f
            val inset = 1.5.dp.toPx()
            // A disc ringed in the rainbow, the same droplet as the voice panel's.
            drawCircle(surface, r, c)
            drawCircle(Brush.sweepGradient(sweepColors, c), r - inset, c, style = Stroke(3.dp.toPx()))
            if (spin.value > 0.01f) {
                drawExpressiveLoadingIndicator(
                    state = loading,
                    center = c,
                    diameter = 48.dp.toPx(),
                    sweep = sweepColors,
                    alpha = spin.value.coerceIn(0f, 1f),
                    scale = spin.value
                )
            }
            if (tick.value > 0f) {
                val u = 1.dp.toPx()
                tickPath.reset()
                tickPath.moveTo(c.x - 13f * u, c.y + 1f * u)
                tickPath.lineTo(c.x - 4f * u, c.y + 10f * u)
                tickPath.lineTo(c.x + 14f * u, c.y - 9f * u)
                measure.setPath(tickPath, false)
                tickPart.reset()
                measure.getSegment(0f, measure.length * tick.value, tickPart, true)
                drawPath(tickPart, tickColor, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.height(30.dp).graphicsLayer { alpha = spin.value.coerceIn(0f, 1f) * (1f - lift.value) }) {
            AnimatedContent(
                targetState = status,
                transitionSpec = {
                    (fadeIn(tween(220, delayMillis = 60)) + slideInVertically(tween(260)) { it / 2 }) togetherWith
                        (fadeOut(tween(140)) + slideOutVertically(tween(180)) { -it / 2 })
                },
                label = "orbStatus"
            ) { shown ->
                if (shown != null) {
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            assistantStatusText(shown),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White.copy(alpha = 0.94f)
                        )
                    }
                }
            }
        }
    }
}

/** Maps the photo's pixels onto the viewfinder, cropped to fill it or fitted inside it. */
private class PhotoMapper(photoW: Int, photoH: Int, view: IntSize, fits: Boolean) {
    private val scale = if (fits) min(view.width / photoW.toFloat(), view.height / photoH.toFloat())
    else max(view.width / photoW.toFloat(), view.height / photoH.toFloat())
    private val dx = (view.width - photoW * scale) / 2f
    private val dy = (view.height - photoH * scale) / 2f

    fun map(r: android.graphics.Rect) = Rect(r.left * scale + dx, r.top * scale + dy, r.right * scale + dx, r.bottom * scale + dy)
}

/** The receipt as rows of text: lines at the same height joined left to right with " | ". */
private fun receiptRows(lines: List<FoundLine>): String {
    if (lines.isEmpty()) return ""
    val heights = lines.map { it.box.height() }.sorted()
    val lineHeight = heights[heights.size / 2].coerceAtLeast(1)
    val rows = mutableListOf<MutableList<FoundLine>>()
    lines.sortedBy { it.box.centerY() }.forEach { line ->
        val row = rows.lastOrNull()
        if (row != null && kotlin.math.abs(row.map { it.box.centerY() }.average() - line.box.centerY()) < lineHeight * 0.6) row += line
        else rows += mutableListOf(line)
    }
    return rows.joinToString("\n") { row -> row.sortedBy { it.box.left }.joinToString(" | ") { it.text } }
}

private suspend fun recognize(bitmap: Bitmap): OcrText = suspendCancellableCoroutine { cont ->
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    recognizer.process(InputImage.fromBitmap(bitmap, 0))
        .addOnSuccessListener { cont.resume(it) }
        .addOnFailureListener { cont.resumeWithException(it) }
        .addOnCompleteListener { recognizer.close() }
}

private suspend fun cameraProvider(context: Context): ProcessCameraProvider = suspendCancellableCoroutine { cont ->
    val future = ProcessCameraProvider.getInstance(context)
    future.addListener({
        runCatching { future.get() }.onSuccess { cont.resume(it) }.onFailure { cont.resumeWithException(it) }
    }, ContextCompat.getMainExecutor(context))
}

/** Takes a full photo, or null when the camera fails or takes too long. */
private suspend fun ImageCapture.grab(): Bitmap? = withTimeoutOrNull(5_000) {
    suspendCancellableCoroutine { cont ->
        takePicture(
            Dispatchers.Default.asExecutor(),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bitmap = runCatching { image.use { it.toUprightBitmap() } }
                        .onFailure { Log.w("ReceiptCamera", "Unreadable photo", it) }
                        .getOrNull()
                    if (cont.isActive) cont.resume(bitmap)
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.w("ReceiptCamera", "Capture failed", exception)
                    if (cont.isActive) cont.resume(null)
                }
            }
        )
    }
}

/** The captured frame, turned upright and kept to a size OCR reads comfortably. */
private fun ImageProxy.toUprightBitmap(): Bitmap {
    val raw = toBitmap()
    val rotation = imageInfo.rotationDegrees
    val longest = max(raw.width, raw.height)
    val shrink = if (longest > MaxPhotoSide) MaxPhotoSide / longest.toFloat() else 1f
    if (rotation == 0 && shrink == 1f) return raw
    val matrix = Matrix().apply {
        postScale(shrink, shrink)
        postRotate(rotation.toFloat())
    }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
}

private fun decodeScaled(context: Context, uri: Uri): Bitmap {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val longest = max(info.size.width, info.size.height)
            if (longest > MaxPhotoSide) {
                val s = MaxPhotoSide / longest.toFloat()
                decoder.setTargetSize((info.size.width * s).toInt(), (info.size.height * s).toInt())
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / sample > MaxPhotoSide * 2) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: error("Gambar tidak dapat dibuka")
}

private const val MaxPhotoSide = 2000
