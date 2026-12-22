package com.retrotech.games.tower;

import com.retrotech.games.engine.*;

/** Запись «Башни котиков»: заставка, крыши, облака, космос, падение, гонка и игра вдвоём. usage: movie.py tower <куда.mp4> */
public final class Movie {
    static Reel r;
    static Game g;

    static void bots() {
        if (g.screen() != Shell.Screen.RUN || g.match().phase != Match.Phase.PLAY) return;
        for (int i = 0; i < 4; i++) if (Shots.auto[i] != null && g.match().kinds[i] == Match.HERE) Shots.auto[i].step(g.match().towers[i], 1 / 30F);
    }

    static void play(double sec) throws Exception {
        for (int i = 0; i < sec * 30; i++) {
            bots();
            r.frame();
        }
    }

    /** Промотать без записи и без звука. */
    static void skip(java.util.function.BooleanSupplier ok, double max) {
        java.util.List<String> log = Shots.host.log;
        for (int i = 0; i < max * 30 && !ok.getAsBoolean(); i++) {
            int n = log.size();
            Shots.st.off = true;
            bots();
            g.frame(Shots.st, 300, 350, 1 / 30F);
            for (int k = log.size() - 1; k >= n; k--) if (!log.get(k).contains("MUSIC")) log.remove(k);
        }
    }

    static int metres() {
        return g.match().towers[0].metres();
    }

    public static void main(String[] a) throws Exception {
        Shots.open(a[0], a.length < 3 || a[2].equals("ru"), 5);
        g = Shots.g;
        r = new Reel(g, Shots.st, Shots.host);
        Shots.host.numbers.put("best.0", 34);
        r.idle(2.5);
        r.tap(240, 248);
        r.idle(0.7);
        r.tap(370, 263);
        Shots.auto[0] = new Bot(2, 8);
        Shots.auto[1] = new Bot(1, 9);
        r.aim(300, 350);
        play(15);
        skip(() -> metres() >= 30, 60);
        play(9);
        skip(() -> metres() >= 107, 200);
        play(9);
        Shots.auto[0] = null;
        for (int i = 0; i < 14 && g.match().hearts[0] > 2; i++) {
            g.keyDown(Keys.SPACE);
            play(0.75);
        }
        play(2.5);
        Shots.auto[0] = new Bot(2, 4);
        g.jump(2, 3, 1);
        skip(() -> metres() >= 14, 60);
        play(9);
        skip(() -> metres() >= 34 || g.match().phase == Match.Phase.OVER, 90);
        play(8);
        Shots.auto[1] = new Bot(2, 9);
        g.jump(3, 1, 1);
        skip(() -> metres() >= 8, 60);
        play(8);
        r.close(a[1]);
    }
}
