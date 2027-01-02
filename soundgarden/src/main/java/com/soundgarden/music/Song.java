package com.soundgarden.music;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Песня: партии ритм-гитары, соло, баса и барабанов по времени. Одинаково собирается у всех игроков,
 * поэтому по сети ходит только «какая песня и когда началась».
 */
public final class Song {
    /** Нота партии: ms от начала, касание, сколько звучит (0 — пока само не затихнет); taken — её звук есть в цельной записи соло. */
    public record Ev(int ms, int hit, int len, boolean taken) {
        public Ev(int ms, int hit, int len) { this(ms, hit, len, false); }
    }

    /** Нота соло для записи: время от начала записи, мс; how — чем сыграна (см. Builder.line). */
    public record Note(int ms, int len, int pitch, String how) {}

    /** Соло, записанное одним куском: звук solo.<id>. Начинается чуть раньше первой ноты. */
    public record Take(String id, int ms, int len, int tone, List<Note> notes) {}

    /** На сколько запись начинается раньше первой ноты. */
    public static final int LEAD_IN = 10;

    public static final int RHYTHM = 0, LEAD = 1, BASS = 2, DRUMS = 3, VOICE = 4, KEYS = 5, PARTS = 6;
    /** Какие клавиши просятся в песню: рояль, электропиано, орган, синтезатор. */
    public final int keys;
    /** 0 — обычная, 1 — медленная и спокойная (в зале зажигают фонарики), 2 — тяжёлая (в зале слэм). */
    public final int mood;

    public final String id;
    public final Key key;
    public final int bpm, bars, lengthMs;
    /** Характер барабанов: 0 — плотный, 1 — сырой. */
    public final int kit;
    /** Счёт палочками перед песней: четыре доли. */
    public final int countMs;
    public final List<List<Ev>> parts;
    public final List<Take> takes;
    /** Какие звуки усилителя стоят за чистым, лёгким и тяжёлым звуком песни. */
    private final int[] rig;
    /** Каким басом играют песню (BassTone): обычно и на тяжёлых местах. */
    public final int bass, loudBass;
    /** Аккорд каждого такта: номер клавиши 0-7 (две половины такта). */
    private final int[] chords;
    /** Сила такта 0-3: на ней держится, как пляшет публика. */
    private final int[] power;
    private final double stepMs;

    Song(Builder b) {
        id = b.id;
        key = b.key;
        bpm = b.bpm;
        kit = b.kit;
        bars = b.bar;
        stepMs = b.step;
        countMs = (int) Math.round(b.step * 16);
        chords = b.chords.stream().mapToInt(i -> i).toArray();
        power = b.power.stream().mapToInt(i -> i).toArray();
        mood = b.heavy() ? 2 : b.bpm <= 100 && b.rig[1] != Tone.ALT.ordinal() ? 1 : 0;
        keys = b.keys();
        b.vocals();
        b.comp(keys);
        List<List<Ev>> p = new ArrayList<>();
        for (List<Ev> l : b.parts) {
            l.sort(Comparator.comparingInt(Ev::ms));
            p.add(List.copyOf(l));
        }
        parts = List.copyOf(p);
        rig = b.rig.clone();
        bass = b.bass;
        loudBass = b.loudBass;
        takes = b.takes.stream().sorted(Comparator.comparingInt(Take::ms)).toList();
        lengthMs = countMs + (int) Math.round(bars * 16 * stepMs) + 2600;
    }

    /** Звук усилителя для ноты песни. */
    public int tone(int hitTone) { return rig[Math.min(hitTone, rig.length - 1)]; }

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
        private int tone, seed = 7, kit = 1;
        private final int[] rig = {Tone.CLEAN.ordinal(), Tone.BLUES.ordinal(), Tone.HARD.ordinal()};
        final List<Take> takes = new ArrayList<>();
        private final java.util.Map<String, String> known = new java.util.HashMap<>();
        /** Соло, которое сейчас записывается. */
        private List<Note> took;
        private int takeAt;

        /** Стиль: звук лёгкого и тяжёлого перегруза. */
        Builder rig(Tone light, Tone heavy) {
            rig[1] = light.ordinal();
            rig[2] = heavy.ordinal();
            return this;
        }

        private int bass = BassTone.FINGER, loudBass = BassTone.DRIVE;

        /** Какой бас в песне: обычно и на тяжёлых местах. */
        Builder bass(int soft, int loud) {
            bass = soft;
            loudBass = loud;
            return this;
        }

        private int low(int kind, int note, int vel, int t) { return Hit.with(Hit.of(kind, note, 0, 0, vel, t == 2 ? 2 : 0), Hit.BASS, t == 2 ? loudBass : bass, 0); }

        /** Плотные барабаны, как в метале. */
        Builder metal() {
            kit = 0;
            return this;
        }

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
            strings(part, pat, n, new int[]{key.chordPitch(c1), key.chordQ(c1)}, new int[]{key.chordPitch(c2), key.chordQ(c2)});
        }

        private void strings(int part, String pat, int n, int[] c1, int[] c2) {
            if (pat.isEmpty()) return;
            for (int i = 0; i < 16; i++) {
                char c = step(pat, n, i);
                if (c == '-' || c == '.') continue;
                int len = 1;
                while (i + len < 16 && step(pat, n, i + len) == '-') len++;
                if (i + len == 16) len += 0;
                int p = (i < 8 ? c1 : c2)[0], q = (i < 8 ? c1 : c2)[1], v = (i % 4 == 0 ? 13 : 10) + rnd(3);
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
                    if (c == 'm') put(part, s, low(Hit.MUTE, r, 9, tone), 0);
                    else if (c == 'p') put(part, s, low(Hit.SQUEAL, r + 12, v, tone), len * 0.7);   // поддели струну октавой выше
                    else put(part, s, low(Hit.NOTE, m, v, tone), len * 0.92);
                }
            }
        }

        private static final String DRUM = "ksho" + "ptmfcrb" + "|gdanluw";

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
                    if (kind == Hit.KICK && c == 'd') k = Hit.KICK2;              // вторая бочка
                    put(DRUMS, bar * 16 + i, Hit.drum(k, c == 'X' ? 15 : c == 'g' ? 7 : 10 + rnd(3) - (i % 4 == 0 || kind != 2 ? 0 : 3)), 0);
                }
            }
        }

        /** Мелодия ступенями: «5:4 6:2 1':2 r:4» — ступень, октава (' выше, , ниже), длина в шестнадцатых; # и b — полтона. */
        private void melody(String s, int from, int t) {
            double to = from;
            for (String w : s.replace("|", " ").trim().split("\\s+")) to += length(w.split(":")[1]);
            lead(s, from, Math.min(to, bar * 16), t, 12);
        }

        // ------------------------------------------------------------ куски посложнее: рифы нотами, аккорды вне тональности
        /** Аккорд куска: 1-8 — клавиша, s3 — на три полутона выше тоники (квинта, вне тональности). */
        private int[] chord(String c) {
            boolean min = c.endsWith("m");
            if (min) c = c.substring(0, c.length() - 1);
            if (c.charAt(0) != 's') {
                int i = Integer.parseInt(c) - 1;
                return new int[]{key.chordPitch(i), min ? 1 : key.chordQ(i)};
            }
            return new int[]{Math.floorMod(key.root() + Integer.parseInt(c.substring(1)), 12), min ? 1 : 0};
        }

        /**
         * Кусок песни строками. chords — аккорды по тактам, rows:
         * «G2 рисунок» — ритм-гитара (цифра — звук: 0 чистый, 1 хруст, 2 перегруз), «R2 ноты» — риф нотами вместо аккордов,
         * «L2 ноты» — вторая гитара, «B рисунок» и «N ноты» — бас, остальное — барабаны, как в part.
         * Ноты и рисунки короче куска повторяются по кругу.
         */
        Builder sec(int times, String chordLine, int pow, String... rows) {
            String[] ch = chordLine.trim().split("\\s+");
            int from = bar, total = ch.length * times;
            List<String> drums = new ArrayList<>();
            for (String r : rows) if (r.charAt(1) == ':' || r.charAt(0) == '!' || r.charAt(0) == '^') drums.add(r);
            for (int n = 0; n < total; n++, bar++) {
                String[] h = ch[n % ch.length].split("/");
                int[] a = chord(h[0]), b = h.length > 1 ? chord(h[1]) : a;
                chords.add(key.find(a[0], a[1]));
                chords.add(key.find(b[0], b[1]));
                power.add(pow);
                for (String r : rows) {
                    char k = r.charAt(0);
                    if (k == 'G' && r.charAt(1) != ':') {
                        tone = r.charAt(1) - '0';
                        strings(RHYTHM, r.substring(3), n, a, b);
                    } else if (k == 'B') strings(BASS, r.substring(2), n, a, b);
                }
                beat(drums.toArray(String[]::new), n, n == total - 1);
            }
            for (String r : rows) switch (r.charAt(0)) {
                case 'R' -> line(RHYTHM, r.substring(3), from * 16, bar * 16, r.charAt(1) - '0', -1);
                case 'L' -> lead(r.substring(3), from * 16, bar * 16, r.charAt(1) - '0', 0);
                case 'N' -> line(BASS, r.substring(2), from * 16, bar * 16, tone, -1);
                default -> {}
            }
            return this;
        }

        /** Соло: ноты по кругу, а каждый круг (не короче двух тактов) — ещё и цельная запись. */
        private void lead(String s, double p, double to, int t, int up) {
            double round = 0;
            for (String w : s.replace("|", " ").trim().split("\\s+")) round += length(w.split(":")[1]);
            double piece = round * Math.max(1, Math.ceil(32 / round - 0.01));
            for (double a = p; a < to - 0.01; a += piece) {
                double end = Math.min(a + piece, to);
                took = new ArrayList<>();
                takeAt = at(a, 0) - LEAD_IN;
                line(LEAD, s, a, end, t, 0, up);
                tune(s, a, end, up);
                if (!took.isEmpty()) {
                    String k = s + "/" + (end - a) + "/" + t, name = known.computeIfAbsent(k, i -> id + "_" + (known.size() + 1));
                    takes.add(new Take(name, takeAt, (int) Math.round((end - a) * step), t, List.copyOf(took)));
                }
                took = null;
            }
        }

        /** Длина ноты в шестнадцатых; t — триоль шестнадцатых (тэппинг). */
        private static double length(String s) { return Double.parseDouble(s.replaceAll("[a-z]", "")) * (s.indexOf('t') >= 0 ? 2 / 3.0 : 1); }

        private void line(int part, String s, double p, double to, int t, int octave) { line(part, s, p, to, t, octave, 0); }

        /**
         * Ноты по кругу до конца куска: «1:2 b3:2m 5&1':4 r:4»; m — глухо, p — квинтой, o — с октавой, & — вместе.
         * Как сыграно: b — подтяжкой снизу, v — с вибрато, l — связно, t — тэппинг триолями, s — въехать, q — визг, d — уронить рычагом.
         */
        private void line(int part, String s, double p, double to, int t, int octave, int up) {
            String[] w = s.replace("|", " ").trim().split("\\s+");
            for (int i = 0; p < to - 0.01; i++) {
                String[] a = w[i % w.length].split(":");
                String tail = a[1].replaceAll("[0-9.]", "");
                double len = length(a[1]);
                if (!a[0].equals("r")) {
                    int v = 0;
                    for (String n : a[0].split("&")) {
                        int d = 0, oct = octave + 1, semi = 0;
                        for (char c : n.toCharArray()) {
                            if (c >= '1' && c <= '7') d = c - '1';
                            else if (c == '\'') oct++;
                            else if (c == ',') oct--;
                            else if (c == '#') semi++;
                            else if (c == 'b') semi--;
                        }
                        int m = key.degree(d, oct) + semi - (part == BASS ? 24 : 12) + up, vel = 12 + rnd(3);
                        double ring = Math.min(len, to - p) * 0.97;
                        if (part == BASS) put(part, p, low(tail.contains("m") ? Hit.MUTE : tail.contains("q") ? Hit.SQUEAL : tail.contains("l") ? Hit.LEGATO : Hit.NOTE, m, vel, t), tail.contains("m") ? 0 : tail.contains("q") ? ring * 0.7 : ring);
                        else if (tail.contains("p")) put(part, p, Hit.of(tail.contains("m") ? Hit.CHUG : Hit.DOWN, Key.guitarRoot(m % 12), 0, 0, vel, t), tail.contains("m") ? 0 : ring);
                        else {
                            int kind = tail.contains("m") ? Hit.MUTE : tail.contains("q") ? Hit.SQUEAL : tail.contains("l") || tail.contains("t") ? Hit.LEGATO : Hit.NOTE;
                            sing(part, p, Hit.of(kind, m, 0, v, vel, t), kind == Hit.MUTE ? 0 : ring, tail);
                            if (tail.contains("o")) sing(part, p, Hit.of(Hit.NOTE, m + 12, 0, v + 2, vel - 1, t), ring, tail);
                        }
                        v++;
                    }
                }
                p += len;
            }
        }

        private void sing(int part, double s, int hit, double len, String how) {
            boolean t = part == LEAD && took != null;
            parts.get(part).add(new Ev(at(s, 5), hit, len <= 0 ? 0 : (int) Math.round(len * step), t));
            if (t) took.add(new Note(at(s, 0) - takeAt, (int) Math.round((len <= 0 ? 0.5 : len) * step), Hit.value(hit), how.isEmpty() ? "-" : how));
        }

        /** Последний удар всей группы. */
        Builder end(int chord) {
            int p = key.chordPitch(chord - 1), q = key.chordQ(chord - 1);
            double s = bar * 16;
            put(RHYTHM, s, Hit.of(Hit.DOWN, Key.guitarRoot(p), q, 0, 15, tone), 0);
            put(LEAD, s, Hit.of(Hit.NOTE, key.degree(0, 1), 0, 0, 14, tone), 0);
            put(BASS, s, low(Hit.NOTE, Key.bassRoot(p), 15, tone), 0);
            put(DRUMS, s, Hit.drum(Hit.CRASH, 14), 0);
            put(DRUMS, s, Hit.drum(Hit.KICK, 15), 0);
            chords.add(chord - 1);
            chords.add(chord - 1);
            power.add(1);
            return this;
        }

        // ------------------------------------------------------------ голос: живые «о-о-о» и выкрики, слов нет
        /** Такты, где вокалист уже поёт мелодию. */
        private final java.util.Set<Integer> sung = new java.util.HashSet<>();

        /** Простую мелодию соло-гитары поёт и вокалист: в припеве их двое. Беглое и с приёмами — только гитара. */
        private void tune(String s, double p, double to, int up) {
            String[] w = s.replace("|", " ").trim().split("\\s+");
            double all = 0;
            int n = 0, lo = 200, hi = 0;
            List<double[]> notes = new ArrayList<>();
            for (int i = 0; p < to - 0.01; i++) {
                String[] a = w[i % w.length].split(":");
                double len = length(a[1]);
                if (!a[0].equals("r")) {
                    if (a[0].indexOf('&') >= 0 || a[1].matches(".*[a-z].*")) return;
                    int d = 0, oct = 1, semi = 0;
                    for (char c : a[0].toCharArray()) {
                        if (c >= '1' && c <= '7') d = c - '1';
                        else if (c == '\'') oct++;
                        else if (c == ',') oct--;
                        else if (c == '#') semi++;
                        else if (c == 'b') semi--;
                    }
                    int m = key.degree(d, oct) + semi - 12 + up;
                    notes.add(new double[]{p, m, Math.min(len, to - p)});
                    lo = Math.min(lo, m);
                    hi = Math.max(hi, m);
                    all += len;
                    n++;
                }
                p += len;
            }
            if (n == 0 || all / n < 2.6) return;
            int shift = 0;
            while (hi + shift > 69) shift -= 12;
            while (lo + shift < 47 && hi + shift + 12 <= 69) shift += 12;
            for (double[] q : notes) {
                int m = (int) q[1] + shift;
                while (m < 47) m += 12;
                put(VOICE, q[0], Hit.sing(m, q[2] < 3.5, 12 + rnd(3)), q[2] * 0.94);
                sung.add((int) (q[0] / 16));
            }
        }

        /** Где мелодии нет, а песня на подъёме: в тяжёлых — выкрики, в остальных — протяжное «о-о-о». */
        private void vocals() {
            boolean heavy = heavy();
            int last = 58;
            for (int b = 0; b < bar; b++) {
                int pow = power.get(b), run = 0;
                while (b - run > 0 && power.get(b - run - 1) == pow) run++;
                if (sung.contains(b) || pow == 0 || pow == 1 && run % 8 != 7 || pow == 2 && !heavy && run % 4 < 2 || pow == 3 && !heavy && run % 8 > 5) continue;
                double s = b * 16;
                if (heavy && pow >= 2) {
                    if (run == 0) put(VOICE, s, Hit.shout(Hit.SCREAM, 14), 0);
                    else if (pow == 3 && run % 4 == 3) put(VOICE, s + 12, Hit.shout(Hit.GO, 14), 0);
                    else if (run % 2 == 1) {
                        put(VOICE, s + 4, Hit.shout(Hit.HEY, 13), 0);
                        put(VOICE, s + 12, Hit.shout(Hit.HEY, 14), 0);
                    }
                    continue;
                }
                int c1 = chords.get(b * 2), c2 = chords.get(b * 2 + 1);
                if (c1 < 0 || c2 < 0) continue;
                int a = tone(c1, last), z = tone(c2, a + (run % 2 == 0 ? 2 : -2));
                if (run % 2 == 0) {
                    put(VOICE, s, Hit.sing(a, false, 13), 5.6);
                    put(VOICE, s + 6, Hit.sing(z, false, 12), 1.9);
                    put(VOICE, s + 8, Hit.sing(z, false, 13), 7.6);
                } else {
                    put(VOICE, s, Hit.sing(a, true, 12), 3.8);
                    put(VOICE, s + 4, Hit.sing(z, false, 13), 9.5);
                }
                last = Math.max(54, Math.min(63, z));
            }
            if (power.size() > bar) put(VOICE, bar * 16, heavy ? Hit.shout(Hit.SCREAM, 14) : Hit.sing(tone(chords.getLast(), 58), true, 13), 9);
            if (parts.get(VOICE).isEmpty()) put(VOICE, 0, Hit.shout(Hit.HEY, 13), 0);
            List<Ev> l = parts.get(VOICE);
            l.sort(Comparator.comparingInt(Ev::ms));
            for (int i = 0; i + 1 < l.size(); i++) {                       // между нотами — вдох
                Ev e = l.get(i);
                if (e.len() > 0) l.set(i, new Ev(e.ms(), e.hit(), Math.max(60, Math.min(e.len(), l.get(i + 1).ms() - e.ms() - 15))));
            }
        }

        private boolean heavy() { return rig[2] == Tone.METAL.ordinal() || rig[2] == Tone.POST.ordinal() || rig[2] == Tone.PUNK.ordinal(); }

        // ------------------------------------------------------------ клавиши: аккорды песни, у каждого звука своя манера
        private int keys() {
            if (heavy()) return rig[2] == Tone.PUNK.ordinal() ? Hit.ORGAN : Hit.SYNTH;
            return bpm < 90 || bpm >= 112 && bpm <= 125 ? Hit.PIANO : swing > 0 || bpm > 140 ? Hit.ORGAN : bpm < 112 ? Hit.RHODES : Hit.SYNTH;
        }

        /** По силе такта: тихо, в куплете, в припеве. C — бас и аккорд, t — аккорд, b — бас, 1-4 — ноты аккорда по одной. */
        private static final String[][] COMP = {
            {"C-------3-2-----", "C-----t-C---t---", "C-t-t-t-C-t-t-t-"}, {"C-----------t---", "C--t--t---t-C---", "C--t--t-C--t--t-"},
            {"C---------------", "C-------t-----t-", "C---t-t-C---t-t-"}, {"C---------------", "C-------C-------", "b-1-2-3-4-3-2-1-"}};

        private void comp(int sound) {
            int chord = 0;
            for (int b = 0; b < bar; b++) for (int i = 0; i < 16; i++) {
                int c = chords.get(b * 2 + i / 8), pow = power.get(b);
                if (c >= 0) chord = c;
                char k = COMP[sound][Math.max(0, Math.min(3, pow) - 1)].charAt(i);
                // смена аккорда посередине такта слышна, даже если в рисунке там пусто
                if (i == 8 && k == '-' && chords.get(b * 2) != chords.get(b * 2 + 1)) k = 'C';
                if (k == '-' || pow == 0) continue;
                int len = 1, r = Hit.KEYS_LOW + key.chordPitch(chord), q = key.chordQ(chord), v = (i % 4 == 0 ? 12 : 10) + rnd(2);
                while (i + len < 16 && COMP[sound][Math.max(0, Math.min(3, pow) - 1)].charAt(i + len) == '-' && i + len != 8) len++;
                if (k == 'C') {                                            // левая рука держит бас до следующего баса
                    int hold = 1;
                    while (i + hold < 16 && i + hold != 8 && COMP[sound][Math.max(0, Math.min(3, pow) - 1)].charAt(i + hold) != 'C') hold++;
                    put(KEYS, b * 16 + i, Hit.of(Hit.NOTE, r, 0, 4, v - 4, sound), hold * 0.95);
                }
                if (k == 'C' || k == 't') put(KEYS, b * 16 + i, Hit.of(Hit.UP, r, q, 0, v, sound), len * 0.94);
                else {
                    int[] t = Key.triad(r % 12, q);
                    put(KEYS, b * 16 + i, Hit.of(Hit.NOTE, k == 'b' ? r : k == '4' ? t[0] + 12 : t[k - '1'], 0, k == 'b' ? 4 : k - '1', v, sound), k == 'b' ? 14 : 2.4);
                }
            }
            if (power.size() > bar) put(KEYS, bar * 16, Hit.of(Hit.DOWN, Hit.KEYS_LOW + key.chordPitch(chords.getLast()), key.chordQ(chords.getLast()), 0, 14, sound), 12);
        }

        /** Ближайшая к near нота аккорда, удобная голосу. */
        private int tone(int chord, int near) {
            int best = 57, r = key.chordPitch(chord);
            for (int m = 50; m <= 67; m++) {
                int d = Math.floorMod(m - r, 12);
                if ((d == 0 || d == 7 || d == (key.chordQ(chord) == 1 ? 3 : 4)) && Math.abs(m - near) < Math.abs(best - near) || best == 57 && m == 50) best = m;
            }
            return best;
        }

        Song build() { return new Song(this); }
    }
}
