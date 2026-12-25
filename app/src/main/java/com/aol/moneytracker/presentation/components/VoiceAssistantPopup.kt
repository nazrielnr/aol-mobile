@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.aol.moneytracker.presentation.components

import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.foundation.shape.RoundedCornerShape
import com.aol.moneytracker.ai.AssistantChoice
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.os.Build
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.composed
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.aol.moneytracker.R
import com.aol.moneytracker.ai.AssistantEvent
import com.aol.moneytracker.ai.AssistantSession
import com.aol.moneytracker.ai.PendingChange
import com.aol.moneytracker.ai.AssistantStatus
import com.aol.moneytracker.ai.TransactionDraft
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.AppLanguage
import com.aol.moneytracker.util.LanguageManager
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Where a voice conversation is. */
private enum class VoicePhase {
    /** The panel is open and the microphone is on. */
    LISTENING,

    /** The panel is open with a text field instead of the microphone. */
    TYPING,

    /** The panel has gathered into the droplet, the loading indicator turning inside it. */
    THINKING,

    /** The panel has poured open again with the assistant's words. */
    ANSWER,

    /** A transaction to confirm: the droplet ticks, flies off, and the sheet comes up. */
    CONFIRM
}

/**
 * The voice assistant:
 * 1. A liquid glass panel pours down from the top and listens (or takes typing).
 * 2. When the words are in, it gathers into a droplet with Material 3 Expressive's loading
 *    indicator turning inside its rainbow, and a line under it saying what is going on.
 * 3. A transaction ends in a tick and the confirmation sheet; an answer pours the panel open again
 *    with the words streaming in, ready for the next question.
 */
@Composable
fun VoiceAssistantPopupOverlay(
    visible: Boolean,
    backdrop: GlassBackdrop? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val currentLang by LanguageManager.currentLanguage.collectAsState()

    var phase by remember { mutableStateOf(VoicePhase.LISTENING) }
    var spokenText by remember { mutableStateOf("") }
    var answerText by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var notHeard by remember { mutableStateOf(false) }
    var reportedStatus by remember { mutableStateOf<AssistantStatus?>(null) }
    var drafts by remember { mutableStateOf<List<TransactionDraft>>(emptyList()) }
    var changes by remember { mutableStateOf<List<PendingChange>>(emptyList()) }
    var choices by remember { mutableStateOf<List<AssistantChoice>>(emptyList()) }
    var blocks by remember { mutableStateOf<List<com.aol.moneytracker.ai.UiBlock>>(emptyList()) }
    var draftsAfterChanges by remember { mutableStateOf<List<TransactionDraft>>(emptyList()) }
    var sheetReady by remember { mutableStateOf(false) }
    var session by remember { mutableStateOf<AssistantSession?>(null) }
    var askJob by remember { mutableStateOf<Job?>(null) }
    // How loud the voice is above the room, 0 to 1, and how loud the room itself is (in the recognizer's dB).
    var voiceAmplitude by remember { mutableFloatStateOf(0f) }
    var noiseFloor by remember { mutableFloatStateOf(QuietRoomDb) }

    val speechRecognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        } else null
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val startListening: () -> Unit = {
        if (speechRecognizer == null || !hasAudioPermission) {
            notHeard = true
        } else {
            val localeTag = if (currentLang == AppLanguage.ENGLISH) "en-US" else "id-ID"
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                // Wait out a short pause before deciding the user is done, in case they carry on.
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                // Indonesian and English both stay open, so a sentence in either, or a mix of the two
                // ("beli coffee latte 35 ribu"), is heard. The app's language only decides which goes first.
                val both = arrayListOf("id-ID", "en-US").also { if (localeTag == "en-US") it.reverse() }
                putExtra(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES, both)
                if (Build.VERSION.SDK_INT >= 33) {
                    putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, both)
                }
                if (Build.VERSION.SDK_INT >= 34) {
                    putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_QUICK_RESPONSE)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, both)
                }
            }
            runCatching { speechRecognizer.startListening(intent) }.onFailure { notHeard = true }
        }
    }
    val stopListening: () -> Unit = { runCatching { speechRecognizer?.cancel() } }

    /** Back to an open panel with the microphone on; the conversation is kept. */
    val listen: () -> Unit = {
        askJob?.cancel()
        spokenText = ""
        answerText = ""
        isError = false
        notHeard = false
        drafts = emptyList()
        changes = emptyList()
        choices = emptyList()
        blocks = emptyList()
        draftsAfterChanges = emptyList()
        sheetReady = false
        voiceAmplitude = 0f
        reportedStatus = null
        phase = VoicePhase.LISTENING
        startListening()
    }

    /** Hands what was said or typed to the assistant. */
    val submitAs: (String, String?) -> Unit = submit@{ text, shown ->
        val words = text.trim()
        if (words.isBlank()) return@submit
        stopListening()
        spokenText = shown?.trim()?.takeIf { it.isNotBlank() } ?: words
        answerText = ""
        choices = emptyList()
        blocks = emptyList()
        isError = false
        notHeard = false
        voiceAmplitude = 0f
        reportedStatus = null
        phase = VoicePhase.THINKING
        val activeSession = session ?: AssistantSession(context).also { session = it }
        askJob?.cancel()
        askJob = scope.launch {
            activeSession.ask(words).collect { event ->
                when (event) {
                    is AssistantEvent.Status -> reportedStatus = event.status
                    is AssistantEvent.TextDelta -> {
                        answerText += event.text
                        if (phase == VoicePhase.THINKING) {
                            phase = VoicePhase.ANSWER
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    }
                    is AssistantEvent.Answer -> {
                        answerText = event.text
                        if (phase != VoicePhase.ANSWER) {
                            phase = VoicePhase.ANSWER
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    }
                    is AssistantEvent.Proposal -> {
                        changes = emptyList()
                        if (com.aol.moneytracker.presentation.screens.wallet.WalletStateHolder.let { it.isLoaded && it.wallets.isEmpty() }) {
                            // Saved now it would belong to no account and never show in a balance.
                            android.widget.Toast.makeText(context, R.string.wallet_empty_message, android.widget.Toast.LENGTH_LONG).show()
                            com.aol.moneytracker.AddWalletActivity.start(context)
                            onDismiss()
                        } else {
                            drafts = event.drafts
                            phase = VoicePhase.CONFIRM
                        }
                    }
                    is AssistantEvent.Changes -> {
                        drafts = emptyList()
                        changes = event.changes
                        draftsAfterChanges = event.then
                        phase = VoicePhase.CONFIRM
                    }
                    is AssistantEvent.Blocks -> blocks = event.blocks
                    is AssistantEvent.Choices -> {
                        answerText = event.question
                        choices = event.options
                        isError = false
                        phase = VoicePhase.ANSWER
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    is AssistantEvent.Failure -> {
                        answerText = event.message
                        isError = true
                        phase = VoicePhase.ANSWER
                    }
                }
            }
        }
    }

    val submit: (String) -> Unit = { submitAs(it, null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted && phase == VoicePhase.LISTENING) startListening() else if (!granted) notHeard = true
    }

    val latestSubmit by rememberUpdatedState(submit)
    val latestPhase by rememberUpdatedState(phase)
    DisposableEffect(speechRecognizer) {
        val listener = object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                if (latestPhase != VoicePhase.LISTENING) return
                // The floor drops at once to a quieter room and only creeps up under a steady din.
                noiseFloor = if (rmsdB < noiseFloor) rmsdB
                else (noiseFloor + (rmsdB - noiseFloor) * 0.01f).coerceAtMost(LoudestRoomDb)
                val level = ((rmsdB - noiseFloor - NoiseMarginDb) / VoiceRangeDb).coerceIn(0f, 1f)
                // Rise with the voice but settle slowly, so the water does not tremble with every syllable.
                voiceAmplitude += (level - voiceAmplitude) * if (level > voiceAmplitude) 0.4f else 0.12f
            }

            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                voiceAmplitude = 0f
            }

            override fun onError(error: Int) {
                voiceAmplitude = 0f
                if (latestPhase != VoicePhase.LISTENING) return
                // Whatever was heard before the error is still worth answering.
                if (spokenText.isNotBlank()) latestSubmit(spokenText) else notHeard = true
            }

            override fun onResults(results: Bundle?) {
                if (latestPhase != VoicePhase.LISTENING) return
                val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (best.isNotBlank()) latestSubmit(best)
                else if (spokenText.isNotBlank()) latestSubmit(spokenText)
                else notHeard = true
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (latestPhase != VoicePhase.LISTENING) return
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                if (partial.isNotBlank()) spokenText = partial
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
        speechRecognizer?.setRecognitionListener(listener)
        onDispose {
            runCatching {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            }
        }
    }

    LaunchedEffect(visible) {
        if (visible) {
            session = AssistantSession(context)
            listen()
            if (!hasAudioPermission && speechRecognizer != null) {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        } else {
            askJob?.cancel()
            stopListening()
            session = null
            voiceAmplitude = 0f
            drafts = emptyList()
            changes = emptyList()
            draftsAfterChanges = emptyList()
            sheetReady = false
        }
    }

    val close: () -> Unit = {
        askJob?.cancel()
        stopListening()
        onDismiss()
    }
    BackHandler(enabled = visible) { close() }

    val scrimAlpha = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (visible) 0.42f else 0f,
        animationSpec = tween(durationMillis = if (visible) 200 else 300),
        label = "voiceScrim"
    )
    // Kept on screen for as long as the panel takes to gather into its droplet and fly off. This is
    // done by hand: a transition that changes nothing visible, as a scale of 1 does, ends at once.
    // The glass elsewhere eases down while voice is open and back up when it closes, never a jump.
    LaunchedEffect(visible) {
        // On closing the glass waits until the panel is mostly gone: the panel's own glass and
        // the page's glass coming back are the two heaviest things, and they should not peak together.
        if (!visible) delay(200)
        androidx.compose.animation.core.animate(
            initialValue = GlassBudget.level,
            targetValue = if (visible) 1f else 0f,
            animationSpec = tween(if (visible) 320 else 360, easing = FastOutSlowInEasing)
        ) { value, _ -> GlassBudget.level = value }
    }
    val keepShowing = remember { mutableStateOf(visible) }
    LaunchedEffect(visible) {
        if (visible) keepShowing.value = true else {
            delay(420)
            keepShowing.value = false
        }
    }
    if (visible || keepShowing.value) Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(28f)
    ) {
        // The panel no longer pours down from above: it opens out of the droplet and closes back into it.
        val pour = remember { mutableFloatStateOf(1f) }

        androidx.compose.runtime.CompositionLocalProvider(LocalGlassExempt provides true) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Scrim: tap anywhere outside to close.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind { drawRect(Color.Black.copy(alpha = scrimAlpha.value)) }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = close
                    )
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                VoicePanel(
                    backdrop = backdrop,
                    pour = { pour.value },
                    open = visible,
                    phase = phase,
                    spokenText = spokenText,
                    answerText = answerText,
                    choices = choices,
                    blocks = blocks,
                    onAsk = { submitAs(it, null) },
                    onChoose = { choice ->
                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        submitAs(choice.reply, choice.label)
                    },
                    isError = isError,
                    notHeard = notHeard,
                    status = rememberCyclingStatus(phase == VoicePhase.THINKING, reportedStatus),
                    voiceAmplitude = voiceAmplitude,
                    onConfirmShown = {
                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        sheetReady = true
                    },
                    onAskAgain = listen,
                    onType = {
                        stopListening()
                        notHeard = false
                        answerText = ""
                        phase = VoicePhase.TYPING
                    },
                    onSubmitTyped = submit
                )
            }

            if (phase == VoicePhase.CONFIRM && sheetReady && changes.isNotEmpty()) {
                AiChangeConfirmation(
                    changes = changes,
                    onRetry = {
                        session?.reportOutcome("Pengguna menolak usulan perubahan tadi (belum diterapkan) dan ingin mengulang atau memperbaikinya.")
                        listen()
                    },
                    onFinished = { outcome ->
                        when (outcome) {
                            ChangeOutcome.APPLIED -> {
                                session?.reportOutcome("Pengguna menyetujui dan perubahan tadi sudah diterapkan.")
                                if (draftsAfterChanges.isNotEmpty()) {
                                    drafts = draftsAfterChanges
                                    draftsAfterChanges = emptyList()
                                    changes = emptyList()
                                } else close()
                            }
                            ChangeOutcome.PARTLY_FAILED -> {
                                session?.reportOutcome("Pengguna menyetujui perubahan tadi tetapi sebagian gagal diterapkan.")
                                close()
                            }
                            ChangeOutcome.CANCELLED -> {
                                session?.reportOutcome("Pengguna membatalkan usulan perubahan tadi; tidak ada yang diubah.")
                                close()
                            }
                        }
                    }
                )
            } else if (phase == VoicePhase.CONFIRM && sheetReady && drafts.isNotEmpty()) {
                AiDraftConfirmation(
                    drafts = drafts,
                    onRetry = {
                        session?.reportOutcome("Pengguna menolak usulan transaksi tadi (belum disimpan) dan ingin mengulang atau memperbaikinya.")
                        listen()
                    },
                    onFinished = { handled ->
                        session?.reportOutcome(
                            if (handled) "Pengguna menyimpan atau mengedit usulan transaksi tadi."
                            else "Pengguna menutup usulan transaksi tadi tanpa menyimpan."
                        )
                        close()
                    }
                )
            }
        }
        }
    }
}

/**
 * The panel across the top: one long wave of liquid glass that listens, gathers into a droplet
 * while the assistant works, and pours open again to show its answer.
 */
@Composable
private fun VoicePanel(
    backdrop: GlassBackdrop?,
    pour: () -> Float,
    open: Boolean,
    phase: VoicePhase,
    spokenText: String,
    answerText: String,
    choices: List<AssistantChoice>,
    blocks: List<com.aol.moneytracker.ai.UiBlock>,
    onAsk: (String) -> Unit,
    onChoose: (AssistantChoice) -> Unit,
    isError: Boolean,
    notHeard: Boolean,
    status: AssistantStatus?,
    voiceAmplitude: Float,
    onConfirmShown: () -> Unit,
    onAskAgain: () -> Unit,
    onType: () -> Unit,
    onSubmitTyped: (String) -> Unit
) {
    // How far the finished droplet has flown off; at 1 the panel is out of sight.
    val lift = remember { Animatable(0f) }
    val gone by remember { derivedStateOf { lift.value >= 1f } }
    // Nothing waves once it is gone: the sheet above would pay for every frame of it.
    val wavePhase: State<Float> = if (gone) {
        remember { mutableFloatStateOf(0f) }
    } else {
        rememberInfiniteTransition(label = "voiceWave").animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "voiceWavePhase"
        )
    }

    // Flat while nothing is heard, then as tall as the voice.
    val waveIntensity = animateFloatAsState(
        targetValue = 0.15f + 0.85f * voiceAmplitude,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "voiceWaveIntensity"
    )

    val topSurfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val bottomSurfaceColor = MaterialTheme.colorScheme.surfaceContainer
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    // The panel reaches further down as the words take more lines.
    val density = LocalDensity.current
    var wordsHeight by remember { mutableStateOf(0.dp) }
    // The droplet needs the room at the top while it listens or thinks; an answer takes it back.
    val wordsTop by animateDpAsState(
        when (phase) {
            VoicePhase.ANSWER -> 20.dp
            // Listening with nothing yet: a little higher, so it keeps off the liquid below.
            VoicePhase.LISTENING -> 68.dp
            else -> 96.dp
        },
        spring(dampingRatio = 1f, stiffness = 520f), label = "wordsTop"
    )
    // What the answer may take before it has to scroll: the screen minus the status bar, the glass
    // edge below, the chips and the user's bubble.
    val maxBody = (with(density) { androidx.compose.ui.platform.LocalView.current.rootView.height.toDp() } -
        with(density) { WindowInsets.statusBars.getTop(density).toDp() } - 20.dp - 24.dp -
        WaveBelowWords - NavClearance - 52.dp - 20.dp).coerceAtLeast(140.dp)
    // The glass edge sits right under the words and follows them with no spring of its own: the words'
    // own size animation does the easing, so the edge never trails behind the chips.
    val rest = rememberUpdatedState(maxOf(VoiceWaveRest, wordsHeight + WaveBelowWords))

    // morph: the panel gathered into a droplet. spin: the loading indicator inside it. tick: the check.
    // It starts gathered, as the droplet, and opens out into the panel.
    val morph = remember { Animatable(1f) }
    // expand: the droplet stretched sideways to carry the words of what the assistant is doing.
    val expand = remember { Animatable(0f) }
    // 0 while open, 1 once it has melted away on closing.
    // Starts gone, at the top centre: the panel opens out of that point and closes back into it.
    val vanish = remember { Animatable(1f) }
    val spin = remember { Animatable(0f) }
    val tick = remember { Animatable(0f) }
    var thinkingSince by remember { mutableLongStateOf(0L) }
    val confirmShown by rememberUpdatedState(onConfirmShown)
    LaunchedEffect(phase) {
        // While closing, whatever is on screen just leaves as it is.
        if (!open) return@LaunchedEffect
        when (phase) {
            VoicePhase.THINKING -> {
                thinkingSince = System.currentTimeMillis()
                tick.snapTo(0f)
                launch { lift.animateTo(0f, tween(220)) }
                launch {
                    delay(140)
                    spin.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f))
                }
                morph.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 340f))
            }
            VoicePhase.CONFIRM -> {
                launch { expand.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = 500f)) }
                // Let the indicator be seen turning for a moment, however quick the answer was.
                launch { spin.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f)) }
                morph.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 340f))
                val shown = System.currentTimeMillis() - thinkingSince
                if (shown < MinSpinMillis) delay(MinSpinMillis - shown)
                // The indicator shrinks away as the tick is drawn in its place.
                launch { spin.animateTo(0f, tween(durationMillis = 200, easing = FastOutLinearInEasing)) }
                delay(110)
                tick.animateTo(1f, tween(durationMillis = 230, easing = FastOutSlowInEasing))
                delay(240)
                lift.animateTo(1f, tween(durationMillis = 220, easing = FastOutLinearInEasing))
                confirmShown()
            }
            else -> {
                // The pill that carried the words goes back to a droplet, so the next question starts with
                // the spinner alone instead of the old words still showing.
                launch { expand.animateTo(0f, spring(dampingRatio = 1f, stiffness = 500f)) }
                launch { spin.animateTo(0f, tween(durationMillis = 180)) }
                tick.snapTo(0f)
                launch { lift.animateTo(0f, tween(durationMillis = 260)) }
                if (vanish.value > 0f) {
                    // Opening: the close played backwards, out of the top centre with no droplet seen.
                    launch { vanish.animateTo(0f, tween(durationMillis = 300, easing = FastOutSlowInEasing)) }
                    morph.animateTo(0f, spring(dampingRatio = 1f, stiffness = 420f))
                } else {
                    morph.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = 560f))
                }
            }
        }
    }
    // The words stay put while the droplet shrinks back, so they do not blink out first.
    var pillText by remember { mutableStateOf("") }
    val statusText = status?.let { assistantStatusText(it) }
    if (statusText != null) pillText = statusText
    val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
    val pillStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp, letterSpacing = 0.1.sp)
    val pillTextWidth = animateFloatAsState(
        targetValue = remember(pillText, pillStyle) { textMeasurer.measure(pillText, pillStyle).size.width.toFloat() },
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 600f),
        label = "pillTextWidth"
    ).value
    val wantsWords = open && phase == VoicePhase.THINKING && statusText != null
    LaunchedEffect(wantsWords) {
        if (wantsWords) {
            // After the indicator has taken its place.
            delay(550)
            expand.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 380f))
        } else if (phase == VoicePhase.THINKING) {
            expand.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = 420f))
        }
    }
    LaunchedEffect(open) {
        if (open) return@LaunchedEffect
        // Closing: the panel draws back into the droplet, which then flies off the top.
        launch { expand.animateTo(0f, tween(180)) }
        launch { spin.animateTo(0f, tween(160)) }
        // Opening backwards: the panel draws in towards the top centre, melting away as it goes,
        // and no droplet is left behind.
        launch { vanish.animateTo(1f, tween(durationMillis = 340, easing = FastOutSlowInEasing)) }
        morph.animateTo(1f, spring(dampingRatio = 1f, stiffness = 420f))
    }
    val dropY = WindowInsets.statusBars.getTop(density) + with(density) { 76.dp.toPx() }
    fun waveState() = VoiceWaveState(
        phase = wavePhase.value,
        intensity = waveIntensity.value,
        rest = rest.value * pour(),
        morph = morph.value,
        lift = lift.value,
        // Closing: the droplet slides up into the top-centre corner of the screen as it shrinks to nothing.
        dropY = dropY * (1f - vanish.value),
        dropScale = 1f - 0.97f * vanish.value,
        pill = with(density) { pillHalfExtra(expand.value, pillTextWidth) }
    )

    val isDark = MoneyTrackerTheme.colors.isDark
    val palette = voiceColors(isDark)
    val ribbon = listOf(palette[0], palette[2], palette[3], palette[4], palette[5])
    val loading = rememberExpressiveLoadingState(running = phase == VoicePhase.THINKING || phase == VoicePhase.CONFIRM)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = 1f - ((vanish.value - 0.2f) / 0.8f).coerceIn(0f, 1f)
                // Fades each drawing on its own instead of copying the whole panel, glass shader
                // included, into one more full-size buffer on every frame of the fade.
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { /* Taps on the panel stay on the panel. */ }
    ) {
        if (!gone) VoiceGlassWave(
            backdrop = backdrop,
            wave = { waveState() },
            surfaceTop = topSurfaceColor,
            surfaceBottom = bottomSurfaceColor,
            ribbon = ribbon,
            isDark = isDark,
            modifier = Modifier
                .fillMaxWidth()
                // Read while measuring, so the growth does not recompose.
                .layout { measurable, constraints ->
                    // Rounded up to whole steps: the glass is rebuilt as a GPU buffer at every new size,
                    // and a height that creeps up by a pixel each frame piles buffers up until the GPU runs dry.
                    val step = 64.dp.roundToPx()
                    val wanted = (rest.value * pour().coerceAtLeast(1f) + VoiceWaveRoom).roundToPx()
                    val height = (wanted + step - 1) / step * step
                    val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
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
                val y = baseY + (0.70f * sin(x * freq + state.phase) + 0.30f * cos(x * freq * 1.85f - state.phase)) * maxAmp
                fillPath.lineTo(x, y)
                if (i == 0) crestPath.moveTo(x, y) else crestPath.lineTo(x, y)
            }
            fillPath.lineTo(w, 0f)
            fillPath.close()
            if (state.morph > 0f) {
                // Gathered: a disc ringed in the rainbow stands in for the glass droplet.
                val radius = (VoiceDropRadius.toPx() * state.dropScale).coerceAtLeast(0.5f)
                val centre = Offset(w / 2f, state.dropY - voiceDropRise(state))
                val fade = state.morph.coerceIn(0f, 1f) * (1f - state.lift)
                val corner = androidx.compose.ui.geometry.CornerRadius(radius)
                val left = centre.x - radius - state.pill
                val pillSize = androidx.compose.ui.geometry.Size(2f * (radius + state.pill), 2f * radius)
                drawRoundRect(topSurfaceColor, Offset(left, centre.y - radius), pillSize, corner, alpha = fade)
                val inset = 1.5.dp.toPx()
                drawRoundRect(
                    Brush.sweepGradient(ribbon + ribbon.first(), centre),
                    Offset(left + inset, centre.y - radius + inset),
                    androidx.compose.ui.geometry.Size(pillSize.width - 2 * inset, pillSize.height - 2 * inset),
                    androidx.compose.ui.geometry.CornerRadius(radius - inset), alpha = fade,
                    style = Stroke(width = 3.dp.toPx())
                )
                return@VoiceGlassWave
            }
            drawPath(fillPath, Brush.verticalGradient(listOf(topSurfaceColor, bottomSurfaceColor)))
            drawPath(crestPath, outlineColor.copy(alpha = 0.55f), style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round))
        }

        // The loading indicator and the tick, drawn inside the droplet.
        val tickColor = MaterialTheme.colorScheme.onSurface
        val indicatorColors = remember(ribbon) { ribbon + ribbon.first() }
        val tickPath = remember { Path() }
        val tickPart = remember { Path() }
        val measure = remember { PathMeasure() }
        Canvas(Modifier.matchParentSize()) {
            val state = waveState()
            // The indicator keeps the left end of the droplet as it stretches.
            val centre = Offset(size.width / 2f - state.pill, state.dropY - voiceDropRise(state))
            val fade = (1f - state.lift * 1.8f).coerceIn(0f, 1f)
            if (spin.value > 0.01f) {
                drawExpressiveLoadingIndicator(
                    state = loading,
                    center = centre,
                    diameter = 48.dp.toPx(),
                    sweep = indicatorColors,
                    alpha = spin.value.coerceIn(0f, 1f) * fade,
                    scale = spin.value
                )
            }
            if (tick.value <= 0f) return@Canvas
            val unit = 1.dp.toPx()
            tickPath.reset()
            tickPath.moveTo(centre.x - 13f * unit, centre.y + 1f * unit)
            tickPath.lineTo(centre.x - 4f * unit, centre.y + 10f * unit)
            tickPath.lineTo(centre.x + 14f * unit, centre.y - 9f * unit)
            measure.setPath(tickPath, false)
            tickPart.reset()
            measure.getSegment(0f, measure.length * tick.value, tickPart, true)
            drawPath(
                path = tickPart,
                color = tickColor,
                alpha = fade,
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // What the assistant is doing, written inside the droplet, which stretches to hold it.
        StatusInPill(
            text = pillText,
            textWidthPx = pillTextWidth,
            expand = { expand.value },
            dropYPx = dropY,
            visible = { ((morph.value - 0.6f) / 0.4f).coerceIn(0f, 1f) * (1f - lift.value * 3f).coerceIn(0f, 1f) * spin.value.coerceIn(0f, 1f) }
        )

        // The words inside the panel.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { wordsHeight = with(density) { it.height.toDp() } }
                .statusBarsPadding()
                .padding(top = wordsTop, bottom = 24.dp, start = 24.dp, end = 24.dp)
                // The words ride down with the glass and only show once there is room for them.
                .graphicsLayer {
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    val poured = pour().coerceIn(0f, 1f)
                    val gathered = morph.value.coerceIn(0f, 1f)
                    // The words show only once the panel is nearly open, and hold still then: they are drawn up
                    // into the droplet only while it is mostly gathered, so nothing slides under the eye.
                    alpha = ((poured - 0.5f) / 0.5f).coerceIn(0f, 1f) * ((0.3f - gathered) / 0.25f).coerceIn(0f, 1f)
                    val drawn = ((gathered - 0.25f) / 0.75f).coerceIn(0f, 1f)
                    scaleX = 1f - 0.3f * drawn
                    scaleY = scaleX
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    translationY = -(1f - poured) * 90.dp.toPx() - drawn * 30.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Typing is its own scene: the "Ketik" chip opens out into the input, and the input
            // folds back into the chip, on one shared body.
            // What the answer scene shows is kept while it fades out, so it does not vanish the instant
            // "Tanya lagi" or "Ketik" clears the live answer.
            var held by remember { mutableStateOf(HeldAnswer()) }
            val live = HeldAnswer(spokenText, answerText, choices, blocks, isError)
            if (phase == VoicePhase.ANSWER && live != held) held = live
            // The panel grows and shrinks as the answer, the typing and the listening swap places. The size
            // animation sits outside the shared layout, which has to measure the chip and the input itself.
            Box(Modifier.fillMaxWidth().softHeight()) {
            androidx.compose.animation.SharedTransitionLayout(Modifier.fillMaxWidth()) {
              AnimatedContent(
                targetState = phase,
                transitionSpec = {
                    (fadeIn(tween(220, delayMillis = 110)) togetherWith fadeOut(tween(200)))
                        .using(androidx.compose.animation.SizeTransform(clip = false) { _, _ ->
                            androidx.compose.animation.core.snap()
                        })
                },
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxWidth(),
                label = "voiceTyping"
              ) { scene ->
               androidx.compose.runtime.CompositionLocalProvider(
                LocalTypeMorph provides TypeMorph(this@SharedTransitionLayout, this)
               ) {
               Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            when {
                scene == VoicePhase.TYPING -> TypedQuestion(onSubmit = onSubmitTyped, onMic = onAskAgain)
                scene == VoicePhase.ANSWER -> AnswerWords(
                    question = held.question,
                    answer = held.answer,
                    choices = held.choices,
                    blocks = held.blocks,
                    maxBody = maxBody,
                    onAsk = onAsk,
                    onChoose = onChoose,
                    isError = held.isError,
                    onAskAgain = onAskAgain,
                    onType = onType
                )
                scene == VoicePhase.LISTENING -> ListeningWords(
                    spokenText = spokenText,
                    notHeard = notHeard,
                    onAskAgain = onAskAgain,
                    onType = onType
                )
                // Thinking and confirming are the droplet's: the words are gone the moment the
                // question is sent, so no voice text or chips linger while it gathers.
                else -> Unit
            }
               }
               }
              }
            }
            }
        }
    }
}

private data class HeldAnswer(
    val question: String = "",
    val answer: String = "",
    val choices: List<AssistantChoice> = emptyList(),
    val blocks: List<com.aol.moneytracker.ai.UiBlock> = emptyList(),
    val isError: Boolean = false
)

@Composable
private fun ListeningWords(
    spokenText: String,
    notHeard: Boolean,
    onAskAgain: () -> Unit,
    onType: () -> Unit
) {
    AnimatedContent(
        targetState = spokenText to notHeard,
        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
        label = "voiceWords"
    ) { (text, missed) ->
        when {
            text.isNotBlank() -> {
                val highlightColor = MaterialTheme.colorScheme.primary
                val annotated = remember(text, highlightColor) { highlightAmounts(text, highlightColor) }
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
            else -> Text(
                text = stringResource(if (missed) R.string.voice_not_heard else R.string.voice_status_listening),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium, fontSize = 20.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                textAlign = TextAlign.Center
            )
        }
    }
    Spacer(Modifier.height(32.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PanelChip(Icons.Outlined.Keyboard, stringResource(R.string.voice_type), onType, morph = true)
        if (notHeard) PanelChip(Icons.Outlined.Mic, stringResource(R.string.voice_ask_again), onAskAgain)
    }
}

/** Room kept free under the glass edge, so the wave stops above the bottom bar. */
private val NavClearance = 88.dp

/** Gap from the last word to the wave's lower edge. */
private val WaveBelowWords = 48.dp

@Composable
private fun AnswerWords(
    question: String,
    answer: String,
    choices: List<AssistantChoice>,
    blocks: List<com.aol.moneytracker.ai.UiBlock>,
    maxBody: androidx.compose.ui.unit.Dp,
    onAsk: (String) -> Unit,
    onChoose: (AssistantChoice) -> Unit,
    isError: Boolean,
    onAskAgain: () -> Unit,
    onType: () -> Unit
) {
    val bold = SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    val rendered = remember(answer, bold) { renderAnswer(answer, bold) }
    val scroll = rememberScrollState()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxBody)
            .softEdges(scroll)
            .verticalScroll(scroll)
    ) {
        Column(Modifier.fillMaxWidth()) {
        if (question.isNotBlank()) {
            // The user's words sit on the right in a bubble; the answer stays on the left, as it was.
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                // A wrapped line keeps the bubble at its full width, so it is trimmed to its longest line.
                var longestLine by remember(question) { mutableStateOf<Int?>(null) }
                val bubbleDensity = LocalDensity.current
                Text(
                    text = question,
                    onTextLayout = { layout ->
                        val widest = (0 until layout.lineCount).maxOf { layout.getLineRight(it) }
                        val px = kotlin.math.ceil(widest).toInt() + 1
                        if (longestLine != px) longestLine = px
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Start,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .then(
                            longestLine?.let { Modifier.width(with(bubbleDensity) { it.toDp() } + 32.dp) } ?: Modifier
                        )
                        .glassEdge(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 7.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
        }
            Text(
                text = rendered,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp),
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                modifier = Modifier.fillMaxWidth()
            )
            if (blocks.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                AiBlocks(blocks, onAsk)
            }
    if (choices.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        // The shortcuts the assistant offers when it is unsure; speaking or typing stays one tap away below.
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            choices.forEachIndexed { index, choice ->
                var shown by remember(choices) { mutableStateOf(false) }
                LaunchedEffect(choices) {
                    delay(120L + index * 90L)
                    shown = true
                }
                AnimatedVisibility(
                    visible = shown,
                    enter = fadeIn(tween(260)) + slideInVertically(spring(dampingRatio = 0.8f, stiffness = 320f)) { it / 2 } +
                        scaleIn(initialScale = 0.94f)
                ) {
                    ChoiceButton(choice, onClick = { onChoose(choice) })
                }
            }
        }
    }
        }
    }
    Spacer(Modifier.height(20.dp))
    AnimatedVisibility(visible = answer.isNotBlank(), enter = fadeIn(tween(240)) + scaleIn(initialScale = 0.9f)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PanelChip(Icons.Outlined.Keyboard, stringResource(R.string.voice_type), onType, morph = true)
            PanelChip(Icons.Outlined.Mic, stringResource(R.string.voice_ask_again), onAskAgain)
        }
    }
}

@Composable
private fun TypedQuestion(onSubmit: (String) -> Unit, onMic: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val send = { if (text.isNotBlank()) onSubmit(text) }
    Row(
        modifier = Modifier
            .typeMorph()
            .fillMaxWidth()
            .glassEdge(CircleShape)
            .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) {
            if (text.isEmpty()) {
                Text(
                    stringResource(R.string.voice_type_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                textStyle = MaterialTheme.typography.bodyLarge.merge(TextStyle(color = MaterialTheme.colorScheme.onSurface)),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
            )
        }
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(40.dp)
                .liquidTouch(CircleShape)
                .background(MaterialTheme.colorScheme.primary, CircleShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = send),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.AutoMirrored.Filled.Send,
                contentDescription = stringResource(R.string.voice_send),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
    Spacer(Modifier.height(26.dp))
    PanelChip(Icons.Outlined.Mic, stringResource(R.string.voice_ask_again), onMic)
}

/** A shortcut the assistant offers: a wide glass pill with an icon, the label, and a small hint. */
@Composable
private fun ChoiceButton(choice: AssistantChoice, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val icon = when (choice.icon) {
        "transaction" -> Icons.Outlined.Receipt
        "income" -> Icons.Outlined.Savings
        "wallet" -> Icons.Outlined.AccountBalanceWallet
        "subscription" -> Icons.Outlined.Autorenew
        "category" -> Icons.Outlined.Label
        "edit" -> Icons.Outlined.Edit
        "delete" -> Icons.Outlined.DeleteOutline
        "settings" -> Icons.Outlined.Settings
        else -> Icons.Outlined.ChevronRight
    }
    val tint = if (choice.icon == "delete") colors.error else colors.primary
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidTouch(shape)
            .glassEdge(shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(34.dp).background(tint.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(choice.label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = colors.onSurface)
            choice.hint?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = colors.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
    }
}

/** What the "Ketik" chip and the typing input share, so one can grow out of the other. */
private class TypeMorph(
    val shared: androidx.compose.animation.SharedTransitionScope,
    val visibility: androidx.compose.animation.AnimatedVisibilityScope
)

private val LocalTypeMorph = androidx.compose.runtime.compositionLocalOf<TypeMorph?> { null }

@Composable
private fun Modifier.typeMorph(): Modifier {
    val morph = LocalTypeMorph.current ?: return this
    return with(morph.shared) {
        this@typeMorph.sharedBounds(
            sharedContentState = rememberSharedContentState("voice-type"),
            animatedVisibilityScope = morph.visibility,
            boundsTransform = { _, _ ->
                spring<androidx.compose.ui.geometry.Rect>(dampingRatio = 1f, stiffness = 420f)
            },
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(100)),
            resizeMode = androidx.compose.animation.SharedTransitionScope.ResizeMode.RemeasureToBounds
        )
    }
}

@Composable
private fun PanelChip(icon: ImageVector, label: String, onClick: () -> Unit, morph: Boolean = false) {
    val shared = if (morph) Modifier.typeMorph() else Modifier
    Row(
        modifier = shared
            .liquidTouch(CircleShape)
            .glassEdge(CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

// The recognizer reports roughly -2 to 10 dB; a silent room already sits a few dB up that scale.
private const val QuietRoomDb = 2f
private const val LoudestRoomDb = 5f
private const val NoiseMarginDb = 1.5f
private const val VoiceRangeDb = 6f

/** However quick the answer, the indicator turns this long before the tick. */
private const val MinSpinMillis = 650L

/** The voice colours, mirrored around the green in the middle. */
private fun voiceColors(isDark: Boolean): List<Color> {
    val half = if (isDark) {
        listOf(0xFF60A5FA, 0xFFA8C7FA, 0xFF38BDF8, 0xFFFB7185, 0xFFFBBF24, 0xFF4ADE80)
    } else {
        listOf(0xFF3B82F6, 0xFF0B57D0, 0xFF0284C7, 0xFFE11D48, 0xFFD97706, 0xFF15803D)
    }.map { Color(it) }
    return half + half.dropLast(1).reversed()
}

private fun highlightAmounts(text: String, highlightColor: Color) = buildAnnotatedString {
    val numberOrUnitRegex = Regex("""(?i)(\d+(?:[.,]\d+)*\s*(?:juta|jt|ribu|rb|k|thousand|million)?|rp\.?\s*\d+(?:[.,]\d+)*)""")
    var lastIdx = 0
    for (match in numberOrUnitRegex.findAll(text)) {
        if (match.range.first > lastIdx) append(text.substring(lastIdx, match.range.first))
        withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.ExtraBold)) { append(match.value) }
        lastIdx = match.range.last + 1
    }
    if (lastIdx < text.length) append(text.substring(lastIdx))
}

/** Just enough markdown for a chat answer: **bold**, bullets, and no headings. */
private fun renderAnswer(text: String, bold: SpanStyle): AnnotatedString = buildAnnotatedString {
    val lines = text.trim().lines()
    lines.forEachIndexed { index, raw ->
        var line = raw.trimEnd()
        line = line.replace(Regex("""^#{1,6}\s*"""), "")
        line = line.replace(Regex("""^\s*[-*]\s+"""), "• ")
        val parts = line.split("**")
        parts.forEachIndexed { i, part ->
            if (i % 2 == 1) withStyle(bold) { append(part) } else append(part)
        }
        if (index < lines.lastIndex) append('\n')
    }
}


/** Half of how much wider than a round droplet the pill is, in pixels, for a text [textWidth] pixels wide. */
private fun Density.pillHalfExtra(expand: Float, textWidth: Float): Float =
    expand * (textWidth + PillWordsPadding.toPx()) / 2f

private val PillWordsPadding = 26.dp

/**
 * The words of what the assistant is doing, set inside the droplet. The droplet stretches (in
 * [VoiceGlassWave]) while the spinner keeps its left end; the words sit to the spinner's right.
 */
@Composable
private fun StatusInPill(
    text: String,
    textWidthPx: Float,
    expand: () -> Float,
    dropYPx: Float,
    visible: () -> Float
) {
    val density = LocalDensity.current
    val height = 24.dp
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = visible() },
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .offset {
                    val e = expand() * (textWidthPx + PillWordsPadding.toPx())
                    // Centre of the words, from the middle of the screen: past the spinner, along the pill.
                    val textLeft = -e / 2f + 36.dp.toPx()
                    IntOffset((textLeft + textWidthPx / 2f).roundToInt(), (dropYPx - height.toPx() / 2f).roundToInt())
                }
                .layout { measurable, constraints ->
                    val w = textWidthPx.roundToInt().coerceAtLeast(0)
                    val p = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
                    layout(w, height.roundToPx()) { p.place(0, (height.roundToPx() - p.height) / 2) }
                }
                .clipToBounds()
                // The words are wiped in from the left as the pill stretches, and out to the left as it draws back.
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // Only what already fits inside the stretched pill is shown, so the words never run
                    // past its right end while it is still opening.
                    val soft = 0.25f
                    val room = expand() * (textWidthPx + PillWordsPadding.toPx()) - 18.dp.toPx()
                    val reveal = (room / size.width.coerceAtLeast(1f)).coerceAtLeast(0f)
                    val edge = reveal * (1f + soft)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            0f to Color.Black,
                            (edge - soft).coerceIn(0f, 1f) to Color.Black,
                            edge.coerceIn(0.0001f, 1f) to Color.Transparent,
                            1f to Color.Transparent,
                            startX = 0f,
                            endX = size.width
                        ),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
                    )
                }
        ) {
            AnimatedContent(
                targetState = text,
                transitionSpec = {
                    (fadeIn(tween(200, delayMillis = 170)) + slideInVertically(tween(260, delayMillis = 170)) { it / 2 }) togetherWith
                        (fadeOut(tween(120)) + slideOutVertically(tween(150)) { -it / 2 })
                },
                label = "assistantStatus"
            ) { shown ->
                Text(
                    text = shown,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp, letterSpacing = 0.1.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/** Content that runs past the edge melts away there, instead of being cut off, and is scrollable. */
private fun Modifier.softEdges(state: androidx.compose.foundation.ScrollState): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val fade = 36.dp.toPx().coerceAtMost(size.height / 3f)
        val f = fade / size.height
        if (state.canScrollBackward) {
            drawRect(
                Brush.verticalGradient(0f to Color.Transparent, f to Color.Black, startY = 0f, endY = size.height),
                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
            )
        }
        if (state.canScrollForward) {
            drawRect(
                Brush.verticalGradient(1f - f to Color.Black, 1f to Color.Transparent, startY = 0f, endY = size.height),
                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
            )
        }
    }

/**
 * Eases the height when the content changes size, like animateContentSize, but without clipping: a chip that
 * is still growing is never cut off at the edge of the box while it does.
 */
private fun Modifier.softHeight(): Modifier = composed {
    val scope = rememberCoroutineScope()
    val shown = remember { Animatable(Float.NaN) }
    val last = remember { intArrayOf(-1) }
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val target = placeable.height
        if (last[0] != target) {
            val first = last[0] < 0
            last[0] = target
            scope.launch {
                if (first || shown.value.isNaN()) shown.snapTo(target.toFloat())
                else shown.animateTo(target.toFloat(), spring(dampingRatio = 1f, stiffness = 800f))
            }
        }
        val height = if (shown.value.isNaN()) target else shown.value.roundToInt()
        layout(placeable.width, height) { placeable.place(0, 0) }
    }
}
