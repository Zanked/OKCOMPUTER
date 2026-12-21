package com.retrotech.games.cakes;

import java.io.File;
import java.io.FileInputStream;
import java.util.LinkedHashSet;
import java.util.Random;
import java.util.Set;

/** Проверки без картинок: тексты влезают на обоих языках, игра не падает и не застревает, сложность растёт плавно. */
public final class Check {
    /** Ничего не рисует, но следит, чтобы интерфейс не вылезал за экран. */
    static final class Blank implements Stage {
        long calls;
        int parts;

        @Override
        public void begin(Cam cam) {
            parts = 0;
        }

        @Override
        public void part(int id, float[] m, int color, boolean blend) {
            calls++;
            parts++;
            for (float f : m) if (!Float.isFinite(f)) throw new IllegalStateException("матрица сломана у детали " + id);
        }

        @Override
        public void quad(float[] p, Spr s, int color) {
            calls++;
        }

        @Override
        public void spark(float x, float y, float w, float h, float depth, Spr s, int color) {
            calls++;
            if (!Float.isFinite(x + y + depth)) throw new IllegalStateException("частица сломана");
        }

        @Override
        public void end() {}

        @Override
        public void glyph(int u, int v, int uw, int vh, float x, float y, float w, float h, int color) {
            calls++;
            if (!Float.isFinite(x + y + w + h)) throw new IllegalStateException("картинка сломана");
        }
    }

    static Model md;
    static String res;

    static Game game(FakeHost h, long seed) {
        return new Game(md, h, seed);
    }

    public static void main(String[] a) throws Exception {
        res = a[0];
        md = Model.read(new FileInputStream(res + "/cakes/cakes.bin"));
        texts();
        buttons();
        fuzz();
        balance();
        speed();
    }

    // ------------------------------------------------------------------ тексты
    static void texts() throws Exception {
        for (boolean ru : new boolean[] {true, false}) {
            Set<String> cut = new LinkedHashSet<>(), used = new java.util.TreeSet<>();
            Ui.onCut = cut::add;
            FakeHost h = new FakeHost(new File(res + "/lang"), ru) {
                @Override
                public String tr(String key, Object... args) {
                    used.add("retrotech_games.cakes." + key);
                    return super.tr(key, args);
                }
            };
            h.scores.add(new Host.Score("Zanked", 48000, 15));
            for (String k : h.keys()) if (!Ui.known(h.tr(k.substring("retrotech_games.cakes.".length())).replace("%s", "9").replace("|", ""))) System.out.println("НЕТ БУКВ: " + k);
            used.clear();
            Blank st = new Blank();
            Game g = game(h, 3);
            for (int i = 0; i < 100; i++) g.frame(st, 0, 0, 0.03F);
            for (int k = 1; k <= 3; k++) {                               // справка и рекорды
                g.step(1);
                g.frame(st, 0, 0, 0.03F);
                g.step(1);
                g.frame(st, 0, 0, 0.03F);
                if (k == 2) {
                    g.step(1);
                    g.frame(st, 0, 0, 0.03F);
                }
                g.enter();
                for (int i = 0; i < 30; i++) g.frame(st, 0, 0, 0.03F);
                g.escape();
                for (int i = 0; i < 5; i++) g.frame(st, 0, 0, 0.03F);
            }
            for (int sh = 1; sh <= 12; sh++) {
                g.jump(sh);
                Random r = new Random(sh);
                for (int i = 0; i < 9000 && g.screen() != Game.Screen.SUMMARY && g.screen() != Game.Screen.OVER; i++) {
                    g.frame(st, 300, 200, 0.03F);
                    if (g.screen() == Game.Screen.RUN && i % 12 == 0) bot(g, r, sh % 3 == 0 ? 0.35F : 0.04F);
                    if (i % 500 == 499) {
                        g.pause();
                        for (int k = 0; k < 4; k++) {
                            g.frame(st, 0, 0, 0.03F);
                            if (k == 1 && sh == 2) g.music();
                        }
                        g.escape();
                    }
                }
                for (int i = 0; i < 90; i++) g.frame(st, 300, 200, 0.03F);
            }
            h.scores.clear();
            g = game(h, 4);
            for (int i = 0; i < 20; i++) g.frame(st, 0, 0, 0.03F);
            h.flag("sound", true, false);
            g.jump(2);
            for (int i = 0; i < 6000 && g.screen() != Game.Screen.OVER; i++) {      // пара тортов — и ждём, пока курьер уедет
                g.frame(st, 300, 200, 0.03F);
                if (g.screen() == Game.Screen.RUN && i % 12 == 0 && g.rules().delivered < 2) bot(g, new Random(i), 0);
                if (i == 200) g.pause();
                if (i == 205) g.escape();
            }
            for (int i = 0; i < 60; i++) g.frame(st, 300, 200, 0.03F);
            Ui.onCut = null;
            Set<String> idle = new java.util.TreeSet<>(h.keys());
            idle.removeAll(used);
            System.out.println((ru ? "ru" : "en") + ": строк " + h.keys().size() + ", не влезли: " + cut + (idle.isEmpty() ? "" : ", не показаны: " + idle));
        }
    }

    // ------------------------------------------------------------------ все кнопки нажимаются мышкой
    static void need(boolean ok, String what) {
        if (!ok) throw new IllegalStateException("кнопка не работает: " + what);
    }

    static void wait(Game g, Blank st, double x, double y, float sec) {
        for (float t = 0; t < sec; t += 0.03F) g.frame(st, x, y, 0.03F);
    }

    static void tap(Game g, Blank st, double x, double y) {
        g.frame(st, x, y, 0.03F);
        g.click(x, y);
        g.frame(st, x, y, 0.03F);
    }

    static void buttons() throws Exception {
        FakeHost h = new FakeHost(new File(res + "/lang"), true);
        Game g = game(h, 9);
        Blank st = new Blank();
        wait(g, st, 0, 0, 1);
        tap(g, st, 126, 277);
        need(g.screen() == Game.Screen.RECORDS, "рекорды");
        wait(g, st, 0, 0, 0.5F);
        tap(g, st, 240, 245);
        need(g.screen() == Game.Screen.TITLE, "назад из рекордов");
        tap(g, st, 240, 277);
        need(g.screen() == Game.Screen.HELP, "справка");
        wait(g, st, 0, 0, 0.5F);
        tap(g, st, 240, 255);
        need(g.screen() == Game.Screen.TITLE, "назад из справки");
        tap(g, st, 460, 18);
        need(!h.flag("music", true), "музыка");
        tap(g, st, 432, 18);
        need(!h.flag("sound", true), "звук");
        tap(g, st, 240, 248);
        wait(g, st, 0, 0, 5);
        need(g.screen() == Game.Screen.RUN, "играть");
        tap(g, st, 14, 38);
        need(g.paused(), "пауза");
        tap(g, st, 240, 117);
        need(!g.paused(), "дальше");
        g.pauseKey();
        need(g.paused(), "пауза клавишей");
        g.pauseKey();
        need(!g.paused(), "снять паузу клавишей");
        g.pause();
        tap(g, st, 240, 144);
        need(h.flag("music", true), "музыка в паузе");
        tap(g, st, 240, 170);
        need(h.flag("sound", true), "звук в паузе");
        tap(g, st, 240, 196);
        wait(g, st, 0, 0, 5);
        need(!g.paused() && g.screen() == Game.Screen.RUN, "заново");
        g.pause();
        tap(g, st, 240, 222);
        wait(g, st, 0, 0, 1.5F);
        need(g.screen() == Game.Screen.TITLE, "в меню");
        g.jump(1);
        Random r = new Random(2);
        for (int i = 0; i < 9000 && g.screen() != Game.Screen.SUMMARY; i++) {
            g.frame(st, 300, 100, 0.03F);
            if (g.screen() == Game.Screen.RUN && i % 12 == 0) bot(g, r, 0);
        }
        wait(g, st, 0, 0, 2);
        tap(g, st, 240, 241);
        wait(g, st, 0, 0, 1);
        need(g.screen() == Game.Screen.INTRO, "следующая смена");
        for (int i = 0; i < 9000 && g.screen() != Game.Screen.OVER; i++) g.frame(st, 300, 100, 0.03F);
        wait(g, st, 0, 0, 1);
        need(h.scores.size() == 1, "рекорд записан один раз: " + h.scores);
        tap(g, st, 170, 230);
        wait(g, st, 0, 0, 1);
        need(g.screen() == Game.Screen.INTRO, "ещё раз");
        g.pause();
        tap(g, st, 240, 222);
        wait(g, st, 0, 0, 1.5F);
        tap(g, st, 354, 277);
        need(g.finished(), "выход");
        System.out.println("кнопки: все нажимаются мышкой");
    }

    static void bot(Game g, Random r, float err) {
        Rules q = g.rules();
        for (int s = 0; s < 3; s++)
            if (q.waiting(s)) {
                int w = q.at(s).want[s];
                if (r.nextFloat() < err) w = r.nextInt(3);
                g.key(s * 3 + q.keyOf(s, w));
                return;
            }
    }

    // ------------------------------------------------------------------ как попало
    static void fuzz() throws Exception {
        long frames = 0;
        int over = 0, best = 0;
        for (int seed = 0; seed < 60; seed++) {
            FakeHost h = new FakeHost(new File(res + "/lang"), seed % 2 == 0);
            Game g = game(h, seed);
            Blank st = new Blank();
            Random r = new Random(seed);
            Game.Screen was = null;
            for (int i = 0; i < 30000; i++) {
                float dt = r.nextInt(200) == 0 ? 0.9F : 0.005F + r.nextFloat() * 0.05F;
                double mx = r.nextInt(30) == 0 ? -999 : r.nextInt(480), my = r.nextInt(320);
                g.frame(st, mx, my, dt);
                frames++;
                switch (r.nextInt(26)) {
                    case 0, 1, 2 -> g.click(r.nextInt(480), r.nextInt(320));
                    case 3 -> g.key(r.nextInt(9));
                    case 4 -> g.step(r.nextInt(3) - 1);
                    case 5 -> {
                        if (r.nextInt(12) == 0) g.enter();
                    }
                    case 6 -> {
                        if (r.nextInt(40) == 0) g.escape();
                    }
                    case 7 -> {
                        if (r.nextInt(60) == 0) g.pause();
                    }
                    default -> {
                        if (g.screen() == Game.Screen.RUN) bot(g, r, 0.05F);
                    }
                }
                Rules q = g.rules();
                int on = 0;
                for (Rules.Cake c : q.line) if (c.slot < 3) on++;
                if (on > q.shift.line() || q.hearts < 0 || q.hearts > 3 || q.delivered > q.shift.quota()) throw new IllegalStateException("правила сломаны: " + on + " " + q.hearts + " " + q.delivered);
                Set<Integer> slots = new java.util.HashSet<>();
                for (Rules.Cake c : q.line) if (!slots.add(c.slot)) throw new IllegalStateException("два торта на одном месте");
                if (g.screen() == Game.Screen.OVER && was != Game.Screen.OVER) over++;
                was = g.screen();
            }
            best = Math.max(best, h.scores.isEmpty() ? 0 : h.scores.get(0).coins());
        }
        System.out.println("как попало: кадров " + frames + ", концов игры " + over + ", лучший счёт " + best + " — без падений");
    }

    // ------------------------------------------------------------------ сложность: игроки разной скорости
    static void balance() {
        for (float[] p : new float[][] {{1.9F, 0.06F}, {1.3F, 0.04F}, {0.9F, 0.025F}, {0.6F, 0.012F}, {0.42F, 0.006F}}) {
            int[] far = new int[26];
            long coins = 0;
            double sec = 0;
            int runs = 300, max = 0;
            for (int seed = 0; seed < runs; seed++) {
                Random r = new Random(seed * 77L + 5);
                int sh = 0, hearts = 3, c = 0, combo = 0, no = 1;
                Rules q;
                do {
                    sh++;
                    q = new Rules(Rules.Shift.of(sh), hearts, c, combo, no, r, new Rules.Events() {});
                    float think = 0;
                    for (int i = 0; i < 40000 && q.state == Rules.State.RUN; i++) {
                        q.update(1 / 60F);
                        sec += 1 / 60F;
                        think += 1 / 60F;
                        float need = p[0] * (0.7F + 0.6F * r.nextFloat()) * (q.shift.shuffle() ? 1.25F : 1);
                        if (think < need) continue;
                        for (int s = 0; s < 3; s++)
                            if (q.waiting(s)) {
                                int w = q.at(s).want[s];
                                float err = p[1] * (q.shift.memory() && s > 0 ? 2.5F : 1);
                                if (r.nextFloat() < err) w = (w + 1) % q.shift.options();
                                q.press(s, q.keyOf(s, w));
                                think = 0;
                                break;
                            }
                    }
                    if (q.state == Rules.State.RUN) throw new IllegalStateException("смена " + sh + " зависла");
                    c = q.coins + (q.state == Rules.State.WON ? Math.min(60, (int) q.time) + (q.mistakes == 0 ? 25 : 0) : 0);
                    hearts = Math.min(3, q.hearts + 1);
                    combo = q.combo;
                    no = q.nextOrder();
                } while (q.state == Rules.State.WON && sh < 25);
                far[Math.min(25, sh)]++;
                coins += c;
                max = Math.max(max, c);
            }
            StringBuilder b = new StringBuilder();
            for (int i = 1; i < far.length; i++) if (far[i] > 0) b.append(i).append(':').append(far[i] * 100 / runs).append("% ");
            System.out.printf("решает за %.2f с, ошибок %.1f%%: кончил на смене %s| монет в среднем %d, максимум %d, забег %.1f мин%n", p[0], p[1] * 100, b, coins / runs, max, sec / runs / 60);
        }
    }

    // ------------------------------------------------------------------ цена кадра для процессора
    static void speed() throws Exception {
        FakeHost h = new FakeHost(new File(res + "/lang"), true);
        Game g = game(h, 3);
        Blank st = new Blank();
        g.jump(7);
        Random r = new Random(1);
        for (int i = 0; i < 20000; i++) {
            g.frame(st, 300, 200, 1 / 60F);
            if (g.screen() == Game.Screen.RUN && i % 20 == 0) bot(g, r, 0);
            if (g.screen() == Game.Screen.SUMMARY) g.jump(7);
        }
        long c0 = st.calls, t0 = System.nanoTime();
        int n = 20000, parts = 0;
        com.sun.management.ThreadMXBean b = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long m0 = b.getThreadAllocatedBytes(Thread.currentThread().threadId());
        for (int i = 0; i < n; i++) {
            g.frame(st, 300, 200, 1 / 60F);
            parts = Math.max(parts, st.parts);
            if (g.screen() == Game.Screen.RUN && i % 20 == 0) bot(g, r, 0);
            if (g.screen() == Game.Screen.SUMMARY) g.jump(7);
        }
        System.out.printf("кадр игры на процессоре: %.3f мс, вызовов рисования %d (деталей до %d), мусора %d байт%n", (System.nanoTime() - t0) / 1e6 / n, (st.calls - c0) / n, parts,
                (b.getThreadAllocatedBytes(Thread.currentThread().threadId()) - m0) / n);
    }
}
