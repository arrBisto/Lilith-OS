package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.example.service.LilithAccessibilityService
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Rule
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.example.data.ai.BrainConnectionState
import com.example.data.ai.BrainDiagnosticsStatus
import com.example.data.ai.BrainLinkStatus
import com.example.data.ai.OnlineTokenPoolManager
import com.example.data.ai.OnlineTokenPoolSummary
import com.example.data.local.DirectiveRuleEntity
import com.example.data.local.HarnessSettingsState
import com.example.data.local.KeystoreStatus
import com.example.data.local.ModelConfigEntity
import com.example.data.local.PluginEntity
import com.example.data.local.SavedProfileEntity
import com.example.data.local.VaultSecretEntry
import com.example.ui.GitHubAuthState
import com.example.ui.components.LilithTopBar
import com.example.ui.model.HarnessTab
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberDanger
import com.example.ui.theme.CyberSurfaceCard
import com.example.ui.theme.CyberSurfaceElevated
import com.example.ui.theme.OledBlack
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun SettingsScreen(
    settings: HarnessSettingsState,
    profiles: List<SavedProfileEntity>,
    directives: List<DirectiveRuleEntity>,
    models: List<ModelConfigEntity>,
    plugins: List<PluginEntity>,
    vaultEntries: List<VaultSecretEntry>,
    keystoreStatus: KeystoreStatus,
    brainConnectionState: BrainConnectionState,
    brainDiagnostics: BrainDiagnosticsStatus = BrainDiagnosticsStatus(),
    githubAuthState: GitHubAuthState,
    isBrainBusy: Boolean,
    isThermalThrottled: Boolean,
    onHomeClick: () -> Unit,
    onSetLanguage: (String) -> Unit,
    onSetStartupTab: (String) -> Unit,
    onSetHaptics: (Boolean) -> Unit,
    onUpdateHsv: (Float, Float, Float) -> Unit,
    onSaveProfile: (String) -> Unit,
    onLoadProfile: (SavedProfileEntity) -> Unit,
    onToggleDirective: (DirectiveRuleEntity, Boolean) -> Unit,
    onAddDirective: (String, String, String, String) -> Unit,
    onSetGitHubConfig: (String, String, Boolean, Boolean) -> Unit,
    onRefreshGitHubAuth: () -> Unit,
    onStartGitHubDeviceSignIn: (String, (String, String) -> Unit) -> Unit,
    onCancelGitHubDeviceSignIn: () -> Unit,
    onCompleteGitHubTokenSignIn: (String) -> Unit,
    onSignOutGitHub: () -> Unit,
    onSelectModel: (String) -> Unit,
    onSetAiFailover: (Boolean) -> Unit,
    onSetSwarmBots: (Int) -> Unit,
    onSetSwarmMode: (String) -> Unit,
    onSetSoulBanter: (Boolean) -> Unit,
    onSetBrainBridgeConfig: (Boolean, String) -> Unit,
    onPingBrainUds: () -> Unit,
    onSetAllowDeviceActions: (Boolean) -> Unit,
    onSaveSecret: (String, String) -> Unit,
    onDeleteSecret: (String) -> Unit,
    onToggleNodeVisibility: (String) -> Unit,
    onToggleNodeRing: (String) -> Unit,
    onMapFolder: (String, android.net.Uri?) -> Unit,
    onSetKeepAwake: (Boolean) -> Unit,
    onSetKeepAwakeTask: (String, Boolean) -> Unit,
    onSetScreenOn: (Boolean) -> Unit,
    onLaunchBrainDaemon: () -> Unit = {},
    onSetAutoLaunchBrain: (Boolean) -> Unit = {},
    onlineTokenPool: OnlineTokenPoolSummary = OnlineTokenPoolSummary(),
    onRefreshTokenPool: () -> Unit = {}
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    var searchQuery by remember { mutableStateOf("") }
    var expandedSection by remember { mutableStateOf<String?>("UI & Themes") }
    var showGitHubSignInDialog by remember { mutableStateOf(false) }

    val modelsPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { onMapFolder("models", it) }
    val avatarsPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { onMapFolder("avatars", it) }
    val extPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { onMapFolder("extensions", it) }

    val sections = listOf(
        "General" to Icons.Rounded.Tune,
        "UI & Themes" to Icons.Rounded.ColorLens,
        "Directives & Rules" to Icons.AutoMirrored.Rounded.Rule,
        "GitHub & CI/CD" to Icons.Rounded.Build,
        "AI & Brain" to Icons.Rounded.Psychology,
        "Vault & Security" to Icons.Rounded.Key,
        "Plugins & Extensions" to Icons.Rounded.Extension,
        "Dashboard Layout" to Icons.Rounded.Hub,
        "Directories" to Icons.Rounded.FolderOpen,
        "Wake Management" to Icons.Rounded.BatteryChargingFull
    ).filter { (title, _) ->
        searchQuery.isBlank() || title.contains(searchQuery, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
    ) {
        LilithTopBar(
            title = "Harness Settings",
            subtitle = "CATEGORIZED ACCORDION CONTROL",
            isBrainBusy = isBrainBusy,
            isThermalThrottled = isThermalThrottled,
            onHomeClick = onHomeClick
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search settings categories...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = accent) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("settings_search_input"),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(sections, key = { it.first }) { (title, icon) ->
                val isExpanded = expandedSection == title || searchQuery.isNotBlank()
                AccordionSection(
                    title = title,
                    icon = icon,
                    expanded = isExpanded,
                    accent = accent,
                    onToggle = {
                        expandedSection = if (expandedSection == title) null else title
                    }
                ) {
                    when (title) {
                        "General" -> {
                            Text("App Language", style = MaterialTheme.typography.labelSmall, color = accent)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("English (US)", "Japanese", "German").forEach { lang ->
                                    FilterChip(
                                        selected = settings.appLanguage == lang,
                                        onClick = { onSetLanguage(lang) },
                                        label = { Text(lang, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            Text("Startup Tab", style = MaterialTheme.typography.labelSmall, color = accent)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Dashboard", "Agent", "Terminal", "Projects").forEach { tab ->
                                    FilterChip(
                                        selected = settings.startupTab == tab,
                                        onClick = { onSetStartupTab(tab) },
                                        label = { Text(tab, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            SettingSwitchRow("Crisp Haptic Feedback", settings.hapticsEnabled, accent, onSetHaptics)
                        }

                        "UI & Themes" -> {
                            Text("Circular HSV Accent Color Wheel", style = MaterialTheme.typography.labelSmall, color = accent)
                            CircularHsvColorWheel(
                                hue = settings.accentHue,
                                saturation = settings.accentSaturation,
                                value = settings.accentValue,
                                onColorChanged = onUpdateHsv
                            )
                            Text("Brightness / Value", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = settings.accentValue,
                                onValueChange = { onUpdateHsv(settings.accentHue, settings.accentSaturation, it) },
                                valueRange = 0.4f..1.0f,
                                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                            )
                            var profileName by remember { mutableStateOf("") }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = profileName,
                                    onValueChange = { profileName = it },
                                    label = { Text("Profile Name") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        onSaveProfile(profileName.ifBlank { "Cyber Profile ${profiles.size + 1}" })
                                        profileName = ""
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack)
                                ) {
                                    Text("Save Profile")
                                }
                            }
                            if (profiles.isNotEmpty()) {
                                Text("Saved Profiles (Load Profile)", style = MaterialTheme.typography.labelSmall, color = accent)
                                profiles.forEach { p ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().background(CyberSurfaceElevated, RoundedCornerShape(8.dp)).padding(8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${p.name} (${p.startupTab})", style = MaterialTheme.typography.bodyMedium)
                                        OutlinedButton(onClick = { onLoadProfile(p) }, border = BorderStroke(1.dp, accent)) {
                                            Text("Load Profile", style = MaterialTheme.typography.labelSmall, color = accent)
                                        }
                                    }
                                }
                            }
                        }

                        "Directives & Rules" -> {
                            directives.forEach { rule ->
                                Surface(color = CyberSurfaceElevated, shape = RoundedCornerShape(8.dp)) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        SettingSwitchRow("${rule.name} [${rule.scopeTab}]", rule.isEnabled, accent) {
                                            onToggleDirective(rule, it)
                                        }
                                        Text(rule.ruleText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            var ruleName by remember { mutableStateOf("") }
                            var ruleScope by remember { mutableStateOf("Projects") }
                            var ruleBody by remember { mutableStateOf("") }
                            OutlinedTextField(value = ruleName, onValueChange = { ruleName = it }, label = { Text("Custom Rule Name") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = ruleScope, onValueChange = { ruleScope = it }, label = { Text("Task Scope (Global/Projects/Terminal)") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = ruleBody, onValueChange = { ruleBody = it }, label = { Text("Directive Text") }, modifier = Modifier.fillMaxWidth())
                            Button(
                                onClick = {
                                    onAddDirective(ruleName, "Custom", ruleScope, ruleBody)
                                    ruleName = ""
                                    ruleBody = ""
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack)
                            ) {
                                Text("Add Directive Rule")
                            }
                        }

                        "GitHub & CI/CD" -> {
                            var repoUrl by remember(settings.githubRepoUrl) { mutableStateOf(settings.githubRepoUrl) }
                            var branch by remember(settings.githubBranch) { mutableStateOf(settings.githubBranch) }
                            var autoPull by remember(settings.githubAutoPull) { mutableStateOf(settings.githubAutoPull) }
                            var autoCommit by remember(settings.githubAutoCommit) { mutableStateOf(settings.githubAutoCommit) }
                            var pat by remember { mutableStateOf("") }

                            Surface(
                                color = CyberSurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (githubAuthState.isConnected) accent else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = if (githubAuthState.isConnected) Icons.Rounded.CheckCircle else Icons.Rounded.AccountCircle,
                                                contentDescription = null,
                                                tint = if (githubAuthState.isConnected) accent else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Column {
                                                Text(
                                                    text = if (githubAuthState.isConnected) {
                                                        "@${githubAuthState.username}"
                                                    } else {
                                                        "GitHub Account Not Connected"
                                                    },
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = if (githubAuthState.isConnected) accent else MaterialTheme.colorScheme.onSurface,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = when {
                                                        githubAuthState.isChecking -> "Verifying GitHub session..."
                                                        githubAuthState.isConnected && githubAuthState.email.isNotBlank() ->
                                                            "${githubAuthState.displayName} • ${githubAuthState.email}"
                                                        githubAuthState.isConnected ->
                                                            "${githubAuthState.displayName} • Token stored in Keystore"
                                                        else -> "Sign in with your GitHub email or paste a token below"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        if (githubAuthState.isConnected) {
                                            IconButton(
                                                onClick = onRefreshGitHubAuth,
                                                modifier = Modifier.testTag("github_refresh_account_button")
                                            ) {
                                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh GitHub account", tint = accent)
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { showGitHubSignInDialog = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                                            modifier = Modifier.weight(1f).testTag("github_signin_button")
                                        ) {
                                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (githubAuthState.isConnected) "Switch Account" else "Sign in with GitHub",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        if (githubAuthState.isConnected) {
                                            OutlinedButton(
                                                onClick = onSignOutGitHub,
                                                border = BorderStroke(1.dp, CyberDanger),
                                                modifier = Modifier.testTag("github_signout_button")
                                            ) {
                                                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = CyberDanger, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Sign Out", color = CyberDanger, style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(value = repoUrl, onValueChange = { repoUrl = it }, label = { Text("Repo URL or owner/repo") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = branch, onValueChange = { branch = it }, label = { Text("Default Branch") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(
                                value = pat,
                                onValueChange = { pat = it },
                                label = { Text("Or Paste GitHub PAT Manually (Keystore)") },
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth().testTag("github_manual_pat_input")
                            )
                            SettingSwitchRow("Auto-Pull on Tab Open", autoPull, accent) { autoPull = it }
                            SettingSwitchRow("Auto-Commit on inotify Save", autoCommit, accent) { autoCommit = it }
                            Button(
                                onClick = {
                                    onSetGitHubConfig(repoUrl, branch, autoPull, autoCommit)
                                    if (pat.isNotBlank()) onSaveSecret("GITHUB_PAT", pat)
                                    pat = ""
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack)
                            ) {
                                Text("Save GitHub & CI/CD Settings")
                            }
                        }

                        "AI & Brain" -> {
                            Text("C++ Brain Entry Point (UDS / NDJSON)", style = MaterialTheme.typography.labelSmall, color = accent)
                            Surface(
                                color = CyberSurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (brainConnectionState.status == BrainLinkStatus.CONNECTED ||
                                        brainConnectionState.status == BrainLinkStatus.STREAMING
                                    ) accent else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "${brainConnectionState.status.name} • ${brainConnectionState.transport}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = accent
                                    )
                                    Text(
                                        text = brainConnectionState.engineBanner,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (brainDiagnostics.promptCacheStatus != null || brainDiagnostics.compactorStatus != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .testTag("settings_brain_diagnostics_chips"),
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
                            var socketDraft by remember(settings.udsSocketName) { mutableStateOf(settings.udsSocketName) }
                            SettingSwitchRow("Enable C++ Brain UDS Bridge", settings.udsBridgeEnabled, accent) {
                                onSetBrainBridgeConfig(it, socketDraft)
                            }
                            OutlinedTextField(
                                value = socketDraft,
                                onValueChange = { socketDraft = it },
                                label = { Text("UDS Socket Name (abstract or .sock)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("uds_socket_input")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onSetBrainBridgeConfig(settings.udsBridgeEnabled, socketDraft) },
                                    border = BorderStroke(1.dp, accent),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Save Socket", color = accent)
                                }
                                Button(
                                    onClick = onPingBrainUds,
                                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                                    modifier = Modifier.weight(1f).testTag("ping_brain_uds_button")
                                ) {
                                    Text("Ping Brain UDS")
                                }
                            }
                            OutlinedButton(
                                onClick = onLaunchBrainDaemon,
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                                modifier = Modifier.fillMaxWidth().testTag("launch_brain_daemon_button")
                            ) {
                                Text("Launch Local Brain (argv[1] = filesDir)", color = accent)
                            }
                            SettingSwitchRow(
                                "Auto-Start & Ping C++ Brain",
                                settings.autoLaunchBrainOnStartup,
                                accent,
                                onSetAutoLaunchBrain
                            )

                            Text("Swarm Mode", style = MaterialTheme.typography.labelSmall, color = accent)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("Relay", "Parallel", "Hybrid", "Failover").forEach { mode ->
                                    FilterChip(
                                        selected = settings.swarmMode == mode,
                                        onClick = { onSetSwarmMode(mode) },
                                        label = { Text(mode, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            SettingSwitchRow("Soul Matrix: Uncensored/Banter (Offline)", settings.soulBanterEnabled, accent, onSetSoulBanter)

                            Text("Default Model Selection", style = MaterialTheme.typography.labelSmall, color = accent)
                            models.filter { it.isDownloaded }.forEach { model ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { onSelectModel(model.id) }.padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(model.name, style = MaterialTheme.typography.bodyMedium)
                                    Text(if (model.isSelected) "SELECTED" else "Use", style = MaterialTheme.typography.labelSmall, color = accent)
                                }
                            }
                            SettingSwitchRow("API-to-GGUF Offline Failover", settings.aiFailoverEnabled, accent, onSetAiFailover)
                            SettingSwitchRow("Device Actions Bridge (Screen & Web)", settings.allowDeviceActions, accent, onSetAllowDeviceActions)
                            val accEnabled = remember(expandedSection) {
                                LilithAccessibilityService.isEnabledInSettings(context)
                            }
                            OutlinedButton(
                                onClick = { LilithAccessibilityService.openAccessibilitySettings(context) },
                                border = BorderStroke(1.dp, accent),
                                modifier = Modifier.fillMaxWidth().testTag("open_accessibility_settings_button")
                            ) {
                                Text(
                                    text = if (accEnabled) "Accessibility Service: CONNECTED (Manage)" else "Enable Lilith Accessibility Service",
                                    color = accent
                                )
                            }
                            Text("Default Swarm Bot Count: ${settings.swarmDefaultBots}", style = MaterialTheme.typography.bodyMedium)
                            Slider(
                                value = settings.swarmDefaultBots.toFloat(),
                                onValueChange = { onSetSwarmBots(it.toInt().coerceIn(1, 6)) },
                                valueRange = 1f..6f,
                                steps = 4,
                                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                            )
                        }

                        "Vault & Security" -> {
                            Text(
                                text = "Keystore: ${keystoreStatus.algorithm} • Hardware Key: ${if (keystoreStatus.keyGenerated) "ACTIVE" else "READY"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent
                            )
                            Surface(
                                color = CyberSurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth().testTag("settings_online_token_pool_card")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Online Token Pool: ${OnlineTokenPoolManager.formatCompactTokens(onlineTokenPool.totalUnlockedContextTokens)} tok",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = accent
                                        )
                                        Text(
                                            text = "${onlineTokenPool.unlockedOnlineModelsCount}/${onlineTokenPool.totalOnlineModelsCount} online models unlocked (${onlineTokenPool.configuredProvidersCount}/${onlineTokenPool.totalProvidersCount} keys)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CyberCyan
                                        )
                                        if (onlineTokenPool.totalLiveCreditsUsd != null || onlineTokenPool.totalLiveRemainingRateTokens != null) {
                                            val liveParts = buildList {
                                                onlineTokenPool.totalLiveRemainingRateTokens?.let {
                                                    add("Rate left: ${OnlineTokenPoolManager.formatCompactTokens(it)}")
                                                }
                                                onlineTokenPool.totalLiveCreditsUsd?.let {
                                                    add(String.format(java.util.Locale.US, "Credits: $%.2f", it))
                                                }
                                            }.joinToString(" • ")
                                            Text(
                                                text = liveParts,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = accent
                                            )
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = onRefreshTokenPool,
                                        enabled = !onlineTokenPool.isRefreshing && onlineTokenPool.configuredProvidersCount > 0,
                                        border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.6f)),
                                        modifier = Modifier.testTag("settings_refresh_quotas_button")
                                    ) {
                                        Text(
                                            text = if (onlineTokenPool.isRefreshing) "Checking..." else "Check Quotas",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CyberCyan
                                        )
                                    }
                                }
                            }
                            var alias by remember { mutableStateOf("") }
                            var secret by remember { mutableStateOf("") }
                            val configuredAliases = remember(vaultEntries) { vaultEntries.map { it.alias }.toSet() }
                            val recommendedAliases = listOf(
                                "GEMINI_API_KEY",
                                "OPENAI_API_KEY",
                                "ANTHROPIC_API_KEY",
                                "GROQ_API_KEY",
                                "OPENROUTER_API_KEY",
                                "DEEPSEEK_API_KEY",
                                "GITHUB_PAT",
                                "LILITH_KEYSTORE",
                                "LILITH_KEYSTORE_PASS",
                                "LILITH_KEYSTORE_ALIAS"
                            )
                            Text("Brain Provider Aliases (tap to fill)", style = MaterialTheme.typography.labelSmall, color = accent)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .testTag("vault_provider_aliases_row"),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                recommendedAliases.forEach { providerAlias ->
                                    val isSet = configuredAliases.contains(providerAlias)
                                    FilterChip(
                                        selected = alias == providerAlias || isSet,
                                        onClick = { alias = providerAlias },
                                        label = {
                                            Text(
                                                text = if (isSet) "$providerAlias ✓" else providerAlias,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = alias,
                                onValueChange = { alias = it },
                                label = { Text("Secret Alias (e.g. GEMINI_API_KEY)") },
                                modifier = Modifier.fillMaxWidth().testTag("vault_alias_input")
                            )
                            OutlinedTextField(
                                value = secret,
                                onValueChange = { secret = it },
                                label = { Text("Secret Value") },
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth().testTag("vault_secret_input")
                            )
                            Button(
                                onClick = {
                                    onSaveSecret(alias, secret)
                                    alias = ""
                                    secret = ""
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack)
                            ) {
                                Text("Encrypt & Store in Vault")
                            }
                            vaultEntries.forEach { entry ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().background(CyberSurfaceElevated, RoundedCornerShape(8.dp)).padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(entry.alias, style = MaterialTheme.typography.labelLarge, color = accent)
                                        Text(entry.maskedPreview, style = MaterialTheme.typography.labelSmall)
                                    }
                                    IconButton(onClick = { onDeleteSecret(entry.alias) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete Secret", tint = CyberDanger)
                                    }
                                }
                            }
                        }

                        "Plugins & Extensions" -> {
                            Text("Native Extensions Directory: ${settings.extensionsDirUri}", style = MaterialTheme.typography.labelSmall, color = accent)
                            OutlinedButton(onClick = { extPicker.launch(null) }, border = BorderStroke(1.dp, accent)) {
                                Text("Pick Extensions Directory", color = accent)
                            }
                            plugins.forEach { p ->
                                Text("• ${p.name} [${p.approvalStatus}] — Enabled: ${p.isEnabled}", style = MaterialTheme.typography.bodyMedium)
                            }
                        }

                        "Dashboard Layout" -> {
                            val hidden = settings.hiddenDashboardNodesCsv.split(",").filter { it.isNotBlank() }.toSet()
                            val outer = settings.outerRingNodesCsv.split(",").filter { it.isNotBlank() }.toSet()
                            HarnessTab.entries.forEach { tab ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(tab.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { onToggleNodeRing(tab.id) }) {
                                        Text(if (outer.contains(tab.id)) "Outer Ring" else "Inner Ring", style = MaterialTheme.typography.labelSmall, color = accent)
                                    }
                                    Switch(
                                        checked = !hidden.contains(tab.id),
                                        onCheckedChange = { onToggleNodeVisibility(tab.id) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = OledBlack, checkedTrackColor = accent)
                                    )
                                }
                            }
                        }

                        "Directories" -> {
                            val hasAllFiles = runCatching { Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager() }.getOrDefault(false)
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
                                },
                                border = BorderStroke(1.dp, accent),
                                modifier = Modifier.fillMaxWidth().testTag("settings_all_files_button")
                            ) {
                                Text(
                                    text = if (hasAllFiles) "All Files Access: GRANTED" else "Grant All Files Access (/Download GGUF & VRM)",
                                    color = accent
                                )
                            }
                            DirectoryRow("Offline Models (GGUF)", settings.modelsDirUri, accent) { modelsPicker.launch(null) }
                            DirectoryRow("3D Avatars (VRM/GLTF)", settings.avatarsDirUri, accent) { avatarsPicker.launch(null) }
                            DirectoryRow("Native Extensions", settings.extensionsDirUri, accent) { extPicker.launch(null) }
                        }

                        "Wake Management" -> {
                            SettingSwitchRow("Keep Awake During Tasks (Master)", settings.keepAwakeEnabled, accent, onSetKeepAwake)
                            SettingSwitchRow("Swarm Multi-Bot Jobs", settings.keepAwakeSwarm, accent) { onSetKeepAwakeTask("swarm", it) }
                            SettingSwitchRow("Isolated Sandbox Executions", settings.keepAwakeSandbox, accent) { onSetKeepAwakeTask("sandbox", it) }
                            SettingSwitchRow("Proot Builds & Tooling", settings.keepAwakeProot, accent) { onSetKeepAwakeTask("proot", it) }
                            SettingSwitchRow("RAG Document Re-Indexing", settings.keepAwakeRag, accent) { onSetKeepAwakeTask("rag", it) }
                            SettingSwitchRow("Screen-On Lock (Voice & Avatar Mode)", settings.screenOnVoiceAvatar, accent, onSetScreenOn)
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (showGitHubSignInDialog) {
        GitHubSignInDialog(
            accent = accent,
            context = context,
            initialClientId = settings.githubOAuthClientId,
            authState = githubAuthState,
            onStartDeviceSignIn = onStartGitHubDeviceSignIn,
            onCancelDeviceSignIn = onCancelGitHubDeviceSignIn,
            onCompleteTokenSignIn = onCompleteGitHubTokenSignIn,
            onDismiss = {
                onCancelGitHubDeviceSignIn()
                showGitHubSignInDialog = false
            }
        )
    }
}

@Composable
private fun GitHubSignInDialog(
    accent: Color,
    context: Context,
    initialClientId: String,
    authState: GitHubAuthState,
    onStartDeviceSignIn: (String, (String, String) -> Unit) -> Unit,
    onCancelDeviceSignIn: () -> Unit,
    onCompleteTokenSignIn: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pastedToken by remember { mutableStateOf("") }
    var oauthClientId by remember(initialClientId) { mutableStateOf(initialClientId) }
    var showDeviceFlowPanel by remember { mutableStateOf(authState.deviceFlowActive || initialClientId.isNotBlank()) }
    var hadConnectedOnOpen by remember { mutableStateOf(authState.isConnected) }

    LaunchedEffect(authState.isConnected) {
        if (!hadConnectedOnOpen && authState.isConnected) {
            onDismiss()
        }
        if (!authState.isConnected) {
            hadConnectedOnOpen = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CyberSurfaceCard,
        title = {
            Text(
                text = "SIGN IN WITH GITHUB",
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Sign in with your GitHub email & password in your browser to authorize repo browsing, pulls, pushes, and CI/CD sync. Credentials are encrypted inside AndroidKeyStore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    color = CyberSurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "1. Quick Browser Sign-In (Recommended)",
                            style = MaterialTheme.typography.labelLarge,
                            color = accent
                        )
                        Text(
                            text = "Opens github.com with repo, workflow & user:email scopes pre-selected. Sign in with your email, generate token, and paste it below.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                openGitHubBrowserUrl(
                                    context,
                                    "https://github.com/settings/tokens/new?scopes=repo,workflow,read:user,user:email&description=Lilith-OS-Harness"
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                            modifier = Modifier.fillMaxWidth().testTag("github_browser_token_button")
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open GitHub Sign-In in Browser")
                        }
                        OutlinedTextField(
                            value = pastedToken,
                            onValueChange = { pastedToken = it },
                            label = { Text("Paste Authorized GitHub Token") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("github_signin_token_input")
                        )
                        Button(
                            onClick = { onCompleteTokenSignIn(pastedToken) },
                            enabled = !authState.isChecking,
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                            modifier = Modifier.fillMaxWidth().testTag("github_signin_verify_button")
                        ) {
                            if (authState.isChecking && !authState.deviceFlowActive) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = OledBlack,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text("Verify Email & Connect")
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDeviceFlowPanel = !showDeviceFlowPanel }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "2. OAuth Device Code Flow (Custom OAuth App)",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent
                    )
                    Icon(
                        imageVector = if (showDeviceFlowPanel) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = accent
                    )
                }

                if (showDeviceFlowPanel) {
                    Surface(
                        color = CyberSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = oauthClientId,
                                onValueChange = { oauthClientId = it },
                                label = { Text("GitHub OAuth App Client ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("github_oauth_client_id_input")
                            )
                            if (authState.deviceFlowActive && authState.userCode.isNotBlank()) {
                                Surface(
                                    color = OledBlack,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, accent)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text("One-Time Verification Code:", style = MaterialTheme.typography.labelSmall)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = authState.userCode,
                                                style = MaterialTheme.typography.titleLarge,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                color = accent
                                            )
                                            IconButton(
                                                onClick = { copyToClipboard(context, "GitHub Device Code", authState.userCode) }
                                            ) {
                                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy code", tint = accent)
                                            }
                                        }
                                        Text(
                                            text = authState.statusMessage,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = { openGitHubBrowserUrl(context, authState.verificationUri) },
                                                border = BorderStroke(1.dp, accent),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Open Browser", style = MaterialTheme.typography.labelSmall, color = accent)
                                            }
                                            OutlinedButton(
                                                onClick = onCancelDeviceSignIn,
                                                border = BorderStroke(1.dp, CyberDanger)
                                            ) {
                                                Text("Cancel", style = MaterialTheme.typography.labelSmall, color = CyberDanger)
                                            }
                                        }
                                    }
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        onStartDeviceSignIn(oauthClientId) { uri, code ->
                                            copyToClipboard(context, "GitHub Device Code", code)
                                            openGitHubBrowserUrl(context, uri)
                                        }
                                    },
                                    border = BorderStroke(1.dp, accent),
                                    modifier = Modifier.fillMaxWidth().testTag("github_device_signin_button")
                                ) {
                                    Text("Authorize via Browser Code", color = accent)
                                }
                            }
                        }
                    }
                }

                authState.error?.takeIf { it.isNotBlank() }?.let { errMsg ->
                    Text(
                        text = errMsg,
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberDanger
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = accent)
            }
        }
    )
}

private fun openGitHubBrowserUrl(context: Context, rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (!trimmed.startsWith("https://github.com/")) return false
    return runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    }.getOrDefault(false)
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}

@Composable
private fun AccordionSection(
    title: String,
    icon: ImageVector,
    expanded: Boolean,
    accent: Color,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        color = CyberSurfaceCard,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (expanded) accent.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = accent
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = OledBlack, checkedTrackColor = accent)
        )
    }
}

@Composable
private fun DirectoryRow(
    title: String,
    path: String,
    accent: Color,
    onPick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().background(CyberSurfaceElevated, RoundedCornerShape(8.dp)).padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(path, style = MaterialTheme.typography.labelSmall, color = accent, maxLines = 1)
        }
        OutlinedButton(onClick = onPick, border = BorderStroke(1.dp, accent)) {
            Text("Pick", style = MaterialTheme.typography.labelSmall, color = accent)
        }
    }
}

@Composable
fun CircularHsvColorWheel(
    hue: Float,
    saturation: Float,
    value: Float,
    onColorChanged: (Float, Float, Float) -> Unit
) {
    val selectedColor = Color.hsv(hue.coerceIn(0f, 360f), saturation.coerceIn(0f, 1f), value.coerceIn(0.3f, 1f))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Canvas(
            modifier = Modifier
                .size(160.dp)
                .pointerInput(value) {
                    fun handlePos(pos: Offset) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = pos.x - cx
                        val dy = pos.y - cy
                        val radius = minOf(cx, cy).coerceAtLeast(1f)
                        val dist = (hypot(dx, dy) / radius).coerceIn(0f, 1f)
                        var angleDeg = (atan2(dy, dx) * 180f / PI.toFloat())
                        if (angleDeg < 0f) angleDeg += 360f
                        onColorChanged(angleDeg, dist, value)
                    }
                    detectTapGestures { handlePos(it) }
                }
                .pointerInput(value) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = change.position.x - cx
                        val dy = change.position.y - cy
                        val radius = minOf(cx, cy).coerceAtLeast(1f)
                        val dist = (hypot(dx, dy) / radius).coerceIn(0f, 1f)
                        var angleDeg = (atan2(dy, dx) * 180f / PI.toFloat())
                        if (angleDeg < 0f) angleDeg += 360f
                        onColorChanged(angleDeg, dist, value)
                    }
                }
        ) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            val sweepColors = listOf(
                Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red
            )
            drawCircle(
                brush = Brush.sweepGradient(sweepColors, center = center),
                radius = radius,
                center = center
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(Color.White, Color.Transparent), center = center, radius = radius),
                radius = radius,
                center = center
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = radius,
                center = center,
                style = Stroke(width = 2f)
            )
            val rad = Math.toRadians(hue.toDouble())
            val selOffset = Offset(
                center.x + (cos(rad) * saturation * radius).toFloat(),
                center.y + (sin(rad) * saturation * radius).toFloat()
            )
            drawCircle(color = Color.Black, radius = 10f, center = selOffset, style = Stroke(width = 3f))
            drawCircle(color = selectedColor, radius = 7f, center = selOffset)
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(selectedColor, CircleShape)
            )
            Text("H: ${hue.toInt()}°", style = MaterialTheme.typography.labelSmall)
            Text("S: ${(saturation * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
            Text("V: ${(value * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
        }
    }
}
