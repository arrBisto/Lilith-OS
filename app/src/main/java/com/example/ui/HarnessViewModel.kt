package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiRepository
import com.example.data.ai.AiRequestContext
import com.example.data.ai.AvatarVoiceCatalog
import com.example.data.ai.BrainActionRequest
import com.example.data.ai.BrainActionResponseOutbound
import com.example.data.ai.BrainConnectionState
import com.example.data.ai.BrainDiagnosticsStatus
import com.example.data.ai.BrainGeneratedImageEvent
import com.example.data.ai.BrainHarnessHooks
import com.example.data.ai.BrainLinkStatus
import com.example.data.ai.BrainProcessManager
import com.example.data.ai.ChatAttachment
import com.example.data.ai.CloudLlmClient
import com.example.data.ai.HybridBrainAiRepository
import com.example.data.ai.OnlineProvider
import com.example.data.ai.OnlineTokenPoolManager
import com.example.data.ai.OnlineTokenPoolSummary
import com.example.data.ai.ProviderLiveProbe
import com.example.data.ai.RemoteSkillEntry
import com.example.data.ai.SkillsCatalogState
import com.example.data.ai.TtsAudioFrameEvent
import com.example.data.ai.TtsClauseEvent
import com.example.data.ai.UnixDomainBrainClient
import com.example.data.github.GitHubCommitWrapper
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
import com.example.data.workspace.SafPathResolver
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
import kotlinx.coroutines.flow.combine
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
    private val onlineTokenPoolManager = OnlineTokenPoolManager()
    private val cloudLlmClient = CloudLlmClient(vault)
    val brainConnectionState: StateFlow<BrainConnectionState> = udsBrainClient.connectionState
    val aiRepository: AiRepository = HybridBrainAiRepository(
        udsClient = udsBrainClient,
        hooksProvider = ::buildBrainHooks,
        cloudLlmClient = cloudLlmClient,
        brainDiagProvider = { brainProcessManager.logs.value.lastOrNull().orEmpty() }
    )

    private val brainProcessManager = BrainProcessManager(
        context = appContext,
        scope = viewModelScope,
        onDaemonLine = { line, isError ->
            _terminalLines.value = (_terminalLines.value + TerminalLine(text = line, isError = isError)).takeLast(140)
        },
        onUnexpectedExit = { exitCode, tailLogs ->
            viewModelScope.launch {
                dao.insertGotcha(
                    GotchaEntity(
                        title = "lilith_brain Daemon Exited (code $exitCode)",
                        errorSignature = "BRAIN_EXIT_$exitCode",
                        rootCause = tailLogs.ifBlank { "Native daemon terminated unexpectedly." },
                        mitigationRule = "Inspect 'brain-logs' in Proot Terminal and verify argv[1] data directory / model files.",
                        sourceTab = "Brain Daemon",
                        severity = "HIGH"
                    )
                )
            }
        }
    )
    val brainLogs: StateFlow<List<String>> = brainProcessManager.logs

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

    private val _brainDiagnostics = MutableStateFlow(BrainDiagnosticsStatus())
    val brainDiagnostics: StateFlow<BrainDiagnosticsStatus> = _brainDiagnostics.asStateFlow()

    private val _providerLiveProbes = MutableStateFlow<Map<OnlineProvider, ProviderLiveProbe>>(emptyMap())
    private val _isRefreshingOnlineTokens = MutableStateFlow(false)
    val onlineTokenPool: StateFlow<OnlineTokenPoolSummary> = combine(
        models,
        vault.entries,
        _providerLiveProbes,
        _isRefreshingOnlineTokens
    ) { modelList, vaultList, probes, refreshing ->
        OnlineTokenPoolManager.buildSummary(
            models = modelList,
            vaultEntries = vaultList,
            probes = probes,
            isRefreshing = refreshing
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), OnlineTokenPoolSummary())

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

    private val githubSyncCoordinator = GitHubSyncCoordinator(
        scope = viewModelScope,
        githubRepo = githubRepo,
        vault = vault,
        workspace = workspace,
        prefs = prefs,
        settingsProvider = { settings.value },
        onStatusBanner = { _statusBanner.value = it },
        onEmitActivity = ::emitHarnessActivity,
        onLoadDefaultFile = { loadProjectFile(workspace.pickDefaultEntryFile()) },
        onHaptic = ::haptic
    )

    val githubFeed: StateFlow<GitHubFeedState> = githubSyncCoordinator.githubFeed
    val userGitHubRepos: StateFlow<List<GitHubUserRepoItem>> = githubSyncCoordinator.userGitHubRepos
    val isGitHubSyncBusy: StateFlow<Boolean> = githubSyncCoordinator.isGitHubSyncBusy
    val githubAuthState: StateFlow<GitHubAuthState> = githubSyncCoordinator.githubAuthState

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
    private var skipAutoSelectAvatarOnce: Boolean = false

    init {
        refreshTelemetryLoop()
        viewModelScope.launch {
            val initialSettings = runCatching { withContext(Dispatchers.IO) { prefs.settingsFlow.first() } }
                .getOrDefault(HarnessSettingsState())
            if (initialSettings.activeProjectId != "lilith_core") {
                workspace.switchProject(initialSettings.activeProjectId)
            }
            if (initialSettings.selectedAvatarPath.isNotBlank()) {
                if (initialSettings.avatarLoadPending) {
                    skipAutoSelectAvatarOnce = true
                    prefs.setAvatarLoadPending(false)
                    prefs.setSelectedAvatarPath("")
                    _avatarModelUri.value = null
                    _statusBanner.value = "Skipped last 3D avatar after unexpected close; using Hologram Rig"
                } else {
                    val restoredValid = withContext(Dispatchers.IO) {
                        initialSettings.selectedAvatarPath.startsWith("content://") ||
                            File(initialSettings.selectedAvatarPath).let { it.exists() && it.canRead() }
                    }
                    if (restoredValid) {
                        _avatarModelUri.value = initialSettings.selectedAvatarPath
                    }
                }
            }
            loadProjectFile(workspace.pickDefaultEntryFile())
            withContext(Dispatchers.IO) {
                brainProcessManager.stageBundledAssetsIfPresent()
                SafPathResolver.pruneDirectory(File(appContext.filesDir, "uploads"))
            }
            val storedPat = runCatching { withContext(Dispatchers.IO) { vault.decryptSecret("GITHUB_PAT") } }
                .getOrNull()
            if (!storedPat.isNullOrBlank()) {
                refreshGitHubAccountStatus(silent = true)
            }
            if (initialSettings.udsBridgeEnabled) {
                launch(Dispatchers.IO) {
                    val connected = ensureBrainConnected(
                        socketName = initialSettings.udsSocketName,
                        allowAutoLaunch = initialSettings.autoLaunchBrainOnStartup
                    )
                    _brainStatusLabel.value = when {
                        connected -> "UDS Live (@${initialSettings.udsSocketName})"
                        brainProcessManager.resolveBinaryPath() == null -> "Standby: Brain binary missing"
                        else -> {
                            val tail = brainProcessManager.logs.value.lastOrNull()?.take(48)
                            if (!tail.isNullOrBlank()) "Standby: $tail" else "Standby: UDS not bound"
                        }
                    }
                }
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
        SafPathResolver.takePersistableReadPermission(appContext, uri)
        val resolvedPath = SafPathResolver.resolveTreeUriToPath(appContext, uri)
        viewModelScope.launch {
            when (type) {
                "models" -> {
                    prefs.setModelsDir(resolvedPath)
                    scanLocalModelsDirectory()
                }
                "avatars" -> {
                    prefs.setAvatarsDir(resolvedPath)
                    refreshAvailableAvatars()
                }
                "extensions" -> prefs.setExtensionsDir(resolvedPath)
            }
            _wizardLogs.value = _wizardLogs.value + "[MAP] $type -> $resolvedPath"
            _statusBanner.value = "Mapped $type directory: $resolvedPath"
        }
    }

    fun runSetupBootstrap(initialApiKeyName: String, initialApiKeyValue: String) {
        if (_wizardBusy.value) return
        viewModelScope.launch {
            _wizardBusy.value = true
            _wizardLogs.value = emptyList()
            emitHarnessActivity(building = true)
            try {
                fun appendLog(line: String) {
                    _wizardLogs.value = _wizardLogs.value + line
                }

                val currentSettings = settings.value
                appendLog("[INIT] Arch=${Build.SUPPORTED_ABIS.firstOrNull() ?: "aarch64"} | Device=${Build.MANUFACTURER} ${Build.MODEL}")
                delay(120L)

                val allFilesOk = hasAllFilesAccess()
                appendLog(
                    if (allFilesOk) "[STORAGE] All Files Access (MANAGE_EXTERNAL_STORAGE): GRANTED"
                    else "[STORAGE] All Files Access: NOT GRANTED (offline GGUF/APK writes limited to app storage)"
                )

                val ks = vault.getKeystoreStatus()
                appendLog("[VAULT] ${ks.algorithm} • Key generated=${ks.keyGenerated}")

                if (initialApiKeyName.isNotBlank() && initialApiKeyValue.isNotBlank()) {
                    val res = vault.saveSecret(initialApiKeyName, initialApiKeyValue)
                    appendLog(
                        if (res.isSuccess) "[VAULT] Encrypted '$initialApiKeyName' stored in AndroidKeyStore."
                        else "[VAULT] Error: ${res.exceptionOrNull()?.message}"
                    )
                }

                val stagedNow = withContext(Dispatchers.IO) {
                    brainProcessManager.stageBundledAssetsIfPresent()
                }
                if (stagedNow.isNotEmpty()) {
                    appendLog("[ASSETS] Extracted bundled ${stagedNow.joinToString(", ")} to ${appContext.filesDir.absolutePath}")
                }

                val fsReport = withContext(Dispatchers.IO) {
                    val dataDir = appContext.filesDir
                    val prootCandidates = listOf(
                        File(dataDir, "setup_wizard_proot.sh"),
                        File(dataDir, "scripts/setup_wizard_proot.sh"),
                        File(dataDir, "bin/proot"),
                        File(dataDir, "proot")
                    )
                    val assetTargets = listOf(
                        "cacert.pem" to listOf(File(dataDir, "cacert.pem"), File(dataDir, "ssl/cacert.pem")),
                        "whisper.cpp" to listOf(File(dataDir, "whisper"), File(dataDir, "models/ggml-base.en.bin")),
                        "kokoro-tts" to listOf(File(dataDir, "kokoro-en-v0_19"), File(dataDir, "tts/kokoro-en-v0_19")),
                        "silero_vad.onnx" to listOf(File(dataDir, "silero_vad.onnx"), File(dataDir, "vad/silero_vad.onnx")),
                        "sqlite-vec" to listOf(File(dataDir, "sqlite-vec"), File(dataDir, "lib/vec0.so")),
                        "tree-sitter" to listOf(File(dataDir, "tree-sitter"), File(dataDir, "lib/libtree-sitter.so")),
                        "godot_blender_rag.jsonl" to listOf(File(dataDir, "rag/godot_blender_rag.jsonl")),
                        "blender-skills" to listOf(File(dataDir, "skills/blender-skills"))
                    )
                    val modelsDir = File(
                        currentSettings.modelsDirUri.takeIf { it.startsWith("/") }
                            ?: "/storage/emulated/0/Download/Ai offline models"
                    )
                    val ggufs = if (modelsDir.exists() && modelsDir.canRead()) {
                        modelsDir.listFiles()?.filter { it.isFile && it.extension.equals("gguf", true) }.orEmpty()
                    } else emptyList()

                    val avatarsDir = File(
                        currentSettings.avatarsDirUri.takeIf { it.startsWith("/") }
                            ?: "/storage/emulated/0/Download/vrm models"
                    )
                    val avatars = if (avatarsDir.exists() && avatarsDir.canRead()) {
                        avatarsDir.walkTopDown()
                            .maxDepth(3)
                            .onEnter { !it.name.startsWith(".") }
                            .filter { it.isFile && it.extension.lowercase() in setOf("vrm", "glb", "gltf") }
                            .toList()
                    } else emptyList()

                    val brainBin = brainProcessManager.resolveBinaryPath()
                    Triple(
                        Pair(prootCandidates.firstOrNull { it.exists() }, assetTargets),
                        Pair(ggufs, avatars),
                        brainBin
                    )
                }

                val (prootAndAssets, modelsAndAvatars, brainBinary) = fsReport
                val (prootHit, assetTargets) = prootAndAssets
                appendLog(
                    if (prootHit != null) "[PROOT] Distro '${currentSettings.prootDistro}' found: ${prootHit.absolutePath}"
                    else "[PROOT] '${currentSettings.prootDistro}' script not yet staged in ${appContext.filesDir.absolutePath}"
                )

                val presentAssets = assetTargets.filter { (_, paths) -> paths.any { it.exists() } }.map { it.first }
                val missingAssets = assetTargets.filter { (_, paths) -> paths.none { it.exists() } }.map { it.first }
                appendLog("[ASSETS] Present=${presentAssets.ifEmpty { listOf("none") }.joinToString(", ")}")
                if (missingAssets.isNotEmpty()) {
                    appendLog("[ASSETS] Pending Proot Setup Wizard: ${missingAssets.joinToString(", ")}")
                }

                val (ggufs, avatars) = modelsAndAvatars
                appendLog("[MODELS] Found ${ggufs.size} .gguf file(s) in ${currentSettings.modelsDirUri}")
                appendLog("[AVATARS] Found ${avatars.size} .vrm/.glb/.gltf file(s) in ${currentSettings.avatarsDirUri}")

                val udsLive = if (currentSettings.udsBridgeEnabled) {
                    withContext(Dispatchers.IO) {
                        ensureBrainConnected(
                            socketName = currentSettings.udsSocketName,
                            allowAutoLaunch = currentSettings.autoLaunchBrainOnStartup
                        )
                    }
                } else false

                appendLog(
                    when {
                        udsLive -> "[BRAIN] Live C++ Brain verified on @${currentSettings.udsSocketName}"
                        brainBinary != null -> "[BRAIN] Binary staged at $brainBinary (standby until UDS socket binds)"
                        else -> "[BRAIN] C++ Brain binary not bundled yet — fallback sample engine active"
                    }
                )
                appendLog("[DONE] Preflight checks complete. Opening 3D Radial Dashboard...")
                delay(350L)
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
            SafPathResolver.copyUriToAppSubdir(
                context = appContext,
                uri = uri,
                subdir = "uploads",
                prefixTimestamp = true,
                enforceImageCap = enforceImageCap
            )
        }
    }

    fun attachPhoto(uri: Uri?) {
        if (uri == null) return
        haptic()
        viewModelScope.launch {
            val rawName = withContext(Dispatchers.IO) { SafPathResolver.getDisplayName(appContext, uri) }
            val resolvedPath = resolveSafUriToLocalPath(uri, enforceImageCap = true)
            val size = withContext(Dispatchers.IO) {
                if (resolvedPath.isNotBlank()) File(resolvedPath).length() else SafPathResolver.getFileSize(appContext, uri)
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
                val fileName = SafPathResolver.getDisplayName(appContext, uri)
                val fileSize = if (resolvedPath.isNotBlank()) File(resolvedPath).length() else SafPathResolver.getFileSize(appContext, uri)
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
        val isSelectedOnlineModel = models.value.firstOrNull { it.id == activeModel }
            ?.provider?.equals("Online API", ignoreCase = true) == true
        if (currentSettings.udsBridgeEnabled &&
            brainConnectionState.value.status != BrainLinkStatus.CONNECTED &&
            !isSelectedOnlineModel
        ) {
            withContext(Dispatchers.IO) {
                ensureBrainConnected(
                    socketName = currentSettings.udsSocketName,
                    allowAutoLaunch = currentSettings.autoLaunchBrainOnStartup
                )
            }
        }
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

        val voiceOption = AvatarVoiceCatalog.resolve(currentSettings.avatarVoiceId)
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
            voiceGender = voiceOption.voiceGender,
            ttsSpeakerId = voiceOption.speakerId,
            lilithNsfw = currentSettings.lilithNsfwEnabled,
            activeProjectName = currentProject.name,
            workspaceRoot = currentProject.rootPath,
            scratchpad = currentSettings.activeScratchpad,
            swarmMode = currentSettings.swarmMode,
            aiFailoverEnabled = currentSettings.aiFailoverEnabled,
            soulBanterEnabled = currentSettings.soulBanterEnabled || currentSettings.lilithNsfwEnabled,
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
        if (!next) {
            _voiceAmplitude.value = 0.12f
        }
    }

    fun updateVoiceListeningState(listening: Boolean, amplitude: Float? = null) {
        _isVoiceListening.value = listening
        if (amplitude != null) {
            _voiceAmplitude.value = amplitude.coerceIn(0.10f, 1.0f)
        } else if (!listening) {
            _voiceAmplitude.value = 0.12f
        }
    }

    fun submitVoiceUtterance(utterance: String) {
        val clean = utterance.trim()
        if (clean.isEmpty()) return
        _isVoiceListening.value = false
        _voiceAmplitude.value = 0.12f
        activeInferenceJob?.cancel()
        activeInferenceJob = viewModelScope.launch {
            val activeBot = bots.value.firstOrNull { it.isActive }
            val mode = _agentMode.value
            dao.insertChatMessage(
                ChatMessageEntity(
                    role = "user",
                    content = clean,
                    mode = mode,
                    botName = activeBot?.name ?: "Lilith Core"
                )
            )
            executePromptPipeline(
                prompt = clean,
                mode = mode,
                attachments = emptyList(),
                emitAvatarSpeechTurn = true,
                harnessTabOverride = "avatar_chat"
            )
        }
    }

    // --- Avatar Mode, Filament 3D & Voice Chat ---
    fun setAvatarModelUri(uri: Uri?) {
        if (uri == null) return
        SafPathResolver.takePersistableReadPermission(appContext, uri)
        viewModelScope.launch {
            val (label, resolvedPath) = withContext(Dispatchers.IO) {
                val displayName = SafPathResolver.getDisplayName(appContext, uri)
                val isExternalGltf = displayName.endsWith(".gltf", ignoreCase = true)
                val directReadable = if (isExternalGltf) {
                    SafPathResolver.resolveReadableFilePath(appContext, uri)
                } else {
                    null
                }
                val resolved = if (!directReadable.isNullOrBlank()) {
                    directReadable
                } else {
                    SafPathResolver.copyUriToAppSubdir(
                        context = appContext,
                        uri = uri,
                        subdir = "lilith_os/avatars",
                        prefixTimestamp = false,
                        enforceImageCap = false
                    ).ifBlank { uri.toString() }
                }
                displayName to resolved
            }
            skipAutoSelectAvatarOnce = false
            prefs.setAvatarLoadPending(true)
            prefs.setSelectedAvatarPath(resolvedPath)
            _avatarModelUri.value = resolvedPath
            refreshAvailableAvatars()
            _statusBanner.value = "Loaded & saved avatar model: $label"
        }
    }

    fun selectAvatarPath(pathOrUri: String?) {
        haptic()
        skipAutoSelectAvatarOnce = pathOrUri.isNullOrBlank()
        viewModelScope.launch {
            prefs.setAvatarLoadPending(!pathOrUri.isNullOrBlank())
            prefs.setSelectedAvatarPath(pathOrUri.orEmpty())
            _avatarModelUri.value = pathOrUri
        }
        _statusBanner.value = if (pathOrUri.isNullOrBlank()) {
            "Switched avatar to Compose Hologram fallback"
        } else {
            "Loaded Filament 3D avatar: ${pathOrUri.substringAfterLast('/')}"
        }
    }

    fun markAvatarRenderHealthy() {
        viewModelScope.launch {
            if (settings.value.avatarLoadPending) {
                prefs.setAvatarLoadPending(false)
            }
        }
    }

    fun handleAvatarRenderFailure(reason: String) {
        viewModelScope.launch {
            if (settings.value.avatarLoadPending) {
                prefs.setAvatarLoadPending(false)
            }
        }
        _statusBanner.value = "3D avatar fallback active: $reason"
    }

    fun refreshAvailableAvatars() {
        viewModelScope.launch {
            val customDir = settings.value.avatarsDirUri
            val found = withContext(Dispatchers.IO) {
                val results = mutableListOf<String>()
                val seenCanonicalLower = HashSet<String>()
                fun addUniqueFile(file: File) {
                    if (!file.isFile || !file.canRead()) return
                    val key = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                        .lowercase(java.util.Locale.US)
                    if (seenCanonicalLower.add(key)) {
                        results += file.absolutePath
                    }
                }

                val autoRigged = File("/tmp/lilith_os/avatars/rigged_avatar.glb")
                if (autoRigged.exists()) {
                    addUniqueFile(autoRigged)
                }
                val scanSpecs = buildList {
                    add(File("/storage/emulated/0/Download/vrm models") to 3)
                    add(File("/storage/emulated/0/Download/VRM Models") to 3)
                    add(File("/storage/emulated/0/Download") to 2)
                    if (customDir.startsWith("/")) {
                        add(File(customDir) to 3)
                    } else if (customDir.startsWith("content://")) {
                        val mapped = SafPathResolver.resolveTreeUriToPath(appContext, Uri.parse(customDir))
                        if (mapped.startsWith("/")) add(File(mapped) to 3)
                    }
                    add(File(appContext.filesDir, "lilith_os/avatars") to 3)
                }
                val validExts = setOf("glb", "vrm", "gltf")
                for ((dir, maxDepth) in scanSpecs) {
                    if (dir.exists() && dir.isDirectory && dir.canRead()) {
                        dir.walkTopDown()
                            .maxDepth(maxDepth)
                            .onEnter { !it.name.startsWith(".") }
                            .forEach { file ->
                                if (file.isFile && file.extension.lowercase(java.util.Locale.US) in validExts) {
                                    addUniqueFile(file)
                                }
                            }
                    }
                }
                results.sortedBy { it.substringAfterLast('/').lowercase(java.util.Locale.US) }
            }
            _availableAvatarPaths.value = found
            if (_avatarModelUri.value == null && !skipAutoSelectAvatarOnce && found.isNotEmpty()) {
                val candidate = found.firstOrNull { !it.endsWith(".vrm", ignoreCase = true) } ?: found.first()
                _avatarModelUri.value = candidate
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
                    githubSyncCoordinator.clearFeed()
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

    fun loadMyGitHubRepos(patOverride: String = "") = githubSyncCoordinator.loadMyRepos(patOverride)

    fun cloneGitHubRepoAsProject(repoSlug: String, branch: String = "", customRootPath: String? = null) =
        githubSyncCoordinator.cloneRepoAsProject(repoSlug, branch, customRootPath)

    fun pullActiveProjectFromGitHub() = githubSyncCoordinator.pullActiveProject()

    fun pushActiveProjectToGitHub(
        commitMessage: String,
        repoSlugOverride: String = "",
        branchOverride: String = ""
    ) = githubSyncCoordinator.pushActiveProject(commitMessage, repoSlugOverride, branchOverride)

    fun createRemoteGitHubRepoForProject(
        repoName: String,
        description: String,
        isPrivate: Boolean,
        pushImmediately: Boolean
    ) = githubSyncCoordinator.createRemoteRepoForProject(repoName, description, isPrivate, pushImmediately)

    fun refreshGitHubFeed() = githubSyncCoordinator.refreshFeed()

    fun refreshGitHubAccountStatus(silent: Boolean = false) = githubSyncCoordinator.refreshAccountStatus(silent)

    fun completeGitHubSignInWithToken(rawToken: String) = githubSyncCoordinator.completeSignInWithToken(rawToken)

    fun startGitHubDeviceSignIn(
        clientIdInput: String,
        onVerificationReady: (uri: String, userCode: String) -> Unit
    ) = githubSyncCoordinator.startDeviceSignIn(clientIdInput, onVerificationReady)

    fun cancelGitHubDeviceSignIn() = githubSyncCoordinator.cancelDeviceSignIn()

    fun signOutGitHub() = githubSyncCoordinator.signOut()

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
        _terminalLines.value = lines.takeLast(140)

        viewModelScope.launch {
            val outputLines: List<TerminalLine> = when {
                cmd == "clear" -> {
                    _terminalLines.value = emptyList()
                    return@launch
                }
                cmd == "help" -> listOf(
                    "Available commands:",
                    "  ls                List active workspace files",
                    "  cat <path>        Inspect workspace file contents",
                    "  brain-logs        Print recent native lilith_brain stdout/stderr logs",
                    "  seccomp-status    Inspect sandbox net lock, Brain UDS & daemon state",
                    "  <any command>     Routed to live Proot shell over Brain UDS when connected",
                    "  clear             Clear console"
                ).map { TerminalLine(text = it) }
                cmd == "ls" -> {
                    val items = workspace.files.value
                    if (items.isEmpty()) listOf(TerminalLine(text = "(workspace empty)"))
                    else items.map {
                        TerminalLine(
                            text = if (it.isDirectory) "drwxr-xr-x  ${it.relativePath}/"
                            else "-rw-r--r--  ${it.relativePath} (${it.sizeBytes} B)"
                        )
                    }
                }
                cmd.startsWith("cat ") -> {
                    val path = cmd.removePrefix("cat ").trim()
                    val text = workspace.readFile(path)
                    if (text.isBlank()) listOf(TerminalLine(text = "cat: $path: No such file in workspace", isError = true))
                    else text.lines().map { TerminalLine(text = it) }
                }
                cmd == "brain-logs" -> {
                    val logs = brainProcessManager.logs.value
                    if (logs.isEmpty()) listOf(TerminalLine(text = "[BRAIN] No daemon output captured yet (launch from Settings -> AI & Brain)."))
                    else logs.takeLast(40).map { TerminalLine(text = it, isError = it.startsWith("[STDERR]")) }
                }
                cmd == "seccomp-status" -> listOf(
                    TerminalLine(text = "Distro target: ${settings.value.prootDistro}"),
                    TerminalLine(text = "Workspace root: ${workspace.activeProject.value.rootPath}"),
                    TerminalLine(text = "Network toggle: ${if (_sandboxNetBlocked.value) "BLOCKED (AF_INET/AF_INET6 dropped)" else "RESTRICTED"}"),
                    TerminalLine(text = "Daemon running: ${brainProcessManager.isRunning()} | UDS: ${brainConnectionState.value.status.name}")
                )
                else -> {
                    val currentSettings = settings.value
                    val liveConnected = currentSettings.udsBridgeEnabled &&
                        (brainConnectionState.value.status == BrainLinkStatus.CONNECTED ||
                            udsBrainClient.ping(currentSettings.udsSocketName))
                    if (liveConnected) {
                        udsBrainClient.runTerminalCommand(
                            socketName = currentSettings.udsSocketName,
                            command = cmd,
                            workspaceRoot = workspace.activeProject.value.rootPath,
                            netBlocked = _sandboxNetBlocked.value
                        ).fold(
                            onSuccess = { out -> out.map { TerminalLine(text = it) } },
                            onFailure = { err -> listOf(TerminalLine(text = "[PROOT ERROR] ${err.message}", isError = true)) }
                        )
                    } else {
                        listOf(
                            TerminalLine(
                                text = "[UDS OFFLINE] C++ Brain is not listening on @${currentSettings.udsSocketName}; cannot execute '$cmd' inside Proot.",
                                isError = true
                            ),
                            TerminalLine(text = "Start lilith_brain in Settings -> AI & Brain, or use local workspace commands (ls, cat, brain-logs, seccomp-status).")
                        )
                    }
                }
            }
            _terminalLines.value = (_terminalLines.value + outputLines).takeLast(140)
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
                val fileName = SafPathResolver.getDisplayName(appContext, uri)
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
    fun setAvatarVoiceId(voiceId: String) {
        haptic()
        val option = AvatarVoiceCatalog.resolve(voiceId)
        viewModelScope.launch {
            prefs.setAvatarVoiceId(option.voiceGender)
            _statusBanner.value = "Avatar Voice: ${option.displayLabel} (${option.codeLabel})"
        }
    }
    fun setLilithNsfwEnabled(enabled: Boolean) {
        haptic(heavy = enabled)
        viewModelScope.launch {
            prefs.setLilithNsfwEnabled(enabled)
            if (enabled) {
                prefs.setSoulBanter(true)
            }
            _statusBanner.value = if (enabled) {
                "Lilith NSFW ON — Unrestricted access to all 40 emotions & personalities."
            } else {
                "Lilith NSFW disabled."
            }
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

    private suspend fun ensureBrainConnected(
        socketName: String,
        allowAutoLaunch: Boolean
    ): Boolean {
        if (udsBrainClient.ping(socketName)) return true
        if (!allowAutoLaunch || brainProcessManager.resolveBinaryPath() == null) {
            return false
        }
        val launched = brainProcessManager.launchDaemon(udsSocketName = socketName)
        if (launched.isFailure) return false
        for (attempt in 0 until 16) {
            delay(300L)
            if (udsBrainClient.ping(socketName)) return true
            if (attempt >= 1 && !brainProcessManager.isRunning()) break
        }
        return false
    }

    fun pingBrainUds() {
        haptic()
        viewModelScope.launch(Dispatchers.IO) {
            val current = settings.value
            val ok = ensureBrainConnected(
                socketName = current.udsSocketName,
                allowAutoLaunch = current.autoLaunchBrainOnStartup
            )
            _brainStatusLabel.value = if (ok) "UDS Live (@${current.udsSocketName})" else "Standby: UDS not bound"
            _statusBanner.value = if (ok) {
                "C++ Brain UDS connected on @${current.udsSocketName}"
            } else {
                val tail = brainProcessManager.logs.value.lastOrNull()
                if (!tail.isNullOrBlank()) {
                    "Brain offline on @${current.udsSocketName}: $tail"
                } else {
                    "No C++ Brain listening on @${current.udsSocketName} (standby mode)"
                }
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

    fun setAutoLaunchBrain(enabled: Boolean) {
        haptic()
        viewModelScope.launch {
            prefs.setAutoLaunchBrainOnStartup(enabled)
        }
    }

    fun launchLocalBrainDaemon() {
        haptic(heavy = true)
        viewModelScope.launch(Dispatchers.IO) {
            val socketName = settings.value.udsSocketName
            brainProcessManager.launchDaemon(udsSocketName = socketName)
                .onSuccess { msg ->
                    _statusBanner.value = "Starting Brain daemon: $msg"
                    var connected = false
                    for (attempt in 0 until 16) {
                        delay(300L)
                        if (udsBrainClient.ping(socketName)) {
                            connected = true
                            break
                        }
                        if (attempt >= 1 && !brainProcessManager.isRunning()) break
                    }
                    _brainStatusLabel.value = if (connected) "UDS Live (@$socketName)" else "Brain daemon exited"
                    _statusBanner.value = if (connected) {
                        "C++ Brain UDS connected on @$socketName"
                    } else {
                        val tail = brainProcessManager.logs.value.lastOrNull().orEmpty()
                        "Brain started but UDS @$socketName did not bind ($tail)".trim()
                    }
                }
                .onFailure { err ->
                    _statusBanner.value = "Brain launch skipped: ${err.message}"
                }
        }
    }

    fun stopLocalBrainDaemon() {
        haptic()
        brainProcessManager.stopDaemon()
        _statusBanner.value = "Stopped local lilith_brain process."
    }

    private fun buildBrainHooks(): BrainHarnessHooks {
        return BrainHarnessHooks(
            onTaskSignal = { signal, detail ->
                _brainStatusLabel.value = "$signal // $detail".take(64)
                if (signal == "TASK_HEARTBEAT") {
                    val trimmed = detail.trim()
                    val now = System.currentTimeMillis()
                    when {
                        trimmed.startsWith("Prompt Cache HIT", ignoreCase = true) -> {
                            _brainDiagnostics.value = _brainDiagnostics.value.copy(
                                promptCacheStatus = trimmed,
                                promptCacheUpdatedMs = now
                            )
                        }
                        trimmed.startsWith("Memory Compactor", ignoreCase = true) ||
                            trimmed.startsWith("Rolling Auto-Compactor", ignoreCase = true) -> {
                            _brainDiagnostics.value = _brainDiagnostics.value.copy(
                                compactorStatus = trimmed,
                                compactorUpdatedMs = now
                            )
                        }
                    }
                }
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

    fun refreshOnlineTokenPool() {
        if (_isRefreshingOnlineTokens.value) return
        haptic()
        viewModelScope.launch {
            _isRefreshingOnlineTokens.value = true
            try {
                val results = onlineTokenPoolManager.refreshLiveQuotas(vault)
                _providerLiveProbes.value = results
                val summary = OnlineTokenPoolManager.buildSummary(
                    models = models.value,
                    vaultEntries = vault.entries.value,
                    probes = results,
                    isRefreshing = false
                )
                val formattedTotal = OnlineTokenPoolManager.formatCompactTokens(summary.totalUnlockedContextTokens)
                val creditsNote = summary.totalLiveCreditsUsd?.let {
                    String.format(java.util.Locale.US, " • $%.2f credits", it)
                }.orEmpty()
                _statusBanner.value =
                    "Online Pool: ${summary.unlockedOnlineModelsCount}/${summary.totalOnlineModelsCount} models • $formattedTotal ctx$creditsNote"
            } finally {
                _isRefreshingOnlineTokens.value = false
            }
        }
    }

    fun saveVaultSecret(alias: String, secret: String) {
        viewModelScope.launch {
            val cleanAlias = alias.trim()
            val res = vault.saveSecret(cleanAlias, secret)
            _statusBanner.value = if (res.isSuccess) "Encrypted '$cleanAlias' in AndroidKeyStore." else res.exceptionOrNull()?.message
            if (res.isSuccess && cleanAlias.equals("GITHUB_PAT", ignoreCase = true)) {
                refreshGitHubAccountStatus(silent = false)
            }
            if (res.isSuccess && OnlineProvider.entries.any { it.alias.equals(cleanAlias, ignoreCase = true) }) {
                refreshOnlineTokenPool()
            }
        }
    }

    fun deleteVaultSecret(alias: String) {
        viewModelScope.launch {
            val cleanAlias = alias.trim()
            vault.deleteSecret(cleanAlias)
            if (cleanAlias.equals("GITHUB_PAT", ignoreCase = true)) {
                githubSyncCoordinator.clearAuthAndRepos()
            }
            OnlineProvider.entries.firstOrNull { it.alias.equals(cleanAlias, ignoreCase = true) }?.let { provider ->
                _providerLiveProbes.value = _providerLiveProbes.value - provider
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

    override fun onCleared() {
        workspace.stop()
        brainProcessManager.stopDaemon()
        githubSyncCoordinator.dispose()
        heartbeatJob?.cancel()
        activeInferenceJob?.cancel()
        super.onCleared()
    }
}
