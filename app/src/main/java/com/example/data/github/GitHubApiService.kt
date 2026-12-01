package com.example.data.github

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class GitHubRepoResponse(
    @Json(name = "full_name") val fullName: String,
    val description: String?,
    @Json(name = "default_branch") val defaultBranch: String,
    @Json(name = "stargazers_count") val stargazersCount: Int,
    @Json(name = "open_issues_count") val openIssuesCount: Int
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

interface GitHubApi {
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
}

class GitHubRepository {
    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val client = OkHttpClient.Builder().build()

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
    ): Result<Triple<GitHubRepoResponse, List<GitHubCommitWrapper>, List<GitHubWorkflowRun>>> = runCatching {
        val auth = token?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
        val repoInfo = api.getRepo(owner, repo, auth)
        val commits = api.getCommits(owner, repo, branch.ifBlank { repoInfo.defaultBranch }, 5, auth)
        val runs = runCatching { api.getWorkflowRuns(owner, repo, 5, auth).workflowRuns }.getOrDefault(emptyList())
        Triple(repoInfo, commits, runs)
    }
}
