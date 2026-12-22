package com.retrotech.client.puzzle;

import java.util.Arrays;
import java.util.Random;
import java.util.stream.IntStream;

/** Составляет уровни «Сладкого ряда» и подбирает ходы и счёт для звёзд, играя за каждый много раз. Печатает SweetLevels.DATA. */
public final class LevelMaker {
    static final String[] SHAPES = {
        "........................................" + "........................",
        "#......#........................................#......#",
        "##....##" + "#......#" + "................................" + "#......#" + "##....##",
        "................" + "...##..." + "...##..." + "................" + "........" + "........",
        "#......#" + "........" + "........" + "...##..." + "...##..." + "........" + "........" + "#......#",
        "...##..." + "........" + "........" + "........" + "........" + "........" + "........" + "...##...",
        "........" + ".#....#." + "........" + "........" + "........" + "........" + ".#....#." + "........",
        "##....##" + "........" + "........" + "#......#" + "#......#" + "........" + "........" + "##....##",
        "#..##..#" + "........" + "........" + "........" + "........" + "#......#" + "##....##" + "###..###",
        "........" + "........" + "..#..#.." + "........" + "........" + "..#..#.." + "........" + "........",
    };

    record Run(int moves, int score, boolean won) {}

    static Run play(SweetLevels.Level l, long seed, int cap) {
        SweetBoard b = new SweetBoard(l, seed);
        b.moves = cap;
        while (b.moves > 0 && !b.won()) {
            int[] m = b.best(true);
            if (m == null) {
                b.shuffle();
                if (b.best(false) == null) return new Run(cap, 0, false);
                continue;
            }
            b.swap(m[0], m[1]);
            settle(b);
        }
        return new Run(cap - b.moves, b.score, b.won());
    }

    static void settle(SweetBoard b) {
        for (int i = 0; i < 200; i++) {
            if (b.clear().isEmpty()) return;
            b.fall();
            for (int c = 0; c < 64; c++) if (b.solid(c) != (b.item[c] == 0)) throw new RuntimeException("дыра в поле " + c);
        }
        throw new RuntimeException("бесконечный каскад");
    }

    static String map(int n, Random r, int tries) {
        String base = n < 5 ? SHAPES[0] : SHAPES[n % 5 == 0 ? 0 : tries > 6 ? 1 + r.nextInt(9) : 1 + (n * 3 + n / 9) % 9];
        while (base.length() < 64) base += ".";
        char[] m = base.substring(0, 64).toCharArray();
        int cats = n < 2 ? 0 : n % 3 == 2 ? 2 + r.nextInt(3) : n > 14 && n % 3 == 0 ? 2 : 0, syr = n < 5 || n % 3 == 2 && n < 20 ? 0 : n % 2 == 1 ? 4 + r.nextInt(5) : n % 4 == 0 ? 10 : 0, waf = n < 9 ? 0 : n % 4 == 1 ? 4 + r.nextInt(4) : n % 5 == 0 ? 6 : 0;
        if (cats + syr + waf == 0 && n > 6 && n % 7 != 0) syr = 5;
        put(m, r, cats, n > 24 && r.nextInt(3) == 0 ? 'K' : 'k', 2, 7);
        put(m, r, waf, n > 30 && r.nextInt(2) == 0 ? 'W' : 'w', 3, 7);
        put(m, r, syr, n > 22 && r.nextInt(2) == 0 ? 'S' : 's', 2, 8);
        return new String(m);
    }

    /** Поставить n штук зеркально слева и справа. */
    static void put(char[] m, Random r, int n, char c, int y0, int y1) {
        for (int i = 0, t = 0; i < n && t < 300; t++) {
            int x = r.nextInt(4), y = y0 + r.nextInt(y1 - y0), a = y * 8 + x, b = y * 8 + 7 - x;
            if (m[a] != '.' || m[b] != '.') continue;
            m[a] = c;
            i++;
            if (i < n) {
                m[b] = c;
                i++;
            }
        }
    }

    public static void main(String[] a) {
        int levels = 60;
        String[] out = new String[levels];
        IntStream.range(0, levels).parallel().forEach(n -> {
            Random r = new Random(1000 + n * 31L);
            int kinds = n < 3 ? 4 : n < 14 || n % 6 == 0 ? 5 : 6;
            for (int tries = 0; ; tries++) {
                String m = map(n, r, tries);
                int cats = 0, syr = 0;
                for (char c : m.toCharArray()) {
                    if (c == 'k' || c == 'K') cats++;
                    if (c == 's') syr++;
                    if (c == 'S') syr += 2;
                }
                StringBuilder g = new StringBuilder();
                if (cats > 0) g.append("0").append(cats);
                if (syr > 0) g.append(g.isEmpty() ? "" : ",").append("7").append(syr);
                int more = Math.min(3 - (cats > 0 ? 1 : 0) - (syr > 0 ? 1 : 0), n < 1 ? 1 : cats + syr == 0 ? 2 : r.nextInt(3) == 0 && n > 6 ? 0 : 1), k = r.nextInt(kinds);
                for (int i = 0; i < more; i++) g.append(g.isEmpty() ? "" : ",").append(1 + (k + i * 2) % kinds).append(n < 2 ? 15 + n * 3 : 14 + r.nextInt(8) + n / 4);
                SweetLevels.Level l = SweetLevels.parse(kinds + " 70 " + m + " " + g + " 0 0");
                int G = 50;
                Run[] q = new Run[G];
                int lost = 0;
                for (int i = 0; i < G; i++) {
                    q[i] = play(l, 100 + i, 70);
                    if (!q[i].won) lost++;
                }
                if (lost > 1 && tries < 400) continue;
                int[] mv = Arrays.stream(q).mapToInt(Run::moves).sorted().toArray();
                double p = n < 5 ? 0.98 : 0.94 - 0.30 * n / levels - (n % 10 == 9 ? 0.08 : 0);
                int moves = Math.max(12, mv[(int) (p * (G - 1))] + (n < 10 ? 3 : 1));
                if ((moves > 34 || n > 5 && moves < 15) && tries < 400) continue;
                int[] sc = Arrays.stream(q).filter(x -> x.moves <= moves).mapToInt(x -> x.score + (moves - x.moves) * 420).sorted().toArray();
                int s2 = sc[sc.length * 2 / 5] / 100 * 100, s3 = sc[sc.length * 3 / 4] / 100 * 100;
                out[n] = kinds + " " + moves + " " + m + " " + g + " " + s2 + " " + s3;
                long won = Arrays.stream(q).filter(x -> x.moves <= moves).count();
                System.err.println((n + 1) + ": " + g + " ходов " + moves + ", бот проходит " + won * 100 / G + "%, попыток " + (tries + 1));
                break;
            }
        });
        for (String s : out) System.out.println("            \"" + s + "\",");
    }
}
