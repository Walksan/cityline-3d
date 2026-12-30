#pragma once

#include <GLES3/gl3.h>
#include <vector>
#include <cmath>
#include "math3d.hpp"

namespace cityline {

struct GlMesh {
    GLuint vbo = 0;
    GLsizei vertexCount = 0;

    void draw() const {
        if (vbo == 0 || vertexCount == 0) return;
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        constexpr GLsizei stride = 9 * sizeof(float);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, stride, reinterpret_cast<const void*>(0));
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 3, GL_FLOAT, GL_FALSE, stride, reinterpret_cast<const void*>(3 * sizeof(float)));
        glEnableVertexAttribArray(2);
        glVertexAttribPointer(2, 3, GL_FLOAT, GL_FALSE, stride, reinterpret_cast<const void*>(6 * sizeof(float)));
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

    MeshBuilder() { data.reserve(2048); }

    void tri(
        float x1, float y1, float z1,
        float x2, float y2, float z2,
        float x3, float y3, float z3,
        float r = 1.0f, float g = 1.0f, float b = 1.0f
    ) {
        Vec3 u{x2 - x1, y2 - y1, z2 - z1};
        Vec3 v{x3 - x1, y3 - y1, z3 - z1};
        Vec3 n = normalize(cross(u, v));
        push(x1, y1, z1, n, r, g, b);
        push(x2, y2, z2, n, r, g, b);
        push(x3, y3, z3, n, r, g, b);
    }

    void quad(
        float x1, float y1, float z1,
        float x2, float y2, float z2,
        float x3, float y3, float z3,
        float x4, float y4, float z4,
        float r = 1.0f, float g = 1.0f, float b = 1.0f
    ) {
        tri(x1, y1, z1, x2, y2, z2, x3, y3, z3, r, g, b);
        tri(x1, y1, z1, x3, y3, z3, x4, y4, z4, r, g, b);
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
        m.vertexCount = static_cast<GLsizei>(data.size() / 9);
        return m;
    }

private:
    void push(float x, float y, float z, const Vec3& n, float r, float g, float b) {
        data.push_back(x); data.push_back(y); data.push_back(z);
        data.push_back(n.x); data.push_back(n.y); data.push_back(n.z);
        data.push_back(r); data.push_back(g); data.push_back(b);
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
    GlMesh cityVehicle;
    GlMesh hoverCrafts[4];
    GLuint quadVbo = 0;

    void init() {
        unitBox = buildUnitBox();
        pyramid = buildPyramid();
        cylinder = buildCylinder(16);
        coinDisc = buildCoin(16);
        octaSphere = buildIcosphereSub1();
        roadPlane = buildRoadPlane();
        cityVehicle = buildCityVehicle();
        // 4 distinct aerospace Hover-Craft chassis!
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
        cityVehicle.destroy();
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

    // Smooth subdivided 32-face geodesic sphere (for shields, canopies, trees, beacons!)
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
        for (auto& f : faces) {
            emitSub(base[f[0]], base[f[1]], base[f[2]]);
        }
        return mb.upload();
    }

    GlMesh buildRoadPlane() {
        MeshBuilder mb;
        mb.quad(-9.5f, 0.0f, 4.5f, 9.5f, 0.0f, 4.5f, 9.5f, 0.0f, -115.0f, -9.5f, 0.0f, -115.0f);
        return mb.upload();
    }

    // Detailed unit-scaled 3D City Vehicle (tires, lower chassis, beveled hood, sloped windshield!)
    GlMesh buildCityVehicle() {
        MeshBuilder mb;
        // Dark under-chassis & 4 tires (unit coords: x in [-0.5,0.5], y in [0,1], z in [-0.5,0.5])
        mb.box(0.0f, 0.14f, 0.0f, 0.48f, 0.10f, 0.48f, 0.22f, 0.25f, 0.30f);
        mb.box(-0.44f, 0.12f, 0.30f, 0.08f, 0.12f, 0.13f, 0.12f, 0.13f, 0.16f);
        mb.box(0.44f, 0.12f, 0.30f, 0.08f, 0.12f, 0.13f, 0.12f, 0.13f, 0.16f);
        mb.box(-0.44f, 0.12f, -0.30f, 0.08f, 0.12f, 0.13f, 0.12f, 0.13f, 0.16f);
        mb.box(0.44f, 0.12f, -0.30f, 0.08f, 0.12f, 0.13f, 0.12f, 0.13f, 0.16f);

        // Main painted body (white tint multiplied by vehicle color uniform!)
        mb.box(0.0f, 0.40f, 0.0f, 0.50f, 0.22f, 0.50f, 1.0f, 1.0f, 1.0f);

        // Tinted cabin with sloped front windshield (+Z faces player)
        float cx = 0.42f, yB = 0.62f, yT = 0.94f;
        float zFBot = 0.34f, zFTop = 0.20f, zR = -0.38f;
        // Sloped front windshield
        mb.quad(-cx, yB, zFBot, cx, yB, zFBot, cx, yT, zFTop, -cx, yT, zFTop, 0.16f, 0.28f, 0.42f);
        // Side windows
        mb.quad(cx, yB, zFBot, cx, yB, zR, cx, yT, zR, cx, yT, zFTop, 0.14f, 0.24f, 0.36f);
        mb.quad(-cx, yB, zR, -cx, yB, zFBot, -cx, yT, zFTop, -cx, yT, zR, 0.14f, 0.24f, 0.36f);
        // Rear glass
        mb.quad(cx, yB, zR, -cx, yB, zR, -cx, yT, zR, cx, yT, zR, 0.14f, 0.24f, 0.36f);
        // Painted roof
        mb.box(0.0f, 0.96f, (zFTop + zR) * 0.5f, cx * 0.98f, 0.04f, (zFTop - zR) * 0.5f, 1.0f, 1.0f, 1.0f);

        return mb.upload();
    }

    // Ultra-detailed multi-facet 3D aerospace Hover-Craft (nose points toward -Z!)
    GlMesh buildHoverCraft(int style, int hullHex, int wingHex, int canopyHex, int thrusterHex) {
        MeshBuilder mb;
        float hr, hg, hb, wr, wg, wb, cr, cg, cb, tr, tg, tb;
        argbToRgb(hullHex, hr, hg, hb);
        argbToRgb(wingHex, wr, wg, wb);
        argbToRgb(canopyHex, cr, cg, cb);
        argbToRgb(thrusterHex, tr, tg, tb);

        // 1. Sculpted aerodynamic forward needle nose cone (-0.64 to -0.06)
        float noseZ = -0.64f, midZ = -0.06f, tailZ = 0.44f;
        float bodyW = 0.145f, topY = 0.245f, botY = 0.075f, noseY = 0.135f;

        mb.tri(0, noseY, noseZ, -bodyW, topY, midZ, bodyW, topY, midZ, hr, hg, hb);
        mb.tri(0, noseY, noseZ, bodyW, topY, midZ, bodyW, botY, midZ, hr * 0.92f, hg * 0.92f, hb * 0.92f);
        mb.tri(0, noseY, noseZ, -bodyW, botY, midZ, -bodyW, topY, midZ, hr * 0.92f, hg * 0.92f, hb * 0.92f);
        mb.tri(0, noseY, noseZ, bodyW, botY, midZ, -bodyW, botY, midZ, hr * 0.68f, hg * 0.68f, hb * 0.68f);

        // Forward splitter chin accent
        mb.box(0.0f, botY + 0.015f, -0.26f, 0.16f, 0.018f, 0.18f, wr, wg, wb);

        // 2. Central armored fuselage + side air intake nacelles
        mb.box(0.0f, (topY + botY) * 0.5f, (midZ + tailZ) * 0.5f, bodyW, (topY - botY) * 0.5f, (tailZ - midZ) * 0.5f, hr, hg, hb);
        mb.box(-0.175f, 0.15f, 0.14f, 0.045f, 0.055f, 0.26f, hr * 0.85f, hg * 0.85f, hb * 0.85f);
        mb.box(0.175f, 0.15f, 0.14f, 0.045f, 0.055f, 0.26f, hr * 0.85f, hg * 0.85f, hb * 0.85f);

        // 3. Sculpted multi-facet tinted cockpit glass canopy
        mb.tri(0, topY + 0.01f, -0.38f, -0.095f, topY + 0.125f, 0.04f, 0.095f, topY + 0.125f, 0.04f, cr, cg, cb);
        mb.tri(0, topY + 0.01f, -0.38f, -0.105f, topY, 0.04f, -0.095f, topY + 0.125f, 0.04f, cr * 0.82f, cg * 0.82f, cb * 0.82f);
        mb.tri(0, topY + 0.01f, -0.38f, 0.095f, topY + 0.125f, 0.04f, 0.105f, topY, 0.04f, cr * 0.82f, cg * 0.82f, cb * 0.82f);
        mb.quad(-0.095f, topY + 0.125f, 0.04f, 0.095f, topY + 0.125f, 0.04f, 0.072f, topY, 0.36f, -0.072f, topY, 0.36f, cr * 0.9f, cg * 0.9f, cb * 0.9f);

        // 4. Chassis-specific signature aerodynamic wings & fins!
        if (style == 0) {
            // VORTEX: Sleek swept-back aero coupe + central dorsal spine fin + glowing wingtip strips
            mb.sweptWing(-1.0f, 0.14f, -0.14f, 0.38f, 0.46f, 0.16f, 0.42f, 0.14f, 0.05f, wr, wg, wb);
            mb.sweptWing(1.0f, 0.14f, -0.14f, 0.38f, 0.46f, 0.16f, 0.42f, 0.14f, 0.05f, wr, wg, wb);
            mb.box(0.0f, topY + 0.09f, 0.30f, 0.018f, 0.095f, 0.13f, wr, wg, wb);
            mb.box(-0.46f, 0.14f, 0.29f, 0.016f, 0.024f, 0.13f, tr, tg, tb);
            mb.box(0.46f, 0.14f, 0.29f, 0.016f, 0.024f, 0.13f, tr, tg, tb);
        } else if (style == 1) {
            // VALKYRIE: Forward-swept interceptor wings + twin angled vertical winglets
            mb.sweptWing(-1.0f, 0.14f, 0.02f, 0.40f, 0.49f, -0.26f, 0.12f, 0.15f, 0.05f, wr, wg, wb);
            mb.sweptWing(1.0f, 0.14f, 0.02f, 0.40f, 0.49f, -0.26f, 0.12f, 0.15f, 0.05f, wr, wg, wb);
            mb.box(-0.48f, 0.23f, -0.06f, 0.02f, 0.09f, 0.17f, hr, hg, hb);
            mb.box(0.48f, 0.23f, -0.06f, 0.02f, 0.09f, 0.17f, hr, hg, hb);
            mb.box(-0.48f, 0.31f, -0.06f, 0.022f, 0.018f, 0.15f, tr, tg, tb);
            mb.box(0.48f, 0.31f, -0.06f, 0.022f, 0.018f, 0.15f, tr, tg, tb);
        } else if (style == 2) {
            // PHANTOM: Wide razor stealth delta glider + twin canted tail fins + plasma trim
            mb.sweptWing(-1.0f, 0.12f, -0.46f, 0.44f, 0.52f, 0.22f, 0.46f, 0.13f, 0.044f, wr, wg, wb);
            mb.sweptWing(1.0f, 0.12f, -0.46f, 0.44f, 0.52f, 0.22f, 0.46f, 0.13f, 0.044f, wr, wg, wb);
            mb.box(-0.20f, topY + 0.06f, 0.30f, 0.018f, 0.085f, 0.14f, hr, hg, hb);
            mb.box(0.20f, topY + 0.06f, 0.30f, 0.018f, 0.085f, 0.14f, hr, hg, hb);
            mb.box(0.0f, topY + 0.01f, 0.39f, 0.22f, 0.016f, 0.02f, tr, tg, tb);
        } else {
            // SOLARIS: Twin-boom hyper-racer with arched rear spoiler wing & triple exhausts
            mb.sweptWing(-1.0f, 0.14f, -0.22f, 0.40f, 0.46f, -0.08f, 0.42f, 0.14f, 0.05f, wr, wg, wb);
            mb.sweptWing(1.0f, 0.14f, -0.22f, 0.40f, 0.46f, -0.08f, 0.42f, 0.14f, 0.05f, wr, wg, wb);
            mb.box(-0.36f, 0.20f, 0.14f, 0.048f, 0.085f, 0.30f, hr, hg, hb);
            mb.box(0.36f, 0.20f, 0.14f, 0.048f, 0.085f, 0.30f, hr, hg, hb);
            mb.box(0.0f, 0.32f, 0.38f, 0.38f, 0.024f, 0.065f, wr, wg, wb);
        }

        // 5. Dual Rear Ion-Thruster Nozzles
        mb.box(-0.09f, 0.155f, tailZ + 0.03f, 0.046f, 0.046f, 0.05f, tr, tg, tb);
        mb.box(0.09f, 0.155f, tailZ + 0.03f, 0.046f, 0.046f, 0.05f, tr, tg, tb);

        return mb.upload();
    }
};

} // namespace cityline
