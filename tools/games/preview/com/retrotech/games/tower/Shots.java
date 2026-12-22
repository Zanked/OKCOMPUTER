package com.retrotech.games.tower;

import com.retrotech.games.engine.*;
import java.io.File;
import java.io.FileInputStream;
import java.util.UUID;

/** Снимки «Башни котиков» без Minecraft. usage: run.sh tower.Shots <куда> [ru|en] [что] */
public final class Shots {
    static final float DT = 1 / 60F;
    static SoftStage st;
    static FakeHost host;
    static Game g;
    static double mx = -999, my = -999;
    static String out, only;
    static Rooms rooms;
    static final UUID ME = new UUID(0, 1);
    static double net;

    static void open(String res, boolean ru, long seed) throws Exception {
        Model md = Model.read(new FileInputStream(res + "/tower/tower.bin"));
        st = new SoftStage(md, new File(res + "/textures/tower/scene.png"), new File(res + "/textures/ui.png"));
        rooms = new Rooms(new Rooms.Wire() {
            @Override
            public void send(UUID to, byte[] msg) {
                if (to.equals(ME)) host.inbox.add(msg);
            }

            @Override
            public void invite(UUID from, int mode) {}
        }, seed);
        host = new FakeHost(new File(res + "/lang"), "tower", ru);
        host.server = m -> rooms.receive(ME, "Zanked", m);
        g = new Game(md, host, seed);
    }

    static Bot[] auto = new Bot[4];

    static void step(boolean draw) {
        st.off = !draw;
        for (net += DT; net >= 0.05; net -= 0.05) rooms.tick();
        if (g.screen() == Shell.Screen.RUN && g.match().phase == Match.Phase.PLAY) for (int i = 0; i < 4; i++) if (auto[i] != null && g.match().kinds[i] == Match.HERE) auto[i].step(g.match().towers[i], DT);
        g.frame(st, mx, my, DT);
        host.now += DT;
    }

    static void run(float sec) {
        for (float t = 0; t < sec; t += DT) step(t + DT >= sec);
    }

    static boolean until(java.util.function.BooleanSupplier ok, float max) {
        for (float t = 0; t < max; t += DT) {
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

    static void tap(double x, double y) {
        mx = x;
        my = y;
        step(false);
        g.click(x, y);
        step(false);
        mx = my = -999;
    }

    public static void main(String[] a) throws Exception {
        out = a[1];
        new File(out).mkdirs();
        boolean ru = a.length < 3 || a[2].equals("ru");
        only = a.length > 3 ? a[3] : "";
        open(a[0], ru, 5);
        run(2);
        save("title");
        g.keyDown(Keys.ENTER);
        run(0.6F);
        for (int i = 0; i < 4; i++) {
            tap(60, 75 + i * 43);
            run(0.3F);
            save("select" + i);
        }
        g.go2(Shell.Screen.HELP);
        run(0.6F);
        save("help");
        auto[0] = new Bot(2, 8);
        auto[1] = new Bot(1, 9);
        g.jump(0, 1, 1);
        host.numbers.put("best.0", 14);
        g.jump(0, 1, 1);
        run(1.2F);
        save("ready");
        until(() -> g.match().towers[0].cats.size() >= 6 && g.match().towers[0].held != null && g.match().towers[0].row > 0, 60);
        run(0.4F);
        save("climb6");
        for (int m : new int[] {30, 64, 115, 200}) {
            final int q = m;
            until(() -> g.match().towers[0].metres() >= q || g.match().phase == Match.Phase.OVER, 400);
            run(1);
            save("climb" + m);
        }
        auto[0] = null;
        for (int i = 0; i < 60 && g.match().phase != Match.Phase.OVER; i++) {
            g.keyDown(Keys.SPACE);
            run(0.7F);
            if (i == 2) save("falling");
        }
        run(1);
        save("finale");
        run(3);
        save("over");
        auto[0] = new Bot(1, 8);
        g.jump(2, 3, 1);
        until(() -> g.match().towers[0].metres() >= 13, 90);
        run(0.3F);
        save("race");
        until(() -> g.screen() == Shell.Screen.OVER, 200);
        run(1.2F);
        save("raceover");
        g.jump(3, 1, 1);
        until(() -> g.match().towers[0].metres() >= 15, 90);
        run(0.3F);
        save("duo");
        g.jump(1, 1, 1);
        until(() -> g.match().clock < 70, 90);
        run(0.3F);
        save("minute");
        // комната
        g.escape();
        g.escape();
        g.title();
        g.go2(Shell.Screen.SELECT);
        run(1);
        UUID b = new UUID(0, 2), c = new UUID(0, 3);
        rooms.receive(b, "Barsik", new byte[] {Rooms.C_CREATE, 0});
        tap(200, 263);
        run(1);
        save("lobby");
        tap(382, 76);
        run(1);
        rooms.receive(c, "Dimon4ik", new byte[] {Rooms.C_JOIN, 0, 0, 0, 1});
        run(1);
        save("room");
    }
}
