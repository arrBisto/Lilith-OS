package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.HarnessViewModel
import com.example.ui.model.AppScreen
import com.example.ui.model.HarnessTab
import com.example.ui.screens.AgentChatScreen
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AvatarModeScreen
import com.example.ui.screens.BotsAgentsScreen
import com.example.ui.screens.DynamicTabsScreen
import com.example.ui.screens.FirstRunSetupWizardScreen
import com.example.ui.screens.GotchaListScreen
import com.example.ui.screens.KnowledgeBaseScreen
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.PluginsScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.RadialDashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SkillsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.screens.VoiceModeScreen
import com.example.ui.theme.LilithOsTheme
import com.example.ui.theme.OledBlack

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val vm: HarnessViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val currentScreen by vm.currentScreen.collectAsStateWithLifecycle()
            val telemetry by vm.telemetry.collectAsStateWithLifecycle()
            val isBrainBusy by vm.isBrainBusy.collectAsStateWithLifecycle()
            val brainStatus by vm.brainStatusLabel.collectAsStateWithLifecycle()
            val brainDiagnostics by vm.brainDiagnostics.collectAsStateWithLifecycle()
            val statusBanner by vm.statusBanner.collectAsStateWithLifecycle()
            val pendingActionRequest by vm.pendingActionRequest.collectAsStateWithLifecycle()
            val vaultEntries by vm.vault.entries.collectAsStateWithLifecycle()
            val brainConnectionState by vm.brainConnectionState.collectAsStateWithLifecycle()
            val models by vm.models.collectAsStateWithLifecycle()

            val isBrainConnected =
                brainConnectionState.status == com.example.data.ai.BrainLinkStatus.CONNECTED ||
                    brainConnectionState.status == com.example.data.ai.BrainLinkStatus.STREAMING
            val selectedModel = remember(models) {
                models.firstOrNull { it.isSelected } ?: models.firstOrNull()
            }
            val hasOpenRouterKey = remember(vaultEntries) {
                vaultEntries.any { it.alias.equals("OPENROUTER_API_KEY", ignoreCase = true) }
            }
            val hasAnyCloudKey = remember(vaultEntries) {
                vaultEntries.any { entry ->
                    com.example.data.ai.OnlineProvider.entries.any {
                        it.alias.equals(entry.alias, ignoreCase = true)
                    }
                }
            }
            val hasCloudKeyForSelectedModel = remember(selectedModel, vaultEntries, settings.aiFailoverEnabled) {
                val model = selectedModel
                if (model == null) {
                    false
                } else if (model.provider.equals("Online API", ignoreCase = true)) {
                    val provider = com.example.data.ai.OnlineTokenPoolManager.providerForModel(model)
                    val hasSpecific = provider != null && vaultEntries.any {
                        it.alias.equals(provider.alias, ignoreCase = true)
                    }
                    hasSpecific || hasOpenRouterKey
                } else {
                    settings.aiFailoverEnabled && hasAnyCloudKey
                }
            }
            val isLiveInferenceReady = isBrainConnected || hasCloudKeyForSelectedModel

            val accentColor = remember(settings.accentHue, settings.accentSaturation, settings.accentValue) {
                Color.hsv(
                    settings.accentHue.coerceIn(0f, 360f),
                    settings.accentSaturation.coerceIn(0f, 1f),
                    settings.accentValue.coerceIn(0.3f, 1f)
                )
            }

            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(currentScreen) {
                snackbarHostState.currentSnackbarData?.dismiss()
            }
            LaunchedEffect(statusBanner) {
                val msg = statusBanner
                if (!msg.isNullOrBlank()) {
                    snackbarHostState.showSnackbar(msg)
                    vm.clearBanner()
                }
            }

            LilithOsTheme(accentColor = accentColor) {
                Scaffold(
                    containerColor = OledBlack,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
                ) { _ ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (val screen = currentScreen) {
                            AppScreen.Splash -> {
                                SplashScreen(onFinished = vm::finishSplash)
                            }

                            AppScreen.SetupWizard -> {
                                val wizardLogs by vm.wizardLogs.collectAsStateWithLifecycle()
                                val wizardBusy by vm.wizardBusy.collectAsStateWithLifecycle()
                                FirstRunSetupWizardScreen(
                                    settings = settings,
                                    telemetry = telemetry,
                                    logs = wizardLogs,
                                    isBusy = wizardBusy,
                                    onSelectDistro = vm::selectProotDistro,
                                    onMapFolder = vm::mapFolderUri,
                                    onBootstrap = vm::runSetupBootstrap
                                )
                            }

                            AppScreen.Dashboard -> {
                                RadialDashboardScreen(
                                    settings = settings,
                                    telemetry = telemetry,
                                    isBrainBusy = isBrainBusy,
                                    brainStatusLabel = brainStatus,
                                    brainConnectionState = brainConnectionState,
                                    onPingBrain = vm::pingBrainUds,
                                    onOpenTab = vm::openTab,
                                    onTriggerSwarm = vm::triggerSwarmSimulation,
                                    onTriggerWatchdogTest = vm::simulateWatchdogCrashTest,
                                    onToggleNodeVisibility = vm::toggleDashboardNodeVisibility,
                                    onToggleNodeRing = vm::toggleNodeRing,
                                    onHapticTick = { vm.haptic(false) }
                                )
                            }

                            is AppScreen.TabScreen -> {
                                BackHandler { vm.navigateToDashboard() }
                                when (screen.tab) {
                                    HarnessTab.CHAT -> {
                                        val messages by vm.chatMessages.collectAsStateWithLifecycle()
                                        val streamingReply by vm.streamingReply.collectAsStateWithLifecycle()
                                        val pendingAttachments by vm.pendingAttachments.collectAsStateWithLifecycle()
                                        val reasoningMode by vm.reasoningMode.collectAsStateWithLifecycle()
                                        val includeRag by vm.includeRagContext.collectAsStateWithLifecycle()
                                        AiChatScreen(
                                            messages = messages,
                                            streamingReply = streamingReply,
                                            models = models,
                                            pendingAttachments = pendingAttachments,
                                            reasoningMode = reasoningMode,
                                            includeRag = includeRag,
                                            allowDeviceActions = settings.allowDeviceActions,
                                            telemetry = telemetry,
                                            isBrainBusy = isBrainBusy,
                                            isBrainConnected = isBrainConnected,
                                            hasCloudKeyForModel = hasCloudKeyForSelectedModel,
                                            brainDiagnostics = brainDiagnostics,
                                            onHomeClick = vm::navigateToDashboard,
                                            onSelectModel = vm::selectChatModel,
                                            onSwitchOfflineOnline = vm::switchOnlineOfflineMode,
                                            onCycleReasoningMode = vm::setReasoningMode,
                                            onToggleRag = vm::toggleIncludeRag,
                                            onToggleAllowDeviceActions = vm::setAllowDeviceActions,
                                            onAttachPhoto = vm::attachPhoto,
                                            onAttachFile = vm::attachFile,
                                            onRemoveAttachment = vm::removeAttachment,
                                            onSendPrompt = vm::sendAgentPrompt,
                                            onStopGeneration = vm::stopGeneration,
                                            onRegenerateLast = vm::regenerateLastResponse,
                                            onExportMessage = vm::exportMessageToWorkspace,
                                            onClearChat = vm::clearChatHistory,
                                            onInstallApk = vm::installCompiledApk
                                        )
                                    }

                                    HarnessTab.AGENT -> {
                                        val messages by vm.chatMessages.collectAsStateWithLifecycle()
                                        val streamingReply by vm.streamingReply.collectAsStateWithLifecycle()
                                        val agentMode by vm.agentMode.collectAsStateWithLifecycle()
                                        val bots by vm.bots.collectAsStateWithLifecycle()
                                        AgentChatScreen(
                                            messages = messages,
                                            streamingReply = streamingReply,
                                            agentMode = agentMode,
                                            activeBot = bots.firstOrNull { it.isActive },
                                            settings = settings,
                                            telemetry = telemetry,
                                            isBrainBusy = isBrainBusy,
                                            isLiveInferenceReady = isLiveInferenceReady,
                                            onHomeClick = vm::navigateToDashboard,
                                            onModeChange = vm::setAgentMode,
                                            onSendPrompt = vm::sendAgentPrompt,
                                            onUpdateScratchpad = vm::updateScratchpad,
                                            onClearChat = vm::clearChatHistory,
                                            onTriggerSwarm = vm::triggerSwarmSimulation
                                        )
                                    }

                                    HarnessTab.VOICE -> {
                                        val isListening by vm.isVoiceListening.collectAsStateWithLifecycle()
                                        val amplitude by vm.voiceAmplitude.collectAsStateWithLifecycle()
                                        val messages by vm.chatMessages.collectAsStateWithLifecycle()
                                        val streamingReply by vm.streamingReply.collectAsStateWithLifecycle()
                                        val latestSpeechTurn by vm.avatarSpeechTurn.collectAsStateWithLifecycle()
                                        val ttsClauses by vm.ttsClauseQueue.collectAsStateWithLifecycle()
                                        val ttsAudioFrames by vm.ttsAudioFrameQueue.collectAsStateWithLifecycle()
                                        VoiceModeScreen(
                                            isListening = isListening,
                                            amplitude = amplitude,
                                            lastResponse = messages.lastOrNull { it.role == "assistant" }?.content,
                                            streamingReply = streamingReply,
                                            latestSpeechTurn = latestSpeechTurn,
                                            ttsClauses = ttsClauses,
                                            ttsAudioFrames = ttsAudioFrames,
                                            screenOnEnabled = settings.screenOnVoiceAvatar,
                                            isBrainBusy = isBrainBusy,
                                            isThermalThrottled = telemetry.isThermalThrottled,
                                            isLiveInferenceReady = isLiveInferenceReady,
                                            onHomeClick = vm::navigateToDashboard,
                                            onToggleMic = vm::toggleVoiceListening,
                                            onUpdateVoiceState = vm::updateVoiceListeningState,
                                            onSetTtsSpeaking = vm::setAvatarTtsSpeaking,
                                            onSubmitUtterance = vm::submitVoiceUtterance,
                                            onConsumeSpeechTurn = vm::consumeAvatarSpeechTurn,
                                            onConsumeTtsClause = vm::consumeTtsClause,
                                            onConsumeTtsAudioFrame = vm::consumeTtsAudioFrame,
                                            onBargeInCancel = { vm.bargeInCancelAvatar(false) },
                                            onPrewarmVoice = vm::prewarmVoice,
                                            onOpenAvatarMode = { vm.openTab(HarnessTab.AVATAR) }
                                        )
                                    }

                                    HarnessTab.AVATAR -> {
                                        val avatarUri by vm.avatarModelUri.collectAsStateWithLifecycle()
                                        val availableAvatars by vm.availableAvatarPaths.collectAsStateWithLifecycle()
                                        val lipSync by vm.isAvatarLipSyncing.collectAsStateWithLifecycle()
                                        val isOpenVoiceChat by vm.isOpenVoiceChat.collectAsStateWithLifecycle()
                                        val isTtsSpeaking by vm.isAvatarTtsSpeaking.collectAsStateWithLifecycle()
                                        val lastUserUtterance by vm.avatarLastUserUtterance.collectAsStateWithLifecycle()
                                        val streamingReply by vm.streamingReply.collectAsStateWithLifecycle()
                                        val messages by vm.chatMessages.collectAsStateWithLifecycle()
                                        val latestSpeechTurn by vm.avatarSpeechTurn.collectAsStateWithLifecycle()
                                        val ttsClauses by vm.ttsClauseQueue.collectAsStateWithLifecycle()
                                        val ttsAudioFrames by vm.ttsAudioFrameQueue.collectAsStateWithLifecycle()
                                        AvatarModeScreen(
                                            avatarFileName = avatarUri,
                                            availableAvatarPaths = availableAvatars,
                                            models = models,
                                            isLipSyncing = lipSync,
                                            isOpenVoiceChat = isOpenVoiceChat,
                                            isTtsSpeaking = isTtsSpeaking,
                                            lastUserUtterance = lastUserUtterance,
                                            streamingReply = streamingReply,
                                            latestReply = messages.lastOrNull { it.role == "assistant" }?.content,
                                            latestSpeechTurn = latestSpeechTurn,
                                            ttsClauses = ttsClauses,
                                            ttsAudioFrames = ttsAudioFrames,
                                            soulPreset = settings.soulPreset,
                                            witMode = settings.witMode,
                                            avatarVoiceId = settings.avatarVoiceId,
                                            lilithNsfwEnabled = settings.lilithNsfwEnabled,
                                            screenOnEnabled = settings.screenOnVoiceAvatar,
                                            isBrainBusy = isBrainBusy,
                                            isThermalThrottled = telemetry.isThermalThrottled,
                                            isLiveInferenceReady = isLiveInferenceReady,
                                            onHomeClick = vm::navigateToDashboard,
                                            onPickAvatarUri = vm::setAvatarModelUri,
                                            onSelectAvatarPath = vm::selectAvatarPath,
                                            onSelectAiModel = vm::selectChatModel,
                                            onRefreshAvatars = vm::refreshAvailableAvatars,
                                            onPrewarmVoice = vm::prewarmVoice,
                                            onSelectSoulPreset = vm::setSoulPreset,
                                            onSelectWitMode = vm::setWitMode,
                                            onSelectAvatarVoice = vm::setAvatarVoiceId,
                                            onToggleLilithNsfw = vm::setLilithNsfwEnabled,
                                            onToggleOpenVoiceChat = vm::setOpenVoiceChat,
                                            onSetTtsSpeaking = vm::setAvatarTtsSpeaking,
                                            onSubmitVoiceUtterance = vm::submitAvatarVoiceUtterance,
                                            onConsumeSpeechTurn = vm::consumeAvatarSpeechTurn,
                                            onConsumeTtsClause = vm::consumeTtsClause,
                                            onConsumeTtsAudioFrame = vm::consumeTtsAudioFrame,
                                            onBargeInCancel = { vm.bargeInCancelAvatar(false) },
                                            onTriggerLipSyncTest = vm::triggerAvatarLipSyncTest,
                                            onAvatarRenderHealthy = vm::markAvatarRenderHealthy,
                                            onAvatarRenderFailure = vm::handleAvatarRenderFailure
                                        )
                                    }

                                    HarnessTab.PROJECTS -> {
                                        val projects by vm.projects.collectAsStateWithLifecycle()
                                        val activeProject by vm.activeProject.collectAsStateWithLifecycle()
                                        val files by vm.workspaceFiles.collectAsStateWithLifecycle()
                                        val selectedFile by vm.selectedProjectFile.collectAsStateWithLifecycle()
                                        val editorContent by vm.projectEditorContent.collectAsStateWithLifecycle()
                                        val inotifyEvents by vm.inotifyEvents.collectAsStateWithLifecycle()
                                        val githubFeed by vm.githubFeed.collectAsStateWithLifecycle()
                                        val userRepos by vm.userGitHubRepos.collectAsStateWithLifecycle()
                                        val isGitHubSyncBusy by vm.isGitHubSyncBusy.collectAsStateWithLifecycle()
                                        ProjectsScreen(
                                            projects = projects,
                                            activeProject = activeProject,
                                            files = files,
                                            selectedFile = selectedFile,
                                            editorContent = editorContent,
                                            inotifyEvents = inotifyEvents,
                                            githubFeed = githubFeed,
                                            userGitHubRepos = userRepos,
                                            isGitHubSyncBusy = isGitHubSyncBusy,
                                            isBrainBusy = isBrainBusy,
                                            isThermalThrottled = telemetry.isThermalThrottled,
                                            onHomeClick = vm::navigateToDashboard,
                                            onSwitchProject = vm::switchProject,
                                            onCreateProject = vm::createProject,
                                            onDeleteProject = vm::deleteProject,
                                            onSelectFile = vm::loadProjectFile,
                                            onUpdateContent = vm::updateEditorDraft,
                                            onSaveFile = vm::saveCurrentProjectFile,
                                            onCreateFile = vm::createNewProjectFile,
                                            onGenerateCiCd = vm::generateCiCdYaml,
                                            onRefreshGitHub = vm::refreshGitHubFeed,
                                            onLoadMyGitHubRepos = vm::loadMyGitHubRepos,
                                            onCloneGitHubRepo = vm::cloneGitHubRepoAsProject,
                                            onPullFromGitHub = vm::pullActiveProjectFromGitHub,
                                            onPushToGitHub = vm::pushActiveProjectToGitHub,
                                            onCreateRemoteRepo = vm::createRemoteGitHubRepoForProject,
                                            onOpenInAgent = vm::openActiveProjectInAgentChat
                                        )
                                    }

                                    HarnessTab.TERMINAL -> {
                                        val lines by vm.terminalLines.collectAsStateWithLifecycle()
                                        val netBlocked by vm.sandboxNetBlocked.collectAsStateWithLifecycle()
                                        TerminalScreen(
                                            lines = lines,
                                            netBlocked = netBlocked,
                                            distro = settings.prootDistro,
                                            isBrainBusy = isBrainBusy,
                                            isThermalThrottled = telemetry.isThermalThrottled,
                                            brainDiagnostics = brainDiagnostics,
                                            onHomeClick = vm::navigateToDashboard,
                                            onToggleNet = vm::toggleSandboxNetwork,
                                            onExecuteCommand = vm::executeTerminalCommand
                                        )
                                    }

                                    HarnessTab.PLUGINS -> {
                                        val plugins by vm.plugins.collectAsStateWithLifecycle()
                                        PluginsScreen(
                                            plugins = plugins,
                                            isBrainBusy = isBrainBusy,
                                            isThermalThrottled = telemetry.isThermalThrottled,
                                            onHomeClick = vm::navigateToDashboard,
                                            onTogglePlugin = vm::togglePlugin,
                                            onApprovePlugin = vm::approvePlugin,
                                            onAddPlugin = vm::addCustomPlugin
                                        )
                                    }

                                    HarnessTab.SKILLS -> {
                                        val skills by vm.skills.collectAsStateWithLifecycle()
                                        val skillsCatalog by vm.skillsCatalog.collectAsStateWithLifecycle()
                                        SkillsScreen(
                                            skills = skills,
                                            skillsCatalog = skillsCatalog,
                                            isBrainBusy = isBrainBusy,
                                            isThermalThrottled = telemetry.isThermalThrottled,
                                            onHomeClick = vm::navigateToDashboard,
                                            onToggleSkill = vm::toggleSkill,
                                            onSetAllEnabled = vm::setAllSkillsEnabled,
                                            onAddSkill = vm::addCustomSkill,
                                            onRefreshRemoteCatalog = vm::refreshRemoteSkillsCatalog,
                                            onRunRemoteSkill = vm::runRemoteSkill
                                        )
                                    }

                                    HarnessTab.MODELS -> {
                                        val onlineTokenPool by vm.onlineTokenPool.collectAsStateWithLifecycle()
                                        ModelsScreen(
                                            models = models,
                                            telemetry = telemetry,
                                            isBrainBusy = isBrainBusy,
                                            onlineTokenPool = onlineTokenPool,
                                            onHomeClick = vm::navigateToDashboard,
                                            onSelectModel = vm::selectModel,
                                            onToggleDownload = vm::toggleModelDownload,
                                            onScanLocalModels = vm::scanLocalModelsDirectory,
                                            onAddCustomModel = vm::addCustomModelId,
                                            onSaveApiKey = vm::saveVaultSecret,
                                            onDeleteApiKey = vm::deleteVaultSecret,
                                            onRefreshTokenPool = vm::refreshOnlineTokenPool
                                        )
                                    }

                                    HarnessTab.GOTCHA -> {
                                        val gotchas by vm.gotchas.collectAsStateWithLifecycle()
                                        GotchaListScreen(
                                            gotchas = gotchas,
                                            isBrainBusy = isBrainBusy,
                                            isThermalThrottled = telemetry.isThermalThrottled,
                                            onHomeClick = vm::navigateToDashboard,
                                            onAddGotcha = vm::addGotcha,
                                            onDeleteGotcha = vm::deleteGotcha
                                        )
                                    }

                                    HarnessTab.RAG -> {
                                        val docs by vm.ragDocs.collectAsStateWithLifecycle()
                                        KnowledgeBaseScreen(
                                            docs = docs,
                                            isBrainBusy = isBrainBusy,
                                            isThermalThrottled = telemetry.isThermalThrottled,
                                            onHomeClick = vm::navigateToDashboard,
                                            onImportDocument = vm::importRagDocument,
                                            onAddManualNote = vm::addManualRagNote,
                                            onDeleteDocument = vm::deleteRagDocument
                                        )
                                    }

                                    HarnessTab.BOTS -> {
                                        val bots by vm.bots.collectAsStateWithLifecycle()
                                        BotsAgentsScreen(
                                            bots = bots,
                                            isBrainBusy = isBrainBusy,
                                            isThermalThrottled = telemetry.isThermalThrottled,
                                            onHomeClick = vm::navigateToDashboard,
                                            onActivateBot = vm::activateBot,
                                            onCreateBot = vm::createBot,
                                            onDeleteBot = vm::deleteBot
                                        )
                                    }

                                    HarnessTab.DYNAMIC_TABS -> {
                                        val dynamicTabs by vm.dynamicTabs.collectAsStateWithLifecycle()
                                        val activeProject by vm.activeProject.collectAsStateWithLifecycle()
                                        val skillsCatalog by vm.skillsCatalog.collectAsStateWithLifecycle()
                                        val lastCompiledApkPath by vm.lastCompiledApkPath.collectAsStateWithLifecycle()
                                        val streamingReply by vm.streamingReply.collectAsStateWithLifecycle()
                                        DynamicTabsScreen(
                                            tabs = dynamicTabs,
                                            activeWorkspaceRoot = activeProject.rootPath,
                                            remoteSkills = skillsCatalog.skills,
                                            lastCompiledApkPath = lastCompiledApkPath,
                                            streamingReply = streamingReply,
                                            isBrainBusy = isBrainBusy,
                                            isThermalThrottled = telemetry.isThermalThrottled,
                                            onHomeClick = vm::navigateToDashboard,
                                            onSaveDynamicTab = vm::saveDynamicTab,
                                            onGenerateSchema = vm::generateSchemaForTab,
                                            onDeleteDynamicTab = vm::deleteDynamicTab,
                                            onResolveSafUriToLocalPath = { uri -> vm.resolveSafUriToLocalPath(uri, enforceImageCap = false) },
                                            onDispatchTabAction = vm::dispatchDynamicTabAction,
                                            onInstallApk = vm::installCompiledApk
                                        )
                                    }

                                    HarnessTab.SETTINGS -> {
                                        val profiles by vm.profiles.collectAsStateWithLifecycle()
                                        val directives by vm.directives.collectAsStateWithLifecycle()
                                        val plugins by vm.plugins.collectAsStateWithLifecycle()
                                        val githubAuthState by vm.githubAuthState.collectAsStateWithLifecycle()
                                        val onlineTokenPool by vm.onlineTokenPool.collectAsStateWithLifecycle()
                                        SettingsScreen(
                                            settings = settings,
                                            profiles = profiles,
                                            directives = directives,
                                            models = models,
                                            plugins = plugins,
                                            vaultEntries = vaultEntries,
                                            keystoreStatus = vm.keystoreStatus(),
                                            brainConnectionState = brainConnectionState,
                                            brainDiagnostics = brainDiagnostics,
                                            githubAuthState = githubAuthState,
                                            isBrainBusy = isBrainBusy,
                                            isThermalThrottled = telemetry.isThermalThrottled,
                                            onHomeClick = vm::navigateToDashboard,
                                            onSetLanguage = vm::setAppLanguage,
                                            onSetStartupTab = vm::setStartupTab,
                                            onSetHaptics = vm::setHapticsEnabled,
                                            onUpdateHsv = vm::updateAccentHsv,
                                            onSaveProfile = vm::saveProfile,
                                            onLoadProfile = vm::loadProfile,
                                            onToggleDirective = vm::toggleDirective,
                                            onAddDirective = vm::addDirective,
                                            onSetGitHubConfig = vm::setGitHubConfig,
                                            onRefreshGitHubAuth = { vm.refreshGitHubAccountStatus(silent = false) },
                                            onStartGitHubDeviceSignIn = vm::startGitHubDeviceSignIn,
                                            onCancelGitHubDeviceSignIn = vm::cancelGitHubDeviceSignIn,
                                            onCompleteGitHubTokenSignIn = vm::completeGitHubSignInWithToken,
                                            onSignOutGitHub = vm::signOutGitHub,
                                            onSelectModel = vm::selectModel,
                                            onSetAiFailover = vm::setAiFailover,
                                            onSetSwarmBots = vm::setSwarmBots,
                                            onSetSwarmMode = vm::setSwarmMode,
                                            onSetSoulBanter = vm::setSoulBanter,
                                            onSetBrainBridgeConfig = vm::setBrainBridgeConfig,
                                            onPingBrainUds = vm::pingBrainUds,
                                            onSetAllowDeviceActions = vm::setAllowDeviceActions,
                                            onSaveSecret = vm::saveVaultSecret,
                                            onDeleteSecret = vm::deleteVaultSecret,
                                            onToggleNodeVisibility = vm::toggleDashboardNodeVisibility,
                                            onToggleNodeRing = vm::toggleNodeRing,
                                            onMapFolder = vm::mapFolderUri,
                                            onSetKeepAwake = vm::setKeepAwake,
                                            onSetKeepAwakeTask = vm::setKeepAwakeTask,
                                            onSetScreenOn = vm::setScreenOnVoiceAvatar,
                                            onLaunchBrainDaemon = vm::launchLocalBrainDaemon,
                                            onSetAutoLaunchBrain = vm::setAutoLaunchBrain,
                                            onlineTokenPool = onlineTokenPool,
                                            onRefreshTokenPool = vm::refreshOnlineTokenPool
                                        )
                                    }
                                }
                            }
                        }

                        pendingActionRequest?.let { req ->
                            AlertDialog(
                                onDismissRequest = { vm.resolvePendingDeviceAction(false) },
                                containerColor = com.example.ui.theme.CyberSurfaceCard,
                                title = {
                                    Text(
                                        text = "CONFIRM DEVICE ACTION",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = accentColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "The C++ Brain requested an external device/web action:",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Surface(
                                            color = OledBlack,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f))
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text("Type: ${req.actionType}", style = MaterialTheme.typography.labelLarge, color = accentColor)
                                                if (req.target.isNotBlank()) {
                                                    Text("Target: ${req.target}", style = MaterialTheme.typography.labelSmall)
                                                }
                                                if (req.textOrUrl.isNotBlank()) {
                                                    Text("URL/Text: ${req.textOrUrl}", style = MaterialTheme.typography.labelSmall)
                                                }
                                                if (req.x >= 0 && req.y >= 0) {
                                                    Text("Coords: (${req.x}, ${req.y})", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    Button(
                                        onClick = { vm.resolvePendingDeviceAction(true) },
                                        colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = OledBlack),
                                        modifier = Modifier.testTag("approve_device_action_button")
                                    ) {
                                        Text("Approve Action")
                                    }
                                },
                                dismissButton = {
                                    OutlinedButton(
                                        onClick = { vm.resolvePendingDeviceAction(false) },
                                        border = BorderStroke(1.dp, com.example.ui.theme.CyberDanger),
                                        modifier = Modifier.testTag("deny_device_action_button")
                                    ) {
                                        Text("Deny", color = com.example.ui.theme.CyberDanger)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
