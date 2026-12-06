package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ai.RemoteSkillEntry
import com.example.data.ai.SkillsCatalogState
import com.example.data.local.SkillEntity
import com.example.ui.components.LilithTopBar
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberSurfaceCard
import com.example.ui.theme.CyberSurfaceElevated
import com.example.ui.theme.CyberWarning
import com.example.ui.theme.OledBlack

@Composable
fun SkillsScreen(
    skills: List<SkillEntity>,
    skillsCatalog: SkillsCatalogState = SkillsCatalogState(),
    isBrainBusy: Boolean,
    isThermalThrottled: Boolean,
    onHomeClick: () -> Unit,
    onToggleSkill: (SkillEntity, Boolean) -> Unit,
    onSetAllEnabled: (Boolean) -> Unit,
    onAddSkill: (String, String, String, String) -> Unit,
    onRefreshRemoteCatalog: (String?) -> Unit = {},
    onRunRemoteSkill: (RemoteSkillEntry) -> Unit = {}
) {
    val accent = MaterialTheme.colorScheme.primary
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var remoteFilterBlenderOnly by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }

    var newName by remember { mutableStateOf("") }
    var newCategory by remember { mutableStateOf("Custom") }
    var newTrigger by remember { mutableStateOf("/skill") }
    var newDesc by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        onRefreshRemoteCatalog(null)
    }

    val categories = remember(skills) {
        listOf("All") + skills.map { it.category }.distinct()
    }

    val filteredSkills = remember(skills, searchQuery, selectedCategory) {
        skills.filter { skill ->
            val matchesCategory = selectedCategory == "All" || skill.category == selectedCategory
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                skill.name.lowercase().contains(q) ||
                skill.description.lowercase().contains(q) ||
                skill.triggerCommand.lowercase().contains(q) ||
                skill.category.lowercase().contains(q)
            matchesCategory && matchesQuery
        }
    }

    val filteredRemoteSkills = remember(skillsCatalog.skills, searchQuery, remoteFilterBlenderOnly) {
        val q = searchQuery.trim().lowercase()
        skillsCatalog.skills.filter { remote ->
            val matchesBlender = !remoteFilterBlenderOnly ||
                remote.category.contains("blender", ignoreCase = true) ||
                remote.name.contains("blender", ignoreCase = true)
            val matchesQuery = q.isEmpty() ||
                remote.name.lowercase().contains(q) ||
                remote.description.lowercase().contains(q) ||
                remote.triggerCommand.lowercase().contains(q)
            matchesBlender && matchesQuery
        }
    }

    val enabledCount = skills.count { it.isEnabled }
    val activeRatio = if (skills.isEmpty()) 0f else enabledCount.toFloat() / skills.size.toFloat()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .navigationBarsPadding()
    ) {
        LilithTopBar(
            title = "Agent Skills",
            subtitle = "$enabledCount / ${skills.size} LOCAL • ${skillsCatalog.installedCount}/${skillsCatalog.totalCount} PROOT SKILLS",
            isBrainBusy = isBrainBusy,
            isThermalThrottled = isThermalThrottled,
            onHomeClick = onHomeClick,
            trailingContent = {
                IconButton(
                    onClick = { onRefreshRemoteCatalog(if (remoteFilterBlenderOnly) "blender" else null) },
                    modifier = Modifier.testTag("refresh_remote_skills_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Query LIST_SKILLS from Brain",
                        tint = CyberCyan
                    )
                }
                IconButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("add_skill_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add Custom Skill",
                        tint = accent
                    )
                }
            }
        )

        // Active Skills Telemetry Card & Bulk Toggle Controls
        Surface(
            color = CyberSurfaceCard,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "HARNESS SKILL MATRIX",
                                style = MaterialTheme.typography.labelLarge,
                                color = accent,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Normal turns send only triggered/active skills (zero extra RAM/token bloat)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "$enabledCount/${skills.size}",
                        style = MaterialTheme.typography.titleMedium,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }

                LinearProgressIndicator(
                    progress = { activeRatio },
                    color = accent,
                    trackColor = CyberSurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSetAllEnabled(true) },
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("skills_enable_all_button")
                    ) {
                        Text("Turn All On", style = MaterialTheme.typography.labelMedium, color = accent)
                    }
                    OutlinedButton(
                        onClick = { onSetAllEnabled(false) },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("skills_disable_all_button")
                    ) {
                        Text(
                            "Turn All Off",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Search Box
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search skills or /triggers...") },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = accent)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = accent)
                    }
                }
            },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accent,
                unfocusedBorderColor = accent.copy(alpha = 0.35f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("skills_search_input")
        )

        // Category Filter Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = remoteFilterBlenderOnly,
                onClick = {
                    val next = !remoteFilterBlenderOnly
                    remoteFilterBlenderOnly = next
                    onRefreshRemoteCatalog(if (next) "blender" else null)
                },
                label = { Text("Blender Filter", style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                    selectedLabelColor = CyberCyan
                ),
                modifier = Modifier.testTag("filter_blender_remote_skills_chip")
            )
            categories.forEach { cat ->
                val selected = selectedCategory == cat
                FilterChip(
                    selected = selected,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.2f),
                        selectedLabelColor = accent
                    )
                )
            }
        }

        // Skills List (Dynamic Brain SKILLS_CATALOG + Local Harness Skills)
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Dynamic C++ Brain SKILLS_CATALOG Card
            item {
                Surface(
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("brain_remote_skills_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PROOT / BRAIN SKILLS (SKILLS_CATALOG)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CyberCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        skillsCatalog.isLoading -> "Querying UDS LIST_SKILLS..."
                                        skillsCatalog.totalCount > 0 ->
                                            "${skillsCatalog.installedCount}/${skillsCatalog.totalCount} installed • ${skillsCatalog.installDir.ifBlank { skillsCatalog.repo }}"
                                        !skillsCatalog.error.isNullOrBlank() ->
                                            "Brain UDS offline — start C++ Brain to query installed Proot skills"
                                        else -> "Tap Refresh to query LIST_SKILLS dynamically"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { onRefreshRemoteCatalog(if (remoteFilterBlenderOnly) "blender" else null) }) {
                                Text("Sync", color = CyberCyan)
                            }
                        }
                    }
                }
            }

            if (filteredRemoteSkills.isNotEmpty()) {
                items(filteredRemoteSkills, key = { "remote_${it.name}_${it.triggerCommand}" }) { remote ->
                    val statusColor = if (remote.installed) accent else CyberWarning
                    Surface(
                        color = CyberSurfaceCard,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = remote.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = statusColor.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f))
                                    ) {
                                        Text(
                                            text = if (remote.installed) "INSTALLED" else "AVAILABLE (RUN SETUP WIZARD)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = statusColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (remote.triggerCommand.isNotBlank()) {
                                        Text(
                                            text = remote.triggerCommand,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CyberCyan
                                        )
                                    }
                                    Text(
                                        text = "${remote.scriptCount} scripts",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (remote.description.isNotBlank()) {
                                    Text(
                                        text = remote.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { onRunRemoteSkill(remote) },
                                colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = OledBlack),
                                modifier = Modifier.testTag("run_remote_skill_${remote.name}")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Trigger skill", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Run", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            if (filteredSkills.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No matching local skills found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            items(filteredSkills, key = { it.id }) { skill ->
                Surface(
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        width = if (skill.isEnabled) 1.2.dp else 1.dp,
                        color = if (skill.isEnabled) accent.copy(alpha = 0.72f) else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("skill_card_${skill.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = skill.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (skill.isEnabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = OledBlack,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = skill.triggerCommand,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyberCyan,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = skill.category.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (skill.isEnabled) accent else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Text(
                                text = skill.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Switch(
                                checked = skill.isEnabled,
                                onCheckedChange = { checked -> onToggleSkill(skill, checked) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = OledBlack,
                                    checkedTrackColor = accent,
                                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    uncheckedTrackColor = CyberSurfaceElevated,
                                    uncheckedBorderColor = MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier.testTag("skill_switch_${skill.id}")
                            )
                            Text(
                                text = if (skill.isEnabled) "ON" else "OFF",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (skill.isEnabled) accent else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = CyberSurfaceCard,
            title = { Text("Register Agent Skill") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Skill Name") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
                    )
                    OutlinedTextField(
                        value = newCategory,
                        onValueChange = { newCategory = it },
                        label = { Text("Category") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
                    )
                    OutlinedTextField(
                        value = newTrigger,
                        onValueChange = { newTrigger = it },
                        label = { Text("Trigger Command (e.g. /scan)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
                    )
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { newDesc = it },
                        label = { Text("Description") },
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onAddSkill(newName, newCategory, newDesc, newTrigger)
                        newName = ""
                        newDesc = ""
                        showAddDialog = false
                    }
                ) {
                    Text("Add Skill", color = accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
