package com.retrotech.games.tower;

/** Кадры для «Пазлов»: город котиков на разной высоте. usage: run.sh tower.Puzzles <куда> */
public final class Puzzles {
    public static void main(String[] a) throws Exception {
        for (int run = 0; run < 3; run++) {
            Shots.open(a[0], true, 11 + run * 5);
            Shots.auto = new Bot[4];
            Shots.auto[0] = new Bot(2, 21 + run);
            Shots.g.bare = true;
            Shots.g.jump(run == 2 ? 0 : 2, run == 2 ? 0 : 3, 1);
            int[] want = {6, 15, 40};
            boolean ok = Shots.until(() -> Shots.g.match().towers[0].cats.size() >= want[Shots.auto[0] == null ? 0 : now] && Shots.g.match().towers[0].held != null, 400);
            float top = Shots.g.match().towers[0].cats.size();
            System.out.println(run + " cats " + top + " " + ok);
            for (int i = 0; i < 5; i++) save(a[1], run + "_" + i, new float[] {62, 70, 62, 80, 56}[i], new float[] {-6.2F, 0, 4, -2, -5}[i], 5F + new float[] {0, 2.5F, 4, 6, 8}[i] * run * (run == 2 ? 1.6F : 1), 13.5F);
            if (run == 2) for (int i = 5; i < 9; i++) save(a[1], run + "_" + i, new float[] {76, 70, 64, 80}[i - 5], new float[] {-5, -4.5F, -5, -3.5F}[i - 5], new float[] {31, 32, 32, 30}[i - 5], 13.5F);
            now++;
        }
        System.exit(0);
    }

    static int now;

    private static void save(String dir, String n, float fov, float x, float y, float z) throws Exception {
        Shots.g.pose = new float[] {fov, x, y, z, 0, 0};
        Shots.g.frame(Shots.st, -999, -999, 0.001F);
        Shots.st.off = false;
        Shots.g.frame(Shots.st, -999, -999, 0.001F);
        Shots.st.save(dir + "/tower_" + n + ".png", 1);
    }
}
