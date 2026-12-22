package com.retrotech.games.tower;

/** Обложка, баннер и картинка для магазина. usage: run.sh tower.Poster tools/games/art */
public final class Poster {
    public static void main(String[] a) throws Exception {
        Shots.open(a[0], true, 11);
        Shots.auto[0] = new Bot(2, 21);
        Shots.g.bare = true;
        Shots.g.jump(2, 3, 1);
        Shots.until(() -> Shots.g.match().towers[0].cats.size() >= 6 && Shots.g.match().towers[0].held != null, 60);
        for (int i = 0; i < 40 && Math.abs(Shots.g.match().towers[0].hookX) > 0.6F; i++) Shots.step(false);
        save(a[1], "cover", 92, 0, 5.2F, 13);
        save(a[1], "hero", 62, -6.2F, 5.0F, 13.5F);
        save(a[1], "thumb", 104, 0, 5.0F, 13);
    }

    private static void save(String dir, String n, float fov, float x, float y, float z) throws Exception {
        Shots.g.pose = new float[] {fov, x, y, z, 0, 0};
        Shots.g.frame(Shots.st, -999, -999, 0.001F);
        Shots.st.off = false;
        Shots.g.frame(Shots.st, -999, -999, 0.001F);
        Shots.st.save(dir + "/art_tower_" + n + ".png", 1);
    }
}
