package com.soundgarden.music;

/** Тональность: восемь аккордов и ноты соло, которые в ней всегда звучат верно. */
public record Key(int root, boolean minor, java.util.List<Integer> set) {
    private static final String[] NAMES = {"C", "C#", "D", "Eb", "E", "F", "F#", "G", "G#", "A", "Bb", "B"};
    private static final int[] MAJ = {0, 2, 4, 5, 7, 9, 10, 4}, MIN = {0, 3, 5, 7, 8, 10, 7, 5};
    private static final int[] MAJ_Q = {0, 1, 1, 0, 0, 1, 0, 0}, MIN_Q = {1, 0, 1, 1, 0, 0, 0, 0};
    private static final int[] SCALE_MAJ = {0, 2, 4, 5, 7, 9, 11}, SCALE_MIN = {0, 2, 3, 5, 7, 8, 10};
    private static final int[] PENTA_MAJ = {0, 2, 4, 7, 9}, PENTA_MIN = {0, 3, 5, 7, 10};

    /** set — свои восемь аккордов песни (высота + 12, если минор) вместо обычных ступеней; пусто — обычные. */
    public Key {
        set = set.size() == 8 ? java.util.List.copyOf(set) : java.util.List.of();
    }

    public Key(int root, boolean minor) { this(root, minor, java.util.List.of()); }

    /** Тональности на ручке усилителя. */
    public static final Key[] KNOB = {new Key(4, true), new Key(9, true), new Key(2, true), new Key(11, true), new Key(4, false), new Key(9, false), new Key(2, false), new Key(7, false), new Key(0, false), new Key(5, false)};

    public int chordPitch(int i) { return !set.isEmpty() ? set.get(i & 7) % 12 : (root + (minor ? MIN : MAJ)[i & 7]) % 12; }
    public int chordQ(int i) { return !set.isEmpty() ? set.get(i & 7) / 12 : (minor ? MIN_Q : MAJ_Q)[i & 7]; }
    public String chordName(int i) { return NAMES[chordPitch(i)] + (chordQ(i) == 1 ? "m" : ""); }
    public static String note(int n) { return NAMES[Math.floorMod(n, 12)]; }
    public String name() { return NAMES[root] + (minor ? "m" : ""); }

    /** Нижняя нота аккорда на гитаре: от открытой шестой струны (ми) и выше. */
    public static int guitarRoot(int pitch) { return 40 + Math.floorMod(pitch - 4, 12); }
    public static int bassRoot(int pitch) { return 28 + Math.floorMod(pitch - 4, 12); }

    /** Трезвучие под правой рукой клавишника: снизу вверх, вокруг середины клавиатуры. */
    public static int[] triad(int pitch, int q) {
        int[] t = {pitch, pitch + (q == 1 ? 3 : 4), pitch + 7};
        for (int i = 0; i < 3; i++) t[i] = 57 + Math.floorMod(t[i] - 57, 12);
        java.util.Arrays.sort(t);
        return t;
    }

    /** Ступень пентатоники (0-7) с октавой: соло без фальшивых нот. */
    public int solo(int i, int octave) {
        int[] p = minor ? PENTA_MIN : PENTA_MAJ;
        return 40 + Math.floorMod(root - 4, 12) + octave * 12 + p[i % 5] + 12 * (i / 5);
    }

    /** Ступень обычной гаммы: 0 — тоника. */
    public int degree(int i, int octave) {
        int[] s = minor ? SCALE_MIN : SCALE_MAJ;
        return 52 + Math.floorMod(root - 4, 12) + octave * 12 + s[Math.floorMod(i, 7)] + 12 * Math.floorDiv(i, 7);
    }

    // ---------------------------------------------------------------- гаммы для соло
    public static final String[] SCALES = {"penta", "blues", "natural", "harmonic", "phrygian", "crooked"};
    private static final int[][] MIN_SCALES = {{0, 3, 5, 7, 10}, {0, 3, 5, 6, 7, 10}, {0, 2, 3, 5, 7, 8, 10}, {0, 2, 3, 5, 7, 8, 11}, {0, 1, 4, 5, 7, 8, 10}, {0, 1, 3, 4, 6, 7, 9, 10}},
        MAJ_SCALES = {{0, 2, 4, 7, 9}, {0, 2, 3, 4, 7, 9}, {0, 2, 4, 5, 7, 9, 11}, {0, 2, 4, 5, 7, 8, 11}, {0, 1, 4, 5, 7, 8, 10}, {0, 1, 3, 4, 6, 7, 9, 10}};

    private int[] scale(int s) { return (minor ? MIN_SCALES : MAJ_SCALES)[Math.floorMod(s, SCALES.length)]; }

    /** Нота гаммы: step — ступень от нижней тоники, open — низ инструмента (40 у гитары, 28 у баса). */
    public int step(int s, int step, int open) {
        int[] a = scale(s);
        return open + Math.floorMod(root - 4, 12) + a[Math.floorMod(step, a.length)] + 12 * Math.floorDiv(step, a.length);
    }

    public int steps(int s) { return scale(s).length; }

    /** Есть ли такая нота в гамме. */
    public boolean fits(int s, int note) {
        int up = Math.floorMod(note - root, 12);
        for (int i : scale(s)) if (i == up) return true;
        return false;
    }

    /** На сколько ступеней следующая струна выше предыдущей: рука остаётся на месте. */
    public int perString(int s) { return scale(s).length <= 5 ? 2 : 3; }
    public boolean tonic(int note) { return Math.floorMod(note - root, 12) == 0; }

    /** Номер клавиши для аккорда или -1. */
    public int find(int pitch, int q) {
        int any = -1;
        for (int i = 7; i >= 0; i--) if (chordPitch(i) == pitch) {
            if (chordQ(i) == q) return i;
            any = i;
        }
        return any;
    }
}
