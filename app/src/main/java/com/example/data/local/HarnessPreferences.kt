package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lilithDataStore: DataStore<Preferences> by preferencesDataStore(name = "lilith_os_prefs")

data class HarnessSettingsState(
    val setupCompleted: Boolean = false,
    val prootDistro: String = "Kali Linux (aarch64)",
    val modelsDirUri: String = "/storage/emulated/0/Download/Ai offline models",
    val avatarsDirUri: String = "/storage/emulated/0/Download/vrm models",
    val extensionsDirUri: String = "Internal/LilithOS/extensions",
    val accentHue: Float = 110f,
    val accentSaturation: Float = 0.92f,
    val accentValue: Float = 1.0f,
    val hapticsEnabled: Boolean = true,
    val startupTab: String = "Dashboard",
    val appLanguage: String = "English (US)",
    val keepAwakeEnabled: Boolean = true,
    val keepAwakeSwarm: Boolean = true,
    val keepAwakeSandbox: Boolean = true,
    val keepAwakeProot: Boolean = true,
    val keepAwakeRag: Boolean = false,
    val screenOnVoiceAvatar: Boolean = true,
    val githubRepoUrl: String = "",
    val githubBranch: String = "main",
    val githubAutoPull: Boolean = false,
    val githubAutoCommit: Boolean = true,
    val aiFailoverEnabled: Boolean = true,
    val swarmDefaultBots: Int = 3,
    val hiddenDashboardNodesCsv: String = "",
    val outerRingNodesCsv: String = "Gotcha,RAG,Bots,DynamicTabs,Settings,Models",
    val activeScratchpad: String = "Brain Shared Scratchpad:\n• Proot Kali sandbox verified (no-net)\n• REA & Craft Anything Lua bridges ready\n• Watchdog heartbeat nominal",
    val udsBridgeEnabled: Boolean = true,
    val udsSocketName: String = "lilith_brain_uds",
    val swarmMode: String = "Hybrid",
    val soulBanterEnabled: Boolean = false,
    val allowDeviceActions: Boolean = false,
    val activeProjectId: String = "lilith_core",
    val soulPreset: String = "velvet-vixen",
    val witMode: String = "Dark Humor",
    val avatarVoiceId: String = "female",
    val lilithNsfwEnabled: Boolean = false,
    val selectedAvatarPath: String = "",
    val avatarLoadPending: Boolean = false,
    val autoLaunchBrainOnStartup: Boolean = true,
    val githubOAuthClientId: String = ""
)

class HarnessPreferences(private val context: Context) {
    private object Keys {
        val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
        val PROOT_DISTRO = stringPreferencesKey("proot_distro")
        val MODELS_DIR = stringPreferencesKey("models_dir")
        val AVATARS_DIR = stringPreferencesKey("avatars_dir")
        val EXTENSIONS_DIR = stringPreferencesKey("extensions_dir")
        val ACCENT_HUE = floatPreferencesKey("accent_hue")
        val ACCENT_SAT = floatPreferencesKey("accent_sat")
        val ACCENT_VAL = floatPreferencesKey("accent_val")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val STARTUP_TAB = stringPreferencesKey("startup_tab")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val KEEP_AWAKE = booleanPreferencesKey("keep_awake")
        val KEEP_AWAKE_SWARM = booleanPreferencesKey("keep_awake_swarm")
        val KEEP_AWAKE_SANDBOX = booleanPreferencesKey("keep_awake_sandbox")
        val KEEP_AWAKE_PROOT = booleanPreferencesKey("keep_awake_proot")
        val KEEP_AWAKE_RAG = booleanPreferencesKey("keep_awake_rag")
        val SCREEN_ON_VOICE_AVATAR = booleanPreferencesKey("screen_on_voice_avatar")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val GITHUB_BRANCH = stringPreferencesKey("github_branch")
        val GITHUB_AUTO_PULL = booleanPreferencesKey("github_auto_pull")
        val GITHUB_AUTO_COMMIT = booleanPreferencesKey("github_auto_commit")
        val AI_FAILOVER = booleanPreferencesKey("ai_failover")
        val SWARM_BOTS = intPreferencesKey("swarm_bots")
        val HIDDEN_NODES = stringPreferencesKey("hidden_nodes")
        val OUTER_RING_NODES = stringPreferencesKey("outer_ring_nodes")
        val SCRATCHPAD = stringPreferencesKey("active_scratchpad")
        val UDS_BRIDGE_ENABLED = booleanPreferencesKey("uds_bridge_enabled")
        val UDS_SOCKET_NAME = stringPreferencesKey("uds_socket_name")
        val SWARM_MODE = stringPreferencesKey("swarm_mode")
        val SOUL_BANTER = booleanPreferencesKey("soul_banter")
        val ALLOW_DEVICE_ACTIONS = booleanPreferencesKey("allow_device_actions")
        val ACTIVE_PROJECT_ID = stringPreferencesKey("active_project_id")
        val SOUL_PRESET = stringPreferencesKey("soul_preset")
        val WIT_MODE = stringPreferencesKey("wit_mode")
        val AVATAR_VOICE_ID = stringPreferencesKey("avatar_voice_id")
        val LILITH_NSFW = booleanPreferencesKey("lilith_nsfw")
        val SELECTED_AVATAR_PATH = stringPreferencesKey("selected_avatar_path")
        val AVATAR_LOAD_PENDING = booleanPreferencesKey("avatar_load_pending")
        val AUTO_LAUNCH_BRAIN = booleanPreferencesKey("auto_launch_brain")
        val GITHUB_OAUTH_CLIENT_ID = stringPreferencesKey("github_oauth_client_id")
    }

    val settingsFlow: Flow<HarnessSettingsState> = context.lilithDataStore.data.map { prefs ->
        HarnessSettingsState(
            setupCompleted = prefs[Keys.SETUP_COMPLETED] ?: false,
            prootDistro = prefs[Keys.PROOT_DISTRO] ?: "Kali Linux (aarch64)",
            modelsDirUri = prefs[Keys.MODELS_DIR] ?: "/storage/emulated/0/Download/Ai offline models",
            avatarsDirUri = prefs[Keys.AVATARS_DIR] ?: "/storage/emulated/0/Download/vrm models",
            extensionsDirUri = prefs[Keys.EXTENSIONS_DIR] ?: "Internal/LilithOS/extensions",
            accentHue = prefs[Keys.ACCENT_HUE] ?: 110f,
            accentSaturation = prefs[Keys.ACCENT_SAT] ?: 0.92f,
            accentValue = prefs[Keys.ACCENT_VAL] ?: 1.0f,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            startupTab = prefs[Keys.STARTUP_TAB] ?: "Dashboard",
            appLanguage = prefs[Keys.APP_LANGUAGE] ?: "English (US)",
            keepAwakeEnabled = prefs[Keys.KEEP_AWAKE] ?: true,
            keepAwakeSwarm = prefs[Keys.KEEP_AWAKE_SWARM] ?: true,
            keepAwakeSandbox = prefs[Keys.KEEP_AWAKE_SANDBOX] ?: true,
            keepAwakeProot = prefs[Keys.KEEP_AWAKE_PROOT] ?: true,
            keepAwakeRag = prefs[Keys.KEEP_AWAKE_RAG] ?: false,
            screenOnVoiceAvatar = prefs[Keys.SCREEN_ON_VOICE_AVATAR] ?: true,
            githubRepoUrl = prefs[Keys.GITHUB_REPO] ?: "",
            githubBranch = prefs[Keys.GITHUB_BRANCH] ?: "main",
            githubAutoPull = prefs[Keys.GITHUB_AUTO_PULL] ?: false,
            githubAutoCommit = prefs[Keys.GITHUB_AUTO_COMMIT] ?: true,
            aiFailoverEnabled = prefs[Keys.AI_FAILOVER] ?: true,
            swarmDefaultBots = prefs[Keys.SWARM_BOTS] ?: 3,
            hiddenDashboardNodesCsv = prefs[Keys.HIDDEN_NODES] ?: "",
            outerRingNodesCsv = prefs[Keys.OUTER_RING_NODES] ?: "Gotcha,RAG,Bots,DynamicTabs,Settings,Models",
            activeScratchpad = prefs[Keys.SCRATCHPAD]
                ?: "Brain Shared Scratchpad:\n• Proot Kali sandbox verified (no-net)\n• REA & Craft Anything Lua bridges ready\n• Watchdog heartbeat nominal",
            udsBridgeEnabled = prefs[Keys.UDS_BRIDGE_ENABLED] ?: true,
            udsSocketName = prefs[Keys.UDS_SOCKET_NAME] ?: "lilith_brain_uds",
            swarmMode = prefs[Keys.SWARM_MODE] ?: "Hybrid",
            soulBanterEnabled = prefs[Keys.SOUL_BANTER] ?: false,
            allowDeviceActions = prefs[Keys.ALLOW_DEVICE_ACTIONS] ?: false,
            activeProjectId = prefs[Keys.ACTIVE_PROJECT_ID] ?: "lilith_core",
            soulPreset = prefs[Keys.SOUL_PRESET] ?: "velvet-vixen",
            witMode = prefs[Keys.WIT_MODE] ?: "Dark Humor",
            avatarVoiceId = prefs[Keys.AVATAR_VOICE_ID] ?: "female",
            lilithNsfwEnabled = prefs[Keys.LILITH_NSFW] ?: false,
            selectedAvatarPath = prefs[Keys.SELECTED_AVATAR_PATH] ?: "",
            avatarLoadPending = prefs[Keys.AVATAR_LOAD_PENDING] ?: false,
            autoLaunchBrainOnStartup = prefs[Keys.AUTO_LAUNCH_BRAIN] ?: true,
            githubOAuthClientId = prefs[Keys.GITHUB_OAUTH_CLIENT_ID] ?: ""
        )
    }

    suspend fun update(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.lilithDataStore.edit(block)
    }

    suspend fun setSetupCompleted(completed: Boolean) = update { it[Keys.SETUP_COMPLETED] = completed }
    suspend fun setProotDistro(distro: String) = update { it[Keys.PROOT_DISTRO] = distro }
    suspend fun setModelsDir(uri: String) = update { it[Keys.MODELS_DIR] = uri }
    suspend fun setAvatarsDir(uri: String) = update { it[Keys.AVATARS_DIR] = uri }
    suspend fun setExtensionsDir(uri: String) = update { it[Keys.EXTENSIONS_DIR] = uri }
    suspend fun setAccentHsv(h: Float, s: Float, v: Float) = update {
        it[Keys.ACCENT_HUE] = h
        it[Keys.ACCENT_SAT] = s
        it[Keys.ACCENT_VAL] = v
    }
    suspend fun setHapticsEnabled(enabled: Boolean) = update { it[Keys.HAPTICS_ENABLED] = enabled }
    suspend fun setStartupTab(tab: String) = update { it[Keys.STARTUP_TAB] = tab }
    suspend fun setAppLanguage(lang: String) = update { it[Keys.APP_LANGUAGE] = lang }
    suspend fun setKeepAwake(enabled: Boolean) = update { it[Keys.KEEP_AWAKE] = enabled }
    suspend fun setKeepAwakeTask(task: String, enabled: Boolean) = update {
        when (task) {
            "swarm" -> it[Keys.KEEP_AWAKE_SWARM] = enabled
            "sandbox" -> it[Keys.KEEP_AWAKE_SANDBOX] = enabled
            "proot" -> it[Keys.KEEP_AWAKE_PROOT] = enabled
            "rag" -> it[Keys.KEEP_AWAKE_RAG] = enabled
        }
    }
    suspend fun setScreenOnVoiceAvatar(enabled: Boolean) = update { it[Keys.SCREEN_ON_VOICE_AVATAR] = enabled }
    suspend fun setGitHubConfig(repo: String, branch: String, autoPull: Boolean, autoCommit: Boolean) = update {
        it[Keys.GITHUB_REPO] = repo
        it[Keys.GITHUB_BRANCH] = branch
        it[Keys.GITHUB_AUTO_PULL] = autoPull
        it[Keys.GITHUB_AUTO_COMMIT] = autoCommit
    }
    suspend fun setAiFailover(enabled: Boolean) = update { it[Keys.AI_FAILOVER] = enabled }
    suspend fun setSwarmBots(count: Int) = update { it[Keys.SWARM_BOTS] = count }
    suspend fun setHiddenNodes(csv: String) = update { it[Keys.HIDDEN_NODES] = csv }
    suspend fun setOuterRingNodes(csv: String) = update { it[Keys.OUTER_RING_NODES] = csv }
    suspend fun setScratchpad(text: String) = update { it[Keys.SCRATCHPAD] = text }
    suspend fun setBrainBridgeConfig(enabled: Boolean, socketName: String) = update {
        it[Keys.UDS_BRIDGE_ENABLED] = enabled
        it[Keys.UDS_SOCKET_NAME] = socketName.trim().ifBlank { "lilith_brain_uds" }
    }
    suspend fun setSwarmMode(mode: String) = update { it[Keys.SWARM_MODE] = mode }
    suspend fun setSoulBanter(enabled: Boolean) = update { it[Keys.SOUL_BANTER] = enabled }
    suspend fun setAllowDeviceActions(enabled: Boolean) = update { it[Keys.ALLOW_DEVICE_ACTIONS] = enabled }
    suspend fun setActiveProjectId(projectId: String) = update { it[Keys.ACTIVE_PROJECT_ID] = projectId }
    suspend fun setSoulPreset(preset: String) = update { it[Keys.SOUL_PRESET] = preset }
    suspend fun setWitMode(witMode: String) = update { it[Keys.WIT_MODE] = witMode }
    suspend fun setAvatarVoiceId(voiceId: String) = update { it[Keys.AVATAR_VOICE_ID] = voiceId }
    suspend fun setLilithNsfwEnabled(enabled: Boolean) = update { it[Keys.LILITH_NSFW] = enabled }
    suspend fun setSelectedAvatarPath(path: String) = update { it[Keys.SELECTED_AVATAR_PATH] = path }
    suspend fun setAvatarLoadPending(pending: Boolean) = update { it[Keys.AVATAR_LOAD_PENDING] = pending }
    suspend fun setAutoLaunchBrainOnStartup(enabled: Boolean) = update { it[Keys.AUTO_LAUNCH_BRAIN] = enabled }
    suspend fun setGitHubOAuthClientId(clientId: String) = update {
        it[Keys.GITHUB_OAUTH_CLIENT_ID] = clientId.trim()
    }
}
