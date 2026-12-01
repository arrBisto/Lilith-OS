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

@Composable
fun AvatarModeScreen(
    avatarFileName: String?,
    isLipSyncing: Boolean,
    isOpenVoiceChat: Boolean,
    isTtsSpeaking: Boolean,
    lastUserUtterance: String,
    streamingReply: String,
    latestReply: String?,
    latestSpeechTurn: AvatarSpeechTurn?,
    screenOnEnabled: Boolean,
    isBrainBusy: Boolean,
    isThermalThrottled: Boolean,
    onHomeClick: () -> Unit,
    onPickAvatarUri: (Uri?) -> Unit,
    onToggleOpenVoiceChat: (Boolean) -> Unit,
    onSetTtsSpeaking: (Boolean) -> Unit,
    onSubmitVoiceUtterance: (String) -> Unit,
    onConsumeSpeechTurn: () -> Unit,
    onTriggerLipSyncTest: () -> Unit
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0f) }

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

    val recognitionAvailable = remember {
        SpeechRecognizer.isRecognitionAvailable(context)
    }

    val speechRecognizer = remember {
        if (recognitionAvailable) SpeechRecognizer.createSpeechRecognizer(context) else null
    }

    val startRecognition: () -> Unit = remember(speechRecognizer) {
        {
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

    // Trigger TTS + Lip-Sync whenever a new AI reply arrives for the Avatar Voice Chat
    LaunchedEffect(latestSpeechTurn?.id, isTtsReady) {
        val turn = latestSpeechTurn ?: return@LaunchedEffect
        val cleanSpeech = cleanTextForTts(turn.text)
        if (cleanSpeech.isNotBlank() && latestTtsEnabled && isTtsReady) {
            // Ensure mic is off before Lilith speaks so she doesn't hear herself
            runCatching { speechRecognizer?.cancel() }
            isMicListening = false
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

    val infinite = rememberInfiniteTransition(label = "avatar_idle")
    val breathe by infinite.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Reverse),
        label = "breathe"
    )
    val lipPulse by infinite.animateFloat(
        initialValue = 0.2f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(150, easing = LinearEasing), RepeatMode.Reverse),
        label = "lip_pulse"
    )

    val stateStatusLabel = when {
        isPttHeld || isMicListening -> if (isOpenVoiceChat) "OPEN MIC // LISTENING TO YOU" else "PUSH-TO-TALK // LISTENING"
        isBrainBusy -> "LILITH THINKING..."
        isTtsSpeaking || isLipSyncing -> "LILITH SPEAKING (TTS + LIP-SYNC)"
        isOpenVoiceChat -> "OPEN VOICE CHAT READY"
        else -> "VOICE STANDBY // HOLD PTT OR ENABLE OPEN CHAT"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
            .imePadding()
    ) {
        LilithTopBar(
            title = "Avatar Voice Chat",
            subtitle = avatarFileName ?: "RIG: LILITH_CYBER_V2.VRM",
            isBrainBusy = isBrainBusy,
            isThermalThrottled = isThermalThrottled,
            onHomeClick = onHomeClick,
            trailingContent = {
                IconButton(
                    onClick = { vrmPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.testTag("load_vrm_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = "Load VRM or GLTF Avatar",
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

        // 3D Interactive Avatar Stage
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        yaw = (yaw + dragAmount.x * 0.18f).coerceIn(-35f, 35f)
                        pitch = (pitch - dragAmount.y * 0.18f).coerceIn(-25f, 25f)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            // Audio-reactive Hologram Halo & Voice Waveform Ring
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = size.minDimension * 0.34f
                val activeBoost = when {
                    isMicListening -> micRmsLevel * 28f
                    isTtsSpeaking || isLipSyncing -> lipPulse * 22f
                    else -> 0f
                }
                val glowColor = if (isMicListening) accent else if (isTtsSpeaking || isLipSyncing) CyberCyan else accent

                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(glowColor.copy(alpha = if (isMicListening || isTtsSpeaking) 0.34f else 0.2f), Color.Transparent),
                        center = center,
                        radius = size.minDimension * 0.48f
                    ),
                    radius = size.minDimension * 0.48f,
                    center = center
                )

                drawCircle(
                    color = glowColor.copy(alpha = if (isMicListening || isTtsSpeaking || isLipSyncing) 0.92f else 0.38f),
                    radius = baseRadius + activeBoost * 0.45f,
                    center = center,
                    style = Stroke(width = if (isMicListening || isTtsSpeaking) 5f else 2.5f)
                )

                if (isMicListening || isTtsSpeaking || isLipSyncing) {
                    val spokeCount = 32
                    for (i in 0 until spokeCount) {
                        val angle = (i.toFloat() / spokeCount) * 6.283185f
                        val level = if (isMicListening) micRmsLevel else lipPulse
                        val len = 10f + 22f * level * ((sin(angle * 4f + lipPulse * 6.28f) + 1f) * 0.5f)
                        val rInner = baseRadius + 10f
                        val rOuter = rInner + len
                        drawLine(
                            color = glowColor.copy(alpha = 0.8f),
                            start = Offset(
                                center.x + kotlin.math.cos(angle) * rInner,
                                center.y + kotlin.math.sin(angle) * rInner
                            ),
                            end = Offset(
                                center.x + kotlin.math.cos(angle) * rOuter,
                                center.y + kotlin.math.sin(angle) * rOuter
                            ),
                            strokeWidth = 3f
                        )
                    }
                }
            }

            // 3D-tilted Avatar Core + Lip-Sync Bar
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    rotationY = yaw
                    rotationX = pitch
                    translationY = breathe
                }
            ) {
                Surface(
                    shape = CircleShape,
                    color = OledBlack,
                    border = BorderStroke(
                        width = if (isMicListening || isTtsSpeaking) 3.dp else 2.dp,
                        color = if (isTtsSpeaking) CyberCyan else accent
                    ),
                    modifier = Modifier.size(188.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.lilith_icon),
                        contentDescription = "Lilith-OS Interactive Voice Avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                // Real-time lip-sync / mic amplitude indicator bar
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activeBars = 7
                    for (i in 0 until activeBars) {
                        val weightFactor = when {
                            isTtsSpeaking || isLipSyncing -> ((sin(lipPulse * 6.28f + i * 0.9f) + 1f) * 0.5f)
                            isMicListening -> micRmsLevel * ((sin(lipPulse * 4f + i) + 1f) * 0.5f)
                            else -> 0.15f
                        }
                        Box(
                            modifier = Modifier
                                .width(6.dp)
                                .height((6 + 18 * weightFactor).dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    when {
                                        isTtsSpeaking || isLipSyncing -> CyberCyan
                                        isMicListening -> accent
                                        else -> accent.copy(alpha = 0.35f)
                                    }
                                )
                        )
                    }
                }
            }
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
                    text = stateStatusLabel,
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

            // TTS Interrupt / Mute Button
            OutlinedButton(
                onClick = {
                    if (isTtsSpeaking) {
                        tts.stop()
                        onSetTtsSpeaking(false)
                        if (isOpenVoiceChat && hasMicPermission && !isBrainBusy) {
                            scheduleOpenVoiceRestart(250L)
                        }
                    } else {
                        ttsEnabled = !ttsEnabled
                    }
                },
                border = BorderStroke(1.dp, if (isTtsSpeaking) CyberDanger else accent.copy(alpha = 0.65f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(0.95f)
                    .height(52.dp)
                    .testTag("avatar_tts_toggle_button")
            ) {
                Icon(
                    imageVector = when {
                        isTtsSpeaking -> Icons.Rounded.Stop
                        ttsEnabled -> Icons.AutoMirrored.Rounded.VolumeUp
                        else -> Icons.AutoMirrored.Rounded.VolumeOff
                    },
                    contentDescription = if (isTtsSpeaking) "Stop Speaking" else "Toggle TTS Audio",
                    tint = if (isTtsSpeaking) CyberDanger else accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        isTtsSpeaking -> "Stop TTS"
                        ttsEnabled -> "TTS On"
                        else -> "TTS Mute"
                    },
                    color = if (isTtsSpeaking) CyberDanger else accent,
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
                                // Barge-in: stop Lilith TTS if currently speaking
                                if (latestTtsSpeaking) {
                                    tts.stop()
                                    onSetTtsSpeaking(false)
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
