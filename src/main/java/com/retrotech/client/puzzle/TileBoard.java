package com.retrotech.client.puzzle;

import java.util.ArrayDeque;
import java.util.Arrays;

/** Правила «2048» без Minecraft: поле n x n, сдвиг, слияния, отмена, запись в строку. Плитка k — это число 2^k. */
final class TileBoard {
    static final int UNDO = 5, TOP = 11;

    /** Как плитка поехала: из клетки в клетку; merged — слилась с той, что уже там. */
    record Slide(int from, int to, int value, boolean merged) {}

    private record Past(byte[] cells, int score, long rng, int moves) {}

    final int n;
    final byte[] cells;
    int score, moves, undos = UNDO;
    /** Уже поздравили со звёздным котом: играем дальше. */
    boolean passed;
    private long rng;
    private final ArrayDeque<Past> past = new ArrayDeque<>();
    /** Последний ход: что куда поехало и где появилась новая плитка (−1 — нигде). */
    Slide[] slides = {};
    int born = -1, gained;

    TileBoard(int n, long seed) {
        this.n = n;
        cells = new byte[n * n];
        rng = seed * 0x9E3779B97F4A7C15L + 0x51ED270BL;
        spawn();
        spawn();
        born = -1;
    }

    private int random(int bound) {
        rng ^= rng << 13;
        rng ^= rng >>> 7;
        rng ^= rng << 17;
        if (rng == 0) rng = 88172645463325252L;
        return (int) Math.floorMod(rng >>> 16, (long) bound);
    }

    private void spawn() {
        int free = 0;
        for (byte c : cells) if (c == 0) free++;
        born = -1;
        if (free == 0) return;
        int k = random(free);
        for (int i = 0; i < cells.length; i++) if (cells[i] == 0 && k-- == 0) {
            cells[i] = (byte) (random(10) == 0 ? 2 : 1);
            born = i;
            return;
        }
    }

    /** Клетка номер k от стены в ряду line, куда сдвигают: 0 — влево, 1 — вправо, 2 — вверх, 3 — вниз. */
    private int at(int dir, int line, int k) {
        return switch (dir) {
            case 0 -> line * n + k;
            case 1 -> line * n + n - 1 - k;
            case 2 -> k * n + line;
            default -> (n - 1 - k) * n + line;
        };
    }

    boolean can(int dir) {
        for (int l = 0; l < n; l++) for (int k = 1; k < n; k++) {
            int a = cells[at(dir, l, k - 1)], b = cells[at(dir, l, k)];
            if (b != 0 && (a == 0 || a == b)) return true;
        }
        return false;
    }

    boolean stuck() {
        for (int d = 0; d < 4; d++) if (can(d)) return false;
        return true;
    }

    /** Сдвинуть; false — в эту сторону ничего не едет. */
    boolean move(int dir) {
        if (!can(dir)) return false;
        past.push(new Past(cells.clone(), score, rng, moves));
        while (past.size() > 30) past.removeLast();
        Slide[] out = new Slide[n * n];
        int m = 0;
        gained = 0;
        for (int l = 0; l < n; l++) {
            int to = 0;
            boolean fresh = false;                                  // на клетке to-1 лежит ещё не слитая плитка
            for (int k = 0; k < n; k++) {
                int from = at(dir, l, k), v = cells[from];
                if (v == 0) continue;
                cells[from] = 0;
                if (fresh && cells[at(dir, l, to - 1)] == v) {
                    int c = at(dir, l, to - 1);
                    cells[c] = (byte) (v + 1);
                    gained += 1 << v + 1;
                    fresh = false;
                    out[m++] = new Slide(from, c, v, true);
                } else {
                    int c = at(dir, l, to++);
                    cells[c] = (byte) v;
                    fresh = true;
                    out[m++] = new Slide(from, c, v, false);
                }
            }
        }
        slides = Arrays.copyOf(out, m);
        score += gained;
        moves++;
        spawn();
        return true;
    }

    boolean canUndo() {
        return undos > 0 && !past.isEmpty();
    }

    boolean undo() {
        if (!canUndo()) return false;
        Past p = past.pop();
        System.arraycopy(p.cells, 0, cells, 0, cells.length);
        score = p.score;
        rng = p.rng;
        moves = p.moves;
        undos--;
        slides = new Slide[0];
        born = -1;
        return true;
    }

    int top() {
        int t = 0;
        for (byte c : cells) t = Math.max(t, c);
        return t;
    }

    /** Подсказка: куда лучше сдвинуть (простая оценка на два хода), или −1. */
    int advise() {
        int best = -1;
        double top = -1e18;
        for (int d = 0; d < 4; d++) {
            if (!can(d)) continue;
            byte[] c = cells.clone();
            push(c, d);
            double v = 0;
            int m = 0;
            for (int i = 0; i < c.length; i++) if (c[i] == 0) {
                m++;
                c[i] = 1;
                double b = -1e15;
                for (int e = 0; e < 4; e++) {
                    byte[] q = c.clone();
                    if (push(q, e)) b = Math.max(b, value(q));
                }
                v += b;
                c[i] = 0;
            }
            v = m == 0 ? value(c) : v / m;
            if (v > top) {
                top = v;
                best = d;
            }
        }
        return best;
    }

    private boolean push(byte[] c, int dir) {
        boolean any = false;
        for (int l = 0; l < n; l++) {
            int to = 0;
            boolean fresh = false;
            for (int k = 0; k < n; k++) {
                int from = at(dir, l, k), v = c[from];
                if (v == 0) continue;
                c[from] = 0;
                int into;
                if (fresh && c[at(dir, l, to - 1)] == v) {
                    into = at(dir, l, to - 1);
                    c[into] = (byte) (v + 1);
                    fresh = false;
                } else {
                    into = at(dir, l, to++);
                    c[into] = (byte) v;
                    fresh = true;
                }
                any |= into != from;
            }
        }
        return any;
    }

    /** Чем больше пусто и чем ровнее «змейка» от угла, тем лучше. */
    private double value(byte[] c) {
        double s = 0, w = 1;
        int empty = 0;
        for (int r = n - 1; r >= 0; r--) for (int k = 0; k < n; k++) {
            int i = r * n + ((n - 1 - r) % 2 == 0 ? n - 1 - k : k);
            s += w * (1 << c[i]);
            if (c[i] == 0) empty++;
            w *= 1.55;
        }
        for (int r = 0; r < n; r++) for (int k = 0; k < n; k++) {
            int v = c[r * n + k];
            if (v == 0) continue;
            if (k + 1 < n && c[r * n + k + 1] != 0) s -= 60 * Math.abs(v - c[r * n + k + 1]);
            if (r + 1 < n && c[r * n + n + k] != 0) s -= 60 * Math.abs(v - c[r * n + n + k]);
        }
        return s + empty * 420;
    }

    // ------------------------------------------------------------------ запись
    String save() {
        StringBuilder b = new StringBuilder().append(n).append(' ').append(score).append(' ').append(moves).append(' ').append(undos).append(' ')
                .append(passed ? 1 : 0).append(' ').append(rng).append(' ');
        for (byte c : cells) b.append((char) ('a' + c));
        return b.toString();
    }

    /** Прочитать запись; null — она испорчена или не от этого поля. */
    static TileBoard load(String s, int n) {
        try {
            String[] p = s.split(" ");
            if (p.length != 7 || Integer.parseInt(p[0]) != n || p[6].length() != n * n) return null;
            TileBoard t = new TileBoard(n, 1);
            t.score = Math.max(0, Integer.parseInt(p[1]));
            t.moves = Math.max(0, Integer.parseInt(p[2]));
            t.undos = Math.max(0, Math.min(UNDO, Integer.parseInt(p[3])));
            t.passed = p[4].equals("1");
            t.rng = Long.parseLong(p[5]);
            for (int i = 0; i < n * n; i++) {
                int v = p[6].charAt(i) - 'a';
                if (v < 0 || v > 20) return null;
                t.cells[i] = (byte) v;
            }
            return t.top() == 0 ? null : t;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
