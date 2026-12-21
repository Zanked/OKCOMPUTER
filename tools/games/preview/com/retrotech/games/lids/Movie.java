package com.retrotech.games.lids;

import com.retrotech.games.engine.*;

/** Ролик «Под крышкой»: бот играет мышкой. usage: Movie <ресурсы> <файл со списком звуков> [ru|en]; собирает movie.py */
public final class Movie {
    static Reel r;

    static void lift(int slot) throws Exception {
        r.until(() -> Shots.g.rules().can(slot), 4);
        Shots.g.cam().project(Shots.g.view().x(slot), 0.3F, Shots.g.view().z(slot));
        r.tap(Shots.g.cam().sx, Shots.g.cam().sy);
    }

    /** Найти n пар; miss — перед какой по счёту ошибиться. */
    static void pairs(int n, int miss) throws Exception {
        for (int k = 0; k < n && Shots.g.screen() == Shell.Screen.RUN; k++) {
            if (Shots.g.rules().thief == Rules.Thief.GIGGLE && k % 2 == 0) {
                r.tap(26, 190);
                r.idle(0.7);
            }
            Rules.Lid a = null, b = null;
            for (Rules.Lid l : Shots.g.rules().lids) if (!l.done && !l.open && (a == null || l.id * 7 % 5 > a.id * 7 % 5)) a = l;
            if (a == null) return;
            for (Rules.Lid l : Shots.g.rules().lids) if (!l.done && l != a && (k == miss ? l.dish != a.dish : l.dish == a.dish)) b = l;
            lift(a.slot);
            r.idle(0.12);
            lift(b.slot);
            r.idle(k == miss ? 1.3 : 0.5);
        }
    }

    public static void main(String[] a) throws Exception {
        Shots.open(a[0], a.length < 3 || a[2].equals("ru"), 6);
        Game g = Shots.g;
        r = new Reel(g, Shots.st, Shots.host);
        r.idle(4.5);
        r.tap(240, 248);
        r.until(() -> g.screen() == Shell.Screen.RUN && g.rules().state == Rules.State.RUN, 12);
        pairs(3, -1);
        r.until(() -> g.screen() == Shell.Screen.SUMMARY, 6);
        r.idle(2.4);
        g.jump(4);
        r.aim(300, 250);
        r.until(() -> g.screen() == Shell.Screen.RUN && g.rules().state == Rules.State.RUN, 12);
        pairs(5, 1);
        r.aim(320, 285);
        g.rules().thiefT = 0;
        r.until(() -> g.rules().thief == Rules.Thief.FLEE, 6);
        r.idle(0.6);
        pairs(4, -1);
        r.idle(0.8);
        g.jump(5);
        r.until(() -> g.screen() == Shell.Screen.RUN && g.rules().state == Rules.State.RUN, 12);
        pairs(3, -1);
        r.aim(170, 200);
        r.idle(1);
        r.aim(330, 230);
        r.idle(1.2);
        r.close(a[1]);
    }
}
