package com.soundgarden.ears;

import java.util.Arrays;

/** Звук любой частоты и любого числа каналов -> моно 22050: с фильтром, чтобы верх не сложился в лишний звон. */
public final class Down {
    private static final int PHASES = 64, HALF = 10;

    private final int channels;
    private final double ratio;
    private final float[][] taps;
    private final int reach;
    private float[] buf = new float[1 << 15], out = new float[1 << 20];
    /** Какому отсчёту исходника соответствует buf[0], сколько там лежит, и сколько уже выдано. */
    private long base;
    private int have, n, in;
    private float sum;

    public Down(double rate, int channels) {
        this.channels = Math.max(1, channels);
        ratio = rate / Ears.RATE;
        double wide = Math.max(1, ratio);
        reach = (int) Math.ceil(HALF * wide);
        taps = new float[PHASES + 1][reach * 2];
        for (int p = 0; p <= PHASES; p++) {
            double s = 0;
            for (int i = 0; i < reach * 2; i++) {
                double t = (i - reach + 1 - (double) p / PHASES) / wide, w = Math.abs(t) >= HALF ? 0 : 0.5 + 0.5 * Math.cos(Math.PI * t / HALF), x = t * 0.94 * Math.PI;
                double v = (Math.abs(x) < 1e-9 ? 1 : Math.sin(x) / x) * w;
                taps[p][i] = (float) v;
                s += v;
            }
            for (int i = 0; i < reach * 2; i++) taps[p][i] /= (float) s;
        }
        have = reach;                                                      // тишина перед началом
        base = -reach;
    }

    /** Следующее число потока: каналы вперемежку. */
    public void add(float v) {
        sum += v;
        if (++in < channels) return;
        in = 0;
        buf[have++] = sum / channels;
        sum = 0;
        if (have == buf.length) flush();
    }

    private void flush() {
        while (true) {
            double at = n * ratio;
            long i = (long) Math.floor(at);
            int from = (int) (i - reach + 1 - base);
            if (from + reach * 2 > have) {
                int keep = Math.min(have, Math.max(0, from));
                System.arraycopy(buf, keep, buf, 0, have - keep);
                have -= keep;
                base += keep;
                return;
            }
            float[] w = taps[(int) Math.round((at - i) * PHASES)];
            float s = 0;
            for (int k = 0; k < w.length; k++) s += w[k] * buf[from + k];
            if (n == out.length) out = Arrays.copyOf(out, out.length * 3 / 2);
            out[n++] = s;
        }
    }

    /** Сколько секунд уже набралось. */
    public double seconds() { return (double) n / Ears.RATE; }

    public float[] done() {
        flush();
        return Arrays.copyOf(out, n);
    }
}
