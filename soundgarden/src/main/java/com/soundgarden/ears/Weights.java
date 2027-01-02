package com.soundgarden.ears;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Числа обученных сетей: имя — массив. На диске по 16 бит на число. */
final class Weights {
    private final Map<String, float[]> all = new HashMap<>();

    static Weights load(String file) throws IOException {
        InputStream raw = Weights.class.getResourceAsStream(file);
        if (raw == null) throw new IOException("no " + file);
        Weights w = new Weights();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(raw, 1 << 16))) {
            if (in.readInt() != 0x45415232) throw new IOException("bad " + file);
            for (int n = in.readInt(); n > 0; n--) {
                String name = in.readUTF();
                float scale = in.readFloat();
                float[] f = new float[in.readInt()];
                for (int i = 0; i < f.length; i++) f[i] = in.readShort() * scale;
                w.all.put(name, f);
            }
        }
        return w;
    }

    float[] get(String name) {
        float[] f = all.get(name);
        if (f == null) throw new IllegalStateException("no weights " + name);
        return f;
    }

    // ---------------------------------------------------------------- слои. Картинка лежит как [время][канал * полосы]
    /**
     * Свёртка по времени и полосам: w — [выход][вход][kt][kf], края — нули. stride — шаг по полосам (1 или 3), dil — по времени.
     * Самый глубокий цикл идёт по полосам подряд: его процессор делает по восемь чисел сразу.
     */
    static float[][] image(float[] w, float[] b, float[][] x, int in, int out, int bands, int kt, int kf, int dil, int stride, int padF, boolean relu) {
        int t = x.length, to = (bands + 2 * padF - kf) / stride + 1, wide = bands + 2 * padF;
        float[][] y = new float[t][out * to], z = new float[t][];
        for (int i = 0; i < t; i++) {                                      // с нулями по краям каждой полосы проверки не нужны
            z[i] = new float[in * wide];
            for (int p = 0; p < in; p++) System.arraycopy(x[i], p * bands, z[i], p * wide + padF, bands);
        }
        for (int i = 0; i < t; i++) {
            float[] r = y[i];
            for (int q = 0; q < out; q++) {
                int base = q * to;
                java.util.Arrays.fill(r, base, base + to, b[q]);
                for (int j = 0; j < kt; j++) {
                    int at = i + (j - kt / 2) * dil;
                    if (at < 0 || at >= t) continue;
                    float[] s = z[at];
                    for (int p = 0; p < in; p++) {
                        int from = p * wide, k = ((q * in + p) * kt + j) * kf;
                        if (stride == 1) {
                            int d = 0;
                            for (; d + 3 <= kf; d += 3) three(r, base, s, from + d, w[k + d], w[k + d + 1], w[k + d + 2], to);
                            if (d + 2 == kf) two(r, base, s, from + d, w[k + d], w[k + d + 1], to);
                            else if (d + 1 == kf) add(r, base, s, from + d, w[k + d], to);
                        } else for (int f = 0; f < to; f++) {
                            float v = 0;
                            for (int d = 0; d < kf; d++) v += w[k + d] * s[from + f * stride + d];
                            r[base + f] += v;
                        }
                    }
                }
            }
            if (relu) for (int f = 0; f < r.length; f++) r[f] = Math.max(0, r[f]);
        }
        return y;
    }

    private static void three(float[] to, int a, float[] s, int b, float v, float w, float u, int n) { for (int i = 0; i < n; i++) to[a + i] += v * s[b + i] + w * s[b + i + 1] + u * s[b + i + 2]; }
    private static void two(float[] to, int a, float[] s, int b, float v, float w, int n) { for (int i = 0; i < n; i++) to[a + i] += v * s[b + i] + w * s[b + i + 1]; }
    private static void add(float[] to, int a, float[] from, int b, float v, int n) { for (int i = 0; i < n; i++) to[a + i] += v * from[b + i]; }

    /** Вдвое меньше полос: берём громкую из каждой пары. */
    static float[][] pool(float[][] x, int ch, int bands) {
        int h = bands / 2;
        float[][] y = new float[x.length][ch * h];
        for (int i = 0; i < x.length; i++) for (int c = 0; c < ch; c++) for (int f = 0; f < h; f++) y[i][c * h + f] = Math.max(x[i][c * bands + f * 2], x[i][c * bands + f * 2 + 1]);
        return y;
    }

    /** Свёртка по времени: w — [вход][ядро][выход] (так быстрее), края — нули. */
    static float[][] line(float[] w, float[] b, float[][] x, int k, int dil, boolean relu) {
        int t = x.length, n = b.length;
        float[][] y = new float[t][];
        for (int i = 0; i < t; i++) {
            float[] r = b.clone();
            for (int j = 0; j < k; j++) {
                int at = i + (j - k / 2) * dil;
                if (at < 0 || at >= t) continue;
                float[] s = x[at];
                for (int p = 0; p < s.length; p++) if (s[p] != 0) add(r, 0, w, (p * k + j) * n, s[p], n);
            }
            if (relu) for (int q = 0; q < n; q++) r[q] = Math.max(0, r[q]);
            y[i] = r;
        }
        return y;
    }

    static void plus(float[][] x, float[][] y) { for (int i = 0; i < x.length; i++) add(x[i], 0, y[i], 0, 1, x[i].length); }
}
