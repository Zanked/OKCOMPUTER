package com.retrotech.games.cakes;

import com.retrotech.games.engine.*;

import java.io.File;
import java.io.FileInputStream;

/** Снимки игры в разные моменты. usage: Shots <папка ресурсов аддона> <куда> [ru|en] */
public final class Shots {
    static final float DT = 1 / 60F;
    static Game g;
    static SoftStage st;
    static FakeHost host;
    static double mx = 240, my = 200;

    static boolean fast;

    static void run(float sec) {
        for (float t = 0; t < sec; t += DT) {
            st.off = fast || t + DT < sec;                    // рисуем только последний кадр отрезка
            g.frame(st, mx, my, DT);
            host.now += DT;
        }
    }

    static void open(String res, boolean ru, long seed) throws Exception {
        Model md = Model.read(new FileInputStream(res + "/cakes/cakes.bin"));
        st = new SoftStage(md, new File(res + "/textures/cakes/scene.png"), new File(res + "/textures/ui.png"));
        host = new FakeHost(new File(res + "/lang"), "cakes", ru);
        g = new Game(md, host, seed);
    }

    /** Нажать правильную клавишу на всех станциях, которые ждут. */
    static boolean serve(boolean ok) {
        Rules r = g.rules();
        boolean any = false;
        for (int s = 0; s < 3; s++)
            if (r.waiting(s)) {
                int w = r.at(s).want[s], k = r.keyOf(s, ok ? w : (w + 1) % r.shift.options());
                g.keyDown("QWEASDZXC".charAt(s * 3 + k));
                any = true;
            }
        return any;
    }

    /** Играть правильно до конца смены (или секунд). */
    static void play(float sec, float react) {
        float wait = 0;
        fast = true;
        for (float t = 0; t < sec && g.screen() == Shell.Screen.RUN; t += DT) {
            wait += DT;
            if (wait > react && serve(true)) wait = 0;
            run(DT / 2);
        }
        fast = false;
    }

    public static void main(String[] a) throws Exception {
        String res = a[0], out = a[1];
        boolean ru = a.length < 3 || a[2].equals("ru");
        open(res, ru, 5);
        host.scores.add(new Host.Score("Zanked", 480, 5));
        host.scores.add(new Host.Score("Masha_2012", 310, 4));
        mx = 260;
        my = 170;
        run(4.2F);
        st.save(out + "/title.png", 2);
        g.step(1);
        g.enter();
        run(0.05F);
        run(0.4F);
        st.save(out + "/wipe.png", 2);
        run(1.9F);
        st.save(out + "/intro.png", 2);
        run(1.6F);
        mx = 150;
        my = 292;
        run(1.0F);
        st.save(out + "/play1.png", 2);
        serve(true);
        run(0.24F);
        st.save(out + "/press.png", 2);
        run(1.4F);
        serve(true);
        run(0.24F);
        st.save(out + "/cream.png", 2);
        run(1.4F);
        serve(true);
        run(0.3F);
        st.save(out + "/decor.png", 2);
        run(0.3F);
        run(0.42F);
        st.save(out + "/box.png", 2);
        run(0.55F);
        st.save(out + "/fly.png", 2);
        play(60, 0.4F);
        run(1.2F);
        st.save(out + "/clear.png", 2);
        for (int i = 0; i < 400 && g.screen() != Shell.Screen.SUMMARY; i++) run(DT / 2);
        run(2.6F);
        st.save(out + "/summary.png", 2);
        for (int sh = 2; sh <= 3; sh++) {
            g.enter();
            for (int i = 0; i < 600 && g.screen() != Shell.Screen.RUN; i++) run(DT / 2);
            play(sh == 3 ? 9 : 90, 0.45F);
            if (sh < 3) for (int i = 0; i < 900 && g.screen() != Shell.Screen.SUMMARY; i++) run(DT / 2);
        }
        run(1.0F);
        st.save(out + "/play3.png", 2);
        System.out.println("кадр: деталей " + st.parts + ", треугольников " + st.tris + ", картинок " + st.glyphs + ", в мире " + st.quads);
    }
}
