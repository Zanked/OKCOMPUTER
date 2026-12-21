package com.retrotech.games.cakes;

import com.retrotech.games.engine.*;

/** Снимки редких экранов: бирки, золото, пустые бирки, перемешанный пульт, ошибка, проигрыш, пауза, справка, рекорды. */
public final class Shots2 {
    static void to(Shell.Screen s, float max) {
        for (float t = 0; t < max && Shots.g.screen() != s; t += Shots.DT) Shots.run(Shots.DT / 2);
    }

    static void save(String n) throws Exception {
        Shots.st.save(out + "/" + n + ".png", 2);
    }

    static String out;

    public static void main(String[] a) throws Exception {
        out = a[1];
        boolean ru = a.length < 3 || a[2].equals("ru");
        Shots.open(a[0], ru, 11);
        Game g = Shots.g;
        Shots.host.scores.add(new Host.Score("Zanked", 480, 5));
        Shots.host.scores.add(new Host.Score("WWWWWWWWWWWWWWWW", 31000, 14));
        Shots.host.scores.add(new Host.Score("Masha_2012", 31, 4));
        Shots.mx = 60;
        Shots.my = 60;
        Shots.run(0.5F);
        g.step(1);
        Shots.run(0.02F);
        g.step(1);
        Shots.run(0.02F);
        g.enter();
        Shots.run(0.6F);
        save("records");
        g.escape();
        Shots.run(0.1F);
        g.step(1);
        Shots.run(0.02F);
        g.step(1);
        Shots.run(0.02F);
        g.step(1);
        Shots.run(0.02F);
        g.enter();
        Shots.run(0.6F);
        save("help");
        g.escape();
        for (int sh : new int[] {3, 4, 5, 6}) {
            g.jump(sh);
            Shots.mx = 420;
            Shots.my = 240;
            to(Shell.Screen.RUN, 10);
            for (int k = 0; k < (sh == 4 ? 40 : 3); k++) {
                Shots.run(1.6F);
                if (sh == 4 && g.rules().newest() != null && g.rules().newest().gold && !g.rules().moving) break;
                Shots.serve(true);
            }
            Shots.run(sh == 6 ? 0.9F : 1.7F);
            save("shift" + sh);
        }
        g.jump(3);
        to(Shell.Screen.RUN, 10);
        Shots.run(1.5F);
        Shots.serve(true);
        Shots.run(1.7F);
        Shots.serve(false);
        Shots.run(0.42F);
        save("wrong");
        Shots.run(0.42F);
        save("eat");
        Shots.run(0.5F);
        save("yum");
        g.pause();
        Shots.run(0.3F);
        save("pause");
        g.escape();
        to(Shell.Screen.LOST, 120);
        Shots.run(1.2F);
        save("lost");
        to(Shell.Screen.OVER, 10);
        Shots.run(1.2F);
        save("over");
    }
}
