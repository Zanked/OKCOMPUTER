package com.retrotech.games.lids;

import com.retrotech.games.engine.*;
import java.io.File;
import java.io.FileInputStream;

/** Снимки всех экранов «Под крышкой» без Minecraft. usage: run.sh lids.Shots <куда> [ru|en] */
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
        Model md = Model.read(new FileInputStream(res + "/lids/lids.bin"));
        st = new SoftStage(md, new File(res + "/textures/lids/scene.png"), new File(res + "/textures/ui.png"));
        host = new FakeHost(new File(res + "/lang"), "lids", ru);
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

    /** Навести мышь на место стола. */
    static void aim(int slot) {
        g.cam().project(g.view().x(slot), 0.3F, g.view().z(slot));
        mx = g.cam().sx;
        my = g.cam().sy;
    }

    static void open(int slot) {
        aim(slot);
        run(0.05F);
        g.click(mx, my);
    }

    static Rules.Lid mate(Rules.Lid a) {
        for (Rules.Lid l : g.rules().lids) if (l != a && l.dish == a.dish) return l;
        return null;
    }

    /** Найти n пар без ошибок. */
    static void pairs(int n, float react) {
        fast = true;
        for (int k = 0; k < n && g.screen() == Shell.Screen.RUN; k++) {
            Rules.Lid a = null;
            for (Rules.Lid l : g.rules().lids) if (!l.done && !l.open && a == null) a = l;
            if (a == null) break;
            for (float t = 0; t < 4 && !g.rules().can(a.slot); t += DT) run(DT / 2);
            open(a.slot);
            run(react);
            Rules.Lid b = mate(a);
            for (float t = 0; t < 4 && !g.rules().can(b.slot); t += DT) run(DT / 2);
            open(b.slot);
            run(react);
        }
        fast = false;
    }

    public static void main(String[] a) throws Exception {
        out = a[1];
        new File(out).mkdirs();
        open(a[0], a.length < 3 || a[2].equals("ru"), 5);
        host.scores.add(new Host.Score("Zanked", 740, 6));
        run(4.0F);
        save("title");
        g.jump(1);
        run(1.5F);
        save("intro");
        until(Shell.Screen.RUN, 5);
        run(1.9F);
        save("fall");
        run(1.3F);
        aim(4);
        run(0.4F);
        save("hover");
        g.jump(4);
        until(Shell.Screen.RUN, 5);
        run(3.0F);
        pairs(3, 0.4F);
        run(0.6F);
        Rules.Lid x = null;
        for (Rules.Lid l : g.rules().lids) if (!l.done && l.slot >= 6 && l.slot < 12) x = l;
        open(x.slot);
        run(0.5F);
        save("one");
        open(mate(x).slot);
        run(0.62F);
        save("pair");
        run(0.35F);
        save("fly");
        run(1.5F);
        Rules.Lid p = null, q = null;
        for (Rules.Lid l : g.rules().lids)
            if (!l.done) {
                if (p == null) p = l;
                else if (q == null && l.dish != p.dish) q = l;
            }
        open(p.slot);
        run(0.4F);
        open(q.slot);
        run(0.55F);
        save("miss");
        System.out.println("кадр: деталей " + st.parts + ", треугольников " + st.tris + ", картинок " + st.glyphs + ", в мире " + st.quads);
    }
}
