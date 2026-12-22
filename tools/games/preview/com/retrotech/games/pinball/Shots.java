package com.retrotech.games.pinball;

import com.retrotech.games.engine.*;
import java.io.File;
import java.io.FileInputStream;

/** Снимки «Мурбола» без Minecraft. usage: run.sh pinball.Shots <куда> [ru|en]; с «art» — кадры столов для меню и магазина */
public final class Shots {
    static final float DT = 1 / 60F;
    static SoftStage st;
    static FakeHost host;
    static Game g;
    static Auto auto;
    static double mx = -999, my = -999;
    static String out;

    static void open(String res, boolean ru, long seed) throws Exception {
        Model md = Model.read(new FileInputStream(res + "/pinball/pinball.bin"));
        st = new SoftStage(md, new File(res + "/textures/pinball/scene.png"), new File(res + "/textures/ui.png"));
        host = new FakeHost(new File(res + "/lang"), "pinball", ru);
        g = new Game(md, host, seed);
    }

    static void step(boolean draw) {
        st.off = !draw;
        if (auto != null && g.screen() == Shell.Screen.RUN) auto.step(g.rules().t, DT);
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

    public static void main(String[] a) throws Exception {
        out = a[1];
        new File(out).mkdirs();
        if (a.length > 2 && a[2].equals("art")) {
            for (int i = 0; i < 3; i++) {
                open(a[0], true, 5 + i);
                auto = new Auto(3 + i, 0.95F);
                g.jump(0, i);
                run(9);
                Ui.onCut = null;
                g.bare = true;
                run(0.05F);
                st.save(out + "/art_pinball_" + i + ".png", 1);
            }
            return;
        }
        open(a[0], a.length < 3 || a[2].equals("ru"), 5);
        run(2);
        save("title");
        g.go2(Shell.Screen.SELECT);
        run(0.6F);
        save("select");
        g.go2(Shell.Screen.HELP);
        run(0.6F);
        save("help");
        g.jump(0, 0);
        run(2.5F);
        save("wait");
        auto = new Auto(4, 0.95F);
        run(6);
        save("play");
        until(() -> g.rules().hungry(), 200);
        run(0.4F);
        save("hungry");
        until(() -> g.rules().t.balls.size() > 2, 200);
        run(1.5F);
        save("multi");
        until(() -> g.rules().over, 900);
        run(0.8F);
        save("end");
        run(3);
        save("over");
        for (int i = 1; i < 3; i++) {
            g.jump(i, i);
            run(8);
            save("table" + i);
        }
        auto = null;
        g.jump(0, 0);
        g.keyDown(Keys.SPACE);
        run(0.5F);
        save("pull");
        g.keyUp(Keys.SPACE);
        run(1.2F);
        for (int i = 0; i < 4; i++) {
            g.keyDown(Keys.UP);
            run(0.1F);
        }
        run(0.5F);
        save("tilt");
    }
}
