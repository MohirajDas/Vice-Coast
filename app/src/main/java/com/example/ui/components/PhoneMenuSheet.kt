package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.GraphicsPreset
import com.example.data.model.GraphicsSettings
import com.example.data.model.MissionCatalog
import com.example.data.model.MissionDefinition
import com.example.data.model.MissionRecord
import com.example.data.model.MultiplayerSession
import com.example.data.model.RemotePlayerState
import com.example.data.model.TimeOfDay
import com.example.data.model.UiState
import com.example.data.model.VehicleType
import com.example.ui.theme.ViceCoral
import com.example.ui.theme.ViceCyan
import com.example.ui.theme.ViceEmerald
import com.example.ui.theme.ViceMagenta
import com.example.ui.theme.ViceObsidian
import com.example.ui.theme.ViceSunsetGold
import com.example.ui.theme.ViceSurfaceElevated
import com.example.ui.theme.ViceTextMuted
import com.example.ui.theme.ViceVoid

@Composable
fun PhoneMenuSheet(
    gamertag: String,
    selectedVehicle: VehicleType,
    selectedColorHex: String,
    graphicsSettings: GraphicsSettings,
    missionRecordsState: UiState<List<MissionRecord>>,
    activeSessionsState: UiState<List<MultiplayerSession>>,
    activeSession: MultiplayerSession?,
    remotePlayers: List<RemotePlayerState>,
    cloudSyncStatus: String,
    statusBanner: String?,
    onClose: () -> Unit,
    onStartMission: (MissionDefinition) -> Unit,
    onSelectVehicle: (VehicleType) -> Unit,
    onSelectColor: (String) -> Unit,
    onApplyPreset: (GraphicsPreset) -> Unit,
    onUpdateGraphics: ((GraphicsSettings) -> GraphicsSettings) -> Unit,
    onSetTimeOfDay: (TimeOfDay) -> Unit,
    onCreateSession: (String, String) -> Unit,
    onJoinSessionById: (String) -> Unit,
    onJoinSessionByCode: (String) -> Unit,
    onLeaveSession: () -> Unit,
    onSyncNow: () -> Unit,
    onUpdateGamertag: (String) -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler { onClose() }

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Jobs", "Garage", "Online", "Engine")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ViceVoid.copy(alpha = 0.72f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = ViceObsidian,
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .fillMaxHeight(0.90f)
                .border(1.5.dp, ViceCyan.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("VICE OS // iFRUIT", style = MaterialTheme.typography.labelSmall, color = ViceMagenta)
                        Text(gamertag, style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(onClick = onSyncNow, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.CloudSync, contentDescription = "Sync Cloud Save", tint = ViceEmerald)
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("close_phone_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Return to Game", tint = Color.White)
                        }
                    }
                }

                statusBanner?.let { banner ->
                    Surface(
                        color = ViceCyan.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ViceCyan,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = ViceSurfaceElevated,
                    contentColor = ViceCyan
                ) {
                    tabs.forEachIndexed { idx, title ->
                        val icon = when (idx) {
                            0 -> Icons.Default.Flag
                            1 -> Icons.Default.DirectionsCar
                            2 -> Icons.Default.Groups
                            else -> Icons.Default.Tune
                        }
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(title, style = MaterialTheme.typography.labelSmall) },
                            icon = { Icon(icon, contentDescription = title, modifier = Modifier.size(18.dp)) }
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (selectedTab) {
                        0 -> JobsTab(missionRecordsState, onStartMission)
                        1 -> GarageTab(selectedVehicle, selectedColorHex, onSelectVehicle, onSelectColor)
                        2 -> OnlineTab(
                            gamertag = gamertag,
                            cloudSyncStatus = cloudSyncStatus,
                            activeSession = activeSession,
                            activeSessionsState = activeSessionsState,
                            remotePlayers = remotePlayers,
                            onCreateSession = onCreateSession,
                            onJoinSessionById = onJoinSessionById,
                            onJoinSessionByCode = onJoinSessionByCode,
                            onLeaveSession = onLeaveSession,
                            onUpdateGamertag = onUpdateGamertag,
                            onSignOut = onSignOut
                        )
                        3 -> EngineSettingsTab(
                            settings = graphicsSettings,
                            onApplyPreset = onApplyPreset,
                            onUpdateGraphics = onUpdateGraphics,
                            onSetTimeOfDay = onSetTimeOfDay
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JobsTab(
    recordsState: UiState<List<MissionRecord>>,
    onStartMission: (MissionDefinition) -> Unit
) {
    val records = (recordsState as? UiState.Success)?.data.orEmpty().associateBy { it.missionCode }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(MissionCatalog.missions, key = { it.code }) { mission ->
            val rec = records[mission.code]
            Surface(
                color = ViceSurfaceElevated,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ViceCyan.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(mission.title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text("+$${mission.rewardCash}", style = MaterialTheme.typography.labelLarge, color = ViceEmerald)
                    }
                    Text(mission.description, style = MaterialTheme.typography.bodyMedium, color = ViceTextMuted)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val bestLabel = if (rec != null) {
                            "Best: ${"%.1f".format(rec.bestTimeMs / 1000f)}s (${rec.completions}x)"
                        } else {
                            "${mission.district} • ${mission.timeLimitSec}s limit"
                        }
                        Text(bestLabel, style = MaterialTheme.typography.labelSmall, color = ViceSunsetGold)
                        Button(
                            onClick = { onStartMission(mission) },
                            colors = ButtonDefaults.buttonColors(containerColor = ViceCyan, contentColor = ViceVoid),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(40.dp).testTag("launch_mission_${mission.code}")
                        ) {
                            Text("LAUNCH", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GarageTab(
    selectedVehicle: VehicleType,
    selectedColorHex: String,
    onSelectVehicle: (VehicleType) -> Unit,
    onSelectColor: (String) -> Unit
) {
    val swatches = listOf("#00E5FF", "#FF2A85", "#FFB300", "#00E676", "#FF5252", "#7C4DFF", "#FFFFFF", "#1E88E5")
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("CUSTOM PAINT", style = MaterialTheme.typography.labelSmall, color = ViceCyan)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                swatches.forEach { hex ->
                    val parsed = Color(android.graphics.Color.parseColor(hex))
                    val isSelected = selectedColorHex.equals(hex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(parsed)
                            .border(
                                width = if (isSelected) 3.dp else 1.dp,
                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.35f),
                                shape = CircleShape
                            )
                            .clickable { onSelectColor(hex) }
                    )
                }
            }
        }
        items(VehicleType.entries, key = { it.name }) { vehicle ->
            val isActive = vehicle == selectedVehicle
            Surface(
                color = ViceSurfaceElevated,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.5.dp,
                        if (isActive) ViceCyan else Color.White.copy(alpha = 0.12f),
                        RoundedCornerShape(16.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(vehicle.displayName, style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text(vehicle.subtitle, style = MaterialTheme.typography.bodyMedium, color = ViceTextMuted)
                        }
                        Button(
                            onClick = { onSelectVehicle(vehicle) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isActive) ViceEmerald else ViceCyan,
                                contentColor = ViceVoid
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Text(if (isActive) "ACTIVE" else "SPAWN", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    StatBar("TOP SPEED", (vehicle.maxSpeedMps / 58f).coerceIn(0f, 1f), ViceCyan)
                    StatBar("HANDLING", (vehicle.handling / 1.15f).coerceIn(0f, 1f), ViceMagenta)
                }
            }
        }
    }
}

@Composable
private fun StatBar(label: String, progress: Float, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = ViceTextMuted, modifier = Modifier.width(82.dp))
        LinearProgressIndicator(
            progress = { progress },
            color = color,
            trackColor = ViceVoid,
            modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(50))
        )
    }
}

@Composable
private fun OnlineTab(
    gamertag: String,
    cloudSyncStatus: String,
    activeSession: MultiplayerSession?,
    activeSessionsState: UiState<List<MultiplayerSession>>,
    remotePlayers: List<RemotePlayerState>,
    onCreateSession: (String, String) -> Unit,
    onJoinSessionById: (String) -> Unit,
    onJoinSessionByCode: (String) -> Unit,
    onLeaveSession: () -> Unit,
    onUpdateGamertag: (String) -> Unit,
    onSignOut: () -> Unit
) {
    var lobbyTitle by remember { mutableStateOf("Ocean Drive Sunset Run") }
    var joinCode by remember { mutableStateOf("") }
    var tagInput by remember(gamertag) { mutableStateOf(gamertag) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (activeSession != null) {
            item {
                Surface(
                    color = ViceMagenta.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, ViceMagenta, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("CONNECTED LOBBY • ${activeSession.sessionCode}", style = MaterialTheme.typography.labelSmall, color = ViceCyan)
                                Text(activeSession.title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                            }
                            Button(
                                onClick = onLeaveSession,
                                colors = ButtonDefaults.buttonColors(containerColor = ViceCoral, contentColor = ViceVoid)
                            ) {
                                Text("LEAVE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text("Players online (${remotePlayers.size + 1}/${activeSession.maxPlayers}):", style = MaterialTheme.typography.labelSmall, color = ViceTextMuted)
                        Text("• $gamertag (You)", style = MaterialTheme.typography.bodyMedium, color = ViceCyan)
                        remotePlayers.forEach { rp ->
                            Text(
                                "• ${rp.gamertag} (${rp.vehicleType} • ${(rp.speedMps * 3.6).toInt()} km/h)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        } else {
            item {
                Surface(
                    color = ViceSurfaceElevated,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("HOST FREEROAM SESSION", style = MaterialTheme.typography.labelSmall, color = ViceCyan)
                        OutlinedTextField(
                            value = lobbyTitle,
                            onValueChange = { lobbyTitle = it.take(40) },
                            label = { Text("Session Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onCreateSession(lobbyTitle, "Ocean Drive") },
                            colors = ButtonDefaults.buttonColors(containerColor = ViceCyan, contentColor = ViceVoid),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_session_button")
                        ) {
                            Text("CREATE ONLINE SESSION", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = joinCode,
                        onValueChange = { joinCode = it.uppercase().take(6) },
                        label = { Text("Room Code (6 chars)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onJoinSessionByCode(joinCode) },
                        enabled = joinCode.length == 6,
                        colors = ButtonDefaults.buttonColors(containerColor = ViceMagenta, contentColor = Color.White),
                        modifier = Modifier.height(54.dp)
                    ) {
                        Text("JOIN", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            item {
                Text("PUBLIC ACTIVE LOBBIES", style = MaterialTheme.typography.labelSmall, color = ViceSunsetGold)
            }

            when (activeSessionsState) {
                is UiState.Loading -> item { Text("Loading lobbies...", color = ViceTextMuted) }
                is UiState.Error -> item { Text(activeSessionsState.message, color = ViceCoral) }
                is UiState.Success -> {
                    if (activeSessionsState.data.isEmpty()) {
                        item {
                            Text("No public sessions yet. Create one above to invite friends!", style = MaterialTheme.typography.bodyMedium, color = ViceTextMuted)
                        }
                    } else {
                        items(activeSessionsState.data, key = { it.id }) { sess ->
                            Surface(
                                color = ViceSurfaceElevated,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sess.title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                                        Text(
                                            "Code: ${sess.sessionCode} • Host: ${sess.hostName} • ${sess.memberUids.size}/${sess.maxPlayers}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ViceTextMuted
                                        )
                                    }
                                    Button(
                                        onClick = { onJoinSessionById(sess.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = ViceCyan, contentColor = ViceVoid),
                                        modifier = Modifier.height(40.dp)
                                    ) {
                                        Text("JOIN", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Surface(
                color = ViceSurfaceElevated,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("CLOUD PROFILE & ACCOUNT ($cloudSyncStatus)", style = MaterialTheme.typography.labelSmall, color = ViceEmerald)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = tagInput,
                            onValueChange = { tagInput = it.take(24) },
                            label = { Text("Gamertag") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = { onUpdateGamertag(tagInput) }, modifier = Modifier.height(52.dp)) {
                            Text("SAVE")
                        }
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = ViceCoral)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("SIGN OUT", color = ViceCoral)
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineSettingsTab(
    settings: GraphicsSettings,
    onApplyPreset: (GraphicsPreset) -> Unit,
    onUpdateGraphics: ((GraphicsSettings) -> GraphicsSettings) -> Unit,
    onSetTimeOfDay: (TimeOfDay) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("DEVICE PERFORMANCE PRESET", style = MaterialTheme.typography.labelSmall, color = ViceCyan)
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GraphicsPreset.entries.forEach { preset ->
                    val selected = settings.preset == preset
                    Surface(
                        color = if (selected) ViceCyan.copy(alpha = 0.16f) else ViceSurfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, if (selected) ViceCyan else Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                            .clickable { onApplyPreset(preset) }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(preset.label, style = MaterialTheme.typography.titleMedium, color = if (selected) ViceCyan else Color.White)
                            Text(preset.subtitle, style = MaterialTheme.typography.bodyMedium, color = ViceTextMuted)
                        }
                    }
                }
            }
        }

        item {
            Text("TIME OF DAY & ATMOSPHERE", style = MaterialTheme.typography.labelSmall, color = ViceSunsetGold)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeOfDay.entries.forEach { tod ->
                    FilterChip(
                        selected = settings.timeOfDay == tod,
                        onClick = { onSetTimeOfDay(tod) },
                        label = { Text(tod.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ViceMagenta.copy(alpha = 0.3f),
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
        }

        item {
            Surface(
                color = ViceSurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Dynamic Render Scale: ${(settings.resolutionScale * 100).toInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                    Slider(
                        value = settings.resolutionScale,
                        onValueChange = { valRounded ->
                            onUpdateGraphics { it.copy(resolutionScale = valRounded) }
                        },
                        valueRange = 0.55f..1.0f,
                        colors = SliderDefaults.colors(thumbColor = ViceCyan, activeTrackColor = ViceCyan)
                    )

                    Text(
                        "Draw Distance: ${settings.drawDistance.toInt()}m",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                    Slider(
                        value = settings.drawDistance,
                        onValueChange = { d -> onUpdateGraphics { it.copy(drawDistance = d) } },
                        valueRange = 90f..300f,
                        colors = SliderDefaults.colors(thumbColor = ViceMagenta, activeTrackColor = ViceMagenta)
                    )

                    Text(
                        "Traffic Density: ${settings.trafficDensity} cars",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                    Slider(
                        value = settings.trafficDensity.toFloat(),
                        onValueChange = { count -> onUpdateGraphics { it.copy(trafficDensity = count.toInt()) } },
                        valueRange = 0f..20f,
                        colors = SliderDefaults.colors(thumbColor = ViceSunsetGold, activeTrackColor = ViceSunsetGold)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mid-Range Auto-FPS Governor", style = MaterialTheme.typography.bodyLarge, color = Color.White)
                            Text("Auto-tunes resolution & shadows if FPS drops", style = MaterialTheme.typography.bodyMedium, color = ViceTextMuted)
                        }
                        Switch(
                            checked = settings.autoOptimizeFps,
                            onCheckedChange = { checked -> onUpdateGraphics { it.copy(autoOptimizeFps = checked) } }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Show FPS & Frame-Time Telemetry", style = MaterialTheme.typography.bodyLarge, color = Color.White)
                        Switch(
                            checked = settings.showPerformanceHud,
                            onCheckedChange = { checked -> onUpdateGraphics { it.copy(showPerformanceHud = checked) } }
                        )
                    }
                }
            }
        }
    }
}
