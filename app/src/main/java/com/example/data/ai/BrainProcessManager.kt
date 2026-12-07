package com.example.data.ai

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader

/**
 * Manages the native lilith_brain daemon lifecycle, anchors argv[1] to app filesDir,
 * and streams stdout/stderr logs so Terminal and Gotcha diagnostics reflect live daemon output.
 */
class BrainProcessManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onDaemonLine: (line: String, isError: Boolean) -> Unit = { _, _ -> },
    private val onUnexpectedExit: (exitCode: Int, tailLogs: String) -> Unit = { _, _ -> }
) {
    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    @Volatile
    private var process: Process? = null
    private var monitorJob: Job? = null

    fun isRunning(): Boolean {
        val p = process ?: return false
        return runCatching { p.isAlive }.getOrDefault(false)
    }

    fun resolveBinaryPath(explicitPath: String? = null): String? {
        val candidatePaths = listOfNotNull(
            explicitPath?.takeIf { it.isNotBlank() },
            File(context.applicationInfo.nativeLibraryDir, "liblilith_brain.so").absolutePath,
            File(context.filesDir, "bin/lilith_brain").absolutePath,
            File(context.filesDir, "lilith_brain").absolutePath
        )
        return candidatePaths.firstOrNull { path ->
            val f = File(path)
            !path.contains("..") && f.exists() && f.canExecute()
        }
    }

    fun launchDaemon(binaryPath: String? = null): Result<String> {
        if (isRunning()) {
            return Result.success("lilith_brain daemon already active")
        }
        return runCatching {
            val dataDir = context.filesDir.absolutePath
            val resolvedBinary = resolveBinaryPath(binaryPath)
                ?: error("lilith_brain binary not found in nativeLibraryDir or filesDir/bin")

            val proc = ProcessBuilder(resolvedBinary, dataDir)
                .directory(context.filesDir)
                .apply {
                    environment()["LILITH_DATA_DIR"] = dataDir
                }
                .start()

            process = proc
            appendLog("[BRAIN] Started $resolvedBinary $dataDir", isError = false)
            startStreamMonitors(proc)
            resolvedBinary
        }
    }

    fun stopDaemon() {
        monitorJob?.cancel()
        monitorJob = null
        val p = process
        process = null
        if (p != null) {
            runCatching { p.destroy() }
            appendLog("[BRAIN] Daemon process stopped.", isError = false)
        }
    }

    private fun startStreamMonitors(proc: Process) {
        monitorJob?.cancel()
        monitorJob = scope.launch(Dispatchers.IO) {
            val outJob = launch { drainStream(proc.inputStream, isError = false) }
            val errJob = launch { drainStream(proc.errorStream, isError = true) }
            val exitCode = runCatching { proc.waitFor() }.getOrDefault(-1)
            outJob.join()
            errJob.join()
            if (process === proc) {
                process = null
                val tail = _logs.value.takeLast(6).joinToString(" | ")
                appendLog("[BRAIN] Process exited (code=$exitCode)", isError = exitCode != 0)
                if (exitCode != 0) {
                    onUnexpectedExit(exitCode, tail)
                }
            }
        }
    }

    private fun drainStream(stream: InputStream, isError: Boolean) {
        runCatching {
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isNotBlank()) {
                        appendLog(if (isError) "[STDERR] $line" else line, isError = isError)
                    }
                }
            }
        }
    }

    private fun appendLog(line: String, isError: Boolean) {
        _logs.value = (_logs.value + line).takeLast(150)
        onDaemonLine(line, isError)
    }
}
