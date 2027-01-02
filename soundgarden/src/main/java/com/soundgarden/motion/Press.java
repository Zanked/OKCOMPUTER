package com.soundgarden.motion;

/** Нажатие в миг ноты: нога на педали, пальцы на клавишах. 1 — нажато, 0 — наготове, меньше нуля — замах. */
public final class Press {
    private final Spring s = new Spring();
    private long hit = -100000, next = Long.MAX_VALUE, seen, last;
    private final float hold, lift;

    /** @param hold сколько держит, мс; lift — насколько поднимается перед нажатием */
    public Press(float hold, float lift) {
        this.hold = hold;
        this.lift = lift;
    }

    /** Ближайшее нажатие из тех, что впереди. */
    public void soon(long at, long now) {
        if (seen != now || at < next) next = at;
        seen = now;
    }

    public void hit(long now) { hit = now; }

    public float step(long now) {
        float dt = last == 0 ? 0 : now - last;
        last = now;
        if (now - seen > 120 || next < now - 30) next = Long.MAX_VALUE;
        float in = next == Long.MAX_VALUE ? 1e6F : next - now, goal = now - hit < hold || in < 24 ? 1 : in < 190 ? -lift : 0;
        return s.to(goal, dt, goal == 1 ? 26 : goal < 0 ? 60 : 85);
    }

    public float now() { return s.x; }

    /** Насколько нажато, 0..1. */
    public float down() { return Math.max(0, Math.min(1, s.x)); }
}
