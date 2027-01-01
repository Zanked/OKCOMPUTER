package com.gruppa.ears;

import java.io.IOException;
import java.util.function.DoubleConsumer;

/** Две сети глубокого слуха. Обучены tools/ears на «песнях», собранных из живых записей; работают кусками, чтобы не занимать память. */
final class Minds {
    /** Ноты: бас (0 — молчит, дальше с LOW), голос (0 — молчит, дальше с 36), остальные ноты, их начала, аккорд (0 — нет, 12 мажоров, 12 миноров). */
    record Notes(float[][] bass, float[][] voice, float[][] notes, float[][] on, float[][] chord) {}

    private static final int[] DIL = {1, 2, 4, 8, 16, 32, 1}, SHIFT = {0, 36, 57, 72, 84, -36};
    private static Weights w;

    private static synchronized Weights weights() throws IOException {
        if (w == null) w = Weights.load("/gruppa_ears2.bin");
        return w;
    }

    /** Кто когда ударил: [время][9], вероятности. */
    static float[][] rhythm(float[][] m, DoubleConsumer how) throws IOException {
        Weights n = weights();
        int t = m.length, piece = 1024, pad = 72, c1 = n.get("r.a.bias").length, c2 = n.get("r.b.bias").length, c3 = n.get("r.e.bias").length;
        float[] mean = n.get("r.mean");
        float[][] out = new float[t][];
        for (int from = 0; from < t; from += piece) {
            how.accept((double) from / t);
            int lo = Math.max(0, from - pad), hi = Math.min(t, from + piece + pad);
            float[][] x = less(m, lo, hi, mean);
            x = Weights.pool(Weights.image(n.get("r.a.weight"), n.get("r.a.bias"), x, 2, c1, 64, 3, 3, 1, 1, 1, true), c1, 64);
            x = Weights.pool(Weights.image(n.get("r.b.weight"), n.get("r.b.bias"), x, c1, c2, 32, 3, 3, 1, 1, 1, true), c2, 32);
            x = Weights.pool(Weights.image(n.get("r.e.weight"), n.get("r.e.bias"), x, c2, c3, 16, 3, 3, 1, 1, 1, true), c3, 16);
            x = Weights.line(n.get("r.c.weight"), n.get("r.c.bias"), x, 3, 1, true);
            for (int i = 0; i < DIL.length; i++) Weights.plus(x, Weights.line(n.get("r.d." + i + ".weight"), n.get("r.d." + i + ".bias"), x, 3, DIL[i], true));
            x = Weights.line(n.get("r.o.weight"), n.get("r.o.bias"), x, 1, 1, false);
            for (int i = from; i < Math.min(t, from + piece); i++) {
                for (int k = 0; k < x[i - lo].length; k++) x[i - lo][k] = sigmoid(x[i - lo][k]);
                out[i] = x[i - lo];
            }
        }
        return out;
    }

    static Notes notes(float[][] s, DoubleConsumer how) throws IOException {
        Weights n = weights();
        int t = s.length, piece = 400, pad = 24, c = n.get("n.a.bias").length, d = n.get("n.b.bias").length;
        float[] mean = n.get("n.mean"), bias = n.get("n.h");
        Notes out = new Notes(new float[t][41], new float[t][61], new float[t][84], new float[t][84], new float[t][25]);
        for (int from = 0; from < t; from += piece) {
            how.accept((double) from / t);
            int lo = Math.max(0, from - pad), hi = Math.min(t, from + piece + pad), len = hi - lo;
            float[][] x = less(s, lo, hi, mean), st = new float[len][SHIFT.length * 252];
            for (int i = 0; i < len; i++) for (int k = 0; k < SHIFT.length; k++) {  // обертоны ноты — друг над другом
                int q = SHIFT[k];
                if (q >= 0) System.arraycopy(x[i], q, st[i], k * 252, 252 - q);
                else System.arraycopy(x[i], 0, st[i], k * 252 - q, 252 + q);
            }
            x = Weights.image(n.get("n.a.weight"), n.get("n.a.bias"), st, SHIFT.length, c, 252, 3, 5, 1, 3, 1, true);
            x = Weights.image(n.get("n.b.weight"), n.get("n.b.bias"), x, c, d, 84, 3, 7, 1, 1, 3, true);
            float[][] z = new float[len][d * 12];                          // что играет вообще: по октавам, громкая и средняя
            for (int i = 0; i < len; i++) for (int q = 0; q < d; q++) for (int o = 0; o < 6; o++) {
                float top = -1e9F, sum = 0;
                for (int f = 0; f < 12; f++) {
                    float v = x[i][q * 84 + o * 12 + f];
                    top = Math.max(top, v);
                    sum += v;
                }
                z[i][q * 12 + o] = top;
                z[i][q * 12 + 6 + o] = sum / 12;
            }
            z = Weights.line(n.get("n.g.weight"), n.get("n.g.bias"), z, 3, 1, true);
            Weights.plus(z, Weights.line(n.get("n.g2.weight"), n.get("n.g2.bias"), z, 3, 4, true));
            float[][] up = Weights.line(n.get("n.up.weight"), n.get("n.up.bias"), z, 1, 1, false);
            for (int i = 0; i < len; i++) for (int q = 0; q < d; q++) for (int f = 0; f < 84; f++) x[i][q * 84 + f] += up[i][q];
            Weights.plus(x, Weights.image(n.get("n.p.0.weight"), n.get("n.p.0.bias"), x, d, d, 84, 3, 3, 2, 1, 1, true));
            how.accept((from + piece / 2.0) / t);
            Weights.plus(x, Weights.image(n.get("n.p.1.weight"), n.get("n.p.1.bias"), x, d, d, 84, 3, 5, 1, 1, 2, true));
            Weights.plus(x, Weights.image(n.get("n.p.2.weight"), n.get("n.p.2.bias"), x, d, d, 84, 3, 3, 4, 1, 1, true));
            float[][] o = Weights.image(n.get("n.o.weight"), n.get("n.o.bias"), x, d, 4, 84, 1, 1, 1, 1, 0, false), none = Weights.line(n.get("n.none.weight"), n.get("n.none.bias"), z, 1, 1, false),
                qn = Weights.line(n.get("n.qn.weight"), n.get("n.qn.bias"), z, 1, 1, false);
            float[] qw = n.get("n.q.weight"), qb = n.get("n.q.bias");
            for (int i = from; i < Math.min(t, from + piece); i++) {
                float[] r = o[i - lo], y = x[i - lo];
                out.bass[i][0] = none[i - lo][0];
                out.voice[i][0] = none[i - lo][1];
                for (int f = 0; f < 40; f++) out.bass[i][f + 1] = r[f] + bias[f];
                for (int f = 0; f < 60; f++) out.voice[i][f + 1] = r[84 + 12 + f] + bias[84 + 12 + f];
                for (int f = 0; f < 84; f++) {
                    out.notes[i][f] = sigmoid(r[168 + f] + bias[168 + f]);
                    out.on[i][f] = sigmoid(r[252 + f] + bias[252 + f]);
                }
                soft(out.bass[i]);
                soft(out.voice[i]);
                float[] chord = out.chord[i], ring = new float[d * 12];
                for (int q = 0; q < d; q++) for (int f = 0; f < 12; f++) for (int oct = 1; oct < 6; oct++) ring[q * 12 + f] += y[q * 84 + oct * 12 + f] / 5;
                chord[0] = qn[i - lo][0];
                for (int m = 0; m < 2; m++) for (int f = 0; f < 12; f++) {
                    float v = qb[m];
                    for (int q = 0; q < d; q++) for (int k = 0; k < 12; k++) v += qw[(m * d + q) * 12 + k] * ring[q * 12 + (f + k) % 12];
                    chord[1 + m * 12 + f] = v;
                }
                soft(chord);
            }
        }
        return out;
    }

    private static float[][] less(float[][] m, int lo, int hi, float[] mean) {
        float[][] x = new float[hi - lo][mean.length];
        for (int i = lo; i < hi; i++) for (int f = 0; f < mean.length; f++) x[i - lo][f] = m[i][f] - mean[f];
        return x;
    }

    private static float sigmoid(float v) { return (float) (1 / (1 + Math.exp(-v))); }

    private static void soft(float[] v) {
        float top = Float.NEGATIVE_INFINITY;
        for (float q : v) top = Math.max(top, q);
        double sum = 0;
        for (int i = 0; i < v.length; i++) sum += v[i] = (float) Math.exp(v[i] - top);
        for (int i = 0; i < v.length; i++) v[i] /= (float) sum;
    }

    static int best(float[] v) {
        int b = 0;
        for (int i = 1; i < v.length; i++) if (v[i] > v[b]) b = i;
        return b;
    }

    private Minds() {}
}
