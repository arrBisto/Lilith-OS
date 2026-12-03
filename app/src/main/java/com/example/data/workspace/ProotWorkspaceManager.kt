package com.example.data.workspace

import android.content.Context
import android.os.FileObserver
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class WorkspaceFileNode(
    val relativePath: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val depth: Int
)

@JsonClass(generateAdapter = true)
data class WorkspaceProjectMetadata(
    val id: String,
    val name: String,
    val rootPath: String,
    val repoSlug: String = "",
    val branch: String = "main",
    val lastCommitSha: String = "",
    val lastSyncedEpochMs: Long = 0L,
    val template: String = "Default"
)

class ProotWorkspaceManager(context: Context) {
    private val appContext: Context = context.applicationContext
    private val projectsBaseDir: File by lazy { File(appContext.filesDir, "lilith_projects").apply { mkdirs() } }
    private val legacyWorkspaceDir: File by lazy { File(appContext.filesDir, "lilith_workspace") }
    private val indexFile: File by lazy { File(projectsBaseDir, "_projects_index.json") }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    private val projectAdapter = moshi.adapter(WorkspaceProjectMetadata::class.java)
    private val listAdapter = moshi.adapter<List<WorkspaceProjectMetadata>>(
        Types.newParameterizedType(List::class.java, WorkspaceProjectMetadata::class.java)
    )

    private val defaultProject = WorkspaceProjectMetadata(
        id = "lilith_core",
        name = "Lilith Core Workspace",
        rootPath = File(projectsBaseDir, "lilith_core").absolutePath,
        template = "Lilith Core"
    )

    private val _projects = MutableStateFlow<List<WorkspaceProjectMetadata>>(listOf(defaultProject))
    val projects: StateFlow<List<WorkspaceProjectMetadata>> = _projects.asStateFlow()

    private val _activeProject = MutableStateFlow(defaultProject)
    val activeProject: StateFlow<WorkspaceProjectMetadata> = _activeProject.asStateFlow()

    @Volatile
    var rootDir: File = File(defaultProject.rootPath)
        private set

    private val _files = MutableStateFlow<List<WorkspaceFileNode>>(emptyList())
    val files: StateFlow<List<WorkspaceFileNode>> = _files.asStateFlow()

    private val _inotifyEvents = MutableStateFlow<List<String>>(emptyList())
    val inotifyEvents: StateFlow<List<String>> = _inotifyEvents.asStateFlow()

    @Suppress("DEPRECATION")
    private var observer: FileObserver? = null

    init {
        ioScope.launch {
            initializeRegistry()
            refreshTree()
            startInotifyWatcher()
        }
    }

    private fun initializeRegistry() {
        val coreDir = File(projectsBaseDir, "lilith_core")
        if (!coreDir.exists()) {
            coreDir.mkdirs()
            if (legacyWorkspaceDir.exists() && legacyWorkspaceDir.isDirectory) {
                runCatching { legacyWorkspaceDir.copyRecursively(coreDir, overwrite = false) }
            }
            ensureSeedWorkspaceFiles(coreDir)
        }

        val loaded = loadRegistryIndex().toMutableList()
        if (loaded.none { it.id == "lilith_core" }) {
            loaded.add(0, defaultProject)
        }
        val cleanList = loaded.filter { File(it.rootPath).exists() || it.id == "lilith_core" }
        saveRegistryIndex(cleanList)
        _projects.value = cleanList
        val initialActive = cleanList.firstOrNull { it.id == "lilith_core" } ?: defaultProject
        _activeProject.value = initialActive
        rootDir = File(initialActive.rootPath).apply { mkdirs() }
    }

    suspend fun switchProject(projectId: String): Result<WorkspaceProjectMetadata> = withContext(Dispatchers.IO) {
        runCatching {
            val target = _projects.value.firstOrNull { it.id == projectId }
                ?: error("Project '$projectId' not found.")
            val dir = File(target.rootPath).apply { mkdirs() }
            rootDir = dir
            _activeProject.value = target
            _inotifyEvents.value = (listOf("[SWITCH] Active workspace -> ${dir.absolutePath}") + _inotifyEvents.value).take(25)
            refreshTree()
            restartInotifyWatcher()
            target
        }
    }

    suspend fun createProject(
        rawName: String,
        template: String = "Empty",
        customRootPath: String? = null,
        repoSlug: String = "",
        branch: String = "main"
    ): Result<WorkspaceProjectMetadata> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = rawName.trim().ifBlank { "project_${System.currentTimeMillis() % 10000}" }
            val baseSlug = cleanName.lowercase()
                .replace(Regex("[^a-z0-9._-]+"), "_")
                .trim('_')
                .ifBlank { "project" }
            var uniqueId = baseSlug
            var suffix = 2
            val existingIds = _projects.value.map { it.id }.toSet()
            while (existingIds.contains(uniqueId)) {
                uniqueId = "${baseSlug}_$suffix"
                suffix++
            }

            val dir = if (!customRootPath.isNullOrBlank()) {
                File(customRootPath.trim())
            } else {
                File(projectsBaseDir, uniqueId)
            }
            if (!dir.exists()) {
                val created = dir.mkdirs()
                if (!created && !dir.exists()) {
                    error("Cannot create directory at ${dir.absolutePath}. Check Storage permissions.")
                }
            }

            seedProjectTemplate(dir, cleanName, template)

            val meta = WorkspaceProjectMetadata(
                id = uniqueId,
                name = cleanName,
                rootPath = dir.absolutePath,
                repoSlug = repoSlug.trim(),
                branch = branch.trim().ifBlank { "main" },
                template = template
            )
            saveProjectDotfile(dir, meta)
            val updated = _projects.value + meta
            saveRegistryIndex(updated)
            _projects.value = updated
            _activeProject.value = meta
            rootDir = dir
            _inotifyEvents.value = (listOf("[CREATE] Project '$cleanName' @ ${dir.absolutePath}") + _inotifyEvents.value).take(25)
            refreshTree()
            restartInotifyWatcher()
            meta
        }
    }

    suspend fun updateActiveProjectRepo(
        repoSlug: String,
        branch: String,
        commitSha: String? = null,
        syncedNow: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val current = _activeProject.value
        val updated = current.copy(
            repoSlug = repoSlug.trim(),
            branch = branch.trim().ifBlank { "main" },
            lastCommitSha = commitSha ?: current.lastCommitSha,
            lastSyncedEpochMs = if (syncedNow) System.currentTimeMillis() else current.lastSyncedEpochMs
        )
        saveProjectDotfile(File(updated.rootPath), updated)
        val nextList = _projects.value.map { if (it.id == updated.id) updated else it }
        saveRegistryIndex(nextList)
        _projects.value = nextList
        _activeProject.value = updated
    }

    suspend fun deleteProject(projectId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (projectId == "lilith_core") error("Cannot delete default Lilith Core workspace.")
            val target = _projects.value.firstOrNull { it.id == projectId } ?: return@runCatching
            val nextList = _projects.value.filterNot { it.id == projectId }
            saveRegistryIndex(nextList)
            _projects.value = nextList
            val dir = File(target.rootPath)
            if (dir.startsWith(projectsBaseDir)) {
                runCatching { dir.deleteRecursively() }
            }
            if (_activeProject.value.id == projectId) {
                switchProject("lilith_core")
            }
        }
    }

    suspend fun clearActiveWorkingFilesForPull() = withContext(Dispatchers.IO) {
        val dir = rootDir
        dir.listFiles()?.forEach { child ->
            if (child.name != ".lilith_project.json") {
                child.deleteRecursively()
            }
        }
    }

    suspend fun collectSyncableFiles(maxBytesPerFile: Long = 1_500_000L): List<Pair<String, ByteArray>> =
        withContext(Dispatchers.IO) {
            val excludedDirs = setOf(".git", ".gradle", "build", "node_modules", ".idea", "__pycache__")
            val excludedFiles = setOf(".lilith_project.json", ".DS_Store")
            val collected = mutableListOf<Pair<String, ByteArray>>()
            val dir = rootDir

            fun walk(current: File) {
                val children = current.listFiles() ?: return
                for (child in children) {
                    if (child.isDirectory) {
                        if (!excludedDirs.contains(child.name)) {
                            walk(child)
                        }
                    } else if (child.isFile) {
                        if (!excludedFiles.contains(child.name) && child.length() <= maxBytesPerFile) {
                            val rel = child.relativeTo(dir).invariantSeparatorsPath
                            collected += rel to child.readBytes()
                        }
                    }
                }
            }
            walk(dir)
            collected
        }

    fun pickDefaultEntryFile(): String {
        val currentFiles = _files.value.filter { !it.isDirectory }
        return currentFiles.firstOrNull { it.relativePath.equals("README.md", ignoreCase = true) }?.relativePath
            ?: currentFiles.firstOrNull()?.relativePath
            ?: "README.md"
    }

    private fun seedProjectTemplate(dir: File, name: String, template: String) {
        if (dir.listFiles()?.any { it.name != ".lilith_project.json" } == true) return
        when (template) {
            "C++20 / CMake" -> {
                File(dir, "README.md").writeText("# $name\nC++20 native module built in Lilith-OS Proot sandbox.\n")
                File(dir, "CMakeLists.txt").writeText(
                    """
                    cmake_minimum_required(VERSION 3.20)
                    project(${name.lowercase().replace(Regex("[^a-z0-9_]+"), "_")} LANGUAGES CXX)
                    set(CMAKE_CXX_STANDARD 20)
                    add_executable(app src/main.cpp)
                    """.trimIndent()
                )
                File(dir, "src").apply { mkdirs() }
                File(dir, "src/main.cpp").writeText(
                    """
                    #include <iostream>
                    int main() {
                        std::cout << "Hello from $name in Lilith-OS!" << std::endl;
                        return 0;
                    }
                    """.trimIndent()
                )
            }

            "Python / SymPy" -> {
                File(dir, "README.md").writeText("# $name\nPython / SymPy workspace for Lilith-OS Proot sandbox.\n")
                File(dir, "requirements.txt").writeText("sympy\nnumpy\n")
                File(dir, "main.py").writeText(
                    """
                    import sympy as sp

                    def solve_sample():
                        x = sp.Symbol("x")
                        return sp.integrate(x**2, x)

                    if __name__ == "__main__":
                        print("Integral:", solve_sample())
                    """.trimIndent()
                )
            }

            "Kotlin / Android" -> {
                File(dir, "README.md").writeText("# $name\nKotlin module staged in Lilith-OS Harness.\n")
                File(dir, "src/main/kotlin").mkdirs()
                File(dir, "src/main/kotlin/Main.kt").writeText(
                    """
                    fun main() {
                        println("Lilith-OS Kotlin Project: $name")
                    }
                    """.trimIndent()
                )
            }

            else -> {
                File(dir, "README.md").writeText("# $name\nManaged by Lilith-OS Agentic Harness.\n")
            }
        }
    }

    private fun ensureSeedWorkspaceFiles(targetDir: File) {
        val readme = File(targetDir, "README.md")
        if (!readme.exists()) {
            readme.writeText(
                """
                # Lilith-OS Workspace
                Sandboxed project root for Proot Kali, REA, and Craft Anything pipelines.
                
                - `plugins/rea_wrapper.lua` — Bridges `github.com/morluto/rea`
                - `plugins/craft_anything.lua` — Bridges `github.com/storytold/craft-anything`
                - `.github/workflows/lilith_ci.yml` — Automated build & audit workflow
                """.trimIndent()
            )
        }
        val pluginsDir = File(targetDir, "plugins").apply { mkdirs() }
        val reaScript = File(pluginsDir, "rea_wrapper.lua")
        if (!reaScript.exists()) {
            reaScript.writeText(
                """
                -- Lilith-OS Lua Bridge: Reverse Engineer Anything (morluto/rea)
                local proot = require("lilith.proot")
                return {
                  name = "rea_wrapper",
                  exec = function(target)
                    return proot.run("node /opt/rea/dist/cli.js --inspect " .. target)
                  end
                }
                """.trimIndent()
            )
        }
        val craftScript = File(pluginsDir, "craft_anything.lua")
        if (!craftScript.exists()) {
            craftScript.writeText(
                """
                -- Lilith-OS Lua Bridge: Craft Anything (storytold/craft-anything aarch64)
                local proot = require("lilith.proot")
                return {
                  name = "craft_anything",
                  exec = function(spec)
                    return proot.run("/usr/local/bin/craft-anything --blueprint " .. spec)
                  end
                }
                """.trimIndent()
            )
        }
        val srcDir = File(targetDir, "src").apply { mkdirs() }
        val mainCpp = File(srcDir, "ipc_bridge.cpp")
        if (!mainCpp.exists()) {
            mainCpp.writeText(
                """
                // Zero-Copy Unix Domain Socket Bridge (SCM_RIGHTS)
                #include <sys/socket.h>
                #include <sys/un.h>
                #include <unistd.h>

                int send_fd_scm_rights(int sock_fd, int fd_to_pass) {
                    struct msghdr msg = {};
                    char buf[CMSG_SPACE(sizeof(int))] = {};
                    char dummy = '*';
                    struct iovec io = { .iov_base = &dummy, .iov_len = 1 };
                    msg.msg_iov = &io;
                    msg.msg_iovlen = 1;
                    msg.msg_control = buf;
                    msg.msg_controllen = sizeof(buf);
                    struct cmsghdr *cmsg = CMSG_FIRSTHDR(&msg);
                    cmsg->cmsg_level = SOL_SOCKET;
                    cmsg->cmsg_type = SCM_RIGHTS;
                    cmsg->cmsg_len = CMSG_LEN(sizeof(int));
                    *(int *)CMSG_DATA(cmsg) = fd_to_pass;
                    return sendmsg(sock_fd, &msg, 0);
                }
                """.trimIndent()
            )
        }
    }

    private fun saveProjectDotfile(dir: File, meta: WorkspaceProjectMetadata) {
        runCatching {
            File(dir, ".lilith_project.json").writeText(projectAdapter.toJson(meta))
        }
    }

    private fun loadRegistryIndex(): List<WorkspaceProjectMetadata> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            listAdapter.fromJson(indexFile.readText()).orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun saveRegistryIndex(items: List<WorkspaceProjectMetadata>) {
        runCatching {
            indexFile.writeText(listAdapter.toJson(items))
        }
    }

    @Suppress("DEPRECATION")
    private fun restartInotifyWatcher() {
        observer?.stopWatching()
        startInotifyWatcher()
    }

    @Suppress("DEPRECATION")
    private fun startInotifyWatcher() {
        observer = object : FileObserver(
            rootDir.absolutePath,
            CLOSE_WRITE or CREATE or DELETE or MOVED_TO
        ) {
            override fun onEvent(event: Int, path: String?) {
                if (path == null || path == ".lilith_project.json") return
                val typeName = when (event and ALL_EVENTS) {
                    CLOSE_WRITE -> "IN_CLOSE_WRITE"
                    CREATE -> "IN_CREATE"
                    DELETE -> "IN_DELETE"
                    else -> "IN_MODIFY"
                }
                val entry = "[$typeName] ${rootDir.name}/$path"
                _inotifyEvents.value = (listOf(entry) + _inotifyEvents.value).take(25)
                refreshTree()
            }
        }
        observer?.startWatching()
    }

    fun refreshTree() {
        val result = mutableListOf<WorkspaceFileNode>()
        val activeDir = rootDir
        fun walk(dir: File, depth: Int) {
            val children = dir.listFiles()
                ?.filter { it.name != ".lilith_project.json" && it.name != ".git" }
                ?.sortedWith(compareBy({ !it.isDirectory }, { it.name })) ?: return
            for (child in children) {
                val rel = child.relativeTo(activeDir).invariantSeparatorsPath
                result.add(
                    WorkspaceFileNode(
                        relativePath = rel,
                        name = child.name,
                        isDirectory = child.isDirectory,
                        sizeBytes = if (child.isDirectory) 0L else child.length(),
                        depth = depth
                    )
                )
                if (child.isDirectory) {
                    walk(child, depth + 1)
                }
            }
        }
        walk(activeDir, 0)
        _files.value = result
    }

    suspend fun readFile(relativePath: String): String = withContext(Dispatchers.IO) {
        val target = File(rootDir, relativePath)
        if (target.exists() && target.isFile) target.readText() else ""
    }

    suspend fun writeFile(relativePath: String, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val target = File(rootDir, relativePath)
            target.parentFile?.mkdirs()
            target.writeText(content)
            _inotifyEvents.value = (listOf("[IN_CLOSE_WRITE] ${rootDir.name}/$relativePath") + _inotifyEvents.value).take(25)
            refreshTree()
        }
    }

    suspend fun generateCiCdWorkflow(branch: String): String {
        val yaml = """
            name: Lilith-OS Harness CI
            on:
              push:
                branches: [ "$branch" ]
              pull_request:
                branches: [ "$branch" ]
            jobs:
              verify-harness:
                runs-on: ubuntu-latest
                steps:
                  - uses: actions/checkout@v4
                  - name: Audit Project Files
                    run: |
                      echo "Checking workspace structure..."
                      ls -la
                  - name: Build & Verify
                    run: |
                      if [ -f gradlew ]; then ./gradlew assembleDebug testDebugUnitTest; fi
        """.trimIndent()
        writeFile(".github/workflows/lilith_ci.yml", yaml)
        return yaml
    }

    fun stop() {
        observer?.stopWatching()
        ioScope.cancel()
    }
}
