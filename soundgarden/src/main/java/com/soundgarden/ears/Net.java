package com.soundgarden.ears;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.BufferedInputStream;
import java.util.Arrays;

/**
 * Маленькая свёрточная сеть, которая слышит в музыке бочку, малый, тарелки, гитару, бас и голос. Обучена tools/ears на миксах,
 * собранных из живых записей ударных, гитар и голосов. Работает на обычном процессоре, посторонних библиотек не нужно.
 */
final class Net {
    static final int KICK = 0, SNARE = 1, TOM = 2, HAT = 3, RIDE = 4, CRASH = 5, STRUM = 6, VOICE = 7, BASS = 8, OUTS = 9;
    static final int BANDS = 64;

    private record Conv(int in, int out, int dilation, float[] w, float[] b) {}

    private final float[] mean;
    private final Conv a, b, c, o;
    private final Conv[] d;

    private Net(float[] mean, Conv a, Conv b, Conv c, Conv[] d, Conv o) {
        this.mean = mean;
        this.a = a;
        this.b = b;
        this.c = c;
        this.d = d;
        this.o = o;
    }

    private static float[] floats(DataInputStream in) throws IOException {
        float scale = in.readFloat();
        float[] f = new float[in.readInt()];
        for (int i = 0; i < f.length; i++) f[i] = in.readShort() * scale;
        return f;
    }

    static Net load() throws IOException {
        InputStream raw = Net.class.getResourceAsStream("/soundgarden_ears.bin");
        if (raw == null) throw new IOException("no soundgarden_ears.bin");
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(raw))) {
            if (in.readInt() != 0x45415253) throw new IOException("bad soundgarden_ears.bin");
            float[] mean = floats(in);
            int n = in.readInt();
            Conv[] l = new Conv[n];
            for (int i = 0; i < n; i++) l[i] = new Conv(in.readInt(), in.readInt(), in.readInt(), floats(in), floats(in));
            return new Net(mean, l[0], l[1], l[2], Arrays.copyOfRange(l, 3, n - 1), l[n - 1]);
        }
    }

    /** Слой 3x3 и сжатие полос вдвое (максимум): [время][канал * полосы]. */
    private static float[][] image(Conv l, float[][] x, int bands) {
        int t = x.length, half = bands / 2;
        float[][] y = new float[t][l.out * half];
        float[] row = new float[bands + 2];
        for (int i = 0; i < t; i++) for (int q = 0; q < l.out; q++) {
            Arrays.fill(row, l.b[q]);
            for (int p = 0; p < l.in; p++) for (int dt = -1; dt <= 1; dt++) {
                if (i + dt < 0 || i + dt >= t) continue;
                float[] s = x[i + dt];
                int w = ((q * l.in + p) * 3 + dt + 1) * 3, from = p * bands;
                float w0 = l.w[w], w1 = l.w[w + 1], w2 = l.w[w + 2];
                // выход f берёт входы f-1, f, f+1
                for (int f = 0; f < bands; f++) row[f + 1] += w1 * s[from + f];
                for (int f = 0; f < bands - 1; f++) row[f + 2] += w0 * s[from + f];
                for (int f = 1; f < bands; f++) row[f] += w2 * s[from + f];
            }
            float[] out = y[i];
            for (int f = 0; f < half; f++) out[q * half + f] = Math.max(0, Math.max(row[f * 2 + 1], row[f * 2 + 2]));
        }
        return y;
    }

    /** Свёртка по времени; k — ширина ядра, 3 или 1. */
    private static float[][] line(Conv l, float[][] x, int k, boolean relu) {
        int t = x.length, n = l.out;
        float[][] y = new float[t][];
        for (int i = 0; i < t; i++) {
            float[] r = l.b.clone();
            for (int j = 0; j < k; j++) {
                int at = i + (j - k / 2) * l.dilation;
                if (at < 0 || at >= t) continue;
                float[] s = x[at];
                for (int p = 0; p < l.in; p++) {
                    float v = s[p];
                    if (v == 0) continue;
                    int w = (p * k + j) * n;
                    for (int q = 0; q < n; q++) r[q] += v * l.w[w + q];
                }
            }
            if (relu) for (int q = 0; q < n; q++) r[q] = Math.max(0, r[q]);
            y[i] = r;
        }
        return y;
    }

    /** mel — [время][64]; ответ — логиты [время][9]. Длинная песня идёт кусками, чтобы не держать всё в памяти. */
    float[][] run(float[][] mel) {
        int t = mel.length, piece = 1500, pad = 40;
        float[][] out = new float[t][];
        for (int from = 0; from < t; from += piece) {
            int lo = Math.max(0, from - pad), hi = Math.min(t, from + piece + pad);
            float[][] x = new float[hi - lo][BANDS];
            for (int i = lo; i < hi; i++) for (int f = 0; f < BANDS; f++) x[i - lo][f] = mel[i][f] - mean[f];
            x = line(c, image(b, image(a, x, 64), 32), 3, true);
            for (Conv l : d) {
                float[][] y = line(l, x, 3, true);
                for (int i = 0; i < x.length; i++) for (int q = 0; q < l.out; q++) x[i][q] += y[i][q];
            }
            x = line(o, x, 1, false);
            for (int i = from; i < Math.min(t, from + piece); i++) out[i] = x[i - lo];
        }
        return out;
    }
}
