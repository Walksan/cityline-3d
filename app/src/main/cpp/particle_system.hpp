#pragma once

#include <cstdint>
#include <cmath>
#include <algorithm>
#include "math3d.hpp"

namespace cityline {

/**
 * Zero-allocation native C++ 600-particle physics engine running directly inside
 * the GL thread at 60-120fps with gravity, asphalt bounce, spin, thruster ribbons,
 * and rain splash dynamics!
 */
struct NativeParticle {
    float x, y, z;
    float vx, vy, vz;
    float size;
    float life;
    float maxLife;
    float rot;
    float rotSpeed;
    int colorArgb;
    bool hasGravity;
    bool active;
};

class NativeParticleSystem {
public:
    static constexpr int kMaxParticles = 600;
    NativeParticle pool[kMaxParticles];
    int activeCount = 0;

    NativeParticleSystem() {
        for (auto& p : pool) p.active = false;
    }

    void reset() {
        for (auto& p : pool) p.active = false;
        activeCount = 0;
    }

    void spawn(
        float x, float y, float z,
        float vx, float vy, float vz,
        float size, float maxLife, int colorArgb,
        bool hasGravity
    ) {
        for (int i = 0; i < kMaxParticles; ++i) {
            int idx = (cursor_ + i) % kMaxParticles;
            if (!pool[idx].active) {
                cursor_ = (idx + 1) % kMaxParticles;
                auto& p = pool[idx];
                p.x = x; p.y = y; p.z = z;
                p.vx = vx; p.vy = vy; p.vz = vz;
                p.size = size;
                p.life = 0.0f;
                p.maxLife = maxLife;
                p.rot = randFloat() * 360.0f;
                p.rotSpeed = (randFloat() - 0.5f) * 420.0f;
                p.colorArgb = colorArgb;
                p.hasGravity = hasGravity;
                p.active = true;
                return;
            }
        }
    }

    void emitThrusterStream(float px, float py, float pz, float bankAngle, int colorArgb, bool turbo, int quality) {
        int count = (quality == 0) ? 1 : (turbo ? 4 : 2);
        for (int i = 0; i < count; ++i) {
            float side = (i % 2 == 0) ? -0.09f : 0.09f;
            float ox = px + side * std::cos(bankAngle * 0.45f) + (randFloat() - 0.5f) * 0.04f;
            float oy = py + 0.14f + (randFloat() - 0.5f) * 0.03f;
            float oz = pz + 0.42f;
            spawn(
                ox, oy, oz,
                (randFloat() - 0.5f) * 0.45f,
                (randFloat() - 0.5f) * 0.30f,
                turbo ? 8.5f : 5.2f,
                turbo ? 0.095f : 0.062f,
                turbo ? 0.30f : 0.22f,
                turbo ? 0xFFFF9F1C : colorArgb,
                false
            );
        }
    }

    void emitBurst(float x, float y, float z, int count, int colA, int colB, float spread, bool gravity) {
        for (int i = 0; i < count; ++i) {
            spawn(
                x + (randFloat() - 0.5f) * 0.22f,
                y + randFloat() * 0.25f,
                z + (randFloat() - 0.5f) * 0.22f,
                (randFloat() - 0.5f) * spread,
                0.8f + randFloat() * spread * 0.75f,
                (randFloat() - 0.5f) * spread,
                0.065f + randFloat() * 0.055f,
                0.45f + randFloat() * 0.40f,
                (i % 2 == 0) ? colA : colB,
                gravity
            );
        }
    }

    void emitDirectionalSparks(
        float x, float y, float z,
        float baseVx, float baseVy, float baseVz,
        int count, int colA, int colB, float spread, float lifeScale = 1.0f
    ) {
        for (int i = 0; i < count; ++i) {
            spawn(
                x + (randFloat() - 0.5f) * 0.24f,
                y + randFloat() * 0.22f,
                z + (randFloat() - 0.5f) * 0.24f,
                baseVx * 0.35f + (randFloat() - 0.5f) * spread,
                std::max(0.6f, baseVy * 0.35f) + randFloat() * spread * 0.65f,
                baseVz * 0.35f + (randFloat() - 0.5f) * spread,
                0.052f + randFloat() * 0.058f,
                (0.45f + randFloat() * 0.55f) * lifeScale,
                (i % 2 == 0) ? colA : colB,
                true
            );
        }
    }

    void emitCrashTrail(float x, float y, float z, float vx, float vz, int quality) {
        int n = (quality == 0) ? 1 : 2;
        for (int i = 0; i < n; ++i) {
            bool isSmoke = (i == 0);
            spawn(
                x + (randFloat() - 0.5f) * 0.20f,
                y + 0.08f + randFloat() * 0.14f,
                z + (randFloat() - 0.5f) * 0.20f,
                -vx * 0.15f + (randFloat() - 0.5f) * 0.9f,
                isSmoke ? (1.1f + randFloat() * 0.9f) : (1.6f + randFloat() * 2.2f),
                -vz * 0.15f + (randFloat() - 0.5f) * 0.9f,
                isSmoke ? (0.14f + randFloat() * 0.09f) : (0.045f + randFloat() * 0.035f),
                isSmoke ? 0.62f : 0.36f,
                isSmoke ? static_cast<int>(0xAA2B313Bu) : static_cast<int>(0xFFFF9F1Cu),
                !isSmoke
            );
        }
    }

    void emitWaterWake(float px, float py, float pz, float bankAngle, float floodLevel, bool sliding, int quality) {
        int n = (quality == 0) ? 2 : ((quality == 1) ? 4 : 6);
        float skimMul = sliding ? 1.85f : 1.0f;
        for (int i = 0; i < n; ++i) {
            float side = (i % 2 == 0) ? -1.0f : 1.0f;
            float bankBoost = 1.0f + std::clamp(side * bankAngle * 0.85f, -0.35f, 0.65f);
            float spreadX = side * (1.25f + randFloat() * 1.95f) * bankBoost * (0.65f + floodLevel * 0.45f) * (sliding ? 1.25f : 1.0f);
            float liftY = (1.65f + randFloat() * 2.55f) * bankBoost * skimMul;
            int col = (i % 3 == 0) ? static_cast<int>(0xEEFFFFFFu)
                    : (i % 2 == 0) ? static_cast<int>(0xDDEAF8FFu)
                                   : static_cast<int>(0xCC7DD3FCu);
            spawn(
                px + side * (0.16f + randFloat() * 0.14f),
                py + 0.04f + randFloat() * 0.10f,
                pz + 0.14f + randFloat() * 0.34f,
                spreadX,
                liftY,
                3.6f + randFloat() * 3.2f,
                (0.052f + randFloat() * 0.048f) * (sliding ? 1.25f : 1.0f),
                0.30f + randFloat() * 0.26f,
                col,
                true
            );
        }
    }

    void emitWaterSplash(float x, float y, float z, float vx, float vy, float vz, float intensity, int quality) {
        int n = (quality == 0) ? 16 : ((quality == 1) ? 26 : 38);
        float str = std::clamp(intensity, 0.65f, 1.65f);
        for (int i = 0; i < n; ++i) {
            float ang = (static_cast<float>(i) / static_cast<float>(n)) * 6.28318f + (randFloat() - 0.5f) * 0.32f;
            float spd = (1.6f + randFloat() * 3.2f) * str;
            bool isMist = (i % 4 == 0);
            int col = isMist ? static_cast<int>(0xBBEAF8FFu)
                    : (i % 2 == 0) ? static_cast<int>(0xFFFFFFFFu)
                                   : static_cast<int>(0xDD7DD3FCu);
            spawn(
                x + std::cos(ang) * 0.20f,
                y + 0.04f + randFloat() * 0.12f,
                z + std::sin(ang) * 0.20f,
                vx * 0.28f + std::cos(ang) * spd,
                (isMist ? 1.4f : 2.8f) + randFloat() * (vy * 0.72f + 1.8f),
                vz * 0.28f + std::sin(ang) * spd,
                isMist ? (0.11f + randFloat() * 0.08f) : (0.048f + randFloat() * 0.045f),
                isMist ? (0.48f + randFloat() * 0.26f) : (0.36f + randFloat() * 0.24f),
                col,
                !isMist
            );
        }
    }

    void update(float dt, float forwardSpeed) {
        int count = 0;
        for (auto& p : pool) {
            if (!p.active) continue;
            p.life += dt;
            if (p.life >= p.maxLife || p.z > 4.5f) {
                p.active = false;
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.z += (p.vz + forwardSpeed * 0.42f) * dt;
            p.rot += p.rotSpeed * dt;
            if (p.hasGravity) {
                p.vy -= 12.5f * dt;
                // Crisp bounce off city asphalt!
                if (p.y < 0.03f) {
                    p.y = 0.03f;
                    p.vy = -p.vy * 0.44f;
                    p.vx *= 0.80f;
                    p.vz *= 0.80f;
                }
            }
            ++count;
        }
        activeCount = count;
    }

private:
    int cursor_ = 0;
    uint32_t rng_ = 0x9E3779B9u;

    float randFloat() {
        uint32_t x = rng_;
        x ^= x << 13;
        x ^= x >> 17;
        x ^= x << 5;
        rng_ = x;
        return static_cast<float>(x & 0xFFFFu) / 65535.0f;
    }
};

/**
 * Zero-allocation 96-chunk 3D Rigid-Body Debris Physics Engine.
 * Simulates detached hover-craft wing/armor plates, shattered vehicle panels,
 * barricade planks, and metal shards with gravity, 3D torque, asphalt restitution,
 * sliding friction, corridor wall rebounds, and secondary bounce sparks!
 */
struct NativeDebrisChunk {
    float x, y, z;
    float vx, vy, vz;
    float sx, sy, sz;
    float rx, ry, rz;
    float wx, wy, wz;
    float life;
    float maxLife;
    int colorArgb;
    int matType;
    int bounces;
    bool active;
};

class NativeDebrisSystem {
public:
    static constexpr int kMaxChunks = 96;
    NativeDebrisChunk pool[kMaxChunks];

    NativeDebrisSystem() {
        for (auto& c : pool) c.active = false;
    }

    void reset() {
        for (auto& c : pool) c.active = false;
    }

    void emitCraftWreck(
        float x, float y, float z,
        float vx, float vy, float vz,
        int hullCol, int wingCol,
        NativeParticleSystem& particles
    ) {
        // 28 physical 3D detached craft panels, wing shards & thruster casings
        for (int i = 0; i < 28; ++i) {
            bool isWing = (i < 6);
            bool isEmber = (i >= 22);
            float sx = isWing ? (0.26f + randFloat() * 0.18f) : (0.09f + randFloat() * 0.16f);
            float sy = isWing ? 0.045f : (0.05f + randFloat() * 0.11f);
            float sz = isWing ? (0.22f + randFloat() * 0.18f) : (0.10f + randFloat() * 0.18f);
            int col = isEmber ? static_cast<int>(0xFFFF9F1Cu)
                    : (i % 3 == 0) ? wingCol
                    : (i % 3 == 1) ? hullCol
                    : static_cast<int>(0xFF1F2937u);
            int mat = isEmber ? 3 : 4;
            spawnChunk(
                x + (randFloat() - 0.5f) * 0.45f,
                y + randFloat() * 0.35f,
                z + (randFloat() - 0.5f) * 0.45f,
                vx * 0.45f + (randFloat() - 0.5f) * 6.8f,
                std::max(2.2f, vy * 0.55f) + randFloat() * 5.8f,
                vz * 0.45f + (randFloat() - 0.5f) * 6.4f,
                sx, sy, sz,
                (randFloat() - 0.5f) * 760.0f,
                (randFloat() - 0.5f) * 720.0f,
                (randFloat() - 0.5f) * 760.0f,
                2.8f + randFloat() * 1.4f,
                col, mat
            );
        }
        particles.emitDirectionalSparks(x, y, z, vx, vy, vz, 46, 0xFFFFB703, 0xFFFF4D5A, 8.2f, 1.35f);
    }

    void emitObstacleSmash(
        float x, float y, float z,
        float vx, float vy, float vz,
        int colA, int colB,
        NativeParticleSystem& particles
    ) {
        for (int i = 0; i < 18; ++i) {
            bool isPlate = (i < 10);
            float sx = isPlate ? (0.14f + randFloat() * 0.22f) : (0.08f + randFloat() * 0.12f);
            float sy = isPlate ? (0.04f + randFloat() * 0.08f) : (0.08f + randFloat() * 0.12f);
            float sz = isPlate ? (0.14f + randFloat() * 0.20f) : (0.08f + randFloat() * 0.14f);
            int col = (i % 3 == 0) ? colB : colA;
            spawnChunk(
                x + (randFloat() - 0.5f) * 0.48f,
                y + randFloat() * 0.40f,
                z + (randFloat() - 0.5f) * 0.48f,
                vx * 0.52f + (randFloat() - 0.5f) * 6.2f,
                std::max(1.8f, vy * 0.52f) + randFloat() * 5.2f,
                vz * 0.45f + (randFloat() - 0.5f) * 5.8f,
                sx, sy, sz,
                (randFloat() - 0.5f) * 680.0f,
                (randFloat() - 0.5f) * 680.0f,
                (randFloat() - 0.5f) * 680.0f,
                2.0f + randFloat() * 1.1f,
                col, (i % 4 == 0) ? 4 : 0
            );
        }
        particles.emitDirectionalSparks(x, y, z, vx, vy, vz, 28, colA, 0xFFFFD43B, 6.8f, 1.1f);
    }

    void emitBounceSparks(
        float x, float y, float z,
        float vx, float vz,
        int colA, int colB,
        NativeParticleSystem& particles
    ) {
        for (int i = 0; i < 4; ++i) {
            spawnChunk(
                x + (randFloat() - 0.5f) * 0.22f,
                y + 0.06f,
                z + (randFloat() - 0.5f) * 0.22f,
                vx * 0.45f + (randFloat() - 0.5f) * 3.8f,
                1.8f + randFloat() * 2.8f,
                vz * 0.45f + (randFloat() - 0.5f) * 3.8f,
                0.08f, 0.035f, 0.10f,
                (randFloat() - 0.5f) * 540.0f,
                (randFloat() - 0.5f) * 540.0f,
                (randFloat() - 0.5f) * 540.0f,
                1.4f + randFloat() * 0.8f,
                colA, 3
            );
        }
        particles.emitDirectionalSparks(x, y, z, vx, 2.5f, vz, 16, colA, colB, 5.2f, 0.85f);
    }

    void emitSteamBlast(float x, float y, float z, int colA, int colB, NativeParticleSystem& particles) {
        particles.emitDirectionalSparks(x, y, z, 0.0f, 8.5f, 0.0f, 34, colA, colB, 4.6f, 1.0f);
    }

    void emitBuildingCrack(
        float x, float y, float z,
        int colA, int colB,
        NativeParticleSystem& particles
    ) {
        for (int i = 0; i < 6; ++i) {
            spawnChunk(
                x + (randFloat() - 0.5f) * 0.85f,
                y + randFloat() * 1.6f,
                z + (randFloat() - 0.5f) * 1.25f,
                (randFloat() - 0.5f) * 2.6f,
                0.8f + randFloat() * 2.2f,
                (randFloat() - 0.5f) * 2.2f,
                0.10f + randFloat() * 0.12f,
                0.07f + randFloat() * 0.10f,
                0.10f + randFloat() * 0.14f,
                (randFloat() - 0.5f) * 340.0f,
                (randFloat() - 0.5f) * 280.0f,
                (randFloat() - 0.5f) * 340.0f,
                1.6f + randFloat() * 0.7f,
                (i % 2 == 0) ? colA : colB, 0
            );
        }
        particles.emitDirectionalSparks(x, y, z, 0.0f, 1.8f, 0.0f, 14, colB, static_cast<int>(0xCC9A8B78u), 4.2f, 1.15f);
    }

    void emitBuildingCollapse(
        float x, float y, float z,
        float vx, float vy, float vz,
        int colA, int colB,
        NativeParticleSystem& particles
    ) {
        // Heavy concrete masonry slabs, glass & steel fragments crashing across the avenue!
        for (int i = 0; i < 26; ++i) {
            float ang = randFloat() * 6.28318f;
            float spd = 1.8f + randFloat() * 5.2f;
            int col = (i % 4 == 0) ? static_cast<int>(0xFF93C5FDu)
                    : (i % 3 == 0) ? colB
                    : (i % 3 == 1) ? colA
                                   : static_cast<int>(0xFF475569u);
            spawnChunk(
                x + (randFloat() - 0.5f) * 1.45f,
                y + randFloat() * 1.45f,
                z + (randFloat() - 0.5f) * 1.85f,
                vx * 0.45f + std::cos(ang) * spd,
                2.8f + randFloat() * 5.6f,
                vz * 0.40f + std::sin(ang) * spd,
                0.15f + randFloat() * 0.25f,
                0.09f + randFloat() * 0.16f,
                0.16f + randFloat() * 0.26f,
                (randFloat() - 0.5f) * 440.0f,
                (randFloat() - 0.5f) * 390.0f,
                (randFloat() - 0.5f) * 440.0f,
                2.5f + randFloat() * 1.3f,
                col, (i % 4 == 0) ? 4 : 0
            );
        }
        // Billowing seismic dust & gravel plume!
        particles.emitDirectionalSparks(x, y + 0.35f, z, vx * 0.35f, 4.2f, vz * 0.3f, 42, colB, static_cast<int>(0xCC9A8B78u), 8.2f, 1.45f);
    }

    void update(float dt, float forwardSpeed, NativeParticleSystem& particles) {
        for (auto& c : pool) {
            if (!c.active) continue;
            c.life += dt;
            if (c.life >= c.maxLife || c.z > 5.0f || c.z < -95.0f) {
                c.active = false;
                continue;
            }
            c.vy -= 18.5f * dt;
            c.x += c.vx * dt;
            c.y += c.vy * dt;
            c.z += (c.vz + forwardSpeed * 0.65f) * dt;
            c.rx += c.wx * dt;
            c.ry += c.wy * dt;
            c.rz += c.wz * dt;

            float floorY = c.sy * 0.5f + 0.01f;
            if (c.y <= floorY) {
                c.y = floorY;
                if (std::abs(c.vy) > 1.25f) {
                    c.vy = -c.vy * 0.46f;
                    c.vx *= 0.74f;
                    c.vz *= 0.74f;
                    c.wx = c.wx * 0.70f - c.vz * 16.0f;
                    c.wz = c.wz * 0.70f + c.vx * 16.0f;
                    c.wy *= 0.75f;
                    c.bounces++;
                    if (c.bounces <= 2) {
                        particles.spawn(c.x, 0.04f, c.z, (randFloat() - 0.5f) * 2.4f, 1.4f + randFloat() * 1.6f, (randFloat() - 0.5f) * 2.4f, 0.045f, 0.28f, 0xFFFFD43B, true);
                    }
                } else {
                    c.vy = 0.0f;
                    float fric = std::exp(-dt * 4.8f);
                    c.vx *= fric;
                    c.vz *= fric;
                    c.wx *= fric;
                    c.wy *= fric;
                    c.wz *= fric;
                }
            }

            // Rebound off avenue curb walls so chunks stay in view on the street
            if (std::abs(c.x) > 1.38f) {
                c.x = (c.x > 0.0f) ? 1.38f : -1.38f;
                c.vx = -c.vx * 0.55f;
                c.wy += (c.x > 0.0f ? 180.0f : -180.0f);
            }
        }
    }

private:
    int cursor_ = 0;
    uint32_t rng_ = 0x517CC1B7u;

    void spawnChunk(
        float x, float y, float z,
        float vx, float vy, float vz,
        float sx, float sy, float sz,
        float wx, float wy, float wz,
        float maxLife, int colorArgb, int matType
    ) {
        int idx = cursor_;
        for (int i = 0; i < kMaxChunks; ++i) {
            int cand = (cursor_ + i) % kMaxChunks;
            if (!pool[cand].active) {
                idx = cand;
                break;
            }
        }
        cursor_ = (idx + 1) % kMaxChunks;
        auto& c = pool[idx];
        c.x = x; c.y = y; c.z = z;
        c.vx = vx; c.vy = vy; c.vz = vz;
        c.sx = sx; c.sy = sy; c.sz = sz;
        c.rx = randFloat() * 360.0f;
        c.ry = randFloat() * 360.0f;
        c.rz = randFloat() * 360.0f;
        c.wx = wx; c.wy = wy; c.wz = wz;
        c.life = 0.0f;
        c.maxLife = maxLife;
        c.colorArgb = colorArgb;
        c.matType = matType;
        c.bounces = 0;
        c.active = true;
    }

    float randFloat() {
        uint32_t x = rng_;
        x ^= x << 13;
        x ^= x >> 17;
        x ^= x << 5;
        rng_ = x;
        return static_cast<float>(x & 0xFFFFu) / 65535.0f;
    }
};

} // namespace cityline
