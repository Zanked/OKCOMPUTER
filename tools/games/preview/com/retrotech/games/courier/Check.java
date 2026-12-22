package com.retrotech.games.courier;

import com.retrotech.games.courier.Rules.Mode;
import com.retrotech.games.courier.Rules.World;
import com.retrotech.games.engine.*;
import java.io.File;
import java.io.FileInputStream;
import java.util.*;

/** Проверки «Котика-курьера»: тексты, кнопки, случайная игра, проходимость, скорость. usage: run.sh courier.Check */
public final class Check {
    static Model md;
    static final float DT = 1 / 60F;

    static Game make(Host h, long seed) {
        return new Game(md, h, seed);
    }

    static void frames(Game g, Blank st, float sec, Pilot p) {
        for (float t = 0; t < sec; t += 1 / 30F) {
            if (p != null && g.screen() == Shell.Screen.RUN) p.drive(g.rules(), 1 / 30F);
            g.frame(st, 0, 0, 1 / 30F);
        }
    }

    static boolean until(Game g, Blank st, Shell.Screen s, float max, Pilot p) {
        for (float t = 0; t < max && g.screen() != s; t += 1 / 30F) {
            if (p != null && g.screen() == Shell.Screen.RUN) p.drive(g.rules(), 1 / 30F);
            g.frame(st, 0, 0, 1 / 30F);
        }
        return g.screen() == s;
    }

    /** Показать всё, что игра умеет писать. */
    static void tour(Shell shell, Blank st, FakeHost h) {
        Game g = (Game) shell;
        Pilot p = new Pilot();
        Trial.tap(g, st, 240, 248);
        for (int o = 1; o <= 9; o++) {
            h.numbers.put("order", o);
            g.jump(Mode.ORDERS, World.CITY, o);
            g.title();
            g.go2(Shell.Screen.SELECT);
            frames(g, st, 0.4F, null);
        }
        for (int m = 0; m < 4; m++) {
            g.go2(Shell.Screen.SELECT);
            Trial.idle(g, st, 0, 0, 0.4F);
            Trial.tap(g, st, 100, 64 + m * 46);
            h.numbers.put("best." + new String[] {"orders", "endless", "chase", "fishing"}[m], 1234567);
            frames(g, st, 0.2F, null);
        }
        for (int f : new int[] {0, 999999}) {
            h.numbers.put("fish", f);
            g.go2(Shell.Screen.GARAGE);
            frames(g, st, 0.4F, null);
        }
        for (String u : new String[] {"magnet", "turbo", "twice"}) h.numbers.put("up." + u, 5);
        h.numbers.put("cats", 15);
        frames(g, st, 0.2F, null);
        for (Mode m : Mode.values()) for (World w : World.values()) {
            g.jump(m, w, m == Mode.ORDERS ? 1 + w.ordinal() : 1);
            until(g, st, Shell.Screen.RUN, 9, null);
            Rules r = g.rules();
            r.safe = 1e9F;
            for (Rules.Bonus b : Rules.Bonus.values()) g.bonus(b);
            for (Rules.Hit k : Rules.Hit.values()) for (int i = 0; i < 9; i++) g.crash(null, k);
            g.near();
            g.fell();
            for (int i = 0; i < 9; i++) {
                Rules.Client c = new Rules.Client();
                c.world = w;
                c.no = i + 1;
                c.d = r.way + 5;
                g.served(c, 400, 12);
                g.missed(c);
            }
            r.points = 9999999;
            frames(g, st, m == Mode.ENDLESS ? 60 : 24, p);
            if (m == Mode.CHASE) for (float k : new float[] {0.9F, 0.2F}) {
                r.gap = k;
                frames(g, st, 0.1F, p);
            }
            for (int i = 0; m == Mode.ORDERS && i < r.total; i++) {
                r.served = i;
                frames(g, st, 0.05F, null);
            }
        }
        for (Rules.End e : new Rules.End[] {Rules.End.HEARTS, Rules.End.TIME, Rules.End.CAUGHT, Rules.End.HUNGRY}) {
            g.jump(e == Rules.End.CAUGHT ? Mode.CHASE : Mode.ORDERS, World.NEON, 2);
            until(g, st, Shell.Screen.RUN, 9, null);
            g.rules().lose(e);
            until(g, st, Shell.Screen.OVER, 9, null);
            frames(g, st, 3, null);
        }
        for (int miss = 0; miss < 2; miss++) {
            g.jump(Mode.ORDERS, World.CITY, 1);
            until(g, st, Shell.Screen.RUN, 9, null);
            g.rules().safe = 1e9F;
            g.rules().missed = miss;
            g.rules().total += miss;
            until(g, st, Shell.Screen.SUMMARY, 200, p);
            frames(g, st, 4, null);
        }
        g.jump(Mode.FISHING, World.SEA, 1);
        until(g, st, Shell.Screen.OVER, 200, p);
        frames(g, st, 3, null);
        for (int place = 0; place < 2; place++) {
            h.scores.clear();
            for (int i = 0; place == 0 && i < 5; i++) h.scores.add(new Host.Score("Zanked", 9000000, 12000));
            g.jump(Mode.ENDLESS, World.SPACE, 1);
            until(g, st, Shell.Screen.OVER, 300, null);
            frames(g, st, 2, null);
        }
        g.title();
    }

    static void buttons(String res) throws Exception {
        FakeHost h = new FakeHost(new File(res + "/lang"), "courier", true);
        Game g = make(h, 9);
        Blank st = new Blank();
        Trial.idle(g, st, 0, 0, 1);
        Trial.tap(g, st, 240, 248);
        Trial.need(g.screen() == Shell.Screen.SELECT, "играть → выбор");
        Trial.idle(g, st, 0, 0, 0.5F);
        Trial.tap(g, st, 170, 288);
        Trial.need(g.screen() == Shell.Screen.GARAGE, "гараж");
        Trial.idle(g, st, 0, 0, 0.5F);
        Trial.tap(g, st, 190, 100);
        Trial.need(h.number("cat", 0) == 0, "кот без денег не покупается");
        h.numbers.put("fish", 1000);
        Trial.tap(g, st, 190, 100);
        Trial.need(h.number("cat", 0) == 1 && h.number("fish", 0) == 750, "купить Дымка");
        Trial.tap(g, st, 80, 100);
        Trial.need(h.number("cat", 0) == 0 && h.number("fish", 0) == 750, "вернуться к Персику бесплатно");
        for (int i = 0; i < 3; i++) Trial.tap(g, st, 420, 103 + i * 62);
        Trial.need(h.number("up.magnet", 0) == 1 && h.number("up.turbo", 0) == 1 && h.number("up.twice", 0) == 1 && h.number("fish", 0) == 510, "прокачка");
        Trial.tap(g, st, 400, 288);
        Trial.need(g.screen() == Shell.Screen.SELECT, "назад из гаража");
        Trial.idle(g, st, 0, 0, 0.5F);
        Trial.tap(g, st, 262, 288);
        Trial.need(g.screen() == Shell.Screen.TITLE, "назад из выбора");
        for (int m = 0; m < 4; m++) for (int w = 0; w < 4; w++) {
            Trial.tap(g, st, 240, 248);
            Trial.idle(g, st, 0, 0, 0.5F);
            Trial.tap(g, st, 100, 64 + m * 46);
            if (m > 0) Trial.tap(g, st, 270 + w % 2 * 124, 90 + w / 2 * 92);
            Trial.tap(g, st, 390, 288);
            Trial.idle(g, st, 0, 0, 5);
            Trial.need(g.screen() == Shell.Screen.RUN && g.rules().mode.ordinal() == m && (m == 0 || g.rules().world.ordinal() == w), "поехали: режим " + m + ", карта " + w);
            Trial.tap(g, st, 14, 38);
            Trial.need(g.paused(), "пауза");
            double way = g.rules().way;
            Trial.idle(g, st, 0, 0, 1);
            Trial.need(g.rules().way == way, "на паузе всё стоит");
            Trial.tap(g, st, 240, 117);
            Trial.need(!g.paused(), "дальше");
            int lane = g.rules().lane;
            g.keyDown(lane < 2 ? 'D' : 'A');
            Trial.need(g.rules().lane != lane || g.rules().falling, "клавиша дорожки");
            g.pause();
            Trial.tap(g, st, 240, 222);
            Trial.idle(g, st, 0, 0, 1.5F);
            Trial.need(g.screen() == Shell.Screen.TITLE, "в меню");
        }
        h.numbers.put("order", 5);
        Trial.tap(g, st, 240, 248);
        Trial.idle(g, st, 0, 0, 0.5F);
        Trial.tap(g, st, 100, 64);
        for (int i = 0; i < 4; i++) Trial.tap(g, st, 435, 109);
        Trial.tap(g, st, 390, 288);
        Trial.idle(g, st, 0, 0, 5);
        Trial.need(g.rules().level == 5, "начать с пятого заказа, а начался " + g.rules().level);
        g.pause();
        Trial.tap(g, st, 240, 196);
        Trial.idle(g, st, 0, 0, 5);
        Trial.need(!g.paused() && g.screen() == Shell.Screen.RUN && g.rules().level == 5, "заново");
        g.pause();
        Trial.tap(g, st, 240, 222);
        Trial.idle(g, st, 0, 0, 1.5F);
        Trial.tap(g, st, 354, 277);
        Trial.need(g.finished(), "выход");
        System.out.println("courier: все кнопки нажимаются мышкой, покупки и пауза работают");
    }

    /** Случайные клавиши, клики, паузы и рывки времени: ничего не падает, числа остаются в разумных пределах. */
    static void fuzz(String res, int frames) throws Exception {
        int[] keys = {'A', 'D', 'W', 'S', ' ', Keys.LEFT, Keys.RIGHT, Keys.UP, Keys.DOWN, Keys.ENTER, Keys.TAB, 'P', 'M', 'Q', '1'};
        Set<String> seen = new TreeSet<>();
        FakeHost h = null;
        Game g = null;
        Random r = new Random(77);
        Blank st = new Blank();
        double mx = 0, my = 0;
        for (int i = 0; i < frames; i++) {
            if (i % 40000 == 0 || g.finished()) {
                if (g != null) g.leave();
                h = new FakeHost(new File(res + "/lang"), "courier", r.nextBoolean());
                h.numbers.put("fish", r.nextInt(900));
                g = make(h, r.nextLong());
            }
            if (r.nextInt(12) == 0) {
                mx = r.nextInt(480);
                my = r.nextInt(320);
            }
            if (r.nextInt(9) == 0) g.keyDown(keys[r.nextInt(keys.length)]);
            if (r.nextInt(25) == 0) g.click(mx, my);
            if (r.nextInt(900) == 0) g.escape();
            if (r.nextInt(3000) == 0) g.jump(Mode.values()[r.nextInt(4)], World.values()[r.nextInt(4)], 1 + r.nextInt(14));
            g.frame(st, r.nextInt(50) == 0 ? -999 : mx, my, r.nextInt(400) == 0 ? 0.25F : 0.008F + r.nextFloat() * 0.03F);
            Rules q = g.rules();
            seen.add(g.screen().name());
            if (!Float.isFinite(q.x + q.y + q.speed) || Math.abs(q.x) > 2.3F || q.y < -14 || q.y > 6 || q.speed < -0.01F || q.speed > 45) throw new IllegalStateException("котик улетел: " + q.x + " " + q.y + " " + q.speed);
            if (q.things.size() > 90 || q.fish.size() > 260 || q.hearts < 0 || q.gap > 1.001F) throw new IllegalStateException("разрослось: " + q.things.size() + " " + q.fish.size() + " сердец " + q.hearts);
        }
        System.out.println("courier: " + frames + " случайных кадров без падений, экраны " + seen);
    }

    /** Обычный игрок: реагирует не сразу и иногда зевает. */
    static final class Human {
        final Pilot p = new Pilot();
        final Random r;
        final float miss;
        float blind;

        Human(Random r, float miss) {
            this.r = r;
            this.miss = miss;
        }

        void drive(Rules q, float dt) {
            blind -= dt;
            if (blind < -0.5F && r.nextFloat() < miss * dt) blind = 0.55F + r.nextFloat() * 0.7F;
            if (blind <= 0) p.drive(q, dt);
        }
    }

    static void balance() {
        Rules.Events none = (Rules.Events) java.lang.reflect.Proxy.newProxyInstance(Check.class.getClassLoader(), new Class<?>[] {Rules.Events.class}, (a, b, c) -> null);
        for (float miss : new float[] {0, 0.12F, 0.35F}) {
            StringBuilder b = new StringBuilder(miss == 0 ? "без ошибок: " : miss < 0.2F ? "опытный: " : "новичок: ");
            for (Mode m : Mode.values()) {
                int n = 60, fin = 0;
                double way = 0, sec = 0, fish = 0;
                for (int i = 0; i < n; i++) {
                    Rules q = new Rules(m, World.values()[i % 4], 1 + i / 4 % 6, Rules.Perks.NONE, new Random(i * 131L + 5), none);
                    Human h = new Human(new Random(i), miss);
                    float t = 0;
                    for (; t < 300 && !q.over(); t += DT) {
                        h.drive(q, DT);
                        q.update(DT);
                    }
                    if (q.state != Rules.State.LOST) fin++;
                    way += q.way;
                    sec += t;
                    fish += q.catches;
                }
                b.append(String.format("%s %.0f м %.0f с, рыбок %.0f, доехали %d%%;  ", m, way / n, sec / n, fish / n, fin * 100 / n));
            }
            System.out.println("courier " + b);
        }
    }

    public static void main(String[] a) throws Exception {
        md = Model.read(new FileInputStream(a[0] + "/courier/courier.bin"));
        Trial.texts(a[0], "courier", Check::make, Check::tour);
        buttons(a[0]);
        balance();
        fuzz(a[0], a.length > 1 ? Integer.parseInt(a[1]) : 1_000_000);
        FakeHost h = new FakeHost(new File(a[0] + "/lang"), "courier", true);
        for (World w : World.values()) {
            Game g = make(h, 4);
            g.jump(Mode.ENDLESS, w, 1);
            Blank st = new Blank();
            Trial.speed("courier " + w, g, st, () -> {
                g.rules().safe = 1e9F;
                if (g.rules().way > 480) g.jump(Mode.ENDLESS, w, 1);
            });
        }
    }
}
