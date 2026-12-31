package com.gruppa.music;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Песня: партии ритм-гитары, соло, баса и барабанов по времени. Одинаково собирается у всех игроков,
 * поэтому по сети ходит только «какая песня и когда началась».
 */
public final class Song {
    /** Нота партии: ms от начала, касание, сколько звучит (0 — пока само не затихнет). */
    public record Ev(int ms, int hit, int len) {}

    public static final int RHYTHM = 0, LEAD = 1, BASS = 2, DRUMS = 3, PARTS = 4;

    public final String id;
    public final Key key;
    public final int bpm, bars, lengthMs;
    /** Счёт палочками перед песней: четыре доли. */
    public final int countMs;
    public final List<List<Ev>> parts;
    /** Аккорд каждого такта: номер клавиши 0-7 (две половины такта). */
    private final int[] chords;
    /** Сила такта 0-3: на ней держится, как пляшет публика. */
    private final int[] power;
    private final double stepMs;

    Song(Builder b) {
        id = b.id;
        key = b.key;
        bpm = b.bpm;
        bars = b.bar;
        stepMs = b.step;
        countMs = (int) Math.round(b.step * 16);
        chords = b.chords.stream().mapToInt(i -> i).toArray();
        power = b.power.stream().mapToInt(i -> i).toArray();
        List<List<Ev>> p = new ArrayList<>();
        for (List<Ev> l : b.parts) {
            l.sort(Comparator.comparingInt(Ev::ms));
            p.add(List.copyOf(l));
        }
        parts = List.copyOf(p);
        lengthMs = countMs + (int) Math.round(bars * 16 * stepMs) + 2600;
    }

    public double beatMs() { return stepMs * 4; }

    private int bar(double ms) { return (int) Math.floor((ms - countMs) / (stepMs * 16)); }

    /** Какой аккорд сейчас (номер клавиши) или -1. Чуть с опережением, чтобы успеть переставить палец. */
    public int chordAt(double ms) {
        int h = (int) Math.floor((ms - countMs + stepMs) / (stepMs * 8));
        return h < 0 ? chords[0] : h >= chords.length ? -1 : chords[h];
    }

    public int powerAt(double ms) {
        int b = bar(ms);
        return b < 0 || b >= power.length ? 0 : power[b];
    }

    // ---------------------------------------------------------------- сборка
    static final class Builder {
        final String id;
        final Key key;
        final int bpm;
        final double step, swing;
        final List<List<Ev>> parts = new ArrayList<>();
        final List<Integer> chords = new ArrayList<>(), power = new ArrayList<>();
        int bar;
        private int tone, seed = 7;

        Builder(String id, Key key, int bpm, double swing) {
            this.id = id;
            this.key = key;
            this.bpm = bpm;
            this.swing = swing;
            step = 60000.0 / bpm / 4;
            for (int i = 0; i < PARTS; i++) parts.add(new ArrayList<>());
            for (int i = 0; i < 4; i++) parts.get(DRUMS).add(new Ev((int) Math.round(i * 4 * step), Hit.drum(Hit.STICK, 13), 0));
        }

        private int rnd(int n) {
            seed = seed * 1103515245 + 12345;
            return (seed >>> 16) % n;
        }

        /** Время шестнадцатой с учётом свинга; чуть-чуть живой неточности. */
        private int at(double s, int loose) {
            double q = Math.floor(s / 2) * 2, in = s - q;
            double w = in <= 0 ? 0 : swing > 0 && in >= 1 ? 1 + (in - 1) : in;
            double half = Math.floor(s / 4) * 4, off = s - half;
            double t = swing > 0 && off >= 2 && off < 4 ? half + 2 + swing + (off - 2) * (2 - swing) / 2 : q + w;
            return (int) Math.max(0, Math.round((t + 16) * step + (loose > 0 ? rnd(loose * 2 + 1) - loose : 0)));
        }

        private void put(int part, double s, int hit, double len) {
            parts.get(part).add(new Ev(at(s, part == DRUMS ? 3 : 5), hit, len <= 0 ? 0 : (int) Math.round(len * step)));
        }

        /**
         * Кусок песни. chords — «1 5 6 4»: номера аккордов по тактам (через / — половины такта).
         * g, b — рисунок ритма на 16 шагов (или больше тактов подряд), d — строки барабанов «имя:рисунок».
         */
        Builder part(int times, String chordLine, int pow, int gTone, String g, String b, String lead, int leadTone, String... d) {
            tone = gTone;
            String[] ch = chordLine.trim().split("\\s+");
            int from = bar, total = ch.length * times;
            for (int n = 0; n < total; n++, bar++) {
                String[] h = ch[n % ch.length].split("/");
                int c1 = Integer.parseInt(h[0]) - 1, c2 = h.length > 1 ? Integer.parseInt(h[1]) - 1 : c1;
                chords.add(c1);
                chords.add(c2);
                power.add(pow);
                boolean last = n == total - 1;
                strings(RHYTHM, g, n, c1, c2);
                strings(BASS, b, n, c1, c2);
                beat(d, n, last);
            }
            if (!lead.isEmpty()) melody(lead, from * 16, leadTone);
            return this;
        }

        private static char step(String s, int bar, int i) {
            String p = s.replace(" ", "").replace("|", "");
            return p.isEmpty() ? '-' : p.charAt((bar * 16 + i) % p.length());
        }

        private void strings(int part, String pat, int n, int c1, int c2) {
            if (pat.isEmpty()) return;
            for (int i = 0; i < 16; i++) {
                char c = step(pat, n, i);
                if (c == '-' || c == '.') continue;
                int len = 1;
                while (i + len < 16 && step(pat, n, i + len) == '-') len++;
                if (i + len == 16) len += 0;
                int ch = i < 8 ? c1 : c2, p = key.chordPitch(ch), q = key.chordQ(ch), v = (i % 4 == 0 ? 13 : 10) + rnd(3);
                double s = bar * 16 + i;
                if (part == RHYTHM) {
                    int r = Key.guitarRoot(p);
                    if (c == 'D') put(part, s, Hit.of(Hit.DOWN, r, q, 0, v, tone), len);
                    else if (c == 'U') put(part, s, Hit.of(Hit.UP, r, q, 0, v - 2, tone), len);
                    else if (c == 'x') put(part, s, Hit.of(Hit.CHUG, r, q, 0, v - 1, tone), 0);
                    else if (c >= '1' && c <= '6') {                         // перебор по нотам аккорда
                        int[] a = {0, 7, 12, 12 + (q == 1 ? 3 : 4), 19, 24};
                        put(part, s, Hit.of(Hit.NOTE, r + a[c - '1'], 0, c - '1', v - 2, tone), 9);
                    }
                } else {
                    int r = Key.bassRoot(p), third = q == 1 ? 3 : 4;
                    int m = c == 'R' ? r : c == '8' ? r + 12 : c == '5' ? r + 7 : c == '3' ? r + third : c == '6' ? r + 9 : c == '7' ? r + 10 : c == '4' ? r + 5 : c == '2' ? r + 2 : r;
                    if (c == 'm') put(part, s, Hit.of(Hit.MUTE, r + 12, 0, 0, 9, Hit.AMP), 0);
                    else put(part, s, Hit.of(Hit.NOTE, m, 0, 0, v, tone == 2 ? 2 : 0), len * 0.92);
                }
            }
        }

        private static final String DRUM = "ksho" + "ptmfcrb" + "|g";

        private void beat(String[] lines, int n, boolean last) {
            for (String l : lines) {
                boolean fill = l.startsWith("!"), first = l.startsWith("^");
                if (fill && !last || first && n != 0) continue;
                boolean mute = false;
                for (String o : lines) if (o.startsWith("!") && last && !fill && !first && o.charAt(1) == l.charAt(0)) mute = true;
                if (mute) continue;                                        // в сбивке этот барабан играет другое
                String s = fill || first ? l.substring(1) : l;
                int kind = DRUM.indexOf(s.charAt(0));
                String pat = s.substring(2);
                for (int i = 0; i < 16; i++) {
                    char c = step(pat, fill || first ? 0 : n, i);
                    if (c == '-' || c == '.') continue;
                    int k = kind == 1 && c == 'g' ? Hit.GHOST : kind;
                    put(DRUMS, bar * 16 + i, Hit.drum(k, c == 'X' ? 15 : c == 'g' ? 7 : 10 + rnd(3) - (i % 4 == 0 || kind != 2 ? 0 : 3)), 0);
                }
            }
        }

        /** Мелодия ступенями: «5:4 6:2 1':2 r:4» — ступень, октава (' выше, , ниже), длина в шестнадцатых; # и b — полтона. */
        private void melody(String s, int from, int t) {
            double p = from;
            for (String w : s.replace("|", " ").trim().split("\\s+")) {
                String[] a = w.split(":");
                double len = Double.parseDouble(a[1]);
                if (!a[0].equals("r")) {
                    int d = 0, oct = 1, semi = 0;
                    for (char c : a[0].toCharArray()) {
                        if (c >= '1' && c <= '7') d = c - '1';
                        else if (c == '\'') oct++;
                        else if (c == ',') oct--;
                        else if (c == '#') semi++;
                        else if (c == 'b') semi--;
                    }
                    put(LEAD, p, Hit.of(Hit.NOTE, key.degree(d, oct) + semi, 0, 0, 13, t), len * 0.97);
                }
                p += len;
            }
        }

        /** Последний удар всей группы. */
        Builder end(int chord) {
            int p = key.chordPitch(chord - 1), q = key.chordQ(chord - 1);
            double s = bar * 16;
            put(RHYTHM, s, Hit.of(Hit.DOWN, Key.guitarRoot(p), q, 0, 15, tone), 0);
            put(LEAD, s, Hit.of(Hit.NOTE, key.degree(0, 1), 0, 0, 14, tone), 0);
            put(BASS, s, Hit.of(Hit.NOTE, Key.bassRoot(p), 0, 0, 15, tone == 2 ? 2 : 0), 0);
            put(DRUMS, s, Hit.drum(Hit.CRASH, 14), 0);
            put(DRUMS, s, Hit.drum(Hit.KICK, 15), 0);
            chords.add(chord - 1);
            chords.add(chord - 1);
            power.add(1);
            return this;
        }

        Song build() { return new Song(this); }
    }
}
