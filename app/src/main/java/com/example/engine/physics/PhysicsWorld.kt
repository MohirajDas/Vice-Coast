package com.example.engine.physics

import com.example.data.model.CameraMode
import com.example.data.model.GraphicsPreset
import com.example.data.model.GraphicsSettings
import com.example.data.model.MissionCatalog
import com.example.data.model.MissionDefinition
import com.example.data.model.RemotePlayerState
import com.example.data.model.VehicleType
import com.example.engine.world.CityWorld
import com.example.engine.world.CollectibleKind
import com.example.engine.world.ParkedVehicleSpawn
import com.example.engine.world.PhysicsProp
import com.example.engine.world.WorldCollectible
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

data class TrafficVehicle(
    val id: Int,
    var vehicleType: VehicleType,
    var colorHex: String,
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vz: Float,
    var headingRad: Float,
    var speed: Float,
    var targetSpeed: Float,
    var wheelSpinDeg: Float = 0f,
    var isPolice: Boolean = false
)

data class PlayerInputs(
    @Volatile var steer: Float = 0f,       // -1 (left) .. +1 (right)
    @Volatile var throttle: Float = 0f,    // 0 .. 1
    @Volatile var brake: Float = 0f,       // 0 .. 1
    @Volatile var handbrake: Boolean = false,
    @Volatile var boost: Boolean = false,
    @Volatile var footMoveX: Float = 0f,   // -1 .. +1
    @Volatile var footMoveY: Float = 0f,   // -1 .. +1 (up = -1 or +1 normalized in HUD)
    @Volatile var sprint: Boolean = false,
    @Volatile var jumpQueued: Boolean = false
)

data class HudTelemetry(
    val speedKmh: Int = 0,
    val gear: Int = 1,
    val nitroRatio: Float = 1f,
    val inVehicle: Boolean = true,
    val vehicleType: VehicleType = VehicleType.VICE_GT,
    val vehicleColorHex: String = "#00E5FF",
    val district: String = "Ocean Drive",
    val wantedLevel: Int = 0,
    val cash: Long = 5000L,
    val reputation: Long = 0L,
    val fps: Int = 60,
    val frameMs: Float = 16.6f,
    val posX: Float = 0f,
    val posY: Float = 0f,
    val posZ: Float = 24f,
    val headingRad: Float = 0f,
    val canEnterVehicle: Boolean = false,
    val nearestVehicleName: String = "",
    val activeMission: MissionDefinition? = null,
    val checkpointIndex: Int = 0,
    val missionTimeRemainingSec: Float = 0f,
    val bannerMessage: String? = null,
    val distanceDrivenKm: Double = 0.0,
    val activePreset: GraphicsPreset = GraphicsPreset.BALANCED,
    val effectiveRenderScale: Float = 0.85f
)

class PhysicsWorld {
    val inputs = PlayerInputs()

    // Player / active vehicle transform
    var inVehicle: Boolean = true
    var vehicleType: VehicleType = VehicleType.VICE_GT
    var vehicleColorHex: String = "#00E5FF"
    var cameraMode: CameraMode = CameraMode.CHASE

    var playerX: Float = 0f
    var playerY: Float = 0f
    var playerZ: Float = 24f
    var vx: Float = 0f
    var vy: Float = 0f
    var vz: Float = 0f
    var headingRad: Float = 0f // 0 = facing -Z (North)
    var steerVisualAngleDeg: Float = 0f
    var wheelSpinDeg: Float = 0f
    var bodyPitchDeg: Float = 0f
    var bodyRollDeg: Float = 0f
    var walkCycleRad: Float = 0f

    // Player vehicle parked spot when on foot
    var playerCarX: Float = 0f
    var playerCarY: Float = 0f
    var playerCarZ: Float = 24f
    var playerCarHeading: Float = 0f

    var nitroRatio: Float = 1f
    var cash: Long = 5000L
    var reputation: Long = 0L
    var wantedLevel: Int = 0
    var wantedHeat: Float = 0f
    var wantedCooldownSec: Float = 0f
    var distanceDrivenKm: Double = 0.0

    private var airTimeSec: Float = 0f
    private var grounded: Boolean = true

    // Active mission
    var activeMission: MissionDefinition? = null
    var checkpointIndex: Int = 0
    var missionElapsedSec: Float = 0f
    var missionRemainingSec: Float = 0f

    // Callbacks to ViewModel
    var onRewardEarned: ((cashDelta: Long, repDelta: Long, reason: String) -> Unit)? = null
    var onMissionCompleted: ((mission: MissionDefinition, elapsedMs: Long) -> Unit)? = null
    var onCollisionHaptic: ((intensity: Float) -> Unit)? = null
    var onAutoPresetAdjusted: ((GraphicsSettings) -> Unit)? = null

    // World dynamic entities
    val props: List<PhysicsProp> = CityWorld.initialProps.map { it.copy() }
    val collectibles: List<WorldCollectible> = CityWorld.initialCollectibles.map { it.copy() }
    val parkedVehicles: List<ParkedVehicleSpawn> = CityWorld.parkedVehicles.map { it.copy() }
    val traffic: MutableList<TrafficVehicle> = mutableListOf()
    val policeUnits: MutableList<TrafficVehicle> = mutableListOf()

    @Volatile
    var remotePlayers: List<RemotePlayerState> = emptyList()

    @Volatile
    var graphicsSettings: GraphicsSettings = GraphicsSettings()

    // Smoothed performance telemetry
    private var smoothedFrameMs: Float = 16.6f
    private var lowFpsAccumulatorSec: Float = 0f
    private var bannerText: String? = null
    private var bannerTimerSec: Float = 0f

    // Camera smoothed state
    var camX: Float = 0f
    var camY: Float = 5f
    var camZ: Float = 36f
    var camLookX: Float = 0f
    var camLookY: Float = 1.5f
    var camLookZ: Float = 20f

    private var physicsAccumulator: Float = 0f

    init {
        spawnInitialTraffic()
        snapCamera()
    }

    private fun spawnInitialTraffic() {
        traffic.clear()
        val colors = listOf("#E53935", "#FFB300", "#00E5FF", "#8E24AA", "#43A047", "#F5F5F5")
        val types = listOf(VehicleType.VICE_GT, VehicleType.COAST_MUSCLE, VehicleType.APEX_HYPER)
        for (i in 0 until 20) {
            val isHorizontal = i % 2 == 0
            val laneIdx = i % CityWorld.AVENUE_COORDS.size
            val laneCoord = CityWorld.AVENUE_COORDS[laneIdx]
            val offset = ((i * 53) % 320) - 160f
            val dir = if (i % 4 < 2) 1f else -1f
            val x = if (isHorizontal) offset else laneCoord + dir * 3.2f
            val z = if (isHorizontal) laneCoord + dir * 3.2f else offset
            val heading = when {
                isHorizontal && dir > 0 -> -PI.toFloat() / 2f
                isHorizontal && dir < 0 -> PI.toFloat() / 2f
                !isHorizontal && dir < 0 -> 0f
                else -> PI.toFloat()
            }
            traffic += TrafficVehicle(
                id = i,
                vehicleType = types[i % types.size],
                colorHex = colors[i % colors.size],
                x = x,
                y = 0f,
                z = z,
                vx = 0f,
                vz = 0f,
                headingRad = heading,
                speed = 11f + (i % 4) * 2.2f,
                targetSpeed = 12f + (i % 4) * 2.5f
            )
        }
    }

    fun applyProfileRestore(
        x: Float,
        z: Float,
        vehicle: VehicleType,
        colorHex: String,
        cashAmount: Long,
        repAmount: Long,
        distanceKm: Double,
        settings: GraphicsSettings
    ) {
        playerX = x.coerceIn(-CityWorld.WORLD_HALF_EXTENT + 12f, CityWorld.WORLD_HALF_EXTENT - 12f)
        playerZ = z.coerceIn(-CityWorld.WORLD_HALF_EXTENT + 12f, CityWorld.WORLD_HALF_EXTENT - 12f)
        playerY = CityWorld.getTerrainHeight(playerX, playerZ)
        playerCarX = playerX
        playerCarY = playerY
        playerCarZ = playerZ
        vehicleType = vehicle
        vehicleColorHex = colorHex
        cash = cashAmount
        reputation = repAmount
        distanceDrivenKm = distanceKm
        graphicsSettings = settings
        vx = 0f
        vy = 0f
        vz = 0f
        snapCamera()
    }

    fun snapCamera() {
        val fx = -sin(headingRad)
        val fz = -cos(headingRad)
        val dist = if (inVehicle) 9.5f else 5.5f
        val height = if (inVehicle) 3.8f else 2.8f
        camX = playerX - fx * dist
        camY = playerY + height
        camZ = playerZ - fz * dist
        camLookX = playerX + fx * 4f
        camLookY = playerY + 1.4f
        camLookZ = playerZ + fz * 4f
    }

    fun toggleVehicleMode(): Boolean {
        if (inVehicle) {
            // Exit vehicle onto driver side
            playerCarX = playerX
            playerCarY = playerY
            playerCarZ = playerZ
            playerCarHeading = headingRad
            val sideX = cos(headingRad) * 2.2f
            val sideZ = -sin(headingRad) * 2.2f
            playerX += sideX
            playerZ += sideZ
            vx *= 0.25f
            vz *= 0.25f
            inVehicle = false
            showBanner("Exploring On Foot — Approach any car to drive")
            return true
        } else {
            // Check player car first
            val distPlayerCar = hypot(playerX - playerCarX, playerZ - playerCarZ)
            if (distPlayerCar <= 4.8f) {
                playerX = playerCarX
                playerY = playerCarY
                playerZ = playerCarZ
                headingRad = playerCarHeading
                vx = 0f
                vz = 0f
                inVehicle = true
                showBanner("Entered ${vehicleType.displayName}")
                return true
            }
            // Check parked vehicles
            for (pv in parkedVehicles) {
                if (hypot(playerX - pv.x, playerZ - pv.z) <= 4.8f) {
                    val prevType = vehicleType
                    val prevHex = vehicleColorHex
                    val prevX = playerCarX
                    val prevZ = playerCarZ
                    val prevH = playerCarHeading

                    vehicleType = pv.vehicleType
                    vehicleColorHex = pv.colorHex
                    playerX = pv.x
                    playerZ = pv.z
                    playerY = CityWorld.getTerrainHeight(pv.x, pv.z)
                    headingRad = pv.headingRad

                    // Swap parked spawn spot so old car stays in world
                    pv.vehicleType = prevType
                    pv.colorHex = prevHex
                    pv.x = prevX
                    pv.z = prevZ
                    pv.headingRad = prevH

                    playerCarX = playerX
                    playerCarZ = playerZ
                    playerCarHeading = headingRad
                    vx = 0f
                    vz = 0f
                    inVehicle = true
                    showBanner("Jacked ${vehicleType.displayName}!")
                    return true
                }
            }
            // Check traffic vehicles nearby
            for (tv in traffic) {
                if (hypot(playerX - tv.x, playerZ - tv.z) <= 5.2f) {
                    vehicleType = tv.vehicleType
                    vehicleColorHex = tv.colorHex
                    playerX = tv.x
                    playerZ = tv.z
                    playerY = tv.y
                    headingRad = tv.headingRad
                    vx = tv.vx * 0.5f
                    vz = tv.vz * 0.5f
                    inVehicle = true
                    // Respawn traffic car further away
                    tv.x = -tv.x.coerceIn(-150f, 150f)
                    tv.z = -tv.z.coerceIn(-150f, 150f)
                    addWantedHeat(1.1f)
                    showBanner("Hijacked ${vehicleType.displayName}!")
                    return true
                }
            }
        }
        return false
    }

    fun startMission(mission: MissionDefinition) {
        activeMission = mission
        checkpointIndex = 0
        missionElapsedSec = 0f
        missionRemainingSec = mission.timeLimitSec.toFloat()
        showBanner("MISSION: ${mission.title.uppercase()}")
    }

    fun cancelMission() {
        activeMission = null
        checkpointIndex = 0
    }

    fun cycleCameraMode(): CameraMode {
        val entries = CameraMode.entries
        cameraMode = entries[(cameraMode.ordinal + 1) % entries.size]
        return cameraMode
    }

    fun showBanner(msg: String, durationSec: Float = 2.8f) {
        bannerText = msg
        bannerTimerSec = durationSec
    }

    fun addWantedHeat(amount: Float) {
        wantedHeat = (wantedHeat + amount).coerceAtMost(5.5f)
        wantedCooldownSec = 10f
        val newStars = wantedHeat.toInt().coerceIn(0, 5)
        if (newStars > wantedLevel) {
            wantedLevel = newStars
            syncPoliceCount()
            showBanner("WANTED LEVEL ${"★".repeat(wantedLevel)}")
        }
    }

    fun clearWanted() {
        wantedHeat = 0f
        wantedLevel = 0
        policeUnits.clear()
    }

    private fun syncPoliceCount() {
        while (policeUnits.size < wantedLevel) {
            val angle = Random.nextFloat() * (PI * 2f).toFloat()
            val dist = 55f + policeUnits.size * 14f
            val sx = (playerX + cos(angle) * dist).coerceIn(-195f, 195f)
            val sz = (playerZ + sin(angle) * dist).coerceIn(-195f, 195f)
            policeUnits += TrafficVehicle(
                id = 100 + policeUnits.size,
                vehicleType = VehicleType.NEON_INTERCEPTOR,
                colorHex = "#1A237E",
                x = sx,
                y = CityWorld.getTerrainHeight(sx, sz),
                z = sz,
                vx = 0f,
                vz = 0f,
                headingRad = 0f,
                speed = 24f,
                targetSpeed = 36f,
                isPolice = true
            )
        }
        while (policeUnits.size > wantedLevel) {
            policeUnits.removeAt(policeUnits.lastIndex)
        }
    }

    fun updateFrame(realDtSec: Float) {
        val clampedDt = realDtSec.coerceIn(0.001f, 0.08f)
        val rawMs = realDtSec * 1000f
        smoothedFrameMs = smoothedFrameMs * 0.9f + rawMs * 0.1f

        // Mid-Range Adaptive Performance Governor
        if (graphicsSettings.autoOptimizeFps) {
            if (smoothedFrameMs > 38f) { // < ~26 FPS
                lowFpsAccumulatorSec += clampedDt
                if (lowFpsAccumulatorSec >= 2.2f) {
                    lowFpsAccumulatorSec = 0f
                    val cur = graphicsSettings
                    if (cur.shadowQuality > 0 || cur.resolutionScale > 0.68f) {
                        val next = cur.copy(
                            shadowQuality = max(0, cur.shadowQuality - 1),
                            resolutionScale = max(0.65f, cur.resolutionScale - 0.1f),
                            drawDistance = max(110f, cur.drawDistance - 25f)
                        )
                        graphicsSettings = next
                        onAutoPresetAdjusted?.invoke(next)
                        showBanner("Mid-Range Governor: Tuned render scale for smoother FPS")
                    }
                }
            } else {
                lowFpsAccumulatorSec = max(0f, lowFpsAccumulatorSec - clampedDt * 0.5f)
            }
        }

        if (bannerTimerSec > 0f) {
            bannerTimerSec -= clampedDt
            if (bannerTimerSec <= 0f) bannerText = null
        }

        physicsAccumulator += clampedDt
        val fixedDt = 1f / 60f
        var substeps = 0
        while (physicsAccumulator >= fixedDt && substeps < 4) {
            stepPhysics(fixedDt)
            physicsAccumulator -= fixedDt
            substeps++
        }

        updateCamera(clampedDt)
    }

    private fun stepPhysics(dt: Float) {
        if (inVehicle) {
            stepVehiclePhysics(dt)
            playerCarX = playerX
            playerCarY = playerY
            playerCarZ = playerZ
            playerCarHeading = headingRad
        } else {
            stepOnFootPhysics(dt)
        }

        stepCollectibles(dt)
        stepProps(dt)
        stepTraffic(dt)
        stepPolice(dt)
        stepMission(dt)
        stepWantedCooldown(dt)
    }

    private fun stepVehiclePhysics(dt: Float) {
        val spec = vehicleType
        // Forward unit vector: heading = 0 => -Z
        val fx = -sin(headingRad)
        val fz = -cos(headingRad)
        val rx = cos(headingRad)
        val rz = -sin(headingRad)

        var forwardSpeed = vx * fx + vz * fz
        var lateralSpeed = vx * rx + vz * rz

        val boostActive = inputs.boost && nitroRatio > 0.05f && inputs.throttle > 0.1f
        if (boostActive) {
            nitroRatio = (nitroRatio - dt * 0.34f).coerceAtLeast(0f)
        } else {
            nitroRatio = (nitroRatio + dt * 0.10f).coerceAtMost(1f)
        }

        val maxSpd = spec.maxSpeedMps * if (boostActive) 1.28f else 1.0f
        val accelMult = if (boostActive) 1.55f else 1.0f

        var targetPitch = 0f
        if (grounded) {
            if (inputs.throttle > 0.01f) {
                val speedFactor = 1f - (abs(forwardSpeed) / maxSpd).coerceIn(0f, 0.92f)
                forwardSpeed += inputs.throttle * spec.acceleration * accelMult * (0.35f + 0.65f * speedFactor) * dt
                targetPitch = -2.8f * inputs.throttle
            }
            if (inputs.brake > 0.01f) {
                if (forwardSpeed > 1.5f) {
                    forwardSpeed -= inputs.brake * 34f * dt
                    targetPitch = 3.2f * inputs.brake
                } else {
                    forwardSpeed -= inputs.brake * 16f * dt
                    forwardSpeed = forwardSpeed.coerceAtLeast(-16f)
                }
            }

            // Rolling drag + aero drag
            val drag = if (inputs.throttle < 0.05f && inputs.brake < 0.05f) 1.35f else 0.32f
            forwardSpeed *= (1f - drag * dt).coerceAtLeast(0f)
            forwardSpeed = forwardSpeed.coerceIn(-16f, maxSpd)

            // Steering
            val steerInput = inputs.steer.coerceIn(-1f, 1f)
            steerVisualAngleDeg = steerVisualAngleDeg * 0.8f + (-steerInput * 32f) * 0.2f

            val speedSteerScale = (abs(forwardSpeed) / 7f).coerceIn(0f, 1f)
            val directionSign = if (forwardSpeed >= -0.2f) 1f else -1f
            val driftSteerBonus = if (inputs.handbrake) 1.32f else 1f
            val turnRate = 2.45f * spec.handling * driftSteerBonus * speedSteerScale * directionSign
            headingRad -= steerInput * turnRate * dt

            // Lateral tire grip (lower when handbraking for smooth drifts)
            val grip = if (inputs.handbrake) 2.2f else (8.5f * spec.driftGrip)
            lateralSpeed *= (1f - grip * dt).coerceAtLeast(0f)
            if (inputs.handbrake) {
                forwardSpeed *= (1f - 1.15f * dt).coerceAtLeast(0f)
            }

            bodyRollDeg = bodyRollDeg * 0.85f + (steerInput * speedSteerScale * 4.5f) * 0.15f
        } else {
            // Airborne gentle pitch
            targetPitch = (vy * 1.4f).coerceIn(-16f, 16f)
            bodyRollDeg *= 0.95f
        }

        bodyPitchDeg = bodyPitchDeg * 0.85f + targetPitch * 0.15f

        val newFx = -sin(headingRad)
        val newFz = -cos(headingRad)
        val newRx = cos(headingRad)
        val newRz = -sin(headingRad)

        vx = newFx * forwardSpeed + newRx * lateralSpeed
        vz = newFz * forwardSpeed + newRz * lateralSpeed

        wheelSpinDeg = (wheelSpinDeg + forwardSpeed * dt * 110f) % 360f

        val prevX = playerX
        val prevZ = playerZ
        playerX += vx * dt
        playerZ += vz * dt

        // Distance tracking
        val moved = hypot(playerX - prevX, playerZ - prevZ)
        distanceDrivenKm += (moved / 1000.0)

        // Vertical terrain / ramp / jump physics
        val groundY = CityWorld.getTerrainHeight(playerX, playerZ)
        vy -= 22f * dt
        playerY += vy * dt
        if (playerY <= groundY + 0.03f) {
            if (!grounded && airTimeSec >= 0.45f) {
                val bonus = ((airTimeSec * 400f).toLong() / 50L) * 50L
                if (bonus >= 150L) {
                    cash += bonus
                    reputation += 40L
                    onRewardEarned?.invoke(bonus, 40L, "Insane Stunt Bonus! +$$bonus")
                    showBanner("STUNT JUMP +$$bonus")
                }
            }
            // Launch off ramp edge seamlessly
            if (groundY > 0.3f && forwardSpeed > 14f) {
                val nextGround = CityWorld.getTerrainHeight(playerX + newFx * 1.6f, playerZ + newFz * 1.6f)
                val slope = (groundY - nextGround)
                if (slope > 0.6f) {
                    // Just crossed the lip of a ramp!
                    vy = max(vy, (forwardSpeed * 0.24f).coerceIn(4f, 11.5f))
                    grounded = false
                } else {
                    playerY = groundY
                    vy = 0f
                    grounded = true
                    airTimeSec = 0f
                }
            } else {
                playerY = groundY
                vy = 0f
                grounded = true
                airTimeSec = 0f
            }
        } else {
            grounded = false
            airTimeSec += dt
        }

        resolveStaticWorldCollisions(radius = 1.55f, isVehicle = true)
    }

    private fun stepOnFootPhysics(dt: Float) {
        val camYaw = atan2(-(camLookX - camX), -(camLookZ - camZ))
        val fx = -sin(camYaw)
        val fz = -cos(camYaw)
        val rx = cos(camYaw)
        val rz = -sin(camYaw)

        val mx = inputs.footMoveX.coerceIn(-1f, 1f)
        val my = inputs.footMoveY.coerceIn(-1f, 1f)
        val moveMag = hypot(mx, my)

        val moveSpeed = if (inputs.sprint) 10.5f else 6.2f
        if (moveMag > 0.08f) {
            val worldDirX = rx * mx + fx * my
            val worldDirZ = rz * mx + fz * my
            val norm = hypot(worldDirX, worldDirZ).coerceAtLeast(0.001f)
            val dx = worldDirX / norm
            val dz = worldDirZ / norm
            vx = dx * moveSpeed * moveMag.coerceAtMost(1f)
            vz = dz * moveSpeed * moveMag.coerceAtMost(1f)
            headingRad = atan2(-dx, -dz)
            walkCycleRad += dt * (if (inputs.sprint) 14f else 9f)
        } else {
            vx *= (1f - 12f * dt).coerceAtLeast(0f)
            vz *= (1f - 12f * dt).coerceAtLeast(0f)
        }

        if (inputs.jumpQueued && grounded) {
            vy = 7.8f
            grounded = false
        }
        inputs.jumpQueued = false

        playerX += vx * dt
        playerZ += vz * dt
        vy -= 20f * dt
        playerY += vy * dt

        val groundY = CityWorld.getTerrainHeight(playerX, playerZ)
        if (playerY <= groundY) {
            playerY = groundY
            vy = 0f
            grounded = true
        } else {
            grounded = false
        }

        resolveStaticWorldCollisions(radius = 0.55f, isVehicle = false)
    }

    private fun resolveStaticWorldCollisions(radius: Float, isVehicle: Boolean) {
        // World seawall bounds
        val limit = CityWorld.WORLD_HALF_EXTENT - radius
        if (playerX < -limit) { playerX = -limit; vx = abs(vx) * 0.35f }
        if (playerX > limit) { playerX = limit; vx = -abs(vx) * 0.35f }
        if (playerZ < -limit) { playerZ = -limit; vz = abs(vz) * 0.35f }
        if (playerZ > limit) { playerZ = limit; vz = -abs(vz) * 0.35f }

        // Building AABBs
        for (b in CityWorld.buildings) {
            val closestX = playerX.coerceIn(b.minX, b.maxX)
            val closestZ = playerZ.coerceIn(b.minZ, b.maxZ)
            val dx = playerX - closestX
            val dz = playerZ - closestZ
            val distSq = dx * dx + dz * dz
            if (distSq < radius * radius) {
                val dist = kotlin.math.sqrt(distSq)
                val nx: Float
                val nz: Float
                val pen: Float
                if (dist > 0.0001f) {
                    nx = dx / dist
                    nz = dz / dist
                    pen = radius - dist
                } else {
                    nx = 0f
                    nz = 1f
                    pen = radius
                }
                playerX += nx * pen
                playerZ += nz * pen

                val vn = vx * nx + vz * nz
                if (vn < 0f) {
                    val impact = -vn
                    vx -= (1.3f) * vn * nx
                    vz -= (1.3f) * vn * nz
                    if (isVehicle && impact > 9f) {
                        onCollisionHaptic?.invoke((impact / 35f).coerceIn(0.2f, 1f))
                    }
                }
            }
        }
    }

    private fun stepProps(dt: Float) {
        val playerRadius = if (inVehicle) 1.55f else 0.6f
        val pSpeed = hypot(vx, vz)

        for (prop in props) {
            val dx = prop.x - playerX
            val dz = prop.z - playerZ
            val minDist = playerRadius + prop.radius
            val distSq = dx * dx + dz * dz
            if (distSq < minDist * minDist && abs(prop.y - playerY) < 2.4f) {
                val dist = kotlin.math.sqrt(distSq).coerceAtLeast(0.05f)
                val nx = dx / dist
                val nz = dz / dist
                val push = (minDist - dist)
                prop.x += nx * push
                prop.z += nz * push

                val impulse = max(4.5f, pSpeed * 1.15f)
                prop.vx = nx * impulse + vx * 0.45f
                prop.vz = nz * impulse + vz * 0.45f
                prop.vy = (impulse * 0.25f).coerceIn(1.5f, 8.5f)
                prop.angVelPitch = impulse * 28f
                prop.angVelRoll = (if (nx > 0f) 1f else -1f) * impulse * 22f

                if (inVehicle && pSpeed > 8f) {
                    vx *= 0.94f
                    vz *= 0.94f
                    onCollisionHaptic?.invoke(0.25f)
                    if (pSpeed > 18f) addWantedHeat(0.22f)
                }
            }

            // Integrate prop rigid body
            if (abs(prop.vx) > 0.02f || abs(prop.vz) > 0.02f || prop.y > 0.01f || prop.vy != 0f) {
                prop.x += prop.vx * dt
                prop.z += prop.vz * dt
                prop.vy -= 20f * dt
                prop.y += prop.vy * dt
                prop.pitchDeg = (prop.pitchDeg + prop.angVelPitch * dt).coerceIn(-88f, 88f)
                prop.rollDeg = (prop.rollDeg + prop.angVelRoll * dt).coerceIn(-88f, 88f)

                val gy = CityWorld.getTerrainHeight(prop.x, prop.z)
                if (prop.y <= gy) {
                    prop.y = gy
                    if (prop.vy < -2f) {
                        prop.vy = -prop.vy * 0.35f
                    } else {
                        prop.vy = 0f
                    }
                    prop.vx *= (1f - 3.8f * dt).coerceAtLeast(0f)
                    prop.vz *= (1f - 3.8f * dt).coerceAtLeast(0f)
                    prop.angVelPitch *= (1f - 4f * dt).coerceAtLeast(0f)
                    prop.angVelRoll *= (1f - 4f * dt).coerceAtLeast(0f)
                }
            }
        }
    }

    private fun stepCollectibles(dt: Float) {
        val pickupRadius = if (inVehicle) 3.4f else 2.2f
        for (c in collectibles) {
            if (c.cooldownSec > 0f) {
                c.cooldownSec = max(0f, c.cooldownSec - dt)
                continue
            }
            val dXZ = hypot(playerX - c.x, playerZ - c.z)
            val dY = abs(playerY + 1.0f - c.y)
            if (dXZ <= pickupRadius && dY <= 3.2f) {
                c.cooldownSec = 45f
                cash += c.cashValue
                val repGain = if (c.kind == CollectibleKind.STUNT_RING) 60L else 25L
                reputation += repGain
                val label = if (c.kind == CollectibleKind.STUNT_RING) {
                    "STUNT RING +$${c.cashValue}"
                } else {
                    "CASH PICKUP +$${c.cashValue}"
                }
                onRewardEarned?.invoke(c.cashValue, repGain, label)
                showBanner(label)
            }
        }
    }

    private fun stepTraffic(dt: Float) {
        val activeCount = graphicsSettings.trafficDensity.coerceIn(0, traffic.size)
        for (i in 0 until activeCount) {
            val tv = traffic[i]
            val fx = -sin(tv.headingRad)
            val fz = -cos(tv.headingRad)

            tv.vx = fx * tv.speed
            tv.vz = fz * tv.speed
            tv.x += tv.vx * dt
            tv.z += tv.vz * dt
            tv.y = CityWorld.getTerrainHeight(tv.x, tv.z)
            tv.wheelSpinDeg = (tv.wheelSpinDeg + tv.speed * dt * 95f) % 360f

            // Wrap around city avenues smoothly
            if (tv.x > 185f) tv.x = -185f
            if (tv.x < -185f) tv.x = 185f
            if (tv.z > 185f) tv.z = -185f
            if (tv.z < -185f) tv.z = 185f

            // Collision with player vehicle
            if (inVehicle) {
                val dx = playerX - tv.x
                val dz = playerZ - tv.z
                val dist = hypot(dx, dz)
                if (dist < 3.1f && abs(playerY - tv.y) < 2.2f) {
                    val nx = if (dist > 0.01f) dx / dist else 1f
                    val nz = if (dist > 0.01f) dz / dist else 0f
                    val overlap = 3.1f - dist
                    playerX += nx * overlap * 0.55f
                    playerZ += nz * overlap * 0.55f
                    tv.x -= nx * overlap * 0.45f
                    tv.z -= nz * overlap * 0.45f

                    val relSpeed = hypot(vx - tv.vx, vz - tv.vz)
                    vx = vx * 0.55f + nx * 8f
                    vz = vz * 0.55f + nz * 8f
                    tv.speed = max(4f, tv.speed * 0.4f)

                    if (relSpeed > 10f) {
                        onCollisionHaptic?.invoke((relSpeed / 30f).coerceIn(0.3f, 1f))
                        addWantedHeat(0.75f)
                    }
                }
            }
        }
    }

    private fun stepPolice(dt: Float) {
        if (wantedLevel <= 0 || policeUnits.isEmpty()) return
        for (cop in policeUnits) {
            val dx = playerX - cop.x
            val dz = playerZ - cop.z
            val dist = hypot(dx, dz).coerceAtLeast(0.1f)
            val desiredHeading = atan2(-dx, -dz)
            var diff = desiredHeading - cop.headingRad
            while (diff > PI) diff -= (2 * PI).toFloat()
            while (diff < -PI) diff += (2 * PI).toFloat()

            cop.headingRad += diff.coerceIn(-2.2f * dt, 2.2f * dt)
            val chaseSpeed = (22f + wantedLevel * 3.5f).coerceAtMost(39f)
            cop.speed = cop.speed * 0.92f + chaseSpeed * 0.08f
            val fx = -sin(cop.headingRad)
            val fz = -cos(cop.headingRad)
            cop.x = (cop.x + fx * cop.speed * dt).coerceIn(-198f, 198f)
            cop.z = (cop.z + fz * cop.speed * dt).coerceIn(-198f, 198f)
            cop.y = CityWorld.getTerrainHeight(cop.x, cop.z)
            cop.wheelSpinDeg = (cop.wheelSpinDeg + cop.speed * dt * 100f) % 360f

            // Basic building avoidance slide
            for (b in CityWorld.buildings) {
                val cx = cop.x.coerceIn(b.minX, b.maxX)
                val cz = cop.z.coerceIn(b.minZ, b.maxZ)
                val bdx = cop.x - cx
                val bdz = cop.z - cz
                val bDist = hypot(bdx, bdz)
                if (bDist < 1.8f && bDist > 0.001f) {
                    cop.x += (bdx / bDist) * (1.8f - bDist)
                    cop.z += (bdz / bDist) * (1.8f - bDist)
                }
            }

            // Ramming player
            if (dist < 3.1f && abs(playerY - cop.y) < 2.2f) {
                val nx = dx / dist
                val nz = dz / dist
                playerX += nx * (3.1f - dist) * 0.6f
                playerZ += nz * (3.1f - dist) * 0.6f
                vx += nx * 9f
                vz += nz * 9f
                cop.speed *= 0.5f
                onCollisionHaptic?.invoke(0.75f)
            }
        }
    }

    private fun stepMission(dt: Float) {
        val m = activeMission ?: return
        missionElapsedSec += dt
        missionRemainingSec -= dt
        if (missionRemainingSec <= 0f) {
            activeMission = null
            checkpointIndex = 0
            showBanner("MISSION FAILED — TIME EXPIRED", 3.2f)
            return
        }
        val cp = m.checkpoints.getOrNull(checkpointIndex) ?: return
        val dist = hypot(playerX - cp.x, playerZ - cp.z)
        if (dist <= 9.5f) {
            checkpointIndex++
            if (checkpointIndex >= m.checkpoints.size) {
                val elapsedMs = (missionElapsedSec * 1000L).toLong().coerceAtLeast(1000L)
                cash += m.rewardCash
                reputation += m.rewardRep
                activeMission = null
                checkpointIndex = 0
                onMissionCompleted?.invoke(m, elapsedMs)
                showBanner("MISSION PASSED! +$${m.rewardCash}", 3.8f)
            } else {
                val nextCp = m.checkpoints[checkpointIndex]
                showBanner("CHECKPOINT ${checkpointIndex}/${m.checkpoints.size} — ${nextCp.label}", 2.2f)
            }
        }
    }

    private fun stepWantedCooldown(dt: Float) {
        if (wantedLevel <= 0) return
        val nearestCop = policeUnits.minOfOrNull { hypot(playerX - it.x, playerZ - it.z) } ?: 999f
        if (nearestCop > 45f) {
            wantedCooldownSec -= dt
            if (wantedCooldownSec <= 0f) {
                wantedHeat = max(0f, wantedHeat - dt * 0.55f)
                val newLevel = wantedHeat.toInt().coerceIn(0, 5)
                if (newLevel < wantedLevel) {
                    wantedLevel = newLevel
                    syncPoliceCount()
                    if (wantedLevel == 0) {
                        reputation += 80L
                        onRewardEarned?.invoke(0L, 80L, "Escaped VCPD Pursuit!")
                        showBanner("EVADED PURSUIT +80 REP")
                    }
                }
            }
        } else {
            wantedCooldownSec = 8f
        }
    }

    private fun updateCamera(dt: Float) {
        val fx = -sin(headingRad)
        val fz = -cos(headingRad)
        val speed = hypot(vx, vz)

        val (dist, height, lookAhead) = when {
            !inVehicle -> Triple(5.4f, 2.7f, 3.2f)
            cameraMode == CameraMode.CHASE -> Triple(9.2f + (speed / 50f) * 2.4f, 3.6f, 5.5f)
            cameraMode == CameraMode.FAR_CHASE -> Triple(13.8f + (speed / 50f) * 2.5f, 5.4f, 7.0f)
            else -> Triple(-0.25f, 1.55f, 18.0f) // Hood cam
        }

        val targetCamX = (playerX - fx * dist).coerceIn(-CityWorld.WORLD_HALF_EXTENT, CityWorld.WORLD_HALF_EXTENT)
        val targetCamY = playerY + height
        val targetCamZ = (playerZ - fz * dist).coerceIn(-CityWorld.WORLD_HALF_EXTENT, CityWorld.WORLD_HALF_EXTENT)

        val targetLookX = playerX + fx * lookAhead
        val targetLookY = playerY + if (cameraMode == CameraMode.HOOD && inVehicle) 1.35f else 1.25f
        val targetLookZ = playerZ + fz * lookAhead

        val smooth = (1f - kotlin.math.exp(-9.5f * dt)).coerceIn(0.08f, 0.85f)
        val camSmooth = if (cameraMode == CameraMode.HOOD && inVehicle) 0.85f else smooth
        camX += (targetCamX - camX) * camSmooth
        camY += (targetCamY - camY) * camSmooth
        camZ += (targetCamZ - camZ) * camSmooth
        camLookX += (targetLookX - camLookX) * 0.65f
        camLookY += (targetLookY - camLookY) * 0.65f
        camLookZ += (targetLookZ - camLookZ) * 0.65f
    }

    fun snapshotTelemetry(): HudTelemetry {
        val speedMps = hypot(vx, vz)
        val speedKmh = (speedMps * 3.6f).toInt()
        val gear = when {
            speedKmh < 2 -> 1
            speedKmh < 40 -> 1
            speedKmh < 80 -> 2
            speedKmh < 120 -> 3
            speedKmh < 160 -> 4
            else -> 5
        }
        var nearestDist = 999f
        var nearestName = ""
        if (!inVehicle) {
            val dPlayer = hypot(playerX - playerCarX, playerZ - playerCarZ)
            if (dPlayer < nearestDist) {
                nearestDist = dPlayer
                nearestName = vehicleType.displayName
            }
            for (pv in parkedVehicles) {
                val d = hypot(playerX - pv.x, playerZ - pv.z)
                if (d < nearestDist) {
                    nearestDist = d
                    nearestName = pv.vehicleType.displayName
                }
            }
            for (tv in traffic) {
                val d = hypot(playerX - tv.x, playerZ - tv.z)
                if (d < nearestDist) {
                    nearestDist = d
                    nearestName = tv.vehicleType.displayName
                }
            }
        }
        val fps = (1000f / smoothedFrameMs.coerceAtLeast(1f)).toInt().coerceIn(1, 120)
        return HudTelemetry(
            speedKmh = speedKmh,
            gear = gear,
            nitroRatio = nitroRatio,
            inVehicle = inVehicle,
            vehicleType = vehicleType,
            vehicleColorHex = vehicleColorHex,
            district = CityWorld.getDistrict(playerX, playerZ),
            wantedLevel = wantedLevel,
            cash = cash,
            reputation = reputation,
            fps = fps,
            frameMs = smoothedFrameMs,
            posX = playerX,
            posY = playerY,
            posZ = playerZ,
            headingRad = headingRad,
            canEnterVehicle = !inVehicle && nearestDist <= 5.2f,
            nearestVehicleName = nearestName,
            activeMission = activeMission,
            checkpointIndex = checkpointIndex,
            missionTimeRemainingSec = missionRemainingSec,
            bannerMessage = bannerText,
            distanceDrivenKm = distanceDrivenKm,
            activePreset = graphicsSettings.preset,
            effectiveRenderScale = graphicsSettings.resolutionScale
        )
    }
}
