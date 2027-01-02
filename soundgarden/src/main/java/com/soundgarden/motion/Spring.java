package com.soundgarden.motion;

/** Пружина без раскачки: догоняет цель плавно, помнит скорость, не зависит от частоты кадров. */
public final class Spring {
    public float x, v;

    public Spring() {}
    public Spring(float x) { this.x = x; }

    /** @param tau за сколько мс проходит основную часть пути */
    public float to(float goal, float dt, float tau) {
        if (dt <= 0) return x;
        if (dt > 250 || tau <= 0) return set(goal);
        double w = 2.0 / tau, e = Math.exp(-w * dt), d = x - goal, t = (v + w * d) * dt;
        v = (float) ((v - w * t) * e);
        return x = (float) (goal + (d + t) * e);
    }

    public float set(float goal) {
        v = 0;
        return x = goal;
    }

    /** Плавная ступенька 0..1. */
    public static float ease(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    /** Мягкий толчок на каждую долю, 0..1: без изломов. */
    public static float pulse(double beats) {
        double c = 0.5 + 0.5 * Math.cos(beats * Math.PI * 2);
        return (float) (c * c);
    }
}
