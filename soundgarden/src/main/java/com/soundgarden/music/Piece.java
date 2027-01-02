package com.soundgarden.music;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Произведение из нот: файл .mid, разобранный на партии живых музыкантов. Чистая Java, одинаково читается у всех. */
public final class Piece {
    public record Note(int ms, int len, int pitch, int vel) {}

    /** Партия: чей это инструмент, щипком ли, мужской ли голос, какой звук клавиш; weight — насколько она на виду, 0..1. */
    public record Part(int kind, boolean pluck, boolean male, int tone, List<Note> notes, float weight) {}

    public static final int MAX_BYTES = 2 << 20, MAX_NOTES = 60000;

    public final List<Part> parts;
    public final int lengthMs, meter;
    public final Key key;
    /** Начало каждой четверти, мс. */
    private final int[] quarters;
    private final byte[] power, chords;

    // ---------------------------------------------------------------- чтение
    private static final class Raw {
        final List<int[]> notes = new ArrayList<>();                         // начало, конец в тиках, нота, сила
        int program;
        boolean drums;
        String name = "";
    }

    private final byte[] d;
    private int at;

    private int u8() throws IOException {
        if (at >= d.length) throw new IOException("файл оборван");
        return d[at++] & 255;
    }

    private int num(int n) throws IOException {
        int v = 0;
        for (; n > 0; n--) v = v << 8 | u8();
        return v;
    }

    private int var() throws IOException {
        int v = 0;
        for (int i = 0; i < 4; i++) {
            int b = u8();
            v = v << 7 | b & 127;
            if (b < 128) break;
        }
        return v;
    }

    public static Piece read(byte[] data) throws IOException { return new Piece(data); }

    private Piece(byte[] data) throws IOException {
        d = data;
        // .rmi — те же ноты в обёртке
        for (int i = 0; i + 4 < Math.min(d.length, 64); i++) if (d[i] == 'M' && d[i + 1] == 'T' && d[i + 2] == 'h' && d[i + 3] == 'd') {
            at = i;
            break;
        }
        if (d.length > MAX_BYTES || num(4) != 0x4D546864) throw new IOException("это не .mid");
        int head = num(4), from = at;
        num(2);
        int tracks = num(2), ppq = num(2);
        if ((ppq & 0x8000) != 0 || ppq == 0) throw new IOException("такая разметка времени не поддерживается");
        at = from + head;
        TreeMap<Integer, Integer> tempo = new TreeMap<>(Map.of(0, 500000));
        List<Raw> raw = new ArrayList<>();
        int[] total = {0}, sign = {4, 4, 0};
        for (int t = 0; t < tracks && at + 8 <= d.length; t++) {
            int id = num(4), len = num(4), end = (int) Math.min(d.length, at + (long) Math.max(0, len));
            if (id == 0x4D54726B) track(end, tempo, raw, total, sign);
            at = end;
        }
        long[] marks = new long[tempo.size()];                              // мс, умноженные на ppq * 1000
        int[] ticks = tempo.keySet().stream().mapToInt(i -> i).toArray(), us = tempo.values().stream().mapToInt(i -> i).toArray();
        for (int i = 1; i < ticks.length; i++) marks[i] = marks[i - 1] + (long) (ticks[i] - ticks[i - 1]) * us[i - 1];
        // тишину в начале пропускаем
        int first = raw.stream().flatMap(r -> r.notes.stream()).mapToInt(n -> n[0]).min().orElseThrow(() -> new IOException("в файле нет нот"));
        int zero = first / ppq * ppq, last = raw.stream().flatMap(r -> r.notes.stream()).mapToInt(n -> n[1]).max().orElse(0);
        Time time = new Time(ticks, us, marks, ppq, zero);
        raw.removeIf(r -> r.notes.isEmpty());
        boolean rock = raw.stream().anyMatch(r -> !r.drums && r.program >= 24 && r.program <= 39), classic = raw.stream().anyMatch(r -> !r.drums && (r.program >= 40 && r.program <= 73)) && !rock;
        List<Part> out = new ArrayList<>();
        for (Raw r : raw) split(r, time, classic, out);
        if (out.isEmpty()) throw new IOException("в файле нет нот");
        out = merge(out);
        int q = Math.max(2, (last - zero) / ppq + 2);
        quarters = new int[q];
        for (int i = 0; i < q; i++) quarters[i] = time.ms(zero + (long) i * ppq);
        lengthMs = out.stream().flatMap(p -> p.notes.stream()).mapToInt(n -> n.ms + n.len).max().orElse(0) + 1800;
        meter = sign[0] % 3 == 0 ? 3 : sign[0] == 2 ? 2 : 4;
        float[][] tone = new float[q][12];
        float[] sum = new float[q];
        for (Part p : out) if (p.kind != Hit.DRUMS && p.kind != Hit.PERCUSSION) for (Note n : p.notes) {
            int a = index(n.ms), b = Math.min(q - 1, index(n.ms + n.len));
            for (int i = a; i <= b; i++) {
                float w = Math.max(0, Math.min(n.ms + n.len, end(i)) - Math.max(n.ms, quarters[i])) / (float) Math.max(1, end(i) - quarters[i]);
                tone[i][n.pitch % 12] += w * (n.pitch < 52 ? 1.6F : 1);
            }
        }
        for (Part p : out) for (Note n : p.notes) sum[index(n.ms)] += n.vel * n.vel / 9000F;
        key = key(tone, chords = new byte[q]);
        power = power(sum);
        float most = 0;
        for (Part p : out) most = Math.max(most, p.weight);
        List<Part> done = new ArrayList<>();
        for (Part p : out) done.add(new Part(p.kind, p.pluck, p.male, p.tone, List.copyOf(p.notes), p.weight / Math.max(0.001F, most)));
        parts = List.copyOf(done);
    }

    private record Time(int[] ticks, int[] us, long[] marks, int ppq, int zero) {
        int ms(long tick) { return (int) ((raw(tick) - raw(zero)) / ppq / 1000); }

        private long raw(long tick) {
            int i = Arrays.binarySearch(ticks, (int) Math.min(Integer.MAX_VALUE, tick));
            i = i >= 0 ? i : Math.max(0, -i - 2);
            return marks[i] + (tick - ticks[i]) * us[i];
        }
    }

    private void track(int end, TreeMap<Integer, Integer> tempo, List<Raw> out, int[] total, int[] sign) throws IOException {
        int tick = 0, run = 0;
        Raw[] chan = new Raw[16];
        int[] prog = new int[16];
        int[][] on = new int[16 * 128][];
        boolean[] pedal = new boolean[16];
        List<int[]>[] hung = new List[16];
        String name = "";
        while (at < end) {
            tick += var();
            int s = d[at] & 255;
            if (s >= 128) at++;
            else s = run;
            if (s == 0xFF) {
                int type = u8(), len = var(), a = at;
                if (type == 0x51 && len == 3) tempo.put(tick, Math.max(60000, Math.min(3000000, num(3))));
                else if (type == 0x58 && len >= 2 && sign[2]++ == 0) {
                    sign[0] = u8();
                    sign[1] = u8();
                } else if (type == 3 && len < 200 && a + len <= d.length) name = new String(d, a, len, java.nio.charset.StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT);
                at = a + len;
                if (type == 0x2F) break;
                continue;
            }
            if (s == 0xF0 || s == 0xF7) {
                at += var();
                continue;
            }
            if (s < 128 || s > 0xEF) throw new IOException("непонятное событие");
            run = s;
            int c = s & 15, k = s >> 4, a = u8(), b = k == 12 || k == 13 ? 0 : u8();
            if (k == 12) {
                if (prog[c] != a) chan[c] = null;                            // сменился инструмент — это другая партия
                prog[c] = a;
            } else if (k == 9 && b > 0) {
                if (chan[c] == null) {
                    out.add(chan[c] = new Raw());
                    chan[c].program = prog[c];
                    chan[c].drums = c == 9;
                }
                chan[c].name = name;
                int[] was = on[c * 128 + a];
                if (was != null) was[1] = tick;
                int[] n = {tick, -1, a & 127, b};
                on[c * 128 + a] = n;
                if (++total[0] > MAX_NOTES) throw new IOException("слишком много нот");
                chan[c].notes.add(n);
            } else if (k == 8 || k == 9) {
                int[] n = on[c * 128 + a];
                on[c * 128 + a] = null;
                if (n == null) continue;
                if (pedal[c]) {
                    if (hung[c] == null) hung[c] = new ArrayList<>();
                    hung[c].add(n);
                } else n[1] = tick;
            } else if (k == 11 && a == 64) {
                pedal[c] = b >= 64;
                if (!pedal[c] && hung[c] != null) {
                    for (int[] n : hung[c]) if (n[1] < 0) n[1] = tick;
                    hung[c] = null;
                }
            }
        }
        for (Raw r : out) for (int[] n : r.notes) if (n[1] < 0) n[1] = tick;
    }

    // ---------------------------------------------------------------- чей это инструмент
    private static void split(Raw r, Time time, boolean classic, List<Part> out) {
        List<Note> l = new ArrayList<>();
        double mean = 0;
        for (int[] n : r.notes) {
            if (n[3] < 6) continue;                                        // такие ноты в нотах есть только для дирижёра, их не слышно
            int a = time.ms(n[0]), b = time.ms(Math.max(n[1], n[0] + 1));
            l.add(new Note(a, Math.max(30, b - a), n[2], n[3]));
            mean += n[2];
        }
        if (l.isEmpty()) return;
        l.sort(Comparator.comparingInt(Note::ms).thenComparing(Note::pitch));
        mean /= l.size();
        int p = r.program;
        if (r.drums) {
            out.add(part(classic ? Hit.PERCUSSION : Hit.DRUMS, false, false, 0, l));
            return;
        }
        if (r.name.matches(".*(vocal|voice|vox|singer|sing |lyric|melod).*") && p < 88 && !classic) {
            out.add(part(Hit.VOICE, false, mean < 60, 0, l));
            return;
        }
        if (p >= 120) return;                                               // шум моря и вертолёты
        boolean pluck = p == 45 || p == 32;
        int kind = p < 4 || p == 6 || p == 7 ? Hit.KEYS : p < 6 ? Hit.KEYS : p < 16 ? Hit.HARP : p < 24 ? Hit.KEYS : p < 32 ? Hit.GUITAR : p == 32 ? Hit.CONTRABASS : p < 40 ? Hit.BASS
            : p == 43 ? Hit.CONTRABASS : p == 42 ? Hit.CELLO : p == 40 || p == 110 ? Hit.VIOLIN : p == 46 ? Hit.HARP : p == 47 ? Hit.TIMPANI : p < 52 ? bow(mean) : p < 55 ? Hit.OPERA : p == 55 ? Hit.TRUMPET
            : p == 56 || p == 59 ? Hit.TRUMPET : p == 57 ? Hit.TROMBONE : p == 58 ? Hit.TUBA : p == 60 ? Hit.HORN : p < 64 ? mean < 57 ? Hit.TROMBONE : Hit.TRUMPET : p < 68 ? Hit.SAX : p < 70 ? Hit.OBOE : p == 70 ? Hit.BASSOON : p == 71 ? Hit.CLARINET
            : p < 80 ? Hit.FLUTE : p < 104 ? Hit.KEYS : p < 109 ? Hit.HARP : p < 112 ? Hit.OBOE : Hit.PERCUSSION;
        int tone = p == 4 || p == 5 ? Hit.RHODES : p >= 16 && p < 24 ? Hit.ORGAN : p >= 80 && p < 104 ? Hit.SYNTH : Hit.PIANO;
        if (p >= 48 && p < 52) {                                            // «струнные» одной дорожкой — верх скрипкам, низ виолончелям
            List<Note> hi = l.stream().filter(n -> n.pitch >= 58).toList(), lo = l.stream().filter(n -> n.pitch < 58).toList();
            if (!hi.isEmpty()) out.add(part(Hit.VIOLIN, false, false, 0, hi));
            if (!lo.isEmpty()) out.add(part(Hit.CELLO, false, false, 0, lo));
            return;
        }
        out.add(part(kind, pluck, mean < 61, tone, l));
    }

    private static int bow(double mean) { return mean >= 58 ? Hit.VIOLIN : mean >= 43 ? Hit.CELLO : Hit.CONTRABASS; }

    private static Part part(int kind, boolean pluck, boolean male, int tone, List<Note> l) {
        double w = 0;
        for (Note n : l) w += Math.min(600, n.len) * n.vel * (n.pitch > 64 ? 1.3 : 1);
        return new Part(kind, pluck, male, tone, l, (float) w);
    }

    /** Одинаковых партий больше, чем бывает музыкантов, — лишние складываются вместе. */
    private static List<Part> merge(List<Part> l) {
        List<Part> out = new ArrayList<>();
        for (Part p : l) {
            Part same = out.stream().filter(q -> q.kind == p.kind && q.pluck == p.pluck && q.male == p.male && q.tone == p.tone).reduce((a, b) -> b).orElse(null);
            long n = out.stream().filter(q -> q.kind == p.kind).count();
            boolean alone = p.kind == Hit.DRUMS || p.kind == Hit.PERCUSSION || p.kind == Hit.TIMPANI || p.kind == Hit.KEYS && same != null;
            if (same == null || !alone && n < 4) out.add(p);
            else {
                List<Note> all = new ArrayList<>(same.notes);
                all.addAll(p.notes);
                all.sort(Comparator.comparingInt(Note::ms).thenComparing(Note::pitch));
                out.set(out.indexOf(same), part(p.kind, p.pluck, p.male, p.tone, all));
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- доли, сила, тональность
    private int index(int ms) {
        int i = Arrays.binarySearch(quarters, ms);
        return Math.max(0, Math.min(quarters.length - 1, i >= 0 ? i : -i - 2));
    }

    private int end(int i) { return i + 1 < quarters.length ? quarters[i + 1] : quarters[i] + 500; }

    public double beat(double ms) {
        int i = Math.min(quarters.length - 2, index((int) Math.floor(ms)));
        return i + (ms - quarters[i]) / Math.max(1, quarters[i + 1] - quarters[i]);
    }

    public double beatMs(double ms) {
        int i = Math.min(quarters.length - 2, index((int) ms));
        return Math.max(120, quarters[i + 1] - quarters[i]);
    }

    public int power(double ms) { return ms < 0 || ms > lengthMs - 1500 ? 0 : power[index((int) ms)]; }
    public int chord(double ms) { return ms < -200 || ms >= lengthMs ? -1 : chords[index((int) Math.max(0, ms + 50))]; }

    /** Громкость по такту с оглядкой на всё произведение: 1 — тихо, 3 — все вместе. */
    private static byte[] power(float[] sum) {
        int n = sum.length;
        float[] s = new float[n];
        for (int i = 0; i < n; i++) {
            float a = 0, w = 0;
            for (int j = Math.max(0, i - 4); j <= Math.min(n - 1, i + 4); j++) {
                a += sum[j];
                w++;
            }
            s[i] = a / w;
        }
        float[] order = s.clone();
        Arrays.sort(order);
        float lo = order[n / 3], hi = order[n * 3 / 4];
        byte[] out = new byte[n];
        for (int i = 0; i < n; i++) out[i] = (byte) (s[i] >= hi && s[i] > 2.4F ? 3 : s[i] >= lo && s[i] > 1.2F ? 2 : 1);
        return out;
    }

    private static final float[] MAJOR = {6.35F, 2.23F, 3.48F, 2.33F, 4.38F, 4.09F, 2.52F, 5.19F, 2.39F, 3.66F, 2.29F, 2.88F}, MINOR = {6.33F, 2.68F, 3.52F, 5.38F, 2.60F, 3.53F, 2.54F, 4.75F, 3.98F, 2.69F, 3.34F, 3.17F};

    /** Тональность по всем нотам сразу и аккорд на каждую четверть (номер клавиши 0-7 или -1). */
    private static Key key(float[][] tone, byte[] chords) {
        float[] all = new float[12];
        for (float[] t : tone) for (int i = 0; i < 12; i++) all[i] += t[i];
        float mean = 0;
        for (float a : all) mean += a / 12;
        int best = 0;
        float top = -1e9F;
        for (int r = 0; r < 24; r++) {
            float s = 0;
            for (int i = 0; i < 12; i++) s += (all[(i + r) % 12] - mean) * ((r >= 12 ? MINOR : MAJOR)[i] - 3.5F);
            if (s > top) {
                top = s;
                best = r;
            }
        }
        Key k = new Key(best % 12, best >= 12);
        for (int q = 0; q < tone.length; q++) {
            int c = -1;
            float win = 0.35F;
            for (int i = 0; i < 8; i++) {
                int r = k.chordPitch(i);
                float s = tone[q][r] * 1.2F + tone[q][(r + (k.chordQ(i) == 1 ? 3 : 4)) % 12] + tone[q][(r + 7) % 12], out = 0;
                for (float a : tone[q]) out += a;
                s -= (out - s) * 0.6F;
                if (s > win) {
                    win = s;
                    c = i;
                }
            }
            chords[q] = (byte) (c < 0 && q > 0 ? chords[q - 1] : c);
        }
        return k;
    }

    // ---------------------------------------------------------------- из нот — в касания
    private static final int[] GM = {Hit.KICK, Hit.KICK, Hit.STICK, Hit.SNARE, Hit.SNARE, Hit.SNARE, Hit.TOM3, Hit.HAT, Hit.TOM3, Hit.PEDAL, Hit.TOM2, Hit.OPEN, Hit.TOM2, Hit.TOM1, Hit.CRASH, Hit.TOM1, Hit.RIDE, Hit.CHINA, Hit.BELL, Hit.HAT, Hit.SPLASH, Hit.BELL, Hit.CRASH2, Hit.HAT, Hit.RIDE},
        ORCH = {Hit.BIG_DRUM, Hit.BIG_DRUM, Hit.SMALL_DRUM, Hit.SMALL_DRUM, Hit.TAMBOURINE, Hit.SMALL_DRUM, Hit.BIG_DRUM, Hit.TRIANGLE, Hit.BIG_DRUM, Hit.TRIANGLE, Hit.BIG_DRUM, Hit.HUNG_CYMBAL, Hit.BIG_DRUM, Hit.BIG_DRUM, Hit.CYMBALS, Hit.BIG_DRUM, Hit.HUNG_CYMBAL, Hit.GONG, Hit.TRIANGLE, Hit.TAMBOURINE, Hit.HUNG_CYMBAL, Hit.TRIANGLE, Hit.CYMBALS, Hit.TAMBOURINE, Hit.HUNG_CYMBAL};

    /** Нота партии на инструменте, который достался музыканту; -1 — этот инструмент её не сыграет. slot — какой рукой или струной, 0-6. */
    public static int hit(Part p, Note n, int inst, int slot) { return hit(p, n, inst, slot, p.male); }

    /** male — каким голосом поёт тот, кому досталась партия: нота ложится в его диапазон. */
    public static int hit(Part p, Note n, int inst, int slot, boolean male) {
        int v = Math.max(3, Math.min(15, Math.round(n.vel / 8.2F))), k = n.pitch;
        if (inst == Hit.DRUMS || inst == Hit.PERCUSSION) {
            if (p.kind != Hit.DRUMS && p.kind != Hit.PERCUSSION) return -1;
            int i = k == 81 || k == 80 ? 7 : k - 35;
            if (i < 0 || i >= GM.length) return -1;
            return inst == Hit.DRUMS ? Hit.drum(k >= 80 ? Hit.BELL : GM[i], v) : Hit.orch(Hit.NOTE, ORCH[i], 0, v);
        }
        if (p.kind == Hit.DRUMS || p.kind == Hit.PERCUSSION) return -1;
        return switch (inst) {
            case Hit.GUITAR -> Hit.of(Hit.NOTE, fit(k, 40, 88), 0, slot % 7, v, Hit.AMP);
            case Hit.BASS -> Hit.of(Hit.NOTE, fit(k, 28, 62), 0, slot % 7, v, Hit.AMP);
            case Hit.VOICE -> Hit.sing(fit(k, 48, 68), n.len < 350, v);
            case Hit.KEYS -> Hit.of(Hit.NOTE, fit(k, 28, 96), 0, slot % 7, v, p.kind == Hit.KEYS ? p.tone : Hit.PIANO);
            case Hit.TIMPANI -> Hit.orch(Hit.NOTE, fit(k, 38, 57), slot % 7, v);
            case Hit.OPERA -> Hit.of(Hit.NOTE, male ? fit(k, 41, 72) : fit(k, 57, 91), male ? 1 : 0, slot % 7, v, n.len > 900 ? 0 : (n.ms / 130 + k) % 3);
            case Hit.CONTRABASS -> Hit.orch(short_(p, n, inst), fit(k, 28, 57), slot % 7, v);
            case Hit.CELLO -> Hit.orch(short_(p, n, inst), fit(k, 36, 78), slot % 7, v);
            case Hit.VIOLIN -> Hit.orch(short_(p, n, inst), fit(k, 55, 103), slot % 7, v);
            case Hit.FLUTE -> Hit.orch(short_(p, n, inst), fit(k, 60, 98), slot % 7, v);
            case Hit.OBOE -> Hit.orch(short_(p, n, inst), fit(k, 58, 91), slot % 7, v);
            case Hit.CLARINET -> Hit.orch(short_(p, n, inst), fit(k, 50, 91), slot % 7, v);
            case Hit.BASSOON -> Hit.orch(short_(p, n, inst), fit(k, 34, 72), slot % 7, v);
            case Hit.SAX -> Hit.orch(short_(p, n, inst), fit(k, 44, 81), slot % 7, v);
            case Hit.TRUMPET -> Hit.orch(short_(p, n, inst), fit(k, 53, 86), slot % 7, v);
            case Hit.HORN -> Hit.orch(short_(p, n, inst), fit(k, 40, 77), slot % 7, v);
            case Hit.TROMBONE -> Hit.orch(short_(p, n, inst), fit(k, 36, 73), slot % 7, v);
            case Hit.TUBA -> Hit.orch(short_(p, n, inst), fit(k, 28, 61), slot % 7, v);
            case Hit.HARP -> Hit.orch(Hit.NOTE, fit(k, 28, 101), slot % 7, v);
            default -> -1;
        };
    }

    private static int short_(Part p, Note n, int inst) { return p.pluck && Hit.bowed(inst) ? Hit.PLUCK : n.len < 190 ? Hit.MUTE : Hit.NOTE; }

    private static int fit(int k, int lo, int hi) {
        while (k < lo) k += 12;
        while (k > hi) k -= 12;
        return k;
    }
}
