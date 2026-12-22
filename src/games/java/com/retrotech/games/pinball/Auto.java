package com.retrotech.games.pinball;

import static com.retrotech.games.pinball.Layout.*;

import java.util.Random;

/** Игрок-котик для заставки и проверок: бьёт лапой, когда шарик подкатился. */
final class Auto {
    private final Random rnd;
    private final float skill;
    private final float[] down = new float[2], wait = new float[2];
    private float charge = -1;

    Auto(long seed, float skill) {
        rnd = new Random(seed);
        this.skill = skill;
    }

    void step(Table t, float dt) {
        for (int i = 0; i < 2; i++) {
            down[i] -= dt;
            wait[i] -= dt;
            boolean hit = false;
            if (down[i] <= 0 && wait[i] <= 0) for (Table.Ball b : t.balls) {
                if (b.state != Table.PLAY || b.vz < -1) continue;
                float dir = i == 0 ? 1 : -1, l = (b.x - Table.pawX(i)) * dir + b.vx * dir * 0.03F, top = PIVOT_Z + l * 0.49F - 0.82F - b.vz * 0.035F;
                if (l > 0.55F && l < 2.0F && b.z > top - 0.1F && b.z < top + 0.9F) {
                    if (rnd.nextFloat() < skill) hit = true;
                    else wait[i] = 0.12F;
                }
            }
            if (hit) down[i] = 0.16F;
            t.press[i] = down[i] > 0;
            if (hit) wait[i] = 0.24F;
        }
        if (t.waiting() != null) {
            if (charge < 0) charge = 0.3F + rnd.nextFloat() * 0.8F;
            charge -= dt;
            t.pull = Math.min(1, t.pull + dt);
            if (charge <= 0) {
                t.launch(rnd.nextFloat());
                t.pull = 0;
                charge = -1;
            }
        }
    }
}
