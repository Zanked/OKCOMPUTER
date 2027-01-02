package com.soundgarden.music;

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
    public static List<List<Integer>> assign(Piece p, int[] players) { return assign(p, players, new boolean[p.parts.size()], new int[players.length]); }

    private static List<List<Integer>> assign(Piece p, int[] players, boolean[] done, int[] load) {
        int n = p.parts.size();
        List<List<Integer>> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(new ArrayList<>());
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> Float.compare(p.parts.get(b).weight(), p.parts.get(a).weight()));
        // сначала каждому своё, потом — ближайшая замена
        for (int pass = 0; pass < 2; pass++) for (int i : order) {
            if (done[i] || !out.get(i).isEmpty()) continue;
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

    /** Кусок партии для музыканта: с какого по какой миг; rank 0 — ведёт, дальше — вторит. */
    public record Job(int part, int from, int to, int rank, int lo, int hi) {
        public boolean has(Piece.Note n) { return n.ms() >= from && n.ms() < to && n.pitch() >= lo && n.pitch() <= hi; }
    }

    /** Пауза длиннее — началась новая фраза; шаг, с которым смотрим, свободен ли музыкант, мс. */
    private static final int BREATH = 900, SLOT = 250;

    /**
     * Кто что играет по ходу музыки. Сначала у каждого своя партия; строчки, которым человека не хватило, по фразам подхватывают те,
     * у кого сейчас пауза: маленький оркестр не молчит там, где играл бы большой.
     */
    public static List<List<Job>> plan(Piece p, int[] players) {
        List<List<Job>> out = new ArrayList<>();
        boolean[] done = new boolean[p.parts.size()];
        int[] load = new int[players.length];
        boolean[][] busy = new boolean[players.length][p.lengthMs / SLOT + 2];
        for (int i = 0; i < players.length; i++) out.add(new ArrayList<>());
        // главная строчка, для которой нет своего инструмента (рояль без рояля): верх и низ делят двое
        for (int i = 0; i < done.length; i++) {
            Piece.Part q = p.parts.get(i);
            if (q.weight() < 0.9F || Arrays.stream(players).anyMatch(k -> cost(q.kind(), k & MALE - 1) == 0)) continue;
            boolean two = q.kind() == Hit.KEYS || q.kind() == Hit.HARP;
            int top = closest(q, players, load, two ? 74 : WHO[q.kind()][1]);
            if (top < 0) continue;
            load[top]++;
            int low = two ? closest(q, players, load, 46) : -1;
            done[i] = true;
            Job a = new Job(i, 0, Integer.MAX_VALUE, 0, low < 0 ? 0 : 60, 127);
            out.get(top).add(a);
            mark(q, a, busy[top]);
            if (low < 0) continue;
            load[low]++;
            Job b = new Job(i, 0, Integer.MAX_VALUE, 0, 0, 59);
            out.get(low).add(b);
            mark(q, b, busy[low]);
        }
        List<List<Integer>> base = assign(p, players, done, load);
        for (int i = 0; i < base.size(); i++) for (int r = 0; r < base.get(i).size(); r++) {
            int k = base.get(i).get(r);
            Job j = new Job(i, 0, Integer.MAX_VALUE, r, 0, 127);
            out.get(k).add(j);
            mark(p.parts.get(i), j, busy[k]);
        }
        Integer[] order = new Integer[base.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> Float.compare(p.parts.get(b).weight(), p.parts.get(a).weight()));
        for (int i : order) {
            if (done[i] || !base.get(i).isEmpty()) continue;
            for (Job j : phrases(p, i, 0)) {
                int best = -1, low = 99;
                for (int k = 0; k < players.length; k++) {
                    int c = fits(p.parts.get(i), players[k]);
                    if (c >= low || !idle(busy[k], j)) continue;
                    low = c;
                    best = k;
                }
                if (best < 0) continue;
                out.get(best).add(j);
                mark(p.parts.get(i), j, busy[best]);
            }
        }
        // в маленьком составе никто не сидит без дела: в своих паузах вторит главной строчке
        if (players.length <= 6) for (int k = 0; k < players.length; k++) for (int i : order) {
            if (p.parts.get(i).weight() < 0.5F || fits(p.parts.get(i), players[k]) > 5) continue;
            for (Job j : phrases(p, i, 1)) if (idle(busy[k], j)) {
                out.get(k).add(j);
                mark(p.parts.get(i), j, busy[k]);
            }
        }
        return out;
    }

    /** Партия по фразам: между ними — пауза длиннее вдоха. */
    private static List<Job> phrases(Piece p, int part, int rank) {
        List<Piece.Note> l = p.parts.get(part).notes();
        List<Job> out = new ArrayList<>();
        for (int a = 0, b; a < l.size(); a = b + 1) {
            b = a;
            int end = l.get(a).ms() + l.get(a).len();
            while (b + 1 < l.size() && l.get(b + 1).ms() - end < BREATH && l.get(b + 1).ms() - l.get(a).ms() < 12000) end = Math.max(end, l.get(++b).ms() + l.get(b).len());
            out.add(new Job(part, l.get(a).ms(), b + 1 < l.size() ? Math.min(Math.max(end, l.get(b).ms() + 1), l.get(b + 1).ms()) : end + 1, rank, 0, 127));
        }
        return out;
    }

    private static boolean idle(boolean[] busy, Job j) {
        int n = 0, all = 0;
        for (int s = j.from / SLOT; s <= j.to / SLOT && s < busy.length; s++, all++) if (busy[s]) n++;
        return n * 8 <= all;
    }

    private static void mark(Piece.Part p, Job j, boolean[] busy) {
        for (Piece.Note n : p.notes()) if (j.has(n)) for (int s = n.ms() / SLOT; s <= (n.ms() + n.len()) / SLOT && s < busy.length; s++) busy[s] = true;
    }

    /** Свободный музыкант, чей инструмент звучит ближе всего к этой высоте. */
    private static int closest(Piece.Part q, int[] players, int[] load, int pitch) {
        int best = -1, low = 999;
        for (int k = 0; k < players.length; k++) {
            int kind = players[k] & MALE - 1;
            if (load[k] > 0 || cost(q.kind(), kind) >= 99) continue;
            int c = Math.abs(WHO[kind][1] - pitch);
            if (c < low) {
                low = c;
                best = k;
            }
        }
        return best;
    }

    private Cast() {}
}
