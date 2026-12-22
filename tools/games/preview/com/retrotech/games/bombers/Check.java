package com.retrotech.games.bombers;

import com.retrotech.games.bombers.Arena.Cat;
import com.retrotech.games.bombers.Arena.Mode;
import com.retrotech.games.engine.*;
import java.io.File;
import java.io.FileInputStream;
import java.util.*;

/** Проверки «Бомберов»: тексты, кнопки, комнаты, случайная игра с сервером понарошку, скорость. usage: run.sh bombers.Check */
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

    static void frame(Game g, Blank st, double x, double y, float dt) {
        for (net += dt; net >= 0.05; net -= 0.05) if (rooms != null) rooms.tick();
        g.frame(st, x, y, dt);
    }

    static void frames(Game g, Blank st, float sec) {
        for (float t = 0; t < sec; t += 1 / 30F) frame(g, st, 0, 0, 1 / 30F);
    }

    static void tap(Game g, Blank st, double x, double y) {
        frame(g, st, x, y, 0.03F);
        g.click(x, y);
        frame(g, st, x, y, 0.03F);
    }

    static Match m(Game g) {
        return g.session().match;
    }

    static boolean phase(Game g, Blank st, Match.Phase p, float max) {
        for (float t = 0; t < max; t += 1 / 30F) {
            if (g.screen() == Shell.Screen.RUN && m(g) != null && m(g).phase == p && (!g.session().online() || g.link().loaded() >= 1)) return true;
            frame(g, st, 0, 0, 1 / 30F);
        }
        return false;
    }

    static boolean until(Game g, Blank st, Shell.Screen s, float max) {
        for (float t = 0; t < max && g.screen() != s; t += 1 / 30F) frame(g, st, 0, 0, 1 / 30F);
        return g.screen() == s;
    }

    static void kill(Game g, int seat) {
        Cat c = m(g).arena.cats[seat];
        c.alive = false;
        c.ghost = true;
        c.lives = 0;
        c.outAt = -1;
    }

    /** Показать всё, что игра умеет писать. */
    static void tour(Shell shell, Blank st, FakeHost h) {
        Game g = (Game) shell;
        rooms = null;
        tap(g, st, 240, 248);
        frames(g, st, 0.5F);
        tap(g, st, 293, 290);                                    // «С друзьями» без связи
        frames(g, st, 0.3F);
        for (int i = 0; i < 6; i++) {
            h.numbers.put("best." + Math.min(4, i), 123456);
            tap(g, st, 100, 60 + Math.min(4, i) * 38);
            tap(g, st, 240 + i % 3 * 88, 70 + i / 3 * 64);
            tap(g, st, 260, 185);
            if (i < 4) tap(g, st, 390, 185);
            tap(g, st, 330, 210);
            frames(g, st, 0.2F);
        }
        for (int f : new int[] {0, 999999}) {
            h.numbers.put("fish", f);
            g.go2(Shell.Screen.GARAGE);
            for (int i = 0; i < 12; i++) frame(g, st, 250 + i % 4 * 61, 70 + i / 4 * 78, 0.05F);
        }
        h.numbers.put("hats", 4095);
        for (int i = 0; i < 12; i++) {
            h.numbers.put("hat", i);
            frames(g, st, 0.1F);
        }
        for (int two = 0; two < 2; two++) for (Mode mode : Mode.values()) for (int map = 0; map < 5; map++) {
            h.numbers.put("runs", 0);
            g.jump(mode, map, 0, 1 + map % 3, two == 1);
            phase(g, st, Match.Phase.PLAY, 5);
            Arena a = m(g).arena;
            for (Cat c : a.cats) {
                c.safe = 1 << 20;
                for (Arena.Item i : Arena.Item.values()) g.took(c, i, 0);
                for (int i = 0; i < 9; i++) {
                    g.hurt(c, c.seat, true);
                    g.hurt(c, 0, true);
                    g.hurt(c, -1, true);
                }
                g.hurt(c, -1, false);
                g.stun(c);
                c.dizzy = 100;
                g.took(a.cats[3], Arena.Item.CATNIP, 0);
                c.shield = c.kick = true;
                c.mega = 2;
                c.emote = 1 + c.seat;
                c.emoteT = 100;
            }
            g.hurry();
            frames(g, st, 27);
            if (mode == Mode.BATTLE) {
                a.tick = Arena.SHRINK - 200;
                kill(g, 0);
                frames(g, st, 3);
            }
        }
        for (int win = 0; win < 4; win++) for (Mode mode : new Mode[] {Mode.BATTLE, Mode.TEAMS}) for (int w = 1; w < 4; w += 2) {
            g.jump(mode, win, 0, w, false);
            phase(g, st, Match.Phase.PLAY, 5);
            for (int i = 0; i < 4; i++) if (i != win) kill(g, i);
            until(g, st, Shell.Screen.OVER, w == 1 ? 8 : 4.5F);
            frames(g, st, 1);
        }
        for (Mode mode : new Mode[] {Mode.FISH, Mode.PAINT, Mode.BATTLE}) {
            g.jump(mode, 0, 0, 1, false);
            phase(g, st, Match.Phase.PLAY, 5);
            if (mode == Mode.BATTLE) for (int i = 0; i < 4; i++) kill(g, i);
            m(g).arena.tick = m(g).arena.limit - 2;
            for (int i = 0; i < 99; i++) if (mode == Mode.PAINT) m(g).arena.paint[i] = 1;
            m(g).arena.cats[0].fish = 99;
            until(g, st, Shell.Screen.OVER, 12);
            frames(g, st, 1);
        }
        g.jump(Mode.RAID, 0, 0, 1, false);                       // волны: обычная, с боссом, проигрыш
        for (int wave = 1; wave <= 6; wave++) {
            phase(g, st, Match.Phase.PLAY, 9);
            frames(g, st, 0.4F);
            if (wave < 6) m(g).arena.bugs.clear();
            else for (int i = 0; i < 4; i++) kill(g, i);
            if (wave == 6) for (Cat c : m(g).arena.cats) c.kills = 4000;
            phase(g, st, Match.Phase.END, 3);
            frames(g, st, 2);
        }
        until(g, st, Shell.Screen.OVER, 9);
        frames(g, st, 3);
        h.scores.clear();
        for (int i = 0; i < 5; i++) h.scores.add(new Host.Score("Zanked", 9000000, 12000));
        // по сети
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
            rooms.receive(u, i == 0 ? "WWWWWWWWWWWWWWWW" : "Котофей_" + i, new Pack(Rooms.C_CREATE).u8(i).u8(i).u8(i).u8(3).u8(2).done());
            if (i == 1) for (int k = 0; k < 3; k++) rooms.receive(new UUID(2, k), "W_" + k, new Pack(Rooms.C_JOIN).i32(2).u8(1).done());
            if (i == 2) rooms.receive(u, "Steve", new Pack(Rooms.C_START).done());
        }
        frames(g, st, 1);
        g.link().join(2, 1);
        frames(g, st, 1);
        g.link().join(99, 1);
        frames(g, st, 1);
        g.link().join(1, 1);                                     // гостем
        frames(g, st, 1);
        for (int k = 0; k < 5; k++) {
            rooms.receive(new UUID(1, 0), "WWWWWWWWWWWWWWWW", new Pack(Rooms.C_SETUP).u8(k).u8(k).u8(k % 3).u8(k).done());
            frames(g, st, 0.3F);
        }
        rooms.receive(new UUID(1, 0), "W", new Pack(Rooms.C_SEAT).u8(1).u8(0).done());
        frames(g, st, 1);
        for (int k = 0; k < 11; k++) rooms.receive(new UUID(3, k), "W", new Pack(Rooms.C_CREATE).u8(0).u8(0).u8(0).u8(3).u8(2).done());
        g.link().create(Mode.BATTLE, Arena.Stage.GARDEN, 1, 3, 1);
        frames(g, st, 1);
        for (int k = 0; k < 11; k++) rooms.gone(new UUID(3, k));
        for (Mode mode : Mode.values()) {                        // хозяином
            g.link().create(mode, Arena.Stage.values()[mode.ordinal()], 1, 1, 1);
            frames(g, st, 0.7F);
            g.link().invite();
            g.link().seat(2, 0);
            g.link().seat(3, 0);
            frames(g, st, 0.4F);
            g.link().seat(1, 0);
            frames(g, st, 0.4F);
            g.link().seat(1, 2);
            rooms.receive(new UUID(1, 5), "W", new Pack(Rooms.C_LEAVE).done());
            rooms.receive(new UUID(1, 5), "WWWWWWWWWWWWWWWW", new Pack(Rooms.C_JOIN).i32(g.link().room.id).u8(1).done());
            frames(g, st, 0.4F);
            g.link().start();
            phase(g, st, Match.Phase.PLAY, 9);
            frames(g, st, 1);
            g.go2(Shell.Screen.ROOM);
            frames(g, st, 0.2F);
            g.go2(Shell.Screen.RUN);
            float t = 0;
            for (; t < 2; t += 1 / 30F) g.frame(st, 0, 0, 1 / 30F);      // сервер замолчал
            g.pause();
            frames(g, st, 0.2F);
            g.pauseKey();
            until(g, st, Shell.Screen.OVER, 400);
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

    static void need(boolean ok, String what) {
        Trial.need(ok, what);
    }

    static void buttons(String res) throws Exception {
        FakeHost h = new FakeHost(new File(res + "/lang"), "bombers", true);
        connect(h);
        Game g = make(h, 9);
        Blank st = new Blank();
        frames(g, st, 1);
        tap(g, st, 240, 248);
        need(g.screen() == Shell.Screen.SELECT, "играть → выбор");
        frames(g, st, 0.5F);
        tap(g, st, 135, 290);
        need(g.screen() == Shell.Screen.GARAGE, "шапки");
        frames(g, st, 0.3F);
        tap(g, st, 310, 60);
        need(h.number("hat", 0) == 0, "шапка без рыбок не покупается");
        h.numbers.put("fish", 500);
        tap(g, st, 310, 60);
        need(h.number("hat", 0) == 1 && h.number("fish", 0) == 440, "купить колпак");
        tap(g, st, 250, 60);
        need(h.number("hat", 0) == 0 && h.number("fish", 0) == 440, "вернуть кепку бесплатно");
        tap(g, st, 412, 289);
        need(g.screen() == Shell.Screen.SELECT, "назад из шапок");
        for (int k = 0; k < 5; k++) for (int w = 0; w < 5; w++) {
            if (g.screen() != Shell.Screen.SELECT) g.go2(Shell.Screen.SELECT);
            frames(g, st, 0.5F);
            tap(g, st, 100, 60 + k * 38);
            tap(g, st, 240 + w % 3 * 88, 70 + w / 3 * 64);
            tap(g, st, 410, 290);
            frames(g, st, 1);
            need(phase(g, st, Match.Phase.PLAY, 6) && m(g).set.mode().ordinal() == k && m(g).set.stage().ordinal() == w, "матч: режим " + k + ", арена " + w);
            Cat c = m(g).arena.cats[0];
            c.safe = 1 << 20;
            float x = c.x, y = c.y;
            g.keyDown('D');
            frames(g, st, 0.4F);
            float far = c.x;
            g.keyUp('D');
            need(far > x + 0.4F, "идти вправо: режим " + k + ", арена " + w + ", было " + x + ", стало " + far + " на шаге " + m(g).arena.tick);
            g.keyDown(Keys.SPACE);
            frames(g, st, 0.1F);
            need(m(g).arena.bombs.stream().anyMatch(b -> b.owner == 0), "поставить бомбу");
            g.keyDown('E');
            frames(g, st, 0.1F);
            need(m(g).arena.holds(c) != null, "поднять бомбу");
            g.keyDown('E');
            frames(g, st, 0.1F);
            need(m(g).arena.holds(c) == null, "кинуть бомбу");
            tap(g, st, 14, 38);
            need(g.paused(), "пауза");
            int tick = m(g).arena.tick;
            frames(g, st, 0.5F);
            need(m(g).arena.tick == tick, "на паузе всё стоит");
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
        tap(g, st, 330, 210);                                    // вдвоём
        tap(g, st, 410, 290);
        need(phase(g, st, Match.Phase.PLAY, 8) && m(g).kinds[2] == 1, "вдвоём за клавиатурой");
        Cat p2 = m(g).arena.cats[2];
        float was = p2.x + p2.y;
        g.keyDown(Keys.UP);
        frames(g, st, 0.3F);
        g.keyUp(Keys.UP);
        need(p2.x + p2.y < was - 0.3F && m(g).arena.cats[0].x < 0.01F, "стрелки ведут второго, а не первого");
        g.keyDown(Keys.ENTER);
        frames(g, st, 0.1F);
        need(m(g).arena.bombs.stream().anyMatch(b -> b.owner == 2), "бомба второго игрока");
        g.title();
        // комнаты
        tap(g, st, 240, 248);
        frames(g, st, 0.5F);
        tap(g, st, 330, 210);
        tap(g, st, 293, 290);
        need(g.screen() == Shell.Screen.LOBBY, "с друзьями");
        frames(g, st, 0.5F);
        tap(g, st, 338, 281);
        frames(g, st, 0.4F);
        need(g.screen() == Shell.Screen.ROOM && g.link().room.hosting(), "создать комнату");
        Mode md0 = g.link().room.mode;
        tap(g, st, 76, 266);
        frames(g, st, 0.2F);
        need(g.link().room.mode != md0, "режим в комнате");
        for (int i = 0; i < 4; i++) {
            tap(g, st, 196, 266);
            tap(g, st, 310, 266);
            frames(g, st, 0.2F);
        }
        while (g.link().room.mode != Mode.TEAMS) {
            tap(g, st, 76, 266);
            frames(g, st, 0.2F);
        }
        UUID a = new UUID(5, 1);
        rooms.receive(a, "Barsik", new Pack(Rooms.C_JOIN).i32(g.link().room.id).u8(3).done());
        frames(g, st, 0.2F);
        need(g.link().room.kinds[1] == 1, "друг вошёл");
        tap(g, st, 191, 229);
        frames(g, st, 0.2F);
        need(g.link().room.kinds[1] == 2, "убрать гостя");
        tap(g, st, 316, 229);
        frames(g, st, 0.2F);
        need(g.link().room.kinds[2] == 0, "убрать бота");
        tap(g, st, 274, 229);
        frames(g, st, 0.2F);
        need(g.link().room.seat == 2, "пересесть");
        tap(g, st, 134, 295);
        need(g.screen() == Shell.Screen.GARAGE, "шапки из комнаты");
        frames(g, st, 0.2F);
        g.escape();
        need(g.screen() == Shell.Screen.ROOM, "назад в комнату");
        rooms.receive(a, "Barsik", new Pack(Rooms.C_JOIN).i32(g.link().room.id).u8(3).done());
        frames(g, st, 0.2F);
        tap(g, st, 391, 295);
        need(phase(g, st, Match.Phase.PLAY, 8) && g.session().online() && g.session().seat == 2, "матч по сети");
        g.keyDown('A');
        frames(g, st, 0.5F);
        g.keyUp('A');
        need(m(g).arena.cats[2].x < 9.6F || m(g).arena.solid(9, 8), "ходить по сети");
        g.escape();
        need(g.paused(), "меню паузы по сети");
        long steps = m(g).steps;
        frames(g, st, 0.5F);
        need(m(g).steps > steps + 20, "по сети пауза не останавливает матч");
        tap(g, st, 240, 222);
        frames(g, st, 1.3F);
        need(g.screen() == Shell.Screen.TITLE && g.link().room == null, "выйти из матча");
        g.escape();
        need(!g.finished(), "Esc на заставке решает программа");
        tap(g, st, 354, 277);
        need(g.finished(), "выход");
        System.out.println("bombers: все кнопки, клавиши обоих игроков и комнаты работают");
    }

    /** Случайные клавиши и клики у игрока, случайные гости в комнатах: ничего не падает, матч не расходится с сервером. */
    static void fuzz(String res, int frames) throws Exception {
        int[] keys = {'A', 'D', 'W', 'S', ' ', ' ', 'E', Keys.LEFT, Keys.RIGHT, Keys.UP, Keys.DOWN, Keys.ENTER, Keys.TAB, 'P', 'M', 'Q', '1', '4', '6', 344};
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
                h = new FakeHost(new File(res + "/lang"), "bombers", r.nextBoolean());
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
            if (r.nextInt(5) == 0) g.keyUp(k);
            if (r.nextInt(25) == 0) g.click(mx, my);
            if (r.nextInt(1500) == 0) g.escape();
            if (r.nextInt(4000) == 0) g.jump(Mode.values()[r.nextInt(5)], r.nextInt(6), r.nextInt(3), 1 + r.nextInt(2), r.nextBoolean());
            if (r.nextInt(3000) == 0) {
                if (g.link().room == null) g.link().create(Mode.values()[r.nextInt(5)], Arena.Stage.values()[r.nextInt(5)], r.nextInt(3), 1, r.nextInt(12));
                else g.link().start();
            }
            if (r.nextInt(300) == 0) {
                UUID u = new UUID(9, r.nextInt(6));
                Pack p = switch (r.nextInt(7)) {
                    case 0 -> new Pack(Rooms.C_CREATE).u8(r.nextInt(5)).u8(r.nextInt(5)).u8(r.nextInt(3)).u8(1).u8(1);
                    case 1, 2, 3 -> new Pack(Rooms.C_JOIN).i32(1 + r.nextInt(12)).u8(2);
                    case 4 -> new Pack(Rooms.C_LEAVE);
                    case 5 -> new Pack(Rooms.C_START);
                    default -> new Pack(Rooms.C_SEAT).u8(r.nextInt(5)).u8(r.nextInt(3));
                };
                rooms.receive(u, "Гость", p.done());
            }
            frame(g, st, r.nextInt(50) == 0 ? -999 : mx, my, r.nextInt(400) == 0 ? 0.25F : 0.008F + r.nextFloat() * 0.03F);
            seen.add(g.screen().name());
            if (g.screen() == Shell.Screen.RUN && g.session().online()) online++;
            Match m = m(g);
            if (m == null) continue;
            for (Cat c : m.arena.cats) {
                float x = g.session().x(c), y = g.session().y(c);
                if (!Float.isFinite(x + y) || x < -1.6F || x > 11.6F || y < -1.6F || y > 9.6F) throw new IllegalStateException("котик улетел: " + x + " " + y);
            }
            if (m.arena.bombs.size() > 34 || m.arena.bugs.size() > 16) throw new IllegalStateException("разрослось: бомб " + m.arena.bombs.size() + ", врагов " + m.arena.bugs.size());
        }
        des += g.link().desyncs;
        need(des == 0, "матчи разошлись с сервером: " + des);
        System.out.println("bombers: " + frames + " случайных кадров без падений (по сети " + online + "), экраны " + seen);
    }

    public static void main(String[] a) throws Exception {
        md = Model.read(new FileInputStream(a[0] + "/bombers/bombers.bin"));
        Trial.texts(a[0], "bombers", Check::make, Check::tour);
        buttons(a[0]);
        fuzz(a[0], a.length > 1 ? Integer.parseInt(a[1]) : 1_000_000);
        rooms = null;
        FakeHost h = new FakeHost(new File(a[0] + "/lang"), "bombers", true);
        for (Mode m : Mode.values()) {
            Game g = make(h, 4);
            g.jump(m, m.ordinal(), 2, 5, false);
            Trial.speed("bombers " + m, g, new Blank(), () -> {
                if (g.screen() != Shell.Screen.RUN) g.jump(m, m.ordinal(), 2, 5, false);
            });
        }
    }
}
