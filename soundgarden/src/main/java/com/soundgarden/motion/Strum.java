package com.soundgarden.motion;

/** Правая рука гитариста: ходит вниз и вверх через струны, как маятник; к следующему удару заранее уходит на нужную сторону. */
public final class Strum {
    private final Spring s = new Spring(), wide = new Spring(0.5F);
    private long at = -100000, next = Long.MAX_VALUE, seen, last;
    private int way = 1, nextWay = 1;
    private float size = 1, nextSize = 1;

    /** @param dir 1 — вниз, -1 — вверх; size — размах 0..1 */
    public void soon(int dir, float size, long at, long now) {
        if (seen == now && at >= next) return;
        seen = now;
        next = at;
        nextWay = dir;
        nextSize = size;
    }

    public void hit(int dir, float size, long now) {
        boolean told = Math.abs(next - now) < 130;                          // об этом ударе знали заранее
        at = now;
        way = told ? nextWay : dir;
        this.size = told ? nextSize : size;
    }

    /** В какую сторону был последний удар. */
    public int way() { return way; }

    /** Где рука: -1 — над струнами, 1 — под ними. */
    public float step(long now) {
        float dt = last == 0 ? 0 : now - last, goal, tau;
        last = now;
        if (now - seen > 120 || next < now - 30) next = Long.MAX_VALUE;
        float in = next == Long.MAX_VALUE ? 1e6F : next - now;
        if (now - at < 75 || in < 22) {                                    // удар: рука проходит струны
            goal = in < 22 ? nextWay : way;
            tau = 42;
            wide.to(in < 22 ? nextSize : size, dt, 50);
        } else if (in < 420) {                                             // замах к следующему
            goal = -nextWay;
            tau = Math.max(45, Math.min(130, in * 0.5F));
            wide.to(nextSize, dt, 90);
        } else {
            goal = 0.15F;
            tau = 160;
        }
        return s.to(goal, dt, tau) * wide.x;
    }

    public float now() { return s.x * wide.x; }
}
