package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.ai.BrainDiagnosticsStatus
import com.example.data.ai.TtsAudioFrameEvent
import com.example.data.ai.TtsClauseEvent
import com.example.data.local.BotPersonaEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.HarnessSettingsState
import com.example.service.DeviceTelemetry
import com.example.service.WavAudioQueuePlayer
import com.example.ui.AvatarSpeechTurn
import com.example.ui.TerminalLine
import com.example.ui.components.FirebaseOfflineNoticeBanner
import com.example.ui.components.LilithTopBar
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberDanger
import java.util.Locale
import com.example.ui.theme.CyberSurfaceCard
import com.example.ui.theme.CyberSurfaceElevated
import com.example.ui.theme.CyberWarning
import com.example.ui.theme.OledBlack
import kotlin.math.sin

@Composable
fun AgentChatScreen(
    messages: List<ChatMessageEntity>,
    streamingReply: String,
    agentMode: String,
    activeBot: BotPersonaEntity?,
    settings: HarnessSettingsState,
    telemetry: DeviceTelemetry,
    isBrainBusy: Boolean,
    isLiveInferenceReady: Boolean = false,
    onHomeClick: () -> Unit,
    onModeChange: (String) -> Unit,
    onSendPrompt: (String) -> Unit,
    onUpdateScratchpad: (String) -> Unit,
    onClearChat: () -> Unit,
    onTriggerSwarm: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    var inputText by remember { mutableStateOf("") }
    var showCommandPalette by remember { mutableStateOf(false) }
    var showScratchpad by remember { mutableStateOf(false) }
    var scratchpadDraft by remember(settings.activeScratchpad) { mutableStateOf(settings.activeScratchpad) }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, streamingReply.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val modes = listOf("Standard", "REA", "Craft")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
            .imePadding()
            .pointerInput(Unit) {
                detectVerticalDragGestures { _, dragAmount ->
                    if (dragAmount > 26f) showCommandPalette = true
                    else if (dragAmount < -26f) showCommandPalette = false
                }
            }
    ) {
        LilithTopBar(
            title = "Agent // ${activeBot?.name ?: "Lilith Core"}",
            subtitle = "MODE: ${agentMode.uppercase()} • SWIPE DOWN FOR COMMAND PALETTE",
            isBrainBusy = isBrainBusy,
            isThermalThrottled = telemetry.isThermalThrottled,
            onHomeClick = onHomeClick,
            trailingContent = {
                IconButton(onClick = { showScratchpad = !showScratchpad }, modifier = Modifier.testTag("toggle_scratchpad_button")) {
                    Icon(Icons.Rounded.NoteAlt, contentDescription = "Active Notes", tint = accent)
                }
                IconButton(onClick = onClearChat, modifier = Modifier.testTag("clear_chat_button")) {
                    Icon(Icons.Rounded.ClearAll, contentDescription = "Clear Chat", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )

        // Mode Switcher & Command Palette toggle bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            modes.forEach { m ->
                val selected = agentMode == m
                FilterChip(
                    selected = selected,
                    onClick = { onModeChange(m) },
                    label = { Text(m, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.22f),
                        selectedLabelColor = accent
                    ),
                    modifier = Modifier.testTag("mode_chip_${m.lowercase()}")
                )
            }
            FilterChip(
                selected = false,
                onClick = {
                    if (!isBrainBusy) {
                        onSendPrompt("/compact")
                    }
                },
                label = { Text("Compact", style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = CyberCyan.copy(alpha = 0.12f),
                    labelColor = CyberCyan
                ),
                modifier = Modifier.testTag("agent_compact_memory_chip")
            )
            Surface(
                onClick = { showCommandPalette = !showCommandPalette },
                color = CyberSurfaceCard,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Palette", style = MaterialTheme.typography.labelSmall, color = accent)
                    Icon(
                        imageVector = if (showCommandPalette) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Collapsible Command Palette
        AnimatedVisibility(visible = showCommandPalette) {
            Surface(
                color = CyberSurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("COMMAND PALETTE", style = MaterialTheme.typography.labelSmall, color = accent)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickPaletteChip("/compact", CyberCyan) {
                            if (!isBrainBusy) {
                                onSendPrompt("/compact")
                            }
                            showCommandPalette = false
                        }
                        QuickPaletteChip("/rea inspect libbridge.so", accent) {
                            onModeChange("REA")
                            onSendPrompt("Inspect ELF exports and seccomp boundary in src/ipc_bridge.cpp")
                            showCommandPalette = false
                        }
                        QuickPaletteChip("/craft rust-cli", accent) {
                            onModeChange("Craft")
                            onSendPrompt("Generate a lightweight CLI blueprint via craft-anything")
                            showCommandPalette = false
                        }
                        QuickPaletteChip("/swarm", accent) {
                            onTriggerSwarm()
                            showCommandPalette = false
                        }
                    }
                }
            }
        }

        // Collapsible Active Notes (Shared Scratchpad)
        AnimatedVisibility(visible = showScratchpad) {
            Surface(
                color = CyberSurfaceCard,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ACTIVE NOTES // BRAIN SHARED SCRATCHPAD", style = MaterialTheme.typography.labelSmall, color = accent)
                        TextButtonLike("Save", accent) { onUpdateScratchpad(scratchpadDraft) }
                    }
                    OutlinedTextField(
                        value = scratchpadDraft,
                        onValueChange = { scratchpadDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.labelSmall,
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
                    )
                }
            }
        }

        if (!isLiveInferenceReady) {
            FirebaseOfflineNoticeBanner(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // Chat Stream
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty() && streamingReply.isBlank()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Lilith-OS Agent Channel Ready",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Switch between Standard, REA, or Craft modes. Queued prompts survive Brain tasks.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                Surface(
                    color = if (isUser) accent.copy(alpha = 0.14f) else CyberSurfaceCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (msg.isQueued) CyberWarning else if (isUser) accent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isUser) "OPERATOR [${msg.mode}]" else "${msg.botName.uppercase()} [${msg.mode}]",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isUser) accent else CyberCyan
                            )
                            if (msg.isQueued) {
                                Text("QUEUED (WAITING TASK_COMPLETED)", style = MaterialTheme.typography.labelSmall, color = CyberWarning)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = msg.content, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            if (streamingReply.isNotBlank()) {
                item {
                    Surface(
                        color = CyberSurfaceCard,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("STREAMING RESPONSE...", style = MaterialTheme.typography.labelSmall, color = accent)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = streamingReply, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }

        // Input Composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Command ${activeBot?.name ?: "Lilith"} ($agentMode)...") },
                modifier = Modifier
                    .weight(1f)
                    .testTag("agent_prompt_input"),
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    onSendPrompt(inputText)
                    inputText = ""
                }),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = {
                    onSendPrompt(inputText)
                    inputText = ""
                },
                modifier = Modifier
                    .size(50.dp)
                    .background(accent, CircleShape)
                    .testTag("agent_send_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send Prompt", tint = OledBlack)
            }
        }
    }
}

@Composable
private fun QuickPaletteChip(label: String, accent: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = OledBlack,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun TextButtonLike(label: String, color: Color, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

@Composable
fun VoiceModeScreen(
    isListening: Boolean,
    amplitude: Float,
    lastResponse: String?,
    streamingReply: String = "",
    latestSpeechTurn: AvatarSpeechTurn? = null,
    ttsClauses: List<TtsClauseEvent> = emptyList(),
    ttsAudioFrames: List<TtsAudioFrameEvent> = emptyList(),
    screenOnEnabled: Boolean,
    isBrainBusy: Boolean,
    isThermalThrottled: Boolean,
    isLiveInferenceReady: Boolean = false,
    onHomeClick: () -> Unit,
    onToggleMic: (Boolean) -> Unit,
    onUpdateVoiceState: (listening: Boolean, amplitude: Float?) -> Unit = { _, _ -> },
    onSetTtsSpeaking: (Boolean) -> Unit = {},
    onSubmitUtterance: (String) -> Unit,
    onConsumeSpeechTurn: () -> Unit = {},
    onConsumeTtsClause: (Long) -> Unit = {},
    onConsumeTtsAudioFrame: (Long) -> Unit = {},
    onBargeInCancel: () -> Unit = {},
    onPrewarmVoice: () -> Unit = {},
    onOpenAvatarMode: () -> Unit = {}
) {
    LaunchedEffect(Unit) {
        onPrewarmVoice()
    }
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var quickVoiceText by remember { mutableStateOf("") }
    var livePartial by remember { mutableStateOf("") }
    var voiceStatus by remember { mutableStateOf<String?>(null) }
    var isTtsReady by remember { mutableStateOf(false) }
    var isTtsSpeakingLocal by remember { mutableStateOf(false) }
    var localRms by remember { mutableFloatStateOf(amplitude) }

    val latestBrainBusy by rememberUpdatedState(isBrainBusy)
    val latestTtsSpeaking by rememberUpdatedState(isTtsSpeakingLocal)
    val latestOnSubmit by rememberUpdatedState(onSubmitUtterance)
    val latestOnUpdateVoiceState by rememberUpdatedState(onUpdateVoiceState)
    val latestOnSetTtsSpeaking by rememberUpdatedState(onSetTtsSpeaking)
    val latestOnBargeInCancel by rememberUpdatedState(onBargeInCancel)
    val latestOnPrewarmVoice by rememberUpdatedState(onPrewarmVoice)

    val recognitionAvailable = remember { SpeechRecognizer.isRecognitionAvailable(context) }
    val speechRecognizer = remember {
        if (recognitionAvailable) SpeechRecognizer.createSpeechRecognizer(context) else null
    }

    val wavPlayer = remember(context) {
        WavAudioQueuePlayer(
            context = context,
            onSpeakingChanged = { speaking ->
                isTtsSpeakingLocal = speaking
                latestOnSetTtsSpeaking(speaking)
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
                }
            }
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post {
                    isTtsSpeakingLocal = true
                    latestOnSetTtsSpeaking(true)
                }
            }

            override fun onDone(utteranceId: String?) {
                mainHandler.post {
                    isTtsSpeakingLocal = false
                    latestOnSetTtsSpeaking(false)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    isTtsSpeakingLocal = false
                    latestOnSetTtsSpeaking(false)
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post {
                    isTtsSpeakingLocal = false
                    latestOnSetTtsSpeaking(false)
                }
            }
        })
        engine
    }

    val startVoiceListening: () -> Unit = remember(speechRecognizer) {
        {
            latestOnPrewarmVoice()
            if (speechRecognizer == null) {
                voiceStatus = "SpeechRecognizer unavailable on device; use text box below."
                latestOnUpdateVoiceState(false, 0.12f)
            } else {
                if (latestTtsSpeaking || latestBrainBusy) {
                    wavPlayer.flushAndStop()
                    runCatching { tts.stop() }
                    isTtsSpeakingLocal = false
                    latestOnSetTtsSpeaking(false)
                    latestOnBargeInCancel()
                }
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                }
                runCatching {
                    speechRecognizer.cancel()
                    speechRecognizer.startListening(intent)
                    voiceStatus = null
                    latestOnUpdateVoiceState(true, 0.18f)
                }.onFailure {
                    voiceStatus = "Could not start microphone stream."
                    latestOnUpdateVoiceState(false, 0.12f)
                }
            }
        }
    }

    DisposableEffect(speechRecognizer) {
        if (speechRecognizer != null) {
            speechRecognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    latestOnUpdateVoiceState(true, 0.18f)
                }

                override fun onBeginningOfSpeech() {
                    latestOnUpdateVoiceState(true, 0.25f)
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val norm = ((rmsdB + 2f) / 12f).coerceIn(0.12f, 1.0f)
                    localRms = norm
                    latestOnUpdateVoiceState(true, norm)
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    localRms = 0.14f
                    latestOnUpdateVoiceState(false, 0.14f)
                }

                override fun onError(error: Int) {
                    localRms = 0.12f
                    latestOnUpdateVoiceState(false, 0.12f)
                    voiceStatus = when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            hasMicPermission = false
                            "Microphone permission denied."
                        }
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected — tap mic to speak again."
                        else -> "Speech recognizer paused (code $error)."
                    }
                }

                override fun onResults(results: Bundle?) {
                    localRms = 0.12f
                    latestOnUpdateVoiceState(false, 0.12f)
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    livePartial = ""
                    if (spoken.isNotBlank()) {
                        voiceStatus = null
                        latestOnSubmit(spoken)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val part = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    if (part.isNotBlank()) {
                        livePartial = part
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
            latestOnUpdateVoiceState(false, 0.12f)
            latestOnSetTtsSpeaking(false)
        }
    }

    LaunchedEffect(ttsAudioFrames) {
        if (ttsAudioFrames.isEmpty()) return@LaunchedEffect
        ttsAudioFrames.forEach { frame ->
            runCatching { speechRecognizer?.cancel() }
            latestOnUpdateVoiceState(false, 0.14f)
            wavPlayer.enqueue(frame)
            onConsumeTtsAudioFrame(frame.id)
        }
    }

    LaunchedEffect(ttsClauses, isTtsReady) {
        if (ttsClauses.isEmpty()) return@LaunchedEffect
        ttsClauses.forEach { clause ->
            if (isTtsReady) {
                val clean = cleanTextForTts(clause.text)
                if (clean.isNotBlank()) {
                    runCatching { speechRecognizer?.cancel() }
                    latestOnUpdateVoiceState(false, 0.14f)
                    runCatching {
                        tts.setPitch(clause.pitch.coerceIn(0.5f, 2.0f))
                        tts.setSpeechRate(clause.tempo.coerceIn(0.5f, 2.0f))
                        tts.speak(clean, TextToSpeech.QUEUE_ADD, null, "voice_clause_${clause.id}")
                        if (clause.pauseMs > 0L) {
                            tts.playSilentUtterance(
                                clause.pauseMs.coerceIn(20L, 4000L),
                                TextToSpeech.QUEUE_ADD,
                                "voice_pause_${clause.id}"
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
        val clean = cleanTextForTts(turn.text)
        if (clean.isNotBlank() && isTtsReady) {
            runCatching { speechRecognizer?.cancel() }
            latestOnUpdateVoiceState(false, 0.14f)
            tts.setPitch(1.0f)
            tts.setSpeechRate(1.0f)
            tts.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "voice_turn_${turn.id}")
            onConsumeSpeechTurn()
        } else {
            onConsumeSpeechTurn()
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMicPermission = granted
        if (granted) {
            startVoiceListening()
        } else {
            onToggleMic(false)
            voiceStatus = "Microphone permission required for hands-free voice capture."
        }
    }

    // Keep screen fully awake while Voice Mode is active if toggled in Wake Management
    DisposableEffect(screenOnEnabled) {
        val window = (context as? ComponentActivity)?.window
        if (screenOnEnabled) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val infinite = rememberInfiniteTransition(label = "eq")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "eq_phase"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LilithTopBar(
            title = "Voice Mode",
            subtitle = if (screenOnEnabled) "FULL-DUPLEX VOICE • SCREEN-ON" else "FULL-DUPLEX OLED VOICE",
            isBrainBusy = isBrainBusy,
            isThermalThrottled = isThermalThrottled,
            onHomeClick = onHomeClick,
            trailingContent = {
                OutlinedButton(
                    onClick = onOpenAvatarMode,
                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.7f)),
                    modifier = Modifier.testTag("voice_open_avatar_button")
                ) {
                    Icon(Icons.Rounded.Face, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("3D Avatar", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                }
            }
        )

        if (!isLiveInferenceReady) {
            FirebaseOfflineNoticeBanner(modifier = Modifier.padding(horizontal = 16.dp))
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Neon Equalizer Canvas driven by real SpeechRecognizer RMS or active TTS speech
        val visualLevel = when {
            isListening -> maxOf(amplitude, localRms)
            isTtsSpeakingLocal -> 0.55f
            else -> 0.16f
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .heightIn(min = 84.dp, max = 200.dp)
                .padding(horizontal = 24.dp)
        ) {
            val barCount = 28
            val spacing = size.width / barCount
            val barWidth = spacing * 0.56f
            val midY = size.height / 2f
            for (i in 0 until barCount) {
                val wave = sin(phase + i * 0.45f)
                val barHeight = (size.height * 0.14f) + (size.height * 0.65f * visualLevel * ((wave + 1f) * 0.5f))
                drawRoundRect(
                    color = (if (isTtsSpeakingLocal) CyberCyan else accent).copy(
                        alpha = if (isListening || isTtsSpeakingLocal) 0.95f else 0.45f
                    ),
                    topLeft = Offset(i * spacing + (spacing - barWidth) / 2f, midY - barHeight / 2f),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
        }

        Text(
            text = when {
                isListening -> "LISTENING // REAL MIC STREAM"
                isTtsSpeakingLocal -> "SPEAKING // BARGE-IN READY"
                isBrainBusy -> "THINKING // BRAIN STREAM"
                else -> "STANDBY // TAP MIC TO SPEAK"
            },
            style = MaterialTheme.typography.labelLarge,
            color = if (isTtsSpeakingLocal) CyberCyan else accent
        )

        val displayCardText = voiceStatus ?: livePartial.ifBlank { streamingReply.ifBlank { lastResponse.orEmpty() } }
        if (displayCardText.isNotBlank()) {
            Surface(
                color = CyberSurfaceCard,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, (if (voiceStatus != null) CyberDanger else accent).copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = cleanTextForTts(displayCardText).ifBlank { displayCardText }.take(220),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (voiceStatus != null) CyberDanger else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }
        } else {
            Spacer(modifier = Modifier.height(10.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = quickVoiceText,
                onValueChange = { quickVoiceText = it },
                placeholder = { Text("Speak or type a voice turn...") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    if (quickVoiceText.isNotBlank()) {
                        onSubmitUtterance(quickVoiceText)
                        quickVoiceText = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack)
            ) {
                Text("Send")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = {
                    onPrewarmVoice()
                    if (!hasMicPermission) {
                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else if (isListening) {
                        runCatching { speechRecognizer?.stopListening() }
                        onUpdateVoiceState(false, 0.12f)
                    } else {
                        startVoiceListening()
                    }
                },
                shape = CircleShape,
                color = if (isListening) accent else CyberSurfaceCard,
                border = BorderStroke(2.dp, accent),
                modifier = Modifier
                    .size(76.dp)
                    .testTag("voice_mic_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (hasMicPermission) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                        contentDescription = "Toggle Voice Microphone",
                        tint = if (isListening) OledBlack else accent,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            if (isTtsSpeakingLocal || isBrainBusy) {
                Surface(
                    onClick = {
                        wavPlayer.flushAndStop()
                        runCatching { tts.stop() }
                        isTtsSpeakingLocal = false
                        onSetTtsSpeaking(false)
                        onBargeInCancel()
                    },
                    shape = CircleShape,
                    color = CyberDanger.copy(alpha = 0.18f),
                    border = BorderStroke(1.5.dp, CyberDanger),
                    modifier = Modifier
                        .size(60.dp)
                        .testTag("voice_stop_bargein_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Stop Voice Barge-In",
                            tint = CyberDanger,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(22.dp))
    }
}

@Composable
fun TerminalScreen(
    lines: List<TerminalLine>,
    netBlocked: Boolean,
    distro: String,
    isBrainBusy: Boolean,
    isThermalThrottled: Boolean,
    brainDiagnostics: BrainDiagnosticsStatus = BrainDiagnosticsStatus(),
    onHomeClick: () -> Unit,
    onToggleNet: () -> Unit,
    onExecuteCommand: (String) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    var cmdInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) {
            listState.animateScrollToItem(lines.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
            .imePadding()
    ) {
        LilithTopBar(
            title = "Proot Terminal",
            subtitle = "$distro • SANDBOXED",
            isBrainBusy = isBrainBusy,
            isThermalThrottled = isThermalThrottled,
            onHomeClick = onHomeClick,
            trailingContent = {
                Surface(
                    onClick = onToggleNet,
                    color = if (netBlocked) CyberSurfaceCard else CyberWarning.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (netBlocked) accent else CyberWarning)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Security,
                            contentDescription = "Sandbox network lock",
                            tint = if (netBlocked) accent else CyberWarning,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (netBlocked) "NET:OFF" else "NET:RESTRICTED",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (netBlocked) accent else CyberWarning
                        )
                    }
                }
            }
        )

        // Quick command chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("brain-logs", "ls", "seccomp-status", "rea --status", "craft --version").forEach { quick ->
                QuickPaletteChip(quick, accent) { onExecuteCommand(quick) }
            }
        }

        if (brainDiagnostics.promptCacheStatus != null || brainDiagnostics.compactorStatus != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .testTag("terminal_brain_diagnostics_chips"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                brainDiagnostics.promptCacheStatus?.let { status ->
                    Surface(
                        color = CyberCyan.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberCyan,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                brainDiagnostics.compactorStatus?.let { status ->
                    Surface(
                        color = accent.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(lines, key = { it.id }) { line ->
                Text(
                    text = line.text,
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        line.isError -> CyberDanger
                        line.isAccent -> accent
                        else -> MaterialTheme.colorScheme.onBackground
                    }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = cmdInput,
                onValueChange = { cmdInput = it },
                placeholder = { Text("kali@lilith-proot:~$") },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .weight(1f)
                    .testTag("terminal_command_input"),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    onExecuteCommand(cmdInput)
                    cmdInput = ""
                }),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    onExecuteCommand(cmdInput)
                    cmdInput = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                modifier = Modifier.testTag("terminal_run_button")
            ) {
                Icon(Icons.Rounded.Terminal, contentDescription = "Execute", modifier = Modifier.size(18.dp))
            }
        }
    }
}
