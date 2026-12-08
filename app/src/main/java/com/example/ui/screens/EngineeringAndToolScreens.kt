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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ai.OnlineProvider
import com.example.data.ai.OnlineTokenPoolManager
import com.example.data.ai.OnlineTokenPoolSummary
import com.example.data.github.GitHubUserRepoItem
import com.example.data.local.ModelConfigEntity
import com.example.data.local.PluginEntity
import com.example.data.workspace.WorkspaceFileNode
import com.example.data.workspace.WorkspaceProjectMetadata
import com.example.service.DeviceTelemetry
import com.example.ui.GitHubFeedState
import com.example.ui.components.LilithTopBar
import com.example.ui.components.OnlineApiKeysAndTokensCard
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberDanger
import com.example.ui.theme.CyberSurfaceCard
import com.example.ui.theme.CyberSurfaceElevated
import com.example.ui.theme.CyberWarning
import com.example.ui.theme.OledBlack

@Composable
fun ProjectsScreen(
    projects: List<WorkspaceProjectMetadata>,
    activeProject: WorkspaceProjectMetadata,
    files: List<WorkspaceFileNode>,
    selectedFile: String,
    editorContent: String,
    inotifyEvents: List<String>,
    githubFeed: GitHubFeedState,
    userGitHubRepos: List<GitHubUserRepoItem>,
    isGitHubSyncBusy: Boolean,
    isBrainBusy: Boolean,
    isThermalThrottled: Boolean,
    onHomeClick: () -> Unit,
    onSwitchProject: (String) -> Unit,
    onCreateProject: (String, String, String?) -> Unit,
    onDeleteProject: (String) -> Unit,
    onSelectFile: (String) -> Unit,
    onUpdateContent: (String) -> Unit,
    onSaveFile: () -> Unit,
    onCreateFile: (String) -> Unit,
    onGenerateCiCd: () -> Unit,
    onRefreshGitHub: () -> Unit,
    onLoadMyGitHubRepos: (String) -> Unit,
    onCloneGitHubRepo: (String, String) -> Unit,
    onPullFromGitHub: () -> Unit,
    onPushToGitHub: (String, String, String) -> Unit,
    onCreateRemoteRepo: (String, String, Boolean, Boolean) -> Unit,
    onOpenInAgent: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    var selectedTab by remember { mutableIntStateOf(0) }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var newFilePath by remember { mutableStateOf("src/agent_hook.lua") }
    var showProjectDropdown by remember { mutableStateOf(false) }
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var showGitHubSyncDialog by remember { mutableStateOf(false) }
    var showPushDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
    ) {
        LilithTopBar(
            title = "Projects & GitHub",
            subtitle = "${activeProject.name} • $selectedFile",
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

        // AI Studio-style Active Project Switcher + GitHub Repo Sync Toolbar
        Surface(
            color = CyberSurfaceCard,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.foundation.layout.Box {
                        FilterChip(
                            selected = true,
                            onClick = { showProjectDropdown = true },
                            label = { Text(activeProject.name, style = MaterialTheme.typography.labelSmall) },
                            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Switch Project", modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("project_selector_chip")
                        )
                        DropdownMenu(
                            expanded = showProjectDropdown,
                            onDismissRequest = { showProjectDropdown = false },
                            modifier = Modifier.background(CyberSurfaceCard)
                        ) {
                            projects.forEach { proj ->
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = proj.name,
                                                    color = if (proj.id == activeProject.id) accent else MaterialTheme.colorScheme.onSurface,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = proj.repoSlug.ifBlank { proj.template },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (proj.id != "lilith_core") {
                                                IconButton(
                                                    onClick = {
                                                        showProjectDropdown = false
                                                        onDeleteProject(proj.id)
                                                    },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete Project", tint = CyberDanger, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    },
                                    onClick = {
                                        showProjectDropdown = false
                                        onSwitchProject(proj.id)
                                    }
                                )
                            }
                        }
                    }

                    FilterChip(
                        selected = false,
                        onClick = { showNewProjectDialog = true },
                        leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        label = { Text("New Project", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("new_project_button")
                    )

                    FilterChip(
                        selected = activeProject.repoSlug.isNotBlank(),
                        onClick = {
                            showGitHubSyncDialog = true
                            if (userGitHubRepos.isEmpty()) onLoadMyGitHubRepos("")
                        },
                        leadingIcon = { Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        label = { Text(if (activeProject.repoSlug.isNotBlank()) "Repos" else "GitHub Clone", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("github_browse_repos_button")
                    )

                    FilterChip(
                        selected = false,
                        onClick = onOpenInAgent,
                        leadingIcon = { Icon(Icons.Rounded.Psychology, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(15.dp)) },
                        label = { Text("Ask AI", style = MaterialTheme.typography.labelSmall, color = CyberCyan) },
                        modifier = Modifier.testTag("project_send_to_ai_button")
                    )
                }

                Text(
                    text = buildString {
                        append("Path: ${activeProject.rootPath}")
                        if (activeProject.repoSlug.isNotBlank()) {
                            append("  •  GitHub: ${activeProject.repoSlug}@${activeProject.branch}")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (isGitHubSyncBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = accent)
                }
            }
        }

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
                            linkedRepoSlug = activeProject.repoSlug,
                            isGitHubSyncBusy = isGitHubSyncBusy,
                            accent = accent,
                            onUpdateContent = onUpdateContent,
                            onGenerateCiCd = onGenerateCiCd,
                            onRefreshGitHub = onRefreshGitHub,
                            onPullFromGitHub = onPullFromGitHub,
                            onOpenPushDialog = { showPushDialog = true }
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    val tabs = listOf("Files", "Editor", "GitHub Sync")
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
                            linkedRepoSlug = activeProject.repoSlug,
                            isGitHubSyncBusy = isGitHubSyncBusy,
                            accent = accent,
                            onGenerateCiCd = onGenerateCiCd,
                            onRefreshGitHub = onRefreshGitHub,
                            onPullFromGitHub = onPullFromGitHub,
                            onOpenPushDialog = { showPushDialog = true },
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

    if (showNewProjectDialog) {
        var projName by remember { mutableStateOf("") }
        var selectedTemplate by remember { mutableStateOf("Empty") }
        var customPath by remember { mutableStateOf("") }
        val templates = listOf("Empty", "C++20 / CMake", "Python / SymPy", "Kotlin / Android")

        AlertDialog(
            onDismissRequest = { showNewProjectDialog = false },
            containerColor = CyberSurfaceCard,
            title = { Text("New Agentic Project", color = accent) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = projName,
                        onValueChange = { projName = it },
                        label = { Text("Project Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_project_name_input"),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
                    )
                    Text("Starter Template", style = MaterialTheme.typography.labelSmall, color = accent)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        templates.forEach { tpl ->
                            FilterChip(
                                selected = selectedTemplate == tpl,
                                onClick = { selectedTemplate = tpl },
                                label = { Text(tpl, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customPath,
                        onValueChange = { customPath = it },
                        label = { Text("Optional Storage Path (e.g. /storage/emulated/0/LilithProjects/app)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateProject(projName, selectedTemplate, customPath.ifBlank { null })
                        showNewProjectDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                    modifier = Modifier.testTag("confirm_create_project_button")
                ) {
                    Text("Create Project")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewProjectDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showGitHubSyncDialog) {
        var repoQuery by remember { mutableStateOf("") }
        var branchInput by remember { mutableStateOf("main") }
        var patDraft by remember { mutableStateOf("") }
        var newRemoteName by remember { mutableStateOf(activeProject.name.lowercase().replace(Regex("[^a-z0-9-]+"), "-")) }
        var pushOnNewRepo by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showGitHubSyncDialog = false },
            containerColor = CyberSurfaceCard,
            title = { Text("GitHub Repo Browser & Clone", color = accent) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = patDraft,
                        onValueChange = { patDraft = it },
                        label = { Text("GitHub PAT (optional if saved in Vault)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onLoadMyGitHubRepos(patDraft); patDraft = "" },
                            border = BorderStroke(1.dp, accent),
                            modifier = Modifier.weight(1f).testTag("github_load_repos_button")
                        ) {
                            Text("Load My Repos", style = MaterialTheme.typography.labelSmall, color = accent)
                        }
                        OutlinedButton(
                            onClick = {
                                if (repoQuery.contains("/")) {
                                    onCloneGitHubRepo(repoQuery, branchInput)
                                    showGitHubSyncDialog = false
                                }
                            },
                            border = BorderStroke(1.dp, CyberCyan),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clone owner/repo", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                        }
                    }
                    OutlinedTextField(
                        value = repoQuery,
                        onValueChange = { repoQuery = it },
                        label = { Text("Filter repos or paste owner/repo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = branchInput,
                        onValueChange = { branchInput = it },
                        label = { Text("Branch (blank = default)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val filteredRepos = remember(userGitHubRepos, repoQuery) {
                        val q = repoQuery.trim()
                        if (q.isBlank() || q.contains("/")) userGitHubRepos else userGitHubRepos.filter {
                            it.fullName.contains(q, ignoreCase = true)
                        }
                    }
                    if (filteredRepos.isNotEmpty()) {
                        Surface(
                            color = OledBlack,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().height(150.dp)
                        ) {
                            LazyColumn(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(filteredRepos, key = { it.id }) { item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(CyberSurfaceElevated, RoundedCornerShape(6.dp))
                                            .clickable {
                                                onCloneGitHubRepo(item.fullName, item.defaultBranch)
                                                showGitHubSyncDialog = false
                                            }
                                            .padding(8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.fullName, style = MaterialTheme.typography.labelLarge, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${item.defaultBranch} • ${if (item.private) "Private" else "Public"}", style = MaterialTheme.typography.labelSmall)
                                        }
                                        Text("Clone", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                                    }
                                }
                            }
                        }
                    }

                    Text("Or publish '${activeProject.name}' to a new GitHub repo:", style = MaterialTheme.typography.labelSmall, color = accent)
                    OutlinedTextField(
                        value = newRemoteName,
                        onValueChange = { newRemoteName = it },
                        label = { Text("New GitHub Repo Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = pushOnNewRepo, onCheckedChange = { pushOnNewRepo = it })
                        Text("Push active project files immediately", style = MaterialTheme.typography.labelSmall)
                    }
                    Button(
                        onClick = {
                            onCreateRemoteRepo(newRemoteName, "Synced via Lilith-OS Harness", true, pushOnNewRepo)
                            showGitHubSyncDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Create & Link Remote Repo")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGitHubSyncDialog = false }) { Text("Close") }
            }
        )
    }

    if (showPushDialog) {
        var repoInput by remember(activeProject.repoSlug) { mutableStateOf(activeProject.repoSlug) }
        var branchInput by remember(activeProject.branch) { mutableStateOf(activeProject.branch.ifBlank { "main" }) }
        var commitMsg by remember { mutableStateOf("Update ${activeProject.name} via Lilith-OS Harness") }

        AlertDialog(
            onDismissRequest = { showPushDialog = false },
            containerColor = CyberSurfaceCard,
            title = { Text("Push Changes to GitHub", color = accent) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        label = { Text("Target Repo (owner/repo)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = branchInput,
                        onValueChange = { branchInput = it },
                        label = { Text("Branch") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = commitMsg,
                        onValueChange = { commitMsg = it },
                        label = { Text("Commit Message") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPushToGitHub(commitMsg, repoInput, branchInput)
                        showPushDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack)
                ) {
                    Text("Commit & Push")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPushDialog = false }) { Text("Cancel") }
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
    linkedRepoSlug: String,
    isGitHubSyncBusy: Boolean,
    accent: Color,
    onUpdateContent: (String) -> Unit,
    onGenerateCiCd: () -> Unit,
    onRefreshGitHub: () -> Unit,
    onPullFromGitHub: () -> Unit,
    onOpenPushDialog: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = editorContent,
            onValueChange = onUpdateContent,
            modifier = Modifier.weight(0.55f).fillMaxWidth(),
            textStyle = MaterialTheme.typography.labelLarge,
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
        )
        GitHubFeedPane(
            githubFeed = githubFeed,
            linkedRepoSlug = linkedRepoSlug,
            isGitHubSyncBusy = isGitHubSyncBusy,
            accent = accent,
            onGenerateCiCd = onGenerateCiCd,
            onRefreshGitHub = onRefreshGitHub,
            onPullFromGitHub = onPullFromGitHub,
            onOpenPushDialog = onOpenPushDialog,
            modifier = Modifier.weight(0.45f).fillMaxWidth()
        )
    }
}

@Composable
private fun GitHubFeedPane(
    githubFeed: GitHubFeedState,
    linkedRepoSlug: String,
    isGitHubSyncBusy: Boolean,
    accent: Color,
    onGenerateCiCd: () -> Unit,
    onRefreshGitHub: () -> Unit,
    onPullFromGitHub: () -> Unit,
    onOpenPushDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onPullFromGitHub,
                        enabled = !isGitHubSyncBusy && linkedRepoSlug.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = OledBlack),
                        modifier = Modifier.weight(1f).testTag("github_pull_button")
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pull Repo")
                    }
                    Button(
                        onClick = onOpenPushDialog,
                        enabled = !isGitHubSyncBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                        modifier = Modifier.weight(1f).testTag("github_push_button")
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Push to GitHub")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onRefreshGitHub,
                        border = BorderStroke(1.dp, accent),
                        modifier = Modifier.weight(1f).testTag("refresh_github_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (githubFeed.isLoading) "Loading..." else "Refresh Feed", color = accent)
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
    onlineTokenPool: OnlineTokenPoolSummary = OnlineTokenPoolSummary(),
    onHomeClick: () -> Unit,
    onSelectModel: (String) -> Unit,
    onToggleDownload: (ModelConfigEntity) -> Unit,
    onScanLocalModels: () -> Unit,
    onAddCustomModel: (String, String) -> Unit,
    onSaveApiKey: (String, String) -> Unit = { _, _ -> },
    onDeleteApiKey: (String) -> Unit = {},
    onRefreshTokenPool: () -> Unit = {}
) {
    val accent = MaterialTheme.colorScheme.primary
    var showAddModelDialog by remember { mutableStateOf(false) }
    var editingProvider by remember { mutableStateOf<OnlineProvider?>(null) }
    var customModelId by remember { mutableStateOf("") }
    var customProvider by remember { mutableStateOf("Online API") }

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
                    onClick = { showAddModelDialog = true },
                    modifier = Modifier.testTag("add_custom_model_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add Custom Cloud or GGUF Model ID",
                        tint = accent
                    )
                }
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

            item(key = "online_token_pool_card_item") {
                OnlineApiKeysAndTokensCard(
                    summary = onlineTokenPool,
                    accent = accent,
                    onSaveApiKey = onSaveApiKey,
                    onDeleteApiKey = onDeleteApiKey,
                    onRefreshQuotas = onRefreshTokenPool,
                    editingProvider = editingProvider,
                    onEditingProviderChange = { editingProvider = it }
                )
            }

            items(models, key = { it.id }) { model ->
                val onlineProvider = OnlineTokenPoolManager.providerForModel(model)
                val providerSummary = onlineProvider?.let { prov ->
                    onlineTokenPool.providers.firstOrNull { it.provider == prov }
                }
                val modelCtx = onlineTokenPool.modelContextById[model.id]
                    ?: if (onlineProvider != null) OnlineTokenPoolManager.contextTokensForModel(model) else 0L
                val onlineUnlocked = onlineProvider == null || (providerSummary?.hasKey == true)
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
                                "${model.provider} • ${model.id}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent
                            )
                            Text(
                                "${model.parameterSize} • ${model.quantization}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (onlineProvider != null) {
                                Text(
                                    text = if (onlineUnlocked) {
                                        "Context: ${OnlineTokenPoolManager.formatCompactTokens(modelCtx)} tok • Unlocked (${onlineProvider.alias})"
                                    } else {
                                        "Context: ${OnlineTokenPoolManager.formatCompactTokens(modelCtx)} tok • Locked (needs ${onlineProvider.alias})"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (onlineUnlocked) CyberCyan else CyberWarning
                                )
                            } else if (model.vramEstimateMb > 0) {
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

    if (showAddModelDialog) {
        AlertDialog(
            onDismissRequest = { showAddModelDialog = false },
            containerColor = CyberSurfaceCard,
            title = { Text("Add Cloud / GGUF Model ID", color = accent) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Online API", "GGUF Offline").forEach { prov ->
                            FilterChip(
                                selected = customProvider == prov,
                                onClick = { customProvider = prov },
                                label = { Text(prov, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("openai:", "anthropic:", "groq:", "openrouter:").forEach { prefix ->
                            FilterChip(
                                selected = customModelId.startsWith(prefix),
                                onClick = {
                                    customProvider = "Online API"
                                    if (!customModelId.startsWith(prefix)) customModelId = prefix
                                },
                                label = { Text(prefix, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customModelId,
                        onValueChange = { customModelId = it },
                        label = { Text("Model ID (e.g. groq:mixtral-8x7b-32768)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_model_id_input"),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddCustomModel(customModelId, customProvider)
                        customModelId = ""
                        showAddModelDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                    modifier = Modifier.testTag("confirm_add_model_button")
                ) {
                    Text("Add Model")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddModelDialog = false }) { Text("Cancel") }
            }
        )
    }
}
