package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CenterFocusWeak
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.ai.AvatarVoiceCatalog
import com.example.data.ai.TtsAudioFrameEvent
import com.example.data.ai.TtsClauseEvent
import com.example.data.local.ModelConfigEntity
import com.example.service.WavAudioQueuePlayer
import com.example.ui.AvatarSpeechTurn
import com.example.ui.components.FilamentAvatarStage
import com.example.ui.components.FirebaseOfflineNoticeBanner
import com.example.ui.components.LilithTopBar
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberDanger
import com.example.ui.theme.CyberSurfaceCard
import com.example.ui.theme.CyberSurfaceElevated
import com.example.ui.theme.OledBlack
import java.util.Locale

@Composable
fun AvatarModeScreen(
    avatarFileName: String?,
    availableAvatarPaths: List<String>,
    models: List<ModelConfigEntity>,
    isLipSyncing: Boolean,
    isOpenVoiceChat: Boolean,
    isTtsSpeaking: Boolean,
    lastUserUtterance: String,
    streamingReply: String,
    latestReply: String?,
    latestSpeechTurn: AvatarSpeechTurn?,
    ttsClauses: List<TtsClauseEvent>,
    ttsAudioFrames: List<TtsAudioFrameEvent> = emptyList(),
    soulPreset: String,
    witMode: String,
    avatarVoiceId: String = "female",
    lilithNsfwEnabled: Boolean = false,
    screenOnEnabled: Boolean,
    isBrainBusy: Boolean,
    isThermalThrottled: Boolean,
    isLiveInferenceReady: Boolean = false,
    onHomeClick: () -> Unit,
    onPickAvatarUri: (Uri?) -> Unit,
    onSelectAvatarPath: (String?) -> Unit,
    onSelectAiModel: (ModelConfigEntity) -> Unit,
    onRefreshAvatars: () -> Unit,
    onPrewarmVoice: () -> Unit,
    onSelectSoulPreset: (String) -> Unit,
    onSelectWitMode: (String) -> Unit,
    onSelectAvatarVoice: (String) -> Unit = {},
    onToggleLilithNsfw: (Boolean) -> Unit = {},
    onToggleOpenVoiceChat: (Boolean) -> Unit,
    onSetTtsSpeaking: (Boolean) -> Unit,
    onSubmitVoiceUtterance: (String) -> Unit,
    onConsumeSpeechTurn: () -> Unit,
    onConsumeTtsClause: (Long) -> Unit,
    onConsumeTtsAudioFrame: (Long) -> Unit = {},
    onBargeInCancel: () -> Unit,
    onTriggerLipSyncTest: () -> Unit,
    onAvatarRenderHealthy: () -> Unit = {},
    onAvatarRenderFailure: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    LaunchedEffect(Unit) {
        onPrewarmVoice()
        onRefreshAvatars()
    }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var isMicListening by remember { mutableStateOf(false) }
    var isPttHeld by remember { mutableStateOf(false) }
    var micRmsLevel by remember { mutableFloatStateOf(0.15f) }
    var livePartialTranscript by remember { mutableStateOf("") }
    var ttsEnabled by remember { mutableStateOf(true) }
    var isTtsReady by remember { mutableStateOf(false) }
    var voiceStatusMessage by remember { mutableStateOf<String?>(null) }
    var showTextFallback by remember { mutableStateOf(false) }
    var fallbackInput by remember { mutableStateOf("") }
    var showSettingsOverlay by remember { mutableStateOf(false) }
    var showStageCaptions by remember { mutableStateOf(true) }
    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    var zoomResetSignal by remember { mutableIntStateOf(0) }

    BackHandler(enabled = showSettingsOverlay) {
        showSettingsOverlay = false
    }

    // Keep latest states accessible from SpeechRecognizer & TextToSpeech listeners
    val latestOpenVoiceChat by rememberUpdatedState(isOpenVoiceChat)
    val latestBrainBusy by rememberUpdatedState(isBrainBusy)
    val latestTtsSpeaking by rememberUpdatedState(isTtsSpeaking)
    val latestPttHeld by rememberUpdatedState(isPttHeld)
    val latestTtsEnabled by rememberUpdatedState(ttsEnabled)
    val latestMicPerm by rememberUpdatedState(hasMicPermission)
    val latestOnSubmit by rememberUpdatedState(onSubmitVoiceUtterance)
    val latestOnToggleOpen by rememberUpdatedState(onToggleOpenVoiceChat)
    val latestOnSetTtsSpeaking by rememberUpdatedState(onSetTtsSpeaking)
    val latestOnBargeInCancel by rememberUpdatedState(onBargeInCancel)
    val latestOnPrewarmVoice by rememberUpdatedState(onPrewarmVoice)
    var currentEmotionCue by remember { mutableStateOf("") }
    var avatarModelMenuExpanded by remember { mutableStateOf(false) }
    var aiModelMenuExpanded by remember { mutableStateOf(false) }
    var soulMenuExpanded by remember { mutableStateOf(false) }
    var witMenuExpanded by remember { mutableStateOf(false) }
    var voiceMenuExpanded by remember { mutableStateOf(false) }

    val recognitionAvailable = remember {
        SpeechRecognizer.isRecognitionAvailable(context)
    }

    val speechRecognizer = remember {
        if (recognitionAvailable) SpeechRecognizer.createSpeechRecognizer(context) else null
    }

    val startRecognition: () -> Unit = remember(speechRecognizer) {
        {
            latestOnPrewarmVoice()
            if (speechRecognizer == null) {
                voiceStatusMessage = "On-device speech recognizer unavailable; enable Keyboard Input in Avatar Settings."
                showTextFallback = true
            } else if (!latestMicPerm) {
                voiceStatusMessage = "Grant microphone permission to start voice chat."
            } else {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                }
                runCatching {
                    speechRecognizer.cancel()
                    speechRecognizer.startListening(intent)
                    isMicListening = true
                    voiceStatusMessage = null
                }.onFailure {
                    isMicListening = false
                    voiceStatusMessage = "Could not start speech listener."
                }
            }
        }
    }

    val scheduleOpenVoiceRestart: (Long) -> Unit = remember {
        { delayMs ->
            mainHandler.removeCallbacksAndMessages("open_voice_restart")
            mainHandler.postDelayed({
                if (latestOpenVoiceChat && !latestBrainBusy && !latestTtsSpeaking && !latestPttHeld && latestMicPerm) {
                    startRecognition()
                }
            }, "open_voice_restart", delayMs)
        }
    }

    val wavPlayer = remember(context) {
        WavAudioQueuePlayer(
            context = context,
            onSpeakingChanged = { speaking -> latestOnSetTtsSpeaking(speaking) },
            onEmotionCue = { emotionTag, stinger ->
                currentEmotionCue = listOf(emotionTag, stinger).filter { it.isNotBlank() }.joinToString(" • ")
            },
            onQueueDrained = {
                currentEmotionCue = ""
                if (latestOpenVoiceChat && !latestBrainBusy && !latestPttHeld) {
                    scheduleOpenVoiceRestart(280L)
                }
            }
        )
    }

    val tts = remember {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    engine?.language = Locale.getDefault()
                    isTtsReady = true
                } else {
                    isTtsReady = false
                    voiceStatusMessage = "TTS voice engine unavailable on this device."
                }
            }
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post {
                    latestOnSetTtsSpeaking(true)
                }
            }

            override fun onDone(utteranceId: String?) {
                mainHandler.post {
                    latestOnSetTtsSpeaking(false)
                    if (latestOpenVoiceChat && !latestBrainBusy && !latestPttHeld) {
                        scheduleOpenVoiceRestart(280L)
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    latestOnSetTtsSpeaking(false)
                    if (latestOpenVoiceChat && !latestBrainBusy && !latestPttHeld) {
                        scheduleOpenVoiceRestart(400L)
                    }
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post {
                    latestOnSetTtsSpeaking(false)
                    if (latestOpenVoiceChat && !latestBrainBusy && !latestPttHeld) {
                        scheduleOpenVoiceRestart(400L)
                    }
                }
            }
        })
        engine
    }

    DisposableEffect(speechRecognizer) {
        if (speechRecognizer != null) {
            speechRecognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isMicListening = true
                }

                override fun onBeginningOfSpeech() {
                    isMicListening = true
                    if (latestTtsSpeaking || latestBrainBusy) {
                        wavPlayer.flushAndStop()
                        runCatching { tts.stop() }
                        latestOnSetTtsSpeaking(false)
                        latestOnBargeInCancel()
                    }
                }

                override fun onRmsChanged(rmsdB: Float) {
                    micRmsLevel = ((rmsdB + 2f) / 12f).coerceIn(0.12f, 1.0f)
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    isMicListening = false
                    micRmsLevel = 0.15f
                }

                override fun onError(error: Int) {
                    isMicListening = false
                    micRmsLevel = 0.15f
                    when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            hasMicPermission = false
                            latestOnToggleOpen(false)
                            voiceStatusMessage = "Microphone permission required."
                        }
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            if (latestOpenVoiceChat && !latestBrainBusy && !latestTtsSpeaking && !latestPttHeld) {
                                scheduleOpenVoiceRestart(350L)
                            } else if (livePartialTranscript.isBlank()) {
                                voiceStatusMessage = "Didn't catch that — hold Push to Talk or speak again."
                            }
                        }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                        SpeechRecognizer.ERROR_CLIENT -> {
                            if (latestOpenVoiceChat && !latestBrainBusy && !latestTtsSpeaking && !latestPttHeld) {
                                scheduleOpenVoiceRestart(550L)
                            }
                        }
                        else -> {
                            if (latestOpenVoiceChat && !latestBrainBusy && !latestTtsSpeaking && !latestPttHeld) {
                                scheduleOpenVoiceRestart(650L)
                            } else {
                                voiceStatusMessage = "Speech recognition paused (code $error)."
                            }
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    isMicListening = false
                    micRmsLevel = 0.15f
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spoken = matches?.firstOrNull()?.trim().orEmpty()
                    livePartialTranscript = ""
                    if (spoken.isNotBlank()) {
                        voiceStatusMessage = null
                        latestOnSubmit(spoken)
                    } else if (latestOpenVoiceChat && !latestBrainBusy && !latestTtsSpeaking) {
                        scheduleOpenVoiceRestart(350L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    if (partial.isNotBlank()) {
                        livePartialTranscript = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }

        onDispose {
            mainHandler.removeCallbacksAndMessages(null)
            wavPlayer.release()
            runCatching { speechRecognizer?.destroy() }
            runCatching {
                tts.stop()
                tts.shutdown()
            }
            latestOnSetTtsSpeaking(false)
            latestOnToggleOpen(false)
        }
    }

    DisposableEffect(screenOnEnabled, isOpenVoiceChat) {
        val window = (context as? ComponentActivity)?.window
        if (screenOnEnabled || isOpenVoiceChat) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    var pendingAction by remember { mutableStateOf<String?>(null) }
    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMicPermission = granted
        if (granted) {
            if (pendingAction == "open") {
                onToggleOpenVoiceChat(true)
            }
            pendingAction = null
        } else {
            pendingAction = null
            onToggleOpenVoiceChat(false)
            voiceStatusMessage = "Microphone access denied. Enable mic permission or Keyboard Input."
        }
    }

    LaunchedEffect(isOpenVoiceChat, hasMicPermission) {
        if (isOpenVoiceChat) {
            if (!hasMicPermission) {
                pendingAction = "open"
                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else if (!isBrainBusy && !isTtsSpeaking && !isPttHeld) {
                if (recognitionAvailable) {
                    startRecognition()
                } else {
                    voiceStatusMessage = "Speech recognizer unavailable on this device; enable Keyboard Input."
                    showTextFallback = true
                }
            }
        } else {
            mainHandler.removeCallbacksAndMessages("open_voice_restart")
            if (!isPttHeld && isMicListening) {
                runCatching { speechRecognizer?.cancel() }
                isMicListening = false
            }
        }
    }

    LaunchedEffect(ttsAudioFrames, ttsEnabled) {
        if (ttsAudioFrames.isEmpty()) return@LaunchedEffect
        ttsAudioFrames.forEach { frame ->
            if (ttsEnabled) {
                runCatching { speechRecognizer?.cancel() }
                isMicListening = false
                wavPlayer.enqueue(frame)
            }
            onConsumeTtsAudioFrame(frame.id)
        }
    }

    LaunchedEffect(ttsClauses, isTtsReady, ttsEnabled) {
        if (ttsClauses.isEmpty()) return@LaunchedEffect
        ttsClauses.forEach { clause ->
            if (ttsEnabled && isTtsReady) {
                val cleanClause = cleanTextForTts(clause.text)
                if (cleanClause.isNotBlank()) {
                    runCatching { speechRecognizer?.cancel() }
                    isMicListening = false
                    runCatching {
                        tts.setPitch(clause.pitch.coerceIn(0.5f, 2.0f))
                        tts.setSpeechRate(clause.tempo.coerceIn(0.5f, 2.0f))
                        tts.speak(cleanClause, TextToSpeech.QUEUE_ADD, null, "avatar_clause_${clause.id}")
                        if (clause.pauseMs > 0L) {
                            tts.playSilentUtterance(
                                clause.pauseMs.coerceIn(20L, 4000L),
                                TextToSpeech.QUEUE_ADD,
                                "avatar_pause_${clause.id}"
                            )
                        }
                    }
                }
            }
            onConsumeTtsClause(clause.id)
        }
    }

    LaunchedEffect(latestSpeechTurn?.id, isTtsReady) {
        val turn = latestSpeechTurn ?: return@LaunchedEffect
        val cleanSpeech = cleanTextForTts(turn.text)
        if (cleanSpeech.isNotBlank() && latestTtsEnabled && isTtsReady) {
            runCatching { speechRecognizer?.cancel() }
            isMicListening = false
            tts.setPitch(1.0f)
            tts.setSpeechRate(1.0f)
            tts.speak(cleanSpeech, TextToSpeech.QUEUE_FLUSH, null, "avatar_turn_${turn.id}")
            onConsumeSpeechTurn()
        } else if (!latestTtsEnabled) {
            onConsumeSpeechTurn()
            if (isOpenVoiceChat && !isBrainBusy && !isPttHeld) {
                scheduleOpenVoiceRestart(350L)
            }
        }
    }

    val vrmPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        onPickAvatarUri(uri)
    }

    val active3dLabel = avatarFileName?.substringAfterLast('/')?.ifBlank { null } ?: "Hologram Rig"
    val activeAiModel = models.firstOrNull { it.isSelected } ?: models.firstOrNull()
    val displayRigTitle = avatarFileName?.substringAfterLast('/')?.ifBlank { null } ?: "RIG: HOLOGRAM_CYBER_V2"

    val shownUser = livePartialTranscript.ifBlank { lastUserUtterance }
    val shownAi = streamingReply.ifBlank { latestReply.orEmpty() }
    val activeStatusBadge = when {
        isPttHeld || isMicListening -> if (isOpenVoiceChat) "OPEN MIC" else "LISTENING"
        isBrainBusy -> "THINKING"
        isTtsSpeaking || isLipSyncing -> currentEmotionCue.ifBlank { "SPEAKING" }
        isOpenVoiceChat -> "HANDS-FREE ON"
        else -> null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Clean minimal top bar (Home button + Model title) so 3D avatar gets maximum vertical stage space
            LilithTopBar(
                title = "Avatar Voice Chat",
                subtitle = displayRigTitle,
                isBrainBusy = isBrainBusy,
                isThermalThrottled = isThermalThrottled,
                onHomeClick = onHomeClick
            )

            // Unobstructed full-bleed 3D Avatar Viewport (.vrm / .gltf / .glb + pinch-to-zoom)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                FilamentAvatarStage(
                    avatarSource = avatarFileName,
                    isMicListening = isMicListening,
                    isTtsSpeaking = isTtsSpeaking,
                    isLipSyncing = isLipSyncing,
                    micRmsLevel = micRmsLevel,
                    accent = accent,
                    emotionTag = currentEmotionCue,
                    zoomResetSignal = zoomResetSignal,
                    onZoomScaleChanged = { zoomScale = it },
                    onRenderHealthy = onAvatarRenderHealthy,
                    onRenderFailure = onAvatarRenderFailure
                )

                // Circular Settings Button directly underneath the Home icon in LilithTopBar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 16.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = CyberSurfaceCard.copy(alpha = 0.86f),
                        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { showSettingsOverlay = true }
                            .testTag("avatar_settings_button")
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Avatar Settings",
                                tint = accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    if (!activeStatusBadge.isNullOrBlank()) {
                        Surface(
                            color = CyberSurfaceCard.copy(alpha = 0.82f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, (if (isTtsSpeaking) CyberCyan else accent).copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = activeStatusBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isTtsSpeaking) CyberCyan else accent,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // Compact live caption pill (only appears when captions are active and there is speech/error text)
                val showFloatingCaption = !voiceStatusMessage.isNullOrBlank() ||
                    (showStageCaptions && (shownAi.isNotBlank() || livePartialTranscript.isNotBlank()))
                if (showFloatingCaption) {
                    Surface(
                        color = CyberSurfaceCard.copy(alpha = 0.82f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            if (!voiceStatusMessage.isNullOrBlank()) CyberDanger.copy(alpha = 0.7f) else accent.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .fillMaxWidth()
                            .testTag("avatar_stage_caption_pill")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (!voiceStatusMessage.isNullOrBlank()) {
                                Text(
                                    text = voiceStatusMessage.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyberDanger,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                if (livePartialTranscript.isNotBlank() || shownUser.isNotBlank()) {
                                    Text(
                                        text = "YOU: $shownUser",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (shownAi.isNotBlank()) {
                                    Text(
                                        text = "LILITH: ${cleanTextForTts(shownAi)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Optional Keyboard / Quick Voice Utterance Bar (toggled inside Avatar Settings)
            AnimatedVisibility(visible = showTextFallback) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = fallbackInput,
                        onValueChange = { fallbackInput = it },
                        placeholder = { Text("Type a spoken turn for Avatar TTS...") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("avatar_fallback_input"),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            if (fallbackInput.isNotBlank()) {
                                onSubmitVoiceUtterance(fallbackInput)
                                fallbackInput = ""
                            }
                        }),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            if (fallbackInput.isNotBlank()) {
                                onSubmitVoiceUtterance(fallbackInput)
                                fallbackInput = ""
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(accent, CircleShape)
                            .testTag("avatar_fallback_send")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send Voice Turn", tint = OledBlack)
                    }
                }
            }

            // Clean Bottom Talk Bar: Primary Push-to-Talk + Compact Hands-Free / Barge-In Stop Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = if (isPttHeld) accent else CyberSurfaceCard,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(2.dp, if (isPttHeld) CrispHighlight(accent) else accent),
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp)
                        .testTag("avatar_push_to_talk_button")
                        .pointerInput(hasMicPermission, recognitionAvailable) {
                            detectTapGestures(
                                onPress = {
                                    if (!hasMicPermission) {
                                        pendingAction = "ptt"
                                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        return@detectTapGestures
                                    }
                                    if (!recognitionAvailable) {
                                        voiceStatusMessage = "Speech recognizer unavailable; turn on Keyboard Input in Settings."
                                        showTextFallback = true
                                        return@detectTapGestures
                                    }
                                    if (latestTtsSpeaking || latestBrainBusy) {
                                        wavPlayer.flushAndStop()
                                        tts.stop()
                                        onSetTtsSpeaking(false)
                                        latestOnBargeInCancel()
                                    }
                                    isPttHeld = true
                                    startRecognition()
                                    tryAwaitRelease()
                                    isPttHeld = false
                                    runCatching { speechRecognizer?.stopListening() }
                                }
                            )
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (hasMicPermission) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                            contentDescription = "Hold for Push to Talk",
                            tint = if (isPttHeld) OledBlack else accent,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = when {
                                    !hasMicPermission -> "GRANT MIC TO TALK"
                                    isPttHeld -> "LISTENING... RELEASE TO SEND"
                                    else -> "HOLD TO TALK"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isPttHeld) OledBlack else accent,
                                maxLines = 1
                            )
                            Text(
                                text = if (isPttHeld) "Pinch avatar to zoom anytime" else "Hold to speak • Pinch avatar to zoom",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isPttHeld) OledBlack.copy(alpha = 0.82f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Compact Quick Action Button: Barge-In Stop while speaking/busy, otherwise Hands-Free Open Voice Toggle
                Surface(
                    onClick = {
                        if (isTtsSpeaking || isBrainBusy) {
                            wavPlayer.flushAndStop()
                            runCatching { tts.stop() }
                            onSetTtsSpeaking(false)
                            onBargeInCancel()
                            if (isOpenVoiceChat && hasMicPermission) {
                                scheduleOpenVoiceRestart(250L)
                            }
                        } else {
                            val next = !isOpenVoiceChat
                            if (next && !hasMicPermission) {
                                pendingAction = "open"
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                onToggleOpenVoiceChat(next)
                            }
                        }
                    },
                    color = when {
                        isTtsSpeaking || isBrainBusy -> CyberDanger.copy(alpha = 0.16f)
                        isOpenVoiceChat -> accent
                        else -> CyberSurfaceCard
                    },
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(
                        1.5.dp,
                        if (isTtsSpeaking || isBrainBusy) CyberDanger else accent.copy(alpha = 0.75f)
                    ),
                    modifier = Modifier
                        .size(60.dp)
                        .testTag("avatar_quick_voice_action")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isTtsSpeaking || isBrainBusy) Icons.Rounded.Stop else Icons.Rounded.Forum,
                            contentDescription = if (isTtsSpeaking || isBrainBusy) "Stop / Barge-In" else "Toggle Open Voice Chat",
                            tint = when {
                                isTtsSpeaking || isBrainBusy -> CyberDanger
                                isOpenVoiceChat -> OledBlack
                                else -> accent
                            },
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }

        // Modal Avatar & Voice Settings Overlay
        AnimatedVisibility(
            visible = showSettingsOverlay,
            enter = fadeIn() + slideInVertically { it / 10 },
            exit = fadeOut() + slideOutVertically { it / 10 },
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(OledBlack.copy(alpha = 0.76f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { showSettingsOverlay = false }
                        )
                )
                Surface(
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.2.dp, accent.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 24.dp)
                        .heightIn(max = 640.dp)
                        .pointerInput(Unit) { detectTapGestures {} }
                        .testTag("avatar_settings_overlay")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Pinned Overlay Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 10.dp, top = 14.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "AVATAR SETTINGS",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                                Text(
                                    text = if (lilithNsfwEnabled) {
                                        "LILITH NSFW • ALL 40 EMOTIONS & PERSONALITIES"
                                    } else {
                                        "AVATAR UNRESTRICTED • PINCH STAGE TO ZOOM"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (lilithNsfwEnabled) CyberDanger else CyberCyan
                                )
                            }
                            IconButton(
                                onClick = { showSettingsOverlay = false },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("close_avatar_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close Avatar Settings",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        HorizontalDivider(color = accent.copy(alpha = 0.25f))

                        Column(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState())
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {

                        // 1. 3D Avatar Model (.vrm / .gltf / .glb) + Zoom Reset
                        Text(
                            text = "3D AVATAR MODEL (.VRM / .GLTF / .GLB)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = CyberCyan
                        )

                        Box(modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                onClick = { avatarModelMenuExpanded = true },
                                color = CyberSurfaceElevated,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("avatar_3d_model_dropdown")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.ViewInAr, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Model: $active3dLabel",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Select 3D Avatar Model", tint = CyberCyan)
                                }
                            }
                            DropdownMenu(
                                expanded = avatarModelMenuExpanded,
                                onDismissRequest = { avatarModelMenuExpanded = false },
                                modifier = Modifier.background(CyberSurfaceCard)
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = {
                                        if (avatarFileName == null) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                        } else {
                                            Icon(Icons.Rounded.ViewInAr, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                                        }
                                    },
                                    text = { Text("Hologram Cyber Rig (Fallback)", fontWeight = FontWeight.SemiBold) },
                                    onClick = {
                                        avatarModelMenuExpanded = false
                                        onSelectAvatarPath(null)
                                    }
                                )
                                if (availableAvatarPaths.isEmpty()) {
                                    DropdownMenuItem(
                                        enabled = false,
                                        text = {
                                            Text(
                                                text = "No .vrm/.gltf/.glb found in Download/vrm models",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        onClick = {}
                                    )
                                } else {
                                    HorizontalDivider(color = accent.copy(alpha = 0.25f))
                                    val duplicateFilenames = remember(availableAvatarPaths) {
                                        availableAvatarPaths
                                            .groupingBy { it.substringAfterLast('/').lowercase(Locale.US) }
                                            .eachCount()
                                            .filterValues { it > 1 }
                                            .keys
                                    }
                                    availableAvatarPaths.forEach { path ->
                                        val shortName = path.substringAfterLast('/')
                                        val parentName = path.substringBeforeLast('/', "").substringAfterLast('/')
                                        val isDuplicateName = duplicateFilenames.contains(shortName.lowercase(Locale.US))
                                        val isAutoRig = path.contains("rigged_avatar.glb")
                                        val displayLabel = when {
                                            isAutoRig -> "Auto-Rigged: $shortName"
                                            isDuplicateName && parentName.isNotBlank() -> "$parentName/$shortName"
                                            else -> shortName
                                        }
                                        DropdownMenuItem(
                                            leadingIcon = {
                                                if (avatarFileName == path) {
                                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                                                }
                                            },
                                            text = {
                                                Column {
                                                    Text(
                                                        text = displayLabel,
                                                        color = if (avatarFileName == path) CyberCyan else MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = path,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            },
                                            onClick = {
                                                avatarModelMenuExpanded = false
                                                onSelectAvatarPath(path)
                                            }
                                        )
                                    }
                                }
                                HorizontalDivider(color = accent.copy(alpha = 0.25f))
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp)) },
                                    text = { Text("Browse Storage (.vrm / .gltf / .glb)...", color = accent) },
                                    onClick = {
                                        avatarModelMenuExpanded = false
                                        vrmPicker.launch(arrayOf("*/*"))
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp)) },
                                    text = { Text("Rescan Avatar Folders", color = accent) },
                                    onClick = {
                                        avatarModelMenuExpanded = false
                                        onRefreshAvatars()
                                    }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { vrmPicker.launch(arrayOf("*/*")) },
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("load_vrm_button")
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Browse", style = MaterialTheme.typography.labelMedium, color = accent, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = onRefreshAvatars,
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("refresh_avatars_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Rescan", style = MaterialTheme.typography.labelMedium, color = accent, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = {
                                    zoomScale = 1.0f
                                    zoomResetSignal += 1
                                },
                                border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("reset_avatar_zoom_button")
                            ) {
                                Icon(Icons.Rounded.CenterFocusWeak, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = String.format(Locale.US, "%.1fx", zoomScale),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyberCyan,
                                    maxLines = 1
                                )
                            }
                        }

                        HorizontalDivider(color = accent.copy(alpha = 0.2f))

                        // 2. AI Brain, Soul Preset & Wit Mode
                        Text(
                            text = "AI BRAIN, SOUL & WIT",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )

                        Box(modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                onClick = { aiModelMenuExpanded = true },
                                color = CyberSurfaceElevated,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("avatar_ai_model_dropdown")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "AI: ${activeAiModel?.name ?: "Default"}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Select AI Model", tint = accent)
                                }
                            }
                            DropdownMenu(
                                expanded = aiModelMenuExpanded,
                                onDismissRequest = { aiModelMenuExpanded = false },
                                modifier = Modifier.background(CyberSurfaceCard)
                            ) {
                                models.forEach { model ->
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            if (model.isSelected) {
                                                Icon(Icons.Rounded.Check, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                            }
                                        },
                                        text = {
                                            Column {
                                                Text(
                                                    text = model.name,
                                                    color = if (model.isSelected) accent else MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "${model.provider} • ${model.id}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        },
                                        onClick = {
                                            aiModelMenuExpanded = false
                                            onSelectAiModel(model)
                                            onPrewarmVoice()
                                        }
                                    )
                                }
                            }
                        }

                        val soulPresetOptions = remember {
                            listOf(
                                "velvet-vixen" to "Velvet Vixen",
                                "sassy-diva" to "Sassy",
                                "unfiltered-bestie" to "Unfiltered Bestie",
                                "lilith-core" to "Lilith Core",
                                "tactical-coder" to "Tactical Coder"
                            )
                        }
                        val activeSoulLabel = soulPresetOptions.firstOrNull { it.first == soulPreset }?.second ?: soulPreset
                        val selectedVoice = remember(avatarVoiceId) { AvatarVoiceCatalog.resolve(avatarVoiceId) }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("avatar_soul_preset_strip"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                FilterChip(
                                    selected = true,
                                    onClick = { soulMenuExpanded = true },
                                    label = {
                                        Text(
                                            text = "Soul: $activeSoulLabel",
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                DropdownMenu(
                                    expanded = soulMenuExpanded,
                                    onDismissRequest = { soulMenuExpanded = false },
                                    modifier = Modifier.background(CyberSurfaceCard)
                                ) {
                                    soulPresetOptions.forEach { (presetId, label) ->
                                        DropdownMenuItem(
                                            leadingIcon = {
                                                if (presetId == soulPreset) {
                                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                                }
                                            },
                                            text = {
                                                Text(
                                                    text = label,
                                                    color = if (presetId == soulPreset) accent else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            onClick = {
                                                soulMenuExpanded = false
                                                onSelectSoulPreset(presetId)
                                            }
                                        )
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f)) {
                                FilterChip(
                                    selected = true,
                                    onClick = { witMenuExpanded = true },
                                    label = {
                                        Text(
                                            text = "Wit: $witMode",
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyberCyan.copy(alpha = 0.16f),
                                        selectedLabelColor = CyberCyan
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                DropdownMenu(
                                    expanded = witMenuExpanded,
                                    onDismissRequest = { witMenuExpanded = false },
                                    modifier = Modifier.background(CyberSurfaceCard)
                                ) {
                                    listOf("Dark Humor", "Blunt Profanity", "Dirty Tease", "Dry Sarcasm", "Sassy").forEach { wit ->
                                        DropdownMenuItem(
                                            leadingIcon = {
                                                if (wit == witMode) {
                                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                                                }
                                            },
                                            text = {
                                                Text(
                                                    text = wit,
                                                    color = if (wit == witMode) CyberCyan else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            onClick = {
                                                witMenuExpanded = false
                                                onSelectWitMode(wit)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Avatar Voice Selector (Kokoro speakerId 0-10)
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                onClick = { voiceMenuExpanded = true },
                                color = CyberSurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("avatar_voice_dropdown")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Rounded.RecordVoiceOver,
                                            contentDescription = null,
                                            tint = CyberCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Voice: ${selectedVoice.displayLabel} (${selectedVoice.codeLabel})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Select Avatar Voice", tint = CyberCyan)
                                }
                            }
                            DropdownMenu(
                                expanded = voiceMenuExpanded,
                                onDismissRequest = { voiceMenuExpanded = false },
                                modifier = Modifier.background(CyberSurfaceCard)
                            ) {
                                AvatarVoiceCatalog.options.forEach { option ->
                                    val isSelected = option.voiceGender.equals(selectedVoice.voiceGender, ignoreCase = true)
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            if (isSelected) {
                                                Icon(Icons.Rounded.Check, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                                            }
                                        },
                                        text = {
                                            Column {
                                                Text(
                                                    text = option.displayLabel,
                                                    color = if (isSelected) CyberCyan else MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "${if (option.isMale) "Male" else "Female"} • ${option.codeLabel} (speakerId=${option.speakerId})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        },
                                        onClick = {
                                            voiceMenuExpanded = false
                                            onSelectAvatarVoice(option.voiceGender)
                                        }
                                    )
                                }
                            }
                        }

                        // Dedicated Lilith NSFW Unrestricted Toggle under Soul & Wit
                        Surface(
                            onClick = { onToggleLilithNsfw(!lilithNsfwEnabled) },
                            color = if (lilithNsfwEnabled) CyberDanger.copy(alpha = 0.16f) else CyberSurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = if (lilithNsfwEnabled) 1.5.dp else 1.dp,
                                color = if (lilithNsfwEnabled) CyberDanger else CyberDanger.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("avatar_lilith_nsfw_option")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Whatshot,
                                        contentDescription = "Lilith NSFW Unrestricted Mode",
                                        tint = if (lilithNsfwEnabled) CyberDanger else CyberDanger.copy(alpha = 0.78f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Lilith NSFW",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (lilithNsfwEnabled) CyberDanger else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (lilithNsfwEnabled) {
                                                "UNRESTRICTED ACTIVE • Full human-like access to all 40 emotions & personalities"
                                            } else {
                                                "Fully unrestricted • Unlock all emotions, personalities & uncensored banter"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (lilithNsfwEnabled) CyberDanger.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = lilithNsfwEnabled,
                                    onCheckedChange = onToggleLilithNsfw,
                                    modifier = Modifier.testTag("avatar_lilith_nsfw_switch")
                                )
                            }
                        }

                        HorizontalDivider(color = accent.copy(alpha = 0.2f))

                        // 3. Voice, TTS, Keyboard Input & Captions
                        Text(
                            text = "VOICE & STAGE CONTROLS",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )

                        Surface(
                            onClick = {
                                val next = !isOpenVoiceChat
                                if (next && !hasMicPermission) {
                                    pendingAction = "open"
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    onToggleOpenVoiceChat(next)
                                }
                            },
                            color = if (isOpenVoiceChat) accent else CyberSurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("avatar_open_voice_chat_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Forum,
                                        contentDescription = "Open Voice Chat",
                                        tint = if (isOpenVoiceChat) OledBlack else accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = if (isOpenVoiceChat) "Open Voice Chat: ON" else "Open Voice Chat (Hands-Free)",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isOpenVoiceChat) OledBlack else accent
                                        )
                                        Text(
                                            text = if (isOpenVoiceChat) "Continuous back & forth listening" else "Talk without holding PTT",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isOpenVoiceChat) OledBlack.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (isTtsSpeaking || isBrainBusy) {
                                        wavPlayer.flushAndStop()
                                        tts.stop()
                                        onSetTtsSpeaking(false)
                                        onBargeInCancel()
                                    } else {
                                        ttsEnabled = !ttsEnabled
                                        if (!ttsEnabled) wavPlayer.flushAndStop()
                                    }
                                },
                                border = BorderStroke(1.dp, if (isTtsSpeaking || isBrainBusy) CyberDanger else accent.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("avatar_tts_toggle_button")
                            ) {
                                Icon(
                                    imageVector = when {
                                        isTtsSpeaking || isBrainBusy -> Icons.Rounded.Stop
                                        ttsEnabled -> Icons.AutoMirrored.Rounded.VolumeUp
                                        else -> Icons.AutoMirrored.Rounded.VolumeOff
                                    },
                                    contentDescription = null,
                                    tint = if (isTtsSpeaking || isBrainBusy) CyberDanger else accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = when {
                                        isTtsSpeaking || isBrainBusy -> "Stop"
                                        ttsEnabled -> "TTS On"
                                        else -> "Muted"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isTtsSpeaking || isBrainBusy) CyberDanger else accent,
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = onTriggerLipSyncTest,
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("test_lipsync_button")
                            ) {
                                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Test Lip", style = MaterialTheme.typography.labelMedium, color = accent, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = {
                                    showTextFallback = !showTextFallback
                                    showSettingsOverlay = false
                                },
                                border = BorderStroke(1.dp, if (showTextFallback) CyberCyan else accent.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("avatar_text_fallback_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Keyboard,
                                    contentDescription = null,
                                    tint = if (showTextFallback) CyberCyan else accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (showTextFallback) "Hide Keys" else "Type",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (showTextFallback) CyberCyan else accent,
                                    maxLines = 1
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Show Stage Captions",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Overlay spoken subtitles at the bottom of the 3D viewport",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = showStageCaptions,
                                onCheckedChange = { showStageCaptions = it },
                                modifier = Modifier.testTag("avatar_captions_toggle")
                            )
                        }

                        if (!isLiveInferenceReady) {
                            FirebaseOfflineNoticeBanner()
                        }
                        }
                    }
                }
            }
        }
    }
}

private fun CrispHighlight(accent: Color): Color = accent.copy(alpha = 1f)

internal fun cleanTextForTts(raw: String): String {
    return raw
        .replace(Regex("```[\\s\\S]*?```"), " Code block omitted. ")
        .replace(Regex("[#*_`>]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(1200)
}
