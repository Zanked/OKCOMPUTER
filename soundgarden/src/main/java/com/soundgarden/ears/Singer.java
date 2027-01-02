package com.soundgarden.ears;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

/**
 * Отделяет голос от музыки: сеть Spleeter (Deezer, лицензия MIT), её половина, которая отвечает за пение. Каждую фразу проверяет
 * ещё и слух самого мода: он учился не верить синтезаторам и саксофонам.
 * Слушает кусками по 12 секунд: для каждого мига — сколько в нём голоса и сколько всего. Числа лежат «каналы последними»,
 * внутренний цикл идёт подряд по каналам, и все массивы в нём читаются с нуля: только такой цикл Java ускоряет сама, впятеро.
 */
public final class Singer {
    /** Окно, шаг и полосы: при 22050 Гц это ровно те же полосы, что у сети при 44100. */
    private static final int WIN = 2048, HOP = 512, BINS = 1024, FRAMES = 512;
    static final double FRAME = 1000.0 * HOP / Ears.RATE;
    private static final int[] SIZE = {1, 16, 32, 64, 128, 256, 512};

    /** Слой: ядро [(ky * 5 + kx) * in + вход][выход], сдвиги, потом выравнивание каждого канала: x * mul + add. */
    private record Layer(int in, int out, float[][] k, float[] bias, float[] mul, float[] add) {}

    private final Layer[] down = new Layer[6], up = new Layer[6];
    private final float[] last;
    private final float lastBias;
    /** Рабочие массивы: до и после порога на спуске, на подъёме и последние. Заводятся один раз на песню. */
    private final float[][] raw = new float[6][], act = new float[6][], rise = new float[6][];
    private final float[] in = new float[FRAMES * BINS], hann = Fft.hann(WIN), mag = new float[WIN / 2 + 1];
    private final Fft fft = new Fft(WIN);

    Singer() throws IOException {
        InputStream f = Singer.class.getResourceAsStream("/soundgarden_singer.bin");
        if (f == null) throw new IOException("no singer net");
        try (DataInputStream d = new DataInputStream(new BufferedInputStream(f, 1 << 16))) {
            if (d.readInt() != 0x53494E47) throw new IOException("bad singer net");
            for (int i = 0; i < 6; i++) down[i] = layer(d);
            for (int i = 0; i < 6; i++) up[i] = layer(d);
            last = floats(d, 16);
            lastBias = d.readFloat();
        }
        for (int i = 0; i < 6; i++) {
            int n = (FRAMES >> i + 1) * (BINS >> i + 1);
            raw[i] = new float[n * SIZE[i + 1]];
            if (i < 5) act[i] = new float[n * SIZE[i + 1]];
            rise[i] = new float[(FRAMES >> 5 - i) * (BINS >> 5 - i) * up[i].out];
        }
    }

    private static float[] floats(DataInputStream d, int n) throws IOException {
        float[] v = new float[n];
        for (int i = 0; i < n; i++) v[i] = d.readFloat();
        return v;
    }

    /** Ядро хранится байтами: у каждого выходного канала свой масштаб. */
    private static Layer layer(DataInputStream d) throws IOException {
        int in = d.readShort(), out = d.readShort();
        float[] scale = floats(d, out), bias = floats(d, out), mul = floats(d, out), add = floats(d, out);
        float[][] k = new float[25 * in][out];
        byte[] b = new byte[out];
        for (float[] v : k) {
            d.readFully(b);
            for (int c = 0; c < out; c++) v[c] = b[c] * scale[c];
        }
        return new Layer(in, out, k, bias, mul, add);
    }

    /** Сколько кусков в песне. */
    static int pieces(int samples) { return Math.max(1, (frames(samples) + FRAMES - 1) / FRAMES); }
    static int frames(int samples) { return samples / HOP + 1; }

    /** Один кусок: в out[0] и out[1] с места piece * 512 ложится громкость голоса и громкость всего. */
    void listen(float[] x, int piece, float[][] out) {
        int from = piece * FRAMES, n = Math.min(FRAMES, out[0].length - from);
        float top = 0;
        Arrays.fill(in, 0);
        for (int t = 0; t < n; t++) {
            fft.magnitude(x, (from + t) * HOP - WIN / 2, hann, 2, mag);     // вдвое громче: при 44100 окно было бы вдвое длиннее
            System.arraycopy(mag, 0, in, t * BINS, BINS);
            double e = 0;
            for (int i = 0; i < BINS; i++) e += in[t * BINS + i] * in[t * BINS + i];
            out[1][from + t] = (float) Math.sqrt(e);
            top = Math.max(top, out[1][from + t]);
        }
        if (top < 3) return;                                               // тишина
        float[] mask = net();
        for (int t = 0; t < n; t++) {
            double e = 0;
            for (int i = 0; i < BINS; i++) {
                float v = mask[t * BINS + i] * in[t * BINS + i];
                e += v * v;
            }
            out[0][from + t] = (float) Math.sqrt(e);
        }
    }

    // ---------------------------------------------------------------- песня целиком
    /** Певец одной песни: слушает её по кускам и в любой миг скажет, где поют, — по тому, что уже услышал. */
    public static final class Heard {
        private final float[] x;
        private final float[][] loud;
        private final Singer net;
        private final float[][] beat;
        private int done;
        /** Удары, бас и голос, как их слышит сеть мода: считаются заодно, дальше ими займётся Deep. */
        final float[][] rhythm;
        /** Громкость голоса по отсчётам Score.VOICE_MS и есть ли в песне певец вообще. */
        public byte[] voice;
        public boolean sings;

        public Heard(float[] x) throws IOException {
            this.x = x;
            loud = new float[2][frames(x.length)];
            net = new Singer();
            beat = Spectra.beat(x, 0.1F / Ears.loudness(x));
            rhythm = new float[beat.length][];
        }

        /** Послушать ещё кусок; false — песня кончилась. */
        public boolean next() throws IOException {
            if (done >= pieces(x.length)) return false;
            net.listen(x, done, loud);
            Minds.rhythm(beat, done++, rhythm);                             // куски у обеих сетей одной длины
            if (done < pieces(x.length)) return true;
            for (int i = done; i * Minds.PIECE < beat.length; i++) Minds.rhythm(beat, i, rhythm);
            return false;
        }

        /** Сколько прослушано, 0..1. */
        public double part() { return done / (double) pieces(x.length); }

        public void decide() {
            voice = new byte[voiced(x.length)];
            sings = Singer.decide(loud, rhythm, Math.min(loud[0].length, done * FRAMES), voice);
        }
    }

    /** Вся песня разом. */
    static Heard hear(float[] x, java.util.function.DoubleConsumer how) throws IOException {
        Heard h = new Heard(x);
        while (h.next()) how.accept(h.part());
        h.decide();
        return h;
    }

    /** Сколько отсчётов голоса в песне. */
    static int voiced(int samples) { return (int) (samples * 1000L / Ears.RATE / Score.VOICE_MS) + 1; }

    /** Голос уверенный, если он тише всей музыки не больше чем на столько дБ; начатая фраза тянется, пока он не утонет совсем. */
    private static final float SURE = -12, HOLD = -18, STRICT = -10, ALIKE = 0.27F;

    /** Где поют: по каждому отсчёту 25-100, 0 — молчат. Ответ — есть ли в песне певец: у него хоть одна фраза длиннее трёх секунд, у гитары и саксофона таких нет. */
    static boolean decide(float[][] loud, float[][] rhythm, int frames, byte[] out) {
        int n = Math.min(out.length, (int) (frames * FRAME / Score.VOICE_MS));
        float[] e = new float[n], r = new float[n];
        for (int i = 0; i < n; i++) {
            int a = (int) (i * Score.VOICE_MS / FRAME), z = Math.min(frames, Math.max(a + 1, (int) ((i + 1) * Score.VOICE_MS / FRAME)));
            double v = 0, all = 0;
            for (int k = a; k < z; k++) {
                v += loud[0][k] * loud[0][k];
                all += loud[1][k] * loud[1][k];
            }
            e[i] = (float) Math.sqrt(v / (z - a));
            r[i] = (float) (20 * Math.log10((e[i] + 1e-3) / (Math.sqrt(all / (z - a)) + 0.1)));
        }
        if (n < 20) return false;
        float[] sorted = e.clone();
        Arrays.sort(sorted);
        float top = Math.max(12, sorted[(int) (n * 0.95)]);
        boolean[] strict = new boolean[n], wide = new boolean[n], on = new boolean[n];
        for (int i = 0; i < n; i++) {
            strict[i] = r[i] > STRICT && e[i] > top * 0.15F;
            wide[i] = r[i] > HOLD && e[i] > top * 0.08F;
        }
        runs(strict, false, 8);
        runs(strict, true, 8);
        runs(strict, false, 12);
        runs(wide, false, 3);
        for (int i = 0, j; i < n; i = j) {                                 // фраза — кусок, где голос хоть где-то слышен отчётливо
            int sure = 0;
            for (j = i; j < n && wide[j] == wide[i]; j++) if (r[j] > SURE && e[j] > top * 0.15F) sure++;
            if (wide[i] && sure >= 3) Arrays.fill(on, i, j, true);
        }
        runs(on, false, 8);
        runs(on, true, 8);
        boolean[] near = on.clone();                                       // одинокие обрывки посреди музыки — не пение
        runs(near, false, 80);
        for (int i = 0, j; i < n; i = j) {
            int sung = 0, clear = 0;
            for (j = i; j < n && near[j] == near[i]; j++) if (on[j]) {
                sung++;
                if (r[j] > -8) clear++;
            }
            if (near[i] && sung < 60 && clear * 2 < sung) Arrays.fill(on, i, j, false);
        }
        near = on.clone();                                                 // и каждая фраза должна быть похожа на пение для второго слуха
        runs(near, false, 24);
        for (int i = 0, j; i < n; i = j) {
            double like = 0;
            int c = 0;
            for (j = i; j < n && near[j] == near[i]; j++) if (on[j]) {
                float[] q = rhythm[Math.min(rhythm.length - 1, (int) ((j + 0.5) * Score.VOICE_MS / Ears.FRAME))];
                if (q == null) continue;
                like += q[Net.VOICE];
                c++;
            }
            if (near[i] && like < c * ALIKE) Arrays.fill(on, i, j, false);
        }
        int longest = 0;
        for (int i = 0, k = 0; i < n; i++) longest = Math.max(longest, k = strict[i] && near[i] && like(on, i) ? k + 1 : 0);
        for (int i = 0; i < n; i++) out[i] = on[i] ? (byte) Math.round(25 + 75 * Math.min(1, Math.sqrt(e[i] / (top * 1.25)))) : 0;
        return longest * Score.VOICE_MS >= 3200;
    }

    /** Поют здесь или совсем рядом. */
    private static boolean like(boolean[] on, int i) {
        for (int k = Math.max(0, i - 12); k < Math.min(on.length, i + 13); k++) if (on[k]) return true;
        return false;
    }

    /** Перевернуть куски what короче k. Тишина у самых краёв песни остаётся тишиной. */
    private static void runs(boolean[] on, boolean what, int k) {
        for (int i = 0, j; i < on.length; i = j) {
            for (j = i; j < on.length && on[j] == on[i]; j++) { }
            if (on[i] == what && j - i < k && (what || i > 0 && j < on.length)) {
                Arrays.fill(on, i, j, !what);
            }
        }
    }

    // ---------------------------------------------------------------- сеть
    private float[] net() {
        for (int i = 0; i < 6; i++) {
            shrink(down[i], i == 0 ? in : act[i - 1], FRAMES >> i, BINS >> i, raw[i]);
            if (i < 5) leak(down[i], raw[i], act[i]);
        }
        for (int i = 0; i < 6; i++) {
            float[] a = i == 0 ? raw[5] : raw[5 - i], b = i == 0 ? null : rise[i - 1];   // напрямую со спуска и снизу
            if (i < 5) grow(up[i], a, b, SIZE[6 - i], FRAMES >> 6 - i, BINS >> 6 - i, rise[i]);
            else mono(up[i], a, b, FRAMES >> 1, BINS >> 1, rise[i]);
            relu(up[i], rise[i]);
        }
        return mask(rise[5], raw[0]);
    }

    /** Суммы одной строки выхода: у каждой точки свой массив каналов. */
    private static float[][] line(Layer l, int n) { return new float[n][l.out]; }

    private static void bias(Layer l, float[][] sum) { for (float[] v : sum) System.arraycopy(l.bias, 0, v, 0, v.length); }

    private static void store(float[][] sum, float[] y, int row, int co) { for (int i = 0; i < sum.length; i++) System.arraycopy(sum[i], 0, y, (row * sum.length + i) * co, co); }

    /**
     * Свёртка 5 x 5 с шагом 2. Восемь столбцов ядра лежат в самом быстром кэше и проходят по всей строке выхода,
     * а не наоборот, — иначе процессор ждёт память.
     */
    private static void shrink(Layer l, float[] x, int h, int w, float[] y) {
        int ci = l.in, wide = w / 2;
        float[][] sum = line(l, wide);
        for (int oy = 0; oy < h / 2; oy++) {
            bias(l, sum);
            if (ci == 1) first(l, x, h, w, oy, sum);
            else for (int ky = 0; ky < 5; ky++) {
                int iy = 2 * oy + ky - 1;
                if (iy < 0 || iy >= h) continue;
                for (int kx = 0; kx < 5; kx++) {                           // вход 2 * ox + kx - 1
                    int a = kx == 0 ? 1 : 0, z = Math.min(wide, (w - kx + 2) / 2);
                    pass(sum, a, 1, x, (iy * w + 2 * a + kx - 1) * ci, 2 * ci, l.k, (ky * 5 + kx) * ci, ci, z - a);
                }
            }
            store(sum, y, oy, l.out);
        }
    }

    /** Самый первый слой: вход один, зато все 25 соседей складываются за три прохода. */
    private static void first(Layer l, float[] x, int h, int w, int oy, float[][] sum) {
        float[] v = new float[32];
        for (int ox = 0; ox < sum.length; ox++) {
            for (int ky = 0; ky < 5; ky++) for (int kx = 0; kx < 5; kx++) {
                int iy = 2 * oy + ky - 1, ix = 2 * ox + kx - 1;
                v[ky * 5 + kx] = iy < 0 || iy >= h || ix < 0 || ix >= w ? 0 : x[iy * w + ix];
            }
            for (int c = 0; c < 24; c += 8) eight(sum[ox], v, c, l.k, c);
            one(sum[ox], v[24], l.k[24]);
        }
    }

    /** Обратная свёртка: вдвое больше точек. Вход составной: сперва каналы a, потом b. */
    private static void grow(Layer l, float[] a, float[] b, int half, int h, int w, float[] y) {
        int ci = l.in, wide = w * 2;
        float[][] sum = line(l, wide);
        for (int oy = 0; oy < h * 2; oy++) {
            bias(l, sum);
            for (int iy = Math.max(0, oy - 2 >> 1); iy < h; iy++) {
                int ky = oy + 1 - 2 * iy;
                if (ky < 0) break;
                if (ky > 4) continue;
                for (int kx = 0; kx < 5; kx++) {                           // выход 2 * ix + kx - 1
                    int from = kx == 0 ? 1 : 0, to = Math.min(w, (wide - kx + 2) / 2), out = 2 * from + kx - 1, at = (iy * w + from) * half, k = (ky * 5 + kx) * ci;
                    pass(sum, out, 2, a, at, half, l.k, k, half, to - from);
                    if (b != null) pass(sum, out, 2, b, at, half, l.k, k + half, half, to - from);
                }
            }
            store(sum, y, oy, l.out);
        }
    }

    /** Один отпечаток ядра вдоль строки: n точек, вход через dx, выход через step; входных каналов ci, их число делится на восемь. */
    private static void pass(float[][] sum, int out, int step, float[] x, int at, int dx, float[][] k, int p, int ci, int n) {
        for (int c = 0; c < ci; c += 8) for (int i = 0; i < n; i++) eight(sum[out + i * step], x, at + i * dx + c, k, p + c);
    }

    private static void one(float[] y, float a, float[] k) { for (int i = 0; i < y.length; i++) y[i] += a * k[i]; }

    private static void eight(float[] y, float[] x, int at, float[][] k, int p) {
        add(y, x[at], x[at + 1], x[at + 2], x[at + 3], x[at + 4], x[at + 5], x[at + 6], x[at + 7], k[p], k[p + 1], k[p + 2], k[p + 3], k[p + 4], k[p + 5], k[p + 6], k[p + 7]);
    }

    private static void add(float[] y, float a, float b, float c, float d, float e, float f, float g, float h, float[] k, float[] l, float[] m, float[] n, float[] o, float[] p, float[] q, float[] r) {
        for (int i = 0; i < y.length; i++) y[i] += a * k[i] + b * l[i] + c * m[i] + d * n[i] + e * o[i] + f * p[i] + g * q[i] + h * r[i];
    }

    /** Последний подъём: выход один, поэтому считается строками. */
    private static void mono(Layer l, float[] a, float[] b, int h, int w, float[] y) {
        int ci = l.in / 2;
        float[] sum = new float[w * 5], flat = new float[l.k.length];
        for (int i = 0; i < flat.length; i++) flat[i] = l.k[i][0];
        Arrays.fill(y, l.bias[0]);
        for (int iy = 0; iy < h; iy++) for (int ky = 0; ky < 5; ky++) {
            int oy = 2 * iy + ky - 1;
            if (oy < 0 || oy >= 2 * h) continue;
            for (int ix = 0; ix < w; ix++) for (int kx = 0; kx < 5; kx++) {
                int k = (ky * 5 + kx) * l.in, at = (iy * w + ix) * ci;
                float s = 0, t = 0, u = 0, v = 0;
                for (int c = 0; c < ci; c += 4) {
                    s += a[at + c] * flat[k + c] + b[at + c] * flat[k + ci + c];
                    t += a[at + c + 1] * flat[k + c + 1] + b[at + c + 1] * flat[k + ci + c + 1];
                    u += a[at + c + 2] * flat[k + c + 2] + b[at + c + 2] * flat[k + ci + c + 2];
                    v += a[at + c + 3] * flat[k + c + 3] + b[at + c + 3] * flat[k + ci + c + 3];
                }
                sum[ix * 5 + kx] = s + t + u + v;
            }
            for (int ix = 0; ix < w; ix++) for (int kx = 0; kx < 5; kx++) {
                int ox = 2 * ix + kx - 1;
                if (ox >= 0 && ox < 2 * w) y[oy * 2 * w + ox] += sum[ix * 5 + kx];
            }
        }
    }

    private static void leak(Layer l, float[] x, float[] y) {
        int co = l.out;
        for (int i = 0; i < x.length; i += co) for (int c = 0; c < co; c++) {
            float v = x[i + c] * l.mul[c] + l.add[c];
            y[i + c] = v < 0 ? 0.2F * v : v;
        }
    }

    private static void relu(Layer l, float[] x) {
        int co = l.out;
        for (int i = 0; i < x.length; i += co) for (int c = 0; c < co; c++) x[i + c] = Math.max(0, x[i + c]) * l.mul[c] + l.add[c];
    }

    /** Свёртка 4 x 4 через одного и сжатие в 0..1. */
    private float[] mask(float[] x, float[] y) {
        int h = FRAMES, w = BINS;
        Arrays.fill(y, 0, h * w, lastBias);
        for (int oy = 0; oy < h; oy++) for (int ky = 0; ky < 4; ky++) {
            int iy = oy + 2 * ky - 3;
            if (iy < 0 || iy >= h) continue;
            for (int kx = 0; kx < 4; kx++) {
                int d = 2 * kx - 3;
                float k = last[ky * 4 + kx];
                row(y, oy * w + Math.max(0, -d), x, iy * w + Math.max(0, d), k, w - Math.abs(d));
            }
        }
        for (int i = 0; i < h * w; i++) y[i] = y[i] < -12 ? 0 : (float) (1 / (1 + Math.exp(-y[i])));
        return y;
    }

    private static void row(float[] y, int a, float[] x, int b, float k, int n) { for (int i = 0; i < n; i++) y[a + i] += k * x[b + i]; }
}
