package com.retrotech.games.pinball;

/** Обложка, баннер и картинка для магазина. usage: run.sh pinball.Poster tools/games/art */
public final class Poster {
    public static void main(String[] a) throws Exception {
        Shots.open(a[0], true, 11);
        Shots.auto = new Auto(5, 0.95F);
        Shots.g.bare = true;
        Shots.g.jump(0, 0);
        Shots.until(() -> Shots.g.rules().t.balls.size() > 2 && Shots.g.rules().hungry() | Shots.g.rules().multiball, 300);
        Shots.run(1.1F);
        save(a[1], "cover", 78, 0, 13.5F, 1, -0.5F, 0, -10.2F);
        save(a[1], "hero", 56, -4.4F, 12.5F, 1.0F, -5.4F, 0, -10.6F);
        save(a[1], "thumb", 96, 0, 13.5F, 0, -0.5F, 0, -10.2F);
    }

    private static void save(String dir, String n, float... pose) throws Exception {
        Shots.g.pose = pose;
        Shots.st.off = false;
        Shots.g.frame(Shots.st, -999, -999, 0.001F);
        Shots.st.save(dir + "/art_pinball_" + n + ".png", 1);
    }
}
