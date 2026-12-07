package com.example.data.ai

import android.content.Context
import android.net.LocalSocket
import android.net.LocalSocketAddress
import com.example.data.local.GotchaEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter

class BrainUdsUnavailableException(message: String, cause: Throwable? = null) : IOException(message, cause)

data class BrainHarnessHooks(
    val onTaskSignal: (signal: String, detail: String) -> Unit,
    val onVaultRequest: suspend (alias: String) -> String?,
    val onDynamicTabSchema: (title: String, schemaJson: String) -> Unit,
    val onScratchpadUpdate: (text: String) -> Unit,
    val onGotchaRecord: (GotchaEntity) -> Unit,
    val onActionRequest: suspend (request: BrainActionRequest) -> BrainActionResponseOutbound,
    val onImageGenerated: (image: BrainGeneratedImageEvent) -> Unit,
    val onWorkspaceWrite: (relativePath: String, content: String) -> Unit = { _, _ -> },
    val onTtsClauseReady: (TtsClauseEvent) -> Unit = {},
    val onTtsAudioFrame: (TtsAudioFrameEvent) -> Unit = {},
    val onSkillsCatalog: (SkillsCatalogState) -> Unit = {},
    val onApkCompiled: (apkPath: String) -> Unit = {}
)

/**
 * Dedicated Android LocalSocket (Unix Domain Socket) bridge for the separate C++17/20 Brain repo.
 * Uses newline-delimited JSON (NDJSON) matching app/src/main/cpp/README_BRAIN_BRIDGE.md.
 */
class UnixDomainBrainClient(private val context: Context) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val inferAdapter = moshi.adapter(BrainInferRequestEnvelope::class.java)
    private val simpleAdapter = moshi.adapter(BrainSimpleOutbound::class.java)
    private val listSkillsAdapter = moshi.adapter(BrainListSkillsOutbound::class.java)
    private val actionRespAdapter = moshi.adapter(BrainActionResponseOutbound::class.java)
    private val voicePrewarmAdapter = moshi.adapter(BrainVoicePrewarmOutbound::class.java)
    private val harnessActivityAdapter = moshi.adapter(BrainHarnessActivityOutbound::class.java)
    private val inboundAdapter = moshi.adapter(BrainInboundEvent::class.java)

    private val _connectionState = MutableStateFlow(BrainConnectionState())
    val connectionState: StateFlow<BrainConnectionState> = _connectionState.asStateFlow()

    @Volatile
    private var activeSocket: LocalSocket? = null

    @Volatile
    private var activeRequestId: String? = null

    private fun openSocket(socketName: String, timeoutMs: Int): LocalSocket {
        val cleanName = socketName.trim().ifBlank { "lilith_brain_uds" }.removePrefix("@")
        val abstractError: Throwable? = try {
            val sock = LocalSocket(LocalSocket.SOCKET_STREAM)
            sock.soTimeout = timeoutMs
            sock.connect(LocalSocketAddress(cleanName, LocalSocketAddress.Namespace.ABSTRACT))
            return sock
        } catch (t: Throwable) {
            t
        }

        val fsFile = File(context.filesDir, if (cleanName.endsWith(".sock")) cleanName else "$cleanName.sock")
        if (fsFile.exists()) {
            val sock = LocalSocket(LocalSocket.SOCKET_STREAM)
            sock.soTimeout = timeoutMs
            sock.connect(LocalSocketAddress(fsFile.absolutePath, LocalSocketAddress.Namespace.FILESYSTEM))
            return sock
        }
        throw BrainUdsUnavailableException(
            "No C++ Brain listening on @$cleanName or ${fsFile.name}",
            abstractError
        )
    }

    suspend fun ping(socketName: String): Boolean = withContext(Dispatchers.IO) {
        val cleanName = socketName.trim().ifBlank { "lilith_brain_uds" }
        try {
            openSocket(cleanName, timeoutMs = 600).use { sock ->
                val writer = BufferedWriter(OutputStreamWriter(sock.outputStream, Charsets.UTF_8))
                val reader = BufferedReader(InputStreamReader(sock.inputStream, Charsets.UTF_8))
                writer.write(simpleAdapter.toJson(BrainSimpleOutbound(type = "PING")))
                writer.newLine()
                writer.flush()

                val line = reader.readLine()
                val event = line?.let { runCatching { inboundAdapter.fromJson(it) }.getOrNull() }
                if (event?.type == "PONG") {
                    _connectionState.value = BrainConnectionState(
                        status = BrainLinkStatus.CONNECTED,
                        transport = "UDS (@$cleanName)",
                        engineBanner = "Connected: ${event.engine ?: "C++ Brain"} v${event.version ?: "1.0"}",
                        lastHeartbeatMs = System.currentTimeMillis(),
                        lastSignal = "PONG"
                    )
                    true
                } else {
                    false
                }
            }
        } catch (t: Throwable) {
            _connectionState.value = BrainConnectionState(
                status = BrainLinkStatus.STANDBY,
                transport = "UDS (@$cleanName)",
                engineBanner = "Standby: No C++ Brain UDS listener yet (${t.message ?: "offline"})",
                lastHeartbeatMs = _connectionState.value.lastHeartbeatMs,
                lastSignal = "STANDBY"
            )
            false
        }
    }

    fun streamInference(
        socketName: String,
        envelope: BrainInferRequestEnvelope,
        hooks: BrainHarnessHooks
    ): Flow<String> = flow {
        val cleanName = socketName.trim().ifBlank { "lilith_brain_uds" }
        val sock = try {
            openSocket(cleanName, timeoutMs = 90_000)
        } catch (t: Throwable) {
            _connectionState.value = _connectionState.value.copy(
                status = BrainLinkStatus.STANDBY,
                transport = "UDS (@$cleanName)",
                engineBanner = "Standby: UDS Brain offline — fallback sample active"
            )
            throw if (t is BrainUdsUnavailableException) t else BrainUdsUnavailableException("UDS connect failed", t)
        }

        activeSocket = sock
        activeRequestId = envelope.requestId
        try {
            val writer = BufferedWriter(OutputStreamWriter(sock.outputStream, Charsets.UTF_8))
            val reader = BufferedReader(InputStreamReader(sock.inputStream, Charsets.UTF_8))

            writer.write(inferAdapter.toJson(envelope))
            writer.newLine()
            writer.flush()

            val accumulated = StringBuilder()
            _connectionState.value = _connectionState.value.copy(
                status = BrainLinkStatus.STREAMING,
                transport = "UDS (@$cleanName)",
                engineBanner = "Streaming from C++ Brain UDS",
                lastHeartbeatMs = System.currentTimeMillis(),
                lastSignal = "TASK_STARTED"
            )

            var consecutiveTimeouts = 0
            while (true) {
                val rawLine = try {
                    val line = reader.readLine()
                    consecutiveTimeouts = 0
                    line ?: break
                } catch (timeout: java.net.SocketTimeoutException) {
                    consecutiveTimeouts++
                    if (consecutiveTimeouts >= 4) throw timeout
                    _connectionState.value = _connectionState.value.copy(
                        lastSignal = "WAITING_LONG_TASK"
                    )
                    hooks.onTaskSignal("TASK_HEARTBEAT", "Long task running (wait $consecutiveTimeouts/4)...")
                    continue
                }
                if (rawLine.isBlank()) continue
                val event = runCatching { inboundAdapter.fromJson(rawLine) }.getOrNull() ?: continue

                when (event.type) {
                    "TASK_STARTED" -> {
                        val detail = event.detail ?: "C++ Brain started task"
                        _connectionState.value = _connectionState.value.copy(
                            status = BrainLinkStatus.STREAMING,
                            lastHeartbeatMs = System.currentTimeMillis(),
                            lastSignal = "TASK_STARTED"
                        )
                        hooks.onTaskSignal("TASK_STARTED", detail)
                    }

                    "TASK_HEARTBEAT" -> {
                        val detail = event.detail ?: "HEARTBEAT_OK"
                        _connectionState.value = _connectionState.value.copy(
                            lastHeartbeatMs = System.currentTimeMillis(),
                            lastSignal = "TASK_HEARTBEAT"
                        )
                        parseTtsClauseHeartbeat(detail)?.let { clause ->
                            hooks.onTtsClauseReady(clause)
                        }
                        parseApkOkPath(detail)?.let { apk ->
                            hooks.onApkCompiled(apk)
                        }
                        hooks.onTaskSignal("TASK_HEARTBEAT", detail)
                    }

                    "TOKEN_DELTA" -> {
                        val delta = event.delta.orEmpty()
                        if (delta.isNotEmpty()) {
                            parseApkOkPath(delta)?.let { apk ->
                                hooks.onApkCompiled(apk)
                            }
                            accumulated.append(delta)
                            emit(accumulated.toString())
                        }
                    }

                    "VAULT_SECRET_REQUEST" -> {
                        val alias = event.alias.orEmpty()
                        val secret = if (alias.isNotBlank()) hooks.onVaultRequest(alias) else null
                        val reply = BrainSimpleOutbound(
                            type = "VAULT_SECRET_RESPONSE",
                            requestId = envelope.requestId,
                            alias = alias,
                            secret = secret,
                            found = !secret.isNullOrEmpty()
                        )
                        writer.write(simpleAdapter.toJson(reply))
                        writer.newLine()
                        writer.flush()
                    }

                    "DYNAMIC_TAB_SCHEMA" -> {
                        val title = event.title?.ifBlank { null } ?: "Brain Panel"
                        val schema = event.schemaJson.orEmpty()
                        if (schema.isNotBlank()) {
                            hooks.onDynamicTabSchema(title, schema)
                        }
                    }

                    "SCRATCHPAD_UPDATE" -> {
                        val text = event.text.orEmpty()
                        if (text.isNotBlank()) {
                            hooks.onScratchpadUpdate(text)
                        }
                    }

                    "GOTCHA_RECORD" -> {
                        hooks.onGotchaRecord(
                            GotchaEntity(
                                title = event.title ?: "C++ Brain Gotcha",
                                errorSignature = event.errorSignature ?: "BRAIN_LOOP_BREAKER",
                                rootCause = event.rootCause ?: "Captured via UDS Brain event",
                                mitigationRule = event.mitigationRule ?: "Review Gotcha entry",
                                sourceTab = "C++ Brain",
                                severity = event.severity ?: "HIGH"
                            )
                        )
                    }

                    "ACTION_REQUEST" -> {
                        val reqId = event.requestId?.ifBlank { null } ?: envelope.requestId
                        val actId = event.actionId?.ifBlank { null } ?: "act_${System.nanoTime()}"
                        val actType = event.actionType.orEmpty()
                        val req = BrainActionRequest(
                            requestId = reqId,
                            actionId = actId,
                            actionType = actType,
                            target = event.target.orEmpty(),
                            textOrUrl = event.textOrUrl.orEmpty(),
                            x = event.x ?: -1,
                            y = event.y ?: -1
                        )
                        val response = withTimeoutOrNull(44_000L) {
                            hooks.onActionRequest(req)
                        } ?: BrainActionResponseOutbound(
                            requestId = reqId,
                            actionId = actId,
                            actionType = actType,
                            approved = false,
                            ok = false,
                            observation = "User confirmation timed out after 44s"
                        )
                        writer.write(actionRespAdapter.toJson(response))
                        writer.newLine()
                        writer.flush()
                    }

                    "IMAGE_GENERATED" -> {
                        val path = event.imagePath.orEmpty()
                        if (path.isNotBlank()) {
                            hooks.onImageGenerated(
                                BrainGeneratedImageEvent(
                                    requestId = event.requestId?.ifBlank { null } ?: envelope.requestId,
                                    modelPath = event.modelPath.orEmpty(),
                                    imagePath = path,
                                    width = event.width ?: 512,
                                    height = event.height ?: 512,
                                    prompt = event.prompt.orEmpty()
                                )
                            )
                        }
                    }

                    "WORKSPACE_WRITE" -> {
                        val relPath = event.path.orEmpty()
                        val body = event.content
                        if (relPath.isNotBlank() && body != null) {
                            hooks.onWorkspaceWrite(relPath, body)
                        }
                    }

                    "WORKSPACE_REFRESH" -> {
                        hooks.onWorkspaceWrite("", "")
                    }

                    "TTS_AUDIO_FRAME" -> {
                        val wav = event.wavPath.orEmpty().trim()
                        if (wav.isNotBlank() && !wav.contains("..")) {
                            hooks.onTtsAudioFrame(
                                TtsAudioFrameEvent(
                                    requestId = event.requestId?.ifBlank { null } ?: envelope.requestId,
                                    wavPath = wav,
                                    sampleRate = event.sampleRate ?: 24000,
                                    prePauseMs = (event.prePauseMs ?: 0L).coerceIn(0L, 4000L),
                                    pitchScale = (event.pitchScale ?: 1.0f).coerceIn(0.5f, 2.0f),
                                    timeRatio = (event.timeRatio ?: 1.0f).coerceIn(0.5f, 2.0f),
                                    stinger = event.stinger.orEmpty(),
                                    emotionTag = event.emotionTag.orEmpty(),
                                    text = event.text.orEmpty()
                                )
                            )
                        }
                    }

                    "SKILLS_CATALOG" -> {
                        val list = event.skills.orEmpty()
                        hooks.onSkillsCatalog(
                            SkillsCatalogState(
                                repo = event.repo.orEmpty(),
                                installDir = event.installDir.orEmpty(),
                                installedCount = event.installedCount ?: list.count { it.installed },
                                totalCount = event.totalCount ?: list.size,
                                skills = list,
                                lastSyncedMs = System.currentTimeMillis()
                            )
                        )
                    }

                    "APK_OK" -> {
                        val apk = event.apkPath?.ifBlank { null }
                            ?: event.path?.ifBlank { null }
                            ?: parseApkOkPath(event.detail.orEmpty())
                        if (!apk.isNullOrBlank() && !apk.contains("..")) {
                            hooks.onApkCompiled(apk)
                        }
                    }

                    "TASK_COMPLETED" -> {
                        val detail = event.detail ?: "Completed"
                        parseApkOkPath(detail)?.let { apk ->
                            hooks.onApkCompiled(apk)
                        }
                        event.apkPath?.takeIf { it.isNotBlank() && !it.contains("..") }?.let {
                            hooks.onApkCompiled(it)
                        }
                        _connectionState.value = _connectionState.value.copy(
                            status = BrainLinkStatus.CONNECTED,
                            lastHeartbeatMs = System.currentTimeMillis(),
                            lastSignal = "TASK_COMPLETED"
                        )
                        hooks.onTaskSignal("TASK_COMPLETED", detail)
                        break
                    }

                    "TASK_FAILED" -> {
                        val err = event.error ?: "C++ Brain reported TASK_FAILED"
                        _connectionState.value = _connectionState.value.copy(
                            status = BrainLinkStatus.FAILED,
                            lastHeartbeatMs = System.currentTimeMillis(),
                            lastSignal = "TASK_FAILED"
                        )
                        hooks.onTaskSignal("TASK_FAILED", err)
                        throw IOException(err)
                    }
                }
            }
        } finally {
            activeSocket = null
            activeRequestId = null
            runCatching { sock.close() }
        }
    }.flowOn(Dispatchers.IO)

    private fun parseTtsClauseHeartbeat(detail: String): TtsClauseEvent? {
        if (!detail.startsWith("TTS_CLAUSE_READY")) return null
        val match = TTS_CLAUSE_REGEX.find(detail) ?: return null
        val params = match.groupValues[1]
        val text = match.groupValues[2].trim()
        if (text.isBlank()) return null

        val pitch = Regex("""pitch=([0-9]+(?:\.[0-9]+)?)""").find(params)?.groupValues?.get(1)?.toFloatOrNull() ?: 1.0f
        val tempo = Regex("""tempo=([0-9]+(?:\.[0-9]+)?)""").find(params)?.groupValues?.get(1)?.toFloatOrNull() ?: 1.0f
        val pauseMs = Regex("""pauseMs=([0-9]+)""").find(params)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        return TtsClauseEvent(
            id = System.nanoTime(),
            pitch = pitch.coerceIn(0.5f, 2.0f),
            tempo = tempo.coerceIn(0.5f, 2.0f),
            pauseMs = pauseMs.coerceIn(0L, 4000L),
            text = text
        )
    }

    private fun parseApkOkPath(text: String): String? {
        if (!text.contains("APK_OK")) return null
        val raw = APK_OK_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()
            ?.trim('"', '\'', '`', ',', ';', ')', ']')
            ?: return null
        if (raw.contains("..") || !raw.endsWith(".apk", ignoreCase = true)) return null
        return raw
    }

    companion object {
        private val TTS_CLAUSE_REGEX = Regex("""^TTS_CLAUSE_READY\[([^\]]*)]:\s*(.+)$""")
        private val APK_OK_REGEX = Regex("""APK_OK\s+path=([^\s"'<>|]+)""")
    }

    suspend fun listSkills(socketName: String, filter: String? = null): Result<SkillsCatalogState> =
        withContext(Dispatchers.IO) {
            val cleanName = socketName.trim().ifBlank { "lilith_brain_uds" }
            runCatching {
                openSocket(cleanName, timeoutMs = 1500).use { sock ->
                    val writer = BufferedWriter(OutputStreamWriter(sock.outputStream, Charsets.UTF_8))
                    val reader = BufferedReader(InputStreamReader(sock.inputStream, Charsets.UTF_8))
                    writer.write(listSkillsAdapter.toJson(BrainListSkillsOutbound(filter = filter?.ifBlank { null })))
                    writer.newLine()
                    writer.flush()

                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isBlank()) continue
                        val event = runCatching { inboundAdapter.fromJson(line) }.getOrNull() ?: continue
                        if (event.type == "SKILLS_CATALOG") {
                            val list = event.skills.orEmpty()
                            return@runCatching SkillsCatalogState(
                                repo = event.repo.orEmpty(),
                                installDir = event.installDir.orEmpty(),
                                installedCount = event.installedCount ?: list.count { it.installed },
                                totalCount = event.totalCount ?: list.size,
                                skills = list,
                                lastSyncedMs = System.currentTimeMillis()
                            )
                        }
                    }
                    error("C++ Brain closed connection before returning SKILLS_CATALOG")
                }
            }
        }

    suspend fun sendVoicePrewarm(
        socketName: String,
        botName: String,
        modelId: String,
        thermalThrottled: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        val payload = voicePrewarmAdapter.toJson(
            BrainVoicePrewarmOutbound(
                botName = botName,
                modelId = modelId,
                thermalThrottled = thermalThrottled
            )
        )
        sendOneWayEvent(socketName, payload)
    }

    suspend fun sendHarnessActivity(
        socketName: String,
        building: Boolean,
        charging: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        val payload = harnessActivityAdapter.toJson(
            BrainHarnessActivityOutbound(
                building = building,
                charging = charging
            )
        )
        sendOneWayEvent(socketName, payload)
    }

    /**
     * Launches the native lilith_brain binary passing context.filesDir.absolutePath as argv[1]
     * so SQLite DBs, soul_lmdb/, kv_cache/, tts_cache/, and checkpoints/ anchor to app_files_dir.
     */
    fun launchBrainDaemon(binaryPath: String? = null): Result<Process> {
        return runCatching {
            val dataDir = context.filesDir.absolutePath
            val candidatePaths = listOfNotNull(
                binaryPath?.takeIf { it.isNotBlank() },
                File(context.applicationInfo.nativeLibraryDir, "liblilith_brain.so").absolutePath,
                File(context.filesDir, "bin/lilith_brain").absolutePath,
                File(context.filesDir, "lilith_brain").absolutePath
            )
            val resolvedBinary = candidatePaths.firstOrNull { path ->
                val f = File(path)
                !path.contains("..") && f.exists() && f.canExecute()
            } ?: error("lilith_brain binary not found in nativeLibraryDir or app_files_dir/bin")

            ProcessBuilder(resolvedBinary, dataDir)
                .directory(context.filesDir)
                .apply {
                    environment()["LILITH_DATA_DIR"] = dataDir
                }
                .start()
        }
    }

    suspend fun runTerminalCommand(
        socketName: String,
        command: String,
        workspaceRoot: String,
        netBlocked: Boolean
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        val cleanName = socketName.trim().ifBlank { "lilith_brain_uds" }
        val reqId = "term_${System.nanoTime()}"
        runCatching {
            openSocket(cleanName, timeoutMs = 20_000).use { sock ->
                val writer = BufferedWriter(OutputStreamWriter(sock.outputStream, Charsets.UTF_8))
                val reader = BufferedReader(InputStreamReader(sock.inputStream, Charsets.UTF_8))
                val envelope = BrainInferRequestEnvelope(
                    requestId = reqId,
                    prompt = "/proot [netBlocked=$netBlocked] $command",
                    mode = "Standard",
                    reasoningMode = "Fast",
                    modelId = "proot-shell",
                    swarmMode = "Failover",
                    soulBanterEnabled = false,
                    thermalThrottled = false,
                    allowDeviceActions = false,
                    harnessTab = "coding",
                    workspaceRoot = workspaceRoot,
                    activeBotName = "ProotTerminal",
                    activeBotPrompt = "Execute the requested sandboxed Proot command cleanly and return stdout/stderr.",
                    activeDirectives = emptyList(),
                    activeSkills = listOf(
                        BrainSkillPayload(
                            name = "Proot Kali Shell Execution",
                            triggerCommand = "/proot",
                            category = "Sandbox & CLI"
                        )
                    ),
                    ragSnippets = emptyList(),
                    gotchas = emptyList(),
                    attachments = emptyList(),
                    scratchpad = ""
                )
                writer.write(inferAdapter.toJson(envelope))
                writer.newLine()
                writer.flush()

                val collected = StringBuilder()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) continue
                    val event = runCatching { inboundAdapter.fromJson(line) }.getOrNull() ?: continue
                    when (event.type) {
                        "TOKEN_DELTA" -> collected.append(event.delta.orEmpty())
                        "TASK_COMPLETED" -> break
                        "TASK_FAILED" -> throw IOException(event.error ?: "Proot command failed")
                    }
                }
                val raw = collected.toString().trimEnd()
                if (raw.isBlank()) listOf("(no output)") else raw.lines()
            }
        }
    }

    private fun sendOneWayEvent(socketName: String, jsonLine: String): Boolean {
        val cleanName = socketName.trim().ifBlank { "lilith_brain_uds" }
        return runCatching {
            openSocket(cleanName, timeoutMs = 450).use { sock ->
                val writer = BufferedWriter(OutputStreamWriter(sock.outputStream, Charsets.UTF_8))
                writer.write(jsonLine)
                writer.newLine()
                writer.flush()
            }
            true
        }.getOrDefault(false)
    }

    fun sendVoiceBargeIn(socketName: String, requestId: String? = activeRequestId) {
        val payload = simpleAdapter.toJson(
            BrainSimpleOutbound(
                type = "VOICE_BARGE_IN",
                requestId = requestId?.ifBlank { null }
            )
        )
        val sock = activeSocket
        if (sock != null) {
            runCatching {
                val writer = BufferedWriter(OutputStreamWriter(sock.outputStream, Charsets.UTF_8))
                writer.write(payload)
                writer.newLine()
                writer.flush()
            }
            runCatching { sock.close() }
        } else {
            sendOneWayEvent(socketName, payload)
        }
        _connectionState.value = _connectionState.value.copy(
            status = BrainLinkStatus.STANDBY,
            transport = "UDS (@$socketName)",
            lastSignal = "VOICE_BARGE_IN"
        )
    }

    fun cancelActiveTask(socketName: String, requestId: String? = null) {
        val sock = activeSocket ?: return
        val resolvedReqId = requestId ?: activeRequestId
        runCatching {
            val writer = BufferedWriter(OutputStreamWriter(sock.outputStream, Charsets.UTF_8))
            writer.write(simpleAdapter.toJson(BrainSimpleOutbound(type = "CANCEL_TASK", requestId = resolvedReqId)))
            writer.newLine()
            writer.flush()
        }
        runCatching { sock.close() }
        _connectionState.value = _connectionState.value.copy(
            status = BrainLinkStatus.STANDBY,
            transport = "UDS (@$socketName)",
            lastSignal = "CANCELLED"
        )
    }
}
