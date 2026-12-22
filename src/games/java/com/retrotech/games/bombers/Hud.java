package com.retrotech.games.bombers;

import static com.retrotech.games.bombers.Arena.*;
import static com.retrotech.games.engine.Motion.*;
import static com.retrotech.games.engine.Ui.*;

import com.retrotech.games.bombers.Arena.Bug;
import com.retrotech.games.bombers.Arena.Cat;
import com.retrotech.games.bombers.Arena.Mode;
import com.retrotech.games.engine.*;

/** Интерфейс матча: четыре плашки игроков со звёздами, часы и раунд посередине, свои бонусы внизу, эмоции над котиками. */
final class Hud {
    private static final int PLATE = 90, RED = 0xFFFF6E6E, LILAC = 0xFFB9A6FF;
    /** Цвета команд: тёплые против холодных. */
    static final int[] TEAM = {0xFFFFA45C, 0xFF7AA8FF};
    private final Ui ui;
    private final Host host;
    final Pops pops = new Pops();
    private final float[] pop = new float[SEATS];
    private final int[] was = new int[SEATS];

    Hud(Ui ui, Host host) {
        this.ui = ui;
        this.host = host;
    }

    void reset() {
        pops.clear();
        java.util.Arrays.fill(pop, 0);
    }

    void update(float dt, Match m) {
        pops.update(dt);
        for (int i = 0; i < SEATS; i++) {
            pop[i] = down(pop[i], dt * 3);
            int v = value(m, i);
            if (v > was[i]) pop[i] = 1;
            was[i] = v;
        }
    }

    private static int value(Match m, int i) {
        Cat c = m.arena.cats[i];
        return switch (m.set.mode()) {
            case FISH, PAINT -> m.arena.score(c);
            case RAID -> m.kills[i] + c.kills;
            default -> m.won[i];
        };
    }

    /** Плашки сверху; names — кто на каком месте. */
    void plates(Session s, String[] names) {
        Match m = s.match;
        for (int i = 0; i < SEATS; i++) if (m.arena.cats[i].here) plate(s, m, i, i < 2 ? 8 + i * 94 : 288 + (i - 2) * 94, names[i]);
        ui.plate(200, 6, 80, 28);
        String top, sub;
        boolean hurry = false;
        Arena a = m.arena;
        if (m.set.mode() == Mode.RAID) {
            top = host.tr("hud.wave", m.round);
            sub = host.tr("hud.left", a.bugs.size());
        } else {
            int left = m.set.mode() == Mode.FISH || m.set.mode() == Mode.PAINT ? a.limit - a.tick : SHRINK - a.tick;
            hurry = left < 10 * HZ;
            top = left > 0 ? clock(left / (float) HZ) : host.tr("hud.fall");
            sub = host.tr("hud.round", m.round);
        }
        ui.fit(top, 240, 11, 74, hurry && ui.time * 3 % 1 < 0.5F ? RED : WHITE, SHADE, true);
        ui.fit(sub, 240, 22, 74, LILAC, SHADE, true);
        if (m.set.mode() == Mode.RAID) for (Bug b : a.bugs) if (b.kind == 4) {
            int max = 3 + m.round / 5 * 2 + 4, w = 120;
            ui.plate(240 - w / 2F - 4, 38, w + 8, 12);
            ui.fill(240 - w / 2F, 42, w, 4, 0xFF5A4878);
            ui.fill(240 - w / 2F, 42, w * Math.min(1, b.hp / (float) max), 4, 0xFFFF5A6A);
        }
    }

    private void plate(Session s, Match m, int i, int x, String name) {
        Cat c = m.arena.cats[i];
        Mode mode = m.set.mode();
        boolean out = !c.alive && (mode == Mode.BATTLE || mode == Mode.TEAMS || mode == Mode.RAID), me = s.mine(i);
        int edge = mode == Mode.TEAMS ? TEAM[i & 1] : View.SEAT[i];
        ui.plate(x, 6, PLATE - 2, 28, me ? 0xD02E2054 : 0xBE22183C);
        ui.fill(x + 2, 6, PLATE - 6, 2, edge);
        ui.sprite(Art.BFACE[i], x + 5, 13, out ? 0xFF6A5C8C : WHITE);
        boolean big = width(name, true) <= PLATE - 28;
        ui.text(big ? name : cut(name, PLATE - 28, false), x + 24, 11, out ? 0xFF9A8CB4 : me ? 0xFFFFE27A : WHITE, SHADE, big);
        float up = pop[i] * 2;
        switch (mode) {
            case BATTLE, TEAMS -> {
                for (int k = 0; k < m.set.wins(); k++) ui.sprite(k < m.won[i] ? Art.WIN_ON : Art.WIN_OFF, x + 24 + k * 10, 24 - (k == m.won[i] - 1 ? up : 0));
            }
            case FISH -> {
                ui.sprite(Art.FISH_S, x + 24, 23 - up);
                ui.text(Integer.toString(m.arena.score(c)), x + 35, 23 - up, GOLD, SHADE, true);
                wins(m, i, x + 62);
            }
            case PAINT -> {
                ui.fill(x + 24, 23, 7, 7, View.SEAT[i]);
                ui.text(Integer.toString(m.arena.score(c)), x + 35, 23 - up, WHITE, SHADE, true);
                wins(m, i, x + 62);
            }
            case RAID -> {
                for (int k = 0; k < Math.min(5, Math.max(3, c.lives)); k++) ui.sprite(k < c.lives ? Art.HEART : Art.HEART_OFF, x + 23 + k * 8, 24);
                String q = Integer.toString(m.kills[i] + (m.phase == Match.Phase.END ? 0 : c.kills));
                ui.text(q, x + PLATE - 8 - width(q, false), 24 - up, 0xFFFFC94A, SHADE, false);
            }
        }
        if (out) ui.sprite(Art.SKULL, x + 9, 17, 0xFFE8E0F8);
    }

    /** Победы коротко: звёздочка и число. */
    private void wins(Match m, int i, int x) {
        ui.sprite(m.won[i] > 0 ? Art.WIN_ON : Art.WIN_OFF, x, 25);
        ui.text(Integer.toString(m.won[i]), x + 10, 23, m.won[i] > 0 ? GOLD : 0xFF9A8CB4, SHADE, true);
    }

    /** Что собрал свой котик: бомбы, огонь, скорость и редкости. */
    void stats(Cat c, int x) {
        int n = 3 + (c.shield ? 1 : 0) + (c.kick ? 1 : 0) + (c.mega > 0 ? 1 : 0), w = 6 + 3 * 25 + (n - 3) * 14;
        ui.plate(x, Cam.H - 24, w, 18);
        int[] v = {c.bombs, c.range, c.skates};
        for (int k = 0; k < 3; k++) {
            Spr s = Art.STAT[k];
            ui.sprite(s, x + 5 + k * 25, Cam.H - 15 - s.h() / 2);
            ui.text(Integer.toString(v[k]), x + 16 + k * 25, Cam.H - 18, k == 0 && c.placed >= c.bombs ? 0xFF9A8CB4 : WHITE, SHADE, true);
        }
        int at = x + 82;
        for (int k = 3; k < 6; k++) {
            if (!(k == 3 ? c.shield : k == 4 ? c.kick : c.mega > 0)) continue;
            Spr s = Art.STAT[k];
            ui.sprite(s, at, Cam.H - 15 - s.h() / 2);
            at += 14;
        }
    }

    void hint(String s) {
        if (s == null) return;
        int w = Math.min(300, width(s, true) + 18);
        ui.plate((Cam.W - w) / 2F, Cam.H - 24, w, 18);
        ui.fit(s, Cam.W / 2F, Cam.H - 18, w - 10, 0xFFE9E0FF, SHADE, true);
    }

    /** Эмоции: облачко с мордочкой над котиком. */
    void emotes(Session s, Cam cam) {
        for (Cat c : s.match.arena.cats) {
            if (!c.here || c.emoteT <= 0 || c.respawn > 0) continue;
            float t = (110 - c.emoteT) / 60F, k = Math.min(1, t / 0.14F), a = Math.min(1, c.emoteT / 14F);
            cam.project(View.wx(s.x(c)), c.ghost ? 2.3F : 1.5F, View.wz(s.y(c)) - 0.9F);
            float x = Math.max(16, Math.min(Cam.W - 16, cam.sx)), y = Math.max(56, cam.sy - 6 - 3 * Motion.back(k));
            ui.fill(x - 12, y - 19, 24, 19, alpha(INK, a));
            ui.fill(x - 13, y - 18, 26, 17, alpha(INK, a));
            ui.fill(x - 11, y - 18, 22, 17, alpha(WHITE, a));
            ui.fill(x - 2, y, 5, 2, alpha(INK, a));
            ui.fill(x - 1, y + 2, 3, 2, alpha(INK, a));
            ui.scaled(Art.EMO[Math.min(Art.EMO.length, c.emote) - 1], x + 0.5F, y - 9.5F - Math.abs(sin(t * 9)) * 1.5F, 1, alpha(WHITE, a));
        }
    }
}
