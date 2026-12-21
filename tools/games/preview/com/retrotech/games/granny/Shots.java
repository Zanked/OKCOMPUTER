package com.retrotech.games.granny;

import com.retrotech.games.engine.*;
import java.io.File;
import java.io.FileInputStream;
import java.util.Random;

/** Снимки всех экранов «Бабушкиного торта» без Minecraft. usage: run.sh granny.Shots <куда> [ru|en] */
public final class Shots {
    static final float DT = 1 / 60F;
    static SoftStage st;
    static FakeHost host;
    static Game g;
    static double mx = 240, my = 200;
    static boolean fast;
    static String out;

    static void run(float sec) {
        for (float t = 0; t < sec; t += DT) {
            st.off = fast || t + DT < sec;
            g.frame(st, mx, my, DT);
            host.now += DT;
        }
    }

    static void open(String res, boolean ru, long seed) throws Exception {
        Model md = Model.read(new FileInputStream(res + "/granny/granny.bin"));
        st = new SoftStage(md, new File(res + "/textures/granny/scene.png"), new File(res + "/textures/ui.png"));
        host = new FakeHost(new File(res + "/lang"), "granny", ru);
        g = new Game(md, host, seed);
    }

    static void save(String n) throws Exception {
        st.save(out + "/" + n + ".png", 2);
    }

    static void until(Shell.Screen s, float max) {
        fast = true;
        for (float t = 0; t < max && g.screen() != s; t += DT) run(DT / 2);
        fast = false;
    }

    static void put(int... layers) {
        for (int f : layers) {
            g.keyDown('1' + f);
            run(0.25F);
        }
    }

    /** Дать торт и дождаться полки. */
    static void give() {
        g.keyDown(Keys.SPACE);
        fast = true;
        for (float t = 0; t < 6 && g.rules().state == Rules.State.TASTE; t += DT) run(DT / 2);
        fast = false;
    }

    /** Торт, похожий на секретный: первые right слоёв верны, остальные — нет. */
    static int[] like(int right) {
        int[] c = g.rules().secret.clone();
        for (int i = right; i < c.length; i++) c[i] = (c[i] + 1 + i % 2) % g.rules().level.flavors();
        return c;
    }

    public static void main(String[] a) throws Exception {
        out = a[1];
        new File(out).mkdirs();
        open(a[0], a.length < 3 || a[2].equals("ru"), 5);
        host.scores.add(new Host.Score("Zanked", 740, 6));
        run(6.0F);
        save("title");
        g.jump(1);
        run(1.5F);
        save("intro");
        until(Shell.Screen.RUN, 5);
        run(1.2F);
        save("start");
        g.jump(4);
        until(Shell.Screen.RUN, 5);
        g.rules().coins = 240;
        Random r = new Random(3);
        for (int i = 0; i < 3; i++) {
            put(like(i));
            run(0.4F);
            give();
            run(1);
        }
        int[] c = like(3);
        put(c[0], c[1], c[2]);
        run(0.7F);
        mx = 212;
        my = 290;
        g.click(mx, my);
        run(0.2F);
        save("play");
        g.keyDown(Keys.BACKSPACE);
        run(0.3F);
        put(c[3]);
        run(0.6F);
        save("full");
        g.keyDown(Keys.SPACE);
        run(0.75F);
        save("taste");
        run(1.15F);
        save("paws");
        run(1.15F);
        save("fly");
        run(1.6F);
        mx = 380;
        my = 233;
        g.click(mx, my);
        run(0.9F);
        save("peek");
        run(2);
        put(g.rules().secret);
        run(0.5F);
        give();
        run(1.7F);
        save("solved");
        until(Shell.Screen.SUMMARY, 6);
        run(2.6F);
        save("summary");
        g.jump(8);
        until(Shell.Screen.RUN, 5);
        for (int k = 0; k < 5; k++) {
            put(like(k % 3));
            give();
            run(1);
        }
        put(like(2));
        run(0.6F);
        save("five");
        g.rules().hearts = 1;
        give();
        run(1.8F);
        save("lost");
        until(Shell.Screen.OVER, 6);
        run(1.5F);
        save("over");
        System.out.println("кадр: деталей " + st.parts + ", треугольников " + st.tris + ", картинок " + st.glyphs + ", в мире " + st.quads);
    }
}
