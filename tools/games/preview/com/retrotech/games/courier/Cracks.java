package com.retrotech.games.courier;

import com.retrotech.games.courier.Rules.Mode;
import com.retrotech.games.courier.Rules.World;
import com.retrotech.games.engine.*;
import java.io.File;
import java.io.FileInputStream;

/** Ищет щели между кусками дороги: рисует все карты без неба, на заставке и в забеге. usage: run.sh courier.Cracks <куда> */
public final class Cracks {
    public static void main(String[] a) throws Exception {
        Shots.out = a[1];
        new File(a[1]).mkdirs();
        Model md = Model.read(new FileInputStream(a[0] + "/courier/courier.bin"));
        java.util.Set<Integer> sky = new java.util.HashSet<>();
        for (String m : new String[] {"city", "neon", "space", "sea"}) sky.add(md.id("sky_" + m));
        int all = 0;
        for (int w = -1; w < 4; w++) {
            Shots.open(a[0], true, 5 + w);
            Shots.st.skip = sky::contains;
            Shots.st.hunt = true;
            Shots.st.top = 170;
            String name = w < 0 ? "заставка" : World.values()[w].name();
            if (w >= 0) Shots.g.jump(Mode.ENDLESS, World.values()[w], 1);
            int bad = 0, worst = 0, sum = 0;
            for (int i = 0; i < 240; i++) {
                Shots.run(i < 40 && w >= 0 ? 0.08F : 0.3F, true);
                if (Shots.g.screen() == Shell.Screen.OVER) Shots.g.jump(Mode.ENDLESS, World.values()[Math.max(0, w)], 1);
                int n = Shots.st.cracks;
                boolean plates = false;                              // космос впереди: между плитами и должны быть просветы
                for (int d = -16; d < 112; d += 8) plates |= Shots.g.rules().worldAt(Shots.g.rules().way + d) == World.SPACE;
                if (n == 0 || plates) continue;
                bad++;
                sum += n;
                if (n > worst) {
                    worst = n;
                    Shots.st.save(a[1] + "/crack" + w + ".png", 2);
                }
            }
            all += sum;
            System.out.println(name + ": кадров со щелями " + bad + " из 240, точек " + sum + ", худший кадр " + worst);
        }
        System.exit(all > 0 ? 1 : 0);
    }
}
