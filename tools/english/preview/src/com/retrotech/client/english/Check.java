package com.retrotech.client.english;

import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.Theme;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.TreeMap;
import net.minecraft.client.gui.GuiGraphics;

/** Проверка всего курса без игры: каждый урок в обоих размерах, все страницы, случайные нажатия. */
final class Check {
    static int bad;
    static final TreeMap<String, Integer> SAY = new TreeMap<>();

    static void err(String s) {
        bad++;
        String kind = s.replaceAll("[«\\[].*", "").replaceAll("[a-z_0-9]+/\\d", "").replaceAll("\\d+", "");
        if (SAY.merge(kind, 1, Integer::sum) <= 4) System.out.println("! " + s);
    }

    static void fresh() {
        Progress.forget();
        com.retrotech.client.Profile.dir = Path.of("/tmp/en/profile" + System.nanoTime());
    }

    public static void main(String[] a) throws Exception {
        OsDraw.root = a[0];
        OsDraw.off = true;
        Theme.set(false, 0);
        fresh();
        Course c = Course.get();
        int tasks = 0;
        TreeMap<Task.Kind, Integer> kinds = new TreeMap<>();
        for (int[] z : new int[][] {{436, 266}, {424, 256}, {480, 300}, {124, 160}}) {
            boolean s = z[0] < 200;
            GuiGraphics g = new GuiGraphics(z[0], z[1]);
            for (int seed = 0; seed < 3; seed++) for (Course.Unit u : c.units) for (int p = 0; p < 6; p++) {
                Maker m = new Maker(s, seed * 1000L + u.index * 10 + p);
                java.util.List<Task> l = m.lesson(u, p);
                if (l.size() < 8) err("короткий урок " + u.id + "/" + p + " " + l.size() + " " + s);
                for (Task t : l) {
                    tasks++;
                    kinds.merge(t.kind, 1, Integer::sum);
                    String where = u.id + "/" + p + " " + t.kind + " «" + (t.word != null ? t.word.en() : t.en) + "» " + z[0];
                    Koto k = new Koto();
                    k.begin(z[0], z[1], -99, -99, s);
                    k.lesson = new Lesson(k, Lesson.Mode.LESSON, u, p, java.util.List.of(t, t), m);
                    int cut = OsDraw.CUT.size(), out = OsDraw.OUTSIDE.size();
                    k.lesson.settle();
                    k.lesson.render(g);
                    if (OsDraw.CUT.size() > cut) err("обрезано: " + where + " " + OsDraw.CUT);
                    if (OsDraw.OUTSIDE.size() > out) err("за краем: " + where + " " + OsDraw.OUTSIDE);
                    int lim = s ? 137 : z[1] - 38;
                    if (k.lesson.low > lim) err("низ " + k.lesson.low + " > " + lim + ": " + where);
                    if (t.kind == Task.Kind.PICTURE && t.pairs.length != 4) err("картинок " + t.pairs.length + " " + where);
                    if (t.kind == Task.Kind.PAIRS && t.pairs.length < 3) err("пар " + t.pairs.length + " " + where);
                    if (t.opts.length > 0) {
                        if (t.opts.length < 2) err("вариантов мало " + where);
                        for (int i = 0; i < t.opts.length; i++) for (int j = 0; j < i; j++) if (t.opts[i].equalsIgnoreCase(t.opts[j])) err("одинаковые варианты " + where);
                    }
                    if (!t.graded()) continue;
                    boolean ok = seed != 1;
                    k.lesson.auto(ok);
                    k.lesson.settle();
                    k.lesson.render(g);
                    if (OsDraw.CUT.size() > cut) err("обрезано в разборе: " + where + " " + OsDraw.CUT);
                    if (OsDraw.OUTSIDE.size() > out) err("за краем в разборе: " + where + " " + OsDraw.OUTSIDE);
                    if (ok && k.lesson.mistakes > 0) err("верный ответ не принят: " + where + " " + String.join("|", t.target));
                    if (!ok && t.kind != Task.Kind.PAIRS && k.lesson.mistakes == 0 && t.target.length != 1 && !palindrome(t.target)) err("ошибка засчитана: " + where + " " + String.join("|", t.target));
                    OsDraw.CUT.clear();
                    OsDraw.OUTSIDE.clear();
                }
            }
        }
        System.out.println("заданий " + tasks + " " + kinds + ", ошибок " + bad);
        // страницы
        Shots.demo();
        for (int[] z : new int[][] {{436, 266}, {424, 256}, {480, 300}, {124, 160}}) {
            boolean s = z[0] < 200;
            GuiGraphics g = new GuiGraphics(z[0], z[1]);
            for (int pass = 0; pass < 2; pass++) {
                if (pass == 1) Progress.put("open", 5);
                for (Koto.Page p : Koto.Page.values()) for (int i = 0; i < 100; i++) {
                    Koto k = new Koto();
                    k.open();
                    k.show(p, p == Koto.Page.WORDS ? i % 3 : i % 4, c.units.get(i % 96), i % c.units.get(i % 96).lines.size());
                    k.render(g, z[0], z[1], -99, -99, s);
                    k.scrollTo(i);
                    k.render(g, z[0], z[1], -99, -99, s);
                    if (!OsDraw.CUT.isEmpty()) err("страница " + p + " " + i + " " + z[0] + " обрезано " + OsDraw.CUT);
                    if (!OsDraw.OUTSIDE.isEmpty()) err("страница " + p + " " + i + " " + z[0] + " за краем " + OsDraw.OUTSIDE);
                    OsDraw.CUT.clear();
                    OsDraw.OUTSIDE.clear();
                }
            }
        }
        System.out.println("страницы проверены, ошибок " + bad);
        // случайные нажатия
        long end = System.nanoTime() + (a.length > 1 ? Integer.parseInt(a[1]) : 40) * 1_000_000_000L;
        Random r = new Random(7);
        int frames = 0, games = 0;
        GuiGraphics w = new GuiGraphics(436, 266), ph = new GuiGraphics(124, 160);
        while (System.nanoTime() < end) {
            if (games % 5 == 0) {
                fresh();
                if (r.nextBoolean()) Shots.demo();
                if (r.nextBoolean()) Progress.put("open", 5);
            }
            games++;
            Koto k = new Koto();
            boolean s = r.nextBoolean();
            GuiGraphics g = s ? ph : w;
            k.open();
            k.render(g, g.w, g.h, -99, -99, s);
            for (int i = 0; i < 3000; i++) {
                if (k.lesson != null && r.nextInt(3) == 0) k.lesson.auto(r.nextInt(4) > 0);
                else if (k.game != null && r.nextInt(3) == 0) k.game.auto(r);
                else k.random(r);
                k.render(g, g.w, g.h, r.nextInt(g.w), r.nextInt(g.h), s);
                frames++;
                if (g.pose().depth() != 0) err("стек поз");
            }
            Awards.FRESH.clear();
        }
        System.out.println("случайных кадров " + frames + " за " + games + " запусков, ошибок " + bad);
        for (String q : OsDraw.CUT) System.out.println("обрезано: " + q);
        for (String q : OsDraw.OUTSIDE) System.out.println("за краем: " + q);
        try (var o = Files.newBufferedWriter(Path.of("/tmp/en/asked.txt"))) {
            for (var e : Voice.ASKED.entrySet()) for (String t : e.getValue()) o.write(e.getKey() + "\t" + t + "\n");
        }
    }

    private static boolean palindrome(String[] t) {
        java.util.List<String> l = new java.util.ArrayList<>(java.util.Arrays.asList(t));
        java.util.Collections.reverse(l);
        return Task.same(l, t);
    }
}
