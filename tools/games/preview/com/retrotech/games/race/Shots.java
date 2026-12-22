package com.retrotech.games.race;

import com.retrotech.games.engine.*;
import com.retrotech.games.net.Pack;
import com.retrotech.games.race.Race.*;
import java.io.File;
import java.io.FileInputStream;
import java.util.UUID;

/** Снимки «Кото-ралли» без Minecraft: все экраны, режимы и трассы. usage: run.sh race.Shots <куда> [ru|en] [что…] */
public final class Shots {
    static final float DT = 1 / 60F;
    static SoftStage st;
    static FakeHost host;
    static Game g;
    static double mx = -999, my = -999;
    static String out;
    /** Сервер понарошку: комнаты и ещё трое игроков без экрана. */
    static Rooms rooms;
    static final UUID ME = new UUID(0, 1);
    static double net;

    static void open(String res, boolean ru, long seed) throws Exception {
        Model md = Model.read(new FileInputStream(res + "/race/race.bin"));
        st = new SoftStage(md, new File(res + "/textures/race/scene.png"), new File(res + "/textures/ui.png"));
        rooms = new Rooms(new Rooms.Wire() {
            @Override
            public void send(UUID to, byte[] msg) {
                if (to.equals(ME)) host.inbox.add(msg);
            }

            @Override
            public void invite(UUID from, int mode) {}
        }, seed);
        host = new FakeHost(new File(res + "/lang"), "race", ru);
        host.server = m -> rooms.receive(ME, "Zanked", m);
        g = new Game(md, host, seed);
    }

    /** Дождаться, пока трасса прочитается. */
    static void settle() throws Exception {
        for (int i = 0; i < 400 && g.session().match != null && !g.view().ready(g.session().match.race.course.index); i++) Thread.sleep(5);
    }

    static void step(boolean draw) {
        st.off = !draw;
        for (net += DT; net >= 0.05; net -= 0.05) rooms.tick();
        g.frame(st, mx, my, DT);
        host.now += DT;
    }

    static void run(float sec) throws Exception {
        for (float t = 0; t < sec; t += DT) {
            settle();
            step(t + DT >= sec);
        }
    }

    /** Место игрока отдать боту: так снимки и ролики получаются живыми. */
    static void auto(int seat, int level) {
        Race r = r();
        if (r.bots[seat] == null) r.bots[seat] = new Bot(r, r.karts[seat], level);
    }

    static Race r() {
        return g.session().match.race;
    }

    static boolean until(java.util.function.BooleanSupplier ok, float max) throws Exception {
        for (float t = 0; t < max; t += DT) {
            settle();
            if (g.session().match != null && g.screen() == Shell.Screen.RUN && !g.session().online()) {
                auto(0, 2);
                if (g.session().match.set.kinds()[3] == 1) auto(3, 1);
            }
            step(false);
            if (ok.getAsBoolean()) {
                step(true);
                return true;
            }
        }
        return false;
    }

    static void save(String n) throws Exception {
        st.save(out + "/" + n + ".png", 2);
        int holes = 0;
        for (int c : st.rgb) if (c == 0xFFFF00FF) holes++;
        System.out.println(n + ": деталей " + st.parts + ", треугольников " + st.tris + ", картинок " + st.glyphs + "+" + st.quads + (holes > 0 ? "  ДЫРКИ " + holes : ""));
    }

    static void menus() throws Exception {
        run(5F);
        save("title");
        run(8F);
        save("title2");
        g.go2(Shell.Screen.HELP);
        run(0.5F);
        save("help");
        g.go2(Shell.Screen.SELECT);
        run(0.5F);
        save("select");
        for (int i : new int[] {1, 5}) {
            mx = 60;
            my = 10 + 31 + i * 33 + 12;
            g.click(mx, my);
            run(0.4F);
            save("select" + i);
        }
        host.number("fish", 0, 640);
        host.number("own.body", 0, 0b00110110);
        host.number("own.wheels", 0, 0b00110);
        host.number("look", 0, Look.of(0, 4, 2, 0, 0));
        g.go2(Shell.Screen.GARAGE);
        for (int i = 0; i < 5; i++) {
            g.tab(i);
            mx = 226 + 61 + 30;
            my = 8 + 51 + 30;
            run(0.8F);
            save("garage" + i);
        }
        mx = my = -999;
    }

    static void lobby() throws Exception {
        g.link().watch(0);
        g.go2(Shell.Screen.LOBBY);
        run(0.7F);
        save("lobby0");
        UUID b = new UUID(0, 2), c = new UUID(0, 3), d = new UUID(0, 4);
        rooms.receive(b, "Рыжая_Лиса", new Pack(Rooms.C_CREATE).u8(1).u8(2).u8(1).u8(3).i32(Look.of(0, 7, 5, 7, 5)).done());
        rooms.receive(c, "Steve", new Pack(Rooms.C_CREATE).u8(0).u8(2).u8(2).u8(3).i32(Look.of(3, 4, 4, 0, 3)).done());
        rooms.receive(c, "Steve", new Pack(Rooms.C_START).done());
        run(1);
        save("lobby1");
        g.link().join(1, Look.of(1, 6, 1, 0, 1));
        run(0.6F);
        rooms.receive(d, "Kotofey2009", new Pack(Rooms.C_JOIN).i32(1).i32(Look.of(2, 2, 2, 5, 2)).done());
        rooms.receive(b, "Рыжая_Лиса", new Pack(Rooms.C_SEAT).u8(4).u8(0).done());
        run(0.8F);
        save("room_guest");
        g.link().leave();
        run(0.5F);
        g.link().create(Mode.FISH, 2, 2, 3, Look.of(5, 5, 5, 0, 8));
        run(0.5F);
        g.link().invite();
        run(0.6F);
        save("room_boss");
    }

    static void race() throws Exception {
        g.jump(Mode.CUP, 0, 2, 3, false);
        run(2.2F);
        save("intro");
        until(() -> r().tick == -80, 30);
        save("count");
        until(() -> r().tick > 40, 30);
        save("start");
        until(() -> r().karts[0].item != Item.NONE && r().karts[0].roulette == 0 && r().tick > 500, 60);
        save("race0");
        until(() -> r().karts[0].drift != 0 && r().karts[0].spark > 1, 60);
        save("drift");
        until(() -> r().karts[0].hurt != 0, 60);
        run(0.3F);
        save("hurt");
        until(() -> r().karts[0].prog > r().course.len * 2 + 4, 120);
        run(0.5F);
        save("lap");
        until(() -> r().karts[0].done, 120);
        run(1.6F);
        save("finish");
        until(() -> g.session().match.phase == Match.Phase.TABLE, 60);
        run(2.6F);
        save("table1");
        run(2.6F);
        save("table2");
    }

    static void modes() throws Exception {
        g.jump(Mode.KNOCK, 3, 1, 3, false);
        until(() -> r().tick > 28 * 60, 90);
        save("knock");
        g.jump(Mode.FISH, 1, 1, 3, false);
        until(() -> r().tick > 40 * 60, 90);
        save("fish");
        until(() -> g.session().match.phase == Match.Phase.TABLE, 100);
        run(2);
        save("fish_table");
        g.jump(Mode.BOMB, 4, 1, 3, false);
        until(() -> r().holder == 0 && r().tick > 300, 90);
        save("bomb");
        until(() -> r().fuse < 100 && r().holder >= 0, 60);
        save("bomb2");
        g.jump(Mode.TRIAL, 5, 1, 3, false);
        until(() -> r().tick > 700, 90);
        save("trial");
        until(() -> g.session().match.phase == Match.Phase.TABLE, 120);
        run(1.5F);
        save("trial_table");
        until(() -> g.screen() == Shell.Screen.OVER, 30);
        run(2.5F);
        save("trial_over");
        g.jump(Mode.TRIAL, 5, 1, 3, false);
        until(() -> r().tick > 200, 90);
        save("trial2");
    }

    static void two() throws Exception {
        g.jump(Mode.RACE, 2, 1, 3, true);
        until(() -> r().tick > 900, 90);
        save("duo");
        g.jump(Mode.BOMB, 0, 1, 3, true);
        until(() -> r().tick > 900, 90);
        save("duo_bomb");
    }

    static void over() throws Exception {
        g.jump(Mode.RACE, 0, 0, 2, false);
        until(() -> g.screen() == Shell.Screen.OVER, 300);
        run(2.4F);
        save("over");
    }

    public static void main(String[] a) throws Exception {
        out = a[1];
        new File(out).mkdirs();
        boolean ru = a.length < 3 || !a[2].equals("en");
        Ui.onCut = s -> System.out.println("  не влезло: " + s);
        open(a[0], ru, 11);
        java.util.List<String> what = a.length > 3 ? java.util.Arrays.asList(a).subList(3, a.length) : java.util.List.of("menus", "lobby", "race", "modes", "two", "over");
        for (String w : what) switch (w) {
            case "menus" -> menus();
            case "lobby" -> {
                lobby();
                open(a[0], ru, 12);
            }
            case "race" -> race();
            case "modes" -> modes();
            case "two" -> two();
            default -> over();
        }
        System.exit(0);
    }
}
