package com.gruppa.ears;

import com.gruppa.music.Hit;
import com.gruppa.music.Key;
import com.gruppa.music.Song;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Слушает песню целиком и записывает её по-своему: где доли, кто когда ударил, какие аккорды, где голос. */
public final class Ears {
    /** Частота звука, с которой работает слух. */
    public static final int RATE = 22050;
    private static final int N = 1024, HOP = 256;
    /** Кадр слуха, мс. */
    static final double FRAME = 1000.0 * HOP / RATE;
    /** С какой уверенности удар считается ударом. */
    private static final float[] SURE = {0.72F, 0.68F, 0.72F, 0.62F, 0.66F, 0.72F, 0.62F, 0.5F, 0.55F};

    private static Net net;

    static synchronized Net net() throws IOException {
        if (net == null) net = Net.load();
        return net;
    }

    /** x — вся песня: моно, 22050 Гц. */
    public static Score listen(float[] x) throws IOException {
        float gain = 0.1F / loudness(x);
        float[][] p = net().run(mel(x, gain));
        for (float[] r : p) for (int i = 0; i < r.length; i++) r[i] = (float) (1 / (1 + Math.exp(-r[i])));
        float[] pulse = pulse(p);
        int[] beats = Beats.track(pulse, p, FRAME);
        int first = Beats.first(beats, p, FRAME);
        Harmony h = new Harmony(x, gain, beats, first);
        List<Song.Ev> drums = drums(p, beats, first);
        byte[] voice = voice(p);
        return new Score(beats, first, h.chords, power(x, gain, p, beats), h.key, drums, guitar(p, beats, h), bass(p, beats, h), voice, List.of(), asked(x, gain, p), false);
    }

    /** Громкость песни: среднее по громкой половине. Так же считалось при обучении. */
    static float loudness(float[] x) {
        int n = 2205, k = x.length / n;
        if (k < 2) return 0.1F;
        double[] e = new double[k];
        for (int i = 0; i < k; i++) {
            for (int j = i * n; j < i * n + n; j++) e[i] += x[j] * x[j];
            e[i] /= n;
        }
        Arrays.sort(e);
        double s = 0;
        for (int i = k / 2; i < k; i++) s += e[i];
        return (float) Math.sqrt(s / (k - k / 2) + 1e-12);
    }

    private static double hz(double mel) { return 700 * (Math.pow(10, mel / 2595) - 1); }
    private static double melOf(double hz) { return 2595 * Math.log10(1 + hz / 700); }

    static float[][] mel(float[] x, float gain) {
        int bins = N / 2 + 1;
        int[] from = new int[Net.BANDS];
        float[][] w = new float[Net.BANDS][];
        double lo = melOf(30), hi = melOf(10500);
        for (int b = 0; b < Net.BANDS; b++) {
            double a = hz(lo + (hi - lo) * b / (Net.BANDS + 1)), c = hz(lo + (hi - lo) * (b + 1) / (Net.BANDS + 1)), d = hz(lo + (hi - lo) * (b + 2) / (Net.BANDS + 1));
            float[] f = new float[bins];
            double sum = 0;
            for (int i = 0; i < bins; i++) {
                double q = (double) i * RATE / N;
                f[i] = (float) Math.max(0, Math.min((q - a) / (c - a), (d - q) / (d - c)));
                sum += f[i];
            }
            if (sum < 1e-3) {
                f[(int) Math.rint(c * N / RATE)] = 1;
                sum += 1;
            }
            int s = 0, e = bins;
            while (f[s] == 0) s++;
            while (f[e - 1] == 0) e--;
            from[b] = s;
            w[b] = Arrays.copyOfRange(f, s, e);
            for (int i = 0; i < w[b].length; i++) w[b][i] /= (float) sum;
        }
        Fft fft = new Fft(N);
        float[] win = Fft.hann(N), mag = new float[bins];
        int t = Math.max(1, x.length / HOP);
        float[][] out = new float[t][Net.BANDS];
        for (int i = 0; i < t; i++) {
            fft.magnitude(x, i * HOP - N / 2, win, gain, mag);
            for (int b = 0; b < Net.BANDS; b++) {
                float s = 0;
                for (int j = 0; j < w[b].length; j++) s += mag[from[b] + j] * w[b][j];
                out[i][b] = (float) Math.log1p(s * 2);
            }
        }
        return out;
    }

    /** Общий пульс: всё, что похоже на удар. */
    static float[] pulse(float[][] p) {
        float[] o = new float[p.length];
        for (int i = 0; i < p.length; i++) {
            float[] r = p[i];
            o[i] = r[Net.KICK] + r[Net.SNARE] * 0.88F + r[Net.CRASH] * 0.5F + r[Net.STRUM] * 0.55F + r[Net.HAT] * 0.35F + r[Net.RIDE] * 0.35F + r[Net.BASS] * 0.35F;
        }
        return o;
    }

    // ---------------------------------------------------------------- удары
    record Peak(double frame, float sure) {}

    private static List<Peak> peaks(float[][] p, int k, float[] lift, float th, int gap) {
        List<Peak> out = new ArrayList<>();
        for (int i = 1; i < p.length - 1; i++) {
            float v = p[i][k] + (lift == null ? 0 : lift[i]);
            if (v < th || p[i][k] < 0.25F || p[i][k] < p[i - 1][k] || p[i][k] <= p[i + 1][k]) continue;
            float l = p[i - 1][k], r = p[i + 1][k], den = l - 2 * p[i][k] + r;
            double at = i + (den == 0 ? 0 : Math.max(-0.5, Math.min(0.5, 0.5 * (l - r) / den)));
            if (!out.isEmpty() && at - out.getLast().frame < gap) {
                if (p[i][k] > out.getLast().sure) out.set(out.size() - 1, new Peak(at, p[i][k]));
            } else out.add(new Peak(at, p[i][k]));
        }
        return out;
    }

    /**
     * Музыка повторяется: удар, который есть на этом месте такта в соседних тактах, вероятнее; одинокий и мимо сетки — сомнителен.
     * Ответ — прибавка к уверенности для каждого кадра.
     */
    private static float[] lift(float[][] p, int k, int[] beats, float weight) {
        int t = p.length, nb = beats.length - 1;
        float[] out = new float[t];
        if (nb < 16) return out;
        int slots = nb * 4;
        float[] at = new float[slots];
        for (int b = 0; b < nb; b++) for (int q = 0; q < 4; q++) {
            int c = (int) Math.round((beats[b] + (beats[b + 1] - beats[b]) * q / 4.0) / FRAME);
            for (int i = Math.max(0, c - 2); i <= Math.min(t - 1, c + 2); i++) at[b * 4 + q] = Math.max(at[b * 4 + q], p[i][k]);
        }
        for (int s = 0; s < slots; s++) {
            float sum = 0;
            int n = 0;
            for (int d : new int[]{-64, -48, -32, -16, 16, 32, 48, 64}) if (s + d >= 0 && s + d < slots) {
                sum += at[s + d];
                n++;
            }
            float usual = n == 0 ? 0.4F : sum / n;
            int b = s / 4, q = s % 4;
            double len = (beats[b + 1] - beats[b]) / 4.0;
            int c = (int) Math.round((beats[b] + len * q) / FRAME), half = (int) Math.ceil(len / 2 / FRAME);
            for (int i = Math.max(0, c - half); i <= Math.min(t - 1, c + half); i++) out[i] = Math.abs(i - c) <= 3 ? weight * (usual - 0.4F) : -weight * 0.25F;
        }
        return out;
    }

    static int ms(double frame) { return (int) Math.max(0, Math.round(frame * FRAME)); }
    static int vel(float sure) { return Math.max(8, Math.min(15, Math.round(6 + sure * 9))); }

    private static List<Song.Ev> drums(float[][] p, int[] beats, int first) {
        List<List<Peak>> k = new ArrayList<>();
        float[] w = {0.35F, 0.40F, 0, 0.45F, 0.45F, 0};
        int[] gap = {5, 5, 5, 6, 6, 14};
        for (int i = 0; i < 6; i++) k.add(peaks(p, i, w[i] == 0 ? null : lift(p, i, beats, w[i]), SURE[i], gap[i]));
        return drums(k);
    }

    /** Удары шести барабанов (по порядку Net) -> то, что сыграет барабанщик. */
    static List<Song.Ev> drums(List<List<Peak>> p) {
        List<Song.Ev> out = new ArrayList<>();
        double last = -100;
        boolean left = false;
        for (Peak k : p.get(Net.KICK)) {
            left = k.frame - last < 12 && !left;                           // частые удары — двумя ногами
            last = k.frame;
            out.add(new Song.Ev(ms(k.frame), Hit.drum(left ? Hit.KICK2 : Hit.KICK, vel(k.sure)), 0, false));
        }
        List<Peak> snare = p.get(Net.SNARE), tom = p.get(Net.TOM);
        for (Peak k : snare) out.add(new Song.Ev(ms(k.frame), Hit.drum(Hit.SNARE, vel(k.sure)), 0, false));
        int drum = 0;
        last = -1000;
        int[] toms = {Hit.TOM1, Hit.TOM1, Hit.TOM2, Hit.TOM2, Hit.TOM3, Hit.TOM3};
        for (Peak k : tom) {
            if (snare.stream().anyMatch(s -> Math.abs(s.frame - k.frame) < 3 && s.sure > k.sure)) continue;
            drum = k.frame - last > 60 ? 0 : drum + 1;                     // сбивка идёт сверху вниз
            last = k.frame;
            out.add(new Song.Ev(ms(k.frame), Hit.drum(toms[Math.min(drum, toms.length - 1)], vel(k.sure)), 0, false));
        }
        List<Peak> crash = p.get(Net.CRASH);
        boolean right = false;
        for (Peak k : crash) {
            out.add(new Song.Ev(ms(k.frame), Hit.drum(right ? Hit.CRASH2 : Hit.CRASH, vel(k.sure)), 0, false));
            right = !right;
        }
        List<Peak> hat = p.get(Net.HAT), ride = p.get(Net.RIDE);
        for (Peak k : hat) if (crash.stream().noneMatch(c -> Math.abs(c.frame - k.frame) < 3) && ride.stream().noneMatch(r -> Math.abs(r.frame - k.frame) < 3 && r.sure > k.sure)) out.add(new Song.Ev(ms(k.frame), Hit.drum(Hit.HAT, vel(k.sure) - 1), 0, false));
        for (Peak k : ride) if (crash.stream().noneMatch(c -> Math.abs(c.frame - k.frame) < 3) && hat.stream().noneMatch(r -> Math.abs(r.frame - k.frame) < 3 && r.sure >= k.sure)) out.add(new Song.Ev(ms(k.frame), Hit.drum(Hit.RIDE, vel(k.sure) - 1), 0, false));
        out.sort(Comparator.comparingInt(Song.Ev::ms));
        return out;
    }

    static int chord(Harmony h, int[] beats, int ms) {
        int i = Arrays.binarySearch(beats, ms + 40);
        i = i >= 0 ? i : -i - 2;
        int c = i < 0 || i >= h.chords.length ? -1 : h.chords[i];
        return c < 0 ? h.key.root() + (h.key.minor() ? 12 : 0) : c;
    }

    private static List<Song.Ev> guitar(float[][] p, int[] beats, Harmony h) {
        List<Song.Ev> out = new ArrayList<>();
        for (Peak k : peaks(p, Net.STRUM, lift(p, Net.STRUM, beats, 0.35F), SURE[Net.STRUM], 6)) {
            int ms = ms(k.frame), i = Arrays.binarySearch(beats, ms + 25);
            i = i >= 0 ? i : -i - 2;
            boolean up = false;
            if (i >= 0 && i + 1 < beats.length) {                          // рука ходит маятником: слабые восьмые и шестнадцатые — вверх
                double in = (double) (ms - beats[i]) / (beats[i + 1] - beats[i]), len = beats[i + 1] - beats[i];
                up = len > 420 ? Math.floorMod(Math.round(in * 4), 2) == 1 : Math.floorMod(Math.round(in * 2), 2) == 1;
            }
            int c = chord(h, beats, ms);
            out.add(new Song.Ev(ms, Hit.of(up ? Hit.UP : Hit.DOWN, Key.guitarRoot(c % 12), c / 12, 0, vel(k.sure), Hit.AMP), 0, false));
        }
        return out;
    }

    private static List<Song.Ev> bass(float[][] p, int[] beats, Harmony h) {
        List<Song.Ev> out = new ArrayList<>();
        for (Peak k : peaks(p, Net.BASS, lift(p, Net.BASS, beats, 0.35F), SURE[Net.BASS], 6)) out.add(new Song.Ev(ms(k.frame), Hit.of(Hit.NOTE, Key.bassRoot(chord(h, beats, ms(k.frame)) % 12), 0, 0, vel(k.sure), Hit.AMP), 0, false));
        return out;
    }

    /** Голос по 50 мс: короткие провалы заклеены, случайные всплески выброшены. Начаться ему труднее (on), чем продолжаться (off). */
    static byte[] voice(float[][] p, float from, float stay) {
        int n = (int) (p.length * FRAME / Score.VOICE_MS) + 1;
        float[] v = new float[n];
        int[] c = new int[n];
        for (int i = 0; i < p.length; i++) {
            int j = (int) (i * FRAME / Score.VOICE_MS);
            v[j] += p[i][Net.VOICE];
            c[j]++;
        }
        for (int j = 0; j < n; j++) v[j] = c[j] == 0 ? 0 : v[j] / c[j];
        boolean[] on = new boolean[n];
        boolean now = false;
        for (int j = 0; j < n; j++) on[j] = now = v[j] > (now ? stay : from);
        for (boolean what : new boolean[]{true, false}) for (int j = 0; j < n; ) {   // сперва убрать всплески короче 0.2 с, потом заклеить паузы до 0.15 с
            int e = j;
            while (e < n && on[e] == on[j]) e++;
            if (on[j] == what && e - j < (what ? 4 : 3) && j > 0 && e < n) Arrays.fill(on, j, e, !what);
            j = e;
        }
        byte[] out = new byte[n];
        for (int j = 0; j < n; j++) if (on[j]) out[j] = (byte) Math.max(25, Math.min(100, Math.round(v[j] * 100)));
        return out;
    }

    static byte[] voice(float[][] p) { return voice(p, 0.62F, 0.45F); }

    /**
     * Есть ли в песне певец вообще: сколько «спето» и насколько это уверенно. Обрывки и неуверенный «голос» — это гитара, саксофон
     * или скрипка: тогда вокалист молчит. Слушать надо новой сетью: она училась на обманках.
     */
    static double sung(byte[] voice) {
        int all = 0, sure = 0;
        for (byte v : voice) {
            if (v > 0) all++;
            if (v >= 85) sure++;
        }
        return sure / (double) Math.max(1, voice.length) * (all >= voice.length * 0.06 ? 1 : 0);
    }

    static double SINGS = 0.075, ASKED = 0.075;
    /** Окна, которые быстрый слух даёт проверить новой сети: сколько и какой длины, мс. */
    private static final int WINDOWS = 4, WINDOW = 7000;

    /** Быстрый слух путает гитару с голосом, поэтому самые «певучие» места переслушивает новая сеть. */
    static boolean asked(float[] x, float gain, float[][] p) throws IOException { return asked(x, gain, p, null) > ASKED; }

    static double asked(float[] x, float gain, float[][] p, double[] out) throws IOException {
        byte[] v = voice(p);
        int w = WINDOW / Score.VOICE_MS, n = Math.max(1, (v.length + w - 1) / w);
        long[] much = new long[n];
        for (int i = 0; i < v.length; i++) much[i / w] += v[i];
        Integer[] by = new Integer[n];
        for (int i = 0; i < n; i++) by[i] = i;
        Arrays.sort(by, (a, b) -> Long.compare(much[b], much[a]));
        double all = 0;
        int c = 0;
        for (int k = 0; k < Math.min(WINDOWS, n); k++) {
            if (much[by[k]] < 25 * 6) break;                               // и быстрому слуху голоса тут не слышно
            int a = (int) ((long) by[k] * WINDOW * RATE / 1000), z = Math.min(x.length, a + WINDOW * RATE / 1000);
            if (z - a < RATE * 2) continue;
            all += sung(voice(Minds.rhythm(Spectra.beat(Arrays.copyOfRange(x, a, z), gain), d -> {})));
            c++;
        }
        return c == 0 ? 0 : all / c;
    }

    /** Сила каждой доли, 0-3: насколько громко и густо играют по сравнению со всей песней. */
    static byte[] power(float[] x, float gain, float[][] p, int[] beats) {
        int n = beats.length;
        double[] e = new double[n];
        for (int b = 0; b < n; b++) {
            int a = (int) ((long) beats[b] * RATE / 1000), z = b + 1 < n ? (int) ((long) beats[b + 1] * RATE / 1000) : a + RATE / 2;
            double s = 0, hits = 0;
            for (int i = Math.max(0, a); i < Math.min(x.length, z); i++) s += x[i] * x[i];
            for (int i = (int) (beats[b] / FRAME); i < Math.min(p.length, z / HOP); i++) hits += p[i][Net.SNARE] + p[i][Net.CRASH] * 2 + p[i][Net.KICK] * 0.6;
            e[b] = 20 * Math.log10(gain * Math.sqrt(s / Math.max(1, z - a)) + 1e-4) + Math.min(5, hits);
        }
        double[] smooth = new double[n];
        for (int b = 0; b < n; b++) {
            int c = 0;
            for (int i = Math.max(0, b - 7); i <= Math.min(n - 1, b + 7); i++, c++) smooth[b] += e[i];
            smooth[b] /= c;
        }
        double[] sorted = smooth.clone();
        Arrays.sort(sorted);
        double top = n == 0 ? 0 : sorted[(int) ((n - 1) * 0.9)];
        byte[] out = new byte[n];
        for (int b = 0; b < n; b++) out[b] = (byte) (smooth[b] > top - 2 ? 3 : smooth[b] > top - 6 ? 2 : smooth[b] > top - 18 ? 1 : 0);
        return out;
    }

    private Ears() {}
}
