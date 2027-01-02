package com.soundgarden.ears;

import com.soundgarden.music.Key;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Аккорды и тональность: какие из двенадцати нот звучат в каждой доле. */
final class Harmony {
    private static final int N = 8192, HOP = 2048;
    private static final double[] MAJOR = {6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88}, MINOR = {6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17};

    static double OWN = 1, NET = 0.3;
    byte[] chords;
    final Key key;

    Harmony(float[] x, float gain, int[] beats, int first) { this(x, gain, beats, first, null); }

    /** also — что об аккорде каждой доли думает сеть: [доля][24], вероятности; null — не спрашивали. */
    Harmony(float[] x, float gain, int[] beats, int first, double[][] also) {
        Fft fft = new Fft(N);
        float[] win = Fft.hann(N), mag = new float[N / 2 + 1];
        int t = Math.max(1, x.length / HOP), lo = 28, hi = 88;
        float[][] notes = new float[t][(hi - lo) * 3];                     // по трети полутона — чтобы найти строй записи
        for (int i = 0; i < t; i++) {
            fft.magnitude(x, i * HOP - N / 2, win, gain, mag);
            for (int k = 0; k < notes[i].length; k++) {
                double f = 440 * Math.pow(2, (lo + (k - 1) / 3.0 - 69) / 12), w = Math.max(1, f * 0.0096 * N / Ears.RATE), c = f * N / Ears.RATE;
                float m = 0;
                for (int b = (int) Math.round(c - w); b <= Math.round(c + w); b++) if (b > 0 && b < mag.length) m = Math.max(m, mag[b]);
                notes[i][k] = (float) Math.log1p(m * 0.4);
            }
        }
        double[] tune = new double[3];
        for (float[] r : notes) for (int k = 36; k < r.length - 1; k++) if (r[k] > r[k - 1] && r[k] >= r[k + 1]) tune[k % 3] += r[k];
        int off = 0;
        for (int i = 1; i < 3; i++) if (tune[i] > tune[off] * (off == 1 ? 1.15 : 1) || i == 1 && tune[1] * 1.15 > tune[0]) off = i;
        int n = beats.length;
        double[][] high = new double[n][12], low = new double[n][12];
        for (int b = 0; b < n; b++) {
            int a = (int) Math.round(beats[b] * Ears.RATE / 1000.0 / HOP), z = Math.max(a + 1, b + 1 < n ? (int) Math.round(beats[b + 1] * Ears.RATE / 1000.0 / HOP) : a + 5);
            for (int i = Math.max(0, a); i < Math.min(t, z); i++) for (int m = 0; m < hi - lo; m++) {
                int k = m * 3 + off;
                float v = notes[i][k], round = 0;
                int c = 0;
                for (int j = Math.max(0, k - 9); j <= Math.min(notes[i].length - 1, k + 9); j++, c++) round += notes[i][j];
                v = Math.max(0, v - round / c);                            // только то, что торчит над соседями
                int pitch = (lo + m) % 12;
                if (lo + m < 50) low[b][pitch] += v;
                if (lo + m >= 40) high[b][pitch] += v * (lo + m < 76 ? 1 : 0.5);
            }
            norm(high[b]);
            norm(low[b]);
        }
        double[] all = new double[12];
        for (int b = 0; b < n; b++) for (int i = 0; i < 12; i++) all[i] += high[b][i] + low[b][i] * 0.8;
        // аккорды: трезвучия и квинты (у тяжёлых гитар терции нет), бас подсказывает основной тон
        int s = 24;
        double[][] like = new double[n][s];
        for (int b = 0; b < n; b++) for (int c = 0; c < s; c++) {
            int r = c % 12, third = (r + (c >= 12 ? 3 : 4)) % 12, other = (r + (c >= 12 ? 4 : 3)) % 12, fifth = (r + 7) % 12;
            double out = 0;
            for (int i = 0; i < 12; i++) if (i != r && i != third && i != fifth) out += high[b][i];
            like[b][c] = high[b][r] * 1.15 + high[b][third] * 0.8 + high[b][fifth] - other(high[b], other) - out * 0.28 + low[b][r] * 1.0 + low[b][fifth] * 0.25;
        }
        if (also != null) for (int b = 0; b < n; b++) for (int c = 0; c < s; c++) like[b][c] = like[b][c] * OWN + NET * (Math.log(also[b][c] + 0.03) + 3.5);
        Key guess = key(all, null);
        for (double[] l : like) for (int c = 0; c < s; c++) if (guess.find(c % 12, c / 12) >= 0 && guess.chordQ(guess.find(c % 12, c / 12)) == c / 12) l[c] += 0.12;
        chords = new byte[n];
        int[][] from = new int[Math.max(1, n)][s];
        double[] cost = n == 0 ? new double[s] : like[0].clone();
        for (int b = 1; b < n; b++) {
            int place = Math.floorMod(b - first, 4);
            double pay = place == 0 ? 0.45 : place == 2 ? 0.75 : 1.25;       // аккорды меняются на сильную долю
            int top = 0;
            for (int c = 1; c < s; c++) if (cost[c] > cost[top]) top = c;
            double[] next = new double[s];
            for (int c = 0; c < s; c++) {
                boolean stay = cost[c] >= cost[top] - pay;
                from[b][c] = stay ? c : top;
                next[c] = like[b][c] + (stay ? cost[c] : cost[top] - pay);
            }
            cost = next;
        }
        int c = 0;
        for (int i = 1; i < s; i++) if (cost[i] > cost[c]) c = i;
        for (int b = n - 1; b >= 0; b--) {
            chords[b] = (byte) c;
            c = from[b][c];
        }
        double[] time = new double[s];
        for (byte q : chords) time[q]++;
        Key k = key(all, time);
        // мажор или минор: у квинт терции нет, тогда решает тональность; один и тот же аккорд не скачет туда-сюда
        for (int r = 0; r < 12; r++) {
            double major = 0, minor = 0;
            for (int b = 0; b < n; b++) if (chords[b] % 12 == r) {
                major += high[b][(r + 4) % 12];
                minor += high[b][(r + 3) % 12];
            }
            int i = k.find(r, 0), usual = i < 0 ? -1 : k.chordQ(i);
            if (usual >= 0) for (int m = 0; m < 2; m++) if (k.find(r, m) >= 0 && k.chordQ(k.find(r, m)) == m && r == k.root()) usual = k.minor() ? 1 : 0;
            int quality = usual == 1 ? major > minor * 1.7 + 1 ? 0 : 1 : usual == 0 ? minor > major * 1.7 + 1 ? 1 : 0 : minor > major ? 1 : 0;
            for (int b = 0; b < n; b++) if (chords[b] % 12 == r) chords[b] = (byte) (r + quality * 12);
        }
        java.util.Arrays.fill(time, 0);
        for (byte q : chords) time[q]++;
        key = new Key(k.root(), k.minor(), eight(k, time));
    }

    /** Тональность, которую назвал сам игрок, с аккордами этой песни. */
    static Key key(int root, boolean minor, byte[] chords) {
        double[] time = new double[24];
        for (byte q : chords) time[q]++;
        Key k = new Key(root, minor);
        return new Key(root, minor, eight(k, time));
    }

    private static double other(double[] h, int i) { return h[i] * 0.55; }

    private static void norm(double[] v) {
        double s = 1e-6;
        for (double q : v) s = Math.max(s, q);
        for (int i = 0; i < v.length; i++) v[i] /= s;
    }

    private Key key(double[] all, double[] time) {
        double loud = Arrays.stream(all).max().orElse(1) + 1e-9;
        double best = -1e9, mean = Arrays.stream(all).average().orElse(0);
        Key out = new Key(4, true);
        double sum = time == null ? 1 : Arrays.stream(time).sum() + 1e-9;
        for (int r = 0; r < 12; r++) for (int m = 0; m < 2; m++) {
            double[] p = m == 0 ? MAJOR : MINOR;
            double pm = Arrays.stream(p).average().orElse(0), a = 0, x = 1e-9, y = 1e-9;
            for (int i = 0; i < 12; i++) {
                double u = all[(r + i) % 12] - mean, v = p[i] - pm;
                a += u * v;
                x += u * u;
                y += v * v;
            }
            double v = a / Math.sqrt(x * y);
            if (time != null) {                                            // по основным тонам: какие ступени звучат и сколько
                double in = 0;
                int[] steps = m == 0 ? new int[]{0, 2, 4, 5, 7, 9} : new int[]{0, 3, 5, 7, 8, 10};
                for (int q : steps) in += time[(r + q) % 12] + time[(r + q) % 12 + 12];
                v = v * 0.7 + in / sum + (time[r] + time[r + 12]) / sum * 0.7 + (all[(r + (m == 0 ? 4 : 3)) % 12] - all[(r + (m == 0 ? 3 : 4)) % 12]) / loud * 0.45 + (chords[0] % 12 == r ? 0.10 : 0) + (chords[chords.length - 1] % 12 == r ? 0.15 : 0);
            }
            if (v > best) {
                best = v;
                out = new Key(r, m == 1);
            }
        }
        return out;
    }

    /** Восемь клавиш — восемь аккордов этой песни: первой тоника, дальше по ступеням вверх; свободные места — обычные аккорды тональности. */
    private static List<Integer> eight(Key k, double[] time) {
        List<Integer> used = new ArrayList<>(), out = new ArrayList<>();
        int tonic = k.root() + (k.minor() ? 12 : 0);
        double sum = Arrays.stream(time).sum();
        for (int c = 0; c < 24; c++) if (c != tonic && time[c] > sum * 0.015) used.add(c);
        used.sort((a, b) -> Double.compare(time[b], time[a]));
        out.add(tonic);
        for (int c : used) if (out.size() < 8) out.add(c);
        for (int i = 0; i < 8 && out.size() < 8; i++) {
            int c = k.chordPitch(i) + k.chordQ(i) * 12;
            if (out.stream().noneMatch(q -> q % 12 == c % 12)) out.add(c);
        }
        for (int i = 0; i < 8 && out.size() < 8; i++) {
            int c = k.chordPitch(i) + k.chordQ(i) * 12;
            if (!out.contains(c)) out.add(c);
        }
        for (int i = 0; i < 24 && out.size() < 8; i++) if (!out.contains(i)) out.add(i);
        out.sort((a, b) -> Math.floorMod(a - k.root(), 12) * 2 + a / 12 - Math.floorMod(b - k.root(), 12) * 2 - b / 12);
        out.remove((Integer) tonic);
        out.addFirst(tonic);
        return out;
    }
}
