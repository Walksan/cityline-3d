#pragma once

#include <GLES3/gl3.h>
#include <cstdint>
#include <cstring>
#include <algorithm>

namespace cityline {

/**
 * 100% Original Procedural 16x16 Classic Pixel-Block Texture Generator (Zero Copyright Risk).
 * Generates 12 crisp GL_NEAREST, GL_REPEAT RGBA8 textures directly into VRAM (~12 KB total)
 * for the Block Universe (Voksel Evreni) with zero atlas bleeding and razor-sharp pixel art!
 */
class VoxelTextureSet {
public:
    static constexpr int kCount = 12;
    static constexpr int kSize = 16;

    static constexpr int kCobble      = 0;
    static constexpr int kGrassTop    = 1;
    static constexpr int kGrassSide   = 2;
    static constexpr int kPlanks      = 3;
    static constexpr int kStoneBrick  = 4;
    static constexpr int kBark        = 5;
    static constexpr int kLeaves      = 6;
    static constexpr int kWater       = 7;
    static constexpr int kTnt         = 8;
    static constexpr int kObsidian    = 9;
    static constexpr int kOreStone    = 10;
    static constexpr int kCottageWall = 11;

    GLuint tex[kCount] = {};
    bool ready = false;

    void init() {
        destroy();
        glGenTextures(kCount, tex);
        uint8_t px[kSize * kSize * 4];

        for (int i = 0; i < kCount; ++i) {
            generateTile(i, px);
            glBindTexture(GL_TEXTURE_2D, tex[i]);
            glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, kSize, kSize, 0, GL_RGBA, GL_UNSIGNED_BYTE, px);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        }
        glBindTexture(GL_TEXTURE_2D, 0);
        ready = true;
    }

    void destroy() {
        if (ready || tex[0] != 0) {
            glDeleteTextures(kCount, tex);
            std::memset(tex, 0, sizeof(tex));
        }
        ready = false;
    }

private:
    static inline uint32_t hashPx(int x, int y, int seed) {
        uint32_t h = static_cast<uint32_t>(x * 374761393 + y * 668265263 + seed * 1442695041);
        h = (h ^ (h >> 13)) * 1274126177u;
        return h ^ (h >> 16);
    }

    static inline void putPx(uint8_t* buf, int x, int y, uint8_t r, uint8_t g, uint8_t b, uint8_t a = 255) {
        int off = ((y & 15) * kSize + (x & 15)) * 4;
        buf[off + 0] = r;
        buf[off + 1] = g;
        buf[off + 2] = b;
        buf[off + 3] = a;
    }

    static inline void putHex(uint8_t* buf, int x, int y, uint32_t rgb, int jitter = 0) {
        int r = static_cast<int>((rgb >> 16) & 0xFF) + jitter;
        int g = static_cast<int>((rgb >> 8) & 0xFF) + jitter;
        int b = static_cast<int>(rgb & 0xFF) + jitter;
        putPx(
            buf, x, y,
            static_cast<uint8_t>(std::clamp(r, 0, 255)),
            static_cast<uint8_t>(std::clamp(g, 0, 255)),
            static_cast<uint8_t>(std::clamp(b, 0, 255))
        );
    }

    static void generateTile(int id, uint8_t* buf) {
        for (int y = 0; y < kSize; ++y) {
            for (int x = 0; x < kSize; ++x) {
                uint32_t h = hashPx(x, y, id * 31 + 7);
                int j = static_cast<int>(h % 19) - 9;

                switch (id) {
                    case kCobble: {
                        // Interlocking hand-laid cobblestone pavers with bright bevels & dark crevices
                        int row = y / 4;
                        int shift = (row % 2 == 0) ? 0 : 4;
                        int bx = (x + shift) % 8;
                        int by = y % 4;
                        bool mortar = (by == 0) || (bx == 0) || (by == 3 && (bx == 1 || bx == 7));
                        bool hi = (by == 1 && bx > 0 && bx < 7);
                        uint32_t base = ((hashPx((x + shift) / 8, row, 11) % 3) == 0) ? 0x8A8F96u
                                      : ((hashPx((x + shift) / 8, row, 11) % 3) == 1) ? 0x7A8088u
                                                                                      : 0x959AA2u;
                        if (mortar) putHex(buf, x, y, 0x4E535Au, j / 2);
                        else if (hi) putHex(buf, x, y, base, 14 + j / 2);
                        else putHex(buf, x, y, base, j);
                        break;
                    }
                    case kGrassTop: {
                        // Lush 16x16 pixel meadow turf with varied green blades & sunlight flecks
                        static constexpr uint32_t pal[4] = {0x4FA83Cu, 0x5DBB44u, 0x67C94Du, 0x3F8F30u};
                        uint32_t c = pal[h & 3];
                        if ((h & 31) == 0) c = 0x82DC5Cu; // Tiny sunlit clover/blade tip
                        putHex(buf, x, y, c, j / 2);
                        break;
                    }
                    case kGrassSide: {
                        // Overhanging green grass fringe along top rows over rich pixel soil
                        int fringe = 3 + static_cast<int>(hashPx(x, 0, 99) % 3);
                        if (y < fringe) {
                            putHex(buf, x, y, (y == fringe - 1) ? 0x3E8A2Eu : 0x58B442u, j / 2);
                        } else {
                            uint32_t dirt = ((h % 7) == 0) ? 0x6B4A31u : ((h % 5) == 0 ? 0x9A724Eu : 0x825C3Cu);
                            if ((h % 23) == 0) dirt = 0xA6A096u; // Tiny pebble pixel in dirt
                            putHex(buf, x, y, dirt, j / 2);
                        }
                        break;
                    }
                    case kPlanks: {
                        // Warm honey-oak 4-plank board pattern with seams and horizontal wood grain
                        int plankRow = y / 4;
                        int py = y % 4;
                        int jointX = (plankRow * 5 + 3) & 15;
                        bool seam = (py == 0) || (x == jointX);
                        bool hi = (py == 1 && x != jointX);
                        uint32_t grain = ((hashPx(x / 2, y, 41) & 3) == 0) ? 0xB3834Cu : 0xC6955Au;
                        if (seam) putHex(buf, x, y, 0x6E4C28u, j / 3);
                        else if (hi) putHex(buf, x, y, 0xD8AA6Du, j / 3);
                        else putHex(buf, x, y, grain, j / 2);
                        break;
                    }
                    case kStoneBrick: {
                        // Clean ashlar stone bricks with bevel highlights & crisp dark mortar
                        int row = y / 8;
                        int sx = (x + row * 8) & 15;
                        int sy = y & 7;
                        bool mortar = (sy == 0) || (sx == 0);
                        bool bevelHi = (sy == 1 && sx > 0) || (sx == 1 && sy > 0);
                        bool bevelLo = (sy == 7) || (sx == 15);
                        if (mortar) putHex(buf, x, y, 0x4C525Au, j / 3);
                        else if (bevelHi) putHex(buf, x, y, 0xA6ADB6u, j / 3);
                        else if (bevelLo) putHex(buf, x, y, 0x6C737Cu, j / 3);
                        else putHex(buf, x, y, 0x89909Au, j / 2);
                        break;
                    }
                    case kBark: {
                        // Vertical rugged oak bark ridges
                        int ridge = (x + static_cast<int>(hashPx(x, y / 3, 55) & 1)) % 4;
                        uint32_t col = (ridge == 0) ? 0x4B3421u
                                     : (ridge == 1) ? 0x64472Eu
                                     : (ridge == 2) ? 0x765539u
                                                    : 0x573C26u;
                        putHex(buf, x, y, col, j / 2);
                        break;
                    }
                    case kLeaves: {
                        // Dappled blocky pixel leaf clusters
                        static constexpr uint32_t lpal[4] = {0x2B6F29u, 0x3A8E34u, 0x4DA63Eu, 0x1E5420u};
                        int cluster = ((x / 2 + y / 2) + static_cast<int>(h & 3)) & 3;
                        putHex(buf, x, y, lpal[cluster], j / 2);
                        break;
                    }
                    case kWater: {
                        // Crisp classic pixel water with stepped cyan-white wave bars
                        int wave = (x + (y / 2) * 3) & 15;
                        bool foamBar = ((y % 4 == 1) && (wave >= 2 && wave <= 6)) ||
                                       ((y % 8 == 5) && (wave >= 9 && wave <= 12));
                        bool deep = ((x + y) % 5 == 0);
                        if (foamBar) putHex(buf, x, y, 0x7BE0FFu, j / 3);
                        else if (deep) putHex(buf, x, y, 0x1F6EC9u, j / 3);
                        else putHex(buf, x, y, 0x2F88E8u, j / 3);
                        break;
                    }
                    case kTnt: {
                        // Original explosive crate: crimson timber bands + crisp white middle warning band
                        if (y >= 5 && y <= 10) {
                            // Crisp white center band with bold dark pixel blast chevron stripes
                            bool border = (y == 5 || y == 10);
                            bool mark = (y >= 6 && y <= 9) && (((x == 3 || x == 4 || x == 11 || x == 12) && y != 8) ||
                                        ((x == 7 || x == 8) && (y == 6 || y == 7 || y == 9)));
                            if (border) putHex(buf, x, y, 0xD8D2C5u, j / 4);
                            else if (mark) putHex(buf, x, y, 0x23262Eu, 0);
                            else putHex(buf, x, y, 0xF8F5EEu, j / 4);
                        } else {
                            bool plank = (x % 4 == 0);
                            bool cap = (y == 0 || y == 15);
                            if (cap) putHex(buf, x, y, 0x8F1D1Du, j / 3);
                            else if (plank) putHex(buf, x, y, 0xB52626u, j / 3);
                            else putHex(buf, x, y, 0xDF3830u, j / 2);
                        }
                        break;
                    }
                    case kObsidian: {
                        // Deep volcanic purple-black stone with shimmering violet portal flecks
                        uint32_t col = 0x181024u;
                        if ((h % 13) == 0) col = 0x4E247Cu;
                        else if ((h % 7) == 0) col = 0x2A1A42u;
                        else if ((h % 29) == 0) col = 0x7C3AEDu;
                        if (x == 0 || y == 0) col = 0x241736u;
                        putHex(buf, x, y, col, j / 3);
                        break;
                    }
                    case kOreStone: {
                        // Rough stone studded with glowing emerald-cyan voxel ore crystals
                        bool gem = ((x >= 3 && x <= 5 && y >= 4 && y <= 6 && (x + y) != 11) ||
                                    (x >= 10 && x <= 12 && y >= 10 && y <= 12 && (x + y) != 24) ||
                                    (x == 11 && y == 4) || (x == 12 && y == 5));
                        if (gem) {
                            putHex(buf, x, y, ((x + y) % 2 == 0) ? 0x22E58Au : 0x52FFC2u, j / 4);
                        } else {
                            uint32_t st = ((h % 4) == 0) ? 0x6E747Cu : 0x828890u;
                            putHex(buf, x, y, st, j / 2);
                        }
                        break;
                    }
                    default: { // kCottageWall
                        // Timber-framed voxel house wall with warm cream plaster & framed pixel glass window!
                        bool frame = (x <= 1 || x >= 14 || y <= 1 || y >= 14);
                        bool winBorder = (x >= 4 && x <= 11 && y >= 4 && y <= 11) &&
                                         (x == 4 || x == 11 || y == 4 || y == 11 || x == 8 || y == 8);
                        bool winGlass = (x >= 5 && x <= 10 && y >= 5 && y <= 10) && !winBorder;
                        if (frame) {
                            putHex(buf, x, y, (x == 1 || y == 1) ? 0x7D5734u : 0x5C3E22u, j / 3);
                        } else if (winBorder) {
                            putHex(buf, x, y, 0x6E4C2Bu, j / 4);
                        } else if (winGlass) {
                            bool glint = (x == 5 && y == 5) || (x == 6 && y == 5) || (x == 9 && y == 9);
                            putHex(buf, x, y, glint ? 0xE6FBFFu : 0x6EC8E8u, j / 4);
                        } else {
                            putHex(buf, x, y, 0xEAE0CCu, j / 3);
                        }
                        break;
                    }
                }
            }
        }
    }
};

} // namespace cityline
