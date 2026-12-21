package com.retrotech.games.engine;

/** Матрица 4x4 столбцами; каждое действие дописывается справа, как в PoseStack. */
public final class Mat {
    public final float[] m = new float[16];

    public Mat id() {
        java.util.Arrays.fill(m, 0);
        m[0] = m[5] = m[10] = m[15] = 1;
        return this;
    }

    public Mat set(Mat o) {
        System.arraycopy(o.m, 0, m, 0, 16);
        return this;
    }

    public Mat at(float x, float y, float z) {
        return id().move(x, y, z);
    }

    public Mat move(float x, float y, float z) {
        for (int i = 0; i < 3; i++) m[12 + i] += m[i] * x + m[4 + i] * y + m[8 + i] * z;
        return this;
    }

    public Mat scale(float x, float y, float z) {
        for (int i = 0; i < 3; i++) {
            m[i] *= x;
            m[4 + i] *= y;
            m[8 + i] *= z;
        }
        return this;
    }

    public Mat scale(float k) {
        return scale(k, k, k);
    }

    private Mat turn(int a, int b, float t) {
        if (t == 0) return this;
        float c = (float) Math.cos(t), s = (float) Math.sin(t);
        for (int i = 0; i < 3; i++) {
            float p = m[a + i], q = m[b + i];
            m[a + i] = p * c + q * s;
            m[b + i] = q * c - p * s;
        }
        return this;
    }

    public Mat rotX(float t) {
        return turn(4, 8, t);
    }

    public Mat rotY(float t) {
        return turn(8, 0, t);
    }

    public Mat rotZ(float t) {
        return turn(0, 4, t);
    }
}
