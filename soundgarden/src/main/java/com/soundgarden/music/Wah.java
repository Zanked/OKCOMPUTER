package com.soundgarden.music;

/** Педаль «вау»: узкий фильтр, который открывается на каждой ноте. Считается один раз на запись, дальше это обычный звук. */
public final class Wah {
    private static final double LOW = 420, HIGH = 2300, Q = 4.2;

    /** Насколько открыт фильтр через t секунд после удара: быстро вверх, плавно вниз и дальше покачивается. */
    static double open(double t) {
        double up = Math.min(1, t / 0.07), down = Math.exp(-Math.max(0, t - 0.07) / 0.20);
        return up * down + (1 - down) * (0.16 + 0.14 * Math.sin(2 * Math.PI * 2.4 * t));
    }

    /** @param loop звук идёт по кругу: фильтр качается целое число раз, чтобы стыка не было */
    public static short[] apply(short[] in, int rate, boolean loop) {
        int n = in.length;
        short[] out = new short[n];
        if (n == 0) return out;
        double sec = n / (double) rate, turns = Math.max(1, Math.round(sec * 1.6)), low = 0, band = 0, was = 0, got = 0, f = 0;
        float[] y = new float[n];
        for (int pass = loop ? 0 : 1; pass < 2; pass++) for (int i = 0; i < n; i++) {     // по кругу — второй проход начинается с готовым фильтром
            if (i % 32 == 0) {
                double o = loop ? 0.34 - 0.30 * Math.cos(2 * Math.PI * turns * i / n) : open(i / (double) rate);
                f = 2 * Math.sin(Math.PI * Math.min(rate * 0.16, LOW * Math.pow(HIGH / LOW, o)) / rate);
            }
            double x = in[i] / 32768.0;
            for (int k = 0; k < 2; k++) {
                low += f * band * 0.5;
                band += f * 0.5 * (x - low - band / Q);
            }
            y[i] = (float) (band * 0.95 + x * 0.16);
        }
        for (int i = 0; i < n; i++) {
            was += in[i] / 32768.0 * in[i] / 32768.0;
            got += y[i] * y[i];
        }
        double gain = Math.min(4, Math.sqrt(was / Math.max(1e-9, got)) * 1.05);
        for (int i = 0; i < n; i++) out[i] = (short) Math.round(Math.tanh(y[i] * gain) * 32000);
        return out;
    }

    private Wah() {}
}
