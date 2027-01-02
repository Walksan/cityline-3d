#pragma once

#include <GLES3/gl3.h>
#include <cmath>
#include <cstring>
#include <algorithm>
#include "math3d.hpp"
#include "shaders.hpp"
#include "mesh_gen.hpp"
#include "particle_system.hpp"
#include "voxel_textures.hpp"

#ifndef GL_TEXTURE_MAX_ANISOTROPY_EXT
#define GL_TEXTURE_MAX_ANISOTROPY_EXT 0x84FE
#endif
#ifndef GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT
#define GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT 0x84FF
#endif

namespace cityline {

/**
 * Native C++20 Multi-Pass OpenGL ES 3.0 PBR Engine:
 * - 13 Full 1024x1024 PBR Material Sets (39 textures: Albedo + Normal + Roughness/Emissive/AO)
 * - 6 Seamless District Zones + 7 Building Archetypes + 12 Obstacle Types + Natural Disasters
 * - Hardware Trilinear Mipmaps + Anisotropic Filtering (up to 8x)
 * - Offscreen HDR Scene FBO + Ping-Pong Gaussian Bloom + ACES Filmic Composite + Speed Warp
 * - 600-particle zero-GC C++ physics pool
 */
class NativeCityRenderer {
public:
    static constexpr int kTexSlots = 13; // 0=asphalt, 1=sidewalk, 2..8=7 cities, 9=craft_hull, 10=container_steel, 11=park_grass, 12=water_ocean
    static constexpr int kCraftHullSlot = 9;
    static constexpr int kContainerSlot = 10;
    static constexpr int kGrassSlot = 11;
    static constexpr int kWaterSlot = 12;

    void onSurfaceCreated() {
        glEnable(GL_DEPTH_TEST);
        glDepthFunc(GL_LEQUAL);
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glDisable(GL_CULL_FACE);

        // Query GPU anisotropic filtering support for crisp receding streets & facades
        const char* exts = reinterpret_cast<const char*>(glGetString(GL_EXTENSIONS));
        if (exts && std::strstr(exts, "GL_EXT_texture_filter_anisotropic") != nullptr) {
            glGetFloatv(GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT, &maxAniso_);
            maxAniso_ = std::min(maxAniso_, 8.0f);
        } else {
            maxAniso_ = 1.0f;
        }

        skyProg_ = shaders::linkProgram(shaders::kQuadVert, shaders::kSkyFrag);
        worldProg_ = shaders::linkProgram(shaders::kWorldVert, shaders::kWorldFrag);
        floodProg_ = shaders::linkProgram(shaders::kFloodVert, shaders::kFloodFrag);
        bloomExtractProg_ = shaders::linkProgram(shaders::kQuadVert, shaders::kBloomExtractFrag);
        blurProg_ = shaders::linkProgram(shaders::kQuadVert, shaders::kBlurFrag);
        compositeProg_ = shaders::linkProgram(shaders::kQuadVert, shaders::kCompositeFrag);

        meshes_.init();
        voxelTex_.init();
        particles_.reset();
        debris_.reset();
        std::memset(wakeTrail_, 0, sizeof(wakeTrail_));
        std::memset(splashRings_, 0, sizeof(splashRings_));
        wakeSampleTimer_ = 0.0f;
        splashCursor_ = 0;
        cacheUniforms();
        texturesReady_ = false;
    }

    void onSurfaceChanged(int w, int h) {
        viewW_ = std::max(1, w);
        viewH_ = std::max(1, h);
        glViewport(0, 0, viewW_, viewH_);
        rebuildPostFbos();
    }

    /**
     * Uploads a decoded 1024x1024 RGBA8888 texture directly into OpenGL ES 3.0 VRAM
     * with hardware mipmaps and anisotropic filtering.
     * channelKind: 0 = Albedo, 1 = Normal, 2 = PBR (R=Roughness, G=Emissive, B=AO)
     */
    void uploadTexture(int slot, int channelKind, int w, int h, const uint8_t* rgbaPixels) {
        if (slot < 0 || slot >= kTexSlots || channelKind < 0 || channelKind > 2 || !rgbaPixels) return;
        GLuint& texId = (channelKind == 0) ? texAlbedo_[slot]
                      : (channelKind == 1) ? texNormal_[slot]
                                           : texPbr_[slot];
        if (texId == 0) {
            glGenTextures(1, &texId);
        }
        glBindTexture(GL_TEXTURE_2D, texId);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, rgbaPixels);
        glGenerateMipmap(GL_TEXTURE_2D);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        if (maxAniso_ > 1.0f) {
            glTexParameterf(GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY_EXT, maxAniso_);
        }
        glBindTexture(GL_TEXTURE_2D, 0);

        if (slot == kTexSlots - 1 && channelKind == 2) {
            texturesReady_ = true;
        }
    }

    void destroy() {
        destroyPostFbos();
        destroyTextures();
        voxelTex_.destroy();
        meshes_.destroy();
        if (skyProg_) glDeleteProgram(skyProg_);
        if (worldProg_) glDeleteProgram(worldProg_);
        if (floodProg_) glDeleteProgram(floodProg_);
        if (bloomExtractProg_) glDeleteProgram(bloomExtractProg_);
        if (blurProg_) glDeleteProgram(blurProg_);
        if (compositeProg_) glDeleteProgram(compositeProg_);
        skyProg_ = worldProg_ = floodProg_ = bloomExtractProg_ = blurProg_ = compositeProg_ = 0;
    }

    void emitEventBurst(int burstKind, float x, float y, float z, int colA, int colB) {
        if (burstKind == 1) {
            particles_.emitBurst(x, y, -z, 26, colA, colB, 5.2f, true);
        } else if (burstKind == 2) {
            particles_.emitBurst(x, y, -z, 40, 0xFFFFB703, 0xFF2EC4B6, 6.0f, true);
        } else {
            particles_.emitBurst(x, y, -z, 10, 0xFFFFD43B, 0xFFFFF5CC, 3.4f, true);
        }
    }

    void emitPhysicsImpact(
        int kind, float x, float y, float z,
        float vx, float vy, float vz,
        int colA, int colB
    ) {
        float glZ = -z;
        float glVz = -vz;
        if (kind == 0) {
            debris_.emitCraftWreck(x, y, glZ, vx, vy, glVz, colA, colB, particles_);
        } else if (kind == 1) {
            debris_.emitObstacleSmash(x, y, glZ, vx, vy, glVz, colA, colB, particles_);
        } else if (kind == 2) {
            debris_.emitBounceSparks(x, y, glZ, vx, glVz, colA, colB, particles_);
        } else if (kind == 4) {
            debris_.emitBuildingCollapse(x, y, glZ, vx, vy, glVz, colA, colB, particles_);
        } else if (kind == 5) {
            float str = std::clamp(vy * 0.25f, 0.7f, 1.55f);
            pushSplashRing(x, glZ, str);
            particles_.emitWaterSplash(x, y, glZ, vx, vy, glVz, str, lastQuality_);
        } else if (kind == 6) {
            debris_.emitBuildingCrack(x, y, glZ, colA, colB, particles_);
        } else if (kind == 7) {
            particles_.emitBurst(x, y, glZ, 48, colA, colB, 7.2f, false);
        } else {
            debris_.emitSteamBlast(x, y, glZ, colA, colB, particles_);
        }
    }

    int activeParticleCount() const { return particles_.activeCount; }

    void renderFrame(
        const float* header,
        const int* palette,
        const float* buildings, int bCount,
        const float* props, int pCount,
        const float* obstacles, int oCount,
        const float* coins, int cCount,
        const float* powerUps, int puCount,
        const float* ramps, int rCount,
        const float* rings, int ringCount,
        float* outGateProj
    ) {
        const float dt               = header[0];
        const float worldTime        = header[1];
        const float roadScroll       = header[2];
        const float speed            = header[3];
        const float playerX          = header[4];
        const float playerY          = header[5];
        const float playerZ          = header[6];
        const float bankAngle        = header[7];
        const float pitchAngle       = header[8];
        const float hoverPhase       = header[9];
        const int   isSliding        = static_cast<int>(header[10]);
        const int   shieldCount      = static_cast<int>(header[11]);
        const int   hasTurbo         = static_cast<int>(header[12]);
        const float invulnTimer      = header[13];
        const int   craftStyle       = std::clamp(static_cast<int>(header[14]), 0, 3);
        const int   cityId           = std::clamp(static_cast<int>(header[15]), 0, 6);
        const int   quality          = std::clamp(static_cast<int>(header[16]), 0, 2);
        const int   cameraMode       = std::clamp(static_cast<int>(header[17]), 0, 2);
        const float rainIntensity    = header[18];
        const float blackout         = header[19];
        const float shakeIntensity   = header[20];
        const float flashAlpha       = header[21];
        const float floodLevel       = std::clamp(header[22], 0.0f, 1.0f);
        const int   flashColor       = palette[23];
        const float transitGateZ     = header[23];
        const float borderGateZ      = header[24];
        const float borderSpread     = header[25];
        const int   borderOpened     = static_cast<int>(header[26]);
        const int   droneActive      = static_cast<int>(header[27]);
        const float droneX           = header[28];
        const float droneY           = header[29];
        const float droneZ           = header[30];
        const int   isPlaying        = static_cast<int>(header[31]);
        const int   hangarActive     = static_cast<int>(header[32]);
        const int   hangarCraftStyle = std::clamp(static_cast<int>(header[33]), 0, 3);
        const float hangarYawDeg     = header[34];
        const int   bossActive       = static_cast<int>(header[35]);
        const float bossX            = header[36];
        const float bossY            = header[37];
        const float bossZ            = header[38];
        const float bossLockTimer    = header[39];
        const float bossTargetLaneX  = header[40];
        const int   zoneCurrent      = std::clamp(static_cast<int>(header[41]), 0, 5);
        const int   zoneNext         = std::clamp(static_cast<int>(header[42]), 0, 5);
        const float zoneTransZ       = header[43];
        const int   crashActive      = static_cast<int>(header[44]);
        const float crashX           = header[45];
        const float crashY           = header[46];
        const float crashZ           = header[47];
        const float crashPitch       = header[48];
        const float crashYaw         = header[49];
        const float crashRoll        = header[50];
        const float crashElapsed     = header[51];
        const float crashTimeScale   = std::clamp(header[52], 0.1f, 1.0f);
        const float crashVx          = header[53];
        const float crashVz          = header[54];
        const float earthquakeLevel  = std::clamp(header[55], 0.0f, 1.0f);
        const int   universeId       = std::clamp(static_cast<int>(header[56]), 0, 1);
        const bool  isVoxel          = (universeId == 1) && voxelTex_.ready;
        const float voxelModeF       = isVoxel ? 1.0f : 0.0f;
        const float portalZ          = header[57];
        const int   portalTargetUni  = std::clamp(static_cast<int>(header[58]), 0, 1);
        const float portalWarp       = std::clamp(header[59], 0.0f, 1.0f);
        const int   ghostActive      = static_cast<int>(header[60]);
        const float ghostX           = header[61];
        const float ghostY           = header[62];
        const float ghostZ           = header[63];
        const float ghostBank        = header[64];
        const int   ghostSliding     = static_cast<int>(header[65]);
        const int   ghostCraftStyle  = std::clamp(static_cast<int>(header[66]), 0, 3);

        const int   thrusterHex      = palette[24];
        const int   hangarThrustHex  = palette[25];
        const int   hullTintHex      = palette[26];
        const int   hangarHullHex    = palette[27];
        lastQuality_ = quality;

        float physDt = (crashActive > 0) ? (dt * crashTimeScale) : dt;
        float physSpeed = (hangarActive == 0 && (isPlaying > 0 || crashActive > 0)) ? speed : 0.0f;

        // Advance reactive 3D flood wake trail & circular splash shockwave rings
        float wakeShiftZ = physSpeed * physDt * 0.42f;
        for (int i = 0; i < 12; ++i) {
            if (wakeTrail_[i].intensity > 0.005f) {
                wakeTrail_[i].z += wakeShiftZ;
                wakeTrail_[i].halfW += physDt * 1.15f;
                wakeTrail_[i].intensity *= std::exp(-physDt * 1.45f);
                if (wakeTrail_[i].z > 4.5f) wakeTrail_[i].intensity = 0.0f;
            }
        }
        for (int k = 0; k < 4; ++k) {
            if (splashRings_[k].strength > 0.01f) {
                splashRings_[k].age += physDt;
                splashRings_[k].z += wakeShiftZ * 0.85f;
                if (splashRings_[k].age > 1.85f) splashRings_[k].strength = 0.0f;
            }
        }

        if (isPlaying > 0 && hangarActive == 0 && crashActive == 0) {
            particles_.emitThrusterStream(playerX, playerY, -playerZ, bankAngle, thrusterHex, hasTurbo > 0, quality);
            if (floodLevel > 0.08f && zoneCurrent != 2) {
                if (playerY < 0.65f) {
                    wakeSampleTimer_ += physDt;
                    if (wakeSampleTimer_ >= 0.038f) {
                        wakeSampleTimer_ = 0.0f;
                        for (int i = 11; i > 0; --i) wakeTrail_[i] = wakeTrail_[i - 1];
                        float altFactor = std::clamp(1.0f - playerY / 0.65f, 0.0f, 1.0f);
                        float skimBoost = (isSliding > 0) ? 1.45f : 1.0f;
                        wakeTrail_[0] = {playerX, -playerZ + 0.16f, altFactor * skimBoost, 0.22f};
                    }
                }
                if (playerY < 0.55f) {
                    particles_.emitWaterWake(playerX, 0.08f, -playerZ, bankAngle, floodLevel, isSliding > 0, quality);
                }
            }
        } else if (crashActive > 0 && crashElapsed < 2.2f) {
            particles_.emitCrashTrail(crashX, crashY, -crashZ, crashVx, -crashVz, quality);
        }
        particles_.update(physDt, physSpeed);
        debris_.update(physDt, physSpeed, particles_);

        const bool useBloomPipeline = (quality >= 1) && fboReady_;
        if (useBloomPipeline) {
            glBindFramebuffer(GL_FRAMEBUFFER, sceneFbo_);
            glViewport(0, 0, viewW_, viewH_);
        } else {
            glBindFramebuffer(GL_FRAMEBUFFER, 0);
            glViewport(0, 0, viewW_, viewH_);
        }

        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

        // 1. Sky Dome (Photorealistic Earth Sky vs 16x16 Voxel Square Sun & Cube Clouds!)
        drawSkyDome(palette, hangarActive > 0 ? 0.0f : (crashActive > 0 ? crashX : playerX), rainIntensity, blackout, worldTime, voxelModeF);

        // 2. Dynamic 3D Camera (Hangar Showroom vs Cinematic Crash Cam vs Chase Gameplay)
        float aspect = static_cast<float>(viewW_) / static_cast<float>(viewH_);
        float speedNorm = std::clamp((speed - 18.8f) / 18.5f, 0.0f, 1.0f);

        float camX, camY, camZ;
        Mat4 proj, view;
        if (hangarActive > 0) {
            proj = Mat4::perspective(44.0f, aspect, 0.25f, 135.0f);
            camX = 0.0f;
            camY = 1.06f;
            camZ = -0.68f;
            // Frame the turntable craft cleanly in the upper-middle transparent Hangar showcase window
            view = Mat4::lookAt(
                {camX, camY, camZ},
                {0.0f, 0.24f, -3.20f},
                {0.0f, 1.0f, 0.0f}
            );
        } else if (crashActive > 0) {
            float t = std::clamp(crashElapsed * 2.0f, 0.0f, 1.0f);
            float fov = 58.0f + (1.0f - t) * 7.0f;
            proj = Mat4::perspective(fov, aspect, 0.30f, 135.0f);
            float shakeAmp = shakeIntensity * 0.16f;
            float shakeX = (shakeAmp > 0.002f) ? std::sin(worldTime * 58.0f) * shakeAmp : 0.0f;
            float shakeY = (shakeAmp > 0.002f) ? std::cos(worldTime * 64.0f) * shakeAmp * 0.7f : 0.0f;
            float orbit = crashElapsed * 0.45f;
            float targetGlZ = -crashZ;
            camX = crashX * 0.60f + std::sin(orbit) * (1.25f * t) + shakeX;
            camY = 1.92f - 0.46f * t + crashY * 0.42f + shakeY;
            camZ = targetGlZ + 2.95f + 0.90f * t;
            view = Mat4::lookAt(
                {camX, camY, camZ},
                {crashX, crashY + 0.22f, targetGlZ},
                {0.0f, 1.0f, 0.0f}
            );
        } else {
            float turboFov = (hasTurbo > 0) ? 10.0f : 0.0f;
            float baseFov = (cameraMode == 0) ? (59.0f + speedNorm * 7.5f + turboFov)
                          : (cameraMode == 1) ? (67.0f + turboFov * 0.7f)
                                              : (56.0f + speedNorm * 4.0f);
            proj = Mat4::perspective(baseFov, aspect, 0.35f, 135.0f);

            float shakeAmp = shakeIntensity * 0.14f;
            float shakeX = (shakeAmp > 0.002f) ? std::sin(worldTime * 54.0f) * shakeAmp : 0.0f;
            float shakeY = (shakeAmp > 0.002f) ? std::cos(worldTime * 61.0f) * shakeAmp * 0.7f : 0.0f;

            camX = playerX * 0.42f + shakeX;
            camY = 2.08f + playerY * 0.42f + shakeY;
            camZ = 0.28f;
            float lookY = 0.92f + playerY * 0.22f;
            if (cameraMode == 1) {
                camY = 1.50f + playerY * 0.48f + shakeY;
                camZ = -0.35f;
                lookY = 0.80f + playerY * 0.28f;
            } else if (cameraMode == 2) {
                camY = 2.86f + playerY * 0.34f + shakeY;
                camZ = 1.05f;
                lookY = 0.98f + playerY * 0.18f;
            }
            float rollRad = (cameraMode == 0) ? (-bankAngle * 0.062f) : 0.0f;
            view = Mat4::lookAt(
                {camX, camY, camZ},
                {camX * 0.45f, lookY, -24.0f},
                {std::sin(rollRad), std::cos(rollRad), 0.0f}
            );
        }
        vp_ = mul(proj, view);

        // 3. Bind PBR World Shader & Environment Uniforms
        glUseProgram(worldProg_);
        glUniform1i(uUseTextures_, texturesReady_ ? 1 : 0);
        glUniform1i(uAlbedoTex_, 0);
        glUniform1i(uNormalTex_, 1);
        glUniform1i(uPbrTex_, 2);
        glUniform1i(uSideAlbedoTex_, 3);
        glUniform1i(uSideNormalTex_, 4);
        glUniform1i(uSidePbrTex_, 5);
        glUniform1i(uGrassAlbedoTex_, 6);
        glUniform1i(uGrassNormalTex_, 7);
        glUniform1i(uGrassPbrTex_, 8);
        glUniform1i(uWaterAlbedoTex_, 9);
        glUniform1i(uWaterNormalTex_, 10);
        glUniform1i(uWaterPbrTex_, 11);

        glUniform3f(uCamPos_, camX, camY, camZ);
        glUniform3f(uSunDir_, 0.48f, 0.78f, 0.38f);
        setUniformColor3(uFogColor_, palette[2]);
        glUniform1f(uFogDensity_, 0.0110f);
        glUniform1f(uRoadScroll_, roadScroll);
        glUniform1f(uRain_, rainIntensity);
        glUniform1f(uBlackout_, blackout);
        glUniform1f(uFloodLevel_, hangarActive > 0 ? 0.0f : floodLevel);
        glUniform1f(uEarthquake_, hangarActive > 0 ? 0.0f : earthquakeLevel);
        if (hangarActive > 0) {
            glUniform3f(uPlayerPos_, 0.0f, 0.46f, -3.20f);
            setUniformColor3(uThrusterColor_, hangarThrustHex);
            glUniform1i(uZoneCurrent_, 0);
            glUniform1i(uZoneNext_, 0);
            glUniform1f(uZoneSplitZ_, -999.0f);
        } else {
            glUniform3f(uPlayerPos_, playerX, playerY, -playerZ);
            setUniformColor3(uThrusterColor_, hasTurbo > 0 ? 0xFFFF9F1C : thrusterHex);
            glUniform1i(uZoneCurrent_, zoneCurrent);
            glUniform1i(uZoneNext_, zoneNext);
            glUniform1f(uZoneSplitZ_, -zoneTransZ);
        }
        glUniform1f(uWorldTime_, worldTime);
        glUniform1f(uVoxelMode_, voxelModeF);
        setUniformColor3(uWinLit_, palette[10]);
        setUniformColor3(uAsphalt_, palette[15]);
        setUniformColor3(uSidewalk_, palette[13]);
        setUniformColor3(uCurb_, palette[14]);
        setUniformColor3(uLane_, palette[17]);

        // 4. 3D Textured Avenue (Photorealistic Earth PBR vs 16x16 Crisp Pixel-Art Voxel Terrain!)
        if (isVoxel) {
            bindVoxelRoadTextures();
        } else {
            bindPrimaryPbrSlot(0);
            bindSecondaryPbrSlot(1);
            bindTertiaryPbrSlot(kGrassSlot);
            bindQuaternaryPbrSlot(kWaterSlot);
        }
        drawMesh(meshes_.roadPlane, Mat4::identity(), 2, 0xFFFFFFFF);

        // 5. 3D Iconic Horizon Landmark
        int cityTexSlot = 2 + cityId;
        if (isVoxel) {
            drawVoxelLandmark(worldTime);
        } else {
            bindPrimaryPbrSlot(cityTexSlot);
            drawLandmark(cityId, palette, worldTime);
        }

        // 6. 6 Seamless District Zones + 7 Building Archetypes / Voxel Structures + 3-Stage Earthquake Collapse (Stride 14)!
        for (int i = 0; i < bCount; ++i) {
            const float* b = buildings + i * 14;
            float bx = b[0], bz = b[1], bw = b[2], bh = b[3], bd = b[4];
            int variant = static_cast<int>(b[5]);
            int hasAwning = static_cast<int>(b[6]);
            int bZone = std::clamp(static_cast<int>(b[7]), 0, 5);
            int arch = static_cast<int>(b[8]);
            float cAngle = b[9], cPitch = b[10], cSink = b[11];
            int cMode = static_cast<int>(b[12]);
            float cShakeX = b[13];
            if (bz < -3.5f || bz > 88.0f) continue;

            // Keep Bridge & Tunnel structural segments intact even on Low quality
            if (quality == 0 && bZone != 1 && bZone != 2 && (i % 2 != 0)) continue;

            bool isCollapsing = (std::abs(cAngle) > 0.05f || std::abs(cPitch) > 0.05f || cSink > 0.005f || std::abs(cShakeX) > 0.002f);
            float sideSign = (bx < 0.0f) ? -1.0f : 1.0f;
            float glZ = -bz;
            bool drawStumpCap = false;
            float stumpH = 0.0f;

            if (isCollapsing) {
                if (cMode == 0 && cSink > 0.1f) {
                    // Snapped lower sidewalk stump after upper building trunk breaks free onto the road!
                    float stumpRatio = std::clamp(1.0f - cSink / std::max(bh, 1.0f), 0.28f, 1.0f);
                    stumpH = bh * stumpRatio;
                    bldgXform_ = mul(Mat4::translate(bx + cShakeX, 0.0f, glZ),
                                 mul(Mat4::rotateZ(cAngle * 0.25f),
                                 mul(Mat4::scale(1.0f, stumpRatio, 1.0f), Mat4::translate(-bx, 0.0f, -glZ))));
                    drawStumpCap = true;
                } else if (cMode == 2) {
                    // Vertical pancake implosion
                    bldgXform_ = mul(Mat4::translate(bx + cShakeX, -cSink, glZ),
                                 mul(Mat4::rotateZ(cAngle), Mat4::translate(-bx, 0.0f, -glZ)));
                } else {
                    // Outward topple (cMode == 1) or Phase 1 shudder pivoted cleanly at the true base edge!
                    float pivotX = (cMode == 1) ? (bx + sideSign * (bw * 0.48f)) : (bx - sideSign * (bw * 0.48f));
                    bldgXform_ = mul(Mat4::translate(pivotX + cShakeX, 0.0f, glZ),
                                 mul(Mat4::rotateZ(cAngle),
                                 mul(Mat4::rotateX(cPitch), Mat4::translate(-pivotX, 0.0f, -glZ))));
                }
                applyBldgXform_ = true;
            } else {
                applyBldgXform_ = false;
            }

            if (isVoxel) {
                drawVoxelSegment(bx, bz, bw, bh, bd, variant, bZone, arch, quality, worldTime);
            } else {
                switch (bZone) {
                    case 1:
                        drawBridgeSegment(bx, bz, bd, arch, palette, quality, worldTime);
                        break;
                    case 2:
                        drawTunnelSegment(bx, bz, bd, arch, palette, quality, blackout, worldTime);
                        break;
                    case 3:
                        drawHarborSegment(bx, bz, bw, bh, bd, variant, arch, palette, quality, worldTime);
                        bindPrimaryPbrSlot(cityTexSlot);
                        break;
                    case 4:
                        drawParkSegment(bx, bz, bw, bh, bd, arch, cityId, palette, quality);
                        bindPrimaryPbrSlot(cityTexSlot);
                        break;
                    case 5:
                        drawBazaarSegment(bx, bz, bw, bh, bd, variant, arch, palette, quality, worldTime);
                        break;
                    default:
                        drawDowntownBuilding(bx, bz, bw, bh, bd, variant, hasAwning, arch, cityId, palette, quality, blackout, worldTime);
                        break;
                }
            }
            applyBldgXform_ = false;

            if (drawStumpCap) {
                if (isVoxel) {
                    bindVoxelTex(VoxelTextureSet::kCobble);
                    drawMesh(meshes_.unitBox, trsBox(bx, stumpH - 0.12f, glZ, bw * 1.02f, 0.24f, bd * 0.96f), 9, 0xFFFFFFFF);
                } else {
                    // Jagged broken concrete rim & twisted steel rebar atop the snapped sidewalk stump!
                    drawMesh(meshes_.unitBox, trsBox(bx, stumpH - 0.08f, glZ, bw * 1.04f, 0.16f, bd * 0.96f), 0, 0xFF525B66);
                    for (int r = -1; r <= 1; ++r) {
                        Mat4 rb = mul(Mat4::translate(bx + r * (bw * 0.24f), stumpH + 0.04f, glZ + r * 0.4f),
                                  mul(Mat4::rotateZ(-sideSign * (24.0f + r * 9.0f)), Mat4::scale(0.055f, 0.62f, 0.055f)));
                        drawMesh(meshes_.unitBox, rb, 0, 0xFF2B3440);
                    }
                }
            }
        }
        applyBldgXform_ = false;

        // 7. Zone-Specific 3D Street Props (Earth Props vs 16x16 Voxel Oak Trees & Torches!)
        if (quality >= 1) {
            for (int i = 0; i < pCount; ++i) {
                const float* p = props + i * 3;
                float px = p[0], pz = p[1];
                int propKind = static_cast<int>(p[2]);
                if (pz < 0.5f || pz > 68.0f || propKind == 6) continue;
                float glZ = -pz;
                float inward = (px < 0.0f) ? 1.0f : -1.0f;

                if (isVoxel) {
                    if (propKind == 1 || propKind == 2) {
                        // Chunky 16x16 Voxel Oak / Pine Tree
                        bindVoxelTex(VoxelTextureSet::kBark);
                        drawMesh(meshes_.unitBox, trsBox(px, 0.0f, glZ, 0.26f, 0.92f, 0.26f), 9, 0xFFFFFFFF);
                        bindVoxelTex(VoxelTextureSet::kLeaves);
                        drawMesh(meshes_.unitBox, trsBox(px, 0.88f, glZ, 0.88f, 0.58f, 0.88f), 9, 0xFFFFFFFF);
                        drawMesh(meshes_.unitBox, trsBox(px, 1.44f, glZ, 0.56f, 0.42f, 0.56f), 9, 0xFFFFFFFF);
                    } else {
                        // Wooden Fence Post + Flickering Pixel Torch!
                        bindVoxelTex(VoxelTextureSet::kPlanks);
                        drawMesh(meshes_.unitBox, trsBox(px, 0.0f, glZ, 0.14f, 1.38f, 0.14f), 9, 0xFFFFFFFF);
                        drawMesh(meshes_.unitBox, trsBox(px + inward * 0.14f, 1.30f, glZ, 0.30f, 0.10f, 0.10f), 9, 0xFFFFFFFF);
                        int flameC = (std::sin(worldTime * 16.0f + pz) > 0.0f) ? static_cast<int>(0xFFFFD43Bu) : static_cast<int>(0xFFFF8C1Au);
                        drawMesh(meshes_.unitBox, trsBox(px + inward * 0.24f, 1.40f, glZ, 0.14f, 0.18f, 0.14f), 3, flameC);
                    }
                    continue;
                }

                if (propKind == 1) {
                    // Oak tree
                    drawMesh(meshes_.cylinder, trsBox(px, 0.0f, glZ, 0.11f, 0.85f, 0.11f), 0, 0xFF6B4F3B);
                    int leafCol = (cityId == 4 || cityId == 6) ? 0xFF5A8F4A : 0xFF3E8E5A;
                    drawMesh(meshes_.octaSphere, trsBox(px, 1.06f, glZ, 0.58f, 0.62f, 0.58f), 0, leafCol);
                } else if (propKind == 2) {
                    // Multi-tier pine tree
                    drawMesh(meshes_.cylinder, trsBox(px, 0.0f, glZ, 0.10f, 0.65f, 0.10f), 0, 0xFF5B3F2E);
                    drawMesh(meshes_.pyramid, trsBox(px, 0.55f, glZ, 0.62f, 0.78f, 0.62f), 0, 0xFF286646);
                    drawMesh(meshes_.pyramid, trsBox(px, 1.05f, glZ, 0.44f, 0.68f, 0.44f), 0, 0xFF327C55);
                } else if (propKind == 3) {
                    // Harbor heavy bollard + industrial floodlight mast
                    drawMesh(meshes_.cylinder, trsBox(px, 0.0f, glZ, 0.18f, 0.40f, 0.18f), 0, 0xFF3E4A56);
                    drawMesh(meshes_.cylinder, trsBox(px, 0.36f, glZ, 0.22f, 0.08f, 0.22f), 0, 0xFFE9A825);
                    if (i % 2 == 0) {
                        drawMesh(meshes_.cylinder, trsBox(px, 0.0f, glZ + 0.4f, 0.06f, 2.05f, 0.06f), 0, 0xFF2B3540);
                        drawMesh(meshes_.unitBox, trsBox(px + inward * 0.12f, 2.00f, glZ + 0.4f, 0.28f, 0.10f, 0.18f), 3, 0xFFFFF3C8);
                    }
                } else if (propKind == 4) {
                    // Bazaar warm lantern post
                    drawMesh(meshes_.cylinder, trsBox(px, 0.0f, glZ, 0.06f, 1.62f, 0.06f), 0, 0xFF4A3628);
                    drawMesh(meshes_.unitBox, trsBox(px + inward * 0.14f, 1.58f, glZ, 0.30f, 0.05f, 0.05f), 0, 0xFF4A3628);
                    drawMesh(meshes_.octaSphere, trsBox(px + inward * 0.25f, 1.44f, glZ, 0.18f, 0.22f, 0.18f), 3, 0xFFFFB740);
                } else if (propKind == 5) {
                    // Sleek steel bridge mast lamp
                    drawMesh(meshes_.cylinder, trsBox(px, 0.0f, glZ, 0.05f, 1.95f, 0.05f), 0, 0xFF3D4A59);
                    drawMesh(meshes_.unitBox, trsBox(px + inward * 0.18f, 1.92f, glZ, 0.36f, 0.05f, 0.07f), 0, 0xFF3D4A59);
                    drawMesh(meshes_.octaSphere, trsBox(px + inward * 0.32f, 1.86f, glZ, 0.14f, 0.09f, 0.14f), 3, 0xFFE6F4FF);
                } else {
                    // Classic downtown streetlamp
                    drawMesh(meshes_.cylinder, trsBox(px, 0.0f, glZ, 0.06f, 1.66f, 0.06f), 0, palette[21]);
                    drawMesh(meshes_.unitBox, trsBox(px + inward * 0.16f, 1.62f, glZ, 0.34f, 0.05f, 0.05f), 0, palette[21]);
                    drawMesh(meshes_.octaSphere, trsBox(px + inward * 0.28f, 1.56f, glZ, 0.13f, 0.10f, 0.13f), 3, palette[10]);
                }
            }
        }

        // 8. Bind Aerospace Titanium & Carbon-Fiber Hull PBR Set (Slot 9)
        bindPrimaryPbrSlot(kCraftHullSlot);

        for (int i = 0; i < 9; ++i) outGateProj[i] = -1.0f;

        if (hangarActive > 0) {
            // === INTERACTIVE 360-DEGREE 3D HANGAR SHOWCASE TURNTABLE ===
            drawHangarShowcase(hangarCraftStyle, hangarYawDeg, hangarThrustHex, hangarHullHex, worldTime);
        } else {
            // 8a. 3D Sloped Launch Ramps (Stepped Pixel Oak/Gold Stairs in Block Universe!)
            for (int i = 0; i < rCount; ++i) {
                const float* rm = ramps + i * 5;
                float rx = rm[0], rz = rm[1], hw = rm[2], rh = rm[3], rl = rm[4];
                if (rz < -2.5f || rz > 84.0f) continue;
                float glZ = -rz;
                if (isVoxel) {
                    bindVoxelTex(VoxelTextureSet::kPlanks);
                    for (int st = 0; st < 4; ++st) {
                        float stepH = rh * (static_cast<float>(st + 1) * 0.25f);
                        float stepZ = glZ + rl * 0.375f - st * (rl * 0.25f);
                        drawMesh(meshes_.unitBox, trsBox(rx, 0.0f, stepZ, hw * 2.0f, stepH, rl * 0.26f), 9, 0xFFFFFFFF);
                    }
                    bool pulse = (std::sin(worldTime * 8.0f + rz * 0.4f) > 0.0f);
                    drawMesh(meshes_.unitBox, trsBox(rx, rh + 0.02f, glZ - rl * 0.46f, hw * 1.92f, 0.08f, 0.16f), 3, pulse ? 0xFF22E58A : 0xFFFFD43B);
                    bindPrimaryPbrSlot(kCraftHullSlot);
                } else {
                    drawMesh(meshes_.rampMesh, trsBox(rx, 0.0f, glZ, hw * 2.0f, rh, rl), 4, 0xFFFFFFFF);
                    // Glowing launch lip strip at the elevated exit edge
                    bool pulse = (std::sin(worldTime * 8.0f + rz * 0.4f) > 0.0f);
                    int stripCol = pulse ? 0xFF38BDF8 : 0xFFFFB703;
                    drawMesh(meshes_.unitBox, trsBox(rx, rh + 0.02f, glZ - rl * 0.48f, hw * 1.85f, 0.06f, 0.12f), 3, stripCol);
                }
            }

            // 8b. All 12 Obstacle Types with Full 3D Rigid-Body Physics Transform (Stride 14)
            static constexpr uint32_t kContCols[4] = {0xFFC83E37u, 0xFF1D6F8Au, 0xFFD98A2Bu, 0xFF2B4C6Fu};
            for (int i = 0; i < oCount; ++i) {
                const float* o = obstacles + i * 14;
                int kind = static_cast<int>(o[0]);
                float ox = o[1], oz = -o[2], hw = o[3], oh = o[4], bottomClear = o[5], od = o[6];
                int colorVar = static_cast<int>(o[7]);
                float extra = o[8];
                float py = o[9], rotX = o[10], rotY = o[11], rotZ = o[12];
                float extra2 = o[13];
                if (o[2] < -4.5f || o[2] > 88.0f) continue;

                bool tumbling = (py > 0.001f || std::abs(rotX) + std::abs(rotY) + std::abs(rotZ) > 0.05f);
                if (tumbling) {
                    float pivotY = oh * 0.5f;
                    obsXform_ = mul(Mat4::translate(ox, py + pivotY, oz),
                                mul(Mat4::rotateY(rotY),
                                mul(Mat4::rotateX(rotX),
                                mul(Mat4::rotateZ(rotZ), Mat4::translate(-ox, -pivotY, -oz)))));
                } else {
                    obsXform_ = Mat4::identity();
                }
                float shadowScale = std::clamp(1.0f - py * 0.22f, 0.25f, 1.0f);

                if (kind == 0 || kind == 3) {
                    int vCol = (colorVar == 0) ? palette[18] : palette[19];
                    drawMesh(meshes_.octaSphere, trsBox(ox, 0.015f, oz, hw * 2.25f * shadowScale, 0.01f, od * 1.08f * shadowScale), 3, 0x77000000);
                    drawObsMesh(meshes_.cityVehicle, trsBox(ox, 0.0f, oz, hw * 2.0f, oh, od), 4, vCol);
                    float fz = oz + od * 0.51f;
                    drawObsMesh(meshes_.unitBox, trsBox(ox - hw * 0.62f, oh * 0.34f, fz, 0.095f, 0.085f, 0.04f), 3, 0xFFFFF6C8);
                    drawObsMesh(meshes_.unitBox, trsBox(ox + hw * 0.62f, oh * 0.34f, fz, 0.095f, 0.085f, 0.04f), 3, 0xFFFFF6C8);
                } else if (kind == 1) {
                    drawObsMesh(meshes_.unitBox, trsBox(ox - hw + 0.08f, 0.0f, oz, 0.08f, oh, 0.12f), 0, palette[21]);
                    drawObsMesh(meshes_.unitBox, trsBox(ox + hw - 0.08f, 0.0f, oz, 0.08f, oh, 0.12f), 0, palette[21]);
                    drawObsMesh(meshes_.unitBox, trsBox(ox, 0.14f, oz, hw * 2.0f, oh - 0.14f, od * 0.72f), 0, palette[20]);
                    drawObsMesh(meshes_.octaSphere, trsBox(ox - hw + 0.08f, oh + 0.04f, oz, 0.09f, 0.08f, 0.09f), 3, 0xFFFF4D5A);
                    drawObsMesh(meshes_.octaSphere, trsBox(ox + hw - 0.08f, oh + 0.04f, oz, 0.09f, 0.08f, 0.09f), 3, 0xFFFF4D5A);
                } else if (kind == 4) {
                    // Boss-dropped Glowing Plasma Laser Mine
                    float pulse = 0.85f + 0.22f * std::sin(worldTime * 15.0f + ox * 4.0f);
                    drawObsMesh(meshes_.cylinder, trsBox(ox, 0.0f, oz, hw * 1.9f, 0.14f, hw * 1.9f), 4, 0xFF1A2233);
                    int coreCol = (std::sin(worldTime * 18.0f) > 0.0f) ? 0xFFFF2A3C : 0xFFFF9F1C;
                    drawObsMesh(meshes_.octaSphere, trsBox(ox, 0.26f, oz, 0.28f * pulse, 0.28f * pulse, 0.28f * pulse), 3, coreCol);
                    Mat4 ringM = mul(Mat4::translate(ox, 0.04f, oz),
                                 mul(Mat4::rotateX(90.0f), Mat4::scale(hw * 1.25f * pulse, hw * 1.25f * pulse, 0.22f)));
                    drawObsMesh(meshes_.ringTorus, ringM, 3, 0xCCFF2A3C);
                } else if (kind == 5) {
                    // DOUBLE_DECKER_BUS: tall two-story transit bus with panoramic window bands
                    int bCol = (colorVar == 0) ? static_cast<int>(0xFFD62828u) : palette[19];
                    float w = hw * 2.0f;
                    drawMesh(meshes_.octaSphere, trsBox(ox, 0.015f, oz, w * 1.15f * shadowScale, 0.01f, od * 1.06f * shadowScale), 3, 0x77000000);
                    drawObsMesh(meshes_.unitBox, trsBox(ox, 0.08f, oz, w, oh - 0.08f, od), 4, bCol);
                    drawObsMesh(meshes_.unitBox, trsBox(ox, oh * 0.48f, oz, w * 1.03f, 0.08f, od * 1.02f), 0, 0xFFF4F6FA);
                    drawObsMesh(meshes_.unitBox, trsBox(ox, oh * 0.26f, oz, w * 1.02f, oh * 0.16f, od * 0.88f), 0, 0xFF182638);
                    drawObsMesh(meshes_.unitBox, trsBox(ox, oh * 0.65f, oz, w * 1.02f, oh * 0.22f, od * 0.90f), 0, 0xFF182638);
                    float fz = oz + od * 0.51f;
                    drawObsMesh(meshes_.unitBox, trsBox(ox, oh * 0.68f, fz, w * 0.82f, oh * 0.14f, 0.04f), 3, 0xFFFFE5A8);
                    drawObsMesh(meshes_.unitBox, trsBox(ox, oh * 0.51f, fz, w * 0.60f, 0.07f, 0.04f), 3, 0xFFFFB703);
                    drawObsMesh(meshes_.unitBox, trsBox(ox - hw * 0.65f, 0.26f, fz, 0.10f, 0.08f, 0.04f), 3, 0xFFFFF6C8);
                    drawObsMesh(meshes_.unitBox, trsBox(ox + hw * 0.65f, 0.26f, fz, 0.10f, 0.08f, 0.04f), 3, 0xFFFFF6C8);
                    drawObsMesh(meshes_.unitBox, trsBox(ox, oh, oz - od * 0.18f, w * 0.55f, 0.10f, 0.45f), 0, 0xFFD9DEE6);
                    drawObsMesh(meshes_.unitBox, trsBox(ox, oh, oz + od * 0.22f, w * 0.48f, 0.08f, 0.36f), 0, 0xFFD9DEE6);
                } else if (kind == 6) {
                    // WRECKING_BALL: Overhead steel crane gantry + swinging iron cable + spiked iron pendulum ball
                    float pivotX = extra;
                    float ballY = bottomClear + (oh - bottomClear) * 0.5f;
                    if (!tumbling) {
                        drawMesh(meshes_.unitBox, trsBox(-1.18f, 0.0f, oz, 0.16f, 3.85f, 0.22f), 0, 0xFF28323E);
                        drawMesh(meshes_.unitBox, trsBox(1.18f, 0.0f, oz, 0.16f, 3.85f, 0.22f), 0, 0xFF28323E);
                        drawMesh(meshes_.unitBox, trsBox(0.0f, 3.62f, oz, 2.52f, 0.24f, 0.26f), 0, 0xFFE9A825);
                        drawMesh(meshes_.unitBox, trsBox(0.0f, 3.58f, oz + 0.14f, 2.40f, 0.08f, 0.04f), 3, 0xFFFFD43B);
                        drawMesh(meshes_.cylinder, trsBox(pivotX, 3.45f, oz, 0.18f, 0.20f, 0.18f), 4, 0xFF1A222E);
                        drawSegment({pivotX, 3.52f, oz}, {ox, ballY + 0.20f, oz}, 0.036f, 0, 0xFF1A2029);
                    }
                    drawMesh(meshes_.octaSphere, trsBox(ox, 0.015f, oz, hw * 2.1f * shadowScale, 0.01f, hw * 2.1f * shadowScale), 3, 0x77000000);
                    drawObsMesh(meshes_.octaSphere, trsBox(ox, ballY, oz, hw * 2.15f, (oh - bottomClear) * 0.92f, hw * 2.15f), 4, 0xFF242B36);
                    Mat4 bandM = mul(Mat4::translate(ox, ballY, oz),
                                 mul(Mat4::rotateX(90.0f), Mat4::scale(hw * 1.15f, hw * 1.15f, 0.18f)));
                    drawObsMesh(meshes_.ringTorus, bandM, 3, 0xFFFF9F1C);
                } else if (kind == 7) {
                    // STEAM_VENT (Earth steam jet / Block Universe bubbling pixel magma geyser!)
                    float state = extra;
                    if (isVoxel) {
                        bindVoxelTex(VoxelTextureSet::kObsidian);
                        drawMesh(meshes_.unitBox, trsBox(ox, 0.0f, oz, hw * 2.0f, 0.12f, hw * 2.0f), 9, 0xFFFFFFFF);
                        if (state > 0.02f && state < 0.55f) {
                            int wCol = (std::sin(worldTime * 20.0f) > 0.0f) ? static_cast<int>(0xFFFF6B1Au) : static_cast<int>(0xFFFFD43Bu);
                            drawMesh(meshes_.unitBox, trsBox(ox, 0.12f, oz, hw * 1.3f, 0.16f, hw * 1.3f), 3, wCol);
                        } else if (state >= 0.55f) {
                            drawMesh(meshes_.unitBox, trsBox(ox, 0.10f, oz, hw * 1.1f, oh, hw * 1.1f), 3, 0xFFFF5A1F);
                            drawMesh(meshes_.unitBox, trsBox(ox, 0.10f, oz, hw * 0.65f, oh * 0.94f, hw * 0.65f), 3, 0xFFFFD43B);
                            for (int k = 0; k < 3; ++k) {
                                float puffH = std::fmod(worldTime * 3.8f + k * 0.55f, oh);
                                drawMesh(meshes_.unitBox, trsBox(ox, puffH + 0.12f, oz, 0.30f, 0.30f, 0.30f), 3, 0xFFFF9F1C);
                            }
                        } else {
                            drawMesh(meshes_.unitBox, trsBox(ox, 0.11f, oz, hw * 1.1f, 0.04f, hw * 1.1f), 3, 0xFFAA2814);
                        }
                        bindPrimaryPbrSlot(kCraftHullSlot);
                    } else {
                        drawMesh(meshes_.cylinder, trsBox(ox, 0.0f, oz, hw * 2.1f, 0.06f, hw * 2.1f), 4, 0xFF2A323D);
                        if (state > 0.02f && state < 0.55f) {
                            float warn = 0.72f + 0.28f * std::sin(worldTime * 22.0f);
                            Mat4 wRing = mul(Mat4::translate(ox, 0.05f, oz),
                                         mul(Mat4::rotateX(90.0f), Mat4::scale(hw * 1.2f * warn, hw * 1.2f * warn, 0.18f)));
                            drawMesh(meshes_.ringTorus, wRing, 3, 0xFFFF9F1C);
                            float puffY = 0.10f + std::fmod(worldTime * 1.8f, 0.35f);
                            drawMesh(meshes_.octaSphere, trsBox(ox, puffY, oz, 0.18f, 0.14f, 0.18f), 3, 0xAAFFE5A8);
                        } else if (state >= 0.55f) {
                            float jFlick = 0.90f + 0.18f * std::sin(worldTime * 34.0f + ox * 5.0f);
                            drawMesh(meshes_.cylinder, trsBox(ox, 0.04f, oz, hw * 1.35f * jFlick, oh, hw * 1.35f * jFlick), 3, 0xCCE0F7FF);
                            drawMesh(meshes_.cylinder, trsBox(ox, 0.04f, oz, hw * 0.85f, oh * 0.92f, hw * 0.85f), 3, 0xFFFFFFFF);
                            for (int k = 0; k < 3; ++k) {
                                float puffH = std::fmod(worldTime * 3.8f + k * 0.55f, oh);
                                float ps = 0.28f + (puffH / oh) * 0.32f;
                                drawMesh(meshes_.octaSphere, trsBox(ox, puffH + 0.15f, oz, ps, ps * 0.85f, ps), 3, 0xBBFFFFFF);
                            }
                            Mat4 baseRing = mul(Mat4::translate(ox, 0.06f, oz),
                                            mul(Mat4::rotateX(90.0f), Mat4::scale(hw * 1.25f, hw * 1.25f, 0.22f)));
                            drawMesh(meshes_.ringTorus, baseRing, 3, 0xFFFF4D5A);
                        } else {
                            drawMesh(meshes_.cylinder, trsBox(ox, 0.055f, oz, hw * 1.15f, 0.02f, hw * 1.15f), 0, 0xFF151920);
                        }
                    }
                } else if (kind == 8) {
                    // CONTAINER_STACK: Massive photorealistic corrugated harbor cargo stack
                    bindPrimaryPbrSlot(kContainerSlot);
                    int cCol = static_cast<int>(kContCols[std::clamp(colorVar, 0, 3)]);
                    float w = hw * 2.0f;
                    drawMesh(meshes_.octaSphere, trsBox(ox, 0.015f, oz, w * 1.12f * shadowScale, 0.01f, od * 1.06f * shadowScale), 3, 0x77000000);
                    drawObsMesh(meshes_.unitBox, trsBox(ox, 0.0f, oz, w, 0.95f, od), 6, cCol);
                    drawObsMesh(meshes_.unitBox, trsBox(ox, 0.04f, oz + od * 0.51f, w * 0.96f, 0.12f, 0.04f), 3, 0xFFFFB703);
                    for (float sx : {-hw + 0.04f, hw - 0.04f}) {
                        drawObsMesh(meshes_.unitBox, trsBox(ox + sx, 0.0f, oz + od * 0.48f, 0.08f, oh, 0.08f), 0, 0xFF202833);
                    }
                    int topCol = static_cast<int>(kContCols[(colorVar + 2) & 3]);
                    float topShift = (colorVar >= 2) ? 0.12f : 0.0f;
                    drawObsMesh(meshes_.unitBox, trsBox(ox, 0.96f, oz + topShift, w * 0.96f, oh - 0.96f, od * 0.90f), 6, topCol);
                    bindPrimaryPbrSlot(kCraftHullSlot);
                } else if (kind == 9) {
                    // TRAFFIC_CONES: Row of 3 or 4 individual bright safety-orange highway cones
                    int nCones = (hw > 0.65f) ? 4 : 3;
                    for (int k = 0; k < nCones; ++k) {
                        float frac = (nCones == 1) ? 0.5f : static_cast<float>(k) / static_cast<float>(nCones - 1);
                        float cx = (ox - hw + 0.12f) + frac * (hw * 2.0f - 0.24f);
                        drawObsMesh(meshes_.unitBox, trsBox(cx, 0.0f, oz, 0.20f, 0.05f, 0.20f), 0, 0xFF1F242B);
                        drawObsMesh(meshes_.pyramid, trsBox(cx, 0.05f, oz, 0.18f, oh - 0.03f, 0.18f), 0, 0xFFFF6B1A);
                        drawObsMesh(meshes_.unitBox, trsBox(cx, oh * 0.48f, oz, 0.12f, 0.06f, 0.12f), 3, 0xFFFFF8E8);
                    }
                } else if (kind == 10) {
                    // RAIL_CROSSING: Twin signal posts with alternating red blinkers + hinged red/white boom arms
                    float closeFrac = std::clamp(extra, 0.0f, 1.0f);
                    float liftDeg = (1.0f - closeFrac) * 72.0f;
                    bool blinkA = (std::sin(worldTime * 14.0f) > 0.0f);
                    for (float side : {-1.0f, 1.0f}) {
                        float postX = side * 1.04f;
                        drawObsMesh(meshes_.unitBox, trsBox(postX, 0.0f, oz, 0.12f, 1.45f, 0.14f), 0, 0xFF28323E);
                        drawObsMesh(meshes_.unitBox, trsBox(postX, 0.90f, oz, 0.16f, 0.12f, 0.18f), 0, 0xFFE9A825);
                        int lCol = ((side < 0.0f) == blinkA) ? 0xFFFF2436 : 0xFF551118;
                        drawObsMesh(meshes_.octaSphere, trsBox(postX, 1.38f, oz + 0.09f, 0.18f, 0.18f, 0.12f), 3, lCol);
                        float armLen = 1.02f;
                        float hingeY = bottomClear + 0.14f;
                        Mat4 armBase = mul(Mat4::translate(postX, hingeY, oz),
                                           Mat4::rotateZ(side < 0.0f ? liftDeg : -liftDeg));
                        float dir = (side < 0.0f) ? 1.0f : -1.0f;
                        for (int s = 0; s < 4; ++s) {
                            float segX = dir * (0.12f + s * 0.24f);
                            int sCol = (s % 2 == 0) ? static_cast<int>(0xFFE63946u) : static_cast<int>(0xFFF8FAFCu);
                            Mat4 sm = mul(armBase, mul(Mat4::translate(segX, 0.0f, 0.0f), Mat4::scale(0.24f, 0.12f, 0.08f)));
                            drawObsMesh(meshes_.unitBox, sm, 0, sCol);
                        }
                        Mat4 tipM = mul(armBase, mul(Mat4::translate(dir * armLen, 0.0f, 0.04f), Mat4::scale(0.11f, 0.11f, 0.11f)));
                        drawObsMesh(meshes_.octaSphere, tipM, 3, 0xFFFF3848);
                    }
                    drawObsMesh(meshes_.unitBox, trsBox(ox, oh - 0.12f, oz + 0.05f, hw * 1.90f, 0.05f, 0.04f), 3, 0xFFFFD43B);
                } else if (kind == 11) {
                    // COLLAPSED_RUBBLE: Snapped upper building / voxel tower trunk swinging down across all 3 lanes & flattening to jumpable 0.46m!
                    float prog = extra;
                    if (prog < -0.5f) continue; // Still shuddering upright on the building during Phase 1!
                    float fromSide = (extra2 < 0.0f) ? -1.0f : 1.0f;
                    float pClamped = std::clamp(prog, 0.0f, 1.0f);
                    float flatT = std::clamp((pClamped - 0.68f) / 0.32f, 0.0f, 1.0f);
                    flatT = flatT * flatT * (3.0f - 2.0f * flatT);

                    if (isVoxel) {
                        bindVoxelTex((colorVar == 0) ? VoxelTextureSet::kStoneBrick : VoxelTextureSet::kCottageWall);
                    } else {
                        bindPrimaryPbrSlot(cityTexSlot);
                    }
                    int mCol = isVoxel ? static_cast<int>(0xFFFFFFFFu) : ((colorVar == 0) ? palette[6] : palette[7]);

                    float pivotX = fromSide * 1.42f;
                    float pivotY = (1.0f - std::clamp(pClamped * 1.15f, 0.0f, 1.0f)) * 0.95f;
                    float rotDeg = fromSide * (10.0f + pClamped * 80.0f);
                    float thick = 1.12f + (oh - 1.12f) * flatT; // Compresses to jumpable 0.46m height on impact!
                    float trunkLen = 2.86f;
                    float localCx = fromSide * (thick * 0.5f);

                    float shW = 1.2f + pClamped * 2.1f;
                    drawMesh(meshes_.octaSphere, trsBox(ox, 0.015f, oz, shW * shadowScale, 0.01f, od * 1.18f * shadowScale), 3, 0x77000000);

                    Mat4 hingeM = mul(Mat4::translate(pivotX, pivotY, oz), Mat4::rotateZ(rotDeg));
                    Mat4 trunkM = mul(hingeM, mul(Mat4::translate(localCx, trunkLen * 0.5f, 0.0f), Mat4::scale(thick, trunkLen, od * 0.92f)));
                    drawObsMesh(meshes_.unitBox, trunkM, 1, mCol);

                    Mat4 roofM = mul(hingeM, mul(Mat4::translate(localCx, trunkLen, 0.0f), Mat4::scale(thick * 1.12f, 0.16f, od * 0.98f)));
                    drawObsMesh(meshes_.unitBox, roofM, 0, isVoxel ? static_cast<int>(0xFF8F6538u) : palette[9]);

                    Mat4 slabM = mul(hingeM, mul(Mat4::translate(localCx * 1.08f, trunkLen * 0.45f, od * 0.10f),
                                              mul(Mat4::rotateY(10.0f), Mat4::scale(thick * 0.88f, trunkLen * 0.52f, od * 0.62f))));
                    drawObsMesh(meshes_.unitBox, slabM, 1, isVoxel ? static_cast<int>(0xFFDDDDDDu) : palette[8]);

                    if (!isVoxel) {
                        for (float rz : {-0.48f, 0.0f, 0.48f}) {
                            Mat4 barM = mul(hingeM, mul(Mat4::translate(localCx, -0.05f, rz),
                                                     mul(Mat4::rotateX(rz * 24.0f), Mat4::scale(0.06f, 0.55f, 0.06f))));
                            drawObsMesh(meshes_.unitBox, barM, 0, 0xFF2B3440);
                        }
                    }

                    if (pClamped > 0.72f) {
                        drawObsMesh(meshes_.unitBox, trsBox(0.0f, 0.05f, oz + od * 0.50f, 2.75f, 0.09f, 0.08f), 3, 0xFFFFB703);
                    }
                    bindPrimaryPbrSlot(kCraftHullSlot);
                } else if (kind == 12) {
                    // MINECART: Chunky iron ore cart with blocky wheels & glowing emerald/gold ore cargo!
                    float w = hw * 2.0f;
                    drawMesh(meshes_.unitBox, trsBox(ox, 0.015f, oz, w * 1.05f * shadowScale, 0.01f, od * 1.02f * shadowScale), 3, 0x66000000);
                    // Wooden rail ties beneath cart
                    if (!tumbling && isVoxel) {
                        bindVoxelTex(VoxelTextureSet::kPlanks);
                        for (float tz : {-0.55f, 0.0f, 0.55f}) {
                            drawMesh(meshes_.unitBox, trsBox(ox, 0.01f, oz + tz, w * 1.15f, 0.04f, 0.14f), 9, 0xFFFFFFFF);
                        }
                    }
                    // Iron cart hull & dark interior rim
                    drawObsMesh(meshes_.unitBox, trsBox(ox, 0.16f, oz, w, oh * 0.68f, od * 0.88f), 0, 0xFF6B7380);
                    drawObsMesh(meshes_.unitBox, trsBox(ox, 0.16f + oh * 0.64f, oz, w * 1.06f, 0.10f, od * 0.92f), 0, 0xFF47505C);
                    // 4 chunky iron block wheels
                    for (float wx : {-hw * 0.86f, hw * 0.86f}) {
                        for (float wz : {-od * 0.30f, od * 0.30f}) {
                            drawObsMesh(meshes_.unitBox, trsBox(ox + wx, 0.02f, oz + wz, 0.10f, 0.22f, 0.22f), 0, 0xFF28303B);
                        }
                    }
                    // Glowing emerald / gold / ruby ore cubes piled inside the cart!
                    int oreCol = (colorVar == 0) ? static_cast<int>(0xFF22E58Au)
                               : (colorVar == 1) ? static_cast<int>(0xFFFFD43Bu)
                                                 : static_cast<int>(0xFF38BDF8u);
                    drawObsMesh(meshes_.unitBox, trsBox(ox - 0.10f, oh * 0.68f, oz - 0.14f, 0.28f, 0.28f, 0.28f), 3, oreCol);
                    drawObsMesh(meshes_.unitBox, trsBox(ox + 0.12f, oh * 0.66f, oz + 0.16f, 0.24f, 0.24f, 0.24f), 3, oreCol);
                    if (isVoxel) bindPrimaryPbrSlot(kCraftHullSlot);
                } else if (kind == 13) {
                    // TNT_STACK: 16x16 pixel explosive crate with pulsing warning fuse!
                    float w = hw * 2.0f;
                    drawMesh(meshes_.unitBox, trsBox(ox, 0.015f, oz, w * 1.08f * shadowScale, 0.01f, od * 1.08f * shadowScale), 3, 0x66000000);
                    float blink = std::sin(worldTime * 11.0f + oz * 0.7f);
                    int tint = (blink > 0.78f) ? static_cast<int>(0xFFFFFFFFu) : static_cast<int>(0xFFF4EFEAu);
                    if (isVoxel) {
                        bindVoxelTex(VoxelTextureSet::kTnt);
                        drawObsMesh(meshes_.unitBox, trsBox(ox, 0.0f, oz, w, oh, od), 9, tint);
                    } else {
                        drawObsMesh(meshes_.unitBox, trsBox(ox, 0.0f, oz, w, oh, od), 0, 0xFFDF3830);
                    }
                    // Sparking fuse block on top
                    int fuseCol = (blink > 0.0f) ? static_cast<int>(0xFFFFD43Bu) : static_cast<int>(0xFFFF4D2Au);
                    drawObsMesh(meshes_.unitBox, trsBox(ox, oh, oz, 0.14f, 0.16f, 0.14f), 3, fuseCol);
                    if (isVoxel) bindPrimaryPbrSlot(kCraftHullSlot);
                } else if (kind == 14) {
                    // VOXEL_FENCE: Low chunky oak-plank & cobblestone fence barrier -> Hover-Jump over!
                    if (isVoxel) bindVoxelTex((colorVar == 0) ? VoxelTextureSet::kPlanks : VoxelTextureSet::kStoneBrick);
                    int mat = isVoxel ? 9 : 0;
                    int col = isVoxel ? static_cast<int>(0xFFFFFFFFu) : static_cast<int>(0xFFC6955Au);
                    int nPosts = (hw > 0.72f) ? 4 : 3;
                    for (int k = 0; k < nPosts; ++k) {
                        float frac = static_cast<float>(k) / static_cast<float>(nPosts - 1);
                        float px = (ox - hw + 0.10f) + frac * (hw * 2.0f - 0.20f);
                        drawObsMesh(meshes_.unitBox, trsBox(px, 0.0f, oz, 0.18f, oh, 0.18f), mat, col);
                    }
                    drawObsMesh(meshes_.unitBox, trsBox(ox, oh * 0.25f, oz, hw * 2.0f, 0.12f, 0.12f), mat, col);
                    drawObsMesh(meshes_.unitBox, trsBox(ox, oh * 0.65f, oz, hw * 2.0f, 0.12f, 0.12f), mat, col);
                    // Glowing pixel torches on left & right end posts
                    drawObsMesh(meshes_.unitBox, trsBox(ox - hw + 0.10f, oh, oz, 0.12f, 0.14f, 0.12f), 3, 0xFFFFB703);
                    drawObsMesh(meshes_.unitBox, trsBox(ox + hw - 0.10f, oh, oz, 0.12f, 0.14f, 0.12f), 3, 0xFFFFB703);
                    if (isVoxel) bindPrimaryPbrSlot(kCraftHullSlot);
                } else {
                    if (isVoxel) {
                        // Voxel Stone & Timber Overhead Bridge Arch -> Aero-Skim under!
                        bindVoxelTex(VoxelTextureSet::kStoneBrick);
                        drawObsMesh(meshes_.unitBox, trsBox(ox - hw + 0.08f, 0.0f, oz, 0.20f, oh, 0.24f), 9, 0xFFFFFFFF);
                        drawObsMesh(meshes_.unitBox, trsBox(ox + hw - 0.08f, 0.0f, oz, 0.20f, oh, 0.24f), 9, 0xFFFFFFFF);
                        bindVoxelTex(VoxelTextureSet::kPlanks);
                        drawObsMesh(meshes_.unitBox, trsBox(ox, bottomClear, oz, hw * 2.06f, oh - bottomClear, od * 0.85f), 9, 0xFFFFFFFF);
                        drawObsMesh(meshes_.unitBox, trsBox(ox, bottomClear, oz + od * 0.44f, hw * 1.96f, 0.09f, 0.06f), 3, 0xFFFFD43B);
                        bindPrimaryPbrSlot(kCraftHullSlot);
                    } else {
                        drawObsMesh(meshes_.unitBox, trsBox(ox - hw + 0.05f, 0.0f, oz, 0.10f, oh, 0.14f), 0, palette[21]);
                        drawObsMesh(meshes_.unitBox, trsBox(ox + hw - 0.05f, 0.0f, oz, 0.10f, oh, 0.14f), 0, palette[21]);
                        drawObsMesh(meshes_.unitBox, trsBox(ox, bottomClear, oz, hw * 2.0f, oh - bottomClear, od * 0.75f), 0, palette[12]);
                        drawObsMesh(meshes_.unitBox, trsBox(ox, bottomClear, oz + od * 0.39f, hw * 1.92f, 0.075f, 0.04f), 3, 0xFFFFD43B);
                    }
                }
            }
            obsXform_ = Mat4::identity();

            // 8c. Floating 3D Golden Aerial Sky-Rings (Square Voxel Halo Frames in Block Universe!)
            for (int i = 0; i < ringCount; ++i) {
                const float* rg = rings + i * 5;
                float rx = rg[0], ry = rg[1], rz = rg[2], rad = rg[3], phase = rg[4];
                if (rz < 0.2f || rz > 84.0f) continue;
                float bob = std::sin(worldTime * 3.8f + phase) * 0.08f;
                float glZ = -rz;
                if (isVoxel) {
                    Mat4 frameBase = mul(Mat4::translate(rx, ry + bob, glZ), Mat4::rotateZ(worldTime * 65.0f + phase * 57.0f));
                    float s = rad * 1.75f, th = 0.13f;
                    drawMesh(meshes_.unitBox, mul(frameBase, mul(Mat4::translate(0.0f, rad, 0.0f), Mat4::scale(s, th, th))), 3, 0xFFFFD43B);
                    drawMesh(meshes_.unitBox, mul(frameBase, mul(Mat4::translate(0.0f, -rad, 0.0f), Mat4::scale(s, th, th))), 3, 0xFFFFD43B);
                    drawMesh(meshes_.unitBox, mul(frameBase, mul(Mat4::translate(-rad, 0.0f, 0.0f), Mat4::scale(th, s, th))), 3, 0xFFFFF3B0);
                    drawMesh(meshes_.unitBox, mul(frameBase, mul(Mat4::translate(rad, 0.0f, 0.0f), Mat4::scale(th, s, th))), 3, 0xFFFFF3B0);
                } else {
                    Mat4 outerM = mul(Mat4::translate(rx, ry + bob, glZ),
                                  mul(Mat4::rotateZ(worldTime * 70.0f + phase * 57.0f),
                                      Mat4::scale(rad, rad, rad * 0.80f)));
                    drawMesh(meshes_.ringTorus, outerM, 5, 0xFFFFD43B);
                    Mat4 innerM = mul(Mat4::translate(rx, ry + bob, glZ),
                                  mul(Mat4::rotateZ(-worldTime * 110.0f + phase * 57.0f),
                                      Mat4::scale(rad * 0.86f, rad * 0.86f, rad * 0.55f)));
                    drawMesh(meshes_.ringTorus, innerM, 3, 0xFFFFF3B0);
                }
            }

            // 9. Spinning Coins (Metallic Gold Coins on Earth / Glowing 3D Pixel Emerald Cubes in Block Universe!)
            float coinSpin = worldTime * 195.0f;
            for (int i = 0; i < cCount; ++i) {
                const float* c = coins + i * 5;
                float cx = c[0], cy = c[1], cz = c[2], phase = c[3], val = c[4];
                if (cz < 0.2f || cz > 76.0f) continue;
                float bob = std::sin(worldTime * 4.5f + phase) * 0.06f;
                float s = (val > 1.5f) ? 0.35f : 0.27f;
                if (isVoxel) {
                    Mat4 m = mul(Mat4::translate(cx, cy + bob, -cz),
                             mul(Mat4::rotateY(coinSpin + phase * 57.0f),
                             mul(Mat4::rotateX(22.0f), Mat4::scale(s * 0.85f, s * 1.10f, s * 0.85f))));
                    int gemCol = (val > 1.5f) ? static_cast<int>(0xFF38BDF8u) : static_cast<int>(0xFF22E58Au);
                    drawMesh(meshes_.unitBox, m, 3, gemCol);
                } else {
                    Mat4 m = mul(Mat4::translate(cx, cy + bob, -cz),
                             mul(Mat4::rotateY(coinSpin + phase * 57.0f), Mat4::scale(s, s, s)));
                    drawMesh(meshes_.coinDisc, m, 5, 0xFFFFD43B);
                }
            }

            // 10. 3D Glowing Power-Up Orbs & Rare 3D Fuel Canisters (Enchanted Floating Cubes in Block Universe!)
            const uint32_t puCols[6] = {0xFFE63946u, 0xFF2EC4B6u, 0xFF3A86FFu, 0xFF38BDF8u, 0xFFFF9F1Cu, 0xFF22C55Eu};
            for (int i = 0; i < puCount; ++i) {
                const float* pu = powerUps + i * 5;
                int type = std::clamp(static_cast<int>(pu[0]), 0, 5);
                float px = pu[1], py = pu[2], pz = pu[3], phase = pu[4];
                if (pz < 0.2f || pz > 76.0f) continue;
                float bob = std::sin(worldTime * 4.2f + phase) * 0.09f;
                if (type == 5) {
                    // Distinct 3D Glowing Fuel Canister pickup (emerald tank + gold cap + beacon ring!)
                    Mat4 tankM = mul(Mat4::translate(px, py + bob, -pz),
                                 mul(Mat4::rotateY(worldTime * 115.0f), Mat4::scale(0.26f, 0.42f, 0.26f)));
                    drawMesh(isVoxel ? meshes_.unitBox : meshes_.cylinder, tankM, 3, static_cast<int>(0xFF22C55Eu));
                    Mat4 capM = mul(Mat4::translate(px, py + bob + 0.24f, -pz),
                                mul(Mat4::rotateY(worldTime * 115.0f), Mat4::scale(0.14f, 0.10f, 0.14f)));
                    drawMesh(meshes_.unitBox, capM, 3, static_cast<int>(0xFFFFD166u));
                    Mat4 haloM = mul(Mat4::translate(px, py + bob, -pz),
                                 mul(Mat4::rotateY(-worldTime * 140.0f),
                                 mul(Mat4::rotateX(90.0f), Mat4::scale(0.24f, 0.24f, 0.08f))));
                    drawMesh(meshes_.ringTorus, haloM, 5, static_cast<int>(0x884ADE80u));
                } else {
                    Mat4 m = mul(Mat4::translate(px, py + bob, -pz),
                             mul(Mat4::rotateY(worldTime * 130.0f),
                             mul(Mat4::rotateX(isVoxel ? 35.0f : 0.0f), Mat4::scale(0.42f, 0.42f, 0.42f))));
                    drawMesh(isVoxel ? meshes_.unitBox : meshes_.octaSphere, m, 3, static_cast<int>(puCols[type]));
                }
            }

            // 11. 3D Golden Cargo Drone
            if (droneActive > 0) {
                float dz = -droneZ;
                drawMesh(meshes_.unitBox, trsBox(droneX, droneY, dz, 0.58f, 0.22f, 0.44f), 4, 0xFFFFC300);
                drawMesh(isVoxel ? meshes_.unitBox : meshes_.octaSphere, trsBox(droneX, droneY - 0.08f, dz, 0.28f, 0.14f, 0.28f), 3, 0xFFFFF3B0);
                for (float rx : {-0.44f, 0.44f}) {
                    Mat4 rm = mul(Mat4::translate(droneX + rx, droneY + 0.19f, dz),
                              mul(Mat4::rotateY(worldTime * 780.0f), Mat4::scale(0.36f, 0.03f, 0.08f)));
                    drawMesh(meshes_.unitBox, rm, 3, 0xFF38BDF8);
                }
            }

            // 11b. BOSS EVENT: 3D Police / Interceptor Patrol Drone with Red-Blue Strobes & Laser Lock-On!
            if (bossActive > 0) {
                drawBossPatrolDrone(bossX, bossY, -bossZ, bossLockTimer, bossTargetLaneX, worldTime);
            }

            // 12. 3D Overhead Highway Split Gate + Screen Projection
            if (transitGateZ > 0.4f && transitGateZ < 82.0f) {
                float gz = -transitGateZ;
                for (float px : {-1.06f, -0.34f, 0.34f, 1.06f}) {
                    drawMesh(meshes_.unitBox, trsBox(px, 0.0f, gz, 0.10f, 1.90f, 0.18f), 0, palette[21]);
                }
                drawMesh(meshes_.unitBox, trsBox(0.0f, 1.90f, gz, 2.26f, 0.65f, 0.24f), 0, palette[21]);
                drawMesh(meshes_.unitBox, trsBox(0.0f, 2.55f, gz, 2.28f, 0.09f, 0.26f), 3, 0xFFFFC300);

                if (transitGateZ > playerZ + 1.2f && transitGateZ < 58.0f) {
                    const float laneXs[3] = {-0.64f, 0.0f, 0.64f};
                    for (int k = 0; k < 3; ++k) {
                        projectPoint(laneXs[k], 2.22f, gz, outGateProj[k * 3], outGateProj[k * 3 + 1], outGateProj[k * 3 + 2]);
                    }
                }
            }

            // 13. 3D City Border Archway
            if (borderGateZ > -1.0f && borderGateZ < 84.0f) {
                float gz = -borderGateZ;
                drawMesh(meshes_.unitBox, trsBox(-1.12f - borderSpread, 0.0f, gz, 0.38f, 3.15f, 0.48f), 0, palette[21]);
                drawMesh(meshes_.unitBox, trsBox(1.12f + borderSpread, 0.0f, gz, 0.38f, 3.15f, 0.48f), 0, palette[21]);
                if (borderOpened == 0) {
                    drawMesh(meshes_.unitBox, trsBox(0.0f, 2.25f, gz, 2.60f, 0.74f, 0.40f), 0, palette[22]);
                    drawMesh(meshes_.unitBox, trsBox(0.0f, 0.86f, gz, 1.90f, 0.14f, 0.12f), 3, 0xFFFFB703);
                }
            }

            // 13a. Monumental Swirling Obsidian Dimension Portal (Multiverse Rift!)
            if (portalZ > -1.5f && portalZ < 86.0f) {
                drawDimensionPortal(portalZ, portalTargetUni, worldTime);
                bindPrimaryPbrSlot(kCraftHullSlot);
            }

            // 13b. Reactive 3D Displaced Flood Water Pass (with Kelvin V-wake, repulsor crater & splash shockwave rings!)
            if (floodLevel > 0.01f && floodProg_ != 0) {
                drawReactiveFloodSurface(
                    camX, camY, camZ,
                    worldTime, roadScroll, floodLevel, rainIntensity, blackout,
                    (crashActive > 0) ? crashX : playerX,
                    (crashActive > 0) ? crashY : playerY,
                    (crashActive > 0) ? -crashZ : -playerZ,
                    (isSliding > 0 && crashActive == 0) ? 1.0f : 0.0f,
                    (hasTurbo > 0) ? 0xFFFF9F1C : thrusterHex,
                    palette[2],
                    isVoxel ? 0 : zoneCurrent,
                    isVoxel ? 0 : zoneNext,
                    isVoxel ? -999.0f : -zoneTransZ,
                    isVoxel
                );
            }

            // 14. Sculpted 3D Aerospace Hover-Craft (Normal Flight vs Full 3D Rigid-Body Crash Tumble!)
            float floodLift = (zoneCurrent != 2) ? (floodLevel * 0.09f) : 0.0f;
            if (ghostActive > 0) {
                drawGhostHoverCraft(ghostX, ghostY + floodLift, -ghostZ, ghostBank, ghostSliding > 0, ghostCraftStyle, worldTime);
            }
            if (crashActive > 0) {
                drawCrashedHoverCraft(crashX, crashY + floodLift * 0.4f, -crashZ, crashPitch, crashYaw, crashRoll,
                                      crashElapsed, craftStyle, thrusterHex, hullTintHex, worldTime);
            } else {
                drawHoverCraft(playerX, playerY + floodLift, -playerZ, bankAngle, pitchAngle, hoverPhase,
                               isSliding > 0, shieldCount > 0, hasTurbo > 0, invulnTimer, craftStyle, thrusterHex, hullTintHex, worldTime);
            }
        }

        // 15. Native C++ 600-Particle Physics (3D Cubes in Block Universe!) + 96 Rigid-Body Debris Chunks + Rain
        drawNativeParticlesAndRain(hangarActive > 0 ? 0.0f : rainIntensity, worldTime, quality, isVoxel);

        // 16. Multi-Pass HDR Bloom + ACES Filmic Composite + Speed/Portal Chromatic Warp
        if (useBloomPipeline) {
            float speedWarp = (hangarActive > 0 || crashActive > 0) ? 0.0f : ((hasTurbo > 0) ? 0.95f : (speedNorm * 0.35f));
            speedWarp = std::max(speedWarp, portalWarp * 0.92f);
            float bloomStr = (hangarActive > 0) ? 0.48f : ((quality == 2) ? (0.56f + blackout * 0.36f + portalWarp * 0.35f) : 0.34f);
            runPostProcessingPass(bloomStr, speedWarp, flashColor, hangarActive > 0 ? 0.0f : flashAlpha, quality == 2);
        }
    }

private:
    GLuint skyProg_ = 0;
    GLuint worldProg_ = 0;
    GLuint floodProg_ = 0;
    GLuint bloomExtractProg_ = 0;
    GLuint blurProg_ = 0;
    GLuint compositeProg_ = 0;

    GLuint texAlbedo_[kTexSlots] = {};
    GLuint texNormal_[kTexSlots] = {};
    GLuint texPbr_[kTexSlots] = {};
    bool texturesReady_ = false;
    float maxAniso_ = 1.0f;

    GLuint sceneFbo_ = 0, sceneTex_ = 0, sceneDepthRb_ = 0;
    GLuint bloomFbo_[2] = {0, 0};
    GLuint bloomTex_[2] = {0, 0};
    int bloomW_ = 1, bloomH_ = 1;
    bool fboReady_ = false;

    int viewW_ = 1080, viewH_ = 2400;
    int lastQuality_ = 2;
    Mat4 vp_ = Mat4::identity();
    Mat4 obsXform_ = Mat4::identity();
    Mat4 bldgXform_ = Mat4::identity();
    bool applyBldgXform_ = false;
    NativeMeshLibrary meshes_;
    VoxelTextureSet voxelTex_;
    NativeParticleSystem particles_;
    NativeDebrisSystem debris_;

    struct WakePt { float x, z, intensity, halfW; };
    WakePt wakeTrail_[12] = {};
    float wakeSampleTimer_ = 0.0f;
    struct SplashRing { float x, z, age, strength; };
    SplashRing splashRings_[4] = {};
    int splashCursor_ = 0;

    GLint uSkyTop_, uSkyMid_, uSkyHorizon_, uSunColor_, uSunPos_, uAspect_, uSkyRain_, uSkyBlackout_, uSkyTime_, uSkyVoxelMode_;
    GLint uMvp_, uModel_, uTintColor_, uMatType_, uUseTextures_;
    GLint uAlbedoTex_, uNormalTex_, uPbrTex_, uSideAlbedoTex_, uSideNormalTex_, uSidePbrTex_;
    GLint uGrassAlbedoTex_, uGrassNormalTex_, uGrassPbrTex_;
    GLint uWaterAlbedoTex_, uWaterNormalTex_, uWaterPbrTex_;
    GLint uCamPos_, uSunDir_, uFogColor_, uFogDensity_;
    GLint uRoadScroll_, uRain_, uBlackout_, uFloodLevel_, uEarthquake_, uPlayerPos_, uThrusterColor_;
    GLint uWinLit_, uAsphalt_, uSidewalk_, uCurb_, uLane_;
    GLint uZoneCurrent_, uZoneNext_, uZoneSplitZ_, uWorldTime_, uVoxelMode_;
    GLint uFlVp_, uFlTime_, uFlRoadScroll_, uFlFloodLevel_, uFlRain_, uFlPlayerPos_, uFlPlayerSliding_;
    GLint uFlWakeTrail_, uFlSplashRings_, uFlZoneCurrent_, uFlZoneNext_, uFlZoneSplitZ_, uFlVoxelMode_;
    GLint uFlWaterAlbedo_, uFlWaterNormal_, uFlWaterPbr_;
    GLint uFlCamPos_, uFlSunDir_, uFlFogColor_, uFlFogDensity_, uFlBlackout_, uFlThrusterColor_;
    GLint uExtractScene_, uBlurTex_, uBlurDir_;
    GLint uCompScene_, uCompBloom_, uCompBloomStr_, uCompSpeedWarp_, uCompFlash_;

    void pushSplashRing(float x, float glZ, float strength) {
        splashRings_[splashCursor_] = {x, glZ, 0.0f, strength};
        splashCursor_ = (splashCursor_ + 1) & 3;
    }

    void drawReactiveFloodSurface(
        float camX, float camY, float camZ,
        float worldTime, float roadScroll, float floodLevel, float rain, float blackout,
        float px, float py, float pGlZ, float sliding,
        int thrusterHex, int fogHex,
        int zoneCurrent, int zoneNext, float zoneSplitGlZ,
        bool isVoxel
    ) {
        glDepthMask(GL_FALSE);
        glUseProgram(floodProg_);

        glUniformMatrix4fv(uFlVp_, 1, GL_FALSE, vp_.m);
        glUniform1f(uFlTime_, worldTime);
        glUniform1f(uFlRoadScroll_, roadScroll);
        glUniform1f(uFlFloodLevel_, floodLevel);
        glUniform1f(uFlRain_, rain);
        glUniform3f(uFlPlayerPos_, px, py, pGlZ);
        glUniform1f(uFlPlayerSliding_, sliding);

        float wakeFlat[12 * 4];
        for (int i = 0; i < 12; ++i) {
            wakeFlat[i * 4 + 0] = wakeTrail_[i].x;
            wakeFlat[i * 4 + 1] = wakeTrail_[i].z;
            wakeFlat[i * 4 + 2] = wakeTrail_[i].intensity;
            wakeFlat[i * 4 + 3] = wakeTrail_[i].halfW;
        }
        glUniform4fv(uFlWakeTrail_, 12, wakeFlat);

        float ringFlat[4 * 4];
        for (int k = 0; k < 4; ++k) {
            ringFlat[k * 4 + 0] = splashRings_[k].x;
            ringFlat[k * 4 + 1] = splashRings_[k].z;
            ringFlat[k * 4 + 2] = splashRings_[k].age;
            ringFlat[k * 4 + 3] = splashRings_[k].strength;
        }
        glUniform4fv(uFlSplashRings_, 4, ringFlat);

        glUniform1i(uFlZoneCurrent_, zoneCurrent);
        glUniform1i(uFlZoneNext_, zoneNext);
        glUniform1f(uFlZoneSplitZ_, zoneSplitGlZ);
        glUniform1f(uFlVoxelMode_, isVoxel ? 1.0f : 0.0f);

        glUniform1i(uFlWaterAlbedo_, 9);
        glUniform1i(uFlWaterNormal_, 10);
        glUniform1i(uFlWaterPbr_, 11);
        if (isVoxel && voxelTex_.ready) {
            glActiveTexture(GL_TEXTURE9);
            glBindTexture(GL_TEXTURE_2D, voxelTex_.tex[VoxelTextureSet::kWater]);
        } else {
            bindQuaternaryPbrSlot(kWaterSlot);
        }

        glUniform3f(uFlCamPos_, camX, camY, camZ);
        glUniform3f(uFlSunDir_, 0.48f, 0.78f, 0.38f);
        setUniformColor3(uFlFogColor_, fogHex);
        glUniform1f(uFlFogDensity_, 0.0110f);
        glUniform1f(uFlBlackout_, blackout);
        setUniformColor3(uFlThrusterColor_, thrusterHex);

        meshes_.floodSurface.draw();

        glDepthMask(GL_TRUE);
        glUseProgram(worldProg_);
    }

    void cacheUniforms() {
        uSkyTop_ = glGetUniformLocation(skyProg_, "uSkyTop");
        uSkyMid_ = glGetUniformLocation(skyProg_, "uSkyMid");
        uSkyHorizon_ = glGetUniformLocation(skyProg_, "uSkyHorizon");
        uSunColor_ = glGetUniformLocation(skyProg_, "uSunColor");
        uSunPos_ = glGetUniformLocation(skyProg_, "uSunPos");
        uAspect_ = glGetUniformLocation(skyProg_, "uAspect");
        uSkyRain_ = glGetUniformLocation(skyProg_, "uRain");
        uSkyBlackout_ = glGetUniformLocation(skyProg_, "uBlackout");
        uSkyTime_ = glGetUniformLocation(skyProg_, "uTime");
        uSkyVoxelMode_ = glGetUniformLocation(skyProg_, "uVoxelMode");

        uMvp_ = glGetUniformLocation(worldProg_, "uMvp");
        uModel_ = glGetUniformLocation(worldProg_, "uModel");
        uTintColor_ = glGetUniformLocation(worldProg_, "uTintColor");
        uMatType_ = glGetUniformLocation(worldProg_, "uMatType");
        uUseTextures_ = glGetUniformLocation(worldProg_, "uUseTextures");
        uAlbedoTex_ = glGetUniformLocation(worldProg_, "uAlbedoTex");
        uNormalTex_ = glGetUniformLocation(worldProg_, "uNormalTex");
        uPbrTex_ = glGetUniformLocation(worldProg_, "uPbrTex");
        uSideAlbedoTex_ = glGetUniformLocation(worldProg_, "uSideAlbedoTex");
        uSideNormalTex_ = glGetUniformLocation(worldProg_, "uSideNormalTex");
        uSidePbrTex_ = glGetUniformLocation(worldProg_, "uSidePbrTex");
        uGrassAlbedoTex_ = glGetUniformLocation(worldProg_, "uGrassAlbedoTex");
        uGrassNormalTex_ = glGetUniformLocation(worldProg_, "uGrassNormalTex");
        uGrassPbrTex_ = glGetUniformLocation(worldProg_, "uGrassPbrTex");
        uWaterAlbedoTex_ = glGetUniformLocation(worldProg_, "uWaterAlbedoTex");
        uWaterNormalTex_ = glGetUniformLocation(worldProg_, "uWaterNormalTex");
        uWaterPbrTex_ = glGetUniformLocation(worldProg_, "uWaterPbrTex");

        uCamPos_ = glGetUniformLocation(worldProg_, "uCamPos");
        uSunDir_ = glGetUniformLocation(worldProg_, "uSunDir");
        uFogColor_ = glGetUniformLocation(worldProg_, "uFogColor");
        uFogDensity_ = glGetUniformLocation(worldProg_, "uFogDensity");
        uRoadScroll_ = glGetUniformLocation(worldProg_, "uRoadScroll");
        uRain_ = glGetUniformLocation(worldProg_, "uRain");
        uBlackout_ = glGetUniformLocation(worldProg_, "uBlackout");
        uFloodLevel_ = glGetUniformLocation(worldProg_, "uFloodLevel");
        uEarthquake_ = glGetUniformLocation(worldProg_, "uEarthquake");
        uPlayerPos_ = glGetUniformLocation(worldProg_, "uPlayerPos");
        uThrusterColor_ = glGetUniformLocation(worldProg_, "uThrusterColor");
        uWinLit_ = glGetUniformLocation(worldProg_, "uWindowLitColor");
        uAsphalt_ = glGetUniformLocation(worldProg_, "uAsphaltColor");
        uSidewalk_ = glGetUniformLocation(worldProg_, "uSidewalkColor");
        uCurb_ = glGetUniformLocation(worldProg_, "uCurbColor");
        uLane_ = glGetUniformLocation(worldProg_, "uLaneColor");
        uZoneCurrent_ = glGetUniformLocation(worldProg_, "uZoneCurrent");
        uZoneNext_ = glGetUniformLocation(worldProg_, "uZoneNext");
        uZoneSplitZ_ = glGetUniformLocation(worldProg_, "uZoneSplitZ");
        uWorldTime_ = glGetUniformLocation(worldProg_, "uTime");
        uVoxelMode_ = glGetUniformLocation(worldProg_, "uVoxelMode");

        uFlVp_ = glGetUniformLocation(floodProg_, "uVp");
        uFlTime_ = glGetUniformLocation(floodProg_, "uTime");
        uFlRoadScroll_ = glGetUniformLocation(floodProg_, "uRoadScroll");
        uFlFloodLevel_ = glGetUniformLocation(floodProg_, "uFloodLevel");
        uFlRain_ = glGetUniformLocation(floodProg_, "uRain");
        uFlPlayerPos_ = glGetUniformLocation(floodProg_, "uPlayerPos");
        uFlPlayerSliding_ = glGetUniformLocation(floodProg_, "uPlayerSliding");
        uFlWakeTrail_ = glGetUniformLocation(floodProg_, "uWakeTrail");
        uFlSplashRings_ = glGetUniformLocation(floodProg_, "uSplashRings");
        uFlZoneCurrent_ = glGetUniformLocation(floodProg_, "uZoneCurrent");
        uFlZoneNext_ = glGetUniformLocation(floodProg_, "uZoneNext");
        uFlZoneSplitZ_ = glGetUniformLocation(floodProg_, "uZoneSplitZ");
        uFlVoxelMode_ = glGetUniformLocation(floodProg_, "uVoxelMode");
        uFlWaterAlbedo_ = glGetUniformLocation(floodProg_, "uWaterAlbedoTex");
        uFlWaterNormal_ = glGetUniformLocation(floodProg_, "uWaterNormalTex");
        uFlWaterPbr_ = glGetUniformLocation(floodProg_, "uWaterPbrTex");
        uFlCamPos_ = glGetUniformLocation(floodProg_, "uCamPos");
        uFlSunDir_ = glGetUniformLocation(floodProg_, "uSunDir");
        uFlFogColor_ = glGetUniformLocation(floodProg_, "uFogColor");
        uFlFogDensity_ = glGetUniformLocation(floodProg_, "uFogDensity");
        uFlBlackout_ = glGetUniformLocation(floodProg_, "uBlackout");
        uFlThrusterColor_ = glGetUniformLocation(floodProg_, "uThrusterColor");

        uExtractScene_ = glGetUniformLocation(bloomExtractProg_, "uSceneTex");
        uBlurTex_ = glGetUniformLocation(blurProg_, "uTex");
        uBlurDir_ = glGetUniformLocation(blurProg_, "uDir");
        uCompScene_ = glGetUniformLocation(compositeProg_, "uSceneTex");
        uCompBloom_ = glGetUniformLocation(compositeProg_, "uBloomTex");
        uCompBloomStr_ = glGetUniformLocation(compositeProg_, "uBloomStrength");
        uCompSpeedWarp_ = glGetUniformLocation(compositeProg_, "uSpeedWarp");
        uCompFlash_ = glGetUniformLocation(compositeProg_, "uFlashColor");
    }

    void bindVoxelTex(int voxelIdx) {
        if (!voxelTex_.ready || voxelIdx < 0 || voxelIdx >= VoxelTextureSet::kCount) return;
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, voxelTex_.tex[voxelIdx]);
    }

    void bindVoxelRoadTextures() {
        if (!voxelTex_.ready) return;
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, voxelTex_.tex[VoxelTextureSet::kCobble]);
        glActiveTexture(GL_TEXTURE3);
        glBindTexture(GL_TEXTURE_2D, voxelTex_.tex[VoxelTextureSet::kStoneBrick]);
        glActiveTexture(GL_TEXTURE6);
        glBindTexture(GL_TEXTURE_2D, voxelTex_.tex[VoxelTextureSet::kGrassTop]);
        glActiveTexture(GL_TEXTURE9);
        glBindTexture(GL_TEXTURE_2D, voxelTex_.tex[VoxelTextureSet::kWater]);
    }

    void bindPrimaryPbrSlot(int slot) {
        if (!texturesReady_ || slot < 0 || slot >= kTexSlots) return;
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, texAlbedo_[slot]);
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, texNormal_[slot]);
        glActiveTexture(GL_TEXTURE2);
        glBindTexture(GL_TEXTURE_2D, texPbr_[slot]);
    }

    void bindSecondaryPbrSlot(int slot) {
        if (!texturesReady_ || slot < 0 || slot >= kTexSlots) return;
        glActiveTexture(GL_TEXTURE3);
        glBindTexture(GL_TEXTURE_2D, texAlbedo_[slot]);
        glActiveTexture(GL_TEXTURE4);
        glBindTexture(GL_TEXTURE_2D, texNormal_[slot]);
        glActiveTexture(GL_TEXTURE5);
        glBindTexture(GL_TEXTURE_2D, texPbr_[slot]);
    }

    void bindTertiaryPbrSlot(int slot) {
        if (!texturesReady_ || slot < 0 || slot >= kTexSlots) return;
        glActiveTexture(GL_TEXTURE6);
        glBindTexture(GL_TEXTURE_2D, texAlbedo_[slot]);
        glActiveTexture(GL_TEXTURE7);
        glBindTexture(GL_TEXTURE_2D, texNormal_[slot]);
        glActiveTexture(GL_TEXTURE8);
        glBindTexture(GL_TEXTURE_2D, texPbr_[slot]);
    }

    void bindQuaternaryPbrSlot(int slot) {
        if (!texturesReady_ || slot < 0 || slot >= kTexSlots) return;
        glActiveTexture(GL_TEXTURE9);
        glBindTexture(GL_TEXTURE_2D, texAlbedo_[slot]);
        glActiveTexture(GL_TEXTURE10);
        glBindTexture(GL_TEXTURE_2D, texNormal_[slot]);
        glActiveTexture(GL_TEXTURE11);
        glBindTexture(GL_TEXTURE_2D, texPbr_[slot]);
    }

    void destroyTextures() {
        glDeleteTextures(kTexSlots, texAlbedo_);
        glDeleteTextures(kTexSlots, texNormal_);
        glDeleteTextures(kTexSlots, texPbr_);
        std::memset(texAlbedo_, 0, sizeof(texAlbedo_));
        std::memset(texNormal_, 0, sizeof(texNormal_));
        std::memset(texPbr_, 0, sizeof(texPbr_));
        texturesReady_ = false;
    }

    void destroyPostFbos() {
        fboReady_ = false;
        if (sceneFbo_) glDeleteFramebuffers(1, &sceneFbo_);
        if (sceneTex_) glDeleteTextures(1, &sceneTex_);
        if (sceneDepthRb_) glDeleteRenderbuffers(1, &sceneDepthRb_);
        if (bloomFbo_[0]) glDeleteFramebuffers(2, bloomFbo_);
        if (bloomTex_[0]) glDeleteTextures(2, bloomTex_);
        sceneFbo_ = sceneTex_ = sceneDepthRb_ = 0;
        bloomFbo_[0] = bloomFbo_[1] = bloomTex_[0] = bloomTex_[1] = 0;
    }

    void rebuildPostFbos() {
        destroyPostFbos();
        bloomW_ = std::max(64, viewW_ / 4);
        bloomH_ = std::max(64, viewH_ / 4);

        glGenFramebuffers(1, &sceneFbo_);
        glBindFramebuffer(GL_FRAMEBUFFER, sceneFbo_);

        glGenTextures(1, &sceneTex_);
        glBindTexture(GL_TEXTURE_2D, sceneTex_);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, viewW_, viewH_, 0, GL_RGBA, GL_UNSIGNED_BYTE, nullptr);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, sceneTex_, 0);

        glGenRenderbuffers(1, &sceneDepthRb_);
        glBindRenderbuffer(GL_RENDERBUFFER, sceneDepthRb_);
        glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT16, viewW_, viewH_);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, sceneDepthRb_);

        bool ok = (glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE);

        glGenFramebuffers(2, bloomFbo_);
        glGenTextures(2, bloomTex_);
        for (int i = 0; i < 2; ++i) {
            glBindFramebuffer(GL_FRAMEBUFFER, bloomFbo_[i]);
            glBindTexture(GL_TEXTURE_2D, bloomTex_[i]);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, bloomW_, bloomH_, 0, GL_RGBA, GL_UNSIGNED_BYTE, nullptr);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, bloomTex_[i], 0);
            ok = ok && (glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE);
        }

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        fboReady_ = ok;
    }

    void drawFullscreenQuad() const {
        glBindBuffer(GL_ARRAY_BUFFER, meshes_.quadVbo);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 0, nullptr);
        glDrawArrays(GL_TRIANGLES, 0, 6);
    }

    void drawSkyDome(const int* pal, float playerX, float rain, float blackout, float time, float voxelMode) {
        glDepthMask(GL_FALSE);
        glUseProgram(skyProg_);
        setUniformColor3(uSkyTop_, pal[0]);
        setUniformColor3(uSkyMid_, pal[1]);
        setUniformColor3(uSkyHorizon_, pal[2]);
        setUniformColor3(uSunColor_, pal[3]);
        glUniform2f(uSunPos_, 0.68f - playerX * 0.03f, 0.78f);
        glUniform1f(uAspect_, static_cast<float>(viewW_) / static_cast<float>(viewH_));
        glUniform1f(uSkyRain_, rain);
        glUniform1f(uSkyBlackout_, blackout);
        glUniform1f(uSkyTime_, time);
        glUniform1f(uSkyVoxelMode_, voxelMode);
        drawFullscreenQuad();
        glDepthMask(GL_TRUE);
    }

    void drawHoverCraft(
        float px, float py, float pz,
        float bank, float pitch, float hoverPhase,
        bool sliding, bool shielded, bool turbo,
        float invulnTimer, int craftStyle, int thrusterHex, int hullTintHex, float time
    ) {
        bool blinkHide = (invulnTimer > 0.0f) && !turbo && ((static_cast<int>(time * 16.0f) % 2) == 0);

        float shScale = std::clamp(1.0f - py * 0.35f, 0.4f, 1.0f);
        drawMesh(meshes_.octaSphere, trsBox(px, 0.015f, pz, 0.54f * shScale, 0.01f, 0.88f * shScale), 3, 0x77000000);

        if (!blinkHide) {
            float bob = (!sliding && py <= 0.01f) ? (std::sin(hoverPhase) * 0.036f) : 0.0f;
            float baseHoverY = sliding ? 0.02f : 0.09f;
            float sy = sliding ? 0.55f : 1.0f;

            Mat4 craftM = mul(Mat4::translate(px, py + baseHoverY + bob, pz),
                          mul(Mat4::rotateZ(-bank * 28.0f),
                          mul(Mat4::rotateX(pitch * 35.0f), Mat4::scale(0.88f, 0.88f * sy, 0.94f))));
            drawMesh(meshes_.hoverCrafts[craftStyle], craftM, 4, hullTintHex);

            float flameLen = (turbo ? 0.82f : 0.36f) * (0.86f + 0.14f * std::sin(time * 40.0f));
            int flameCol = turbo ? 0xFFFF9F1C : thrusterHex;
            for (float nx : {-0.082f, 0.082f}) {
                Mat4 fm = mul(Mat4::translate(px, py + baseHoverY + bob, pz),
                          mul(Mat4::rotateZ(-bank * 28.0f),
                          mul(Mat4::translate(nx, 0.135f * sy, 0.44f + flameLen * 0.38f),
                              Mat4::scale(0.08f, 0.08f * sy, flameLen))));
                drawMesh(meshes_.octaSphere, fm, 3, flameCol);
            }
        }

        if (shielded || turbo) {
            int domeCol = turbo ? 0x46FF9F1C : 0x4438BDF8;
            Mat4 dm = mul(Mat4::translate(px, py + 0.28f, pz),
                      mul(Mat4::rotateY(time * 55.0f), Mat4::scale(0.88f, 0.64f, 1.22f)));
            drawMesh(meshes_.octaSphere, dm, 5, domeCol);
        }
    }

    /**
     * Holographic 3D Ghost Rival (translucent cyan/gold energy craft replaying your best run!).
     */
    void drawGhostHoverCraft(
        float gx, float gy, float gz,
        float bank, bool sliding, int craftStyle, float time
    ) {
        float bob = (!sliding && gy <= 0.01f) ? (std::sin(time * 6.5f) * 0.032f) : 0.0f;
        float baseHoverY = sliding ? 0.02f : 0.09f;
        float sy = sliding ? 0.55f : 1.0f;

        // Glowing holographic ground ring beneath ghost rival
        Mat4 ringM = mul(Mat4::translate(gx, 0.035f, gz),
                     mul(Mat4::rotateY(time * 80.0f),
                     mul(Mat4::rotateX(90.0f), Mat4::scale(0.36f, 0.36f, 0.10f))));
        drawMesh(meshes_.ringTorus, ringM, 5, 0x6638F0FF);

        // Translucent energy hologram craft body
        float pulse = 0.5f + 0.5f * std::sin(time * 10.0f);
        int holoCol = (pulse > 0.5f) ? static_cast<int>(0x6638E8FFu) : static_cast<int>(0x585CF0FFu);
        Mat4 craftM = mul(Mat4::translate(gx, gy + baseHoverY + bob, gz),
                      mul(Mat4::rotateZ(-bank * 28.0f), Mat4::scale(0.86f, 0.86f * sy, 0.92f)));
        drawMesh(meshes_.hoverCrafts[craftStyle], craftM, 5, holoCol);

        // Luminous ghost thruster trail
        float flameLen = 0.42f * (0.85f + 0.15f * std::sin(time * 32.0f));
        for (float nx : {-0.082f, 0.082f}) {
            Mat4 fm = mul(Mat4::translate(gx, gy + baseHoverY + bob, gz),
                      mul(Mat4::rotateZ(-bank * 28.0f),
                      mul(Mat4::translate(nx, 0.135f * sy, 0.44f + flameLen * 0.38f),
                          Mat4::scale(0.075f, 0.075f * sy, flameLen))));
            drawMesh(meshes_.octaSphere, fm, 5, 0x7780F8FF);
        }
    }

    /**
     * Full 3D Rigid-Body Tumbling Hover-Craft after fatal collision:
     * altitude-scaled asphalt shadow + 3-axis Euler tumble + sputtering dying sparks!
     */
    void drawCrashedHoverCraft(
        float cx, float cy, float cz,
        float pitchDeg, float yawDeg, float rollDeg,
        float elapsed, int craftStyle, int thrusterHex, int hullTintHex, float time
    ) {
        float shScale = std::clamp(1.0f - cy * 0.25f, 0.30f, 1.0f);
        drawMesh(meshes_.octaSphere, trsBox(cx, 0.015f, cz, 0.62f * shScale, 0.01f, 0.92f * shScale), 3, 0x77000000);

        Mat4 rotM = mul(Mat4::rotateY(yawDeg), mul(Mat4::rotateX(pitchDeg), Mat4::rotateZ(rollDeg)));
        Mat4 craftM = mul(Mat4::translate(cx, cy + 0.14f, cz),
                      mul(rotM, Mat4::scale(0.88f, 0.88f, 0.94f)));
        drawMesh(meshes_.hoverCrafts[craftStyle], craftM, 4, hullTintHex);

        // Sputtering damaged thruster spark burst in the first 1.5s of crash
        if (elapsed < 1.5f && std::sin(time * 42.0f) > -0.15f) {
            float flameLen = 0.24f * (1.0f - elapsed / 1.5f);
            int sputterCol = (std::sin(time * 28.0f) > 0.0f) ? static_cast<int>(0xFFFF6B1Au) : thrusterHex;
            Mat4 fm = mul(Mat4::translate(cx, cy + 0.14f, cz),
                      mul(rotM,
                      mul(Mat4::translate(0.08f, 0.14f, 0.44f),
                          Mat4::scale(0.11f, 0.11f, flameLen + 0.10f))));
            drawMesh(meshes_.octaSphere, fm, 3, sputterCol);
        }
    }

    /**
     * Live 360-degree Interactive 3D Hangar Showcase:
     * Holographic rotating turntable pedestal + close-up PBR sculpted Hover-Craft!
     */
    void drawHangarShowcase(int craftStyle, float yawDeg, int thrusterHex, int hullTintHex, float time) {
        const float cx = 0.0f;
        const float cz = -3.20f;
        const float pedY = 0.16f;

        // Ground shadow beneath pedestal
        drawMesh(meshes_.octaSphere, trsBox(cx, 0.015f, cz, 1.95f, 0.01f, 1.95f), 3, 0x88000000);

        // Dark brushed metallic pedestal deck
        drawMesh(meshes_.cylinder, trsBox(cx, 0.02f, cz, 1.56f, 0.14f, 1.56f), 4, 0xFF1A263A);
        drawMesh(meshes_.cylinder, trsBox(cx, 0.16f, cz, 1.32f, 0.04f, 1.32f), 4, 0xFF283A54);

        // Outer glowing rotating holographic ring matching craft's thruster color
        Mat4 outerRing = mul(Mat4::translate(cx, pedY + 0.04f, cz),
                         mul(Mat4::rotateY(time * 36.0f),
                         mul(Mat4::rotateX(90.0f), Mat4::scale(0.84f, 0.84f, 0.20f))));
        drawMesh(meshes_.ringTorus, outerRing, 3, thrusterHex);

        // Inner counter-rotating subtle white-gold hologram ring
        Mat4 innerRing = mul(Mat4::translate(cx, pedY + 0.06f, cz),
                         mul(Mat4::rotateY(-time * 52.0f),
                         mul(Mat4::rotateX(90.0f), Mat4::scale(0.56f, 0.56f, 0.14f))));
        drawMesh(meshes_.ringTorus, innerRing, 3, 0x99FFF3B0);

        // Floating sculpted 3D Hover-Craft rotated cleanly around Y by user's drag yawDeg
        float bob = std::sin(time * 3.0f) * 0.035f;
        float craftBaseY = pedY + 0.22f + bob;
        float sc = 1.18f;

        Mat4 craftM = mul(Mat4::translate(cx, craftBaseY, cz),
                      mul(Mat4::rotateY(yawDeg),
                      mul(Mat4::rotateZ(std::sin(time * 1.7f) * 3.5f),
                          Mat4::scale(sc, sc, sc))));
        drawMesh(meshes_.hoverCrafts[craftStyle], craftM, 4, hullTintHex);

        // Pulsing twin thruster flames rotating cleanly with the craft!
        float flameLen = 0.42f * (0.86f + 0.14f * std::sin(time * 32.0f));
        for (float nx : {-0.09f, 0.09f}) {
            Mat4 fm = mul(Mat4::translate(cx, craftBaseY, cz),
                      mul(Mat4::rotateY(yawDeg),
                      mul(Mat4::translate(nx * sc, 0.155f * sc, (0.46f + flameLen * 0.35f) * sc),
                          Mat4::scale(0.095f, 0.095f, flameLen * sc))));
            drawMesh(meshes_.octaSphere, fm, 3, thrusterHex);
        }
    }

    /**
     * Boss Event: 3D Police / Interceptor Patrol Drone with alternating red-blue
     * HDR bloom strobes, twin rotors, and exact 3D red laser lock-on beam!
     */
    void drawBossPatrolDrone(float bx, float by, float bz, float lockTimer, float targetX, float time) {
        float hoverBob = std::sin(time * 6.5f) * 0.07f;
        float y = by + hoverBob;
        float bankDeg = std::clamp((targetX - bx) * 26.0f, -20.0f, 20.0f);

        Mat4 droneM = mul(Mat4::translate(bx, y, bz),
                      mul(Mat4::rotateZ(-bankDeg), Mat4::scale(1.08f, 1.08f, 1.08f)));
        drawMesh(meshes_.bossDroneMesh, droneM, 4, 0xFFFFFFFF);

        // Alternating flashing Red / Blue Police Strobe Lights (HDR Bloom!)
        bool phaseA = (std::sin(time * 18.0f) > 0.0f);
        int leftStrobe  = phaseA ? 0xFFFF1E38 : 0xFF1E90FF;
        int rightStrobe = phaseA ? 0xFF1E90FF : 0xFFFF1E38;
        drawMesh(meshes_.octaSphere, trsBox(bx - 0.34f, y + 0.24f, bz + 0.04f, 0.18f, 0.14f, 0.18f), 3, leftStrobe);
        drawMesh(meshes_.octaSphere, trsBox(bx + 0.34f, y + 0.24f, bz + 0.04f, 0.18f, 0.14f, 0.18f), 3, rightStrobe);

        // Twin high-speed glowing rotors above nacelles
        for (float rx : {-0.84f, 0.84f}) {
            Mat4 rm = mul(Mat4::translate(bx + rx, y + 0.20f, bz + 0.05f),
                      mul(Mat4::rotateY(time * 920.0f), Mat4::scale(0.54f, 0.028f, 0.085f)));
            drawMesh(meshes_.unitBox, rm, 3, 0xFF7DD3FC);
        }

        // Laser Lock-On Telegraph Beam + Pulsing Ground Reticle!
        if (lockTimer > 0.0f) {
            float tz = bz - 1.50f; // Matches GameEngine mine drop z = bossDrone.z + 1.5f
            Vec3 p0{bx, y - 0.20f, bz + 0.06f};
            Vec3 p1{targetX, 0.03f, tz};
            Vec3 diff{p1.x - p0.x, p1.y - p0.y, p1.z - p0.z};
            float len = std::sqrt(diff.x * diff.x + diff.y * diff.y + diff.z * diff.z);
            if (len > 0.05f) {
                Vec3 up{diff.x / len, diff.y / len, diff.z / len};
                Vec3 ref = (std::abs(up.z) < 0.9f) ? Vec3{0.0f, 0.0f, 1.0f} : Vec3{1.0f, 0.0f, 0.0f};
                Vec3 side = normalize(cross(ref, up));
                Vec3 fwd = cross(up, side);
                float thick = 0.055f + 0.035f * std::abs(std::sin(time * 28.0f));
                Mat4 beamM = Mat4::identity();
                beamM.m[0] = side.x * thick; beamM.m[1] = side.y * thick; beamM.m[2] = side.z * thick; beamM.m[3] = 0.0f;
                beamM.m[4] = up.x * len;     beamM.m[5] = up.y * len;     beamM.m[6] = up.z * len;     beamM.m[7] = 0.0f;
                beamM.m[8] = fwd.x * thick;  beamM.m[9] = fwd.y * thick;  beamM.m[10] = fwd.z * thick; beamM.m[11] = 0.0f;
                beamM.m[12] = p0.x;          beamM.m[13] = p0.y;          beamM.m[14] = p0.z;          beamM.m[15] = 1.0f;
                drawMesh(meshes_.cylinder, beamM, 3, 0xFFFF2A3C);
            }

            // Pulsing red target lock ring on the asphalt lane
            float pulse = 0.34f + 0.12f * std::sin(time * 26.0f);
            Mat4 targetM = mul(Mat4::translate(targetX, 0.04f, tz),
                           mul(Mat4::rotateX(90.0f), Mat4::scale(pulse, pulse, 0.18f)));
            drawMesh(meshes_.ringTorus, targetM, 3, 0xFFFF2A3C);
            drawMesh(meshes_.octaSphere, trsBox(targetX, 0.06f, tz, 0.16f, 0.06f, 0.16f), 3, 0xFFFFD166);
        }
    }

    void drawSegment(const Vec3& p0, const Vec3& p1, float thick, int matType, int argb) {
        Vec3 diff{p1.x - p0.x, p1.y - p0.y, p1.z - p0.z};
        float len = std::sqrt(diff.x * diff.x + diff.y * diff.y + diff.z * diff.z);
        if (len < 0.05f) return;
        Vec3 up{diff.x / len, diff.y / len, diff.z / len};
        Vec3 ref = (std::abs(up.z) < 0.9f) ? Vec3{0.0f, 0.0f, 1.0f} : Vec3{1.0f, 0.0f, 0.0f};
        Vec3 side = normalize(cross(ref, up));
        Vec3 fwd = cross(up, side);
        Mat4 segM = Mat4::identity();
        segM.m[0] = side.x * thick; segM.m[1] = side.y * thick; segM.m[2] = side.z * thick; segM.m[3] = 0.0f;
        segM.m[4] = up.x * len;     segM.m[5] = up.y * len;     segM.m[6] = up.z * len;     segM.m[7] = 0.0f;
        segM.m[8] = fwd.x * thick;  segM.m[9] = fwd.y * thick;  segM.m[10] = fwd.z * thick; segM.m[11] = 0.0f;
        segM.m[12] = p0.x;          segM.m[13] = p0.y;          segM.m[14] = p0.z;          segM.m[15] = 1.0f;
        drawMesh(meshes_.cylinder, segM, matType, argb);
    }

    void drawDowntownBuilding(
        float bx, float bz, float bw, float bh, float bd,
        int variant, int hasAwning, int arch, int cityId,
        const int* pal, int quality, float blackout, float time
    ) {
        float glZ = -bz;
        int wallCol = (variant == 0) ? pal[6] : pal[7];
        int roofCol = pal[9];
        float sideSign = (bx < 0.0f) ? -1.0f : 1.0f;
        float sideIn = (bx < 0.0f) ? (bx + bw * 0.5f + 0.13f) : (bx - bw * 0.5f - 0.13f);

        switch (arch) {
            case 1: {
                // Art-Deco 3-tier stepped setback tower + spire + blinking aviation beacon
                float h1 = bh * 0.44f, h2 = bh * 0.34f, h3 = bh * 0.27f;
                drawMesh(meshes_.unitBox, trsBox(bx, 0.0f, glZ, bw, h1, bd), 1, wallCol);
                drawMesh(meshes_.unitBox, trsBox(bx, h1, glZ, bw * 1.04f, 0.12f, bd * 1.03f), 0, roofCol);
                drawMesh(meshes_.unitBox, trsBox(bx, h1, glZ, bw * 0.78f, h2, bd * 0.78f), 1, pal[7]);
                drawMesh(meshes_.unitBox, trsBox(bx, h1 + h2, glZ, bw * 0.82f, 0.10f, bd * 0.80f), 0, roofCol);
                drawMesh(meshes_.unitBox, trsBox(bx, h1 + h2, glZ, bw * 0.52f, h3, bd * 0.52f), 1, wallCol);
                float topY = h1 + h2 + h3;
                drawMesh(meshes_.pyramid, trsBox(bx, topY, glZ, bw * 0.44f, 0.75f, bd * 0.44f), 0, roofCol);
                drawMesh(meshes_.cylinder, trsBox(bx, topY + 0.6f, glZ, 0.07f, 1.35f, 0.07f), 0, 0xFF94A3B8);
                if (std::sin(time * 4.5f + bx) > 0.2f) {
                    drawMesh(meshes_.octaSphere, trsBox(bx, topY + 1.98f, glZ, 0.14f, 0.14f, 0.14f), 3, 0xFFFF2A3C);
                }
                break;
            }
            case 2: {
                // Domed Cultural Pavilion — stone base + cylindrical drum + copper/gold dome + finial
                drawMesh(meshes_.unitBox, trsBox(bx, 0.0f, glZ, bw, bh * 0.68f, bd), 1, wallCol);
                drawMesh(meshes_.unitBox, trsBox(bx, bh * 0.68f, glZ, bw * 1.06f, 0.16f, bd * 1.04f), 0, pal[14]);
                float drumD = std::min(bw, bd) * 0.78f;
                drawMesh(meshes_.cylinder, trsBox(bx, bh * 0.68f, glZ, drumD, 0.55f, drumD), 1, pal[6]);
                int domeCol = (cityId == 4 || cityId == 6) ? static_cast<int>(0xFFC9A24Bu)
                            : (cityId == 0) ? static_cast<int>(0xFF3E7872u)
                            : roofCol;
                drawMesh(meshes_.octaSphere, trsBox(bx, bh * 0.68f + 0.55f, glZ, drumD * 0.96f, drumD * 0.85f, drumD * 0.96f), 0, domeCol);
                drawMesh(meshes_.cylinder, trsBox(bx, bh * 0.68f + 0.55f + drumD * 0.42f, glZ, 0.08f, 0.58f, 0.08f), 3, 0xFFFFD43B);
                break;
            }
            case 3: {
                // Twin Pitched-Roof Townhouses breaking wide blocks along Z
                float subD = bd * 0.47f;
                for (int k = 0; k < 2; ++k) {
                    float tz = glZ + (k == 0 ? -bd * 0.26f : bd * 0.26f);
                    float th = bh * (k == 0 ? 0.92f : 1.08f);
                    int tc = ((variant + k) % 2 == 0) ? pal[6] : pal[7];
                    drawMesh(meshes_.unitBox, trsBox(bx, 0.0f, tz, bw, th, subD), 1, tc);
                    drawMesh(meshes_.pyramid, trsBox(bx, th, tz, bw * 1.06f, 0.88f, subD * 1.06f), 0, roofCol);
                    // Chimney stack
                    drawMesh(meshes_.unitBox, trsBox(bx + sideSign * bw * 0.24f, th + 0.15f, tz, 0.18f, 0.72f, 0.18f), 0, pal[8]);
                }
                break;
            }
            case 4: {
                // Modern Cylindrical Glass Tower + glowing crown band + rooftop helipad ring
                float podH = 1.05f;
                drawMesh(meshes_.unitBox, trsBox(bx, 0.0f, glZ, bw * 1.04f, podH, bd * 0.92f), 1, pal[7]);
                float cylD = std::min(bw, bd) * 0.92f;
                drawMesh(meshes_.cylinder, trsBox(bx, podH, glZ, cylD, bh - podH, cylD), 1, pal[6]);
                drawMesh(meshes_.cylinder, trsBox(bx, bh - 0.18f, glZ, cylD * 1.05f, 0.16f, cylD * 1.05f), 3, pal[10]);
                drawMesh(meshes_.cylinder, trsBox(bx, bh, glZ, cylD * 0.98f, 0.10f, cylD * 0.98f), 0, roofCol);
                if (quality >= 1) {
                    Mat4 hRing = mul(Mat4::translate(bx, bh + 0.12f, glZ),
                                 mul(Mat4::rotateX(90.0f), Mat4::scale(cylD * 0.34f, cylD * 0.34f, 0.10f)));
                    drawMesh(meshes_.ringTorus, hRing, 3, 0xFFFFD43B);
                }
                break;
            }
            case 5: {
                // Open Courtyard Plaza — recessed pavilion leaves a sunny break/alley right beside the curb!
                float recX = bx + sideSign * 1.15f;
                drawMesh(meshes_.unitBox, trsBox(recX, 0.0f, glZ, bw * 0.95f, bh, bd * 0.85f), 1, wallCol);
                drawMesh(meshes_.unitBox, trsBox(recX, bh, glZ, bw, 0.14f, bd * 0.88f), 0, roofCol);
                // Low planter wall & sunlit courtyard tree right beside the avenue
                float plazaX = bx - sideSign * (bw * 0.25f);
                drawMesh(meshes_.unitBox, trsBox(plazaX, 0.0f, glZ, bw * 0.42f, 0.28f, bd * 0.56f), 0, pal[14]);
                drawMesh(meshes_.cylinder, trsBox(plazaX, 0.28f, glZ, 0.12f, 0.90f, 0.12f), 0, 0xFF6B4F3B);
                drawMesh(meshes_.octaSphere, trsBox(plazaX, 1.32f, glZ, 0.72f, 0.74f, 0.72f), 0, 0xFF3E8E5A);
                // Small glowing transit kiosk
                drawMesh(meshes_.unitBox, trsBox(plazaX, 0.0f, glZ + 1.25f, 0.52f, 0.86f, 0.65f), 0, pal[12]);
                drawMesh(meshes_.unitBox, trsBox(plazaX, 0.62f, glZ + 1.25f, 0.56f, 0.18f, 0.68f), 3, pal[10]);
                break;
            }
            case 6: {
                // Skybridge Overpass Tower — left tower casts an illuminated glass bridge high across the road!
                drawMesh(meshes_.unitBox, trsBox(bx, 0.0f, glZ, bw, bh, bd * 0.92f), 1, wallCol);
                drawMesh(meshes_.unitBox, trsBox(bx, bh, glZ, bw * 1.04f, 0.14f, bd * 0.95f), 0, roofCol);
                if (bx < 0.0f && quality >= 1 && bz > 4.0f && bz < 76.0f) {
                    float bridgeY = 4.65f;
                    drawMesh(meshes_.unitBox, trsBox(0.0f, bridgeY, glZ, 4.10f, 0.62f, 1.35f), 0, 0xFF1F354C);
                    drawMesh(meshes_.unitBox, trsBox(0.0f, bridgeY + 0.14f, glZ + 0.69f, 3.80f, 0.34f, 0.04f), 3, pal[10]);
                    drawMesh(meshes_.unitBox, trsBox(0.0f, bridgeY - 0.04f, glZ, 4.00f, 0.06f, 1.38f), 3, pal[22]);
                }
                break;
            }
            default: {
                // Classic Corner Block + cornice ledge + rooftop water tank (or glowing billboard in modern cities)
                drawMesh(meshes_.unitBox, trsBox(bx, 0.0f, glZ, bw, bh, bd), 1, wallCol);
                drawMesh(meshes_.unitBox, trsBox(bx, bh, glZ, bw * 1.04f, 0.14f, bd * 1.02f), 0, roofCol);
                if (quality >= 1 && bz < 62.0f) {
                    drawMesh(meshes_.unitBox, trsBox(bx + sideSign * 0.15f, bh + 0.14f, glZ - 0.35f, bw * 0.44f, 0.56f, bd * 0.36f), 0, pal[8]);
                    if (cityId == 1 || cityId == 3 || cityId == 6) {
                        // Glowing rooftop billboard facing approaching player
                        drawMesh(meshes_.unitBox, trsBox(bx - sideSign * bw * 0.28f, bh + 0.35f, glZ + bd * 0.36f, 0.88f, 0.52f, 0.08f), 3, variant == 0 ? pal[10] : pal[12]);
                    } else {
                        // Rooftop wooden/steel water tank on stilts
                        drawMesh(meshes_.cylinder, trsBox(bx - sideSign * 0.18f, bh + 0.44f, glZ + 0.55f, 0.46f, 0.54f, 0.46f), 0, 0xFF7B5E42);
                        drawMesh(meshes_.pyramid, trsBox(bx - sideSign * 0.18f, bh + 0.98f, glZ + 0.55f, 0.52f, 0.26f, 0.52f), 0, roofCol);
                    }
                }
                break;
            }
        }

        // Ground-floor awnings & neon trim for street-facing archetypes (not courtyard plaza 5)
        if (quality >= 1 && hasAwning > 0 && arch != 5 && bz < 58.0f) {
            drawMesh(meshes_.unitBox, trsBox(sideIn, 0.58f, glZ, 0.25f, 0.10f, bd * 0.72f), 0, pal[12]);
            if (quality == 2 && (cityId == 1 || cityId == 3 || cityId == 6 || blackout > 0.3f)) {
                drawMesh(meshes_.unitBox, trsBox(sideIn, 0.70f, glZ, 0.04f, 0.08f, bd * 0.55f), 3, pal[10]);
            }
        }
    }

    void drawBridgeSegment(float bx, float bz, float bd, int arch, const int* pal, int quality, float time) {
        float glZ = -bz;
        if (bx < 0.0f) {
            // Left & right continuous steel deck girders & safety guardrails
            for (float s : {-1.0f, 1.0f}) {
                drawMesh(meshes_.unitBox, trsBox(s * 1.32f, 0.0f, glZ, 0.22f, 0.28f, bd), 0, 0xFF2E3A48);
                drawMesh(meshes_.unitBox, trsBox(s * 1.30f, 0.56f, glZ, 0.10f, 0.08f, bd), 0, 0xFF94A3B8);
                if (quality >= 1) {
                    for (float oz : {-bd * 0.32f, 0.0f, bd * 0.32f}) {
                        drawMesh(meshes_.unitBox, trsBox(s * 1.30f, 0.26f, glZ + oz, 0.06f, 0.32f, 0.06f), 0, 0xFF475569);
                    }
                }
            }
            // Monumental Suspension H-Pylon Tower + Stay Cables every 4 segments
            if (arch == 0) {
                for (float s : {-1.0f, 1.0f}) {
                    drawMesh(meshes_.unitBox, trsBox(s * 1.56f, 0.0f, glZ, 0.38f, 7.45f, 0.52f), 0, pal[12]);
                    if (std::sin(time * 3.8f + glZ) > 0.0f) {
                        drawMesh(meshes_.octaSphere, trsBox(s * 1.56f, 7.58f, glZ, 0.18f, 0.18f, 0.18f), 3, 0xFFFF2A3C);
                    }
                    if (quality >= 1) {
                        drawSegment({s * 1.52f, 7.0f, glZ}, {s * 1.34f, 0.58f, glZ + 4.8f}, 0.045f, 0, 0xFFCBD5E1);
                        drawSegment({s * 1.52f, 7.0f, glZ}, {s * 1.34f, 0.58f, glZ - 4.8f}, 0.045f, 0, 0xFFCBD5E1);
                        drawSegment({s * 1.52f, 5.4f, glZ}, {s * 1.34f, 0.58f, glZ + 2.6f}, 0.036f, 0, 0xFFCBD5E1);
                        drawSegment({s * 1.52f, 5.4f, glZ}, {s * 1.34f, 0.58f, glZ - 2.6f}, 0.036f, 0, 0xFFCBD5E1);
                    }
                }
                // High crossbeam cleanly above camera & ramp arcs
                drawMesh(meshes_.unitBox, trsBox(0.0f, 4.85f, glZ, 3.45f, 0.42f, 0.44f), 0, pal[12]);
                drawMesh(meshes_.unitBox, trsBox(0.0f, 6.65f, glZ, 3.45f, 0.34f, 0.38f), 0, pal[12]);
                drawMesh(meshes_.unitBox, trsBox(0.0f, 4.80f, glZ + 0.24f, 3.20f, 0.08f, 0.04f), 3, 0xFFFFE59E);
            }
        }
    }

    void drawTunnelSegment(float bx, float bz, float bd, int arch, const int* pal, int quality, float blackout, float time) {
        float glZ = -bz;
        float wallD = std::max(bd, 5.65f);
        if (bx < 0.0f) {
            // Solid enclosing left & right concrete walls + vaulted ceiling slab
            drawMesh(meshes_.unitBox, trsBox(-1.85f, 0.0f, glZ, 0.58f, 4.55f, wallD), 0, 0xFF28303B);
            drawMesh(meshes_.unitBox, trsBox(1.85f, 0.0f, glZ, 0.58f, 4.55f, wallD), 0, 0xFF28303B);
            drawMesh(meshes_.unitBox, trsBox(0.0f, 4.46f, glZ, 4.28f, 0.42f, wallD), 0, 0xFF1F2630);
            // Structural steel rib arch
            drawMesh(meshes_.unitBox, trsBox(-1.54f, 0.0f, glZ, 0.14f, 4.40f, 0.36f), 0, 0xFF3E4A59);
            drawMesh(meshes_.unitBox, trsBox(1.54f, 0.0f, glZ, 0.14f, 4.40f, 0.36f), 0, 0xFF3E4A59);
            drawMesh(meshes_.unitBox, trsBox(0.0f, 4.30f, glZ, 3.22f, 0.22f, 0.36f), 0, 0xFF3E4A59);
            // Recessed glowing LED ceiling strip (cyan or warm amber pulse!)
            int stripCol = (arch == 0) ? static_cast<int>(0xFF38BDF8u) : static_cast<int>(0xFFFFD43Bu);
            drawMesh(meshes_.unitBox, trsBox(0.0f, 4.24f, glZ, 0.90f, 0.08f, wallD * 0.52f), 3, stripCol);
            // Side wall safety chevron reflectors
            if (quality >= 1) {
                float glow = 0.72f + 0.28f * std::sin(time * 6.0f + bz * 0.2f);
                int markerCol = (glow > 0.85f || blackout > 0.2f) ? static_cast<int>(0xFFFFB703u) : static_cast<int>(0xFFD98A2Bu);
                drawMesh(meshes_.unitBox, trsBox(-1.50f, 0.92f, glZ, 0.06f, 0.24f, 0.48f), 3, markerCol);
                drawMesh(meshes_.unitBox, trsBox(1.50f, 0.92f, glZ, 0.06f, 0.24f, 0.48f), 3, markerCol);
            }
        } else if (quality >= 1) {
            // Right-side ventilation louver box (no ceiling so zero z-fighting!)
            drawMesh(meshes_.unitBox, trsBox(1.50f, 2.25f, glZ, 0.12f, 0.65f, 1.35f), 0, pal[21]);
        }
    }

    void drawHarborSegment(float bx, float bz, float bw, float bh, float bd, int variant, int arch, const int* pal, int quality, float time) {
        static constexpr uint32_t kContCols[4] = {0xFFC83E37u, 0xFF1D6F8Au, 0xFFD98A2Bu, 0xFF2B4C6Fu};
        float glZ = -bz;
        float sideSign = (bx < 0.0f) ? -1.0f : 1.0f;

        if (bx < 0.0f && arch == 0) {
            // Towering Port Gantry Crane beside the pier
            float cx = -2.85f;
            drawMesh(meshes_.unitBox, trsBox(cx - 0.55f, 0.0f, glZ, 0.28f, 6.2f, 0.34f), 0, 0xFFE9A825);
            drawMesh(meshes_.unitBox, trsBox(cx + 0.55f, 0.0f, glZ, 0.28f, 6.2f, 0.34f), 0, 0xFFE9A825);
            drawMesh(meshes_.unitBox, trsBox(cx, 5.25f, glZ, 3.85f, 0.34f, 0.42f), 0, 0xFFD62828);
            drawMesh(meshes_.unitBox, trsBox(cx + 0.9f, 5.60f, glZ, 0.55f, 0.48f, 0.52f), 0, 0xFFF4F6FA);
            if (std::sin(time * 4.2f) > 0.0f) {
                drawMesh(meshes_.octaSphere, trsBox(cx, 6.32f, glZ, 0.18f, 0.18f, 0.18f), 3, 0xFFFF2A3C);
            }
            if (quality >= 1) {
                drawSegment({cx, 6.18f, glZ}, {cx + 1.8f, 5.38f, glZ}, 0.045f, 0, 0xFF26303B);
                drawSegment({cx, 6.18f, glZ}, {cx - 1.6f, 5.38f, glZ}, 0.045f, 0, 0xFF26303B);
            }
        } else {
            // Stacked photorealistic corrugated shipping containers on concrete dock pier
            bindPrimaryPbrSlot(kContainerSlot);
            int tiers = 1 + (variant % 3);
            for (int t = 0; t < tiers; ++t) {
                int cCol = static_cast<int>(kContCols[(variant + t) & 3]);
                float tierY = t * 1.02f;
                drawMesh(meshes_.unitBox, trsBox(bx + sideSign * (t * 0.06f), tierY, glZ, bw * 0.92f, 0.96f, bd * 0.88f), 6, cCol);
                drawMesh(meshes_.unitBox, trsBox(bx - sideSign * (bw * 0.44f), tierY, glZ + bd * 0.38f, 0.08f, 0.96f, 0.08f), 0, pal[21]);
            }
            if (quality >= 2 && arch == 2) {
                drawMesh(meshes_.unitBox, trsBox(bx, tiers * 1.02f, glZ, 0.55f, 0.25f, 0.85f), 0, pal[8]);
            }
        }
    }

    void drawParkSegment(float bx, float bz, float bw, float bh, float bd, int arch, int cityId, const int* pal, int quality) {
        float glZ = -bz;
        float sideSign = (bx < 0.0f) ? -1.0f : 1.0f;
        int leafCol = (cityId == 4 || cityId == 6) ? static_cast<int>(0xFF5A8F4Au) : static_cast<int>(0xFF3E8E5Au);

        // Low sculpted green hedge edging the stone promenade with photorealistic foliage PBR
        bindPrimaryPbrSlot(kGrassSlot);
        drawMesh(meshes_.unitBox, trsBox(bx - sideSign * 0.45f, 0.0f, glZ, 0.42f, 0.48f, bd * 0.88f), 7, 0xFF66B274);

        if (arch == 0) {
            // Stone Park Fountain with realistic shimmering Fresnel water pool & plume!
            drawMesh(meshes_.cylinder, trsBox(bx + sideSign * 0.45f, 0.0f, glZ, 1.55f, 0.32f, 1.55f), 0, 0xFFE6E1D6);
            drawMesh(meshes_.cylinder, trsBox(bx + sideSign * 0.45f, 0.30f, glZ, 1.32f, 0.06f, 1.32f), 8, 0xFF38BDF8);
            drawMesh(meshes_.cylinder, trsBox(bx + sideSign * 0.45f, 0.30f, glZ, 0.28f, 0.95f, 0.28f), 0, 0xFFD9D3C7);
            drawMesh(meshes_.octaSphere, trsBox(bx + sideSign * 0.45f, 1.35f, glZ, 0.42f, 0.36f, 0.42f), 8, 0xFFB8F0FF);
        } else if (arch == 1) {
            // Multi-tier Pine Grove
            for (float oz : {-1.1f, 0.95f}) {
                float tx = bx + sideSign * (0.28f + (oz > 0.0f ? 0.35f : 0.0f));
                drawMesh(meshes_.cylinder, trsBox(tx, 0.0f, glZ + oz, 0.16f, 0.85f, 0.16f), 0, 0xFF5B3F2E);
                drawMesh(meshes_.pyramid, trsBox(tx, 0.72f, glZ + oz, 1.12f, 1.35f, 1.12f), 0, 0xFF235C41);
                drawMesh(meshes_.pyramid, trsBox(tx, 1.60f, glZ + oz, 0.78f, 1.15f, 0.78f), 0, 0xFF2D7A52);
            }
        } else if (arch == 2) {
            // Classical white stone park pergola / gazebo
            drawMesh(meshes_.unitBox, trsBox(bx + sideSign * 0.35f, 0.0f, glZ - 1.1f, 0.18f, 1.95f, 0.18f), 0, 0xFFF2ECE2);
            drawMesh(meshes_.unitBox, trsBox(bx + sideSign * 0.35f, 0.0f, glZ + 1.1f, 0.18f, 1.95f, 0.18f), 0, 0xFFF2ECE2);
            drawMesh(meshes_.unitBox, trsBox(bx + sideSign * 0.35f, 1.95f, glZ, 1.05f, 0.22f, 2.55f), 0, 0xFFE6DDD0);
            if (quality >= 1) {
                drawMesh(meshes_.octaSphere, trsBox(bx + sideSign * 0.35f, 2.28f, glZ, 0.85f, 0.45f, 1.65f), 0, leafCol);
            }
        } else {
            // Lush Oak Tree cluster
            drawMesh(meshes_.cylinder, trsBox(bx + sideSign * 0.35f, 0.0f, glZ, 0.20f, 1.25f, 0.20f), 0, 0xFF6B4F3B);
            drawMesh(meshes_.octaSphere, trsBox(bx + sideSign * 0.35f, 1.85f, glZ, 1.38f, 1.22f, 1.38f), 0, leafCol);
            drawMesh(meshes_.octaSphere, trsBox(bx + sideSign * 0.85f, 1.45f, glZ + 1.1f, 0.96f, 0.88f, 0.96f), 0, pal[22] == 0 ? leafCol : 0xFF2E7D4E);
        }
    }

    void drawBazaarSegment(float bx, float bz, float bw, float bh, float bd, int variant, int arch, const int* pal, int quality, float time) {
        static constexpr uint32_t kAwningCols[4] = {0xFFD62828u, 0xFF1D8A99u, 0xFFE9A825u, 0xFF2A7B5Fu};
        float glZ = -bz;
        float sideIn = (bx < 0.0f) ? (bx + bw * 0.5f + 0.18f) : (bx - bw * 0.5f - 0.18f);
        int awningCol = static_cast<int>(kAwningCols[std::clamp(variant + arch, 0, 10) & 3]);

        // Low warm vaulted market stall building
        drawMesh(meshes_.unitBox, trsBox(bx, 0.0f, glZ, bw, bh, bd * 0.90f), 1, (variant % 2 == 0) ? pal[6] : pal[7]);
        drawMesh(meshes_.unitBox, trsBox(bx, bh, glZ, bw * 1.05f, 0.14f, bd * 0.94f), 0, pal[9]);
        // Vibrant striped cloth stall canopy
        drawMesh(meshes_.unitBox, trsBox(sideIn, 1.05f, glZ, 0.52f, 0.12f, bd * 0.82f), 0, awningCol);
        // Display crates beneath canopy
        drawMesh(meshes_.unitBox, trsBox(sideIn, 0.0f, glZ - 0.65f, 0.34f, 0.36f, 0.44f), 0, 0xFFB8885A);
        drawMesh(meshes_.unitBox, trsBox(sideIn, 0.0f, glZ + 0.55f, 0.34f, 0.32f, 0.40f), 0, awningCol);

        // Overhead glowing warm lantern garland strung across the avenue!
        if (bx < 0.0f && (arch % 2 == 0) && quality >= 1 && bz > 3.0f && bz < 70.0f) {
            drawSegment({-1.50f, 4.18f, glZ}, {1.50f, 4.18f, glZ}, 0.025f, 0, 0xFF3E2E22);
            for (int k = 0; k < 5; ++k) {
                float lx = -1.0f + k * 0.50f;
                float sway = std::sin(time * 2.5f + k * 1.1f + bz) * 0.04f;
                int lCol = (k % 2 == 0) ? static_cast<int>(0xFFFFB740u) : static_cast<int>(0xFFFF6B4Au);
                drawMesh(meshes_.octaSphere, trsBox(lx + sway, 3.96f - std::abs(lx) * 0.10f, glZ, 0.18f, 0.24f, 0.18f), 3, lCol);
            }
        }
    }

    void drawLandmark(int cityId, const int* pal, float time) {
        float lz = -78.0f;
        if (cityId == 0) {
            // Istanbul: Galata Tower + Bosphorus Bridge
            drawMesh(meshes_.cylinder, trsBox(-3.2f, 0.0f, lz, 2.3f, 11.8f, 2.3f), 0, pal[5]);
            drawMesh(meshes_.pyramid, trsBox(-3.2f, 11.8f, lz, 2.7f, 4.5f, 2.7f), 0, pal[9]);
            drawMesh(meshes_.octaSphere, trsBox(-3.2f, 16.5f, lz, 0.6f, 0.6f, 0.6f), 3, 0xFFFFE59E);
            drawMesh(meshes_.unitBox, trsBox(-14.0f, 0.0f, lz - 6.0f, 1.15f, 12.5f, 1.15f), 0, pal[12]);
            drawMesh(meshes_.unitBox, trsBox(14.0f, 0.0f, lz - 6.0f, 1.15f, 12.5f, 1.15f), 0, pal[12]);
            drawMesh(meshes_.unitBox, trsBox(0.0f, 3.8f, lz - 6.0f, 38.0f, 0.55f, 1.0f), 0, pal[5]);
            drawMesh(meshes_.unitBox, trsBox(0.0f, 4.3f, lz - 5.5f, 36.0f, 0.16f, 0.2f), 3, 0xFFFFE59E);
        } else if (cityId == 1) {
            // Tokyo: Tokyo Tower + Shinkansen bullet train
            drawMesh(meshes_.pyramid, trsBox(1.8f, 0.0f, lz, 5.5f, 18.0f, 5.5f), 0, pal[12]);
            drawMesh(meshes_.unitBox, trsBox(1.8f, 7.6f, lz, 3.3f, 0.9f, 3.3f), 3, 0xFFF4F6FA);
            drawMesh(meshes_.octaSphere, trsBox(1.8f, 18.2f, lz, 0.7f, 0.7f, 0.7f), 3, 0xFFFF595E);
            float trainX = std::fmod(time * 16.5f, 56.0f) - 28.0f;
            drawMesh(meshes_.unitBox, trsBox(0.0f, 3.2f, lz + 6.0f, 54.0f, 0.6f, 1.1f), 0, pal[5]);
            drawMesh(meshes_.unitBox, trsBox(trainX, 3.85f, lz + 6.0f, 10.5f, 0.95f, 0.95f), 3, 0xFFF8FAFC);
        } else if (cityId == 2) {
            // Paris: Eiffel Tower
            drawMesh(meshes_.pyramid, trsBox(0.0f, 0.0f, lz, 7.4f, 19.8f, 7.4f), 0, pal[5]);
            drawMesh(meshes_.unitBox, trsBox(0.0f, 6.2f, lz, 5.3f, 0.65f, 5.3f), 0, pal[4]);
            drawMesh(meshes_.unitBox, trsBox(0.0f, 11.4f, lz, 3.1f, 0.55f, 3.1f), 0, pal[4]);
            drawMesh(meshes_.octaSphere, trsBox(0.0f, 20.0f, lz, 0.95f, 0.95f, 0.95f), 3, 0xFFFFE59E);
        } else if (cityId == 3) {
            // New York: Empire State skyline
            drawMesh(meshes_.unitBox, trsBox(-1.6f, 0.0f, lz, 5.8f, 12.6f, 5.8f), 1, pal[5]);
            drawMesh(meshes_.unitBox, trsBox(-1.6f, 12.6f, lz, 3.8f, 4.3f, 3.8f), 1, pal[4]);
            drawMesh(meshes_.cylinder, trsBox(-1.6f, 16.9f, lz, 0.55f, 4.5f, 0.55f), 3, 0xFFFFE59E);
            drawMesh(meshes_.unitBox, trsBox(7.6f, 0.0f, lz - 4.0f, 4.5f, 15.0f, 4.5f), 1, pal[4]);
        } else if (cityId == 4) {
            // Cairo: Great Pyramids of Giza
            drawMesh(meshes_.pyramid, trsBox(-10.8f, 0.0f, lz - 2.0f, 11.8f, 8.4f, 11.8f), 0, pal[4]);
            drawMesh(meshes_.pyramid, trsBox(1.5f, 0.0f, lz - 5.0f, 16.8f, 12.8f, 16.8f), 0, pal[4]);
            drawMesh(meshes_.pyramid, trsBox(13.8f, 0.0f, lz, 10.0f, 7.2f, 10.0f), 0, pal[5]);
            drawMesh(meshes_.pyramid, trsBox(1.5f, 11.6f, lz - 5.0f, 1.8f, 1.4f, 1.8f), 3, 0xFFFFD43B);
        } else if (cityId == 5) {
            // London: Big Ben Gothic Clock Tower + Rotating London Eye Ferris Wheel!
            drawMesh(meshes_.unitBox, trsBox(-5.2f, 0.0f, lz, 3.1f, 13.8f, 3.1f), 0, 0xFFD2C4A8);
            drawMesh(meshes_.unitBox, trsBox(-5.2f, 11.6f, lz + 1.6f, 1.75f, 1.75f, 0.25f), 3, 0xFFFFF0C2);
            drawMesh(meshes_.pyramid, trsBox(-5.2f, 13.8f, lz, 3.5f, 5.2f, 3.5f), 0, 0xFF2B3A48);
            drawMesh(meshes_.octaSphere, trsBox(-5.2f, 19.2f, lz, 0.55f, 0.55f, 0.55f), 3, 0xFFFFD43B);
            // Rotating London Eye wheel
            float wx = 7.4f, wy = 8.4f, wz = lz - 3.0f;
            drawSegment({wx - 3.6f, 0.0f, wz}, {wx, wy, wz}, 0.28f, 0, 0xFFDCE2EC);
            drawSegment({wx + 3.6f, 0.0f, wz}, {wx, wy, wz}, 0.28f, 0, 0xFFDCE2EC);
            Mat4 wheelM = mul(Mat4::translate(wx, wy, wz),
                          mul(Mat4::rotateZ(time * 9.0f), Mat4::scale(6.8f, 6.8f, 0.85f)));
            drawMesh(meshes_.ringTorus, wheelM, 3, 0xFFF4F6FA);
            drawMesh(meshes_.octaSphere, trsBox(wx, wy, wz, 1.0f, 1.0f, 1.0f), 3, 0xFFC81D25);
        } else {
            // Dubai: Burj Khalifa 5-tier tapering spire + Burj Al Arab sail silhouette!
            float bx = -1.2f;
            drawMesh(meshes_.unitBox, trsBox(bx, 0.0f, lz, 5.8f, 6.2f, 5.8f), 1, pal[4]);
            drawMesh(meshes_.unitBox, trsBox(bx, 6.2f, lz, 4.2f, 5.6f, 4.2f), 1, pal[5]);
            drawMesh(meshes_.unitBox, trsBox(bx, 11.8f, lz, 2.8f, 5.2f, 2.8f), 1, pal[4]);
            drawMesh(meshes_.unitBox, trsBox(bx, 17.0f, lz, 1.7f, 4.6f, 1.7f), 1, 0xFF90E0EF);
            drawMesh(meshes_.cylinder, trsBox(bx, 21.6f, lz, 0.65f, 5.2f, 0.65f), 3, 0xFFD6F7FF);
            // Vertical cyan HDR accent strips
            drawMesh(meshes_.unitBox, trsBox(bx - 1.45f, 2.0f, lz + 2.95f, 0.22f, 16.0f, 0.22f), 3, 0xFF38BDF8);
            drawMesh(meshes_.unitBox, trsBox(bx + 1.45f, 2.0f, lz + 2.95f, 0.22f, 16.0f, 0.22f), 3, 0xFF38BDF8);
            // Burj Al Arab iconic sail on the right horizon
            float sx = 10.6f;
            drawMesh(meshes_.pyramid, trsBox(sx, 0.0f, lz - 2.0f, 5.6f, 14.5f, 2.8f), 0, 0xFFF8FAFC);
            drawMesh(meshes_.unitBox, trsBox(sx + 1.8f, 0.0f, lz - 1.5f, 0.55f, 15.2f, 0.55f), 0, 0xFFE0A93B);
            drawMesh(meshes_.cylinder, trsBox(sx + 1.1f, 11.8f, lz - 1.0f, 1.8f, 0.32f, 1.8f), 3, 0xFFFFD43B);
        }
    }

    void drawDimensionPortal(float portalZ, int targetUni, float time) {
        float glZ = -portalZ;
        int vortexCol = (targetUni == 1) ? static_cast<int>(0xFFA855F7u) : static_cast<int>(0xFF38BDF8u);
        int runeCol = (targetUni == 1) ? static_cast<int>(0xFFD946EFu) : static_cast<int>(0xFF7DD3FCu);

        // Chunky Obsidian-block monumental portal frame (5x6 voxel blocks!)
        if (voxelTex_.ready) bindVoxelTex(VoxelTextureSet::kObsidian);
        int frameMat = voxelTex_.ready ? 9 : 0;
        int frameCol = voxelTex_.ready ? static_cast<int>(0xFFFFFFFFu) : static_cast<int>(0xFF1F1633u);

        // Left & right stacked obsidian pillars
        for (int s : {-1, 1}) {
            float px = static_cast<float>(s) * 1.24f;
            for (int row = 0; row < 6; ++row) {
                float py = static_cast<float>(row) * 0.56f;
                drawMesh(meshes_.unitBox, trsBox(px, py, glZ, 0.50f, 0.54f, 0.54f), frameMat, frameCol);
            }
            // Glowing corner rune crystals pulsing at base & crown
            float pulse = 0.88f + 0.14f * std::sin(time * 9.0f + s);
            drawMesh(meshes_.unitBox, trsBox(px, 3.36f, glZ, 0.34f * pulse, 0.34f * pulse, 0.34f * pulse), 3, runeCol);
            drawMesh(meshes_.unitBox, trsBox(px, 0.08f, glZ + 0.30f, 0.22f, 0.22f, 0.14f), 3, runeCol);
        }
        // Top obsidian lintel beam (5 blocks across)
        for (int col = -2; col <= 2; ++col) {
            drawMesh(meshes_.unitBox, trsBox(static_cast<float>(col) * 0.52f, 3.22f, glZ, 0.50f, 0.50f, 0.54f), frameMat, frameCol);
        }
        // Glowing threshold strip across the avenue floor
        drawMesh(meshes_.unitBox, trsBox(0.0f, 0.03f, glZ, 2.28f, 0.07f, 0.34f), 3, runeCol);

        // Swirling Luminous Portal Vortex Sheet filling the archway!
        glDepthMask(GL_FALSE);
        drawMesh(meshes_.unitBox, trsBox(0.0f, 0.08f, glZ, 2.02f, 3.12f, 0.10f), 10, vortexCol);
        glDepthMask(GL_TRUE);
    }

    void drawVoxelSegment(
        float bx, float bz, float bw, float bh, float bd,
        int variant, int bZone, int arch, int quality, float time
    ) {
        float glZ = -bz;
        float sideSign = (bx < 0.0f) ? -1.0f : 1.0f;

        if (bZone == 1) {
            // Voxel Wooden Trestle Bridge with Oak Plank guardrails & support posts
            if (bx < 0.0f) {
                bindVoxelTex(VoxelTextureSet::kPlanks);
                for (float s : {-1.0f, 1.0f}) {
                    drawMesh(meshes_.unitBox, trsBox(s * 1.32f, 0.0f, glZ, 0.24f, 0.28f, bd), 9, 0xFFFFFFFF);
                    drawMesh(meshes_.unitBox, trsBox(s * 1.32f, 0.58f, glZ, 0.14f, 0.14f, bd), 9, 0xFFFFFFFF);
                    if (quality >= 1) {
                        bindVoxelTex(VoxelTextureSet::kBark);
                        for (float oz : {-bd * 0.30f, bd * 0.30f}) {
                            drawMesh(meshes_.unitBox, trsBox(s * 1.32f, 0.24f, glZ + oz, 0.16f, 0.42f, 0.16f), 9, 0xFFFFFFFF);
                        }
                        bindVoxelTex(VoxelTextureSet::kPlanks);
                    }
                }
                if (arch == 0) {
                    bindVoxelTex(VoxelTextureSet::kBark);
                    drawMesh(meshes_.unitBox, trsBox(-1.52f, 0.0f, glZ, 0.44f, 5.2f, 0.44f), 9, 0xFFFFFFFF);
                    drawMesh(meshes_.unitBox, trsBox(1.52f, 0.0f, glZ, 0.44f, 5.2f, 0.44f), 9, 0xFFFFFFFF);
                    bindVoxelTex(VoxelTextureSet::kPlanks);
                    drawMesh(meshes_.unitBox, trsBox(0.0f, 4.75f, glZ, 3.45f, 0.46f, 0.46f), 9, 0xFFFFFFFF);
                    drawMesh(meshes_.unitBox, trsBox(0.0f, 4.62f, glZ + 0.26f, 0.34f, 0.34f, 0.16f), 3, 0xFFFFD43B);
                }
            }
            return;
        }

        if (bZone == 2) {
            // Voxel Underground Mineshaft Tunnel (Ore Stone walls, Oak Beams, Glowing Wall Torches!)
            float wallD = std::max(bd, 5.65f);
            if (bx < 0.0f) {
                bindVoxelTex(VoxelTextureSet::kOreStone);
                drawMesh(meshes_.unitBox, trsBox(-1.88f, 0.0f, glZ, 0.64f, 4.55f, wallD), 9, 0xFFFFFFFF);
                drawMesh(meshes_.unitBox, trsBox(1.88f, 0.0f, glZ, 0.64f, 4.55f, wallD), 9, 0xFFFFFFFF);
                bindVoxelTex(VoxelTextureSet::kStoneBrick);
                drawMesh(meshes_.unitBox, trsBox(0.0f, 4.46f, glZ, 4.35f, 0.46f, wallD), 9, 0xFFFFFFFF);
                bindVoxelTex(VoxelTextureSet::kBark);
                drawMesh(meshes_.unitBox, trsBox(-1.50f, 0.0f, glZ, 0.24f, 4.40f, 0.36f), 9, 0xFFFFFFFF);
                drawMesh(meshes_.unitBox, trsBox(1.50f, 0.0f, glZ, 0.24f, 4.40f, 0.36f), 9, 0xFFFFFFFF);
                drawMesh(meshes_.unitBox, trsBox(0.0f, 4.24f, glZ, 3.24f, 0.28f, 0.36f), 9, 0xFFFFFFFF);
                // Glowing pixel mine torches along both walls
                int tCol = (std::sin(time * 14.0f + bz) > 0.0f) ? static_cast<int>(0xFFFFD43Bu) : static_cast<int>(0xFFFF8C1Au);
                drawMesh(meshes_.unitBox, trsBox(-1.42f, 1.55f, glZ, 0.16f, 0.26f, 0.16f), 3, tCol);
                drawMesh(meshes_.unitBox, trsBox(1.42f, 1.55f, glZ, 0.16f, 0.26f, 0.16f), 3, tCol);
            }
            return;
        }

        // 6 Iconic Original 16x16 Voxel Structures along both sides of the avenue!
        int vArch = (arch + variant) % 6;
        float vH = std::clamp(bh, 2.2f, 6.2f);
        switch (vArch) {
            case 0: {
                // Timber-framed Voxel Village Cottage with stepped oak plank gable roof & chimney!
                float cH = std::min(vH, 3.4f);
                bindVoxelTex(VoxelTextureSet::kCobble);
                drawMesh(meshes_.unitBox, trsBox(bx, 0.0f, glZ, bw, 0.65f, bd * 0.88f), 9, 0xFFFFFFFF);
                bindVoxelTex(VoxelTextureSet::kCottageWall);
                drawMesh(meshes_.unitBox, trsBox(bx, 0.65f, glZ, bw * 0.96f, cH - 0.65f, bd * 0.84f), 9, 0xFFFFFFFF);
                // 3-tier stepped oak plank gable roof
                bindVoxelTex(VoxelTextureSet::kPlanks);
                drawMesh(meshes_.unitBox, trsBox(bx, cH, glZ, bw * 1.12f, 0.42f, bd * 0.94f), 9, 0xFFFFFFFF);
                drawMesh(meshes_.unitBox, trsBox(bx, cH + 0.42f, glZ, bw * 0.80f, 0.42f, bd * 0.88f), 9, 0xFFFFFFFF);
                drawMesh(meshes_.unitBox, trsBox(bx, cH + 0.84f, glZ, bw * 0.44f, 0.38f, bd * 0.82f), 9, 0xFFFFFFFF);
                if (quality >= 1) {
                    bindVoxelTex(VoxelTextureSet::kStoneBrick);
                    drawMesh(meshes_.unitBox, trsBox(bx + sideSign * 0.32f, cH + 0.60f, glZ - 0.4f, 0.44f, 1.05f, 0.44f), 9, 0xFFFFFFFF);
                }
                break;
            }
            case 1: {
                // Chunky Voxel Oak & Birch Forest Tree Cluster!
                for (float oz : {-0.95f, 0.95f}) {
                    float tx = bx + (oz > 0.0f ? sideSign * 0.35f : -sideSign * 0.15f);
                    float th = (oz > 0.0f) ? 2.25f : 1.75f;
                    bindVoxelTex(VoxelTextureSet::kBark);
                    drawMesh(meshes_.unitBox, trsBox(tx, 0.0f, glZ + oz, 0.56f, th, 0.56f), 9, 0xFFFFFFFF);
                    bindVoxelTex(VoxelTextureSet::kLeaves);
                    drawMesh(meshes_.unitBox, trsBox(tx, th - 0.2f, glZ + oz, 1.95f, 1.05f, 1.95f), 9, 0xFFFFFFFF);
                    drawMesh(meshes_.unitBox, trsBox(tx, th + 0.82f, glZ + oz, 1.25f, 0.72f, 1.25f), 9, 0xFFFFFFFF);
                }
                break;
            }
            case 2: {
                // Medieval Stone Brick Voxel Watchtower with crenellated battlements & torches!
                bindVoxelTex(VoxelTextureSet::kStoneBrick);
                drawMesh(meshes_.unitBox, trsBox(bx, 0.0f, glZ, bw * 0.92f, vH, bd * 0.78f), 1, 0xFFFFFFFF);
                drawMesh(meshes_.unitBox, trsBox(bx, vH, glZ, bw * 1.08f, 0.36f, bd * 0.88f), 9, 0xFFFFFFFF);
                // 4 corner battlement merlons
                for (float sx : {-bw * 0.40f, bw * 0.40f}) {
                    for (float sz : {-bd * 0.32f, bd * 0.32f}) {
                        drawMesh(meshes_.unitBox, trsBox(bx + sx, vH + 0.36f, glZ + sz, 0.38f, 0.42f, 0.38f), 9, 0xFFFFFFFF);
                    }
                }
                // Glowing torch beacon on parapet
                drawMesh(meshes_.unitBox, trsBox(bx - sideSign * (bw * 0.40f), vH + 0.80f, glZ, 0.22f, 0.28f, 0.22f), 3, 0xFFFFB703);
                break;
            }
            case 3: {
                // Stepped Grassy Voxel Cliff & Exposed Emerald Ore Vein!
                bindVoxelTex(VoxelTextureSet::kOreStone);
                drawMesh(meshes_.unitBox, trsBox(bx + sideSign * 0.25f, 0.0f, glZ, bw * 1.10f, 1.45f, bd * 0.92f), 9, 0xFFFFFFFF);
                bindVoxelTex(VoxelTextureSet::kGrassSide);
                drawMesh(meshes_.unitBox, trsBox(bx + sideSign * 0.45f, 1.45f, glZ, bw * 0.90f, 1.35f, bd * 0.84f), 9, 0xFFFFFFFF);
                bindVoxelTex(VoxelTextureSet::kGrassTop);
                drawMesh(meshes_.unitBox, trsBox(bx + sideSign * 0.45f, 2.78f, glZ, bw * 0.92f, 0.16f, bd * 0.86f), 9, 0xFFFFFFFF);
                // Mini voxel pine perched on cliff
                if (quality >= 1) {
                    bindVoxelTex(VoxelTextureSet::kBark);
                    drawMesh(meshes_.unitBox, trsBox(bx + sideSign * 0.42f, 2.90f, glZ, 0.38f, 1.15f, 0.38f), 9, 0xFFFFFFFF);
                    bindVoxelTex(VoxelTextureSet::kLeaves);
                    drawMesh(meshes_.unitBox, trsBox(bx + sideSign * 0.42f, 3.85f, glZ, 1.45f, 0.85f, 1.45f), 9, 0xFFFFFFFF);
                    drawMesh(meshes_.unitBox, trsBox(bx + sideSign * 0.42f, 4.65f, glZ, 0.88f, 0.65f, 0.88f), 9, 0xFFFFFFFF);
                }
                break;
            }
            case 4: {
                // Voxel Windmill Tower with slowly spinning 4-blade blocky wooden sails!
                float mH = std::max(vH, 4.4f);
                bindVoxelTex(VoxelTextureSet::kStoneBrick);
                drawMesh(meshes_.unitBox, trsBox(bx, 0.0f, glZ, bw * 0.94f, 1.4f, bd * 0.72f), 9, 0xFFFFFFFF);
                bindVoxelTex(VoxelTextureSet::kCottageWall);
                drawMesh(meshes_.unitBox, trsBox(bx, 1.4f, glZ, bw * 0.78f, mH - 1.4f, bd * 0.64f), 9, 0xFFFFFFFF);
                bindVoxelTex(VoxelTextureSet::kPlanks);
                drawMesh(meshes_.unitBox, trsBox(bx, mH, glZ, bw * 0.88f, 0.44f, bd * 0.72f), 9, 0xFFFFFFFF);
                if (quality >= 1 && bz > 4.0f && bz < 68.0f) {
                    float hubZ = glZ + bd * 0.36f;
                    Mat4 hub = mul(Mat4::translate(bx, mH - 0.55f, hubZ), Mat4::rotateZ(time * 28.0f + bz));
                    drawMesh(meshes_.unitBox, mul(hub, Mat4::scale(2.85f, 0.24f, 0.10f)), 9, 0xFFF8F4EA);
                    drawMesh(meshes_.unitBox, mul(hub, Mat4::scale(0.24f, 2.85f, 0.10f)), 9, 0xFFF8F4EA);
                }
                break;
            }
            default: {
                // Voxel Blacksmith Forge & Striped Wool Market Stall!
                bindVoxelTex(VoxelTextureSet::kCobble);
                drawMesh(meshes_.unitBox, trsBox(bx, 0.0f, glZ, bw * 0.95f, 2.35f, bd * 0.86f), 9, 0xFFFFFFFF);
                bindVoxelTex(VoxelTextureSet::kPlanks);
                drawMesh(meshes_.unitBox, trsBox(bx, 2.35f, glZ, bw * 1.06f, 0.34f, bd * 0.92f), 9, 0xFFFFFFFF);
                // Glowing molten forge furnace facing street
                float faceX = bx - sideSign * (bw * 0.48f);
                drawMesh(meshes_.unitBox, trsBox(faceX, 0.55f, glZ, 0.12f, 0.62f, 0.74f), 3, 0xFFFF6B1A);
                // Red & white striped wool canopy blocks
                for (int c = -1; c <= 1; ++c) {
                    int wCol = (c == 0) ? static_cast<int>(0xFFF8FAFCu) : static_cast<int>(0xFFDF3830u);
                    drawMesh(meshes_.unitBox, trsBox(faceX - sideSign * 0.22f, 1.55f, glZ + c * 0.75f, 0.52f, 0.18f, 0.72f), 0, wCol);
                }
                break;
            }
        }
    }

    void drawVoxelLandmark(float time) {
        float lz = -78.0f;
        // Stepped Voxel Mountain Range on the horizon (grass-capped ore stone peaks!)
        bindVoxelTex(VoxelTextureSet::kStoneBrick);
        drawMesh(meshes_.unitBox, trsBox(-14.5f, 0.0f, lz - 2.0f, 12.0f, 8.5f, 10.0f), 1, 0xFFFFFFFF);
        drawMesh(meshes_.unitBox, trsBox(-14.5f, 8.5f, lz - 2.0f, 7.5f, 5.2f, 7.0f), 1, 0xFFFFFFFF);
        bindVoxelTex(VoxelTextureSet::kGrassTop);
        drawMesh(meshes_.unitBox, trsBox(-14.5f, 13.7f, lz - 2.0f, 7.8f, 0.9f, 7.2f), 9, 0xFFFFFFFF);

        // Grand Distant Voxel Fortress Citadel centered on the horizon
        bindVoxelTex(VoxelTextureSet::kStoneBrick);
        drawMesh(meshes_.unitBox, trsBox(2.2f, 0.0f, lz - 5.0f, 11.0f, 9.5f, 8.0f), 1, 0xFFFFFFFF);
        drawMesh(meshes_.unitBox, trsBox(-2.2f, 9.5f, lz - 5.0f, 3.4f, 6.2f, 3.4f), 1, 0xFFFFFFFF);
        drawMesh(meshes_.unitBox, trsBox(6.6f, 9.5f, lz - 5.0f, 3.4f, 6.2f, 3.4f), 1, 0xFFFFFFFF);
        drawMesh(meshes_.unitBox, trsBox(2.2f, 9.5f, lz - 5.0f, 4.4f, 8.8f, 4.4f), 1, 0xFFFFFFFF);
        drawMesh(meshes_.unitBox, trsBox(2.2f, 18.4f, lz - 5.0f, 1.4f, 1.6f, 1.4f), 3, 0xFFFFD43B);

        // Iconic Floating Sky Island on the right with a voxel oak tree & cascading pixel waterfall!
        float bob = std::sin(time * 1.4f) * 0.45f;
        float ix = 16.5f, iy = 12.0f + bob;
        bindVoxelTex(VoxelTextureSet::kGrassSide);
        drawMesh(meshes_.unitBox, trsBox(ix, iy, lz + 2.0f, 8.2f, 2.4f, 6.2f), 9, 0xFFFFFFFF);
        bindVoxelTex(VoxelTextureSet::kOreStone);
        drawMesh(meshes_.unitBox, trsBox(ix, iy - 2.4f, lz + 2.0f, 5.2f, 2.4f, 4.2f), 9, 0xFFFFFFFF);
        bindVoxelTex(VoxelTextureSet::kBark);
        drawMesh(meshes_.unitBox, trsBox(ix + 1.5f, iy + 2.4f, lz + 2.0f, 1.1f, 3.2f, 1.1f), 9, 0xFFFFFFFF);
        bindVoxelTex(VoxelTextureSet::kLeaves);
        drawMesh(meshes_.unitBox, trsBox(ix + 1.5f, iy + 5.2f, lz + 2.0f, 4.2f, 2.4f, 4.2f), 9, 0xFFFFFFFF);
        // Cascading glowing blue pixel waterfall pouring off the floating island!
        bindVoxelTex(VoxelTextureSet::kWater);
        drawMesh(meshes_.unitBox, trsBox(ix - 2.8f, 0.0f, lz + 2.8f, 1.6f, iy + 1.6f, 1.4f), 9, 0xFFE8FAFF);
    }

    void drawNativeParticlesAndRain(float rain, float time, int quality, bool isVoxel) {
        // 3D Rigid-Body Tumbling Debris Chunks (detached wings, armor plates, shattered blocks)
        int maxChunks = (quality == 0) ? 32 : ((quality == 1) ? 64 : NativeDebrisSystem::kMaxChunks);
        int chunksDrawn = 0;
        for (const auto& c : debris_.pool) {
            if (!c.active) continue;
            if (chunksDrawn++ >= maxChunks) break;
            float fade = std::clamp((c.maxLife - c.life) * 2.5f, 0.0f, 1.0f);
            if (fade <= 0.02f) continue;
            Mat4 m = mul(Mat4::translate(c.x, c.y, c.z),
                     mul(Mat4::rotateY(c.ry),
                     mul(Mat4::rotateX(c.rx),
                     mul(Mat4::rotateZ(c.rz),
                         Mat4::scale(c.sx * fade, c.sy * fade, c.sz * fade)))));
            drawMesh(meshes_.unitBox, m, c.matType, c.colorArgb);
        }

        int maxDraw = (quality == 0) ? 120 : ((quality == 1) ? 300 : NativeParticleSystem::kMaxParticles);
        int drawn = 0;
        const GlMesh& pMesh = isVoxel ? meshes_.unitBox : meshes_.octaSphere;
        for (const auto& p : particles_.pool) {
            if (!p.active) continue;
            if (drawn++ >= maxDraw) break;
            float frac = std::clamp(1.0f - p.life / p.maxLife, 0.0f, 1.0f);
            float s = p.size * (0.45f + 0.75f * frac) * (isVoxel ? 1.85f : 2.1f);
            Mat4 m = mul(Mat4::translate(p.x, p.y, p.z),
                     mul(Mat4::rotateY(p.rot),
                     mul(Mat4::rotateX(isVoxel ? p.rot * 0.7f : 0.0f), Mat4::scale(s, s, s))));
            drawMesh(pMesh, m, 3, p.colorArgb);
        }

        if (rain > 0.06f) {
            int drops = (quality == 0) ? 18 : ((quality == 1) ? 40 : 72);
            int alpha = std::clamp(static_cast<int>(rain * 185.0f), 0, 200);
            int rCol = (alpha << 24) | (isVoxel ? 0x0060B8FF : 0x00CBE8FF);
            for (int i = 0; i < drops; ++i) {
                float seed = static_cast<float>(i) * 17.31f;
                float rx = std::fmod(std::fmod(seed * 3.17f + time * 1.0f, 4.8f) + 4.8f, 4.8f) - 2.4f;
                float ry = 4.5f - std::fmod(std::fmod(time * 10.5f + seed, 4.5f) + 4.5f, 4.5f);
                float rz = -(1.8f + std::fmod(seed * 2.13f, 16.5f));
                float thick = isVoxel ? 0.036f : 0.015f;
                float tilt = isVoxel ? 0.0f : 12.0f;
                Mat4 m = mul(Mat4::translate(rx, ry, rz),
                         mul(Mat4::rotateZ(tilt), Mat4::scale(thick, 0.48f, thick)));
                drawMesh(meshes_.unitBox, m, 3, rCol);
            }
        }
    }

    void runPostProcessingPass(float bloomStrength, float speedWarp, int flashColor, float flashAlpha, bool twoIterations) {
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);

        glBindFramebuffer(GL_FRAMEBUFFER, bloomFbo_[0]);
        glViewport(0, 0, bloomW_, bloomH_);
        glUseProgram(bloomExtractProg_);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, sceneTex_);
        glUniform1i(uExtractScene_, 0);
        drawFullscreenQuad();

        glUseProgram(blurProg_);
        glUniform1i(uBlurTex_, 0);
        int iters = twoIterations ? 2 : 1;
        for (int i = 0; i < iters; ++i) {
            glBindFramebuffer(GL_FRAMEBUFFER, bloomFbo_[1]);
            glBindTexture(GL_TEXTURE_2D, bloomTex_[0]);
            glUniform2f(uBlurDir_, 1.5f / static_cast<float>(bloomW_), 0.0f);
            drawFullscreenQuad();

            glBindFramebuffer(GL_FRAMEBUFFER, bloomFbo_[0]);
            glBindTexture(GL_TEXTURE_2D, bloomTex_[1]);
            glUniform2f(uBlurDir_, 0.0f, 1.5f / static_cast<float>(bloomH_));
            drawFullscreenQuad();
        }

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(0, 0, viewW_, viewH_);
        glUseProgram(compositeProg_);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, sceneTex_);
        glUniform1i(uCompScene_, 0);
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, bloomTex_[0]);
        glUniform1i(uCompBloom_, 1);
        glUniform1f(uCompBloomStr_, bloomStrength);
        glUniform1f(uCompSpeedWarp_, speedWarp);
        float fr, fg, fb;
        argbToRgb(flashColor, fr, fg, fb);
        glUniform4f(uCompFlash_, fr, fg, fb, flashAlpha);
        drawFullscreenQuad();

        glEnable(GL_BLEND);
        glEnable(GL_DEPTH_TEST);
    }

    void drawObsMesh(const GlMesh& mesh, const Mat4& localModel, int matType, int argb) {
        drawMesh(mesh, mul(obsXform_, localModel), matType, argb);
    }

    void drawMesh(const GlMesh& mesh, const Mat4& model, int matType, int argb) {
        Mat4 finalModel = applyBldgXform_ ? mul(bldgXform_, model) : model;
        Mat4 mvp = mul(vp_, finalModel);
        glUniformMatrix4fv(uMvp_, 1, GL_FALSE, mvp.m);
        glUniformMatrix4fv(uModel_, 1, GL_FALSE, finalModel.m);
        glUniform1i(uMatType_, matType);
        float r, g, b, a;
        argbToRgba(argb, r, g, b, a);
        glUniform4f(uTintColor_, r, g, b, a);
        mesh.draw();
    }

    void setUniformColor3(GLint loc, int argb) {
        float r, g, b;
        argbToRgb(argb, r, g, b);
        glUniform3f(loc, r, g, b);
    }

    void projectPoint(float wx, float wy, float wz, float& outNormX, float& outNormY, float& outScale) const {
        float cx = vp_.m[0] * wx + vp_.m[4] * wy + vp_.m[8]  * wz + vp_.m[12];
        float cy = vp_.m[1] * wx + vp_.m[5] * wy + vp_.m[9]  * wz + vp_.m[13];
        float cw = vp_.m[3] * wx + vp_.m[7] * wy + vp_.m[11] * wz + vp_.m[15];
        if (cw <= 0.25f) {
            outNormX = -1.0f; outNormY = -1.0f; outScale = 0.0f;
            return;
        }
        outNormX = (cx / cw) * 0.5f + 0.5f;
        outNormY = 0.5f - (cy / cw) * 0.5f;
        outScale = std::clamp(8.5f / cw, 0.45f, 1.35f);
    }
};

} // namespace cityline
