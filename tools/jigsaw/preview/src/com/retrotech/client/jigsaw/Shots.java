package com.retrotech.client.jigsaw;

import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.Theme;
import com.retrotech.jigsaw.JigBoard;
import com.retrotech.jigsaw.JigRooms;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.util.UUID;
import javax.imageio.ImageIO;
import net.minecraft.client.gui.GuiGraphics;

/** Снимки экранов без игры: Shots корень куда [dark] [en]. */
final class Shots {
    static String out, only;

    static void save(String name, Jig k, boolean small, int mx, int my) throws Exception {
        if (only != null && !name.contains(only)) return;
        int w = small ? 124 : 452, h = small ? 160 : 272;
        GuiGraphics g = new GuiGraphics(w, h);
        for (int i = 0; i < 24; i++) {
            JigNet.step();
            OsDraw.off = i < 23;
            k.render(g, w, h, mx, my, small);
            Thread.sleep(12);
        }
        int z = 3;
        BufferedImage b = new BufferedImage(w * z, h * z, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h * z; y++) for (int x = 0; x < w * z; x++) b.setRGB(x, y, g.px[y / z * w + x / z] & 0xFFFFFF);
        ImageIO.write(b, "png", new File(out + "/" + (small ? "p_" : "w_") + name + ".png"));
    }

    static void demo() {
        int i = 0;
        for (Shelf.Pic p : Shelf.ALL) {
            i++;
            if (i % 3 == 0) JigSave.done(p.key(), 1, 60_000 + i * 7000);
            if (i % 4 == 1) JigSave.keep(p.key(), 1, i, 50_000, i % 20 + 2, new JigBoard(1, i).save());
        }
        JigSave.mine("m:photo1", "21.12 11:40");
        JigSave.done("m:photo1", 2, 200_000);
        long d = JigSave.today();
        for (int q = 1; q < 6; q++) JigSave.dayDone(d - q, 300_000 + q);
        JigNet.TOP.clear();
        JigNet.TOP.add(new JigNet.Top("Barsik", 191_000, false));
        JigNet.TOP.add(new JigNet.Top("Murka_2012", 245_000, false));
    }

    static JigBoard half(int size, long seed, int n) {
        JigBoard b = new JigBoard(size, seed);
        java.util.Random r = new java.util.Random(4);
        while (b.placed() < n) b.solve(r.nextInt(b.n));
        return b;
    }

    public static void main(String[] a) throws Exception {
        OsDraw.root = a[0];
        out = a[1];
        new File(out).mkdirs();
        boolean dark = false;
        for (int i = 2; i < a.length; i++) {
            if (a[i].equals("dark")) dark = true;
            else if (a[i].equals("en")) OsDraw.lang = "en";
            else only = a[i];
        }
        com.retrotech.client.Profile.dir = Path.of("/tmp/jw/profile" + System.nanoTime());
        Theme.set(dark, 0);
        for (boolean s : new boolean[] {false, true}) {
            Jig k = new Jig();
            JigArt.photos = 0;
            java.lang.reflect.Field d = JigSave.class.getDeclaredField("data");
            d.setAccessible(true);
            d.set(null, null);
            JigSave.version++;
            JigNet.reset();
            com.retrotech.client.Profile.dir = Path.of("/tmp/jw/profile" + System.nanoTime());
            k.open();
            for (Jig.Page p : new Jig.Page[] {Jig.Page.PHOTOS, Jig.Page.FRIENDS, Jig.Page.DONE}) {
                k.go(p);
                save("00_empty_" + p, k, s, -99, -99);
            }
            JigArt.photos = 9;
            demo();
            UUID b2 = new UUID(0, 2), m3 = new UUID(0, 3);
            JigNet.reset();
            int room = JigNet.server.create(b2, "Barsik", "b:pinball", "x", 3, 77, half(3, 77, 40).save(), 90_000);
            JigNet.server.join(m3, "Murka_2012", room);
            JigNet.server.create(new UUID(0, 4), "Steve", "b:reef", "x", 1, 7, half(1, 7, 9).save(), 30_000);
            for (Jig.Page p : Jig.Page.values()) {
                k.go(p);
                save("0" + (1 + p.ordinal()) + "_" + p, k, s, -99, -99);
            }
            k.go(Jig.Page.PICS);
            k.scrollMax = 900;
            k.scroll = k.target = 260;
            save("07_scroll", k, s, -99, -99);
            int[][] tr = {{0, 3, 2}, {1, 8, 3}, {2, 24, 6}, {3, 50, 6}, {4, 60, 8}};
            for (int i = 0; i < 5; i++) {
                k.play(Shelf.ALL.get(i * 7).key(), Shelf.ALL.get(i * 7).name(), i);
                k.render(new GuiGraphics(s ? 124 : 452, s ? 160 : 272), s ? 124 : 452, s ? 160 : 272, -99, -99, s);
                k.table.demo(tr[i][1], s ? 0 : tr[i][2], i);
                k.table.ms = 504_000;
                save("1" + i + "_table", k, s, -99, -99);
                if (i == 2) {
                    k.table.steal();
                    save("20_murr", k, s, -99, -99);
                    // взять из лотка и поднести
                    int x = s ? 40 : 330, y = s ? 115 : 75;
                    k.press(x, y);
                    k.move(x, y - 12);
                    k.move(s ? 60 : 160, s ? 60 : 120);
                    save("21_hold", k, s, s ? 60 : 160, s ? 60 : 120);
                    k.release(s ? 60 : 160, s ? 60 : 120);
                }
            }
            k.table.demo(999, 0, 1);
            k.table.ms = 754_000;
            save("30_done", k, s, -99, -99);
            k.look("b:city", 2);
            save("31_look", k, s, -99, -99);
            k.go(Jig.Page.FRIENDS);
            k.back();
            JigNet.join(room);
            java.lang.reflect.Field f = Jig.class.getDeclaredField("joining");
            f.setAccessible(true);
            f.set(k, true);
            java.lang.reflect.Field f2 = Jig.class.getDeclaredField("joinFrom");
            f2.setAccessible(true);
            f2.set(k, JigNet.stateAt);
            for (int i = 0; i < 12; i++) {
                JigNet.step();
                k.render(new GuiGraphics(s ? 124 : 452, s ? 160 : 272), s ? 124 : 452, s ? 160 : 272, 100, 100, s);
            }
            JigBoard q = new JigBoard(3, 77);
            q.load(JigNet.state.board());
            int h1 = -1, h2 = -1;
            for (int p = 0; p < q.n; p++) if (q.tray(p)) {
                if (h1 < 0) h1 = p;
                else if (h2 < 0 && p > 60) h2 = p;
            }
            JigNet.server.lift(b2, 1, h1, 60, 20);
            JigNet.server.lift(m3, 1, h2, -30, -40);
            JigNet.server.move(b2, 80 + q.cx(h1 % q.nx) - 10, 20 + q.cy(h1 / q.nx) + 12, 70, 20);
            JigNet.server.move(m3, -30 + q.cx(h2 % q.nx) + 9, -40 + q.cy(h2 / q.nx) + 12, -30, -40);
            save("40_friends", k, s, 100, 100);
            k.close();
        }
    }
}
