package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.HarnessSettingsState
import com.example.service.DeviceTelemetry
import com.example.ui.theme.CyberSurfaceCard
import com.example.ui.theme.CyberSurfaceElevated
import com.example.ui.theme.CyberWarning
import com.example.ui.theme.OledBlack
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onFinished: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val infinite = rememberInfiniteTransition(label = "splash_pulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    var finishedTriggered by remember { mutableStateOf(false) }
    val triggerFinish = {
        if (!finishedTriggered) {
            finishedTriggered = true
            onFinished()
        }
    }

    LaunchedEffect(Unit) {
        delay(1750L)
        triggerFinish()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .clickable { triggerFinish() }
    ) {
        Image(
            painter = painterResource(id = R.drawable.lilith_splash),
            contentDescription = "Lilith-OS Splash Artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            OledBlack.copy(alpha = 0.25f),
                            OledBlack.copy(alpha = 0.92f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 28.dp)
                .widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "HARNESS v2.4 // OLED CYBERPUNK CORE",
                style = MaterialTheme.typography.labelLarge,
                color = accent.copy(alpha = pulse)
            )
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
                color = accent,
                trackColor = accent.copy(alpha = 0.18f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "TAP TO SKIP BOOT SEQUENCE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.alpha(0.8f)
            )
        }
    }
}

@Composable
fun FirstRunSetupWizardScreen(
    settings: HarnessSettingsState,
    telemetry: DeviceTelemetry,
    logs: List<String>,
    isBusy: Boolean,
    onSelectDistro: (String) -> Unit,
    onMapFolder: (String, android.net.Uri?) -> Unit,
    onBootstrap: (String, String) -> Unit
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    var apiKeyName by remember { mutableStateOf("OPENAI_OR_CUSTOM_KEY") }
    var apiKeyValue by remember { mutableStateOf("") }
    var permissionsGranted by remember { mutableStateOf(false) }
    var allFilesGranted by remember {
        mutableStateOf(runCatching { Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager() }.getOrDefault(false))
    }

    val permissionsToRequest = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionsGranted = result.values.all { it }
    }

    val modelsDirPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        onMapFolder("models", uri)
    }
    val avatarsDirPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        onMapFolder("avatars", uri)
    }
    val extDirPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        onMapFolder("extensions", uri)
    }

    val logListState = rememberLazyListState()
    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            logListState.animateScrollToItem(logs.lastIndex)
        }
    }

    val distros = listOf("Kali Linux (aarch64)", "Ubuntu 24.04 (aarch64)", "Alpine Edge (aarch64)")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .padding(horizontal = 16.dp)
                .testTag("wizard_list"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.lilith_icon),
                        contentDescription = "Lilith-OS Icon",
                        modifier = Modifier
                            .size(52.dp)
                            .border(1.5.dp, accent, RoundedCornerShape(12.dp))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "LILITH-OS // SETUP WIZARD",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "First-Run Sandbox, Vault & Proot Initialization",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                }
            }

            // 1. Permissions Card
            item {
                Surface(
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = accent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "1. Hardware & Harness Permissions",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Grants Microphone access for Voice Mode and Notifications for Foreground WakeLock progress. Folder access uses zero-permission Android SAF.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { permLauncher.launch(permissionsToRequest) },
                            border = BorderStroke(1.dp, accent),
                            modifier = Modifier.testTag("grant_permissions_button")
                        ) {
                            Icon(
                                imageVector = if (permissionsGranted) Icons.Rounded.CheckCircle else Icons.Rounded.Security,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (permissionsGranted) "Permissions Granted" else "Request Mic & Notification Access",
                                color = accent
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                                    val launched = runCatching { context.startActivity(intent); true }.getOrDefault(false)
                                    if (!launched) {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    }
                                }
                                allFilesGranted = runCatching { Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager() }.getOrDefault(false)
                            },
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.75f)),
                            modifier = Modifier.testTag("grant_all_files_access_button")
                        ) {
                            Icon(
                                imageVector = if (allFilesGranted) Icons.Rounded.CheckCircle else Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (allFilesGranted) "All Files Access Granted (/Download)" else "Grant All Files Access (Downloads GGUF/VRM)",
                                color = accent
                            )
                        }
                    }
                }
            }

            // 2. Proot Distro & External Tools (REA / Craft Anything)
            item {
                Surface(
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Terminal, contentDescription = null, tint = accent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "2. Proot Environment & Sandboxed Tools",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            distros.forEach { distro ->
                                val selected = settings.prootDistro == distro
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectDistro(distro) },
                                    label = {
                                        Text(
                                            text = distro.substringBefore(" ("),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent.copy(alpha = 0.2f),
                                        selectedLabelColor = accent
                                    )
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Sandboxed Lua CLI wrappers will be staged for REA (github.com/morluto/rea) & Craft Anything (storytold/craft-anything aarch64).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 3. SAF Folder Mapping
            item {
                Surface(
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = accent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "3. Workspace Folder Mappings",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        FolderMapRow("Offline Models (GGUF)", settings.modelsDirUri) { modelsDirPicker.launch(null) }
                        FolderMapRow("3D Avatars (VRM/GLTF)", settings.avatarsDirUri) { avatarsDirPicker.launch(null) }
                        FolderMapRow("Native Extensions", settings.extensionsDirUri) { extDirPicker.launch(null) }
                    }
                }
            }

            // 4. Local Keystore Vault Prompt
            item {
                Surface(
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = accent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "4. Initialize Local Keystore Vault (Optional)",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        OutlinedTextField(
                            value = apiKeyName,
                            onValueChange = { apiKeyName = it },
                            label = { Text("Secret Alias") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
                        )
                        OutlinedTextField(
                            value = apiKeyValue,
                            onValueChange = { apiKeyValue = it },
                            label = { Text("API Key / Token (AES-256-GCM encrypted)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wizard_api_key_input"),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
                        )
                    }
                }
            }

            // 5. OEM Battery Killer Guide
            item {
                Surface(
                    color = CyberSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (telemetry.oemKillerDetected) CyberWarning else accent.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.BatteryAlert,
                                contentDescription = null,
                                tint = if (telemetry.oemKillerDetected) CyberWarning else accent
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "5. OEM Battery Guide (${telemetry.manufacturer})",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (telemetry.oemKillerDetected) CyberWarning else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        telemetry.oemGuideSteps.forEach { step ->
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 6. Terminal Bootstrap Log
            if (logs.isNotEmpty()) {
                item {
                    Surface(
                        color = OledBlack,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                    ) {
                        LazyColumn(
                            state = logListState,
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(logs) { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = { onBootstrap(apiKeyName, apiKeyValue) },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("wizard_launch_button")
                ) {
                    Text(
                        text = if (isBusy) "INITIALIZING HARNESS..." else "INITIALIZE LILITH-OS HARNESS",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun FolderMapRow(
    label: String,
    currentPath: String,
    onPick: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CyberSurfaceElevated, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = currentPath,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        OutlinedButton(
            onClick = onPick,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.6f))
        ) {
            Text("Map", style = MaterialTheme.typography.labelSmall, color = accent)
        }
    }
}
