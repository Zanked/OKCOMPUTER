package com.retrotech.games.race;

import com.retrotech.games.engine.*;
import com.retrotech.games.net.Pack;
import com.retrotech.games.race.Course.Hazard;
import com.retrotech.games.race.Race.*;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Запись «Кото-ралли»: заставка, гараж, старт, все трассы в деле, вдвоём, комната с друзьями и пьедестал. usage: movie.py race <куда.mp4> */
public final class Movie {
    static Reel r;
    static Game g;
    static double net;
    /** Друзья в комнате: за них думают боты, но едут они сообщениями серверу, как люди. */
    static final UUID[] PALS = {new UUID(0, 2), new UUID(0, 3)};
    static final String[] NAMES = {"Foxy", "Kotofey"};
    static final int[] SEAT = {-1, -1};
    static final Bot[] BRAIN = new Bot[3];
    static int seq;

    static Race race() {
        return g.session().match.race;
    }

    static boolean driving() {
        return g.screen() == Shell.Screen.RUN && g.session().match != null && g.session().match.phase == Match.Phase.RACE && race().tick > 0;
    }

    /** Что нажал бы бот на этом месте; случайные числа гонки не тратим. */
    static int think(int who, Match m, int seat) {
        Race q = m.race;
        long keep = q.dice();
        if (BRAIN[who] == null || !BRAIN[who].of(q)) BRAIN[who] = new Bot(q, q.karts[seat], 2);
        int k = q.tick > 0 ? BRAIN[who].think() : BRAIN[who].ready(q.tick);
        q.dice(keep);
        return k;
    }

    static void pals() {
        for (net += 1 / 60.0; net >= 0.05; net -= 0.05) {
            Match m = g.link().room == null ? null : Shots.rooms.match(g.link().room.id);
            seq++;
            for (int i = 0; m != null && m.phase == Match.Phase.RACE && i < 2; i++) if (SEAT[i] >= 0) Shots.rooms.receive(PALS[i], NAMES[i], new Pack(Rooms.C_INPUT).i32(seq).u8(think(i, m, SEAT[i])).done());
            Shots.rooms.tick();
        }
    }

    /** За нас едет бот: на своей гонке — вместо человека, по сети — нажатиями. */
    static void drive() {
        if (g.screen() != Shell.Screen.RUN || g.session().match == null) return;
        if (g.session().online()) {
            if (g.session().match.phase != Match.Phase.RACE) return;
            int k = think(2, g.session().match, g.session().seat);
            g.session().hold(g.session().seat, k & Race.HELD);
            if ((k & ~Race.HELD) != 0) g.session().press(g.session().seat, k & ~Race.HELD);
            return;
        }
        Shots.auto(0, 2);
        if (g.session().match.set.kinds()[3] == 1) Shots.auto(3, 2);
    }

    static void frame() throws Exception {
        Shots.settle();
        drive();
        pals();
        pals();
        r.frame();
    }

    /** Шаг игры без картинки и без звука. */
    static void skip() throws Exception {
        java.util.List<String> log = Shots.host.log;
        int n = log.size();
        double now = Shots.host.now;
        Shots.settle();
        drive();
        pals();
        Shots.st.off = true;
        g.frame(Shots.st, r.cx, r.cy, 1 / 60F);
        for (int i = log.size() - 1; i >= n; i--) if (!log.get(i).contains("MUSIC")) log.remove(i);
        Shots.host.now = now;
    }

    static void play(double sec) throws Exception {
        for (int i = 0; i < sec * 30; i++) frame();
    }

    static boolean until(BooleanSupplier ok, double max, boolean quiet) throws Exception {
        for (int i = 0; i < max * (quiet ? 60 : 30) && !ok.getAsBoolean(); i++) if (quiet) skip();
        else frame();
        return ok.getAsBoolean();
    }

    /** Впереди своего карта препятствие этого вида и как раз в деле. */
    static boolean danger(int kind) {
        Kart k = race().karts[0];
        if (k.hurt != 0 || k.out) return false;
        for (Hazard h : race().course.hazards) {
            Course.Way w = race().course.ways[h.way];
            float d = h.s(race().tick) - k.t * w.ds;
            if (h.kind != kind || h.way != k.way || d < 9 || d > 17 || !h.here(race().tick)) continue;
            int c = h.clock(race().tick);
            if (h.type != Hazard.SLAM || c > Hazard.WARN - 55 && c < Hazard.WARN - 10) return true;
        }
        return false;
    }

    /** Сколько соперников рядом со своим картом. */
    static int crowd(float far) {
        int n = 0;
        Kart k = race().karts[0];
        for (Kart o : race().karts) if (o != k && o.here && !o.out && Math.hypot(o.x - k.x, o.z - k.z) < far) n++;
        return n;
    }

    static void scene(Mode m, int map, double skip, BooleanSupplier when, double sec) throws Exception {
        g.jump(m, map, 2, 3, false);
        r.aim(300, 350);
        until(() -> driving() && race().tick > skip * 60, 60, true);
        if (when != null) until(when, 60, true);
        play(sec);
    }

    public static void main(String[] a) throws Exception {
        boolean ru = a.length < 3 || a[2].equals("ru");
        Shots.open(a[0], ru, 21);
        g = Shots.g;
        Shots.host.numbers.put("fish", 540);
        Shots.host.numbers.put("runs", 3);
        r = new Reel(g, Shots.st, Shots.host);
        play(3.4);
        r.tap(240, 248);
        play(0.8);
        r.tap(135, 290);
        play(0.5);
        r.tap(248 + 49, 44);                                     // кузов
        r.aim(254 + 183, 85);
        play(0.8);
        r.aim(254, 85 + 66);
        play(0.9);
        r.tap(248 + 98, 44);                                     // колёса
        r.tap(254 + 61, 80);
        play(0.7);
        r.tap(248 + 147, 44);                                    // шапка
        r.tap(254 + 183, 142);
        play(1.1);
        r.tap(414, 292);
        r.aim(300, 350);
        do {                                                     // старт из хвоста: веселее обгонять
            g.jump(Mode.RACE, 0, 2, 3, false);
            until(() -> g.session().match.phase == Match.Phase.RACE && race().tick > -175, 20, true);
        } while (race().karts[0].place < 4);
        play(15);
        scene(Mode.RACE, 1, 14, () -> danger(2) && crowd(16) > 1, 6);        // лапа
        scene(Mode.KNOCK, 2, 12, () -> danger(3) && crowd(16) > 1, 5.5);     // снежный ком
        scene(Mode.FISH, 3, 16, () -> danger(4), 6);                         // поезд
        scene(Mode.BOMB, 4, 12, () -> race().holder == 0 && race().fuse < 6 * 60 && race().fuse > 4 * 60, 7.5);
        scene(Mode.RACE, 5, 6, () -> race().karts[0].tube && race().karts[0].place < 5, 5.5);        // кротовая нора
        g.jump(Mode.RACE, 2, 2, 3, true);                        // вдвоём
        until(() -> driving() && race().tick > 7 * 60 && race().karts[0].place < 4 && race().karts[3].drift != 0, 60, true);
        play(5.5);
        // друзья
        g.title();
        Shots.rooms.receive(PALS[0], NAMES[0], new Pack(Rooms.C_CREATE).u8(1).u8(4).u8(0).u8(2).i32(Look.of(1, 6, 4, 7, 9)).done());
        r.tap(240, 248);
        play(0.5);
        r.tap(302, 290);
        play(0.8);
        r.tap(392, 67);
        play(0.8);
        Shots.rooms.receive(PALS[1], NAMES[1], new Pack(Rooms.C_JOIN).i32(1).i32(Look.of(4, 2, 2, 5, 2)).done());
        play(1.3);
        Shots.rooms.receive(PALS[0], NAMES[0], new Pack(Rooms.C_START).done());
        SEAT[0] = 0;
        until(() -> g.link().room != null && g.link().room.names[1] != null, 1, false);
        for (int i = 0; i < 6; i++) if (NAMES[1].equals(g.link().room.names[i])) SEAT[1] = i;
        r.aim(300, 350);
        until(() -> g.screen() == Shell.Screen.RUN && g.session().match.phase == Match.Phase.INTRO, 3, true);
        until(() -> driving() && race().tick > 7 * 60, 30, true);
        play(5.5);
        g.title();                                               // победный финиш
        do {
            g.jump(Mode.RACE, 0, 1, 2, false);
            until(() -> driving() && race().karts[0].prog > race().course.len * race().laps - 42, 200, true);
        } while (race().karts[0].place > 0 || crowd(20) < 1);
        until(() -> race().karts[0].done, 6, false);
        play(2.6);
        until(() -> g.screen() == Shell.Screen.OVER, 90, true);
        play(5);
        r.close(a[1]);
        System.exit(0);
    }
}
