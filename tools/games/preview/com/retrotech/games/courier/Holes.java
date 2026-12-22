package com.retrotech.games.courier;

import com.retrotech.games.courier.Rules.Mode;
import com.retrotech.games.courier.Rules.World;
import com.retrotech.games.engine.*;

/** Ищет дырки в сцене: места, где не нарисовано ничего, даже неба. usage: run.sh courier.Holes <куда> ru */
public final class Holes {
    public static void main(String[] a) throws Exception {
        Shots.out = a[1];
        new java.io.File(a[1]).mkdirs();
        for (World w : World.values()) {
            Shots.open(a[0], true, 3 + w.ordinal());
            Shots.g.jump(Mode.ENDLESS, w, 1);
            int bad = 0, worst = 0;
            for (int i = 0; i < 260; i++) {
                Shots.run(i < 40 ? 0.1F : 0.4F, i % 90 < 60);
                if (i % 40 == 39 && Shots.g.screen() == Shell.Screen.RUN) Shots.g.rules().turbo = 3;
                if (Shots.g.screen() == Shell.Screen.OVER) Shots.g.jump(Mode.ENDLESS, w, 1);
                int n = 0, at = 0;
                for (int p = 0; p < Shots.st.rgb.length; p++) if ((Shots.st.rgb[p] & 0xFFFFFF) == 0xFF00FF) {
                    n++;
                    at = p;
                }
                if (n > 0) bad++;
                if (n > worst) {
                    worst = n;
                    System.out.println(w + " кадр " + i + " " + Shots.g.screen() + " дырка " + n + " точек у " + at % Cam.W + "," + at / Cam.W + " м " + (int) Shots.g.rules().way);
                    Shots.st.save(a[1] + "/hole" + w.ordinal() + ".png", 2);
                }
            }
            System.out.println(w + ": кадров с дырками " + bad + " из 260");
        }
    }
}
