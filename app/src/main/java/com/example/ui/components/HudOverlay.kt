package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CameraMode
import com.example.data.model.GraphicsSettings
import com.example.data.model.MultiplayerSession
import com.example.data.model.RemotePlayerState
import com.example.engine.physics.HudTelemetry
import com.example.engine.physics.PlayerInputs
import com.example.engine.physics.TrafficVehicle
import com.example.engine.world.CityWorld
import com.example.ui.theme.ViceCoral
import com.example.ui.theme.ViceCyan
import com.example.ui.theme.ViceEmerald
import com.example.ui.theme.ViceMagenta
import com.example.ui.theme.ViceObsidian
import com.example.ui.theme.ViceSunsetGold
import com.example.ui.theme.ViceVoid
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun HudOverlay(
    telemetry: HudTelemetry,
    graphicsSettings: GraphicsSettings,
    cameraMode: CameraMode,
    activeSession: MultiplayerSession?,
    remotePlayers: List<RemotePlayerState>,
    policeUnits: List<TrafficVehicle>,
    cloudSyncStatus: String,
    inputs: PlayerInputs,
    onOpenPhone: () -> Unit,
    onCycleCamera: () -> Unit,
    onToggleVehicle: () -> Unit,
    onBribePolice: () -> Unit,
    onCancelMission: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // TOP BAR
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            // Top-Left Quick Actions & Performance Telemetry
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = ViceObsidian.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .border(1.dp, ViceCyan.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    ) {
                        IconButton(
                            onClick = onOpenPhone,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("open_phone_button")
                        ) {
                            Icon(
                                Icons.Default.PhoneAndroid,
                                contentDescription = "Open Vice Phone Menu",
                                tint = ViceCyan
                            )
                        }
                    }

                    Surface(
                        color = ViceObsidian.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                    ) {
                        IconButton(
                            onClick = onCycleCamera,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("cycle_camera_button")
                        ) {
                            Icon(
                                Icons.Default.CameraAlt,
                                contentDescription = "Switch Camera Mode (${cameraMode.label})",
                                tint = Color.White
                            )
                        }
                    }

                    Surface(
                        color = ViceObsidian.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                Icons.Default.CloudDone,
                                contentDescription = "Cloud Save Status",
                                tint = ViceEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = cloudSyncStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }

                if (graphicsSettings.showPerformanceHud) {
                    Surface(
                        color = ViceVoid.copy(alpha = 0.74f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.border(1.dp, ViceCyan.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                    ) {
                        Text(
                            text = "${telemetry.fps} FPS • ${"%.1f".format(telemetry.frameMs)}ms • ${(telemetry.effectiveRenderScale * 100).toInt()}% • ${telemetry.activePreset.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (telemetry.fps >= 28) ViceCyan else ViceSunsetGold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (activeSession != null) {
                    Surface(
                        color = ViceMagenta.copy(alpha = 0.24f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.border(1.dp, ViceMagenta.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Default.Groups, contentDescription = null, tint = ViceMagenta, modifier = Modifier.size(14.dp))
                            Text(
                                text = "${activeSession.sessionCode} • ${remotePlayers.size + 1}/${activeSession.maxPlayers}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Top-Right GTA Cash, Wanted Stars & District
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "$${"%,d".format(telemetry.cash)}",
                    style = MaterialTheme.typography.headlineMedium,
                    color = ViceEmerald,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "${telemetry.district.uppercase()} • ${telemetry.reputation} REP",
                    style = MaterialTheme.typography.labelSmall,
                    color = ViceSunsetGold
                )

                // Wanted Stars
                if (telemetry.wantedLevel > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        for (star in 1..5) {
                            Icon(
                                Icons.Default.Star,
                                contentDescription = null,
                                tint = if (star <= telemetry.wantedLevel) ViceSunsetGold else Color.White.copy(alpha = 0.22f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (telemetry.cash >= 500L) {
                        Button(
                            onClick = onBribePolice,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ViceCoral.copy(alpha = 0.9f),
                                contentColor = ViceVoid
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("bribe_police_button")
                        ) {
                            Text("BRIBE VCPD $500", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // CENTER-TOP BANNER & ACTIVE MISSION HUD
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 64.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            telemetry.activeMission?.let { mission ->
                val cp = mission.checkpoints.getOrNull(telemetry.checkpointIndex)
                val dist = if (cp != null) hypot(cp.x - telemetry.posX, cp.z - telemetry.posZ).toInt() else 0
                Surface(
                    color = ViceObsidian.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.border(1.dp, ViceCyan.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Flag, contentDescription = null, tint = ViceCyan, modifier = Modifier.size(16.dp))
                        Column {
                            Text(
                                text = "${mission.title} (${telemetry.checkpointIndex + 1}/${mission.checkpoints.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                            Text(
                                text = "${cp?.label ?: ""} • ${dist}m • ${telemetry.missionTimeRemainingSec.toInt()}s left",
                                style = MaterialTheme.typography.labelSmall,
                                color = ViceSunsetGold
                            )
                        }
                        IconButton(onClick = onCancelMission, modifier = Modifier.size(30.dp)) {
                            Text("✕", color = ViceCoral, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            telemetry.bannerMessage?.let { msg ->
                Surface(
                    color = ViceMagenta.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(50))
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // BOTTOM AREA: RADAR MINIMAP + ERGONOMIC CONTROLS
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            // Left Cluster: Radar Minimap + Steering / Thumbstick
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.Start
            ) {
                RadarMinimap(
                    telemetry = telemetry,
                    remotePlayers = remotePlayers,
                    policeUnits = policeUnits,
                    modifier = Modifier.size(112.dp)
                )

                if (telemetry.inVehicle) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HoldPadButton(
                            icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            label = "LEFT",
                            accent = ViceCyan,
                            size = 64.dp,
                            onPressChange = { pressed ->
                                inputs.steer = if (pressed) -1f else if (inputs.steer < 0f) 0f else inputs.steer
                            },
                            modifier = Modifier.testTag("steer_left_pad")
                        )
                        HoldPadButton(
                            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            label = "RIGHT",
                            accent = ViceCyan,
                            size = 64.dp,
                            onPressChange = { pressed ->
                                inputs.steer = if (pressed) 1f else if (inputs.steer > 0f) 0f else inputs.steer
                            },
                            modifier = Modifier.testTag("steer_right_pad")
                        )
                    }
                } else {
                    VirtualThumbstick(
                        onMove = { mx, my ->
                            inputs.footMoveX = mx
                            inputs.footMoveY = my
                        },
                        modifier = Modifier.size(124.dp)
                    )
                }
            }

            // Right Cluster: Speedometer / Nitro + Pedals or On-Foot Actions
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Vehicle / On-Foot Switch Button
                val actionLabel = when {
                    telemetry.inVehicle -> "EXIT CAR"
                    telemetry.canEnterVehicle -> "ENTER ${telemetry.nearestVehicleName.uppercase()}"
                    else -> "ON FOOT"
                }
                val actionHighlight = telemetry.inVehicle || telemetry.canEnterVehicle
                Button(
                    onClick = onToggleVehicle,
                    enabled = actionHighlight,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (telemetry.canEnterVehicle) ViceEmerald else ViceObsidian.copy(alpha = 0.88f),
                        contentColor = if (telemetry.canEnterVehicle) ViceVoid else ViceCyan,
                        disabledContainerColor = ViceObsidian.copy(alpha = 0.45f),
                        disabledContentColor = Color.White.copy(alpha = 0.35f)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .border(
                            1.dp,
                            if (actionHighlight) ViceCyan.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.15f),
                            RoundedCornerShape(14.dp)
                        )
                        .testTag("toggle_vehicle_button")
                ) {
                    Icon(
                        if (telemetry.inVehicle) Icons.Default.DirectionsWalk else Icons.Default.DirectionsCar,
                        contentDescription = actionLabel,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(actionLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }

                if (telemetry.inVehicle) {
                    // Speedometer + Nitro Gauge
                    Surface(
                        color = ViceObsidian.copy(alpha = 0.84f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.border(1.dp, ViceCyan.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${telemetry.speedKmh}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = "KM/H  G${telemetry.gear}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ViceCyan,
                                    modifier = Modifier.padding(bottom = 3.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            LinearProgressIndicator(
                                progress = { telemetry.nitroRatio },
                                color = ViceMagenta,
                                trackColor = ViceVoid,
                                modifier = Modifier
                                    .width(116.dp)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            HoldActionPill(
                                label = "NITRO",
                                icon = Icons.Default.Bolt,
                                accent = ViceMagenta,
                                onPressChange = { inputs.boost = it },
                                modifier = Modifier.testTag("nitro_pad")
                            )
                            HoldActionPill(
                                label = "DRIFT",
                                icon = null,
                                accent = ViceSunsetGold,
                                onPressChange = { inputs.handbrake = it },
                                modifier = Modifier.testTag("drift_pad")
                            )
                        }

                        HoldPedal(
                            label = "BRAKE",
                            accent = ViceCoral,
                            height = 72.dp,
                            width = 58.dp,
                            onPressChange = { inputs.brake = if (it) 1f else 0f },
                            modifier = Modifier.testTag("brake_pedal")
                        )

                        HoldPedal(
                            label = "GAS",
                            accent = ViceEmerald,
                            height = 96.dp,
                            width = 66.dp,
                            onPressChange = { inputs.throttle = if (it) 1f else 0f },
                            modifier = Modifier.testTag("gas_pedal")
                        )
                    }
                } else {
                    // On-Foot Sprint & Jump
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HoldActionPill(
                            label = "SPRINT",
                            icon = null,
                            accent = ViceCyan,
                            onPressChange = { inputs.sprint = it },
                            modifier = Modifier.testTag("sprint_pad")
                        )
                        Button(
                            onClick = { inputs.jumpQueued = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ViceMagenta.copy(alpha = 0.88f),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("jump_button")
                        ) {
                            Text("JUMP", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RadarMinimap(
    telemetry: HudTelemetry,
    remotePlayers: List<RemotePlayerState>,
    policeUnits: List<TrafficVehicle>,
    modifier: Modifier = Modifier
) {
    val activeCheckpoint = telemetry.activeMission?.checkpoints?.getOrNull(telemetry.checkpointIndex)
    Surface(
        color = ViceVoid.copy(alpha = 0.88f),
        shape = CircleShape,
        modifier = modifier.border(2.dp, ViceCyan.copy(alpha = 0.7f), CircleShape)
    ) {
        Canvas(modifier = Modifier.fillMaxSize().clip(CircleShape)) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val radarRange = 140f
            val scale = (size.minDimension * 0.5f) / radarRange

            fun toMini(wx: Float, wz: Float): Offset {
                val dx = (wx - telemetry.posX) * scale
                val dz = (wz - telemetry.posZ) * scale
                return Offset(cx + dx, cy + dz)
            }

            // Road Grid Lines
            for (coord in CityWorld.AVENUE_COORDS) {
                val rx = cx + (coord - telemetry.posX) * scale
                drawLine(Color(0xFF3E355C), Offset(rx, 0f), Offset(rx, size.height), strokeWidth = 3f)
                val rz = cy + (coord - telemetry.posZ) * scale
                drawLine(Color(0xFF3E355C), Offset(0f, rz), Offset(size.width, rz), strokeWidth = 3f)
            }

            // Ocean edge East
            val oceanX = cx + (CityWorld.WORLD_HALF_EXTENT - telemetry.posX) * scale
            if (oceanX < size.width) {
                drawRect(Color(0xFF0A3966), topLeft = Offset(oceanX, 0f))
            }

            // Active Mission Checkpoint
            activeCheckpoint?.let { cp ->
                val p = toMini(cp.x, cp.z)
                drawCircle(ViceSunsetGold, radius = 6.5f, center = p)
            }

            // Police Units
            for (cop in policeUnits) {
                val p = toMini(cop.x, cop.z)
                drawCircle(ViceCoral, radius = 5f, center = p)
            }

            // Remote Multiplayer Players
            for (rp in remotePlayers) {
                val p = toMini(rp.posX.toFloat(), rp.posZ.toFloat())
                drawCircle(ViceMagenta, radius = 5.5f, center = p)
            }

            // Player Heading Arrow at center
            val deg = -Math.toDegrees(telemetry.headingRad.toDouble()).toFloat()
            rotate(degrees = deg, pivot = Offset(cx, cy)) {
                val path = Path().apply {
                    moveTo(cx, cy - 9f)
                    lineTo(cx + 6.5f, cy + 7f)
                    lineTo(cx, cy + 3.5f)
                    lineTo(cx - 6.5f, cy + 7f)
                    close()
                }
                drawPath(path, color = ViceCyan)
            }
        }
    }
}

@Composable
private fun HoldPadButton(
    icon: ImageVector,
    label: String,
    accent: Color,
    size: Dp,
    onPressChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(16.dp))
            .background(if (pressed) accent.copy(alpha = 0.42f) else ViceObsidian.copy(alpha = 0.78f))
            .border(1.5.dp, accent.copy(alpha = if (pressed) 1f else 0.6f), RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onPressChange(true)
                    try {
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                    } finally {
                        pressed = false
                        onPressChange(false)
                    }
                }
            }
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(32.dp))
    }
}

@Composable
private fun HoldPedal(
    label: String,
    accent: Color,
    height: Dp,
    width: Dp,
    onPressChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(16.dp))
            .background(if (pressed) accent.copy(alpha = 0.48f) else ViceObsidian.copy(alpha = 0.80f))
            .border(1.5.dp, accent.copy(alpha = if (pressed) 1f else 0.7f), RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onPressChange(true)
                    try {
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                    } finally {
                        pressed = false
                        onPressChange(false)
                    }
                }
            }
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HoldActionPill(
    label: String,
    icon: ImageVector?,
    accent: Color,
    onPressChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(48.dp)
            .width(82.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed) accent.copy(alpha = 0.50f) else ViceObsidian.copy(alpha = 0.82f))
            .border(1.5.dp, accent.copy(alpha = if (pressed) 1f else 0.65f), RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onPressChange(true)
                    try {
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                    } finally {
                        pressed = false
                        onPressChange(false)
                    }
                }
            }
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(3.dp))
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun VirtualThumbstick(
    onMove: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(ViceObsidian.copy(alpha = 0.65f))
            .border(1.5.dp, ViceCyan.copy(alpha = 0.55f), CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val maxRadius = size.width * 0.36f
                    val center = Offset(size.width * 0.5f, size.height * 0.5f)
                    fun updateFrom(pos: Offset) {
                        val dx = pos.x - center.x
                        val dy = pos.y - center.y
                        val dist = hypot(dx, dy)
                        val clamped = if (dist > maxRadius) {
                            Offset(dx / dist * maxRadius, dy / dist * maxRadius)
                        } else {
                            Offset(dx, dy)
                        }
                        knobOffset = clamped
                        onMove((clamped.x / maxRadius).coerceIn(-1f, 1f), (-clamped.y / maxRadius).coerceIn(-1f, 1f))
                    }
                    updateFrom(down.position)
                    drag(down.id) { change ->
                        change.consume()
                        updateFrom(change.position)
                    }
                    knobOffset = Offset.Zero
                    onMove(0f, 0f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            drawCircle(
                color = ViceCyan.copy(alpha = 0.85f),
                radius = size.minDimension * 0.18f,
                center = center + knobOffset
            )
        }
    }
}
