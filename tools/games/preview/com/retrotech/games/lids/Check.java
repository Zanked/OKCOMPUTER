package com.retrotech.games.lids;

import static com.retrotech.games.engine.Trial.*;

import com.retrotech.games.engine.*;
import java.io.File;
import java.io.FileInputStream;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/** Проверки «Под крышкой» без картинок: тексты, кнопки, случайная игра, сложность, цена кадра. usage: run.sh lids.Check */
public final class Check {
    static String res;
    static Model md;

    /** Бот: err — как часто открывает наугад, а не пару. */
    static void bot(Game g, Blank st, Random r, float err) {
        Rules q = g.rules();
        if (q.state != Rules.State.RUN || q.second != null) return;
        if (q.thief == Rules.Thief.GIGGLE && r.nextInt(30) == 0) g.keyDown('X');
        Rules.Lid best = null;
        for (int i = 0; i < 60 && best == null; i++) {
            Rules.Lid l = q.lids.get(r.nextInt(q.lids.size()));
            if (l.open || l.done) continue;
            if (q.first == null || r.nextFloat() < err || l.dish == q.first.dish) best = l;
        }
        if (best == null) return;
        g.cam().project(g.view().x(best.slot), 0.3F, g.view().z(best.slot));
        float x = g.cam().sx, y = g.cam().sy;
        g.frame(st, x, y, 0.01F);
        g.click(x, y);
    }

    static void run(Game g, Blank st, Random r, float err, Shell.Screen end) {
        for (int i = 0; i < 60000 && g.screen() != end && g.screen() != Shell.Screen.OVER; i++) {
            g.frame(st, 300, 200, 0.03F);
            if (g.screen() == Shell.Screen.RUN && i % 12 == 0) bot(g, st, r, err);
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
        md = Model.read(new FileInputStream(res + "/lids/lids.bin"));
        texts(res, "lids", (h, s) -> new Game(md, h, s), (sh, st, h) -> {
            Game g = (Game) sh;
            for (int no = 1; no <= 15; no++) {
                Random r = new Random(no);
                g.jump(no);
                run(g, st, r, 0.5F, Shell.Screen.SUMMARY);
                idle(g, st, 300, 200, 2.7F);
            }
            for (int k = 0; k < 8; k++) {                      // стоим и ждём: реплики, подсказки, закрытие
                g.jump(1 + k);
                idle(g, st, 240, 120, 3);
                tap(g, st, 240, 110);
                if (k == 0) h.flag("sound", true, false);
                run(g, st, new Random(k), 1, Shell.Screen.OVER);
                idle(g, st, 300, 200, 2);
            }
            for (int k = 0; k < 6; k++) {
                g.jump(2);
                g.rules().coins = k * 20;
                idle(g, st, 0, 0, 140);
            }
        });
        buttons(res, "lids", (h, s) -> new Game(md, h, s));
        run();
        fuzz();
        balance();
        FakeHost h = new FakeHost(new File(res + "/lang"), "lids", true);
        Game g = new Game(md, h, 3);
        Blank st = new Blank();
        Random r = new Random(1);
        g.jump(7);
        speed("lids", g, st, () -> {
            if (g.screen() == Shell.Screen.RUN) bot(g, st, r, 0.6F);
            if (g.screen() == Shell.Screen.SUMMARY || g.screen() == Shell.Screen.OVER) g.jump(7);
        });
    }

    /** Целый забег: стол, итоги, следующий стол, конец, рекорд, ещё раз; управление стрелками. */
    static void run() throws Exception {
        FakeHost h = new FakeHost(new File(res + "/lang"), "lids", true);
        Game g = new Game(md, h, 21);
        Blank st = new Blank();
        g.jump(1);
        Random r = new Random(2);
        run(g, st, r, 0.2F, Shell.Screen.SUMMARY);
        need(g.screen() == Shell.Screen.SUMMARY, "итоги стола");
        idle(g, st, 0, 0, 2);
        tap(g, st, 240, 241);
        idle(g, st, 0, 0, 1);
        need(g.screen() == Shell.Screen.INTRO && g.rules().table.no() == 2, "следующий стол");
        idle(g, st, 0, 0, 6);
        g.keyDown(Keys.LEFT);
        g.keyDown(Keys.SPACE);
        need(g.rules().first != null, "открыть с клавиатуры");
        g.keyDown(Keys.RIGHT);
        g.keyDown(Keys.UP);
        g.keyDown(Keys.ENTER);
        need(g.rules().moves == 1, "второй ход с клавиатуры");
        for (int i = 0; i < 9000 && g.screen() != Shell.Screen.OVER; i++) g.frame(st, 300, 100, 0.03F);
        idle(g, st, 0, 0, 1);
        need(h.scores.size() == 1 && h.scores.get(0).shift() == 2, "рекорд записан один раз: " + h.scores);
        tap(g, st, 170, 230);
        idle(g, st, 0, 0, 1);
        need(g.screen() == Shell.Screen.INTRO && g.rules().table.no() == 1, "ещё раз");
        System.out.println("lids: забег целиком проходит");
    }

    static void fuzz() throws Exception {
        long frames = 0;
        int over = 0, best = 0, pairs = 0;
        for (int seed = 0; seed < 40; seed++) {
            FakeHost h = new FakeHost(new File(res + "/lang"), "lids", seed % 2 == 0);
            Game g = new Game(md, h, seed);
            Blank st = new Blank();
            Random r = new Random(seed);
            Shell.Screen was = null;
            for (int i = 0; i < 25000; i++) {
                float dt = r.nextInt(200) == 0 ? 0.9F : 0.005F + r.nextFloat() * 0.05F;
                g.frame(st, r.nextInt(30) == 0 ? -999 : r.nextInt(480), r.nextInt(320), dt);
                frames++;
                switch (r.nextInt(24)) {
                    case 0, 1, 2 -> g.click(r.nextInt(480), r.nextInt(320));
                    case 3 -> g.keyDown(new int[] {Keys.LEFT, Keys.RIGHT, Keys.UP, Keys.DOWN, Keys.SPACE, Keys.ENTER, 'X', 'M', '1'}[r.nextInt(9)]);
                    case 4 -> {
                        if (r.nextInt(400) == 0) g.escape();
                    }
                    case 5 -> {
                        if (r.nextInt(700) == 0) g.pause();
                    }
                    default -> {
                        if (g.screen() == Shell.Screen.RUN && !g.paused() && r.nextInt(6) == 0) bot(g, st, r, 0.35F);
                    }
                }
                Rules q = g.rules();
                Set<Integer> slots = new HashSet<>();
                int open = 0, done = 0;
                for (Rules.Lid l : q.lids) {
                    if (!slots.add(l.slot)) throw new IllegalStateException("две крышки на одном месте");
                    if (l.open && !l.done) open++;
                    if (l.done) done++;
                }
                if (open > 2 || done != q.found * 2 || q.found > q.table.pairs()) throw new IllegalStateException("правила сломаны: " + open + " " + done + " " + q.found);
                if (g.screen() == Shell.Screen.OVER && was != Shell.Screen.OVER) over++;
                was = g.screen();
                pairs = Math.max(pairs, q.table.no());
            }
            best = Math.max(best, h.scores.isEmpty() ? 0 : h.scores.get(0).coins());
        }
        System.out.println("lids, как попало: кадров " + frames + ", концов игры " + over + ", дальний стол " + pairs + ", лучший счёт " + best + " — без падений");
    }

    /** Игроки с разной памятью: сколько мест помнят и сколько секунд думают. */
    static void balance() {
        for (float[] p : new float[][] {{3, 1.5F}, {5, 1.2F}, {8, 0.95F}, {12, 0.75F}, {18, 0.55F}}) {
            int runs = 200, max = 0;
            int[] far = new int[41];
            long coins = 0;
            double sec = 0;
            for (int seed = 0; seed < runs; seed++) {
                Random r = new Random(seed * 77L + 5);
                int no = 0, c = 0, streak = 0;
                Rules q;
                do {
                    q = new Rules(Rules.Table.of(++no), c, streak, r, new Rules.Events() {});
                    java.util.ArrayDeque<Rules.Lid> mind = new java.util.ArrayDeque<>();
                    for (int i = 0; i < Math.min(p[0], q.lids.size()); i++) mind.add(q.lids.get(r.nextInt(q.lids.size())));    // кое-что запомнил в начале
                    float think = 0;
                    while (q.state == Rules.State.LOOK || q.state == Rules.State.RUN) {
                        q.update(1 / 60F);
                        sec += 1 / 60F;
                        think += 1 / 60F;
                        if (q.state != Rules.State.RUN || q.second != null || q.reveal > 0) continue;
                        if (think < p[1] * (0.7F + 0.6F * r.nextFloat()) * (q.table.dark() ? 1.25F : 1)) continue;
                        think = 0;
                        if (q.thief == Rules.Thief.GIGGLE && r.nextInt(3) == 0) {
                            q.shoo();
                            continue;
                        }
                        Rules.Lid go = null;
                        if (q.first != null) for (Rules.Lid l : mind) if (l != q.first && l.dish == q.first.dish && !l.done && q.can(l.slot)) go = l;
                        if (q.first == null) for (Rules.Lid x : mind) for (Rules.Lid y : mind) if (x != y && x.dish == y.dish && !x.done && !y.done && q.can(x.slot)) go = x;
                        for (int k = 0; k < 80 && go == null; k++) {
                            Rules.Lid l = q.lids.get(r.nextInt(q.lids.size()));
                            if (q.can(l.slot) && (k > 50 || !mind.contains(l))) go = l;
                        }
                        if (go == null) continue;
                        q.press(go.slot);
                        mind.remove(go);
                        mind.add(go);
                        while (mind.size() > p[0]) mind.poll();
                    }
                    c = q.coins + (q.state == Rules.State.WON ? q.bonusTime() + q.bonusClean() : 0);
                    streak = q.streak;
                } while (q.state == Rules.State.WON && no < 40);
                far[no]++;
                coins += c;
                max = Math.max(max, c);
                if (c > no * (9 * 30 + 60 + 60 + 25 + 200)) throw new IllegalStateException("счёт больше, чем примет сервер");
            }
            System.out.printf("lids, помнит %.0f мест, думает %.2f с: столов %s| монет в среднем %d, максимум %d, забег %.1f мин%n", p[0], p[1], spread(far, runs), coins / runs, max, sec / runs / 60);
        }
    }
}
