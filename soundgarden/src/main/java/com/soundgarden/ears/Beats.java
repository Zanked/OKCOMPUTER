package com.soundgarden.ears;

import java.util.Arrays;

/** Где доли: сначала темп по кускам (он может плыть, как у живых людей), потом сами доли — по самым вероятным ударам. */
final class Beats {
    private static final double SLOW = 60, FAST = 215;

    /** Начала долей в мс. Темп легко спутать с полуторным или двойным, поэтому пробуем и их: верный тот, где удары ложатся на сетку. */
    static int[] track(float[] pulse, float[][] p, double frame) {
        int t = pulse.length;
        if (t < 200) return grid(t, frame);
        // пульс поверх местного фона
        float[] o = new float[t];
        double avg = 0;
        for (int i = 0; i < Math.min(t, 80); i++) avg += pulse[i] / 80;
        for (int i = 0; i < t; i++) {
            avg += (pulse[i] - avg) * 0.012;
            o[i] = (float) Math.max(0, pulse[i] - avg * 0.7);
        }
        int lo = (int) Math.floor(60000 / FAST / frame), hi = (int) Math.ceil(60000 / SLOW / frame), states = 0;
        double[] period = new double[400];
        for (double q = lo; q <= hi && states < period.length; q *= 1.006) period[states++] = q;
        int win = (int) (9000 / frame), hop = (int) (2000 / frame), n = Math.max(1, (t - win) / hop + 1);
        double[][] like = new double[n][states];
        for (int w = 0; w < n; w++) {
            int a = w * hop, b = Math.min(t, a + win), lags = hi * 4 + 4;
            double[] ac = new double[lags + 2];
            double zero = 1e-6;
            for (int i = a; i < b; i++) zero += o[i] * o[i];
            for (int l = 1; l <= lags; l++) {
                double s = 0;
                for (int i = a; i + l < b; i++) s += o[i] * o[i + l];
                ac[l] = s / zero * (b - a) / Math.max(1, b - a - l);
            }
            for (int s = 0; s < states; s++) {
                double v = 0;
                for (int k = 1; k <= 4; k++) {                             // темп виден и через две, и через четыре доли
                    double at = period[s] * k;
                    int c = (int) Math.round(at);
                    double m = 0;
                    for (int l = Math.max(1, c - k); l <= Math.min(lags, c + k); l++) m = Math.max(m, ac[l] * (1 - 0.12 * Math.abs(l - at)));
                    v += m * (k == 2 || k == 4 ? 1.1 : k == 3 ? 0.6 : 1);
                }
                double bpm = 60000 / (period[s] * frame), oct = Math.log(bpm / 122) / Math.log(2);
                like[w][s] = v * Math.exp(-0.5 * oct * oct / (0.75 * 0.75));
            }
            double max = Arrays.stream(like[w]).max().orElse(1) + 1e-9;
            for (int s = 0; s < states; s++) like[w][s] /= max;
        }
        // темп песни почти не меняется: путь с дешёвыми малыми и дорогими большими шагами
        double[] cost = like[0].clone();
        int[][] from = new int[n][states];
        for (int w = 1; w < n; w++) {
            double[] next = new double[states];
            for (int s = 0; s < states; s++) {
                double best = -1e9;
                for (int q = 0; q < states; q++) {
                    int d = Math.abs(q - s);
                    double c = cost[q] - (d == 0 ? 0 : d <= 4 ? 0.04 * d : 0.9);
                    if (c > best) {
                        best = c;
                        from[w][s] = q;
                    }
                }
                next[s] = best + like[w][s];
            }
            cost = next;
        }
        int s = 0;
        for (int q = 0; q < states; q++) if (cost[q] > cost[s]) s = q;
        double[] tempo = new double[n];
        for (int w = n - 1; w >= 0; w--) {
            tempo[w] = period[s];
            s = from[w][s];
        }
        // отдельные куски, где темп принят за полуторный или двойной, вернуть к общему
        double[] sorted = tempo.clone();
        Arrays.sort(sorted);
        double usual = sorted[n / 2];
        for (int w = 0; w < n; w++) {
            double off = tempo[w] / usual, near = 1;
            for (double q : new double[]{0.5, 2 / 3.0, 0.75, 4 / 3.0, 1.5, 2}) if (Math.abs(Math.log(off / q)) < Math.abs(Math.log(off / near))) near = q;
            tempo[w] /= near;
        }
        int[] best = null;
        double top = -1e9;
        for (double k : new double[]{1, 2 / 3.0, 1.5, 0.5, 2}) {
            double[] q = new double[n];
            double mid = 0;
            for (int w = 0; w < n; w++) mid += (q[w] = tempo[w] * k) / n;
            if (mid < lo * 0.93 || mid > hi * 1.05) continue;
            int[] at = beats(o, q, win, hop, frame);
            double v = fit(at, p, frame, mid * frame) + (k == 1 ? 0.05 : k == 2 || k == 0.5 ? -0.08 : 0);
            if (v > top) {
                top = v;
                best = at;
            }
        }
        return best == null ? beats(o, tempo, win, hop, frame) : best;
    }

    /** Насколько доли похожи на настоящие: удары на восьмых, малый на второй и четвёртой, темп обычный. */
    private static double fit(int[] beats, float[][] p, double frame, double beatMs) {
        double on = 0, all = 1e-6;
        int b = 0;
        for (int i = 1; i + 1 < p.length; i++) for (int k : new int[]{Net.KICK, Net.SNARE, Net.CRASH, Net.HAT, Net.RIDE}) {
            float v = p[i][k];
            if (v < 0.5F || v < p[i - 1][k] || v <= p[i + 1][k]) continue;
            double ms = i * frame;
            while (b + 2 < beats.length && beats[b + 1] <= ms) b++;
            double q = (ms - beats[b]) / Math.max(1, beats[b + 1] - beats[b]), w = k == Net.SNARE ? 1.5 : k <= Net.CRASH && k != Net.HAT && k != Net.RIDE ? 1 : 0.4;
            on += w * (0.35 * Math.cos(q * 8 * Math.PI) + 0.35 * Math.cos(q * 4 * Math.PI) + 0.3 * Math.cos(q * 2 * Math.PI));
            all += w;
        }
        double[] kick = new double[4], snare = new double[4];
        int[] n = new int[4];
        for (int i = 0; i < beats.length; i++) {
            kick[i & 3] += near(p, Net.KICK, beats[i], frame);
            snare[i & 3] += near(p, Net.SNARE, beats[i], frame);
            n[i & 3]++;
        }
        double back = -9;
        for (int f = 0; f < 4; f++) {
            int a = f, c = (f + 1) & 3, d = (f + 2) & 3, e = (f + 3) & 3;
            back = Math.max(back, (snare[c] / Math.max(1, n[c]) + snare[e] / Math.max(1, n[e]) - snare[a] / Math.max(1, n[a]) - snare[d] / Math.max(1, n[d])) / 2 + 0.3 * (kick[a] / Math.max(1, n[a]) - kick[c] / Math.max(1, n[c])));
        }
        double oct = Math.log(60000 / beatMs / 122) / Math.log(2);
        return on / all + 0.5 * back - 0.22 * oct * oct;
    }

    private static int[] beats(float[] o, double[] tempo, int win, int hop, double frame) {
        int t = o.length, n = tempo.length;
        double[] score = new double[t];
        int[] prev = new int[t];
        for (int i = 0; i < t; i++) {
            double w = Math.max(0, Math.min(n - 1, (i - win / 2.0) / hop)), q = tempo[(int) w];
            int w1 = Math.min(n - 1, (int) w + 1);
            if (Math.abs(tempo[w1] / q - 1) < 0.1) q += (tempo[w1] - q) * (w - (int) w);
            double best = -1e9;
            prev[i] = -1;
            for (int j = Math.max(0, (int) (i - q * 1.6)); j <= i - q * 0.62; j++) {
                double d = Math.log((i - j) / q), v = score[j] - 250 * d * d;
                if (v > best) {
                    best = v;
                    prev[i] = j;
                }
            }
            double near = o[i] + 0.45 * ((i > 0 ? o[i - 1] : 0) + (i + 1 < t ? o[i + 1] : 0));
            if (i < q * 1.2 || best < 0) {
                best = Math.max(0, best);
                if (best == 0) prev[i] = -1;
            }
            score[i] = near + best;
        }
        int end = t - 1;
        for (int i = Math.max(0, t - (int) (tempo[n - 1] * 1.5)); i < t; i++) if (score[i] > score[end]) end = i;
        int count = 0;
        for (int i = end; i >= 0; i = prev[i]) count++;
        double[] at = new double[count];
        for (int i = end; i >= 0; i = prev[i]) at[--count] = i;
        // от начала до конца песни: доли есть и там, где ударов нет
        double q0 = tempo[0], q1 = tempo[n - 1];
        int before = (int) Math.floor(at[0] / q0), after = (int) Math.floor((t - 1 - at[at.length - 1]) / q1);
        int[] out = new int[before + at.length + after];
        for (int i = 0; i < before; i++) out[i] = (int) Math.round((at[0] - (before - i) * q0) * frame);
        // лёгкое сглаживание: кадр — 12 мс, а доля у группы ровная
        for (int i = 0; i < at.length; i++) {
            double v = at[i];
            if (i > 1 && i < at.length - 2) {
                double mid = (at[i - 2] + at[i - 1] + at[i + 1] + at[i + 2]) / 4;
                if (Math.abs(mid - v) < 2.5) v = v * 0.4 + mid * 0.6;
            }
            out[before + i] = (int) Math.round(v * frame);
        }
        for (int i = 0; i < after; i++) out[before + at.length + i] = (int) Math.round((at[at.length - 1] + (i + 1) * q1) * frame);
        for (int i = 1; i < out.length; i++) out[i] = Math.max(out[i], out[i - 1] + 60);
        return out;
    }

    private static int[] grid(int t, double frame) {
        int[] out = new int[Math.max(2, (int) (t * frame / 500) + 1)];
        for (int i = 0; i < out.length; i++) out[i] = i * 500;
        return out;
    }

    /** Насколько уверенно слышен инструмент k возле мига ms. */
    private static float near(float[][] p, int k, double ms, double frame) {
        int c = (int) Math.round(ms / frame);
        float m = 0;
        for (int i = Math.max(0, c - 3); i <= Math.min(p.length - 1, c + 3); i++) m = Math.max(m, p[i][k]);
        return m;
    }

    /** Какая доля сильная: там бочка и крэш, а малый — на второй и четвёртой. */
    static int first(int[] beats, float[][] p, double frame) { return first(beats, p, frame, null); }

    /** also — насколько на каждой доле меняется аккорд: меняются они чаще всего на сильную. */
    static int first(int[] beats, float[][] p, double frame, double[] also) {
        double[] s = new double[4];
        if (also != null) for (int b = 0; b < beats.length; b++) for (int q = 0; q < 4; q++) s[(b + 4 - q) % 4] += also[b] * (q == 0 ? 1 : q == 2 ? 0 : -0.5);
        for (int b = 0; b < beats.length; b++) {
            float k = near(p, Net.KICK, beats[b], frame), n = near(p, Net.SNARE, beats[b], frame), c = near(p, Net.CRASH, beats[b], frame);
            s[b % 4] += k + c * 2.2 - n * 1.2;
            s[(b + 1) % 4] += n * 0.9 - k * 0.2;
            s[(b + 2) % 4] += k * 0.35 - c * 0.4 - n;
            s[(b + 3) % 4] += n * 0.9 - k * 0.2;
        }
        int best = 0;
        for (int i = 1; i < 4; i++) if (s[i] > s[best]) best = i;
        return best;
    }

    private Beats() {}
}
