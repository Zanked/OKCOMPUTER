package com.retrotech.games.race;

import static com.retrotech.games.engine.Motion.*;
import static com.retrotech.games.engine.Ui.*;
import static com.retrotech.games.race.Race.*;

import com.retrotech.games.engine.*;
import com.retrotech.games.race.Course.Way;
import java.util.ArrayList;
import java.util.List;

/** Приборы: место, круг и время, карта трассы, предмет, рыбки, скорость, таблица после заезда. */
final class Hud {
    static final int[] PLACE = {0xFFFFD23F, 0xFFE4ECFF, 0xFFF2A868, 0xFFFFFFFF, 0xFFD8CCF0, 0xFFB8A8D8};
    private static final int LINE_W = 70, LINE_H = 54;
    private final Ui ui;
    private final Host host;
    private final List<List<Shout>> shouts = List.of(new ArrayList<>(), new ArrayList<>());
    private final float[] rows = new float[SEATS], jump = new float[SEATS];
    private final int[] was = new int[SEATS];
    private float time;
    private int course = -1;
    private float k, cx, cz;

    Hud(Ui ui, Host host) {
        this.ui = ui;
        this.host = host;
        reset();
    }

    void reset() {
        for (List<Shout> l : shouts) l.clear();
        for (int i = 0; i < SEATS; i++) {
            rows[i] = -1;
            was[i] = -1;
            jump[i] = 0;
        }
    }

    void update(float dt, Session s) {
        time += dt;
        for (List<Shout> l : shouts) for (int i = l.size() - 1; i >= 0; i--) {
            Shout q = l.get(i);
            q.y = chase(q.y, -13 * i, 16, dt);
            if ((q.t += dt) > SHOUT) l.remove(i);
        }
        Race r = s.match.race;
        for (int i = 0; i < SEATS; i++) {
            int p = r.karts[i].place;
            rows[i] = rows[i] < 0 ? p : chase(rows[i], p, 9, dt);
            if (was[i] >= 0 && was[i] != p && r.tick > 60) jump[i] = 1;
            was[i] = p;
            jump[i] = down(jump[i], dt * 2.2F);
        }
    }

    private static final float SHOUT = 1.3F;

    private static final class Shout {
        final String text;
        final int color;
        float t, y;

        Shout(String text, int color) {
            this.text = text;
            this.color = color;
        }
    }

    /** Надпись над своим картом: свежая всегда внизу, старые сдвигаются вверх — друг на друга не налезают. */
    void shout(int view, String text, int color, int most) {
        List<Shout> l = shouts.get(view);
        l.removeIf(q -> q.text.equals(text));
        l.add(0, new Shout(text, color));
        while (l.size() > most) l.remove(l.size() - 1);
    }

    void shouts(int view, int y) {
        List<Shout> l = shouts.get(view);
        for (int i = l.size() - 1; i >= 0; i--) {
            Shout q = l.get(i);
            float a = Math.min(1, Math.min(q.t / 0.10F, (SHOUT - q.t) * 4));
            float py = Math.round(y + q.y + (1 - Math.min(1, q.t / 0.12F)) * 5);
            int edge = alpha(INK, a);
            for (int k = 0; k < 4; k++) ui.center(q.text, 240 + (k == 0 ? -1 : k == 1 ? 1 : 0), py + (k == 2 ? -1 : k == 3 ? 1 : 0), edge, 0, true);
            ui.center(q.text, 240, py, alpha(q.color, a), 0, true);
        }
    }

    /** Время «1:08.42» из шагов. */
    static String clock(int ticks) {
        int c = Math.max(0, ticks) * 100 / HZ;
        return c / 6000 + ":" + two(c / 100 % 60) + "." + two(c % 100);
    }

    private static String two(int v) {
        return v < 10 ? "0" + v : Integer.toString(v);
    }

    /** Где на маленькой карте точка трассы: дорога вписана так же, как на картинке из ui_race.py. */
    private void fit(Course c) {
        if (course == c.index) return;
        course = c.index;
        Way w = c.main;
        float x0 = 1e9F, x1 = -1e9F, z0 = 1e9F, z1 = -1e9F;
        for (int i = 0; i < w.n; i++) {
            x0 = Math.min(x0, w.x[i]);
            x1 = Math.max(x1, w.x[i]);
            z0 = Math.min(z0, w.z[i]);
            z1 = Math.max(z1, w.z[i]);
        }
        k = Math.min(62 / (x1 - x0), 46 / (z1 - z0));
        cx = (x0 + x1) / 2;
        cz = (z0 + z1) / 2;
    }

    void map(Session s, int[] looks, int x, int y) {
        Race r = s.match.race;
        fit(r.course);
        ui.plate(x, y, LINE_W + 4, LINE_H + 4);
        ui.sprite(Art.RLINE[course], x + 2, y + 2);
        for (int pass = 0; pass < 2; pass++) for (int i = 0; i < SEATS; i++) {
            Kart q = r.karts[i];
            boolean me = s.mine(i);
            if (!q.here || q.out || me != (pass == 1)) continue;
            int px = Math.round(x + 2 + 35 + (q.x - cx) * k), py = Math.round(y + 2 + 27 + (q.z - cz) * k), d = me ? 3 : 2;
            ui.fill(px - d, py - d, d * 2 + 1, d * 2 + 1, INK);
            ui.fill(px - d + 1, py - d + 1, d * 2 - 1, d * 2 - 1, r.holder == i && (int) (time * 6) % 2 == 0 ? 0xFFFFFFFF : View.PAINT[Look.paint(looks[i])]);
        }
    }

    /** Место: крупная цифра и «из шести». */
    void place(Session s, int seat, int x, int y) {
        Race r = s.match.race;
        Kart q = r.karts[seat];
        int n = (r.mode == Mode.KNOCK || r.mode == Mode.BOMB) && !q.out ? r.alive() : count(r), p = Math.min(q.place, 5);
        String big = Integer.toString(q.place + 1), of = "/" + n, word = host.tr("hud.place");
        int up = Math.round(4 * sin(jump[seat] * Trig.PI));
        ui.plate(x, y, 26 + Math.max(width(of, true), width(word, false)) + 6, 22);
        ui.title(big, x + 13, y + 4 - up, 2, PLACE[p], INK);
        ui.text(of, x + 26, y + 4, WHITE, SHADE, true);
        ui.text(word, x + 26, y + 13, 0xFFCFC2E8, SHADE, false);
    }

    private static int count(Race r) {
        int n = 0;
        for (Kart q : r.karts) if (q.here) n++;
        return n;
    }

    /** Середина сверху: круг и время, а в других режимах — сколько осталось. */
    void middle(Session s, int seat, int y) {
        Race r = s.match.race;
        Kart q = r.karts[seat];
        String a, b;
        int color = 0xFF8CF2A4;
        switch (r.mode) {
            case KNOCK -> {
                a = host.tr("hud.left", r.alive());
                int t = (r.knock + HZ - 1) / HZ;
                b = host.tr("hud.knock", t);
                color = t <= 5 ? time * 4 % 1 < 0.5F ? 0xFFFF7A7A : WHITE : 0xFFFFC94A;
            }
            case BOMB -> {
                a = host.tr("hud.left", r.alive());
                int t = (r.fuse + HZ - 1) / HZ;
                b = r.holder < 0 ? host.tr("hud.bomb.next") : host.tr("hud.bomb", t);
                color = r.holder >= 0 && t <= 5 ? time * 4 % 1 < 0.5F ? 0xFFFF7A7A : WHITE : 0xFFFFC94A;
            }
            case FISH -> {
                a = host.tr("hud.time");
                int t = Math.max(0, FISH_TIME - Math.max(0, r.tick));
                b = Ui.clock(t / (float) HZ);
                color = t < 10 * HZ ? time * 4 % 1 < 0.5F ? 0xFFFF7A7A : WHITE : 0xFF8CF2A4;
            }
            default -> {
                int lap = Math.max(1, Math.min(r.laps, (int) Math.floor(q.prog / r.course.len) + 1));
                a = lap == r.laps && r.laps > 1 && !q.done ? host.tr("hud.last") : host.tr("hud.lap", lap, r.laps);
                b = clock(q.done ? q.finish : r.tick);
            }
        }
        int w = Math.max(112, Math.max(width(a, true), width(b, true)) + 16);
        ui.plate(240 - w / 2F, y, w, 26);
        ui.center(a, 240, y + 4, WHITE, SHADE, true);
        ui.center(b, 240, y + 15, color, SHADE, true);
    }

    /** Предмет в квадратике; пока крутится рулетка — мелькают все подряд. */
    void item(Session s, int seat, int x, int y) {
        Kart q = s.match.race.karts[seat];
        boolean spin = q.roulette > 0, on = q.item != Item.NONE && !spin;
        ui.plate(x, y, 36, 36, on ? 0xD04A3A8C : 0xBE22183C);
        ui.fill(x + 3, y + 3, 30, 30, on ? 0x40FFFFFF : 0x20FFFFFF);
        int i = spin ? 1 + (q.roulette / 5 + seat) % 8 : icon(q.item);
        if (i > 0) {
            Spr p = Art.RITEM[i];
            float hop = spin ? 0 : 1.5F * Math.abs(sin(time * 3));
            ui.sprite(p, x + 18 - p.w() / 2, y + 18 - p.h() / 2 - Math.round(hop));
        }
        if (on && q.uses > 1) {
            String n = "×" + q.uses;
            ui.text(n, x + 34 - width(n, true), y + 26, GOLD, SHADE, true);
        }
    }

    static int icon(Item i) {
        return switch (i) {
            case YARN3 -> Item.YARN.ordinal();
            case NIP3 -> Item.NIP.ordinal();
            default -> i.ordinal();
        };
    }

    void fish(Session s, int seat, int x, int y) {
        String t = "×" + s.match.race.karts[seat].fish;
        int w = width(t, true) + 26;
        ui.plate(x, y, w, 18);
        ui.sprite(Art.FISH, x + 6, y + 6);
        ui.text(t, x + 21, y + 6, GOLD, SHADE, true);
    }

    /** Скорость и полоска: заряд заноса или рывок. */
    void speed(Session s, int seat, int right, int y) {
        Kart q = s.kart(seat);
        String v = Integer.toString(Math.round(Math.abs(q.v) * 8.4F)), u = host.tr("hud.speed");
        int w = 92, x = right - w;
        ui.plate(x, y, w, 30);
        ui.title(v, x + 48 - width(v, true), y + 4, 2, q.boost > 0 ? 0xFFFFE27A : WHITE, INK);
        ui.text(u, x + w - 6 - width(u, false), y + 12, 0xFFCFC2E8, SHADE, false);
        int n = 17;
        float f = q.boost > 0 ? q.boost / 100F : q.drift != 0 ? q.charge / CHARGE[2] : q.draft / 80F * 0.5F;
        for (int i = 0; i < n; i++) {
            boolean on = i < f * n;
            int c = q.boost > 0 ? 0xFFFFB03A : q.drift != 0 ? View.SPARKS[i < n * CHARGE[0] / CHARGE[2] ? 1 : i < n * CHARGE[1] / CHARGE[2] ? 2 : 3] : 0xFFC8F0FF;
            ui.fill(x + 4 + i * 5, y + 23, 4, 4, on ? c : 0xFF4A3E6C);
        }
    }

    /** Кто за кем: столбик мордочек слева; у людей — имена. */
    void order(Session s, int[] looks, String[] names, int x, int y) {
        Race r = s.match.race;
        for (int i = 0; i < SEATS; i++) {
            Kart q = r.karts[i];
            if (!q.here) continue;
            float ry = y + rows[i] * 16;
            boolean me = s.mine(i), man = r.kinds[i] == 1;
            Spr f = Art.RFACE[Look.coat(looks[i])];
            int w = 26 + (man && !me ? Math.min(46, width(names[i], false)) + 3 : 0);
            String caught = r.mode == Mode.FISH ? Integer.toString(q.fish) : null;
            ui.fill(x, ry, w + (caught == null ? 0 : Math.max(width("00", false), width(caught, false)) + 5), 15, me ? 0xD04A3A8C : 0xA422183C);
            ui.fill(x, ry, 2, 15, View.PAINT[Look.paint(looks[i])]);
            ui.text(Integer.toString(q.place + 1), x + 4, ry + 4, q.out ? 0xFF8E82AE : PLACE[Math.min(5, q.place)], SHADE, false);
            ui.sprite(f, x + 10, Math.round(ry), q.out ? 0xFF6A6080 : WHITE);
            if (r.holder == i) ui.sprite(Art.RMODE[4], x + 27, Math.round(ry) + 1);
            else if (caught != null) ui.text(caught, x + w + 2, ry + 4, GOLD, SHADE, false);
            if (man && !me) ui.text(cut(names[i], 46, false), x + 28, ry + 4, WHITE, SHADE, false);
        }
    }

    void hint(String t, int y) {
        if (t == null) return;
        int w = width(t, true) + 18;
        boolean big = w <= 280;                                                  // слева предмет и рыбки, справа скорость
        if (!big) w = width(t, false) + 18;
        ui.plate(240 - w / 2F, y, w, 18);
        ui.center(t, 240, y + (big ? 6 : 5), WHITE, SHADE, big);
    }

    /** Опасность сзади: клубок или мышка нагоняют. */
    void danger(Session s, int seat, int y) {
        Race r = s.match.race;
        Kart q = r.karts[seat];
        if (q.out || q.done) return;
        for (Shot p : r.shots) {
            if (p.dead || p.owner == seat && p.age < 60) continue;
            float dx = p.x - q.x, dz = p.z - q.z, back = dx * sin(q.h) + dz * cos(q.h), d = (float) Math.sqrt(dx * dx + dz * dz);
            if (back < 0.5F || d > 24 || p.kind == Item.MOUSE && p.target != seat) continue;
            if (p.kind == Item.YARN && (p.x - p.x0) * dx + (p.z - p.z0) * dz > 0) continue;          // катится не к нам
            float side = Math.max(-1, Math.min(1, (dx * cos(q.h) - dz * sin(q.h)) / 6));
            boolean on = time * (d < 10 ? 9 : 5) % 1 < 0.6F;
            int x = Math.round(240 + side * 60);
            ui.plate(x - 17, y, 34, 30, on ? 0xE0D8405C : 0xB022183C);
            Spr i = Art.RITEM[icon(p.kind)];
            ui.sprite(i, x - i.w() / 2, y + 15 - i.h() / 2);
            return;
        }
    }

    /** Линии скорости по краям. */
    void rush(float t, float a, int y0, int h) {
        java.util.Random q = new java.util.Random((long) (t * 24) * 31 + y0);
        for (int i = 0; i < 15; i++) {
            double g = q.nextDouble() * Math.PI * 2;
            float c = (float) Math.cos(g), s = (float) Math.sin(g), from = 0.72F + q.nextFloat() * 0.2F, len = 0.10F + q.nextFloat() * 0.2F;
            for (int j = 0; j < 9; j++) {
                float u = from + len * j / 9F, x = 240 + c * 300 * u, y = y0 + h / 2F + s * h * 0.62F * u * 1.25F;
                if (x < 0 || x > 478 || y < y0 || y > y0 + h - 2) continue;
                ui.fill(Math.round(x), Math.round(y), j > 5 ? 2 : 1, j > 5 ? 2 : 1, alpha(WHITE, a * (0.25F + 0.07F * j)));
            }
        }
    }

    // ------------------------------------------------------------------ таблица после заезда
    void table(Match m, Session s, int[] looks, String[] names, float t) {
        Race r = m.race;
        boolean cup = m.set.mode() == Mode.CUP;
        int w = 330, h = 40 + 26 * SEATS + 26, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2 - 4;
        float in = 1 - ease(t / 0.35F);
        ui.fill(0, 0, Cam.W, Cam.H, alpha(0xFF22103C, 0.40F * (1 - in)));
        ui.oy = Math.round(in * 60);
        ui.card(x, y, w, h, PAPER);
        int c = 0xFF7C5CE0;
        ui.fill(x + 3, y + 3, w - 6, 19, c);
        ui.fill(x + 3, y + 3, w - 6, 1, mix(c, WHITE, 0.5F));
        ui.fit(cup ? host.tr("table.cup", m.round, m.rounds()) : host.tr("table"), Cam.W / 2F, y + 9, w - 20, WHITE, mix(c, 0xFF2A1040, 0.5F), true);
        float swap = cup ? ease((t - 3.0F) / 0.8F) : 0;                          // сперва места заезда, потом — кубка
        for (int i = 0; i < SEATS; i++) {
            if (m.kinds[i] == 0) continue;
            int p0 = spot(r.order, i), p1 = cup ? m.place(i) : p0;
            float show = (t - 0.35F - p0 * 0.10F) / 0.25F;
            if (show <= 0) continue;
            float py = p0 + (p1 - p0) * swap, rx = x + 8 + Math.round((1 - ease(show)) * 80), ry = y + 28 + py * 26;
            boolean me = s.mine(i);
            ui.fill(rx, ry, w - 16, 24, me ? 0xFFFFE9B0 : py % 2 < 1 ? 0xFFF3EAF6 : 0xFFFAF3EC);
            ui.fill(rx, ry, 3, 24, View.PAINT[Look.paint(looks[i])]);
            int p = Math.round(py);
            if (r.mode != Mode.TRIAL) ui.title(Integer.toString(p + 1), rx + 16, ry + 8, 1, PLACE[Math.min(5, p)], INK);        // один на время — там медаль
            ui.sprite(Art.RFACE[Look.coat(looks[i])], rx + 28, ry + 5);
            ui.text(cut(names[i], 112, true), rx + 50, ry + 8, m.kinds[i] == 1 ? 0xFF7A4A10 : INK, 0, true);
            String v = r.mode == Mode.FISH ? "×" + r.karts[i].fish : r.mode == Mode.KNOCK || r.mode == Mode.BOMB ? host.tr(p0 == 0 ? "table.win" : "table.out") : r.karts[i].done ? clock(r.karts[i].finish) : "—";
            ui.text(v, rx + (cup ? 222 : 300) - width(v, false), ry + 9, SOFT, 0, false);
            if (cup) {
                float add = ease((t - 1.6F) / 0.8F);
                String g = "+" + m.gain[i], all = Integer.toString(m.points[i] - Math.round(m.gain[i] * (1 - add)));
                if (t < 3.4F) ui.text(g, rx + 252 - width(g, true), ry + 8, 0xFF3FA85A, 0, true);
                ui.text(all, rx + 304 - width(all, true), ry + 8, 0xFFB8741A, 0, true);
            }
        }
        String go = host.tr(m.round < m.rounds() ? "table.next" : "table.end", Math.max(0, (m.t + HZ - 1) / HZ));
        ui.fit(go, Cam.W / 2F, y + h - 16, w - 24, m.skipped(s.seat) ? MUTED : SOFT, 0, false);
        ui.oy = 0;
    }

    private static final int SOFT = 0xFF8A74A8;

    private static int spot(int[] order, int seat) {
        for (int i = 0; i < SEATS; i++) if (order[i] == seat) return i;
        return SEATS - 1;
    }
}
