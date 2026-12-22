package com.retrotech.games.bombers;

import com.retrotech.games.bombers.Arena.Mode;
import com.retrotech.games.engine.*;
import java.util.UUID;

/** Запись «Бомберов»: заставка, шапки, битва, остальные режимы и карты, комната с друзьями. usage: movie.py bombers <куда.mp4> */
public final class Movie {
    static Reel r;
    static Game g;
    static double net;
    /** Друзья в комнате: за них думают боты, но ходят они сообщениями серверу, как люди. */
    static final UUID[] PALS = {new UUID(0, 2), new UUID(0, 3)};
    static final String[] NAMES = {"Foxy", "Kotofey"};
    static final int[] SEAT = {-1, -1};
    static final Bot[] BRAIN = new Bot[3];
    static int seq;

    static int think(int who, Match m, int seat, int wit) {
        Bot b = BRAIN[who];
        if (b == null || b.arena() != m.arena) b = BRAIN[who] = new Bot(m.arena, m.arena.cats[seat], wit);
        long keep = m.arena.dice();
        int k = b.think();
        m.arena.dice(keep);
        return k;
    }

    /** Кадр: игра, друзья и сервер; quiet — без записи, чтобы промотать. */
    static void frame(boolean quiet) throws Exception {
        for (net += 1 / 30.0; net >= 0.05; net -= 0.05) {
            Match m = g.link().room == null ? null : Shots.rooms.match(g.link().room.id);
            seq++;
            for (int i = 0; m != null && m.phase == Match.Phase.PLAY && i < 2; i++) if (SEAT[i] >= 0) Shots.rooms.receive(PALS[i], NAMES[i], new Pack(Rooms.C_INPUT).i32(seq).u8(think(i, m, SEAT[i], 2)).done());
            Shots.rooms.tick();
        }
        Match m = g.session().match;
        if (g.screen() == Shell.Screen.RUN && m != null && m.phase == Match.Phase.PLAY) {
            if (g.session().online()) {
                int k = think(2, m, g.session().seat, 2);
                g.session().hold(g.session().seat, Math.min(4, k & 7));
                if ((k & 24) != 0) g.session().press(g.session().seat, k & 24);
            } else Shots.auto(0, 2);
        }
        if (!quiet) {
            r.frame();
            return;
        }
        skip();
        skip();
    }

    /** Шаг игры без картинки и без звука. */
    static void skip() {
        java.util.List<String> log = Shots.host.log;
        int n = log.size();
        Shots.st.off = true;
        g.frame(Shots.st, 300, 350, 1 / 60F);
        for (int i = log.size() - 1; i >= n; i--) if (!log.get(i).contains("MUSIC")) log.remove(i);
    }

    static void play(double sec) throws Exception {
        for (int i = 0; i < sec * 30; i++) frame(false);
    }

    static boolean until(java.util.function.BooleanSupplier ok, double max, boolean quiet) throws Exception {
        for (int i = 0; i < max * 30 && !ok.getAsBoolean(); i++) frame(quiet);
        return ok.getAsBoolean();
    }

    static int crowd() {
        int n = 0;
        for (Arena.Cat c : g.session().match.arena.cats) if (c.here && c.alive) n++;
        return n;
    }

    static void scene(Mode m, int map, double skip, double sec) throws Exception {
        g.jump(m, map, 2, 2, false);
        r.aim(300, 350);
        for (int i = 0; i < skip * 60; i++) {                    // промотать начало без записи
            if (g.session().match.phase == Match.Phase.PLAY) Shots.auto(0, 2);
            skip();
        }
        play(sec);
    }

    public static void main(String[] a) throws Exception {
        boolean ru = a.length < 3 || a[2].equals("ru");
        Shots.open(a[0], ru, 11);
        g = Shots.g;
        Shots.host.numbers.put("fish", 340);
        Shots.host.numbers.put("runs", 0);
        r = new Reel(g, Shots.st, Shots.host);
        play(4.5);
        r.tap(240, 248);
        play(1.6);
        r.tap(135, 290);
        play(0.8);
        r.tap(372, 70);
        play(1.8);
        r.tap(412, 289);
        play(0.6);
        r.tap(410, 290);
        r.aim(300, 350);
        play(17);
        scene(Mode.FISH, 1, 14, 7.5);
        scene(Mode.BATTLE, 2, 22, 7.5);
        scene(Mode.PAINT, 3, 24, 7.5);
        scene(Mode.TEAMS, 4, 18, 7.5);
        g.jump(Mode.RAID, 0, 2, 2, false);                       // «Нашествие»: сразу к боссу
        for (int i = 0; i < 60 * 400 && g.session().match.round < 5; i++) {
            Match m = g.session().match;
            if (m.phase == Match.Phase.PLAY) {
                Shots.auto(0, 2);
                if (m.arena.tick > 30) m.arena.bugs.clear();
            }
            skip();
        }
        play(10);
        // друзья
        g.title();
        Shots.rooms.receive(PALS[0], NAMES[0], new Pack(Rooms.C_CREATE).u8(0).u8(1).u8(2).u8(1).u8(9).done());
        r.tap(240, 248);
        play(0.7);
        r.tap(293, 290);
        play(1.4);
        r.tap(392, 67);
        play(1.2);
        Shots.rooms.receive(PALS[1], NAMES[1], new Pack(Rooms.C_JOIN).i32(1).u8(5).done());
        play(1.6);
        Shots.rooms.receive(PALS[0], NAMES[0], new Pack(Rooms.C_START).done());
        SEAT[0] = 0;
        SEAT[1] = 2;
        r.aim(300, 350);
        until(() -> g.screen() == Shell.Screen.RUN && g.session().match.phase == Match.Phase.PLAY, 12, false);
        play(6);
        until(() -> crowd() <= 2, 150, true);                    // промотать до последней пары
        until(() -> g.session().match.phase == Match.Phase.END, 14, false);
        until(() -> g.session().match.phase == Match.Phase.END, 150, true);
        play(3.8);
        until(() -> g.screen() == Shell.Screen.OVER, 4, false);
        play(4);
        r.close(a[1]);
    }
}
