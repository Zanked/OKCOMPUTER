package com.soundgarden.motion;

/**
 * Согнутая нога одним куском: бедро и голень сходятся в колене по косому срезу, поэтому ничего не накладывается и не мигает.
 * Кольца по четыре угла: таз, колено, ступня. Оси модели: y вниз, перёд — -z, единица — пиксель.
 */
public final class Leg {
    /** [кольцо][угол][xyz]; углы: перёд-право, перёд-лево, зад-лево, зад-право (со стороны самого человека право — меньший x). */
    public final float[][][] ring = new float[3][4][3];
    private final float[] hip = new float[3], knee = new float[3], foot = new float[3], a = new float[3], b = new float[3], side = new float[3], pole = new float[3], top = new float[3], front = new float[3], cut = new float[3];

    /** @param fat половина толщины; toe — насколько приподнята пятка: подошва лежит плоско, а не поперёк голени */
    public void set(float hx, float hy, float hz, float kx, float ky, float kz, float fx, float fy, float fz, float fat, float toe) {
        put(hip, hx, hy, hz);
        put(knee, kx, ky, kz);
        put(foot, fx, fy, fz);
        dir(hip, knee, a);
        dir(knee, foot, b);
        // ось сгиба: поперёк обеих костей, от правой стороны к левой
        cross(a, b, side);
        float n = len(side);
        if (n < 0.02F) put(side, 1, 0, 0);
        else for (int i = 0; i < 3; i++) side[i] /= n;
        if (side[0] < 0) for (int i = 0; i < 3; i++) side[i] = -side[i];
        cross(side, a, top);                                               // у бедра «перёд» смотрит вверх, у голени — вперёд
        cross(side, b, front);
        if (top[1] > 0) for (int i = 0; i < 3; i++) {                     // обе кости поворачиваются вокруг одной оси — и знак у них общий
            top[i] = -top[i];
            front[i] = -front[i];
        }
        for (int i = 0; i < 3; i++) cut[i] = top[i] + front[i];
        float c = Math.max(0.35F, len(cut)), half = Math.min(1.5F, 2 / c);  // срез длиннее толщины: тело в колене не худеет
        for (int i = 0; i < 3; i++) cut[i] = cut[i] / c * half;
        corners(0, hip, top, fat);
        corners(1, knee, cut, fat);
        corners(2, foot, front, fat);
        float flat = len2(b[0], b[2]);
        if (b[1] > 0.4F) for (float[] c0 : ring[2]) {                       // каждый угол скользит вдоль голени до пола
            float ahead = flat < 1e-3F ? foot[2] - c0[2] : ((c0[0] - foot[0]) * b[0] + (c0[2] - foot[2]) * b[2]) / flat, t = (foot[1] + toe * ahead - c0[1]) / b[1];
            for (int i = 0; i < 3; i++) c0[i] += b[i] * t;
        }
    }

    /**
     * Нога, которая стоит, прыгает или падает на колено: бедро и голень равны, колено само находит место. Прямая нога выходит
     * ровно такой, как у обычной фигурки.
     * @param yaw куда смотрит колено (как yRot у ноги)
     */
    public void stand(float hx, float hy, float hz, float fx, float fy, float fz, float yaw, float fat) {
        put(hip, hx, hy, hz);
        put(foot, fx, fy, fz);
        dir(hip, foot, a);
        float d = (float) Math.sqrt((fx - hx) * (fx - hx) + (fy - hy) * (fy - hy) + (fz - hz) * (fz - hz)), bone = Math.max(6, d / 2);
        put(pole, -(float) Math.sin(yaw), 0, -(float) Math.cos(yaw));
        float in = pole[0] * a[0] + pole[1] * a[1] + pole[2] * a[2];
        for (int i = 0; i < 3; i++) pole[i] -= a[i] * in;                  // колено сгибается поперёк линии таз — ступня
        float n = Math.max(1e-3F, len(pole)), bow = (float) Math.sqrt(Math.max(0, bone * bone - d * d / 4));
        for (int i = 0; i < 3; i++) {
            pole[i] /= n;
            knee[i] = (hip[i] + foot[i]) / 2 + pole[i] * bow;
        }
        cross(pole, a, side);
        dir(hip, knee, a);
        dir(knee, foot, b);
        cross(a, side, top);
        cross(b, side, front);
        for (int i = 0; i < 3; i++) cut[i] = top[i] + front[i];
        float c = Math.max(0.35F, len(cut)), half = Math.min(1.5F, 2 / c);
        for (int i = 0; i < 3; i++) cut[i] = cut[i] / c * half;
        corners(0, hip, top, fat);
        corners(1, knee, cut, fat);
        corners(2, foot, front, fat);
        float flat = Spring.ease((b[1] - 0.45F) / 0.4F);                    // стоит — подошва лежит на полу; голень легла — носок тянется за ней
        if (flat > 0) for (float[] c0 : ring[2]) {
            float t = (foot[1] - c0[1]) / b[1] * flat;
            for (int i = 0; i < 3; i++) c0[i] += b[i] * t;
        }
    }

    private void corners(int r, float[] at, float[] front, float fat) {
        for (int i = 0; i < 3; i++) {
            ring[r][0][i] = at[i] + (front[i] - side[i]) * fat;
            ring[r][1][i] = at[i] + (front[i] + side[i]) * fat;
            ring[r][2][i] = at[i] + (-front[i] + side[i]) * fat;
            ring[r][3][i] = at[i] + (-front[i] - side[i]) * fat;
        }
    }

    private static void put(float[] v, float x, float y, float z) {
        v[0] = x;
        v[1] = y;
        v[2] = z;
    }

    private static void dir(float[] from, float[] to, float[] out) {
        for (int i = 0; i < 3; i++) out[i] = to[i] - from[i];
        float n = Math.max(1e-4F, len(out));
        for (int i = 0; i < 3; i++) out[i] /= n;
    }

    private static void cross(float[] p, float[] q, float[] out) {
        float x = p[1] * q[2] - p[2] * q[1], y = p[2] * q[0] - p[0] * q[2], z = p[0] * q[1] - p[1] * q[0];
        put(out, x, y, z);
    }

    private static float len2(float x, float z) { return (float) Math.sqrt(x * x + z * z); }
    private static float len(float[] v) { return (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); }
}
