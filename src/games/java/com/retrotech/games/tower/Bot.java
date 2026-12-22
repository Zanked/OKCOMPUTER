package com.retrotech.games.tower;

import java.util.Random;

/** Соперник: смотрит, куда перевешивает, целится с поправкой и ждёт хватайку. Чем ниже ум, тем сильнее дрожит лапа. */
final class Bot {
    private static final float[] SHAKE = {0.62F, 0.40F, 0.22F}, SLOW = {1.5F, 0.85F, 0.35F};
    private final Random rnd;
    final int wit;
    private float think, aim, late;
    private Tower.Cat seen;

    Bot(int wit, long seed) {
        this.wit = wit;
        rnd = new Random(seed);
    }

    void step(Tower t, float dt) {
        if (t.held == null || t.stopped) return;
        if (t.held != seen) {
            seen = t.held;
            think = SLOW[wit] * (0.5F + rnd.nextFloat());
            float fix = Math.abs(t.balance) > 0.3F ? -t.balance * 0.55F : 0;
            aim = fix + (float) rnd.nextGaussian() * SHAKE[wit] * (t.gust > 0 ? 1.5F : 1);
            aim = Math.max(-1.15F, Math.min(1.15F, aim));
            late = 0;
        }
        think -= dt;
        late += dt;
        if (think > 0) return;
        Tower.Cat top = t.top();
        float goal = (top == null ? 0 : top.x) + t.bend(t.height()) + aim, near = 0.05F + late * 0.02F, was = t.hookAt(-dt), now = t.hookX;
        if (Math.abs(now - goal) < near || (was - goal) * (now - goal) < 0) t.drop();
    }
}
