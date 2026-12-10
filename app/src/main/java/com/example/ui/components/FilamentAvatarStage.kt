package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.util.Base64
import android.view.Choreographer
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.SurfaceView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberSurfaceCard
import com.example.ui.theme.OledBlack
import com.google.android.filament.IndirectLight
import com.google.android.filament.Skybox
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private object FilamentRuntimeSupport {
    private var attempted = false
    var available = false
        private set

    fun ensureInitialized(): Boolean {
        if (!attempted) {
            attempted = true
            available = runCatching {
                Utils.init()
                true
            }.getOrDefault(false)
        }
        return available
    }
}

private class LoadedAvatarAsset(
    val directBuffer: ByteBuffer,
    val isBinaryGlb: Boolean,
    val baseDir: File?
)

private class MorphChannelHolder {
    @Volatile
    var channels: List<MorphChannel> = emptyList()
}

private data class MorphChannel(
    val instance: Int,
    val count: Int,
    val aaIdx: Int,
    val ihIdx: Int,
    val ohIdx: Int,
    val eeIdx: Int,
    val blinkIdx: Int,
    val blinkLeftIdx: Int,
    val blinkRightIdx: Int,
    val joyIdx: Int,
    val angryIdx: Int,
    val sorrowIdx: Int,
    val surpriseIdx: Int,
    val buffer: FloatArray
)

/**
 * Renders a real Android Filament 3D PBR stage when a valid .glb / .vrm / .gltf mesh
 * is available and GLES 3.0 initializes, with automatic fallback to the Compose Cyber Hologram Rig.
 * Supports 1-finger orbit rotation and 2-finger pinch-to-zoom on both 3D Filament and Hologram stages.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun FilamentAvatarStage(
    avatarSource: String?,
    isMicListening: Boolean,
    isTtsSpeaking: Boolean,
    isLipSyncing: Boolean,
    micRmsLevel: Float,
    accent: Color,
    emotionTag: String = "",
    zoomResetSignal: Int = 0,
    onZoomScaleChanged: (Float) -> Unit = {},
    onRenderHealthy: () -> Unit = {},
    onRenderFailure: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var loadedAsset by remember { mutableStateOf<LoadedAvatarAsset?>(null) }
    var activeRendererLabel by remember { mutableStateOf("HOLOGRAM RIG") }
    var filamentRenderFailed by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1.0f) }

    LaunchedEffect(zoomResetSignal) {
        if (zoomResetSignal > 0) {
            zoomScale = 1.0f
            onZoomScaleChanged(1.0f)
        }
    }

    LaunchedEffect(avatarSource) {
        filamentRenderFailed = false
        if (avatarSource.isNullOrBlank()) {
            loadedAsset = null
            activeRendererLabel = "HOLOGRAM RIG"
            return@LaunchedEffect
        }
        val asset = withContext(Dispatchers.IO) {
            loadAvatarAsset(context, avatarSource)
        }
        if (asset != null && FilamentRuntimeSupport.ensureInitialized()) {
            loadedAsset = asset
            activeRendererLabel = "FILAMENT 3D"
        } else {
            loadedAsset = null
            activeRendererLabel = if (asset == null) "HOLOGRAM RIG" else "HOLOGRAM FALLBACK"
            onRenderFailure("Unsupported or unreadable 3D avatar file")
        }
    }

    val useFilament = loadedAsset != null && !filamentRenderFailed
    val zoomLabel = String.format(Locale.US, "%.1fx", zoomScale)

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("avatar_stage_container"),
        contentAlignment = Alignment.Center
    ) {
        if (useFilament) {
            FilamentGlbSurface(
                asset = loadedAsset!!,
                isSpeakingOrSyncing = isTtsSpeaking || isLipSyncing,
                isMicListening = isMicListening,
                emotionTag = emotionTag,
                zoomScale = zoomScale,
                zoomResetSignal = zoomResetSignal,
                onZoomScaleChange = { nextZoom ->
                    zoomScale = nextZoom
                    onZoomScaleChanged(nextZoom)
                },
                onRenderHealthy = onRenderHealthy,
                onFailure = { reason ->
                    filamentRenderFailed = true
                    activeRendererLabel = "HOLOGRAM FALLBACK"
                    onRenderFailure(reason)
                }
            )
        } else {
            ComposeHologramFallbackRig(
                isMicListening = isMicListening,
                isTtsSpeaking = isTtsSpeaking,
                isLipSyncing = isLipSyncing,
                micRmsLevel = micRmsLevel,
                accent = accent,
                zoomScale = zoomScale,
                zoomResetSignal = zoomResetSignal,
                onZoomScaleChange = { nextZoom ->
                    zoomScale = nextZoom
                    onZoomScaleChanged(nextZoom)
                }
            )
        }

        // Compact Renderer + Zoom Readout Badge (tap when zoomed to reset to 1.0x)
        Surface(
            onClick = {
                zoomScale = 1.0f
                onZoomScaleChanged(1.0f)
            },
            color = CyberSurfaceCard.copy(alpha = 0.78f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, (if (useFilament) CyberCyan else accent).copy(alpha = 0.55f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 16.dp)
                .testTag("avatar_renderer_badge")
        ) {
            Text(
                text = "$activeRendererLabel • $zoomLabel",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (useFilament) CyberCyan else accent,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
            )
        }
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun FilamentGlbSurface(
    asset: LoadedAvatarAsset,
    isSpeakingOrSyncing: Boolean,
    isMicListening: Boolean,
    emotionTag: String,
    zoomScale: Float,
    zoomResetSignal: Int,
    onZoomScaleChange: (Float) -> Unit,
    onRenderHealthy: () -> Unit,
    onFailure: (String) -> Unit
) {
    var viewerHolder by remember { mutableStateOf<ModelViewer?>(null) }
    var surfaceViewHolder by remember { mutableStateOf<SurfaceView?>(null) }
    val morphHolder = remember { MorphChannelHolder() }
    var healthyReported by remember(asset) { mutableStateOf(false) }

    val baseRootTransform = remember { FloatArray(16) }
    var hasBaseRootTransform by remember { mutableStateOf(false) }
    val modelPanOffset = remember { FloatArray(3) }

    val choreographer = remember { Choreographer.getInstance() }
    val startTimeNanos = remember { System.nanoTime() }

    val speakingState by rememberUpdatedState(isSpeakingOrSyncing)
    val listeningState by rememberUpdatedState(isMicListening)
    val latestEmotionTag by rememberUpdatedState(emotionTag)
    val latestZoomScale by rememberUpdatedState(zoomScale)
    val latestOnZoomScaleChange by rememberUpdatedState(onZoomScaleChange)
    val latestOnRenderHealthy by rememberUpdatedState(onRenderHealthy)
    val latestOnFailure by rememberUpdatedState(onFailure)

    fun captureBaseRootTransform(mv: ModelViewer) {
        val rootEntity = mv.asset?.root ?: 0
        val tm = mv.engine.transformManager
        if (rootEntity != 0 && tm.hasComponent(rootEntity)) {
            tm.getTransform(tm.getInstance(rootEntity), baseRootTransform)
            hasBaseRootTransform = true
        } else {
            hasBaseRootTransform = false
        }
    }

    fun applyRootPanTransform(mv: ModelViewer) {
        if (!hasBaseRootTransform) return
        val rootEntity = mv.asset?.root ?: 0
        val tm = mv.engine.transformManager
        if (rootEntity != 0 && tm.hasComponent(rootEntity)) {
            val mat = baseRootTransform.copyOf()
            mat[12] += modelPanOffset[0]
            mat[13] += modelPanOffset[1]
            mat[14] += modelPanOffset[2]
            tm.setTransform(tm.getInstance(rootEntity), mat)
        }
    }

    val frameCallback = remember {
        object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                choreographer.postFrameCallback(this)
                val mv = viewerHolder ?: return
                val sv = surfaceViewHolder ?: return
                if (!sv.holder.surface.isValid) return
                runCatching {
                    val elapsedSec = ((frameTimeNanos - startTimeNanos) / 1_000_000_000.0).toFloat()
                    mv.animator?.let { anim ->
                        if (anim.animationCount > 0) {
                            val speed = if (speakingState) 1.35f else if (listeningState) 1.1f else 0.75f
                            anim.applyAnimation(0, elapsedSec * speed)
                            anim.updateBoneMatrices()
                        }
                    }
                    val channels = morphHolder.channels
                    if (channels.isNotEmpty() && mv.asset != null) {
                        applyFacialMorphFrame(
                            mv = mv,
                            channels = channels,
                            elapsedSec = elapsedSec,
                            speaking = speakingState,
                            emotionTag = latestEmotionTag
                        )
                    }
                    mv.render(frameTimeNanos)
                    if (!healthyReported && mv.asset != null) {
                        healthyReported = true
                        latestOnRenderHealthy()
                    }
                }.onFailure { err ->
                    morphHolder.channels = emptyList()
                    latestOnFailure(err.message ?: "Filament frame render failed")
                }
            }
        }
    }

    LaunchedEffect(asset, viewerHolder) {
        val mv = viewerHolder ?: return@LaunchedEffect
        runCatching {
            morphHolder.channels = emptyList()
            hasBaseRootTransform = false
            modelPanOffset.fill(0f)
            mv.destroyModel()
            val buf = asset.directBuffer.duplicate().apply { rewind() }
            if (asset.isBinaryGlb) {
                mv.loadModelGlb(buf)
            } else {
                mv.loadModelGltf(buf) { uri ->
                    resolveGltfResourceBuffer(uri, asset.baseDir)
                }
            }
            if (mv.asset == null) {
                error("Filament could not parse 3D model")
            }
            mv.transformToUnitCube()
            captureBaseRootTransform(mv)
            mv.cameraFocalLength = (28f * latestZoomScale).coerceIn(12f, 96f)
            morphHolder.channels = extractMorphChannels(mv)
        }.onFailure { err ->
            morphHolder.channels = emptyList()
            hasBaseRootTransform = false
            latestOnFailure(err.message ?: "3D avatar load failed")
        }
    }

    LaunchedEffect(zoomScale) {
        val mv = viewerHolder ?: return@LaunchedEffect
        runCatching {
            mv.cameraFocalLength = (28f * zoomScale).coerceIn(12f, 96f)
        }
    }

    LaunchedEffect(zoomResetSignal) {
        if (zoomResetSignal > 0) {
            modelPanOffset.fill(0f)
            val mv = viewerHolder ?: return@LaunchedEffect
            runCatching {
                mv.cameraFocalLength = 28f
                mv.clearRootTransform()
                mv.transformToUnitCube()
                captureBaseRootTransform(mv)
            }
        }
    }

    DisposableEffect(Unit) {
        choreographer.postFrameCallback(frameCallback)
        onDispose {
            choreographer.removeFrameCallback(frameCallback)
            morphHolder.channels = emptyList()
            hasBaseRootTransform = false
            val mv = viewerHolder
            viewerHolder = null
            surfaceViewHolder = null
            runCatching { mv?.destroyModel() }
        }
    }

    AndroidView(
        modifier = Modifier
            .fillMaxSize()
            .testTag("filament_surface_view"),
        factory = { ctx ->
            SurfaceView(ctx).apply {
                surfaceViewHolder = this
                var activeViewer: ModelViewer? = null
                var wasMultiTouch = false
                var prevMidX = 0f
                var prevMidY = 0f
                val camMatrix = FloatArray(16)

                val scaleDetector = ScaleGestureDetector(
                    ctx,
                    object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                        override fun onScale(detector: ScaleGestureDetector): Boolean {
                            val updated = (latestZoomScale * detector.scaleFactor).coerceIn(0.45f, 3.2f)
                            latestOnZoomScaleChange(updated)
                            runCatching {
                                activeViewer?.cameraFocalLength = (28f * updated).coerceIn(12f, 96f)
                            }
                            return true
                        }
                    }
                )
                val created = runCatching {
                    ModelViewer(this).apply {
                        cameraFocalLength = (28f * latestZoomScale).coerceIn(12f, 96f)
                        scene.skybox = Skybox.Builder()
                            .color(0.0f, 0.0f, 0.0f, 1.0f)
                            .build(engine)
                        scene.indirectLight = IndirectLight.Builder()
                            .irradiance(1, floatArrayOf(0.85f, 0.92f, 0.96f))
                            .intensity(28_000f)
                            .build(engine)
                    }
                }.getOrElse { err ->
                    latestOnFailure(err.message ?: "Filament ModelViewer init failed")
                    null
                }
                activeViewer = created
                viewerHolder = created
                setOnTouchListener { _, event ->
                    scaleDetector.onTouchEvent(event)
                    val mv = activeViewer
                    val pointers = event.pointerCount
                    when {
                        pointers >= 2 -> {
                            val midX = 0.5f * (event.getX(0) + event.getX(1))
                            val midY = 0.5f * (event.getY(0) + event.getY(1))
                            if (!wasMultiTouch) {
                                wasMultiTouch = true
                                prevMidX = midX
                                prevMidY = midY
                                if (mv != null) {
                                    val cancelEvent = MotionEvent.obtain(event).apply {
                                        action = MotionEvent.ACTION_CANCEL
                                    }
                                    runCatching { mv.onTouchEvent(cancelEvent) }
                                    cancelEvent.recycle()
                                }
                            } else if (event.actionMasked == MotionEvent.ACTION_MOVE && mv != null) {
                                val dxPx = midX - prevMidX
                                val dyPx = midY - prevMidY
                                prevMidX = midX
                                prevMidY = midY
                                runCatching {
                                    mv.camera.getModelMatrix(camMatrix)
                                    val scale = 2.15f / (height.toFloat().coerceAtLeast(320f) * latestZoomScale.coerceAtLeast(0.45f))
                                    val worldDx = dxPx * scale
                                    val worldDy = -dyPx * scale
                                    modelPanOffset[0] = (modelPanOffset[0] + camMatrix[0] * worldDx + camMatrix[4] * worldDy).coerceIn(-2.5f, 2.5f)
                                    modelPanOffset[1] = (modelPanOffset[1] + camMatrix[1] * worldDx + camMatrix[5] * worldDy).coerceIn(-2.5f, 2.5f)
                                    modelPanOffset[2] = (modelPanOffset[2] + camMatrix[2] * worldDx + camMatrix[6] * worldDy).coerceIn(-2.5f, 2.5f)
                                    applyRootPanTransform(mv)
                                }
                            }
                        }
                        event.actionMasked == MotionEvent.ACTION_UP ||
                            event.actionMasked == MotionEvent.ACTION_CANCEL -> {
                            if (!wasMultiTouch) {
                                mv?.onTouchEvent(event)
                            }
                            wasMultiTouch = false
                        }
                        else -> {
                            if (!wasMultiTouch) {
                                mv?.onTouchEvent(event)
                            }
                        }
                    }
                    true
                }
            }
        }
    )
}

private fun extractMorphChannels(mv: ModelViewer): List<MorphChannel> {
    val loaded = mv.asset ?: return emptyList()
    val rm = mv.engine.renderableManager
    val channels = ArrayList<MorphChannel>()
    for (entity in loaded.entities) {
        if (!rm.hasComponent(entity)) continue
        val instance = rm.getInstance(entity)
        if (instance == 0) continue
        val count = rm.getMorphTargetCount(instance)
        if (count <= 0 || count > 2048) continue
        val names = runCatching { loaded.getMorphTargetNames(entity) }.getOrNull().orEmpty()
        val lowerNames = names.mapNotNull { it?.lowercase(Locale.US) }

        fun findIdx(vararg keys: String): Int {
            return lowerNames.indexOfFirst { name ->
                keys.any { k ->
                    name == k ||
                        name.endsWith("_$k") ||
                        name.endsWith(".$k") ||
                        name.contains(k)
                }
            }
        }

        val aaIdx = findIdx("vrc.v_aa", "fcl_mth_a", "mouthopen", "jawopen", "viseme_aa", "aa")
        val ihIdx = findIdx("vrc.v_ih", "fcl_mth_i", "viseme_ih", "ih")
        val ohIdx = findIdx("vrc.v_oh", "fcl_mth_o", "mouthfunnel", "viseme_oh", "oh")
        val eeIdx = findIdx("vrc.v_e", "fcl_mth_e", "viseme_e", "ee")
        val blinkIdx = findIdx("fcl_eye_close", "eyeblink", "blink")
        val blinkLIdx = findIdx("fcl_eye_close_l", "blink_l", "blinkleft", "eyeblinkleft")
        val blinkRIdx = findIdx("fcl_eye_close_r", "blink_r", "blinkright", "eyeblinkright")
        val joyIdx = findIdx("fcl_all_joy", "happy", "smile", "joy")
        val angryIdx = findIdx("fcl_all_angry", "angry")
        val sorrowIdx = findIdx("fcl_all_sorrow", "sorrow", "sad")
        val surpriseIdx = findIdx("fcl_all_fun", "surprised", "surprise", "fun")

        if (listOf(aaIdx, ihIdx, ohIdx, eeIdx, blinkIdx, blinkLIdx, blinkRIdx, joyIdx, angryIdx, sorrowIdx, surpriseIdx).any { it >= 0 }) {
            channels += MorphChannel(
                instance = instance,
                count = count,
                aaIdx = aaIdx,
                ihIdx = ihIdx,
                ohIdx = ohIdx,
                eeIdx = eeIdx,
                blinkIdx = blinkIdx,
                blinkLeftIdx = blinkLIdx,
                blinkRightIdx = blinkRIdx,
                joyIdx = joyIdx,
                angryIdx = angryIdx,
                sorrowIdx = sorrowIdx,
                surpriseIdx = surpriseIdx,
                buffer = FloatArray(count)
            )
        }
    }
    return channels
}

private fun applyFacialMorphFrame(
    mv: ModelViewer,
    channels: List<MorphChannel>,
    elapsedSec: Float,
    speaking: Boolean,
    emotionTag: String
) {
    if (mv.asset == null) return
    val rm = mv.engine.renderableManager
    val blinkCycle = elapsedSec % 4.2f
    val blinkWeight = when {
        blinkCycle in 0.0f..0.09f -> (blinkCycle / 0.09f).coerceIn(0f, 1f)
        blinkCycle in 0.09f..0.20f -> (1f - (blinkCycle - 0.09f) / 0.11f).coerceIn(0f, 1f)
        else -> 0f
    }

    val aaW = if (speaking) ((sin(elapsedSec * 14.5f) * 0.5f + 0.5f) * 0.72f).coerceIn(0f, 1f) else 0f
    val ohW = if (speaking) ((sin(elapsedSec * 9.8f + 1.4f) * 0.5f + 0.5f) * 0.45f).coerceIn(0f, 1f) else 0f
    val eeW = if (speaking) ((cos(elapsedSec * 11.2f) * 0.5f + 0.5f) * 0.35f).coerceIn(0f, 1f) else 0f
    val ihW = if (speaking) ((sin(elapsedSec * 16.0f + 2.2f) * 0.5f + 0.5f) * 0.30f).coerceIn(0f, 1f) else 0f

    val cue = emotionTag.lowercase(Locale.US)
    val joyW = if (cue.contains("playful") || cue.contains("happy") || cue.contains("joy") || cue.contains("warm") || cue.contains("flirty")) 0.55f else 0f
    val angryW = if (cue.contains("angry") || cue.contains("fierce") || cue.contains("strict")) 0.55f else 0f
    val sorrowW = if (cue.contains("sad") || cue.contains("sorrow") || cue.contains("melancholy")) 0.55f else 0f
    val surpriseW = if (cue.contains("surpris") || cue.contains("curious") || cue.contains("tease")) 0.45f else 0f

    for (ch in channels) {
        if (rm.getMorphTargetCount(ch.instance) < ch.count) continue
        val buf = ch.buffer
        buf.fill(0f)
        if (ch.aaIdx in 0 until ch.count) buf[ch.aaIdx] = aaW
        if (ch.ihIdx in 0 until ch.count) buf[ch.ihIdx] = ihW
        if (ch.ohIdx in 0 until ch.count) buf[ch.ohIdx] = ohW
        if (ch.eeIdx in 0 until ch.count) buf[ch.eeIdx] = eeW
        if (ch.blinkIdx in 0 until ch.count) buf[ch.blinkIdx] = blinkWeight
        if (ch.blinkLeftIdx in 0 until ch.count) buf[ch.blinkLeftIdx] = blinkWeight
        if (ch.blinkRightIdx in 0 until ch.count) buf[ch.blinkRightIdx] = blinkWeight
        if (ch.joyIdx in 0 until ch.count) buf[ch.joyIdx] = joyW
        if (ch.angryIdx in 0 until ch.count) buf[ch.angryIdx] = angryW
        if (ch.sorrowIdx in 0 until ch.count) buf[ch.sorrowIdx] = sorrowW
        if (ch.surpriseIdx in 0 until ch.count) buf[ch.surpriseIdx] = surpriseW
        rm.setMorphWeights(ch.instance, buf, 0)
    }
}

@Composable
private fun ComposeHologramFallbackRig(
    isMicListening: Boolean,
    isTtsSpeaking: Boolean,
    isLipSyncing: Boolean,
    micRmsLevel: Float,
    accent: Color,
    zoomScale: Float,
    zoomResetSignal: Int,
    onZoomScaleChange: (Float) -> Unit
) {
    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    val latestZoom by rememberUpdatedState(zoomScale)
    val latestOnZoomChange by rememberUpdatedState(onZoomScaleChange)

    LaunchedEffect(zoomResetSignal) {
        if (zoomResetSignal > 0) {
            panOffset = Offset.Zero
            yaw = 0f
            pitch = 0f
        }
    }

    val infinite = rememberInfiniteTransition(label = "avatar_hologram_idle")
    val breathe by infinite.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Reverse),
        label = "breathe"
    )
    val lipPulse by infinite.animateFloat(
        initialValue = 0.2f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(150, easing = LinearEasing), RepeatMode.Reverse),
        label = "lip_pulse"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (pressedCount >= 2) {
                            if (zoom != 1f) {
                                val updatedZoom = (latestZoom * zoom).coerceIn(0.45f, 3.2f)
                                latestOnZoomChange(updatedZoom)
                            }
                            if (pan != Offset.Zero) {
                                val maxX = size.width * 0.45f
                                val maxY = size.height * 0.45f
                                panOffset = Offset(
                                    x = (panOffset.x + pan.x).coerceIn(-maxX, maxX),
                                    y = (panOffset.y + pan.y).coerceIn(-maxY, maxY)
                                )
                            }
                            event.changes.forEach { it.consume() }
                        } else if (pressedCount == 1 && pan != Offset.Zero) {
                            yaw = (yaw + pan.x * 0.18f).coerceIn(-40f, 40f)
                            pitch = (pitch - pan.y * 0.18f).coerceIn(-30f, 30f)
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val orbSize = (maxHeight * 0.56f).coerceIn(88.dp, 220.dp)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f + panOffset.x, size.height / 2f + panOffset.y)
            val baseRadius = (size.minDimension * 0.34f * zoomScale).coerceIn(32f, size.maxDimension * 0.85f)
            val activeBoost = when {
                isMicListening -> micRmsLevel * 28f
                isTtsSpeaking || isLipSyncing -> lipPulse * 22f
                else -> 0f
            }
            val glowColor = if (isMicListening) accent else if (isTtsSpeaking || isLipSyncing) CyberCyan else accent

            drawCircle(
                brush = Brush.radialGradient(
                    listOf(glowColor.copy(alpha = if (isMicListening || isTtsSpeaking) 0.34f else 0.2f), Color.Transparent),
                    center = center,
                    radius = (baseRadius * 1.4f).coerceAtLeast(1f)
                ),
                radius = (baseRadius * 1.4f).coerceAtLeast(1f),
                center = center
            )

            drawCircle(
                color = glowColor.copy(alpha = if (isMicListening || isTtsSpeaking || isLipSyncing) 0.92f else 0.38f),
                radius = baseRadius + activeBoost * 0.45f,
                center = center,
                style = Stroke(width = if (isMicListening || isTtsSpeaking) 5f else 2.5f)
            )

            if (isMicListening || isTtsSpeaking || isLipSyncing) {
                val spokeCount = 32
                for (i in 0 until spokeCount) {
                    val angle = (i.toFloat() / spokeCount) * 6.283185f
                    val level = if (isMicListening) micRmsLevel else lipPulse
                    val len = 10f + 22f * level * ((sin(angle * 4f + lipPulse * 6.28f) + 1f) * 0.5f)
                    val rInner = baseRadius + 10f
                    val rOuter = rInner + len
                    drawLine(
                        color = glowColor.copy(alpha = 0.8f),
                        start = Offset(center.x + cos(angle) * rInner, center.y + sin(angle) * rInner),
                        end = Offset(center.x + cos(angle) * rOuter, center.y + sin(angle) * rOuter),
                        strokeWidth = 3f
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                scaleX = zoomScale
                scaleY = zoomScale
                rotationY = yaw
                rotationX = pitch
                translationX = panOffset.x
                translationY = breathe + panOffset.y
            }
        ) {
            Surface(
                shape = CircleShape,
                color = OledBlack,
                border = BorderStroke(
                    width = if (isMicListening || isTtsSpeaking) 3.dp else 2.dp,
                    color = if (isTtsSpeaking) CyberCyan else accent
                ),
                modifier = Modifier.size(orbSize)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.lilith_icon),
                    contentDescription = "Lilith-OS Interactive Voice Avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until 7) {
                    val weightFactor = when {
                        isTtsSpeaking || isLipSyncing -> ((sin(lipPulse * 6.28f + i * 0.9f) + 1f) * 0.5f)
                        isMicListening -> micRmsLevel * ((sin(lipPulse * 4f + i) + 1f) * 0.5f)
                        else -> 0.15f
                    }
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height((6 + 18 * weightFactor).dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                when {
                                    isTtsSpeaking || isLipSyncing -> CyberCyan
                                    isMicListening -> accent
                                    else -> accent.copy(alpha = 0.35f)
                                }
                            )
                    )
                }
            }
        }
    }
}

private fun loadAvatarAsset(context: Context, source: String): LoadedAvatarAsset? {
    return runCatching {
        var baseDir: File? = null
        val directBuffer = when {
            source.startsWith("content://") -> {
                val uri = Uri.parse(source)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    readStreamToDirectBuffer(stream, expectedSize = -1)
                }
            }
            source.startsWith("file://") -> {
                val file = File(Uri.parse(source).path.orEmpty())
                baseDir = file.parentFile
                if (file.exists() && file.canRead()) {
                    file.inputStream().use { stream ->
                        readStreamToDirectBuffer(stream, expectedSize = file.length().toInt().coerceAtLeast(0))
                    }
                } else null
            }
            else -> {
                val file = File(source)
                baseDir = file.parentFile
                if (file.exists() && file.canRead()) {
                    file.inputStream().use { stream ->
                        readStreamToDirectBuffer(stream, expectedSize = file.length().toInt().coerceAtLeast(0))
                    }
                } else null
            }
        } ?: return null

        val headerSize = minOf(directBuffer.remaining(), 4096)
        val headerBytes = ByteArray(headerSize)
        directBuffer.duplicate().apply {
            rewind()
            get(headerBytes, 0, headerSize)
        }

        when {
            isValidGlbHeader(headerBytes) -> LoadedAvatarAsset(directBuffer = directBuffer, isBinaryGlb = true, baseDir = baseDir)
            isValidGltfJson(headerBytes) -> LoadedAvatarAsset(directBuffer = directBuffer, isBinaryGlb = false, baseDir = baseDir)
            else -> null
        }
    }.getOrNull()
}

private fun readStreamToDirectBuffer(stream: java.io.InputStream, expectedSize: Int): ByteBuffer? {
    if (expectedSize > 0) {
        val buf = ByteBuffer.allocateDirect(expectedSize)
        val chunk = ByteArray(64 * 1024)
        while (true) {
            val read = stream.read(chunk)
            if (read <= 0) break
            if (buf.remaining() < read) {
                // Fallback if file grew during read
                val grown = ByteBuffer.allocateDirect(buf.position() + read + 64 * 1024)
                buf.flip()
                grown.put(buf)
                grown.put(chunk, 0, read)
                val rest = stream.readBytes()
                val total = ByteBuffer.allocateDirect(grown.position() + rest.size)
                grown.flip()
                total.put(grown)
                total.put(rest)
                total.flip()
                return total
            }
            buf.put(chunk, 0, read)
        }
        buf.flip()
        return buf
    } else {
        val baos = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        while (true) {
            val read = stream.read(chunk)
            if (read <= 0) break
            baos.write(chunk, 0, read)
        }
        val raw = baos.toByteArray()
        if (raw.isEmpty()) return null
        return ByteBuffer.allocateDirect(raw.size).apply {
            put(raw)
            flip()
        }
    }
}

private fun resolveGltfResourceBuffer(uri: String, baseDir: File?): ByteBuffer {
    if (uri.startsWith("data:", ignoreCase = true)) {
        val base64Part = uri.substringAfter("base64,", "")
        if (base64Part.isNotBlank()) {
            val decoded = Base64.decode(base64Part, Base64.DEFAULT)
            return ByteBuffer.allocateDirect(decoded.size).apply {
                put(decoded)
                flip()
            }
        }
    }
    if (baseDir != null && !uri.contains("..")) {
        val cleanRel = Uri.decode(uri).removePrefix("./")
        val target = File(baseDir, cleanRel)
        val canonicalBase = runCatching { baseDir.canonicalFile }.getOrNull()
        val canonicalTarget = runCatching { target.canonicalFile }.getOrNull()
        if (canonicalBase != null && canonicalTarget != null &&
            canonicalTarget.path.startsWith(canonicalBase.path + File.separator) &&
            canonicalTarget.exists() && canonicalTarget.canRead()
        ) {
            return canonicalTarget.inputStream().use { stream ->
                readStreamToDirectBuffer(stream, canonicalTarget.length().toInt().coerceAtLeast(0))
            } ?: ByteBuffer.allocateDirect(0)
        }
    }
    return ByteBuffer.allocateDirect(0)
}

private fun isValidGlbHeader(bytes: ByteArray): Boolean {
    if (bytes.size < 12) return false
    // Magic "glTF" in little-endian: 0x67, 0x6C, 0x54, 0x46 (used by both .glb and .vrm)
    return bytes[0] == 0x67.toByte() &&
        bytes[1] == 0x6C.toByte() &&
        bytes[2] == 0x54.toByte() &&
        bytes[3] == 0x46.toByte()
}

private fun isValidGltfJson(bytes: ByteArray): Boolean {
    if (bytes.size < 16) return false
    val head = String(bytes, 0, minOf(bytes.size, 4096), Charsets.UTF_8).trimStart()
    return head.startsWith("{") && (head.contains("\"asset\"") || head.contains("\"scenes\"") || head.contains("\"nodes\""))
}
