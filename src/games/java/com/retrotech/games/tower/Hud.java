package com.retrotech.games.tower;

import static com.retrotech.games.engine.Motion.*;
import static com.retrotech.games.engine.Ui.*;

import com.retrotech.games.engine.*;
import com.retrotech.games.tower.Match.Mode;
import java.util.ArrayList;
import java.util.List;

/** Приборы: высота, кто дальше, равновесие, сердечки, часы, линия рекорда, соперники и надписи у башни. */
final class Hud {
    static final int LILAC = 0xFFCFC4EE, YELLOW = 0xFFFFD23F, PANEL = 0xE022183C;
    private static final float SHOUT = 1.25F;

    private static final class Shout {
        String big, small;
        int color, seat;
        float t;
    }

    private final Ui ui;
    private final Host host;
    private final List<Shout> shouts = new ArrayList<>();
    private final float[] shown = new float[Match.SEATS], jump = new float[Match.SEATS], beat = new float[Match.SEATS], needle = new float[Match.SEATS];

    Hud(Ui ui, Host host) {
        this.ui = ui;
        this.host = host;
    }

    void reset() {
        shouts.clear();
        java.util.Arrays.fill(shown, 0);
        java.util.Arrays.fill(jump, 0);
        java.util.Arrays.fill(beat, 0);
        java.util.Arrays.fill(needle, 0);
    }

    void update(float dt, Match g) {
        shouts.removeIf(s -> (s.t += dt) > SHOUT);
        for (int i = 0; i < Match.SEATS; i++) {
            Tower t = g.towers[i];
            if (t == null) continue;
            shown[i] = chase(shown[i], t.metres(), 9, dt);
            jump[i] = down(jump[i], dt * 3);
            beat[i] = down(beat[i], dt * 1.6F);
            needle[i] = chase(needle[i], Math.max(-1, Math.min(1, t.balance)), 9, dt);
        }
    }

    /** Надпись сбоку от верха башни: новая сменяет прежнюю. */
    void shout(int seat, String big, String small, int color) {
        shouts.removeIf(s -> s.seat == seat);
        Shout s = new Shout();
        s.big = big;
        s.small = small;
        s.color = color;
        s.seat = seat;
        shouts.add(s);
    }

    void bump(int seat) {
        jump[seat] = 1;
    }

    void heart(int seat) {
        beat[seat] = 1;
    }

    // ------------------------------------------------------------------ один игрок на весь экран
    void solo(Match g, int seat, float best) {
        Tower t = g.towers[seat];
        height(t, seat, 8, 8, 104);
        // справа сверху — кто дальше
        ui.plate(382, 8, 90, 40, PANEL);
        ui.fit(host.tr("hud.next"), 427, 13, 82, LILAC, SHADE, true);
        for (int i = 0; i < 3; i++) heads(t.next[i], 389 + i * 27, 26);
        if (g.mode == Mode.CLIMB) hearts(g, seat, 118, 8);
        else clock(g, 118, 8);
        meter(t, seat, 165, 293, 150);
    }

    private void height(Tower t, int seat, int x, int y, int w) {
        ui.plate(x, y, w, 40, PANEL);
        ui.text(host.tr("hud.height"), x + 7, y + 6, LILAC, SHADE, true);
        String n = Integer.toString(Math.round(shown[seat]));
        int up = jump[seat] > 0.6F ? 1 : 0, nw = width(n, true) * 2;
        ui.title(n, x + 8 + nw / 2F, y + 18 - up, 2, YELLOW, INK);
        ui.text(host.tr("m"), x + 13 + nw, y + 25, WHITE, SHADE, true);
        String c = host.tr("hud.cats", t.cats.size());
        if (nw + width(c, false) < w - 34) ui.text(c, x + w - 7 - width(c, false), y + 25, LILAC, SHADE, false);
    }

    /** Мордочка следующего; у малыша поменьше, у толстяка побольше. */
    private void heads(Tower.Cat c, int x, int y) {
        Spr s = Art.THEAD[c.coat];
        ui.scaled(s, x + 10, y + 10, 1, WHITE);
        String mark = c.kind == Tower.FAT ? "+" : c.kind == Tower.KID ? "-" : null;
        if (mark != null) {
            ui.fill(x + 15, y + 12, 7, 7, c.kind == Tower.FAT ? 0xFFE8638C : 0xFF5A9CE0);
            ui.fill(x + 17, y + 15, 3, 1, WHITE);
            if (c.kind == Tower.FAT) ui.fill(x + 18, y + 14, 1, 3, WHITE);
        } else if (c.kind == Tower.LONG) {
            ui.fill(x + 13, y + 13, 10, 6, 0xFFE8A02E);
            ui.fill(x + 15, y + 15, 6, 2, WHITE);
        }
    }

    private void hearts(Match g, int seat, int x, int y) {
        ui.plate(x, y, 46, 17, PANEL);
        for (int i = 0; i < Match.HEARTS; i++) {
            boolean on = i < g.hearts[seat];
            float k = 1 + (beat[seat] > 0 && (i == g.hearts[seat] || i == g.hearts[seat] - 1) ? 0.6F * beat[seat] : 0);
            ui.scaled(on ? Art.HEART : Art.HEART_OFF, x + 11 + i * 12, y + 9, k, WHITE);
        }
    }

    private void clock(Match g, int x, int y) {
        boolean run = g.mode == Mode.MINUTE;
        String s = run ? Ui.clock(g.clock) : host.tr("hud.goal", Match.GOAL);
        boolean hot = run && g.clock < 10 && g.phase == Match.Phase.PLAY;
        int w = width(s, true) + (run ? 25 : 14);
        ui.plate(x, y, w, 17, PANEL);
        if (run) ui.sprite(Art.CLOCK_L, x + 6, y + 5);
        ui.text(s, x + (run ? 18 : 7), y + 5, hot && ui.time * 3 % 1 < 0.5F ? 0xFFFF7A7A : run ? WHITE : YELLOW, SHADE, true);
    }

    /** Равновесие: зелёное — ровно, красное — сейчас поедет. */
    private void meter(Tower t, int seat, int x, int y, int w) {
        ui.plate(x, y, w, 19, PANEL);
        String s = host.tr(t.over > 0 ? "hud.oops" : "hud.flat");
        ui.fit(s, x + 21, y + 7, 34, t.over > 0 ? 0xFFFF7A7A : LILAC, SHADE, false);
        int n = (w - 48) / 4, x0 = x + 41;
        for (int i = 0; i < n; i++) {
            float d = Math.abs(i - (n - 1) / 2F) / ((n - 1) / 2F);
            ui.fill(x0 + i * 4, y + 7, 3, 5, d < 0.40F ? 0xFF6FE08A : d < 0.75F ? 0xFFFFC23A : 0xFFFF6E6E);
        }
        float k = x0 + (n - 1) * 2 + needle[seat] * (n - 1) * 2 + (t.over > 0 ? sin(ui.time * 40) : 0);
        ui.fill(Math.round(k) - 1, y + 4, 5, 11, 0xFF2A1F48);
        ui.fill(Math.round(k), y + 5, 3, 9, WHITE);
    }

    /** Подсказка внизу слева: чем отпускать. */
    void hint(String key, String what, int x, int y) {
        int w = width(key, true) + width(what, false) + 19;
        ui.plate(x, y, w, 19, PANEL);
        ui.text(key, x + 7, y + 6, 0xFFFFE27A, SHADE, true);
        ui.text(what, x + 12 + width(key, true), y + 6, 0xFFE9E0FF, SHADE, false);
    }

    // ------------------------------------------------------------------ вдвоём за одним экраном
    void half(Match g, int seat, int x, String name, String key) {
        Tower t = g.towers[seat];
        ui.plate(x + 28, 6, 184, 26, PANEL);
        ui.fill(x + 30, 6, 180, 2, View.SEAT[seat]);
        ui.fit(name, x + 28 + 48, 15, 84, WHITE, SHADE, true);
        String n = Math.round(shown[seat]) + " " + host.tr("m");
        ui.text(n, x + 158 - width(n, true), 15, YELLOW, SHADE, true);
        for (int i = 0; i < 2; i++) ui.scaled(Art.THEAD[t.next[i].coat], x + 175 + i * 20, 19, 1, WHITE);
        meter(t, seat, x + 88, 293, 124);
        ui.plate(x + 28, 293, 54, 19, PANEL);
        ui.fit(key, x + 55, 299, 48, 0xFFFFE27A, SHADE, true);
    }

    // ------------------------------------------------------------------ надписи в сцене
    /** Пунктирная линия на высоте y мира с ярлыком. */
    void line(Cam cam, float y, String label, int color, float cx) {
        cam.project(0, y, 0);
        int sy = Math.round(cam.sy), l = cam.vx, r = cam.vx + cam.vw;
        if (sy < 52 || sy > 284) return;
        cam.project(cx, y, 0);
        int mid = Math.round(cam.sx);
        for (int i = l + 100; i < r - 96; i += 8) if (Math.abs(i + 2 - mid) > 62) ui.fill(i, sy, 5, 1, color);
        int w = width(label, false) + 10;
        ui.fill(r - 130, sy - 6, w, 13, 0xFF2A1F48);
        ui.fill(r - 129, sy - 5, w - 2, 11, color);
        ui.text(label, r - 125, sy - 3, INK, 0, false);
    }

    /** «ТОЧНО!» и другие слова сбоку от верха башни. */
    void shouts(Cam cam, int self, float cx, float top) {
        for (Shout s : shouts) {
            if (s.seat != self) continue;
            cam.project(cx + 1.9F, top - 0.3F, 0.5F);
            float in = Math.min(1, s.t / 0.12F), a = Math.min(1, (SHOUT - s.t) * 4), y = Math.max(56, Math.min(262, cam.sy));
            boolean narrow = cam.vw < 300;
            if (narrow) y = 262;
            float half = Math.max(width(s.big, true), s.small == null ? 0 : width(s.small, false)) / 2F, x = narrow ? cam.vx + cam.vw / 2F : Math.min(cam.vx + cam.vw - half - 6, cam.sx + half);
            edged(s.big, x, y - 14 * back(in) + 14, s.color, a, true);
            if (s.small != null) edged(s.small, x, y + 13 - 14 * back(in) + 14, WHITE, a, false);
        }
    }

    private void edged(String t, float x, float y, int color, float a, boolean big) {
        int e = alpha(INK, a);
        for (int i = 0; i < 4; i++) ui.center(t, x + (i == 0 ? -1 : i == 1 ? 1 : 0), y + (i == 2 ? -1 : i == 3 ? 1 : 0), e, 0, big);
        ui.center(t, x, y, alpha(color, a), 0, big);
    }

    private final float[] tagX = new float[Match.SEATS], tagY = new float[Match.SEATS], tagW = new float[Match.SEATS];
    private int tags;

    void tags() {
        tags = 0;
    }

    /** Имя и высота над башней соперника; не видно — стрелка у края. */
    void rival(Cam cam, Match g, int seat, int self, String name) {
        Tower t = g.towers[seat];
        float x = View.baseX(g, seat, self), z = View.baseZ(g, seat, self), top = View.baseY(seat, self) + t.height();
        String s = name + "  " + t.metres() + " " + host.tr("m");
        cam.project(x + t.center(), top + 0.55F, z);
        float half = width(s, false) / 2F + 6, l = cam.vx, r = cam.vx + cam.vw, px = Math.max(l + half + 2, Math.min(r - half - 2, cam.sx)), py = cam.sy - 14;
        boolean over = py < 54, under = py > 268;
        py = Math.max(54, Math.min(268, py));
        for (int i = 0; i < tags; i++) if (Math.abs(px - tagX[i]) < half + tagW[i] + 2 && Math.abs(py - tagY[i]) < 14) py = tagY[i] < 70 || under ? tagY[i] + (under ? -14 : 14) : tagY[i] - 14;     // не наезжать на соседнюю
        tagX[tags] = px;
        tagY[tags] = py;
        tagW[tags++] = half;
        ui.plate(px - half, py, half * 2, 13, 0xD022183C);
        ui.fill(px - half + 2, py + 12, half * 2 - 4, 1, View.SEAT[seat]);
        ui.center(s, px, py + 3, t.gust > 0 && ui.time * 5 % 1 < 0.5F ? 0xFF9FE3FF : WHITE, SHADE, false);
        if (over || under) for (int i = 0; i < 4; i++) ui.fill(px - i, over ? py - 6 + i : py + 18 - i, i * 2 + 1, 1, View.SEAT[seat]);
    }

    /** Лесенка сбоку: кто на какой высоте. */
    void ladder(Match g, int self, int x, int y0, int y1) {
        float top = Match.GOAL;
        if (g.mode != Mode.RACE) for (int i = 0; i < Match.SEATS; i++) if (g.towers[i] != null) top = Math.max(top, shown[i] * 1.15F);
        ui.plate(x - 5, y0 - 6, 10, y1 - y0 + 12, 0xB022183C);
        for (int y = y0; y <= y1; y += 6) ui.fill(x - 1, y, 2, 3, 0xFF6A5C9A);
        if (g.mode == Mode.RACE) for (int i = 0; i < 4; i++) ui.fill(x - 4 + i * 2, y0 - 4 + i % 2 * 2, 2, 2, WHITE);
        for (int pass = 0; pass < 2; pass++) for (int i = 0; i < Match.SEATS; i++) {
            if (g.towers[i] == null || (i == self) != (pass == 1)) continue;
            float y = y1 - (y1 - y0) * Math.min(1, shown[i] / top);
            int w = i == self ? 7 : 5;
            ui.fill(x - w - 1, y - w / 2F - 1, w * 2 + 2, w + 2, 0xFF22183C);
            ui.fill(x - w, y - w / 2F, w * 2, w, View.SEAT[i]);
            if (i == self) ui.fill(x - 2, y - 1, 4, 3, WHITE);
        }
    }
}
