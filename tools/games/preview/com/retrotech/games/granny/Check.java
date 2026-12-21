package com.retrotech.games.granny;

import static com.retrotech.games.engine.Trial.*;

import com.retrotech.games.engine.*;
import java.io.File;
import java.io.FileInputStream;
import java.util.Random;

/** Проверки «Бабушкиного торта» без картинок: тексты, кнопки, случайная игра, сложность, цена кадра. usage: run.sh granny.Check */
public final class Check {
    static String res;
    static Model md;

    /** Бот: smart — думает по ответам, иначе наугад. */
    static void bot(Game g, Random r, boolean smart) {
        Rules q = g.rules();
        if (q.state != Rules.State.BUILD) return;
        if (q.full()) g.keyDown(Keys.SPACE);
        else {
            if (q.count == 0) plan = smart ? Game.guess(q, r) : r.ints(q.level.layers(), 0, q.level.flavors()).toArray();
            g.keyDown('1' + plan[Math.min(q.count, plan.length - 1)]);
        }
    }

    static int[] plan = {0, 0, 0, 0, 0};

    static void run(Game g, Blank st, Random r, boolean smart, Shell.Screen end) {
        for (int i = 0; i < 60000 && g.screen() != end && g.screen() != Shell.Screen.OVER; i++) {
            g.frame(st, 300, 200, 0.03F);
            if (g.screen() == Shell.Screen.RUN && i % 8 == 0) bot(g, r, smart);
            if (g.screen() == Shell.Screen.RUN && i % 61 == 0 && r.nextInt(3) == 0) g.click(new int[] {290, 390, 470, 20, 340, 365, 380}[r.nextInt(7)], new int[] {130, 190, 170, 80, 105, 105, 233}[r.nextInt(7)]);
            if (i % 700 == 699) {
                g.pause();
                for (int k = 0; k < 4; k++) {
                    g.frame(st, 0, 0, 0.03F);
                    if (k == 1) g.music();
                }
                g.escape();
            }
        }
    }

    public static void main(String[] a) throws Exception {
        res = a[0];
        md = Model.read(new FileInputStream(res + "/granny/granny.bin"));
        texts(res, "granny", (h, s) -> new Game(md, h, s), (sh, st, h) -> {
            Game g = (Game) sh;
            for (int no = 1; no <= 24; no++) {
                g.jump(no <= 12 ? no : 1 + no % 9);
                g.rules().coins = no % 3 * 60;
                run(g, st, new Random(no), no % 3 != 0, Shell.Screen.SUMMARY);
                if (no % 4 == 1) g.rules().hearts = 2;
                idle(g, st, 300, 200, 2.7F);
            }
            for (int k = 0; k < 6; k++) {                      // мимо, пока не кончатся сердечки
                g.jump(4);
                if (k == 0) h.flag("sound", true, false);
                idle(g, st, 240, 120, 30);
                g.click(385, 233);
                tap(g, st, 302, 150);
                tap(g, st, 390, 190);
                g.keyDown(Keys.SPACE);
                g.rules().coins = k * 30;
                g.rules().hearts = 1;
                run(g, st, new Random(k), false, Shell.Screen.OVER);
                idle(g, st, 300, 200, 2);
            }
        });
        int want = 0;
        for (int[] q : new int[][] {{302, 150}, {390, 190}, {460, 170}, {20, 85}, {329, 104}, {345, 107}, {359, 109}, {453, 70}, {245, 65}}) {
            Game g = new Game(md, new FakeHost(new File(res + "/lang"), "granny", true), 5);
            g.jump(1);
            idle(g, new Blank(), 0, 0, 4);
            int t = g.view().thing(g.cam(), q[0], q[1]);
            need(t == want++, "потрогать " + q[0] + "," + q[1] + " -> " + t);
            tap(g, new Blank(), q[0], q[1]);
        }
        buttons(res, "granny", (h, s) -> new Game(md, h, s));
        run();
        answers();
        fuzz();
        balance();
        FakeHost h = new FakeHost(new File(res + "/lang"), "granny", true);
        Game g = new Game(md, h, 3);
        Random r = new Random(1);
        g.jump(8);
        speed("granny", g, new Blank(), () -> {
            if (g.screen() == Shell.Screen.RUN) bot(g, r, false);
            if (g.screen() == Shell.Screen.SUMMARY || g.screen() == Shell.Screen.OVER) g.jump(8);
        });
    }

    /** Ответ бабушки — по всем правилам: сверяем с простым подсчётом. */
    static void answers() {
        Random r = new Random(8);
        for (int i = 0; i < 200000; i++) {
            int n = 3 + r.nextInt(3);
            int[] s = r.ints(n, 0, 6).toArray(), c = r.ints(n, 0, 6).toArray();
            Rules.Guess g = Rules.compare(s, c);
            int right = 0, all = 0;
            for (int k = 0; k < n; k++) if (s[k] == c[k]) right++;
            for (int f = 0; f < 6; f++) {
                int x = 0, y = 0;
                for (int k = 0; k < n; k++) {
                    if (s[k] == f) x++;
                    if (c[k] == f) y++;
                }
                all += Math.min(x, y);
            }
            need(g.right() == right && g.near() == all - right, "ответ бабушки");
        }
        System.out.println("granny: ответы лапками верные (200000 сравнений)");
    }

    static void run() throws Exception {
        FakeHost h = new FakeHost(new File(res + "/lang"), "granny", true);
        Game g = new Game(md, h, 21);
        Blank st = new Blank();
        g.jump(1);
        idle(g, st, 0, 0, 4);
        for (int f : new int[] {0, 1, 2}) tap(g, st, Hud.keyX(f) + 18, Hud.PY + 36);
        need(g.rules().full(), "клавиши вкусов мышкой");
        idle(g, st, 0, 0, 0.7F);
        tap(g, st, Hud.UNDO_X + 9, Hud.UNDO_Y + 7);
        need(g.rules().count == 2, "убрать слой кнопкой");
        tap(g, st, 220, 180);
        need(g.rules().count == 1, "убрать слой щелчком по торту");
        g.keyDown(Keys.BACKSPACE);
        need(g.rules().count == 0, "убрать слой клавишей");
        g.rules().coins = 50;
        tap(g, st, Hud.PEEK_X + 10, Hud.PEEK_Y + 8);
        need(g.rules().peeked && g.rules().coins == 10, "подсмотреть");
        int[] s = g.rules().secret, w = s.clone();
        for (int i = 0; i < w.length; i++) w[i] = (s[i] + 1) % 4;
        for (int f : w) g.keyDown('1' + f);
        tap(g, st, Hud.GIVE_X + 40, Hud.PY + 40);
        need(g.rules().state == Rules.State.TASTE, "дать бабушке мышкой");
        idle(g, st, 0, 0, 5);
        need(g.rules().shelf.size() == 1 && g.rules().count == 0, "торт уехал на полку");
        g.cam().project(View.shelfX(0), View.shelfY(0) + 0.4F, -3.6F);
        tap(g, st, g.cam().sx, g.cam().sy);
        need(java.util.Arrays.equals(java.util.Arrays.copyOf(g.rules().cake, w.length), w) && g.rules().full(), "повторить торт с полки");
        while (g.rules().undo()) {}
        for (int f : s) g.keyDown('1' + f);
        g.keyDown(Keys.ENTER);
        for (int i = 0; i < 900 && g.screen() != Shell.Screen.SUMMARY; i++) g.frame(st, 0, 0, 0.03F);
        need(g.screen() == Shell.Screen.SUMMARY && g.rules().coins == 10 + 45 + 40, "угадан: монеты " + g.rules().coins);
        idle(g, st, 0, 0, 2);
        tap(g, st, 240, 241);
        idle(g, st, 0, 0, 1);
        need(g.screen() == Shell.Screen.INTRO && g.rules().level.no() == 2, "следующий торт");
        g.rules().hearts = 1;
        Random r = new Random(3);
        for (int i = 0; i < 30000 && g.screen() != Shell.Screen.OVER; i++) {
            g.frame(st, 300, 100, 0.03F);
            if (g.screen() == Shell.Screen.SUMMARY && i % 100 == 0) tap(g, st, 240, 241);
            if (g.screen() == Shell.Screen.RUN && i % 8 == 0) bot(g, r, false);
        }
        need(g.screen() == Shell.Screen.OVER && h.scores.size() == 1, "рекорд записан один раз: " + h.scores);
        idle(g, st, 0, 0, 1);
        tap(g, st, 170, 230);
        idle(g, st, 0, 0, 1);
        need(g.screen() == Shell.Screen.INTRO && g.rules().level.no() == 1 && g.rules().hearts == 3, "ещё раз");
        System.out.println("granny: забег целиком проходит");
    }

    static void fuzz() throws Exception {
        long frames = 0;
        int over = 0, best = 0, far = 0;
        for (int seed = 0; seed < 40; seed++) {
            FakeHost h = new FakeHost(new File(res + "/lang"), "granny", seed % 2 == 0);
            Game g = new Game(md, h, seed);
            Blank st = new Blank();
            Random r = new Random(seed);
            Shell.Screen was = null;
            for (int i = 0; i < 25000; i++) {
                g.frame(st, r.nextInt(30) == 0 ? -999 : r.nextInt(480), r.nextInt(320), r.nextInt(200) == 0 ? 0.9F : 0.005F + r.nextFloat() * 0.05F);
                frames++;
                switch (r.nextInt(24)) {
                    case 0, 1, 2 -> g.click(r.nextInt(480), r.nextInt(320));
                    case 3 -> g.keyDown(new int[] {'1', '2', '3', '4', '5', '6', Keys.PAD_0 + 3, Keys.SPACE, Keys.BACKSPACE, Keys.ENTER, 'M', 'Q'}[r.nextInt(12)]);
                    case 4 -> {
                        if (r.nextInt(400) == 0) g.escape();
                    }
                    case 5 -> {
                        if (r.nextInt(700) == 0) g.pause();
                    }
                    default -> {
                        if (g.screen() == Shell.Screen.RUN && !g.paused() && r.nextInt(8) == 0) bot(g, r, r.nextInt(3) > 0);
                    }
                }
                Rules q = g.rules();
                if (q.count < 0 || q.count > q.level.layers() || q.shelf.size() > q.level.tries() || q.hearts < 0 || q.hearts > 3 || q.coins < 0) throw new IllegalStateException("правила сломаны");
                if (g.screen() == Shell.Screen.OVER && was != Shell.Screen.OVER) over++;
                was = g.screen();
                far = Math.max(far, q.level.no());
            }
            best = Math.max(best, h.scores.isEmpty() ? 0 : h.scores.get(0).coins());
        }
        System.out.println("granny, как попало: кадров " + frames + ", концов игры " + over + ", дальний торт " + far + ", лучший счёт " + best + " — без падений");
    }

    /** Игроки: miss — как часто забывают проверить прошлые ответы и берут торт почти наугад. */
    static void balance() {
        for (float miss : new float[] {0.75F, 0.5F, 0.3F, 0.12F, 0}) {
            int runs = 60, max = 0;
            int[] far = new int[41], tries = new int[7];
            long coins = 0;
            for (int seed = 0; seed < runs; seed++) {
                Random r = new Random(seed * 31L + 7);
                int no = 1, hearts = 3, c = 0, streak = 0;
                while (hearts > 0 && no < 40) {
                    Rules q = new Rules(Rules.Level.of(no), hearts, c, streak, r, new Rules.Events() {});
                    while (q.state == Rules.State.BUILD) {
                        int[] p;
                        if (r.nextFloat() < miss && !q.shelf.isEmpty()) {        // помнит только последний ответ
                            Rules one = new Rules(q.level, 3, 0, 0, r, new Rules.Events() {});
                            one.shelf.add(q.shelf.get(q.shelf.size() - 1));
                            p = Game.guess(one, r);
                        } else p = Game.guess(q, r);
                        for (int f : p) q.add(f);
                        q.give();
                        while (q.state == Rules.State.TASTE) q.update(0.25F);
                    }
                    hearts = q.hearts;
                    c = q.coins;
                    streak = q.streak;
                    if (q.state == Rules.State.SOLVED) {
                        if (q.stars() == 3) hearts = Math.min(3, hearts + 1);
                        tries[q.shelf.size()]++;
                        no++;
                    } else tries[0]++;
                }
                far[no]++;
                coins += c;
                max = Math.max(max, c);
                if (c > no * (5 * 15 + 5 * 10 + 20)) throw new IllegalStateException("счёт больше, чем примет сервер");
            }
            System.out.printf("granny, забывчивость %.0f%%: тортов %s| монет в среднем %d, максимум %d, попыток %s%n", miss * 100, com.retrotech.games.engine.Trial.spread(far, runs), coins / runs, max, java.util.Arrays.toString(tries));
        }
    }
}
