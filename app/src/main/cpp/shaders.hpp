#pragma once

#include <GLES3/gl3.h>
#include <android/log.h>

namespace cityline {

/**
 * Multi-pass OpenGL ES 3.0 PBR Shaders with Real 1024x1024 Textures:
 * - Sky Dome Shader (gradient, 2-octave volumetric clouds, sun halo, night stars)
 * - Full PBR Lit World Shader:
 *   * Screen-space cotangent TBN normal mapping (dFdx/dFdy)
 *   * Real Albedo + Tangent-Space Normal + Packed PBR (R=Roughness, G=Emissive, B=AO)
 *   * World-proportional triplanar facade mapping for all 5 cities (zero stretch!)
 *   * Real asphalt + cobblestone sidewalk textures with asphalt-grain paint bleed,
 *     puddle-masked rain reflections, streetlight pools, repulsor glow, and headlight cones!
 *   * Brushed titanium & carbon-fiber armor mapping on 3D Hover-Crafts!
 * - Separable 9-tap Gaussian HDR Bloom + ACES Filmic Composite + Speed Chromatic Warp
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
uniform float uVoxelMode;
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
    if (uVoxelMode > 0.5) {
        // 16x16 Classic Voxel Sky: vibrant azure gradient, drifting cube clouds, crisp square sun/moon!
        vec3 vTop = vec3(0.28, 0.58, 0.98);
        vec3 vMid = vec3(0.54, 0.80, 1.00);
        vec3 vHor = vec3(0.80, 0.93, 1.00);
        vec3 sky = mix(vHor, vMid, smoothstep(0.0, 0.48, y));
        sky = mix(sky, vTop, smoothstep(0.45, 1.0, y));

        vec3 stormTint = vec3(0.20, 0.28, 0.38);
        vec3 nightTint = vec3(0.04, 0.06, 0.14);
        sky = mix(sky, mix(sky * 0.45, stormTint, 0.58), uRain * 0.78);
        sky = mix(sky, nightTint, uBlackout * 0.90);

        // Crisp Square Voxel Sun / Moon
        vec2 d = vUv - uSunPos;
        d.x *= uAspect;
        float sDist = max(abs(d.x), abs(d.y));
        float sqHalo = (1.0 - smoothstep(0.088, 0.145, sDist)) * (0.48 - uRain * 0.34);
        float sqCore = step(sDist, 0.072) * (1.0 - uRain * 0.70);
        vec3 sunCol = mix(vec3(1.0, 0.96, 0.74), vec3(0.88, 0.94, 1.0), uBlackout);
        sky += sunCol * sqHalo * 0.55;
        sky = mix(sky, sunCol * 1.18, sqCore);

        // Chunky Pixelated Cube Clouds drifting across the sky!
        if (vUv.y > 0.42 && vUv.y < 0.95) {
            vec2 cUv = vec2(vUv.x * 11.0 + uTime * 0.22, vUv.y * 18.0);
            vec2 cell = floor(cUv);
            vec2 local = fract(cUv);
            float n = hash21(vec2(floor(cell.x * 0.5), cell.y));
            float cOn = step(0.66 - uRain * 0.14, n) * step(0.45, vUv.y) * step(vUv.y, 0.90);
            if (cOn > 0.5) {
                // Crisp shaded underside on bottom 28% of each voxel cloud slab
                float shade = (local.y < 0.28) ? 0.84 : 1.0;
                vec3 cCol = mix(vec3(0.98, 0.99, 1.0), vec3(0.32, 0.38, 0.48), max(uRain * 0.75, uBlackout * 0.88)) * shade;
                sky = mix(sky, cCol, 0.86);
            }
        }

        // Crisp Square Pixel Stars at Night
        if (uBlackout > 0.08 && vUv.y > 0.46) {
            vec2 sg = floor(vUv * vec2(64.0, 110.0));
            float r = hash21(sg);
            if (r > 0.982) {
                float tw = 0.65 + 0.35 * sin(uTime * 4.2 + r * 80.0);
                sky += vec3(0.94, 0.97, 1.0) * uBlackout * tw;
            }
        }
        fragColor = vec4(sky, 1.0);
        return;
    }

    vec3 sky = mix(uSkyHorizon, uSkyMid, smoothstep(0.0, 0.44, y));
    sky = mix(sky, uSkyTop, smoothstep(0.40, 1.0, y));

    if (vUv.y > 0.38) {
        vec2 cUv = vec2(vUv.x * 3.4 + uTime * 0.018, vUv.y * 5.2);
        float n = valueNoise(cUv) * 0.65 + valueNoise(cUv * 2.1 + 4.3) * 0.35;
        float cloudMask = smoothstep(0.56, 0.80, n) * smoothstep(0.38, 0.56, vUv.y) * (1.0 - smoothstep(0.72, 0.98, vUv.y));
        vec3 cloudCol = mix(vec3(1.0, 0.97, 0.92), vec3(0.36, 0.42, 0.52), max(uRain, uBlackout));
        sky = mix(sky, cloudCol, cloudMask * (0.30 + uRain * 0.24));
    }

    vec3 stormTint = vec3(0.14, 0.19, 0.26);
    vec3 nightTint = vec3(0.03, 0.05, 0.11);
    sky = mix(sky, mix(sky * 0.42, stormTint, 0.58), uRain * 0.80);
    sky = mix(sky, mix(nightTint, sky * 0.18, 0.32), uBlackout * 0.90);

    vec2 d = vUv - uSunPos;
    d.x *= uAspect;
    float dist = length(d);
    float halo = exp(-dist * 4.8) * (0.62 - uRain * 0.38);
    float disk = (1.0 - smoothstep(0.072, 0.092, dist)) * (1.0 - uRain * 0.68);
    vec3 sunTint = mix(uSunColor, vec3(0.86, 0.93, 1.0), uBlackout);
    sky += sunTint * halo * 0.72;
    sky = mix(sky, sunTint * 1.15, disk);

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
layout(location = 3) in vec2 aUv;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec3 vWorldPos;
out vec3 vNormal;
out vec3 vLocalNormal;
out vec3 vVertColor;
out vec2 vUv;

void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vNormal = normalize(mat3(uModel) * aNormal);
    vLocalNormal = aNormal;
    vVertColor = aColor;
    vUv = aUv;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
)";

constexpr const char* kWorldFrag = R"(#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vNormal;
in vec3 vLocalNormal;
in vec3 vVertColor;
in vec2 vUv;

uniform vec4 uTintColor;
uniform int uMatType; // 0=lit matte, 1=PBR city building, 2=PBR city avenue, 3=emissive, 4=PBR metallic craft/vehicle, 5=metallic untextured coin/shield, 6=PBR corrugated shipping container, 7=PBR matte park foliage/hedge, 8=PBR realistic fountain/pool water
uniform int uUseTextures;
uniform sampler2D uAlbedoTex;
uniform sampler2D uNormalTex;
uniform sampler2D uPbrTex;       // R=Roughness, G=Emissive, B=AO
uniform sampler2D uSideAlbedoTex;
uniform sampler2D uSideNormalTex;
uniform sampler2D uSidePbrTex;
uniform sampler2D uGrassAlbedoTex;
uniform sampler2D uGrassNormalTex;
uniform sampler2D uGrassPbrTex;
uniform sampler2D uWaterAlbedoTex;
uniform sampler2D uWaterNormalTex;
uniform sampler2D uWaterPbrTex;  // R=Roughness, G=Seafoam, B=Wave Trough AO

uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uRoadScroll;
uniform float uRain;
uniform float uBlackout;
uniform float uFloodLevel;
uniform float uEarthquake;
uniform vec3 uPlayerPos;
uniform vec3 uThrusterColor;
uniform vec3 uWindowLitColor;
uniform vec3 uAsphaltColor;
uniform vec3 uSidewalkColor;
uniform vec3 uCurbColor;
uniform vec3 uLaneColor;
uniform int uZoneCurrent;
uniform int uZoneNext;
uniform float uZoneSplitZ;
uniform float uTime;
uniform float uVoxelMode;

out vec4 fragColor;

// Screen-space cotangent normal mapping (works on any arbitrary 3D surface with zero tangent VBOs!)
vec3 perturbNormal(vec3 N, vec3 pos, vec2 uv, vec3 mapN, float strength) {
    vec3 dp1 = dFdx(pos);
    vec3 dp2 = dFdy(pos);
    vec2 duv1 = dFdx(uv);
    vec2 duv2 = dFdy(uv);
    vec3 dp2perp = cross(dp2, N);
    vec3 dp1perp = cross(N, dp1);
    vec3 T = dp2perp * duv1.x + dp1perp * duv2.x;
    vec3 B = dp2perp * duv1.y + dp1perp * duv2.y;
    float maxSq = max(dot(T, T), dot(B, B));
    if (maxSq < 1e-8) return N;
    float invmax = inversesqrt(maxSq);
    mat3 TBN = mat3(T * invmax, B * invmax, N);
    vec3 tn = mapN * 2.0 - 1.0;
    tn.xy *= strength;
    return normalize(TBN * normalize(tn));
}

// Photorealistic Dual-Scrolling Ocean / River / Harbor / Flood Water PBR Shading
void shadeRealisticWater(
    vec3 worldPos, float wz, vec3 V, vec3 L,
    float edgeDist, float flowSpeed, float isFlood,
    out vec3 outCol, out vec3 outN, out float outRough, out float outMetal, out float outAo, out vec3 outEmissive
) {
    vec2 wUv1 = vec2(worldPos.x * 0.22 + uTime * 0.045, wz * 0.22 - uTime * flowSpeed);
    vec2 wUv2 = vec2(worldPos.x * 0.39 - uTime * 0.062 + 0.31, wz * 0.39 + uTime * (flowSpeed * 0.62) + 0.47);
    vec3 alb1 = texture(uWaterAlbedoTex, wUv1).rgb;
    vec3 alb2 = texture(uWaterAlbedoTex, wUv2).rgb;
    vec3 n1 = texture(uWaterNormalTex, wUv1).rgb * 2.0 - 1.0;
    vec3 n2 = texture(uWaterNormalTex, wUv2).rgb * 2.0 - 1.0;
    vec3 pbr1 = texture(uWaterPbrTex, wUv1).rgb;
    vec3 pbr2 = texture(uWaterPbrTex, wUv2).rgb;

    // Combine cross-flowing capillary & ocean swell normals + storm raindrop disturbance
    float nStr = mix(1.45, 1.95, max(uRain, isFlood));
    vec2 rainRip = vec2(
        sin(worldPos.x * 11.0 + uTime * 9.0) * cos(wz * 9.5 - uTime * 7.0),
        cos(worldPos.x * 10.0 - uTime * 8.0) * sin(wz * 11.5 + uTime * 6.5)
    ) * (uRain * 0.09);
    vec3 wN = normalize(vec3(
        (n1.x + n2.x) * 0.55 * nStr + rainRip.x,
        1.0,
        (n1.y + n2.y) * 0.55 * nStr + rainRip.y
    ));

    // Beer-Lambert shallow-to-deep marine color absorption
    vec3 deepWater = mix(alb1, alb2, 0.48) * mix(vec3(0.95, 1.12, 1.18), vec3(0.82, 0.96, 1.02), isFlood);
    vec3 shallowCol = mix(vec3(0.14, 0.56, 0.62), vec3(0.24, 0.48, 0.54), isFlood);
    float shallowFactor = 1.0 - smoothstep(0.0, 1.35, edgeDist);
    vec3 waterBody = mix(deepWater, shallowCol, shallowFactor * 0.46);
    waterBody = mix(waterBody, waterBody * 0.30, uBlackout);

    // Physical Schlick Fresnel sky & horizon reflection
    float NdotV = max(dot(wN, V), 0.0);
    float fresnel = 0.04 + 0.96 * pow(max(1.0 - NdotV, 0.0001), 4.2);
    vec3 skyRefl = mix(uFogColor * 1.18 + vec3(0.04, 0.08, 0.12), vec3(0.06, 0.12, 0.24), uBlackout);
    skyRefl = mix(skyRefl, vec3(0.26, 0.34, 0.42), uRain * 0.48);
    outCol = mix(waterBody, skyRefl, clamp(fresnel * 0.78, 0.08, 0.84));

    // Animated organic shoreline foam & rushing flood white-caps
    float crestFoam = clamp((pbr1.g + pbr2.g) * 0.85 + max(0.0, (n1.x + n2.y) * 0.55), 0.0, 1.0);
    float waveWash = 0.55 + 0.45 * sin(uTime * 3.1 + wz * 0.85 - edgeDist * 4.5);
    float shoreFoam = (1.0 - smoothstep(0.0, 0.68, edgeDist)) * (0.42 + 0.58 * crestFoam) * waveWash;
    float whiteCap = smoothstep(0.54, 0.88, crestFoam) * mix(0.32, 0.70, max(uRain, isFlood));
    float totalFoam = clamp(shoreFoam * 0.88 + whiteCap, 0.0, 0.92);
    vec3 foamCol = mix(vec3(0.86, 0.93, 0.97), vec3(0.34, 0.42, 0.52), uBlackout);
    outCol = mix(outCol, foamCol, totalFoam);

    // Sparkling solar/moonlight glint along moving wave crests
    vec3 H = normalize(L + V);
    float sunGlint = pow(max(dot(wN, H), 0.0001), 165.0) * (1.0 - totalFoam) * mix(1.35, 0.28, max(uRain * 0.65, uBlackout));
    vec3 glintCol = mix(vec3(1.0, 0.94, 0.78), vec3(0.65, 0.80, 1.0), uBlackout);
    outEmissive = glintCol * sunGlint * 0.85;

    outN = wN;
    outRough = mix(clamp((pbr1.r + pbr2.r) * 0.5, 0.06, 0.22), 0.68, totalFoam);
    outMetal = mix(0.24, 0.02, totalFoam);
    outAo = mix(clamp((pbr1.b + pbr2.b) * 0.5, 0.65, 1.0), 1.0, totalFoam);
}

void main() {
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    vec3 baseColor = vVertColor * uTintColor.rgb;
    float alpha = uTintColor.a;
    float roughness = 0.62;
    float metallic = 0.05;
    float ao = 1.0;
    vec3 emissive = vec3(0.0);

    if (uMatType == 10) {
        // SWIRLING DIMENSIONAL PORTAL VORTEX (vibrant glowing pixel-energy spiral!)
        vec2 p = (vUv - 0.5) * 2.0;
        vec2 qp = floor(p * 18.0) / 18.0; // Subtle pixel-art energy shimmer!
        float r = sqrt(dot(qp, qp) + 0.0001);
        float ang = atan(qp.y, qp.x);
        float swirl = sin(r * 13.0 - uTime * 7.5 + ang * 3.0) * 0.5 + 0.5;
        float ring = sin(r * 22.0 - uTime * 11.0) * 0.5 + 0.5;
        vec3 coreCol = mix(uTintColor.rgb * 0.65, vec3(0.95, 0.84, 1.0), swirl * 0.72 + ring * 0.28);
        float edgeGlow = 1.0 - smoothstep(0.55, 1.05, max(abs(p.x), abs(p.y)));
        fragColor = vec4(coreCol * (1.35 + swirl * 0.65), clamp(0.84 * edgeGlow + 0.14, 0.0, 0.96));
        return;
    }

    if (uMatType == 9) {
        // 16x16 CRISP NEAREST-NEIGHBOR VOXEL BLOCK (100% original pixel-art textures + classic directional face lighting!)
        vec2 blockUv = vUv;
        vec3 alb = texture(uAlbedoTex, blockUv).rgb;
        baseColor = alb * uTintColor.rgb;
        roughness = 0.88;
        metallic = 0.02;
    } else if (uMatType == 1 && uVoxelMode > 0.5) {
        // 16x16 World-Aligned Voxel Facade (buildings & toppled earthquake voxel towers!)
        float uAxis = abs(N.x) > 0.5 ? vWorldPos.z : vWorldPos.x;
        vec2 bUv = (abs(vLocalNormal.y) > 0.65)
            ? vec2(vWorldPos.x * 0.85, vWorldPos.z * 0.85)
            : vec2(uAxis * 0.85, -vWorldPos.y * 0.85);
        vec3 alb = texture(uAlbedoTex, bUv).rgb;
        baseColor = alb * uTintColor.rgb;
        roughness = 0.86;
        metallic = 0.02;
        if (uBlackout > 0.15 && alb.b > 0.65 && alb.g > 0.55) {
            emissive = vec3(1.0, 0.86, 0.48) * uBlackout * 1.15;
        }
    } else if (uMatType == 2 && uVoxelMode > 0.5) {
        // 16x16 CRISP VOXEL TERRAIN & COBBLESTONE ROADWAY!
        float ax = abs(vWorldPos.x);
        float wz = -vWorldPos.z + uRoadScroll;
        int localZone = (vWorldPos.z < uZoneSplitZ) ? uZoneNext : uZoneCurrent;
        bool isOpenWater = false;

        if ((localZone == 1 && ax > 1.32) || (localZone == 3 && ax > 3.90)) {
            isOpenWater = true;
            vec2 wUv = vec2(vWorldPos.x * 0.65, wz * 0.65 - uTime * 0.45);
            baseColor = texture(uWaterAlbedoTex, wUv).rgb * mix(1.0, 0.36, uBlackout);
            roughness = 0.24;
            metallic = 0.10;
        } else if (ax > 1.15) {
            if (localZone == 2) {
                vec2 sUv = vec2(vWorldPos.x * 0.85, wz * 0.85);
                baseColor = texture(uSideAlbedoTex, sUv).rgb * vec3(0.50, 0.54, 0.60);
            } else if (localZone == 5) {
                // Warm voxel sandstone market promenade
                vec2 sUv = vec2(vWorldPos.x * 0.85, wz * 0.85);
                baseColor = texture(uSideAlbedoTex, sUv).rgb * vec3(1.16, 1.00, 0.72);
            } else {
                // Lush 16x16 pixel grass meadow!
                vec2 gUv = vec2(vWorldPos.x * 0.85, wz * 0.85);
                baseColor = texture(uGrassAlbedoTex, gUv).rgb;
            }
            roughness = 0.90;
        } else if (ax > 1.02) {
            // Crisp 16x16 Stone Brick curb border
            vec2 cUv = vec2(vWorldPos.x * 1.0, wz * 0.9);
            baseColor = texture(uSideAlbedoTex, cUv).rgb * 1.08;
            roughness = 0.85;
        } else {
            // Crisp 16x16 Cobblestone path + blocky golden lane markers!
            vec2 rUv = vec2(vWorldPos.x * 0.92, wz * 0.92);
            baseColor = texture(uAlbedoTex, rUv).rgb;
            if (localZone == 2) baseColor *= vec3(0.74, 0.78, 0.84);
            float onDivider = step(abs(ax - 0.34), 0.036);
            float dash = step(0.45, fract(wz * 0.25));
            baseColor = mix(baseColor, vec3(0.98, 0.84, 0.24), onDivider * dash * 0.88);
            roughness = mix(0.84, 0.22, uRain * 0.65);
        }

        if (!isOpenWater && uFloodLevel > 0.01 && localZone != 2) {
            float farBlend = clamp(max(smoothstep(4.2, 6.2, ax), 1.0 - smoothstep(-52.0, -38.0, vWorldPos.z)), 0.0, 1.0);
            float soak = uFloodLevel * (1.0 - farBlend);
            baseColor = mix(baseColor, baseColor * vec3(0.46, 0.62, 0.74), soak * 0.80);
            if (farBlend > 0.01) {
                vec2 fwUv = vec2(vWorldPos.x * 0.65, wz * 0.65 - uTime * 0.65);
                vec3 fwCol = texture(uWaterAlbedoTex, fwUv).rgb * mix(1.0, 0.38, uBlackout);
                baseColor = mix(baseColor, fwCol, clamp(uFloodLevel * farBlend * 0.92, 0.0, 0.92));
            }
        }

        // Hover-Craft repulsor glow & twin headlights on cobblestone!
        float dCraft = length(vec2(vWorldPos.x - uPlayerPos.x, vWorldPos.z - uPlayerPos.z));
        float repulsor = (1.0 - smoothstep(0.0, 0.80, dCraft)) * (1.0 - smoothstep(0.0, 1.6, uPlayerPos.y));
        emissive += uThrusterColor * repulsor * 0.62;
        float ahead = -(vWorldPos.z - uPlayerPos.z);
        if (ahead > 0.1 && ahead < 16.0) {
            float spread = 0.24 + ahead * 0.105;
            float cone = (1.0 - smoothstep(0.0, spread, abs(vWorldPos.x - uPlayerPos.x))) * (1.0 - smoothstep(0.5, 16.0, ahead));
            float beamBoost = mix(0.18, 1.08, max(uBlackout, max(uRain * 0.5, localZone == 2 ? 0.85 : 0.0)));
            emissive += vec3(0.95, 0.98, 1.0) * cone * beamBoost;
        }
    } else if (uMatType == 1 && uUseTextures > 0) {
        // Real 1024x1024 Photorealistic City Facade (keeps facade intact even while toppling during Earthquake!)
        if (vLocalNormal.y < 0.65) {
            float uAxis = abs(N.x) > 0.5 ? vWorldPos.z : vWorldPos.x;
            vec2 bUv = vec2(uAxis * 0.28, -vWorldPos.y * 0.24);
            vec3 alb = texture(uAlbedoTex, bUv).rgb;
            vec3 nrm = texture(uNormalTex, bUv).rgb;
            vec3 pbr = texture(uPbrTex, bUv).rgb;

            // Subtle per-building tint variation while preserving authentic photorealistic masonry/glass
            baseColor = alb * mix(vec3(1.0), uTintColor.rgb * 1.15, 0.14);
            N = perturbNormal(N, vWorldPos, bUv, nrm, 0.85);
            roughness = clamp(pbr.r, 0.14, 0.95);
            ao = clamp(pbr.b, 0.40, 1.0);

            // Real illuminated windows blaze warmly during dusk & Night Blackout -> triggers HDR Bloom!
            float emMask = pbr.g;
            emissive = alb * emMask * mix(0.55, 2.15, uBlackout);
        } else {
            roughness = 0.82;
        }
    } else if (uMatType == 2 && uUseTextures > 0) {
        // Real 1024x1024 Photorealistic Avenue + Seamless 6-District Ground & Realistic Water Shader!
        float ax = abs(vWorldPos.x);
        float wz = -vWorldPos.z + uRoadScroll;
        int localZone = (vWorldPos.z < uZoneSplitZ) ? uZoneNext : uZoneCurrent;
        bool isOpenWater = false;

        if (localZone == 1 && ax > 1.32) {
            // BRIDGE: Photorealistic Fresnel flowing river / sea water beneath & beside the deck!
            isOpenWater = true;
            vec3 wEm = vec3(0.0);
            shadeRealisticWater(vWorldPos, wz, V, L, ax - 1.32, 0.15, 0.0, baseColor, N, roughness, metallic, ao, wEm);
            emissive += wEm;
        } else if (localZone == 3 && ax > 3.90) {
            // HARBOR: Photorealistic deep port harbor ocean water lapping against concrete pier!
            isOpenWater = true;
            vec3 wEm = vec3(0.0);
            shadeRealisticWater(vWorldPos, wz, V, L, ax - 3.90, 0.095, 0.0, baseColor, N, roughness, metallic, ao, wEm);
            emissive += wEm;
        } else if (localZone == 4 && ax > 1.72) {
            // PARK: Real 1024x1024 Photorealistic Forest/Park Grass PBR Turf (dual-scale anti-tiling blend!)
            vec2 gUv1 = vec2(vWorldPos.x * 0.42, wz * 0.42);
            vec2 gUv2 = vec2(wz * 0.14 + 0.37, vWorldPos.x * 0.14 + 0.61);
            vec3 alb1 = texture(uGrassAlbedoTex, gUv1).rgb;
            vec3 alb2 = texture(uGrassAlbedoTex, gUv2).rgb;
            vec3 nrm = texture(uGrassNormalTex, gUv1).rgb;
            vec3 pbr = texture(uGrassPbrTex, gUv1).rgb;

            baseColor = mix(alb1, alb2, 0.28) * 1.18;
            baseColor = mix(baseColor, baseColor * 0.40, uBlackout);
            N = perturbNormal(N, vWorldPos, gUv1, nrm, 0.88);
            roughness = mix(clamp(pbr.r, 0.68, 0.96), 0.30, uRain * 0.65);
            metallic = 0.02;
            ao = clamp(pbr.b, 0.42, 1.0);
        } else if (ax > 1.15) {
            vec2 sUv = vec2(vWorldPos.x * 0.46, wz * 0.34);
            vec3 alb = texture(uSideAlbedoTex, sUv).rgb;
            vec3 nrm = texture(uSideNormalTex, sUv).rgb;
            vec3 pbr = texture(uSidePbrTex, sUv).rgb;

            if (localZone == 2) {
                // TUNNEL: Dark industrial concrete apron
                baseColor = alb * vec3(0.42, 0.46, 0.52);
                N = perturbNormal(N, vWorldPos, sUv, nrm, 0.80);
                roughness = mix(pbr.r, 0.30, uRain * 0.5);
            } else if (localZone == 3) {
                // HARBOR: Grey concrete pier with yellow-black safety edge at 3.70..3.90
                baseColor = alb * vec3(0.68, 0.72, 0.76);
                if (ax > 3.68) {
                    float hazard = step(0.5, fract((wz + vWorldPos.x) * 1.8));
                    baseColor = mix(vec3(0.12, 0.14, 0.16), vec3(0.95, 0.72, 0.10), hazard);
                }
                N = perturbNormal(N, vWorldPos, sUv, nrm, 0.85);
                roughness = mix(pbr.r, 0.24, uRain * 0.6);
            } else if (localZone == 5) {
                // BAZAAR: Warm ochre sandstone market promenade
                baseColor = alb * vec3(1.12, 0.90, 0.64);
                N = perturbNormal(N, vWorldPos, sUv, nrm, 0.92);
                roughness = mix(pbr.r, 0.26, uRain * 0.55);
            } else {
                baseColor = alb * mix(vec3(1.0), uSidewalkColor * 1.25, 0.22);
                N = perturbNormal(N, vWorldPos, sUv, nrm, 0.90);
                roughness = mix(pbr.r, 0.18, uRain * 0.72);
            }
            ao = pbr.b;
        } else if (ax > 1.02) {
            if (localZone == 1) {
                // Steel bridge curb
                float seam = step(0.92, fract(wz * 0.45));
                baseColor = mix(vec3(0.32, 0.38, 0.45), vec3(0.18, 0.22, 0.28), seam);
                roughness = 0.42;
                metallic = 0.45;
            } else if (localZone == 2) {
                // TUNNEL: Curb with glowing amber cat-eye reflector studs!
                baseColor = vec3(0.24, 0.26, 0.30);
                float stud = step(0.86, fract(wz * 0.42));
                emissive += vec3(1.0, 0.72, 0.15) * stud * 0.95;
                roughness = 0.45;
            } else if (localZone == 3) {
                // HARBOR: Hazard-striped dock curb
                float stripe = step(0.5, fract(wz * 0.9));
                baseColor = mix(vec3(0.12, 0.13, 0.15), vec3(0.96, 0.72, 0.08), stripe);
                roughness = 0.60;
            } else {
                float joint = step(0.90, fract(wz * 0.55));
                baseColor = mix(uCurbColor, uCurbColor * 0.76, joint);
                roughness = mix(0.65, 0.22, uRain * 0.7);
            }
        } else {
            vec2 rUv = vec2(vWorldPos.x * 0.52, wz * 0.28);
            vec3 alb = texture(uAlbedoTex, rUv).rgb;
            vec3 nrm = texture(uNormalTex, rUv).rgb;
            vec3 pbr = texture(uPbrTex, rUv).rgb;

            if (localZone == 5) {
                // BAZAAR: Cobblestone-blended warm market avenue
                vec2 cUv = vec2(vWorldPos.x * 0.62, wz * 0.38);
                vec3 cob = texture(uSideAlbedoTex, cUv).rgb * vec3(1.06, 0.86, 0.64);
                baseColor = mix(alb * 0.95, cob, 0.52);
                N = perturbNormal(N, vWorldPos, cUv, texture(uSideNormalTex, cUv).rgb, 0.78);
                roughness = mix(pbr.r, 0.16, uRain * 0.65);
            } else if (localZone == 2) {
                // TUNNEL: Darker concrete-asphalt with subtle overhead LED reflection strips
                baseColor = alb * vec3(0.68, 0.74, 0.82);
                N = perturbNormal(N, vWorldPos, rUv, nrm, 0.62);
                float ledBand = (1.0 - smoothstep(0.0, 0.14, abs(fract(wz * 0.18) - 0.5))) * (1.0 - smoothstep(0.0, 0.55, ax));
                emissive += vec3(0.42, 0.78, 0.96) * ledBand * 0.24;
                roughness = mix(pbr.r * 0.82, 0.10, uRain * 0.65);
            } else {
                baseColor = alb * mix(vec3(0.92), uAsphaltColor * 2.1, 0.18);
                float puddle = (1.0 - smoothstep(0.36, 0.62, pbr.r)) * uRain;
                // Raised asphalt pebbles keep normal relief; smooth wet puddles flatten into mirrors!
                N = perturbNormal(N, vWorldPos, rUv, nrm, mix(0.75, 0.12, puddle));
                roughness = mix(pbr.r, 0.08, puddle);
                if (puddle > 0.02) {
                    vec3 reflCol = mix(uFogColor, vec3(0.18, 0.26, 0.38), uBlackout);
                    baseColor = mix(baseColor, reflCol, puddle * 0.42);
                }
            }
            ao = pbr.b;

            // Painted dashed lane dividers (let slight asphalt texture bleed through!)
            float onDivider = 1.0 - smoothstep(0.015, 0.032, abs(ax - 0.34));
            float dash = step(0.42, fract(wz * 0.22));
            float paintMask = onDivider * dash * (localZone == 5 ? 0.45 : 0.88);
            baseColor = mix(baseColor, uLaneColor * (0.78 + 0.35 * alb.r), paintMask);

            // Pedestrian zebra crosswalk painted on real asphalt!
            if (localZone == 0 || localZone == 4) {
                float cwCycle = fract(wz * 0.036);
                if (cwCycle < 0.062 && ax < 0.90) {
                    float stripe = step(0.44, fract((vWorldPos.x + 1.0) * 4.2));
                    baseColor = mix(baseColor, vec3(0.92, 0.94, 0.96) * (0.80 + 0.30 * alb.r), stripe * 0.82);
                }
            }
        }

        // FLASH FLOOD DISASTER: Deeply soaked asphalt beneath the 3D displaced floodSurface + far horizon water blend!
        if (!isOpenWater && uFloodLevel > 0.01 && localZone != 2) {
            float farBlend = clamp(max(smoothstep(4.2, 6.2, ax), 1.0 - smoothstep(-52.0, -38.0, vWorldPos.z)), 0.0, 1.0);
            // Under the 3D floodSurface, soak & darken the roadbed for authentic submerged depth refraction
            float soak = uFloodLevel * (1.0 - farBlend);
            baseColor = mix(baseColor, baseColor * vec3(0.42, 0.56, 0.64), soak * 0.85);
            roughness = mix(roughness, 0.08, soak);
            metallic = mix(metallic, 0.25, soak * 0.65);

            if (farBlend > 0.01) {
                vec3 flCol, flN, flEm;
                float flRough, flMetal, flAo;
                float curbEdge = abs(ax - 1.08);
                shadeRealisticWater(vWorldPos, wz, V, L, curbEdge, 0.48, 1.0, flCol, flN, flRough, flMetal, flAo, flEm);
                float depthMask = (ax < 1.05) ? 0.88 : ((ax < 1.18) ? 0.62 : 0.78);
                float floodBlend = clamp(uFloodLevel * depthMask * farBlend, 0.0, 0.90);
                baseColor = mix(baseColor, flCol, floodBlend);
                N = normalize(mix(N, flN, floodBlend));
                roughness = mix(roughness, flRough, floodBlend);
                metallic = mix(metallic, flMetal, floodBlend);
                ao = mix(ao, flAo, floodBlend);
                emissive += flEm * floodBlend;
            }
        }

        // Crisp metallic expansion-joint / threshold strip right at a zone transition seam!
        if (uZoneCurrent != uZoneNext && abs(vWorldPos.z - uZoneSplitZ) < 0.14 && ax <= 1.35) {
            baseColor = vec3(0.62, 0.68, 0.74);
            emissive += vec3(0.98, 0.78, 0.24) * 0.35;
            roughness = 0.25;
            metallic = 0.80;
        }

        // Warm streetlight pools along left & right curbs (except open water)
        if ((localZone != 1 || ax < 1.35) && (localZone != 3 || ax < 3.90)) {
            float lampCycle = abs(fract(wz * 0.092) - 0.5) * 2.0;
            float lampPool = (1.0 - smoothstep(0.0, 0.55, lampCycle)) * smoothstep(0.55, 1.18, ax) * (1.0 - smoothstep(1.18, 1.85, ax));
            vec3 poolCol = (localZone == 5) ? vec3(1.0, 0.76, 0.36) : uWindowLitColor;
            emissive += poolCol * lampPool * mix(0.16, 0.58, max(uBlackout, uRain * 0.6));
        }

        // Glowing Hover-Craft under-chassis repulsor light directly beneath the craft
        float dCraft = length(vec2(vWorldPos.x - uPlayerPos.x, vWorldPos.z - uPlayerPos.z));
        float repulsor = (1.0 - smoothstep(0.0, 0.80, dCraft)) * (1.0 - smoothstep(0.0, 1.6, uPlayerPos.y));
        emissive += uThrusterColor * repulsor * 0.68;

        // Dynamic Twin Headlight Cones illuminating real normal-mapped asphalt ahead!
        float ahead = -(vWorldPos.z - uPlayerPos.z);
        if (ahead > 0.1 && ahead < 16.5) {
            float spread = 0.24 + ahead * 0.105;
            float lateral = abs(vWorldPos.x - uPlayerPos.x);
            float cone = (1.0 - smoothstep(0.0, spread, lateral)) * (1.0 - smoothstep(0.5, 16.5, ahead));
            float beamBoost = mix(0.24, 1.18, max(uBlackout, max(uRain * 0.55, localZone == 2 ? 0.85 : 0.0)));
            emissive += vec3(0.95, 0.98, 1.0) * cone * beamBoost * (0.65 + 0.35 * max(dot(N, vec3(0.0, 0.5, 0.86)), 0.0));
        }
    } else if (uMatType == 4 && uUseTextures > 0) {
        // Real 1024x1024 Brushed Titanium & Carbon-Fiber Hull Texture on Hover-Crafts & Vehicles!
        vec2 cUv = vUv * 2.2;
        vec3 alb = texture(uAlbedoTex, cUv).rgb;
        vec3 nrm = texture(uNormalTex, cUv).rgb;
        vec3 pbr = texture(uPbrTex, cUv).rgb;

        baseColor = baseColor * mix(vec3(1.0), alb * 1.48, 0.65);
        N = perturbNormal(N, vWorldPos, cUv, nrm, 0.72);
        roughness = clamp(pbr.r * 0.75, 0.12, 0.65);
        metallic = 0.62;
        ao = pbr.b;
        float fresnel = pow(max(1.0 - max(dot(N, V), 0.0), 0.0001), 2.5);
        emissive += baseColor * fresnel * 0.38;
    } else if (uMatType == 5) {
        // Polished metallic untextured (Spinning Gold Coins, Geodesic Energy Shield Dome)
        roughness = 0.16;
        metallic = 0.88;
        float fresnel = pow(max(1.0 - max(dot(N, V), 0.0), 0.0001), 2.4);
        emissive += baseColor * fresnel * 0.45;
    } else if (uMatType == 6 && uUseTextures > 0) {
        // Real 1024x1024 Photorealistic Corrugated Steel Shipping Container PBR
        // Uses box-local vUv so corrugations, rails & stencils tumble rigidly in 3D physics!
        vec2 cUv = vec2(vUv.x * 1.35, vUv.y);
        vec3 alb = texture(uAlbedoTex, cUv).rgb;
        vec3 nrm = texture(uNormalTex, cUv).rgb;
        vec3 pbr = texture(uPbrTex, cUv).rgb;

        baseColor = alb * uTintColor.rgb * 1.28;
        N = perturbNormal(N, vWorldPos, cUv, nrm, 0.95);
        roughness = mix(clamp(pbr.r, 0.26, 0.86), 0.18, uRain * 0.55);
        metallic = 0.46;
        ao = clamp(pbr.b, 0.42, 1.0);
    } else if (uMatType == 7 && uUseTextures > 0) {
        // Real 1024x1024 Photorealistic Matte Organic Park Foliage & Hedges PBR
        vec2 fUv = vec2(vUv.x * 2.2, vUv.y * 1.1);
        vec3 alb = texture(uAlbedoTex, fUv).rgb;
        vec3 nrm = texture(uNormalTex, fUv).rgb;
        vec3 pbr = texture(uPbrTex, fUv).rgb;

        baseColor = alb * mix(vec3(1.0), uTintColor.rgb * 1.35, 0.26) * 1.12;
        N = perturbNormal(N, vWorldPos, fUv, nrm, 0.86);
        roughness = mix(clamp(pbr.r, 0.72, 0.96), 0.34, uRain * 0.55);
        metallic = 0.02;
        ao = clamp(pbr.b, 0.42, 1.0);
    } else if (uMatType == 8 && uUseTextures > 0) {
        // Real 1024x1024 Photorealistic Sparkling Park Fountain & Pool Water PBR
        vec3 wEm = vec3(0.0);
        shadeRealisticWater(vWorldPos, -vWorldPos.z + uRoadScroll, V, L, 0.25, 0.22, 0.0, baseColor, N, roughness, metallic, ao, wEm);
        baseColor = mix(baseColor, vec3(0.18, 0.68, 0.82), 0.32);
        emissive += wEm + vec3(0.12, 0.34, 0.44) * 0.25;
    }

    vec3 litColor;
    if (uMatType == 3) {
        litColor = baseColor * 1.28;
    } else if (uVoxelMode > 0.5 && uMatType != 4 && uMatType != 5) {
        // Classic iconic voxel directional face lighting (crisp top / front-back / side contrast!)
        vec3 an = abs(N);
        float faceShade = (N.y > 0.5) ? 1.00
                        : (N.y < -0.5) ? 0.54
                        : (an.z > an.x) ? 0.85 : 0.72;
        float lightMod = mix(1.0, 0.36, uBlackout) * mix(1.0, 0.72, uRain * 0.65);
        litColor = baseColor * faceShade * lightMod + emissive;
    } else {
        float NdotL = max(dot(N, L), 0.0);
        vec3 H = normalize(L + V);
        float shininess = mix(110.0, 12.0, roughness);
        float specStrength = mix(1.15, 0.08, roughness) * (0.65 + metallic * 0.65);
        float spec = pow(max(dot(N, H), 0.0001), shininess) * specStrength;

        // Hemisphere sky/ground ambient modulated by PBR Ambient Occlusion
        float hemi = N.y * 0.5 + 0.5;
        vec3 skyAmb = mix(vec3(0.50, 0.49, 0.58), vec3(0.14, 0.18, 0.30), uBlackout);
        vec3 groundAmb = vec3(0.24, 0.23, 0.27);
        vec3 ambient = mix(groundAmb, skyAmb, hemi) * mix(1.0, 0.44, uBlackout) * ao;

        float sunPower = mix(0.95, 0.26, max(uRain * 0.65, uBlackout));
        vec3 sunCol = vec3(1.0, 0.96, 0.88);
        vec3 specTint = mix(sunCol, baseColor, metallic * 0.55);
        litColor = baseColor * (ambient + sunCol * NdotL * sunPower) + specTint * spec * sunPower + emissive;
    }

    float camDist = length(uCamPos - vWorldPos);
    float fogFactor = 1.0 - exp(-pow(max(camDist * uFogDensity, 0.0001), 1.55));
    vec3 baseFog = (uVoxelMode > 0.5) ? vec3(0.76, 0.90, 1.00) : uFogColor;
    vec3 effectiveFog = mix(baseFog, vec3(0.06, 0.09, 0.16), max(uBlackout * 0.86, uRain * 0.46));
    effectiveFog = mix(effectiveFog, vec3(0.64, 0.54, 0.42), uEarthquake * 0.40);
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
    float mask = smoothstep(0.76, 1.06, lum);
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
uniform float uSpeedWarp;
uniform vec4 uFlashColor;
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

    vec3 mapped = mix(clamp(hdr, 0.0, 1.0), acesToneMap(hdr * 1.06), 0.40);
    float vig = 1.0 - smoothstep(0.55, 1.08, edgeDist) * (0.14 + uSpeedWarp * 0.16);
    mapped *= vig;
    mapped = mix(mapped, uFlashColor.rgb, uFlashColor.a * 0.55);

    fragColor = vec4(mapped, 1.0);
}
)";

constexpr const char* kFloodVert = R"(#version 300 es
precision highp float;
precision highp int;

layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec3 aColor;
layout(location = 3) in vec2 aUv;

uniform mat4 uVp;
uniform float uTime;
uniform float uRoadScroll;
uniform float uFloodLevel;
uniform float uRain;
uniform vec3 uPlayerPos;
uniform float uPlayerSliding;
uniform vec4 uWakeTrail[12];    // xy = (x, glZ), z = intensity, w = halfW
uniform vec4 uSplashRings[4];   // xy = (x, glZ), z = age, w = strength
uniform int uZoneCurrent;
uniform int uZoneNext;
uniform float uZoneSplitZ;
uniform float uVoxelMode;

out vec3 vWorldPos;
out vec3 vWaterNormal;
out float vFoam;
out float vWake;
out float vEdgeFade;

float evalFloodHeight(vec2 xz, out float outFoam, out float outWake) {
    float wz = -xz.y + uRoadScroll;
    float ax = abs(xz.x);

    // Multi-directional rolling flood swells rushing down the avenue
    float s1 = sin(xz.x * 1.45 + wz * 0.65 + uTime * 3.4) * 0.030;
    float s2 = cos(xz.x * 2.65 - wz * 0.92 + uTime * 4.1) * 0.018;
    float s3 = sin((xz.x - wz * 0.45) * 3.8 + uTime * 5.2) * 0.010;
    float h = (0.095 + s1 + s2 + s3) * uFloodLevel;

    // Slight step-down near curbs with turbulent churning foam band
    float curbDist = abs(ax - 1.08);
    float curbFoam = (1.0 - smoothstep(0.0, 0.26, curbDist)) * (0.55 + 0.45 * abs(sin(wz * 1.6 - uTime * 4.8)));
    h += (1.0 - smoothstep(0.0, 0.28, curbDist)) * 0.022 * uFloodLevel;

    float foam = curbFoam * 0.72;
    float wake = 0.0;

    // Live Hover-Craft Repulsor Pressure Crater + Raised Bow Wave + Concentric Ripples
    float altFade = 1.0 - smoothstep(0.05, 1.15, uPlayerPos.y);
    if (altFade > 0.01) {
        vec2 dp = xz - uPlayerPos.xz;
        float rSq = dot(dp, dp);
        float rP = sqrt(rSq + 0.0001);
        float skimMul = 1.0 + uPlayerSliding * 0.62;

        // Repulsor air-cushion blasts a real concave depression directly under the hull
        float crater = exp(-rSq * 4.8) * (-0.115) * skimMul * altFade;
        // Raised horseshoe bow wave pushed ahead of the nose
        float bowZ = dp.y + 0.42;
        float bowRing = exp(-(rP - 0.56) * (rP - 0.56) * 14.0) * (1.0 - smoothstep(-0.35, 0.35, dp.y));
        float bow = bowRing * 0.088 * skimMul * altFade;
        // High-frequency live concentric repulsor pressure ripples
        float repRip = sin(rP * 19.0 - uTime * 18.0) * exp(-rP * 1.65) * 0.022 * skimMul * altFade;

        h += (crater + bow + repRip) * uFloodLevel;
        foam += (bowRing * 0.92 + exp(-bowZ * bowZ * 8.0 - dp.x * dp.x * 5.0) * 0.52) * skimMul * altFade;
        wake += exp(-rSq * 2.2) * altFade;
    }

    // 12-Point Curved Kelvin V-Wake Channel & Raised Flanking Wave Ridges (bends with steering!)
    for (int i = 0; i < 12; ++i) {
        vec4 wp = uWakeTrail[i];
        if (wp.z <= 0.02) continue;
        float dz = xz.y - wp.y;
        if (abs(dz) > 2.2) continue;
        float zWt = exp(-dz * dz * 1.15);
        float lat = abs(xz.x - wp.x);
        float hw = max(wp.w, 0.14);

        // Depressed turbulent centerline trough
        float trough = exp(-(lat * lat) / max(hw * hw * 0.45, 0.02)) * (-0.058);
        // Raised flanking V-wave crests fanning outward behind the craft
        float dCrest = lat - hw;
        float crest = exp(-(dCrest * dCrest) * 14.0) * 0.095;

        float contrib = (trough + crest) * wp.z * zWt;
        h += contrib * uFloodLevel;
        foam += exp(-(dCrest * dCrest) * 20.0) * wp.z * zWt * 0.85;
        wake += exp(-(lat * lat) / max(hw * hw * 1.6, 0.04)) * wp.z * zWt * 0.45;
    }

    // 4-Slot Expanding 3D Circular Shockwave Rings (jump takeoff, water landing, skim slam, obstacle splash!)
    for (int k = 0; k < 4; ++k) {
        vec4 sr = uSplashRings[k];
        if (sr.w <= 0.02) continue;
        float age = sr.z;
        if (age < 0.0 || age > 1.85) continue;
        float d = length(xz - sr.xy);
        float rad = 0.25 + age * 3.8;
        float dr = d - rad;
        float ringEnv = exp(-dr * dr * 5.2) * exp(-age * 1.85) * sr.w;
        h += cos(dr * 11.5) * ringEnv * 0.125 * uFloodLevel;
        foam += ringEnv * 1.15;
    }

    // Slight dampening near grid outer edges to stay flush with far plane water (strictly ascending smoothstep!)
    float edgeDistX = 1.0 - smoothstep(4.4, 6.5, ax);
    float edgeDistZ = smoothstep(-54.0, -38.0, xz.y);
    h = max(h * edgeDistX * edgeDistZ, 0.015 * uFloodLevel);
    if (uVoxelMode > 0.5) {
        // Stepped voxel wave quantization while keeping full 3D crater, V-wake & splash rings!
        float qh = floor(h * 16.0 + 0.5) / 16.0;
        h = mix(h, qh, 0.58);
    }

    outFoam = clamp(foam, 0.0, 1.0);
    outWake = clamp(wake, 0.0, 1.0);
    return h;
}

void main() {
    float fC, wC, fTmp, wTmp;
    vec2 xz = aPos.xz;
    float hC = evalFloodHeight(xz, fC, wC);
    float eps = 0.10;
    float hX = evalFloodHeight(xz + vec2(eps, 0.0), fTmp, wTmp);
    float hZ = evalFloodHeight(xz + vec2(0.0, eps), fTmp, wTmp);

    vWaterNormal = normalize(vec3(hC - hX, eps, hC - hZ));

    int localZone = (xz.y < uZoneSplitZ) ? uZoneNext : uZoneCurrent;
    float tunnelDrop = (localZone == 2) ? -0.35 : 0.0;
    vec3 displaced = vec3(xz.x, hC + tunnelDrop, xz.y);

    vWorldPos = displaced;
    vFoam = fC;
    vWake = wC;
    vEdgeFade = (1.0 - smoothstep(4.6, 6.5, abs(xz.x))) * smoothstep(-54.0, -40.0, xz.y);
    gl_Position = uVp * vec4(displaced, 1.0);
}
)";

constexpr const char* kFloodFrag = R"(#version 300 es
precision highp float;
precision highp int;

in vec3 vWorldPos;
in vec3 vWaterNormal;
in float vFoam;
in float vWake;
in float vEdgeFade;

uniform sampler2D uWaterAlbedoTex;
uniform sampler2D uWaterNormalTex;
uniform sampler2D uWaterPbrTex;
uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uRoadScroll;
uniform float uTime;
uniform float uRain;
uniform float uBlackout;
uniform float uFloodLevel;
uniform vec3 uPlayerPos;
uniform vec3 uThrusterColor;
uniform int uZoneCurrent;
uniform int uZoneNext;
uniform float uZoneSplitZ;
uniform float uVoxelMode;

out vec4 fragColor;

void main() {
    int localZone = (vWorldPos.z < uZoneSplitZ) ? uZoneNext : uZoneCurrent;
    float tunnelFade = (localZone == 2) ? 0.0 : smoothstep(0.0, 1.2, abs(vWorldPos.z - uZoneSplitZ) + (uZoneCurrent == uZoneNext ? 10.0 : 0.0));
    if (uZoneCurrent != uZoneNext && uZoneNext == 2 && vWorldPos.z < uZoneSplitZ) tunnelFade = 0.0;
    if (uZoneCurrent != uZoneNext && uZoneCurrent == 2 && vWorldPos.z >= uZoneSplitZ) tunnelFade = 0.0;
    if (tunnelFade <= 0.01 || vEdgeFade <= 0.01) discard;

    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(uSunDir);
    float wz = -vWorldPos.z + uRoadScroll;

    if (uVoxelMode > 0.5) {
        // 16x16 Crisp Pixel-Art Reactive Flood Water!
        vec2 wUv = vec2(vWorldPos.x * 0.72, wz * 0.72 - uTime * 0.75);
        vec3 pixCol = texture(uWaterAlbedoTex, wUv).rgb;
        pixCol = mix(pixCol, vec3(0.32, 0.78, 0.98), clamp(vWake * 0.48, 0.0, 0.55));
        pixCol = mix(pixCol, pixCol * 0.36, uBlackout);
        float pxFoam = step(0.42, vFoam);
        vec3 foamCol = mix(vec3(0.95, 0.99, 1.0), vec3(0.46, 0.56, 0.68), uBlackout);
        vec3 col = mix(pixCol, foamCol, pxFoam * 0.88);
        vec2 dp = vWorldPos.xz - uPlayerPos.xz;
        float rSq = dot(dp, dp);
        float repGlow = exp(-rSq * 1.45) * (1.0 - smoothstep(0.0, 1.3, uPlayerPos.y));
        float NdotL = max(dot(normalize(vWaterNormal), L), 0.0);
        vec3 lit = col * (0.62 + 0.45 * NdotL) + uThrusterColor * repGlow * 0.95;
        float camDist = length(uCamPos - vWorldPos);
        float fogFactor = 1.0 - exp(-pow(max(camDist * uFogDensity, 0.0001), 1.55));
        vec3 effectiveFog = mix(vec3(0.76, 0.90, 1.00), vec3(0.06, 0.09, 0.16), max(uBlackout * 0.86, uRain * 0.46));
        float alpha = clamp(uFloodLevel * mix(0.78, 0.96, pxFoam) * vEdgeFade * tunnelFade, 0.0, 0.96);
        fragColor = vec4(mix(lit, effectiveFog, clamp(fogFactor, 0.0, 0.94)), alpha);
        return;
    }

    // Dual-scrolling photorealistic micro-ripple PBR layers
    vec2 wUv1 = vec2(vWorldPos.x * 0.28 + uTime * 0.055, wz * 0.28 - uTime * 0.56);
    vec2 wUv2 = vec2(vWorldPos.x * 0.48 - uTime * 0.08 + 0.31, wz * 0.48 + uTime * 0.32 + 0.47);
    vec3 alb1 = texture(uWaterAlbedoTex, wUv1).rgb;
    vec3 alb2 = texture(uWaterAlbedoTex, wUv2).rgb;
    vec3 n1 = texture(uWaterNormalTex, wUv1).rgb * 2.0 - 1.0;
    vec3 n2 = texture(uWaterNormalTex, wUv2).rgb * 2.0 - 1.0;
    vec3 pbr1 = texture(uWaterPbrTex, wUv1).rgb;
    vec3 pbr2 = texture(uWaterPbrTex, wUv2).rgb;

    // Storm raindrop surface pitting + live concentric repulsor ripples beneath hover-craft
    vec2 rainRip = vec2(
        sin(vWorldPos.x * 13.0 + uTime * 11.0) * cos(wz * 11.5 - uTime * 8.5),
        cos(vWorldPos.x * 12.0 - uTime * 9.5) * sin(wz * 13.5 + uTime * 7.5)
    ) * (uRain * 0.14);

    vec2 dp = vWorldPos.xz - uPlayerPos.xz;
    float rP = sqrt(dot(dp, dp) + 0.0001);
    float repPulse = cos(rP * 24.0 - uTime * 20.0) * exp(-rP * 1.9) * (1.0 - smoothstep(0.05, 1.1, uPlayerPos.y)) * 0.22;
    vec2 repNormal = (dp / rP) * repPulse;

    // Fuse 3D displaced geometric wave normal with fine PBR texture normals!
    vec3 microN = vec3((n1.x + n2.x) * 0.48 + rainRip.x + repNormal.x, 0.0, (n1.y + n2.y) * 0.48 + rainRip.y + repNormal.y);
    vec3 N = normalize(vWaterNormal + microN);

    // Rich marine/stormwater body color + shallow turquoise brightening near wakes & foam
    vec3 bodyCol = mix(alb1, alb2, 0.46) * vec3(0.76, 0.94, 1.06);
    bodyCol = mix(bodyCol, vec3(0.16, 0.56, 0.68), clamp(vWake * 0.55 + vFoam * 0.35, 0.0, 0.65));
    bodyCol = mix(bodyCol, bodyCol * 0.34, uBlackout);

    // Physical Schlick Fresnel sky reflection
    float NdotV = max(dot(N, V), 0.0);
    float fresnel = 0.04 + 0.96 * pow(max(1.0 - NdotV, 0.0001), 4.2);
    vec3 skyRefl = mix(uFogColor * 1.24 + vec3(0.06, 0.11, 0.18), vec3(0.07, 0.14, 0.26), uBlackout);
    skyRefl = mix(skyRefl, vec3(0.32, 0.42, 0.52), uRain * 0.45);
    vec3 col = mix(bodyCol, skyRefl, clamp(fresnel * 0.84, 0.10, 0.88));

    // Churning white seafoam on displaced bow waves, curved Kelvin V-wake crests, splash rings & curbs
    float texFoam = clamp((pbr1.g + pbr2.g) * 0.95 + max(0.0, (n1.x + n2.y) * 0.42), 0.0, 1.0);
    float totalFoam = clamp(vFoam * (0.68 + 0.55 * texFoam) + smoothstep(0.50, 0.88, texFoam) * 0.42, 0.0, 0.96);
    vec3 foamCol = mix(vec3(0.92, 0.97, 1.0), vec3(0.42, 0.52, 0.64), uBlackout);
    col = mix(col, foamCol, totalFoam);

    // Crisp sun glint + dancing Hover-Craft thruster light refracting inside the 3D ripples!
    vec3 H = normalize(L + V);
    float sunGlint = pow(max(dot(N, H), 0.0001), 150.0) * (1.0 - totalFoam * 0.75) * mix(1.35, 0.34, max(uRain * 0.55, uBlackout));
    vec3 emissive = mix(vec3(1.0, 0.95, 0.82), vec3(0.70, 0.84, 1.0), uBlackout) * sunGlint * 0.95;

    float repGlow = exp(-rP * rP * 1.4) * (1.0 - smoothstep(0.0, 1.3, uPlayerPos.y));
    emissive += uThrusterColor * repGlow * (0.55 + 0.45 * max(dot(N, vec3(0.0, 1.0, 0.0)), 0.0)) * 1.15;

    // Twin headlight shimmer racing ahead across displaced flood waves
    float ahead = -(vWorldPos.z - uPlayerPos.z);
    if (ahead > 0.1 && ahead < 16.0) {
        float spread = 0.28 + ahead * 0.11;
        float cone = (1.0 - smoothstep(0.0, spread, abs(vWorldPos.x - uPlayerPos.x))) * (1.0 - smoothstep(0.5, 16.0, ahead));
        emissive += vec3(0.92, 0.97, 1.0) * cone * (0.35 + 0.65 * max(N.z, 0.0)) * 0.62;
    }

    float NdotL = max(dot(N, L), 0.0);
    vec3 lit = col * (0.48 + 0.62 * NdotL) + emissive;

    float camDist = length(uCamPos - vWorldPos);
    float fogFactor = 1.0 - exp(-pow(max(camDist * uFogDensity, 0.0001), 1.55));
    vec3 effectiveFog = mix(uFogColor, vec3(0.06, 0.09, 0.16), max(uBlackout * 0.86, uRain * 0.46));
    vec3 finalRgb = mix(lit, effectiveFog, clamp(fogFactor, 0.0, 0.94));

    float alpha = clamp(uFloodLevel * mix(0.72, 0.96, max(fresnel, totalFoam)) * vEdgeFade * tunnelFade, 0.0, 0.96);
    fragColor = vec4(finalRgb, alpha);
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
