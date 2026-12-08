package com.example.engine.gl

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import com.example.data.model.RemotePlayerState
import com.example.data.model.TimeOfDay
import com.example.data.model.VehicleType
import com.example.engine.math.Mat4
import com.example.engine.math.normalize3
import com.example.engine.math.parseHexColorRgb
import com.example.engine.physics.PhysicsWorld
import com.example.engine.world.CollectibleKind
import com.example.engine.world.PropKind
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class ViceCoastRenderer(
    private val physics: PhysicsWorld
) : GLSurfaceView.Renderer {

    private lateinit var worldShader: ShaderProgram
    private lateinit var shadowShader: ShaderProgram
    private lateinit var postShader: ShaderProgram

    private lateinit var cityMesh: GpuMesh
    private lateinit var oceanMesh: GpuMesh
    private lateinit var wheelMesh: GpuMesh
    private lateinit var crateMesh: GpuMesh
    private lateinit var barrierMesh: GpuMesh
    private lateinit var coneMesh: GpuMesh
    private lateinit var lampMesh: GpuMesh
    private lateinit var briefcaseMesh: GpuMesh
    private lateinit var stuntRingMesh: GpuMesh
    private lateinit var checkpointBeaconMesh: GpuMesh
    private lateinit var lightStandardMesh: GpuMesh
    private lateinit var lightPoliceMesh: GpuMesh

    // Humanoid articulated limbs
    private lateinit var headMesh: GpuMesh
    private lateinit var torsoMesh: GpuMesh
    private lateinit var limbMesh: GpuMesh

    private val vehicleMeshes = mutableMapOf<VehicleType, GpuMesh>()

    // Offscreen FBO for dynamic resolution scaling (Mid-Range GPU Optimization)
    private var sceneFbo = 0
    private var sceneColorTex = 0
    private var sceneDepthRbo = 0
    private var fboWidth = 0
    private var fboHeight = 0

    // Shadow Map FBO
    private var shadowFbo = 0
    private var shadowTex = 0
    private var shadowSize = 0

    // Fullscreen quad VAO for post-process blit
    private var quadVao = 0
    private var quadVbo = 0

    private var surfaceW = 1280
    private var surfaceH = 720
    private var lastNanoTime = System.nanoTime()
    private var totalTimeSec = 0f

    // Reusable matrices & arrays (zero allocations per frame)
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val lightProj = FloatArray(16)
    private val lightView = FloatArray(16)
    private val lightVp = FloatArray(16)
    private val lightMvp = FloatArray(16)
    private val tempRgb = FloatArray(3)
    private val sunDir = FloatArray(3)

    // Smooth interpolation for multiplayer remote players
    private data class InterpPlayer(
        var x: Float,
        var y: Float,
        var z: Float,
        var heading: Float
    )
    private val interpMap = mutableMapOf<String, InterpPlayer>()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        worldShader = ShaderProgram(Shaders.WORLD_VERTEX, Shaders.WORLD_FRAGMENT)
        shadowShader = ShaderProgram(Shaders.SHADOW_VERTEX, Shaders.SHADOW_FRAGMENT)
        postShader = ShaderProgram(Shaders.POST_VERTEX, Shaders.POST_FRAGMENT)

        cityMesh = WorldMeshFactory.buildStaticCityMesh()
        oceanMesh = WorldMeshFactory.buildOceanMesh()
        wheelMesh = WorldMeshFactory.buildWheelMesh()
        crateMesh = WorldMeshFactory.buildUnitBoxMesh(0.72f, 0.50f, 0.24f, mat = 0f)
        barrierMesh = WorldMeshFactory.buildUnitBoxMesh(1f, 0.24f, 0.58f, mat = 1f)
        coneMesh = WorldMeshFactory.buildUnitBoxMesh(1f, 0.45f, 0.10f, mat = 0f)
        lampMesh = WorldMeshFactory.buildUnitBoxMesh(0.75f, 0.85f, 1.0f, mat = 1f)
        briefcaseMesh = WorldMeshFactory.buildUnitBoxMesh(0.10f, 0.95f, 0.45f, mat = 1f)
        stuntRingMesh = WorldMeshFactory.buildStuntRingMesh()
        checkpointBeaconMesh = WorldMeshFactory.buildUnitBoxMesh(0f, 0.95f, 1f, mat = 1f)
        lightStandardMesh = WorldMeshFactory.buildVehicleLightsMesh(isPolice = false)
        lightPoliceMesh = WorldMeshFactory.buildVehicleLightsMesh(isPolice = true)

        headMesh = WorldMeshFactory.buildHumanoidPartMesh(0.36f, 0.36f, 0.36f, 0.92f, 0.74f, 0.62f)
        torsoMesh = WorldMeshFactory.buildHumanoidPartMesh(0.54f, 0.68f, 0.30f, 1f, 0.16f, 0.55f)
        limbMesh = WorldMeshFactory.buildHumanoidPartMesh(0.20f, 0.64f, 0.20f, 0.12f, 0.78f, 0.96f)

        VehicleType.entries.forEach { vt ->
            vehicleMeshes[vt] = WorldMeshFactory.buildVehicleBodyMesh(vt)
        }

        createFullscreenQuad()
        lastNanoTime = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceW = width.coerceAtLeast(1)
        surfaceH = height.coerceAtLeast(1)
        ensureRenderTargets()
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastNanoTime) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.1f)
        lastNanoTime = now
        totalTimeSec += dt

        physics.updateFrame(dt)
        val settings = physics.graphicsSettings

        ensureRenderTargets()

        // Configure lighting by Time of Day
        val (skyHorizon, skyZenith, sunCol) = when (settings.timeOfDay) {
            TimeOfDay.SUNSET -> {
                sunDir[0] = -0.65f; sunDir[1] = 0.45f; sunDir[2] = -0.60f
                Triple(floatArrayOf(0.95f, 0.36f, 0.52f), floatArrayOf(0.14f, 0.09f, 0.28f), floatArrayOf(1.0f, 0.72f, 0.56f))
            }
            TimeOfDay.MIDNIGHT -> {
                sunDir[0] = 0.40f; sunDir[1] = 0.75f; sunDir[2] = -0.45f
                Triple(floatArrayOf(0.18f, 0.08f, 0.34f), floatArrayOf(0.03f, 0.03f, 0.10f), floatArrayOf(0.55f, 0.72f, 1.0f))
            }
            TimeOfDay.GOLDEN_DAY -> {
                sunDir[0] = 0.55f; sunDir[1] = 0.85f; sunDir[2] = 0.30f
                Triple(floatArrayOf(0.55f, 0.82f, 0.98f), floatArrayOf(0.18f, 0.46f, 0.85f), floatArrayOf(1.0f, 0.95f, 0.85f))
            }
        }
        normalize3(sunDir)

        // 1. Directional Shadow Depth Pass (skipped when shadowQuality == 0 for Eco mid-range performance)
        Mat4.ortho(lightProj, -75f, 75f, -75f, 75f, 5f, 190f)
        Mat4.lookAt(
            lightView,
            physics.playerX + sunDir[0] * 85f,
            physics.playerY + sunDir[1] * 85f,
            physics.playerZ + sunDir[2] * 85f,
            physics.playerX, physics.playerY, physics.playerZ
        )
        Mat4.multiply(lightVp, lightProj, lightView)

        if (settings.shadowQuality > 0 && shadowFbo != 0) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
            GLES30.glViewport(0, 0, shadowSize, shadowSize)
            GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
            GLES30.glCullFace(GLES30.GL_FRONT)
            shadowShader.use()
            renderSceneGeometry(isShadowPass = true, drawDist = settings.drawDistance, skyHorizon = skyHorizon, skyZenith = skyZenith, sunCol = sunCol, shadowQuality = settings.shadowQuality)
            GLES30.glCullFace(GLES30.GL_BACK)
        }

        // 2. Main 3D Pass into Dynamic-Resolution FBO
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, sceneFbo)
        GLES30.glViewport(0, 0, fboWidth, fboHeight)
        GLES30.glClearColor(skyHorizon[0] * 0.65f, skyHorizon[1] * 0.55f, skyHorizon[2] * 0.75f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val aspect = fboWidth.toFloat() / fboHeight.toFloat().coerceAtLeast(1f)
        Mat4.perspective(projMatrix, 62f, aspect, 0.5f, settings.drawDistance + 120f)
        Mat4.lookAt(
            viewMatrix,
            physics.camX, physics.camY, physics.camZ,
            physics.camLookX, physics.camLookY, physics.camLookZ
        )
        Mat4.multiply(vpMatrix, projMatrix, viewMatrix)

        worldShader.use()
        GLES30.glUniform3f(worldShader.uniformLocation("uCamPos"), physics.camX, physics.camY, physics.camZ)
        GLES30.glUniform3f(worldShader.uniformLocation("uSunDir"), sunDir[0], sunDir[1], sunDir[2])
        GLES30.glUniform3f(worldShader.uniformLocation("uSunColor"), sunCol[0], sunCol[1], sunCol[2])
        GLES30.glUniform3f(worldShader.uniformLocation("uSkyHorizon"), skyHorizon[0], skyHorizon[1], skyHorizon[2])
        GLES30.glUniform3f(worldShader.uniformLocation("uSkyZenith"), skyZenith[0], skyZenith[1], skyZenith[2])
        GLES30.glUniform1f(worldShader.uniformLocation("uTime"), totalTimeSec)
        GLES30.glUniform1f(worldShader.uniformLocation("uDrawDistance"), settings.drawDistance)
        GLES30.glUniform1i(worldShader.uniformLocation("uShadowQuality"), settings.shadowQuality)

        if (settings.shadowQuality > 0 && shadowTex != 0) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
            GLES30.glUniform1i(worldShader.uniformLocation("uShadowMap"), 0)
        }

        renderSceneGeometry(isShadowPass = false, drawDist = settings.drawDistance, skyHorizon = skyHorizon, skyZenith = skyZenith, sunCol = sunCol, shadowQuality = settings.shadowQuality)

        // 3. Blit to Screen with ACES Tone Mapping & Resolution Upscale
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, surfaceW, surfaceH)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        postShader.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneColorTex)
        GLES30.glUniform1i(postShader.uniformLocation("uSceneTex"), 0)
        GLES30.glBindVertexArray(quadVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        GLES30.glBindVertexArray(0)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    private fun renderSceneGeometry(
        isShadowPass: Boolean,
        drawDist: Float,
        skyHorizon: FloatArray,
        skyZenith: FloatArray,
        sunCol: FloatArray,
        shadowQuality: Int
    ) {
        // Static City & Ocean
        Mat4.identity(modelMatrix)
        drawMesh(cityMesh, isShadowPass, useTint = false)
        if (!isShadowPass) {
            drawMesh(oceanMesh, isShadowPass = false, useTint = false)
        }

        // Dynamic Physics Props (Distance Culled)
        for (p in physics.props) {
            if (!inRange(p.x, p.z, drawDist)) continue
            Mat4.identity(modelMatrix)
            Mat4.translate(modelMatrix, p.x, p.y + if (p.kind == PropKind.STREET_LAMP) 2.2f else 0.55f, p.z)
            Mat4.rotateDeg(modelMatrix, p.yawDeg, 0f, 1f, 0f)
            Mat4.rotateDeg(modelMatrix, p.pitchDeg, 1f, 0f, 0f)
            Mat4.rotateDeg(modelMatrix, p.rollDeg, 0f, 0f, 1f)
            when (p.kind) {
                PropKind.SYNDICATE_CRATE -> {
                    Mat4.scale(modelMatrix, 1.3f, 1.1f, 1.3f)
                    drawMesh(crateMesh, isShadowPass, false)
                }
                PropKind.NEON_BARRIER -> {
                    Mat4.scale(modelMatrix, 2.0f, 0.85f, 0.45f)
                    drawMesh(barrierMesh, isShadowPass, false)
                }
                PropKind.TRAFFIC_CONE -> {
                    Mat4.scale(modelMatrix, 0.55f, 0.85f, 0.55f)
                    drawMesh(coneMesh, isShadowPass, false)
                }
                PropKind.STREET_LAMP -> {
                    Mat4.scale(modelMatrix, 0.25f, 4.4f, 0.25f)
                    drawMesh(lampMesh, isShadowPass, false)
                }
            }
        }

        // Collectibles & Active Mission Checkpoint
        if (!isShadowPass) {
            for (c in physics.collectibles) {
                if (c.cooldownSec > 0f || !inRange(c.x, c.z, drawDist)) continue
                Mat4.identity(modelMatrix)
                val bob = sin(totalTimeSec * 3.2f + c.id) * 0.25f
                Mat4.translate(modelMatrix, c.x, c.y + bob, c.z)
                Mat4.rotateDeg(modelMatrix, (totalTimeSec * 90f) % 360f, 0f, 1f, 0f)
                if (c.kind == CollectibleKind.CASH_BRIEFCASE) {
                    Mat4.scale(modelMatrix, 1.1f, 0.75f, 0.45f)
                    drawMesh(briefcaseMesh, false, false)
                } else {
                    drawMesh(stuntRingMesh, false, false)
                }
            }

            physics.activeMission?.let { mission ->
                val cp = mission.checkpoints.getOrNull(physics.checkpointIndex)
                if (cp != null) {
                    val pulse = 1.0f + sin(totalTimeSec * 5f) * 0.15f
                    Mat4.identity(modelMatrix)
                    Mat4.translate(modelMatrix, cp.x, 8f, cp.z)
                    Mat4.scale(modelMatrix, 2.2f * pulse, 16f, 2.2f * pulse)
                    drawMesh(checkpointBeaconMesh, false, false)
                }
            }
        }

        // Parked Hijackable Vehicles
        for (pv in physics.parkedVehicles) {
            if (!inRange(pv.x, pv.z, drawDist)) continue
            parseHexColorRgb(pv.colorHex, tempRgb)
            drawVehicle(
                type = pv.vehicleType,
                x = pv.x, y = 0f, z = pv.z,
                headingRad = pv.headingRad,
                pitchDeg = 0f, rollDeg = 0f, steerDeg = 0f, wheelSpinDeg = 0f,
                rgb = tempRgb, isPolice = pv.vehicleType == VehicleType.NEON_INTERCEPTOR,
                isShadowPass = isShadowPass
            )
        }

        // AI Traffic
        val activeTraffic = physics.graphicsSettings.trafficDensity.coerceIn(0, physics.traffic.size)
        for (i in 0 until activeTraffic) {
            val tv = physics.traffic[i]
            if (!inRange(tv.x, tv.z, drawDist)) continue
            parseHexColorRgb(tv.colorHex, tempRgb)
            drawVehicle(
                type = tv.vehicleType,
                x = tv.x, y = tv.y, z = tv.z,
                headingRad = tv.headingRad,
                pitchDeg = 0f, rollDeg = 0f, steerDeg = 0f, wheelSpinDeg = tv.wheelSpinDeg,
                rgb = tempRgb, isPolice = false,
                isShadowPass = isShadowPass
            )
        }

        // Police Pursuit Units
        for (cop in physics.policeUnits) {
            if (!inRange(cop.x, cop.z, drawDist)) continue
            tempRgb[0] = 0.08f; tempRgb[1] = 0.14f; tempRgb[2] = 0.45f
            drawVehicle(
                type = VehicleType.NEON_INTERCEPTOR,
                x = cop.x, y = cop.y, z = cop.z,
                headingRad = cop.headingRad,
                pitchDeg = 0f, rollDeg = 0f, steerDeg = 0f, wheelSpinDeg = cop.wheelSpinDeg,
                rgb = tempRgb, isPolice = true,
                isShadowPass = isShadowPass
            )
        }

        // Multiplayer Remote Players (smoothly interpolated)
        val remotes: List<RemotePlayerState> = physics.remotePlayers
        for (rp in remotes) {
            val key = rp.userId
            val interp = interpMap.getOrPut(key) {
                InterpPlayer(rp.posX.toFloat(), rp.posY.toFloat(), rp.posZ.toFloat(), rp.headingRad.toFloat())
            }
            interp.x += (rp.posX.toFloat() - interp.x) * 0.22f
            interp.y += (rp.posY.toFloat() - interp.y) * 0.22f
            interp.z += (rp.posZ.toFloat() - interp.z) * 0.22f
            interp.heading += (rp.headingRad.toFloat() - interp.heading) * 0.22f

            if (!inRange(interp.x, interp.z, drawDist)) continue
            if (rp.inVehicle) {
                parseHexColorRgb(rp.vehicleColorHex, tempRgb)
                val vType = VehicleType.fromRaw(rp.vehicleType)
                drawVehicle(
                    type = vType,
                    x = interp.x, y = interp.y, z = interp.z,
                    headingRad = interp.heading,
                    pitchDeg = 0f, rollDeg = 0f, steerDeg = 0f,
                    wheelSpinDeg = (totalTimeSec * rp.speedMps.toFloat() * 90f) % 360f,
                    rgb = tempRgb, isPolice = vType == VehicleType.NEON_INTERCEPTOR,
                    isShadowPass = isShadowPass
                )
            } else {
                drawHumanoid(interp.x, interp.y, interp.z, interp.heading, 0f, isShadowPass)
            }
        }

        // Player (either driving or parked car + on-foot character)
        if (physics.inVehicle) {
            parseHexColorRgb(physics.vehicleColorHex, tempRgb)
            drawVehicle(
                type = physics.vehicleType,
                x = physics.playerX, y = physics.playerY, z = physics.playerZ,
                headingRad = physics.headingRad,
                pitchDeg = physics.bodyPitchDeg,
                rollDeg = physics.bodyRollDeg,
                steerDeg = physics.steerVisualAngleDeg,
                wheelSpinDeg = physics.wheelSpinDeg,
                rgb = tempRgb,
                isPolice = physics.vehicleType == VehicleType.NEON_INTERCEPTOR,
                isShadowPass = isShadowPass
            )
        } else {
            // Draw player's parked car
            parseHexColorRgb(physics.vehicleColorHex, tempRgb)
            drawVehicle(
                type = physics.vehicleType,
                x = physics.playerCarX, y = physics.playerCarY, z = physics.playerCarZ,
                headingRad = physics.playerCarHeading,
                pitchDeg = 0f, rollDeg = 0f, steerDeg = 0f, wheelSpinDeg = 0f,
                rgb = tempRgb,
                isPolice = physics.vehicleType == VehicleType.NEON_INTERCEPTOR,
                isShadowPass = isShadowPass
            )
            // Draw articulated 3D character
            drawHumanoid(
                physics.playerX, physics.playerY, physics.playerZ,
                physics.headingRad, physics.walkCycleRad, isShadowPass
            )
        }
    }

    private fun drawVehicle(
        type: VehicleType,
        x: Float, y: Float, z: Float,
        headingRad: Float,
        pitchDeg: Float,
        rollDeg: Float,
        steerDeg: Float,
        wheelSpinDeg: Float,
        rgb: FloatArray,
        isPolice: Boolean,
        isShadowPass: Boolean
    ) {
        val headingDeg = Math.toDegrees(headingRad.toDouble()).toFloat()

        // Chassis body
        Mat4.identity(modelMatrix)
        Mat4.translate(modelMatrix, x, y, z)
        Mat4.rotateDeg(modelMatrix, headingDeg, 0f, 1f, 0f)
        Mat4.rotateDeg(modelMatrix, pitchDeg, 1f, 0f, 0f)
        Mat4.rotateDeg(modelMatrix, rollDeg, 0f, 0f, 1f)
        vehicleMeshes[type]?.let {
            drawMesh(it, isShadowPass, useTint = true, tintRgb = rgb)
        }
        if (!isShadowPass) {
            drawMesh(if (isPolice) lightPoliceMesh else lightStandardMesh, false, useTint = false)
        }

        // 4 Wheels
        val wheelPositions = arrayOf(
            floatArrayOf(-0.98f, 0.38f, -1.42f, 1f), // FL (steers)
            floatArrayOf(0.98f, 0.38f, -1.42f, 1f),  // FR (steers)
            floatArrayOf(-0.98f, 0.38f, 1.42f, 0f),  // RL
            floatArrayOf(0.98f, 0.38f, 1.42f, 0f)    // RR
        )
        for (wp in wheelPositions) {
            Mat4.identity(modelMatrix)
            Mat4.translate(modelMatrix, x, y, z)
            Mat4.rotateDeg(modelMatrix, headingDeg, 0f, 1f, 0f)
            Mat4.translate(modelMatrix, wp[0], wp[1], wp[2])
            if (wp[3] > 0.5f) {
                Mat4.rotateDeg(modelMatrix, steerDeg, 0f, 1f, 0f)
            }
            Mat4.rotateDeg(modelMatrix, -wheelSpinDeg, 1f, 0f, 0f)
            drawMesh(wheelMesh, isShadowPass, useTint = false)
        }
    }

    private fun drawHumanoid(
        x: Float, y: Float, z: Float,
        headingRad: Float,
        walkCycle: Float,
        isShadowPass: Boolean
    ) {
        val headingDeg = Math.toDegrees(headingRad.toDouble()).toFloat()
        val swing = sin(walkCycle) * 32f

        // Torso
        Mat4.identity(modelMatrix)
        Mat4.translate(modelMatrix, x, y + 1.05f, z)
        Mat4.rotateDeg(modelMatrix, headingDeg, 0f, 1f, 0f)
        drawMesh(torsoMesh, isShadowPass, false)

        // Head
        Mat4.identity(modelMatrix)
        Mat4.translate(modelMatrix, x, y + 1.62f, z)
        Mat4.rotateDeg(modelMatrix, headingDeg, 0f, 1f, 0f)
        drawMesh(headMesh, isShadowPass, false)

        // Left & Right Legs
        for (side in intArrayOf(-1, 1)) {
            Mat4.identity(modelMatrix)
            Mat4.translate(modelMatrix, x, y + 0.65f, z)
            Mat4.rotateDeg(modelMatrix, headingDeg, 0f, 1f, 0f)
            Mat4.translate(modelMatrix, side * 0.16f, 0f, 0f)
            Mat4.rotateDeg(modelMatrix, side * swing, 1f, 0f, 0f)
            Mat4.translate(modelMatrix, 0f, -0.32f, 0f)
            drawMesh(limbMesh, isShadowPass, false)
        }

        // Left & Right Arms
        for (side in intArrayOf(-1, 1)) {
            Mat4.identity(modelMatrix)
            Mat4.translate(modelMatrix, x, y + 1.32f, z)
            Mat4.rotateDeg(modelMatrix, headingDeg, 0f, 1f, 0f)
            Mat4.translate(modelMatrix, side * 0.38f, 0f, 0f)
            Mat4.rotateDeg(modelMatrix, -side * swing * 0.8f, 1f, 0f, 0f)
            Mat4.translate(modelMatrix, 0f, -0.26f, 0f)
            drawMesh(limbMesh, isShadowPass, false)
        }
    }

    private fun drawMesh(
        mesh: GpuMesh,
        isShadowPass: Boolean,
        useTint: Boolean,
        tintRgb: FloatArray? = null
    ) {
        if (isShadowPass) {
            Mat4.multiply(lightMvp, lightVp, modelMatrix)
            GLES30.glUniformMatrix4fv(shadowShader.uniformLocation("uLightMvp"), 1, false, lightMvp, 0)
        } else {
            Mat4.multiply(mvpMatrix, vpMatrix, modelMatrix)
            Mat4.multiply(lightMvp, lightVp, modelMatrix)
            GLES30.glUniformMatrix4fv(worldShader.uniformLocation("uMvp"), 1, false, mvpMatrix, 0)
            GLES30.glUniformMatrix4fv(worldShader.uniformLocation("uModel"), 1, false, modelMatrix, 0)
            GLES30.glUniformMatrix4fv(worldShader.uniformLocation("uLightMvp"), 1, false, lightMvp, 0)
            if (useTint && tintRgb != null) {
                GLES30.glUniform1f(worldShader.uniformLocation("uUseTint"), 1f)
                GLES30.glUniform3f(worldShader.uniformLocation("uTintColor"), tintRgb[0], tintRgb[1], tintRgb[2])
            } else {
                GLES30.glUniform1f(worldShader.uniformLocation("uUseTint"), 0f)
            }
        }
        mesh.draw()
    }

    private fun inRange(x: Float, z: Float, drawDist: Float): Boolean {
        return hypot(x - physics.camX, z - physics.camZ) <= drawDist + 16f
    }

    private fun ensureRenderTargets() {
        val settings = physics.graphicsSettings
        val targetW = (surfaceW * settings.resolutionScale).toInt().coerceIn(320, surfaceW)
        val targetH = (surfaceH * settings.resolutionScale).toInt().coerceIn(240, surfaceH)

        if (targetW != fboWidth || targetH != fboHeight || sceneFbo == 0) {
            destroySceneFbo()
            fboWidth = targetW
            fboHeight = targetH

            val fbos = IntArray(1)
            val texs = IntArray(1)
            val rbos = IntArray(1)
            GLES30.glGenFramebuffers(1, fbos, 0)
            GLES30.glGenTextures(1, texs, 0)
            GLES30.glGenRenderbuffers(1, rbos, 0)
            sceneFbo = fbos[0]
            sceneColorTex = texs[0]
            sceneDepthRbo = rbos[0]

            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneColorTex)
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGB16F, fboWidth, fboHeight, 0, GLES30.GL_RGB, GLES30.GL_HALF_FLOAT, null)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

            GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, sceneDepthRbo)
            GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT24, fboWidth, fboHeight)

            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, sceneFbo)
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, sceneColorTex, 0)
            GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, sceneDepthRbo)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        }

        val desiredShadowSize = when (settings.shadowQuality) {
            2 -> 1024
            1 -> 512
            else -> 0
        }
        if (desiredShadowSize != shadowSize) {
            destroyShadowFbo()
            shadowSize = desiredShadowSize
            if (shadowSize > 0) {
                val fbos = IntArray(1)
                val texs = IntArray(1)
                GLES30.glGenFramebuffers(1, fbos, 0)
                GLES30.glGenTextures(1, texs, 0)
                shadowFbo = fbos[0]
                shadowTex = texs[0]

                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
                GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, shadowSize, shadowSize, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
                GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shadowTex, 0)
                GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
                GLES30.glReadBuffer(GLES30.GL_NONE)
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            }
        }
    }

    private fun createFullscreenQuad() {
        val data = floatArrayOf(
            -1f, -1f, 0f, 0f,
             1f, -1f, 1f, 0f,
             1f,  1f, 1f, 1f,
            -1f, -1f, 0f, 0f,
             1f,  1f, 1f, 1f,
            -1f,  1f, 0f, 1f
        )
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        quadVao = vaos[0]
        quadVbo = vbos[0]

        val buf = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(data)
            position(0)
        }
        GLES30.glBindVertexArray(quadVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, buf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, 8)
        GLES30.glBindVertexArray(0)
    }

    private fun destroySceneFbo() {
        if (sceneFbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(sceneFbo), 0)
        if (sceneColorTex != 0) GLES30.glDeleteTextures(1, intArrayOf(sceneColorTex), 0)
        if (sceneDepthRbo != 0) GLES30.glDeleteRenderbuffers(1, intArrayOf(sceneDepthRbo), 0)
        sceneFbo = 0; sceneColorTex = 0; sceneDepthRbo = 0
    }

    private fun destroyShadowFbo() {
        if (shadowFbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(shadowFbo), 0)
        if (shadowTex != 0) GLES30.glDeleteTextures(1, intArrayOf(shadowTex), 0)
        shadowFbo = 0; shadowTex = 0
    }
}
