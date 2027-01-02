package com.soundgarden.music;

import java.util.ArrayList;
import java.util.List;

/** Готовые соло: держишь клавишу — персонаж играет сам, в тональности и темпе песни. Наборы разные по настроению и звуку. */
public final class Licks {
    /** at, len — шестнадцатые; bend — на сколько полутонов дотянуть после удара (буква p у ноты — тихо); fast — въехать, а не подтянуть; dive — уронить рычагом. */
    public record Note(double at, double len, int hit, float bend, boolean fast, boolean dive) {}

    /**
     * Набор из восьми фраз. sound — чем играть: гитаре — звук усилителя (номер в Tone + 1), басу — характер (BassTone), 0 — как на усилителе;
     * fx — эхо и вау без педалей; scale — гамма; major — играть в параллельном мажоре; prog — аккорды, если песни рядом нет, hold — по сколько тактов.
     */
    public record Mood(String id, int sound, int fx, int scale, boolean major, boolean swing, boolean ring, int tempo, int[] minorProg, int[] majorProg, int hold, String[][] lines) {
        public Key key(Key k) { return major && k.minor() ? new Key((k.root() + 3) % 12, false) : k; }

        /** Аккорд на этот такт без песни: номер клавиши 0-7. */
        public int chord(Key k, int bar) {
            int[] p = k.minor() ? minorProg : majorProg;
            return p[Math.floorMod(bar / hold, p.length)];
        }

        /** Ленивые шестнадцатые: каждая вторая чуть позже, на столько её доли. */
        double lazy() { return id.equals("funk") ? 0.16 : id.equals("disco") ? 0.05 : 0; }

        public int rounds(int which) { return lines[which].length; }
    }

    /** Длина одного такта. */
    public static final int ROUND = 16;
    public static final int VOICE = 6;
    public static final int ECHO = 1, WAH = 2;
    private static final String[] ROCK_NAMES = {"smooth", "down", "up", "tap", "pick", "octaves", "squeal", "bar"};

    static final Mood ROCK = new Mood("rock", 0, 0, 2, false, false, false, 120, new int[]{0, 4, 1, 5}, new int[]{0, 5, 3, 4}, 2, new String[][]{
        {"5':3b 4':1 3':2 1':2l 7:2 1':6", "1'':4b 7':2 5':2l 4':1 3':1l 1':2 3':4", "3':2 4':2b 5':3 4':1l 3':1 1':1l 7:1 5:1l 7:2 1':2"},
        {"1'':1 7':1l 6':1l 5':1l 7':1 6':1l 5':1l 4':1l 6':1 5':1l 4':1l 3':1l 5':1 4':1l 3':1l 1':1l", "5'':1 3'':1l 1'':1l 7':1 5':1l 4':1l 3':1 1':1l 7:1l 5:1 4:1l 3:1l 1:4"},
        {"1:1 2:1l 3:1l 5:1 3:1l 5:1l 6:1 5:1l 7:1l 1':1 7:1l 1':1l 2':1 3':1l 4':1 5':1l", "5:1 7:1l 1':1 3':1l 1':1 3':1l 4':1 5':1l 4':1 5':1l 7':1 1'':1l 2'':1 3'':3b"},
        {"R'':1tl F':1tl T':1tl R'':1tl F':1tl T':1tl R'':1tl F':1tl T':1tl R'':1tl F':1tl T':1tl T'':1tl R'':1tl F':1tl T'':1tl R'':1tl F':1tl T'':1tl R'':1tl F':1tl T'':1tl R'':1tl F':1tl",
            "T'':1tl R'':1tl F':1tl T'':1tl R'':1tl F':1tl T'':1tl R'':1tl F':1tl T'':1tl R'':1tl F':1tl R'':1tl F':1tl T':1tl R'':1tl F':1tl T':1tl R'':1tl F':1tl T':1tl R'':1tl F':1tl T':1tl"},
        {"1':1 1':1 1':1 1':1 3':1 3':1 3':1 3':1 4':1 4':1 4':1 4':1 5':1 5':1 5':1 5':1", "1'':1 1'':1 7':1 7':1 5':1 5':1 7':1 7':1 1'':1 1'':1 2'':1 2'':1 3'':1 3'':1 2'':1 2'':1"},
        {"1':2o 1':1o 3':3o 4':2o 3':2o 1':2o 7:4o", "5':2o 4':2o 3':2o 4':4o 1':2o 3':4o"},
        {"1:1m 1:1m 5:2q 1:1m 1:1m 1:2q 1:1m 1:1m 4:2q 3:4q", "1:1m 1:1m 1:1m 1':3q 1:1m 1:1m 1:2q 5:6q"},
        {"1'':16bd"}});

    /** Наборы для этого инструмента: у баса свои, клавиши играют гитарные. */
    public static Mood[] moods(int inst) { return inst == Hit.BASS ? Moods.BASS : Moods.GUITAR; }
    public static String moodName(int inst, int mood) { return "mood.soundgarden." + side(inst) + moods(inst)[mood].id; }
    private static String side(int inst) { return inst == Hit.BASS ? "bass." : "guitar."; }

    public static String name(int inst, int mood, int which) {
        Mood m = moods(inst)[mood];
        return "lick.soundgarden." + (m == ROCK ? ROCK_NAMES[which] : side(inst) + m.id + "." + which);
    }

    /** С подтяжкой внутри доли: вторая восьмая чуть позже. */
    private static double swing(double p, boolean on, double lazy) {
        if (lazy > 0 && p == Math.rint(p) && Math.floorMod((long) p, 2L) == 1) return p + lazy;
        double beat = Math.floor(p / 4) * 4, in = p - beat;
        return !on ? p : in < 2 ? beat + in * 1.33 : beat + 2.66 + (in - 2) * 0.67;
    }

    /** @param bar который такт фразы; chord — нижняя нота и лад аккорда, который звучит сейчас */
    public static List<Note> phrase(int inst, int mood, int which, int bar, Key song, int chordPitch, boolean chordMinor) {
        Mood m = moods(inst)[mood];
        Key key = m.key(song);
        boolean bass = inst == Hit.BASS;
        int open = bass ? 28 : 52, third = chordMinor ? 3 : 4, lo = bass ? 28 : 40, hi = bass ? 67 : 96;
        List<Note> out = new ArrayList<>();
        String[] v = m.lines[which];
        double p = 0;
        int extra = 0;                                                     // голоса, которые ещё звучат от прошлого двузвучия
        for (String w : v[Math.floorMod(bar, v.length)].split(" ")) {
            String[] a = w.split(":");
            String how = a[1].replaceAll("[0-9]", "");
            double len = Integer.parseInt(a[1].replaceAll("[a-z]", "")) * (how.indexOf('t') >= 0 ? 2 / 3.0 : 1), at = swing(p, m.swing, m.lazy()), end = swing(p + len, m.swing, m.lazy());
            p += len;
            if (a[0].equals("r")) {
                out.add(new Note(at, end - at, Hit.cut(7, m.ring), 0, false, false));
                extra = 0;
                continue;
            }
            int now = 0, n = 0;
            boolean two = how.indexOf('o') >= 0;
            String[] all = a[0].split("&");
            for (int i = 0; i < all.length + (two ? 1 : 0); i++) {
                int note;
                if (i == all.length) note = n + 12;
                else {
                    int step = -1, oct = 0, semi = 0;
                    for (char c : all[i].toCharArray()) switch (c) {
                        case '\'' -> oct++;
                        case ',' -> oct--;
                        case '#' -> semi++;
                        case 'b' -> semi--;
                        default -> step = c;
                    }
                    int up = step >= '1' && step <= '7' ? key.step(m.scale, step - '1' + oct * key.steps(m.scale), open) - open
                        : Math.floorMod(chordPitch - 4, 12) + 12 * oct + switch (step) { case 'T' -> third; case 'Q' -> 5; case 'F' -> 7; case 'X' -> 9; case 'S' -> 10; case 'N' -> 2; default -> 0; };
                    note = open + up + semi;
                }
                while (note < lo) note += 12;
                while (note > hi) note -= 12;
                if (i == 0) n = note;
                int voice = i == 0 ? VOICE : i;
                float bend = i > 0 ? 0 : how.indexOf('s') >= 0 ? 2 : how.indexOf('b') < 0 ? 0 : key.fits(m.scale, note - 1) ? 1 : 2;
                if (note - bend < lo) bend = 0;
                int kind = how.indexOf('m') >= 0 ? Hit.MUTE : how.indexOf('q') >= 0 ? Hit.SQUEAL : how.indexOf('l') >= 0 ? Hit.LEGATO : Hit.NOTE;
                int fx = m.fx | (how.indexOf('w') >= 0 ? WAH : 0);
                out.add(new Note(at, end - at, Hit.with(Hit.of(kind, note - (int) bend, 0, voice, how.indexOf('p') >= 0 ? 9 : kind == Hit.MUTE ? 11 : i == 0 ? 14 : 12, Hit.AMP), inst, m.sound, fx), bend, how.indexOf('s') >= 0, how.indexOf('d') >= 0));
                if (i > 0) now |= 1 << voice;
            }
            for (int i = 1; i < VOICE; i++) if ((extra & ~now & 1 << i) != 0) out.add(new Note(at, 0, Hit.cut(i, false), 0, false, false));
            extra = now;
            if (how.indexOf('k') >= 0) {                                    // коротко: струну сразу прижали
                out.add(new Note(at + (end - at) * 0.62, 0, Hit.cut(7, false), 0, false, false));
                extra = 0;
            }
        }
        out.sort(java.util.Comparator.comparingDouble(Note::at));
        return out;
    }

    private Licks() {}
}
