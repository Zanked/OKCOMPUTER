package com.retrotech.games.engine;

import static com.retrotech.games.engine.Ui.*;

import java.util.ArrayList;
import java.util.List;

/** Всплывающие надписи и числа: «+15», «ОЙ!», «ПАРА!». */
public final class Pops {
    private static final float LIFE = 1.15F;

    private record Pop(String text, float x, float y, int color, boolean big, float[] t) {}

    private final List<Pop> list = new ArrayList<>();

    public void add(String text, float x, float y, int color, boolean big) {
        list.add(new Pop(text, x, y, color, big, new float[1]));
    }

    public void clear() {
        list.clear();
    }

    public void update(float dt) {
        list.removeIf(p -> (p.t[0] += dt) > LIFE);
    }

    public void draw(Ui ui) {
        for (Pop p : list) {
            float k = p.t[0] / LIFE, up = 22 * (1 - (1 - k) * (1 - k)), pop = Math.min(1, p.t[0] / 0.1F), a = Math.min(1, (1 - k) * 3.5F);
            float px = p.x, py = p.y - up + (1 - pop) * 4;
            int edge = alpha(INK, a);
            for (int i = 0; i < 4; i++) ui.center(p.text, px + (i == 0 ? -1 : i == 1 ? 1 : 0), py + (i == 2 ? -1 : i == 3 ? 1 : 0), edge, 0, p.big);
            ui.center(p.text, px, py, alpha(p.color, a), 0, p.big);
        }
    }
}
