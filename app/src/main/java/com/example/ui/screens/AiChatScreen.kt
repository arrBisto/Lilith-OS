package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.ai.BrainDiagnosticsStatus
import com.example.data.ai.ChatAttachment
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ModelConfigEntity
import com.example.service.DeviceTelemetry
import com.example.ui.components.FirebaseOfflineNoticeBanner
import com.example.ui.components.LilithTopBar
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberDanger
import com.example.ui.theme.CyberSurfaceCard
import com.example.ui.theme.CyberSurfaceElevated
import com.example.ui.theme.CyberWarning
import com.example.ui.theme.OledBlack
import java.util.Locale

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import java.io.File

@Composable
fun AiChatScreen(
    messages: List<ChatMessageEntity>,
    streamingReply: String,
    models: List<ModelConfigEntity>,
    pendingAttachments: List<ChatAttachment>,
    reasoningMode: String,
    includeRag: Boolean,
    allowDeviceActions: Boolean,
    telemetry: DeviceTelemetry,
    isBrainBusy: Boolean,
    isBrainConnected: Boolean = false,
    hasCloudKeyForModel: Boolean = false,
    brainDiagnostics: BrainDiagnosticsStatus = BrainDiagnosticsStatus(),
    onHomeClick: () -> Unit,
    onSelectModel: (ModelConfigEntity) -> Unit,
    onSwitchOfflineOnline: (Boolean) -> Unit,
    onCycleReasoningMode: (String) -> Unit,
    onToggleRag: () -> Unit,
    onToggleAllowDeviceActions: (Boolean) -> Unit,
    onAttachPhoto: (android.net.Uri?) -> Unit,
    onAttachFile: (android.net.Uri?) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSendPrompt: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onRegenerateLast: () -> Unit,
    onExportMessage: (String) -> Unit,
    onClearChat: () -> Unit,
    onInstallApk: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val accent = MaterialTheme.colorScheme.primary

    var inputText by remember { mutableStateOf("") }
    var modelDropdownExpanded by remember { mutableStateOf(false) }
    var attachMenuExpanded by remember { mutableStateOf(false) }
    var localNotice by remember { mutableStateOf<String?>(null) }
    var speakingMessageId by remember { mutableStateOf<Long?>(null) }
    var fullscreenImagePath by remember { mutableStateOf<String?>(null) }

    // Android TextToSpeech for reading AI responses aloud
    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                instance?.language = Locale.getDefault()
            }
        }
        instance
    }
    DisposableEffect(Unit) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        onAttachPhoto(uri)
    }

    // Zero-permission SAF Document Picker
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        onAttachFile(uri)
    }

    // Android Speech Dictation Launcher
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val matches = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                inputText = if (inputText.isBlank()) spoken else "$inputText $spoken"
            }
        }
    }

    val selectedModel = models.firstOrNull { it.isSelected } ?: models.firstOrNull()
    val isOfflineMode = selectedModel?.provider == "GGUF Offline"
    val filteredModels = remember(models, isOfflineMode) {
        val targetProvider = if (isOfflineMode) "GGUF Offline" else "Online API"
        models.filter { it.provider == targetProvider }.ifEmpty { models }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, streamingReply.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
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
            title = "AI Chat",
            subtitle = if (isOfflineMode) "OFFLINE GGUF ENGINE" else "ONLINE CLOUD API",
            isBrainBusy = isBrainBusy,
            isThermalThrottled = telemetry.isThermalThrottled,
            onHomeClick = onHomeClick,
            trailingContent = {
                IconButton(
                    onClick = onClearChat,
                    modifier = Modifier.testTag("chat_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ClearAll,
                        contentDescription = "Clear Chat",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )

        // Model Control Bar: Offline/Online Switch Button + Model Dropdown
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = { onSwitchOfflineOnline(!isOfflineMode) },
                color = if (isOfflineMode) accent.copy(alpha = 0.16f) else CyberSurfaceCard,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.5.dp, accent),
                modifier = Modifier.testTag("chat_offline_online_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isOfflineMode) Icons.Rounded.Memory else Icons.Rounded.Cloud,
                        contentDescription = "Switch between offline and online models",
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isOfflineMode) "OFFLINE" else "ONLINE",
                        style = MaterialTheme.typography.labelLarge,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                Surface(
                    onClick = { modelDropdownExpanded = true },
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_model_dropdown")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedModel?.name ?: "Select Model",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1
                            )
                            Text(
                                text = "${selectedModel?.parameterSize ?: ""} • ${selectedModel?.quantization ?: ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                maxLines = 1
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = "Change model",
                            tint = accent
                        )
                    }
                }

                DropdownMenu(
                    expanded = modelDropdownExpanded,
                    onDismissRequest = { modelDropdownExpanded = false },
                    modifier = Modifier
                        .background(CyberSurfaceElevated)
                        .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                ) {
                    filteredModels.forEach { model ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = model.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (model.isSelected) accent else MaterialTheme.colorScheme.onBackground,
                                        fontWeight = if (model.isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                    Text(
                                        text = "${model.provider} • ${model.parameterSize} • ${model.quantization}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                onSelectModel(model)
                                modelDropdownExpanded = false
                            }
                        )
                    }
                }
            }
        }

        // Agentic Harness Feature Chips (Reasoning, @RAG, Quick Actions)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val nextReasoning = when (reasoningMode) {
                "Fast" -> "Deep Think"
                "Deep Think" -> "Agentic"
                else -> "Fast"
            }
            ChatFeatureChip(
                icon = Icons.Rounded.Psychology,
                label = "Mode: $reasoningMode",
                active = reasoningMode != "Fast",
                accent = accent,
                onClick = { onCycleReasoningMode(nextReasoning) }
            )
            ChatFeatureChip(
                icon = Icons.AutoMirrored.Rounded.MenuBook,
                label = if (includeRag) "@RAG: ON" else "@RAG: OFF",
                active = includeRag,
                accent = accent,
                onClick = onToggleRag
            )
            ChatFeatureChip(
                icon = Icons.Rounded.TouchApp,
                label = if (allowDeviceActions) "Actions: ON" else "Actions: OFF",
                active = allowDeviceActions,
                accent = if (allowDeviceActions) CyberWarning else accent,
                onClick = { onToggleAllowDeviceActions(!allowDeviceActions) }
            )
            ChatFeatureChip(
                icon = Icons.Rounded.Memory,
                label = "Compact Memory",
                active = false,
                accent = CyberCyan,
                testTagName = "chat_compact_memory_chip",
                onClick = {
                    if (isBrainBusy) {
                        localNotice = "Brain busy — wait for active task before compacting memory."
                    } else {
                        onSendPrompt("/compact")
                    }
                }
            )
            ChatFeatureChip(
                icon = Icons.Rounded.Terminal,
                label = "Audit Workspace",
                active = false,
                accent = accent,
                onClick = {
                    inputText = "Audit workspace files and summarize seccomp sandbox rules."
                }
            )
            ChatFeatureChip(
                icon = Icons.Rounded.AutoAwesome,
                label = "Draft Lua Plugin",
                active = false,
                accent = accent,
                onClick = {
                    inputText = "Draft a Cordis Lua wrapper plugin for inspecting JSON payloads."
                }
            )
        }

        if (brainDiagnostics.promptCacheStatus != null || brainDiagnostics.compactorStatus != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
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

        when {
            !isOfflineMode && hasCloudKeyForModel -> {
                Surface(
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "Cloud API active (${selectedModel?.name ?: "Online"}) • Vault key unlocked",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberCyan,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
            !isOfflineMode && isBrainConnected -> {
                Surface(
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "Brain UDS connected • routing ${selectedModel?.name ?: "Online"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
            !isOfflineMode -> {
                FirebaseOfflineNoticeBanner(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 3.dp),
                    message = "No Vault key found for ${selectedModel?.name ?: "Online API"} — add OPENROUTER_API_KEY (or provider key) in Settings → Vault & Security."
                )
            }
            isBrainConnected -> {
                Surface(
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "Local GGUF Live via C++ Brain UDS (${selectedModel?.name}). Local RAG & Gotcha active.",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
            else -> {
                FirebaseOfflineNoticeBanner(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 3.dp),
                    message = "C++ Brain UDS standby for ${selectedModel?.name ?: "GGUF"} — tap Dashboard UDS badge / Settings → AI & Brain, or add OPENROUTER_API_KEY in Vault for failover."
                )
            }
        }

        if (localNotice != null) {
            Surface(
                color = CyberSurfaceElevated,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(localNotice.orEmpty(), style = MaterialTheme.typography.labelSmall, color = accent)
                    IconButton(onClick = { localNotice = null }, modifier = Modifier.size(22.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = accent, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        // Chatbox Message Feed
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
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
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(38.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Lilith-OS Agentic Chatbox",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tap + to attach photos or files, switch Online/Offline models, or dictate with voice.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            itemsIndexed(messages, key = { _, msg -> msg.id }) { index, msg ->
                val isUser = msg.role == "user"
                val isLastAssistant = !isUser && index == messages.lastIndex
                Surface(
                    color = if (isUser) accent.copy(alpha = 0.14f) else CyberSurfaceCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (msg.isQueued) CyberWarning else if (isUser) accent.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isUser) "YOU" else "${msg.botName.uppercase()} • ${selectedModel?.id ?: ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isUser) accent else CyberCyan
                            )
                            if (msg.isQueued) {
                                Text("QUEUED", style = MaterialTheme.typography.labelSmall, color = CyberWarning)
                            }
                        }

                        if (msg.attachmentsSummary.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                color = OledBlack,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = msg.attachmentsSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (msg.imagePath.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                color = OledBlack,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { fullscreenImagePath = msg.imagePath }
                                    .testTag("generated_image_card_${msg.id}")
                            ) {
                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "GENERATED IMAGE • ${msg.imagePath.substringAfterLast('/')}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent
                                    )
                                    AsyncImage(
                                        model = File(msg.imagePath),
                                        contentDescription = "Generated image: ${msg.content}",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 160.dp, max = 280.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        FormattedChatContent(
                            content = msg.content,
                            accent = accent,
                            onCopyCode = { code ->
                                clipboard.setText(AnnotatedString(code))
                                localNotice = "Copied code block to clipboard."
                            }
                        )

                        val apkPathMatch = remember(msg.content) {
                            Regex("""APK_OK\s+path=([^\s"'<>|]+)""").find(msg.content)?.groupValues?.getOrNull(1)
                                ?.trim('"', '\'', '`', ',', ';', ')', ']')
                        }
                        if (!apkPathMatch.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = { onInstallApk(apkPathMatch) },
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                                modifier = Modifier.fillMaxWidth().testTag("chat_install_apk_${msg.id}")
                            ) {
                                Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Install ${apkPathMatch.substringAfterLast('/')}")
                            }
                        }

                        // Per-message modern toolbar
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MessageActionIcon(
                                icon = Icons.Rounded.ContentCopy,
                                label = "Copy",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            ) {
                                clipboard.setText(AnnotatedString(msg.content))
                                localNotice = "Copied message to clipboard."
                            }
                            if (!isUser) {
                                val isSpeaking = speakingMessageId == msg.id
                                MessageActionIcon(
                                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                    label = if (isSpeaking) "Stop" else "Speak",
                                    tint = if (isSpeaking) accent else MaterialTheme.colorScheme.onSurfaceVariant
                                ) {
                                    if (isSpeaking) {
                                        tts.stop()
                                        speakingMessageId = null
                                    } else {
                                        speakingMessageId = msg.id
                                        tts.speak(msg.content.take(1500), TextToSpeech.QUEUE_FLUSH, null, "msg_${msg.id}")
                                    }
                                }
                                MessageActionIcon(
                                    icon = Icons.Rounded.SaveAlt,
                                    label = "Save",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                ) {
                                    onExportMessage(msg.content)
                                }
                                if (isLastAssistant && !isBrainBusy) {
                                    MessageActionIcon(
                                        icon = Icons.Rounded.Refresh,
                                        label = "Retry",
                                        tint = accent
                                    ) {
                                        onRegenerateLast()
                                    }
                                }
                            }
                        }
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
                            Text("STREAMING...", style = MaterialTheme.typography.labelSmall, color = accent)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = streamingReply, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }

        // Pending Attachments Preview Strip
        if (pendingAttachments.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pendingAttachments.forEach { att ->
                    Surface(
                        color = CyberSurfaceCard,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (att.isImage) {
                                AsyncImage(
                                    model = att.uriString,
                                    contentDescription = att.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.InsertDriveFile,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = att.displayName.take(20),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            IconButton(
                                onClick = { onRemoveAttachment(att.id) },
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove attachment",
                                    tint = CyberDanger,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Modern Agentic Composer Bar: [+] Attachment Menu + TextBox + Mic + Send/Stop
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                IconButton(
                    onClick = { attachMenuExpanded = true },
                    modifier = Modifier
                        .size(48.dp)
                        .border(1.dp, accent.copy(alpha = 0.65f), CircleShape)
                        .background(CyberSurfaceCard, CircleShape)
                        .testTag("chat_attach_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add photos or files",
                        tint = accent
                    )
                }

                DropdownMenu(
                    expanded = attachMenuExpanded,
                    onDismissRequest = { attachMenuExpanded = false },
                    modifier = Modifier
                        .background(CyberSurfaceElevated)
                        .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                ) {
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = accent)
                        },
                        text = {
                            Column {
                                Text("Add Photo", style = MaterialTheme.typography.bodyMedium)
                                Text("Android Photo Picker", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                        onClick = {
                            attachMenuExpanded = false
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = accent)
                        },
                        text = {
                            Column {
                                Text("Add File / Code / PDF", style = MaterialTheme.typography.bodyMedium)
                                Text("Document & Source Picker", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                        onClick = {
                            attachMenuExpanded = false
                            filePickerLauncher.launch(arrayOf("*/*"))
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Message ${selectedModel?.name?.substringBefore(" (") ?: "Lilith"}...") },
                modifier = Modifier
                    .weight(1f)
                    .testTag("chatbox_input"),
                maxLines = 4,
                trailingIcon = {
                    IconButton(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Lilith-OS")
                            }
                            runCatching { speechLauncher.launch(intent) }.onFailure {
                                localNotice = "Voice dictation unavailable on this emulator; type or use Voice tab."
                            }
                        },
                        modifier = Modifier.testTag("chat_mic_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Voice Dictation",
                            tint = accent
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    onSendPrompt(inputText)
                    inputText = ""
                }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = accent.copy(alpha = 0.45f)
                )
            )

            Spacer(modifier = Modifier.width(8.dp))

            if (isBrainBusy) {
                IconButton(
                    onClick = onStopGeneration,
                    modifier = Modifier
                        .size(48.dp)
                        .background(CyberDanger, CircleShape)
                        .testTag("chatbox_stop_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = "Stop Generation",
                        tint = OledBlack
                    )
                }
            } else {
                IconButton(
                    onClick = {
                        onSendPrompt(inputText)
                        inputText = ""
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(accent, CircleShape)
                        .testTag("chatbox_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send Chat Message",
                        tint = OledBlack
                    )
                }
            }
        }
    }

    fullscreenImagePath?.let { path ->
        AlertDialog(
            onDismissRequest = { fullscreenImagePath = null },
            containerColor = CyberSurfaceCard,
            title = { Text(path.substringAfterLast('/'), style = MaterialTheme.typography.titleSmall, color = accent) },
            text = {
                AsyncImage(
                    model = File(path),
                    contentDescription = "Generated image preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp, max = 440.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            },
            confirmButton = {
                TextButton(onClick = { fullscreenImagePath = null }) {
                    Text("Close", color = accent)
                }
            }
        )
    }
}

@Composable
private fun ChatFeatureChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    testTagName: String? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (active) accent.copy(alpha = 0.18f) else CyberSurfaceCard,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, if (active) accent else accent.copy(alpha = 0.35f)),
        modifier = if (testTagName != null) Modifier.testTag(testTagName) else Modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = if (active) accent else MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun MessageActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        shape = RoundedCornerShape(6.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
        }
    }
}

@Composable
private fun FormattedChatContent(
    content: String,
    accent: Color,
    onCopyCode: (String) -> Unit
) {
    val segments = remember(content) { content.split("```") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        segments.forEachIndexed { idx, part ->
            val trimmed = part.trim()
            if (trimmed.isEmpty()) return@forEachIndexed
            if (idx % 2 == 1) {
                val firstLine = trimmed.substringBefore('\n')
                val hasLangTag = !firstLine.contains(" ") && firstLine.length in 1..16 && trimmed.contains('\n')
                val lang = if (hasLangTag) firstLine.uppercase() else "CODE"
                val codeBody = if (hasLangTag) trimmed.substringAfter('\n') else trimmed
                Surface(
                    color = OledBlack,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(lang, style = MaterialTheme.typography.labelSmall, color = accent)
                            Surface(onClick = { onCopyCode(codeBody) }, color = Color.Transparent) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy code", tint = accent, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Copy", style = MaterialTheme.typography.labelSmall, color = accent)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = codeBody,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            } else {
                Text(
                    text = trimmed,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}
