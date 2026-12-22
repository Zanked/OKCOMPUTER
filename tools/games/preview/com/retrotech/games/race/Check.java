package com.retrotech.games.race;

import com.retrotech.games.engine.*;
import com.retrotech.games.net.Pack;
import com.retrotech.games.race.Race.*;
import java.io.File;
import java.io.FileInputStream;
import java.util.*;

/**
 * Проверки «Кото-ралли»: тексты, кнопки, трассы без дыр, езда ботов, комнаты и сеть с задержками, случайная игра, скорость.
 * usage: run.sh race.Check [texts|buttons|holes|cracks|bots|net|fuzz|speed …]
 */
public final class Check {
    static Model md;
    static final UUID ME = new UUID(0, 1);
    static Rooms rooms;
    static double net;

    static Game make(Host h, long seed) {
        return new Game(md, h, seed);
    }

    /** Подключить игру к серверу понарошку. */
    static void connect(FakeHost h) {
        rooms = new Rooms(new Rooms.Wire() {
            @Override
            public void send(UUID to, byte[] msg) {
                if (to.equals(ME)) h.inbox.add(msg);
            }

            @Override
            public void invite(UUID from, int mode) {}
        }, 7);
        h.server = m -> rooms.receive(ME, "Zanked", m);
    }

    /** Трасса читается в стороне: в проверках ждём её сразу, чтобы всё повторялось. */
    static void settle(Game g) {
        try {
            for (int i = 0; i < 2000 && g.session() != null && g.session().match != null && !g.view().ready(g.session().match.race.course.index); i++) Thread.sleep(1);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    static void frame(Game g, Stage st, double x, double y, float dt) {
        for (net += dt; net >= 0.05; net -= 0.05) if (rooms != null) rooms.tick();
        settle(g);
        g.frame(st, x, y, dt);
    }

    static void frames(Game g, Stage st, float sec) {
        for (float t = 0; t < sec; t += 1 / 30F) frame(g, st, 0, 0, 1 / 30F);
    }

    static void tap(Game g, Stage st, double x, double y) {
        frame(g, st, x, y, 0.03F);
        g.click(x, y);
        frame(g, st, x, y, 0.03F);
    }

    static Match m(Game g) {
        return g.session().match;
    }

    static boolean phase(Game g, Stage st, Match.Phase p, float max) {
        for (float t = 0; t < max; t += 1 / 30F) {
            if (g.screen() == Shell.Screen.RUN && m(g) != null && m(g).phase == p && (p != Match.Phase.RACE || m(g).race.tick > 0) && (!g.session().online() || g.link().loaded() >= 1)) return true;
            frame(g, st, 0, 0, 1 / 30F);
        }
        return false;
    }

    static boolean until(Game g, Stage st, Shell.Screen s, float max) {
        for (float t = 0; t < max && g.screen() != s; t += 1 / 30F) frame(g, st, 0, 0, 1 / 30F);
        return g.screen() == s;
    }

    /** Свой карт — на автопилоте (null — вернуть человеку). */
    static void auto(Game g, int seat, boolean on) {
        Race r = m(g).race;
        r.bots[seat] = on ? new Bot(r, r.karts[seat], 2) : null;
    }

    static void need(boolean ok, String what) {
        Trial.need(ok, what);
    }

    // ------------------------------------------------------------------ тексты
    /** Показать всё, что игра умеет писать. */
    static void tour(Shell shell, Blank st, FakeHost h) {
        Game g = (Game) shell;
        rooms = null;
        tap(g, st, 240, 248);
        frames(g, st, 0.5F);
        tap(g, st, 302, 290);                                    // «С друзьями» без связи
        frames(g, st, 0.3F);
        for (int i = 0; i < 6; i++) {
            tap(g, st, 105, 55 + i * 33);
            for (int k = 0; k < 6; k++) {
                tap(g, st, 241 + k % 3 * 88, 73 + k / 3 * 64);
                for (int t : new int[] {0, 35999}) {
                    h.numbers.put("time." + k, t);
                    h.numbers.put("medal." + k, t > 0 ? 1 + k % 3 : 0);
                    h.numbers.put("best." + i, t * 9);
                    frames(g, st, 0.1F);
                }
            }
            for (int[] p : new int[][] {{263, 185}, {396, 185}, {263, 210}, {396, 210}}) if (i < 5) for (int k = 0; k < 3; k++) tap(g, st, p[0], p[1]);
        }
        h.flag("autogas", false, false);
        for (int f : new int[] {0, 999999}) {
            h.numbers.put("fish", f);
            g.go2(Shell.Screen.GARAGE);
            for (int t = 0; t < 5; t++) {
                g.tab(t);
                for (int i = 0; i < 12; i++) frame(g, st, 254 + i % 4 * 61, 85 + i / 4 * 64, 0.05F);
            }
        }
        for (String p : new String[] {"body", "wheels", "hat", "paint", "coat"}) h.numbers.put("own." + p, 4095);
        for (int t = 0; t < 5; t++) {
            g.tab(t);
            for (int i = 0; i < Game.PRICE[t].length; i++) tap(g, st, 254 + i % 4 * 61, 85 + i / 4 * 64);
        }
        for (int two = 0; two < 2; two++) for (int i = 0; i < 6; i++) {
            Mode mode = Mode.values()[i];
            h.numbers.put("runs", 0);
            g.jump(mode, mode == Mode.CUP ? i % 3 : i, i % 3, 2 + i % 2, two == 1);
            frames(g, st, 2);
            phase(g, st, Match.Phase.RACE, 14);
            for (Kart k : m(g).race.karts) k.safe = 1 << 20;
            for (float t = 0; t < 38 && m(g).phase == Match.Phase.RACE; t += 1 / 30F) {
                Kart k = m(g).race.karts[g.session().seat];
                k.item = t > 26 ? Item.values()[1 + (int) (t * 2) % (Item.values().length - 1)] : Item.NONE;
                k.out = false;
                h.flag("autogas", false, i == 1);
                frame(g, st, 0, 0, 1 / 30F);
            }
            everything(g, st, two == 1);
            if (mode == Mode.CUP && two == 0) {                  // весь кубок до пьедестала
                for (int n = 0; n < 3; n++) {
                    phase(g, st, Match.Phase.RACE, 20);
                    for (int q = 0; q < 6; q++) auto(g, q, true);
                    phase(g, st, Match.Phase.TABLE, 400);
                    frames(g, st, 5);
                    g.hurry();
                    frames(g, st, 1);
                }
                until(g, st, Shell.Screen.OVER, 20);
                frames(g, st, 1);
            }
        }
        for (Mode mode : new Mode[] {Mode.RACE, Mode.FISH, Mode.KNOCK, Mode.BOMB, Mode.TRIAL}) for (int k = 0; k < 2; k++) {
            g.jump(mode, 5, 1, 2, false);                        // заезды до конца: сам и как получится
            phase(g, st, Match.Phase.RACE, 14);
            if (k == 0) auto(g, 0, true);
            boolean end = false;
            for (float t = 0; t < 500 && !end; t += 1 / 30F) {
                end = m(g).phase != Match.Phase.RACE;
                if (m(g).race.karts[0].out && t % 5 < 0.04F) g.hurry();
                frame(g, st, 0, 0, 1 / 30F);
            }
            frames(g, st, 5);
            g.hurry();
            until(g, st, Shell.Screen.OVER, 20);
            frames(g, st, 1);
        }
        for (int medal = 0; medal < 4; medal++) for (int c = 0; c < 6; c++) {
            h.numbers.put("medal." + c, 0);
            g.jump(Mode.TRIAL, c, 1, 3, false);
            phase(g, st, Match.Phase.RACE, 14);
            Race r = m(g).race;
            Kart me = r.karts[0];
            r.tick = medal < 3 ? Game.MEDAL[c][medal] - 60 : 35000;
            for (int i = 2; i <= r.laps; i++) g.lap(me, i);
            frames(g, st, 0.5F);
            me.done = true;
            me.finish = r.tick;
            g.finish(me);
            r.over = true;
            phase(g, st, Match.Phase.TABLE, 3);
            frames(g, st, 1.5F);
            g.hurry();
            until(g, st, Shell.Screen.OVER, 20);
            frames(g, st, 0.5F);
        }
        h.scores.clear();                                        // первый рекорд пустого диска
        h.numbers.put("medal.0", 0);
        g.jump(Mode.TRIAL, 0, 1, 3, false);
        phase(g, st, Match.Phase.RACE, 14);
        auto(g, 0, true);
        until(g, st, Shell.Screen.OVER, 200);
        frames(g, st, 1);
        for (int i = 0; i < 5; i++) h.scores.add(new Host.Score("Zanked", 9000000, 6));
        online(g, st, h);
    }

    /** Все надписи заезда разом: вызываем события сами. */
    private static void everything(Game g, Blank st, boolean two) {
        Race r = m(g).race;
        for (int seat : two ? new int[] {0, 3} : new int[] {0}) {
            Kart k = r.karts[seat], o = r.karts[1];
            for (int i = 0; i < 9; i++) {
                g.trick(k);
                g.boost(k, i);
                g.hurt(k, 1 + i % 4, -1, i > 5);
                g.hurt(o, 1, seat, false);
                frame(g, st, 0, 0, 1 / 30F);
            }
            for (Item i : Item.values()) {
                if (i == Item.NONE) continue;
                g.got(k, i);
                g.use(o, i);
                frame(g, st, 0, 0, 1 / 30F);
            }
            g.pass(o, k);
            g.pass(k, o);
            for (int i = 2; i <= r.laps; i++) {
                g.lap(k, i);
                frames(g, st, 0.5F);
            }
            for (float t = 0; t < 3; t += 1 / 30F) {             // едем не в ту сторону
                k.hurt = 0;
                k.air = false;
                k.h = k.m = r.course.ways[k.way].yaw(k.t) + Trig.PI;
                k.v = 9;
                frame(g, st, 0, 0, 1 / 30F);
            }
            for (int p = 0; p < 6; p++) {
                k.place = p;
                k.done = true;
                g.finish(k);
                g.frame(st, 0, 0, 0.001F);
            }
            k.done = false;
            k.out = true;
            for (int p = 0; p < 6; p++) {
                k.place = p;
                g.out(k);
                g.frame(st, 0, 0, 0.001F);
            }
            frames(g, st, 3);
            k.out = false;
        }
    }

    private static void online(Game g, Blank st, FakeHost h) {
        connect(h);
        g.title();
        g.go2(Shell.Screen.SELECT);
        frames(g, st, 0.4F);
        g.go2(Shell.Screen.LOBBY);
        g.link().heard = false;
        frame(g, st, 0, 0, 0.01F);
        g.link().watch(1);
        frames(g, st, 1);
        for (int i = 0; i < 6; i++) {
            UUID u = new UUID(1, i);
            rooms.receive(u, i == 0 ? "WWWWWWWWWWWWWWWW" : "Котофей_" + i, new Pack(Rooms.C_CREATE).u8(i % 5).u8(i).u8(i % 3).u8(3).i32(i).done());
            if (i == 1) for (int k = 0; k < 5; k++) rooms.receive(new UUID(2, k), "W_" + k, new Pack(Rooms.C_JOIN).i32(2).i32(k).done());
            if (i == 2) rooms.receive(u, "Steve", new Pack(Rooms.C_START).done());
        }
        frames(g, st, 1);
        g.link().join(2, 1);
        frames(g, st, 1);
        g.link().join(99, 1);
        frames(g, st, 1);
        g.link().join(1, 1);                                     // гостем
        frames(g, st, 1);
        for (int k = 0; k < 6; k++) {
            rooms.receive(new UUID(1, 0), "WWWWWWWWWWWWWWWW", new Pack(Rooms.C_SETUP).u8(k % 5).u8(k % 5 == 0 ? k % 3 : k).u8(k % 3).u8(2 + k % 3).done());
            frames(g, st, 0.3F);
        }
        rooms.receive(new UUID(1, 0), "W", new Pack(Rooms.C_SEAT).u8(1).u8(0).done());
        frames(g, st, 1);
        for (int k = 0; k < 11; k++) rooms.receive(new UUID(3, k), "W", new Pack(Rooms.C_CREATE).u8(0).u8(0).u8(0).u8(3).i32(2).done());
        g.link().create(Mode.RACE, 0, 1, 3, 1);
        frames(g, st, 1);
        for (int k = 0; k < 11; k++) rooms.gone(new UUID(3, k));
        for (int i = 0; i < 5; i++) {                            // хозяином
            Mode mode = Mode.values()[i];
            g.link().create(mode, mode == Mode.CUP ? 0 : i, 1, 2, 1);
            frames(g, st, 0.7F);
            g.link().invite();
            g.link().seat(2, 0);
            g.link().seat(3, 0);
            g.link().seat(4, 0);
            g.link().seat(5, 0);
            frames(g, st, 0.4F);
            g.link().seat(1, 0);
            frames(g, st, 0.4F);
            g.link().seat(1, 2);
            rooms.receive(new UUID(1, 5), "W", new Pack(Rooms.C_LEAVE).done());
            rooms.receive(new UUID(1, 5), "WWWWWWWWWWWWWWWW", new Pack(Rooms.C_JOIN).i32(g.link().room.id).i32(1).done());
            frames(g, st, 0.4F);
            g.link().start();
            phase(g, st, Match.Phase.RACE, 14);
            frames(g, st, 1);
            g.go2(Shell.Screen.ROOM);
            frames(g, st, 0.2F);
            g.go2(Shell.Screen.RUN);
            for (float t = 0; t < 2; t += 1 / 30F) g.frame(st, 0, 0, 1 / 30F);      // сервер замолчал
            g.pause();
            frames(g, st, 0.2F);
            g.pauseKey();
            Kart k = m(g).race.karts[g.session().seat];
            k.out = true;                                        // вылетел — смотрим за другими
            frames(g, st, 1);
            k.out = false;
            if (mode != Mode.CUP) until(g, st, Shell.Screen.OVER, 500);
            frames(g, st, 1);
            g.link().leave();
            g.title();
            frames(g, st, 0.3F);
        }
        rooms.receive(new UUID(1, 2), "Steve", new Pack(Rooms.C_START).done());
        g.link().join(3, 1);
        frame(g, st, 0, 0, 0.001F);
        frames(g, st, 0.4F);
        g.title();
        rooms = null;
        h.server = null;
    }

    // ------------------------------------------------------------------ кнопки
    static void buttons(String res) throws Exception {
        FakeHost h = new FakeHost(new File(res + "/lang"), "race", true);
        connect(h);
        Game g = make(h, 9);
        Blank st = new Blank();
        frames(g, st, 1);
        tap(g, st, 240, 248);
        need(g.screen() == Shell.Screen.SELECT, "играть → выбор");
        frames(g, st, 0.5F);
        tap(g, st, 135, 290);
        need(g.screen() == Shell.Screen.GARAGE, "гараж");
        frames(g, st, 0.3F);
        int[] y0 = {80, 82, 80, 80, 80};
        for (int t = 0; t < 5; t++) {
            tap(g, st, 248 + 49 * t, 44);
            int n = Game.PRICE[t].length, dear = 0;
            while (dear < n && Game.PRICE[t][dear] == 0) dear++;
            String key = new String[] {"coat", "body", "wheels", "hat", "paint"}[t];
            if (dear < n) {
                h.numbers.put("fish", 0);
                double bx = 254 + dear % 4 * 61, by = y0[t] + dear / 4 * (t == 1 ? 66 : 62);
                tap(g, st, bx, by);
                need((h.number("own." + key, 0) >> dear & 1) == 0, "без рыбок не покупается: " + key);
                h.numbers.put("fish", 1000);
                tap(g, st, bx, by);
                need((h.number("own." + key, 0) >> dear & 1) == 1 && h.number("fish", 0) == 1000 - Game.PRICE[t][dear], "купить: " + key);
                need(part(g.look(), t) == dear, "купленное сразу стоит: " + key);
            }
            tap(g, st, 254, y0[t]);
            need(part(g.look(), t) == 0, "вернуть бесплатное: " + key);
        }
        tap(g, st, 414, 292);
        need(g.screen() == Shell.Screen.SELECT, "назад из гаража");
        for (int k = 0; k < 6; k++) for (int w = 0; w < (k == 0 ? 3 : 6); w++) {
            if (g.screen() != Shell.Screen.SELECT) g.go2(Shell.Screen.SELECT);
            frames(g, st, 0.5F);
            tap(g, st, 105, 55 + k * 33);
            if (k == 0) tap(g, st, 241 + w * 88, 105);
            else tap(g, st, 241 + w % 3 * 88, 73 + w / 3 * 64);
            tap(g, st, 409, 290);
            frames(g, st, 1);
            need(phase(g, st, Match.Phase.INTRO, 2) && m(g).set.mode().ordinal() == k && m(g).set.map() == w, "заезд: режим " + k + ", трасса " + w);
            g.keyDown('E');                                      // пропустить облёт
            g.keyUp('E');
            frames(g, st, 1);
            need(m(g).phase == Match.Phase.RACE, "облёт пропускается");
            need(phase(g, st, Match.Phase.RACE, 6), "старт");
            Kart c = m(g).race.karts[0];
            c.safe = 1 << 20;
            float x = c.x, z = c.z;
            g.keyDown('W');
            frames(g, st, 1.2F);
            need(Math.hypot(c.x - x, c.z - z) > 5 && c.v > 7, "ехать: режим " + k + ", трасса " + w + ", скорость " + c.v);
            g.keyDown('D');
            frames(g, st, 0.3F);
            need(c.steer > 0.5F, "руль вправо: режим " + k + ", трасса " + w);
            g.keyDown(Keys.SPACE);
            frames(g, st, 0.3F);
            need(c.drift == 1 || c.air || c.hurt != 0 || c.v < 9, "занос вправо: трасса " + w + ", скорость " + c.v);
            g.keyUp(Keys.SPACE);
            g.keyUp('D');
            c.hurt = c.hurtT = 0;
            c.item = Item.NIP;
            c.uses = 1;
            c.roulette = 0;
            g.keyDown('E');
            g.keyUp('E');
            frames(g, st, 0.1F);
            need(c.item == Item.NONE && c.boost > 0, "предмет на E");
            g.keyUp('W');
            tap(g, st, 14, 38);
            need(g.paused(), "пауза");
            int tick = m(g).race.tick;
            frames(g, st, 0.5F);
            need(m(g).race.tick == tick, "на паузе всё стоит");
            tap(g, st, 240, 117);
            need(!g.paused(), "дальше");
            g.pause();
            tap(g, st, 240, 196);
            frames(g, st, 1);
            need(!g.paused() && g.screen() == Shell.Screen.RUN && m(g).steps < 100, "заново");
            g.pause();
            tap(g, st, 240, 222);
            frames(g, st, 1.3F);
            need(g.screen() == Shell.Screen.TITLE, "в меню");
            tap(g, st, 240, 248);
        }
        frames(g, st, 0.5F);
        tap(g, st, 105, 55 + 33);
        tap(g, st, 263, 210);                                    // вдвоём
        tap(g, st, 409, 290);
        need(phase(g, st, Match.Phase.INTRO, 8) && m(g).kinds[3] == 1, "вдвоём за клавиатурой");
        g.hurry();
        need(phase(g, st, Match.Phase.RACE, 9), "старт вдвоём");
        Kart p1 = m(g).race.karts[0], p2 = m(g).race.karts[3];
        float x2 = p2.x, z2 = p2.z, x1 = p1.x, z1 = p1.z;
        g.keyDown(Keys.UP);
        frames(g, st, 1);
        need(Math.hypot(p2.x - x2, p2.z - z2) > 3 && Math.hypot(p1.x - x1, p1.z - z1) < 2.5, "стрелки ведут второго, а не первого");
        p2.item = Item.NIP;
        p2.uses = 1;
        g.keyDown(Keys.ENTER);
        frames(g, st, 0.1F);
        g.keyUp(Keys.UP);
        need(p2.item == Item.NONE, "предмет второго игрока");
        g.title();
        // комнаты
        tap(g, st, 240, 248);
        frames(g, st, 0.5F);
        tap(g, st, 263, 210);
        tap(g, st, 302, 290);
        need(g.screen() == Shell.Screen.LOBBY, "с друзьями");
        frames(g, st, 0.5F);
        tap(g, st, 338, 281);
        frames(g, st, 0.4F);
        need(g.screen() == Shell.Screen.ROOM && g.link().room.hosting(), "создать комнату");
        Mode was = g.link().room.mode;
        tap(g, st, 76, 266);
        frames(g, st, 0.2F);
        need(g.link().room.mode != was, "режим в комнате");
        for (int i = 0; i < 4; i++) {
            int map = g.link().room.map, level = g.link().room.level;
            tap(g, st, 202, 266);
            tap(g, st, 320, 266);
            frames(g, st, 0.2F);
            need(g.link().room.map != map && g.link().room.level != level, "трасса и боты в комнате");
        }
        while (g.link().room.mode != Mode.RACE) {
            tap(g, st, 76, 266);
            frames(g, st, 0.2F);
        }
        int laps = g.link().room.laps;
        tap(g, st, 424, 266);
        frames(g, st, 0.2F);
        need(g.link().room.laps != laps, "круги в комнате");
        UUID a = new UUID(5, 1);
        rooms.receive(a, "Barsik", new Pack(Rooms.C_JOIN).i32(g.link().room.id).i32(3).done());
        frames(g, st, 0.2F);
        int guest = 1;
        while (guest < 6 && g.link().room.kinds[guest] != 1) guest++;
        need(guest < 6 && g.link().room.names[guest].equals("Barsik"), "друг вошёл");
        tap(g, st, 45 + guest * 78, 229);
        frames(g, st, 0.2F);
        need(g.link().room.kinds[guest] == 2, "убрать гостя");
        tap(g, st, 45 + 2 * 78 + 17, 229);
        frames(g, st, 0.2F);
        need(g.link().room.kinds[2] == 0, "убрать бота");
        tap(g, st, 45 + 2 * 78 - 18, 229);
        frames(g, st, 0.2F);
        need(g.link().room.seat == 2, "пересесть");
        tap(g, st, 134, 295);
        need(g.screen() == Shell.Screen.GARAGE, "гараж из комнаты");
        frames(g, st, 0.2F);
        g.escape();
        need(g.screen() == Shell.Screen.ROOM, "назад в комнату");
        rooms.receive(a, "Barsik", new Pack(Rooms.C_JOIN).i32(g.link().room.id).i32(3).done());
        frames(g, st, 0.2F);
        tap(g, st, 391, 295);
        need(phase(g, st, Match.Phase.INTRO, 8) && g.session().online() && g.session().seat == 2, "гонка по сети");
        need(phase(g, st, Match.Phase.RACE, 16), "старт по сети");
        Kart k = m(g).race.karts[2];
        float x = k.x, z = k.z;
        g.keyDown('W');
        frames(g, st, 1.5F);
        need(Math.hypot(k.x - x, k.z - z) > 4, "ехать по сети");
        g.escape();
        need(g.paused(), "меню паузы по сети");
        long steps = m(g).steps;
        frames(g, st, 0.5F);
        need(m(g).steps > steps + 20, "по сети пауза не останавливает гонку");
        tap(g, st, 240, 222);
        frames(g, st, 1.3F);
        need(g.screen() == Shell.Screen.TITLE && g.link().room == null, "выйти из гонки");
        g.escape();
        need(!g.finished(), "Esc на заставке решает программа");
        tap(g, st, 354, 277);
        need(g.finished(), "выход");
        System.out.println("race: все кнопки, гараж, клавиши обоих игроков и комнаты работают");
    }

    private static int part(int look, int tab) {
        return switch (tab) {
            case 0 -> Look.coat(look);
            case 1 -> Look.body(look);
            case 2 -> Look.wheels(look);
            case 3 -> Look.hat(look);
            default -> Look.paint(look);
        };
    }

    // ------------------------------------------------------------------ трассы без дыр
    /** Проехать камерой каждую трассу и каждую срезку: нигде не должно быть непрокрашенного места. */
    static void holes(String res) throws Exception {
        FakeHost h = new FakeHost(new File(res + "/lang"), "race", true);
        SoftStage st = new SoftStage(md, new File(res + "/textures/race/scene.png"), new File(res + "/textures/ui.png"));
        View v = new View(md, h);
        for (int c = 0; c < 6; c++) {
            while (!v.ready(c)) Thread.sleep(2);
            v.reset();
            int[] looks = new int[6];
            for (int i = 0; i < 6; i++) looks[i] = Look.of(i, i, i, 0, i);
            Session.Local s = new Session.Local(new Match.Setup(Mode.RACE, c, new byte[] {2, 0, 0, 0, 0, 0}, looks, 1, 3, 9), new int[0], new Race.Events() {});
            Race r = s.match.race;
            while (r.tick < 30) s.advance(1 / 60F);
            Kart k = r.karts[0];
            int shots = 0, bad = 0, parts = 0, tris = 0;
            for (int w = 0; w < r.course.ways.length; w++) {
                Course.Way way = r.course.ways[w];
                for (float d = 1; d < way.len - 1; d += 3.1F) for (int side = -1; side <= 1; side += 2) {
                    float t = d / way.ds;
                    k.way = w;
                    k.t = t;
                    k.lat = side * way.hw[way.at(Math.round(t))] * 0.7F;
                    k.x = way.px(t, k.lat);
                    k.z = way.pz(t, k.lat);
                    k.y = Math.max(way.mix(way.y, t), r.course.ground(w, t, k.lat));
                    k.h = k.m = way.yaw(t) + side * 0.25F;
                    k.v = 16;
                    k.air = false;
                    k.hurt = 0;
                    k.remember();
                    Cam cam = new Cam();
                    Session.Pose p = new Session.Pose();
                    Session.blend(k, 1, p);
                    Chase e = new Chase();
                    e.behind = shots % 5 == 4;
                    e.follow(cam, p, k, r.course, v.world().far, 1 / 60F, 0);
                    v.draw(st, cam, s, looks, true);
                    st.end();
                    int n = 0;
                    for (int q : st.rgb) if (q == 0xFFFF00FF) n++;
                    if (n > 0) {
                        if (bad++ < 3) {
                            System.out.println("  дыра " + n + " точек: " + Course.IDS[c] + ", линия " + w + ", метр " + d + ", сторона " + side);
                            st.save("/tmp/hole_" + Course.IDS[c] + "_" + bad + ".png", 2);
                        }
                    }
                    shots++;
                    parts = Math.max(parts, st.parts);
                    tris = Math.max(tris, st.tris);
                }
            }
            System.out.println("race: " + Course.IDS[c] + " — кадров " + shots + ", с дырами " + bad + ", деталей до " + parts + ", треугольников до " + tris);
            need(bad == 0, "трасса без дыр: " + Course.IDS[c]);
        }
    }

    static void cracks(String res) throws Exception {
        FakeHost h = new FakeHost(new File(res + "/lang"), "race", true);
        SoftStage st = new SoftStage(md, new File(res + "/textures/race/scene.png"), new File(res + "/textures/ui.png"));
        View v = new View(md, h);
        for (int c = 0; c < 6; c++) {
            while (!v.ready(c)) Thread.sleep(2);
            v.reset();
            int blue = v.world().sky;
            st.skip = id -> id == blue;                              // без неба щели между кусками видно сразу
            st.hunt = true;
            st.top = 150;
            int[] looks = new int[6];
            for (int i = 0; i < 6; i++) looks[i] = Look.of(i, i, i, 0, i);
            Session.Local s = new Session.Local(new Match.Setup(Mode.RACE, c, new byte[] {2, 0, 0, 0, 0, 0}, looks, 1, 3, 9), new int[0], new Race.Events() {});
            Race r = s.match.race;
            while (r.tick < 30) s.advance(1 / 60F);
            Kart k = r.karts[0];
            int shots = 0, bad = 0, parts = 0, tris = 0;
            for (int w = 0; w < r.course.ways.length; w++) {
                Course.Way way = r.course.ways[w];
                for (float d = 1; d < way.len - 1; d += 3.1F) for (int side = -1; side <= 1; side += 2) {
                    float t = d / way.ds;
                    k.way = w;
                    k.t = t;
                    k.lat = side * way.hw[way.at(Math.round(t))] * 0.7F;
                    k.x = way.px(t, k.lat);
                    k.z = way.pz(t, k.lat);
                    k.y = Math.max(way.mix(way.y, t), r.course.ground(w, t, k.lat));
                    k.h = k.m = way.yaw(t) + side * 0.25F;
                    k.v = 16;
                    k.air = false;
                    k.hurt = 0;
                    k.remember();
                    Cam cam = new Cam();
                    Session.Pose p = new Session.Pose();
                    Session.blend(k, 1, p);
                    Chase e = new Chase();
                    e.behind = shots % 5 == 4;
                    e.follow(cam, p, k, r.course, v.world().far, 1 / 60F, 0);
                    v.draw(st, cam, s, looks, true);
                    st.end();
                    int n = st.cracks;
                    if (n > 2) {
                        if (bad++ < 3) {
                            System.out.println("  щель " + n + " точек: " + Course.IDS[c] + ", линия " + w + ", метр " + d + ", сторона " + side);
                            st.save("/tmp/crack_" + Course.IDS[c] + "_" + bad + ".png", 2);
                        }
                    }
                    shots++;
                    parts = Math.max(parts, st.parts);
                    tris = Math.max(tris, st.tris);
                }
            }
            System.out.println("race: " + Course.IDS[c] + " — кадров " + shots + ", со щелями " + bad + ", деталей до " + parts + ", треугольников до " + tris);
        }
    }

    // ------------------------------------------------------------------ боты
    /** Боты доезжают на всех трассах, никто не застревает, сильные быстрее слабых, повтор совпадает шаг в шаг. */
    static void bots() {
        for (int c = 0; c < 6; c++) {
            StringBuilder o = new StringBuilder("race: " + Course.IDS[c] + " — круг победителя: ");
            double prev = 1e9;
            for (int level = 0; level < 3; level++) {
                double first = 0, spread = 0;
                int n = 24, falls = 0;
                for (int seed = 0; seed < n; seed++) {
                    int[] looks = Look.cast(new int[] {-1, -1, -1, -1, -1, -1}, new Random(seed));
                    Match a = new Match(new Match.Setup(Mode.RACE, c, new byte[] {2, 2, 2, 2, 2, 2}, looks, level, 2, seed * 77L + c), Race.QUIET);
                    byte[] in = new byte[6];
                    int stuck = 0;
                    int[] idle = new int[6];
                    while (a.phase != Match.Phase.TABLE) {
                        a.step(in, true);
                        for (Kart k : a.race.karts) {
                            idle[k.seat] = a.race.tick < 240 || k.done || k.out || k.hurt != 0 || k.vac > 0 || k.tube || k.v > 6 ? 0 : idle[k.seat] + 1;
                            need(idle[k.seat] < 120, "никто не топчется на месте: " + Course.IDS[c] + ", линия " + k.way + ", метр " + k.t * a.race.course.ways[k.way].ds + ", отступ " + k.lat + ", зерно " + seed);
                            if (k.hurt == Kart.FALL && k.hurtT == Race.BACK_T - 1) falls++;
                            if (!Float.isFinite(k.x + k.y + k.z + k.v + k.h)) throw new IllegalStateException("карт улетел в никуда");
                        }
                        need(++stuck < 60 * 400, "заезд ботов кончается: " + Course.IDS[c]);
                    }
                    int laps = a.race.laps;
                    for (int q : a.race.order) need(a.race.karts[q].done || a.race.karts[q].prog > a.race.course.len * (laps - 1) * 0.6, "бот проехал почти всё: " + Course.IDS[c]);
                    first += a.race.karts[a.race.order[0]].finish / 60.0 / laps / n;
                    spread += (a.race.karts[a.race.order[0]].prog - a.race.karts[a.race.order[4]].prog) / n;
                }
                o.append(String.format(Locale.ROOT, "%.1f с (пятый позади на %.0f м, падений %.1f)  ", first, spread, falls / (double) n));
                need(first < prev, "сильные боты быстрее: " + Course.IDS[c]);
                prev = first;
            }
            System.out.println(o);
        }
        for (int i = 0; i < 12; i++) {                           // одинаковый ввод — одинаковая гонка
            Match.Setup s = new Match.Setup(Mode.values()[i % 5], i % 3, new byte[] {1, 2, 2, 1, 2, 2}, new int[] {1, 2, 3, 4, 5, 6}, i % 3, 2, i);
            Match a = new Match(s, Race.QUIET), b = new Match(s, Race.QUIET);
            Random r = new Random(i);
            byte[] in = new byte[6];
            for (int t = 0; t < 9000 && !a.over(); t++) {
                if (t % 9 == 0) for (int k = 0; k < 6; k++) in[k] = (byte) (r.nextInt(4) == 0 ? r.nextInt(128) : Race.GAS);
                a.step(in, t % 3 == 0);
                b.step(in, t % 3 == 0);
                if (t % 60 == 0 && a.hash() != b.hash()) throw new IllegalStateException("две одинаковые игры разошлись");
            }
        }
        System.out.println("race: одинаковый ввод даёт одну и ту же гонку");
    }

    // ------------------------------------------------------------------ сеть
    /** Провод с задержкой: письма приходят по порядку, иногда с опозданием. */
    private static final class Line {
        final ArrayDeque<Object[]> q = new ArrayDeque<>();
        final double base, jitter;
        final Random r;
        double last;

        Line(double base, double jitter, Random r) {
            this.base = base;
            this.jitter = jitter;
            this.r = r;
        }

        void put(double t, byte[] m) {
            last = Math.max(last, t + base + (r.nextInt(40) == 0 ? jitter * 4 : r.nextDouble() * jitter));
            q.add(new Object[] {last, m});
        }

        byte[] get(double t) {
            return q.isEmpty() || (double) q.peek()[0] > t ? null : (byte[]) q.poll()[1];
        }
    }

    /** Сервер и пять игроков с разной частотой кадров: входят и выходят посреди гонки, шлют мусор. Расхождений быть не должно. */
    static void network(int games) {
        double[][] nets = {{0.002, 0.003}, {0.04, 0.03}, {0.09, 0.06}, {0.16, 0.10}};
        double[] fps = {1 / 144.0, 1 / 60.0, 1 / 30.0, 1 / 200.0, 1 / 75.0};
        for (double[] lag : nets) {
            Random r = new Random(5);
            int des = 0, started = 0, late = 0, jumps = 0, frames = 0;
            for (int g = 0; g < games; g++) {
                Map<UUID, Line> down = new HashMap<>(), up = new HashMap<>();
                double[] now = {0};
                Rooms rooms = new Rooms(new Rooms.Wire() {
                    @Override
                    public void send(UUID to, byte[] m) {
                        down.get(to).put(now[0], m);
                    }

                    @Override
                    public void invite(UUID from, int mode) {}
                }, g * 13 + 1);
                int n = 5;
                UUID[] id = new UUID[n];
                Link[] link = new Link[n];
                double[] next = new double[n], think = new double[n];
                float[] lx = new float[n], lz = new float[n];
                Object[] was = new Object[n];
                for (int i = 0; i < n; i++) {
                    id[i] = new UUID(g, i);
                    Line a = new Line(lag[0], lag[1], new Random(r.nextLong())), b = new Line(lag[0], lag[1], new Random(r.nextLong()));
                    down.put(id[i], a);
                    up.put(id[i], b);
                    link[i] = new Link(m -> b.put(now[0], m), () -> a.get(now[0]), new Race.Events() {});
                }
                link[0].create(Mode.values()[g % 5], g % 5 == 0 ? g % 3 : r.nextInt(6), g % 3, 2, Look.of(1, 2, 3, 4, 5));
                double tick = 0;
                while (now[0] < 100) {
                    double t = tick;
                    for (double q : next) t = Math.min(t, q);
                    now[0] = t;
                    if (tick <= t) {
                        for (int i = 0; i < n; i++) for (byte[] m; (m = up.get(id[i]).get(t)) != null; ) rooms.receive(id[i], "Игрок" + i, m);
                        if (r.nextInt(50) == 0) {
                            byte[] junk = new byte[1 + r.nextInt(70)];
                            r.nextBytes(junk);
                            if (junk[0] != Rooms.C_LEAVE && junk[0] != Rooms.C_START) rooms.receive(id[4], "Мусор", junk);
                        }
                        rooms.tick();
                        tick += r.nextInt(2000) == 0 ? 0.05 + r.nextDouble() * 0.4 : 0.05;
                    }
                    for (int i = 0; i < n; i++) {
                        if (next[i] > t) continue;
                        float dt = (float) fps[i];
                        next[i] += fps[i];
                        Link k = link[i];
                        k.poll();
                        if (k.started) {
                            k.started = false;
                            started++;
                            if (k.loaded() < 1) late++;
                        }
                        if (k.match != null) {
                            if (think[i] < t && k.loaded() >= 1) {
                                think[i] = t + 0.05;
                                Match m = k.match;
                                if (m.phase == Match.Phase.RACE) k.hold(k.seat, m.race.tick > 0 ? wheel(m.race, k) : m.race.tick > -50 ? Race.GAS : 0);
                                if (r.nextInt(m.phase == Match.Phase.RACE ? 60 : 20) == 0) k.press(k.seat, Race.USE);
                            }
                            k.advance(dt);
                            Session.Pose p = new Session.Pose();
                            k.pose(k.seat, p);
                            Kart c = k.kart(k.seat);
                            if (k.match.phase == Match.Phase.RACE && k.match.race.tick > 5 && c.hurt != Kart.FALL && !c.out && k.loaded() >= 1) {
                                if (was[i] == k.match.race && Math.hypot(p.x - lx[i], p.z - lz[i]) > Math.max(6, Math.abs(c.v)) * dt * 3 + 0.35) jumps++;
                                was[i] = k.match.race;
                                frames++;
                            } else was[i] = null;
                            lx[i] = p.x;
                            lz[i] = p.z;
                        }
                        if (k.room != null && !k.room.playing && k.room.hosting() && r.nextInt(200) == 0) k.start();
                        if (k.room == null && r.nextInt(120) == 0) {
                            if (k.list.isEmpty()) k.watch(1);
                            else k.join(k.list.get(r.nextInt(k.list.size())).id(), Look.of(i, i, i, i, i));
                        }
                        if (k.room != null && r.nextInt(12000) == 0) k.leave();
                        if (k.room != null && r.nextInt(900) == 0) {
                            if (r.nextBoolean()) k.move(r.nextInt(6));
                            else if (k.room.hosting()) k.seat(r.nextInt(6), r.nextInt(2) * 2);
                        }
                    }
                }
                for (Link k : link) des += k.desyncs;
            }
            System.out.printf(Locale.ROOT, "race: сеть %.0f–%.0f мс — игр %d, входов %d (посреди гонки %d), расхождений %d, заметных рывков своего карта %d на %d кадров%n", lag[0] * 1000, (lag[0] + lag[1]) * 1000, games, started, late, des, jumps, frames);
            need(des == 0, "все видят одну и ту же гонку");
        }
    }

    /** Простой водитель: к точке на гоночной линии впереди. */
    private static int wheel(Race r, Link l) {
        Kart k = l.kart(l.seat);
        Course.Way w = r.course.ways[k.way];
        float t = k.t + 7 / w.ds;
        t = w.closed ? w.wrap(t) : Math.min(w.n - 1, t);
        float dx = w.px(t, w.mix(w.line, t)) - k.x, dz = w.pz(t, w.mix(w.line, t)) - k.z, a = Trig.turn(k.h, (float) Math.atan2(-dx, -dz));
        return Race.GAS | (a > 0.06F ? Race.LEFT : a < -0.06F ? Race.RIGHT : 0) | (Math.abs(a) > 0.35F ? Race.DRIFT : 0);
    }

    // ------------------------------------------------------------------ случайная игра
    /** Случайные клавиши и клики, случайные гости в комнатах: ничего не падает, гонка не расходится с сервером. */
    static void fuzz(String res, int frames) throws Exception {
        int[] keys = {'W', 'W', 'W', 'A', 'D', 'S', ' ', ' ', 'E', 'Q', 'C', Keys.LEFT, Keys.RIGHT, Keys.UP, Keys.UP, Keys.DOWN, Keys.ENTER, Keys.TAB, 'P', 'M', 344, 345, 340};
        Set<String> seen = new TreeSet<>();
        FakeHost h = null;
        Game g = null;
        Random r = new Random(77);
        Blank st = new Blank();
        double mx = 0, my = 0;
        int des = 0, online = 0;
        for (int i = 0; i < frames; i++) {
            if (i % 40000 == 0 || g.finished()) {
                if (g != null) {
                    des += g.link().desyncs;
                    g.leave();
                }
                h = new FakeHost(new File(res + "/lang"), "race", r.nextBoolean());
                h.numbers.put("fish", r.nextInt(900));
                connect(h);
                g = make(h, r.nextLong());
            }
            if (r.nextInt(12) == 0) {
                mx = r.nextInt(480);
                my = r.nextInt(320);
            }
            int k = keys[r.nextInt(keys.length)];
            if (r.nextInt(5) == 0) g.keyDown(k);
            if (r.nextInt(6) == 0) g.keyUp(k);
            if (r.nextInt(25) == 0) g.click(mx, my);
            if (r.nextInt(1500) == 0) g.escape();
            if (r.nextInt(4000) == 0) g.jump(Mode.values()[r.nextInt(6)], r.nextInt(3), r.nextInt(3), 2 + r.nextInt(2), r.nextBoolean());
            if (r.nextInt(3000) == 0) {
                if (g.link().room == null) g.link().create(Mode.values()[r.nextInt(5)], r.nextInt(3), r.nextInt(3), 2, r.nextInt(1 << 18));
                else g.link().start();
            }
            if (r.nextInt(300) == 0) {
                UUID u = new UUID(9, r.nextInt(6));
                Pack p = switch (r.nextInt(7)) {
                    case 0 -> new Pack(Rooms.C_CREATE).u8(r.nextInt(5)).u8(r.nextInt(6)).u8(r.nextInt(3)).u8(2).i32(r.nextInt());
                    case 1, 2, 3 -> new Pack(Rooms.C_JOIN).i32(1 + r.nextInt(12)).i32(r.nextInt());
                    case 4 -> new Pack(Rooms.C_LEAVE);
                    case 5 -> new Pack(Rooms.C_START);
                    default -> new Pack(Rooms.C_SEAT).u8(r.nextInt(7)).u8(r.nextInt(3));
                };
                rooms.receive(u, "Гость", p.done());
            }
            frame(g, st, r.nextInt(50) == 0 ? -999 : mx, my, r.nextInt(400) == 0 ? 0.25F : 0.008F + r.nextFloat() * 0.03F);
            seen.add(g.screen().name());
            if (g.screen() == Shell.Screen.RUN && g.session().online()) online++;
            Match m = m(g);
            if (m == null) continue;
            for (Kart q : m.race.karts) {
                Session.Pose p = new Session.Pose();
                g.session().pose(q.seat, p);
                if (!Float.isFinite(p.x + p.y + p.z + p.h) || Math.abs(p.x) > 400 || Math.abs(p.z) > 400 || p.y > 60 || p.y < -80) throw new IllegalStateException("карт улетел: " + p.x + " " + p.y + " " + p.z);
            }
            if (m.race.shots.size() > 60 || m.race.puddles.size() > 90) throw new IllegalStateException("разрослось: " + m.race.shots.size() + " " + m.race.puddles.size());
        }
        des += g.link().desyncs;
        need(des == 0, "гонки разошлись с сервером: " + des);
        System.out.println("race: " + frames + " случайных кадров без падений (по сети " + online + "), экраны " + seen);
    }

    static void speeds(String res) throws Exception {
        rooms = null;
        FakeHost h = new FakeHost(new File(res + "/lang"), "race", true);
        for (int i = 0; i < 7; i++) {
            Mode m = i == 6 ? Mode.RACE : Mode.values()[i];
            boolean two = i == 6;
            int map = m == Mode.CUP ? 0 : i % 6;
            Game g = make(h, 4);
            g.jump(m, map, 2, 5, two);
            settle(g);
            Trial.speed("race " + (two ? "вдвоём" : m), g, new Blank(), () -> {
                if (g.screen() != Shell.Screen.RUN) g.jump(m, map, 2, 5, two);
                settle(g);
            });
        }
    }

    public static void main(String[] a) throws Exception {
        md = Model.read(new FileInputStream(a[0] + "/race/race.bin"));
        Set<String> what = new HashSet<>(Arrays.asList(a).subList(1, a.length));
        boolean all = what.isEmpty();
        long t0 = System.nanoTime();
        if (all || what.contains("texts")) Trial.texts(a[0], "race", Check::make, Check::tour);
        if (all || what.contains("buttons")) buttons(a[0]);
        if (all || what.contains("holes")) holes(a[0]);
        if (what.contains("cracks")) cracks(a[0]);
        if (all || what.contains("bots")) bots();
        if (all || what.contains("net")) network(all ? 10 : 30);
        if (all || what.contains("fuzz")) fuzz(a[0], all ? 400_000 : 1_000_000);
        if (all || what.contains("speed")) speeds(a[0]);
        System.out.printf("race: проверено за %.0f с%n", (System.nanoTime() - t0) / 1e9);
        System.exit(0);
    }
}
