package com.retrotech.client.jigsaw;

import com.retrotech.jigsaw.JigBoard;
import com.retrotech.jigsaw.JigCut;

/**
 * Все кусочки одного пазла в одном размере, сложенные на один лист: в игре весь стол рисуется одним вызовом. На том же
 * листе — собранная часть (с мягкими швами) и целая картинка для подсказки. Чистый счёт, без Minecraft — делается в фоне.
 */
final class PieceSet {
    final int w, h, n;
    /** Чей пиксель; место, размер и адрес на листе каждого кусочка. */
    final int[] id, x, y, pw, ph, u, v;
    int size;
    final int[] sheet;
    /** Картинка со швами, ARGB. */
    private final int[] whole;
    private final int[][] runs;

    PieceSet(int[] pic, JigBoard b, JigCut cut, int w, int h) {
        this.w = w;
        this.h = h;
        n = b.n;
        int[] src = shrink(pic, JigBoard.W, JigBoard.H, w, h);
        id = cut.map(w, h);
        x = new int[n];
        y = new int[n];
        pw = new int[n];
        ph = new int[n];
        u = new int[n];
        v = new int[n];
        runs = new int[n][];
        java.util.Arrays.fill(x, w);
        java.util.Arrays.fill(y, h);
        int[] x1 = new int[n], y1 = new int[n];
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
            int p = id[j * w + i];
            x[p] = Math.min(x[p], i);
            y[p] = Math.min(y[p], j);
            x1[p] = Math.max(x1[p], i + 1);
            y1[p] = Math.max(y1[p], j + 1);
        }
        for (int p = 0; p < n; p++) {
            pw[p] = x1[p] - x[p];
            ph[p] = y1[p] - y[p];
        }
        whole = bevel(src, 0.17F);
        int[] deep = bevel(src, 0.40F);
        for (size = 128; !pack(); size *= 2) {}
        sheet = new int[size * size];
        for (int p = 0; p < n; p++)
            for (int j = 0; j < ph[p]; j++)
                for (int i = 0; i < pw[p]; i++) {
                    int k = (y[p] + j) * w + x[p] + i;
                    if (id[k] == p) sheet[(v[p] + j) * size + u[p] + i] = deep[k];
                }
        // бледная подсказка: вся картинка как есть, под собранной частью
        for (int j = 0; j < h; j++) System.arraycopy(src, j * w, sheet, (h + j) * size, w);
        for (int i = h * size; i < 2 * h * size; i++) if (i % size < w) sheet[i] |= 0xFF000000;
    }

    /** Вся картинка со швами, w x h. */
    int[] whole() {
        return whole;
    }

    /** Собранная часть лежит на листе в углу w x h; подсказка — под ней. Поставить (или убрать) кусочек. */
    void place(int p, boolean on) {
        for (int j = y[p]; j < y[p] + ph[p]; j++)
            for (int i = x[p]; i < x[p] + pw[p]; i++) if (id[j * w + i] == p) sheet[j * size + i] = on ? whole[j * w + i] : 0;
    }

    /** Разложить по полкам: справа от картинок и под ними; false — лист мал. */
    private boolean pack() {
        if (size < w + 2 || size < 2 * h) return false;
        int x0 = w + 1, cx = x0, cy = 0, row = 0;
        for (int p = 0; p < n; p++) {
            if (cx + pw[p] > size) {
                cy += row + 1;
                row = 0;
                cx = x0;
            }
            if (x0 > 0 && (cy + ph[p] > 2 * h || cx + pw[p] > size)) {
                x0 = cx = 0;
                cy = 2 * h + 1;
                row = 0;
            }
            if (cx + pw[p] > size || cy + ph[p] > size) return false;
            u[p] = cx;
            v[p] = cy;
            cx += pw[p] + 1;
            row = Math.max(row, ph[p]);
        }
        return true;
    }

    /** Фаска по краям кусочков: сверху и слева светлее, снизу и справа темнее. */
    private int[] bevel(int[] src, float k) {
        int[] o = new int[w * h];
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
            int at = j * w + i, p = id[at], c = src[at];
            boolean hi = i == 0 || j == 0 || id[at - 1] != p || id[at - w] != p, lo = i == w - 1 || j == h - 1 || id[at + 1] != p || id[at + w] != p;
            if (hi) c = blend(c, 0xFFFFFF, k);
            else if (lo) c = blend(c, 0x1A1030, k * 0.85F);
            o[at] = 0xFF000000 | c;
        }
        return o;
    }

    static int blend(int a, int b, float t) {
        int r = 0;
        for (int s = 0; s <= 16; s += 8) {
            int p = a >> s & 255, q = b >> s & 255;
            r |= Math.round(p + (q - p) * t) << s;
        }
        return r;
    }

    /** Уменьшить усреднением по площади (увеличение и тот же размер — как есть). */
    static int[] shrink(int[] s, int sw, int sh, int w, int h) {
        if (sw == w && sh == h) return s;
        int[] o = new int[w * h];
        for (int y = 0; y < h; y++) {
            float y0 = y * (float) sh / h, y1 = (y + 1) * (float) sh / h;
            for (int x = 0; x < w; x++) {
                float x0 = x * (float) sw / w, x1 = (x + 1) * (float) sw / w, r = 0, g = 0, b = 0, a = 0;
                for (int j = (int) y0; j < Math.min(sh, (int) Math.ceil(y1)); j++) {
                    float ky = Math.min(y1, j + 1) - Math.max(y0, j);
                    for (int i = (int) x0; i < Math.min(sw, (int) Math.ceil(x1)); i++) {
                        float k = ky * (Math.min(x1, i + 1) - Math.max(x0, i));
                        int c = s[j * sw + i];
                        r += (c >> 16 & 255) * k;
                        g += (c >> 8 & 255) * k;
                        b += (c & 255) * k;
                        a += k;
                    }
                }
                o[y * w + x] = 0xFF000000 | Math.round(r / a) << 16 | Math.round(g / a) << 8 | Math.round(b / a);
            }
        }
        return o;
    }

    /** Есть ли пиксель кусочка p в точке (px, py) этого размера; pad — насколько можно промахнуться. */
    boolean hit(int p, int px, int py, int pad) {
        for (int j = -pad; j <= pad; j++) for (int i = -pad; i <= pad; i++) {
            int a = px + i, b = py + j;
            if (a >= 0 && b >= 0 && a < w && b < h && id[b * w + a] == p) return true;
        }
        return false;
    }

    /** Кусочек полосками {x, y, длина}…: подсветить место без второй картинки. */
    int[] runs(int p) {
        if (runs[p] != null) return runs[p];
        int[] r = new int[ph[p] * 12];
        int k = 0;
        for (int j = y[p]; j < y[p] + ph[p]; j++) {
            int from = -1;
            for (int i = x[p]; i <= x[p] + pw[p]; i++) {
                boolean in = i < w && id[j * w + i] == p;
                if (in && from < 0) from = i;
                if (!in && from >= 0) {
                    if (k + 3 > r.length) r = java.util.Arrays.copyOf(r, r.length * 2);
                    r[k++] = from;
                    r[k++] = j;
                    r[k++] = i - from;
                    from = -1;
                }
            }
        }
        return runs[p] = java.util.Arrays.copyOf(r, k);
    }
}
