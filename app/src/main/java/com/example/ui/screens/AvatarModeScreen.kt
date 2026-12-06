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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.ai.TtsClauseEvent
import com.example.ui.AvatarSpeechTurn
import com.example.ui.components.FirebaseOfflineNoticeBanner
import com.example.ui.components.LilithTopBar
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberDanger
import com.example.ui.theme.CyberSurfaceCard
import com.example.ui.theme.CyberSurfaceElevated
import com.example.ui.theme.OledBlack
import java.util.Locale
import kotlin.math.sin

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import com.example.data.ai.TtsAudioFrameEvent
import com.example.data.local.ModelConfigEntity
import com.example.service.WavAudioQueuePlayer
import com.example.ui.components.FilamentAvatarStage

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
    screenOnEnabled: Boolean,
    isBrainBusy: Boolean,
    isThermalThrottled: Boolean,
    onHomeClick: () -> Unit,
    onPickAvatarUri: (Uri?) -> Unit,
    onSelectAvatarPath: (String?) -> Unit,
    onSelectAiModel: (ModelConfigEntity) -> Unit,
    onRefreshAvatars: () -> Unit,
    onPrewarmVoice: () -> Unit,
    onSelectSoulPreset: (String) -> Unit,
    onSelectWitMode: (String) -> Unit,
    onToggleOpenVoiceChat: (Boolean) -> Unit,
    onSetTtsSpeaking: (Boolean) -> Unit,
    onSubmitVoiceUtterance: (String) -> Unit,
    onConsumeSpeechTurn: () -> Unit,
    onConsumeTtsClause: (Long) -> Unit,
    onConsumeTtsAudioFrame: (Long) -> Unit = {},
    onBargeInCancel: () -> Unit,
    onTriggerLipSyncTest: () -> Unit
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
                voiceStatusMessage = "On-device speech recognizer unavailable; use the keyboard toggle below to chat."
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

    // Initialize TextToSpeech with UtteranceProgressListener for Avatar Lip-Sync & Open Voice Chat loop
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

    // Attach RecognitionListener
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

    // Keep screen awake when configured
    DisposableEffect(screenOnEnabled, isOpenVoiceChat) {
        val window = (context as? ComponentActivity)?.window
        if (screenOnEnabled || isOpenVoiceChat) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    // Mic Permission Launcher (requests permission for Open Voice Chat or Push-to-Talk)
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
            voiceStatusMessage = "Microphone access denied. Enable mic permission or use the text input."
        }
    }

    // Start or stop listening automatically when Open Voice Chat toggles
    LaunchedEffect(isOpenVoiceChat, hasMicPermission) {
        if (isOpenVoiceChat) {
            if (!hasMicPermission) {
                pendingAction = "open"
                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else if (!isBrainBusy && !isTtsSpeaking && !isPttHeld) {
                if (recognitionAvailable) {
                    startRecognition()
                } else {
                    voiceStatusMessage = "Speech recognizer unavailable on this emulator; use text prompt below."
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

    // Enqueue incoming Brain TTS_AUDIO_FRAME WAV chunks sequentially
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

    // Trigger clause-by-clause TTS prosody playback from TTS_CLAUSE_READY / streamed TOKEN_DELTA clauses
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

    // Trigger TTS + Lip-Sync whenever a whole-turn AI reply arrives (fallback if no clause heartbeats emitted)
    LaunchedEffect(latestSpeechTurn?.id, isTtsReady) {
        val turn = latestSpeechTurn ?: return@LaunchedEffect
        val cleanSpeech = cleanTextForTts(turn.text)
        if (cleanSpeech.isNotBlank() && latestTtsEnabled && isTtsReady) {
            // Ensure mic is off before Lilith speaks so she doesn't hear herself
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

    val stateStatusLabel = when {
        isPttHeld || isMicListening -> if (isOpenVoiceChat) "OPEN MIC // LISTENING TO YOU" else "PUSH-TO-TALK // LISTENING"
        isBrainBusy -> "LILITH THINKING..."
        isTtsSpeaking || isLipSyncing -> "LILITH SPEAKING (TTS + LIP-SYNC)"
        isOpenVoiceChat -> "OPEN VOICE CHAT READY"
        else -> "VOICE STANDBY // HOLD PTT OR ENABLE OPEN CHAT"
    }

    val displayRigTitle = avatarFileName?.substringAfterLast('/')?.ifBlank { null } ?: "RIG: HOLOGRAM_CYBER_V2"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
            .imePadding()
    ) {
        LilithTopBar(
            title = "Avatar Voice Chat",
            subtitle = displayRigTitle,
            isBrainBusy = isBrainBusy,
            isThermalThrottled = isThermalThrottled,
            onHomeClick = onHomeClick,
            trailingContent = {
                IconButton(
                    onClick = onRefreshAvatars,
                    modifier = Modifier.testTag("refresh_avatars_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Scan Auto-Rig & Downloads Avatars",
                        tint = accent
                    )
                }
                IconButton(
                    onClick = { vrmPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.testTag("load_vrm_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = "Load VRM or GLB Avatar",
                        tint = accent
                    )
                }
                IconButton(
                    onClick = { showTextFallback = !showTextFallback },
                    modifier = Modifier.testTag("avatar_text_fallback_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Keyboard,
                        contentDescription = "Toggle text voice fallback",
                        tint = if (showTextFallback) accent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )

        FirebaseOfflineNoticeBanner(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
        )

        // Unified 3D Model + AI Model + Soul Preset + Wit Mode Control Strip
        val active3dLabel = avatarFileName?.substringAfterLast('/')?.ifBlank { null } ?: "Hologram Rig"
        val activeAiModel = models.firstOrNull { it.isSelected } ?: models.firstOrNull()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp)
                .testTag("avatar_soul_preset_strip"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Dedicated 3D Avatar Model Dropdown Menu
            Box {
                FilterChip(
                    selected = true,
                    onClick = { avatarModelMenuExpanded = true },
                    leadingIcon = {
                        Icon(Icons.Rounded.ViewInAr, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    label = {
                        Text(
                            text = "3D: ${active3dLabel.take(18)}",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    },
                    trailingIcon = {
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Select 3D Avatar Model", modifier = Modifier.size(16.dp))
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                        selectedLabelColor = CyberCyan
                    ),
                    modifier = Modifier.testTag("avatar_3d_model_dropdown")
                )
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
                                    text = "No .glb/.vrm found in Download/vrm models",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {}
                        )
                    } else {
                        HorizontalDivider(color = accent.copy(alpha = 0.25f))
                        availableAvatarPaths.forEach { path ->
                            val shortName = path.substringAfterLast('/')
                            val isAutoRig = path.contains("rigged_avatar.glb")
                            DropdownMenuItem(
                                leadingIcon = {
                                    if (avatarFileName == path) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                                    }
                                },
                                text = {
                                    Column {
                                        Text(
                                            text = if (isAutoRig) "Auto-Rigged: $shortName" else shortName,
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
                        text = { Text("Browse Storage (.glb / .vrm / .gltf)...", color = accent) },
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

            // Dedicated AI Brain Model Dropdown Menu
            Box {
                FilterChip(
                    selected = true,
                    onClick = { aiModelMenuExpanded = true },
                    leadingIcon = {
                        Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    label = {
                        Text(
                            text = "AI: ${(activeAiModel?.name ?: "Default").take(18)}",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    },
                    trailingIcon = {
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Select AI Model", modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("avatar_ai_model_dropdown")
                )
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

            Box {
                FilterChip(
                    selected = true,
                    onClick = { soulMenuExpanded = true },
                    label = { Text("Soul: $soulPreset", style = MaterialTheme.typography.labelSmall) },
                    trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                DropdownMenu(
                    expanded = soulMenuExpanded,
                    onDismissRequest = { soulMenuExpanded = false },
                    modifier = Modifier.background(CyberSurfaceCard)
                ) {
                    listOf("velvet-vixen", "unfiltered-bestie", "lilith-core", "tactical-coder").forEach { preset ->
                        DropdownMenuItem(
                            text = { Text(preset) },
                            onClick = {
                                soulMenuExpanded = false
                                onSelectSoulPreset(preset)
                            }
                        )
                    }
                }
            }
            Box {
                FilterChip(
                    selected = true,
                    onClick = { witMenuExpanded = true },
                    label = { Text("Wit: $witMode", style = MaterialTheme.typography.labelSmall) },
                    trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyberCyan.copy(alpha = 0.16f),
                        selectedLabelColor = CyberCyan
                    )
                )
                DropdownMenu(
                    expanded = witMenuExpanded,
                    onDismissRequest = { witMenuExpanded = false },
                    modifier = Modifier.background(CyberSurfaceCard)
                ) {
                    listOf("Dark Humor", "Blunt Profanity", "Dirty Tease", "Dry Sarcasm").forEach { wit ->
                        DropdownMenuItem(
                            text = { Text(wit) },
                            onClick = {
                                witMenuExpanded = false
                                onSelectWitMode(wit)
                            }
                        )
                    }
                }
            }
            Surface(
                color = accent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
            ) {
                Text(
                    text = "AVATAR UNRESTRICTED",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }

        // 3D Filament Stage with Automatic Compose Hologram Fallback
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
                accent = accent
            )
        }

        // Voice State Badge & Live Conversation Transcript Box
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (currentEmotionCue.isNotBlank()) "$stateStatusLabel • $currentEmotionCue" else stateStatusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isTtsSpeaking) CyberCyan else accent,
                    fontWeight = FontWeight.Bold
                )
                if (isOpenVoiceChat) {
                    Surface(
                        color = accent.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, accent)
                    ) {
                        Text(
                            text = "HANDS-FREE LOOP",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (!voiceStatusMessage.isNullOrBlank()) {
                Text(
                    text = voiceStatusMessage.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberDanger
                )
            }

            Surface(
                color = CyberSurfaceCard,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val shownUser = livePartialTranscript.ifBlank { lastUserUtterance }
                    if (shownUser.isNotBlank()) {
                        Text(
                            text = "YOU: $shownUser",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val shownAi = streamingReply.ifBlank { latestReply.orEmpty() }
                    Text(
                        text = if (shownAi.isNotBlank()) {
                            "LILITH: ${cleanTextForTts(shownAi)}"
                        } else {
                            "LILITH: Hold Push-to-Talk or switch on Open Voice Chat to talk back and forth."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Optional Keyboard / Quick Voice Utterance Bar (for testing or quiet environments)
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

        // Secondary Row: Open Voice Chat Toggle + TTS Audio / Interrupt + Lip-Sync Test
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Open Voice Chat (Continuous Hands-Free Conversation) Button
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
                    .weight(1.35f)
                    .height(52.dp)
                    .testTag("avatar_open_voice_chat_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forum,
                        contentDescription = "Open Voice Chat",
                        tint = if (isOpenVoiceChat) OledBlack else accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (isOpenVoiceChat) "Open Voice: ON" else "Open Voice Chat",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (isOpenVoiceChat) OledBlack else accent,
                            maxLines = 1
                        )
                        Text(
                            text = if (isOpenVoiceChat) "Hands-free active" else "Talk back & forth",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOpenVoiceChat) OledBlack.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            // TTS Interrupt / Mute Button (also sends CANCEL_TASK barge-in)
            OutlinedButton(
                onClick = {
                    if (isTtsSpeaking || isBrainBusy) {
                        wavPlayer.flushAndStop()
                        tts.stop()
                        onSetTtsSpeaking(false)
                        onBargeInCancel()
                        if (isOpenVoiceChat && hasMicPermission) {
                            scheduleOpenVoiceRestart(250L)
                        }
                    } else {
                        ttsEnabled = !ttsEnabled
                        if (!ttsEnabled) wavPlayer.flushAndStop()
                    }
                },
                border = BorderStroke(1.dp, if (isTtsSpeaking || isBrainBusy) CyberDanger else accent.copy(alpha = 0.65f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(0.95f)
                    .height(52.dp)
                    .testTag("avatar_tts_toggle_button")
            ) {
                Icon(
                    imageVector = when {
                        isTtsSpeaking || isBrainBusy -> Icons.Rounded.Stop
                        ttsEnabled -> Icons.AutoMirrored.Rounded.VolumeUp
                        else -> Icons.AutoMirrored.Rounded.VolumeOff
                    },
                    contentDescription = if (isTtsSpeaking || isBrainBusy) "Stop / Barge-In" else "Toggle TTS Audio",
                    tint = if (isTtsSpeaking || isBrainBusy) CyberDanger else accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        isTtsSpeaking || isBrainBusy -> "Barge-In Stop"
                        ttsEnabled -> "TTS On"
                        else -> "TTS Mute"
                    },
                    color = if (isTtsSpeaking || isBrainBusy) CyberDanger else accent,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1
                )
            }
        }

        // Primary Push-to-Talk Button (Hold to Speak, Release to Send & hear Avatar TTS)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = if (isPttHeld) accent else CyberSurfaceCard,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(2.dp, if (isPttHeld) CrispHighlight(accent) else accent),
                modifier = Modifier
                    .weight(1f)
                    .height(62.dp)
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
                                    voiceStatusMessage = "Speech recognizer unavailable; use text input icon in top bar."
                                    showTextFallback = true
                                    return@detectTapGestures
                                }
                                // Barge-in: flush WAV queue + stop TTS + send VOICE_BARGE_IN if speaking/busy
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
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = when {
                                !hasMicPermission -> "GRANT MIC FOR PUSH TO TALK"
                                isPttHeld -> "LISTENING... RELEASE TO SEND"
                                else -> "HOLD FOR PUSH TO TALK"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isPttHeld) OledBlack else accent
                        )
                        Text(
                            text = if (isPttHeld) "Speak clearly into microphone" else "Hold to talk • Lilith replies with TTS",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isPttHeld) OledBlack.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Surface(
                onClick = onTriggerLipSyncTest,
                color = CyberSurfaceCard,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                modifier = Modifier
                    .size(62.dp)
                    .testTag("test_lipsync_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.RecordVoiceOver,
                        contentDescription = "Test Avatar TTS Voice",
                        tint = accent,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

private fun CrispHighlight(accent: Color): Color = accent.copy(alpha = 1f)

private fun cleanTextForTts(raw: String): String {
    return raw
        .replace(Regex("```[\\s\\S]*?```"), " Code block omitted. ")
        .replace(Regex("[#*_`>]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(1200)
}
