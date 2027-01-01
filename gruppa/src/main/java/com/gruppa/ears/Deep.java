package com.gruppa.ears;

import com.gruppa.music.Hit;
import com.gruppa.music.Key;
import com.gruppa.music.Song;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.DoubleConsumer;

/**
 * Слушает песню не торопясь. Удары ищут две разные сети и договариваются, потом несколько проходов сверяют такты между собой:
 * что повторяется — правда, одинокое и неуверенное — ошибка. Третья сеть слышит ноты: бас, риффы, аккорды и мелодию голоса.
 */
public final class Deep {
    /** С какой уверенности удар — удар, после сверки тактов. */
    static float[] SURE = {0.90F, 0.79F, 0.80F, 0.35F, 0.45F, 0.60F, 0.50F, 0.5F, 0.55F};
    /** Насколько верить привычке песни. */
    static float[] HABIT = {0.3F, 0.3F, 0, 0.3F, 0.3F, 0, 0.3F, 0, 0.3F};
    private static final int[] GAP = {5, 5, 5, 6, 6, 14, 6, 5, 6};
    private static final double NOTE = 1000.0 * Spectra.NOTE_HOP / Ears.RATE;

    /** x — вся песня: моно, 22050 Гц. */
    public static Score listen(float[] x) throws IOException { return listen(x, d -> {}); }

    /** how — сколько уже сделано, 0..1: зовётся между кусками, там же можно передохнуть. */
    public static Score listen(float[] x, DoubleConsumer how) throws IOException {
        float gain = 0.1F / Ears.loudness(x);
        float[][] fresh = Minds.rhythm(Spectra.beat(x, gain), d -> how.accept(0.1 + d * 0.25)), p = mix(Ears.net().run(Ears.mel(x, gain)), fresh, 0.5F);
        boolean sings = Ears.sung(Ears.voice(fresh)) > Ears.SINGS;          // поёт ли кто-то вообще, знает новая сеть, а где именно — лучше слышат обе
        int[] beats = Beats.track(Ears.pulse(p), p, Ears.FRAME);
        List<List<Ears.Peak>> hits = new ArrayList<>();
        for (int k = 0; k < Net.OUTS; k++) hits.add(k == Net.VOICE ? List.of() : settle(p, k, beats));
        Minds.Notes n = Minds.notes(Spectra.note(x, gain), d -> how.accept(0.4 + d * 0.55));
        double[][] c = chords(n, beats);
        int first = Beats.first(beats, p, Ears.FRAME, turns(c));
        Harmony h = new Harmony(x, gain, beats, first, c);
        byte[] voice = sings ? Ears.voice(p, 0.5F, 0.35F) : Ears.voice(p);
        return new Score(beats, first, h.chords, Ears.power(x, gain, p, beats), h.key, Ears.drums(hits.subList(0, 6)), guitar(n, hits.get(Net.STRUM), beats, h), bass(n, hits.get(Net.BASS), beats, h), voice, melody(n, p), sings, true);
    }

    /** Мнения двух сетей вместе: a — ещё не сжатые в вероятность, b — уже; old — доля первой. Голосу новая сеть верит больше: она училась отличать его от гитары и саксофона. */
    static float[][] mix(float[][] a, float[][] b, float old) {
        float[][] p = new float[b.length][Net.OUTS];
        for (int i = 0; i < p.length; i++) for (int k = 0; k < Net.OUTS; k++) {
            float w = k == Net.VOICE ? VOICE : old;
            p[i][k] = sig(w * (i < a.length ? a[i][k] : -6) + (1 - w) * logit(b[i][k]));
        }
        return p;
    }

    static float VOICE = 0.4F;

    private static float sig(float v) { return (float) (1 / (1 + Math.exp(-v))); }
    private static float logit(float p) {
        double q = Math.max(1e-4, Math.min(1 - 1e-4, p));
        return (float) Math.log(q / (1 - q));
    }

    // ---------------------------------------------------------------- удары
    private record Hint(int frame, float raw) {}

    /** Несколько проходов: вероятность удара поправляется тем, бьют ли в это место такта в соседних тактах. */
    static List<Ears.Peak> settle(float[][] p, int k, int[] beats) {
        int t = p.length, n = beats.length;
        List<Hint> c = new ArrayList<>();
        for (int i = 1; i < t - 1; i++) {
            float v = p[i][k];
            if (v < 0.06F || v < p[i - 1][k] || v <= p[i + 1][k]) continue;
            if (!c.isEmpty() && i - c.getLast().frame < 4) {
                if (v > c.getLast().raw) c.set(c.size() - 1, new Hint(i, v));
            } else c.add(new Hint(i, v));
        }
        float[] now = new float[t];
        for (Hint q : c) now[q.frame] = q.raw;
        if (n >= 20 && HABIT[k] > 0) for (int pass = 0; pass < 4; pass++) {
            double base = 0;
            int slots = 0;
            for (int b = 0; b + 1 < n; b++) for (int q = 0; q < 4; q++, slots++) base += near(now, (beats[b] + (beats[b + 1] - beats[b]) * q / 4.0) / Ears.FRAME);
            float usual = logit((float) (base / slots + 0.02));
            boolean[] spine = spine(now, beats, k);
            float[] next = new float[t];
            for (Hint q : c) {
                double at = where(beats, q.frame * Ears.FRAME), sum = 0.06, all = 0.5;
                for (int bar = -8; bar <= 8; bar++) {
                    double o = at + bar * 4;
                    if (bar == 0 || o < 0 || o > n - 1.01) continue;
                    double w = 1 / (1 + 0.25 * Math.abs(bar)) * (bar % 2 == 0 ? 1.25 : 1);
                    sum += w * near(now, time(beats, o) / Ears.FRAME);
                    all += w;
                }
                float shift = (spine[Math.floorMod(Math.round(at * 4), 16)] ? SPINE : HABIT[k]) * (logit((float) (sum / all)) - usual);
                next[q.frame] = sig(logit(q.raw) + Math.max(-2, Math.min(3, shift)));
            }
            now = next;
        }
        List<Ears.Peak> out = new ArrayList<>();
        for (Hint q : c) {
            float v = now[q.frame];
            if (v < SURE[k]) continue;
            float l = p[q.frame - 1][k], r = p[q.frame + 1][k], den = l - 2 * q.raw + r;
            double at = q.frame + (den == 0 ? 0 : Math.max(-0.5, Math.min(0.5, 0.5 * (l - r) / den)));
            if (!out.isEmpty() && at - out.getLast().frame() < GAP[k]) {
                if (v > out.getLast().sure()) out.set(out.size() - 1, new Ears.Peak(at, v));
            } else out.add(new Ears.Peak(at, v));
        }
        return out;
    }

    static float SPINE = 0.8F, CLEAR = 0.4F;

    /** Костяк ритма: места такта, куда малый бьёт почти всегда. Там его легко заслоняет бочка или гитара, поэтому верим привычке больше. */
    private static boolean[] spine(float[] now, int[] beats, int k) {
        boolean[] out = new boolean[16];
        if (k != Net.SNARE) return out;
        int bars = (beats.length - 1) / 4;
        for (int q = 0; q < 16; q++) {
            float[] v = new float[bars];
            for (int b = 0; b < bars; b++) v[b] = near(now, time(beats, b * 4 + q / 4.0) / Ears.FRAME);
            java.util.Arrays.sort(v);
            out[q] = bars >= 6 && v[bars / 2] > CLEAR && v[bars / 4] > CLEAR / 3;
        }
        return out;
    }

    private static float near(float[] v, double frame) {
        int c = (int) Math.round(frame);
        float m = 0;
        for (int i = Math.max(0, c - 3); i <= Math.min(v.length - 1, c + 3); i++) m = Math.max(m, v[i]);
        return m;
    }

    private static double where(int[] beats, double ms) {
        int i = java.util.Arrays.binarySearch(beats, (int) ms);
        i = Math.max(0, Math.min(beats.length - 2, i >= 0 ? i : -i - 2));
        return i + (ms - beats[i]) / Math.max(1, beats[i + 1] - beats[i]);
    }

    private static double time(int[] beats, double at) {
        int i = Math.max(0, Math.min(beats.length - 2, (int) at));
        return beats[i] + (at - i) * (beats[i + 1] - beats[i]);
    }

    // ---------------------------------------------------------------- ноты
    /** Мнение сети об аккорде, усреднённое по доле. */
    private static double[][] chords(Minds.Notes n, int[] beats) {
        double[][] out = new double[beats.length][24];
        for (int b = 0; b < beats.length; b++) {
            int a = (int) (beats[b] / NOTE), z = b + 1 < beats.length ? (int) (beats[b + 1] / NOTE) : a + 20, c = 0;
            for (int i = Math.max(0, a); i < Math.min(n.chord().length, Math.max(a + 1, z)); i++, c++) for (int k = 0; k < 24; k++) out[b][k] += n.chord()[i][k + 1];
            for (int k = 0; k < 24; k++) out[b][k] = c == 0 ? 1 / 24.0 : out[b][k] / c;
        }
        return out;
    }

    static double TURN = 1.5;

    /** Где меняются аккорды: чем непохожее две доли до и две после, тем больше. */
    private static double[] turns(double[][] c) {
        double[] out = new double[c.length];
        for (int b = 1; b < c.length; b++) {
            double same = 0, x = 1e-9, y = 1e-9;
            for (int k = 0; k < 24; k++) {
                double u = c[b - 1][k] + (b > 1 ? c[b - 2][k] : 0), v = c[b][k] + (b + 1 < c.length ? c[b + 1][k] : 0);
                same += u * v;
                x += u * u;
                y += v * v;
            }
            out[b] = TURN * (1 - same / Math.sqrt(x * y));
        }
        return out;
    }

    /** Самый вероятный путь по нотам: прыгать с ноты на ноту чуть дорого, поэтому случайных писков нет. 0 — тишина. */
    private static int[] path(float[][] p, double pay) {
        int t = p.length, s = t == 0 ? 0 : p[0].length;
        int[] out = new int[t];
        if (t == 0) return out;
        int[][] from = new int[t][s];
        double[] cost = new double[s];
        for (int i = 0; i < t; i++) {
            int top = 0;
            for (int k = 1; k < s; k++) if (cost[k] > cost[top]) top = k;
            double jump = cost[top] - pay;
            for (int k = 0; k < s; k++) {
                from[i][k] = cost[k] >= jump ? k : top;
                cost[k] = Math.max(cost[k], jump) + Math.log(p[i][k] + 1e-4);
            }
        }
        int k = 0;
        for (int i = 1; i < s; i++) if (cost[i] > cost[k]) k = i;
        for (int i = t - 1; i >= 0; i--) {
            out[i] = k;
            k = from[i][k];
        }
        return out;
    }

    static double PAY = 3, BASS = 0.22, ODD = 0.5;

    /** Бас: когда взята нота, говорит ритм, какая — ноты. Слышна не всегда: тогда — основной тон аккорда. */
    private static List<Song.Ev> bass(Minds.Notes n, List<Ears.Peak> hits, int[] beats, Harmony h) {
        float[][] p = n.bass();
        int[] way = path(p, PAY);
        List<Integer> at = new ArrayList<>();
        for (Ears.Peak k : hits) at.add((int) Math.round(k.frame() * Ears.FRAME / NOTE));
        for (int i = 1; i < way.length; i++) {                             // нота сменилась, а удара не слышно — связная игра
            int q = i;
            if (way[i] != way[i - 1] && way[i] > 0 && at.stream().noneMatch(a -> Math.abs(a - q) < 4)) at.add(i);
        }
        at.sort(Comparator.naturalOrder());
        List<Song.Ev> out = new ArrayList<>();
        for (int j = 0; j < at.size(); j++) {
            int a = Math.max(0, at.get(j)), z = Math.min(way.length, j + 1 < at.size() ? at.get(j + 1) : a + 90), best = 0;
            if (z <= a) continue;
            double[] sum = new double[p[0].length];
            for (int i = a; i < Math.min(z, a + 40); i++) for (int k = 1; k < sum.length; k++) sum[k] += p[i][k];
            for (int k = 1; k < sum.length; k++) if (sum[k] > sum[best]) best = k;
            int ms = (int) Math.round(at.get(j) * NOTE), c = Ears.chord(h, beats, ms), note = best + Spectra.LOW - 1, e = a + 1;
            double sure = sum[best] / Math.min(40, z - a);
            boolean fits = h.key.fits(2, note) || Math.floorMod(note - c % 12 - 7, 12) == 0 || Math.floorMod(note - c % 12 - (c >= 12 ? 3 : 4), 12) == 0;
            if (sure < (fits ? BASS : ODD)) note = Key.bassRoot(c % 12);   // чужая для песни нота должна быть слышна отчётливо
            while (e < z && way[e] > 0) e++;
            while (note < 28) note += 12;
            while (note > 55) note -= 12;
            for (Ears.Peak k : hits) if (Math.abs(k.frame() * Ears.FRAME - ms) < NOTE) ms = Ears.ms(k.frame());
            out.add(new Song.Ev(ms, Hit.of(Hit.NOTE, note, 0, 0, 12, Hit.AMP), (int) Math.min(4000, (e - a) * NOTE), false));
        }
        return out;
    }

    static float ON = 0.45F, STAY = 0.4F;

    /** Гитара: одна-две ноты разом — рифф или соло, больше — удар по струнам с аккордом этого места. */
    private static List<Song.Ev> guitar(Minds.Notes n, List<Ears.Peak> strums, int[] beats, Harmony h) {
        float[][] on = n.on(), no = n.notes();
        int t = on.length;
        List<int[]> got = new ArrayList<>();                               // кадр, нота, длина
        for (int f = 40 - Spectra.LOW; f < 84; f++) for (int i = 1; i < t - 1; i++) {
            if (on[i][f] < ON || on[i][f] < on[i - 1][f] || on[i][f] <= on[i + 1][f]) continue;
            int e = i + 1;
            while (e < t && no[e][f] > STAY) e++;
            if (e - i >= 2) got.add(new int[]{i, f + Spectra.LOW, e - i});
        }
        got.sort(Comparator.comparingInt((int[] g) -> g[0]).thenComparingInt(g -> g[1]));
        List<Song.Ev> out = new ArrayList<>();
        boolean[] used = new boolean[strums.size()];
        for (int i = 0; i < got.size(); ) {
            int j = i, a = got.get(i)[0];
            while (j < got.size() && got.get(j)[0] - a <= 3) j++;
            List<int[]> now = got.subList(i, j);
            i = j;
            int ms = (int) Math.round(a * NOTE), close = -1;
            for (int k = 0; k < strums.size(); k++) if (Math.abs(strums.get(k).frame() * Ears.FRAME - ms) < 45) close = k;
            if (close >= 0) ms = Ears.ms(strums.get(close).frame());
            java.util.Set<Integer> kinds = new java.util.HashSet<>();
            for (int[] g : now) kinds.add(g[1] % 12);
            int len = now.stream().mapToInt(g -> g[2]).max().orElse(1);
            if (kinds.size() >= 3 || kinds.size() == 2 && close >= 0) {
                if (close >= 0) used[close] = true;
                out.add(strum(ms, now.getFirst()[1], kinds, beats, h, close >= 0 ? strums.get(close).sure() : 0.6F, (int) (len * NOTE)));
            } else {
                if (close >= 0) used[close] = true;
                int top = now.getLast()[1];                                // октавы и двойные ноты: ведёт верхняя
                while (top > 88) top -= 12;
                out.add(new Song.Ev(ms, Hit.of(Hit.NOTE, top, 0, 0, 13, Hit.AMP), (int) Math.min(4000, len * NOTE), false));
            }
        }
        for (int k = 0; k < used.length; k++) if (!used[k]) {
            int ms = Ears.ms(strums.get(k).frame());
            if (out.stream().noneMatch(e -> Math.abs(e.ms() - ms) < 60)) out.add(strum(ms, -1, java.util.Set.of(), beats, h, strums.get(k).sure(), 300));
        }
        out.sort(Comparator.comparingInt(Song.Ev::ms));
        return out;
    }

    private static Song.Ev strum(int ms, int low, java.util.Set<Integer> kinds, int[] beats, Harmony h, float sure, int len) {
        int c = Ears.chord(h, beats, ms), root = c % 12, q = c / 12;
        if (low >= 0 && low % 12 != root && kinds.contains((low + 7) % 12) && !kinds.contains(root)) {   // взят другой аккорд, чем держится вокруг
            root = low % 12;
            q = kinds.contains((root + 4) % 12) ? 0 : kinds.contains((root + 3) % 12) || h.key.find(root, 1) >= 0 ? 1 : 0;
        }
        double in = where(beats, ms + 25);
        int i = Math.max(0, Math.min(beats.length - 2, (int) in)), len4 = beats[i + 1] - beats[i];
        boolean up = len4 > 420 ? Math.floorMod(Math.round((in - i) * 4), 2) == 1 : Math.floorMod(Math.round((in - i) * 2), 2) == 1;
        return new Song.Ev(ms, Hit.of(up ? Hit.UP : Hit.DOWN, Key.guitarRoot(root), q, 0, Ears.vel(sure), Hit.AMP), Math.min(4000, len), false);
    }

    /** Мелодия голоса: ровные куски высоты, только там, где поют. */
    private static List<Song.Ev> melody(Minds.Notes n, float[][] p) {
        int[] way = path(n.voice(), 4);
        List<Song.Ev> out = new ArrayList<>();
        for (int i = 0; i < way.length; ) {
            int j = i;
            while (j < way.length && way[j] == way[i]) j++;
            float sung = 0;
            for (int k = i; k < j; k++) sung += k * 2 < p.length ? p[k * 2][Net.VOICE] : 0;
            if (way[i] > 0 && j - i >= 4 && sung / (j - i) > 0.3F) out.add(new Song.Ev((int) Math.round(i * NOTE), Hit.of(Hit.NOTE, Math.max(40, way[i] + 35), 0, 0, 13, Hit.AMP), (int) Math.min(4000, (j - i) * NOTE), false));
            i = j;
        }
        // голос скользит от ноты к ноте: короткие промежуточные — не ноты, их время достаётся соседке
        List<Song.Ev> clean = new ArrayList<>();
        for (int i = 0; i < out.size(); i++) {
            Song.Ev e = out.get(i), last = clean.isEmpty() ? null : clean.getLast();
            boolean led = last != null && e.ms() - last.ms() - last.len() < 60, leads = i + 1 < out.size() && out.get(i + 1).ms() - e.ms() - e.len() < 60;
            if (e.len() < 125 && (led || leads)) {
                if (led) clean.set(clean.size() - 1, new Song.Ev(last.ms(), last.hit(), Math.min(4000, e.ms() + e.len() - last.ms()), false));
            } else if (led && Hit.value(last.hit()) == Hit.value(e.hit()) && e.ms() - last.ms() + e.len() < 4000) clean.set(clean.size() - 1, new Song.Ev(last.ms(), last.hit(), e.ms() + e.len() - last.ms(), false));
            else clean.add(e);
        }
        return clean;
    }

    private Deep() {}
}
