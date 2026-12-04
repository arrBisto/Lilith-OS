package com.example.data.github

import android.util.Base64
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url
import java.io.File
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GitHubRepoResponse(
    @Json(name = "full_name") val fullName: String,
    val description: String?,
    @Json(name = "default_branch") val defaultBranch: String,
    @Json(name = "stargazers_count") val stargazersCount: Int,
    @Json(name = "open_issues_count") val openIssuesCount: Int
)

@JsonClass(generateAdapter = true)
data class GitHubUserRepoItem(
    val id: Long,
    val name: String,
    @Json(name = "full_name") val fullName: String,
    val description: String?,
    @Json(name = "default_branch") val defaultBranch: String,
    val private: Boolean = false,
    @Json(name = "stargazers_count") val stargazersCount: Int = 0,
    @Json(name = "updated_at") val updatedAt: String = ""
)

@JsonClass(generateAdapter = true)
data class GitHubCreateRepoRequest(
    val name: String,
    val description: String = "Created from Lilith-OS Agentic Harness",
    val private: Boolean = true,
    @Json(name = "auto_init") val autoInit: Boolean = true
)

@JsonClass(generateAdapter = true)
data class GitHubCommitWrapper(
    val sha: String,
    val commit: GitHubCommitDetail
)

@JsonClass(generateAdapter = true)
data class GitHubCommitDetail(
    val message: String,
    val author: GitHubCommitAuthor
)

@JsonClass(generateAdapter = true)
data class GitHubCommitAuthor(
    val name: String,
    val date: String
)

@JsonClass(generateAdapter = true)
data class GitHubWorkflowRunsResponse(
    @Json(name = "workflow_runs") val workflowRuns: List<GitHubWorkflowRun>
)

@JsonClass(generateAdapter = true)
data class GitHubWorkflowRun(
    val id: Long,
    val name: String?,
    val status: String?,
    val conclusion: String?,
    @Json(name = "head_branch") val headBranch: String?
)

@JsonClass(generateAdapter = true)
data class GitHubGitObjectRef(
    val sha: String,
    val type: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubGitRefResponse(
    val ref: String,
    @Json(name = "object") val obj: GitHubGitObjectRef
)

@JsonClass(generateAdapter = true)
data class GitHubGitCommitResponse(
    val sha: String,
    val tree: GitHubGitObjectRef
)

@JsonClass(generateAdapter = true)
data class GitHubTreeEntry(
    val path: String,
    val mode: String,
    val type: String,
    val sha: String,
    val size: Long? = null
)

@JsonClass(generateAdapter = true)
data class GitHubGitTreeResponse(
    val sha: String,
    val truncated: Boolean = false,
    val tree: List<GitHubTreeEntry>
)

@JsonClass(generateAdapter = true)
data class GitHubBlobResponse(
    val sha: String,
    val encoding: String,
    val content: String
)

@JsonClass(generateAdapter = true)
data class GitHubCreateBlobRequest(
    val content: String,
    val encoding: String = "base64"
)

@JsonClass(generateAdapter = true)
data class GitHubCreateBlobResponse(
    val sha: String
)

@JsonClass(generateAdapter = true)
data class GitHubCreateTreeEntry(
    val path: String,
    val mode: String = "100644",
    val type: String = "blob",
    val sha: String
)

@JsonClass(generateAdapter = true)
data class GitHubCreateTreeRequest(
    @Json(name = "base_tree") val baseTree: String,
    val tree: List<GitHubCreateTreeEntry>
)

@JsonClass(generateAdapter = true)
data class GitHubCreateTreeResponse(
    val sha: String
)

@JsonClass(generateAdapter = true)
data class GitHubCreateCommitRequest(
    val message: String,
    val tree: String,
    val parents: List<String>
)

@JsonClass(generateAdapter = true)
data class GitHubCreateCommitResponse(
    val sha: String
)

@JsonClass(generateAdapter = true)
data class GitHubUpdateRefRequest(
    val sha: String,
    val force: Boolean = false
)

data class GitHubPullResult(
    val fullName: String,
    val branch: String,
    val commitSha: String,
    val filesDownloaded: Int,
    val filesSkipped: Int
)

data class GitHubPushResult(
    val fullName: String,
    val branch: String,
    val commitSha: String,
    val filesPushed: Int
)

@JsonClass(generateAdapter = true)
data class GitHubAuthenticatedUser(
    val login: String,
    val name: String? = null,
    val email: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubUserEmail(
    val email: String,
    val primary: Boolean = false,
    val verified: Boolean = false,
    val visibility: String? = null
)

data class GitHubUserProfile(
    val login: String,
    val displayName: String,
    val email: String,
    val avatarUrl: String
)

@JsonClass(generateAdapter = true)
data class GitHubOAuthDeviceCodeResponse(
    @Json(name = "device_code") val deviceCode: String = "",
    @Json(name = "user_code") val userCode: String = "",
    @Json(name = "verification_uri") val verificationUri: String = "https://github.com/login/device",
    @Json(name = "expires_in") val expiresIn: Int = 900,
    val interval: Int = 5,
    val error: String? = null,
    @Json(name = "error_description") val errorDescription: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubOAuthTokenResponse(
    @Json(name = "access_token") val accessToken: String? = null,
    @Json(name = "token_type") val tokenType: String? = null,
    val scope: String? = null,
    val error: String? = null,
    @Json(name = "error_description") val errorDescription: String? = null,
    val interval: Int? = null
)

data class GitHubDeviceCodeInfo(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val expiresInSec: Int,
    val intervalSec: Int
)

sealed interface GitHubDevicePollOutcome {
    data class Success(val accessToken: String, val scope: String) : GitHubDevicePollOutcome
    data class Pending(val nextIntervalSec: Int) : GitHubDevicePollOutcome
    data class SlowDown(val nextIntervalSec: Int) : GitHubDevicePollOutcome
    data class Failed(val message: String) : GitHubDevicePollOutcome
}

interface GitHubApi {
    @GET("user")
    suspend fun getAuthenticatedUser(
        @Header("Authorization") authHeader: String
    ): GitHubAuthenticatedUser

    @GET("user/emails")
    suspend fun getUserEmails(
        @Header("Authorization") authHeader: String
    ): List<GitHubUserEmail>

    @Headers("Accept: application/json")
    @FormUrlEncoded
    @POST
    suspend fun requestDeviceCode(
        @Url url: String,
        @Field("client_id") clientId: String,
        @Field("scope") scope: String
    ): GitHubOAuthDeviceCodeResponse

    @Headers("Accept: application/json")
    @FormUrlEncoded
    @POST
    suspend fun pollDeviceToken(
        @Url url: String,
        @Field("client_id") clientId: String,
        @Field("device_code") deviceCode: String,
        @Field("grant_type") grantType: String = "urn:ietf:params:oauth:grant-type:device_code"
    ): GitHubOAuthTokenResponse

    @GET("user/repos")
    suspend fun listUserRepos(
        @Query("sort") sort: String = "updated",
        @Query("per_page") perPage: Int = 35,
        @Query("affiliation") affiliation: String = "owner,collaborator,organization_member",
        @Header("Authorization") authHeader: String
    ): List<GitHubUserRepoItem>

    @POST("user/repos")
    suspend fun createRepo(
        @Body request: GitHubCreateRepoRequest,
        @Header("Authorization") authHeader: String
    ): GitHubUserRepoItem

    @GET("repos/{owner}/{repo}")
    suspend fun getRepo(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Header("Authorization") authHeader: String? = null
    ): GitHubRepoResponse

    @GET("repos/{owner}/{repo}/commits")
    suspend fun getCommits(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("sha") branch: String,
        @Query("per_page") perPage: Int = 5,
        @Header("Authorization") authHeader: String? = null
    ): List<GitHubCommitWrapper>

    @GET("repos/{owner}/{repo}/actions/runs")
    suspend fun getWorkflowRuns(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 5,
        @Header("Authorization") authHeader: String? = null
    ): GitHubWorkflowRunsResponse

    @GET("repos/{owner}/{repo}/git/ref/heads/{branch}")
    suspend fun getBranchRef(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("branch", encoded = true) branch: String,
        @Header("Authorization") authHeader: String? = null
    ): GitHubGitRefResponse

    @GET("repos/{owner}/{repo}/git/commits/{commit_sha}")
    suspend fun getGitCommit(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("commit_sha") commitSha: String,
        @Header("Authorization") authHeader: String? = null
    ): GitHubGitCommitResponse

    @GET("repos/{owner}/{repo}/git/trees/{tree_sha}")
    suspend fun getGitTree(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("tree_sha") treeSha: String,
        @Query("recursive") recursive: Int = 1,
        @Header("Authorization") authHeader: String? = null
    ): GitHubGitTreeResponse

    @GET("repos/{owner}/{repo}/git/blobs/{file_sha}")
    suspend fun getGitBlob(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("file_sha") fileSha: String,
        @Header("Authorization") authHeader: String? = null
    ): GitHubBlobResponse

    @POST("repos/{owner}/{repo}/git/blobs")
    suspend fun createBlob(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body request: GitHubCreateBlobRequest,
        @Header("Authorization") authHeader: String
    ): GitHubCreateBlobResponse

    @POST("repos/{owner}/{repo}/git/trees")
    suspend fun createTree(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body request: GitHubCreateTreeRequest,
        @Header("Authorization") authHeader: String
    ): GitHubCreateTreeResponse

    @POST("repos/{owner}/{repo}/git/commits")
    suspend fun createCommit(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body request: GitHubCreateCommitRequest,
        @Header("Authorization") authHeader: String
    ): GitHubCreateCommitResponse

    @PATCH("repos/{owner}/{repo}/git/refs/heads/{branch}")
    suspend fun updateBranchRef(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("branch", encoded = true) branch: String,
        @Body request: GitHubUpdateRefRequest,
        @Header("Authorization") authHeader: String
    ): GitHubGitRefResponse
}

class GitHubRepository {
    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val api: GitHubApi = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(client)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GitHubApi::class.java)

    fun parseOwnerAndRepo(urlOrSlug: String): Pair<String, String>? {
        val cleaned = urlOrSlug.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removeSuffix(".git")
            .trim('/')
        val parts = cleaned.split("/")
        if (parts.size < 2) return null
        return parts[0] to parts[1]
    }

    suspend fun fetchRepoSnapshot(
        owner: String,
        repo: String,
        branch: String,
        token: String?
    ): Result<Triple<GitHubRepoResponse, List<GitHubCommitWrapper>, List<GitHubWorkflowRun>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val auth = token?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
                val repoInfo = api.getRepo(owner, repo, auth)
                val targetBranch = branch.ifBlank { repoInfo.defaultBranch }
                val commits = api.getCommits(owner, repo, targetBranch, 5, auth)
                val runs = runCatching { api.getWorkflowRuns(owner, repo, 5, auth).workflowRuns }
                    .getOrDefault(emptyList())
                Triple(repoInfo, commits, runs)
            }
        }

    suspend fun fetchAuthenticatedUser(token: String): Result<GitHubUserProfile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanToken = token.trim()
                if (cleanToken.isBlank()) error("GitHub token is empty.")
                val auth = "Bearer $cleanToken"
                val user = api.getAuthenticatedUser(auth)
                var resolvedEmail = user.email.orEmpty()
                if (resolvedEmail.isBlank()) {
                    val emails = runCatching { api.getUserEmails(auth) }.getOrDefault(emptyList())
                    resolvedEmail = emails.firstOrNull { it.primary && it.verified }?.email
                        ?: emails.firstOrNull { it.verified }?.email
                        ?: emails.firstOrNull()?.email
                        ?: ""
                }
                GitHubUserProfile(
                    login = user.login,
                    displayName = user.name?.takeIf { it.isNotBlank() } ?: user.login,
                    email = resolvedEmail,
                    avatarUrl = user.avatarUrl.orEmpty()
                )
            }
        }

    suspend fun requestDeviceCode(
        clientId: String,
        scope: String = "repo workflow read:user user:email"
    ): Result<GitHubDeviceCodeInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanClientId = clientId.trim()
            if (cleanClientId.isBlank()) {
                error("Enter a GitHub OAuth App Client ID first, or use Browser Token Sign-In below.")
            }
            val resp = api.requestDeviceCode(
                url = "https://github.com/login/device/code",
                clientId = cleanClientId,
                scope = scope
            )
            if (!resp.error.isNullOrBlank()) {
                error(resp.errorDescription?.takeIf { it.isNotBlank() } ?: resp.error)
            }
            if (resp.deviceCode.isBlank() || resp.userCode.isBlank()) {
                error("GitHub did not return a device verification code. Check your OAuth App Client ID (Device Flow must be enabled in GitHub OAuth App settings).")
            }
            val safeUri = resp.verificationUri.takeIf {
                it.startsWith("https://github.com/")
            } ?: "https://github.com/login/device"
            GitHubDeviceCodeInfo(
                deviceCode = resp.deviceCode,
                userCode = resp.userCode,
                verificationUri = safeUri,
                expiresInSec = resp.expiresIn.coerceIn(60, 1800),
                intervalSec = resp.interval.coerceIn(5, 30)
            )
        }
    }

    suspend fun pollDeviceAccessToken(
        clientId: String,
        deviceCode: String,
        currentIntervalSec: Int
    ): GitHubDevicePollOutcome = withContext(Dispatchers.IO) {
        runCatching {
            val resp = api.pollDeviceToken(
                url = "https://github.com/login/oauth/access_token",
                clientId = clientId.trim(),
                deviceCode = deviceCode
            )
            val token = resp.accessToken
            if (!token.isNullOrBlank()) {
                GitHubDevicePollOutcome.Success(
                    accessToken = token,
                    scope = resp.scope.orEmpty()
                )
            } else {
                when (resp.error) {
                    "authorization_pending" -> GitHubDevicePollOutcome.Pending(currentIntervalSec)
                    "slow_down" -> GitHubDevicePollOutcome.SlowDown(
                        (resp.interval ?: (currentIntervalSec + 5)).coerceAtLeast(currentIntervalSec + 5)
                    )
                    "expired_token" -> GitHubDevicePollOutcome.Failed("Device code expired. Start Sign-In again.")
                    "access_denied" -> GitHubDevicePollOutcome.Failed("GitHub authorization was cancelled in browser.")
                    else -> GitHubDevicePollOutcome.Failed(
                        resp.errorDescription?.takeIf { it.isNotBlank() }
                            ?: resp.error
                            ?: "Unknown OAuth error"
                    )
                }
            }
        }.getOrElse { err ->
            GitHubDevicePollOutcome.Failed(err.localizedMessage ?: "Network error polling GitHub OAuth")
        }
    }

    suspend fun listMyRepos(token: String): Result<List<GitHubUserRepoItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (token.isBlank()) error("GitHub token missing. Sign in or save GITHUB_PAT in Settings.")
                api.listUserRepos(authHeader = "Bearer $token")
            }
        }

    suspend fun createRemoteRepo(
        name: String,
        description: String,
        isPrivate: Boolean,
        token: String
    ): Result<GitHubUserRepoItem> = withContext(Dispatchers.IO) {
        runCatching {
            if (token.isBlank()) error("GitHub PAT missing. Save GITHUB_PAT in Vault / Settings.")
            api.createRepo(
                request = GitHubCreateRepoRequest(
                    name = name.trim(),
                    description = description.ifBlank { "Created from Lilith-OS Agentic Harness" },
                    private = isPrivate,
                    autoInit = true
                ),
                authHeader = "Bearer $token"
            )
        }
    }

    suspend fun pullRepoIntoDirectory(
        owner: String,
        repo: String,
        branch: String,
        targetDir: File,
        token: String?,
        maxFiles: Int = 180,
        maxFileBytes: Long = 1_500_000L,
        clearTargetFirst: suspend () -> Unit
    ): Result<GitHubPullResult> = withContext(Dispatchers.IO) {
        runCatching {
            val auth = token?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
            val repoInfo = api.getRepo(owner, repo, auth)
            val targetBranch = branch.ifBlank { repoInfo.defaultBranch }
            val ref = api.getBranchRef(owner, repo, targetBranch, auth)
            val headCommit = api.getGitCommit(owner, repo, ref.obj.sha, auth)
            val treeResp = api.getGitTree(owner, repo, headCommit.tree.sha, 1, auth)

            clearTargetFirst()

            val blobs = treeResp.tree.filter { it.type == "blob" }
            var downloaded = 0
            var skipped = 0

            for (entry in blobs) {
                val size = entry.size ?: 0L
                if (downloaded >= maxFiles || size > maxFileBytes || entry.path.startsWith(".git/")) {
                    skipped++
                    continue
                }
                val blob = api.getGitBlob(owner, repo, entry.sha, auth)
                val bytes = if (blob.encoding.equals("base64", ignoreCase = true)) {
                    Base64.decode(blob.content.replace("\n", ""), Base64.DEFAULT)
                } else {
                    blob.content.toByteArray(Charsets.UTF_8)
                }
                val outFile = File(targetDir, entry.path)
                outFile.parentFile?.mkdirs()
                outFile.writeBytes(bytes)
                downloaded++
            }

            GitHubPullResult(
                fullName = repoInfo.fullName,
                branch = targetBranch,
                commitSha = ref.obj.sha,
                filesDownloaded = downloaded,
                filesSkipped = skipped
            )
        }
    }

    suspend fun pushDirectoryToRepo(
        owner: String,
        repo: String,
        branch: String,
        commitMessage: String,
        files: List<Pair<String, ByteArray>>,
        token: String
    ): Result<GitHubPushResult> = withContext(Dispatchers.IO) {
        runCatching {
            if (token.isBlank()) error("GitHub PAT required to push commits. Add GITHUB_PAT in Settings.")
            if (files.isEmpty()) error("Project directory has no files to push.")

            val auth = "Bearer $token"
            val repoInfo = api.getRepo(owner, repo, auth)
            val targetBranch = branch.ifBlank { repoInfo.defaultBranch }
            val ref = api.getBranchRef(owner, repo, targetBranch, auth)
            val headCommit = api.getGitCommit(owner, repo, ref.obj.sha, auth)

            val treeEntries = mutableListOf<GitHubCreateTreeEntry>()
            for ((relPath, bytes) in files) {
                val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val blobResp = api.createBlob(
                    owner = owner,
                    repo = repo,
                    request = GitHubCreateBlobRequest(content = encoded, encoding = "base64"),
                    authHeader = auth
                )
                treeEntries += GitHubCreateTreeEntry(
                    path = relPath,
                    mode = "100644",
                    type = "blob",
                    sha = blobResp.sha
                )
            }

            val newTree = api.createTree(
                owner = owner,
                repo = repo,
                request = GitHubCreateTreeRequest(
                    baseTree = headCommit.tree.sha,
                    tree = treeEntries
                ),
                authHeader = auth
            )
            val newCommit = api.createCommit(
                owner = owner,
                repo = repo,
                request = GitHubCreateCommitRequest(
                    message = commitMessage.ifBlank { "Sync from Lilith-OS Harness" },
                    tree = newTree.sha,
                    parents = listOf(ref.obj.sha)
                ),
                authHeader = auth
            )
            api.updateBranchRef(
                owner = owner,
                repo = repo,
                branch = targetBranch,
                request = GitHubUpdateRefRequest(sha = newCommit.sha, force = false),
                authHeader = auth
            )

            GitHubPushResult(
                fullName = repoInfo.fullName,
                branch = targetBranch,
                commitSha = newCommit.sha,
                filesPushed = treeEntries.size
            )
        }
    }
}
