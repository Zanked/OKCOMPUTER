package com.retrotech.games.courier;

import com.retrotech.games.courier.Rules.Mode;
import com.retrotech.games.courier.Rules.World;
import com.retrotech.games.engine.*;

/** Запись «Котика-курьера»: заставка, выбор, доставка, портал, погоня и рыбный дождь. usage: movie.py courier <куда.mp4> */
public final class Movie {
    static Reel r;
    static Game g;
    static final Pilot pilot = new Pilot();

    static void ride(double sec) throws Exception {
        for (int i = 0; i < sec * 30; i++) {
            if (g.screen() == Shell.Screen.RUN) {
                pilot.drive(g.rules(), 1 / 30F);
                g.rules().hearts = Math.max(g.rules().hearts, 1);
            }
            r.frame();
        }
    }

    static void start(Mode m, World w, int level, double x) throws Exception {
        g.jump(m, w, level);
        r.aim(x, 330);
        r.until(() -> g.screen() == Shell.Screen.RUN, 8);
    }

    public static void main(String[] a) throws Exception {
        Shots.open(a[0], a.length < 3 || a[2].equals("ru"), 21);
        g = Shots.g;
        Shots.host.numbers.put("fish", 340);
        r = new Reel(g, Shots.st, Shots.host);
        r.idle(4);
        r.tap(240, 248);
        r.idle(1.2);
        r.tap(170, 288);
        r.idle(1.0);
        r.tap(190, 100);
        r.idle(1.4);
        r.tap(400, 288);
        r.idle(0.5);
        r.tap(390, 288);
        r.aim(300, 350);
        r.until(() -> g.screen() == Shell.Screen.RUN, 9);
        ride(24);
        g.jump(Mode.ENDLESS, World.CITY, 1);
        r.until(() -> g.screen() == Shell.Screen.RUN, 9);
        g.rules().way = 485;
        ride(20);
        g.jump(Mode.ORDERS, World.CITY, 3);
        r.until(() -> g.screen() == Shell.Screen.RUN, 9);
        ride(18);
        g.jump(Mode.CHASE, World.SEA, 1);
        r.until(() -> g.screen() == Shell.Screen.RUN, 9);
        g.rules().gap = 0.42F;
        ride(14);
        g.jump(Mode.FISHING, World.NEON, 1);
        r.until(() -> g.screen() == Shell.Screen.RUN, 9);
        g.rules().time = 13;
        ride(20);
        r.close(a[1]);
    }
}
