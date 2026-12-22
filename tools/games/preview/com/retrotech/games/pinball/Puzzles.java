package com.retrotech.games.pinball;

/** Кадры для «Пазлов»: три стола «Мурбола» крупно. usage: run.sh pinball.Puzzles <куда> */
public final class Puzzles {
    public static void main(String[] a) throws Exception {
        for (int t = 0; t < 3; t++) {
            Shots.open(a[0], true, 11 + t);
            Shots.auto = new Auto(5 + t, 0.95F);
            Shots.g.bare = true;
            Shots.g.jump(0, t);
            Shots.until(() -> Shots.g.rules().t.balls.size() > 2, 300);
            Shots.run(1.1F);
            float[][] p = {{70, 0, 13.5F, 1, 0, 0, -9.2F}, {62, -2.4F, 12.5F, 2.0F, -1F, 0, -8.6F}, {64, 0, 12F, 6, 0, 0, -4F}};
            for (int i = 0; i < 3; i++) {
                Shots.g.pose = p[i];
                Shots.st.off = false;
                Shots.g.frame(Shots.st, -999, -999, 0.001F);
                Shots.st.save(a[1] + "/pin_" + t + "_" + i + ".png", 1);
            }
        }
        System.exit(0);
    }
}
