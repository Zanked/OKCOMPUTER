package com.retrotech.games.lids;

import static com.retrotech.games.engine.Ui.*;

import com.retrotech.games.engine.*;

/** Надписи поверх стола: пары, ходы, часы, монеты, галочки у найденных сладостей, подсказка внизу, темнота. */
final class Hud {
    private final Ui ui;
    private final Host host;
    final Purse purse = new Purse();
    final Pops pops = new Pops();
    private float pairPop, movePop, comboPop, timePop, night, lx = 240, ly = 200;
    private int movesWas;
    private String hint = "";
    private float hintIn;

    Hud(Ui ui, Host host) {
        this.ui = ui;
        this.host = host;
    }

    void reset(int coins) {
        purse.reset(coins, 0);
        pops.clear();
        pairPop = movePop = comboPop = timePop = night = hintIn = 0;
        movesWas = 0;
    }

    void pair(boolean combo) {
        pairPop = 1;
        if (combo) comboPop = 1;
        purse.coin();
    }

    void extraTime() {
        timePop = 1;
    }

    /** dark — свет погас (0..1 нарастает само); x, y — куда светит лапа. */
    void update(float dt, Rules r, boolean dark, float x, float y) {
        purse.update(dt, r.coins);
        pops.update(dt);
        pairPop = Motion.down(pairPop, dt * 2.4F);
        movePop = Motion.down(movePop, dt * 4);
        comboPop = Motion.down(comboPop, dt * 2.5F);
        timePop = Motion.down(timePop, dt * 1.6F);
        if (r.moves != movesWas) {
            movesWas = r.moves;
            movePop = 1;
        }
        night = Motion.chase(night, dark ? 1 : 0, dark ? 5 : 3, dt);
        lx = Motion.chase(lx, x, 16, dt);
        ly = Motion.chase(ly, y, 16, dt);
        hintIn = Math.min(1, hintIn + dt * 5);
    }

    private static int bump(float k) {
        return Math.round(3 * Motion.sin(k * 3.1416F));
    }

    void plates(Rules r, boolean live) {
        String pairs = host.tr("hud.pairs", r.found, r.table.pairs());
        ui.plate(6, 6, 18 + width(pairs, true) + 8, 22);
        ui.sprite(Art.P_HEART, 12, 14 - bump(pairPop), 0xFFFF8FB4);
        ui.text(pairs, 24, 13, WHITE, SHADE, true);

        String move = host.tr("hud.move", r.moves);
        int w = Math.max(120, width(move, true) + 20);
        ui.plate(Cam.W / 2F - w / 2, 6, w, 22);
        ui.center(move, Cam.W / 2F, 13 - bump(movePop), mix(GOLD, WHITE, movePop), SHADE, true);

        boolean hurry = r.time < 10.5F && r.state == Rules.State.RUN, beat = hurry && r.time % 1 > 0.6F;
        String t = clock(r.time);
        int tw = width(t, true) + 30, tx = Cam.W - 6 - tw;
        ui.plate(tx, 6, tw, 22, beat ? 0xD08A2048 : timePop > 0 ? mix(0xBE22183C, 0xD02E7A50, timePop) : 0xBE22183C);
        ui.sprite(Art.CLOCK_L, tx + 7, 13);
        ui.text(t, tx + 20, 13 - bump(timePop), beat ? 0xFFFFB0BC : timePop > 0 ? 0xFFB6FFC4 : WHITE, SHADE, true);

        purse.draw(ui, 31, false);
        if (live && r.streak >= 2) {
            String s = host.tr("hud.combo", r.streak);
            int sw = width(s, true) + 10, sx = Cam.W - 6 - sw, up = Math.round(4 * Motion.sin(comboPop * 3.1416F));
            ui.plate(sx, 56 - up, sw, 13, r.streak >= 5 ? 0xE0E8455E : 0xD0E8902E);
            ui.text(s, sx + 5, 59 - up, WHITE, 0xFF7A3018, true);
        }
    }

    /** Галочки у тарелок, с которых крышки уже улетели. */
    void badges(Rules r, View v, Cam cam) {
        for (Rules.Lid l : r.lids) {
            float d = v.since(l);
            if (d < 0.55F) continue;
            cam.project(v.x(l.slot) + 0.43F, 0.05F, v.z(l.slot) + 0.38F);
            float k = Motion.back(Motion.part(d, 0.55F, 0.8F));
            ui.scaled(Art.BADGE, cam.sx, cam.sy, k, WHITE);
        }
    }

    void hint(String text) {
        if (text == null) {
            hintIn = 0;
            return;
        }
        if (!text.equals(hint)) {
            hint = text;
            hintIn = 0;
        }
        int w = width(text, true) + 16, y = Cam.H - 20 + Math.round((1 - Motion.ease(hintIn)) * 22);
        ui.plate(Math.round(Cam.W / 2F - w / 2F), y, w, 15, 0xCC22183C);
        ui.center(text, Cam.W / 2F, y + 4, 0xFFE9E0FF, 0, true);
    }

    /** Погас свет: всё темно, кроме пятна вокруг лапы и огоньков гирлянды. */
    void dark(View v, Cam cam, Rules r) {
        if (night < 0.01F) return;
        int c = alpha(0xFF0C0826, 0.90F * night), s = 192;
        float x = Math.round(lx - s / 2F), y = Math.round(ly - s / 2F), x0 = Math.max(0, x), x1 = Math.min(Cam.W, x + s), y0 = Math.max(0, y), y1 = Math.min(Cam.H, y + s);
        ui.fill(0, 0, Cam.W, y0, c);
        ui.fill(0, y1, Cam.W, Cam.H - y1, c);
        ui.fill(0, y0, x0, y1 - y0, c);
        ui.fill(x1, y0, Cam.W - x1, y1 - y0, c);
        ui.st.sprite(Art.SPOT, x, y, s, s, c);
        ui.scaled(Art.GLOW_R, lx, ly, 7, alpha(0xFFFFE2A0, 0.16F * night));
        v.lights(ui, cam, 0.85F * night);
        v.eyes(ui, cam, r, night);
    }

    float night() {
        return night;
    }
}
