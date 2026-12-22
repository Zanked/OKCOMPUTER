package com.retrotech.jigsaw;

import java.util.Arrays;

/**
 * Пазл без картинки и без Minecraft: где лежит каждый кусочек. Одинаков у игрока и на сервере (совместная сборка).
 * Соединённые кусочки — одна группа; место группы — её сдвиг от правильного положения в пикселях картинки
 * {@link #W} x {@link #H}, поэтому «на месте» — это сдвиг ноль, а два куска подходят друг к другу, когда сдвиги совпадают.
 */
public final class JigBoard {
    public static final int W = 264, H = 176;
    /** Сложности: сколько кусочков по ширине и высоте. */
    public static final int[][] SIZES = {{4, 3}, {6, 4}, {9, 6}, {12, 8}, {15, 10}};
    /** Дальше этого от картинки кусок не унести. */
    public static final int FAR = 420;
    private static final int TRAY = -1, DONE = -2;

    public final int size, nx, ny, n;
    public final long seed;
    /** Группа кусочка: номер (её первый кусочек), TRAY — в лотке, DONE — уже в картинке. */
    private final int[] grp;
    private final int[] ox, oy;
    private int placed;

    public JigBoard(int size, long seed) {
        this.size = Math.max(0, Math.min(SIZES.length - 1, size));
        this.seed = seed;
        nx = SIZES[this.size][0];
        ny = SIZES[this.size][1];
        n = nx * ny;
        grp = new int[n];
        ox = new int[n];
        oy = new int[n];
        Arrays.fill(grp, TRAY);
    }

    public static int count(int size) {
        return SIZES[size][0] * SIZES[size][1];
    }

    /** Граница столбца i и ряда j в пикселях картинки. */
    public int cx(int i) {
        return Math.round(i * (float) W / nx);
    }

    public int cy(int j) {
        return Math.round(j * (float) H / ny);
    }

    /** Насколько близко надо поднести, чтобы прищёлкнулось. */
    public int snap() {
        return Math.max(5, Math.min(W / nx, H / ny) / 4);
    }

    // ------------------------------------------------------------------ вопросы
    public boolean tray(int p) {
        return grp[p] == TRAY;
    }

    public boolean done(int p) {
        return grp[p] == DONE;
    }

    /** Лежит на столе (сам по себе или в группе). */
    public boolean loose(int p) {
        return grp[p] >= 0;
    }

    public int group(int p) {
        return grp[p];
    }

    public int x(int g) {
        return ox[g];
    }

    public int y(int g) {
        return oy[g];
    }

    public int placed() {
        return placed;
    }

    public boolean finished() {
        return placed == n;
    }

    public int inTray() {
        int k = 0;
        for (int v : grp) if (v == TRAY) k++;
        return k;
    }

    public int[] members(int g) {
        int k = 0;
        for (int v : grp) if (v == g) k++;
        int[] r = new int[k];
        k = 0;
        for (int p = 0; p < n; p++) if (grp[p] == g) r[k++] = p;
        return r;
    }

    /** Крайний ли кусочек: с них обычно начинают. */
    public boolean edge(int p) {
        int i = p % nx, j = p / nx;
        return i == 0 || j == 0 || i == nx - 1 || j == ny - 1;
    }

    // ------------------------------------------------------------------ ходы
    /** Взять кусочек (из лотка — в сдвиг x, y). Возвращает группу или -1, если он уже в картинке. */
    public int lift(int p, int x, int y) {
        if (p < 0 || p >= n || grp[p] == DONE) return -1;
        if (grp[p] == TRAY) {
            grp[p] = p;
            move(p, x, y);
        }
        return grp[p];
    }

    public void move(int g, int x, int y) {
        ox[g] = Math.max(-FAR, Math.min(FAR, x));
        oy[g] = Math.max(-FAR, Math.min(FAR, y));
    }

    /** Группу — обратно в лоток, по кусочкам. */
    public void toTray(int g) {
        if (g < 0) return;
        for (int p = 0; p < n; p++) if (grp[p] == g) grp[p] = TRAY;
    }

    /** Кусочек прямо на место (подарок Мурра, подсказка). */
    public void solve(int p) {
        int g = grp[p];
        if (g == DONE) return;
        if (g == TRAY) {
            grp[p] = DONE;
            placed++;
            return;
        }
        for (int q = 0; q < n; q++) if (grp[q] == g) {
            grp[q] = DONE;
            placed++;
        }
    }

    /** Подошла ли группа к своему месту. */
    public boolean near(int g) {
        return g >= 0 && Math.abs(ox[g]) <= snap() && Math.abs(oy[g]) <= snap();
    }

    /** Отпустили: 0 — просто лежит, 1 — соединилась с другой, 2 — встала на место. */
    public int drop(int g) {
        if (g < 0) return 0;
        int r = 0;
        for (; ; ) {
            if (near(g)) {
                solve(g);
                return 2;
            }
            int to = partner(g);
            if (to < 0) return r;
            r = 1;
            // на чужой сдвиг: куски встают точно в притир
            int keep = Math.min(g, to), x = ox[to], y = oy[to];
            for (int p = 0; p < n; p++) if (grp[p] == g || grp[p] == to) grp[p] = keep;
            ox[keep] = x;
            oy[keep] = y;
            g = keep;
        }
    }

    /** Группа, к которой g лежит почти вплотную нужной стороной, или -1. */
    public int partner(int g) {
        int s = snap(), best = -1, dist = Integer.MAX_VALUE;
        for (int p = 0; p < n; p++) {
            if (grp[p] != g) continue;
            int i = p % nx, j = p / nx;
            for (int k = 0; k < 4; k++) {
                int a = i + (k == 0 ? 1 : k == 1 ? -1 : 0), b = j + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (a < 0 || b < 0 || a >= nx || b >= ny) continue;
                int q = grp[b * nx + a];
                if (q < 0 || q == g) continue;
                int dx = Math.abs(ox[q] - ox[g]), dy = Math.abs(oy[q] - oy[g]);
                if (dx <= s && dy <= s && dx + dy < dist) {
                    dist = dx + dy;
                    best = q;
                }
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ запись строкой
    /** «поставленные битами;сдвигx,сдвигy:кусок.кусок/…» */
    public String save() {
        StringBuilder b = new StringBuilder();
        for (int p = 0; p < n; p += 4) {
            int v = 0;
            for (int k = 0; k < 4 && p + k < n; k++) if (grp[p + k] == DONE) v |= 1 << k;
            b.append(Character.forDigit(v, 16));
        }
        b.append(';');
        boolean first = true;
        for (int g = 0; g < n; g++) {
            if (grp[g] != g) continue;                                    // номер группы — её наименьший кусочек
            if (!first) b.append('/');
            first = false;
            b.append(ox[g]).append(',').append(oy[g]).append(':');
            int k = 0;
            for (int p : members(g)) b.append(k++ == 0 ? "" : ".").append(p);
        }
        return b.toString();
    }

    /** Прочитать запись; испорченная — остаётся то, что разобралось. */
    public void load(String s) {
        Arrays.fill(grp, TRAY);
        placed = 0;
        int semi = s.indexOf(';');
        if (semi < 0) return;
        for (int p = 0; p < n && p / 4 < semi; p++) {
            int v = Character.digit(s.charAt(p / 4), 16);
            if (v > 0 && (v >> p % 4 & 1) != 0) {
                grp[p] = DONE;
                placed++;
            }
        }
        for (String g : s.substring(semi + 1).split("/")) {
            try {
                int c = g.indexOf(','), d = g.indexOf(':');
                if (c < 0 || d < c) continue;
                int x = Integer.parseInt(g.substring(0, c)), y = Integer.parseInt(g.substring(c + 1, d)), id = -1;
                for (String q : g.substring(d + 1).split("\\.")) {
                    int p = Integer.parseInt(q);
                    if (p < 0 || p >= n || grp[p] != TRAY) continue;
                    if (id < 0) {
                        id = p;
                        move(p, x, y);
                    }
                    if (p < id) continue;
                    grp[p] = id;
                }
            } catch (NumberFormatException e) {
                // эту группу пропускаем — кусочки останутся в лотке
            }
        }
    }

    // ------------------------------------------------------------------ свои картинки
    /** Больше этого картинка по сети не ходит. */
    public static final int MAX_BYTES = 150_000;

    /** PNG ровно нужного размера и не слишком тяжёлый. */
    public static boolean good(byte[] d) {
        if (d == null || d.length < 40 || d.length > MAX_BYTES) return false;
        int[] head = {0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 13, 'I', 'H', 'D', 'R', 0, 0, W >> 8, W & 255, 0, 0, H >> 8, H & 255};
        for (int i = 0; i < head.length; i++) if ((d[i] & 255) != head[i]) return false;
        return true;
    }

    /** Отпечаток содержимого — он же имя файла. */
    public static String hash(byte[] d) {
        try {
            byte[] h = java.security.MessageDigest.getInstance("SHA-256").digest(d);
            return java.util.HexFormat.of().formatHex(h, 0, 12);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean isHash(String s) {
        if (s.length() != 24) return false;
        for (int i = 0; i < 24; i++) if (Character.digit(s.charAt(i), 16) < 0 || Character.isUpperCase(s.charAt(i))) return false;
        return true;
    }

    /** Годится ли ключ картинки: «b:имя» готовой или «m:отпечаток» своей. */
    public static boolean isPic(String s) {
        return s.startsWith("m:") ? isHash(s.substring(2)) : s.startsWith("b:") && s.length() < 24 && s.substring(2).chars().allMatch(c -> c >= 'a' && c <= 'z');
    }
}
