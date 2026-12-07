package com.example.ui

import com.example.data.github.GitHubDevicePollOutcome
import com.example.data.github.GitHubRepository
import com.example.data.github.GitHubUserRepoItem
import com.example.data.local.HarnessPreferences
import com.example.data.local.HarnessSettingsState
import com.example.data.local.KeystoreVaultManager
import com.example.data.workspace.ProotWorkspaceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates GitHub OAuth Device Flow, PAT validation, repo browsing, clone, pull, push,
 * and feed snapshots outside HarnessViewModel to keep the ViewModel modular.
 */
class GitHubSyncCoordinator(
    private val scope: CoroutineScope,
    private val githubRepo: GitHubRepository,
    private val vault: KeystoreVaultManager,
    private val workspace: ProotWorkspaceManager,
    private val prefs: HarnessPreferences,
    private val settingsProvider: () -> HarnessSettingsState,
    private val onStatusBanner: (String) -> Unit,
    private val onEmitActivity: (Boolean) -> Unit,
    private val onLoadDefaultFile: () -> Unit,
    private val onHaptic: (Boolean) -> Unit
) {
    private val _githubFeed = MutableStateFlow(GitHubFeedState())
    val githubFeed: StateFlow<GitHubFeedState> = _githubFeed.asStateFlow()

    private val _userGitHubRepos = MutableStateFlow<List<GitHubUserRepoItem>>(emptyList())
    val userGitHubRepos: StateFlow<List<GitHubUserRepoItem>> = _userGitHubRepos.asStateFlow()

    private val _isGitHubSyncBusy = MutableStateFlow(false)
    val isGitHubSyncBusy: StateFlow<Boolean> = _isGitHubSyncBusy.asStateFlow()

    private val _githubAuthState = MutableStateFlow(GitHubAuthState())
    val githubAuthState: StateFlow<GitHubAuthState> = _githubAuthState.asStateFlow()

    private var devicePollJob: Job? = null

    fun clearFeed() {
        _githubFeed.value = GitHubFeedState()
    }

    fun clearAuthAndRepos() {
        _userGitHubRepos.value = emptyList()
        _githubAuthState.value = GitHubAuthState()
    }

    fun loadMyRepos(patOverride: String = "") {
        onHaptic(false)
        scope.launch {
            _isGitHubSyncBusy.value = true
            try {
                if (patOverride.isNotBlank()) {
                    vault.saveSecret("GITHUB_PAT", patOverride.trim())
                }
                val token = vault.decryptSecret("GITHUB_PAT").orEmpty()
                githubRepo.listMyRepos(token)
                    .onSuccess { repos ->
                        _userGitHubRepos.value = repos
                        onStatusBanner("Loaded ${repos.size} GitHub repositories")
                    }
                    .onFailure { err ->
                        _githubFeed.value = _githubFeed.value.copy(error = err.localizedMessage ?: "Failed to list repos")
                        onStatusBanner(err.localizedMessage ?: "GitHub auth failed")
                    }
            } finally {
                _isGitHubSyncBusy.value = false
            }
        }
    }

    fun cloneRepoAsProject(repoSlug: String, branch: String = "", customRootPath: String? = null) {
        val parsed = githubRepo.parseOwnerAndRepo(repoSlug)
        if (parsed == null) {
            onStatusBanner("Enter repo as owner/repo or GitHub URL")
            return
        }
        onHaptic(true)
        scope.launch {
            _isGitHubSyncBusy.value = true
            onEmitActivity(true)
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
                    val s = settingsProvider()
                    prefs.setGitHubConfig(pulled.fullName, pulled.branch, s.githubAutoPull, s.githubAutoCommit)
                    workspace.refreshTree()
                    onLoadDefaultFile()
                    refreshFeed()
                    onStatusBanner("Cloned ${pulled.fullName} (${pulled.filesDownloaded} files)")
                }.onFailure { err ->
                    _githubFeed.value = _githubFeed.value.copy(error = err.localizedMessage ?: "Clone failed")
                    onStatusBanner("Clone failed: ${err.localizedMessage}")
                }
            } catch (e: Exception) {
                onStatusBanner("Clone error: ${e.localizedMessage}")
            } finally {
                _isGitHubSyncBusy.value = false
                onEmitActivity(false)
            }
        }
    }

    fun pullActiveProject() {
        val current = workspace.activeProject.value
        val s = settingsProvider()
        val slug = current.repoSlug.ifBlank { s.githubRepoUrl }
        val branch = current.branch.ifBlank { s.githubBranch }
        val parsed = githubRepo.parseOwnerAndRepo(slug)
        if (parsed == null) {
            _githubFeed.value = GitHubFeedState(error = "Link or clone a GitHub repo (owner/repo) first.")
            return
        }
        onHaptic(false)
        scope.launch {
            _isGitHubSyncBusy.value = true
            onEmitActivity(true)
            try {
                val token = vault.decryptSecret("GITHUB_PAT")
                githubRepo.pullRepoIntoDirectory(
                    owner = parsed.first,
                    repo = parsed.second,
                    branch = branch,
                    targetDir = workspace.rootDir,
                    token = token,
                    clearTargetFirst = { workspace.clearActiveWorkingFilesForPull() }
                ).onSuccess { pulled ->
                    workspace.updateActiveProjectRepo(
                        repoSlug = pulled.fullName,
                        branch = pulled.branch,
                        commitSha = pulled.commitSha,
                        syncedNow = true
                    )
                    workspace.refreshTree()
                    onLoadDefaultFile()
                    refreshFeed()
                    onStatusBanner("Pulled ${pulled.filesDownloaded} files from ${pulled.fullName}@${pulled.branch}")
                }.onFailure { err ->
                    _githubFeed.value = _githubFeed.value.copy(error = err.localizedMessage ?: "Pull failed")
                    onStatusBanner("Pull failed: ${err.localizedMessage}")
                }
            } finally {
                _isGitHubSyncBusy.value = false
                onEmitActivity(false)
            }
        }
    }

    fun pushActiveProject(
        commitMessage: String,
        repoSlugOverride: String = "",
        branchOverride: String = ""
    ) {
        val current = workspace.activeProject.value
        val s = settingsProvider()
        val slug = repoSlugOverride.trim().ifBlank { current.repoSlug.ifBlank { s.githubRepoUrl } }
        val branch = branchOverride.trim().ifBlank { current.branch.ifBlank { s.githubBranch } }
        val parsed = githubRepo.parseOwnerAndRepo(slug)
        if (parsed == null) {
            onStatusBanner("Specify a target GitHub repo (owner/repo) before pushing.")
            return
        }
        onHaptic(true)
        scope.launch {
            _isGitHubSyncBusy.value = true
            onEmitActivity(true)
            try {
                val token = vault.decryptSecret("GITHUB_PAT").orEmpty()
                val filesToPush = workspace.collectSyncableFiles()
                githubRepo.pushDirectoryToRepo(
                    owner = parsed.first,
                    repo = parsed.second,
                    branch = branch,
                    commitMessage = commitMessage,
                    files = filesToPush,
                    token = token
                ).onSuccess { pushed ->
                    workspace.updateActiveProjectRepo(
                        repoSlug = pushed.fullName,
                        branch = pushed.branch,
                        commitSha = pushed.commitSha,
                        syncedNow = true
                    )
                    prefs.setGitHubConfig(pushed.fullName, pushed.branch, s.githubAutoPull, s.githubAutoCommit)
                    refreshFeed()
                    onStatusBanner("Pushed ${pushed.filesPushed} files -> ${pushed.fullName} (${pushed.commitSha.take(7)})")
                }.onFailure { err ->
                    _githubFeed.value = _githubFeed.value.copy(error = err.localizedMessage ?: "Push failed")
                    onStatusBanner("Push failed: ${err.localizedMessage}")
                }
            } finally {
                _isGitHubSyncBusy.value = false
                onEmitActivity(false)
            }
        }
    }

    fun createRemoteRepoForProject(
        repoName: String,
        description: String,
        isPrivate: Boolean,
        pushImmediately: Boolean
    ) {
        if (repoName.isBlank()) return
        onHaptic(true)
        scope.launch {
            _isGitHubSyncBusy.value = true
            onEmitActivity(true)
            try {
                val token = vault.decryptSecret("GITHUB_PAT").orEmpty()
                githubRepo.createRemoteRepo(repoName, description, isPrivate, token)
                    .onSuccess { created ->
                        workspace.updateActiveProjectRepo(
                            repoSlug = created.fullName,
                            branch = created.defaultBranch,
                            syncedNow = false
                        )
                        val s = settingsProvider()
                        prefs.setGitHubConfig(created.fullName, created.defaultBranch, s.githubAutoPull, s.githubAutoCommit)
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
                        refreshFeed()
                        onStatusBanner("Created GitHub repo ${created.fullName}")
                    }
                    .onFailure { err ->
                        onStatusBanner("Create repo failed: ${err.localizedMessage}")
                    }
            } finally {
                _isGitHubSyncBusy.value = false
                onEmitActivity(false)
            }
        }
    }

    fun refreshFeed() {
        val activeProj = workspace.activeProject.value
        val s = settingsProvider()
        val repoInput = activeProj.repoSlug.ifBlank { s.githubRepoUrl }
        val branchInput = activeProj.branch.ifBlank { s.githubBranch }
        val parsed = githubRepo.parseOwnerAndRepo(repoInput)
        if (parsed == null) {
            _githubFeed.value = GitHubFeedState(error = "Link a GitHub repo (via My Repos or Settings -> GitHub & CI/CD) to sync.")
            return
        }
        scope.launch {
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

    fun refreshAccountStatus(silent: Boolean = false) {
        scope.launch {
            val storedToken = withContext(Dispatchers.IO) { vault.decryptSecret("GITHUB_PAT").orEmpty() }
            if (storedToken.isBlank()) {
                _githubAuthState.value = GitHubAuthState()
                return@launch
            }
            _githubAuthState.value = _githubAuthState.value.copy(isChecking = true, error = null)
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
                        onStatusBanner("GitHub account verified: @${profile.login}")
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

    fun completeSignInWithToken(rawToken: String) {
        val clean = rawToken.trim()
        if (clean.isBlank()) {
            _githubAuthState.value = _githubAuthState.value.copy(
                error = "Paste a GitHub token first, or use Browser Sign-In above."
            )
            return
        }
        onHaptic(false)
        scope.launch {
            _githubAuthState.value = _githubAuthState.value.copy(
                isChecking = true,
                error = null,
                statusMessage = "Verifying GitHub credentials..."
            )
            githubRepo.fetchAuthenticatedUser(clean)
                .onSuccess { profile ->
                    val saved = vault.saveSecret("GITHUB_PAT", clean)
                    if (saved.isFailure) {
                        _githubAuthState.value = _githubAuthState.value.copy(
                            isChecking = false,
                            error = saved.exceptionOrNull()?.message ?: "Keystore encryption error"
                        )
                        return@onSuccess
                    }
                    devicePollJob?.cancel()
                    devicePollJob = null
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
                    onStatusBanner("Signed in to GitHub as @${profile.login}")
                    loadMyRepos()
                }
                .onFailure { err ->
                    _githubAuthState.value = _githubAuthState.value.copy(
                        isChecking = false,
                        error = err.localizedMessage ?: "GitHub rejected this token (check network or scopes)"
                    )
                }
        }
    }

    fun startDeviceSignIn(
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
        onHaptic(true)
        devicePollJob?.cancel()
        scope.launch {
            prefs.setGitHubOAuthClientId(cleanClientId)
            _githubAuthState.value = _githubAuthState.value.copy(
                isChecking = true,
                error = null,
                statusMessage = "Requesting GitHub verification code..."
            )
            githubRepo.requestDeviceCode(cleanClientId)
                .onFailure { err ->
                    _githubAuthState.value = _githubAuthState.value.copy(
                        isChecking = false,
                        deviceFlowActive = false,
                        error = err.localizedMessage ?: "Failed to start GitHub Device Flow"
                    )
                }
                .onSuccess { info ->
                    _githubAuthState.value = _githubAuthState.value.copy(
                        isChecking = false,
                        deviceFlowActive = true,
                        userCode = info.userCode,
                        verificationUri = info.verificationUri,
                        statusMessage = "Enter code ${info.userCode} in browser & approve access...",
                        error = null
                    )
                    onVerificationReady(info.verificationUri, info.userCode)
                    devicePollJob = scope.launch {
                        val deadlineMs = System.currentTimeMillis() + (info.expiresInSec * 1000L)
                        var intervalSec = info.intervalSec
                        while (System.currentTimeMillis() < deadlineMs) {
                            delay(intervalSec * 1000L)
                            when (val outcome = githubRepo.pollDeviceAccessToken(cleanClientId, info.deviceCode, intervalSec)) {
                                is GitHubDevicePollOutcome.Pending -> intervalSec = outcome.nextIntervalSec
                                is GitHubDevicePollOutcome.SlowDown -> intervalSec = outcome.nextIntervalSec
                                is GitHubDevicePollOutcome.Success -> {
                                    completeSignInWithToken(outcome.accessToken)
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

    fun cancelDeviceSignIn() {
        devicePollJob?.cancel()
        devicePollJob = null
        _githubAuthState.value = _githubAuthState.value.copy(
            deviceFlowActive = false,
            userCode = "",
            statusMessage = "",
            error = null
        )
    }

    fun signOut() {
        onHaptic(true)
        devicePollJob?.cancel()
        devicePollJob = null
        scope.launch {
            vault.deleteSecret("GITHUB_PAT")
            _userGitHubRepos.value = emptyList()
            _githubAuthState.value = GitHubAuthState()
            onStatusBanner("Signed out of GitHub and cleared encrypted token.")
        }
    }

    fun dispose() {
        devicePollJob?.cancel()
    }
}
