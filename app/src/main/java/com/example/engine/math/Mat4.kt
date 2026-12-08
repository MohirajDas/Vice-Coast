package com.example.engine.math

import android.opengl.Matrix
import kotlin.math.sqrt

object Mat4 {
    fun identity(m: FloatArray) {
        Matrix.setIdentityM(m, 0)
    }

    fun perspective(m: FloatArray, fovYDeg: Float, aspect: Float, near: Float, far: Float) {
        Matrix.perspectiveM(m, 0, fovYDeg, aspect, near, far)
    }

    fun ortho(
        m: FloatArray,
        left: Float,
        right: Float,
        bottom: Float,
        top: Float,
        near: Float,
        far: Float
    ) {
        Matrix.orthoM(m, 0, left, right, bottom, top, near, far)
    }

    fun lookAt(
        m: FloatArray,
        eyeX: Float, eyeY: Float, eyeZ: Float,
        centerX: Float, centerY: Float, centerZ: Float,
        upX: Float = 0f, upY: Float = 1f, upZ: Float = 0f
    ) {
        Matrix.setLookAtM(m, 0, eyeX, eyeY, eyeZ, centerX, centerY, centerZ, upX, upY, upZ)
    }

    fun multiply(out: FloatArray, lhs: FloatArray, rhs: FloatArray) {
        Matrix.multiplyMM(out, 0, lhs, 0, rhs, 0)
    }

    fun translate(m: FloatArray, x: Float, y: Float, z: Float) {
        Matrix.translateM(m, 0, x, y, z)
    }

    fun rotateDeg(m: FloatArray, angleDeg: Float, x: Float, y: Float, z: Float) {
        Matrix.rotateM(m, 0, angleDeg, x, y, z)
    }

    fun scale(m: FloatArray, x: Float, y: Float, z: Float) {
        Matrix.scaleM(m, 0, x, y, z)
    }
}

fun parseHexColorRgb(hex: String, out: FloatArray) {
    val clean = hex.trim().removePrefix("#")
    if (clean.length == 6) {
        val rgb = clean.toIntOrNull(16)
        if (rgb != null) {
            out[0] = ((rgb shr 16) and 0xFF) / 255f
            out[1] = ((rgb shr 8) and 0xFF) / 255f
            out[2] = (rgb and 0xFF) / 255f
            return
        }
    }
    out[0] = 0f
    out[1] = 0.9f
    out[2] = 1f
}

fun normalize3(v: FloatArray) {
    val len = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
    if (len > 1e-6f) {
        v[0] /= len
        v[1] /= len
        v[2] /= len
    }
}
