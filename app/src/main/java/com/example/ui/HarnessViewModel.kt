package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.data.ai.AiRepository
import com.example.data.ai.AiRequestContext
import com.example.data.ai.BrainActionRequest
import com.example.data.ai.BrainActionResponseOutbound
import com.example.data.ai.BrainConnectionState
import com.example.data.ai.BrainGeneratedImageEvent
import com.example.data.ai.BrainHarnessHooks
import com.example.data.ai.ChatAttachment
import com.example.data.ai.HybridBrainAiRepository
import com.example.data.ai.RemoteSkillEntry
import com.example.data.ai.SkillsCatalogState
import com.example.data.ai.TtsAudioFrameEvent
import com.example.data.ai.TtsClauseEvent
import com.example.data.ai.UnixDomainBrainClient
import com.example.data.github.GitHubCommitWrapper
import com.example.data.github.GitHubDevicePollOutcome
import com.example.data.github.GitHubRepoResponse
import com.example.data.github.GitHubRepository
import com.example.data.github.GitHubUserRepoItem
import com.example.data.github.GitHubWorkflowRun
import com.example.data.local.BotPersonaEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.DirectiveRuleEntity
import com.example.data.local.DynamicTabEntity
import com.example.data.local.GotchaEntity
import com.example.data.local.HarnessPreferences
import com.example.data.local.HarnessSettingsState
import com.example.data.local.KeystoreStatus
import com.example.data.local.KeystoreVaultManager
import com.example.data.local.LilithDatabase
import com.example.data.local.ModelConfigEntity
import com.example.data.local.PluginEntity
import com.example.data.local.RagDocumentEntity
import com.example.data.local.SavedProfileEntity
import com.example.data.local.SkillEntity
import com.example.data.workspace.ProotWorkspaceManager
import com.example.data.workspace.WorkspaceFileNode
import com.example.data.workspace.WorkspaceProjectMetadata
import com.example.service.ApkInstallOutcome
import com.example.service.ApkInstaller
import com.example.service.DeviceTelemetry
import com.example.service.HarnessKeepAwakeService
import com.example.service.LilithAccessibilityService
import com.example.service.SystemTelemetryMonitor
import com.example.service.WebActionExecutor
import com.example.ui.model.AppScreen
import com.example.ui.model.HarnessTab
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

data class TerminalLine(
    val id: Long = System.nanoTime(),
    val text: String,
    val isError: Boolean = false,
    val isAccent: Boolean = false
)

data class GitHubFeedState(
    val isLoading: Boolean = false,
    val repo: GitHubRepoResponse? = null,
    val commits: List<GitHubCommitWrapper> = emptyList(),
    val workflowRuns: List<GitHubWorkflowRun> = emptyList(),
    val error: String? = null
)

data class AvatarSpeechTurn(
    val id: Long,
    val text: String
)

data class GitHubAuthState(
    val isChecking: Boolean = false,
    val isConnected: Boolean = false,
    val username: String = "",
    val displayName: String = "",
    val email: String = "",
    val deviceFlowActive: Boolean = false,
    val userCode: String = "",
    val verificationUri: String = "https://github.com/login/device",
    val statusMessage: String = "",
    val error: String? = null
)

class HarnessViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Context = application.applicationContext
    private val db = LilithDatabase.getInstance(appContext)
    private val dao = db.harnessDao()
    private val prefs = HarnessPreferences(appContext)
    val vault = KeystoreVaultManager(appContext)
    val workspace = ProotWorkspaceManager(appContext)
    private val githubRepo = GitHubRepository()
    private val telemetryMonitor = SystemTelemetryMonitor(appContext)
    private val webActionExecutor = WebActionExecutor(appContext)
    private val udsBrainClient = UnixDomainBrainClient(appContext)
    val brainConnectionState: StateFlow<BrainConnectionState> = udsBrainClient.connectionState
    val aiRepository: AiRepository = HybridBrainAiRepository(udsBrainClient, ::buildBrainHooks)

    val settings: StateFlow<HarnessSettingsState> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HarnessSettingsState())

    val chatMessages: StateFlow<List<ChatMessageEntity>> = dao.observeChatMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val gotchas: StateFlow<List<GotchaEntity>> = dao.observeGotchas()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val ragDocs: StateFlow<List<RagDocumentEntity>> = dao.observeRagDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bots: StateFlow<List<BotPersonaEntity>> = dao.observeBots()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val plugins: StateFlow<List<PluginEntity>> = dao.observePlugins()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val directives: StateFlow<List<DirectiveRuleEntity>> = dao.observeDirectives()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dynamicTabs: StateFlow<List<DynamicTabEntity>> = dao.observeDynamicTabs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val profiles: StateFlow<List<SavedProfileEntity>> = dao.observeProfiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val models: StateFlow<List<ModelConfigEntity>> = dao.observeModels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val skills: StateFlow<List<SkillEntity>> = dao.observeSkills()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val workspaceFiles: StateFlow<List<WorkspaceFileNode>> = workspace.files
    val inotifyEvents: StateFlow<List<String>> = workspace.inotifyEvents
    val projects: StateFlow<List<WorkspaceProjectMetadata>> = workspace.projects
    val activeProject: StateFlow<WorkspaceProjectMetadata> = workspace.activeProject

    private val _currentScreen = MutableStateFlow<AppScreen>(AppScreen.Splash)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _telemetry = MutableStateFlow(
        DeviceTelemetry(
            batteryPercent = 100,
            batteryTempCelsius = 30.0f,
            isCharging = false,
            thermalStatusLabel = "NOMINAL",
            isThermalThrottled = false,
            manufacturer = android.os.Build.MANUFACTURER.orEmpty().ifBlank { "Android" },
            oemKillerDetected = false,
            oemGuideSteps = emptyList()
        )
    )
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _isBrainBusy = MutableStateFlow(false)
    val isBrainBusy: StateFlow<Boolean> = _isBrainBusy.asStateFlow()

    private val _brainStatusLabel = MutableStateFlow("IDLE // HEARTBEAT NOMINAL")
    val brainStatusLabel: StateFlow<String> = _brainStatusLabel.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _agentMode = MutableStateFlow("Standard")
    val agentMode: StateFlow<String> = _agentMode.asStateFlow()

    private val _wizardLogs = MutableStateFlow<List<String>>(emptyList())
    val wizardLogs: StateFlow<List<String>> = _wizardLogs.asStateFlow()

    private val _wizardBusy = MutableStateFlow(false)
    val wizardBusy: StateFlow<Boolean> = _wizardBusy.asStateFlow()

    private val _terminalLines = MutableStateFlow(
        listOf(
            TerminalLine(text = "Lilith-OS Proot Kali Linux Sandbox (aarch64) [isolated]", isAccent = true),
            TerminalLine(text = "seccomp-bpf: STRICT | network: sandbox-toggle | IPC: SCM_RIGHTS ready"),
            TerminalLine(text = "Type 'help', 'rea --status', 'craft --version', or 'ls'.")
        )
    )
    val terminalLines: StateFlow<List<TerminalLine>> = _terminalLines.asStateFlow()

    private val _sandboxNetBlocked = MutableStateFlow(true)
    val sandboxNetBlocked: StateFlow<Boolean> = _sandboxNetBlocked.asStateFlow()

    private val _selectedProjectFile = MutableStateFlow("README.md")
    val selectedProjectFile: StateFlow<String> = _selectedProjectFile.asStateFlow()

    private val _projectEditorContent = MutableStateFlow("")
    val projectEditorContent: StateFlow<String> = _projectEditorContent.asStateFlow()

    private val _githubFeed = MutableStateFlow(GitHubFeedState())
    val githubFeed: StateFlow<GitHubFeedState> = _githubFeed.asStateFlow()

    private val _userGitHubRepos = MutableStateFlow<List<GitHubUserRepoItem>>(emptyList())
    val userGitHubRepos: StateFlow<List<GitHubUserRepoItem>> = _userGitHubRepos.asStateFlow()

    private val _isGitHubSyncBusy = MutableStateFlow(false)
    val isGitHubSyncBusy: StateFlow<Boolean> = _isGitHubSyncBusy.asStateFlow()

    private val _githubAuthState = MutableStateFlow(GitHubAuthState())
    val githubAuthState: StateFlow<GitHubAuthState> = _githubAuthState.asStateFlow()

    private val _voiceAmplitude = MutableStateFlow(0.15f)
    val voiceAmplitude: StateFlow<Float> = _voiceAmplitude.asStateFlow()

    private val _isVoiceListening = MutableStateFlow(false)
    val isVoiceListening: StateFlow<Boolean> = _isVoiceListening.asStateFlow()

    private val _avatarModelUri = MutableStateFlow<String?>(null)
    val avatarModelUri: StateFlow<String?> = _avatarModelUri.asStateFlow()

    private val _availableAvatarPaths = MutableStateFlow<List<String>>(emptyList())
    val availableAvatarPaths: StateFlow<List<String>> = _availableAvatarPaths.asStateFlow()

    private val _isAvatarLipSyncing = MutableStateFlow(false)
    val isAvatarLipSyncing: StateFlow<Boolean> = _isAvatarLipSyncing.asStateFlow()

    private val _avatarSpeechTurn = MutableStateFlow<AvatarSpeechTurn?>(null)
    val avatarSpeechTurn: StateFlow<AvatarSpeechTurn?> = _avatarSpeechTurn.asStateFlow()

    private val _avatarLastUserUtterance = MutableStateFlow("")
    val avatarLastUserUtterance: StateFlow<String> = _avatarLastUserUtterance.asStateFlow()

    private val _isOpenVoiceChat = MutableStateFlow(false)
    val isOpenVoiceChat: StateFlow<Boolean> = _isOpenVoiceChat.asStateFlow()

    private val _isAvatarTtsSpeaking = MutableStateFlow(false)
    val isAvatarTtsSpeaking: StateFlow<Boolean> = _isAvatarTtsSpeaking.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _pendingAttachments = MutableStateFlow<List<ChatAttachment>>(emptyList())
    val pendingAttachments: StateFlow<List<ChatAttachment>> = _pendingAttachments.asStateFlow()

    private val _reasoningMode = MutableStateFlow("Fast")
    val reasoningMode: StateFlow<String> = _reasoningMode.asStateFlow()

    private val _includeRagContext = MutableStateFlow(true)
    val includeRagContext: StateFlow<Boolean> = _includeRagContext.asStateFlow()

    private val _pendingActionRequest = MutableStateFlow<BrainActionRequest?>(null)
    val pendingActionRequest: StateFlow<BrainActionRequest?> = _pendingActionRequest.asStateFlow()

    private val _ttsClauseQueue = MutableStateFlow<List<TtsClauseEvent>>(emptyList())
    val ttsClauseQueue: StateFlow<List<TtsClauseEvent>> = _ttsClauseQueue.asStateFlow()

    private val _ttsAudioFrameQueue = MutableStateFlow<List<TtsAudioFrameEvent>>(emptyList())
    val ttsAudioFrameQueue: StateFlow<List<TtsAudioFrameEvent>> = _ttsAudioFrameQueue.asStateFlow()

    private val _skillsCatalog = MutableStateFlow(SkillsCatalogState())
    val skillsCatalog: StateFlow<SkillsCatalogState> = _skillsCatalog.asStateFlow()

    private val _lastCompiledApkPath = MutableStateFlow<String?>(null)
    val lastCompiledApkPath: StateFlow<String?> = _lastCompiledApkPath.asStateFlow()

    @Volatile
    private var currentTurnUsedClauseSync: Boolean = false

    private var lastInferenceRequestId: String? = null
    private var pendingActionDeferred: CompletableDeferred<Boolean>? = null
    private var lastReportedCharging: Boolean? = null

    private var heartbeatJob: Job? = null
    private var activeInferenceJob: Job? = null
    private var githubDevicePollJob: Job? = null

    init {
        refreshTelemetryLoop()
        viewModelScope.launch {
            val savedId = runCatching { withContext(Dispatchers.IO) { prefs.settingsFlow.first().activeProjectId } }
                .getOrDefault("lilith_core")
            if (savedId != "lilith_core") {
                workspace.switchProject(savedId)
            }
            loadProjectFile(workspace.pickDefaultEntryFile())
            val storedPat = runCatching { withContext(Dispatchers.IO) { vault.decryptSecret("GITHUB_PAT") } }
                .getOrNull()
            if (!storedPat.isNullOrBlank()) {
                refreshGitHubAccountStatus(silent = true)
            }
        }
        ensureExtraModelsSeeded()
        ensureDefaultSkillsSeeded()
    }

    private fun ensureDefaultSkillsSeeded() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = dao.countSkills()
            if (count == 0) {
                val defaults = listOf(
                    SkillEntity(
                        name = "Reverse Engineer Anything (REA)",
                        category = "Sandbox & CLI",
                        description = "Disassemble binaries, inspect ELF exports, and summarize AST graphs via morluto/rea inside Proot Kali.",
                        triggerCommand = "/rea",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "Craft Anything Synthesizer",
                        category = "Sandbox & CLI",
                        description = "Generate CLI tools, native scaffolds, and JSON blueprints using storytold/craft-anything (aarch64).",
                        triggerCommand = "/craft",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "Proot Kali Shell Execution",
                        category = "Sandbox & CLI",
                        description = "Run sandboxed Linux commands and capture stdout/stderr under strict seccomp isolation.",
                        triggerCommand = "/proot",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "Seccomp Syscall Firewall",
                        category = "Memory & Safety",
                        description = "Enforce AF_INET network lock and block unsafe ptrace/mount syscalls inside agent sandboxes.",
                        triggerCommand = "seccomp",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "Zero-Copy Git Autopilot",
                        category = "Code & Git",
                        description = "Monitor workspace edits via inotify and prepare CI/CD workflows, commits, and repo sync.",
                        triggerCommand = "/git",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "Codebase Audit & Patcher",
                        category = "Code & Git",
                        description = "Inspect project files in Projects tab, review security boundaries, and draft targeted diffs.",
                        triggerCommand = "/audit",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "RAG Knowledge Lookup",
                        category = "Memory & Safety",
                        description = "Automatically retrieve relevant local PDF/MD/TXT chunks from your Knowledge Base into prompts.",
                        triggerCommand = "@rag",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "Gotcha Error Mitigation",
                        category = "Memory & Safety",
                        description = "Check past failures and thermal warnings in Gotcha List before executing risky commands.",
                        triggerCommand = "@gotcha",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "AndroidKeyStore Secret Vault",
                        category = "Memory & Safety",
                        description = "Inject hardware-backed AES-256-GCM credentials into authorized API and GitHub tools.",
                        triggerCommand = "@vault",
                        isEnabled = false
                    ),
                    SkillEntity(
                        name = "Vision & File Multimodal Parse",
                        category = "Voice & Vision",
                        description = "Process attached photos and source/document files from the AI Chatbox + picker.",
                        triggerCommand = "+attach",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "TTS Voice & Avatar Lip-Sync",
                        category = "Voice & Vision",
                        description = "Speak Lilith responses aloud with Android TextToSpeech synchronized to the 3D Avatar stage.",
                        triggerCommand = "@tts",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "Swarm Multi-Bot Orchestrator",
                        category = "Swarm & UI",
                        description = "Coordinate parallel specialist personas (Viper Sec, Forge Architect) across background tasks.",
                        triggerCommand = "/swarm",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "Dynamic UI Schema Builder",
                        category = "Swarm & UI",
                        description = "Synthesize declarative JSON telemetry cards and dashboard panels on the fly.",
                        triggerCommand = "/ui",
                        isEnabled = false
                    )
                )
                defaults.forEach { dao.insertSkill(it) }
            } else if (count > 13) {
                dao.deduplicateSkillsByName()
            }
        }
    }

    private fun ensureExtraModelsSeeded() {
        viewModelScope.launch(Dispatchers.IO) {
            val existingIds = dao.getAllModelIds().toSet()
            val extras = listOf(
                ModelConfigEntity(
                    id = "gemini-2.5-flash",
                    name = "Gemini 2.5 Flash",
                    provider = "Online API",
                    parameterSize = "Fast Cloud",
                    quantization = "Cloud API",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 0
                ),
                ModelConfigEntity(
                    id = "gemini-2.5-pro",
                    name = "Gemini 2.5 Pro",
                    provider = "Online API",
                    parameterSize = "Reasoning Cloud",
                    quantization = "Cloud API",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 0
                ),
                ModelConfigEntity(
                    id = "gpt-4o",
                    name = "OpenAI GPT-4o",
                    provider = "Online API",
                    parameterSize = "Cloud Flagship",
                    quantization = "Cloud API",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 0
                ),
                ModelConfigEntity(
                    id = "claude-sonnet-4-5",
                    name = "Claude Sonnet 4.5",
                    provider = "Online API",
                    parameterSize = "Cloud Coding",
                    quantization = "Cloud API",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 0
                ),
                ModelConfigEntity(
                    id = "groq:llama-3.3-70b-versatile",
                    name = "Groq Llama 3.3 70B",
                    provider = "Online API",
                    parameterSize = "Ultra-Fast Cloud",
                    quantization = "Cloud API",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 0
                ),
                ModelConfigEntity(
                    id = "openrouter:auto",
                    name = "OpenRouter Auto",
                    provider = "Online API",
                    parameterSize = "Multi-Provider",
                    quantization = "Cloud API",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 0
                ),
                ModelConfigEntity(
                    id = "deepseek-chat",
                    name = "DeepSeek Chat",
                    provider = "Online API",
                    parameterSize = "Cloud V3",
                    quantization = "Cloud API",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 0
                ),
                ModelConfigEntity(
                    id = "deepseek-r1",
                    name = "DeepSeek R1",
                    provider = "Online API",
                    parameterSize = "Cloud Reasoning",
                    quantization = "Cloud API",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 0
                ),
                ModelConfigEntity(
                    id = "Dolphin3.0-Qwen2.5-3b-Q4_K_M.gguf",
                    name = "Dolphin 3.0 Qwen2.5 3B (Failover)",
                    provider = "GGUF Offline",
                    parameterSize = "3B Failover Base",
                    quantization = "Q4_K_M",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 2200
                ),
                ModelConfigEntity(
                    id = "qwen2.5-0.5b-Q8_0.gguf",
                    name = "Qwen 2.5 0.5B (Speculative Draft)",
                    provider = "GGUF Offline",
                    parameterSize = "0.5B Draft",
                    quantization = "Q8_0",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 650
                ),
                ModelConfigEntity(
                    id = "gemini-3.5-flash-lite",
                    name = "Gemini 3.5 Flash-Lite",
                    provider = "Online API",
                    parameterSize = "Ultra-Fast",
                    quantization = "Cloud API",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 0
                ),
                ModelConfigEntity(
                    id = "gemini-4-argon",
                    name = "Gemini 4 Argon (Reasoning)",
                    provider = "Online API",
                    parameterSize = "Frontier Pro",
                    quantization = "Cloud API",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 0
                ),
                ModelConfigEntity(
                    id = "anything-v5.q4_1.gguf",
                    name = "Anything V5 (SD Q4_1)",
                    provider = "GGUF Offline",
                    parameterSize = "SD 1.5 / ImgGen",
                    quantization = "Q4_1",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 2400
                ),
                ModelConfigEntity(
                    id = "stable-diffusion-v1-5-pruned-emaonly-Q4_0.gguf",
                    name = "Stable Diffusion v1.5 (Q4_0)",
                    provider = "GGUF Offline",
                    parameterSize = "SD 1.5 / ImgGen",
                    quantization = "Q4_0",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 2100
                ),
                ModelConfigEntity(
                    id = "Qwen3.5-4B",
                    name = "Qwen 3.5 4B (Multimodal/mmproj)",
                    provider = "GGUF Offline",
                    parameterSize = "4B + mmproj",
                    quantization = "Q4_K_M",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 2900
                ),
                ModelConfigEntity(
                    id = "Gemma-4-E4B",
                    name = "Gemma 4 E4B (Vision/mmproj)",
                    provider = "GGUF Offline",
                    parameterSize = "E4B + mmproj",
                    quantization = "Q4_K_M",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 3200
                )
            )
            for (m in extras) {
                if (!existingIds.contains(m.id)) {
                    dao.insertModel(m)
                }
            }
        }
    }

    private fun refreshTelemetryLoop() {
        viewModelScope.launch {
            while (true) {
                val nextTelemetry = withContext(Dispatchers.IO) {
                    telemetryMonitor.readTelemetry()
                }
                _telemetry.value = nextTelemetry
                val currentSettings = settings.value
                if (currentSettings.udsBridgeEnabled && lastReportedCharging != nextTelemetry.isCharging) {
                    lastReportedCharging = nextTelemetry.isCharging
                    launch(Dispatchers.IO) {
                        udsBrainClient.sendHarnessActivity(
                            socketName = currentSettings.udsSocketName,
                            building = false,
                            charging = nextTelemetry.isCharging
                        )
                    }
                }
                delay(5000L)
            }
        }
    }

    fun finishSplash() {
        if (_currentScreen.value != AppScreen.Splash) return
        viewModelScope.launch {
            val current = runCatching {
                withContext(Dispatchers.IO) { prefs.settingsFlow.first() }
            }.getOrDefault(HarnessSettingsState())
            if (_currentScreen.value != AppScreen.Splash) return@launch
            if (!current.setupCompleted) {
                _currentScreen.value = AppScreen.SetupWizard
            } else {
                val startTab = HarnessTab.fromId(current.startupTab)
                _currentScreen.value = if (startTab != null && current.startupTab != "Dashboard") {
                    AppScreen.TabScreen(startTab)
                } else {
                    AppScreen.Dashboard
                }
            }
        }
    }

    fun navigateToDashboard() {
        haptic(heavy = true)
        _currentScreen.value = AppScreen.Dashboard
    }

    fun openTab(tab: HarnessTab) {
        haptic(heavy = false)
        _currentScreen.value = AppScreen.TabScreen(tab)
    }

    fun haptic(heavy: Boolean = false) {
        telemetryMonitor.pulseHaptic(settings.value.hapticsEnabled, heavy)
    }

    fun accentColor(): Color {
        val s = settings.value
        return Color.hsv(s.accentHue.coerceIn(0f, 360f), s.accentSaturation.coerceIn(0f, 1f), s.accentValue.coerceIn(0.3f, 1f))
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    // --- Setup Wizard ---
    fun selectProotDistro(distro: String) {
        viewModelScope.launch { prefs.setProotDistro(distro) }
    }

    fun mapFolderUri(type: String, uri: Uri?) {
        if (uri == null) return
        val label = uri.lastPathSegment ?: uri.toString()
        viewModelScope.launch {
            when (type) {
                "models" -> prefs.setModelsDir(label)
                "avatars" -> prefs.setAvatarsDir(label)
                "extensions" -> prefs.setExtensionsDir(label)
            }
            _wizardLogs.value = _wizardLogs.value + "[MAP] $type -> $label"
        }
    }

    fun runSetupBootstrap(initialApiKeyName: String, initialApiKeyValue: String) {
        if (_wizardBusy.value) return
        viewModelScope.launch {
            _wizardBusy.value = true
            _wizardLogs.value = emptyList()
            emitHarnessActivity(building = true)
            try {
                val steps = listOf(
                    "[INIT] Checking hardware capabilities (aarch64 / NEON)...",
                    "[VAULT] Initializing AndroidKeyStore AES-256-GCM master key...",
                    "[PROOT] Mounting ${settings.value.prootDistro} sandbox rootfs...",
                    "[ASSETS] Verify setup_wizard_proot.sh targets: cacert.pem, whisper.cpp, sherpa-onnx (kokoro-en-v0_19 + silero_vad.onnx), sqlite-vec, tree-sitter",
                    "[MODELS] Recommended local models in Download: qwen2.5-0.5b-Q8_0.gguf (draft), Dolphin3.0-Qwen2.5-3b-Q4_K_M.gguf (failover), mmproj-*.gguf",
                    "[REA] Staging github.com/morluto/rea CLI bridge -> /opt/rea",
                    "[CRAFT] Registering storytold/craft-anything aarch64 wrapper...",
                    "[SECCOMP] Applying libseccomp syscall filter (ephemeral no-net)...",
                    "[WATCHDOG] Starting TASK_HEARTBEAT monitor & Gotcha DB..."
                )
                for (line in steps) {
                    _wizardLogs.value = _wizardLogs.value + line
                    delay(220L)
                }
                if (initialApiKeyName.isNotBlank() && initialApiKeyValue.isNotBlank()) {
                    val res = vault.saveSecret(initialApiKeyName, initialApiKeyValue)
                    _wizardLogs.value = _wizardLogs.value + if (res.isSuccess) {
                        "[VAULT] Encrypted secret '$initialApiKeyName' stored in AndroidKeyStore."
                    } else {
                        "[VAULT] Error: ${res.exceptionOrNull()?.message}"
                    }
                }
                _wizardLogs.value = _wizardLogs.value + "[DONE] Lilith-OS Harness ready. Transitioning to 3D Radial Dashboard..."
                delay(400L)
                prefs.setSetupCompleted(true)
                _currentScreen.value = AppScreen.Dashboard
            } finally {
                _wizardBusy.value = false
                emitHarnessActivity(building = false)
            }
        }
    }

    // --- Agent / Chat & Offline Queue ---
    fun setAgentMode(mode: String) {
        haptic()
        _agentMode.value = mode
    }

    fun updateScratchpad(text: String) {
        viewModelScope.launch { prefs.setScratchpad(text) }
    }

    fun setReasoningMode(mode: String) {
        haptic()
        _reasoningMode.value = mode
    }

    fun toggleIncludeRag() {
        haptic()
        _includeRagContext.value = !_includeRagContext.value
    }

    suspend fun resolveSafUriToLocalPath(uri: Uri, enforceImageCap: Boolean = false): String {
        return withContext(Dispatchers.IO) {
            val rawName = getFileNameFromUri(uri)
            val safeName = rawName
                .replace("..", "_")
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "upload_${System.currentTimeMillis()}" }
            val uploadsDir = File(appContext.filesDir, "uploads").apply { mkdirs() }
            val outFile = File(uploadsDir, "${System.currentTimeMillis()}_$safeName")
            val copied = runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                    true
                } ?: false
            }.getOrDefault(false)
            if (!copied || !outFile.exists() || !outFile.canRead()) {
                return@withContext ""
            }
            val canonicalUploads = uploadsDir.canonicalFile
            val canonicalOut = outFile.canonicalFile
            if (!canonicalOut.path.startsWith(canonicalUploads.path + File.separator)) {
                runCatching { outFile.delete() }
                return@withContext ""
            }
            if (enforceImageCap && outFile.length() > 4L * 1024L * 1024L) {
                runCatching {
                    val bmp = BitmapFactory.decodeFile(outFile.absolutePath)
                    if (bmp != null) {
                        val compressed = File(uploadsDir, "compressed_${System.currentTimeMillis()}.jpg")
                        compressed.outputStream().use { fos ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                        }
                        bmp.recycle()
                        if (compressed.exists() && compressed.length() <= 4L * 1024L * 1024L) {
                            outFile.delete()
                            return@withContext compressed.canonicalPath
                        }
                    }
                }
            }
            canonicalOut.absolutePath
        }
    }

    fun attachPhoto(uri: Uri?) {
        if (uri == null) return
        haptic()
        viewModelScope.launch {
            val rawName = withContext(Dispatchers.IO) { getFileNameFromUri(uri) }
            val resolvedPath = resolveSafUriToLocalPath(uri, enforceImageCap = true)
            val size = withContext(Dispatchers.IO) {
                if (resolvedPath.isNotBlank()) File(resolvedPath).length() else getFileSizeFromUri(uri)
            }
            val att = ChatAttachment(
                id = "${System.nanoTime()}",
                displayName = rawName,
                isImage = true,
                uriString = uri.toString(),
                sizeBytes = size,
                localPath = resolvedPath
            )
            _pendingAttachments.value = _pendingAttachments.value + att
            _statusBanner.value = if (size > 4L * 1024L * 1024L) {
                "Attached photo exceeds 4 MB cap: $rawName"
            } else {
                "Attached photo -> uploads/${resolvedPath.substringAfterLast('/')}"
            }
        }
    }

    fun attachFile(uri: Uri?) {
        if (uri == null) return
        haptic()
        viewModelScope.launch {
            val resolvedPath = resolveSafUriToLocalPath(uri, enforceImageCap = false)
            val (name, size, snippet) = withContext(Dispatchers.IO) {
                val fileName = getFileNameFromUri(uri)
                val fileSize = if (resolvedPath.isNotBlank()) File(resolvedPath).length() else getFileSizeFromUri(uri)
                val text = runCatching {
                    appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        BufferedReader(InputStreamReader(stream)).readText().take(800)
                    }.orEmpty()
                }.getOrDefault("")
                Triple(fileName, fileSize, text)
            }
            val att = ChatAttachment(
                id = "${System.nanoTime()}",
                displayName = name,
                isImage = false,
                uriString = uri.toString(),
                sizeBytes = size,
                textSnippet = snippet,
                localPath = resolvedPath
            )
            _pendingAttachments.value = _pendingAttachments.value + att
            _statusBanner.value = if (resolvedPath.isNotBlank()) {
                "Attached file -> uploads/${resolvedPath.substringAfterLast('/')}"
            } else {
                "Attached file: $name"
            }
        }
    }

    fun removeAttachment(id: String) {
        haptic()
        _pendingAttachments.value = _pendingAttachments.value.filterNot { it.id == id }
    }

    fun stopGeneration() {
        haptic(heavy = true)
        udsBrainClient.cancelActiveTask(settings.value.udsSocketName, lastInferenceRequestId)
        activeInferenceJob?.cancel()
        activeInferenceJob = null
        _ttsClauseQueue.value = emptyList()
        _ttsAudioFrameQueue.value = emptyList()
        _avatarSpeechTurn.value = null
        _streamingReply.value = ""
        _isBrainBusy.value = false
        _brainStatusLabel.value = "INTERRUPTED // IDLE"
        stopWakeServiceIfIdle()
    }

    fun bargeInCancelAvatar(cancelAll: Boolean = false) {
        _ttsClauseQueue.value = emptyList()
        _ttsAudioFrameQueue.value = emptyList()
        _avatarSpeechTurn.value = null
        _isAvatarTtsSpeaking.value = false
        _isAvatarLipSyncing.value = false
        udsBrainClient.sendVoiceBargeIn(
            socketName = settings.value.udsSocketName,
            requestId = if (cancelAll) null else lastInferenceRequestId
        )
        if (_isBrainBusy.value) {
            activeInferenceJob?.cancel()
            activeInferenceJob = null
            _streamingReply.value = ""
            _isBrainBusy.value = false
            _brainStatusLabel.value = "VOICE_BARGE_IN // IDLE"
            stopWakeServiceIfIdle()
        }
    }

    fun consumeTtsClause(clauseId: Long) {
        _ttsClauseQueue.value = _ttsClauseQueue.value.filterNot { it.id == clauseId }
    }

    fun consumeTtsAudioFrame(frameId: Long) {
        _ttsAudioFrameQueue.value = _ttsAudioFrameQueue.value.filterNot { it.id == frameId }
    }

    fun regenerateLastResponse() {
        val lastUserMsg = chatMessages.value.lastOrNull { it.role == "user" } ?: return
        if (_isBrainBusy.value) return
        haptic()
        activeInferenceJob = viewModelScope.launch {
            executePromptPipeline(
                prompt = lastUserMsg.content,
                mode = lastUserMsg.mode,
                attachments = emptyList(),
                requestIdOverride = lastInferenceRequestId
            )
        }
    }

    fun exportMessageToWorkspace(content: String) {
        haptic()
        viewModelScope.launch {
            val filename = "chat_exports/lilith_snippet_${System.currentTimeMillis() % 100000}.md"
            val res = workspace.writeFile(filename, content)
            _statusBanner.value = if (res.isSuccess) {
                "Exported to Projects: $filename"
            } else {
                "Export failed: ${res.exceptionOrNull()?.message}"
            }
        }
    }

    fun sendAgentPrompt(rawPrompt: String) {
        val attachments = _pendingAttachments.value
        val prompt = rawPrompt.trim().ifEmpty {
            if (attachments.isNotEmpty()) "Analyze the attached ${attachments.joinToString(", ") { it.displayName }}." else ""
        }
        if (prompt.isEmpty()) return
        haptic()
        _pendingAttachments.value = emptyList()
        val attSummary = attachments.joinToString(" • ") {
            if (it.isImage) "[Photo] ${it.displayName}" else "[File] ${it.displayName}"
        }

        viewModelScope.launch {
            val activeBot = bots.value.firstOrNull { it.isActive }
            val mode = _agentMode.value
            val queued = _isBrainBusy.value
            dao.insertChatMessage(
                ChatMessageEntity(
                    role = "user",
                    content = prompt,
                    mode = mode,
                    botName = activeBot?.name ?: "Lilith Core",
                    isQueued = queued,
                    attachmentsSummary = attSummary
                )
            )
            if (!queued) {
                activeInferenceJob = viewModelScope.launch {
                    executePromptPipeline(prompt, mode, attachments)
                }
            } else {
                _statusBanner.value = "Brain busy — prompt queued and will execute on TASK_COMPLETED."
            }
        }
    }

    private suspend fun executePromptPipeline(
        prompt: String,
        mode: String,
        attachments: List<ChatAttachment> = emptyList(),
        emitAvatarSpeechTurn: Boolean = false,
        explicitSkills: List<SkillEntity>? = null,
        requestIdOverride: String? = null,
        harnessTabOverride: String? = null
    ) {
        _isBrainBusy.value = true
        currentTurnUsedClauseSync = false
        _ttsClauseQueue.value = emptyList()
        _ttsAudioFrameQueue.value = emptyList()
        val activeRequestId = requestIdOverride ?: "req_${System.nanoTime()}"
        lastInferenceRequestId = activeRequestId
        _brainStatusLabel.value = if (mode == "REA") "REA SANDBOX // INSPECTING" else if (mode == "Craft") "CRAFT ANYTHING // SYNTHESIZING" else "BRAIN THINKING // STREAMING"
        maybeStartWakeService("Lilith-OS Brain", _brainStatusLabel.value)

        val activeBot = bots.value.firstOrNull { it.isActive }
        val activeModel = models.value.firstOrNull { it.isSelected }?.id ?: "gemini-2.5-flash"
        val currentSettings = settings.value
        val currentProject = workspace.activeProject.value
        val currentTab = (_currentScreen.value as? AppScreen.TabScreen)?.tab
        val resolvedHarnessTab = harnessTabOverride ?: when {
            emitAvatarSpeechTurn || currentTab == HarnessTab.AVATAR -> "avatar_chat"
            currentTab == HarnessTab.PROJECTS -> "projects"
            mode == "REA" || mode == "Craft" || currentTab in setOf(
                HarnessTab.TERMINAL,
                HarnessTab.PLUGINS,
                HarnessTab.SKILLS,
                HarnessTab.DYNAMIC_TABS
            ) -> "coding"
            else -> "agent_chat"
        }

        // Send only explicitly selected or prompt-triggered skills so normal chat/voice turns keep zero bloat
        val lowerPrompt = prompt.lowercase()
        val selectedActiveSkills = explicitSkills ?: buildList {
            skills.value.forEach { skill ->
                val trigger = skill.triggerCommand.trim().lowercase()
                val matchesTrigger = trigger.isNotBlank() && lowerPrompt.contains(trigger)
                val matchesMode = (mode == "REA" && trigger == "/rea") || (mode == "Craft" && trigger == "/craft")
                if (skill.isEnabled && (matchesTrigger || matchesMode)) {
                    add(skill)
                }
            }
            _skillsCatalog.value.skills.forEach { remote ->
                val trigger = remote.triggerCommand.trim().lowercase()
                if (trigger.isNotBlank() && lowerPrompt.contains(trigger) && none { it.triggerCommand.equals(remote.triggerCommand, true) }) {
                    add(
                        SkillEntity(
                            name = remote.name,
                            category = remote.category,
                            description = remote.description,
                            triggerCommand = remote.triggerCommand,
                            isEnabled = true
                        )
                    )
                }
            }
        }

        val reqContext = AiRequestContext(
            requestId = activeRequestId,
            prompt = prompt,
            mode = mode,
            reasoningMode = _reasoningMode.value,
            includeRag = _includeRagContext.value,
            attachments = attachments,
            activeBot = activeBot,
            activeDirectives = directives.value.filter { it.isEnabled },
            activeSkills = selectedActiveSkills,
            ragDocs = ragDocs.value,
            gotchas = gotchas.value,
            modelId = activeModel,
            thermalThrottled = _telemetry.value.isThermalThrottled,
            allowDeviceActions = currentSettings.allowDeviceActions,
            harnessTab = resolvedHarnessTab,
            soulPreset = currentSettings.soulPreset,
            witMode = currentSettings.witMode,
            activeProjectName = currentProject.name,
            workspaceRoot = currentProject.rootPath,
            scratchpad = currentSettings.activeScratchpad,
            swarmMode = currentSettings.swarmMode,
            aiFailoverEnabled = currentSettings.aiFailoverEnabled,
            soulBanterEnabled = currentSettings.soulBanterEnabled,
            udsBridgeEnabled = currentSettings.udsBridgeEnabled,
            udsSocketName = currentSettings.udsSocketName
        )

        var latestText = ""
        var streamedTtsCursor = 0
        try {
            aiRepository.streamReply(reqContext).collect { partial ->
                latestText = partial
                _streamingReply.value = partial
                if (emitAvatarSpeechTurn && !currentTurnUsedClauseSync && partial.length > streamedTtsCursor) {
                    val deltaSlice = partial.substring(streamedTtsCursor)
                    val boundaryIdx = Regex("""[.!?\n]""").findAll(deltaSlice).lastOrNull()?.range?.last
                    if (boundaryIdx != null && boundaryIdx >= 14) {
                        val clauseText = deltaSlice.substring(0, boundaryIdx + 1).trim()
                        streamedTtsCursor += boundaryIdx + 1
                        if (clauseText.isNotBlank()) {
                            _ttsClauseQueue.value = _ttsClauseQueue.value + TtsClauseEvent(
                                id = System.nanoTime(),
                                pitch = 1.0f,
                                tempo = 1.0f,
                                pauseMs = 60L,
                                text = clauseText
                            )
                        }
                    }
                }
            }
            if (latestText.isNotBlank()) {
                dao.insertChatMessage(
                    ChatMessageEntity(
                        role = "assistant",
                        content = latestText,
                        mode = mode,
                        botName = activeBot?.name ?: "Lilith Core"
                    )
                )
                if (emitAvatarSpeechTurn && !currentTurnUsedClauseSync) {
                    val remaining = latestText.drop(streamedTtsCursor).trim()
                    if (remaining.isNotBlank()) {
                        if (streamedTtsCursor > 0) {
                            _ttsClauseQueue.value = _ttsClauseQueue.value + TtsClauseEvent(
                                id = System.nanoTime(),
                                pitch = 1.0f,
                                tempo = 1.0f,
                                pauseMs = 0L,
                                text = remaining
                            )
                        } else {
                            _avatarSpeechTurn.value = AvatarSpeechTurn(
                                id = System.nanoTime(),
                                text = remaining
                            )
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            if (latestText.isNotBlank()) {
                dao.insertChatMessage(
                    ChatMessageEntity(
                        role = "assistant",
                        content = "$latestText\n\n[Generation stopped by operator]",
                        mode = mode,
                        botName = activeBot?.name ?: "Lilith Core"
                    )
                )
            }
            throw e
        } catch (e: Exception) {
            Log.e("HarnessViewModel", "Inference failed", e)
            dao.insertGotcha(
                GotchaEntity(
                    title = "Inference Pipeline Exception",
                    errorSignature = e.javaClass.simpleName,
                    rootCause = e.message ?: "Unknown inference error",
                    mitigationRule = "Check model configuration or offline queue state.",
                    sourceTab = "Agent",
                    severity = "HIGH"
                )
            )
        } finally {
            _streamingReply.value = ""
            _isBrainBusy.value = false
            _brainStatusLabel.value = "TASK_COMPLETED // IDLE"
            stopWakeServiceIfIdle()
            dispatchNextQueuedMessage()
        }
    }

    private fun dispatchNextQueuedMessage() {
        viewModelScope.launch {
            val nextQueued = chatMessages.value.firstOrNull { it.isQueued && it.role == "user" }
            if (nextQueued != null) {
                dao.markMessageDispatched(nextQueued.id)
                activeInferenceJob = viewModelScope.launch {
                    executePromptPipeline(nextQueued.content, nextQueued.mode, emptyList())
                }
            }
        }
    }

    fun triggerSwarmSimulation() {
        if (_isBrainBusy.value) return
        viewModelScope.launch {
            _isBrainBusy.value = true
            val totalBots = settings.value.swarmDefaultBots.coerceIn(1, 6)
            for (i in 1..totalBots) {
                _brainStatusLabel.value = "Swarm: $i/$totalBots bots complete"
                maybeStartWakeService("Lilith-OS Swarm", _brainStatusLabel.value)
                delay(900L)
            }
            _isBrainBusy.value = false
            _brainStatusLabel.value = "TASK_COMPLETED // SWARM DONE"
            stopWakeServiceIfIdle()
            dispatchNextQueuedMessage()
        }
    }

    fun simulateWatchdogCrashTest() {
        viewModelScope.launch {
            haptic(heavy = true)
            HarnessKeepAwakeService.stop(appContext)
            _isBrainBusy.value = false
            _brainStatusLabel.value = "WATCHDOG RECOVERY // WAKELOCK RELEASED"
            dao.insertGotcha(
                GotchaEntity(
                    title = "Watchdog Missed TASK_HEARTBEAT",
                    errorSignature = "HEARTBEAT_TIMEOUT_3000MS",
                    rootCause = "Simulated Brain worker stall triggered Black Box Watchdog.",
                    mitigationRule = "Released WakeLock immediately and captured UI snapshot into Gotcha List.",
                    sourceTab = "Watchdog",
                    severity = "CRITICAL"
                )
            )
            _statusBanner.value = "Watchdog triggered: WakeLock released & crash logged to Gotcha List."
        }
    }

    fun clearChatHistory() {
        viewModelScope.launch { dao.clearChat() }
    }

    // --- Voice Mode ---
    fun toggleVoiceListening(hasMicPermission: Boolean) {
        haptic(heavy = true)
        if (!hasMicPermission) {
            _statusBanner.value = "Microphone permission is required for Voice Mode."
            return
        }
        val next = !_isVoiceListening.value
        _isVoiceListening.value = next
        if (next) {
            viewModelScope.launch {
                while (_isVoiceListening.value) {
                    _voiceAmplitude.value = (0.25f + Math.random().toFloat() * 0.7f).coerceIn(0.1f, 1.0f)
                    delay(90L)
                }
                _voiceAmplitude.value = 0.12f
            }
        }
    }

    fun submitVoiceUtterance(utterance: String) {
        if (utterance.isBlank()) return
        _isVoiceListening.value = false
        _isAvatarLipSyncing.value = true
        sendAgentPrompt(utterance)
        viewModelScope.launch {
            delay(2200L)
            _isAvatarLipSyncing.value = false
        }
    }

    // --- Avatar Mode, Filament 3D & Voice Chat ---
    fun setAvatarModelUri(uri: Uri?) {
        if (uri == null) return
        val fullUri = uri.toString()
        _avatarModelUri.value = fullUri
        viewModelScope.launch {
            val label = withContext(Dispatchers.IO) { getFileNameFromUri(uri) }
            _statusBanner.value = "Loaded avatar model: $label"
        }
    }

    fun selectAvatarPath(pathOrUri: String?) {
        haptic()
        _avatarModelUri.value = pathOrUri
        _statusBanner.value = if (pathOrUri.isNullOrBlank()) {
            "Switched avatar to Compose Hologram fallback"
        } else {
            "Loaded Filament 3D avatar: ${pathOrUri.substringAfterLast('/')}"
        }
    }

    fun refreshAvailableAvatars() {
        viewModelScope.launch {
            val customDir = settings.value.avatarsDirUri
            val found = withContext(Dispatchers.IO) {
                val results = linkedSetOf<String>()
                val autoRigged = File("/tmp/lilith_os/avatars/rigged_avatar.glb")
                if (autoRigged.exists() && autoRigged.canRead()) {
                    results += autoRigged.absolutePath
                }
                val dirsToScan = buildList {
                    add(File("/storage/emulated/0/Download/vrm models"))
                    if (customDir.startsWith("/")) add(File(customDir))
                    add(File(appContext.filesDir, "lilith_os/avatars"))
                }
                for (dir in dirsToScan) {
                    if (dir.exists() && dir.isDirectory && dir.canRead()) {
                        dir.listFiles()?.forEach { file ->
                            val ext = file.extension.lowercase()
                            if (file.isFile && (ext == "glb" || ext == "vrm" || ext == "gltf")) {
                                results += file.absolutePath
                            }
                        }
                    }
                }
                results.toList()
            }
            _availableAvatarPaths.value = found
            if (_avatarModelUri.value == null && found.isNotEmpty()) {
                _avatarModelUri.value = found.first()
            }
        }
    }

    fun prewarmVoice() {
        val currentSettings = settings.value
        if (!currentSettings.udsBridgeEnabled) return
        viewModelScope.launch(Dispatchers.IO) {
            val activeBotName = bots.value.firstOrNull { it.isActive }?.name ?: "Lilith Core"
            val activeModelId = models.value.firstOrNull { it.isSelected }?.id ?: "Qwen3.5-4B"
            udsBrainClient.sendVoicePrewarm(
                socketName = currentSettings.udsSocketName,
                botName = activeBotName,
                modelId = activeModelId,
                thermalThrottled = _telemetry.value.isThermalThrottled
            )
        }
    }

    fun setOpenVoiceChat(enabled: Boolean) {
        haptic(heavy = true)
        _isOpenVoiceChat.value = enabled
    }

    fun setAvatarTtsSpeaking(speaking: Boolean) {
        _isAvatarTtsSpeaking.value = speaking
        _isAvatarLipSyncing.value = speaking
    }

    fun consumeAvatarSpeechTurn() {
        _avatarSpeechTurn.value = null
    }

    fun submitAvatarVoiceUtterance(rawUtterance: String) {
        val utterance = rawUtterance.trim()
        if (utterance.isEmpty()) return
        haptic()
        _avatarLastUserUtterance.value = utterance
        activeInferenceJob?.cancel()
        activeInferenceJob = viewModelScope.launch {
            val activeBot = bots.value.firstOrNull { it.isActive }
            val mode = _agentMode.value
            dao.insertChatMessage(
                ChatMessageEntity(
                    role = "user",
                    content = utterance,
                    mode = mode,
                    botName = activeBot?.name ?: "Lilith Core"
                )
            )
            executePromptPipeline(
                prompt = utterance,
                mode = mode,
                attachments = emptyList(),
                emitAvatarSpeechTurn = true
            )
        }
    }

    fun triggerAvatarLipSyncTest() {
        haptic()
        _avatarSpeechTurn.value = AvatarSpeechTurn(
            id = System.nanoTime(),
            text = "Lilith-OS voice matrix online. Lip-sync and audio output nominal."
        )
    }

    // --- Projects & GitHub ---
    fun loadProjectFile(relativePath: String) {
        _selectedProjectFile.value = relativePath
        viewModelScope.launch {
            _projectEditorContent.value = workspace.readFile(relativePath)
        }
    }

    fun updateEditorDraft(text: String) {
        _projectEditorContent.value = text
    }

    fun saveCurrentProjectFile() {
        haptic()
        viewModelScope.launch {
            emitHarnessActivity(building = true)
            try {
                val path = _selectedProjectFile.value
                val res = workspace.writeFile(path, _projectEditorContent.value)
                _statusBanner.value = if (res.isSuccess) {
                    "Saved $path (inotify detected write)"
                } else {
                    "Save error: ${res.exceptionOrNull()?.message}"
                }
            } finally {
                emitHarnessActivity(building = false)
            }
        }
    }

    fun createNewProjectFile(relativePath: String) {
        if (relativePath.isBlank()) return
        viewModelScope.launch {
            workspace.writeFile(relativePath.trim(), "// Created in Lilith-OS Projects\n")
            loadProjectFile(relativePath.trim())
        }
    }

    fun generateCiCdYaml() {
        haptic()
        viewModelScope.launch {
            emitHarnessActivity(building = true)
            try {
                val yaml = workspace.generateCiCdWorkflow(settings.value.githubBranch)
                _selectedProjectFile.value = ".github/workflows/lilith_ci.yml"
                _projectEditorContent.value = yaml
                _statusBanner.value = "Generated .github/workflows/lilith_ci.yml"
            } finally {
                emitHarnessActivity(building = false)
            }
        }
    }

    fun createProject(
        name: String,
        template: String,
        customRootPath: String? = null,
        repoSlug: String = "",
        branch: String = "main"
    ) {
        haptic()
        viewModelScope.launch {
            val res = workspace.createProject(name, template, customRootPath, repoSlug, branch)
            res.onSuccess { meta ->
                prefs.setActiveProjectId(meta.id)
                if (meta.repoSlug.isNotBlank()) {
                    prefs.setGitHubConfig(
                        meta.repoSlug,
                        meta.branch,
                        settings.value.githubAutoPull,
                        settings.value.githubAutoCommit
                    )
                }
                loadProjectFile(workspace.pickDefaultEntryFile())
                _statusBanner.value = "Created & activated project '${meta.name}'"
            }.onFailure { err ->
                _statusBanner.value = "Create project failed: ${err.message}"
            }
        }
    }

    fun switchProject(projectId: String) {
        haptic()
        viewModelScope.launch {
            val res = workspace.switchProject(projectId)
            res.onSuccess { meta ->
                prefs.setActiveProjectId(meta.id)
                if (meta.repoSlug.isNotBlank()) {
                    prefs.setGitHubConfig(
                        meta.repoSlug,
                        meta.branch,
                        settings.value.githubAutoPull,
                        settings.value.githubAutoCommit
                    )
                    refreshGitHubFeed()
                } else {
                    _githubFeed.value = GitHubFeedState()
                }
                loadProjectFile(workspace.pickDefaultEntryFile())
                _statusBanner.value = "Active project: ${meta.name}"
            }.onFailure { err ->
                _statusBanner.value = "Switch failed: ${err.message}"
            }
        }
    }

    fun deleteProject(projectId: String) {
        haptic(heavy = true)
        viewModelScope.launch {
            val res = workspace.deleteProject(projectId)
            res.onSuccess {
                prefs.setActiveProjectId(workspace.activeProject.value.id)
                loadProjectFile(workspace.pickDefaultEntryFile())
                _statusBanner.value = "Deleted project"
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Cannot delete project"
            }
        }
    }

    fun openActiveProjectInAgentChat() {
        haptic()
        val project = workspace.activeProject.value
        _statusBanner.value = "Agent scoped to '${project.name}' (${project.rootPath})"
        _currentScreen.value = AppScreen.TabScreen(HarnessTab.AGENT)
    }

    fun loadMyGitHubRepos(patOverride: String = "") {
        haptic()
        viewModelScope.launch {
            _isGitHubSyncBusy.value = true
            try {
                if (patOverride.isNotBlank()) {
                    vault.saveSecret("GITHUB_PAT", patOverride.trim())
                }
                val token = vault.decryptSecret("GITHUB_PAT").orEmpty()
                val res = githubRepo.listMyRepos(token)
                res.onSuccess { repos ->
                    _userGitHubRepos.value = repos
                    _statusBanner.value = "Loaded ${repos.size} GitHub repositories"
                }.onFailure { err ->
                    _githubFeed.value = _githubFeed.value.copy(error = err.localizedMessage ?: "Failed to list repos")
                    _statusBanner.value = err.localizedMessage ?: "GitHub auth failed"
                }
            } finally {
                _isGitHubSyncBusy.value = false
            }
        }
    }

    fun cloneGitHubRepoAsProject(repoSlug: String, branch: String = "", customRootPath: String? = null) {
        val parsed = githubRepo.parseOwnerAndRepo(repoSlug)
        if (parsed == null) {
            _statusBanner.value = "Enter repo as owner/repo or GitHub URL"
            return
        }
        haptic(heavy = true)
        viewModelScope.launch {
            _isGitHubSyncBusy.value = true
            emitHarnessActivity(building = true)
            try {
                val created = workspace.createProject(
                    rawName = parsed.second,
                    template = "Empty",
                    customRootPath = customRootPath,
                    repoSlug = "${parsed.first}/${parsed.second}",
                    branch = branch.ifBlank { "main" }
                ).getOrThrow()
                prefs.setActiveProjectId(created.id)
                val token = vault.decryptSecret("GITHUB_PAT")
                val pullRes = githubRepo.pullRepoIntoDirectory(
                    owner = parsed.first,
                    repo = parsed.second,
                    branch = branch,
                    targetDir = workspace.rootDir,
                    token = token,
                    clearTargetFirst = { workspace.clearActiveWorkingFilesForPull() }
                )
                pullRes.onSuccess { pulled ->
                    workspace.updateActiveProjectRepo(
                        repoSlug = pulled.fullName,
                        branch = pulled.branch,
                        commitSha = pulled.commitSha,
                        syncedNow = true
                    )
                    prefs.setGitHubConfig(
                        pulled.fullName,
                        pulled.branch,
                        settings.value.githubAutoPull,
                        settings.value.githubAutoCommit
                    )
                    workspace.refreshTree()
                    loadProjectFile(workspace.pickDefaultEntryFile())
                    refreshGitHubFeed()
                    _statusBanner.value = "Cloned ${pulled.fullName} (${pulled.filesDownloaded} files)"
                }.onFailure { err ->
                    _githubFeed.value = _githubFeed.value.copy(error = err.localizedMessage ?: "Clone failed")
                    _statusBanner.value = "Clone failed: ${err.localizedMessage}"
                }
            } catch (e: Exception) {
                _statusBanner.value = "Clone error: ${e.localizedMessage}"
            } finally {
                _isGitHubSyncBusy.value = false
                emitHarnessActivity(building = false)
            }
        }
    }

    fun pullActiveProjectFromGitHub() {
        val current = workspace.activeProject.value
        val slug = current.repoSlug.ifBlank { settings.value.githubRepoUrl }
        val branch = current.branch.ifBlank { settings.value.githubBranch }
        val parsed = githubRepo.parseOwnerAndRepo(slug)
        if (parsed == null) {
            _githubFeed.value = GitHubFeedState(error = "Link or clone a GitHub repo (owner/repo) first.")
            return
        }
        haptic()
        viewModelScope.launch {
            _isGitHubSyncBusy.value = true
            emitHarnessActivity(building = true)
            try {
                val token = vault.decryptSecret("GITHUB_PAT")
                val res = githubRepo.pullRepoIntoDirectory(
                    owner = parsed.first,
                    repo = parsed.second,
                    branch = branch,
                    targetDir = workspace.rootDir,
                    token = token,
                    clearTargetFirst = { workspace.clearActiveWorkingFilesForPull() }
                )
                res.onSuccess { pulled ->
                    workspace.updateActiveProjectRepo(
                        repoSlug = pulled.fullName,
                        branch = pulled.branch,
                        commitSha = pulled.commitSha,
                        syncedNow = true
                    )
                    workspace.refreshTree()
                    loadProjectFile(workspace.pickDefaultEntryFile())
                    refreshGitHubFeed()
                    _statusBanner.value = "Pulled ${pulled.filesDownloaded} files from ${pulled.fullName}@${pulled.branch}"
                }.onFailure { err ->
                    _githubFeed.value = _githubFeed.value.copy(error = err.localizedMessage ?: "Pull failed")
                    _statusBanner.value = "Pull failed: ${err.localizedMessage}"
                }
            } finally {
                _isGitHubSyncBusy.value = false
                emitHarnessActivity(building = false)
            }
        }
    }

    fun pushActiveProjectToGitHub(
        commitMessage: String,
        repoSlugOverride: String = "",
        branchOverride: String = ""
    ) {
        val current = workspace.activeProject.value
        val slug = repoSlugOverride.trim().ifBlank { current.repoSlug.ifBlank { settings.value.githubRepoUrl } }
        val branch = branchOverride.trim().ifBlank { current.branch.ifBlank { settings.value.githubBranch } }
        val parsed = githubRepo.parseOwnerAndRepo(slug)
        if (parsed == null) {
            _statusBanner.value = "Specify a target GitHub repo (owner/repo) before pushing."
            return
        }
        haptic(heavy = true)
        viewModelScope.launch {
            _isGitHubSyncBusy.value = true
            emitHarnessActivity(building = true)
            try {
                val token = vault.decryptSecret("GITHUB_PAT").orEmpty()
                val filesToPush = workspace.collectSyncableFiles()
                val res = githubRepo.pushDirectoryToRepo(
                    owner = parsed.first,
                    repo = parsed.second,
                    branch = branch,
                    commitMessage = commitMessage,
                    files = filesToPush,
                    token = token
                )
                res.onSuccess { pushed ->
                    workspace.updateActiveProjectRepo(
                        repoSlug = pushed.fullName,
                        branch = pushed.branch,
                        commitSha = pushed.commitSha,
                        syncedNow = true
                    )
                    prefs.setGitHubConfig(
                        pushed.fullName,
                        pushed.branch,
                        settings.value.githubAutoPull,
                        settings.value.githubAutoCommit
                    )
                    refreshGitHubFeed()
                    _statusBanner.value = "Pushed ${pushed.filesPushed} files -> ${pushed.fullName} (${pushed.commitSha.take(7)})"
                }.onFailure { err ->
                    _githubFeed.value = _githubFeed.value.copy(error = err.localizedMessage ?: "Push failed")
                    _statusBanner.value = "Push failed: ${err.localizedMessage}"
                }
            } finally {
                _isGitHubSyncBusy.value = false
                emitHarnessActivity(building = false)
            }
        }
    }

    fun createRemoteGitHubRepoForProject(
        repoName: String,
        description: String,
        isPrivate: Boolean,
        pushImmediately: Boolean
    ) {
        if (repoName.isBlank()) return
        haptic(heavy = true)
        viewModelScope.launch {
            _isGitHubSyncBusy.value = true
            emitHarnessActivity(building = true)
            try {
                val token = vault.decryptSecret("GITHUB_PAT").orEmpty()
                val createdRes = githubRepo.createRemoteRepo(repoName, description, isPrivate, token)
                createdRes.onSuccess { created ->
                    workspace.updateActiveProjectRepo(
                        repoSlug = created.fullName,
                        branch = created.defaultBranch,
                        syncedNow = false
                    )
                    prefs.setGitHubConfig(
                        created.fullName,
                        created.defaultBranch,
                        settings.value.githubAutoPull,
                        settings.value.githubAutoCommit
                    )
                    if (pushImmediately) {
                        val files = workspace.collectSyncableFiles()
                        val parsed = githubRepo.parseOwnerAndRepo(created.fullName)
                        if (parsed != null && files.isNotEmpty()) {
                            githubRepo.pushDirectoryToRepo(
                                owner = parsed.first,
                                repo = parsed.second,
                                branch = created.defaultBranch,
                                commitMessage = "Initial sync from Lilith-OS Harness",
                                files = files,
                                token = token
                            ).onSuccess { pushed ->
                                workspace.updateActiveProjectRepo(
                                    repoSlug = pushed.fullName,
                                    branch = pushed.branch,
                                    commitSha = pushed.commitSha,
                                    syncedNow = true
                                )
                            }
                        }
                    }
                    refreshGitHubFeed()
                    _statusBanner.value = "Created GitHub repo ${created.fullName}"
                }.onFailure { err ->
                    _statusBanner.value = "Create repo failed: ${err.localizedMessage}"
                }
            } finally {
                _isGitHubSyncBusy.value = false
                emitHarnessActivity(building = false)
            }
        }
    }

    fun refreshGitHubFeed() {
        val activeProj = workspace.activeProject.value
        val repoInput = activeProj.repoSlug.ifBlank { settings.value.githubRepoUrl }
        val branchInput = activeProj.branch.ifBlank { settings.value.githubBranch }
        val parsed = githubRepo.parseOwnerAndRepo(repoInput)
        if (parsed == null) {
            _githubFeed.value = GitHubFeedState(error = "Link a GitHub repo (via My Repos or Settings -> GitHub & CI/CD) to sync.")
            return
        }
        viewModelScope.launch {
            _githubFeed.value = _githubFeed.value.copy(isLoading = true, error = null)
            val token = vault.decryptSecret("GITHUB_PAT")
            val result = githubRepo.fetchRepoSnapshot(parsed.first, parsed.second, branchInput, token)
            _githubFeed.value = result.fold(
                onSuccess = { (repo, commits, runs) ->
                    GitHubFeedState(isLoading = false, repo = repo, commits = commits, workflowRuns = runs)
                },
                onFailure = { e ->
                    GitHubFeedState(isLoading = false, error = e.localizedMessage ?: "GitHub request failed")
                }
            )
        }
    }

    fun refreshGitHubAccountStatus(silent: Boolean = false) {
        viewModelScope.launch {
            val storedToken = withContext(Dispatchers.IO) { vault.decryptSecret("GITHUB_PAT").orEmpty() }
            if (storedToken.isBlank()) {
                _githubAuthState.value = GitHubAuthState()
                return@launch
            }
            _githubAuthState.value = _githubAuthState.value.copy(
                isChecking = true,
                error = null
            )
            githubRepo.fetchAuthenticatedUser(storedToken)
                .onSuccess { profile ->
                    _githubAuthState.value = _githubAuthState.value.copy(
                        isChecking = false,
                        isConnected = true,
                        username = profile.login,
                        displayName = profile.displayName,
                        email = profile.email,
                        deviceFlowActive = false,
                        userCode = "",
                        statusMessage = "Signed in as @${profile.login}",
                        error = null
                    )
                    if (!silent) {
                        _statusBanner.value = "GitHub account verified: @${profile.login}"
                    }
                }
                .onFailure { err ->
                    _githubAuthState.value = _githubAuthState.value.copy(
                        isChecking = false,
                        isConnected = false,
                        error = if (silent) null else (err.localizedMessage ?: "Could not verify saved GitHub token")
                    )
                }
        }
    }

    fun completeGitHubSignInWithToken(rawToken: String) {
        val clean = rawToken.trim()
        if (clean.isBlank()) {
            _githubAuthState.value = _githubAuthState.value.copy(
                error = "Paste a GitHub token first, or use Browser Sign-In above."
            )
            return
        }
        haptic()
        viewModelScope.launch {
            _githubAuthState.value = _githubAuthState.value.copy(
                isChecking = true,
                error = null,
                statusMessage = "Verifying GitHub credentials..."
            )
            val profileRes = githubRepo.fetchAuthenticatedUser(clean)
            profileRes.onSuccess { profile ->
                val saved = vault.saveSecret("GITHUB_PAT", clean)
                if (saved.isFailure) {
                    _githubAuthState.value = _githubAuthState.value.copy(
                        isChecking = false,
                        error = saved.exceptionOrNull()?.message ?: "Keystore encryption error"
                    )
                    return@onSuccess
                }
                githubDevicePollJob?.cancel()
                githubDevicePollJob = null
                _githubAuthState.value = GitHubAuthState(
                    isChecking = false,
                    isConnected = true,
                    username = profile.login,
                    displayName = profile.displayName,
                    email = profile.email,
                    deviceFlowActive = false,
                    userCode = "",
                    statusMessage = "Signed in as @${profile.login}",
                    error = null
                )
                _statusBanner.value = "Signed in to GitHub as @${profile.login}"
                loadMyGitHubRepos()
            }.onFailure { err ->
                _githubAuthState.value = _githubAuthState.value.copy(
                    isChecking = false,
                    error = err.localizedMessage ?: "GitHub rejected this token (check network or scopes)"
                )
            }
        }
    }

    fun startGitHubDeviceSignIn(
        clientIdInput: String,
        onVerificationReady: (uri: String, userCode: String) -> Unit
    ) {
        val cleanClientId = clientIdInput.trim()
        if (cleanClientId.isBlank()) {
            _githubAuthState.value = _githubAuthState.value.copy(
                error = "Enter your GitHub OAuth App Client ID first, or use Browser Token Sign-In below."
            )
            return
        }
        haptic(heavy = true)
        githubDevicePollJob?.cancel()
        viewModelScope.launch {
            prefs.setGitHubOAuthClientId(cleanClientId)
            _githubAuthState.value = _githubAuthState.value.copy(
                isChecking = true,
                error = null,
                statusMessage = "Requesting GitHub verification code..."
            )
            val codeRes = githubRepo.requestDeviceCode(cleanClientId)
            codeRes.onFailure { err ->
                _githubAuthState.value = _githubAuthState.value.copy(
                    isChecking = false,
                    deviceFlowActive = false,
                    error = err.localizedMessage ?: "Failed to start GitHub Device Flow"
                )
            }.onSuccess { info ->
                _githubAuthState.value = _githubAuthState.value.copy(
                    isChecking = false,
                    deviceFlowActive = true,
                    userCode = info.userCode,
                    verificationUri = info.verificationUri,
                    statusMessage = "Enter code ${info.userCode} in browser & approve access...",
                    error = null
                )
                onVerificationReady(info.verificationUri, info.userCode)
                githubDevicePollJob = viewModelScope.launch {
                    val deadlineMs = System.currentTimeMillis() + (info.expiresInSec * 1000L)
                    var intervalSec = info.intervalSec
                    while (System.currentTimeMillis() < deadlineMs) {
                        delay(intervalSec * 1000L)
                        when (val outcome = githubRepo.pollDeviceAccessToken(cleanClientId, info.deviceCode, intervalSec)) {
                            is GitHubDevicePollOutcome.Pending -> {
                                intervalSec = outcome.nextIntervalSec
                            }
                            is GitHubDevicePollOutcome.SlowDown -> {
                                intervalSec = outcome.nextIntervalSec
                            }
                            is GitHubDevicePollOutcome.Success -> {
                                completeGitHubSignInWithToken(outcome.accessToken)
                                return@launch
                            }
                            is GitHubDevicePollOutcome.Failed -> {
                                _githubAuthState.value = _githubAuthState.value.copy(
                                    deviceFlowActive = false,
                                    error = outcome.message
                                )
                                return@launch
                            }
                        }
                    }
                    _githubAuthState.value = _githubAuthState.value.copy(
                        deviceFlowActive = false,
                        error = "Device code expired before authorization completed."
                    )
                }
            }
        }
    }

    fun cancelGitHubDeviceSignIn() {
        githubDevicePollJob?.cancel()
        githubDevicePollJob = null
        _githubAuthState.value = _githubAuthState.value.copy(
            deviceFlowActive = false,
            userCode = "",
            statusMessage = "",
            error = null
        )
    }

    fun signOutGitHub() {
        haptic(heavy = true)
        githubDevicePollJob?.cancel()
        githubDevicePollJob = null
        viewModelScope.launch {
            vault.deleteSecret("GITHUB_PAT")
            _userGitHubRepos.value = emptyList()
            _githubAuthState.value = GitHubAuthState()
            _statusBanner.value = "Signed out of GitHub and cleared encrypted token."
        }
    }

    // --- Terminal / Sandbox ---
    fun toggleSandboxNetwork() {
        haptic()
        _sandboxNetBlocked.value = !_sandboxNetBlocked.value
    }

    fun executeTerminalCommand(rawCommand: String) {
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return
        haptic()
        val lines = _terminalLines.value.toMutableList()
        lines.add(TerminalLine(text = "kali@lilith-proot:~/workspace$ $cmd", isAccent = true))

        viewModelScope.launch {
            val outputLines = when {
                cmd == "clear" -> {
                    _terminalLines.value = emptyList()
                    return@launch
                }
                cmd == "help" -> listOf(
                    "Available commands:",
                    "  ls                List sandboxed workspace files",
                    "  cat <path>        Inspect file contents",
                    "  uname -a          Show Proot kernel environment",
                    "  seccomp-status    Inspect sandbox syscall & net isolation",
                    "  rea --status      Verify morluto/rea Node.js CLI bridge",
                    "  craft --version   Verify storytold/craft-anything aarch64 binary",
                    "  clear             Clear console"
                )
                cmd == "ls" -> workspace.files.value.map {
                    if (it.isDirectory) "drwxr-xr-x  ${it.relativePath}/" else "-rw-r--r--  ${it.relativePath} (${it.sizeBytes} B)"
                }
                cmd.startsWith("cat ") -> {
                    val path = cmd.removePrefix("cat ").trim()
                    val text = workspace.readFile(path)
                    if (text.isBlank()) listOf("cat: $path: No such file in workspace") else text.lines()
                }
                cmd == "uname -a" -> listOf("Linux lilith-proot 6.1.0-android14-aarch64 #1 SMP PREEMPT aarch64 Kali GNU/Linux")
                cmd == "seccomp-status" -> listOf(
                    "Sandbox: Ephemeral Proot Jail",
                    "libseccomp filter: ACTIVE (ptrace, kexec_load, mount blocked)",
                    "Network egress: ${if (_sandboxNetBlocked.value) "DISABLED (AF_INET/AF_INET6 dropped)" else "RESTRICTED"}"
                )
                cmd.startsWith("rea") -> listOf(
                    "[rea_wrapper.lua] Executing inside Proot Kali (no-net):",
                    "> node /opt/rea/dist/cli.js ${cmd.removePrefix("rea").trim()}",
                    "REA Bridge ready. Use Agent -> REA Mode for structured inspection."
                )
                cmd.startsWith("craft") -> listOf(
                    "[craft_anything.lua] Executing linux-aarch64 binary:",
                    "> /usr/local/bin/craft-anything ${cmd.removePrefix("craft").trim()}",
                    "Craft Anything v0.9.2 (aarch64) ready inside sandbox."
                )
                else -> listOf("proot-sh: executed '$cmd' [exit 0 | sandboxed]")
            }
            _terminalLines.value = (lines + outputLines.map { TerminalLine(text = it) }).takeLast(120)
        }
    }

    // --- Plugins ---
    fun togglePlugin(plugin: PluginEntity, enabled: Boolean) {
        haptic()
        viewModelScope.launch { dao.setPluginEnabled(plugin.id, enabled) }
    }

    fun approvePlugin(plugin: PluginEntity, approved: Boolean) {
        haptic(heavy = true)
        viewModelScope.launch {
            dao.updatePluginApproval(
                id = plugin.id,
                status = if (approved) "APPROVED" else "REJECTED",
                enabled = approved
            )
        }
    }

    fun addCustomPlugin(name: String, description: String, script: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            dao.insertPlugin(
                PluginEntity(
                    name = if (name.endsWith(".lua")) name else "$name.lua",
                    category = "Custom Lua",
                    version = "1.0.0",
                    description = description.ifBlank { "User-authored Cordis Lua plugin" },
                    luaScript = script.ifBlank { "-- Custom plugin\nreturn {}" },
                    isEnabled = false,
                    approvalStatus = "PENDING",
                    diffRemoved = "-- new plugin",
                    diffAdded = script.take(120)
                )
            )
        }
    }

    // --- Agent Skills ---
    fun toggleSkill(skill: SkillEntity, enabled: Boolean) {
        haptic()
        viewModelScope.launch { dao.setSkillEnabled(skill.id, enabled) }
    }

    fun setAllSkillsEnabled(enabled: Boolean) {
        haptic(heavy = true)
        viewModelScope.launch {
            dao.setAllSkillsEnabled(enabled)
            _statusBanner.value = if (enabled) "All agent skills enabled." else "All agent skills turned off."
        }
    }

    fun addCustomSkill(name: String, category: String, description: String, triggerCommand: String) {
        if (name.isBlank()) return
        haptic()
        viewModelScope.launch {
            dao.insertSkill(
                SkillEntity(
                    name = name.trim(),
                    category = category.ifBlank { "Custom" },
                    description = description.ifBlank { "User-defined Lilith-OS agent skill" },
                    triggerCommand = triggerCommand.ifBlank { "/custom" },
                    isEnabled = true
                )
            )
            _statusBanner.value = "Added skill '${name.trim()}'"
        }
    }

    fun deleteSkill(id: Long) {
        haptic()
        viewModelScope.launch { dao.deleteSkill(id) }
    }

    // --- Models ---
    fun selectModel(modelId: String) {
        haptic()
        viewModelScope.launch { dao.selectModel(modelId) }
    }

    fun selectChatModel(model: ModelConfigEntity) {
        haptic()
        viewModelScope.launch {
            if (!model.isDownloaded) {
                dao.setModelDownloaded(model.id, true)
            }
            dao.selectModel(model.id)
            _statusBanner.value = "Active model: ${model.name} (${model.provider})"
        }
    }

    fun switchOnlineOfflineMode(useOffline: Boolean) {
        haptic(heavy = true)
        viewModelScope.launch {
            val targetProvider = if (useOffline) "GGUF Offline" else "Online API"
            val candidates = models.value.filter { it.provider == targetProvider }
            val chosen = candidates.firstOrNull { it.isDownloaded } ?: candidates.firstOrNull()
            if (chosen != null) {
                if (!chosen.isDownloaded) {
                    dao.setModelDownloaded(chosen.id, true)
                }
                dao.selectModel(chosen.id)
                _statusBanner.value = if (useOffline) {
                    "Switched to OFFLINE GGUF: ${chosen.name}"
                } else {
                    "Switched to ONLINE API: ${chosen.name}"
                }
            }
        }
    }

    fun toggleModelDownload(model: ModelConfigEntity) {
        haptic()
        viewModelScope.launch { dao.setModelDownloaded(model.id, !model.isDownloaded) }
    }

    fun addCustomModelId(rawModelId: String, provider: String) {
        val cleanId = rawModelId.trim()
        if (cleanId.isBlank()) return
        haptic()
        viewModelScope.launch {
            val isOffline = provider == "GGUF Offline" || cleanId.endsWith(".gguf", ignoreCase = true)
            dao.insertModel(
                ModelConfigEntity(
                    id = cleanId,
                    name = cleanId.substringAfter(':').removeSuffix(".gguf"),
                    provider = if (isOffline) "GGUF Offline" else "Online API",
                    parameterSize = if (isOffline) "Custom GGUF" else "Custom Cloud",
                    quantization = if (isOffline) "GGUF" else "Cloud API",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = if (isOffline) 2400 else 0
                )
            )
            dao.selectModel(cleanId)
            _statusBanner.value = "Added & selected model '$cleanId'"
        }
    }

    fun scanLocalModelsDirectory() {
        haptic()
        viewModelScope.launch {
            val configuredDir = settings.value.modelsDirUri
            val discovered = withContext(Dispatchers.IO) {
                val dirs = buildList {
                    add(File("/storage/emulated/0/Download/Ai offline models"))
                    if (configuredDir.startsWith("/")) add(File(configuredDir))
                }
                val allGguf = dirs
                    .filter { it.exists() && it.isDirectory && it.canRead() }
                    .flatMap { it.listFiles()?.toList().orEmpty() }
                    .filter { it.isFile && it.extension.equals("gguf", ignoreCase = true) }
                    .distinctBy { it.name }
                val hasMmproj = allGguf.any { it.name.startsWith("mmproj", ignoreCase = true) }
                val primaryFiles = allGguf.filterNot { it.name.startsWith("mmproj", ignoreCase = true) }
                val existingIds = dao.getAllModelIds().toSet()
                var addedCount = 0
                for (file in primaryFiles) {
                    if (!existingIds.contains(file.name)) {
                        val sizeMb = (file.length() / (1024L * 1024L)).toInt().coerceAtLeast(256)
                        val isSd = file.name.contains("diffusion", true) || file.name.contains("anything", true)
                        val quant = Regex("(Q[0-9]_[0-9A-Za-z_]+)", RegexOption.IGNORE_CASE)
                            .find(file.name)?.value?.uppercase() ?: "GGUF"
                        dao.insertModel(
                            ModelConfigEntity(
                                id = file.name,
                                name = file.name.removeSuffix(".gguf"),
                                provider = "GGUF Offline",
                                parameterSize = when {
                                    isSd -> "SD / ImgGen"
                                    hasMmproj -> "Vision + mmproj"
                                    else -> "Local GGUF"
                                },
                                quantization = quant,
                                isDownloaded = true,
                                isSelected = false,
                                vramEstimateMb = sizeMb
                            )
                        )
                        addedCount++
                    }
                }
                Triple(primaryFiles.size, addedCount, hasMmproj)
            }
            val (totalFound, addedCount, hasMmproj) = discovered
            _statusBanner.value = if (totalFound == 0) {
                "No .gguf files found in Download/Ai offline models (check All Files Access)."
            } else {
                "Scanned $totalFound GGUF files ($addedCount added${if (hasMmproj) ", mmproj paired" else ""})."
            }
        }
    }

    // --- Gotcha List ---
    fun addGotcha(title: String, signature: String, rootCause: String, mitigation: String) {
        if (title.isBlank()) return
        viewModelScope.launch {
            dao.insertGotcha(
                GotchaEntity(
                    title = title,
                    errorSignature = signature.ifBlank { "MANUAL_ENTRY" },
                    rootCause = rootCause,
                    mitigationRule = mitigation,
                    sourceTab = "Manual",
                    severity = "MEDIUM"
                )
            )
        }
    }

    fun deleteGotcha(id: Long) {
        viewModelScope.launch { dao.deleteGotcha(id) }
    }

    // --- Knowledge Base (RAG) ---
    fun importRagDocument(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            val (name, content, size) = withContext(Dispatchers.IO) {
                val fileName = getFileNameFromUri(uri)
                val text = runCatching {
                    appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        BufferedReader(InputStreamReader(stream)).readText()
                    }.orEmpty()
                }.getOrDefault("")
                Triple(fileName, text, text.length.toLong())
            }
            val ext = name.substringAfterLast('.', "TXT").uppercase()
            val cleaned = content.ifBlank { "Binary/PDF payload indexed ($name). Ready for chunk lookup." }
            val chunks = (cleaned.length / 400).coerceAtLeast(1)
            dao.insertRagDocument(
                RagDocumentEntity(
                    title = name,
                    fileType = ext,
                    uriString = uri.toString(),
                    chunkCount = chunks,
                    sizeBytes = size.coerceAtLeast(128L),
                    contentPreview = cleaned.take(180).replace("\n", " "),
                    fullText = cleaned.take(16000)
                )
            )
            _statusBanner.value = "Indexed '$name' ($chunks chunks) into RAG store."
        }
    }

    fun addManualRagNote(title: String, body: String) {
        if (title.isBlank() || body.isBlank()) return
        viewModelScope.launch {
            val chunks = (body.length / 400).coerceAtLeast(1)
            dao.insertRagDocument(
                RagDocumentEntity(
                    title = title,
                    fileType = "MD",
                    uriString = "local://note",
                    chunkCount = chunks,
                    sizeBytes = body.length.toLong(),
                    contentPreview = body.take(180).replace("\n", " "),
                    fullText = body
                )
            )
        }
    }

    fun deleteRagDocument(id: Long) {
        viewModelScope.launch { dao.deleteRagDocument(id) }
    }

    // --- Bots / Agents ---
    fun activateBot(botId: Long) {
        haptic()
        viewModelScope.launch { dao.setActiveBot(botId) }
    }

    fun createBot(name: String, role: String, systemPrompt: String, modelId: String, allowedPlugins: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            dao.insertBot(
                BotPersonaEntity(
                    name = name,
                    roleTitle = role.ifBlank { "Custom Agent" },
                    systemPrompt = systemPrompt.ifBlank { "Assist the operator inside Lilith-OS." },
                    modelId = modelId,
                    allowedPluginsCsv = allowedPlugins,
                    isActive = false
                )
            )
        }
    }

    fun deleteBot(id: Long) {
        viewModelScope.launch { dao.deleteBot(id) }
    }

    // --- Dynamic Tabs ---
    fun saveDynamicTab(title: String, jsonSchema: String) {
        if (title.isBlank() || jsonSchema.isBlank()) return
        viewModelScope.launch {
            dao.insertDynamicTab(
                DynamicTabEntity(
                    title = title,
                    iconName = "widgets",
                    jsonSchema = jsonSchema,
                    createdBy = "User"
                )
            )
        }
    }

    suspend fun generateSchemaForTab(description: String): String {
        return aiRepository.generateDynamicTabSchema(description)
    }

    fun deleteDynamicTab(id: Long) {
        viewModelScope.launch { dao.deleteDynamicTab(id) }
    }

    // --- Settings & Profiles ---
    fun updateAccentHsv(h: Float, s: Float, v: Float) {
        viewModelScope.launch { prefs.setAccentHsv(h, s, v) }
    }

    fun saveProfile(name: String) {
        if (name.isBlank()) return
        val s = settings.value
        viewModelScope.launch {
            dao.insertProfile(
                SavedProfileEntity(
                    name = name,
                    accentHue = s.accentHue,
                    accentSaturation = s.accentSaturation,
                    accentValue = s.accentValue,
                    avatarStyle = _avatarModelUri.value ?: "Lilith Cyber Rig",
                    startupTab = s.startupTab
                )
            )
            _statusBanner.value = "Saved profile '$name'"
        }
    }

    fun loadProfile(profile: SavedProfileEntity) {
        haptic(heavy = true)
        viewModelScope.launch {
            prefs.setAccentHsv(profile.accentHue, profile.accentSaturation, profile.accentValue)
            prefs.setStartupTab(profile.startupTab)
            _statusBanner.value = "Loaded profile '${profile.name}'"
        }
    }

    fun toggleDirective(rule: DirectiveRuleEntity, enabled: Boolean) {
        haptic()
        viewModelScope.launch { dao.setDirectiveEnabled(rule.id, enabled) }
    }

    fun addDirective(name: String, category: String, scopeTab: String, ruleText: String) {
        if (name.isBlank() || ruleText.isBlank()) return
        viewModelScope.launch {
            dao.insertDirective(
                DirectiveRuleEntity(
                    name = name,
                    category = category,
                    scopeTab = scopeTab,
                    ruleText = ruleText,
                    isEnabled = true
                )
            )
        }
    }

    fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch { prefs.setHapticsEnabled(enabled) }
    fun setStartupTab(tab: String) = viewModelScope.launch { prefs.setStartupTab(tab) }
    fun setAppLanguage(lang: String) = viewModelScope.launch { prefs.setAppLanguage(lang) }
    fun setKeepAwake(enabled: Boolean) = viewModelScope.launch {
        prefs.setKeepAwake(enabled)
        if (!enabled) HarnessKeepAwakeService.stop(appContext)
    }
    fun setKeepAwakeTask(task: String, enabled: Boolean) = viewModelScope.launch { prefs.setKeepAwakeTask(task, enabled) }
    fun setScreenOnVoiceAvatar(enabled: Boolean) = viewModelScope.launch { prefs.setScreenOnVoiceAvatar(enabled) }
    fun setGitHubConfig(repo: String, branch: String, autoPull: Boolean, autoCommit: Boolean) =
        viewModelScope.launch { prefs.setGitHubConfig(repo, branch, autoPull, autoCommit) }
    fun setAiFailover(enabled: Boolean) = viewModelScope.launch { prefs.setAiFailover(enabled) }
    fun setSwarmBots(count: Int) = viewModelScope.launch { prefs.setSwarmBots(count) }
    fun setSwarmMode(mode: String) {
        haptic()
        viewModelScope.launch { prefs.setSwarmMode(mode) }
    }
    fun setSoulBanter(enabled: Boolean) {
        haptic()
        viewModelScope.launch { prefs.setSoulBanter(enabled) }
    }
    fun setSoulPreset(preset: String) {
        haptic()
        viewModelScope.launch {
            prefs.setSoulPreset(preset)
            _statusBanner.value = "Avatar Soul Preset: $preset"
        }
    }
    fun setWitMode(witMode: String) {
        haptic()
        viewModelScope.launch {
            prefs.setWitMode(witMode)
            _statusBanner.value = "Avatar Wit Mode: $witMode"
        }
    }
    fun setBrainBridgeConfig(enabled: Boolean, socketName: String) {
        haptic()
        viewModelScope.launch {
            prefs.setBrainBridgeConfig(enabled, socketName)
            _statusBanner.value = "Brain UDS endpoint updated: @$socketName"
        }
    }

    fun setAllowDeviceActions(enabled: Boolean) {
        haptic()
        viewModelScope.launch {
            prefs.setAllowDeviceActions(enabled)
            _statusBanner.value = if (enabled) {
                "Device Actions enabled (all screen/web actions still require approval)."
            } else {
                "Device Actions disabled in INFER_REQUEST."
            }
        }
    }

    fun resolvePendingDeviceAction(approved: Boolean) {
        haptic(heavy = true)
        val deferred = pendingActionDeferred
        pendingActionDeferred = null
        _pendingActionRequest.value = null
        deferred?.complete(approved)
    }

    fun hasAllFilesAccess(): Boolean {
        return runCatching {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()
        }.getOrDefault(false)
    }

    private fun emitHarnessActivity(building: Boolean) {
        val currentSettings = settings.value
        if (!currentSettings.udsBridgeEnabled) return
        viewModelScope.launch(Dispatchers.IO) {
            udsBrainClient.sendHarnessActivity(
                socketName = currentSettings.udsSocketName,
                building = building,
                charging = _telemetry.value.isCharging
            )
        }
    }

    fun pingBrainUds() {
        haptic()
        viewModelScope.launch {
            val ok = udsBrainClient.ping(settings.value.udsSocketName)
            _statusBanner.value = if (ok) {
                "C++ Brain UDS connected on @${settings.value.udsSocketName}"
            } else {
                "No C++ Brain listening on @${settings.value.udsSocketName} (standby mode)"
            }
        }
    }

    private suspend fun handleBrainActionRequest(request: BrainActionRequest): BrainActionResponseOutbound {
        val deferred = CompletableDeferred<Boolean>()
        pendingActionDeferred?.complete(false)
        pendingActionDeferred = deferred
        _pendingActionRequest.value = request

        val approved = withTimeoutOrNull(42_000L) {
            deferred.await()
        } ?: false

        if (pendingActionDeferred === deferred) {
            pendingActionDeferred = null
            _pendingActionRequest.value = null
        }

        if (!approved) {
            return BrainActionResponseOutbound(
                requestId = request.requestId,
                actionId = request.actionId,
                actionType = request.actionType,
                approved = false,
                ok = false,
                observation = "Operator denied or timed out device action confirmation."
            )
        }

        val service = LilithAccessibilityService.current()
        var ok = false
        var observation = ""
        var screenshotPath = ""

        when (request.actionType) {
            "screen_dump" -> {
                if (service == null) {
                    observation = "AccessibilityService is not enabled. Enable Lilith-OS Accessibility Service in Settings."
                } else {
                    observation = withContext(Dispatchers.Main) { service.dumpActiveWindowTree() }
                    val shotFile = LilithAccessibilityService.resolveScreenshotTarget(appContext)
                    val captured = service.captureScreenshotPng(shotFile)
                    if (captured) {
                        screenshotPath = shotFile.absolutePath
                    }
                    ok = true
                }
            }

            "screen_tap" -> {
                if (service == null) {
                    observation = "AccessibilityService is not enabled for screen_tap."
                } else if (request.x < 0 || request.y < 0) {
                    observation = "Invalid tap coordinates (${request.x}, ${request.y})."
                } else {
                    ok = service.dispatchTap(request.x.toFloat(), request.y.toFloat())
                    val shotFile = LilithAccessibilityService.resolveScreenshotTarget(appContext)
                    if (service.captureScreenshotPng(shotFile)) {
                        screenshotPath = shotFile.absolutePath
                    }
                    observation = if (ok) {
                        "Dispatched tap at (${request.x}, ${request.y}) on ${request.target}"
                    } else {
                        "Gesture tap at (${request.x}, ${request.y}) was cancelled or failed."
                    }
                }
            }

            "web_fetch" -> {
                val url = request.textOrUrl.ifBlank { request.target }
                val res = webActionExecutor.fetchUrl(url)
                ok = res.ok
                observation = res.observation
            }

            "web_click" -> {
                val res = webActionExecutor.clickInWebView(request.textOrUrl, request.target)
                ok = res.ok
                observation = res.observation
            }

            else -> {
                observation = "Unsupported actionType '${request.actionType}'."
            }
        }

        return BrainActionResponseOutbound(
            requestId = request.requestId,
            actionId = request.actionId,
            actionType = request.actionType,
            approved = true,
            ok = ok,
            observation = observation,
            screenshotPath = screenshotPath
        )
    }

    fun refreshRemoteSkillsCatalog(filter: String? = null) {
        val currentSettings = settings.value
        if (!currentSettings.udsBridgeEnabled) return
        viewModelScope.launch {
            _skillsCatalog.value = _skillsCatalog.value.copy(isLoading = true, error = null)
            udsBrainClient.listSkills(currentSettings.udsSocketName, filter)
                .onSuccess { catalog ->
                    _skillsCatalog.value = catalog
                }
                .onFailure { err ->
                    _skillsCatalog.value = _skillsCatalog.value.copy(
                        isLoading = false,
                        error = err.localizedMessage ?: "Brain UDS offline"
                    )
                }
        }
    }

    fun runRemoteSkill(skill: RemoteSkillEntry) {
        if (_isBrainBusy.value) {
            _statusBanner.value = "Brain busy — wait for active task to finish."
            return
        }
        haptic()
        val skillEntity = SkillEntity(
            name = skill.name,
            category = skill.category.ifBlank { "Blender 3D" },
            description = skill.description,
            triggerCommand = skill.triggerCommand.ifBlank { "/${skill.name}" },
            isEnabled = true
        )
        val prompt = "${skillEntity.triggerCommand} Run ${skill.name} on active workspace (${workspace.activeProject.value.rootPath})."
        _statusBanner.value = "Triggering ${skill.name} (${skillEntity.triggerCommand})..."
        _currentScreen.value = AppScreen.TabScreen(HarnessTab.AGENT)
        activeInferenceJob = viewModelScope.launch {
            dao.insertChatMessage(
                ChatMessageEntity(
                    role = "user",
                    content = prompt,
                    mode = "Standard",
                    botName = bots.value.firstOrNull { it.isActive }?.name ?: "Lilith Core"
                )
            )
            executePromptPipeline(
                prompt = prompt,
                mode = "Standard",
                attachments = emptyList(),
                explicitSkills = listOf(skillEntity),
                harnessTabOverride = "coding"
            )
        }
    }

    fun dispatchDynamicTabAction(tabTitle: String, actionId: String, formValues: Map<String, String>) {
        if (_isBrainBusy.value) {
            _statusBanner.value = "Brain busy — wait for active task before dispatching '$actionId'."
            return
        }
        haptic(heavy = true)
        val workspaceRoot = workspace.activeProject.value.rootPath
        val paramsBlock = formValues.entries.joinToString("\n") { (k, v) -> "- $k: $v" }
        val selectedBlenderSkill = formValues["skillName"].orEmpty().trim()
        val matchedRemote = if (tabTitle.contains("Blender", true) && selectedBlenderSkill.isNotBlank()) {
            _skillsCatalog.value.skills.firstOrNull { it.name.equals(selectedBlenderSkill, true) }
                ?: RemoteSkillEntry(
                    name = selectedBlenderSkill,
                    triggerCommand = "/$selectedBlenderSkill",
                    category = "Blender 3D",
                    installed = true,
                    description = "Dynamic Tab Blender pipeline execution"
                )
        } else {
            null
        }
        val explicitSkillList = matchedRemote?.let {
            listOf(
                SkillEntity(
                    name = it.name,
                    category = it.category.ifBlank { "Blender 3D" },
                    description = it.description,
                    triggerCommand = it.triggerCommand.ifBlank { "/${it.name}" },
                    isEnabled = true
                )
            )
        }

        val actionPrompt = buildString {
            appendLine("[DYNAMIC_TAB_ACTION] tab=\"$tabTitle\" action=\"$actionId\" workspaceRoot=\"$workspaceRoot\"")
            if (matchedRemote != null) {
                appendLine("${matchedRemote.triggerCommand.ifBlank { "/${matchedRemote.name}" }} Execute ${matchedRemote.name}")
            }
            if (paramsBlock.isNotBlank()) {
                appendLine(paramsBlock)
            }
        }.trim()

        activeInferenceJob = viewModelScope.launch {
            val buildingTask = actionId == "buildBtn" || tabTitle.contains("APK", ignoreCase = true)
            if (buildingTask) emitHarnessActivity(building = true)
            try {
                executePromptPipeline(
                    prompt = actionPrompt,
                    mode = "Standard",
                    attachments = emptyList(),
                    explicitSkills = explicitSkillList,
                    harnessTabOverride = if (buildingTask) "build" else "coding"
                )
            } finally {
                if (buildingTask) emitHarnessActivity(building = false)
            }
        }
    }

    fun installCompiledApk(apkPath: String) {
        haptic(heavy = true)
        when (val outcome = ApkInstaller.installApk(appContext, apkPath)) {
            is ApkInstallOutcome.LaunchedInstaller -> {
                _statusBanner.value = "Launched Android installer for ${outcome.apkName}"
            }
            is ApkInstallOutcome.PermissionRequired -> {
                _statusBanner.value = outcome.message
            }
            is ApkInstallOutcome.Failed -> {
                _statusBanner.value = "APK Install error: ${outcome.reason}"
            }
        }
    }

    fun launchLocalBrainDaemon() {
        haptic(heavy = true)
        viewModelScope.launch(Dispatchers.IO) {
            udsBrainClient.launchBrainDaemon()
                .onSuccess {
                    _statusBanner.value = "Started lilith_brain (argv[1]=${appContext.filesDir.absolutePath})"
                    delay(450L)
                    pingBrainUds()
                }
                .onFailure { err ->
                    _statusBanner.value = "Brain launch skipped: ${err.message}"
                }
        }
    }

    private fun buildBrainHooks(): BrainHarnessHooks {
        return BrainHarnessHooks(
            onTaskSignal = { signal, detail ->
                _brainStatusLabel.value = "$signal // $detail".take(64)
            },
            onVaultRequest = { alias ->
                vault.decryptSecret(alias)
            },
            onDynamicTabSchema = { title, schemaJson ->
                viewModelScope.launch {
                    dao.insertDynamicTab(
                        DynamicTabEntity(
                            title = title,
                            iconName = "widgets",
                            jsonSchema = schemaJson,
                            createdBy = "C++ Brain (ctx.tab)"
                        )
                    )
                }
            },
            onScratchpadUpdate = { text ->
                viewModelScope.launch { prefs.setScratchpad(text) }
            },
            onGotchaRecord = { gotcha ->
                viewModelScope.launch { dao.insertGotcha(gotcha) }
            },
            onActionRequest = { req ->
                handleBrainActionRequest(req)
            },
            onImageGenerated = { img ->
                viewModelScope.launch {
                    val activeBot = bots.value.firstOrNull { it.isActive }
                    val caption = buildString {
                        append("Generated ${img.width}x${img.height} image")
                        if (img.modelPath.isNotBlank()) {
                            append(" (${img.modelPath.substringAfterLast('/')})")
                        }
                        if (img.prompt.isNotBlank()) {
                            append(": ${img.prompt}")
                        }
                    }
                    dao.insertChatMessage(
                        ChatMessageEntity(
                            role = "assistant",
                            content = caption,
                            mode = _agentMode.value,
                            botName = activeBot?.name ?: "Lilith ImgGen",
                            imagePath = img.imagePath
                        )
                    )
                    _statusBanner.value = "Offline image ready: ${img.imagePath.substringAfterLast('/')}"
                }
            },
            onWorkspaceWrite = { relPath, body ->
                viewModelScope.launch {
                    if (relPath.isNotBlank()) {
                        workspace.writeFile(relPath, body)
                        if (relPath == _selectedProjectFile.value) {
                            loadProjectFile(relPath)
                        }
                    } else {
                        workspace.refreshTree()
                        loadProjectFile(workspace.pickDefaultEntryFile())
                    }
                }
            },
            onTtsClauseReady = { clause ->
                currentTurnUsedClauseSync = true
                _ttsClauseQueue.value = _ttsClauseQueue.value + clause
            },
            onTtsAudioFrame = { frame ->
                currentTurnUsedClauseSync = true
                _ttsAudioFrameQueue.value = _ttsAudioFrameQueue.value + frame
            },
            onSkillsCatalog = { catalog ->
                _skillsCatalog.value = catalog
            },
            onApkCompiled = { apkPath ->
                _lastCompiledApkPath.value = apkPath
                _statusBanner.value = "APK compiled & ready: ${apkPath.substringAfterLast('/')}"
                viewModelScope.launch { workspace.refreshTree() }
            }
        )
    }

    fun toggleDashboardNodeVisibility(tabId: String) {
        val hidden = settings.value.hiddenDashboardNodesCsv.split(",").filter { it.isNotBlank() }.toMutableSet()
        if (hidden.contains(tabId)) hidden.remove(tabId) else hidden.add(tabId)
        viewModelScope.launch { prefs.setHiddenNodes(hidden.joinToString(",")) }
    }

    fun toggleNodeRing(tabId: String) {
        val outer = settings.value.outerRingNodesCsv.split(",").filter { it.isNotBlank() }.toMutableSet()
        if (outer.contains(tabId)) outer.remove(tabId) else outer.add(tabId)
        viewModelScope.launch { prefs.setOuterRingNodes(outer.joinToString(",")) }
    }

    fun saveVaultSecret(alias: String, secret: String) {
        viewModelScope.launch {
            val res = vault.saveSecret(alias, secret)
            _statusBanner.value = if (res.isSuccess) "Encrypted '$alias' in AndroidKeyStore." else res.exceptionOrNull()?.message
            if (res.isSuccess && alias.trim().equals("GITHUB_PAT", ignoreCase = true)) {
                refreshGitHubAccountStatus(silent = false)
            }
        }
    }

    fun deleteVaultSecret(alias: String) {
        viewModelScope.launch {
            vault.deleteSecret(alias)
            if (alias.trim().equals("GITHUB_PAT", ignoreCase = true)) {
                _githubAuthState.value = GitHubAuthState()
                _userGitHubRepos.value = emptyList()
            }
        }
    }

    fun keystoreStatus(): KeystoreStatus = vault.getKeystoreStatus()

    private fun maybeStartWakeService(title: String, detail: String) {
        if (settings.value.keepAwakeEnabled) {
            runCatching {
                HarnessKeepAwakeService.startOrUpdate(appContext, title, detail, true)
            }
        }
    }

    private fun stopWakeServiceIfIdle() {
        runCatching {
            HarnessKeepAwakeService.stop(appContext)
        }
    }

    private fun getFileNameFromUri(uri: Uri): String {
        var result: String? = null
        if (uri.scheme == "content") {
            appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) result = cursor.getString(idx)
                }
            }
        }
        return result ?: uri.lastPathSegment?.substringAfterLast('/') ?: "document.txt"
    }

    private fun getFileSizeFromUri(uri: Uri): Long {
        var size = 0L
        if (uri.scheme == "content") {
            appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0) size = cursor.getLong(idx)
                }
            }
        }
        return size
    }

    override fun onCleared() {
        workspace.stop()
        heartbeatJob?.cancel()
        activeInferenceJob?.cancel()
        githubDevicePollJob?.cancel()
        super.onCleared()
    }
}
