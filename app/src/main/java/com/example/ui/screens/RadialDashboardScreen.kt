package com.example.ui.screens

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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.ai.BrainConnectionState
import com.example.data.ai.BrainLinkStatus
import com.example.data.local.HarnessSettingsState
import com.example.service.DeviceTelemetry
import com.example.ui.model.HarnessTab
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberDanger
import com.example.ui.theme.CyberSurfaceCard
import com.example.ui.theme.CyberWarning
import com.example.ui.theme.OledBlack
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private data class GalaxyStar(
    val normRadius: Float,
    val baseAngle: Float,
    val sizePx: Float,
    val alpha: Float,
    val speedFactor: Float
)

private const val TWO_PI = (2.0 * PI).toFloat()

@Composable
fun RadialDashboardScreen(
    settings: HarnessSettingsState,
    telemetry: DeviceTelemetry,
    isBrainBusy: Boolean,
    brainStatusLabel: String,
    brainConnectionState: BrainConnectionState = BrainConnectionState(),
    onPingBrain: () -> Unit = {},
    onOpenTab: (HarnessTab) -> Unit,
    onTriggerSwarm: () -> Unit,
    onTriggerWatchdogTest: () -> Unit,
    onToggleNodeVisibility: (String) -> Unit,
    onToggleNodeRing: (String) -> Unit,
    onHapticTick: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    // Stored as State objects and read ONLY inside layout/draw lambdas to prevent per-frame recomposition
    val manualOrbitOffsetState = remember { mutableFloatStateOf(0f) }
    val galaxyTiltState = remember { mutableFloatStateOf(0.92f) }
    var showCustomizeDialog by remember { mutableStateOf(false) }

    val pulseDuration = if (isBrainBusy) 520 else 1600
    val infinite = rememberInfiniteTransition(label = "galaxy_infinite")
    // Exact 2*PI cycles so wrapping is 100% seamless with zero stutter
    val innerAutoAngleState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = TWO_PI,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 52_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner_orbit"
    )
    val outerAutoAngleState = infinite.animateFloat(
        initialValue = TWO_PI,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 76_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_orbit"
    )
    val haloScaleState = infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.16f,
        animationSpec = infiniteRepeatable(
            animation = tween(pulseDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo_scale"
    )
    val reticleRotationState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isBrainBusy) 3600 else 12000, easing = LinearEasing)
        ),
        label = "reticle_rot"
    )

    val galaxyStars = remember {
        List(44) { idx ->
            val seed = (idx * 73 + 19) % 100
            GalaxyStar(
                normRadius = 0.18f + (seed / 100f) * 0.36f,
                baseAngle = (idx * 0.618f) * TWO_PI,
                sizePx = 1.5f + (idx % 3) * 1.1f,
                alpha = 0.20f + ((idx * 17) % 50) / 100f,
                speedFactor = if (idx % 2 == 0) 1f else 0.5f
            )
        }
    }

    val hiddenSet = remember(settings.hiddenDashboardNodesCsv) {
        settings.hiddenDashboardNodesCsv.split(",").filter { it.isNotBlank() }.toSet()
    }
    val outerSet = remember(settings.outerRingNodesCsv) {
        settings.outerRingNodesCsv.split(",").filter { it.isNotBlank() }.toSet()
    }

    val visibleTabs = remember(hiddenSet) {
        HarnessTab.entries.filter { !hiddenSet.contains(it.id) }
    }
    val innerTabs = remember(visibleTabs, outerSet) {
        visibleTabs.filter { !outerSet.contains(it.id) }
    }
    val outerTabs = remember(visibleTabs, outerSet) {
        visibleTabs.filter { outerSet.contains(it.id) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Telemetry Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "LILITH-OS",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = brainStatusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isBrainBusy) CyberWarning else accent
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val (badgeLabel, badgeColor) = when (brainConnectionState.status) {
                    BrainLinkStatus.CONNECTED -> "UDS LIVE" to CyberCyan
                    BrainLinkStatus.STREAMING -> "BRAIN STREAM" to accent
                    BrainLinkStatus.FAILED -> "BRAIN ERR" to CyberDanger
                    BrainLinkStatus.STANDBY -> "SAMPLE MODE" to CyberWarning
                }
                Surface(
                    onClick = onPingBrain,
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.65f)),
                    modifier = Modifier.testTag("dashboard_uds_badge")
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }

                Surface(
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (telemetry.isThermalThrottled) CyberDanger else accent.copy(alpha = 0.45f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = "Telemetry",
                            tint = if (telemetry.isThermalThrottled) CyberDanger else accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${telemetry.batteryPercent}% • ${telemetry.batteryTempCelsius}°C",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                IconButton(
                    onClick = { showCustomizeDialog = true },
                    modifier = Modifier
                        .border(1.dp, accent.copy(alpha = 0.5f), CircleShape)
                        .testTag("customize_nodes_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Customize Dashboard Nodes",
                        tint = accent
                    )
                }
            }
        }

        // Galaxy Circular Orbital Canvas & Nodes (Zero per-frame recompositions!)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 64.dp, bottom = 88.dp)
                .pointerInput(Unit) {
                    var accum = 0f
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        manualOrbitOffsetState.floatValue += dragAmount.x * 0.0065f
                        galaxyTiltState.floatValue = (galaxyTiltState.floatValue - dragAmount.y * 0.0012f).coerceIn(0.68f, 1.0f)
                        accum += kotlin.math.abs(dragAmount.x)
                        if (accum > 65f) {
                            accum = 0f
                            onHapticTick()
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val density = LocalDensity.current
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }
            val minDim = minOf(widthPx, heightPx).coerceAtLeast(1f)
            val innerRadius = minDim * 0.275f
            val outerRadius = minDim * 0.44f
            val centerX = widthPx / 2f
            val centerY = heightPx / 2f
            val nodeHalfW = with(density) { 36.dp.toPx() }
            val nodeHalfH = with(density) { 29.dp.toPx() }

            // Draw-phase only Canvas: starfield, orbital tracks, central halo, and soft orb glows
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val innerPhase = innerAutoAngleState.value + manualOrbitOffsetState.floatValue
                val outerPhase = outerAutoAngleState.value + manualOrbitOffsetState.floatValue * 0.7f
                val tilt = galaxyTiltState.floatValue
                val haloScale = haloScaleState.value

                // Ambient rotating galaxy stars
                galaxyStars.forEach { star ->
                    val phase = if (star.speedFactor > 0.7f) innerPhase else outerPhase
                    val angle = star.baseAngle + phase
                    val r = minDim * star.normRadius
                    drawCircle(
                        color = accent.copy(alpha = star.alpha),
                        radius = star.sizePx,
                        center = Offset(c.x + cos(angle) * r, c.y + sin(angle) * r * tilt)
                    )
                }

                // Central pulsing neon halo
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = if (isBrainBusy) 0.50f else 0.30f),
                            accent.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = c,
                        radius = (minDim * 0.24f) * haloScale
                    ),
                    radius = (minDim * 0.24f) * haloScale,
                    center = c
                )

                // Circular galaxy track lines
                drawOval(
                    color = accent.copy(alpha = 0.22f),
                    topLeft = Offset(c.x - innerRadius, c.y - innerRadius * tilt),
                    size = androidx.compose.ui.geometry.Size(innerRadius * 2f, innerRadius * 2f * tilt),
                    style = Stroke(width = 1.4f)
                )
                drawOval(
                    color = accent.copy(alpha = 0.14f),
                    topLeft = Offset(c.x - outerRadius, c.y - outerRadius * tilt),
                    size = androidx.compose.ui.geometry.Size(outerRadius * 2f, outerRadius * 2f * tilt),
                    style = Stroke(width = 1.1f)
                )

                // Soft outer neon halo under each orbiting orb
                val innerCount = innerTabs.size.coerceAtLeast(1)
                for (idx in innerTabs.indices) {
                    val theta = innerPhase + (TWO_PI * idx / innerCount)
                    val ox = c.x + cos(theta) * innerRadius
                    val oy = c.y + sin(theta) * innerRadius * tilt
                    drawCircle(
                        color = accent.copy(alpha = 0.14f),
                        radius = 30.dp.toPx(),
                        center = Offset(ox, oy)
                    )
                }
                val outerCount = outerTabs.size.coerceAtLeast(1)
                for (idx in outerTabs.indices) {
                    val theta = outerPhase + (TWO_PI * idx / outerCount)
                    val ox = c.x + cos(theta) * outerRadius
                    val oy = c.y + sin(theta) * outerRadius * tilt
                    drawCircle(
                        color = accent.copy(alpha = 0.10f),
                        radius = 28.dp.toPx(),
                        center = Offset(ox, oy)
                    )
                }
            }

            // Centerpiece Brand Hub (graphicsLayer reads reticleRotationState in draw phase only)
            Box(
                modifier = Modifier
                    .size(98.dp)
                    .zIndex(0.5f)
                    .graphicsLayer { rotationZ = reticleRotationState.value }
                    .border(
                        width = 2.dp,
                        brush = Brush.sweepGradient(listOf(accent, Color.Transparent, accent, Color.Transparent)),
                        shape = CircleShape
                    )
            )
            Surface(
                modifier = Modifier
                    .size(82.dp)
                    .zIndex(1.0f)
                    .clip(CircleShape)
                    .clickable { onOpenTab(HarnessTab.CHAT) }
                    .testTag("dashboard_center_hub"),
                shape = CircleShape,
                color = OledBlack,
                border = BorderStroke(2.dp, accent)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.lilith_icon),
                    contentDescription = "Lilith-OS Centerpiece",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Inner Galaxy Ring Orbs (layout & graphicsLayer phases only — zero recomposition!)
            val innerCount = innerTabs.size.coerceAtLeast(1)
            innerTabs.forEachIndexed { idx, tab ->
                val baseAngle = TWO_PI * idx / innerCount
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset {
                            val theta = innerAutoAngleState.value + manualOrbitOffsetState.floatValue + baseAngle
                            val x = centerX + cos(theta) * innerRadius
                            val y = centerY + sin(theta) * innerRadius * galaxyTiltState.floatValue
                            IntOffset((x - nodeHalfW).roundToInt(), (y - nodeHalfH).roundToInt())
                        }
                        .graphicsLayer {
                            val theta = innerAutoAngleState.value + manualOrbitOffsetState.floatValue + baseAngle
                            val z = sin(theta)
                            val scale = 0.90f + (z + 1f) * 0.08f
                            scaleX = scale
                            scaleY = scale
                            alpha = (0.76f + (z + 1f) * 0.12f).coerceIn(0.6f, 1f)
                        }
                        .zIndex(2f)
                ) {
                    OrbitalNodeChip(
                        tab = tab,
                        isInner = true,
                        accent = accent,
                        onClick = { onOpenTab(tab) }
                    )
                }
            }

            // Outer Galaxy Ring Orbs
            val outerCount = outerTabs.size.coerceAtLeast(1)
            outerTabs.forEachIndexed { idx, tab ->
                val baseAngle = TWO_PI * idx / outerCount
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset {
                            val theta = outerAutoAngleState.value + manualOrbitOffsetState.floatValue * 0.7f + baseAngle
                            val x = centerX + cos(theta) * outerRadius
                            val y = centerY + sin(theta) * outerRadius * galaxyTiltState.floatValue
                            IntOffset((x - nodeHalfW).roundToInt(), (y - nodeHalfH).roundToInt())
                        }
                        .graphicsLayer {
                            val theta = outerAutoAngleState.value + manualOrbitOffsetState.floatValue * 0.7f + baseAngle
                            val z = sin(theta)
                            val scale = 0.84f + (z + 1f) * 0.09f
                            scaleX = scale
                            scaleY = scale
                            alpha = (0.70f + (z + 1f) * 0.15f).coerceIn(0.55f, 1f)
                        }
                        .zIndex(1.5f)
                ) {
                    OrbitalNodeChip(
                        tab = tab,
                        isInner = false,
                        accent = accent,
                        onClick = { onOpenTab(tab) }
                    )
                }
            }
        }

        // Bottom Harness Control & Galaxy Hint Strip
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "GALAXY ORBIT ACTIVE • DRAG TO SPIN • TAP ORB TO LAUNCH",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onTriggerSwarm,
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("swarm_pulse_button")
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Run Swarm (${settings.swarmDefaultBots})", style = MaterialTheme.typography.labelSmall, color = accent)
                    }
                }
                Surface(
                    onClick = onTriggerWatchdogTest,
                    color = CyberSurfaceCard,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CyberDanger.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("watchdog_test_button")
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = CyberDanger, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Watchdog Snapshot", style = MaterialTheme.typography.labelSmall, color = CyberDanger)
                    }
                }
            }
        }
    }

    if (showCustomizeDialog) {
        AlertDialog(
            onDismissRequest = { showCustomizeDialog = false },
            containerColor = CyberSurfaceCard,
            title = { Text("Customize Galaxy Orbit Orbs", style = MaterialTheme.typography.titleMedium) },
            text = {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(HarnessTab.entries.size) { index ->
                        val tab = HarnessTab.entries[index]
                        val isHidden = hiddenSet.contains(tab.id)
                        val isOuter = outerSet.contains(tab.id)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(tab.icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(tab.label, style = MaterialTheme.typography.bodyMedium)
                            }
                            TextButton(onClick = { onToggleNodeRing(tab.id) }) {
                                Text(if (isOuter) "Outer" else "Inner", style = MaterialTheme.typography.labelSmall, color = accent)
                            }
                            Switch(
                                checked = !isHidden,
                                onCheckedChange = { onToggleNodeVisibility(tab.id) },
                                colors = SwitchDefaults.colors(checkedThumbColor = OledBlack, checkedTrackColor = accent)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCustomizeDialog = false }) {
                    Text("Done", color = accent)
                }
            }
        )
    }
}

@Composable
private fun OrbitalNodeChip(
    tab: HarnessTab,
    isInner: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(72.dp)
            .clickable(onClick = onClick)
            .testTag("orbital_node_${tab.id.lowercase()}")
    ) {
        Surface(
            shape = CircleShape,
            color = CyberSurfaceCard,
            border = BorderStroke(if (isInner) 1.6.dp else 1.1.dp, accent.copy(alpha = if (isInner) 0.95f else 0.65f)),
            modifier = Modifier.size(46.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = tab.shortLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
