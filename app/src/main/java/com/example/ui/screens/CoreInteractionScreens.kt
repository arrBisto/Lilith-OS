package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.data.local.BotPersonaEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.HarnessSettingsState
import com.example.service.DeviceTelemetry
import com.example.ui.TerminalLine
import com.example.ui.components.FirebaseOfflineNoticeBanner
import com.example.ui.components.LilithTopBar
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberDanger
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
            Spacer(modifier = Modifier.weight(1f))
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

        FirebaseOfflineNoticeBanner(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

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
    screenOnEnabled: Boolean,
    isBrainBusy: Boolean,
    isThermalThrottled: Boolean,
    onHomeClick: () -> Unit,
    onToggleMic: (Boolean) -> Unit,
    onSubmitUtterance: (String) -> Unit,
    onPrewarmVoice: () -> Unit = {}
) {
    LaunchedEffect(Unit) {
        onPrewarmVoice()
    }
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var quickVoiceText by remember { mutableStateOf("") }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMicPermission = granted
        if (granted) onToggleMic(true)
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
            subtitle = if (screenOnEnabled) "SCREEN-ON LOCK ACTIVE" else "OLED VOICE LINK",
            isBrainBusy = isBrainBusy,
            isThermalThrottled = isThermalThrottled,
            onHomeClick = onHomeClick
        )

        FirebaseOfflineNoticeBanner(modifier = Modifier.padding(horizontal = 16.dp))

        Spacer(modifier = Modifier.weight(1f))

        // Neon Green Equalizer Canvas
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .padding(horizontal = 24.dp)
        ) {
            val barCount = 28
            val spacing = size.width / barCount
            val barWidth = spacing * 0.56f
            val midY = size.height / 2f
            for (i in 0 until barCount) {
                val wave = sin(phase + i * 0.45f)
                val factor = if (isListening) amplitude else 0.16f
                val barHeight = (size.height * 0.14f) + (size.height * 0.65f * factor * ((wave + 1f) * 0.5f))
                drawRoundRect(
                    color = accent.copy(alpha = if (isListening) 0.95f else 0.45f),
                    topLeft = Offset(i * spacing + (spacing - barWidth) / 2f, midY - barHeight / 2f),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
        }

        Text(
            text = if (isListening) "LISTENING // VOICE STREAM OPEN" else "STANDBY // TAP MIC TO ENGAGE",
            style = MaterialTheme.typography.labelLarge,
            color = accent
        )

        if (!lastResponse.isNullOrBlank()) {
            Surface(
                color = CyberSurfaceCard,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = lastResponse.take(260),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = quickVoiceText,
                onValueChange = { quickVoiceText = it },
                placeholder = { Text("Speak or simulate voice prompt...") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    onSubmitUtterance(quickVoiceText)
                    quickVoiceText = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack)
            ) {
                Text("Send")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Surface(
            onClick = {
                onPrewarmVoice()
                if (!hasMicPermission) {
                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                } else {
                    onToggleMic(true)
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
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("ls", "seccomp-status", "rea --status", "craft --version").forEach { quick ->
                QuickPaletteChip(quick, accent) { onExecuteCommand(quick) }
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
