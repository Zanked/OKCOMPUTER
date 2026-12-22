package com.retrotech.client.puzzle;

import java.util.Arrays;
import java.util.Random;
import java.util.function.BooleanSupplier;

/**
 * Голова судоку (без классов Minecraft): собирает задачи с единственным решением, оценивает их человеческими приёмами и
 * объясняет следующий ход. Кандидаты клетки — биты 1..9 (бит 0 — единица).
 */
public final class SudokuLogic {
    /** Приёмы по возрастанию сложности. */
    public static final int NAKED_SINGLE = 0, HIDDEN_BOX = 1, HIDDEN_ROW = 2, HIDDEN_COL = 3, LOCKED = 4, NAKED_PAIR = 5, HIDDEN_PAIR = 6,
            NAKED_TRIPLE = 7, HIDDEN_TRIPLE = 8, X_WING = 9, XY_WING = 10, MISTAKE = 11, LUCK = 12;

    public static final int EASY = 0, MEDIUM = 1, HARD = 2, EXPERT = 3;
    static final int ALL = 511;

    /** 27 домов: 0–8 строки, 9–17 столбцы, 18–26 квадраты. */
    static final int[][] UNIT = new int[27][9];
    static final int[][] PEER = new int[81][20];

    static {
        for (int i = 0; i < 9; i++)
            for (int k = 0; k < 9; k++) {
                UNIT[i][k] = i * 9 + k;
                UNIT[9 + i][k] = k * 9 + i;
                UNIT[18 + i][k] = (i / 3 * 3 + k / 3) * 9 + i % 3 * 3 + k % 3;
            }
        for (int c = 0; c < 81; c++) {
            int k = 0;
            for (int d = 0; d < 81; d++) if (d != c && sees(c, d)) PEER[c][k++] = d;
        }
    }

    public static boolean sees(int a, int b) {
        return a / 9 == b / 9 || a % 9 == b % 9 || box(a) == box(b);
    }

    public static int box(int c) {
        return c / 27 * 3 + c % 9 / 3;
    }

    /** Задача: данные цифры и решение. */
    public record Puzzle(byte[] given, byte[] solution, int level) {}

    /**
     * Подсказка: в cell ставится digit. tech — приём, который к этому привёл; look — опорные клетки, unit — дом (или −1),
     * digits — цифры приёма (для пар и троек).
     */
    public record Hint(int cell, int digit, int tech, int[] look, int unit, int digits) {}

    // ------------------------------------------------------------------ быстрый решатель
    private final int[] row = new int[9], col = new int[9], bx = new int[9];
    private final byte[] g = new byte[81], found = new byte[81];
    private int solutions, limit;
    private Random shuffle;

    /** Сколько решений (не больше limit). Первое найденное остаётся в {@link #solution()}. */
    public int count(byte[] given, int limit) {
        return solve(given, limit, null);
    }

    byte[] solution() {
        return found.clone();
    }

    private int solve(byte[] given, int limit, Random rnd) {
        Arrays.fill(row, ALL);
        Arrays.fill(col, ALL);
        Arrays.fill(bx, ALL);
        this.limit = limit;
        shuffle = rnd;
        solutions = 0;
        for (int c = 0; c < 81; c++) {
            g[c] = given[c];
            if (g[c] == 0) continue;
            int b = 1 << g[c] - 1;
            if ((row[c / 9] & col[c % 9] & bx[box(c)] & b) == 0) return 0;
            row[c / 9] ^= b;
            col[c % 9] ^= b;
            bx[box(c)] ^= b;
        }
        dive();
        return solutions;
    }

    private void dive() {
        int best = -1, bm = 0, bc = 10;
        for (int c = 0; c < 81 && bc > 1; c++) {
            if (g[c] != 0) continue;
            int m = row[c / 9] & col[c % 9] & bx[box(c)], k = Integer.bitCount(m);
            if (k < bc) {
                if (k == 0) return;
                best = c;
                bm = m;
                bc = k;
            }
        }
        if (best < 0) {
            if (solutions++ == 0) System.arraycopy(g, 0, found, 0, 81);
            return;
        }
        int r = best / 9, cc = best % 9, x = box(best);
        while (bm != 0 && solutions < limit) {
            int b = bm & -bm;
            if (shuffle != null) for (int skip = shuffle.nextInt(Integer.bitCount(bm)), m = bm; skip >= 0; skip--, m &= m - 1) b = m & -m;
            bm ^= b;
            g[best] = (byte) (Integer.numberOfTrailingZeros(b) + 1);
            row[r] ^= b;
            col[cc] ^= b;
            bx[x] ^= b;
            dive();
            row[r] ^= b;
            col[cc] ^= b;
            bx[x] ^= b;
        }
        g[best] = 0;
    }

    // ------------------------------------------------------------------ новая задача
    private static final int[] CLUES = {40, 33, 28, 24};

    /** Собрать задачу уровня level. stop — пора заканчивать: отдать самую близкую по сложности. */
    public Puzzle make(int level, Random rnd, BooleanSupplier stop) {
        Puzzle best = null;
        int bestMiss = 99;
        for (int tries = 0; tries < 400; tries++) {
            solve(new byte[81], 1, rnd);
            byte[] sol = found.clone(), q = sol.clone();
            int[] order = new int[41];
            for (int i = 0; i < 41; i++) order[i] = i;
            for (int i = 40; i > 0; i--) {
                int j = rnd.nextInt(i + 1), t = order[i];
                order[i] = order[j];
                order[j] = t;
            }
            int clues = 81, want = CLUES[level] + rnd.nextInt(level == EASY ? 4 : 3);
            for (int c : order) {                                // узор симметричный: клетки уходят парами
                if (clues <= want) break;
                byte a = q[c], b = q[80 - c];
                q[c] = q[80 - c] = 0;
                if (count(q, 2) == 1) clues -= c == 40 ? 1 : 2;
                else {
                    q[c] = a;
                    q[80 - c] = b;
                }
            }
            int hard = grade(q), miss = miss(level, hard, clues);
            if (miss < bestMiss) {
                bestMiss = miss;
                best = new Puzzle(q, sol, level);
            }
            if (miss == 0 || best != null && stop.getAsBoolean()) break;
        }
        return best;
    }

    /** Насколько задача не подходит уровню: 0 — в самый раз. */
    private static int miss(int level, int hard, int clues) {
        if (hard < 0) return 20;                                 // без перебора не решить — такие не даём
        return switch (level) {
            case EASY -> hard > HIDDEN_COL ? hard : 0;
            case MEDIUM -> hard > LOCKED ? hard : Math.max(0, clues - 36);
            case HARD -> hard < LOCKED ? 5 : hard > HIDDEN_TRIPLE ? hard - HIDDEN_TRIPLE : 0;
            default -> hard >= X_WING ? 0 : X_WING - hard;
        };
    }

    // ------------------------------------------------------------------ человеческие приёмы
    private final int[] cand = new int[81];
    private final byte[] v = new byte[81];
    private int tech, unit, digits;
    private int[] look;

    /** Самый сложный приём, нужный для решения, или −1, если приёмов не хватает. */
    public int grade(byte[] given) {
        load(given);
        int max = 0;
        while (true) {
            int c = single(false);
            if (c == -2) return max;
            if (c >= 0) {
                max = Math.max(max, tech);
                place(c, digits);
                continue;
            }
            if (!eliminate()) return -1;
            max = Math.max(max, tech);
        }
    }

    private void load(byte[] from) {
        System.arraycopy(from, 0, v, 0, 81);
        for (int c = 0; c < 81; c++) {
            int m = ALL;
            if (v[c] != 0) m = 0;
            else for (int p : PEER[c]) if (v[p] != 0) m &= ~(1 << v[p] - 1);
            cand[c] = m;
        }
    }

    private void place(int c, int digit) {
        v[c] = (byte) digit;
        cand[c] = 0;
        for (int p : PEER[c]) cand[p] &= ~(1 << digit - 1);
    }

    /**
     * Клетка, куда можно поставить цифру прямо сейчас (цифра — в digits, приём — в tech). −1 — нет такой, −2 — всё решено.
     * easy — сначала искать то, что человеку заметнее: место для цифры в квадрате, потом в строке и столбце.
     */
    private int single(boolean explain) {
        boolean empty = false;
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k < 27; k++) {
                int u = (k + 18) % 27;                           // сначала квадраты
                for (int d = 1; d <= 9; d++) {
                    int b = 1 << d - 1, at = -1, n = 0;
                    for (int c : UNIT[u]) if ((cand[c] & b) != 0) {
                        at = c;
                        n++;
                    }
                    if (n != 1) continue;
                    if (pass == 0 && Integer.bitCount(cand[at]) == 1 && u < 18) continue;
                    tech = u >= 18 ? HIDDEN_BOX : u < 9 ? HIDDEN_ROW : HIDDEN_COL;
                    unit = u;
                    digits = d;
                    if (explain) look = blockers(at, u, d);
                    return at;
                }
            }
            for (int c = 0; c < 81; c++) {
                if (v[c] != 0) continue;
                empty = true;
                if (Integer.bitCount(cand[c]) != 1) continue;
                tech = NAKED_SINGLE;
                unit = -1;
                digits = Integer.numberOfTrailingZeros(cand[c]) + 1;
                if (explain) look = witnesses(c, digits);
                return c;
            }
            if (!empty) return -2;
        }
        return -1;
    }

    /** Цифры d, из-за которых в доме u осталось одно место. */
    private int[] blockers(int at, int u, int d) {
        int[] out = new int[9];
        int k = 0;
        for (int c = 0; c < 81 && k < 9; c++) {
            if (v[c] != d) continue;
            boolean useful = false;
            for (int m : UNIT[u]) if (m != at && v[m] == 0 && sees(c, m)) useful = true;
            if (useful) out[k++] = c;
        }
        return Arrays.copyOf(out, k);
    }

    /** По одной клетке на каждую из восьми цифр, которые уже видны из c. */
    private int[] witnesses(int c, int d) {
        int[] out = new int[8];
        int k = 0;
        for (int x = 1; x <= 9; x++) {
            if (x == d) continue;
            for (int p : PEER[c]) if (v[p] == x) {
                out[k++] = p;
                break;
            }
        }
        return Arrays.copyOf(out, k);
    }

    private boolean cut(int c, int bits) {
        if ((cand[c] & bits) == 0) return false;
        cand[c] &= ~bits;
        return true;
    }

    /** Один приём, убирающий лишних кандидатов (от простого к сложному). */
    private boolean eliminate() {
        return locked() || naked(2) || hidden(2) || naked(3) || hidden(3) || xWing() || xyWing();
    }

    private void because(int t, int u, int ds, int... cells) {
        tech = t;
        unit = u;
        digits = ds;
        look = cells;
    }

    private boolean locked() {
        int[] at = new int[9];
        for (int u = 0; u < 27; u++)
            for (int d = 0; d < 9; d++) {
                int n = 0, b = 1 << d;
                for (int c : UNIT[u]) if ((cand[c] & b) != 0) at[n++] = c;
                if (n < 2 || n > 3) continue;
                int to = -1;
                if (u >= 18) {
                    if (same(at, n, 0)) to = at[0] / 9;
                    else if (same(at, n, 1)) to = 9 + at[0] % 9;
                } else if (same(at, n, 2)) to = 18 + box(at[0]);
                if (to < 0) continue;
                boolean any = false;
                for (int c : UNIT[to]) if (!inUnit(c, u)) any |= cut(c, b);
                if (any) {
                    because(LOCKED, u, b, Arrays.copyOf(at, n));
                    return true;
                }
            }
        return false;
    }

    private static boolean same(int[] at, int n, int kind) {
        for (int i = 1; i < n; i++) {
            if (kind == 0 && at[i] / 9 != at[0] / 9 || kind == 1 && at[i] % 9 != at[0] % 9 || kind == 2 && box(at[i]) != box(at[0])) return false;
        }
        return true;
    }

    private static boolean inUnit(int c, int u) {
        return u < 9 ? c / 9 == u : u < 18 ? c % 9 == u - 9 : box(c) == u - 18;
    }

    /** size клеток дома, в которых на всех ровно size цифр: у остальных клеток дома этих цифр нет. */
    private boolean naked(int size) {
        for (int u = 0; u < 27; u++)
            for (int s = 0; s < 512; s++) {
                if (Integer.bitCount(s) != size) continue;
                int m = 0;
                boolean ok = true;
                for (int i = 0; i < 9 && ok; i++) if ((s >> i & 1) != 0) {
                    int x = cand[UNIT[u][i]];
                    if (x == 0) ok = false;
                    m |= x;
                }
                if (!ok || Integer.bitCount(m) != size) continue;
                boolean any = false;
                for (int i = 0; i < 9; i++) if ((s >> i & 1) == 0) any |= cut(UNIT[u][i], m);
                if (any) {
                    because(size == 2 ? NAKED_PAIR : NAKED_TRIPLE, u, m, pick(u, s));
                    return true;
                }
            }
        return false;
    }

    /** size цифр, которым в доме остались ровно size клеток: ничего другого в этих клетках быть не может. */
    private boolean hidden(int size) {
        int[] where = new int[9];
        for (int u = 0; u < 27; u++) {
            for (int d = 0; d < 9; d++) {
                where[d] = 0;
                for (int i = 0; i < 9; i++) if ((cand[UNIT[u][i]] >> d & 1) != 0) where[d] |= 1 << i;
            }
            for (int s = 0; s < 512; s++) {
                if (Integer.bitCount(s) != size) continue;
                int m = 0;
                boolean ok = true;
                for (int d = 0; d < 9 && ok; d++) if ((s >> d & 1) != 0) {
                    if (where[d] == 0) ok = false;
                    m |= where[d];
                }
                if (!ok || Integer.bitCount(m) != size) continue;
                boolean any = false;
                for (int i = 0; i < 9; i++) if ((m >> i & 1) != 0) any |= cut(UNIT[u][i], ALL & ~s);
                if (any) {
                    because(size == 2 ? HIDDEN_PAIR : HIDDEN_TRIPLE, u, s, pick(u, m));
                    return true;
                }
            }
        }
        return false;
    }

    private static int[] pick(int u, int bits) {
        int[] out = new int[Integer.bitCount(bits)];
        int k = 0;
        for (int i = 0; i < 9; i++) if ((bits >> i & 1) != 0) out[k++] = UNIT[u][i];
        return out;
    }

    /** Цифра стоит в двух строках в одних и тех же двух столбцах (или наоборот) — в этих столбцах её больше нигде нет. */
    private boolean xWing() {
        for (int base = 0; base <= 9; base += 9)
            for (int d = 0; d < 9; d++) {
                int[] m = new int[9];
                for (int i = 0; i < 9; i++) for (int k = 0; k < 9; k++) if ((cand[UNIT[base + i][k]] >> d & 1) != 0) m[i] |= 1 << k;
                for (int i = 0; i < 9; i++) {
                    if (Integer.bitCount(m[i]) != 2) continue;
                    for (int j = i + 1; j < 9; j++) {
                        if (m[j] != m[i]) continue;
                        boolean any = false;
                        for (int k = 0; k < 9; k++) if ((m[i] >> k & 1) != 0)
                            for (int r = 0; r < 9; r++) if (r != i && r != j) any |= cut(UNIT[base + r][k], 1 << d);
                        if (any) {
                            int a = Integer.numberOfTrailingZeros(m[i]), b = 31 - Integer.numberOfLeadingZeros(m[i]);
                            because(X_WING, -1, 1 << d, UNIT[base + i][a], UNIT[base + i][b], UNIT[base + j][a], UNIT[base + j][b]);
                            return true;
                        }
                    }
                }
            }
        return false;
    }

    /** Клетка {x,y} видит {x,z} и {y,z}: кто бы ни стоял в ней, z окажется в одной из двух — значит, не там, куда смотрят обе. */
    private boolean xyWing() {
        for (int p = 0; p < 81; p++) {
            if (Integer.bitCount(cand[p]) != 2) continue;
            for (int a : PEER[p]) {
                if (Integer.bitCount(cand[a]) != 2 || Integer.bitCount(cand[a] & cand[p]) != 1) continue;
                int z = cand[a] & ~cand[p], y = cand[p] & ~cand[a];
                for (int b : PEER[p]) {
                    if (b == a || cand[b] != (y | z)) continue;
                    boolean any = false;
                    for (int c : PEER[a]) if (c != p && c != b && sees(c, b)) any |= cut(c, z);
                    if (any) {
                        because(XY_WING, -1, z, p, a, b);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ подсказка
    /** Следующий ход для позиции now. wrong-клетки ищем по решению: сначала указать на ошибку. */
    public Hint hint(byte[] now, byte[] solution) {
        for (int c = 0; c < 81; c++) if (now[c] != 0 && now[c] != solution[c]) return new Hint(c, solution[c], MISTAKE, new int[0], -1, 0);
        load(now);
        int hard = -1, hu = -1, hd = 0;
        int[] hl = null;
        while (true) {
            int c = single(true);
            if (c == -2) return null;
            if (c >= 0) {
                if (hard < 0) return new Hint(c, digits, tech, look, unit, 1 << digits - 1);
                return new Hint(c, digits, hard, hl, hu, hd);     // объясняем приём, без которого сюда не дойти
            }
            if (!eliminate()) break;
            if (tech >= hard) {
                hard = tech;
                hu = unit;
                hd = digits;
                hl = look;
            }
        }
        int pick = -1;                                           // приёмы кончились: клетка, где вариантов меньше всего
        for (int c = 0; c < 81; c++) if (v[c] == 0 && (pick < 0 || Integer.bitCount(cand[c]) < Integer.bitCount(cand[pick]))) pick = c;
        return pick < 0 ? null : new Hint(pick, solution[pick], LUCK, new int[0], -1, 0);
    }
}
