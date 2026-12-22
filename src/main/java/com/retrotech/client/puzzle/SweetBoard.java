package com.retrotech.client.puzzle;

import java.util.ArrayList;
import java.util.List;

/**
 * Правила «Сладкого ряда» без Minecraft: поле 8x8, обмены, ряды, рыбки-ракеты, торты, клубки, котята в коробках, сироп и
 * вафли. Ход делится на шаги: {@link #clear()} — съесть, что совпало, {@link #fall()} — уронить и досыпать; каждый шаг
 * рассказывает, что случилось, чтобы это можно было показать.
 */
final class SweetBoard {
    static final int N = 8, CELLS = N * N, KINDS = 6, YARN = 7;
    /** Особые сладости: рыбки вдоль ряда и столбца, торт. Клубок — отдельный вид {@link #YARN}. */
    static final int FISH_H = 1, FISH_V = 2, CAKE = 3;
    static final int POP = 0, ROW = 1, COLUMN = 2, BOOM = 3, ZAP = 4, MAKE = 5, WAKE = 6, CRACK = 7, LICK = 8, POINTS = 9;
    static final int GOAL_CATS = 0, GOAL_SYRUP = 7;                    // 1..6 — собрать сладости вида k

    /** Что случилось: когда (с от начала шага), где и что (вид сладости, очки, откуда молния). */
    record Event(int kind, int cell, float at, int a, int b) {}

    final byte[] item = new byte[CELLS], power = new byte[CELLS], box = new byte[CELLS], syrup = new byte[CELLS];
    final boolean[] hole = new boolean[CELLS];
    /** Задания: вид и сколько осталось. */
    final int[] goalKind, goalLeft, goalAll;
    int moves, score, combo, kinds;
    private long rng;
    private int swapA = -1, swapB = -1;
    /** После {@link #fall()}: на сколько клеток сладость опустилась и появилась ли она только что. */
    final int[] fell = new int[CELLS];
    final boolean[] fresh = new boolean[CELLS];
    private final float[] doomed = new float[CELLS];
    private final List<Event> events = new ArrayList<>();

    SweetBoard(SweetLevels.Level l, long seed) {
        rng = seed * 0x9E3779B97F4A7C15L + 77;
        kinds = l.kinds();
        moves = l.moves();
        goalKind = l.goalKind().clone();
        goalLeft = l.goalCount().clone();
        goalAll = l.goalCount().clone();
        for (int c = 0; c < CELLS; c++) {
            char q = l.map().charAt(c);
            hole[c] = q == '#';
            box[c] = (byte) switch (q) {
                case 'k' -> 1;
                case 'K' -> 2;
                case 'w' -> 11;
                case 'W' -> 12;
                default -> 0;
            };
            syrup[c] = (byte) (q == 's' ? 1 : q == 'S' ? 2 : 0);
        }
        do {
            for (int c = 0; c < CELLS; c++) {
                item[c] = power[c] = 0;
                if (!solid(c)) do item[c] = (byte) (1 + random(kinds)); while (completes(c));
            }
        } while (best(false) == null);
    }

    SweetBoard(SweetBoard o) {
        rng = o.rng ^ 0x5DEECE66DL;
        kinds = o.kinds;
        moves = o.moves;
        score = o.score;
        goalKind = o.goalKind;
        goalLeft = o.goalLeft.clone();
        goalAll = o.goalAll;
        System.arraycopy(o.item, 0, item, 0, CELLS);
        System.arraycopy(o.power, 0, power, 0, CELLS);
        System.arraycopy(o.box, 0, box, 0, CELLS);
        System.arraycopy(o.syrup, 0, syrup, 0, CELLS);
        System.arraycopy(o.hole, 0, hole, 0, CELLS);
    }

    int random(int bound) {
        rng ^= rng << 13;
        rng ^= rng >>> 7;
        rng ^= rng << 17;
        if (rng == 0) rng = 88172645463325252L;
        return (int) Math.floorMod(rng >>> 18, (long) bound);
    }

    /** Сладости здесь не бывает: дырка, коробка или вафля. */
    boolean solid(int c) {
        return hole[c] || box[c] != 0;
    }

    private boolean completes(int c) {
        int x = c % N, y = c / N, k = item[c];
        return x > 1 && item[c - 1] == k && item[c - 2] == k || y > 1 && item[c - N] == k && item[c - 2 * N] == k;
    }

    boolean won() {
        for (int g : goalLeft) if (g > 0) return false;
        return true;
    }

    private static boolean plain(int k) {
        return k > 0 && k <= KINDS;
    }

    // ------------------------------------------------------------------ обмен
    static boolean near(int a, int b) {
        return a >= 0 && b >= 0 && a < CELLS && b < CELLS && Math.abs(a % N - b % N) + Math.abs(a / N - b / N) == 1;
    }

    /** Сработает ли обмен. */
    boolean works(int a, int b) {
        if (!near(a, b) || item[a] == 0 || item[b] == 0 || solid(a) || solid(b)) return false;
        if (item[a] == YARN || item[b] == YARN || power[a] != 0 && power[b] != 0) return true;
        flip(a, b);
        boolean ok = lined(a) || lined(b);
        flip(a, b);
        return ok;
    }

    private void flip(int a, int b) {
        byte t = item[a];
        item[a] = item[b];
        item[b] = t;
        t = power[a];
        power[a] = power[b];
        power[b] = t;
    }

    private int run(int c, int d, int limit) {
        int n = 0, k = item[c];
        for (int q = c; n < limit && (q += d) >= 0 && q < CELLS && item[q] == k; n++) {
            if (Math.abs(d) == 1 && q / N != c / N) break;
        }
        return n;
    }

    private boolean lined(int c) {
        return plain(item[c]) && (run(c, 1, 2) + run(c, -1, 2) >= 2 || run(c, N, 2) + run(c, -N, 2) >= 2);
    }

    /** Поменять местами; дальше — {@link #clear()}. */
    void swap(int a, int b) {
        flip(a, b);
        swapA = a;
        swapB = b;
        combo = 0;
        moves--;
    }

    // ------------------------------------------------------------------ съесть
    /** Шаг: убрать совпавшее. Пустой список — ничего не совпало, ход окончен. */
    List<Event> clear() {
        events.clear();
        java.util.Arrays.fill(doomed, -1);
        int a = swapA, b = swapB;
        swapA = swapB = -1;
        if (a >= 0 && !special(a, b)) match(a, b);
        else if (a < 0) match(-1, -1);
        if (!events.isEmpty()) combo++;
        return List.copyOf(events);
    }

    /** Две особые сладости вместе или клубок; true — сработало. */
    private boolean special(int a, int b) {
        int ka = item[a], kb = item[b], pa = power[a], pb = power[b];
        if (ka == YARN && kb == YARN) {
            combo = Math.max(1, combo);
            item[a] = item[b] = 0;
            events.add(new Event(POP, a, 0, YARN, 0));
            events.add(new Event(POP, b, 0, YARN, 0));
            for (int c = 0; c < CELLS; c++) if (!hole[c]) hit(c, 0.1F + 0.05F * far(a, c), a);
            return true;
        }
        if (ka == YARN || kb == YARN) {
            int y = ka == YARN ? a : b, o = y == a ? b : a;
            yarn(y, item[o], power[o], 0);
            return true;
        }
        if (pa == 0 || pb == 0) return false;
        int x = b % N, y = b / N;
        item[a] = item[b] = 0;
        power[a] = power[b] = 0;
        events.add(new Event(POP, a, 0, ka, 0));
        events.add(new Event(POP, b, 0, kb, 0));
        lick(a, 0);
        lick(b, 0);
        if (pa == CAKE && pb == CAKE) blast(b, 2, 0);
        else if (pa == CAKE || pb == CAKE) for (int d = -1; d <= 1; d++) {
            if (y + d >= 0 && y + d < N) line((y + d) * N + x, true, 0.05F);
            if (x + d >= 0 && x + d < N) line(y * N + x + d, false, 0.05F);
        } else {
            line(b, true, 0);
            line(b, false, 0);
        }
        return true;
    }

    private static int far(int a, int b) {
        return Math.max(Math.abs(a % N - b % N), Math.abs(a / N - b / N));
    }

    private void yarn(int c, int kind, int power, float at) {
        item[c] = 0;
        events.add(new Event(POP, c, at, YARN, 0));
        lick(c, at);
        if (!plain(kind)) kind = common();
        int n = 0;
        for (int q = 0; q < CELLS; q++) {
            if (item[q] != kind || doomed[q] >= 0) continue;
            float t = at + 0.12F + 0.035F * n++;
            events.add(new Event(ZAP, q, t, kind, c));
            if (power != 0 && this.power[q] == 0) this.power[q] = (byte) (power == CAKE ? CAKE : 1 + n % 2);
            hit(q, t + 0.12F, -1);
        }
    }

    private int common() {
        int[] n = new int[KINDS + 1];
        for (int q = 0; q < CELLS; q++) if (plain(item[q]) && doomed[q] < 0) n[item[q]]++;
        int k = 1;
        for (int i = 2; i <= KINDS; i++) if (n[i] > n[k]) k = i;
        return k;
    }

    /** По клетке ударило: сладость исчезает, коробка открывается, особая — срабатывает. */
    private void hit(int c, float at, int from) {
        if (hole[c]) return;
        if (box[c] != 0) {
            if (doomed[c] >= 0) return;
            doomed[c] = at;
            crack(c, at);
            return;
        }
        if (item[c] == 0 || doomed[c] >= 0) return;
        doomed[c] = at;
        int k = item[c], p = power[c];
        if (k == YARN) {
            yarn(c, 0, 0, at);
            return;
        }
        item[c] = power[c] = 0;
        eat(c, k, at);
        fire(c, p, at);
    }

    private void fire(int c, int p, float at) {
        if (p == FISH_H) line(c, true, at + 0.04F);
        else if (p == FISH_V) line(c, false, at + 0.04F);
        else if (p == CAKE) blast(c, 1, at + 0.05F);
    }

    private void eat(int c, int k, float at) {
        events.add(new Event(POP, c, at, k, 0));
        score += 20 * Math.max(1, combo + 1);
        goal(k, 1);
        lick(c, at);
    }

    private void lick(int c, float at) {
        if (syrup[c] == 0) return;
        syrup[c]--;
        events.add(new Event(LICK, c, at, syrup[c], 0));
        score += 30;
        goal(GOAL_SYRUP, 1);
    }

    private void crack(int c, float at) {
        boolean cat = box[c] < 10;
        box[c]--;
        boolean gone = box[c] == 0 || box[c] == 10;
        if (gone) box[c] = 0;
        events.add(new Event(gone && cat ? WAKE : CRACK, c, at, cat ? 1 : 0, gone ? 1 : 0));
        score += gone ? 100 : 40;
        if (gone && cat) goal(GOAL_CATS, 1);
    }

    private void goal(int kind, int n) {
        for (int i = 0; i < goalKind.length; i++) if (goalKind[i] == kind) goalLeft[i] = Math.max(0, goalLeft[i] - n);
    }

    private void line(int c, boolean row, float at) {
        events.add(new Event(row ? ROW : COLUMN, c, at, 0, 0));
        int x = c % N, y = c / N;
        for (int i = 0; i < N; i++) {
            int q = row ? y * N + i : i * N + x;
            hit(q, at + 0.035F * Math.abs(i - (row ? x : y)), c);
        }
    }

    private void blast(int c, int r, float at) {
        events.add(new Event(BOOM, c, at, r, 0));
        int x = c % N, y = c / N;
        for (int dy = -r; dy <= r; dy++) for (int dx = -r; dx <= r; dx++)
            if (x + dx >= 0 && x + dx < N && y + dy >= 0 && y + dy < N) hit(c + dy * N + dx, at + 0.03F * Math.max(Math.abs(dx), Math.abs(dy)), c);
    }

    private void match(int a, int b) {
        int[] h = new int[CELLS], v = new int[CELLS];                 // длина ряда и столбца, в который входит клетка
        for (int c = 0; c < CELLS; c++) {
            if (!plain(item[c])) continue;
            int r = 1 + run(c, 1, N) + run(c, -1, N), s = 1 + run(c, N, N) + run(c, -N, N);
            h[c] = r >= 3 ? r : 0;
            v[c] = s >= 3 ? s : 0;
        }
        boolean[] done = new boolean[CELLS];
        List<int[]> groups = new ArrayList<>();
        for (int c = 0; c < CELLS; c++) {
            if (done[c] || h[c] == 0 && v[c] == 0) continue;
            int[] q = new int[CELLS];
            int n = 0, i = 0, k = item[c];
            q[n++] = c;
            done[c] = true;
            while (i < n) {
                int e = q[i++];
                for (int d : new int[] {1, -1, N, -N}) {
                    int f = e + d;
                    if (!near(e, f) || done[f] || item[f] != k) continue;
                    boolean along = Math.abs(d) == 1 ? h[e] > 0 && h[f] > 0 : v[e] > 0 && v[f] > 0;
                    if (!along) continue;
                    done[f] = true;
                    q[n++] = f;
                }
            }
            groups.add(java.util.Arrays.copyOf(q, n));
        }
        int[] make = new int[groups.size()], where = new int[groups.size()], kind = new int[groups.size()];
        for (int g = 0; g < make.length; g++) {
            int longest = 0, cross = -1, spot = -1, row = 0;
            for (int c : groups.get(g)) {
                longest = Math.max(longest, Math.max(h[c], v[c]));
                if (h[c] > 0 && v[c] > 0) cross = c;
                if (c == a || c == b) spot = c;
                if (h[c] == 4) row = 1;
            }
            int[] cells = groups.get(g);
            make[g] = longest >= 5 ? YARN : cross >= 0 ? CAKE : longest == 4 ? row == 1 ? FISH_H : FISH_V : 0;
            where[g] = spot >= 0 ? spot : cross >= 0 ? cross : cells[cells.length / 2];
            kind[g] = item[where[g]];
        }
        for (int g = 0; g < make.length; g++) {
            int[] cells = groups.get(g);
            int was = score;
            for (int c : cells) {                                     // коробки и вафли рядом с рядом
                for (int d : new int[] {1, -1, N, -N}) if (near(c, c + d) && box[c + d] != 0 && doomed[c + d] < 0) hit(c + d, 0.08F, c);
            }
            for (int c : cells) hit(c, 0, -1);
            int pts = score - was;
            if (pts > 0) events.add(new Event(POINTS, where[g], 0.05F, pts, combo + 1));
        }
        for (int g = 0; g < make.length; g++) {
            if (make[g] == 0 || solid(where[g])) continue;
            item[where[g]] = (byte) (make[g] == YARN ? YARN : kind[g]);
            power[where[g]] = (byte) (make[g] == YARN ? 0 : make[g]);
            events.add(new Event(MAKE, where[g], 0.1F, make[g], kind[g]));
            score += 60;
        }
    }

    /** Помощник: 0 — лапка убирает одну клетку, 1 — скалка — весь ряд, 2 — клубок кладёт клубок. */
    List<Event> boost(int kind, int c) {
        events.clear();
        java.util.Arrays.fill(doomed, -1);
        combo = 0;
        if (hole[c] || kind == 2 && (solid(c) || item[c] == 0 || item[c] == YARN)) return List.of();
        if (kind == 0) hit(c, 0.12F, -1);
        else if (kind == 1) for (int i = 0; i < N; i++) hit(c / N * N + i, 0.05F * i, -1);
        else {
            item[c] = YARN;
            power[c] = 0;
            events.add(new Event(MAKE, c, 0, YARN, 0));
        }
        if (!events.isEmpty() && kind != 2) combo = 1;
        return List.copyOf(events);
    }

    // ------------------------------------------------------------------ упасть
    /** Всё осыпается вниз, сверху и из-под коробок сыплются новые. true — что-то сдвинулось. */
    boolean fall() {
        boolean any = false;
        for (int x = 0; x < N; x++) {
            int to = N - 1;
            for (int y = N - 1; y >= -1; y--) {
                int c = y * N + x;
                if (y >= 0 && !solid(c)) {
                    fell[c] = 0;
                    fresh[c] = false;
                    if (item[c] == 0) continue;
                    int d = to * N + x;
                    if (d != c) {
                        item[d] = item[c];
                        power[d] = power[c];
                        item[c] = power[c] = 0;
                        fell[d] = to - y;
                        any = true;
                    }
                    to--;
                    continue;
                }
                int many = y < 0 ? to + 1 : 0;                          // под коробкой сладости просто появляются
                for (; to > y; to--) {                                  // верх участка: досыпать
                    int d = to * N + x;
                    item[d] = (byte) (1 + random(kinds));
                    power[d] = 0;
                    fell[d] = many;
                    fresh[d] = true;
                    any = true;
                }
                to = y - 1;
            }
        }
        return any;
    }

    // ------------------------------------------------------------------ ходы
    /** Все сладости замерли: есть ли ход? {a, b} — лучший (smart) или первый попавшийся; null — ходов нет. */
    int[] best(boolean smart) {
        int[] out = null;
        double top = -1;
        for (int c = 0; c < CELLS; c++) for (int d : new int[] {1, N}) {
            if (!near(c, c + d) || !works(c, c + d)) continue;
            if (!smart) return new int[] {c, c + d};
            SweetBoard t = new SweetBoard(this);
            t.swap(c, c + d);
            double v = t.gain(this, 1);
            if (v > top) {
                top = v;
                out = new int[] {c, c + d};
            }
        }
        return out;
    }

    /** Чем хорош ход: сыграть его шаг и сравнить задания. */
    private double gain(SweetBoard was, int steps) {
        int before = was.score;
        for (int i = 0; i < steps && !clear().isEmpty(); i++) fall();
        double v = (score - before) * 0.02;
        for (int i = 0; i < goalLeft.length; i++) v += (was.goalLeft[i] - goalLeft[i]) * (goalKind[i] == GOAL_CATS ? 40 : goalKind[i] == GOAL_SYRUP ? 12 : 5);
        for (int c = 0; c < CELLS; c++) {
            if (was.box[c] != box[c]) v += 12;
            if (item[c] == YARN) v += 9;
            else if (power[c] != 0) v += 4;
        }
        return v + (random(100)) * 0.01;
    }

    /** Ходов нет: перемешать обычные сладости так, чтобы ход нашёлся. */
    void shuffle() {
        int[] at = new int[CELLS];
        int n = 0;
        for (int c = 0; c < CELLS; c++) if (!solid(c) && plain(item[c]) && power[c] == 0) at[n++] = c;
        for (int tries = 0; ; tries++) {
            for (int i = n - 1; i > 0; i--) {
                int j = random(i + 1);
                byte t = item[at[i]];
                item[at[i]] = item[at[j]];
                item[at[j]] = t;
            }
            if (tries > 60) for (int i = 0; i < n; i++) item[at[i]] = (byte) (1 + random(kinds));
            boolean bad = false;
            for (int c = 0; c < CELLS && !bad; c++) bad = lined(c);
            if (!bad && best(false) != null || tries > 3000) return;
        }
    }

    /** «Сладкий парад»: оставшийся ход превращает случайную сладость в рыбку; возвращает её клетку или −1. */
    int treat() {
        if (moves <= 0) return -1;
        moves--;
        for (int i = 0; i < 200; i++) {
            int c = random(CELLS);
            if (solid(c) || !plain(item[c]) || power[c] != 0) continue;
            power[c] = (byte) (1 + random(2));
            score += 120;
            return c;
        }
        return -1;
    }

    /** Взорвать все особые сладости разом; пусто — их нет. */
    List<Event> parade() {
        events.clear();
        java.util.Arrays.fill(doomed, -1);
        combo = Math.max(1, combo);
        int n = 0;
        for (int c = 0; c < CELLS; c++) if (power[c] != 0 || item[c] == YARN) hit(c, 0.07F * n++, -1);
        return List.copyOf(events);
    }

    // ------------------------------------------------------------------ запись
    String save() {
        StringBuilder b = new StringBuilder().append(moves).append(' ').append(score).append(' ').append(rng).append(' ');
        for (int c = 0; c < CELLS; c++) b.append((char) ('A' + item[c] + power[c] * 8)).append((char) ('A' + box[c])).append((char) ('A' + syrup[c]));
        for (int g : goalLeft) b.append(' ').append(g);
        return b.toString();
    }

    boolean load(String s) {
        try {
            String[] p = s.split(" ");
            if (p.length != 4 + goalLeft.length || p[3].length() != CELLS * 3) return false;
            byte[] it = new byte[CELLS], pw = new byte[CELLS], bx = new byte[CELLS], sy = new byte[CELLS];
            for (int c = 0; c < CELLS; c++) {
                int q = p[3].charAt(c * 3) - 'A';
                it[c] = (byte) (q & 7);
                pw[c] = (byte) (q >> 3);
                bx[c] = (byte) (p[3].charAt(c * 3 + 1) - 'A');
                sy[c] = (byte) (p[3].charAt(c * 3 + 2) - 'A');
                boolean none = hole[c] || bx[c] != 0;
                if (none != (it[c] == 0) || pw[c] > 3 || bx[c] < 0 || bx[c] > 12 || sy[c] < 0 || sy[c] > 2) return false;
            }
            int[] g = new int[goalLeft.length];
            for (int i = 0; i < g.length; i++) g[i] = Math.max(0, Integer.parseInt(p[4 + i]));
            moves = Math.max(0, Integer.parseInt(p[0]));
            score = Math.max(0, Integer.parseInt(p[1]));
            rng = Long.parseLong(p[2]);
            System.arraycopy(it, 0, item, 0, CELLS);
            System.arraycopy(pw, 0, power, 0, CELLS);
            System.arraycopy(bx, 0, box, 0, CELLS);
            System.arraycopy(sy, 0, syrup, 0, CELLS);
            System.arraycopy(g, 0, goalLeft, 0, g.length);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
