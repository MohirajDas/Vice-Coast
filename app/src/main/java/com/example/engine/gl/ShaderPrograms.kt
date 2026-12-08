package com.example.engine.gl

import android.opengl.GLES30
import android.util.Log

class ShaderProgram(vertexSrc: String, fragmentSrc: String) {
    val programId: Int

    init {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        programId = GLES30.glCreateProgram()
        GLES30.glAttachShader(programId, vs)
        GLES30.glAttachShader(programId, fs)
        GLES30.glLinkProgram(programId)
        val status = IntArray(1)
        GLES30.glGetProgramiv(programId, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(programId)
            Log.e("ShaderProgram", "Link failed: $log")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
    }

    fun use() {
        GLES30.glUseProgram(programId)
    }

    fun uniformLocation(name: String): Int = GLES30.glGetUniformLocation(programId, name)

    fun destroy() {
        GLES30.glDeleteProgram(programId)
    }

    private fun compileShader(type: Int, src: String): Int {
        val id = GLES30.glCreateShader(type)
        GLES30.glShaderSource(id, src)
        GLES30.glCompileShader(id)
        val status = IntArray(1)
        GLES30.glGetShaderiv(id, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("ShaderProgram", "Compile failed: ${GLES30.glGetShaderInfoLog(id)}")
        }
        return id
    }
}

object Shaders {
    const val SHADOW_VERTEX = """#version 300 es
layout(location = 0) in vec3 aPos;
uniform mat4 uLightMvp;
void main() {
    gl_Position = uLightMvp * vec4(aPos, 1.0);
}
"""

    const val SHADOW_FRAGMENT = """#version 300 es
precision mediump float;
void main() {
}
"""

    const val WORLD_VERTEX = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec3 aColor;
layout(location = 4) in float aMaterial;

uniform mat4 uMvp;
uniform mat4 uModel;
uniform mat4 uLightMvp;
uniform float uTime;

out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vUv;
out vec3 vColor;
out float vMaterial;
out vec4 vShadowCoord;

void main() {
    vec3 pos = aPos;
    if (aMaterial > 3.5) {
        // Ocean wave displacement
        pos.y += sin(pos.x * 0.14 + uTime * 1.9) * 0.16 + cos(pos.z * 0.17 + uTime * 1.5) * 0.14;
    }
    vec4 worldPos = uModel * vec4(pos, 1.0);
    vWorldPos = worldPos.xyz;
    vNormal = normalize(mat3(uModel) * aNormal);
    vUv = aUv;
    vColor = aColor;
    vMaterial = aMaterial;
    vShadowCoord = uLightMvp * worldPos;
    gl_Position = uMvp * vec4(pos, 1.0);
}
"""

    const val WORLD_FRAGMENT = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vUv;
in vec3 vColor;
in float vMaterial;
in vec4 vShadowCoord;

uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uSkyHorizon;
uniform vec3 uSkyZenith;
uniform vec3 uTintColor;
uniform float uUseTint;
uniform float uTime;
uniform float uDrawDistance;
uniform int uShadowQuality;
uniform sampler2D uShadowMap;

out vec4 fragColor;

float computeShadow(vec4 shadowCoord, vec3 normal) {
    if (uShadowQuality == 0) return 1.0;
    vec3 proj = shadowCoord.xyz / shadowCoord.w;
    proj = proj * 0.5 + 0.5;
    if (proj.z > 1.0 || proj.x < 0.0 || proj.x > 1.0 || proj.y < 0.0 || proj.y > 1.0) {
        return 1.0;
    }
    float bias = max(0.0028 * (1.0 - dot(normal, uSunDir)), 0.0012);
    float texel = (uShadowQuality >= 2) ? (1.0 / 1024.0) : (1.0 / 512.0);
    float shadow = 0.0;
    for (int x = -1; x <= 1; x += 2) {
        for (int y = -1; y <= 1; y += 2) {
            float d = texture(uShadowMap, proj.xy + vec2(float(x), float(y)) * texel).r;
            shadow += (proj.z - bias > d) ? 0.38 : 1.0;
        }
    }
    return shadow * 0.25;
}

void main() {
    vec3 baseCol = mix(vColor, uTintColor, uUseTint);
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    // Emissive Neon Material
    if (vMaterial > 0.5 && vMaterial < 1.5) {
        vec3 glow = baseCol * 1.65;
        float dist = length(uCamPos - vWorldPos);
        float fog = clamp((dist - uDrawDistance * 0.55) / (uDrawDistance * 0.55), 0.0, 0.85);
        vec3 finalCol = mix(glow, uSkyHorizon, fog);
        fragColor = vec4(finalCol, 1.0);
        return;
    }

    float diff = max(dot(N, L), 0.0);
    vec3 H = normalize(L + V);
    float specPower = 32.0;
    float specStrength = 0.35;

    // Glass skyscraper procedural lit windows & reflections
    if (vMaterial > 1.5 && vMaterial < 2.5) {
        if (abs(N.y) < 0.4) {
            float wx = fract(vWorldPos.x * 0.45 + vWorldPos.z * 0.45);
            float wy = fract(vWorldPos.y * 0.28);
            float isWindow = step(0.18, wx) * step(wx, 0.82) * step(0.22, wy) * step(wy, 0.78);
            float litSeed = fract(sin(floor(vWorldPos.x * 0.45 + vWorldPos.z * 0.45) * 12.9898 + floor(vWorldPos.y * 0.28) * 78.233) * 43758.5453);
            vec3 winLit = mix(vec3(0.05, 0.09, 0.16), vec3(1.0, 0.78, 0.45), step(0.48, litSeed));
            float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.0);
            vec3 skyRefl = mix(uSkyHorizon, uSkyZenith, 0.45);
            baseCol = mix(baseCol, mix(winLit, skyRefl, fresnel * 0.65), isWindow);
            specPower = 64.0;
            specStrength = 0.85;
        }
    }

    // Wet Asphalt Road Material with procedural center stripes
    if (vMaterial > 2.5 && vMaterial < 3.5) {
        specPower = 48.0;
        specStrength = 0.52;
        float dash = step(0.45, fract(vWorldPos.z * 0.12)) * step(abs(vUv.x - 0.5), 0.035);
        float dashH = step(0.45, fract(vWorldPos.x * 0.12)) * step(abs(vUv.y - 0.5), 0.035);
        float stripe = max(dash, dashH);
        baseCol = mix(baseCol, vec3(0.95, 0.78, 0.25), stripe * 0.85);
    }

    // Animated Ocean Water Material
    if (vMaterial > 3.5) {
        float waveNx = sin(vWorldPos.x * 0.28 + uTime * 2.1) * 0.14;
        float waveNz = cos(vWorldPos.z * 0.31 + uTime * 1.7) * 0.14;
        N = normalize(vec3(waveNx, 1.0, waveNz));
        H = normalize(L + V);
        float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.2);
        vec3 deepWater = vec3(0.03, 0.14, 0.28);
        baseCol = mix(deepWater, uSkyHorizon * 0.9, fresnel * 0.8);
        specPower = 96.0;
        specStrength = 1.45;
    }

    float shadow = (vMaterial > 3.5) ? 1.0 : computeShadow(vShadowCoord, N);
    float spec = pow(max(dot(N, H), 0.0), specPower) * specStrength;
    float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * 0.24;

    vec3 ambient = baseCol * mix(vec3(0.28, 0.24, 0.38), uSkyHorizon, 0.35);
    vec3 direct = (baseCol * diff * uSunColor + uSunColor * spec) * shadow;
    vec3 rimCol = uSkyHorizon * rim;

    vec3 color = ambient + direct + rimCol;

    float dist = length(uCamPos - vWorldPos);
    float fogFactor = clamp((dist - uDrawDistance * 0.42) / (uDrawDistance * 0.62), 0.0, 1.0);
    float skyGrad = clamp((vWorldPos.y + 4.0) * 0.02, 0.0, 1.0);
    vec3 fogColor = mix(uSkyHorizon, uSkyZenith, skyGrad * 0.5);
    color = mix(color, fogColor, fogFactor);

    fragColor = vec4(color, 1.0);
}
"""

    const val POST_VERTEX = """#version 300 es
layout(location = 0) in vec2 aPos;
layout(location = 1) in vec2 aUv;
out vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

    const val POST_FRAGMENT = """#version 300 es
precision mediump float;
in vec2 vUv;
uniform sampler2D uSceneTex;
out vec4 fragColor;

vec3 acesToneMap(vec3 x) {
    float a = 2.51;
    float b = 0.03;
    float c = 2.43;
    float d = 0.59;
    float e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
}

void main() {
    vec3 col = texture(uSceneTex, vUv).rgb;
    // ACES Filmic Tone Mapping + subtle sunset vignette
    col = acesToneMap(col * 1.08);
    vec2 centered = vUv - 0.5;
    float vignette = 1.0 - dot(centered, centered) * 0.32;
    col *= vignette;
    fragColor = vec4(col, 1.0);
}
"""
}
