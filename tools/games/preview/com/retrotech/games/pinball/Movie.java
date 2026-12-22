package com.retrotech.games.pinball;

import com.retrotech.games.engine.*;

/** Запись «Мурбола»: заставка, выбор стола, игра, голодный обжора, три шарика, космос и вулкан. usage: movie.py pinball <куда.mp4> */
public final class Movie {
    static Reel r;
    static Game g;
    static Auto auto = new Auto(9, 0.97F);

    static void play(double sec) throws Exception {
        for (int i = 0; i < sec * 30; i++) {
            bot();
            r.frame();
        }
    }

    static void bot() {
        if (g.screen() == Shell.Screen.RUN) auto.step(g.rules().t, 1 / 30F);
    }

    static void skip(java.util.function.BooleanSupplier ok, double max) {
        java.util.List<String> log = Shots.host.log;
        for (int i = 0; i < max * 30 && !ok.getAsBoolean(); i++) {
            int n = log.size();
            Shots.st.off = true;
            bot();
            g.frame(Shots.st, 300, 350, 1 / 30F);
            for (int k = log.size() - 1; k >= n; k--) if (!log.get(k).contains("MUSIC")) log.remove(k);
        }
    }

    public static void main(String[] a) throws Exception {
        Shots.open(a[0], a.length < 3 || a[2].equals("ru"), 5);
        g = Shots.g;
        r = new Reel(g, Shots.st, Shots.host);
        r.idle(2.5);
        r.tap(240, 248);
        r.idle(1);
        r.tap(340, 264);
        r.aim(300, 350);
        r.idle(1.8);
        g.keyDown(Keys.SPACE);
        r.idle(0.8);
        g.keyUp(Keys.SPACE);
        play(14);
        skip(() -> g.rules().hungry(), 200);
        play(5);
        skip(() -> g.rules().t.eating() && g.rules().multiball || g.screen() != Shell.Screen.RUN, 200);
        play(14);
        g.jump(0, 1);
        skip(() -> g.rules().t.waiting() == null && g.rules().score > 3000, 30);
        play(9);
        g.jump(1, 2);
        skip(() -> g.rules().t.waiting() == null && g.rules().score > 3000, 30);
        play(9);
        r.close(a[1]);
    }
}
