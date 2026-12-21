package com.retrotech.games.engine;

import java.io.File;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.TreeSet;

/** Общие проверки игр: все тексты влезают и есть в шрифте, все общие кнопки нажимаются мышкой, кадр стоит недорого. */
public final class Trial {
    public interface Make {
        Shell make(Host h, long seed);
    }

    public interface Play {
        void play(Shell g, Blank st, FakeHost h) throws Exception;
    }

    public static void need(boolean ok, String what) {
        if (!ok) throw new IllegalStateException("не работает: " + what);
    }

    public static void idle(Shell g, Blank st, double x, double y, float sec) {
        for (float t = 0; t < sec; t += 0.03F) g.frame(st, x, y, 0.03F);
    }

    public static void tap(Shell g, Blank st, double x, double y) {
        g.frame(st, x, y, 0.03F);
        g.click(x, y);
        g.frame(st, x, y, 0.03F);
    }

    /** Пройти игру на двух языках (play) и собрать строки, которые пришлось резать или мельчить, и те, что не показались. */
    public static void texts(String res, String game, Make make, Play play) throws Exception {
        for (boolean ru : new boolean[] {true, false}) {
            Set<String> cut = new LinkedHashSet<>(), used = new TreeSet<>();
            FakeHost h = new FakeHost(new File(res + "/lang"), game, ru) {
                @Override
                public String tr(String key, Object... args) {
                    used.add(key);
                    return super.tr(key, args);
                }
            };
            for (String k : h.keys()) if (!Ui.known(h.tr(k).replace("%s", "9").replace("|", ""))) System.out.println("НЕТ БУКВ: " + k);
            used.clear();
            Ui.onCut = cut::add;
            h.scores.add(new Host.Score("Zanked", 48000, 15));
            Blank st = new Blank();
            Shell g = make.make(h, 3);
            idle(g, st, 0, 0, 1);
            for (double[] p : new double[][] {{126, 277}, {240, 277}}) {
                tap(g, st, p[0], p[1]);
                idle(g, st, 0, 0, 0.6F);
                g.escape();
                idle(g, st, 0, 0, 0.2F);
            }
            play.play(g, st, h);
            h.scores.clear();
            g = make.make(h, 4);
            idle(g, st, 0, 0, 0.5F);
            Ui.onCut = null;
            Set<String> idle = new TreeSet<>(h.keys());
            idle.removeAll(used);
            System.out.println(game + " " + (ru ? "ru" : "en") + ": строк " + h.keys().size() + ", не влезли: " + cut + (idle.isEmpty() ? "" : ", не показаны: " + idle));
        }
    }

    /** Меню, справка, рекорды, звук, пауза, заново, выход — одной мышкой. */
    public static void buttons(String res, String game, Make make) throws Exception {
        FakeHost h = new FakeHost(new File(res + "/lang"), game, true);
        Shell g = make.make(h, 9);
        Blank st = new Blank();
        idle(g, st, 0, 0, 1);
        tap(g, st, 126, 277);
        need(g.screen() == Shell.Screen.RECORDS, "рекорды");
        idle(g, st, 0, 0, 0.5F);
        tap(g, st, 240, 245);
        need(g.screen() == Shell.Screen.TITLE, "назад из рекордов");
        tap(g, st, 240, 277);
        need(g.screen() == Shell.Screen.HELP, "справка");
        idle(g, st, 0, 0, 0.5F);
        tap(g, st, 240, 255);
        need(g.screen() == Shell.Screen.TITLE, "назад из справки");
        tap(g, st, 460, 18);
        need(!h.flag("music", true), "музыка");
        tap(g, st, 432, 18);
        need(!h.flag("sound", true), "звук");
        tap(g, st, 240, 248);
        idle(g, st, 0, 0, 5);
        need(g.screen() == Shell.Screen.RUN, "играть");
        tap(g, st, 14, 38);
        need(g.paused(), "пауза");
        tap(g, st, 240, 117);
        need(!g.paused(), "дальше");
        g.keyDown('P');
        need(g.paused(), "пауза клавишей");
        g.keyDown('P');
        need(!g.paused(), "снять паузу клавишей");
        g.pause();
        tap(g, st, 240, 144);
        need(h.flag("music", true), "музыка в паузе");
        tap(g, st, 240, 170);
        need(h.flag("sound", true), "звук в паузе");
        tap(g, st, 240, 196);
        idle(g, st, 0, 0, 5);
        need(!g.paused() && g.screen() == Shell.Screen.RUN, "заново");
        g.pause();
        tap(g, st, 240, 222);
        idle(g, st, 0, 0, 1.5F);
        need(g.screen() == Shell.Screen.TITLE, "в меню");
        tap(g, st, 354, 277);
        need(g.finished(), "выход");
        System.out.println(game + ": общие кнопки нажимаются мышкой");
    }

    /** Сколько стоит кадр процессору и сколько мусора оставляет. */
    public static void speed(String game, Shell g, Blank st, Runnable step) {
        for (int i = 0; i < 20000; i++) {
            g.frame(st, 300, 200, 1 / 60F);
            if (i % 20 == 0) step.run();
        }
        long c0 = st.calls, t0 = System.nanoTime();
        int n = 20000, parts = 0;
        com.sun.management.ThreadMXBean b = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long id = Thread.currentThread().threadId(), m0 = b.getThreadAllocatedBytes(id);
        for (int i = 0; i < n; i++) {
            g.frame(st, 300, 200, 1 / 60F);
            parts = Math.max(parts, st.parts);
            if (i % 20 == 0) step.run();
        }
        System.out.printf("%s: кадр на процессоре %.3f мс, вызовов рисования %d (деталей до %d), мусора %d байт%n", game, (System.nanoTime() - t0) / 1e6 / n, (st.calls - c0) / n, parts, (b.getThreadAllocatedBytes(id) - m0) / n);
    }

    /** Десятая часть — половина — девять десятых забегов кончились не дальше. */
    public static String spread(int[] far, int runs) {
        int seen = 0, lo = 0, mid = 0, hi = 0;
        for (int i = 0; i < far.length; i++) {
            seen += far[i];
            if (lo == 0 && seen * 10 >= runs) lo = i;
            if (mid == 0 && seen * 2 >= runs) mid = i;
            if (hi == 0 && seen * 10 >= runs * 9) hi = i;
        }
        return lo + "–" + mid + "–" + hi + " ";
    }

    private Trial() {}
}
