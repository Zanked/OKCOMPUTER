package com.gruppa.music;

import java.util.ArrayList;
import java.util.List;

/** Готовые фразы: держишь клавишу — персонаж играет соло сам, в тональности и темпе песни. */
public final class Licks {
    /** at, len — шестнадцатые; bend — на сколько полутонов дотянуть после удара; dive — уронить рычагом. */
    public record Note(double at, double len, int hit, float bend, boolean dive) {}

    public static final String[] NAMES = {"smooth", "down", "up", "tap", "pick", "octaves", "squeal", "bar"};
    /** Длина одного круга. */
    public static final int ROUND = 16;
    public static final int VOICE = 6;

    // ступени гаммы, как в песнях; каждая фраза — ровно такт
    private static final String[][] LINES = {
        {"5':3b 4':1 3':2 1':2l 7:2 1':6", "1'':4b 7':2 5':2l 4':1 3':1l 1':2 3':4", "3':2 4':2b 5':3 4':1l 3':1 1':1l 7:1 5:1l 7:2 1':2"},
        {"1'':1 7':1l 6':1l 5':1l 7':1 6':1l 5':1l 4':1l 6':1 5':1l 4':1l 3':1l 5':1 4':1l 3':1l 1':1l", "5'':1 3'':1l 1'':1l 7':1 5':1l 4':1l 3':1 1':1l 7:1l 5:1 4:1l 3:1l 1:4"},
        {"1:1 2:1l 3:1l 5:1 3:1l 5:1l 6:1 5:1l 7:1l 1':1 7:1l 1':1l 2':1 3':1l 4':1 5':1l", "5:1 7:1l 1':1 3':1l 1':1 3':1l 4':1 5':1l 4':1 5':1l 7':1 1'':1l 2'':1 3'':3b"},
        {},
        {"1':1 1':1 1':1 1':1 3':1 3':1 3':1 3':1 4':1 4':1 4':1 4':1 5':1 5':1 5':1 5':1", "1'':1 1'':1 7':1 7':1 5':1 5':1 7':1 7':1 1'':1 1'':1 2'':1 2'':1 3'':1 3'':1 2'':1 2'':1"},
        {"1':2o 1':1o 3':3o 4':2o 3':2o 1':2o 7:4o", "5':2o 4':2o 3':2o 4':4o 1':2o 3':4o"},
        {"1:1m 1:1m 5:2q 1:1m 1:1m 1:2q 1:1m 1:1m 4:2q 3:4q", "1:1m 1:1m 1:1m 1':3q 1:1m 1:1m 1:2q 5:6q"},
        {"1'':16bd"}
    };

    /** @param round который круг подряд; chord — нижняя нота и лад аккорда, который звучит сейчас */
    public static List<Note> phrase(int which, int round, Key key, int chordPitch, boolean chordMinor) {
        List<Note> out = new ArrayList<>();
        if (which == 3) {                                                  // тэппинг — по нотам звучащего аккорда
            int r = 64 + Math.floorMod(chordPitch - 4, 12), third = chordMinor ? 3 : 4;
            int[][] up = {{r + 12, r + 7, r + third}, {r + 12 + third, r + 12, r + 7}};
            for (int i = 0; i < 24; i++) out.add(new Note(i * 2 / 3.0, 2 / 3.0, Hit.of(i == 0 ? Hit.NOTE : Hit.LEGATO, up[(round + i / 12) & 1][i % 3], 0, VOICE, i % 3 == 0 ? 14 : 11, Hit.AMP), 0, false));
            return out;
        }
        String[] v = LINES[which];
        double p = 0;
        for (String w : v[Math.floorMod(round, v.length)].split(" ")) {
            String[] a = w.split(":");
            String how = a[1].replaceAll("[0-9]", "");
            int len = Integer.parseInt(a[1].replaceAll("[a-z]", "")), d = a[0].charAt(0) - '1', oct = a[0].length() - 1, m = key.degree(d, oct);
            float bend = how.contains("b") ? m - key.degree(d - 1, oct) : 0;
            int kind = how.contains("m") ? Hit.MUTE : how.contains("q") ? Hit.SQUEAL : how.contains("l") ? Hit.LEGATO : Hit.NOTE;
            boolean two = how.contains("o");
            out.add(new Note(p, len, Hit.of(kind, m - (int) bend, 0, two ? 1 : VOICE, 14, Hit.AMP), bend, how.contains("d")));
            if (two) out.add(new Note(p, len, Hit.of(kind, m + 12, 0, 3, 13, Hit.AMP), 0, false));
            p += len;
        }
        return out;
    }

    private Licks() {}
}
