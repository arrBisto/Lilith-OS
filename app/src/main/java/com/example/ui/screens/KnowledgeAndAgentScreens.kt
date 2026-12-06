package com.example.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.ai.RemoteSkillEntry
import com.example.data.local.BotPersonaEntity
import com.example.data.local.DynamicTabEntity
import com.example.data.local.GotchaEntity
import com.example.data.local.RagDocumentEntity
import com.example.ui.components.LilithTopBar
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberDanger
import com.example.ui.theme.CyberSurfaceCard
import com.example.ui.theme.CyberSurfaceElevated
import com.example.ui.theme.CyberWarning
import com.example.ui.theme.OledBlack
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun GotchaListScreen(
    gotchas: List<GotchaEntity>,
    isBrainBusy: Boolean,
    isThermalThrottled: Boolean,
    onHomeClick: () -> Unit,
    onAddGotcha: (String, String, String, String) -> Unit,
    onDeleteGotcha: (Long) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    var showAdd by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var signature by remember { mutableStateOf("") }
    var rootCause by remember { mutableStateOf("") }
    var mitigation by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
    ) {
        LilithTopBar(
            title = "Universal Gotcha List",
            subtitle = "${gotchas.size} SELF-IMPROVING ERROR RULES",
            isBrainBusy = isBrainBusy,
            isThermalThrottled = isThermalThrottled,
            onHomeClick = onHomeClick,
            trailingContent = {
                IconButton(onClick = { showAdd = true }, modifier = Modifier.testTag("add_gotcha_button")) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add Gotcha", tint = accent)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(gotchas, key = { it.id }) { item ->
                val sevColor = when (item.severity) {
                    "CRITICAL" -> CyberDanger
                    "HIGH" -> CyberWarning
                    else -> accent
                }
                Surface(
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, sevColor.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.BugReport, contentDescription = null, tint = sevColor, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(item.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
                                if (item.sourceTab == "C++ Brain") {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        color = CyberCyan.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.55f))
                                    ) {
                                        Text(
                                            text = "AUTO-DIAGNOSED",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CyberCyan,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = { onDeleteGotcha(item.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete Gotcha", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text("SIG: ${item.errorSignature}", style = MaterialTheme.typography.labelSmall, color = sevColor)
                        Text("Cause: ${item.rootCause}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Rule: ${item.mitigationRule}", style = MaterialTheme.typography.bodyMedium, color = accent)
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            containerColor = CyberSurfaceCard,
            title = { Text("Add Gotcha Rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") })
                    OutlinedTextField(value = signature, onValueChange = { signature = it }, label = { Text("Error Signature") })
                    OutlinedTextField(value = rootCause, onValueChange = { rootCause = it }, label = { Text("Root Cause") })
                    OutlinedTextField(value = mitigation, onValueChange = { mitigation = it }, label = { Text("Mitigation Rule") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onAddGotcha(title, signature, rootCause, mitigation)
                    showAdd = false
                }) { Text("Save Rule", color = accent) }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun KnowledgeBaseScreen(
    docs: List<RagDocumentEntity>,
    isBrainBusy: Boolean,
    isThermalThrottled: Boolean,
    onHomeClick: () -> Unit,
    onImportDocument: (android.net.Uri?) -> Unit,
    onAddManualNote: (String, String) -> Unit,
    onDeleteDocument: (Long) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    var showNoteDialog by remember { mutableStateOf(false) }
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        onImportDocument(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
    ) {
        LilithTopBar(
            title = "Knowledge Base (RAG)",
            subtitle = "${docs.size} INDEXED DOCUMENTS",
            isBrainBusy = isBrainBusy,
            isThermalThrottled = isThermalThrottled,
            onHomeClick = onHomeClick,
            trailingContent = {
                IconButton(onClick = { showNoteDialog = true }, modifier = Modifier.testTag("add_rag_note_button")) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add Manual Note", tint = accent)
                }
            }
        )

        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Button(
                onClick = { docPicker.launch(arrayOf("text/*", "application/pdf", "*/*")) },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                modifier = Modifier.fillMaxWidth().testTag("upload_rag_doc_button")
            ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Upload PDF / Text / Markdown (SAF)")
            }
            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (docs.isEmpty()) {
                    item {
                        Surface(color = CyberSurfaceCard, shape = RoundedCornerShape(12.dp)) {
                            Text(
                                text = "No custom RAG documents indexed yet. Upload PDFs/text files or add a quick reference note above to ground Agent Chat.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                items(docs, key = { it.id }) { doc ->
                    Surface(
                        color = CyberSurfaceCard,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(doc.title, style = MaterialTheme.typography.titleMedium)
                                    Text("${doc.fileType} • ${doc.chunkCount} chunks • ${doc.sizeBytes} B", style = MaterialTheme.typography.labelSmall, color = accent)
                                }
                                IconButton(onClick = { onDeleteDocument(doc.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove Document", tint = CyberDanger)
                                }
                            }
                            Text(doc.contentPreview, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (showNoteDialog) {
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            containerColor = CyberSurfaceCard,
            title = { Text("Index Knowledge Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = noteTitle, onValueChange = { noteTitle = it }, label = { Text("Document Title") })
                    OutlinedTextField(value = noteBody, onValueChange = { noteBody = it }, label = { Text("Content") }, maxLines = 6)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onAddManualNote(noteTitle, noteBody)
                    showNoteDialog = false
                }) { Text("Index", color = accent) }
            },
            dismissButton = { TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun BotsAgentsScreen(
    bots: List<BotPersonaEntity>,
    isBrainBusy: Boolean,
    isThermalThrottled: Boolean,
    onHomeClick: () -> Unit,
    onActivateBot: (Long) -> Unit,
    onCreateBot: (String, String, String, String, String) -> Unit,
    onDeleteBot: (Long) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    var showCreate by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("gemini-3.8-flash") }
    var plugins by remember { mutableStateOf("rea_wrapper.lua") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
    ) {
        LilithTopBar(
            title = "Bots & Personas",
            subtitle = "${bots.size} REGISTERED AGENTS",
            isBrainBusy = isBrainBusy,
            isThermalThrottled = isThermalThrottled,
            onHomeClick = onHomeClick,
            trailingContent = {
                IconButton(onClick = { showCreate = true }, modifier = Modifier.testTag("create_bot_button")) {
                    Icon(Icons.Rounded.Add, contentDescription = "Create Bot", tint = accent)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(bots, key = { it.id }) { bot ->
                Surface(
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (bot.isActive) accent else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().clickable { onActivateBot(bot.id) }
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Psychology, contentDescription = null, tint = accent)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(bot.name, style = MaterialTheme.typography.titleMedium, color = if (bot.isActive) accent else MaterialTheme.colorScheme.onSurface)
                                    Text(bot.roleTitle, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (bot.isActive) {
                                Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                            } else {
                                IconButton(onClick = { onDeleteBot(bot.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete Bot", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        Text(bot.systemPrompt, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Model: ${bot.modelId} • Allowed Plugins: ${bot.allowedPluginsCsv}", style = MaterialTheme.typography.labelSmall, color = accent)
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            containerColor = CyberSurfaceCard,
            title = { Text("Create Custom Persona") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Persona Name") })
                    OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Role Title") })
                    OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("System Prompt") }, maxLines = 3)
                    OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Model ID") })
                    OutlinedTextField(value = plugins, onValueChange = { plugins = it }, label = { Text("Allowed Plugins (CSV)") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreateBot(name, role, prompt, model, plugins)
                    showCreate = false
                }) { Text("Create", color = accent) }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun DynamicTabsScreen(
    tabs: List<DynamicTabEntity>,
    activeWorkspaceRoot: String,
    remoteSkills: List<RemoteSkillEntry>,
    lastCompiledApkPath: String?,
    streamingReply: String,
    isBrainBusy: Boolean,
    isThermalThrottled: Boolean,
    onHomeClick: () -> Unit,
    onSaveDynamicTab: (String, String) -> Unit,
    onGenerateSchema: suspend (String) -> String,
    onDeleteDynamicTab: (Long) -> Unit,
    onResolveSafUriToLocalPath: suspend (Uri) -> String,
    onDispatchTabAction: (tabTitle: String, actionId: String, formValues: Map<String, String>) -> Unit,
    onInstallApk: (String) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val scope = rememberCoroutineScope()
    var selectedTabIdRemembered by remember { mutableStateOf<Long?>(null) }
    var pendingSelectPresetTitle by remember { mutableStateOf<String?>(null) }
    var selectedTab by remember(tabs) {
        mutableStateOf(
            tabs.firstOrNull { it.id == selectedTabIdRemembered } ?: tabs.firstOrNull()
        )
    }
    LaunchedEffect(tabs, pendingSelectPresetTitle) {
        val target = pendingSelectPresetTitle ?: return@LaunchedEffect
        val created = tabs.firstOrNull { it.title == target }
        if (created != null) {
            selectedTabIdRemembered = created.id
            selectedTab = created
            pendingSelectPresetTitle = null
        }
    }
    var showEditor by remember { mutableStateOf(false) }
    var draftTitle by remember { mutableStateOf("Security Audit View") }
    var draftSchema by remember { mutableStateOf(tabs.firstOrNull()?.jsonSchema.orEmpty()) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    // Per-tab form field state
    val formValues = remember(selectedTab?.id) { mutableStateMapOf<String, String>() }
    var pendingFileFieldKey by remember { mutableStateOf<String?>(null) }
    val safFieldPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val key = pendingFileFieldKey
        pendingFileFieldKey = null
        if (uri != null && key != null) {
            scope.launch {
                val localPath = onResolveSafUriToLocalPath(uri)
                if (localPath.isNotBlank()) {
                    formValues[key] = localPath
                    actionFeedback = "Resolved SAF file -> $localPath"
                }
            }
        }
    }

    val activeParsedJson = remember(selectedTab?.jsonSchema) {
        selectedTab?.jsonSchema?.let { schema -> runCatching { JSONObject(schema) }.getOrNull() }
    }
    val activeComponentsList = remember(selectedTab?.jsonSchema) {
        if (activeParsedJson != null) normalizeDynamicComponents(activeParsedJson) else emptyList()
    }
    LaunchedEffect(selectedTab?.id, selectedTab?.jsonSchema) {
        activeComponentsList.forEach { comp ->
            val key = comp.optString("id").ifBlank { comp.optString("key") }.ifBlank { comp.optString("name") }
            val defaultVal = comp.optString("value").ifBlank { comp.optString("default") }
            if (key.isNotBlank() && !formValues.containsKey(key)) {
                formValues[key] = when {
                    defaultVal.isNotBlank() -> defaultVal
                    key == "projectDir" -> activeWorkspaceRoot
                    key == "outputApk" -> "/storage/emulated/0/Download/LilithOS/apks/lilith-build.apk"
                    key == "skillName" && remoteSkills.isNotEmpty() -> remoteSkills.first().name
                    else -> ""
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
    ) {
        LilithTopBar(
            title = "Dynamic Tabs",
            subtitle = "DECLARATIVE JSON + SVG UI RENDERER",
            isBrainBusy = isBrainBusy,
            isThermalThrottled = isThermalThrottled,
            onHomeClick = onHomeClick,
            trailingContent = {
                IconButton(onClick = { showEditor = !showEditor }, modifier = Modifier.testTag("toggle_json_editor_button")) {
                    Icon(Icons.Rounded.Add, contentDescription = "Create or Edit JSON Tab", tint = accent)
                }
            }
        )

        if (showEditor) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    label = { Text("Tab Title") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = draftSchema,
                    onValueChange = { draftSchema = it },
                    label = { Text("Declarative JSON Schema") },
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    textStyle = MaterialTheme.typography.labelSmall,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                draftSchema = onGenerateSchema(draftTitle)
                            }
                        },
                        border = BorderStroke(1.dp, accent),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Gen Sample JSON", color = accent)
                    }
                    Button(
                        onClick = {
                            onSaveDynamicTab(draftTitle, draftSchema)
                            showEditor = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save Tab")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .testTag("dynamic_tabs_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (tabs.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            tabs.forEach { tab ->
                                val active = selectedTab?.id == tab.id
                                Surface(
                                    onClick = {
                                        selectedTabIdRemembered = tab.id
                                        selectedTab = tab
                                    },
                                    color = if (active) accent.copy(alpha = 0.2f) else CyberSurfaceCard,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (active) accent else MaterialTheme.colorScheme.outline)
                                ) {
                                    Text(
                                        text = tab.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) accent else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Quick presets row for built-in Brain tool schemas
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("dynamic_tab_presets_row"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Maths Graph & Solver",
                            "Offline APK Builder",
                            "Universal File Converter",
                            "Blender 28-Skill Pipeline"
                        ).forEach { presetTitle ->
                            FilterChip(
                                selected = selectedTab?.title == presetTitle,
                                onClick = {
                                    val existing = tabs.firstOrNull { it.title == presetTitle }
                                    if (existing != null) {
                                        selectedTabIdRemembered = existing.id
                                        selectedTab = existing
                                    } else {
                                        pendingSelectPresetTitle = presetTitle
                                        onSaveDynamicTab(
                                            presetTitle,
                                            buildBuiltInSchema(presetTitle, activeWorkspaceRoot, remoteSkills)
                                        )
                                    }
                                },
                                label = { Text(presetTitle, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyberCyan.copy(alpha = 0.16f),
                                    selectedLabelColor = CyberCyan
                                )
                            )
                        }
                    }
                }

                if (!lastCompiledApkPath.isNullOrBlank()) {
                    item {
                        Surface(
                            color = CyberSurfaceCard,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, accent)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("APK READY TO INSTALL", style = MaterialTheme.typography.labelLarge, color = accent)
                                    Text(lastCompiledApkPath, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = { onInstallApk(lastCompiledApkPath) },
                                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                                    modifier = Modifier.testTag("dynamic_tab_install_apk_button")
                                ) {
                                    Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Install APK")
                                }
                            }
                        }
                    }
                }

                if (actionFeedback != null) {
                    item {
                        Surface(color = CyberSurfaceElevated, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, accent)) {
                            Text(actionFeedback.orEmpty(), style = MaterialTheme.typography.labelSmall, color = accent, modifier = Modifier.padding(10.dp))
                        }
                    }
                }

                if (streamingReply.isNotBlank()) {
                    item {
                        Surface(color = CyberSurfaceCard, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, CyberCyan)) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("BRAIN LIVE STREAM", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(streamingReply, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                selectedTab?.let { activeTab ->
                    val parsed = activeParsedJson
                    if (parsed == null) {
                        item {
                            Text("Invalid JSON Schema", color = CyberDanger, style = MaterialTheme.typography.bodyLarge)
                        }
                    } else {
                        val componentsList = activeComponentsList

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(parsed.optString("title", activeTab.title), style = MaterialTheme.typography.headlineMedium)
                                    Text(parsed.optString("subtitle", "Created by ${activeTab.createdBy}"), style = MaterialTheme.typography.labelSmall, color = accent)
                                }
                                IconButton(onClick = { onDeleteDynamicTab(activeTab.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete Dynamic Tab", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        items(componentsList.size) { idx ->
                            val comp = componentsList[idx]
                            val resolvedTitle = parsed.optString("title", activeTab.title)
                            when (comp.optString("type")) {
                                "metric" -> Surface(
                                    color = CyberSurfaceCard,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(comp.optString("label"), style = MaterialTheme.typography.bodyLarge)
                                        Text(comp.optString("value"), style = MaterialTheme.typography.labelLarge, color = accent)
                                    }
                                }

                                "progress" -> Surface(
                                    color = CyberSurfaceCard,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(comp.optString("label"), style = MaterialTheme.typography.bodyMedium)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        LinearProgressIndicator(
                                            progress = { comp.optDouble("progress", 0.5).toFloat().coerceIn(0f, 1f) },
                                            color = accent,
                                            trackColor = accent.copy(alpha = 0.2f),
                                            modifier = Modifier.fillMaxWidth().height(6.dp)
                                        )
                                    }
                                }

                                "svg", "plot", "html" -> {
                                    val svgMarkup = comp.optString("svg")
                                        .ifBlank { comp.optString("html") }
                                        .ifBlank { comp.optString("content") }
                                        .ifBlank { comp.optString("body") }
                                    InlineSvgPlotCard(
                                        title = comp.optString("title", "SVG Plot"),
                                        svgMarkup = svgMarkup,
                                        accent = accent
                                    )
                                }

                                "card" -> {
                                    val body = comp.optString("body")
                                    val embeddedSvg = comp.optString("svg").ifBlank { if (body.contains("<svg", ignoreCase = true)) body else "" }
                                    if (embeddedSvg.isNotBlank()) {
                                        InlineSvgPlotCard(
                                            title = comp.optString("title", "SVG Plot"),
                                            svgMarkup = embeddedSvg,
                                            accent = accent
                                        )
                                    } else {
                                        Surface(
                                            color = CyberSurfaceCard,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(14.dp)) {
                                                Text(comp.optString("title"), style = MaterialTheme.typography.titleMedium, color = accent)
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(body, style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                    }
                                }

                                "input", "text", "text_field", "file_picker" -> {
                                    val fieldKey = comp.optString("id").ifBlank { comp.optString("key") }.ifBlank { comp.optString("name") }.ifBlank { "field_$idx" }
                                    val label = comp.optString("label", fieldKey)
                                    val allowPick = comp.optBoolean("pickFile", comp.optString("type") == "file_picker" || fieldKey.contains("Path", ignoreCase = true))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = formValues[fieldKey].orEmpty(),
                                            onValueChange = { formValues[fieldKey] = it },
                                            label = { Text(label) },
                                            placeholder = { Text(comp.optString("placeholder")) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f).testTag("dynamic_field_$fieldKey"),
                                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
                                        )
                                        if (allowPick) {
                                            IconButton(
                                                onClick = {
                                                    pendingFileFieldKey = fieldKey
                                                    safFieldPicker.launch(arrayOf("*/*"))
                                                },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("dynamic_pick_$fieldKey")
                                            ) {
                                                Icon(Icons.Rounded.FolderOpen, contentDescription = "Pick File", tint = accent)
                                            }
                                        }
                                    }
                                }

                                "select", "dropdown" -> {
                                    val fieldKey = comp.optString("id").ifBlank { comp.optString("key") }.ifBlank { comp.optString("name") }.ifBlank { "select_$idx" }
                                    val label = comp.optString("label", fieldKey)
                                    val optArr = comp.optJSONArray("options")
                                    val options = buildList {
                                        if (optArr != null) {
                                            for (i in 0 until optArr.length()) {
                                                add(optArr.optString(i))
                                            }
                                        }
                                        if (isEmpty() && fieldKey == "skillName") {
                                            if (remoteSkills.isNotEmpty()) {
                                                addAll(remoteSkills.map { it.name })
                                            } else {
                                                addAll(listOf("blender-asset-qa", "blender-auto-rig", "blender-mesh-clean"))
                                            }
                                        }
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(label, style = MaterialTheme.typography.labelSmall, color = accent)
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            options.forEach { opt ->
                                                FilterChip(
                                                    selected = formValues[fieldKey] == opt,
                                                    onClick = { formValues[fieldKey] = opt },
                                                    label = { Text(opt, style = MaterialTheme.typography.labelSmall) },
                                                    modifier = Modifier.testTag("dynamic_opt_${fieldKey}_$opt")
                                                )
                                            }
                                        }
                                    }
                                }

                                "list" -> Surface(
                                    color = CyberSurfaceCard,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(comp.optString("title"), style = MaterialTheme.typography.titleMedium)
                                        val itemsArr = comp.optJSONArray("items")
                                        if (itemsArr != null) {
                                            for (j in 0 until itemsArr.length()) {
                                                Text("• ${itemsArr.optString(j)}", style = MaterialTheme.typography.bodyMedium, color = accent)
                                            }
                                        }
                                    }
                                }

                                "button" -> {
                                    val actionId = comp.optString("id").ifBlank { comp.optString("action") }.ifBlank { "EXECUTE" }
                                    Button(
                                        onClick = {
                                            val snapshot = formValues.toMap()
                                            actionFeedback = "Dispatched '$actionId' to C++ Brain"
                                            onDispatchTabAction(resolvedTitle, actionId, snapshot)
                                        },
                                        enabled = !isBrainBusy,
                                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                                        modifier = Modifier.fillMaxWidth().testTag("dynamic_btn_$actionId")
                                    ) {
                                        Text(comp.optString("label", "Execute"))
                                    }
                                }

                                "divider" -> HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            }
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

private var selectedTabIdRemembered: Long = -1L

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InlineSvgPlotCard(
    title: String,
    svgMarkup: String,
    accent: Color
) {
    val safeSvg = remember(svgMarkup) {
        svgMarkup.replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), "")
    }
    Surface(
        color = OledBlack,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dynamic_svg_card")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = accent)
            val context = LocalContext.current
            val canCreateWebView = remember(context) {
                runCatching { WebView(context).destroy(); true }.getOrDefault(false)
            }
            if (canCreateWebView) {
                val htmlDoc = """
                    <!DOCTYPE html>
                    <html><head><meta name="viewport" content="width=device-width, initial-scale=1.0">
                    <style>html,body{margin:0;padding:8px;background:#000;color:#e0e0e0;display:flex;justify-content:center;align-items:center;}svg{max-width:100%;height:auto;}</style>
                    </head><body>$safeSvg</body></html>
                """.trimIndent()
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(android.graphics.Color.BLACK)
                            settings.javaScriptEnabled = false
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            loadDataWithBaseURL(null, htmlDoc, "text/html", "utf-8", null)
                        }
                    },
                    update = { webView ->
                        webView.loadDataWithBaseURL(null, htmlDoc, "text/html", "utf-8", null)
                    },
                    modifier = Modifier.fillMaxWidth().height(220.dp)
                )
            } else {
                Surface(color = CyberSurfaceElevated, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = "SVG Plot Ready (${safeSvg.length} chars)",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

private fun normalizeDynamicComponents(parsed: JSONObject): List<JSONObject> {
    val result = mutableListOf<JSONObject>()
    val comps = parsed.optJSONArray("components")
    if (comps != null) {
        for (i in 0 until comps.length()) {
            comps.optJSONObject(i)?.let { result += it }
        }
    }
    val fields = parsed.optJSONArray("fields")
    if (fields != null) {
        for (i in 0 until fields.length()) {
            fields.optJSONObject(i)?.let { f ->
                val type = f.optString("type").ifBlank { if (f.has("options")) "select" else "input" }
                result += JSONObject(f.toString()).put("type", type)
            }
        }
    }
    val actions = parsed.optJSONArray("actions")
    if (actions != null) {
        for (i in 0 until actions.length()) {
            actions.optJSONObject(i)?.let { a ->
                result += JSONObject(a.toString()).put("type", "button")
            }
        }
    }
    if (parsed.has("svg")) {
        result += JSONObject().apply {
            put("type", "svg")
            put("title", parsed.optString("title", "SVG Plot"))
            put("svg", parsed.optString("svg"))
        }
    }
    return result
}

private fun buildBuiltInSchema(
    presetTitle: String,
    workspaceRoot: String,
    remoteSkills: List<RemoteSkillEntry>
): String {
    return when (presetTitle) {
        "Maths Graph & Solver" -> """
            {
              "title": "Maths Graph & Solver",
              "subtitle": "SymPy + Inline SVG Telemetry",
              "components": [
                { "type": "svg", "title": "Function Plot", "svg": "<svg viewBox='0 0 280 120' xmlns='http://www.w3.org/2000/svg'><rect width='280' height='120' fill='#000'/><line x1='10' y1='60' x2='270' y2='60' stroke='#264' stroke-width='1'/><path d='M10 100 Q 80 10, 140 60 T 270 20' fill='none' stroke='#39FF14' stroke-width='2.5'/></svg>" },
                { "type": "input", "id": "expression", "label": "Equation / Integral / Matrix", "value": "integrate(sin(x)^2, x)" },
                { "type": "button", "id": "solveBtn", "action": "solveBtn", "label": "Solve & Render SVG Plot" }
              ]
            }
        """.trimIndent()

        "Offline APK Builder" -> """
            {
              "title": "Offline APK Builder",
              "subtitle": "Proot offline_apk_builder.sh",
              "components": [
                { "type": "input", "id": "projectDir", "label": "Project Directory", "value": "$workspaceRoot", "pickFile": false },
                { "type": "select", "id": "buildPipeline", "label": "Build Pipeline", "value": "auto", "options": ["auto", "gradle-offline", "aapt2-direct"] },
                { "type": "input", "id": "outputApk", "label": "Output Signed APK Path", "value": "/storage/emulated/0/Download/LilithOS/apks/app-debug.apk" },
                { "type": "button", "id": "buildBtn", "action": "buildBtn", "label": "Compile & Sign APK Offline" }
              ]
            }
        """.trimIndent()

        "Universal File Converter" -> """
            {
              "title": "Universal File Converter",
              "subtitle": "On-Device Native & Proot Pipeline",
              "components": [
                { "type": "input", "id": "sourcePath", "label": "Source File Path (SAF resolved)", "value": "", "pickFile": true },
                { "type": "input", "id": "targetPath", "label": "Target Output Path", "value": "/storage/emulated/0/Download/LilithOS/converted_output" },
                { "type": "button", "id": "convertBtn", "action": "convertBtn", "label": "Convert File" }
              ]
            }
        """.trimIndent()

        else -> {
            val skillOpts = if (remoteSkills.isNotEmpty()) {
                JSONArray(remoteSkills.map { it.name }).toString()
            } else {
                """["blender-asset-qa","blender-auto-rig","blender-mesh-clean","blender-uv-unwrap"]"""
            }
            """
            {
              "title": "Blender 28-Skill Pipeline",
              "subtitle": "Headless Proot Blender Orchestrator",
              "components": [
                { "type": "select", "id": "skillName", "label": "Blender Skill", "value": "${remoteSkills.firstOrNull()?.name ?: "blender-asset-qa"}", "options": $skillOpts },
                { "type": "input", "id": "modelPath", "label": "3D Model Path (.glb/.vrm/.blend)", "value": "/storage/emulated/0/Download/vrm models/", "pickFile": true },
                { "type": "input", "id": "scriptArgs", "label": "Script Arguments", "value": "--export-glb --auto-rig" },
                { "type": "button", "id": "runSkill", "action": "runSkill", "label": "Run Blender Skill Headlessly" }
              ]
            }
            """.trimIndent()
        }
    }
}
