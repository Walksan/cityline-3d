#pragma once

#include <GLES3/gl3.h>
#include <android/log.h>

namespace cityline {

/**
 * Multi-pass OpenGL ES 3.0 GLSL Shaders:
 * 1. Atmospheric Sky Dome (gradient, sun halo, storm clouds, twinkling night blackout stars)
 * 2. Lit 3D PBR-inspired World Shader (hemisphere ambient, directional sunlight, Blinn-Phong + Fresnel,
 *    procedural skyscraper windows, procedural city avenue with zebra crossings, wet-rain reflections,
 *    streetlight pools, under-craft repulsor glow, and dynamic twin headlight cones!)
 * 3. Separable 9-tap Gaussian Bloom Blur shader
 * 4. ACES Filmic Tone-Mapping + HDR Bloom Composite + Speed Chromatic-Aberration & Vignette shader!
 */
namespace shaders {

constexpr const char* kQuadVert = R"(#version 300 es
layout(location = 0) in vec2 aPos;
out vec2 vUv;
void main() {
    vUv = aPos * 0.5 + 0.5;
    gl_Position = vec4(aPos, 0.999, 1.0);
}
)";

constexpr const char* kSkyFrag = R"(#version 300 es
precision highp float;
in vec2 vUv;
uniform vec3 uSkyTop;
uniform vec3 uSkyMid;
uniform vec3 uSkyHorizon;
uniform vec3 uSunColor;
uniform vec2 uSunPos;
uniform float uAspect;
uniform float uRain;
uniform float uBlackout;
uniform float uTime;
out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float valueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

void main() {
    float y = clamp((vUv.y - 0.30) / 0.70, 0.0, 1.0);
    vec3 sky = mix(uSkyHorizon, uSkyMid, smoothstep(0.0, 0.44, y));
    sky = mix(sky, uSkyTop, smoothstep(0.40, 1.0, y));

    // Soft drifting atmospheric clouds via 2-octave value noise
    if (vUv.y > 0.38) {
        vec2 cUv = vec2(vUv.x * 3.4 + uTime * 0.018, vUv.y * 5.2);
        float n = valueNoise(cUv) * 0.65 + valueNoise(cUv * 2.1 + 4.3) * 0.35;
        float cloudMask = smoothstep(0.56, 0.80, n) * smoothstep(0.38, 0.56, vUv.y) * smoothstep(0.98, 0.72, vUv.y);
        vec3 cloudCol = mix(vec3(1.0, 0.97, 0.92), vec3(0.36, 0.42, 0.52), max(uRain, uBlackout));
        sky = mix(sky, cloudCol, cloudMask * (0.28 + uRain * 0.22));
    }

    vec3 stormTint = vec3(0.14, 0.19, 0.26);
    vec3 nightTint = vec3(0.03, 0.05, 0.11);
    sky = mix(sky, mix(sky * 0.42, stormTint, 0.58), uRain * 0.80);
    sky = mix(sky, mix(nightTint, sky * 0.18, 0.32), uBlackout * 0.90);

    // Glowing Sun / Moon disk + bloom-triggering core
    vec2 d = vUv - uSunPos;
    d.x *= uAspect;
    float dist = length(d);
    float halo = exp(-dist * 4.8) * (0.62 - uRain * 0.38);
    float disk = smoothstep(0.092, 0.072, dist) * (1.0 - uRain * 0.68);
    vec3 sunTint = mix(uSunColor, vec3(0.86, 0.93, 1.0), uBlackout);
    sky += sunTint * halo * 0.72;
    sky = mix(sky, sunTint * 1.15, disk);

    // Crisp twinkling stars during Night Blackout
    if (uBlackout > 0.08 && vUv.y > 0.44) {
        vec2 grid = floor(vUv * vec2(100.0, 150.0));
        float rnd = hash21(grid);
        if (rnd > 0.984) {
            float twinkle = 0.55 + 0.45 * sin(uTime * 3.8 + rnd * 95.0);
            sky += vec3(0.95, 0.98, 1.0) * uBlackout * twinkle * smoothstep(0.44, 0.74, vUv.y);
        }
    }

    fragColor = vec4(sky, 1.0);
}
)";

constexpr const char* kWorldVert = R"(#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec3 aColor;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec3 vWorldPos;
out vec3 vNormal;
out vec3 vVertColor;

void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vNormal = normalize(mat3(uModel) * aNormal);
    vVertColor = aColor;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
)";

constexpr const char* kWorldFrag = R"(#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vNormal;
in vec3 vVertColor;

uniform vec4 uTintColor;
uniform int uMatType; // 0=lit matte, 1=skyscraper windows, 2=city avenue, 3=emissive, 4=metallic craft/coins
uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uRoadScroll;
uniform float uRain;
uniform float uBlackout;
uniform vec3 uPlayerPos;
uniform vec3 uThrusterColor;
uniform vec3 uWindowLitColor;
uniform vec3 uWindowDarkColor;
uniform vec3 uAsphaltColor;
uniform vec3 uSidewalkColor;
uniform vec3 uCurbColor;
uniform vec3 uLaneColor;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

void main() {
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    vec3 baseColor = vVertColor * uTintColor.rgb;
    float alpha = uTintColor.a;
    float specStrength = 0.24;
    float shininess = 32.0;
    vec3 emissive = vec3(0.0);

    if (uMatType == 1) {
        // High-detail procedural architectural skyscraper window grid + warm glowing interiors
        if (N.y < 0.65 && vWorldPos.y > 0.45) {
            float uCoord = abs(N.x) > 0.5 ? vWorldPos.z : vWorldPos.x;
            vec2 winGrid = vec2(uCoord * 2.25, vWorldPos.y * 1.75);
            vec2 cell = floor(winGrid);
            vec2 f = fract(winGrid);
            float inWin = step(0.16, f.x) * step(f.x, 0.84) * step(0.20, f.y) * step(f.y, 0.82);
            if (inWin > 0.5) {
                float rnd = hash21(cell + floor(vWorldPos.xz * 0.12));
                float litCut = mix(0.60, 0.24, uBlackout);
                if (rnd > litCut) {
                    baseColor = uWindowLitColor;
                    emissive = uWindowLitColor * mix(0.55, 1.30, uBlackout);
                } else {
                    baseColor = uWindowDarkColor;
                    specStrength = 0.68;
                    shininess = 56.0;
                }
            }
        }
    } else if (uMatType == 2) {
        // 3D City Avenue: Asphalt micro-bands, curbs, sidewalks, zebra crossings, wet sheen, streetlight pools & hover-craft headlights!
        float ax = abs(vWorldPos.x);
        float wz = -vWorldPos.z + uRoadScroll;

        if (ax > 1.15) {
            float tile = step(0.92, fract(wz * 0.7)) + step(0.92, fract(ax * 1.4));
            baseColor = mix(uSidewalkColor, uSidewalkColor * 0.84, clamp(tile, 0.0, 1.0));
            specStrength = 0.14 + uRain * 0.55;
        } else if (ax > 1.02) {
            float joint = step(0.90, fract(wz * 0.55));
            baseColor = mix(uCurbColor, uCurbColor * 0.76, joint);
            specStrength = 0.20 + uRain * 0.50;
        } else {
            float band = step(0.5, fract(wz * 0.10));
            baseColor = mix(uAsphaltColor, uAsphaltColor * 1.09, band);

            // Crisp dashed lane lines
            float onDivider = smoothstep(0.032, 0.015, abs(ax - 0.34));
            float dash = step(0.42, fract(wz * 0.22));
            baseColor = mix(baseColor, uLaneColor, onDivider * dash * 0.94);

            // Zebra pedestrian crosswalk
            float cwCycle = fract(wz * 0.036);
            if (cwCycle < 0.062 && ax < 0.90) {
                float stripe = step(0.44, fract((vWorldPos.x + 1.0) * 4.2));
                baseColor = mix(baseColor, vec3(0.93, 0.95, 0.97), stripe * 0.88);
            }

            // Mirror-like wet-road sky reflection tint during Rain Storm!
            if (uRain > 0.05) {
                float ripple = sin(wz * 4.0 + vWorldPos.x * 11.0) * 0.5 + 0.5;
                baseColor = mix(baseColor, uFogColor * 0.65, uRain * (0.24 + 0.12 * ripple));
            }
            specStrength = 0.18 + uRain * 1.15;
            shininess = mix(26.0, 88.0, uRain);
        }

        // Periodic warm streetlight pools glowing along left & right curbs!
        float lampCycle = abs(fract(wz * 0.092) - 0.5) * 2.0;
        float lampPool = smoothstep(0.55, 0.0, lampCycle) * smoothstep(0.55, 1.18, ax) * smoothstep(1.85, 1.18, ax);
        emissive += uWindowLitColor * lampPool * mix(0.14, 0.52, max(uBlackout, uRain * 0.6));

        // Glowing hover-craft under-chassis repulsor pad light directly beneath craft
        float dCraft = length(vec2(vWorldPos.x - uPlayerPos.x, vWorldPos.z - uPlayerPos.z));
        float repulsor = smoothstep(0.75, 0.0, dCraft) * smoothstep(1.6, 0.0, uPlayerPos.y);
        emissive += uThrusterColor * repulsor * 0.62;

        // Dynamic Twin Headlight Cones cutting down the avenue ahead of the craft!
        float ahead = -(vWorldPos.z - uPlayerPos.z);
        if (ahead > 0.1 && ahead < 16.0) {
            float spread = 0.24 + ahead * 0.105;
            float lateral = abs(vWorldPos.x - uPlayerPos.x);
            float cone = smoothstep(spread, 0.0, lateral) * smoothstep(16.0, 0.5, ahead);
            float beamBoost = mix(0.24, 1.15, max(uBlackout, uRain * 0.55));
            emissive += vec3(0.95, 0.98, 1.0) * cone * beamBoost;
        }
    } else if (uMatType == 4) {
        // Metallic Automotive / Aerospace Finish with crisp Fresnel rim light
        specStrength = 0.95;
        shininess = 72.0;
        float fresnel = pow(max(1.0 - max(dot(N, V), 0.0), 0.0001), 2.5);
        emissive += baseColor * fresnel * 0.42;
    }

    vec3 litColor;
    if (uMatType == 3) {
        // High-energy emissive (thrusters, beacons, neon trims, sparks -> triggers HDR Bloom!)
        litColor = baseColor * 1.25;
    } else {
        float NdotL = max(dot(N, L), 0.0);
        vec3 H = normalize(L + V);
        float spec = pow(max(dot(N, H), 0.0001), shininess) * specStrength;

        float hemi = N.y * 0.5 + 0.5;
        vec3 skyAmb = mix(vec3(0.46, 0.45, 0.54), vec3(0.14, 0.18, 0.30), uBlackout);
        vec3 groundAmb = vec3(0.23, 0.22, 0.26);
        vec3 ambient = mix(groundAmb, skyAmb, hemi) * mix(1.0, 0.46, uBlackout);

        float sunPower = mix(0.90, 0.26, max(uRain * 0.65, uBlackout));
        vec3 sunCol = vec3(1.0, 0.96, 0.88);
        litColor = baseColor * (ambient + sunCol * NdotL * sunPower) + sunCol * spec * sunPower + emissive;
    }

    float camDist = length(uCamPos - vWorldPos);
    float fogFactor = 1.0 - exp(-pow(max(camDist * uFogDensity, 0.0001), 1.55));
    vec3 effectiveFog = mix(uFogColor, vec3(0.06, 0.09, 0.16), max(uBlackout * 0.86, uRain * 0.46));
    vec3 finalRgb = mix(litColor, effectiveFog, clamp(fogFactor, 0.0, 0.94));

    fragColor = vec4(finalRgb, alpha);
}
)";

constexpr const char* kBloomExtractFrag = R"(#version 300 es
precision mediump float;
in vec2 vUv;
uniform sampler2D uSceneTex;
out vec4 fragColor;
void main() {
    vec3 col = texture(uSceneTex, vUv).rgb;
    float lum = dot(col, vec3(0.2126, 0.7152, 0.0722));
    float mask = smoothstep(0.76, 1.05, lum);
    fragColor = vec4(col * mask, 1.0);
}
)";

constexpr const char* kBlurFrag = R"(#version 300 es
precision mediump float;
in vec2 vUv;
uniform sampler2D uTex;
uniform vec2 uDir;
out vec4 fragColor;
void main() {
    vec3 acc = texture(uTex, vUv).rgb * 0.227027;
    vec2 step1 = uDir * 1.384615;
    vec2 step2 = uDir * 3.230769;
    acc += texture(uTex, vUv + step1).rgb * 0.316216;
    acc += texture(uTex, vUv - step1).rgb * 0.316216;
    acc += texture(uTex, vUv + step2).rgb * 0.070270;
    acc += texture(uTex, vUv - step2).rgb * 0.070270;
    fragColor = vec4(acc, 1.0);
}
)";

constexpr const char* kCompositeFrag = R"(#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uSceneTex;
uniform sampler2D uBloomTex;
uniform float uBloomStrength;
uniform float uSpeedWarp; // 0..1 triggers subtle radial chromatic aberration & kinetic vignette
uniform vec4 uFlashColor; // rgb + alpha screen flash
out vec4 fragColor;

vec3 acesToneMap(vec3 x) {
    const float a = 2.51;
    const float b = 0.03;
    const float c = 2.43;
    const float d = 0.59;
    const float e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
}

void main() {
    vec2 centered = vUv - 0.5;
    float edgeDist = length(centered);

    // Subtle kinetic chromatic aberration on outer edges during Turbo / high speed
    vec3 scene;
    if (uSpeedWarp > 0.05) {
        vec2 shift = centered * uSpeedWarp * 0.0085 * edgeDist;
        scene.r = texture(uSceneTex, vUv + shift).r;
        scene.g = texture(uSceneTex, vUv).g;
        scene.b = texture(uSceneTex, vUv - shift).b;
    } else {
        scene = texture(uSceneTex, vUv).rgb;
    }

    vec3 bloom = texture(uBloomTex, vUv).rgb * uBloomStrength;
    vec3 hdr = scene + bloom;

    // Gentle ACES filmic polish preserving crisp daylight colors
    vec3 mapped = mix(clamp(hdr, 0.0, 1.0), acesToneMap(hdr * 1.08), 0.42);

    // Subtle kinetic edge vignette
    float vig = 1.0 - smoothstep(0.55, 1.08, edgeDist) * (0.14 + uSpeedWarp * 0.16);
    mapped *= vig;

    // Screen flash overlay (gate clear / impact)
    mapped = mix(mapped, uFlashColor.rgb, uFlashColor.a * 0.55);

    fragColor = vec4(mapped, 1.0);
}
)";

inline GLuint compileShader(GLenum type, const char* src) {
    GLuint s = glCreateShader(type);
    glShaderSource(s, 1, &src, nullptr);
    glCompileShader(s);
    GLint ok = 0;
    glGetShaderiv(s, GL_COMPILE_STATUS, &ok);
    if (!ok) {
        char log[512];
        glGetShaderInfoLog(s, sizeof(log), nullptr, log);
        __android_log_print(ANDROID_LOG_ERROR, "CitylineCpp", "Shader compile error: %s", log);
        glDeleteShader(s);
        return 0;
    }
    return s;
}

inline GLuint linkProgram(const char* vSrc, const char* fSrc) {
    GLuint vs = compileShader(GL_VERTEX_SHADER, vSrc);
    GLuint fs = compileShader(GL_FRAGMENT_SHADER, fSrc);
    GLuint p = glCreateProgram();
    glAttachShader(p, vs);
    glAttachShader(p, fs);
    glLinkProgram(p);
    GLint ok = 0;
    glGetProgramiv(p, GL_LINK_STATUS, &ok);
    if (!ok) {
        char log[512];
        glGetProgramInfoLog(p, sizeof(log), nullptr, log);
        __android_log_print(ANDROID_LOG_ERROR, "CitylineCpp", "Program link error: %s", log);
    }
    glDeleteShader(vs);
    glDeleteShader(fs);
    return p;
}

} // namespace shaders
} // namespace cityline
