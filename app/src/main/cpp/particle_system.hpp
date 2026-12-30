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

    void update(float dt, float forwardSpeed) {
        int count = 0;
        for (auto& p : pool) {
            if (!p.active) continue;
            p.life += dt;
            if (p.life >= p.maxLife || p.z > 4.0f) {
                p.active = false;
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.z += (p.vz + forwardSpeed * 0.42f) * dt;
            p.rot += p.rotSpeed * dt;
            if (p.hasGravity) {
                p.vy -= 11.5f * dt;
                // Crisp bounce off city asphalt!
                if (p.y < 0.03f) {
                    p.y = 0.03f;
                    p.vy = -p.vy * 0.42f;
                    p.vx *= 0.82f;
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

} // namespace cityline
