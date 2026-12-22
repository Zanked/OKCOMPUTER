package com.retrotech.client.puzzle;

import java.util.Arrays;
import java.util.Random;

/** Поиск раскладов косынки, которые точно сходятся: играет много раз с разной «удачей». Печатает строки для {@link DealList}. */
public final class Deals {
    static final Random R = new Random(5);

    /** Одна попытка; true — сошлось. */
    static boolean attempt(CardTable t, float noise) {
        int idle = 0;
        while (!t.won()) {
            int[] best = null;
            float top = 0;
            for (int s = CardTable.WASTE; s < CardTable.STACKS; s++) {
                if (s >= CardTable.HOME && s < CardTable.PILE || t.size[s] == 0) continue;
                int c = t.top(s), h = CardTable.HOME + CardTable.suit(c), open = t.size[s] - t.hidden[s];
                if (t.can(s, h, 1)) {
                    int low = Math.min(t.size[CardTable.red(c) ? 4 : 2], t.size[CardTable.red(c) ? 5 : 3]);
                    float w = CardTable.rank(c) <= low + 1 ? 9 : 2.4F;
                    w += noise * R.nextFloat();
                    if (w > top) {
                        top = w;
                        best = new int[] {s, h, 1};
                    }
                }
                for (int n = 1; n <= open; n++) {
                    if (!t.liftable(s, n)) break;
                    int b = t.cards[s][t.size[s] - n];
                    for (int to = CardTable.PILE; to < CardTable.STACKS; to++) {
                        if (to == s || !t.fits(b, n, to)) continue;
                        float w;
                        if (s == CardTable.WASTE) w = 3;
                        else if (n == open) w = t.hidden[s] > 0 ? 5 + t.hidden[s] * 0.3F : CardTable.rank(b) == 12 ? 0 : 1.6F;
                        else {
                            int u = t.cards[s][t.size[s] - n - 1];
                            w = t.fits(u, 1, CardTable.HOME + CardTable.suit(u)) ? 2.6F : 0;
                        }
                        if (w == 0) continue;
                        w += noise * R.nextFloat();
                        if (w > top) {
                            top = w;
                            best = new int[] {s, to, n};
                        }
                    }
                }
            }
            if (best != null && (best[0] >= CardTable.PILE || R.nextFloat() > noise * 0.05F)) {
                t.move(best[0], best[1], best[2]);
                idle = 0;
            } else {
                if (t.deal() == null) return false;
                if (++idle > 60) return false;
            }
            if (t.moves > 900) return false;
        }
        return t.won();
    }

    public static void main(String[] a) {
        for (int draw : new int[] {1, 3}) {
            int want = draw == 1 ? 1500 : 1000, n = 0, last = 0;
            StringBuilder b = new StringBuilder();
            for (int seed = 1; n < want; seed++) {
                boolean ok = false;
                for (int i = 0; i < 60 && !ok; i++) {
                    CardTable t = new CardTable(seed, draw);
                    ok = attempt(t, i == 0 ? 0 : 0.5F + i * 0.06F);
                    if (!t.sane()) throw new RuntimeException("карты " + seed);
                }
                if (!ok) continue;
                n++;
                b.append((char) ('!' + Math.min(80, seed - last)));
                if (seed - last > 80) throw new RuntimeException();
                last = seed;
            }
            System.out.println("draw " + draw + ": " + n + " из " + last);
            System.out.println(b);
        }
    }
}
