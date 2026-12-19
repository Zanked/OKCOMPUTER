package com.retrotech.client.phone;

import java.util.ArrayList;
import java.util.List;

/**
 * 3D-комната Рыжика в пастельных тонах (атлас textures/phone/cat/room.png, tools/cat/gen_room.py): светлый пол,
 * мятные панели и кремовые обои с сердечками, окно с облаками (ночью — звёзды и месяц), лавандовые шторы, комод
 * с лампой и книжками, картинки, часы, гирлянда, когтеточка, лежанка, клубок, цветы и круглый коврик.
 * Собирается один раз; большие плоскости поделены на клетки, чтобы текстура не «плыла» в перспективе.
 */
final class CatRoom {
    /** На вершину: x, y, z, u, v, nx, ny, nz, r, g, b, свет (0 нет, 1 всегда, 2 абажур ночью, 3 лампочка), видимость (0 всегда, 5 днём, 6 ночью). */
    static final int STRIDE = 13;
    final float[] verts;
    final int count;

    private static final float A = 1 / 128F;
    private static final int[] WALL = {0, 0, 32, 32}, PANEL = {32, 0, 32, 32}, FLOOR = {64, 0, 32, 32}, SKY_DAY = {96, 0, 32, 32},
            SKY_NIGHT = {96, 32, 32, 32}, RUG = {0, 32, 32, 32}, DRAWERS = {32, 32, 32, 32}, BOOKS = {64, 32, 32, 16},
            ROPE = {64, 48, 16, 16}, CLOCK = {80, 48, 16, 16}, RAIL = {0, 64, 16, 16}, CURTAIN = {16, 64, 16, 16},
            LEAF = {32, 64, 16, 16}, POT = {48, 64, 16, 16}, BED = {64, 64, 16, 16}, YARN = {80, 64, 16, 16},
            PAW = {96, 64, 16, 16}, HEART = {112, 64, 16, 16}, WOOD = {0, 80, 16, 16}, SHADE = {16, 80, 16, 16},
            CARPET = {48, 80, 16, 16}, WHITE = {64, 80, 16, 16};
    private static final int[][] BULBS = {{32, 80, 8, 8}, {40, 80, 8, 8}, {32, 88, 8, 8}, {40, 88, 8, 8}};

    static final float X0 = -1.5F, X1 = 1.5F, Y0 = -1.8F, Y1 = 1.3F, HGT = 2.2F, PANEL_H = 0.75F;
    /** Где кот живёт (коврик) и куда может ходить. */
    static final float CAT_X = 0.02F, CAT_Y = -0.55F;
    static final float WALK_X0 = -0.45F, WALK_X1 = 0.75F, WALK_Y0 = -1.05F, WALK_Y1 = 0.5F;

    private final List<float[]> out = new ArrayList<>();
    private static CatRoom instance;

    static CatRoom get() {
        if (instance == null) instance = new CatRoom();
        return instance;
    }

    private CatRoom() {
        // пол
        for (float x = X0; x < X1 - 1e-4; x += 0.5F)
            for (float y = Y0; y < Y1 - 1e-4; y += 0.5F) {
                float y2 = Math.min(Y1, y + 0.5F);
                quad(p(x, y, 0), p(x + 0.5F, y, 0), p(x + 0.5F, y2, 0), p(x, y2, 0), 0, 0, 1, FLOOR, 1, 1, 1, 0, 0);
            }
        // задняя стена: панели снизу, обои сверху
        for (float x = X0; x < X1 - 1e-4; x += 0.5F) {
            quad(p(x, Y1, 0), p(x + 0.5F, Y1, 0), p(x + 0.5F, Y1, PANEL_H), p(x, Y1, PANEL_H), 0, -1, 0, PANEL, 1, 1, 1, 0, 0);
            for (float z = PANEL_H; z < HGT - 1e-4; z += 0.7F)
                quad(p(x, Y1, z), p(x + 0.5F, Y1, z), p(x + 0.5F, Y1, z + 0.7F), p(x, Y1, z + 0.7F), 0, -1, 0, WALL, 1, 1, 1, 0, 0);
        }
        // левая стена (чуть темнее — свет из окна)
        for (float y = Y0; y < Y1 - 1e-4; y += 0.5F) {
            float y2 = Math.min(Y1, y + 0.5F);
            quad(p(X0, y2, 0), p(X0, y, 0), p(X0, y, PANEL_H), p(X0, y2, PANEL_H), 1, 0, 0, PANEL, 0.93F, 0.93F, 0.96F, 0, 0);
            for (float z = PANEL_H; z < HGT - 1e-4; z += 0.7F)
                quad(p(X0, y2, z), p(X0, y, z), p(X0, y, z + 0.7F), p(X0, y2, z + 0.7F), 1, 0, 0, WALL, 0.93F, 0.93F, 0.96F, 0, 0);
        }
        // планка над панелями и плинтус
        box(X0, Y1 - 0.035F, PANEL_H - 0.02F, X1, Y1, PANEL_H + 0.04F, RAIL, 1, 1, 1, 0);
        box(X0, Y0, PANEL_H - 0.02F, X0 + 0.035F, Y1, PANEL_H + 0.04F, RAIL, 1, 1, 1, 0);
        box(X0, Y1 - 0.03F, 0, X1, Y1, 0.07F, RAIL, 1, 1, 1, 0);
        box(X0, Y0, 0, X0 + 0.03F, Y1, 0.07F, RAIL, 1, 1, 1, 0);
        window(0.1F, 0.86F, 0.95F, 1.65F);
        garland();
        // комод с ящиками, лампа, книжки
        boxFront(-1.36F, 0.93F, 0, -0.66F, Y1 - 0.04F, 0.66F, WHITE, DRAWERS, 1, 1, 1, 0);
        box(-1.39F, 0.9F, 0.66F, -0.63F, Y1 - 0.03F, 0.7F, WOOD, 1, 1, 1, 0);
        box(-1.27F, 1.05F, 0.7F, -1.17F, 1.15F, 0.74F, WHITE, 0.95F, 0.92F, 1, 0);
        box(-1.24F, 1.08F, 0.74F, -1.2F, 1.12F, 0.92F, WHITE, 0.95F, 0.92F, 1, 0);
        box(-1.33F, 1.0F, 0.9F, -1.11F, 1.2F, 1.06F, SHADE, 1, 1, 1, 2);
        boxFront(-1.0F, 1.08F, 0.7F, -0.7F, 1.24F, 0.88F, WHITE, BOOKS, 1, 1, 1, 0);
        // картинки над комодом и часы на левой стене
        float fy = Y1 - 0.012F;
        quad(p(-1.32F, fy, 1.12F), p(-1.06F, fy, 1.12F), p(-1.06F, fy, 1.38F), p(-1.32F, fy, 1.38F), 0, -1, 0, PAW, 1, 1, 1, 0, 0);
        quad(p(-0.96F, fy, 1.24F), p(-0.7F, fy, 1.24F), p(-0.7F, fy, 1.5F), p(-0.96F, fy, 1.5F), 0, -1, 0, HEART, 1, 1, 1, 0, 0);
        float cx = X0 + 0.012F;
        quad(p(cx, 0.42F, 1.28F), p(cx, 0.12F, 1.28F), p(cx, 0.12F, 1.58F), p(cx, 0.42F, 1.58F), 1, 0, 0, CLOCK, 1, 1, 1, 0, 0);
        // когтеточка с двумя площадками
        box(0.92F, 0.72F, 0, 1.42F, 1.22F, 0.07F, CARPET, 1, 1, 1, 0);
        box(1.12F, 0.92F, 0.07F, 1.22F, 1.02F, 0.88F, ROPE, 1, 1, 1, 0);
        box(0.92F, 0.72F, 0.88F, 1.42F, 1.22F, 0.95F, CARPET, 1, 1, 1, 0);
        box(1.24F, 1.04F, 0.95F, 1.32F, 1.12F, 1.32F, ROPE, 1, 1, 1, 0);
        box(1.08F, 0.88F, 1.32F, 1.4F, 1.2F, 1.38F, CARPET, 1, 1, 1, 0);
        box(1.02F, 0.84F, 0.62F, 1.03F, 0.85F, 0.88F, RAIL, 0.85F, 0.8F, 0.95F, 0);             // помпон на ниточке
        box(0.98F, 0.8F, 0.54F, 1.08F, 0.9F, 0.63F, YARN, 1, 1, 1, 0);
        // лежанка слева
        box(-1.1F, 0.1F, 0, -0.56F, 0.64F, 0.08F, BED, 1, 1, 1, 0);
        box(-1.12F, 0.08F, 0.08F, -1.06F, 0.66F, 0.17F, BED, 0.86F, 0.82F, 0.95F, 0);
        box(-0.6F, 0.08F, 0.08F, -0.54F, 0.66F, 0.17F, BED, 0.86F, 0.82F, 0.95F, 0);
        box(-1.06F, 0.6F, 0.08F, -0.6F, 0.66F, 0.17F, BED, 0.86F, 0.82F, 0.95F, 0);
        box(-1.06F, 0.08F, 0.08F, -0.6F, 0.14F, 0.13F, BED, 0.86F, 0.82F, 0.95F, 0);
        // клубок у лежанки
        box(-0.4F, 0.62F, 0, -0.26F, 0.76F, 0.13F, YARN, 1, 1, 1, 0);
        // цветок в мятном горшке справа спереди
        box(0.98F, -0.42F, 0, 1.22F, -0.18F, 0.22F, POT, 1, 1, 1, 0);
        box(0.96F, -0.44F, 0.2F, 1.24F, -0.16F, 0.24F, POT, 0.9F, 0.95F, 0.92F, 0);
        box(0.92F, -0.48F, 0.24F, 1.28F, -0.12F, 0.46F, LEAF, 1, 1, 1, 0);
        box(1.0F, -0.4F, 0.46F, 1.2F, -0.2F, 0.62F, LEAF, 0.95F, 1, 0.95F, 0);
        box(0.96F, -0.36F, 0.5F, 1.02F, -0.3F, 0.7F, LEAF, 0.9F, 1, 0.9F, 0);
        // круглый коврик
        float r = 0.55F, z = 0.004F;
        quad(p(CAT_X - r, CAT_Y - r, z), p(CAT_X + r, CAT_Y - r, z), p(CAT_X + r, CAT_Y + r, z), p(CAT_X - r, CAT_Y + r, z), 0, 0, 1, RUG, 1, 1, 1, 0, 0);
        verts = new float[out.size() * STRIDE];
        for (int i = 0; i < out.size(); i++) System.arraycopy(out.get(i), 0, verts, i * STRIDE, STRIDE);
        count = out.size();
    }

    private void window(float x0, float x1, float z0, float z1) {
        float wy = Y1 - 0.004F;
        quad(p(x0, wy, z0), p(x1, wy, z0), p(x1, wy, z1), p(x0, wy, z1), 0, -1, 0, SKY_DAY, 1, 1, 1, 1, 5);
        quad(p(x0, wy, z0), p(x1, wy, z0), p(x1, wy, z1), p(x0, wy, z1), 0, -1, 0, SKY_NIGHT, 1, 1, 1, 1, 6);
        float fd = 0.07F, ft = 0.05F;
        box(x0 - ft, Y1 - fd, z0 - ft, x1 + ft, Y1, z0, RAIL, 1, 1, 1, 0);
        box(x0 - ft, Y1 - fd, z1, x1 + ft, Y1, z1 + ft, RAIL, 1, 1, 1, 0);
        box(x0 - ft, Y1 - fd, z0, x0, Y1, z1, RAIL, 1, 1, 1, 0);
        box(x1, Y1 - fd, z0, x1 + ft, Y1, z1, RAIL, 1, 1, 1, 0);
        float mx = (x0 + x1) / 2, mz = (z0 + z1) / 2;
        box(mx - 0.014F, Y1 - fd + 0.02F, z0, mx + 0.014F, Y1, z1, RAIL, 1, 1, 1, 0);
        box(x0, Y1 - fd + 0.02F, mz - 0.014F, x1, Y1, mz + 0.014F, RAIL, 1, 1, 1, 0);
        box(x0 - 0.1F, Y1 - 0.17F, z0 - 0.09F, x1 + 0.1F, Y1, z0 - ft, RAIL, 1, 1, 1, 0);         // подоконник
        // кактус на подоконнике
        box(x1 - 0.16F, Y1 - 0.13F, z0 - ft, x1 - 0.06F, Y1 - 0.03F, z0 + 0.04F, POT, 1, 1, 1, 0);
        box(x1 - 0.14F, Y1 - 0.11F, z0 + 0.04F, x1 - 0.08F, Y1 - 0.05F, z0 + 0.16F, LEAF, 1, 1, 1, 0);
        // шторы и карниз
        box(x0 - 0.26F, Y1 - 0.11F, 0.82F, x0 - 0.06F, Y1 - 0.05F, z1 + 0.18F, CURTAIN, 1, 1, 1, 0);
        box(x1 + 0.06F, Y1 - 0.11F, 0.82F, x1 + 0.26F, Y1 - 0.05F, z1 + 0.18F, CURTAIN, 1, 1, 1, 0);
        box(x0 - 0.32F, Y1 - 0.09F, z1 + 0.18F, x1 + 0.32F, Y1 - 0.06F, z1 + 0.21F, RAIL, 1, 1, 1, 0);
    }

    /** Гирлянда под потолком: ниточка и разноцветные лампочки (ночью светятся). */
    private void garland() {
        float y = Y1 - 0.05F;
        for (int i = 0; i < 14; i++) {
            float x0 = X0 + 0.1F + i * 0.205F, x1 = x0 + 0.205F;
            float sag0 = (float) Math.sin(i * 0.9) * 0.02F;
            box(x0, y - 0.006F, 1.9F + sag0, x1, y, 1.906F + sag0, RAIL, 0.85F, 0.8F, 0.95F, 0);
            int[] t = BULBS[i % 4];
            float bx = x0 + 0.08F;
            box(bx, y - 0.05F, 1.84F + sag0, bx + 0.045F, y - 0.005F, 1.9F + sag0, t, 1, 1, 1, 3);
        }
    }

    // ------------------------------------------------------------------ сборка
    private static float[] p(float x, float y, float z) {
        return new float[] {x, y, z};
    }

    private void vertex(float[] p, float u, float v, float nx, float ny, float nz, float r, float g, float b, float light, float vis) {
        out.add(new float[] {p[0], p[1], p[2], u, v, nx, ny, nz, r, g, b, light, vis});
    }

    private void quad(float[] a, float[] b, float[] c, float[] d, float nx, float ny, float nz, int[] tile, float r, float g, float bl, float light, int vis) {
        float u0 = tile[0] * A, v0 = tile[1] * A, u1 = (tile[0] + tile[2]) * A, v1 = (tile[1] + tile[3]) * A;
        vertex(a, u0, v1, nx, ny, nz, r, g, bl, light, vis);
        vertex(b, u1, v1, nx, ny, nz, r, g, bl, light, vis);
        vertex(c, u1, v0, nx, ny, nz, r, g, bl, light, vis);
        vertex(a, u0, v1, nx, ny, nz, r, g, bl, light, vis);
        vertex(c, u1, v0, nx, ny, nz, r, g, bl, light, vis);
        vertex(d, u0, v0, nx, ny, nz, r, g, bl, light, vis);
    }

    private void box(float x0, float y0, float z0, float x1, float y1, float z1, int[] tile, float r, float g, float b, float light) {
        boxFront(x0, y0, z0, x1, y1, z1, tile, tile, r, g, b, light);
    }

    private void boxFront(float x0, float y0, float z0, float x1, float y1, float z1, int[] tile, int[] front, float r, float g, float b, float l) {
        float[] p000 = {x0, y0, z0}, p100 = {x1, y0, z0}, p110 = {x1, y1, z0}, p010 = {x0, y1, z0};
        float[] p001 = {x0, y0, z1}, p101 = {x1, y0, z1}, p111 = {x1, y1, z1}, p011 = {x0, y1, z1};
        quad(p000, p100, p101, p001, 0, -1, 0, front, r, g, b, l, 0);
        quad(p110, p010, p011, p111, 0, 1, 0, tile, r, g, b, l, 0);
        quad(p100, p110, p111, p101, 1, 0, 0, tile, r * 0.92F, g * 0.92F, b * 0.95F, l, 0);
        quad(p010, p000, p001, p011, -1, 0, 0, tile, r * 0.92F, g * 0.92F, b * 0.95F, l, 0);
        quad(p001, p101, p111, p011, 0, 0, 1, tile, r, g, b, l, 0);
        quad(p010, p110, p100, p000, 0, 0, -1, tile, r * 0.75F, g * 0.75F, b * 0.8F, l, 0);
    }

    // ------------------------------------------------------------------ день и ночь
    /** Треугольник виден в это время суток (небо днём и ночью — разные). */
    static boolean visible(float[] v, int i, boolean night) {
        int vis = (int) v[i + 12];
        return vis == 0 || vis == 5 && !night || vis == 6 && night;
    }

    /** Светится сам (не затеняется светом сцены). */
    static boolean glows(float[] v, int i, boolean night) {
        float l = v[i + 11];
        return l == 1 || night && (l == 2 || l == 3);
    }

    /** Цвет вершины: ночью обычные темнеют и уходят в сиреневый, светящиеся — как есть. */
    static int color(float[] v, int i, boolean night) {
        float r = v[i + 8], g = v[i + 9], b = v[i + 10], l = v[i + 11];
        if (night && l == 2) {                                            // абажур — тёплый свет
            r = 1;
            g = 0.95F;
            b = 0.78F;
        } else if (night && l == 0) {
            r *= 0.5F;
            g *= 0.48F;
            b *= 0.74F;
        }
        return 0xFF000000 | Math.round(Math.min(1, r) * 255) << 16 | Math.round(Math.min(1, g) * 255) << 8 | Math.round(Math.min(1, b) * 255);
    }

    /** Точка пола внутри зоны, где можно ходить (ближайшая). */
    static float[] clampWalk(float x, float y) {
        return new float[] {Math.max(WALK_X0, Math.min(WALK_X1, x)), Math.max(WALK_Y0, Math.min(WALK_Y1, y))};
    }
}
