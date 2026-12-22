package com.retrotech.client.english;

import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.Theme;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;
import net.minecraft.client.gui.GuiGraphics;

/** Снимки экранов без игры: Shots корень куда [dark]. */
final class Shots {
    static String out;

    static void save(String name, Koto k, boolean small, int mx, int my) throws Exception {
        int w = small ? 124 : 436, h = small ? 160 : 266;
        GuiGraphics g = new GuiGraphics(w, h);
        for (int i = 0; i < 2; i++) {
            java.util.Arrays.fill(g.px, 0xFF9FC0F0);
            k.render(g, w, h, mx, my, small);
        }
        int z = 3;
        BufferedImage b = new BufferedImage(w * z, h * z, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h * z; y++) for (int x = 0; x < w * z; x++) b.setRGB(x, y, g.px[y / z * w + x / z] & 0xFFFFFF);
        ImageIO.write(b, "png", new File(out + "/" + (small ? "p_" : "w_") + name + ".png"));
    }

    static void demo() {
        Course c = Course.get();
        Progress.put("hello", 1);
        Random r = new Random(4);
        for (int i = 0; i < 300; i++) Progress.answer(c.words.get(i), r.nextInt(6) > 0);
        for (int i = 0; i < 9; i++) for (int j = 0; j < 6; j++) Progress.pass(c.units.get(i), j, 1 + r.nextInt(3));
        for (int j = 0; j < 3; j++) Progress.pass(c.units.get(9), j, 3);
        for (int d = 6; d >= 1; d--) Progress.put("d." + (Progress.today() - d), 10 + r.nextInt(60));
        Progress.put("day", Progress.today() - 1);
        Progress.put("streak", 11);
        Progress.put("best", 11);
        Progress.earn(25, 340);
        Awards.check();
        Awards.FRESH.clear();
    }

    public static void main(String[] a) throws Exception {
        OsDraw.root = a[0];
        out = a[1];
        new File(out).mkdirs();
        com.retrotech.client.Profile.dir = Path.of("/tmp/en/profile" + System.nanoTime());
        Theme.set(a.length > 2, 0);
        Course c = Course.get();
        for (boolean s : new boolean[] {false, true}) {
            Progress.forget();
            com.retrotech.client.Profile.dir = Path.of("/tmp/en/profile" + System.nanoTime());
            Koto k = new Koto();
            k.open();
            save("00_hello", k, s, -99, -99);
            demo();
            k = new Koto();
            k.open();
            k.show(Koto.Page.HOME, 0, c.units.get(1), 0);
            save("01_home", k, s, -99, -99);
            k.show(Koto.Page.HOME, 0, c.units.get(65), 0);
            save("02_home2", k, s, -99, -99);
            k.show(Koto.Page.TOPICS, 0, c.units.get(9), 0);
            save("03_topics", k, s, -99, -99);
            k.show(Koto.Page.LEVEL, 0, c.units.get(40), 0);
            save("04_level", k, s, -99, -99);
            k.show(Koto.Page.WORDS, 0, null, 0);
            save("05_words", k, s, 200, 100);
            k.show(Koto.Page.STORIES, 0, null, 0);
            save("06_stories", k, s, -99, -99);
            k.show(Koto.Page.STORY, 0, c.units.get(1), 5);
            save("07_story", k, s, s ? 40 : 200, s ? 60 : 90);
            k.show(Koto.Page.RULES, 0, null, 0);
            save("08_rules", k, s, -99, -99);
            k.show(Koto.Page.RULE, 0, c.units.get(2), 0);
            save("09_rule", k, s, -99, -99);
            k.show(Koto.Page.GAMES, 0, null, 0);
            save("10_games", k, s, -99, -99);
            for (int i = 0; i < 4; i++) {
                k.show(Koto.Page.CAT, i, null, 0);
                save("1" + (1 + i) + "_cat", k, s, -99, -99);
            }
            for (int i = 0; i < 4; i++) {
                k = new Koto();
                k.open();
                k.play(i);
                for (int f = 0; f < 90; f++) {
                    save("2" + i + "_game", k, s, s ? 60 : 200, 90);
                    Thread.sleep(f < 89 ? 25 : 0);
                }
            }
            // по одному заданию каждого вида: спрошено, верно, ошибка
            Maker m = new Maker(s, 5);
            java.util.EnumSet<Task.Kind> seen = java.util.EnumSet.noneOf(Task.Kind.class);
            for (int u : new int[] {1, 6, 33, 70, 92}) for (int p = 0; p < 6; p++) for (Task t : m.lesson(c.units.get(u), p)) {
                if (!seen.add(t.kind)) continue;
                Koto q = new Koto();
                q.begin(s ? 124 : 436, s ? 160 : 266, -99, -99, s);
                q.lesson = new Lesson(q, Lesson.Mode.LESSON, c.units.get(u), p, java.util.List.of(t, t), m);
                Thread.sleep(260);
                String n = "3" + String.format("%02d", t.kind.ordinal()) + "_" + t.kind;
                save(n, q, s, -99, -99);
                if (!t.graded()) continue;
                q.lesson.auto(t.kind.ordinal() % 2 == 0);
                Thread.sleep(260);
                save(n + "_ans", q, s, -99, -99);
            }
            Koto q = new Koto();
            q.open();
            q.begin(s ? 124 : 436, s ? 160 : 266, -99, -99, s);
            q.start(c.units.get(1), 5);
            while (!q.lesson.finished) q.lesson.auto(true);
            Thread.sleep(900);
            save("40_result", q, s, -99, -99);
        }
    }
}
