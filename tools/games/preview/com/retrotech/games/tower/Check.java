package com.retrotech.games.tower;

import com.retrotech.games.engine.*;
import java.io.File;
import java.io.FileInputStream;
import java.util.*;

/** Проверки «Башни котиков»: тексты, кнопки, игра по сети с сервером понарошку, случайные нажатия, скорость. usage: run.sh tower.Check [что] */
public final class Check {
    static Model md;
    static Rooms rooms;
    static double net;

    static Game make(Host h, long seed) {
        return new Game(md, h, seed);
    }

    /** Письма идут не сразу: у каждого игрока своя задержка. */
    record Mail(double at, FakeHost to, byte[] msg) {}

    static final PriorityQueue<Mail> post = new PriorityQueue<>(Comparator.comparingDouble(Mail::at));
    static final Map<UUID, FakeHost> people = new HashMap<>();
    static double now, lag;

    static void server(long seed) {
        people.clear();
        post.clear();
        rooms = new Rooms(new Rooms.Wire() {
            @Override
            public void send(UUID to, byte[] msg) {
                FakeHost h = people.get(to);
                if (h != null) post.add(new Mail(now + lag, h, msg));
            }

            @Override
            public void invite(UUID from, int mode) {}
        }, seed);
    }

    static void connect(FakeHost h, int id) {
        UUID u = new UUID(0, id);
        people.put(u, h);
        h.server = m -> rooms.receive(u, "Игрок " + id, m);
    }

    static void clock(double dt) {
        now += dt;
        for (net += dt; net >= 0.05; net -= 0.05) rooms.tick();
        while (!post.isEmpty() && post.peek().at <= now) {
            Mail m = post.poll();
            m.to.inbox.add(m.msg);
        }
    }

    static FakeHost host(String res, boolean ru) throws Exception {
        return new FakeHost(new File(res + "/lang"), "tower", ru);
    }

    static void play(Shell sh, Blank st, FakeHost h) {
        Game g = (Game) sh;
        server(5);
        connect(h, 1);
        Trial.tap(g, st, 240, 248);
        Trial.idle(g, st, 0, 0, 0.5F);
        for (int i = 0; i < 4; i++) {
            Trial.tap(g, st, 100, 85 + i * 43);
            Trial.idle(g, st, 0, 0, 0.2F);
            if (i == 2) for (int k = 0; k < 3; k++) {
                Trial.tap(g, st, 345, 176);
                Trial.tap(g, st, 345, 200);
            }
        }
        for (int b : new int[] {0, 14, 480}) {
            for (int i = 0; i < 3; i++) h.numbers.put("best." + i, b);
            for (int c = 0; c < 4; c++) {
                g.jump(c, 3, 2);
                Bot[] q = {new Bot(2, 5 + c), new Bot(2, 6 + c)};
                for (int i = 0; i < 60 * 400 && g.screen() == Shell.Screen.RUN; i++) {
                    if (g.match().phase == Match.Phase.PLAY) for (int k = 0; k < 2; k++) if (g.match().kinds[k] == Match.HERE) {
                        if (c == 0 && b < 400 && i > 60 * 50 || c == 0 && i > 60 * 330) {
                            if (i % 30 == 0) g.keyDown(Keys.SPACE);
                        } else q[k].step(g.match().towers[k], 1 / 60F);
                    }
                    g.frame(st, -999, -999, 1 / 60F);
                }
                Trial.idle(g, st, 0, 0, 1);
            }
        }
        // сеть
        lag = 0;
        g.title();
        g.go2(Shell.Screen.SELECT);
        h.server = null;
        Trial.idle(g, st, 0, 0, 0.5F);
        Trial.tap(g, st, 200, 263);
        connect(h, 1);
        for (int why = 2; why <= 5; why++) {
            h.inbox.add(new byte[] {Rooms.S_GONE, (byte) why});
            Trial.idle(g, st, 0, 0, 0.3F);
        }
        Trial.tap(g, st, 200, 263);
        ticks(g, st, 1);
        for (int i = 2; i < 6; i++) rooms.receive(new UUID(0, i), "Длинноеимя1234" + i, new byte[] {Rooms.C_CREATE, (byte) (i % 3)});
        for (int i = 6; i < 9; i++) rooms.receive(new UUID(0, i), "Zyx" + i, new byte[] {Rooms.C_JOIN, 0, 0, 0, 1});
        rooms.receive(new UUID(0, 3), "Wwwwwwwwwwwwwwww", new byte[] {Rooms.C_LEAVE});
        rooms.receive(new UUID(0, 3), "Wwwwwwwwwwwwwwww", new byte[] {Rooms.C_JOIN, 0, 0, 0, 3});
        rooms.receive(new UUID(0, 4), "a", new byte[] {Rooms.C_START});
        ticks(g, st, 1);
        Trial.tap(g, st, 330, 280);
        ticks(g, st, 1);
        Trial.need(g.screen() == Shell.Screen.ROOM, "своя комната");
        Trial.idle(g, st, 0, 0, 0.2F);
        int id = g.link().room.id;
        rooms.receive(new UUID(0, 9), "Wwwwwwwwwwwwwwww", new byte[] {Rooms.C_JOIN, 0, 0, 0, (byte) id});
        ticks(g, st, 1);
        for (int i = 0; i < 3; i++) {
            Trial.tap(g, st, 100, 192);
            ticks(g, st, 0.5F);
        }
        Trial.tap(g, st, 330, 192);
        ticks(g, st, 1);
        Trial.tap(g, st, 340, 256);
        ticks(g, st, 4);
        Trial.need(g.screen() == Shell.Screen.RUN && g.match().online, "сетевая игра началась");
        // хозяин — другой: ждём его
        rooms.receive(new UUID(0, 9), "W", new byte[] {Rooms.C_LEAVE});
        ticks(g, st, 6);
        g.go2(Shell.Screen.ROOM);
        ticks(g, st, 1);
        g.escape();
        ticks(g, st, 1);
        g.link().join(2);
        ticks(g, st, 1);
        g.escape();
        ticks(g, st, 1);
        rooms.receive(new UUID(0, 20), "Q", new byte[] {Rooms.C_CREATE, 0});
        ticks(g, st, 1);
        int last = g.link().list.get(g.link().list.size() - 1).id();
        g.link().join(last);
        ticks(g, st, 1);
        rooms.receive(new UUID(0, 21), "R", new byte[] {Rooms.C_JOIN, 0, 0, 0, (byte) last});
        rooms.receive(new UUID(0, 20), "Q", new byte[] {Rooms.C_START});
        ticks(g, st, 4);
        for (int i = 0; i < 9; i++) {
            g.keyDown(Keys.SPACE);
            ticks(g, st, 1);
        }
        for (int i = 0; i < 100 && g.match().phase == Match.Phase.PLAY; i++) {
            g.keyDown(Keys.SPACE);
            ticks(g, st, 1);
        }
        g.link().match = null;
        g.go2(Shell.Screen.ROOM);
        ticks(g, st, 2);
        h.server = null;
        g.title();
        Trial.idle(g, st, 0, 0, 0.3F);
    }

    static void ticks(Game g, Blank st, float sec) {
        for (float t = 0; t < sec; t += 1 / 30F) {
            clock(1 / 30F);
            g.frame(st, 0, 0, 1 / 30F);
        }
    }

    /** Четыре настоящие игры через сервер: чужие башни должны совпасть со своими, победитель — один на всех. */
    static void net(String res) throws Exception {
        int games = 0, wrong = 0, late = 0;
        for (int round = 0; round < 60; round++) {
            server(100 + round);
            lag = new double[] {0, 0.08, 0.3}[round % 3];
            int n = 2 + round % 3;
            Game[] g = new Game[n];
            FakeHost[] h = new FakeHost[n];
            Blank st = new Blank();
            Bot[] b = new Bot[n];
            for (int i = 0; i < n; i++) {
                h[i] = host(res, true);
                connect(h[i], i + 1);
                g[i] = make(h[i], round * 10 + i);
                g[i].go2(Shell.Screen.LOBBY);
                b[i] = new Bot(i % 3, round * 7 + i);
            }
            Match.Mode mode = Match.Mode.values()[round / 3 % 3];
            g[0].link().create(mode);
            Runnable all = () -> {
                clock(1 / 30F);
                for (int i = 0; i < n; i++) {
                    if (g[i].screen() == Shell.Screen.RUN && g[i].match().online && g[i].match().phase == Match.Phase.PLAY) b[i].step(g[i].match().towers[g[i].seat()], 1 / 30F);
                    g[i].frame(st, 0, 0, 1 / 30F);
                }
            };
            for (int i = 0; i < 30; i++) all.run();
            for (int i = 1; i < n; i++) g[i].link().join(1);
            for (int i = 0; i < 40; i++) all.run();
            g[0].link().start();
            int k = 0;
            while (k++ < 30 * 700) {
                all.run();
                boolean over = k > 60;
                for (Game q : g) over &= q.screen() == Shell.Screen.OVER;
                if (over) break;
            }
            games++;
            for (int i = 0; i < n; i++) {
                if (g[i].screen() != Shell.Screen.OVER) late++;
                if (g[i].match().winner != g[0].match().winner || !Arrays.equals(g[i].match().result, g[0].match().result)) {
                    wrong++;
                    System.out.println(mode + " " + lag + ": " + Arrays.toString(g[i].match().result) + " / " + Arrays.toString(g[0].match().result));
                }
                for (int q = 0; q < n; q++) {
                    Tower mine = g[q].match().towers[g[q].seat()], far = g[i].match().towers[g[q].seat()];
                    if (Math.abs(mine.cats.size() - far.cats.size()) > 0) System.out.println(mode + " " + lag + ": игрок " + q + " уложил " + mine.cats.size() + ", у игрока " + i + " видно " + far.cats.size());
                }
            }
        }
        System.out.println("сеть: игр " + games + ", расхождений " + wrong + ", не кончились " + late);
        Trial.need(wrong == 0 && late == 0, "сеть");
    }

    /** Случайные клавиши, щелчки и испорченные письма. */
    static void fuzz(String res, int sec) throws Exception {
        long end = System.nanoTime() + sec * 1_000_000_000L, frames = 0;
        int seed = 0;
        int[] codes = {Keys.SPACE, Keys.ENTER, 'P', 'M', Keys.UP, Keys.DOWN, Keys.TAB, 'A', 'S', Keys.LEFT, Keys.RIGHT, 'Z'};
        while (System.nanoTime() < end) {
            Random r = new Random(++seed);
            server(seed);
            lag = r.nextInt(3) * 0.1;
            FakeHost h = host(res, r.nextBoolean());
            connect(h, 1);
            Game g = make(h, seed);
            Blank st = new Blank();
            for (int i = 0; i < 9000; i++) {
                float dt = r.nextInt(50) == 0 ? 0.6F : 0.004F + r.nextFloat() * 0.04F;
                clock(dt);
                if (r.nextInt(400) == 0) {
                    UUID u = new UUID(0, 2 + r.nextInt(3));
                    byte[] m = r.nextInt(3) == 0 ? new byte[] {Rooms.C_CREATE, (byte) r.nextInt(4)} : r.nextInt(2) == 0 ? new byte[] {Rooms.C_JOIN, 0, 0, 0, (byte) (1 + r.nextInt(3))} : new byte[] {(byte) (Rooms.C_START - r.nextInt(5))};
                    rooms.receive(u, "Кто-то" + u.getLeastSignificantBits(), m);
                }
                if (r.nextInt(300) == 0) {
                    byte[] junk = new byte[r.nextInt(30)];
                    r.nextBytes(junk);
                    if (junk.length > 0) junk[0] = (byte) r.nextInt(12);
                    if (r.nextBoolean()) h.inbox.add(junk);
                    else rooms.receive(new UUID(0, 1 + r.nextInt(4)), "x", junk);
                }
                double x = r.nextInt(480), y = r.nextInt(320);
                g.frame(st, x, y, dt);
                frames++;
                if (r.nextInt(12) == 0) g.click(x, y);
                if (r.nextInt(10) == 0) {
                    int c = codes[r.nextInt(codes.length)];
                    g.keyDown(c);
                    if (r.nextBoolean()) g.keyUp(c);
                }
                if (r.nextInt(500) == 0) g.escape();
                if (r.nextInt(2500) == 0) g.idle();
                if (g.finished()) g = make(h, seed * 31L + i);
                for (Tower t : g.match().towers) if (t != null && !t.sane()) throw new IllegalStateException("башня сломалась, seed " + seed + " шаг " + i);
            }
            g.leave();
        }
        System.out.println("случайная игра: кадров " + frames + ", падений нет");
    }

    public static void main(String[] a) throws Exception {
        String res = a[0], w = a.length > 1 ? a[1] : "";
        md = Model.read(new FileInputStream(res + "/tower/tower.bin"));
        if (w.isEmpty() || w.equals("texts")) Trial.texts(res, "tower", Check::make, Check::play);
        if (w.isEmpty() || w.equals("net")) net(res);
        if (w.isEmpty() || w.equals("fuzz")) fuzz(res, a.length > 2 ? Integer.parseInt(a[2]) : 25);
        if (w.isEmpty() || w.equals("speed")) {
            FakeHost h = host(res, true);
            Game g = make(h, 1);
            g.jump(2, 3, 2);
            Bot b = new Bot(2, 1);
            Trial.speed("tower", g, new Blank(), () -> {
                if (g.screen() == Shell.Screen.OVER) g.jump(2, 3, 2);
                g.keyDown(Keys.SPACE);
            });
        }
    }
}
