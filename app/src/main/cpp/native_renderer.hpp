#pragma once

#include <GLES3/gl3.h>
#include <cmath>
#include <cstring>
#include <algorithm>
#include "math3d.hpp"
#include "shaders.hpp"
#include "mesh_gen.hpp"
#include "particle_system.hpp"

#ifndef GL_TEXTURE_MAX_ANISOTROPY_EXT
#define GL_TEXTURE_MAX_ANISOTROPY_EXT 0x84FE
#endif
#ifndef GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT
#define GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT 0x84FF
#endif

namespace cityline {

/**
 * Native C++20 Multi-Pass OpenGL ES 3.0 PBR Engine:
 * - 8 Full 1024x1024 PBR Material Sets (24 textures: Albedo + Normal + Roughness/Emissive/AO)
 * - Hardware Trilinear Mipmaps + Anisotropic Filtering (up to 8x)
 * - Offscreen HDR Scene FBO + Ping-Pong Gaussian Bloom + ACES Filmic Composite + Speed Warp
 * - 600-particle zero-GC C++ physics pool
 */
class NativeCityRenderer {
public:
    static constexpr int kTexSlots = 8; // 0=asphalt, 1=sidewalk, 2..6=5 cities, 7=craft_hull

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
        bloomExtractProg_ = shaders::linkProgram(shaders::kQuadVert, shaders::kBloomExtractFrag);
        blurProg_ = shaders::linkProgram(shaders::kQuadVert, shaders::kBlurFrag);
        compositeProg_ = shaders::linkProgram(shaders::kQuadVert, shaders::kCompositeFrag);

        meshes_.init();
        particles_.reset();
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
        meshes_.destroy();
        if (skyProg_) glDeleteProgram(skyProg_);
        if (worldProg_) glDeleteProgram(worldProg_);
        if (bloomExtractProg_) glDeleteProgram(bloomExtractProg_);
        if (blurProg_) glDeleteProgram(blurProg_);
        if (compositeProg_) glDeleteProgram(compositeProg_);
        skyProg_ = worldProg_ = bloomExtractProg_ = blurProg_ = compositeProg_ = 0;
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
        const int   cityId           = std::clamp(static_cast<int>(header[15]), 0, 4);
        const int   quality          = std::clamp(static_cast<int>(header[16]), 0, 2);
        const int   cameraMode       = std::clamp(static_cast<int>(header[17]), 0, 2);
        const float rainIntensity    = header[18];
        const float blackout         = header[19];
        const float shakeIntensity   = header[20];
        const float flashAlpha       = header[21];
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

        const int   thrusterHex      = palette[24];
        const int   hangarThrustHex  = palette[25];

        if (isPlaying > 0 && hangarActive == 0) {
            particles_.emitThrusterStream(playerX, playerY, -playerZ, bankAngle, thrusterHex, hasTurbo > 0, quality);
        }
        particles_.update(dt, (isPlaying > 0 && hangarActive == 0) ? speed : 0.0f);

        const bool useBloomPipeline = (quality >= 1) && fboReady_;
        if (useBloomPipeline) {
            glBindFramebuffer(GL_FRAMEBUFFER, sceneFbo_);
            glViewport(0, 0, viewW_, viewH_);
        } else {
            glBindFramebuffer(GL_FRAMEBUFFER, 0);
            glViewport(0, 0, viewW_, viewH_);
        }

        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

        // 1. Sky Dome
        drawSkyDome(palette, hangarActive > 0 ? 0.0f : playerX, rainIntensity, blackout, worldTime);

        // 2. Dynamic 3D Camera (Hangar Showroom vs Chase Gameplay)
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

        glUniform3f(uCamPos_, camX, camY, camZ);
        glUniform3f(uSunDir_, 0.48f, 0.78f, 0.38f);
        setUniformColor3(uFogColor_, palette[2]);
        glUniform1f(uFogDensity_, 0.0110f);
        glUniform1f(uRoadScroll_, roadScroll);
        glUniform1f(uRain_, rainIntensity);
        glUniform1f(uBlackout_, blackout);
        if (hangarActive > 0) {
            glUniform3f(uPlayerPos_, 0.0f, 0.46f, -3.20f);
            setUniformColor3(uThrusterColor_, hangarThrustHex);
        } else {
            glUniform3f(uPlayerPos_, playerX, playerY, -playerZ);
            setUniformColor3(uThrusterColor_, hasTurbo > 0 ? 0xFFFF9F1C : thrusterHex);
        }
        setUniformColor3(uWinLit_, palette[10]);
        setUniformColor3(uAsphalt_, palette[15]);
        setUniformColor3(uSidewalk_, palette[13]);
        setUniformColor3(uCurb_, palette[14]);
        setUniformColor3(uLane_, palette[17]);

        // 4. 3D Textured PBR City Avenue (Slot 0 = Asphalt + Slot 1 = Granite Sidewalk!)
        bindPrimaryPbrSlot(0);
        bindSecondaryPbrSlot(1);
        drawMesh(meshes_.roadPlane, Mat4::identity(), 2, 0xFFFFFFFF);

        // 5. 3D Iconic City Horizon Landmark
        int cityTexSlot = 2 + cityId;
        bindPrimaryPbrSlot(cityTexSlot);
        drawLandmark(cityId, palette, worldTime);

        // 6. 3D Textured Photorealistic City Buildings (Active City's Facade PBR Set!)
        int bStep = (quality == 0) ? 2 : 1;
        for (int i = 0; i < bCount; i += bStep) {
            const float* b = buildings + i * 7;
            float bx = b[0], bz = b[1], bw = b[2], bh = b[3], bd = b[4];
            int variant = static_cast<int>(b[5]);
            int hasAwning = static_cast<int>(b[6]);
            if (bz < -3.0f || bz > 86.0f) continue;

            int wallCol = (variant == 0) ? palette[6] : palette[7];
            drawMesh(meshes_.unitBox, trsBox(bx, 0.0f, -bz, bw, bh, bd), 1, wallCol);
            drawMesh(meshes_.unitBox, trsBox(bx, bh, -bz, bw * 1.04f, 0.14f, bd * 1.02f), 0, palette[9]);

            if (quality >= 1 && hasAwning > 0 && bz < 58.0f) {
                float sideIn = (bx < 0.0f) ? (bx + bw * 0.5f + 0.13f) : (bx - bw * 0.5f - 0.13f);
                drawMesh(meshes_.unitBox, trsBox(sideIn, 0.58f, -bz, 0.25f, 0.10f, bd * 0.72f), 0, palette[12]);
                if (quality == 2 && (cityId == 1 || cityId == 3 || blackout > 0.3f)) {
                    drawMesh(meshes_.unitBox, trsBox(sideIn, 0.70f, -bz, 0.04f, 0.08f, bd * 0.55f), 3, palette[10]);
                }
            }
        }

        // 7. 3D Streetlamps & Trees
        if (quality >= 1) {
            for (int i = 0; i < pCount; ++i) {
                const float* p = props + i * 3;
                float px = p[0], pz = p[1];
                int isTree = static_cast<int>(p[2]);
                if (pz < 0.5f || pz > 68.0f) continue;
                if (isTree > 0) {
                    drawMesh(meshes_.cylinder, trsBox(px, 0.0f, -pz, 0.11f, 0.85f, 0.11f), 0, 0xFF6B4F3B);
                    int leafCol = (cityId == 4) ? 0xFF5A8F4A : 0xFF3E8E5A;
                    drawMesh(meshes_.octaSphere, trsBox(px, 1.06f, -pz, 0.56f, 0.60f, 0.56f), 0, leafCol);
                } else {
                    drawMesh(meshes_.cylinder, trsBox(px, 0.0f, -pz, 0.06f, 1.66f, 0.06f), 0, palette[21]);
                    float armX = px + ((px < 0.0f) ? 0.16f : -0.16f);
                    drawMesh(meshes_.unitBox, trsBox(armX, 1.62f, -pz, 0.34f, 0.05f, 0.05f), 0, palette[21]);
                    float bulbX = px + ((px < 0.0f) ? 0.28f : -0.28f);
                    drawMesh(meshes_.octaSphere, trsBox(bulbX, 1.56f, -pz, 0.13f, 0.10f, 0.13f), 3, palette[10]);
                }
            }
        }

        // 8. Bind Aerospace Titanium & Carbon-Fiber Hull PBR Set (Slot 7)
        bindPrimaryPbrSlot(7);

        for (int i = 0; i < 9; ++i) outGateProj[i] = -1.0f;

        if (hangarActive > 0) {
            // === INTERACTIVE 360-DEGREE 3D HANGAR SHOWCASE TURNTABLE ===
            drawHangarShowcase(hangarCraftStyle, hangarYawDeg, hangarThrustHex, worldTime);
        } else {
            // 8a. 3D Sloped Launch Ramps
            for (int i = 0; i < rCount; ++i) {
                const float* rm = ramps + i * 5;
                float rx = rm[0], rz = rm[1], hw = rm[2], rh = rm[3], rl = rm[4];
                if (rz < -2.5f || rz > 84.0f) continue;
                float glZ = -rz;
                drawMesh(meshes_.rampMesh, trsBox(rx, 0.0f, glZ, hw * 2.0f, rh, rl), 4, 0xFFFFFFFF);
                // Glowing launch lip strip at the elevated exit edge
                bool pulse = (std::sin(worldTime * 8.0f + rz * 0.4f) > 0.0f);
                int stripCol = pulse ? 0xFF38BDF8 : 0xFFFFB703;
                drawMesh(meshes_.unitBox, trsBox(rx, rh + 0.02f, glZ - rl * 0.48f, hw * 1.85f, 0.06f, 0.12f), 3, stripCol);
            }

            // 8b. 3D Vehicles, Barricades, Overheads & Boss Laser Mines
            for (int i = 0; i < oCount; ++i) {
                const float* o = obstacles + i * 9;
                int kind = static_cast<int>(o[0]);
                float ox = o[1], oz = -o[2], hw = o[3], oh = o[4], bottomClear = o[5], od = o[6];
                int colorVar = static_cast<int>(o[7]);
                if (o[2] < -2.0f || o[2] > 84.0f) continue;

                if (kind == 0 || kind == 3) {
                    int vCol = (colorVar == 0) ? palette[18] : palette[19];
                    drawMesh(meshes_.octaSphere, trsBox(ox, 0.015f, oz, hw * 2.25f, 0.01f, od * 1.08f), 3, 0x77000000);
                    drawMesh(meshes_.cityVehicle, trsBox(ox, 0.0f, oz, hw * 2.0f, oh, od), 4, vCol);
                    float fz = oz + od * 0.51f;
                    drawMesh(meshes_.unitBox, trsBox(ox - hw * 0.62f, oh * 0.34f, fz, 0.095f, 0.085f, 0.04f), 3, 0xFFFFF6C8);
                    drawMesh(meshes_.unitBox, trsBox(ox + hw * 0.62f, oh * 0.34f, fz, 0.095f, 0.085f, 0.04f), 3, 0xFFFFF6C8);
                } else if (kind == 1) {
                    drawMesh(meshes_.unitBox, trsBox(ox - hw + 0.08f, 0.0f, oz, 0.08f, oh, 0.12f), 0, palette[21]);
                    drawMesh(meshes_.unitBox, trsBox(ox + hw - 0.08f, 0.0f, oz, 0.08f, oh, 0.12f), 0, palette[21]);
                    drawMesh(meshes_.unitBox, trsBox(ox, 0.14f, oz, hw * 2.0f, oh - 0.14f, od * 0.72f), 0, palette[20]);
                    drawMesh(meshes_.octaSphere, trsBox(ox - hw + 0.08f, oh + 0.04f, oz, 0.09f, 0.08f, 0.09f), 3, 0xFFFF4D5A);
                    drawMesh(meshes_.octaSphere, trsBox(ox + hw - 0.08f, oh + 0.04f, oz, 0.09f, 0.08f, 0.09f), 3, 0xFFFF4D5A);
                } else if (kind == 4) {
                    // Boss-dropped Glowing Plasma Laser Mine
                    float pulse = 0.85f + 0.22f * std::sin(worldTime * 15.0f + ox * 4.0f);
                    drawMesh(meshes_.cylinder, trsBox(ox, 0.0f, oz, hw * 1.9f, 0.14f, hw * 1.9f), 4, 0xFF1A2233);
                    int coreCol = (std::sin(worldTime * 18.0f) > 0.0f) ? 0xFFFF2A3C : 0xFFFF9F1C;
                    drawMesh(meshes_.octaSphere, trsBox(ox, 0.26f, oz, 0.28f * pulse, 0.28f * pulse, 0.28f * pulse), 3, coreCol);
                    Mat4 ringM = mul(Mat4::translate(ox, 0.04f, oz),
                                 mul(Mat4::rotateX(90.0f), Mat4::scale(hw * 1.25f * pulse, hw * 1.25f * pulse, 0.22f)));
                    drawMesh(meshes_.ringTorus, ringM, 3, 0xCCFF2A3C);
                } else {
                    drawMesh(meshes_.unitBox, trsBox(ox - hw + 0.05f, 0.0f, oz, 0.10f, oh, 0.14f), 0, palette[21]);
                    drawMesh(meshes_.unitBox, trsBox(ox + hw - 0.05f, 0.0f, oz, 0.10f, oh, 0.14f), 0, palette[21]);
                    drawMesh(meshes_.unitBox, trsBox(ox, bottomClear, oz, hw * 2.0f, oh - bottomClear, od * 0.75f), 0, palette[12]);
                    drawMesh(meshes_.unitBox, trsBox(ox, bottomClear, oz + od * 0.39f, hw * 1.92f, 0.075f, 0.04f), 3, 0xFFFFD43B);
                }
            }

            // 8c. Floating 3D Golden Aerial Sky-Rings
            for (int i = 0; i < ringCount; ++i) {
                const float* rg = rings + i * 5;
                float rx = rg[0], ry = rg[1], rz = rg[2], rad = rg[3], phase = rg[4];
                if (rz < 0.2f || rz > 84.0f) continue;
                float bob = std::sin(worldTime * 3.8f + phase) * 0.08f;
                float glZ = -rz;
                Mat4 outerM = mul(Mat4::translate(rx, ry + bob, glZ),
                              mul(Mat4::rotateZ(worldTime * 70.0f + phase * 57.0f),
                                  Mat4::scale(rad, rad, rad * 0.80f)));
                drawMesh(meshes_.ringTorus, outerM, 5, 0xFFFFD43B);
                Mat4 innerM = mul(Mat4::translate(rx, ry + bob, glZ),
                              mul(Mat4::rotateZ(-worldTime * 110.0f + phase * 57.0f),
                                  Mat4::scale(rad * 0.86f, rad * 0.86f, rad * 0.55f)));
                drawMesh(meshes_.ringTorus, innerM, 3, 0xFFFFF3B0);
            }

            // 9. Spinning 3D Metallic Gold Coins
            float coinSpin = worldTime * 195.0f;
            for (int i = 0; i < cCount; ++i) {
                const float* c = coins + i * 5;
                float cx = c[0], cy = c[1], cz = c[2], phase = c[3], val = c[4];
                if (cz < 0.2f || cz > 76.0f) continue;
                float bob = std::sin(worldTime * 4.5f + phase) * 0.06f;
                float s = (val > 1.5f) ? 0.35f : 0.27f;
                Mat4 m = mul(Mat4::translate(cx, cy + bob, -cz),
                         mul(Mat4::rotateY(coinSpin + phase * 57.0f), Mat4::scale(s, s, s)));
                drawMesh(meshes_.coinDisc, m, 5, 0xFFFFD43B);
            }

            // 10. 3D Glowing Power-Up Orbs
            const uint32_t puCols[5] = {0xFFE63946u, 0xFF2EC4B6u, 0xFF3A86FFu, 0xFF38BDF8u, 0xFFFF9F1Cu};
            for (int i = 0; i < puCount; ++i) {
                const float* pu = powerUps + i * 5;
                int type = std::clamp(static_cast<int>(pu[0]), 0, 4);
                float px = pu[1], py = pu[2], pz = pu[3], phase = pu[4];
                if (pz < 0.2f || pz > 76.0f) continue;
                float bob = std::sin(worldTime * 4.2f + phase) * 0.09f;
                Mat4 m = mul(Mat4::translate(px, py + bob, -pz),
                         mul(Mat4::rotateY(worldTime * 130.0f), Mat4::scale(0.44f, 0.44f, 0.44f)));
                drawMesh(meshes_.octaSphere, m, 3, static_cast<int>(puCols[type]));
            }

            // 11. 3D Golden Cargo Drone
            if (droneActive > 0) {
                float dz = -droneZ;
                drawMesh(meshes_.unitBox, trsBox(droneX, droneY, dz, 0.58f, 0.22f, 0.44f), 4, 0xFFFFC300);
                drawMesh(meshes_.octaSphere, trsBox(droneX, droneY - 0.08f, dz, 0.28f, 0.14f, 0.28f), 3, 0xFFFFF3B0);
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

            // 14. Sculpted 3D Aerospace Hover-Craft with Real Carbon-Titanium Hull PBR Texture!
            drawHoverCraft(playerX, playerY, -playerZ, bankAngle, pitchAngle, hoverPhase,
                           isSliding > 0, shieldCount > 0, hasTurbo > 0, invulnTimer, craftStyle, thrusterHex, worldTime);
        }

        // 15. Native C++ 600-Particle Physics + Rain
        drawNativeParticlesAndRain(hangarActive > 0 ? 0.0f : rainIntensity, worldTime, quality);

        // 16. Multi-Pass HDR Bloom + ACES Filmic Composite + Speed Chromatic Warp
        if (useBloomPipeline) {
            float speedWarp = (hangarActive > 0) ? 0.0f : ((hasTurbo > 0) ? 0.95f : (speedNorm * 0.35f));
            float bloomStr = (hangarActive > 0) ? 0.48f : ((quality == 2) ? (0.56f + blackout * 0.36f) : 0.34f);
            runPostProcessingPass(bloomStr, speedWarp, flashColor, hangarActive > 0 ? 0.0f : flashAlpha, quality == 2);
        }
    }

private:
    GLuint skyProg_ = 0;
    GLuint worldProg_ = 0;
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
    Mat4 vp_ = Mat4::identity();
    NativeMeshLibrary meshes_;
    NativeParticleSystem particles_;

    GLint uSkyTop_, uSkyMid_, uSkyHorizon_, uSunColor_, uSunPos_, uAspect_, uSkyRain_, uSkyBlackout_, uSkyTime_;
    GLint uMvp_, uModel_, uTintColor_, uMatType_, uUseTextures_;
    GLint uAlbedoTex_, uNormalTex_, uPbrTex_, uSideAlbedoTex_, uSideNormalTex_, uSidePbrTex_;
    GLint uCamPos_, uSunDir_, uFogColor_, uFogDensity_;
    GLint uRoadScroll_, uRain_, uBlackout_, uPlayerPos_, uThrusterColor_;
    GLint uWinLit_, uAsphalt_, uSidewalk_, uCurb_, uLane_;
    GLint uExtractScene_, uBlurTex_, uBlurDir_;
    GLint uCompScene_, uCompBloom_, uCompBloomStr_, uCompSpeedWarp_, uCompFlash_;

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

        uCamPos_ = glGetUniformLocation(worldProg_, "uCamPos");
        uSunDir_ = glGetUniformLocation(worldProg_, "uSunDir");
        uFogColor_ = glGetUniformLocation(worldProg_, "uFogColor");
        uFogDensity_ = glGetUniformLocation(worldProg_, "uFogDensity");
        uRoadScroll_ = glGetUniformLocation(worldProg_, "uRoadScroll");
        uRain_ = glGetUniformLocation(worldProg_, "uRain");
        uBlackout_ = glGetUniformLocation(worldProg_, "uBlackout");
        uPlayerPos_ = glGetUniformLocation(worldProg_, "uPlayerPos");
        uThrusterColor_ = glGetUniformLocation(worldProg_, "uThrusterColor");
        uWinLit_ = glGetUniformLocation(worldProg_, "uWindowLitColor");
        uAsphalt_ = glGetUniformLocation(worldProg_, "uAsphaltColor");
        uSidewalk_ = glGetUniformLocation(worldProg_, "uSidewalkColor");
        uCurb_ = glGetUniformLocation(worldProg_, "uCurbColor");
        uLane_ = glGetUniformLocation(worldProg_, "uLaneColor");

        uExtractScene_ = glGetUniformLocation(bloomExtractProg_, "uSceneTex");
        uBlurTex_ = glGetUniformLocation(blurProg_, "uTex");
        uBlurDir_ = glGetUniformLocation(blurProg_, "uDir");
        uCompScene_ = glGetUniformLocation(compositeProg_, "uSceneTex");
        uCompBloom_ = glGetUniformLocation(compositeProg_, "uBloomTex");
        uCompBloomStr_ = glGetUniformLocation(compositeProg_, "uBloomStrength");
        uCompSpeedWarp_ = glGetUniformLocation(compositeProg_, "uSpeedWarp");
        uCompFlash_ = glGetUniformLocation(compositeProg_, "uFlashColor");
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

    void drawSkyDome(const int* pal, float playerX, float rain, float blackout, float time) {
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
        drawFullscreenQuad();
        glDepthMask(GL_TRUE);
    }

    void drawHoverCraft(
        float px, float py, float pz,
        float bank, float pitch, float hoverPhase,
        bool sliding, bool shielded, bool turbo,
        float invulnTimer, int craftStyle, int thrusterHex, float time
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
            drawMesh(meshes_.hoverCrafts[craftStyle], craftM, 4, 0xFFFFFFFF);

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
     * Live 360-degree Interactive 3D Hangar Showcase:
     * Holographic rotating turntable pedestal + close-up PBR sculpted Hover-Craft!
     */
    void drawHangarShowcase(int craftStyle, float yawDeg, int thrusterHex, float time) {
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
        drawMesh(meshes_.hoverCrafts[craftStyle], craftM, 4, 0xFFFFFFFF);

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

    void drawLandmark(int cityId, const int* pal, float time) {
        float lz = -78.0f;
        if (cityId == 0) {
            drawMesh(meshes_.cylinder, trsBox(-3.2f, 0.0f, lz, 2.3f, 11.8f, 2.3f), 0, pal[5]);
            drawMesh(meshes_.pyramid, trsBox(-3.2f, 11.8f, lz, 2.7f, 4.5f, 2.7f), 0, pal[9]);
            drawMesh(meshes_.octaSphere, trsBox(-3.2f, 16.5f, lz, 0.6f, 0.6f, 0.6f), 3, 0xFFFFE59E);
            drawMesh(meshes_.unitBox, trsBox(-14.0f, 0.0f, lz - 6.0f, 1.15f, 12.5f, 1.15f), 0, pal[12]);
            drawMesh(meshes_.unitBox, trsBox(14.0f, 0.0f, lz - 6.0f, 1.15f, 12.5f, 1.15f), 0, pal[12]);
            drawMesh(meshes_.unitBox, trsBox(0.0f, 3.8f, lz - 6.0f, 38.0f, 0.55f, 1.0f), 0, pal[5]);
            drawMesh(meshes_.unitBox, trsBox(0.0f, 4.3f, lz - 5.5f, 36.0f, 0.16f, 0.2f), 3, 0xFFFFE59E);
        } else if (cityId == 1) {
            drawMesh(meshes_.pyramid, trsBox(1.8f, 0.0f, lz, 5.5f, 18.0f, 5.5f), 0, pal[12]);
            drawMesh(meshes_.unitBox, trsBox(1.8f, 7.6f, lz, 3.3f, 0.9f, 3.3f), 3, 0xFFF4F6FA);
            drawMesh(meshes_.octaSphere, trsBox(1.8f, 18.2f, lz, 0.7f, 0.7f, 0.7f), 3, 0xFFFF595E);
            float trainX = std::fmod(time * 16.5f, 56.0f) - 28.0f;
            drawMesh(meshes_.unitBox, trsBox(0.0f, 3.2f, lz + 6.0f, 54.0f, 0.6f, 1.1f), 0, pal[5]);
            drawMesh(meshes_.unitBox, trsBox(trainX, 3.85f, lz + 6.0f, 10.5f, 0.95f, 0.95f), 3, 0xFFF8FAFC);
        } else if (cityId == 2) {
            drawMesh(meshes_.pyramid, trsBox(0.0f, 0.0f, lz, 7.4f, 19.8f, 7.4f), 0, pal[5]);
            drawMesh(meshes_.unitBox, trsBox(0.0f, 6.2f, lz, 5.3f, 0.65f, 5.3f), 0, pal[4]);
            drawMesh(meshes_.unitBox, trsBox(0.0f, 11.4f, lz, 3.1f, 0.55f, 3.1f), 0, pal[4]);
            drawMesh(meshes_.octaSphere, trsBox(0.0f, 20.0f, lz, 0.95f, 0.95f, 0.95f), 3, 0xFFFFE59E);
        } else if (cityId == 3) {
            drawMesh(meshes_.unitBox, trsBox(-1.6f, 0.0f, lz, 5.8f, 12.6f, 5.8f), 1, pal[5]);
            drawMesh(meshes_.unitBox, trsBox(-1.6f, 12.6f, lz, 3.8f, 4.3f, 3.8f), 1, pal[4]);
            drawMesh(meshes_.cylinder, trsBox(-1.6f, 16.9f, lz, 0.55f, 4.5f, 0.55f), 3, 0xFFFFE59E);
            drawMesh(meshes_.unitBox, trsBox(7.6f, 0.0f, lz - 4.0f, 4.5f, 15.0f, 4.5f), 1, pal[4]);
        } else {
            drawMesh(meshes_.pyramid, trsBox(-10.8f, 0.0f, lz - 2.0f, 11.8f, 8.4f, 11.8f), 0, pal[4]);
            drawMesh(meshes_.pyramid, trsBox(1.5f, 0.0f, lz - 5.0f, 16.8f, 12.8f, 16.8f), 0, pal[4]);
            drawMesh(meshes_.pyramid, trsBox(13.8f, 0.0f, lz, 10.0f, 7.2f, 10.0f), 0, pal[5]);
            drawMesh(meshes_.pyramid, trsBox(1.5f, 11.6f, lz - 5.0f, 1.8f, 1.4f, 1.8f), 3, 0xFFFFD43B);
        }
    }

    void drawNativeParticlesAndRain(float rain, float time, int quality) {
        int maxDraw = (quality == 0) ? 120 : ((quality == 1) ? 300 : NativeParticleSystem::kMaxParticles);
        int drawn = 0;
        for (const auto& p : particles_.pool) {
            if (!p.active) continue;
            if (drawn++ >= maxDraw) break;
            float frac = std::clamp(1.0f - p.life / p.maxLife, 0.0f, 1.0f);
            float s = p.size * (0.45f + 0.75f * frac) * 2.1f;
            Mat4 m = mul(Mat4::translate(p.x, p.y, p.z),
                     mul(Mat4::rotateY(p.rot), Mat4::scale(s, s, s)));
            drawMesh(meshes_.octaSphere, m, 3, p.colorArgb);
        }

        if (rain > 0.06f) {
            int drops = (quality == 0) ? 18 : ((quality == 1) ? 40 : 72);
            int alpha = std::clamp(static_cast<int>(rain * 185.0f), 0, 200);
            int rCol = (alpha << 24) | 0x00CBE8FF;
            for (int i = 0; i < drops; ++i) {
                float seed = static_cast<float>(i) * 17.31f;
                float rx = std::fmod(std::fmod(seed * 3.17f + time * 1.0f, 4.8f) + 4.8f, 4.8f) - 2.4f;
                float ry = 4.5f - std::fmod(std::fmod(time * 10.5f + seed, 4.5f) + 4.5f, 4.5f);
                float rz = -(1.8f + std::fmod(seed * 2.13f, 16.5f));
                Mat4 m = mul(Mat4::translate(rx, ry, rz),
                         mul(Mat4::rotateZ(12.0f), Mat4::scale(0.015f, 0.48f, 0.015f)));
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

    void drawMesh(const GlMesh& mesh, const Mat4& model, int matType, int argb) {
        Mat4 mvp = mul(vp_, model);
        glUniformMatrix4fv(uMvp_, 1, GL_FALSE, mvp.m);
        glUniformMatrix4fv(uModel_, 1, GL_FALSE, model.m);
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
