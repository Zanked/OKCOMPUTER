package com.gruppa.music;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Кто что играет: раскладывает партии по музыкантам, которые пришли. Нет нужного инструмента — берётся похожий. */
public final class Cast {
    private static final int STRINGS = 0, WOOD = 1, BRASS = 2, PLUCKED = 3, DRUMS = 4, VOICES = 5;
    /** Семья и середина диапазона каждого инструмента. */
    private static final int[][] WHO = {{PLUCKED, 55}, {PLUCKED, 40}, {DRUMS, 0}, {VOICES, 62}, {PLUCKED, 60}, {STRINGS, 74}, {STRINGS, 54}, {STRINGS, 40}, {WOOD, 78}, {WOOD, 72}, {WOOD, 67}, {WOOD, 52}, {WOOD, 61},
        {BRASS, 69}, {BRASS, 58}, {BRASS, 53}, {BRASS, 42}, {PLUCKED, 62}, {DRUMS, 0}, {DRUMS, 0}, {VOICES, 66}};

    /** Насколько неловко играть чужую партию; 99 — никак. */
    public static int cost(int part, int player) {
        if (part == player) return 0;
        if (player >= WHO.length || part >= WHO.length) return 99;
        int a = WHO[part][0], b = WHO[player][0];
        if (a == DRUMS || b == DRUMS) return a != b || part == Hit.TIMPANI || player == Hit.TIMPANI ? 99 : 1;
        if (b == VOICES && a != VOICES) return 99;                          // певец не поёт за контрабас
        return 1 + Math.abs(WHO[part][1] - WHO[player][1]) / 5 + (a == b ? 0 : a == VOICES || a == STRINGS && b == WOOD || a == WOOD && b == STRINGS ? 3 : 6);
    }

    /** Сколько партий один музыкант потянет сразу. */
    private static int hands(int kind) { return kind == Hit.KEYS || kind == Hit.HARP ? 3 : kind == Hit.DRUMS || kind == Hit.PERCUSSION ? 2 : 1; }

    /** Мужской голос: прибавляется к номеру инструмента. */
    public static final int MALE = 64;

    private static int fits(Piece.Part p, int player) {
        int k = player & MALE - 1, c = cost(p.kind(), k);
        return k == Hit.OPERA && p.male() != player >= MALE ? c + 2 : c;
    }

    /** @param players инструменты музыкантов по порядку (певец — с прибавкой MALE) @return для каждой партии — кто её играет; первый ведёт, остальные вторят */
    public static List<List<Integer>> assign(Piece p, int[] players) {
        int n = p.parts.size();
        List<List<Integer>> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(new ArrayList<>());
        int[] load = new int[players.length];
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> Float.compare(p.parts.get(b).weight(), p.parts.get(a).weight()));
        // сначала каждому своё, потом — ближайшая замена
        for (int pass = 0; pass < 2; pass++) for (int i : order) {
            if (!out.get(i).isEmpty()) continue;
            int best = -1, low = 99;
            for (int k = 0; k < players.length; k++) {
                int c = fits(p.parts.get(i), players[k]);
                if (c >= 99 || pass == 0 && c > 0 || load[k] >= hands(players[k] & MALE - 1)) continue;
                c = c * 4 + load[k];
                if (c < low) {
                    low = c;
                    best = k;
                }
            }
            if (best < 0) continue;
            out.get(i).add(best);
            load[best]++;
        }
        // кому партии не досталось — вторит той, что ближе, где народу меньше; чужую не берёт: молча ждать лучше, чем гудеть невпопад
        for (int k = 0; k < players.length; k++) if (load[k] == 0) {
            int i = nearest(p, players[k] & MALE - 1, out);
            if (i >= 0 && fits(p.parts.get(i), players[k]) <= 2) out.get(i).add(k);
        }
        return out;
    }

    /** Партия для ещё одного музыканта: самая близкая, из равных — та, которую никто не ведёт или где меньше людей. */
    public static int nearest(Piece p, int kind, List<List<Integer>> now) {
        int best = -1;
        float low = 99;
        for (int i = 0; i < p.parts.size(); i++) {
            int c = cost(p.parts.get(i).kind(), kind);
            if (c >= 99) continue;
            float q = c * 3 + (now == null ? 0 : now.get(i).size()) - 0.5F * p.parts.get(i).weight();
            if (q < low) {
                low = q;
                best = i;
            }
        }
        return best;
    }

    private Cast() {}
}
