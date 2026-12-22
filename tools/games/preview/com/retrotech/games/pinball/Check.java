package com.retrotech.games.pinball;

import com.retrotech.games.engine.*;
import java.io.File;
import java.io.FileInputStream;
import java.util.*;

/** Проверки «Мурбола»: тексты, кнопки, физика (шарик не вылетает и не застревает), случайные нажатия, скорость. usage: run.sh pinball.Check [что] */
public final class Check {
    static Model md;

    static Game make(Host h, long seed) {
        return new Game(md, h, seed);
    }

    static void play(Shell sh, Blank st, FakeHost h) {
        Game g = (Game) sh;
        Trial.tap(g, st, 240, 248);
        Trial.idle(g, st, 0, 0, 0.5F);
        for (int i = 0; i < 3; i++) {
            Trial.tap(g, st, 90 + i * 138, 110);
            Trial.tap(g, st, 90 + i * 138, 185);
            Trial.idle(g, st, 0, 0, 0.2F);
        }
        h.numbers.put("best.2.2", 123456789);
        Trial.idle(g, st, 0, 0, 0.2F);
        for (int m = 0; m < 3; m++) {
            g.jump(m, m);
            Trial.idle(g, st, 0, 0, 4);
            g.keyDown(Keys.UP);
            Trial.idle(g, st, 0, 0, 0.1F);
            // каждое событие с большими числами — на табло и в надписи
            Rules r = g.rules();
            for (String k : new String[] {"party", "party.end", "tilt.near", "tilt", "time", "extra", "multi", "hungry", "moon", "lanes", "jackpot", "super", "yum", "combo", "loop"}) {
                g.shout(k, switch (k) {
                    case "jackpot", "super", "yum", "loop" -> 1_800_000;
                    case "combo", "lanes" -> 9;
                    case "time" -> 30;
                    case "moon", "party", "party.end", "tilt.near", "tilt", "extra", "multi", "hungry" -> 0;
                    default -> 0;
                });
                Trial.idle(g, st, 0, 0, 0.2F);
            }
            for (int j = 0; j < Rules.JOBS; j++) {
                r.job = j;
                Trial.idle(g, st, 0, 0, 0.1F);
                g.job(j, (j + 1) % Rules.JOBS);
                Trial.idle(g, st, 0, 0, 0.1F);
            }
            r.job = 0;
            Arrays.fill(r.t.fish, false);
            Trial.idle(g, st, 0, 0, 0.2F);
            r.party = 10;
            Trial.idle(g, st, 0, 0, 0.2F);
            r.party = 0;
            g.ballOver(true, 0);
            Trial.idle(g, st, 0, 0, 0.2F);
            g.ballOver(false, 990_000);
            Trial.idle(g, st, 0, 0, 0.2F);
            r.score = m == 0 ? 0 : 123_456_789;
            r.save = 5;
            Trial.idle(g, st, 0, 0, 2);
            Auto a = new Auto(m, 0.5F);
            for (int i = 0; i < 60 * 900 && g.screen() == Shell.Screen.RUN; i++) {
                a.step(g.rules().t, 1 / 60F);
                g.frame(st, 0, 0, 1 / 60F);
            }
            Trial.idle(g, st, 0, 0, 1);
        }
        // дно очков: ни одного попадания
        g.jump(2, 0);
        for (int i = 0; i < 60 * 60 && g.screen() == Shell.Screen.RUN; i++) {
            g.rules().score = 0;
            if (g.rules().t.waiting() != null) g.rules().launch(0.5F);
            g.rules().save = 0;
            g.frame(st, 0, 0, 1 / 60F);
        }
        Trial.idle(g, st, 0, 0, 1);
    }

    /** Тысяча партий автоматом на всех столах и во всех режимах. */
    static void physics() {
        long balls = 0;
        int escapes = 0, jams = 0, endless = 0;
        double time = 0;
        for (int s = 0; s < 900; s++) {
            int[] n = {0};
            Rules r = new Rules(Rules.Mode.values()[s % 3], s / 3 % 3, s, new Rules.Show() {});
            Auto a = new Auto(s, 0.4F + 0.6F * (s % 7) / 6F);
            float t = 0, dt = 1 / (30F + s % 5 * 30);
            while (!r.over && t < 3000) {
                a.step(r.t, dt);
                r.step(dt);
                t += dt;
                if (r.t.balls.size() + r.t.queue > 3) throw new IllegalStateException("шариков больше трёх, seed " + s);
                for (Table.Ball b : r.t.balls) if (!Float.isFinite(b.x + b.z + b.y + b.vx + b.vz)) throw new IllegalStateException("шарик сломался, seed " + s);
            }
            if (!r.over) endless++;
            time += t;
            balls += r.ballNo;
            escapes += r.t.escapes;
            jams += r.t.jams;
        }
        System.out.printf("физика: партий 900, шариков %d, часов игры %.1f, вылетов %d, подтолкнули застрявший %d, не кончились %d%n", balls, time / 3600, escapes, jams, endless);
        Trial.need(escapes == 0 && endless == 0, "физика");
    }

    static void fuzz(String res, int sec) throws Exception {
        long end = System.nanoTime() + sec * 1_000_000_000L, frames = 0;
        int seed = 0;
        int[] codes = {Keys.SPACE, Keys.LEFT, Keys.RIGHT, Keys.LEFT, Keys.RIGHT, Keys.SPACE, Keys.ENTER, 'P', 'M', Keys.UP, Keys.DOWN, Keys.TAB, 'A', 'D', 'Z', 'Q', 'E'};
        while (System.nanoTime() < end) {
            Random q = new Random(++seed);
            FakeHost h = new FakeHost(new File(res + "/lang"), "pinball", q.nextBoolean());
            Game g = make(h, seed);
            Blank st = new Blank();
            for (int i = 0; i < 9000; i++) {
                float dt = q.nextInt(50) == 0 ? 0.6F : 0.004F + q.nextFloat() * 0.04F;
                double x = q.nextInt(480), y = q.nextInt(320);
                g.frame(st, x, y, dt);
                frames++;
                if (q.nextInt(20) == 0) g.click(x, y);
                if (q.nextInt(5) == 0) {
                    int c = codes[q.nextInt(codes.length)];
                    g.keyDown(c);
                    if (q.nextInt(4) > 0) g.keyUp(c);
                }
                if (q.nextInt(700) == 0) g.escape();
                if (q.nextInt(2500) == 0) g.idle();
                if (g.finished()) g = make(h, seed * 31L + i);
            }
            g.leave();
        }
        System.out.println("случайная игра: кадров " + frames + ", падений нет");
    }

    public static void main(String[] a) throws Exception {
        String res = a[0], w = a.length > 1 ? a[1] : "";
        md = Model.read(new FileInputStream(res + "/pinball/pinball.bin"));
        if (w.isEmpty() || w.equals("texts")) Trial.texts(res, "pinball", Check::make, Check::play);
        if (w.isEmpty() || w.equals("physics")) physics();
        if (w.isEmpty() || w.equals("fuzz")) fuzz(res, a.length > 2 ? Integer.parseInt(a[2]) : 25);
        if (w.isEmpty() || w.equals("speed")) {
            FakeHost h = new FakeHost(new File(res + "/lang"), "pinball", true);
            Game g = make(h, 1);
            g.jump(1, 0);
            Trial.speed("pinball", g, new Blank(), () -> {
                if (g.screen() == Shell.Screen.OVER) g.jump(1, 0);
                g.keyDown(Keys.LEFT);
                g.keyUp(Keys.LEFT);
                if (g.rules().t.waiting() != null) g.rules().launch(0.7F);
            });
        }
    }
}
