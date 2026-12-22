package com.retrotech.games.engine;

/** Камера цеха: точка, поворот влево-вправо, наклон. Угол обзора обычно постоянный, но игра может его менять. */
public final class Cam {
    public static final int W = 480, H = 320;
    public static final float FOV = 47.5F, NEAR = 0.3F, FAR = 60;
    /** Пикселей экрана на единицу мира на расстоянии 1. */
    public static final float F = (float) (H / 2.0 / Math.tan(Math.toRadians(FOV) / 2));
    public float x, y, z, yaw, pitch;
    /** Угол обзора этой камеры и сколько пикселей в единице на расстоянии 1. */
    public float fov = FOV, f = F, far = FAR;
    /** Во сколько раз дальше far видеокарта ещё рисует: купол неба под ногами и над головой не должен срезаться. */
    public float deep = 1;
    /** Туман и изгиб мира; null — ничего этого нет. */
    public Air air;
    /** Окно экрана, в которое смотрит камера: в игре вдвоём — своя половина. */
    public int vx, vy, vw = W, vh = H;
    /** Поворот мира в глаза камеры (строками). */
    private final float[] r = new float[9];
    /** Последняя точка из {@link #project}: пиксели экрана и глубина. */
    public float sx, sy, sd;

    public Cam set(float x, float y, float z, float yaw, float pitch) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        float cy = (float) Math.cos(yaw), s = (float) Math.sin(yaw), cp = (float) Math.cos(pitch), sp = (float) Math.sin(pitch);
        r[0] = cy;
        r[1] = 0;
        r[2] = -s;
        r[3] = sp * s;
        r[4] = cp;
        r[5] = sp * cy;
        r[6] = cp * s;
        r[7] = -sp;
        r[8] = cp * cy;
        return this;
    }

    /** Другой угол обзора и дальность. */
    public Cam zoom(float degrees, float farthest) {
        fov = degrees;
        f = (float) (vh / 2.0 / Math.tan(Math.toRadians(degrees) / 2));
        far = farthest;
        return this;
    }

    /** Смотреть в часть экрана; после этого заново вызвать {@link #zoom}. */
    public Cam window(int x, int y, int w, int h) {
        vx = x;
        vy = y;
        vw = w;
        vh = h;
        return this;
    }

    /** Видно ли шар: center — середина, r — радиус. */
    public boolean sees(float px, float py, float pz, float rad) {
        float a = px - x, b = py - y, c = pz - z, d = -(r[6] * a + r[7] * b + r[8] * c);
        if (d < -rad || d - rad > far) return false;
        float side = Math.abs(r[0] * a + r[1] * b + r[2] * c), up = Math.abs(r[3] * a + r[4] * b + r[5] * c), kx = vw / 2F / f, ky = vh / 2F / f;
        return side < d * kx + rad * (float) Math.sqrt(1 + kx * kx) && up < d * ky + rad * (float) Math.sqrt(1 + ky * ky);
    }

    /** Камера между a и b. */
    public Cam mix(Cam a, Cam b, float t) {
        return set(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t, a.yaw + (b.yaw - a.yaw) * t, a.pitch + (b.pitch - a.pitch) * t);
    }

    /** Смотреть из точки на цель. */
    public Cam look(float ex, float ey, float ez, float tx, float ty, float tz) {
        float dx = tx - ex, dy = ty - ey, dz = tz - ez, l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        return set(ex, ey, ez, (float) Math.atan2(-dx, -dz), (float) Math.asin(dy / l));
    }

    /** Матрица вида (столбцами, для OpenGL). */
    public float[] view(float[] o) {
        for (int c = 0; c < 3; c++) {
            for (int i = 0; i < 3; i++) o[c * 4 + i] = r[i * 3 + c];
            o[c * 4 + 3] = 0;
        }
        for (int i = 0; i < 3; i++) o[12 + i] = -(r[i * 3] * x + r[i * 3 + 1] * y + r[i * 3 + 2] * z);
        o[15] = 1;
        return o;
    }

    /** Где точка мира на экране: результат в sx, sy (пиксели) и sd (расстояние вдоль взгляда). */
    public Cam project(float px, float py, float pz) {
        float a = px - x, b = py - y, c = pz - z;
        float vx = r[0] * a + r[1] * b + r[2] * c, vy = r[3] * a + r[4] * b + r[5] * c, vz = r[6] * a + r[7] * b + r[8] * c;
        sd = Math.max(0.05F, -vz);
        if (air != null) {
            vx += air.bendX * sd * sd;
            vy -= air.bendY * sd * sd;
        }
        sx = this.vx + vw / 2F + vx / sd * f;
        sy = this.vy + vh / 2F - vy / sd * f;
        return this;
    }
}
