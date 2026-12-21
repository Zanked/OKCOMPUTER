package com.retrotech.games.granny;

import com.retrotech.games.engine.*;

/** Ролик «Бабушкиного торта»: бот играет мышкой. usage: Movie <ресурсы> <файл со списком звуков> [ru|en]; собирает movie.py */
public final class Movie {
    static Reel r;

    static void bake(int[] layers) throws Exception {
        for (int f : layers) {
            r.tap(Hud.keyX(f) + 18, Hud.PY + 38);
            r.idle(0.1);
        }
        r.idle(0.35);
        r.tap(Hud.GIVE_X + 40, Hud.PY + 38);
        r.aim(300, 215);
        r.until(() -> Shots.g.rules().state != Rules.State.TASTE, 8);
        r.idle(0.35);
    }

    public static void main(String[] a) throws Exception {
        Shots.open(a[0], a.length < 3 || a[2].equals("ru"), 8);
        Game g = Shots.g;
        r = new Reel(g, Shots.st, Shots.host);
        r.idle(5);
        r.tap(240, 248);
        r.until(() -> g.screen() == Shell.Screen.RUN, 8);
        r.idle(0.8);
        bake(Shots.like(0));
        bake(Shots.like(1));
        bake(g.rules().secret);
        r.until(() -> g.screen() == Shell.Screen.SUMMARY, 8);
        r.idle(2.6);
        g.jump(4);
        r.until(() -> g.screen() == Shell.Screen.RUN, 8);
        g.rules().coins = 120;
        r.tap(328, 104);
        r.tap(453, 72);
        r.idle(0.4);
        bake(Shots.like(1));
        bake(Shots.like(2));
        r.tap(Hud.PEEK_X + 20, Hud.PEEK_Y + 8);
        r.aim(330, 200);
        r.idle(2.2);
        bake(Shots.like(3));
        bake(g.rules().secret);
        r.until(() -> g.screen() == Shell.Screen.SUMMARY, 8);
        r.idle(2);
        r.close(a[1]);
    }
}
