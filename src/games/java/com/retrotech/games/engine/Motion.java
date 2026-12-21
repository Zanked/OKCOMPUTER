package com.retrotech.games.engine;

/** Кривые движения: всё, чем живут анимации. */
public final class Motion {
    /** Плавный ход 0..1. */
    public static float ease(float t) {
        return t <= 0 ? 0 : t >= 1 ? 1 : t * t * (3 - 2 * t);
    }

    /** С перелётом и возвратом: 0 → 1. */
    public static float back(float k) {
        if (k <= 0) return 0;
        if (k >= 1) return 1;
        float p = k - 1;
        return 1 + 2.4F * p * p * p + 1.4F * p * p;
    }

    /** Упал и подпрыгнул: 0 → 1. */
    public static float bounce(float k) {
        if (k <= 0) return 0;
        if (k >= 1) return 1;
        if (k < 0.5F) return 4 * k * k;
        if (k < 0.8F) return 1 - 0.18F * (1 - sq((k - 0.65F) / 0.15F));
        return 1 - 0.05F * (1 - sq((k - 0.9F) / 0.1F));
    }

    private static float sq(float a) {
        return a * a;
    }

    /** От a к b; t вне 0..1 не выходит за края. */
    public static float lerp(float a, float b, float t) {
        return a + (b - a) * Math.max(0, Math.min(1, t));
    }

    /** Какая доля отрезка a..b пройдена. */
    public static float part(float t, float a, float b) {
        return Math.max(0, Math.min(1, (t - a) / (b - a)));
    }

    public static float sin(float a) {
        return (float) Math.sin(a);
    }

    public static float cos(float a) {
        return (float) Math.cos(a);
    }

    /** Приблизить v к to; rate — насколько быстро. */
    public static float chase(float v, float to, float rate, float dt) {
        return v + (to - v) * Math.min(1, dt * rate);
    }

    /** Отсчёт времени к нулю. */
    public static float down(float v, float dt) {
        return Math.max(0, v - dt);
    }

    private Motion() {}
}
