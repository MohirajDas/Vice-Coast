package com.example.engine.gl

import android.opengl.GLES30
import com.example.data.model.VehicleType
import com.example.engine.world.BuildingStyle
import com.example.engine.world.CityWorld
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class GpuMesh(vertices: FloatArray, indices: IntArray) {
    val vao: Int
    private val vbo: Int
    private val ibo: Int
    val indexCount: Int = indices.size

    init {
        val vaos = IntArray(1)
        val bufs = IntArray(2)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(2, bufs, 0)
        vao = vaos[0]
        vbo = bufs[0]
        ibo = bufs[1]

        val vBuf: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(vertices)
                position(0)
            }
        val iBuf: IntBuffer = ByteBuffer.allocateDirect(indices.size * 4)
            .order(ByteOrder.nativeOrder()).asIntBuffer().apply {
                put(indices)
                position(0)
            }

        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.size * 4, vBuf, GLES30.GL_STATIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 4, iBuf, GLES30.GL_STATIC_DRAW)

        val stride = 12 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 3, GLES30.GL_FLOAT, false, stride, 8 * 4)
        GLES30.glEnableVertexAttribArray(4)
        GLES30.glVertexAttribPointer(4, 1, GLES30.GL_FLOAT, false, stride, 11 * 4)

        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
    }

    fun destroy() {
        GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        GLES30.glDeleteBuffers(2, intArrayOf(vbo, ibo), 0)
    }
}

class MeshAccumulator {
    private val verts = ArrayList<Float>(4096)
    private val inds = ArrayList<Int>(4096)

    fun addQuad(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float,
        mat: Float = 0f,
        uScale: Float = 1f,
        vScale: Float = 1f
    ) {
        val base = verts.size / 12
        pushVertex(x0, y0, z0, nx, ny, nz, 0f, 0f, r, g, b, mat)
        pushVertex(x1, y1, z1, nx, ny, nz, uScale, 0f, r, g, b, mat)
        pushVertex(x2, y2, z2, nx, ny, nz, uScale, vScale, r, g, b, mat)
        pushVertex(x3, y3, z3, nx, ny, nz, 0f, vScale, r, g, b, mat)
        inds.add(base); inds.add(base + 1); inds.add(base + 2)
        inds.add(base); inds.add(base + 2); inds.add(base + 3)
    }

    fun addBox(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        mat: Float = 0f
    ) {
        val hx = sx * 0.5f
        val hy = sy * 0.5f
        val hz = sz * 0.5f
        val x0 = cx - hx; val x1 = cx + hx
        val y0 = cy - hy; val y1 = cy + hy
        val z0 = cz - hz; val z1 = cz + hz

        // Top (+Y)
        addQuad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0f, 1f, 0f, r, g, b, mat)
        // Bottom (-Y)
        addQuad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0f, -1f, 0f, r * 0.7f, g * 0.7f, b * 0.7f, mat)
        // Front (+Z)
        addQuad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f, r * 0.95f, g * 0.95f, b * 0.95f, mat)
        // Back (-Z)
        addQuad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f, r * 0.9f, g * 0.9f, b * 0.9f, mat)
        // Right (+X)
        addQuad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f, r * 0.88f, g * 0.88f, b * 0.88f, mat)
        // Left (-X)
        addQuad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f, r * 0.88f, g * 0.88f, b * 0.88f, mat)
    }

    fun addCylinder(
        cx: Float, cy: Float, cz: Float,
        radius: Float, height: Float,
        segments: Int,
        r: Float, g: Float, b: Float,
        mat: Float = 0f,
        axisX: Boolean = false
    ) {
        val h2 = height * 0.5f
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * (PI * 2f).toFloat()
            val a1 = ((i + 1).toFloat() / segments) * (PI * 2f).toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val nx = cos((a0 + a1) * 0.5f)
            val nz = sin((a0 + a1) * 0.5f)

            if (axisX) {
                addQuad(
                    cx - h2, cy + c0 * radius, cz + s0 * radius,
                    cx + h2, cy + c0 * radius, cz + s0 * radius,
                    cx + h2, cy + c1 * radius, cz + s1 * radius,
                    cx - h2, cy + c1 * radius, cz + s1 * radius,
                    0f, nx, nz, r, g, b, mat
                )
            } else {
                addQuad(
                    cx + c0 * radius, cy - h2, cz + s0 * radius,
                    cx + c1 * radius, cy - h2, cz + s1 * radius,
                    cx + c1 * radius, cy + h2, cz + s1 * radius,
                    cx + c0 * radius, cy + h2, cz + s0 * radius,
                    nx, 0f, nz, r, g, b, mat
                )
            }
        }
    }

    fun addWedgeRamp(
        cx: Float, cz: Float,
        width: Float, length: Float, height: Float,
        dirX: Float, dirZ: Float,
        r: Float, g: Float, b: Float
    ) {
        val rx = -dirZ
        val rz = dirX
        val hw = width * 0.5f
        val hl = length * 0.5f

        val bx0 = cx - dirX * hl - rx * hw; val bz0 = cz - dirZ * hl - rz * hw
        val bx1 = cx - dirX * hl + rx * hw; val bz1 = cz - dirZ * hl + rz * hw
        val tx0 = cx + dirX * hl - rx * hw; val tz0 = cz + dirZ * hl - rz * hw
        val tx1 = cx + dirX * hl + rx * hw; val tz1 = cz + dirZ * hl + rz * hw

        // Slope face
        val slopeLen = kotlin.math.sqrt(length * length + height * height)
        val ny = length / slopeLen
        val nHoriz = -height / slopeLen
        addQuad(
            bx0, 0f, bz0,
            bx1, 0f, bz1,
            tx1, height, tz1,
            tx0, height, tz0,
            dirX * nHoriz, ny, dirZ * nHoriz,
            r, g, b, 0f
        )
        // Neon lip stripe at launch edge
        addBox(cx + dirX * (hl - 0.35f), height - 0.1f, cz + dirZ * (hl - 0.35f),
            if (abs(dirX) > 0.5f) 0.5f else width, 0.25f, if (abs(dirZ) > 0.5f) 0.5f else width,
            1f, 0.18f, 0.55f, mat = 1f)
        // Back vertical face
        addQuad(
            tx0, 0f, tz0,
            tx1, 0f, tz1,
            tx1, height, tz1,
            tx0, height, tz0,
            dirX, 0f, dirZ,
            r * 0.7f, g * 0.7f, b * 0.7f, 0f
        )
    }

    private fun abs(v: Float) = if (v < 0f) -v else v

    private fun pushVertex(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float,
        r: Float, g: Float, b: Float,
        mat: Float
    ) {
        verts.add(x); verts.add(y); verts.add(z)
        verts.add(nx); verts.add(ny); verts.add(nz)
        verts.add(u); verts.add(v)
        verts.add(r); verts.add(g); verts.add(b)
        verts.add(mat)
    }

    fun build(): GpuMesh = GpuMesh(verts.toFloatArray(), inds.toIntArray())
}

object WorldMeshFactory {

    fun buildStaticCityMesh(): GpuMesh {
        val acc = MeshAccumulator()
        val ext = CityWorld.WORLD_HALF_EXTENT

        // Main island ground slab
        acc.addBox(0f, -0.5f, 0f, ext * 2f, 1.0f, ext * 2f, 0.20f, 0.22f, 0.28f, mat = 0f)

        // Beachfront sand strip along East coast (Ocean Drive)
        acc.addQuad(
            174f, 0.03f, ext,
            ext, 0.03f, ext,
            ext, 0.03f, -ext,
            174f, 0.03f, -ext,
            0f, 1f, 0f,
            0.84f, 0.72f, 0.56f, mat = 0f
        )

        // Seawall perimeter curb
        acc.addBox(0f, 0.45f, -ext + 0.5f, ext * 2f, 0.9f, 1.2f, 0.42f, 0.42f, 0.48f)
        acc.addBox(0f, 0.45f, ext - 0.5f, ext * 2f, 0.9f, 1.2f, 0.42f, 0.42f, 0.48f)
        acc.addBox(-ext + 0.5f, 0.45f, 0f, 1.2f, 0.9f, ext * 2f, 0.42f, 0.42f, 0.48f)
        acc.addBox(ext - 0.5f, 0.45f, 0f, 1.2f, 0.9f, ext * 2f, 0.42f, 0.42f, 0.48f)

        // Avenue roads (dark wet asphalt material = 3f)
        for (coord in CityWorld.AVENUE_COORDS) {
            // North-South Avenue
            acc.addQuad(
                coord - 8f, 0.04f, ext - 4f,
                coord + 8f, 0.04f, ext - 4f,
                coord + 8f, 0.04f, -ext + 4f,
                coord - 8f, 0.04f, -ext + 4f,
                0f, 1f, 0f,
                0.11f, 0.12f, 0.16f, mat = 3f, uScale = 1f, vScale = 1f
            )
            // East-West Avenue
            acc.addQuad(
                -ext + 4f, 0.045f, coord + 8f,
                ext - 4f, 0.045f, coord + 8f,
                ext - 4f, 0.045f, coord - 8f,
                -ext + 4f, 0.045f, coord - 8f,
                0f, 1f, 0f,
                0.11f, 0.12f, 0.16f, mat = 3f, uScale = 1f, vScale = 1f
            )
        }

        // Sunset Hills gentle terrain mound visual
        val hillSteps = 8
        for (ix in 0 until hillSteps) {
            for (iz in 0 until hillSteps) {
                val x0 = -205f + ix * 12f
                val x1 = x0 + 12f
                val z0 = -170f + iz * 20f
                val z1 = z0 + 20f
                if (!CityWorld.isOnRoad((x0 + x1) * 0.5f, (z0 + z1) * 0.5f)) {
                    val h = CityWorld.getTerrainHeight((x0 + x1) * 0.5f, (z0 + z1) * 0.5f)
                    if (h > 0.15f) {
                        acc.addBox((x0 + x1) * 0.5f, h * 0.5f, (z0 + z1) * 0.5f, 11.8f, h, 19.8f, 0.24f, 0.42f, 0.28f)
                    }
                }
            }
        }

        // Buildings
        for (b in CityWorld.buildings) {
            val mat = if (b.style == BuildingStyle.GLASS_TOWER) 2f else 0f
            acc.addBox(b.x, b.height * 0.5f, b.z, b.width, b.height, b.depth, b.baseColor[0], b.baseColor[1], b.baseColor[2], mat)
            // Rooftop parapet / neon crown trim
            acc.addBox(
                b.x, b.height + 0.35f, b.z,
                b.width + 0.4f, 0.65f, b.depth + 0.4f,
                b.neonColor[0], b.neonColor[1], b.neonColor[2], mat = 1f
            )
            // Art Deco vertical neon strip on Ocean Drive hotels
            if (b.style == BuildingStyle.ART_DECO_HOTEL) {
                acc.addBox(
                    b.x + b.width * 0.5f + 0.15f, b.height * 0.55f, b.z,
                    0.35f, b.height * 0.72f, 1.2f,
                    b.neonColor[0], b.neonColor[1], b.neonColor[2], mat = 1f
                )
            }
        }

        // Stunt Ramps
        for (r in CityWorld.ramps) {
            acc.addWedgeRamp(r.x, r.z, r.width, r.length, r.height, r.dirX, r.dirZ, 0.26f, 0.28f, 0.36f)
        }

        // Palm Trees
        for (palm in CityWorld.palms) {
            acc.addCylinder(palm.x, palm.height * 0.5f, palm.z, 0.35f, palm.height, 6, 0.45f, 0.30f, 0.20f)
            // Stylized palm fronds canopy
            for (f in 0 until 5) {
                val angle = (palm.rotationDeg + f * 72f) * (PI.toFloat() / 180f)
                val fx = palm.x + cos(angle) * 2.1f
                val fz = palm.z + sin(angle) * 2.1f
                acc.addBox(fx, palm.height + 0.25f, fz, 3.6f, 0.22f, 1.1f, 0.14f, 0.58f, 0.30f)
            }
        }

        return acc.build()
    }

    fun buildOceanMesh(): GpuMesh {
        val acc = MeshAccumulator()
        val grid = 16
        val minCoord = -460f
        val maxCoord = 460f
        val step = (maxCoord - minCoord) / grid
        for (ix in 0 until grid) {
            for (iz in 0 until grid) {
                val x0 = minCoord + ix * step
                val x1 = x0 + step
                val z0 = minCoord + iz * step
                val z1 = z0 + step
                acc.addQuad(
                    x0, -0.75f, z1,
                    x1, -0.75f, z1,
                    x1, -0.75f, z0,
                    x0, -0.75f, z0,
                    0f, 1f, 0f,
                    0.04f, 0.22f, 0.42f, mat = 4f
                )
            }
        }
        return acc.build()
    }

    fun buildVehicleBodyMesh(type: VehicleType): GpuMesh {
        val acc = MeshAccumulator()
        // Chassis main lower body (tinted by uTintColor when uUseTint=1, so base color white)
        when (type) {
            VehicleType.VICE_GT -> {
                acc.addBox(0f, 0.58f, 0f, 2.0f, 0.52f, 4.4f, 1f, 1f, 1f)
                // Cabin greenhouse (dark tinted glass)
                acc.addBox(0f, 1.02f, -0.1f, 1.65f, 0.46f, 2.1f, 0.08f, 0.12f, 0.18f)
                // Rear wing
                acc.addBox(0f, 1.05f, 2.05f, 1.95f, 0.10f, 0.45f, 0.14f, 0.14f, 0.18f)
            }
            VehicleType.COAST_MUSCLE -> {
                acc.addBox(0f, 0.62f, 0f, 2.12f, 0.62f, 4.6f, 1f, 1f, 1f)
                acc.addBox(0f, 1.12f, 0.1f, 1.72f, 0.48f, 2.0f, 0.08f, 0.10f, 0.15f)
                // Supercharger hood intake
                acc.addBox(0f, 1.02f, -1.25f, 0.62f, 0.24f, 0.85f, 0.72f, 0.75f, 0.80f)
            }
            VehicleType.NEON_INTERCEPTOR -> {
                acc.addBox(0f, 0.62f, 0f, 2.06f, 0.60f, 4.65f, 1f, 1f, 1f)
                acc.addBox(0f, 1.12f, 0.05f, 1.70f, 0.50f, 2.15f, 0.92f, 0.95f, 1.0f)
                // Push bumper
                acc.addBox(0f, 0.52f, -2.38f, 1.8f, 0.38f, 0.25f, 0.14f, 0.16f, 0.20f)
            }
            VehicleType.APEX_HYPER -> {
                acc.addBox(0f, 0.50f, 0f, 2.14f, 0.42f, 4.55f, 1f, 1f, 1f)
                acc.addBox(0f, 0.92f, -0.15f, 1.50f, 0.44f, 2.0f, 0.06f, 0.09f, 0.14f)
                // Front splitter & large GT wing
                acc.addBox(0f, 0.28f, -2.30f, 2.16f, 0.10f, 0.45f, 0.12f, 0.12f, 0.16f)
                acc.addBox(0f, 1.18f, 2.10f, 2.15f, 0.10f, 0.55f, 0.12f, 0.12f, 0.16f)
            }
        }
        return acc.build()
    }

    fun buildVehicleLightsMesh(isPolice: Boolean): GpuMesh {
        val acc = MeshAccumulator()
        // Headlights (front -Z)
        acc.addBox(-0.68f, 0.58f, -2.23f, 0.42f, 0.16f, 0.08f, 0.95f, 0.98f, 1f, mat = 1f)
        acc.addBox(0.68f, 0.58f, -2.23f, 0.42f, 0.16f, 0.08f, 0.95f, 0.98f, 1f, mat = 1f)
        // Taillight neon bar (rear +Z)
        acc.addBox(0f, 0.64f, 2.24f, 1.72f, 0.14f, 0.08f, 1f, 0.12f, 0.24f, mat = 1f)
        // Underglow strip
        acc.addBox(0f, 0.22f, 0f, 1.7f, 0.04f, 3.3f, 0.0f, 0.90f, 1.0f, mat = 1f)
        if (isPolice) {
            acc.addBox(-0.42f, 1.44f, 0.05f, 0.72f, 0.16f, 0.32f, 1f, 0.12f, 0.22f, mat = 1f)
            acc.addBox(0.42f, 1.44f, 0.05f, 0.72f, 0.16f, 0.32f, 0.10f, 0.55f, 1f, mat = 1f)
        }
        return acc.build()
    }

    fun buildWheelMesh(): GpuMesh {
        val acc = MeshAccumulator()
        // Tire
        acc.addCylinder(0f, 0f, 0f, 0.38f, 0.28f, 12, 0.10f, 0.10f, 0.12f, axisX = true)
        // Glowing alloy rim hub
        acc.addCylinder(0f, 0f, 0f, 0.22f, 0.30f, 8, 0.75f, 0.80f, 0.90f, axisX = true)
        return acc.build()
    }

    fun buildHumanoidPartMesh(sx: Float, sy: Float, sz: Float, r: Float, g: Float, b: Float): GpuMesh {
        val acc = MeshAccumulator()
        acc.addBox(0f, 0f, 0f, sx, sy, sz, r, g, b)
        return acc.build()
    }

    fun buildUnitBoxMesh(r: Float, g: Float, b: Float, mat: Float = 0f): GpuMesh {
        val acc = MeshAccumulator()
        acc.addBox(0f, 0f, 0f, 1f, 1f, 1f, r, g, b, mat)
        return acc.build()
    }

    fun buildStuntRingMesh(): GpuMesh {
        val acc = MeshAccumulator()
        val segs = 12
        val radius = 3.2f
        for (i in 0 until segs) {
            val a = (i.toFloat() / segs) * (PI * 2f).toFloat()
            acc.addBox(cos(a) * radius, sin(a) * radius, 0f, 0.55f, 0.55f, 0.55f, 1f, 0.78f, 0.12f, mat = 1f)
        }
        return acc.build()
    }
}
