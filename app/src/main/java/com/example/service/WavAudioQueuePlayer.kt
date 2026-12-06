package com.example.service

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import com.example.data.ai.TtsAudioFrameEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.resume

/**
 * Sequential WAV audio queue player for C++ Brain TTS_AUDIO_FRAME clauses.
 * Honors prePauseMs, pitchScale, and timeRatio, and supports instant flush on VOICE_BARGE_IN.
 */
class WavAudioQueuePlayer(
    private val context: Context,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onEmotionCue: (emotionTag: String, stinger: String) -> Unit = { _, _ -> },
    private val onQueueDrained: () -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val queue = ConcurrentLinkedQueue<TtsAudioFrameEvent>()
    private var playbackJob: Job? = null

    @Volatile
    private var activePlayer: MediaPlayer? = null

    @Volatile
    private var isStopped: Boolean = false

    fun enqueue(frame: TtsAudioFrameEvent) {
        if (frame.wavPath.isBlank() || frame.wavPath.contains("..")) return
        val wavFile = resolveSafeWavFile(frame.wavPath) ?: return
        if (!wavFile.exists() || !wavFile.isFile) return

        isStopped = false
        queue.offer(frame.copy(wavPath = wavFile.absolutePath))
        if (playbackJob?.isActive != true) {
            playbackJob = scope.launch { drainQueueLoop() }
        }
    }

    fun flushAndStop() {
        isStopped = true
        queue.clear()
        playbackJob?.cancel()
        playbackJob = null
        releaseActivePlayer()
        onSpeakingChanged(false)
    }

    fun release() {
        flushAndStop()
        scope.cancel()
    }

    private suspend fun drainQueueLoop() {
        try {
            while (!isStopped) {
                val frame = queue.poll() ?: break
                onEmotionCue(frame.emotionTag, frame.stinger)
                if (frame.prePauseMs > 0L) {
                    delay(frame.prePauseMs.coerceIn(0L, 4000L))
                }
                if (isStopped) break
                onSpeakingChanged(true)
                playWavSuspending(frame)
            }
        } finally {
            if (!isStopped) {
                onSpeakingChanged(false)
                if (queue.isEmpty()) {
                    onQueueDrained()
                }
            }
        }
    }

    private suspend fun playWavSuspending(frame: TtsAudioFrameEvent) {
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine<Unit> { cont ->
                val player = MediaPlayer()
                activePlayer = player
                var completed = false
                fun finish() {
                    if (!completed) {
                        completed = true
                        releaseActivePlayer()
                        if (cont.isActive) cont.resume(Unit)
                    }
                }
                cont.invokeOnCancellation {
                    finish()
                }
                runCatching {
                    player.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    player.setDataSource(frame.wavPath)
                    player.setOnCompletionListener { finish() }
                    player.setOnErrorListener { _, _, _ ->
                        finish()
                        true
                    }
                    player.prepare()
                    runCatching {
                        val params = PlaybackParams().apply {
                            pitch = frame.pitchScale.coerceIn(0.5f, 2.0f)
                            speed = frame.timeRatio.coerceIn(0.5f, 2.0f)
                        }
                        player.playbackParams = params
                    }
                    player.start()
                }.onFailure {
                    finish()
                }
            }
        }
    }

    private fun releaseActivePlayer() {
        val player = activePlayer
        activePlayer = null
        if (player != null) {
            runCatching { if (player.isPlaying) player.stop() }
            runCatching { player.release() }
        }
    }

    private fun resolveSafeWavFile(rawPath: String): File? {
        val candidate = File(rawPath)
        val canonical = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
        val allowedRoots = listOfNotNull(
            runCatching { context.filesDir.canonicalFile }.getOrNull(),
            runCatching { context.cacheDir.canonicalFile }.getOrNull(),
            runCatching { File("/tmp/lilith_os").canonicalFile }.getOrNull()
        )
        val isUnderAllowedRoot = allowedRoots.any { root ->
            canonical.path.startsWith(root.path + File.separator) || canonical.path == root.path
        }
        return if (isUnderAllowedRoot) canonical else null
    }
}
