package com.retrotech.jigsaw;

/**
 * Как разрезана картинка: у каждого шва свой бугорок. Форма считается от зерна, поэтому у всех, кто собирает вместе,
 * кусочки одинаковые, а нарезка в любом размере (стол, лоток, телефон) — одна и та же.
 */
public final class JigCut {
    private final JigBoard b;
    /** Швы: вертикальные (справа от куска) и горизонтальные (снизу): сторона бугорка, сдвиг, ширина. */
    private final float[][] right, down;

    public JigCut(JigBoard b) {
        this.b = b;
        right = new float[b.n][];
        down = new float[b.n][];
        long s = b.seed * 0x9E3779B97F4A7C15L + b.size * 7919L + 17;
        for (int p = 0; p < b.n; p++) {
            s = next(s);
            right[p] = seam(s);
            s = next(s);
            down[p] = seam(s);
        }
    }

    private static long next(long s) {
        s ^= s << 13;
        s ^= s >>> 7;
        return s ^ s << 17;
    }

    private static float[] seam(long s) {
        float a = (s >>> 8 & 0xFFFF) / 65535F, c = (s >>> 28 & 0xFFFF) / 65535F;
        return new float[] {(s >>> 50 & 1) == 0 ? 1 : -1, (a - 0.5F) * 2.8F / 24, (3.35F + c * 0.4F) / 24};
    }

    /** Чей это пиксель: карта w x h с номером кусочка в каждой точке. */
    public int[] map(int w, int h) {
        int[] id = new int[w * h];
        for (int y = 0; y < h; y++) {
            float by = (y + 0.5F) * JigBoard.H / h;
            int j = Math.min(b.ny - 1, (int) (by * b.ny / JigBoard.H));
            for (int x = 0; x < w; x++) {
                float bx = (x + 0.5F) * JigBoard.W / w;
                id[y * w + x] = at(bx, by, Math.min(b.nx - 1, (int) (bx * b.nx / JigBoard.W)), j);
            }
        }
        tidy(id, w, h);
        return id;
    }

    /** В мелкой нарезке от бугорка может отломиться пиксель — отдаём такие крошки соседу. */
    private void tidy(int[] id, int w, int h) {
        int[] mark = new int[w * h], q = new int[w * h], best = new int[b.n], where = new int[b.n];
        int marks = 0;
        for (int i = 0; i < id.length; i++) {
            if (mark[i] != 0) continue;
            int n = flood(id, w, h, i, ++marks, mark, q);
            if (n > best[id[i]]) {
                best[id[i]] = n;
                where[id[i]] = marks;
            }
        }
        if (marks == b.n) return;
        for (int turn = 0; turn < 3; turn++)
            for (int i = 0; i < id.length; i++) {
                if (mark[i] == where[id[i]]) continue;
                int x = i % w;
                int[] near = {x > 0 ? i - 1 : -1, x < w - 1 ? i + 1 : -1, i - w, i + w};
                for (int k : near) if (k >= 0 && k < id.length && mark[k] == where[id[k]]) {
                    id[i] = id[k];
                    mark[i] = mark[k];
                    break;
                }
            }
    }

    private static int flood(int[] id, int w, int h, int from, int m, int[] mark, int[] q) {
        int n = 0, at = 0;
        q[n++] = from;
        mark[from] = m;
        while (at < n) {
            int i = q[at++], x = i % w;
            for (int k = 0; k < 4; k++) {
                int j = k == 0 ? (x > 0 ? i - 1 : -1) : k == 1 ? (x < w - 1 ? i + 1 : -1) : k == 2 ? i - w : i + w;
                if (j < 0 || j >= w * h || mark[j] != 0 || id[j] != id[i]) continue;
                mark[j] = m;
                q[n++] = j;
            }
        }
        return n;
    }

    private int at(float x, float y, int i, int j) {
        float cw = (float) JigBoard.W / b.nx, ch = (float) JigBoard.H / b.ny, k = Math.min(cw, ch);
        int p = j * b.nx + i;
        float l = x - i * cw, t = y - j * ch;
        // бугорок соседа, заходящий в эту клетку: шов слева, справа, сверху, снизу
        if (i > 0 && right[p - 1][0] > 0 && knob(l / k, (t - ch / 2) / k, right[p - 1])) return p - 1;
        if (i < b.nx - 1 && right[p][0] < 0 && knob((cw - l) / k, (t - ch / 2) / k, right[p])) return p + 1;
        if (j > 0 && down[p - b.nx][0] > 0 && knob(t / k, (l - cw / 2) / k, down[p - b.nx])) return p - b.nx;
        if (j < b.ny - 1 && down[p][0] < 0 && knob((ch - t) / k, (l - cw / 2) / k, down[p])) return p + b.nx;
        return p;
    }

    /** u — вглубь соседа, v — вдоль шва; всё в долях клетки. Шейка и круглая головка. */
    private static boolean knob(float u, float v, float[] s) {
        v -= s[1];
        float r = s[2], c = 5F / 24, d = u - c;
        return u < 3.2F / 24 && Math.abs(v) < r * 0.62F || d * d + v * v < r * r;
    }
}
