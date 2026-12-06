package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.util.Base64
import android.view.Choreographer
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
import androidx.compose.foundation.gestures.detectTransformGestures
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

private data class LoadedAvatarAsset(
    val bytes: ByteArray,
    val isBinaryGlb: Boolean,
    val baseDir: File?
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
    zoomResetSignal: Int = 0,
    onZoomScaleChanged: (Float) -> Unit = {},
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
                zoomScale = zoomScale,
                zoomResetSignal = zoomResetSignal,
                onZoomScaleChange = { nextZoom ->
                    zoomScale = nextZoom
                    onZoomScaleChanged(nextZoom)
                },
                onFailure = {
                    filamentRenderFailed = true
                    activeRendererLabel = "HOLOGRAM FALLBACK"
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
    zoomScale: Float,
    zoomResetSignal: Int,
    onZoomScaleChange: (Float) -> Unit,
    onFailure: () -> Unit
) {
    var viewerHolder by remember { mutableStateOf<ModelViewer?>(null) }

    val choreographer = remember { Choreographer.getInstance() }
    val startTimeNanos = remember { System.nanoTime() }

    val speakingState by rememberUpdatedState(isSpeakingOrSyncing)
    val listeningState by rememberUpdatedState(isMicListening)
    val latestZoomScale by rememberUpdatedState(zoomScale)
    val latestOnZoomScaleChange by rememberUpdatedState(onZoomScaleChange)

    val frameCallback = remember {
        object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                choreographer.postFrameCallback(this)
                val mv = viewerHolder ?: return
                runCatching {
                    val elapsedSec = ((frameTimeNanos - startTimeNanos) / 1_000_000_000.0).toFloat()
                    mv.animator?.let { anim ->
                        if (anim.animationCount > 0) {
                            val speed = if (speakingState) 1.35f else if (listeningState) 1.1f else 0.75f
                            anim.applyAnimation(0, elapsedSec * speed)
                            anim.updateBoneMatrices()
                        }
                    }
                    mv.render(frameTimeNanos)
                }.onFailure {
                    onFailure()
                }
            }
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
            val mv = viewerHolder ?: return@LaunchedEffect
            runCatching {
                mv.cameraFocalLength = 28f
                mv.transformToUnitCube()
            }
        }
    }

    DisposableEffect(Unit) {
        choreographer.postFrameCallback(frameCallback)
        onDispose {
            choreographer.removeFrameCallback(frameCallback)
            runCatching { viewerHolder?.destroyModel() }
            viewerHolder = null
        }
    }

    AndroidView(
        modifier = Modifier
            .fillMaxSize()
            .testTag("filament_surface_view"),
        factory = { ctx ->
            SurfaceView(ctx).apply {
                var activeViewer: ModelViewer? = null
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
                }.getOrElse {
                    onFailure()
                    null
                }
                activeViewer = created
                viewerHolder = created
                setOnTouchListener { _, event ->
                    scaleDetector.onTouchEvent(event)
                    if (!scaleDetector.isInProgress && event.pointerCount <= 1) {
                        activeViewer?.onTouchEvent(event)
                    }
                    true
                }
            }
        },
        update = {
            val mv = viewerHolder ?: return@AndroidView
            runCatching {
                mv.destroyModel()
                if (asset.isBinaryGlb) {
                    mv.loadModelGlb(ByteBuffer.wrap(asset.bytes))
                } else {
                    mv.loadModelGltf(ByteBuffer.wrap(asset.bytes)) { uri ->
                        resolveGltfResourceBuffer(uri, asset.baseDir)
                    }
                }
                mv.transformToUnitCube()
                mv.cameraFocalLength = (28f * latestZoomScale).coerceIn(12f, 96f)
            }.onFailure {
                onFailure()
            }
        }
    )
}

@Composable
private fun ComposeHologramFallbackRig(
    isMicListening: Boolean,
    isTtsSpeaking: Boolean,
    isLipSyncing: Boolean,
    micRmsLevel: Float,
    accent: Color,
    zoomScale: Float,
    onZoomScaleChange: (Float) -> Unit
) {
    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0f) }
    val latestZoom by rememberUpdatedState(zoomScale)
    val latestOnZoomChange by rememberUpdatedState(onZoomScaleChange)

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
                detectTransformGestures { _, pan, zoom, _ ->
                    if (zoom != 1f) {
                        val updatedZoom = (latestZoom * zoom).coerceIn(0.45f, 3.2f)
                        latestOnZoomChange(updatedZoom)
                    }
                    if (pan != Offset.Zero) {
                        yaw = (yaw + pan.x * 0.18f).coerceIn(-40f, 40f)
                        pitch = (pitch - pan.y * 0.18f).coerceIn(-30f, 30f)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val orbSize = (maxHeight * 0.56f).coerceIn(88.dp, 220.dp)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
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
                translationY = breathe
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
        val bytes = when {
            source.startsWith("content://") -> {
                val uri = Uri.parse(source)
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }
            source.startsWith("file://") -> {
                val file = File(Uri.parse(source).path.orEmpty())
                baseDir = file.parentFile
                if (file.exists() && file.canRead()) file.readBytes() else null
            }
            else -> {
                val file = File(source)
                baseDir = file.parentFile
                if (file.exists() && file.canRead()) file.readBytes() else null
            }
        } ?: return null

        when {
            isValidGlbHeader(bytes) -> LoadedAvatarAsset(bytes = bytes, isBinaryGlb = true, baseDir = baseDir)
            isValidGltfJson(bytes) -> LoadedAvatarAsset(bytes = bytes, isBinaryGlb = false, baseDir = baseDir)
            else -> null
        }
    }.getOrNull()
}

private fun resolveGltfResourceBuffer(uri: String, baseDir: File?): ByteBuffer {
    if (uri.startsWith("data:", ignoreCase = true)) {
        val base64Part = uri.substringAfter("base64,", "")
        if (base64Part.isNotBlank()) {
            val decoded = Base64.decode(base64Part, Base64.DEFAULT)
            return ByteBuffer.wrap(decoded)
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
            return ByteBuffer.wrap(canonicalTarget.readBytes())
        }
    }
    return ByteBuffer.allocate(0)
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
    val head = String(bytes, 0, minOf(bytes.size, 512), Charsets.UTF_8).trimStart()
    return head.startsWith("{") && head.contains("\"asset\"")
}
