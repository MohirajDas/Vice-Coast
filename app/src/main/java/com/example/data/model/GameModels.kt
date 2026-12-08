package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class VehicleType(
    val displayName: String,
    val subtitle: String,
    val maxSpeedMps: Float,
    val acceleration: Float,
    val handling: Float,
    val driftGrip: Float,
    val massKg: Float,
    val unlockCash: Long
) {
    VICE_GT(
        displayName = "Vice GT",
        subtitle = "Mid-Engine Exotic Supercar",
        maxSpeedMps = 48f,
        acceleration = 26f,
        handling = 1.0f,
        driftGrip = 0.86f,
        massKg = 1420f,
        unlockCash = 0L
    ),
    COAST_MUSCLE(
        displayName = "Coast Muscle",
        subtitle = "Twin-Turbo Widebody V8",
        maxSpeedMps = 44f,
        acceleration = 24f,
        handling = 0.90f,
        driftGrip = 0.74f,
        massKg = 1680f,
        unlockCash = 0L
    ),
    NEON_INTERCEPTOR(
        displayName = "Neon Interceptor",
        subtitle = "VCPD Pursuit Unit",
        maxSpeedMps = 50f,
        acceleration = 27.5f,
        handling = 1.06f,
        driftGrip = 0.88f,
        massKg = 1580f,
        unlockCash = 0L
    ),
    APEX_HYPER(
        displayName = "Apex Hyper",
        subtitle = "Carbon Aero Track Prototype",
        maxSpeedMps = 55f,
        acceleration = 31f,
        handling = 1.12f,
        driftGrip = 0.91f,
        massKg = 1280f,
        unlockCash = 0L
    );

    companion object {
        fun fromRaw(raw: String?): VehicleType =
            entries.firstOrNull { it.name == raw } ?: VICE_GT
    }
}

enum class GraphicsPreset(
    val label: String,
    val subtitle: String,
    val resolutionScale: Float,
    val shadowQuality: Int,
    val drawDistance: Float,
    val trafficCount: Int,
    val targetFps: Int
) {
    ECO(
        label = "Eco (Mid-Range Battery)",
        subtitle = "70% scale, fast shadows off, 120m range",
        resolutionScale = 0.70f,
        shadowQuality = 0,
        drawDistance = 120f,
        trafficCount = 8,
        targetFps = 30
    ),
    BALANCED(
        label = "Balanced (Mid-Range 60Hz)",
        subtitle = "85% scale, crisp soft shadows, 185m range",
        resolutionScale = 0.85f,
        shadowQuality = 1,
        drawDistance = 185f,
        trafficCount = 14,
        targetFps = 60
    ),
    ULTRA(
        label = "Ultra High-Fidelity",
        subtitle = "100% native res, high-res shadows, 260m range",
        resolutionScale = 1.0f,
        shadowQuality = 2,
        drawDistance = 260f,
        trafficCount = 20,
        targetFps = 60
    );

    companion object {
        fun fromRaw(raw: String?): GraphicsPreset =
            entries.firstOrNull { it.name == raw } ?: BALANCED
    }
}

enum class TimeOfDay(val label: String) {
    SUNSET("Neon Sunset"),
    MIDNIGHT("Vice Midnight"),
    GOLDEN_DAY("Coastal Noon")
}

enum class CameraMode(val label: String) {
    CHASE("Chase"),
    FAR_CHASE("Wide"),
    HOOD("Hood")
}

data class GraphicsSettings(
    val preset: GraphicsPreset = GraphicsPreset.BALANCED,
    val resolutionScale: Float = GraphicsPreset.BALANCED.resolutionScale,
    val shadowQuality: Int = GraphicsPreset.BALANCED.shadowQuality,
    val drawDistance: Float = GraphicsPreset.BALANCED.drawDistance,
    val trafficDensity: Int = GraphicsPreset.BALANCED.trafficCount,
    val autoOptimizeFps: Boolean = true,
    val showPerformanceHud: Boolean = true,
    val timeOfDay: TimeOfDay = TimeOfDay.SUNSET
)

@Keep
@IgnoreExtraProperties
data class PlayerProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val gamertag: String = "ViceRunner",
    val cash: Long = 5000L,
    val reputation: Long = 0L,
    val wantedPeak: Long = 0L,
    val selectedVehicle: String = VehicleType.VICE_GT.name,
    val vehicleColorHex: String = "#00E5FF",
    val graphicsPreset: String = GraphicsPreset.BALANCED.name,
    val resolutionScale: Double = 0.85,
    val shadowQuality: Long = 1L,
    val drawDistance: Double = 185.0,
    val lastDistrict: String = "Ocean Drive",
    val posX: Double = 0.0,
    val posZ: Double = 24.0,
    val missionsCompleted: Long = 0L,
    val distanceDrivenKm: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MissionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val missionCode: String = "",
    val title: String = "",
    val bestTimeMs: Long = 0L,
    val rewardCash: Long = 0L,
    val completions: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MultiplayerSession(
    @DocumentId val id: String = "",
    val sessionCode: String = "",
    val hostId: String = "",
    val hostName: String = "",
    val title: String = "",
    val district: String = "All Districts",
    val status: String = "ACTIVE",
    val maxPlayers: Long = 8L,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RemotePlayerState(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val gamertag: String = "",
    val vehicleType: String = VehicleType.VICE_GT.name,
    val vehicleColorHex: String = "#FF2A85",
    val posX: Double = 0.0,
    val posY: Double = 0.0,
    val posZ: Double = 0.0,
    val headingRad: Double = 0.0,
    val speedMps: Double = 0.0,
    val wantedLevel: Long = 0L,
    val inVehicle: Boolean = true,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class MissionCheckpoint(val x: Float, val z: Float, val label: String)

data class MissionDefinition(
    val code: String,
    val title: String,
    val description: String,
    val district: String,
    val rewardCash: Long,
    val rewardRep: Long,
    val timeLimitSec: Int,
    val checkpoints: List<MissionCheckpoint>
)

object MissionCatalog {
    val missions: List<MissionDefinition> = listOf(
        MissionDefinition(
            code = "ocean_sprint",
            title = "Ocean Drive Neon Sprint",
            description = "Blast down the beachfront boulevard through 4 neon gates before the clock expires.",
            district = "Ocean Drive",
            rewardCash = 2500L,
            rewardRep = 150L,
            timeLimitSec = 65,
            checkpoints = listOf(
                MissionCheckpoint(115f, -90f, "Art Deco North"),
                MissionCheckpoint(115f, 35f, "Starlight Hotel"),
                MissionCheckpoint(115f, 130f, "South Beach Pier"),
                MissionCheckpoint(35f, 130f, "Bayfront Finish")
            )
        ),
        MissionDefinition(
            code = "harbor_drift",
            title = "Port Vice Cargo Run",
            description = "Thread the shipping containers and docks at high speed to deliver the syndicate crate.",
            district = "Port Vice",
            rewardCash = 3200L,
            rewardRep = 200L,
            timeLimitSec = 75,
            checkpoints = listOf(
                MissionCheckpoint(-95f, 115f, "West Pier Gate"),
                MissionCheckpoint(-165f, 150f, "Container Yard"),
                MissionCheckpoint(-165f, 45f, "Lighthouse Bend"),
                MissionCheckpoint(-60f, 35f, "Harbor Bridge")
            )
        ),
        MissionDefinition(
            code = "downtown_heist",
            title = "Downtown Tower Getaway",
            description = "Escape the financial plaza through the skyline avenues and shake the heat.",
            district = "Downtown Vice",
            rewardCash = 4500L,
            rewardRep = 300L,
            timeLimitSec = 85,
            checkpoints = listOf(
                MissionCheckpoint(-45f, -55f, "Vice Bank Plaza"),
                MissionCheckpoint(45f, -125f, "Midtown Overpass"),
                MissionCheckpoint(-125f, -125f, "West Loop"),
                MissionCheckpoint(-125f, 0f, "Safe House Alley")
            )
        ),
        MissionDefinition(
            code = "sunset_stunt",
            title = "Sunset Hills Ramp Tour",
            description = "Hit the coastal launch ramps across Sunset Hills and Downtown at full boost.",
            district = "Sunset Hills",
            rewardCash = 3800L,
            rewardRep = 250L,
            timeLimitSec = 80,
            checkpoints = listOf(
                MissionCheckpoint(-140f, -155f, "Hillside Overlook"),
                MissionCheckpoint(0f, -165f, "Skyline Ramp"),
                MissionCheckpoint(95f, -155f, "Palm Ridge"),
                MissionCheckpoint(125f, -20f, "Boardwalk Drop")
            )
        )
    )
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
