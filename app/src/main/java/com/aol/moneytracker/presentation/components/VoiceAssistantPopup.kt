package com.aol.moneytracker.presentation.components

import android.Manifest
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Animatable
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.aol.moneytracker.BuildConfig
import com.aol.moneytracker.R
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.AppLanguage
import com.aol.moneytracker.util.LanguageManager
import com.aol.moneytracker.util.VoiceAiParser
import com.aol.moneytracker.util.ParsedVoiceTransaction
import com.aol.moneytracker.util.VoiceParser
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Clean, Modern Top Voice Popup & Unified Bottom Confirmation Modal:
 * 1. Appears directly at the TOP of the screen with a single long flowing blue wave extending
 *    down across the top hero section, Google Assistant-style dynamic equalizer bars, and live speech text.
 * 2. Uses real speech recognition only; it never fabricates a transcript.
 * 3. Once the final speech result is ready, opens the unified `TransactionConfirmationBottomSheet`
 *    (`TransactionDetailBottomSheet`) to confirm whether the detected transaction is correct.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceAssistantPopupOverlay(
    visible: Boolean,
    backdrop: GlassBackdrop? = null,
    onDismiss: () -> Unit,
    onConfirmVoiceResult: (com.aol.moneytracker.domain.model.Transaction, Boolean) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val currentLang by LanguageManager.currentLanguage.collectAsState()

    var spokenText by remember { mutableStateOf("") }
    // How loud the voice is above the room, 0 to 1, and how loud the room itself is (in the recognizer's dB).
    var voiceAmplitude by remember { mutableFloatStateOf(0f) }
    var noiseFloor by remember { mutableFloatStateOf(QuietRoomDb) }
    var simJob by remember { mutableStateOf<Job?>(null) }
    var sessionCounter by remember { mutableIntStateOf(0) }

    // Final parsed transaction ready for the Bottom Confirmation Modal
    var finalParsedResult by remember { mutableStateOf<ParsedVoiceTransaction?>(null) }
    // The sheet waits until the panel has finished its "done" motion.
    var sheetReady by remember { mutableStateOf(false) }

    val speechRecognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        } else null
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val startRealSpeechRecognition: () -> Unit = {
        if (speechRecognizer != null && hasAudioPermission) {
            val localeTag = if (currentLang == AppLanguage.ENGLISH) "en-US" else "id-ID"
            val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            runCatching {
                speechRecognizer.startListening(recognizerIntent)
            }
        }
    }

    val beginSession: () -> Unit = {
        spokenText = ""
        finalParsedResult = null
        sheetReady = false
        voiceAmplitude = 0f
        if (hasAudioPermission) {
            startRealSpeechRecognition()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            startRealSpeechRecognition()
        }
    }

    DisposableEffect(speechRecognizer) {
        val listener = object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}

            override fun onBeginningOfSpeech() {
                simJob?.cancel()
            }

            override fun onRmsChanged(rmsdB: Float) {
                if (simJob?.isActive != true) {
                    // The floor drops at once to a quieter room and only creeps up under a steady din.
                    noiseFloor = if (rmsdB < noiseFloor) {
                        rmsdB
                    } else {
                        (noiseFloor + (rmsdB - noiseFloor) * 0.01f).coerceAtMost(LoudestRoomDb)
                    }
                    val level = ((rmsdB - noiseFloor - NoiseMarginDb) / VoiceRangeDb).coerceIn(0f, 1f)
                    // Rise with the voice but settle slowly, so the water does not tremble with every syllable.
                    voiceAmplitude += (level - voiceAmplitude) * if (level > voiceAmplitude) 0.4f else 0.12f
                }
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                if (simJob?.isActive != true) {
                    voiceAmplitude = 0f
                }
            }

            override fun onError(error: Int) {
                // Wait for real speech recognition results, on calm water.
                voiceAmplitude = 0f
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull().orEmpty()
                if (best.isNotBlank()) {
                    simJob?.cancel()
                    spokenText = best
                    voiceAmplitude = 0f
                    // AI parse first (natural phrasing, spoken numbers); the regex
                    // parser takes over whenever the AI route is unavailable.
                    coroutineScope.launch {
                        finalParsedResult = VoiceAiParser.parse(best, BuildConfig.VOICE_AI_API_KEY)
                            ?: VoiceParser.parse(best)
                    }
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (partial.isNotBlank()) {
                    simJob?.cancel()
                    spokenText = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        }

        speechRecognizer?.setRecognitionListener(listener)

        onDispose {
            simJob?.cancel()
            runCatching {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            }
        }
    }

    LaunchedEffect(visible) {
        if (visible) {
            beginSession()
            if (!hasAudioPermission) {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        } else {
            simJob?.cancel()
            voiceAmplitude = 0f
            spokenText = ""
            finalParsedResult = null
            sheetReady = false
            runCatching { speechRecognizer?.stopListening() }
        }
    }

    BackHandler(enabled = visible) {
        simJob?.cancel()
        onDismiss()
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)),
        // Long enough for the panel to flow back up before it is gone.
        exit = fadeOut(animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing)),
        modifier = Modifier
            .fillMaxSize()
            .zIndex(28f)
    ) {
        // 0 while the panel is tucked above the screen, 1 once it has poured all the way down.
        val pour = transition.animateFloat(
            transitionSpec = {
                if (targetState == EnterExitState.Visible) spring(dampingRatio = 0.86f, stiffness = 170f)
                else tween(durationMillis = 320, easing = FastOutSlowInEasing)
            },
            label = "voicePanelPour"
        ) { if (it == EnterExitState.Visible) 1f else 0f }

        Box(modifier = Modifier.fillMaxSize()) {
            // Subtle backdrop scrim (tap anywhere outside to dismiss)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        simJob?.cancel()
                        onDismiss()
                    }
            )

            // ====================================================================
            // 1. TOP POPUP OVERLAY (Single Long Material Wave + Equalizer + Live Text)
            // ====================================================================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                TopVoiceWaveAndEqualizerOverlay(
                    backdrop = backdrop,
                    pour = { pour.value },
                    spokenText = spokenText,
                    voiceAmplitude = voiceAmplitude,
                    open = visible,
                    done = finalParsedResult != null,
                    onDoneShown = { sheetReady = true }
                )
            }

            // ====================================================================
            // 2. BOTTOM MODAL CONFIRMATION (Uses the unified TransactionDetailBottomSheet component)
            // ====================================================================
            finalParsedResult?.takeIf { sheetReady }?.let { parsed ->
                val encodedNote = remember(parsed, spokenText) {
                    val plain = if (spokenText.isNotBlank()) "Input suara: \"$spokenText\"" else ""
                    TransactionRichMetaCodec.encode(emptyList(), null, plain)
                }
                TransactionConfirmationBottomSheet(
                    title = parsed.title,
                    amount = parsed.amount,
                    type = parsed.type,
                    categoryId = parsed.categoryId,
                    note = encodedNote,
                    onDismiss = {
                        simJob?.cancel()
                        onDismiss()
                    },
                    onRetryClick = {
                        beginSession()
                    },
                    onEditDetails = { updatedTx ->
                        simJob?.cancel()
                        onConfirmVoiceResult(updatedTx, true)
                    },
                    onConfirmSave = { updatedTx ->
                        simJob?.cancel()
                        onConfirmVoiceResult(updatedTx, false)
                    }
                )
            }
        }
    }
}

/**
 * Top-of-Screen Seamless Voice Overlay:
 * - Single long Material wave (`1 wave aja tapi panjang`) extending down ~365.dp to cover the top hero section
 *   using standard Material 3 surface colors (`surfaceContainerHigh` / `surfaceContainer`) and subtle `outlineVariant` crest.
 */
@Composable
private fun TopVoiceWaveAndEqualizerOverlay(
    backdrop: GlassBackdrop?,
    pour: () -> Float,
    spokenText: String,
    voiceAmplitude: Float,
    open: Boolean,
    done: Boolean,
    onDoneShown: () -> Unit
) {
    // How far the finished droplet has flown off; at 1 the panel is out of sight.
    val lift = remember { Animatable(0f) }
    val gone by remember { derivedStateOf { lift.value >= 1f } }
    // Nothing waves once it is gone: the sheet above would pay for every frame of it.
    val wavePhase: State<Float> = if (gone) {
        remember { mutableFloatStateOf(0f) }
    } else {
        rememberInfiniteTransition(label = "topSingleVoiceWave").animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "singleWavePhase"
        )
    }

    // Flat while nothing is heard, then as tall as the voice.
    val waveIntensity = animateFloatAsState(
        targetValue = 0.15f + 0.85f * voiceAmplitude,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "singleWaveIntensity"
    )

    val topSurfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val bottomSurfaceColor = MaterialTheme.colorScheme.surfaceContainer
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    // The panel reaches further down as the words take more lines.
    val density = LocalDensity.current
    var wordsHeight by remember { mutableStateOf(0.dp) }
    val rest = animateDpAsState(
        targetValue = maxOf(VoiceWaveRest, wordsHeight + 100.dp),
        animationSpec = spring(dampingRatio = 1f, stiffness = 220f),
        label = "voicePanelRest"
    )

    // Done: the panel gathers into a droplet, a tick is drawn in it, and it flies off upwards.
    val morph = remember { Animatable(0f) }
    val tick = remember { Animatable(0f) }
    val finished by rememberUpdatedState(onDoneShown)
    LaunchedEffect(done) {
        // While closing, whatever is on screen just leaves as it is.
        if (!open) return@LaunchedEffect
        if (done) {
            launch { morph.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 340f)) }
            delay(210)
            tick.animateTo(1f, tween(durationMillis = 150, easing = FastOutSlowInEasing))
            delay(200)
            lift.animateTo(1f, tween(durationMillis = 200, easing = FastOutLinearInEasing))
            finished()
        } else {
            tick.snapTo(0f)
            launch { lift.animateTo(0f, tween(durationMillis = 260)) }
            morph.animateTo(0f, spring(dampingRatio = 1f, stiffness = 170f))
        }
    }
    val dropY = WindowInsets.statusBars.getTop(density) + with(density) { 76.dp.toPx() }
    fun waveState() = VoiceWaveState(
        phase = wavePhase.value,
        intensity = waveIntensity.value,
        rest = rest.value * pour(),
        morph = morph.value,
        lift = lift.value,
        dropY = dropY
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { /* Consume taps on top overlay */ }
    ) {
        // One long wave across the top of the screen, its lower part liquid glass.
        val isDark = MoneyTrackerTheme.colors.isDark
        val palette = voiceColors(isDark)
        if (!gone) VoiceGlassWave(
            backdrop = backdrop,
            wave = { waveState() },
            surfaceTop = topSurfaceColor,
            surfaceBottom = bottomSurfaceColor,
            ribbon = listOf(palette[0], palette[2], palette[3], palette[4], palette[5]),
            isDark = isDark,
            modifier = Modifier
                .fillMaxWidth()
                // Read while measuring, so the growth does not recompose.
                .layout { measurable, constraints ->
                    val height = (rest.value * pour().coerceAtLeast(1f) + VoiceWaveRoom).roundToPx()
                    val placeable = measurable.measure(
                        constraints.copy(minHeight = height, maxHeight = height)
                    )
                    layout(placeable.width, height) { placeable.place(0, 0) }
                }
        ) { state ->
            // Without the glass shader: the same wave, solid.
            val w = size.width
            val baseY = state.rest.toPx()
            val maxAmp = VoiceWaveSwing.toPx() * state.intensity
            val freq = 1.3f * (2f * PI.toFloat() / w)
            val fillPath = Path()
            val crestPath = Path()
            fillPath.moveTo(0f, 0f)
            fillPath.lineTo(0f, baseY)
            val steps = 80
            for (i in 0..steps) {
                val x = i * w / steps
                val y = baseY + (
                    0.70f * sin(x * freq + state.phase) +
                        0.30f * cos(x * freq * 1.85f - state.phase)
                    ) * maxAmp
                fillPath.lineTo(x, y)
                if (i == 0) crestPath.moveTo(x, y) else crestPath.lineTo(x, y)
            }
            fillPath.lineTo(w, 0f)
            fillPath.close()
            if (state.morph > 0f) {
                // Gathered: a plain disc stands in for the glass droplet.
                val radius = VoiceDropRadius.toPx()
                val centre = Offset(w / 2f, state.dropY - voiceDropRise(state))
                drawCircle(topSurfaceColor, radius, centre, alpha = state.morph.coerceIn(0f, 1f) * (1f - state.lift))
                return@VoiceGlassWave
            }
            drawPath(fillPath, Brush.verticalGradient(listOf(topSurfaceColor, bottomSurfaceColor)))
            drawPath(
                path = crestPath,
                color = outlineColor.copy(alpha = 0.55f),
                style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        val tickColor = MaterialTheme.colorScheme.onSurface
        val tickPath = remember { Path() }
        val tickPart = remember { Path() }
        val measure = remember { PathMeasure() }
        Canvas(Modifier.matchParentSize()) {
            if (tick.value <= 0f) return@Canvas
            val state = waveState()
            val x = size.width / 2f
            val y = state.dropY - voiceDropRise(state)
            val unit = 1.dp.toPx()
            tickPath.reset()
            tickPath.moveTo(x - 13f * unit, y + 1f * unit)
            tickPath.lineTo(x - 4f * unit, y + 10f * unit)
            tickPath.lineTo(x + 14f * unit, y - 9f * unit)
            measure.setPath(tickPath, false)
            tickPart.reset()
            measure.getSegment(0f, measure.length * tick.value, tickPart, true)
            drawPath(
                path = tickPart,
                color = tickColor,
                alpha = (1f - state.lift * 1.8f).coerceIn(0f, 1f),
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Clean Floating Equalizer & Live Speech Text centered inside the single long wave
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { wordsHeight = with(density) { it.height.toDp() } }
                .statusBarsPadding()
                .padding(top = 96.dp, bottom = 56.dp, start = 24.dp, end = 24.dp)
                // The words ride down with the glass and only show once there is room for them.
                .graphicsLayer {
                    val poured = pour().coerceIn(0f, 1f)
                    val gathered = morph.value.coerceIn(0f, 1f)
                    alpha = ((poured - 0.5f) / 0.5f).coerceIn(0f, 1f) * (1f - gathered * 2.4f).coerceAtLeast(0f)
                    // The words are drawn up into the droplet.
                    scaleX = 1f - 0.3f * gathered
                    scaleY = scaleX
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    translationY = -(1f - poured) * 90.dp.toPx() - gathered * 30.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Live Speech-to-Text ("Tulisan Hasil")
            AnimatedContent(
                targetState = spokenText,
                transitionSpec = {
                    fadeIn(tween(150)) togetherWith fadeOut(tween(100))
                },
                label = "topLiveSpeechText"
            ) { currentText ->
                if (currentText.isBlank()) {
                    Text(
                        text = stringResource(R.string.voice_status_listening),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 20.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                        textAlign = TextAlign.Center
                    )
                } else {
                    val highlightColor = MaterialTheme.colorScheme.primary
                    val annotated = remember(currentText, highlightColor) {
                        buildHighlightedVoiceAnnotatedString(
                            text = currentText,
                            highlightColor = highlightColor
                        )
                    }
                    Text(
                        text = annotated,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 24.sp,
                            lineHeight = 32.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

// The recognizer reports roughly -2 to 10 dB; a silent room already sits a few dB up that scale.
private const val QuietRoomDb = 2f
private const val LoudestRoomDb = 5f
private const val NoiseMarginDb = 1.5f
private const val VoiceRangeDb = 6f

/** The voice colours, mirrored around the green in the middle. */
private fun voiceColors(isDark: Boolean): List<Color> {
    val half = if (isDark) {
        listOf(0xFF60A5FA, 0xFFA8C7FA, 0xFF38BDF8, 0xFFFB7185, 0xFFFBBF24, 0xFF4ADE80)
    } else {
        listOf(0xFF3B82F6, 0xFF0B57D0, 0xFF0284C7, 0xFFE11D48, 0xFFD97706, 0xFF15803D)
    }.map { Color(it) }
    return half + half.dropLast(1).reversed()
}

private fun buildHighlightedVoiceAnnotatedString(
    text: String,
    highlightColor: Color
) = buildAnnotatedString {
    val numberOrUnitRegex = Regex("""(?i)(\d+(?:[.,]\d+)?\s*(?:juta|jt|ribu|rb|k|thousand|million)?|rp\.?\s*\d+)""")
    var lastIdx = 0
    for (match in numberOrUnitRegex.findAll(text)) {
        if (match.range.first > lastIdx) {
            append(text.substring(lastIdx, match.range.first))
        }
        withStyle(
            SpanStyle(
                color = highlightColor,
                fontWeight = FontWeight.ExtraBold
            )
        ) {
            append(match.value)
        }
        lastIdx = match.range.last + 1
    }
    if (lastIdx < text.length) {
        append(text.substring(lastIdx))
    }
}
