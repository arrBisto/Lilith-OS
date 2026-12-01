package com.example.data.workspace

import android.content.Context
import android.os.FileObserver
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

class ProotWorkspaceManager(context: Context) {
    private val appContext: Context = context.applicationContext
    val rootDir: File by lazy { File(appContext.filesDir, "lilith_workspace").apply { mkdirs() } }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _files = MutableStateFlow<List<WorkspaceFileNode>>(emptyList())
    val files: StateFlow<List<WorkspaceFileNode>> = _files.asStateFlow()

    private val _inotifyEvents = MutableStateFlow<List<String>>(emptyList())
    val inotifyEvents: StateFlow<List<String>> = _inotifyEvents.asStateFlow()

    @Suppress("DEPRECATION")
    private var observer: FileObserver? = null

    init {
        ioScope.launch {
            ensureSeedWorkspaceFiles()
            refreshTree()
            startInotifyWatcher()
        }
    }

    private fun ensureSeedWorkspaceFiles() {
        val readme = File(rootDir, "README.md")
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
        val pluginsDir = File(rootDir, "plugins").apply { mkdirs() }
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
        val srcDir = File(rootDir, "src").apply { mkdirs() }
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

    @Suppress("DEPRECATION")
    private fun startInotifyWatcher() {
        observer = object : FileObserver(
            rootDir.absolutePath,
            CLOSE_WRITE or CREATE or DELETE or MOVED_TO
        ) {
            override fun onEvent(event: Int, path: String?) {
                if (path == null) return
                val typeName = when (event and ALL_EVENTS) {
                    CLOSE_WRITE -> "IN_CLOSE_WRITE"
                    CREATE -> "IN_CREATE"
                    DELETE -> "IN_DELETE"
                    else -> "IN_MODIFY"
                }
                val entry = "[$typeName] /workspace/$path -> auto-stage queued"
                _inotifyEvents.value = (listOf(entry) + _inotifyEvents.value).take(25)
                refreshTree()
            }
        }
        observer?.startWatching()
    }

    fun refreshTree() {
        val result = mutableListOf<WorkspaceFileNode>()
        fun walk(dir: File, depth: Int) {
            val children = dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name })) ?: return
            for (child in children) {
                val rel = child.relativeTo(rootDir).path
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
        walk(rootDir, 0)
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
            _inotifyEvents.value = (listOf("[IN_CLOSE_WRITE] /workspace/$relativePath") + _inotifyEvents.value).take(25)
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
                  - name: Audit Lua Bridges & Sandbox Specs
                    run: |
                      echo "Checking REA & Craft Anything wrapper integrity..."
                      ls -la plugins/
                  - name: Build Android Harness
                    run: ./gradlew assembleDebug testDebugUnitTest
        """.trimIndent()
        writeFile(".github/workflows/lilith_ci.yml", yaml)
        return yaml
    }

    fun stop() {
        observer?.stopWatching()
        ioScope.cancel()
    }
}
