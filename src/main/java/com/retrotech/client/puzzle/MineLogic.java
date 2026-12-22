package com.retrotech.client.puzzle;

import java.util.Arrays;
import java.util.Random;
import java.util.function.BooleanSupplier;

/**
 * Голова сапёра (без классов Minecraft): раскладывает мины так, чтобы поле решалось без угадываний, и находит ход для
 * подсказки. Рассуждает как человек: «вокруг цифры всё найдено», «сравни две соседние цифры», «посчитай остаток»;
 * если логика кончилась — точно считает вероятности.
 */
public final class MineLogic {
    /** Почему клетка безопасна (для подсказки). */
    public static final int FOUND = 0, PAIR = 1, REST = 2, CASES = 3, RISK = 4, FEEL = 5, WRONG_FLAG = 6, START = 7;

    /** Подсказка: клетка, причина, опорные цифры (a, b или −1), найденные по пути мины, риск в процентах. */
    public record Hint(int cell, int why, int a, int b, int[] mines, int risk) {}

    private static final int UNKNOWN = 0, MINE = 1, SAFE = 2, OPEN = 3;
    /** SHIFT[(dy+2)*5+dx+2][mask] — маска соседей клетки, стоящей на (dx, dy), в сетке 3x3 исходной клетки. */
    private static final int[][] SHIFT = new int[25][512];

    static {
        for (int dy = -2; dy <= 2; dy++)
            for (int dx = -2; dx <= 2; dx++)
                for (int m = 0; m < 512; m++) {
                    int out = 0;
                    for (int b = 0; b < 9; b++) {
                        if ((m >> b & 1) == 0) continue;
                        int x = b % 3 + dx, y = b / 3 + dy;
                        if (x >= 0 && y >= 0 && x < 3 && y < 3) out |= 1 << y * 3 + x;
                    }
                    SHIFT[(dy + 2) * 5 + dx + 2][m] = out;
                }
    }

    private final int w, h, n, total;
    private final byte[] know, near;
    private final int[] mask, left, queue, stack;
    private final boolean[] queued;
    private int qHead, qTail, opened, minesKnown, unknown;
    private boolean[] truth;
    // для подсказки: как доказана каждая клетка
    private int[] why, srcA, srcB;
    private int firstSafe = -1;

    public MineLogic(int w, int h, int total) {
        this.w = w;
        this.h = h;
        this.n = w * h;
        this.total = total;
        know = new byte[n];
        near = new byte[n];
        mask = new int[n];
        left = new int[n];
        queue = new int[n + 1];
        stack = new int[n * 9 + 9];
        queued = new boolean[n];
    }

    /** Сколько мин вокруг каждой клетки. */
    public static byte[] near(boolean[] mine, int w, int h) {
        byte[] out = new byte[w * h];
        for (int c = 0; c < mine.length; c++) {
            if (!mine[c]) continue;
            int x = c % w, y = c / w;
            for (int yy = Math.max(0, y - 1); yy <= Math.min(h - 1, y + 1); yy++)
                for (int xx = Math.max(0, x - 1); xx <= Math.min(w - 1, x + 1); xx++) if (yy != y || xx != x) out[yy * w + xx]++;
        }
        return out;
    }

    // ------------------------------------------------------------------ знания о поле
    private void clear() {
        Arrays.fill(know, (byte) UNKNOWN);
        Arrays.fill(queued, false);
        qHead = qTail = opened = minesKnown = 0;
        unknown = n;
        firstSafe = -1;
        for (int c = 0; c < n; c++) {
            int x = c % w, y = c / w, m = 0;
            for (int b = 0; b < 9; b++) {
                int xx = x + b % 3 - 1, yy = y + b / 3 - 1;
                if (b != 4 && xx >= 0 && yy >= 0 && xx < w && yy < h) m |= 1 << b;
            }
            mask[c] = m;
            left[c] = 0;
        }
    }

    private void push(int c) {
        if (queued[c]) return;
        queued[c] = true;
        queue[qTail] = c;
        qTail = (qTail + 1) % queue.length;
    }

    /** Клетка больше не загадка: убрать её из окрестностей соседей. */
    private void settle(int c, boolean mine) {
        unknown--;
        int x = c % w, y = c / w;
        for (int b = 0; b < 9; b++) {
            int xx = x + b % 3 - 1, yy = y + b / 3 - 1;
            if (b == 4 || xx < 0 || yy < 0 || xx >= w || yy >= h) continue;
            int v = yy * w + xx;
            mask[v] &= ~(1 << 8 - b);
            if (mine) left[v]--;
            if (know[v] == OPEN) push(v);
        }
    }

    private void markMine(int c, int reason, int a, int b) {
        if (know[c] != UNKNOWN) return;
        know[c] = MINE;
        minesKnown++;
        note(c, reason, a, b);
        settle(c, true);
    }

    private void markSafe(int c, int reason, int a, int b) {
        if (know[c] != UNKNOWN) return;
        note(c, reason, a, b);
        if (truth == null) {                                     // подсказка: клетку не открываем, только помним
            know[c] = SAFE;
            if (firstSafe < 0) firstSafe = c;
            settle(c, false);
        } else open(c);
    }

    private void note(int c, int reason, int a, int b) {
        if (why == null) return;
        why[c] = reason;
        srcA[c] = a;
        srcB[c] = b;
    }

    private void open(int start) {
        int sp = 0;
        stack[sp++] = start;
        while (sp > 0) {
            int c = stack[--sp];
            if (know[c] != UNKNOWN) continue;
            know[c] = OPEN;
            opened++;
            left[c] += near[c];
            settle(c, false);
            push(c);
            if (near[c] != 0) continue;
            int x = c % w, y = c / w;
            for (int yy = Math.max(0, y - 1); yy <= Math.min(h - 1, y + 1); yy++)
                for (int xx = Math.max(0, x - 1); xx <= Math.min(w - 1, x + 1); xx++) if (know[yy * w + xx] == UNKNOWN) stack[sp++] = yy * w + xx;
        }
    }

    // ------------------------------------------------------------------ рассуждения
    private void all(int c, int bits, boolean mine, int reason, int a, int b) {
        int x = c % w - 1, y = c / w - 1;
        for (; bits != 0; bits &= bits - 1) {
            int k = Integer.numberOfTrailingZeros(bits), v = (y + k / 3) * w + x + k % 3;
            if (mine) markMine(v, reason, a, b);
            else markSafe(v, reason, a, b);
        }
    }

    private void think(int c) {
        int m = mask[c];
        if (m == 0) return;
        if (left[c] == 0) {
            all(c, m, false, FOUND, c, -1);
            return;
        }
        if (left[c] == Integer.bitCount(m)) {
            all(c, m, true, FOUND, c, -1);
            return;
        }
        int x = c % w, y = c / w;
        for (int dy = -2; dy <= 2; dy++)
            for (int dx = -2; dx <= 2; dx++) {
                int xx = x + dx, yy = y + dy;
                if (dx == 0 && dy == 0 || xx < 0 || yy < 0 || xx >= w || yy >= h) continue;
                int d = yy * w + xx;
                if (know[d] != OPEN || mask[d] == 0) continue;
                m = mask[c];
                if (m == 0) return;
                int common = SHIFT[(dy + 2) * 5 + dx + 2][mask[d]] & m;
                if (common == 0) continue;
                int onlyC = m & ~common, k = Integer.bitCount(common), oc = m == common ? 0 : Integer.bitCount(onlyC), od = Integer.bitCount(mask[d]) - k;
                int a = left[c], b = left[d];
                int min = Math.max(0, Math.max(a - oc, b - od)), max = Math.min(k, Math.min(a, b));
                int onlyD = od == 0 ? 0 : mask[d] & ~SHIFT[(2 - dy) * 5 + 2 - dx][m];
                if (oc > 0 && a - max == oc) all(c, onlyC, true, PAIR, c, d);
                else if (oc > 0 && a - min == 0) all(c, onlyC, false, PAIR, c, d);
                if (od > 0 && b - max == od) all(d, onlyD, true, PAIR, d, c);
                else if (od > 0 && b - min == 0) all(d, onlyD, false, PAIR, d, c);
            }
    }

    /** Общий счёт мин и маленький перебор в самом конце. */
    private boolean rest() {
        int rem = total - minesKnown;
        if (unknown == 0) return false;
        if (rem == 0 || rem == unknown) {
            for (int c = 0; c < n; c++)
                if (know[c] == UNKNOWN) {
                    if (rem == 0) markSafe(c, REST, -1, -1);
                    else markMine(c, REST, -1, -1);
                }
            return true;
        }
        if (unknown > 12) return false;
        int[] cells = new int[unknown];
        int u = 0;
        for (int c = 0; c < n; c++) if (know[c] == UNKNOWN) cells[u++] = c;
        // ограничения: биты клеток и сколько в них мин
        int[] cm = new int[n], cl = new int[n];
        int cn = 0;
        for (int c = 0; c < n; c++) {
            if (know[c] != OPEN || mask[c] == 0) continue;
            int bits = 0;
            for (int i = 0; i < u; i++) if (Math.abs(cells[i] % w - c % w) <= 1 && Math.abs(cells[i] / w - c / w) <= 1) bits |= 1 << i;
            cm[cn] = bits;
            cl[cn++] = left[c];
        }
        int and = -1, or = 0;
        next:
        for (int s = 0; s < 1 << u; s++) {
            if (Integer.bitCount(s) != rem) continue;
            for (int i = 0; i < cn; i++) if (Integer.bitCount(s & cm[i]) != cl[i]) continue next;
            and &= s;
            or |= s;
        }
        boolean any = false;
        for (int i = 0; i < u; i++) {
            if ((or >> i & 1) == 0) markSafe(cells[i], CASES, -1, -1);
            else if ((and >> i & 1) == 1) markMine(cells[i], CASES, -1, -1);
            else continue;
            any = true;
        }
        return any;
    }

    private void run() {
        do {
            while (qHead != qTail) {
                int c = queue[qHead];
                qHead = (qHead + 1) % queue.length;
                queued[c] = false;
                think(c);
                if (truth == null && firstSafe >= 0) return;
            }
        } while (rest() && (truth != null || firstSafe < 0));
    }

    /** Пройти поле одной логикой с клетки start; сколько клеток открылось. */
    private int play(boolean[] mine, byte[] nr, int start) {
        clear();
        truth = mine;
        System.arraycopy(nr, 0, near, 0, n);
        open(start);
        run();
        return opened;
    }

    /** Решается ли поле без угадываний с этой клетки. */
    public boolean fair(boolean[] mine, int start) {
        return play(mine, near(mine, w, h), start) == n - total;
    }

    // ------------------------------------------------------------------ раскладка мин
    /**
     * Мины так, чтобы вокруг start было пусто. fair — чтобы поле решалось без угадываний: берём случайную раскладку и
     * чиним места, где логика застряла, перекладывая там мины. stop — пора заканчивать (вернётся лучшее, что есть).
     */
    public boolean[] make(int start, Random rnd, boolean fair, BooleanSupplier stop) {
        boolean[] free = new boolean[n];                         // сюда мины не кладём
        int sx = start % w, sy = start / w, freeN = 0;
        for (int c = 0; c < n; c++) {
            boolean zone = Math.abs(c % w - sx) <= 1 && Math.abs(c / w - sy) <= 1;
            free[c] = zone && (n - 9 >= total || c == start);
            if (free[c]) freeN++;
        }
        boolean[] best = null;
        int bestGot = -1;
        for (int attempt = 0; attempt < 40; attempt++) {
            boolean[] mine = new boolean[n];
            for (int k = Math.min(total, n - freeN); k > 0; ) {
                int c = rnd.nextInt(n);
                if (!mine[c] && !free[c]) {
                    mine[c] = true;
                    k--;
                }
            }
            if (!fair) return mine;
            byte[] nr = near(mine, w, h);
            int got = play(mine, nr, start), goal = n - total;
            int[] edge = new int[n], deep = new int[n];
            for (int tries = 0; got < goal && tries < 1500; tries++) {
                if (got > bestGot) {
                    bestGot = got;
                    best = mine.clone();
                }
                if ((tries & 15) == 15 && stop.getAsBoolean()) return best;
                int en = 0, dn = 0;
                for (int c = 0; c < n; c++) {
                    if (know[c] != UNKNOWN || free[c]) continue;
                    if (touchesOpen(c)) edge[en++] = c;
                    else deep[dn++] = c;
                }
                if (en == 0) {                                   // за сплошной стеной мин: пробиваем её
                    for (int c = 0; c < n; c++) if (know[c] == MINE && touchesUnknown(c)) edge[en++] = c;
                    if (en == 0) break;
                }
                int a = edge[rnd.nextInt(en)], b = -1;
                for (int k = 0; k < 60 && b < 0; k++) {
                    int c = dn > 0 && k < 40 ? deep[rnd.nextInt(dn)] : rnd.nextInt(n);
                    if (c != a && !free[c] && mine[c] != mine[a]) b = c;
                }
                if (b < 0) break;
                swap(mine, nr, a, b);
                int now = play(mine, nr, start);
                if (now >= got || rnd.nextInt(24) == 0) got = now;
                else {
                    swap(mine, nr, a, b);
                    play(mine, nr, start);
                }
            }
            if (got == goal) return mine;
        }
        return best;
    }

    private boolean touchesOpen(int c) {
        return touches(c, OPEN);
    }

    private boolean touchesUnknown(int c) {
        return touches(c, UNKNOWN);
    }

    private boolean touches(int c, int what) {
        int x = c % w, y = c / w;
        for (int yy = Math.max(0, y - 1); yy <= Math.min(h - 1, y + 1); yy++)
            for (int xx = Math.max(0, x - 1); xx <= Math.min(w - 1, x + 1); xx++) if (know[yy * w + xx] == what) return true;
        return false;
    }

    private void swap(boolean[] mine, byte[] nr, int a, int b) {
        move(mine, nr, a);
        move(mine, nr, b);
    }

    private void move(boolean[] mine, byte[] nr, int c) {
        mine[c] = !mine[c];
        int d = mine[c] ? 1 : -1, x = c % w, y = c / w;
        for (int yy = Math.max(0, y - 1); yy <= Math.min(h - 1, y + 1); yy++)
            for (int xx = Math.max(0, x - 1); xx <= Math.min(w - 1, x + 1); xx++) if (yy != y || xx != x) nr[yy * w + xx] += d;
    }

    // ------------------------------------------------------------------ подсказка
    /**
     * Лучший ход по тому, что видно игроку: openNear[c] — цифра открытой клетки или −1. mine — где мины на самом деле
     * (только чтобы не обмануть, если перебор слишком велик).
     */
    public Hint hint(byte[] openNear, boolean[] mine) {
        clear();
        truth = null;
        why = new int[n];
        srcA = new int[n];
        srcB = new int[n];
        for (int c = 0; c < n; c++) {
            if (openNear[c] < 0) continue;
            know[c] = OPEN;
            near[c] = openNear[c];
            left[c] += openNear[c];
        }
        for (int c = 0; c < n; c++) if (know[c] == OPEN) {
            settle(c, false);
            push(c);
        }
        run();
        if (firstSafe >= 0) return new Hint(firstSafe, why[firstSafe], srcA[firstSafe], srcB[firstSafe], related(firstSafe), 0);
        double[] p = chances();
        if (p == null) {                                         // слишком много вариантов — просто показать чистую клетку у края
            int pick = -1;
            for (int c = 0; c < n; c++) if (know[c] == UNKNOWN && !mine[c] && (pick < 0 || touchesOpen(c) && !touchesOpen(pick))) pick = c;
            return pick < 0 ? null : new Hint(pick, FEEL, -1, -1, new int[0], 0);
        }
        int pick = -1;
        for (int c = 0; c < n; c++) {
            if (know[c] != UNKNOWN) continue;
            if (pick < 0 || p[c] < p[pick] - 1e-9 || Math.abs(p[c] - p[pick]) < 1e-9 && touchesOpen(c) && !touchesOpen(pick)) pick = c;
        }
        if (pick < 0) return null;
        return p[pick] < 1e-9 ? new Hint(pick, CASES, -1, -1, new int[0], 0)
                : new Hint(pick, RISK, -1, -1, new int[0], Math.max(1, (int) Math.round(p[pick] * 100)));
    }

    /** Мины у опорных цифр, до которых дошли рассуждением: их подсветим вместе с подсказкой. */
    private int[] related(int cell) {
        int[] out = new int[16];
        int k = 0;
        for (int c = 0; c < n && k < out.length; c++) {
            if (know[c] != MINE) continue;
            if (nextTo(c, srcA[cell]) || nextTo(c, srcB[cell])) out[k++] = c;
        }
        return Arrays.copyOf(out, k);
    }

    private boolean nextTo(int a, int b) {
        return b >= 0 && Math.abs(a % w - b % w) <= 1 && Math.abs(a / w - b / w) <= 1;
    }

    // ------------------------------------------------------------------ вероятности
    private int nodes;

    /** Точный шанс мины в каждой неизвестной клетке или null, если вариантов слишком много. */
    double[] chances() {
        int[] comp = new int[n], cells = new int[n];
        Arrays.fill(comp, -1);
        int far = 0, comps = 0;
        for (int c = 0; c < n; c++) if (know[c] == UNKNOWN && !touchesOpen(c)) far++;
        // острова: клетки, связанные общими цифрами
        java.util.List<int[]> islands = new java.util.ArrayList<>();
        for (int s = 0; s < n; s++) {
            if (know[s] != UNKNOWN || comp[s] >= 0 || !touchesOpen(s)) continue;
            int k = 0;
            cells[k++] = s;
            comp[s] = comps;
            for (int i = 0; i < k; i++) {
                int c = cells[i], x = c % w, y = c / w;
                for (int yy = Math.max(0, y - 1); yy <= Math.min(h - 1, y + 1); yy++)
                    for (int xx = Math.max(0, x - 1); xx <= Math.min(w - 1, x + 1); xx++) {
                        int d = yy * w + xx;
                        if (know[d] != OPEN) continue;
                        for (int m = mask[d]; m != 0; m &= m - 1) {
                            int b = Integer.numberOfTrailingZeros(m), v = (yy + b / 3 - 1) * w + xx + b % 3 - 1;
                            if (comp[v] < 0) {
                                comp[v] = comps;
                                cells[k++] = v;
                            }
                        }
                    }
            }
            islands.add(Arrays.copyOf(cells, k));
            comps++;
        }
        nodes = 0;
        int rem = total - minesKnown;
        double[][] ways = new double[comps][];
        double[][][] cellWays = new double[comps][][];
        for (int i = 0; i < comps; i++) {
            int[] isl = islands.get(i);
            ways[i] = new double[isl.length + 1];
            cellWays[i] = new double[isl.length][isl.length + 1];
            if (!count(isl, ways[i], cellWays[i])) return null;
        }
        // склеиваем острова: сколько способов набрать k мин на всех, кроме одного / на всех
        double[] pre = {1};
        for (double[] v : ways) pre = conv(pre, v);
        double all = 0, farMines = 0;
        for (int k = 0; k < pre.length; k++) {
            if (pre[k] == 0 || rem - k < 0 || rem - k > far) continue;
            double t = pre[k] * comb(far, rem - k);
            all += t;
            if (far > 0) farMines += t * (rem - k) / far;
        }
        double[] out = new double[n];
        if (all <= 0) return null;
        for (int c = 0; c < n; c++) if (know[c] == UNKNOWN && comp[c] < 0) out[c] = farMines / all;
        for (int i = 0; i < comps; i++) {
            double[] others = {1};
            for (int j = 0; j < comps; j++) if (j != i) others = conv(others, ways[j]);
            int[] isl = islands.get(i);
            for (int q = 0; q < isl.length; q++) {
                double sum = 0;
                for (int a = 0; a < cellWays[i][q].length; a++) {
                    if (cellWays[i][q][a] == 0) continue;
                    for (int b = 0; b < others.length; b++) {
                        int r = rem - a - b;
                        if (others[b] != 0 && r >= 0 && r <= far) sum += cellWays[i][q][a] * others[b] * comb(far, r);
                    }
                }
                out[isl[q]] = sum / all;
            }
        }
        return out;
    }

    private static double[] conv(double[] a, double[] b) {
        double[] out = new double[a.length + b.length - 1];
        for (int i = 0; i < a.length; i++) if (a[i] != 0) for (int j = 0; j < b.length; j++) out[i + j] += a[i] * b[j];
        return out;
    }

    /** Число сочетаний, приведённое к общему масштабу (дальше важны только отношения). */
    private static double comb(int n, int k) {
        double r = 0;
        for (int i = 1; i <= k; i++) r += Math.log(n - k + i) - Math.log(i);
        return Math.exp(r - n * 0.45);
    }

    private boolean count(int[] isl, double[] ways, double[][] cellWays) {
        int[] rules = new int[n];
        int rn = 0;
        for (int d = 0; d < n; d++) {
            if (know[d] != OPEN || mask[d] == 0) continue;
            int b = Integer.numberOfTrailingZeros(mask[d]), v = (d / w + b / 3 - 1) * w + d % w + b % 3 - 1;
            for (int c : isl) if (c == v) {
                rules[rn++] = d;
                break;
            }
        }
        int[] need = new int[rn], open = new int[rn];
        int[][] of = new int[isl.length][];
        for (int r = 0; r < rn; r++) {
            need[r] = left[rules[r]];
            open[r] = Integer.bitCount(mask[rules[r]]);
        }
        int[] tmp = new int[8];
        for (int q = 0; q < isl.length; q++) {
            int k = 0;
            for (int r = 0; r < rn; r++) if (nextTo(isl[q], rules[r])) tmp[k++] = r;
            of[q] = Arrays.copyOf(tmp, k);
        }
        return search(0, 0, isl.length, of, need, open, new boolean[isl.length], ways, cellWays);
    }

    private boolean search(int q, int used, int size, int[][] of, int[] need, int[] open, boolean[] set, double[] ways, double[][] cellWays) {
        if (++nodes > 400_000) return false;
        if (q == size) {
            ways[used]++;
            for (int i = 0; i < size; i++) if (set[i]) cellWays[i][used]++;
            return true;
        }
        for (int v = 0; v < 2; v++) {
            boolean ok = true;
            for (int r : of[q]) {
                open[r]--;
                need[r] -= v;
                if (need[r] < 0 || need[r] > open[r]) ok = false;
            }
            set[q] = v == 1;
            boolean fine = !ok || search(q + 1, used + v, size, of, need, open, set, ways, cellWays);
            for (int r : of[q]) {
                open[r]++;
                need[r] += v;
            }
            if (!fine) return false;
        }
        set[q] = false;
        return true;
    }
}
