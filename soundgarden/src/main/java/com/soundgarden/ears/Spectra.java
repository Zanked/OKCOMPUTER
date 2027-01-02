package com.soundgarden.ears;

/** Два взгляда на звук: для ритма — 64 полосы двумя окнами, для нот — по три полосы на полутон. Числа те же, что при обучении (mel2.py, tones.py). */
final class Spectra {
    static final int RATE = Ears.RATE, BEAT_HOP = 256, NOTE_HOP = 512, BANDS = 64, LOW = 24, SEMITONES = 84, FINE = SEMITONES * 3;

    /** Полосы как суммы соседних частот: с какой начать и веса. */
    private record Bank(int n, int[] from, float[][] w, float[] win) {}

    private static float[] window(int n, int like) {
        float[] w = Fft.hann(n);
        for (int i = 0; i < n; i++) w[i] = w[i] * like / n;
        return w;
    }

    private static Bank mels(int n) {
        int bins = n / 2 + 1;
        int[] from = new int[BANDS];
        float[][] w = new float[BANDS][];
        double lo = 2595 * Math.log10(1 + 30 / 700.0), hi = 2595 * Math.log10(1 + 10500 / 700.0);
        for (int b = 0; b < BANDS; b++) {
            double[] e = new double[3];
            for (int i = 0; i < 3; i++) e[i] = 700 * (Math.pow(10, (lo + (hi - lo) * (b + i) / (BANDS + 1)) / 2595) - 1);
            float[] f = new float[bins];
            double sum = 0;
            for (int i = 0; i < bins; i++) {
                double q = (double) i * RATE / n;
                sum += f[i] = (float) Math.max(0, Math.min((q - e[0]) / (e[1] - e[0]), (e[2] - q) / (e[2] - e[1])));
            }
            if (sum < 1e-3) {
                f[(int) Math.rint(e[1] * n / RATE)] = 1;
                sum += 1;
            }
            trim(f, sum, b, from, w);
        }
        return new Bank(n, from, w, window(n, 1024));
    }

    private static Bank notes(int n, int a, int z) {
        int[] from = new int[z - a];
        float[][] w = new float[z - a][];
        for (int k = a; k < z; k++) {
            double at = 440 * Math.pow(2, (LOW + (k - 1) / 3.0 - 69) / 12) * n / RATE, wide = Math.max(1, at * 0.0125);
            float[] f = new float[n / 2 + 1];
            double sum = 0;
            for (int i = Math.max(1, (int) Math.ceil(at - wide)); i <= Math.min(n / 2, (int) Math.floor(at + wide)); i++) sum += f[i] = (float) (1 - Math.abs(i - at) / wide);
            if (sum < 1e-3) f[(int) Math.rint(at)] = 1;
            sum = 0;
            for (float v : f) sum += v;
            trim(f, Math.max(1, Math.sqrt(sum)), k - a, from, w);
        }
        return new Bank(n, from, w, window(n, 2048));
    }

    private static void trim(float[] f, double sum, int b, int[] from, float[][] w) {
        int s = 0, e = f.length;
        while (s < e - 1 && f[s] == 0) s++;
        while (e > s + 1 && f[e - 1] == 0) e--;
        from[b] = s;
        w[b] = java.util.Arrays.copyOfRange(f, s, e);
        for (int i = 0; i < w[b].length; i++) w[b][i] /= (float) sum;
    }

    private static void fill(Bank k, float[] x, float gain, int hop, float scale, float[][] out, int at) {
        Fft fft = new Fft(k.n);
        float[] mag = new float[k.n / 2 + 1];
        for (int i = 0; i < out.length; i++) {
            fft.magnitude(x, i * hop - k.n / 2, k.win, gain, mag);
            for (int b = 0; b < k.w.length; b++) {
                float s = 0;
                float[] w = k.w[b];
                int f = k.from[b];
                for (int j = 0; j < w.length; j++) s += mag[f + j] * w[j];
                out[i][at + b] = (float) Math.log1p(s * scale);
            }
        }
    }

    /** [время][2 * 64]. */
    static float[][] beat(float[] x, float gain) {
        float[][] out = new float[Math.max(1, x.length / BEAT_HOP)][2 * BANDS];
        fill(mels(1024), x, gain, BEAT_HOP, 2, out, 0);
        fill(mels(4096), x, gain, BEAT_HOP, 2, out, BANDS);
        return out;
    }

    /** [время][252]. */
    static float[][] note(float[] x, float gain) {
        float[][] out = new float[Math.max(1, x.length / NOTE_HOP)][FINE];
        fill(notes(8192, 0, 84), x, gain, NOTE_HOP, 0.8F, out, 0);
        fill(notes(4096, 84, 156), x, gain, NOTE_HOP, 0.8F, out, 84);
        fill(notes(2048, 156, FINE), x, gain, NOTE_HOP, 0.8F, out, 156);
        return out;
    }

    private Spectra() {}
}
