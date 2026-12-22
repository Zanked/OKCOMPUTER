package com.retrotech.client.puzzle;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Правила косынки без Minecraft. Карта — число 0..51: масть = c / 13 (червы, бубны, пики, трефы), достоинство = c % 13
 * (0 — туз). Стопки: 0 — колода, 1 — открытые из колоды, 2..5 — дома мастей, 6..12 — столбцы.
 */
final class CardTable {
    static final int STOCK = 0, WASTE = 1, HOME = 2, PILE = 6, STACKS = 13;

    /** Ход: сколько карт откуда куда; opened — перевернулась ли карта под ними. */
    record Move(int from, int to, int count, boolean opened, int points) {}

    final int[][] cards = new int[STACKS][52];
    final int[] size = new int[STACKS];
    /** Сколько карт столбца ещё лежат рубашкой вверх. */
    final int[] hidden = new int[STACKS];
    final int draw;
    final long seed;
    int score, moves, hints;
    long ms;
    private final ArrayList<Move> past = new ArrayList<>();

    CardTable(long seed, int draw) {
        this.seed = seed;
        this.draw = draw;
        int[] d = deck(seed);
        int k = 0;
        for (int i = 0; i < 7; i++) {
            for (int j = i; j < 7; j++) push(PILE + j, d[k++]);
            hidden[PILE + i] = i;
        }
        while (k < 52) push(STOCK, d[k++]);
    }

    static int[] deck(long seed) {
        int[] d = new int[52];
        for (int i = 0; i < 52; i++) d[i] = i;
        long r = seed * 0x2545F4914F6CDD1DL + 0x9E3779B97F4A7C15L;
        for (int i = 51; i > 0; i--) {
            r ^= r << 13;
            r ^= r >>> 7;
            r ^= r << 17;
            int j = (int) Math.floorMod(r >>> 20, (long) (i + 1)), t = d[i];
            d[i] = d[j];
            d[j] = t;
        }
        return d;
    }

    static int suit(int c) {
        return c / 13;
    }

    static int rank(int c) {
        return c % 13;
    }

    static boolean red(int c) {
        return c < 26;
    }

    private void push(int s, int c) {
        cards[s][size[s]++] = c;
    }

    int top(int s) {
        return size[s] == 0 ? -1 : cards[s][size[s] - 1];
    }

    /** Можно ли взять из стопки s верхние n карт. */
    boolean liftable(int s, int n) {
        if (n < 1 || n > size[s] - hidden[s] || s == STOCK) return false;
        if (s < PILE) return n == 1;
        for (int i = size[s] - n; i + 1 < size[s]; i++) {
            int a = cards[s][i], b = cards[s][i + 1];
            if (red(a) == red(b) || rank(a) != rank(b) + 1) return false;
        }
        return true;
    }

    /** Ляжет ли карта c (и n−1 карт на ней) на стопку to. */
    boolean fits(int c, int n, int to) {
        int t = top(to);
        if (to >= PILE) return t < 0 ? rank(c) == 12 : red(c) != red(t) && rank(t) == rank(c) + 1;
        return to >= HOME && n == 1 && suit(c) == to - HOME && rank(c) == size[to];
    }

    boolean can(int from, int to, int n) {
        return from != to && liftable(from, n) && fits(cards[from][size[from] - n], n, to);
    }

    private Move apply(int from, int to, int n) {
        for (int i = 0; i < n; i++) cards[to][size[to] + i] = cards[from][size[from] - n + i];
        size[to] += n;
        size[from] -= n;
        boolean open = from >= PILE && size[from] > 0 && hidden[from] == size[from];
        if (open) hidden[from]--;
        int p = to < PILE ? 10 : from == WASTE ? 5 : from < PILE ? -15 : 0;
        if (open) p += 5;
        p = Math.max(-score, p);
        score += p;
        moves++;
        return new Move(from, to, n, open, p);
    }

    /** Переложить; null — нельзя. */
    Move move(int from, int to, int n) {
        if (!can(from, to, n)) return null;
        Move m = apply(from, to, n);
        past.add(m);
        return m;
    }

    /** Открыть карты из колоды или перевернуть её заново; null — нечего. */
    Move deal() {
        if (size[STOCK] == 0 && size[WASTE] == 0) return null;
        Move m;
        if (size[STOCK] > 0) {
            int n = Math.min(draw, size[STOCK]);
            for (int i = 0; i < n; i++) push(WASTE, cards[STOCK][--size[STOCK]]);
            m = new Move(STOCK, WASTE, n, false, 0);
        } else {
            int n = size[WASTE];
            while (size[WASTE] > 0) push(STOCK, cards[WASTE][--size[WASTE]]);
            m = new Move(WASTE, STOCK, n, false, 0);
        }
        moves++;
        past.add(m);
        return m;
    }

    boolean canUndo() {
        return !past.isEmpty();
    }

    /** Отменить последний ход; возвращает его. */
    Move undo() {
        if (past.isEmpty()) return null;
        Move m = past.remove(past.size() - 1);
        if (m.from == STOCK || m.to == STOCK) for (int i = 0; i < m.count; i++) push(m.from, cards[m.to][--size[m.to]]);
        else {
            if (m.opened) hidden[m.from]++;
            for (int i = 0; i < m.count; i++) cards[m.from][size[m.from] + i] = cards[m.to][size[m.to] - m.count + i];
            size[m.from] += m.count;
            size[m.to] -= m.count;
        }
        score -= m.points;
        moves++;
        return m;
    }

    boolean won() {
        return size[HOME] + size[HOME + 1] + size[HOME + 2] + size[HOME + 3] == 52;
    }

    /** Закрытых карт не осталось и колода пуста: дальше справится и котик. */
    boolean open() {
        for (int i = PILE; i < STACKS; i++) if (hidden[i] > 0) return false;
        return size[STOCK] == 0 && size[WASTE] <= 1 && !won();
    }

    /** Карту уже можно убирать домой, не пожалев: младшие чужого цвета почти все дома. */
    private boolean safe(int c) {
        int r = rank(c);
        if (r < 2) return true;
        int a = red(c) ? 2 : 0;
        return size[HOME + a] >= r - 1 + 0 && size[HOME + a + 1] >= r - 1 + 0;
    }

    /** Лучшее место для карт, на которые нажали, или −1. */
    int target(int from, int n) {
        if (!liftable(from, n)) return -1;
        int c = cards[from][size[from] - n];
        if (n == 1 && from >= PILE | from == WASTE && fits(c, 1, HOME + suit(c))) return HOME + suit(c);
        int empty = -1;
        for (int t = PILE; t < STACKS; t++) {
            if (t == from || !fits(c, n, t)) continue;
            if (size[t] > 0) return t;
            if (empty < 0) empty = t;
        }
        if (empty >= 0 && from >= PILE && n == size[from]) return -1;       // короля с пустого места на пустое не гоняем
        return empty;
    }

    /** Полезный ход: {откуда, куда, сколько}; {STOCK, WASTE, 0} — открыть колоду; null — ходов нет. */
    int[] hint() {
        for (int s = WASTE; s < STACKS; s++) {                            // домой, если не жалко
            if (s >= HOME && s < PILE || size[s] == 0) continue;
            int c = top(s);
            if (fits(c, 1, HOME + suit(c)) && safe(c)) return new int[] {s, HOME + suit(c), 1};
        }
        int[] best = null;
        int deep = -1;
        for (int s = PILE; s < STACKS; s++) {                             // открыть закрытую карту — где их больше
            int n = size[s] - hidden[s];
            if (n == 0 || !liftable(s, n) || hidden[s] == 0 && rank(cards[s][0]) == 12) continue;
            for (int t = PILE; t < STACKS; t++) {
                if (t == s || !can(s, t, n) || hidden[s] == 0 && size[t] == 0) continue;
                int w = hidden[s] == 0 ? kingWaits() ? 1 : -1 : 1 + hidden[s];
                if (w > deep) {
                    deep = w;
                    best = new int[] {s, t, n};
                }
            }
        }
        if (best != null) return best;
        if (size[WASTE] > 0) for (int t = PILE; t < STACKS; t++) if (can(WASTE, t, 1)) return new int[] {WASTE, t, 1};
        for (int s = PILE; s < STACKS; s++) {                             // снять карту домой, если под ней что-то откроется или пойдёт в ход
            if (size[s] == 0) continue;
            int c = top(s);
            if (fits(c, 1, HOME + suit(c)) && size[s] - hidden[s] == 1) return new int[] {s, HOME + suit(c), 1};
        }
        for (int s = PILE; s < STACKS; s++) {                             // передвинуть часть ряда, чтобы освободить карту для дома
            for (int n = 1; n < size[s] - hidden[s]; n++) {
                int under = cards[s][size[s] - n - 1];
                if (!fits(under, 1, HOME + suit(under))) continue;
                for (int t = PILE; t < STACKS; t++) if (can(s, t, n)) return new int[] {s, t, n};
            }
        }
        for (int s = WASTE; s < STACKS; s++) {
            if (s >= HOME && s < PILE || size[s] == 0) continue;
            int c = top(s);
            if (fits(c, 1, HOME + suit(c))) return new int[] {s, HOME + suit(c), 1};
        }
        return deals() ? new int[] {STOCK, WASTE, 0} : null;
    }

    private boolean kingWaits() {
        if (size[WASTE] > 0 && rank(top(WASTE)) == 12) return true;
        for (int s = PILE; s < STACKS; s++) if (hidden[s] > 0 && size[s] > hidden[s] && rank(cards[s][hidden[s]]) == 12) return true;
        return false;
    }

    /** Есть ли в колоде карта, которой найдётся место: иначе листать её бесполезно. */
    boolean deals() {
        int[] all = new int[52];
        int n = 0;
        for (int i = 0; i < size[WASTE]; i++) all[n++] = cards[WASTE][i];
        for (int i = size[STOCK] - 1; i >= 0; i--) all[n++] = cards[STOCK][i];
        for (int i = 0; i < n; i++) {
            boolean shown = draw == 1 || (i + 1) % draw == 0 || i == n - 1 || i >= size[WASTE] && (i - size[WASTE] + 1) % draw == 0;
            if (!shown || i == size[WASTE] - 1) continue;
            for (int t = HOME; t < STACKS; t++) if (fits(all[i], 1, t)) return true;
        }
        return false;
    }

    /** Следующий ход автосборки или null. */
    int[] finish() {
        int best = -1, low = 99;
        for (int s = WASTE; s < STACKS; s++) {
            if (s >= HOME && s < PILE || size[s] == 0) continue;
            int c = top(s);
            if (fits(c, 1, HOME + suit(c)) && rank(c) < low) {
                low = rank(c);
                best = s;
            }
        }
        return best < 0 ? null : new int[] {best, HOME + suit(top(best)), 1};
    }

    // ------------------------------------------------------------------ запись: расклад и список ходов
    String save() {
        StringBuilder b = new StringBuilder().append(seed).append(' ').append(draw).append(' ').append(ms).append(' ').append(hints).append(' ')
                .append(score).append(' ').append(moves).append(' ');
        for (Move m : past) b.append((char) ('A' + m.from)).append((char) ('A' + m.to)).append((char) ('A' + m.count));
        return b.toString();
    }

    static CardTable load(String s) {
        try {
            String[] p = s.split(" ", -1);
            if (p.length != 7) return null;
            CardTable t = new CardTable(Long.parseLong(p[0]), Integer.parseInt(p[1]) == 3 ? 3 : 1);
            for (int i = 0; i + 2 < p[6].length(); i += 3) {
                int from = p[6].charAt(i) - 'A', to = p[6].charAt(i + 1) - 'A', n = p[6].charAt(i + 2) - 'A';
                if ((from == STOCK || to == STOCK ? t.deal() : t.move(from, to, n)) == null) return null;
            }
            t.ms = Math.max(0, Long.parseLong(p[2]));
            t.hints = Math.max(0, Integer.parseInt(p[3]));
            t.score = Math.max(0, Integer.parseInt(p[4]));
            t.moves = Math.max(0, Integer.parseInt(p[5]));
            return t;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Всё ли на месте: 52 разные карты (для проверок). */
    boolean sane() {
        long seen = 0;
        for (int s = 0; s < STACKS; s++) for (int i = 0; i < size[s]; i++) seen |= 1L << cards[s][i];
        return seen == (1L << 52) - 1 && Arrays.stream(size).sum() == 52;
    }

    List<Move> history() {
        return past;
    }
}
