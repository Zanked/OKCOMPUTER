package com.retrotech.client.phone;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Кот для игры «Рыжик»: 10 жёстких деталей (кубики со скосами, текстура 64x64) и 5 анимаций из Blender, запечённых
 * по кадрам (24 к/с): мировая матрица 3x4 каждой детали и номер выражения лица. Файл: models/phone/cat.bin
 * (tools/cat/export_cat.py). Здесь только данные и математика — рисует {@link CatGl}.
 */
final class CatModel {
    static final int IDLE = 0, PET = 1, TALK = 2, ANGRY_FACE = 3, ANGRY_TAIL = 4;
    static final int BODY = 0, HEAD = 1, EAR_L = 2, EAR_R = 3, ARM_L = 4, ARM_R = 5, LEG_L = 6, LEG_R = 7, TAIL_A = 8, TAIL_B = 9;
    /** Выражения: 0 обычное, 1 говорит, 2 радость, 3 злость. */
    static final int EXPR_NORMAL = 0, EXPR_TALK = 1, EXPR_HAPPY = 2, EXPR_ANGRY = 3;
    static final float FPS = 24;

    final int parts;
    /** На деталь: треугольники подряд, у вершины x, y, z, u, v. */
    final float[][] tris;
    /** На деталь: нормаль каждого треугольника (x, y, z). */
    final float[][] normals;
    /** На анимацию: кадры, в кадре parts*12 чисел. */
    final float[][][] frames;
    final byte[][] expr;

    private static CatModel instance;
    private static boolean failed;

    private CatModel(ByteBuffer b) {
        if (b.get() != 'C' || b.get() != 'A' || b.get() != 'T' || b.get() != '1') throw new IllegalArgumentException("not a cat");
        parts = b.getInt();
        tris = new float[parts][];
        normals = new float[parts][];
        for (int p = 0; p < parts; p++) {
            int n = b.getInt();
            tris[p] = new float[n * 15];
            for (int i = 0; i < tris[p].length; i++) tris[p][i] = b.getFloat();
            normals[p] = new float[n * 3];
            for (int i = 0; i < normals[p].length; i++) normals[p][i] = b.getFloat();
        }
        int na = b.getInt();
        frames = new float[na][][];
        expr = new byte[na][];
        for (int a = 0; a < na; a++) {
            byte[] name = new byte[b.getShort()];
            b.get(name);
            new String(name, StandardCharsets.UTF_8);
            int nf = b.getInt();
            frames[a] = new float[nf][parts * 12];
            expr[a] = new byte[nf];
            for (int f = 0; f < nf; f++) {
                expr[a][f] = b.get();
                for (int i = 0; i < parts * 12; i++) frames[a][f][i] = b.getFloat();
            }
        }
    }

    /** Модель (загружается один раз); null, если файла нет или он испорчен. */
    static CatModel get() {
        if (instance == null && !failed) {
            try {
                instance = new CatModel(ByteBuffer.wrap(CatGl.bytes()).order(ByteOrder.LITTLE_ENDIAN));
            } catch (Exception e) {
                failed = true;
            }
        }
        return instance;
    }

    int length(int anim) {
        return frames[anim].length;
    }

    /** Длительность анимации, с. */
    float seconds(int anim) {
        return (length(anim) - 1) / FPS;
    }

    /** Поза в момент t (с): матрицы деталей с плавным переходом между кадрами; loop — по кругу, иначе держим последний. */
    void pose(int anim, float t, boolean loop, float[] out) {
        int n = length(anim);
        float f = Math.max(0, t) * FPS;                                  // t может быть чуть меньше нуля (смена анимации в кадре)
        if (loop) f = f % (n - 1);
        else f = Math.min(f, n - 1);
        int i = (int) Math.floor(f), j = Math.min(n - 1, i + 1);
        float k = f - i;
        float[] a = frames[anim][i], b = frames[anim][j];
        for (int q = 0; q < out.length; q++) out[q] = a[q] + (b[q] - a[q]) * k;
    }

    int exprAt(int anim, float t, boolean loop) {
        int n = length(anim);
        float f = Math.max(0, t) * FPS;                                  // t может быть чуть меньше нуля (смена анимации в кадре)
        if (loop) f = f % (n - 1);
        else f = Math.min(f, n - 1);
        return Math.max(0, Math.min(3, expr[anim][(int) f]));
    }

    /** Смешать две позы: out = a + (b - a)·k. */
    static void mix(float[] a, float[] b, float k, float[] out) {
        for (int q = 0; q < out.length; q++) out[q] = a[q] + (b[q] - a[q]) * k;
    }

    /**
     * Камера с перспективой: глаз eye смотрит на target (z Blender — вверх), f — фокус в пикселях, (cx, cy) — куда
     * на экране попадает target. Глубина для буфера — K / расстояние (больше — ближе): её линейная интерполяция
     * по экрану как раз верна для перспективы.
     */
    static final class View {
        final float cx, cy, f, ex, ey, ez, rx, ry, rz, ux, uy, uz, fx, fy, fz;

        View(float cx, float cy, float f, float[] eye, float[] target) {
            this.cx = cx;
            this.cy = cy;
            this.f = f;
            ex = eye[0];
            ey = eye[1];
            ez = eye[2];
            float dx = target[0] - ex, dy = target[1] - ey, dz = target[2] - ez;
            float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            fx = dx / l;
            fy = dy / l;
            fz = dz / l;
            // right = forward x up(0,0,1)
            float r0 = fy, r1 = -fx;
            float rl = (float) Math.sqrt(r0 * r0 + r1 * r1);
            rx = r0 / rl;
            ry = r1 / rl;
            rz = 0;
            // up = right x forward
            ux = ry * fz - rz * fy;
            uy = rz * fx - rx * fz;
            uz = rx * fy - ry * fx;
        }

        /** Точка мира → out = {экранный x, экранный y, глубина для буфера}. */
        void project(float x, float y, float z, float[] out) {
            float dx = x - ex, dy = y - ey, dz = z - ez;
            float d = Math.max(0.05F, dx * fx + dy * fy + dz * fz);
            out[0] = cx + f * (dx * rx + dy * ry + dz * rz) / d;
            out[1] = cy - f * (dx * ux + dy * uy + dz * uz) / d;
            out[2] = 3000 / d;
        }

        /** Нормаль мира → в координаты экрана (x вправо, y вниз, z к зрителю) для освещения. */
        void normal(float nx, float ny, float nz, float[] out) {
            out[0] = nx * rx + ny * ry + nz * rz;
            out[1] = -(nx * ux + ny * uy + nz * uz);
            out[2] = -(nx * fx + ny * fy + nz * fz);
        }
    }

    /** Прямоугольник детали на экране {x0, y0, x1, y1} в позе pose. */
    float[] box(float[] pose, int part, View v) {
        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        float[] t = tris[part], s = new float[3];
        int o = part * 12;
        for (int i = 0; i < t.length; i += 5) {
            float x = t[i], y = t[i + 1], z = t[i + 2];
            float wx = pose[o] * x + pose[o + 1] * y + pose[o + 2] * z + pose[o + 3];
            float wy = pose[o + 4] * x + pose[o + 5] * y + pose[o + 6] * z + pose[o + 7];
            float wz = pose[o + 8] * x + pose[o + 9] * y + pose[o + 10] * z + pose[o + 11];
            v.project(wx, wy, wz, s);
            float sx = s[0], sy = s[1];
            x0 = Math.min(x0, sx);
            y0 = Math.min(y0, sy);
            x1 = Math.max(x1, sx);
            y1 = Math.max(y1, sy);
        }
        return new float[] {x0, y0, x1, y1};
    }
}
