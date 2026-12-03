package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ModelConfigEntity
import com.example.data.local.PluginEntity
import com.example.data.workspace.WorkspaceFileNode
import com.example.service.DeviceTelemetry
import com.example.ui.GitHubFeedState
import com.example.ui.components.LilithTopBar
import com.example.ui.theme.CyberDanger
import com.example.ui.theme.CyberSurfaceCard
import com.example.ui.theme.CyberSurfaceElevated
import com.example.ui.theme.CyberWarning
import com.example.ui.theme.OledBlack

@Composable
fun ProjectsScreen(
    files: List<WorkspaceFileNode>,
    selectedFile: String,
    editorContent: String,
    inotifyEvents: List<String>,
    githubFeed: GitHubFeedState,
    isBrainBusy: Boolean,
    isThermalThrottled: Boolean,
    onHomeClick: () -> Unit,
    onSelectFile: (String) -> Unit,
    onUpdateContent: (String) -> Unit,
    onSaveFile: () -> Unit,
    onCreateFile: (String) -> Unit,
    onGenerateCiCd: () -> Unit,
    onRefreshGitHub: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    var selectedTab by remember { mutableIntStateOf(0) }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var newFilePath by remember { mutableStateOf("src/agent_hook.lua") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
    ) {
        LilithTopBar(
            title = "Projects & GitHub",
            subtitle = "FILE: $selectedFile • INOTIFY ACTIVE",
            isBrainBusy = isBrainBusy,
            isThermalThrottled = isThermalThrottled,
            onHomeClick = onHomeClick,
            trailingContent = {
                IconButton(onClick = { showNewFileDialog = true }, modifier = Modifier.testTag("new_project_file_button")) {
                    Icon(Icons.Rounded.Add, contentDescription = "New File", tint = accent)
                }
                IconButton(onClick = onSaveFile, modifier = Modifier.testTag("save_project_file_button")) {
                    Icon(Icons.Rounded.Save, contentDescription = "Save File", tint = accent)
                }
            }
        )

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 600.dp
            if (isWide) {
                Row(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProjectFileTreePane(
                        files = files,
                        selectedFile = selectedFile,
                        inotifyEvents = inotifyEvents,
                        accent = accent,
                        onSelectFile = onSelectFile,
                        modifier = Modifier.weight(0.36f).fillMaxHeight()
                    )
                    Column(modifier = Modifier.weight(0.64f).fillMaxHeight()) {
                        ProjectEditorAndCiPane(
                            editorContent = editorContent,
                            githubFeed = githubFeed,
                            accent = accent,
                            onUpdateContent = onUpdateContent,
                            onGenerateCiCd = onGenerateCiCd,
                            onRefreshGitHub = onRefreshGitHub
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    val tabs = listOf("Files", "Editor", "GitHub CI/CD")
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = CyberSurfaceCard,
                        indicator = { positions ->
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(positions[selectedTab]),
                                color = accent
                            )
                        }
                    ) {
                        tabs.forEachIndexed { idx, title ->
                            Tab(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                text = { Text(title, style = MaterialTheme.typography.labelSmall, color = if (selectedTab == idx) accent else MaterialTheme.colorScheme.onSurfaceVariant) }
                            )
                        }
                    }

                    when (selectedTab) {
                        0 -> ProjectFileTreePane(
                            files = files,
                            selectedFile = selectedFile,
                            inotifyEvents = inotifyEvents,
                            accent = accent,
                            onSelectFile = {
                                onSelectFile(it)
                                selectedTab = 1
                            },
                            modifier = Modifier.fillMaxSize().padding(12.dp)
                        )
                        1 -> Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                            OutlinedTextField(
                                value = editorContent,
                                onValueChange = onUpdateContent,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .testTag("project_code_editor"),
                                textStyle = MaterialTheme.typography.labelLarge,
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onSaveFile,
                                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Save (inotify)")
                                }
                                OutlinedButton(
                                    onClick = onGenerateCiCd,
                                    border = BorderStroke(1.dp, accent),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Gen CI/CD YAML", color = accent)
                                }
                            }
                        }
                        else -> GitHubFeedPane(
                            githubFeed = githubFeed,
                            accent = accent,
                            onGenerateCiCd = onGenerateCiCd,
                            onRefreshGitHub = onRefreshGitHub,
                            modifier = Modifier.fillMaxSize().padding(12.dp)
                        )
                    }
                }
            }
        }
    }

    if (showNewFileDialog) {
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            containerColor = CyberSurfaceCard,
            title = { Text("Create Workspace File") },
            text = {
                OutlinedTextField(
                    value = newFilePath,
                    onValueChange = { newFilePath = it },
                    label = { Text("Relative path (e.g. src/main.rs)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreateFile(newFilePath)
                    showNewFileDialog = false
                }) {
                    Text("Create", color = accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ProjectFileTreePane(
    files: List<WorkspaceFileNode>,
    selectedFile: String,
    inotifyEvents: List<String>,
    accent: Color,
    onSelectFile: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Text("WORKSPACE TREE (/workspace)", style = MaterialTheme.typography.labelSmall, color = accent)
        }
        items(files, key = { it.relativePath }) { node ->
            val isSelected = node.relativePath == selectedFile
            Surface(
                color = if (isSelected) accent.copy(alpha = 0.16f) else CyberSurfaceCard,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, if (isSelected) accent else MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !node.isDirectory) { onSelectFile(node.relativePath) }
            ) {
                Row(
                    modifier = Modifier.padding(start = (10 + node.depth * 14).dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (node.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Description,
                        contentDescription = null,
                        tint = if (node.isDirectory) CyberWarning else accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = node.name,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (!node.isDirectory) {
                        Text("${node.sizeBytes}B", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (inotifyEvents.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text("INOTIFY KERNEL WATCHER", style = MaterialTheme.typography.labelSmall, color = accent)
            }
            items(inotifyEvents.take(5)) { evt ->
                Text(text = evt, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ProjectEditorAndCiPane(
    editorContent: String,
    githubFeed: GitHubFeedState,
    accent: Color,
    onUpdateContent: (String) -> Unit,
    onGenerateCiCd: () -> Unit,
    onRefreshGitHub: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = editorContent,
            onValueChange = onUpdateContent,
            modifier = Modifier.weight(0.6f).fillMaxWidth(),
            textStyle = MaterialTheme.typography.labelLarge,
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
        )
        GitHubFeedPane(
            githubFeed = githubFeed,
            accent = accent,
            onGenerateCiCd = onGenerateCiCd,
            onRefreshGitHub = onRefreshGitHub,
            modifier = Modifier.weight(0.4f).fillMaxWidth()
        )
    }
}

@Composable
private fun GitHubFeedPane(
    githubFeed: GitHubFeedState,
    accent: Color,
    onGenerateCiCd: () -> Unit,
    onRefreshGitHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onRefreshGitHub,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                    modifier = Modifier.weight(1f).testTag("refresh_github_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (githubFeed.isLoading) "Syncing..." else "Sync GitHub")
                }
                OutlinedButton(
                    onClick = onGenerateCiCd,
                    border = BorderStroke(1.dp, accent),
                    modifier = Modifier.weight(1f).testTag("gen_cicd_button")
                ) {
                    Icon(Icons.Rounded.Build, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Gen CI/CD YAML", color = accent)
                }
            }
        }
        if (githubFeed.error != null) {
            item {
                Surface(color = CyberSurfaceCard, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, CyberWarning)) {
                    Text(
                        text = githubFeed.error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CyberWarning,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
        githubFeed.repo?.let { repo ->
            item {
                Surface(color = CyberSurfaceCard, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, accent)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(repo.fullName, style = MaterialTheme.typography.titleMedium, color = accent)
                        Text(repo.description ?: "No description", style = MaterialTheme.typography.bodyMedium)
                        Text("Branch: ${repo.defaultBranch} • ★ ${repo.stargazersCount} • Issues: ${repo.openIssuesCount}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        if (githubFeed.workflowRuns.isNotEmpty()) {
            item { Text("CI/CD BUILD STATUS FEED", style = MaterialTheme.typography.labelSmall, color = accent) }
            items(githubFeed.workflowRuns) { run ->
                Surface(color = CyberSurfaceElevated, shape = RoundedCornerShape(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(run.name ?: "Workflow #${run.id}", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "${run.status ?: "?"} / ${run.conclusion ?: "running"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (run.conclusion == "success") accent else CyberWarning
                        )
                    }
                }
            }
        }
        if (githubFeed.commits.isNotEmpty()) {
            item { Text("RECENT COMMITS", style = MaterialTheme.typography.labelSmall, color = accent) }
            items(githubFeed.commits) { c ->
                Surface(color = CyberSurfaceCard, shape = RoundedCornerShape(8.dp)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                        Text(c.commit.message.lines().firstOrNull().orEmpty(), style = MaterialTheme.typography.bodyMedium)
                        Text("${c.sha.take(7)} • ${c.commit.author.name}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun PluginsScreen(
    plugins: List<PluginEntity>,
    isBrainBusy: Boolean,
    isThermalThrottled: Boolean,
    onHomeClick: () -> Unit,
    onTogglePlugin: (PluginEntity, Boolean) -> Unit,
    onApprovePlugin: (PluginEntity, Boolean) -> Unit,
    onAddPlugin: (String, String, String) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    var showCreateDialog by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }
    var newLua by remember { mutableStateOf("-- Cordis Lua Hook\nlocal proot = require(\"lilith.proot\")\nreturn { run = function() return \"ok\" end }") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
    ) {
        LilithTopBar(
            title = "Cordis Lua Plugins",
            subtitle = "${plugins.count { it.isEnabled }} ACTIVE • Y/N APPROVAL GATEWAY",
            isBrainBusy = isBrainBusy,
            isThermalThrottled = isThermalThrottled,
            onHomeClick = onHomeClick,
            trailingContent = {
                IconButton(onClick = { showCreateDialog = true }, modifier = Modifier.testTag("add_plugin_button")) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add Lua Plugin", tint = accent)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(plugins, key = { it.id }) { plugin ->
                val isPending = plugin.approvalStatus == "PENDING"
                Surface(
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (isPending) CyberWarning else accent.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(plugin.name, style = MaterialTheme.typography.titleMedium, color = accent)
                                Text("${plugin.category} • v${plugin.version} • ${plugin.approvalStatus}", style = MaterialTheme.typography.labelSmall)
                            }
                            Switch(
                                checked = plugin.isEnabled,
                                onCheckedChange = { onTogglePlugin(plugin, it) },
                                enabled = !isPending,
                                colors = SwitchDefaults.colors(checkedThumbColor = OledBlack, checkedTrackColor = accent)
                            )
                        }
                        Text(plugin.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        if (isPending) {
                            Surface(
                                color = OledBlack,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, CyberWarning)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("MINI DIFF VIEWER // AI PLUGIN GATEWAY", style = MaterialTheme.typography.labelSmall, color = CyberWarning)
                                    plugin.diffRemoved.lines().filter { it.isNotBlank() }.forEach { line ->
                                        Text("- $line", style = MaterialTheme.typography.labelSmall, color = CyberDanger)
                                    }
                                    plugin.diffAdded.lines().filter { it.isNotBlank() }.forEach { line ->
                                        Text("+ $line", style = MaterialTheme.typography.labelSmall, color = accent)
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = { onApprovePlugin(plugin, true) },
                                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                                            modifier = Modifier.weight(1f).testTag("approve_plugin_${plugin.id}")
                                        ) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Y / Approve")
                                        }
                                        OutlinedButton(
                                            onClick = { onApprovePlugin(plugin, false) },
                                            border = BorderStroke(1.dp, CyberDanger),
                                            modifier = Modifier.weight(1f).testTag("reject_plugin_${plugin.id}")
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = null, tint = CyberDanger, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("N / Reject", color = CyberDanger)
                                        }
                                    }
                                }
                            }
                        } else {
                            Surface(color = OledBlack, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = plugin.luaScript,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth().padding(8.dp)
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = CyberSurfaceCard,
            title = { Text("New Cordis Lua Plugin") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Filename (e.g. audit_hook.lua)") })
                    OutlinedTextField(value = newDesc, onValueChange = { newDesc = it }, label = { Text("Description") })
                    OutlinedTextField(value = newLua, onValueChange = { newLua = it }, label = { Text("Lua Script") }, maxLines = 5)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onAddPlugin(newName, newDesc, newLua)
                    showCreateDialog = false
                }) { Text("Queue for Y/N Gateway", color = accent) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun ModelsScreen(
    models: List<ModelConfigEntity>,
    telemetry: DeviceTelemetry,
    isBrainBusy: Boolean,
    onHomeClick: () -> Unit,
    onSelectModel: (String) -> Unit,
    onToggleDownload: (ModelConfigEntity) -> Unit,
    onScanLocalModels: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
    ) {
        LilithTopBar(
            title = "Models & Inference",
            subtitle = "OFFLINE GGUF, SD & ONLINE APIs",
            isBrainBusy = isBrainBusy,
            isThermalThrottled = telemetry.isThermalThrottled,
            onHomeClick = onHomeClick,
            trailingContent = {
                IconButton(
                    onClick = onScanLocalModels,
                    modifier = Modifier.testTag("scan_local_models_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Scan Downloads Folder for GGUF Models",
                        tint = accent
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (telemetry.isThermalThrottled) {
                item {
                    Surface(
                        color = CyberDanger.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CyberDanger)
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = CyberDanger)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Thermal Guard (${telemetry.batteryTempCelsius}°C): Context downclocked to 2K tokens to protect battery.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CyberDanger
                            )
                        }
                    }
                }
            }

            items(models, key = { it.id }) { model ->
                Surface(
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (model.isSelected) accent else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().clickable { if (model.isDownloaded) onSelectModel(model.id) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        RadioButton(
                            selected = model.isSelected,
                            onClick = { if (model.isDownloaded) onSelectModel(model.id) },
                            colors = RadioButtonDefaults.colors(selectedColor = accent)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(model.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${model.provider} • ${model.parameterSize} • ${model.quantization}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent
                            )
                            if (model.vramEstimateMb > 0) {
                                Text("Est. RAM: ${model.vramEstimateMb} MB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (model.provider == "GGUF Offline") {
                            IconButton(onClick = { onToggleDownload(model) }) {
                                Icon(
                                    imageVector = if (model.isDownloaded) Icons.Rounded.Delete else Icons.Rounded.CloudDownload,
                                    contentDescription = if (model.isDownloaded) "Remove GGUF" else "Stage GGUF",
                                    tint = if (model.isDownloaded) CyberDanger else accent
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
