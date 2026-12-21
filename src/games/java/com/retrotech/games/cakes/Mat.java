package com.retrotech.games.cakes;

/** Матрица 4x4 столбцами; каждое действие дописывается справа, как в PoseStack. */
final class Mat {
    final float[] m = new float[16];

    Mat id() {
        java.util.Arrays.fill(m, 0);
        m[0] = m[5] = m[10] = m[15] = 1;
        return this;
    }

    Mat set(Mat o) {
        System.arraycopy(o.m, 0, m, 0, 16);
        return this;
    }

    Mat at(float x, float y, float z) {
        return id().move(x, y, z);
    }

    Mat move(float x, float y, float z) {
        for (int i = 0; i < 3; i++) m[12 + i] += m[i] * x + m[4 + i] * y + m[8 + i] * z;
        return this;
    }

    Mat scale(float x, float y, float z) {
        for (int i = 0; i < 3; i++) {
            m[i] *= x;
            m[4 + i] *= y;
            m[8 + i] *= z;
        }
        return this;
    }

    Mat scale(float k) {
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

    Mat rotX(float t) {
        return turn(4, 8, t);
    }

    Mat rotY(float t) {
        return turn(8, 0, t);
    }

    Mat rotZ(float t) {
        return turn(0, 4, t);
    }
}
