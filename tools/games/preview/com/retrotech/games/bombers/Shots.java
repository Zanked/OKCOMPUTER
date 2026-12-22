package com.retrotech.games.bombers;

import com.retrotech.games.bombers.Arena.Mode;
import com.retrotech.games.engine.*;
import java.io.File;
import java.io.FileInputStream;
import java.util.UUID;

/** Снимки «Бомберов» без Minecraft: все экраны и арены. usage: run.sh bombers.Shots <куда> [ru|en] [что] */
public final class Shots {
    static final float DT = 1 / 60F;
    static SoftStage st;
    static FakeHost host;
    static Game g;
    static double mx = -999, my = -999;
    static String out;
    /** Сервер понарошку: комнаты и ещё трое игроков без экрана. */
    static Rooms rooms;
    static final java.util.ArrayDeque<byte[]> inbox = new java.util.ArrayDeque<>();
    static final UUID ME = new UUID(0, 1);
    static double net;

    static void open(String res, boolean ru, long seed) throws Exception {
        Model md = Model.read(new FileInputStream(res + "/bombers/bombers.bin"));
        st = new SoftStage(md, new File(res + "/textures/bombers/scene.png"), new File(res + "/textures/ui.png"));
        inbox.clear();
        rooms = new Rooms(new Rooms.Wire() {
            @Override
            public void send(UUID to, byte[] msg) {
                if (to.equals(ME)) inbox.add(msg);
            }

            @Override
            public void invite(UUID from, String mode) {}
        }, seed);
        host = new FakeHost(new File(res + "/lang"), "bombers", ru) {
            @Override
            public boolean online() {
                return true;
            }

            @Override
            public void send(byte[] m) {
                rooms.receive(ME, "Zanked", m);
            }

            @Override
            public byte[] receive() {
                return inbox.poll();
            }
        };
        g = new Game(md, host, seed);
    }

    static void step(boolean draw) {
        st.off = !draw;
        for (net += DT; net >= 0.05; net -= 0.05) rooms.tick();
        g.frame(st, mx, my, DT);
        host.now += DT;
    }

    static void run(float sec) {
        for (float t = 0; t < sec; t += DT) step(t + DT >= sec);
    }

    /** Место игрока отдать боту: так снимки и ролики получаются живыми. */
    static void auto(int seat, int wit) {
        Arena a = g.session().match.arena;
        if (a.bots[seat] == null) a.bots[seat] = new Bot(a, a.cats[seat], wit);
    }

    static boolean until(java.util.function.BooleanSupplier ok, float max) {
        for (float t = 0; t < max; t += DT) {
            if (g.session().match != null && g.screen() == Shell.Screen.RUN && !g.session().online()) auto(0, 2);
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
        System.out.println(n + ": деталей " + st.parts + ", треугольников " + st.tris + ", картинок " + st.glyphs + "+" + st.quads);
    }

    static Arena a() {
        return g.session().match.arena;
    }

    static int fire() {
        int n = 0;
        for (short f : a().flame) if (f > 14) n++;
        return n;
    }

    static void menus() throws Exception {
        run(3.5F);
        save("title");
        g.go2(Shell.Screen.HELP);
        run(0.5F);
        save("help");
        g.go2(Shell.Screen.SELECT);
        run(0.5F);
        save("select");
        host.number("fish", 0, 640);
        host.number("hats", 1, 0b10000100111);
        host.number("hat", 0, 10);
        g.go2(Shell.Screen.GARAGE);
        mx = 330;
        my = 200;
        run(0.8F);
        save("hats");
        mx = my = -999;
    }

    static void lobby() throws Exception {
        g.link().watch(0);
        g.go2(Shell.Screen.LOBBY);
        run(0.7F);
        save("lobby0");
        UUID b = new UUID(0, 2), c = new UUID(0, 3), d = new UUID(0, 4);
        rooms.receive(b, "Рыжая_Лиса", new Pack(Rooms.C_CREATE).u8(1).u8(2).u8(1).u8(3).u8(9).done());
        rooms.receive(c, "Steve", new Pack(Rooms.C_CREATE).u8(4).u8(4).u8(2).u8(3).u8(5).done());
        rooms.receive(c, "Steve", new Pack(Rooms.C_START).done());
        run(1);
        save("lobby1");
        g.link().join(1, 6);
        run(0.6F);
        rooms.receive(d, "Kotofey2009", new Pack(Rooms.C_JOIN).i32(1).u8(4).done());
        rooms.receive(b, "Рыжая_Лиса", new Pack(Rooms.C_SEAT).u8(3).u8(0).done());
        run(0.8F);
        save("room_guest");
        g.link().leave();
        run(0.5F);
        g.link().create(Mode.TEAMS, Arena.Stage.ICE, 2, 3, 10);
        run(0.5F);
        g.link().invite();
        run(0.6F);
        save("room_boss");
    }

    static void fields() throws Exception {
        Mode[] m = {Mode.BATTLE, Mode.TEAMS, Mode.FISH, Mode.PAINT, Mode.RAID, Mode.BATTLE};
        int[] map = {0, 1, 2, 3, 4, 4};
        for (int i = 0; i < 6; i++) {
            g.jump(m[i], map[i], 2, 3, i == 1);
            run(0.55F);
            if (i < 2) save("ready" + i);
            until(() -> a().tick > 900 && fire() > 5, 60);
            save("play" + i);
        }
        g.jump(Mode.BATTLE, 0, 1, 1, false);
        until(() -> a().hurry && a().fallen > 5 && fire() > 2, 120);
        save("shrink");
        until(() -> g.session().match.phase == Match.Phase.END, 60);
        until(() -> g.session().match.t < 90, 5);
        save("end");
        until(() -> g.screen() == Shell.Screen.OVER, 10);
        run(3);
        save("over");
        g.jump(Mode.RAID, 1, 2, 1, false);
        until(() -> g.session().match.round == 5 && a().tick > 200, 400);
        save("boss");
        until(() -> g.screen() == Shell.Screen.OVER, 900);
        run(3);
        save("over_raid");
    }

    public static void main(String[] z) throws Exception {
        out = z[1];
        new File(out).mkdirs();
        boolean ru = z.length < 3 || z[2].equals("ru");
        String what = z.length > 3 ? z[3] : "all";
        open(z[0], ru, 5);
        if (what.equals("all") || what.equals("menus")) menus();
        if (what.equals("all") || what.equals("lobby")) lobby();
        if (what.equals("all") || what.equals("fields")) fields();
    }
}
