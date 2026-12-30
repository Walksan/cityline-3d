#pragma once

#include <cmath>
#include <cstring>

namespace cityline {

constexpr float kPi = 3.14159265358979323846f;
constexpr float kDegToRad = kPi / 180.0f;

struct Vec3 {
    float x = 0.0f;
    float y = 0.0f;
    float z = 0.0f;

    Vec3 operator+(const Vec3& o) const { return {x + o.x, y + o.y, z + o.z}; }
    Vec3 operator-(const Vec3& o) const { return {x - o.x, y - o.y, z - o.z}; }
    Vec3 operator*(float s) const { return {x * s, y * s, z * s}; }
};

inline Vec3 cross(const Vec3& a, const Vec3& b) {
    return {
        a.y * b.z - a.z * b.y,
        a.z * b.x - a.x * b.z,
        a.x * b.y - a.y * b.x
    };
}

inline float dot(const Vec3& a, const Vec3& b) {
    return a.x * b.x + a.y * b.y + a.z * b.z;
}

inline Vec3 normalize(const Vec3& v) {
    float len = std::sqrt(v.x * v.x + v.y * v.y + v.z * v.z);
    if (len < 1e-6f) return {0.0f, 1.0f, 0.0f};
    float inv = 1.0f / len;
    return {v.x * inv, v.y * inv, v.z * inv};
}

struct Mat4 {
    float m[16];

    static Mat4 identity() {
        Mat4 r{};
        std::memset(r.m, 0, sizeof(r.m));
        r.m[0] = r.m[5] = r.m[10] = r.m[15] = 1.0f;
        return r;
    }

    static Mat4 perspective(float fovDeg, float aspect, float zNear, float zFar) {
        Mat4 r{};
        std::memset(r.m, 0, sizeof(r.m));
        float f = 1.0f / std::tan(fovDeg * 0.5f * kDegToRad);
        r.m[0] = f / aspect;
        r.m[5] = f;
        r.m[10] = (zFar + zNear) / (zNear - zFar);
        r.m[11] = -1.0f;
        r.m[14] = (2.0f * zFar * zNear) / (zNear - zFar);
        return r;
    }

    static Mat4 lookAt(const Vec3& eye, const Vec3& center, const Vec3& up) {
        Vec3 f = normalize(center - eye);
        Vec3 s = normalize(cross(f, up));
        Vec3 u = cross(s, f);
        Mat4 r = identity();
        r.m[0] = s.x;  r.m[4] = s.y;  r.m[8]  = s.z;  r.m[12] = -dot(s, eye);
        r.m[1] = u.x;  r.m[5] = u.y;  r.m[9]  = u.z;  r.m[13] = -dot(u, eye);
        r.m[2] = -f.x; r.m[6] = -f.y; r.m[10] = -f.z; r.m[14] = dot(f, eye);
        return r;
    }

    static Mat4 translate(float x, float y, float z) {
        Mat4 r = identity();
        r.m[12] = x;
        r.m[13] = y;
        r.m[14] = z;
        return r;
    }

    static Mat4 scale(float x, float y, float z) {
        Mat4 r{};
        std::memset(r.m, 0, sizeof(r.m));
        r.m[0] = x;
        r.m[5] = y;
        r.m[10] = z;
        r.m[15] = 1.0f;
        return r;
    }

    static Mat4 rotateX(float deg) {
        float rad = deg * kDegToRad;
        float c = std::cos(rad), s = std::sin(rad);
        Mat4 r = identity();
        r.m[5] = c;  r.m[9]  = -s;
        r.m[6] = s;  r.m[10] = c;
        return r;
    }

    static Mat4 rotateY(float deg) {
        float rad = deg * kDegToRad;
        float c = std::cos(rad), s = std::sin(rad);
        Mat4 r = identity();
        r.m[0] = c;  r.m[8]  = s;
        r.m[2] = -s; r.m[10] = c;
        return r;
    }

    static Mat4 rotateZ(float deg) {
        float rad = deg * kDegToRad;
        float c = std::cos(rad), s = std::sin(rad);
        Mat4 r = identity();
        r.m[0] = c; r.m[4] = -s;
        r.m[1] = s; r.m[5] = c;
        return r;
    }
};

inline Mat4 mul(const Mat4& a, const Mat4& b) {
    Mat4 r{};
    for (int col = 0; col < 4; ++col) {
        for (int row = 0; row < 4; ++row) {
            r.m[col * 4 + row] =
                a.m[0 * 4 + row] * b.m[col * 4 + 0] +
                a.m[1 * 4 + row] * b.m[col * 4 + 1] +
                a.m[2 * 4 + row] * b.m[col * 4 + 2] +
                a.m[3 * 4 + row] * b.m[col * 4 + 3];
        }
    }
    return r;
}

inline Mat4 trsBox(float cx, float baseY, float cz, float sx, float sy, float sz) {
    Mat4 r{};
    std::memset(r.m, 0, sizeof(r.m));
    r.m[0] = sx;
    r.m[5] = sy;
    r.m[10] = sz;
    r.m[12] = cx;
    r.m[13] = baseY;
    r.m[14] = cz;
    r.m[15] = 1.0f;
    return r;
}

inline void argbToRgba(int argb, float& r, float& g, float& b, float& a) {
    a = static_cast<float>((argb >> 24) & 0xFF) / 255.0f;
    r = static_cast<float>((argb >> 16) & 0xFF) / 255.0f;
    g = static_cast<float>((argb >> 8) & 0xFF) / 255.0f;
    b = static_cast<float>(argb & 0xFF) / 255.0f;
}

inline void argbToRgb(int argb, float& r, float& g, float& b) {
    r = static_cast<float>((argb >> 16) & 0xFF) / 255.0f;
    g = static_cast<float>((argb >> 8) & 0xFF) / 255.0f;
    b = static_cast<float>(argb & 0xFF) / 255.0f;
}

} // namespace cityline
