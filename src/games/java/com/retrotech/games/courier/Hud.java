package com.retrotech.games.courier;

import static com.retrotech.games.engine.Motion.down;
import static com.retrotech.games.engine.Ui.*;

import com.retrotech.games.courier.Rules.Bonus;
import com.retrotech.games.courier.Rules.Mode;
import com.retrotech.games.courier.Rules.World;
import com.retrotech.games.engine.*;

/** Интерфейс заезда: метры и карта слева, заказ или погоня в середине, рыбки и сердечки справа, бонусы, подсказки. */
final class Hud {
    static final int[] WORLD = {0xFFB6F28A, 0xFF7CF2FF, 0xFFC4B2FF, 0xFF9CF2EE};
    private static final int GREEN = 0xFF7CE08C, AMBER = 0xFFFFC94A, RED = 0xFFFF6E6E, MULT = 0xFF8EE6A0;
    private final Ui ui;
    private final Host host;
    final Pops pops = new Pops();
    private float shown, fishPop, multPop, heartPop, timePop;
    private int hearts;

    Hud(Ui ui, Host host) {
        this.ui = ui;
        this.host = host;
    }

    /** Что за еда у этого заказчика: на каждой карте своя. */
    static int food(Rules.Client c) {
        return food(c.world, c.no);
    }

    private static int food(World w, int no) {
        return w.ordinal() * 2 + (no % 3 == 0 ? 1 : 0);
    }

    void reset(Rules r) {
        shown = r.catches;
        hearts = r.hearts;
        fishPop = multPop = heartPop = timePop = 0;
        pops.clear();
    }

    void fish() {
        fishPop = 1;
    }

    void mult() {
        multPop = 1;
    }

    void time() {
        timePop = 1;
    }

    void update(float dt, Rules r) {
        shown += (r.catches - shown) * Math.min(1, dt * 12);
        if (Math.abs(r.catches - shown) < 0.6F) shown = r.catches;
        fishPop = down(fishPop, dt * 5);
        multPop = down(multPop, dt * 2);
        heartPop = down(heartPop, dt * 1.3F);
        timePop = down(timePop, dt * 1.6F);
        if (r.hearts != hearts) {
            heartPop = 1;
            hearts = r.hearts;
        }
        pops.update(dt);
    }

    /** Число с пробелом между тысячами: 12 480. */
    static String big(int v) {
        return v < 1000 ? Integer.toString(v) : v / 1000 + " " + (1000 + v % 1000 + "").substring(1);
    }

    private void bar(float x, float y, float w, float k, int c) {
        k = Math.max(0, Math.min(1, k));
        ui.fill(x, y, w, 3, 0xFF5A4878);
        ui.fill(x, y, Math.round(w * k), 3, c);
        ui.fill(x, y, Math.round(w * k), 1, mix(c, WHITE, 0.45F));
    }

    /** Плашки; metres — сколько проехали за весь забег, record — лучший результат этого режима. */
    void plates(Rules r, int metres, int points, int record) {
        ui.plate(6, 6, 120, 22);
        ui.text(host.tr("hud.metres", big(metres)), 13, 13, WHITE, SHADE, true);
        String map = host.tr("map." + r.world.ordinal());
        int mw = width(map, true) + 12;
        ui.plate(26, 31, mw, 15);
        ui.text(map, 32, 35, WORLD[r.world.ordinal()], SHADE, true);
        middle(r, points, record);
        right(r);
        bonuses(r);
        if ((r.world == World.SPACE || r.world == World.SEA) && !r.over()) {
            ui.plate(6, Cam.H - 34, 92, 26);
            ui.fit(host.tr("hud.air"), 52, Cam.H - 29, 80, 0xFFCFEFFF, SHADE, true);
            bar(12, Cam.H - 16, 80, r.air, r.air < 0.3F ? RED : 0xFF6FD8F2);
        }
    }

    private void middle(Rules r, int points, int record) {
        int w = 212, x = (Cam.W - w) / 2, cx = Cam.W / 2;
        ui.plate(x, 6, w, 22);
        switch (r.mode) {
            case ORDERS -> {
                int no = r.served + r.missed + 1;
                boolean hurry = r.time < 6 && ui.time * 3 % 1 < 0.5F;
                String s = no > r.total ? host.tr("hud.done") : host.tr("hud.order", host.tr("food." + food(r.world, no)), clock(r.time));
                ui.fit(s, cx, 11, w - 12, hurry ? RED : timePop > 0 ? mix(WHITE, 0xFFB6FFC4, timePop) : WHITE, SHADE, true);
                bar(x + 8, 22, w - 16, r.time / Math.max(1, r.timeMax), r.time < 8 ? RED : r.time < 16 ? AMBER : GREEN);
                int n = r.total, px = cx - n * 7;
                ui.plate(px - 5, 30, n * 14 + 9, 13);
                for (int i = 0; i < n; i++) {
                    boolean past = i < r.served + r.missed;
                    int st = past ? r.result[i] : 0;
                    if (st == 1) ui.sprite(Art.BADGE, px + i * 14, 32);
                    else if (st == 2) ui.sprite(Art.CROSS, px + i * 14 + 2, 34);
                    else {
                        ui.fill(px + i * 14 + 2, 34, 5, 5, i == r.served + r.missed && ui.time * 2 % 1 < 0.6F ? AMBER : 0xFF8A78B4);
                        ui.fill(px + i * 14 + 3, 35, 3, 3, 0xFF4A3A70);
                    }
                }
            }
            case FISHING -> {
                boolean hurry = r.time < 10 && ui.time * 3 % 1 < 0.5F;
                ui.fit(host.tr("hud.rain", clock(r.time)), cx, 11, w - 12, hurry ? RED : WHITE, SHADE, true);
                bar(x + 8, 22, w - 16, r.time / Math.max(1, r.timeMax), r.time < 10 ? RED : 0xFF7CC8FF);
            }
            case CHASE -> {
                ui.sprite(Art.MODE[2], x + 5, 9);
                float k = r.gap;
                bar(x + 28, 16, w - 40, k, k < 0.3F ? RED : k < 0.6F ? AMBER : GREEN);
                float px = x + 28 + (w - 40) * k;
                ui.sprite(Art.FACE_CAT, Math.round(px) - 5, 9 - (k < 0.3F && ui.time * 5 % 1 < 0.5F ? 1 : 0));
                ui.fit(host.tr(k < 0.3F ? "hud.close" : "hud.chase"), cx + 8, 21, w - 60, k < 0.3F ? RED : 0xFFD8CCF0, SHADE, false);
            }
            default -> {
                boolean top = points > record;
                ui.fit(host.tr(top && record > 0 ? "hud.newbest" : "hud.points", big(points)), cx, 11, w - 12, top && record > 0 ? GOLD : WHITE, SHADE, true);
                bar(x + 8, 22, w - 16, record > 0 ? (float) points / record : 0, top ? GOLD : 0xFFB48CF0);
            }
        }
    }

    private void right(Rules r) {
        int w = 96, x = Cam.W - 6 - w;
        ui.plate(x, 6, w, 22);
        ui.sprite(Art.FISH, x + 7, 14 - Math.round(3 * (float) Math.sin(fishPop * Math.PI)));
        String c = big(Math.round(shown));
        ui.text(c, x + w - 7 - width(c, true), 13, mix(GOLD, WHITE, fishPop), SHADE, true);
        ui.plate(x, 31, w, 15);
        if (r.maxHearts > 0 && r.mode != Mode.CHASE && r.mode != Mode.FISHING) for (int i = 0; i < r.maxHearts; i++) {
            boolean on = i < r.hearts;
            int hx = x + 6 + i * 11;
            if (i == r.hearts && heartPop > 0.35F) {
                float k = (1 - heartPop) * 9;
                ui.sprite(Art.HEART_OFF, hx, 36);
                ui.sprite(Art.HEART_L, hx - k * 0.6F, 36 + k * k * 0.35F);
                ui.sprite(Art.HEART_R, hx + k * 0.6F, 36 + k * k * 0.35F);
            } else ui.sprite(on ? Art.HEART : Art.HEART_OFF, hx, on && r.hearts == 1 && ui.time * 2.2F % 1 < 0.25F ? 35 : 36);
        } else bar(x + 7, 37, 44, r.mult >= Rules.MAX_MULT ? 1 : r.combo / 25F, MULT);
        String m = "x" + r.mult();
        int col = r.twice > 0 ? ui.time * 4 % 1 < 0.5F ? GOLD : WHITE : r.mult > 1 ? MULT : 0xFFB0A4CC;
        ui.text(m, x + w - 7 - width(m, true), 35 - Math.round(2 * (float) Math.sin(multPop * Math.PI)), col, SHADE, true);
    }

    private void bonuses(Rules r) {
        int y = 52;
        if (r.turbo > 0) y = timer(y, Bonus.TURBO, r.turbo / r.perks.turbo());
        if (r.magnet > 0) y = timer(y, Bonus.MAGNET, r.magnet / r.perks.magnet());
        if (r.twice > 0) y = timer(y, Bonus.DOUBLE, r.twice / r.perks.twice());
        if (r.shield) timer(y, Bonus.SHIELD, 1);
    }

    private int timer(int y, Bonus b, float k) {
        Spr s = Art.BONUS[b.ordinal()];
        ui.plate(6, y, 58, 18);
        ui.sprite(s, 16 - s.w() / 2, y + 9 - s.h() / 2);
        bar(28, y + 8, 30, k, k < 0.25F && ui.time * 6 % 1 < 0.5F ? WHITE : b == Bonus.SHIELD ? 0xFF7CC8FF : b == Bonus.MAGNET ? 0xFFFF7A90 : b == Bonus.TURBO ? 0xFFFFA04A : GOLD);
        return y + 21;
    }

    /** Подсказка внизу экрана. */
    void hint(String s) {
        if (s == null) return;
        int w = Math.min(Cam.W - 220, width(s, true) + 20);
        w = Math.max(w, Math.min(Cam.W - 210, width(s, false) + 20));
        ui.plate((Cam.W - w) / 2F, Cam.H - 22, w, 16);
        ui.fit(s, Cam.W / 2F, Cam.H - 18, w - 12, 0xFFE9E0FF, 0, true);
    }

    /** Неоновый дождь: короткие косые штрихи поверх сцены. */
    void rain(float time) {
        for (int i = 0; i < 70; i++) {
            int h = i * 0x9E3779B1;
            float sp = 330 + (h >>> 24), y = (time * sp + (h >>> 8 & 1023)) % 350 - 20, x = Math.floorMod(h >>> 14, 520) - y * 0.22F;
            ui.fill(Math.round(x), Math.round(y), 1, 6 + (h & 3), 0x38AAD8FF);
            ui.fill(Math.round(x) - 1, Math.round(y) + 6, 1, 4, 0x38AAD8FF);
        }
    }
}
