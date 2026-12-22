package com.retrotech.games.pinball;

import static com.retrotech.games.engine.Motion.*;
import static com.retrotech.games.engine.Ui.*;

import com.retrotech.games.engine.*;
import com.retrotech.games.pinball.Rules.Mode;
import java.util.List;

/** Табло из лампочек, задание, рекорды, шарики и подсказки. */
final class Hud {
    static final int LILAC = 0xFFCFC4EE, PANEL = 0xE0180F38, AMBER = 0xFFFFB84C, CYAN = 0xFF8CE8FF;
    private final Ui ui;
    private final Host host;
    final Pops pops = new Pops();
    private double shown;
    private String msg, sub;
    private float msgT, msgLife;

    Hud(Ui ui, Host host) {
        this.ui = ui;
        this.host = host;
    }

    void reset() {
        pops.clear();
        shown = 0;
        msg = null;
        msgT = 0;
    }

    void update(float dt, Rules r) {
        pops.update(dt);
        shown += (r.score - shown) * Math.min(1, dt * 10);
        if (r.score - shown < 3) shown = r.score;
        if (msg != null && (msgT += dt) > msgLife) msg = null;
    }

    /** Сообщение на табло вместо счёта. */
    void say(String big, String small, float seconds) {
        msg = big;
        sub = small;
        msgT = 0;
        msgLife = seconds;
    }

    /** 1284500 → «1 284 500». */
    static String big(long v) {
        String s = Long.toString(v);
        StringBuilder o = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) o.append(' ');
            o.append(s.charAt(i));
        }
        return o.toString();
    }

    void draw(Rules r, List<Host.Score> rec, boolean hints, String balls) {
        board(r);
        job(r);
        records(r, rec);
        balls(r, balls);
        if (hints) keys(r);
        pops.draw(ui);
    }

    // ------------------------------------------------------------------ табло
    private void board(Rules r) {
        int x = 6, y = 6, w = 126, h = 43;
        ui.fill(x, y, w, h, 0xFF120A22);
        ui.fill(x + 1, y + 1, w - 2, h - 2, 0xFF3A2A5C);
        ui.fill(x + 2, y + 2, w - 4, h - 4, 0xFF241008);
        if (msg == null) {
            ui.text(host.tr("hud.score"), x + 7, y + 8, 0xFFC8662A, 0, false);
            String m = r.party > 0 ? "x" + r.multi * 2 : "x" + r.multi;
            ui.text(m, x + w - 8 - width(m, false), y + 8, r.party > 0 && ui.time * 4 % 1 < 0.5F ? 0xFFFFF0B0 : AMBER, 0, false);
            String s = Long.toString((long) shown);
            int k = width(s, true) * 2 <= w - 12 ? 2 : 1;
            glow(s, x + w - 7 - width(s, true) * k, y + (k == 2 ? 20 : 24), k);
        } else {
            boolean on = msgT > 0.5F || msgT * 12 % 1 < 0.6F;
            int k = width(msg, true) * 2 <= w - 10 ? 2 : 1;
            if (on) {
                float cx = x + w / 2F;
                if (width(msg, true) > w - 8) ui.fit(msg, cx, y + (sub == null ? 18 : 12), w - 8, AMBER, 0, false);
                else glow(msg, Math.round(cx - width(msg, true) * k / 2F), y + (sub == null ? 17 : k == 2 ? 9 : 12), k);
            }
            if (sub != null) ui.fit(sub, x + w / 2F, y + 29, w - 8, 0xFFFFE27A, 0, false);
        }
        for (int i = 0; i < w - 4; i += 2) ui.fill(x + 3 + i, y + 2, 1, h - 4, 0x2A000000);          // сетка лампочек
        for (int i = 0; i < h - 4; i += 2) ui.fill(x + 2, y + 3 + i, w - 4, 1, 0x2A000000);
    }

    private void glow(String s, float x, float y, int k) {
        float cx = x + width(s, true) * k / 2F;
        if (k == 2) ui.title(s, cx, y, 2, AMBER, 0xFF4A2008);
        else ui.text(s, x, y, AMBER, 0xFF4A2008, true);
    }

    // ------------------------------------------------------------------ задание
    private void job(Rules r) {
        int x = 8, y = 56, w = 102;
        boolean party = r.party > 0;
        ui.plate(x, y, w, party ? 46 : r.job == Rules.FEED ? 74 : 60, PANEL);
        ui.text(host.tr("hud.job"), x + 7, y + 6, LILAC, SHADE, true);
        if (party) {
            ui.fit(host.tr("job.party"), x + w / 2F, y + 19, w - 10, ui.time * 4 % 1 < 0.5F ? 0xFFFFE27A : 0xFFFF9CC4, SHADE, false);
            bar(x + 7, y + 34, w - 14, r.party / Rules.PARTY, 0xFFFF7AC8);
            return;
        }
        ui.text(cut(host.tr("job." + r.job), w - 12, false), x + 7, y + 19, 0xFFFFE27A, SHADE, false);
        if (r.job == Rules.FEED) {
            line(x, y + 31, w, host.tr("job.fish"), r.fishDown(), 4, AMBER);
            boolean open = r.hungry();
            ui.text(cut(host.tr(open ? "job.aim" : "job.then"), w - 12, false), x + 7, y + 49, open ? ui.time * 3 % 1 < 0.6F ? 0xFF9CF27A : WHITE : LILAC, SHADE, false);
        } else line(x, y + 31, w, host.tr("job.done"), r.count[r.job], Rules.NEED[r.job], CYAN);
        ui.text(cut(host.tr("prize." + r.job), w - 12, false), x + 7, y + (r.job == Rules.FEED ? 62 : 48), LILAC, SHADE, false);
    }

    private void line(int x, int y, int w, String name, int n, int of, int c) {
        ui.text(name, x + 7, y, WHITE, SHADE, false);
        String s = n + "/" + of;
        ui.text(s, x + w - 7 - width(s, false), y, c, SHADE, false);
        if (of > 12) {
            bar(x + 7, y + 10, w - 14, (float) n / of, c);
            return;
        }
        float k = (w - 14) / (float) of;
        for (int i = 0; i < of; i++) ui.fill(x + 7 + Math.round(i * k), y + 10, Math.round((i + 1) * k) - Math.round(i * k) - 1, 3, i < n ? c : 0xFF4A3A78);
    }

    private void bar(int x, int y, int w, float k, int c) {
        ui.fill(x, y, w, 3, 0xFF4A3A78);
        ui.fill(x, y, w * Math.max(0, Math.min(1, k)), 3, c);
    }

    // ------------------------------------------------------------------ справа
    private void records(Rules r, List<Host.Score> rec) {
        int x = 368, y = 8, w = 104;
        ui.plate(x, y, w, 54, PANEL);
        ui.text(host.tr("hud.records"), x + 6, y + 6, LILAC, SHADE, true);
        int row = 0, i = 0;
        boolean me = false;
        while (row < 3) {
            Host.Score s = i < rec.size() ? rec.get(i) : null;
            boolean mine = !me && (s == null || r.score > s.coins());
            String n = mine ? host.tr("you") : s == null ? "—" : s.name(), v = mine ? big(r.score) : s == null ? "" : big(s.coins());
            int c = mine ? 0xFF9CF27A : row == 0 ? 0xFFFFD23F : WHITE, ry = y + 19 + row * 11;
            ui.text(Integer.toString(row + 1), x + 6, ry, c, SHADE, false);
            ui.text(cut(n, w - 24 - width(v, false), false), x + 14, ry, c, SHADE, false);
            ui.text(v, x + w - 6 - width(v, false), ry, c, SHADE, false);
            if (mine) me = true;
            else i++;
            row++;
        }
    }

    private void balls(Rules r, String text) {
        int x = 394, y = 70, w = 78;
        ui.plate(x, y, w, 31, PANEL);
        if (r.mode == Mode.TIMED) {
            boolean hot = r.clock < 15 && ui.time * 3 % 1 < 0.5F;
            ui.sprite(Art.CLOCK_L, x + 8, y + 12);
            ui.text(Ui.clock(r.clock), x + 21, y + 12, hot ? 0xFFFF7A7A : WHITE, SHADE, true);
        } else {
            ui.text(text, x + 7, y + 5, LILAC, SHADE, false);
            int n = Math.max(r.mode == Mode.ONE ? 1 : Rules.BALLS, r.ballsLeft);
            for (int i = 0; i < Math.min(5, n); i++) ui.sprite(i < r.ballsLeft ? Art.BALL_ON : Art.BALL_OFF, x + 7 + i * 13, y + 16);
        }
        // спасатель и наклон стола
        if (r.save > 0 && !r.over && !r.tilted) {
            ui.plate(x, y + 35, w, 16, PANEL);
            ui.fit(host.tr("hud.save"), x + w / 2F - 6, y + 40, w - 26, r.save < 3 && ui.time * 5 % 1 < 0.5F ? 0xFF6A5C9A : 0xFF9CF27A, SHADE, false);
            ui.text(Integer.toString((int) Math.ceil(r.save)), x + w - 15, y + 40, WHITE, SHADE, false);
        }
        if (r.tilt > 0.05F) {
            ui.plate(x, y + 55, w, 14, PANEL);
            bar(x + 7, y + 61, w - 14, r.tilt, r.tilt > 0.62F ? 0xFFFF6E6E : 0xFFFFC23A);
        }
    }

    private void keys(Rules r) {
        ui.plate(8, 293, 70, 19, PANEL);
        for (int i = 0; i < 2; i++) {
            boolean on = r.t.press[i];
            ui.fill(14 + i * 17, 296 + (on ? 1 : 0), 14, 12, on ? 0xFFFFC94A : 0xFFFFFFFF);
            if (!on) ui.fill(14 + i * 17, 308, 14, 1, 0xFFB0A4D0);
            ui.sprite(i == 0 ? Art.P_LEFT : Art.P_RIGHT, 18 + i * 17, 299 + (on ? 1 : 0), 0xFF3A2A5C);
        }
        ui.fit(host.tr("keys.paws"), 62, 299, 26, 0xFFE9E0FF, SHADE, false);
        boolean go = r.t.waiting() != null;
        ui.plate(412, 280, 60, 32, PANEL);
        ui.fit(host.tr(go ? "key.space" : "key.up"), 442, 285, 54, 0xFFFFE27A, SHADE, true);
        ui.fit(host.tr(go ? "keys.go" : "keys.push"), 442, 298, 54, 0xFFE9E0FF, SHADE, false);
        if (go) bar(418, 307, 48, r.t.pull, 0xFFFF7A5A);
    }
}
