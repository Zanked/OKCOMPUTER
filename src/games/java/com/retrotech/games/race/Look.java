package com.retrotech.games.race;

/** Внешность гонщика одним числом: котик, кузов, колёса, шапка, краска. */
final class Look {
    static final int COATS = 6, WHEELS = 6, HATS = 8, PAINTS = 12;

    static int of(int coat, int body, int wheels, int hat, int paint) {
        return coat & 7 | (body & 15) << 3 | (wheels & 7) << 7 | (hat & 15) << 10 | (paint & 15) << 14;
    }

    static int coat(int look) {
        return Math.min(COATS - 1, look & 7);
    }

    static int body(int look) {
        return Math.min(Kart.BODIES.length - 1, look >> 3 & 15);
    }

    static int wheels(int look) {
        return Math.min(WHEELS - 1, look >> 7 & 7);
    }

    static int hat(int look) {
        return Math.min(HATS - 1, look >> 10 & 15);
    }

    static int paint(int look) {
        return Math.min(PAINTS - 1, look >> 14 & 15);
    }

    /** Кто на чём едет: у людей — своё (у ботов в looks −1), ботам — свободные котики, краски и что-нибудь красивое. */
    static int[] cast(int[] looks, java.util.Random r) {
        int coats = 0, paints = 0;
        int[] o = looks.clone();
        for (int l : looks) if (l >= 0) {
            coats |= 1 << coat(l);
            paints |= 1 << paint(l);
        }
        for (int i = 0; i < o.length; i++) {
            if (o[i] >= 0) continue;
            int c = 0, p = r.nextInt(PAINTS);
            while (c < COATS - 1 && (coats >> c & 1) == 1) c++;
            while ((paints >> p & 1) == 1) p = (p + 1) % PAINTS;
            coats |= 1 << c;
            paints |= 1 << p;
            o[i] = of(c, r.nextInt(Kart.BODIES.length), r.nextInt(WHEELS), r.nextInt(3) == 0 ? r.nextInt(HATS) : 0, p);
        }
        return o;
    }

    /** Друзья на одинаковых картах: у первого краска своя, следующим — ближайшая свободная, чтобы не путаться на трассе. */
    static int[] apart(int[] looks) {
        int used = 0;
        int[] o = looks.clone();
        for (int i = 0; i < o.length; i++) {
            if (o[i] < 0) continue;
            int p = paint(o[i]), q = p;
            for (int n = 0; n < PAINTS && (used >> q & 1) == 1; n++) q = n;
            used |= 1 << q;
            if (q != p) o[i] = of(coat(o[i]), body(o[i]), wheels(o[i]), hat(o[i]), q);
        }
        return o;
    }

    /** Число, пришедшее от чужого компьютера, — в допустимых пределах. */
    static int safe(int look) {
        return of(coat(look), body(look), wheels(look), hat(look), paint(look));
    }

    private Look() {}
}
