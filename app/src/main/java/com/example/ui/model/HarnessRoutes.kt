package com.example.ui.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.ui.graphics.vector.ImageVector

enum class HarnessTab(
    val id: String,
    val label: String,
    val shortLabel: String,
    val icon: ImageVector,
    val defaultInnerRing: Boolean
) {
    CHAT("Chat", "AI Chat", "CHAT", Icons.AutoMirrored.Rounded.Chat, true),
    AGENT("Agent", "Agent / Workspace", "AGENT", Icons.Rounded.AutoAwesome, true),
    VOICE("Voice", "Voice Mode", "VOICE", Icons.Rounded.GraphicEq, true),
    AVATAR("Avatar", "Avatar Mode", "AVATAR", Icons.Rounded.Face, true),
    PROJECTS("Projects", "Projects & Git", "PROJECTS", Icons.Rounded.Code, true),
    TERMINAL("Terminal", "Proot Terminal", "TERMINAL", Icons.Rounded.Terminal, true),
    PLUGINS("Plugins", "Lua Plugins", "PLUGINS", Icons.Rounded.Extension, true),
    SKILLS("Skills", "Agent Skills", "SKILLS", Icons.Rounded.AutoFixHigh, true),
    MODELS("Models", "Models", "MODELS", Icons.Rounded.Memory, false),
    GOTCHA("Gotcha", "Gotcha List", "GOTCHA", Icons.Rounded.BugReport, false),
    RAG("RAG", "Knowledge Base", "RAG", Icons.AutoMirrored.Rounded.MenuBook, false),
    BOTS("Bots", "Bots / Agents", "BOTS", Icons.Rounded.Psychology, false),
    DYNAMIC_TABS("DynamicTabs", "Dynamic Tabs", "DYNAMIC", Icons.Rounded.DashboardCustomize, false),
    SETTINGS("Settings", "Settings", "SETTINGS", Icons.Rounded.Settings, false);

    companion object {
        fun fromId(id: String): HarnessTab? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

sealed interface AppScreen {
    data object Splash : AppScreen
    data object SetupWizard : AppScreen
    data object Dashboard : AppScreen
    data class TabScreen(val tab: HarnessTab) : AppScreen
}
