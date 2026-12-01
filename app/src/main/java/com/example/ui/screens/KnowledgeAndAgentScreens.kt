package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.BotPersonaEntity
import com.example.data.local.DynamicTabEntity
import com.example.data.local.GotchaEntity
import com.example.data.local.RagDocumentEntity
import com.example.ui.components.LilithTopBar
import com.example.ui.theme.CyberDanger
import com.example.ui.theme.CyberSurfaceCard
import com.example.ui.theme.CyberSurfaceElevated
import com.example.ui.theme.CyberWarning
import com.example.ui.theme.OledBlack
import kotlinx.coroutines.launch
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
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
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
    isBrainBusy: Boolean,
    isThermalThrottled: Boolean,
    onHomeClick: () -> Unit,
    onSaveDynamicTab: (String, String) -> Unit,
    onGenerateSchema: suspend (String) -> String,
    onDeleteDynamicTab: (Long) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val scope = rememberCoroutineScope()
    var selectedTab by remember(tabs) { mutableStateOf(tabs.firstOrNull()) }
    var showEditor by remember { mutableStateOf(false) }
    var draftTitle by remember { mutableStateOf("Security Audit View") }
    var draftSchema by remember { mutableStateOf(tabs.firstOrNull()?.jsonSchema.orEmpty()) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
    ) {
        LilithTopBar(
            title = "Dynamic Tabs",
            subtitle = "DECLARATIVE JSON UI RENDERER",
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
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (tabs.isNotEmpty()) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            tabs.forEach { tab ->
                                val active = selectedTab?.id == tab.id
                                Surface(
                                    onClick = { selectedTab = tab },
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

                if (actionFeedback != null) {
                    item {
                        Surface(color = CyberSurfaceElevated, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, accent)) {
                            Text(actionFeedback.orEmpty(), style = MaterialTheme.typography.labelSmall, color = accent, modifier = Modifier.padding(10.dp))
                        }
                    }
                }

                selectedTab?.let { activeTab ->
                    val parsed = runCatching { JSONObject(activeTab.jsonSchema) }.getOrNull()
                    if (parsed == null) {
                        item {
                            Text("Invalid JSON Schema", color = CyberDanger, style = MaterialTheme.typography.bodyLarge)
                        }
                    } else {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(parsed.optString("title", activeTab.title), style = MaterialTheme.typography.headlineMedium)
                                    Text(parsed.optString("subtitle", "Created by ${activeTab.createdBy}"), style = MaterialTheme.typography.labelSmall, color = accent)
                                }
                                IconButton(onClick = { onDeleteDynamicTab(activeTab.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete Dynamic Tab", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        val components = parsed.optJSONArray("components")
                        if (components != null) {
                            items(components.length()) { idx ->
                                val comp = components.optJSONObject(idx) ?: return@items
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
                                    "card" -> Surface(
                                        color = CyberSurfaceCard,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text(comp.optString("title"), style = MaterialTheme.typography.titleMedium, color = accent)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(comp.optString("body"), style = MaterialTheme.typography.bodyMedium)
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
                                    "button" -> Button(
                                        onClick = { actionFeedback = "Dispatched schema action: ${comp.optString("action")}" },
                                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(comp.optString("label", "Execute"))
                                    }
                                    "divider" -> HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                }
                            }
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}
