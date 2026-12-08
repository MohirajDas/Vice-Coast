package com.example.engine.world

import com.example.data.model.VehicleType
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

enum class BuildingStyle {
    ART_DECO_HOTEL,
    GLASS_TOWER,
    HARBOR_WAREHOUSE,
    COASTAL_VILLA
}

data class CityBuilding(
    val x: Float,
    val z: Float,
    val width: Float,
    val depth: Float,
    val height: Float,
    val style: BuildingStyle,
    val baseColor: FloatArray,
    val neonColor: FloatArray
) {
    val minX: Float get() = x - width * 0.5f
    val maxX: Float get() = x + width * 0.5f
    val minZ: Float get() = z - depth * 0.5f
    val maxZ: Float get() = z + depth * 0.5f
}

data class StuntRamp(
    val x: Float,
    val z: Float,
    val width: Float,
    val length: Float,
    val height: Float,
    val dirX: Float, // unit direction of upward slope: (0,-1) = North, (0,1) = South, (1,0) = East, (-1,0) = West
    val dirZ: Float
) {
    fun heightAt(px: Float, pz: Float): Float {
        val dx = px - x
        val dz = pz - z
        val along = dx * dirX + dz * dirZ
        val perp = abs(dx * (-dirZ) + dz * dirX)
        if (perp > width * 0.52f) return 0f
        val halfLen = length * 0.5f
        if (along < -halfLen || along > halfLen) return 0f
        val t = ((along + halfLen) / length).coerceIn(0f, 1f)
        return t * height
    }
}

data class PalmTree(
    val x: Float,
    val z: Float,
    val height: Float,
    val rotationDeg: Float
)

enum class PropKind {
    NEON_BARRIER,
    SYNDICATE_CRATE,
    TRAFFIC_CONE,
    STREET_LAMP
}

data class PhysicsProp(
    val kind: PropKind,
    val homeX: Float,
    val homeZ: Float,
    var x: Float = homeX,
    var y: Float = 0f,
    var z: Float = homeZ,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var vz: Float = 0f,
    var yawDeg: Float = 0f,
    var pitchDeg: Float = 0f,
    var rollDeg: Float = 0f,
    var angVelPitch: Float = 0f,
    var angVelRoll: Float = 0f,
    var mass: Float = 45f,
    var radius: Float = 0.8f
)

enum class CollectibleKind {
    CASH_BRIEFCASE,
    STUNT_RING
}

data class WorldCollectible(
    val id: Int,
    val kind: CollectibleKind,
    val x: Float,
    val y: Float,
    val z: Float,
    val cashValue: Long,
    var cooldownSec: Float = 0f
)

data class ParkedVehicleSpawn(
    var vehicleType: VehicleType,
    var colorHex: String,
    var x: Float,
    var z: Float,
    var headingRad: Float
)

object CityWorld {
    const val WORLD_HALF_EXTENT = 212f
    val AVENUE_COORDS = floatArrayOf(-150f, -90f, -30f, 30f, 90f, 150f)

    val buildings: List<CityBuilding>
    val ramps: List<StuntRamp>
    val palms: List<PalmTree>
    val initialProps: List<PhysicsProp>
    val initialCollectibles: List<WorldCollectible>
    val parkedVehicles: List<ParkedVehicleSpawn>

    init {
        val bList = mutableListOf<CityBuilding>()
        val pList = mutableListOf<PalmTree>()
        val propList = mutableListOf<PhysicsProp>()

        val cyan = floatArrayOf(0f, 0.92f, 1f)
        val magenta = floatArrayOf(1f, 0.16f, 0.52f)
        val gold = floatArrayOf(1f, 0.72f, 0.1f)
        val coral = floatArrayOf(1f, 0.42f, 0.28f)

        // Block centers sit midway between avenues: -120, -60, 0, 60, 120
        val blockCenters = floatArrayOf(-120f, -60f, 0f, 60f, 120f)
        var seed = 42
        fun nextRand(): Float {
            seed = (seed * 1103515245 + 12345) and 0x7fffffff
            return (seed % 1000) / 1000f
        }

        for (bx in blockCenters) {
            for (bz in blockCenters) {
                // Leave central Vice Plaza open around (0, 0) for spawn + stunt arena
                if (bx == 0f && bz == 0f) continue
                // Leave harbor basin partially open in Port Vice (-120, 120)
                if (bx == -120f && bz == 120f) {
                    bList += CityBuilding(
                        x = bx - 8f, z = bz - 8f, width = 18f, depth = 14f, height = 10f,
                        style = BuildingStyle.HARBOR_WAREHOUSE,
                        baseColor = floatArrayOf(0.22f, 0.26f, 0.34f),
                        neonColor = gold
                    )
                    continue
                }

                val isOceanDrive = bx >= 100f
                val isDowntown = bx in -70f..70f && bz <= 10f
                val isPort = bz >= 50f && bx < 80f

                val style = when {
                    isOceanDrive -> BuildingStyle.ART_DECO_HOTEL
                    isDowntown -> BuildingStyle.GLASS_TOWER
                    isPort -> BuildingStyle.HARBOR_WAREHOUSE
                    else -> BuildingStyle.COASTAL_VILLA
                }

                val h = when (style) {
                    BuildingStyle.GLASS_TOWER -> 34f + nextRand() * 44f
                    BuildingStyle.ART_DECO_HOTEL -> 18f + nextRand() * 18f
                    BuildingStyle.HARBOR_WAREHOUSE -> 9f + nextRand() * 8f
                    BuildingStyle.COASTAL_VILLA -> 8f + nextRand() * 8f
                }

                val w = 22f + nextRand() * 12f
                val d = 22f + nextRand() * 12f

                val baseCol = when (style) {
                    BuildingStyle.GLASS_TOWER -> floatArrayOf(0.13f, 0.16f, 0.24f)
                    BuildingStyle.ART_DECO_HOTEL -> floatArrayOf(0.86f, 0.80f, 0.84f)
                    BuildingStyle.HARBOR_WAREHOUSE -> floatArrayOf(0.28f, 0.24f, 0.26f)
                    BuildingStyle.COASTAL_VILLA -> floatArrayOf(0.88f, 0.78f, 0.68f)
                }

                val neonCol = when {
                    isOceanDrive -> if (nextRand() > 0.5f) magenta else cyan
                    isDowntown -> if (nextRand() > 0.4f) cyan else magenta
                    isPort -> gold
                    else -> coral
                }

                bList += CityBuilding(bx, bz, w, d, h, style, baseCol, neonCol)

                // Add perimeter props around blocks
                if (nextRand() > 0.35f) {
                    propList += PhysicsProp(
                        kind = if (isPort) PropKind.SYNDICATE_CRATE else PropKind.NEON_BARRIER,
                        homeX = bx + w * 0.5f + 3.2f,
                        homeZ = bz - d * 0.3f,
                        mass = if (isPort) 60f else 35f,
                        radius = 0.9f
                    )
                }
                if (nextRand() > 0.45f) {
                    propList += PhysicsProp(
                        kind = PropKind.TRAFFIC_CONE,
                        homeX = bx - w * 0.5f - 2.5f,
                        homeZ = bz + d * 0.4f,
                        mass = 15f,
                        radius = 0.5f
                    )
                }
            }
        }

        // Lighthouse in Port Vice corner
        bList += CityBuilding(
            x = -182f, z = 182f, width = 8f, depth = 8f, height = 38f,
            style = BuildingStyle.ART_DECO_HOTEL,
            baseColor = floatArrayOf(0.95f, 0.95f, 0.95f),
            neonColor = cyan
        )

        // Palm trees along Ocean Drive beachfront (x = 166) and Sunset Hills / Central Plaza
        for (i in -8..8) {
            val zPos = i * 22f
            pList += PalmTree(164f, zPos, 9.5f + (i and 1) * 1.6f, (i * 37f) % 360f)
            if (i % 2 == 0) {
                pList += PalmTree(136f, zPos + 8f, 8.8f, (i * 53f) % 360f)
            }
        }
        for (i in -4..4) {
            pList += PalmTree(-165f, i * 28f - 30f, 8.5f, (i * 41f) % 360f)
        }
        // Plaza palms
        pList += PalmTree(-16f, -16f, 9f, 20f)
        pList += PalmTree(16f, -16f, 9.4f, 110f)
        pList += PalmTree(-16f, 16f, 8.8f, 200f)
        pList += PalmTree(16f, 16f, 9.2f, 290f)

        // Streetlamps along main boulevard
        for (zPos in -150..150 step 60) {
            propList += PhysicsProp(PropKind.STREET_LAMP, 100f, zPos.toFloat() + 10f, mass = 55f, radius = 0.6f)
            propList += PhysicsProp(PropKind.STREET_LAMP, -40f, zPos.toFloat() - 10f, mass = 55f, radius = 0.6f)
        }

        // Central plaza crates & cones for immediate physics fun
        for (k in 0 until 6) {
            val angle = k * (Math.PI * 2.0 / 6.0).toFloat()
            propList += PhysicsProp(
                kind = if (k % 2 == 0) PropKind.SYNDICATE_CRATE else PropKind.NEON_BARRIER,
                homeX = cos(angle) * 18f,
                homeZ = sin(angle) * 18f - 8f,
                mass = 35f,
                radius = 0.85f
            )
        }

        buildings = bList
        palms = pList
        initialProps = propList

        ramps = listOf(
            // Central plaza stunt ramp pointing North
            StuntRamp(x = 0f, z = -12f, width = 9f, length = 16f, height = 3.6f, dirX = 0f, dirZ = -1f),
            // Ocean Drive beachfront ramp pointing North
            StuntRamp(x = 150f, z = 0f, width = 9f, length = 18f, height = 4.2f, dirX = 0f, dirZ = -1f),
            // Downtown overpass ramp pointing East
            StuntRamp(x = 0f, z = -90f, width = 8.5f, length = 16f, height = 3.8f, dirX = 1f, dirZ = 0f),
            // Port Vice dock jump pointing West
            StuntRamp(x = -90f, z = 90f, width = 9f, length = 17f, height = 4.0f, dirX = -1f, dirZ = 0f),
            // Sunset Hills ridge ramp pointing South
            StuntRamp(x = -150f, z = -90f, width = 9f, length = 18f, height = 4.4f, dirX = 0f, dirZ = 1f),
            // Bayfront pier ramp pointing East
            StuntRamp(x = 30f, z = 150f, width = 8.5f, length = 16f, height = 3.5f, dirX = 1f, dirZ = 0f)
        )

        initialCollectibles = listOf(
            // Stunt rings hovering above each ramp apex
            WorldCollectible(1, CollectibleKind.STUNT_RING, 0f, 5.4f, -22f, 1000L),
            WorldCollectible(2, CollectibleKind.STUNT_RING, 150f, 6.0f, -11f, 1000L),
            WorldCollectible(3, CollectibleKind.STUNT_RING, 10f, 5.6f, -90f, 1000L),
            WorldCollectible(4, CollectibleKind.STUNT_RING, -101f, 5.8f, 90f, 1000L),
            WorldCollectible(5, CollectibleKind.STUNT_RING, -150f, 6.2f, -79f, 1000L),
            WorldCollectible(6, CollectibleKind.STUNT_RING, 40f, 5.2f, 150f, 1000L),
            // Street cash briefcases
            WorldCollectible(7, CollectibleKind.CASH_BRIEFCASE, 90f, 1.1f, -30f, 500L),
            WorldCollectible(8, CollectibleKind.CASH_BRIEFCASE, 150f, 1.1f, 90f, 500L),
            WorldCollectible(9, CollectibleKind.CASH_BRIEFCASE, -30f, 1.1f, -150f, 500L),
            WorldCollectible(10, CollectibleKind.CASH_BRIEFCASE, -150f, 1.1f, 30f, 500L),
            WorldCollectible(11, CollectibleKind.CASH_BRIEFCASE, -90f, 1.1f, 150f, 500L),
            WorldCollectible(12, CollectibleKind.CASH_BRIEFCASE, 30f, 1.1f, 30f, 500L)
        )

        parkedVehicles = listOf(
            ParkedVehicleSpawn(VehicleType.COAST_MUSCLE, "#FF2A85", 14f, 12f, 0.2f),
            ParkedVehicleSpawn(VehicleType.APEX_HYPER, "#FFB300", 144f, -25f, 0f),
            ParkedVehicleSpawn(VehicleType.NEON_INTERCEPTOR, "#1E88E5", -34f, -25f, 1.57f),
            ParkedVehicleSpawn(VehicleType.VICE_GT, "#00E676", -86f, 144f, 3.14f)
        )
    }

    fun getDistrict(x: Float, z: Float): String = when {
        x >= 70f -> "Ocean Drive"
        z >= 45f -> "Port Vice"
        x <= -80f -> "Sunset Hills"
        else -> "Downtown Vice"
    }

    fun getTerrainHeight(x: Float, z: Float): Float {
        // Gentle Sunset Hills undulation in the northwest quadrant outside avenues
        var h = 0f
        if (x < -105f && z < 10f) {
            val factor = ((-105f - x) / 100f).coerceIn(0f, 1f) * ((10f - z) / 100f).coerceIn(0f, 1f)
            h = (sin(x * 0.04f) * cos(z * 0.04f) * 0.5f + 0.5f) * 2.2f * factor
        }
        for (ramp in ramps) {
            val rh = ramp.heightAt(x, z)
            if (rh > h) h = rh
        }
        return h
    }

    fun isOnRoad(x: Float, z: Float): Boolean {
        val roadHalfWidth = 8.5f
        for (coord in AVENUE_COORDS) {
            if (abs(x - coord) <= roadHalfWidth || abs(z - coord) <= roadHalfWidth) return true
        }
        return false
    }

    fun getRoadCenter(index: Int): Float = AVENUE_COORDS[index.coerceIn(0, AVENUE_COORDS.lastIndex)]

    fun nearestSafeSpawn(): Pair<Float, Float> = 0f to 28f
}
