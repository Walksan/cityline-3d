#pragma once

#include <GLES3/gl3.h>
#include <vector>
#include <cmath>
#include "math3d.hpp"

namespace cityline {

/**
 * Interleaved 11-float static VBO mesh: pos3 + normal3 + color3 + uv2.
 */
struct GlMesh {
    GLuint vbo = 0;
    GLsizei vertexCount = 0;

    void draw() const {
        if (vbo == 0 || vertexCount == 0) return;
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        constexpr GLsizei stride = 11 * sizeof(float);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, stride, reinterpret_cast<const void*>(0));
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 3, GL_FLOAT, GL_FALSE, stride, reinterpret_cast<const void*>(3 * sizeof(float)));
        glEnableVertexAttribArray(2);
        glVertexAttribPointer(2, 3, GL_FLOAT, GL_FALSE, stride, reinterpret_cast<const void*>(6 * sizeof(float)));
        glEnableVertexAttribArray(3);
        glVertexAttribPointer(3, 2, GL_FLOAT, GL_FALSE, stride, reinterpret_cast<const void*>(9 * sizeof(float)));
        glDrawArrays(GL_TRIANGLES, 0, vertexCount);
    }

    void destroy() {
        if (vbo != 0) {
            glDeleteBuffers(1, &vbo);
            vbo = 0;
            vertexCount = 0;
        }
    }
};

class MeshBuilder {
public:
    std::vector<float> data;

    MeshBuilder() { data.reserve(3072); }

    void triUv(
        float x1, float y1, float z1, float u1, float v1,
        float x2, float y2, float z2, float u2, float v2,
        float x3, float y3, float z3, float u3, float v3,
        float r = 1.0f, float g = 1.0f, float b = 1.0f
    ) {
        Vec3 u{x2 - x1, y2 - y1, z2 - z1};
        Vec3 v{x3 - x1, y3 - y1, z3 - z1};
        Vec3 n = normalize(cross(u, v));
        push(x1, y1, z1, n, r, g, b, u1, v1);
        push(x2, y2, z2, n, r, g, b, u2, v2);
        push(x3, y3, z3, n, r, g, b, u3, v3);
    }

    void tri(
        float x1, float y1, float z1,
        float x2, float y2, float z2,
        float x3, float y3, float z3,
        float r = 1.0f, float g = 1.0f, float b = 1.0f
    ) {
        // Automatic box-projected planar UVs for aerospace hulls & pyramids!
        triUv(
            x1, y1, z1, x1 + z1, y1 + z1,
            x2, y2, z2, x2 + z2, y2 + z2,
            x3, y3, z3, x3 + z3, y3 + z3,
            r, g, b
        );
    }

    void quad(
        float x1, float y1, float z1,
        float x2, float y2, float z2,
        float x3, float y3, float z3,
        float x4, float y4, float z4,
        float r = 1.0f, float g = 1.0f, float b = 1.0f
    ) {
        triUv(x1, y1, z1, 0.0f, 1.0f, x2, y2, z2, 1.0f, 1.0f, x3, y3, z3, 1.0f, 0.0f, r, g, b);
        triUv(x1, y1, z1, 0.0f, 1.0f, x3, y3, z3, 1.0f, 0.0f, x4, y4, z4, 0.0f, 0.0f, r, g, b);
    }

    void box(
        float cx, float cy, float cz,
        float hx, float hy, float hz,
        float r = 1.0f, float g = 1.0f, float b = 1.0f
    ) {
        float x0 = cx - hx, x1 = cx + hx;
        float y0 = cy - hy, y1 = cy + hy;
        float z0 = cz - hz, z1 = cz + hz;
        quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b);
        quad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b);
        quad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b);
        quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b);
        quad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b);
        quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b);
    }

    void sweptWing(
        float side, float innerX, float innerZ1, float innerZ2,
        float outerX, float outerZ1, float outerZ2,
        float y, float thickness,
        float r, float g, float b
    ) {
        float ix = side * innerX;
        float ox = side * outerX;
        float yt = y + thickness * 0.55f;
        float yb = y - thickness * 0.45f;
        if (side > 0.0f) {
            quad(ix, yt, innerZ2, ox, yt, outerZ2, ox, yt, outerZ1, ix, yt, innerZ1, r, g, b);
            quad(ix, yb, innerZ1, ox, yb, outerZ1, ox, yb, outerZ2, ix, yb, innerZ2, r * 0.72f, g * 0.72f, b * 0.72f);
            quad(ix, yb, innerZ1, ix, yt, innerZ1, ox, yt, outerZ1, ox, yb, outerZ1, r * 0.90f, g * 0.90f, b * 0.90f);
            quad(ox, yb, outerZ2, ox, yt, outerZ2, ix, yt, innerZ2, ix, yb, innerZ2, r * 0.80f, g * 0.80f, b * 0.80f);
            quad(ox, yb, outerZ1, ox, yt, outerZ1, ox, yt, outerZ2, ox, yb, outerZ2, r * 0.85f, g * 0.85f, b * 0.85f);
        } else {
            quad(ox, yt, outerZ2, ix, yt, innerZ2, ix, yt, innerZ1, ox, yt, outerZ1, r, g, b);
            quad(ox, yb, outerZ1, ix, yb, innerZ1, ix, yb, innerZ2, ox, yb, outerZ2, r * 0.72f, g * 0.72f, b * 0.72f);
            quad(ox, yb, outerZ1, ox, yt, outerZ1, ix, yt, innerZ1, ix, yb, innerZ1, r * 0.90f, g * 0.90f, b * 0.90f);
            quad(ix, yb, innerZ2, ix, yt, innerZ2, ox, yt, outerZ2, ox, yb, outerZ2, r * 0.80f, g * 0.80f, b * 0.80f);
            quad(ox, yb, outerZ2, ox, yt, outerZ2, ox, yt, outerZ1, ox, yb, outerZ1, r * 0.85f, g * 0.85f, b * 0.85f);
        }
    }

    GlMesh upload() const {
        GlMesh m{};
        glGenBuffers(1, &m.vbo);
        glBindBuffer(GL_ARRAY_BUFFER, m.vbo);
        glBufferData(GL_ARRAY_BUFFER, static_cast<GLsizeiptr>(data.size() * sizeof(float)), data.data(), GL_STATIC_DRAW);
        m.vertexCount = static_cast<GLsizei>(data.size() / 11);
        return m;
    }

private:
    void push(float x, float y, float z, const Vec3& n, float r, float g, float b, float u, float v) {
        data.push_back(x); data.push_back(y); data.push_back(z);
        data.push_back(n.x); data.push_back(n.y); data.push_back(n.z);
        data.push_back(r); data.push_back(g); data.push_back(b);
        data.push_back(u); data.push_back(v);
    }
};

class NativeMeshLibrary {
public:
    GlMesh unitBox;
    GlMesh pyramid;
    GlMesh cylinder;
    GlMesh coinDisc;
    GlMesh octaSphere;
    GlMesh roadPlane;
    GlMesh floodSurface;
    GlMesh cityVehicle;
    GlMesh rampMesh;
    GlMesh ringTorus;
    GlMesh bossDroneMesh;
    GlMesh hoverCrafts[4];
    GLuint quadVbo = 0;

    void init() {
        unitBox = buildUnitBox();
        pyramid = buildPyramid();
        cylinder = buildCylinder(16);
        coinDisc = buildCoin(16);
        octaSphere = buildIcosphereSub1();
        roadPlane = buildRoadPlane();
        floodSurface = buildFloodSurface();
        cityVehicle = buildCityVehicle();
        rampMesh = buildRampMesh();
        ringTorus = buildRingTorus(20, 8, 1.0f, 0.135f);
        bossDroneMesh = buildBossDroneMesh();
        hoverCrafts[0] = buildHoverCraft(0, 0xFFF4F6FA, 0xFFE6513B, 0xFF1D3557, 0xFF38BDF8);
        hoverCrafts[1] = buildHoverCraft(1, 0xFF1E3A5F, 0xFFFFB703, 0xFF90E0EF, 0xFFFF9F1C);
        hoverCrafts[2] = buildHoverCraft(2, 0xFF232B38, 0xFF2EC4B6, 0xFF0F172A, 0xFF2EC4B6);
        hoverCrafts[3] = buildHoverCraft(3, 0xFFFFB703, 0xFF182638, 0xFFE63946, 0xFFFFF3B0);

        const float quadVerts[] = {
            -1.0f, -1.0f, 1.0f, -1.0f, 1.0f, 1.0f,
            -1.0f, -1.0f, 1.0f, 1.0f, -1.0f, 1.0f
        };
        glGenBuffers(1, &quadVbo);
        glBindBuffer(GL_ARRAY_BUFFER, quadVbo);
        glBufferData(GL_ARRAY_BUFFER, sizeof(quadVerts), quadVerts, GL_STATIC_DRAW);
    }

    void destroy() {
        unitBox.destroy();
        pyramid.destroy();
        cylinder.destroy();
        coinDisc.destroy();
        octaSphere.destroy();
        roadPlane.destroy();
        floodSurface.destroy();
        cityVehicle.destroy();
        rampMesh.destroy();
        ringTorus.destroy();
        bossDroneMesh.destroy();
        for (auto& c : hoverCrafts) c.destroy();
        if (quadVbo != 0) {
            glDeleteBuffers(1, &quadVbo);
            quadVbo = 0;
        }
    }

private:
    GlMesh buildUnitBox() {
        MeshBuilder mb;
        mb.box(0.0f, 0.5f, 0.0f, 0.5f, 0.5f, 0.5f);
        return mb.upload();
    }

    GlMesh buildPyramid() {
        MeshBuilder mb;
        float s = 0.5f, h = 1.0f;
        mb.tri(-s, 0.0f, s, s, 0.0f, s, 0.0f, h, 0.0f);
        mb.tri(s, 0.0f, s, s, 0.0f, -s, 0.0f, h, 0.0f);
        mb.tri(s, 0.0f, -s, -s, 0.0f, -s, 0.0f, h, 0.0f);
        mb.tri(-s, 0.0f, -s, -s, 0.0f, s, 0.0f, h, 0.0f);
        return mb.upload();
    }

    GlMesh buildCylinder(int segs) {
        MeshBuilder mb;
        float r = 0.5f;
        for (int i = 0; i < segs; ++i) {
            float a1 = (static_cast<float>(i) / segs) * 2.0f * kPi;
            float a2 = (static_cast<float>(i + 1) / segs) * 2.0f * kPi;
            float x1 = std::cos(a1) * r, z1 = std::sin(a1) * r;
            float x2 = std::cos(a2) * r, z2 = std::sin(a2) * r;
            mb.quad(x1, 0.0f, z1, x2, 0.0f, z2, x2, 1.0f, z2, x1, 1.0f, z1);
            mb.tri(0.0f, 1.0f, 0.0f, x1, 1.0f, z1, x2, 1.0f, z2);
        }
        return mb.upload();
    }

    GlMesh buildCoin(int segs) {
        MeshBuilder mb;
        float r = 0.5f, t = 0.12f;
        for (int i = 0; i < segs; ++i) {
            float a1 = (static_cast<float>(i) / segs) * 2.0f * kPi;
            float a2 = (static_cast<float>(i + 1) / segs) * 2.0f * kPi;
            float x1 = std::cos(a1) * r, y1 = std::sin(a1) * r;
            float x2 = std::cos(a2) * r, y2 = std::sin(a2) * r;
            mb.tri(0.0f, 0.0f, t, x1, y1, t, x2, y2, t, 1.0f, 0.90f, 0.28f);
            mb.tri(0.0f, 0.0f, -t, x2, y2, -t, x1, y1, -t, 1.0f, 0.90f, 0.28f);
            mb.quad(x1, y1, -t, x2, y2, -t, x2, y2, t, x1, y1, t, 0.85f, 0.58f, 0.06f);
        }
        return mb.upload();
    }

    GlMesh buildIcosphereSub1() {
        MeshBuilder mb;
        const Vec3 base[6] = {
            {0, 1, 0}, {1, 0, 0}, {0, 0, 1}, {-1, 0, 0}, {0, 0, -1}, {0, -1, 0}
        };
        const int faces[8][3] = {
            {0, 2, 1}, {0, 1, 4}, {0, 4, 3}, {0, 3, 2},
            {5, 1, 2}, {5, 4, 1}, {5, 3, 4}, {5, 2, 3}
        };
        auto emitSub = [&](Vec3 a, Vec3 b, Vec3 c) {
            Vec3 ab = normalize(a + b) * 0.5f;
            Vec3 bc = normalize(b + c) * 0.5f;
            Vec3 ca = normalize(c + a) * 0.5f;
            a = a * 0.5f; b = b * 0.5f; c = c * 0.5f;
            mb.tri(a.x, a.y, a.z, ab.x, ab.y, ab.z, ca.x, ca.y, ca.z);
            mb.tri(ab.x, ab.y, ab.z, b.x, b.y, b.z, bc.x, bc.y, bc.z);
            mb.tri(ca.x, ca.y, ca.z, bc.x, bc.y, bc.z, c.x, c.y, c.z);
            mb.tri(ab.x, ab.y, ab.z, bc.x, bc.y, bc.z, ca.x, ca.y, ca.z);
        };
        for (auto& f : faces) emitSub(base[f[0]], base[f[1]], base[f[2]]);
        return mb.upload();
    }

    GlMesh buildRoadPlane() {
        MeshBuilder mb;
        mb.quad(-32.0f, 0.0f, 4.5f, 32.0f, 0.0f, 4.5f, 32.0f, 0.0f, -115.0f, -32.0f, 0.0f, -115.0f);
        return mb.upload();
    }

    GlMesh buildFloodSurface() {
        MeshBuilder mb;
        constexpr int cols = 32;
        constexpr int rows = 44;
        auto sampleX = [](int i) -> float {
            float u = (static_cast<float>(i) / static_cast<float>(cols)) * 2.0f - 1.0f;
            return 1.45f * u + 5.05f * u * u * u; // [-6.5, +6.5], dense across road lanes!
        };
        auto sampleZ = [](int j) -> float {
            float t = static_cast<float>(j) / static_cast<float>(rows);
            return 2.5f - (14.0f * t + 42.5f * t * t); // [2.5, -54.0], dense near hover-craft!
        };
        for (int j = 0; j < rows; ++j) {
            float z0 = sampleZ(j);
            float z1 = sampleZ(j + 1);
            float v0 = static_cast<float>(j) / static_cast<float>(rows);
            float v1 = static_cast<float>(j + 1) / static_cast<float>(rows);
            for (int i = 0; i < cols; ++i) {
                float x0 = sampleX(i);
                float x1 = sampleX(i + 1);
                float u0 = static_cast<float>(i) / static_cast<float>(cols);
                float u1 = static_cast<float>(i + 1) / static_cast<float>(cols);
                mb.triUv(x0, 0.0f, z0, u0, v0,
                         x1, 0.0f, z0, u1, v0,
                         x1, 0.0f, z1, u1, v1, 1.0f, 1.0f, 1.0f);
                mb.triUv(x0, 0.0f, z0, u0, v0,
                         x1, 0.0f, z1, u1, v1,
                         x0, 0.0f, z1, u0, v1, 1.0f, 1.0f, 1.0f);
            }
        }
        return mb.upload();
    }

    GlMesh buildCityVehicle() {
        MeshBuilder mb;
        mb.box(0.0f, 0.14f, 0.0f, 0.48f, 0.10f, 0.48f, 0.22f, 0.25f, 0.30f);
        mb.box(-0.44f, 0.12f, 0.30f, 0.08f, 0.12f, 0.13f, 0.12f, 0.13f, 0.16f);
        mb.box(0.44f, 0.12f, 0.30f, 0.08f, 0.12f, 0.13f, 0.12f, 0.13f, 0.16f);
        mb.box(-0.44f, 0.12f, -0.30f, 0.08f, 0.12f, 0.13f, 0.12f, 0.13f, 0.16f);
        mb.box(0.44f, 0.12f, -0.30f, 0.08f, 0.12f, 0.13f, 0.12f, 0.13f, 0.16f);

        mb.box(0.0f, 0.40f, 0.0f, 0.50f, 0.22f, 0.50f, 1.0f, 1.0f, 1.0f);

        float cx = 0.42f, yB = 0.62f, yT = 0.94f;
        float zFBot = 0.34f, zFTop = 0.20f, zR = -0.38f;
        mb.quad(-cx, yB, zFBot, cx, yB, zFBot, cx, yT, zFTop, -cx, yT, zFTop, 0.16f, 0.28f, 0.42f);
        mb.quad(cx, yB, zFBot, cx, yB, zR, cx, yT, zR, cx, yT, zFTop, 0.14f, 0.24f, 0.36f);
        mb.quad(-cx, yB, zR, -cx, yB, zFBot, -cx, yT, zFTop, -cx, yT, zR, 0.14f, 0.24f, 0.36f);
        mb.quad(cx, yB, zR, -cx, yB, zR, -cx, yT, zR, cx, yT, zR, 0.14f, 0.24f, 0.36f);
        mb.box(0.0f, 0.96f, (zFTop + zR) * 0.5f, cx * 0.98f, 0.04f, (zFTop - zR) * 0.5f, 1.0f, 1.0f, 1.0f);
        return mb.upload();
    }

    GlMesh buildHoverCraft(int style, int hullHex, int wingHex, int canopyHex, int thrusterHex) {
        MeshBuilder mb;
        float hr, hg, hb, wr, wg, wb, cr, cg, cb, tr, tg, tb;
        argbToRgb(hullHex, hr, hg, hb);
        argbToRgb(wingHex, wr, wg, wb);
        argbToRgb(canopyHex, cr, cg, cb);
        argbToRgb(thrusterHex, tr, tg, tb);

        float noseZ = -0.64f, midZ = -0.06f, tailZ = 0.44f;
        float bodyW = 0.145f, topY = 0.245f, botY = 0.075f, noseY = 0.135f;

        mb.tri(0, noseY, noseZ, -bodyW, topY, midZ, bodyW, topY, midZ, hr, hg, hb);
        mb.tri(0, noseY, noseZ, bodyW, topY, midZ, bodyW, botY, midZ, hr * 0.92f, hg * 0.92f, hb * 0.92f);
        mb.tri(0, noseY, noseZ, -bodyW, botY, midZ, -bodyW, topY, midZ, hr * 0.92f, hg * 0.92f, hb * 0.92f);
        mb.tri(0, noseY, noseZ, bodyW, botY, midZ, -bodyW, botY, midZ, hr * 0.68f, hg * 0.68f, hb * 0.68f);

        mb.box(0.0f, botY + 0.015f, -0.26f, 0.16f, 0.018f, 0.18f, wr, wg, wb);
        mb.box(0.0f, (topY + botY) * 0.5f, (midZ + tailZ) * 0.5f, bodyW, (topY - botY) * 0.5f, (tailZ - midZ) * 0.5f, hr, hg, hb);
        mb.box(-0.175f, 0.15f, 0.14f, 0.045f, 0.055f, 0.26f, hr * 0.85f, hg * 0.85f, hb * 0.85f);
        mb.box(0.175f, 0.15f, 0.14f, 0.045f, 0.055f, 0.26f, hr * 0.85f, hg * 0.85f, hb * 0.85f);

        mb.tri(0, topY + 0.01f, -0.38f, -0.095f, topY + 0.125f, 0.04f, 0.095f, topY + 0.125f, 0.04f, cr, cg, cb);
        mb.tri(0, topY + 0.01f, -0.38f, -0.105f, topY, 0.04f, -0.095f, topY + 0.125f, 0.04f, cr * 0.82f, cg * 0.82f, cb * 0.82f);
        mb.tri(0, topY + 0.01f, -0.38f, 0.095f, topY + 0.125f, 0.04f, 0.105f, topY, 0.04f, cr * 0.82f, cg * 0.82f, cb * 0.82f);
        mb.quad(-0.095f, topY + 0.125f, 0.04f, 0.095f, topY + 0.125f, 0.04f, 0.072f, topY, 0.36f, -0.072f, topY, 0.36f, cr * 0.9f, cg * 0.9f, cb * 0.9f);

        if (style == 0) {
            mb.sweptWing(-1.0f, 0.14f, -0.14f, 0.38f, 0.46f, 0.16f, 0.42f, 0.14f, 0.05f, wr, wg, wb);
            mb.sweptWing(1.0f, 0.14f, -0.14f, 0.38f, 0.46f, 0.16f, 0.42f, 0.14f, 0.05f, wr, wg, wb);
            mb.box(0.0f, topY + 0.09f, 0.30f, 0.018f, 0.095f, 0.13f, wr, wg, wb);
            mb.box(-0.46f, 0.14f, 0.29f, 0.016f, 0.024f, 0.13f, tr, tg, tb);
            mb.box(0.46f, 0.14f, 0.29f, 0.016f, 0.024f, 0.13f, tr, tg, tb);
        } else if (style == 1) {
            mb.sweptWing(-1.0f, 0.14f, 0.02f, 0.40f, 0.49f, -0.26f, 0.12f, 0.15f, 0.05f, wr, wg, wb);
            mb.sweptWing(1.0f, 0.14f, 0.02f, 0.40f, 0.49f, -0.26f, 0.12f, 0.15f, 0.05f, wr, wg, wb);
            mb.box(-0.48f, 0.23f, -0.06f, 0.02f, 0.09f, 0.17f, hr, hg, hb);
            mb.box(0.48f, 0.23f, -0.06f, 0.02f, 0.09f, 0.17f, hr, hg, hb);
            mb.box(-0.48f, 0.31f, -0.06f, 0.022f, 0.018f, 0.15f, tr, tg, tb);
            mb.box(0.48f, 0.31f, -0.06f, 0.022f, 0.018f, 0.15f, tr, tg, tb);
        } else if (style == 2) {
            mb.sweptWing(-1.0f, 0.12f, -0.46f, 0.44f, 0.52f, 0.22f, 0.46f, 0.13f, 0.044f, wr, wg, wb);
            mb.sweptWing(1.0f, 0.12f, -0.46f, 0.44f, 0.52f, 0.22f, 0.46f, 0.13f, 0.044f, wr, wg, wb);
            mb.box(-0.20f, topY + 0.06f, 0.30f, 0.018f, 0.085f, 0.14f, hr, hg, hb);
            mb.box(0.20f, topY + 0.06f, 0.30f, 0.018f, 0.085f, 0.14f, hr, hg, hb);
            mb.box(0.0f, topY + 0.01f, 0.39f, 0.22f, 0.016f, 0.02f, tr, tg, tb);
        } else {
            mb.sweptWing(-1.0f, 0.14f, -0.22f, 0.40f, 0.46f, -0.08f, 0.42f, 0.14f, 0.05f, wr, wg, wb);
            mb.sweptWing(1.0f, 0.14f, -0.22f, 0.40f, 0.46f, -0.08f, 0.42f, 0.14f, 0.05f, wr, wg, wb);
            mb.box(-0.36f, 0.20f, 0.14f, 0.048f, 0.085f, 0.30f, hr, hg, hb);
            mb.box(0.36f, 0.20f, 0.14f, 0.048f, 0.085f, 0.30f, hr, hg, hb);
            mb.box(0.0f, 0.32f, 0.38f, 0.38f, 0.024f, 0.065f, wr, wg, wb);
        }

        mb.box(-0.09f, 0.155f, tailZ + 0.03f, 0.046f, 0.046f, 0.05f, tr, tg, tb);
        mb.box(0.09f, 0.155f, tailZ + 0.03f, 0.046f, 0.046f, 0.05f, tr, tg, tb);
        return mb.upload();
    }

    /**
     * 3D Sloped Aerospace Launch Ramp:
     * Entry lip faces +Z (toward approaching player) at y=0.02, rising cleanly to launch edge at z=-0.5, y=1.0.
     */
    GlMesh buildRampMesh() {
        MeshBuilder mb;
        float x0 = -0.5f, x1 = 0.5f;
        float zFront = 0.5f, zBack = -0.5f;
        float yLow = 0.02f, yHigh = 1.0f;

        // Sloped top launch deck (dark carbon-titanium with subtle sheen)
        mb.quad(x0, yLow, zFront, x1, yLow, zFront, x1, yHigh, zBack, x0, yHigh, zBack, 0.28f, 0.36f, 0.48f);

        // Glowing center boost lane strip slightly above slope
        mb.quad(-0.18f, yLow + 0.025f, zFront - 0.04f,
                 0.18f, yLow + 0.025f, zFront - 0.04f,
                 0.18f, yHigh + 0.025f, zBack + 0.02f,
                -0.18f, yHigh + 0.025f, zBack + 0.02f, 0.22f, 0.78f, 0.98f);

        // Rear vertical steel bulkhead (at z = -0.5)
        mb.quad(x1, 0.0f, zBack, x0, 0.0f, zBack, x0, yHigh, zBack, x1, yHigh, zBack, 0.16f, 0.21f, 0.30f);

        // Left & right triangular wedge side walls
        mb.tri(x0, 0.0f, zBack, x0, 0.0f, zFront, x0, yHigh, zBack, 0.18f, 0.24f, 0.34f);
        mb.tri(x1, 0.0f, zFront, x1, 0.0f, zBack, x1, yHigh, zBack, 0.18f, 0.24f, 0.34f);

        // Raised safety guard rails along left and right sloped edges
        for (float sx : {-0.46f, 0.46f}) {
            mb.quad(sx - 0.04f, yLow + 0.06f, zFront,
                    sx + 0.04f, yLow + 0.06f, zFront,
                    sx + 0.04f, yHigh + 0.10f, zBack,
                    sx - 0.04f, yHigh + 0.10f, zBack, 1.0f, 0.72f, 0.10f);
        }
        return mb.upload();
    }

    /**
     * Smooth 3D Torus Ring lying in the XY plane (hole along Z axis)
     * so the Hover-Craft flies straight through aerial Sky-Rings, and can also be
     * rotated 90 deg X to form holographic Hangar turntable & laser target rings!
     */
    GlMesh buildRingTorus(int majorSegs, int minorSegs, float majorR, float minorR) {
        MeshBuilder mb;
        auto torusPt = [&](float u, float v) -> Vec3 {
            float cu = std::cos(u), su = std::sin(u);
            float cv = std::cos(v), sv = std::sin(v);
            float r = majorR + minorR * cv;
            return {r * cu, r * su, minorR * sv};
        };
        for (int i = 0; i < majorSegs; ++i) {
            float u1 = (static_cast<float>(i) / majorSegs) * 2.0f * kPi;
            float u2 = (static_cast<float>(i + 1) / majorSegs) * 2.0f * kPi;
            for (int j = 0; j < minorSegs; ++j) {
                float v1 = (static_cast<float>(j) / minorSegs) * 2.0f * kPi;
                float v2 = (static_cast<float>(j + 1) / minorSegs) * 2.0f * kPi;
                Vec3 p00 = torusPt(u1, v1);
                Vec3 p10 = torusPt(u2, v1);
                Vec3 p11 = torusPt(u2, v2);
                Vec3 p01 = torusPt(u1, v2);
                mb.quad(p00.x, p00.y, p00.z,
                        p10.x, p10.y, p10.z,
                        p11.x, p11.y, p11.z,
                        p01.x, p01.y, p01.z, 1.0f, 1.0f, 1.0f);
            }
        }
        return mb.upload();
    }

    /**
     * Menacing 3D Interceptor / Police Patrol Boss Drone.
     * Armored dark-navy hull, crimson enforcement trim, swept twin rotor pods,
     * front scanner visor, and ventral laser emitter turret.
     */
    GlMesh buildBossDroneMesh() {
        MeshBuilder mb;
        // Core armored fuselage
        mb.box(0.0f, 0.0f, 0.0f, 0.36f, 0.14f, 0.32f, 0.14f, 0.18f, 0.27f);
        // Sloped armored nose facing +Z (toward player)
        mb.tri(0.0f, -0.02f, 0.56f, -0.32f, 0.13f, 0.30f, 0.32f, 0.13f, 0.30f, 0.19f, 0.24f, 0.34f);
        mb.tri(0.0f, -0.02f, 0.56f, 0.32f, -0.12f, 0.30f, -0.32f, -0.12f, 0.30f, 0.11f, 0.14f, 0.21f);
        mb.tri(0.0f, -0.02f, 0.56f, 0.32f, 0.13f, 0.30f, 0.32f, -0.12f, 0.30f, 0.15f, 0.19f, 0.28f);
        mb.tri(0.0f, -0.02f, 0.56f, -0.32f, -0.12f, 0.30f, -0.32f, 0.13f, 0.30f, 0.15f, 0.19f, 0.28f);

        // Enforcement white & crimson top armor plating
        mb.box(0.0f, 0.15f, -0.02f, 0.28f, 0.04f, 0.24f, 0.88f, 0.91f, 0.96f);
        mb.box(0.0f, 0.03f, 0.35f, 0.22f, 0.045f, 0.05f, 0.92f, 0.22f, 0.28f);

        // Swept interceptor wings & twin turbine nacelles
        mb.sweptWing(-1.0f, 0.32f, -0.24f, 0.22f, 0.82f, -0.10f, 0.20f, 0.02f, 0.08f, 0.16f, 0.20f, 0.29f);
        mb.sweptWing(1.0f, 0.32f, -0.24f, 0.22f, 0.82f, -0.10f, 0.20f, 0.02f, 0.08f, 0.16f, 0.20f, 0.29f);
        mb.box(-0.78f, 0.06f, 0.05f, 0.12f, 0.10f, 0.28f, 0.22f, 0.27f, 0.36f);
        mb.box(0.78f, 0.06f, 0.05f, 0.12f, 0.10f, 0.28f, 0.22f, 0.27f, 0.36f);

        // Ventral laser lock turret pod
        mb.box(0.0f, -0.18f, 0.06f, 0.13f, 0.07f, 0.14f, 0.10f, 0.13f, 0.18f);
        return mb.upload();
    }
};

} // namespace cityline
