package com.retrotech.client.phone;

import java.util.ArrayList;
import java.util.List;

/**
 * 3D-комната Рыжика из пиксельных коробок (атлас textures/phone/cat/room.png, tools/cat/gen_room.py): пол из досок,
 * обои с плинтусом, окно с небом и шторами, полка с книгами, цветок, торшер, картина, подушка и круглый коврик.
 * Собирается один раз; большие плоскости поделены на клетки, чтобы текстура не «плыла» при перспективе.
 * Ночью всё темнеет и синеет, светятся только небо в окне и абажур.
 */
final class CatRoom {
    /** На вершину: x, y, z, u, v, nx, ny, nz, r, g, b, светится (1/0), часть неба (1 — верх, 2 — низ, 3 — светило). */
    static final int STRIDE = 13;
    final float[] verts;
    final int count;

    private static final float A = 1 / 128F;
    // плитки атласа (x, y, w, h в пикселях)
    private static final int[] WALL = {0, 0, 32, 32}, FLOOR = {32, 0, 32, 32}, BASE = {64, 0, 32, 8}, WOOD = {64, 8, 16, 16},
            DARK = {80, 8, 16, 16}, BOOKS = {96, 0, 32, 32}, RUG = {0, 32, 32, 32}, CUSHION = {32, 32, 16, 16},
            LEAF = {48, 32, 16, 16}, POT = {64, 32, 16, 16}, PICTURE = {80, 32, 16, 16}, CURTAIN = {96, 32, 16, 16},
            SHADE = {112, 32, 16, 16}, WHITE = {124, 124, 4, 4};

    static final float X0 = -1.5F, X1 = 1.5F, Y0 = -1.7F, Y1 = 1.3F, HGT = 2.2F;
    /** Где стоит кот (ближе к камере, чтобы был крупным). */
    static final float CAT_X = 0.02F, CAT_Y = -0.55F;

    private final List<float[]> out = new ArrayList<>();

    private static CatRoom instance;

    static CatRoom get() {
        if (instance == null) instance = new CatRoom();
        return instance;
    }

    private CatRoom() {
        // пол: клетки 0.5 x 0.5, каждая — целая плитка досок
        for (float x = X0; x < X1 - 1e-4; x += 0.5F)
            for (float y = Y0; y < Y1 - 1e-4; y += 0.5F)
                quad(new float[] {x, y, 0}, new float[] {x + 0.5F, y, 0}, new float[] {x + 0.5F, Math.min(Y1, y + 0.5F), 0}, new float[] {x, Math.min(Y1, y + 0.5F), 0},
                        0, 0, 1, FLOOR, 1, 1, 1, 0, 0);
        // задняя и левая стены: клетки 0.5 x 0.55 обоев
        for (float x = X0; x < X1 - 1e-4; x += 0.5F)
            for (float z = 0; z < HGT - 1e-4; z += 0.55F)
                quad(new float[] {x, Y1, z}, new float[] {x + 0.5F, Y1, z}, new float[] {x + 0.5F, Y1, z + 0.55F}, new float[] {x, Y1, z + 0.55F},
                        0, -1, 0, WALL, 1, 1, 1, 0, 0);
        for (float y = Y0; y < Y1 - 1e-4; y += 0.5F)
            for (float z = 0; z < HGT - 1e-4; z += 0.55F) {
                float y2 = Math.min(Y1, y + 0.5F);
                quad(new float[] {X0, y2, z}, new float[] {X0, y, z}, new float[] {X0, y, z + 0.55F}, new float[] {X0, y2, z + 0.55F},
                        1, 0, 0, WALL, 0.94F, 0.94F, 0.94F, 0, 0);
            }
        // плинтусы
        box(X0, Y1 - 0.03F, 0, X1, Y1, 0.1F, BASE, 1, 1, 1, 0);
        box(X0, Y0, 0, X0 + 0.03F, Y1, 0.1F, BASE, 1, 1, 1, 0);
        // окно: небо (окрашивается по времени суток), солнце/луна, рама с крестом, подоконник
        float wx0 = 0.12F, wx1 = 0.86F, wz0 = 0.88F, wz1 = 1.62F, wy = Y1 - 0.004F;
        quadSky(wx0, wx1, wz0, wz1, wy);
        float sy = wy - 0.002F;
        quad(new float[] {wx0 + 0.1F, sy, wz1 - 0.22F}, new float[] {wx0 + 0.2F, sy, wz1 - 0.22F}, new float[] {wx0 + 0.2F, sy, wz1 - 0.12F},
                new float[] {wx0 + 0.1F, sy, wz1 - 0.12F}, 0, -1, 0, WHITE, 1, 1, 1, 1, 3);
        float fd = 0.07F, ft = 0.05F;
        box(wx0 - ft, Y1 - fd, wz0 - ft, wx1 + ft, Y1, wz0, WHITE, 0.98F, 0.96F, 0.94F, 0);
        box(wx0 - ft, Y1 - fd, wz1, wx1 + ft, Y1, wz1 + ft, WHITE, 0.98F, 0.96F, 0.94F, 0);
        box(wx0 - ft, Y1 - fd, wz0, wx0, Y1, wz1, WHITE, 0.98F, 0.96F, 0.94F, 0);
        box(wx1, Y1 - fd, wz0, wx1 + ft, Y1, wz1, WHITE, 0.98F, 0.96F, 0.94F, 0);
        float mx = (wx0 + wx1) / 2, mz = (wz0 + wz1) / 2;
        box(mx - 0.015F, Y1 - fd + 0.02F, wz0, mx + 0.015F, Y1, wz1, WHITE, 0.98F, 0.96F, 0.94F, 0);
        box(wx0, Y1 - fd + 0.02F, mz - 0.015F, wx1, Y1, mz + 0.015F, WHITE, 0.98F, 0.96F, 0.94F, 0);
        box(wx0 - 0.1F, Y1 - 0.16F, wz0 - 0.09F, wx1 + 0.1F, Y1, wz0 - ft, WHITE, 1, 0.97F, 0.93F, 0);
        // шторы и карниз
        box(wx0 - 0.24F, Y1 - 0.1F, 0.72F, wx0 - 0.06F, Y1 - 0.05F, 1.82F, CURTAIN, 1, 1, 1, 0);
        box(wx1 + 0.06F, Y1 - 0.1F, 0.72F, wx1 + 0.24F, Y1 - 0.05F, 1.82F, CURTAIN, 1, 1, 1, 0);
        box(wx0 - 0.3F, Y1 - 0.08F, 1.84F, wx1 + 0.3F, Y1 - 0.05F, 1.87F, DARK, 1, 1, 1, 0);
        // книжная полка у стены слева
        boxFront(-1.38F, 1.02F, 0, -0.76F, Y1 - 0.02F, 1.3F, WOOD, BOOKS);
        box(-1.3F, 1.04F, 1.3F, -1.2F, 1.12F, 1.42F, POT, 1, 1, 1, 0);                  // кашпо на полке
        box(-1.33F, 1.01F, 1.42F, -1.17F, 1.15F, 1.53F, LEAF, 1, 1, 1, 0);
        // картина на левой стене
        quad(new float[] {X0 + 0.012F, 0.55F, 1.05F}, new float[] {X0 + 0.012F, 0.1F, 1.05F}, new float[] {X0 + 0.012F, 0.1F, 1.45F},
                new float[] {X0 + 0.012F, 0.55F, 1.45F}, 1, 0, 0, PICTURE, 1, 1, 1, 0, 0);
        // торшер
        box(-1.14F, -0.06F, 0, -0.96F, 0.12F, 0.03F, DARK, 1, 1, 1, 0);
        box(-1.07F, 0.01F, 0.03F, -1.03F, 0.05F, 1.0F, DARK, 1, 1, 1, 0);
        box(-1.22F, -0.14F, 0.95F, -0.88F, 0.2F, 1.22F, SHADE, 1, 1, 1, 2);
        // цветок в горшке справа
        box(0.92F, 0.42F, 0, 1.16F, 0.66F, 0.24F, POT, 1, 1, 1, 0);
        box(0.9F, 0.4F, 0.22F, 1.18F, 0.68F, 0.25F, POT, 0.85F, 0.85F, 0.85F, 0);
        box(0.86F, 0.38F, 0.25F, 1.22F, 0.72F, 0.5F, LEAF, 1, 1, 1, 0);
        box(0.94F, 0.46F, 0.5F, 1.14F, 0.64F, 0.66F, LEAF, 0.92F, 1, 0.92F, 0);
        // подушка-лежанка
        box(-0.82F, 0.35F, 0, -0.38F, 0.79F, 0.1F, CUSHION, 1, 1, 1, 0);
        // круглый коврик под котом
        float r = 0.5F, z = 0.004F, cx = CAT_X, cy = CAT_Y;
        quad(new float[] {cx - r, cy - r, z}, new float[] {cx + r, cy - r, z}, new float[] {cx + r, cy + r, z}, new float[] {cx - r, cy + r, z}, 0, 0, 1, RUG, 1, 1, 1, 0, 0);
        verts = new float[out.size() * STRIDE];
        for (int i = 0; i < out.size(); i++) System.arraycopy(out.get(i), 0, verts, i * STRIDE, STRIDE);
        count = out.size();
    }

    // ------------------------------------------------------------------ сборка
    private void vertex(float[] p, float u, float v, float nx, float ny, float nz, float r, float g, float b, float emissive, float sky) {
        out.add(new float[] {p[0], p[1], p[2], u, v, nx, ny, nz, r, g, b, emissive, sky});
    }

    /** Четырёхугольник a-b-c-d (против часовой со стороны нормали) с плиткой tile; два треугольника. */
    private void quad(float[] a, float[] b, float[] c, float[] d, float nx, float ny, float nz, int[] tile, float r, float g, float bl, float emissive, int sky) {
        float u0 = tile[0] * A, v0 = tile[1] * A, u1 = (tile[0] + tile[2]) * A, v1 = (tile[1] + tile[3]) * A;
        float s0 = sky == 1 || sky == 2 ? 2 : sky, s1 = sky == 1 || sky == 2 ? 1 : sky;
        vertex(a, u0, v1, nx, ny, nz, r, g, bl, emissive, s0);
        vertex(b, u1, v1, nx, ny, nz, r, g, bl, emissive, s0);
        vertex(c, u1, v0, nx, ny, nz, r, g, bl, emissive, s1);
        vertex(a, u0, v1, nx, ny, nz, r, g, bl, emissive, s0);
        vertex(c, u1, v0, nx, ny, nz, r, g, bl, emissive, s1);
        vertex(d, u0, v0, nx, ny, nz, r, g, bl, emissive, s1);
    }

    private void quadSky(float x0, float x1, float z0, float z1, float y) {
        quad(new float[] {x0, y, z0}, new float[] {x1, y, z0}, new float[] {x1, y, z1}, new float[] {x0, y, z1}, 0, -1, 0, WHITE, 1, 1, 1, 1, 1);
    }

    /** Коробка: все шесть сторон одной плиткой. emissive: 0 нет, 2 — светится только ночью (абажур). */
    private void box(float x0, float y0, float z0, float x1, float y1, float z1, int[] tile, float r, float g, float b, float emissive) {
        boxFront(x0, y0, z0, x1, y1, z1, tile, tile, r, g, b, emissive);
    }

    private void boxFront(float x0, float y0, float z0, float x1, float y1, float z1, int[] tile, int[] front) {
        boxFront(x0, y0, z0, x1, y1, z1, tile, front, 1, 1, 1, 0);
    }

    private void boxFront(float x0, float y0, float z0, float x1, float y1, float z1, int[] tile, int[] front, float r, float g, float b, float e) {
        float[] p000 = {x0, y0, z0}, p100 = {x1, y0, z0}, p110 = {x1, y1, z0}, p010 = {x0, y1, z0};
        float[] p001 = {x0, y0, z1}, p101 = {x1, y0, z1}, p111 = {x1, y1, z1}, p011 = {x0, y1, z1};
        quad(p000, p100, p101, p001, 0, -1, 0, front, r, g, b, e, 0);                 // к зрителю (−y)
        quad(p110, p010, p011, p111, 0, 1, 0, tile, r, g, b, e, 0);
        quad(p100, p110, p111, p101, 1, 0, 0, tile, r * 0.9F, g * 0.9F, b * 0.9F, e, 0);
        quad(p010, p000, p001, p011, -1, 0, 0, tile, r * 0.9F, g * 0.9F, b * 0.9F, e, 0);
        quad(p001, p101, p111, p011, 0, 0, 1, tile, r, g, b, e, 0);
        quad(p010, p110, p100, p000, 0, 0, -1, tile, r * 0.7F, g * 0.7F, b * 0.7F, e, 0);
    }

    // ------------------------------------------------------------------ цвета по времени суток
    /** Цвет вершины с учётом ночи: обычные темнеют и синеют, светящиеся — как есть; небо — по времени. */
    static int color(float[] v, int i, boolean night) {
        float r = v[i + 8], g = v[i + 9], b = v[i + 10];
        float e = v[i + 11];
        int sky = (int) v[i + 12];
        if (sky == 1 || sky == 2) {                                       // верх/низ неба
            int c = night ? (sky == 1 ? 0x101436 : 0x2A3170) : (sky == 1 ? 0x6EC1FF : 0xC4E8FF);
            return 0xFF000000 | c;
        }
        if (sky == 3) return night ? 0xFFFFF1C4 : 0xFFFFE070;            // луна / солнце
        if (night && e >= 2) {                                            // абажур светится тёплым
            r = 1;
            g = 0.92F;
            b = 0.7F;
        } else if (night && e < 1) {
            r *= 0.48F;
            g *= 0.5F;
            b *= 0.74F;
        }
        return 0xFF000000 | Math.round(Math.min(1, r) * 255) << 16 | Math.round(Math.min(1, g) * 255) << 8 | Math.round(Math.min(1, b) * 255);
    }
}
