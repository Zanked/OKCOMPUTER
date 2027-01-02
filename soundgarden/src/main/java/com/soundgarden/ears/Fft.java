package com.soundgarden.ears;

/** Быстрое преобразование Фурье: только величины спектра действительного сигнала. */
final class Fft {
    final int n;
    private final float[] cos, sin, re, im;
    private final int[] rev;

    Fft(int n) {
        this.n = n;
        cos = new float[n / 2];
        sin = new float[n / 2];
        re = new float[n];
        im = new float[n];
        rev = new int[n];
        int bits = Integer.numberOfTrailingZeros(n);
        for (int i = 0; i < n / 2; i++) {
            cos[i] = (float) Math.cos(2 * Math.PI * i / n);
            sin[i] = (float) -Math.sin(2 * Math.PI * i / n);
        }
        for (int i = 0; i < n; i++) rev[i] = Integer.reverse(i) >>> 32 - bits;
    }

    /** Кусок x от from (за краями — тишина), умноженный на окно; out — n/2+1 величин. */
    void magnitude(float[] x, int from, float[] window, float gain, float[] out) {
        for (int i = 0; i < n; i++) {
            int j = from + i;
            re[rev[i]] = j >= 0 && j < x.length ? x[j] * window[i] * gain : 0;
        }
        java.util.Arrays.fill(im, 0);
        for (int len = 2; len <= n; len <<= 1) {
            int half = len / 2, step = n / len;
            for (int a = 0; a < n; a += len) for (int k = 0; k < half; k++) {
                int i = a + k, j = i + half;
                float c = cos[k * step], s = sin[k * step], r = re[j] * c - im[j] * s, m = re[j] * s + im[j] * c;
                re[j] = re[i] - r;
                im[j] = im[i] - m;
                re[i] += r;
                im[i] += m;
            }
        }
        for (int i = 0; i <= n / 2; i++) out[i] = (float) Math.sqrt(re[i] * re[i] + im[i] * im[i]);
    }

    static float[] hann(int n) {
        float[] w = new float[n];
        for (int i = 0; i < n; i++) w[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / n));
        return w;
    }
}
