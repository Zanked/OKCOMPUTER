package com.retrotech.games.courier;

import com.retrotech.games.courier.Rules.Mode;
import com.retrotech.games.courier.Rules.World;
import com.retrotech.games.engine.*;
import java.io.File;
import java.io.FileInputStream;

/** Снимки «Котика-курьера» без Minecraft: все экраны и все карты. usage: run.sh courier.Shots <куда> [ru|en] [что] */
public final class Shots {
    static final float DT = 1 / 60F;
    static SoftStage st;
    static FakeHost host;
    static Game g;
    static double mx = -999, my = -999;
    static String out;
    static final Pilot pilot = new Pilot();

    static void open(String res, boolean ru, long seed) throws Exception {
        Model md = Model.read(new FileInputStream(res + "/courier/courier.bin"));
        st = new SoftStage(md, new File(res + "/textures/courier/scene.png"), new File(res + "/textures/ui.png"));
        host = new FakeHost(new File(res + "/lang"), "courier", ru);
        g = new Game(md, host, seed);
    }

    static void run(float sec, boolean drive) {
        for (float t = 0; t < sec; t += DT) {
            st.off = t + DT < sec;
            if (drive && g.screen() == Shell.Screen.RUN) pilot.drive(g.rules(), DT);
            g.frame(st, mx, my, DT);
            host.now += DT;
        }
    }

    static void save(String n) throws Exception {
        st.save(out + "/" + n + ".png", 2);
        System.out.println(n + ": деталей " + st.parts + ", треугольников " + st.tris + ", картинок " + st.glyphs + "+" + st.quads);
    }

    /** Ехать, пока не случится нужное. */
    static boolean until(java.util.function.BooleanSupplier ok, float max) {
        for (float t = 0; t < max; t += DT) {
            st.off = true;
            if (g.screen() == Shell.Screen.RUN) pilot.drive(g.rules(), DT);
            g.frame(st, mx, my, DT);
            if (ok.getAsBoolean()) return true;
        }
        return false;
    }

    static Rules r() {
        return g.rules();
    }

    static void play() throws Exception {
        for (World w : World.values()) {
            g.jump(Mode.ORDERS, w, 5 + w.ordinal());
            until(() -> r().clients.stream().anyMatch(c -> c.state == 0 && c.d - r().way < 11), 40);
            run(0.02F, false);
            save("client" + w.ordinal());
            until(() -> r().served > 0, 9);
            run(0.35F, true);
            save("served" + w.ordinal());
            g.jump(Mode.ENDLESS, w, 1);
            until(() -> r().y > Rules.TOP - 0.05F && r().ground && r().way > 60, 60);
            run(0.25F, true);
            save("roof" + w.ordinal());
        }
        g.jump(Mode.ENDLESS, World.CITY, 1);
        until(() -> g.screen() == Shell.Screen.RUN && r().way > 90, 20);
        r().turbo = 3.4F;
        run(1.0F, true);
        save("turbo");
        until(() -> r().portals.stream().anyMatch(p -> !p.passed && p.d - r().way < 16), 60);
        run(0.02F, false);
        save("portal");
        g.jump(Mode.CHASE, World.NEON, 1);
        until(() -> g.screen() == Shell.Screen.RUN && r().way > 60, 20);
        r().gap = 0.32F;
        run(0.6F, true);
        save("chase");
        r().gap = 0.12F;
        run(0.4F, true);
        save("chase2");
        g.jump(Mode.FISHING, World.SEA, 1);
        until(() -> g.screen() == Shell.Screen.RUN && r().way > 120, 20);
        r().magnet = 5;
        r().shield = true;
        run(0.5F, true);
        save("rain");
        g.jump(Mode.ORDERS, World.CITY, 1);
        until(() -> g.screen() == Shell.Screen.RUN && r().way > 40, 20);
        for (float t = 0; t < 20 && r().hits == 0; t += DT) {                  // без рук: врежется сам
            st.off = true;
            g.frame(st, mx, my, DT);
        }
        run(0.12F, false);
        save("crash");
        run(0.3F, false);
        save("crash2");
        until(() -> g.screen() == Shell.Screen.CLEAR, 120);
        run(1.2F, true);
        save("clear");
        until(() -> g.screen() == Shell.Screen.SUMMARY, 9);
        run(3, false);
        save("summary");
        g.jump(Mode.ENDLESS, World.SPACE, 1);
        for (float t = 0; t < 90 && g.screen() != Shell.Screen.LOST; t += DT) {
            st.off = true;
            g.frame(st, mx, my, DT);
        }
        run(1.0F, false);
        save("lost");
        run(4, false);
        save("over");
    }

    static void tap(double x, double y) {
        mx = x;
        my = y;
        run(0.05F, false);
        g.click(x, y);
        run(0.3F, false);
    }

    public static void main(String[] a) throws Exception {
        out = a[1];
        new File(out).mkdirs();
        String what = a.length > 3 ? a[3] : "all";
        open(a[0], a.length < 3 || a[2].equals("ru"), 5);
        host.scores.add(new Host.Score("Zanked", 12740, 2480));
        host.numbers.put("fish", 260);
        if (what.equals("all") || what.equals("menu")) {
            run(4, false);
            save("title");
            tap(240, 248);
            save("select");
            host.numbers.put("order", 6);
            tap(100, 115);
            tap(400, 180);
            save("select2");
            tap(170, 288);
            save("garage");
        }
        if (what.equals("all") || what.equals("play")) play();
        if (what.equals("strip")) {
            g.jump(Mode.ENDLESS, World.CITY, 1);
            until(() -> g.screen() == Shell.Screen.RUN && r().slide > 0.5F, 60);
            for (int i = 0; i < 6; i++) {
                run(0.09F, true);
                save("slide" + i);
            }
            until(() -> r().things.stream().anyMatch(t -> t.kind == Rules.Kind.RAMP && t.lane == r().lane && t.d - r().way < 0.5 && t.d - r().way > 0), 200);
            for (int i = 0; i < 12; i++) {
                run(0.13F, true);
                save("ramp" + i);
            }
        }
        if (what.equals("near")) {
            for (World w : World.values()) {
                g.jump(Mode.ORDERS, w, 1 + w.ordinal());
                run(0.35F, false);
                save("face" + w.ordinal());
                until(() -> r().clients.stream().anyMatch(c -> c.state == 0 && c.d - r().way < 6.5), 40);
                run(0.02F, false);
                save("near" + w.ordinal());
                run(0.75F, true);
                save("near" + w.ordinal() + "b");
            }
        }
        if (what.equals("all") || what.equals("maps")) for (World w : World.values()) {
            g.jump(Mode.ENDLESS, w, 1);
            run(1.0F, true);
            if (w == World.CITY) save("intro");
            run(4.5F, true);
            save("map" + w.ordinal() + "a");
            run(6.5F, true);
            save("map" + w.ordinal() + "b");
        }
    }
}
