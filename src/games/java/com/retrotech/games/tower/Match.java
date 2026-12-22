package com.retrotech.games.tower;

import com.retrotech.games.tower.Tower.Cat;
import java.util.List;

/** Игра целиком: до четырёх башен рядом, сердечки, часы, порывы ветра и кто победил. О картинке и сети здесь ничего нет. */
final class Match {
    enum Mode { CLIMB, MINUTE, RACE }

    enum Phase { READY, PLAY, OVER }

    /** Кто строит башню: никого нет, человек за этим экраном, бот, игрок по сети. */
    static final byte NONE = 0, HERE = 1, BOT = 2, FAR = 3;
    static final int SEATS = 4, GOAL = 40, HEARTS = 3, TIME = 90;
    static final float READY = 2.4F, GUST = 3.5F;

    interface Events {
        default void landed(int seat, Cat c, boolean exact, int row) {}

        default void missed(int seat, Cat c, int dir) {}

        default void toppled(int seat, List<Cat> fell, int dir) {}

        default void dropped(int seat) {}

        /** Три точных подряд: порыв ветра на башню соперника. */
        default void gust(int from, int to) {}

        /** Сердечек стало меньше (−1) или больше (+1). */
        default void heart(int seat, int by) {}

        default void out(int seat) {}

        default void over() {}
    }

    static final Events SILENT = new Events() {};

    final Mode mode;
    final byte[] kinds;
    final Tower[] towers = new Tower[SEATS];
    final int[] hearts = new int[SEATS];
    private final Bot[] bots = new Bot[SEATS];
    private final Events ev;
    final boolean online;
    Phase phase = Phase.READY;
    float ready = READY, clock;
    int winner = -1;
    /** Итог: место каждого (0 — первый) и его метры. */
    final int[] rank = new int[SEATS], result = new int[SEATS];

    Match(Mode mode, byte[] kinds, int wit, long seed, Events ev) {
        this.mode = mode;
        this.kinds = kinds;
        this.ev = ev;
        boolean far = false;
        for (int i = 0; i < SEATS; i++) {
            if (kinds[i] == NONE) continue;
            int s = i;
            far |= kinds[i] == FAR;
            hearts[i] = HEARTS;
            towers[i] = new Tower(seed * 31 + i * 7919L, new Tower.Events() {
                @Override
                public void landed(Tower t, Cat c, boolean exact, int row) {
                    ev.landed(s, c, exact, row);
                    if (t.remote || !exact || row == 0) return;
                    if (row % 3 == 0) wind(s);
                    if (mode == Mode.CLIMB && row % 5 == 0 && hearts[s] < HEARTS) {
                        hearts[s]++;
                        ev.heart(s, 1);
                    }
                }

                @Override
                public void missed(Tower t, Cat c, int dir) {
                    ev.missed(s, c, dir);
                    hurt(s);
                }

                @Override
                public void toppled(Tower t, List<Cat> fell, int dir) {
                    ev.toppled(s, fell, dir);
                    hurt(s);
                }

                @Override
                public void dropped(Tower t) {
                    ev.dropped(s);
                }
            }, kinds[i] == FAR);
            if (kinds[i] == BOT) bots[i] = new Bot(wit, seed + i * 104729L);
        }
        online = far;
        clock = mode == Mode.MINUTE ? TIME : 0;
    }

    /** Сколько башен растёт. */
    int crowd() {
        int n = 0;
        for (Tower t : towers) if (t != null) n++;
        return n;
    }

    boolean drop(int seat) {
        return phase == Phase.PLAY && towers[seat] != null && towers[seat].drop();
    }

    private void hurt(int s) {
        if (mode != Mode.CLIMB || phase != Phase.PLAY || towers[s].remote) return;
        hearts[s]--;
        ev.heart(s, -1);
        if (hearts[s] <= 0) {
            towers[s].stopped = true;
            ev.out(s);
        }
    }

    /** Ветер дует на самую высокую из чужих башен. */
    private void wind(int from) {
        int to = -1;
        for (int i = 0; i < SEATS; i++) if (i != from && towers[i] != null && !towers[i].stopped && (to < 0 || towers[i].height() > towers[to].height())) to = i;
        if (to < 0) return;
        towers[to].blow(GUST);
        ev.gust(from, to);
    }

    void step(float dt) {
        switch (phase) {
            case READY -> {
                ready -= dt;
                if (ready <= 0) phase = Phase.PLAY;
            }
            case PLAY -> {
                clock = mode == Mode.MINUTE ? Math.max(0, clock - dt) : clock + dt;
                boolean busy = false;
                for (int i = 0; i < SEATS && phase == Phase.PLAY; i++) {
                    Tower t = towers[i];
                    if (t == null) continue;
                    if (bots[i] != null) bots[i].step(t, dt);
                    t.step(dt);
                    if (kinds[i] != FAR) busy |= !t.stopped || t.falling != null;
                    if (mode == Mode.RACE && !online && t.metres() >= GOAL) finish(i);
                }
                if (phase == Phase.PLAY && !online && (mode == Mode.MINUTE ? clock <= 0 : mode == Mode.CLIMB && !busy)) finish(-1);
            }
            case OVER -> {
                for (Tower t : towers) if (t != null) t.step(dt);
            }
        }
    }

    int metres(int i) {
        Tower t = towers[i];
        return t == null ? -1 : mode == Mode.CLIMB ? t.best : t.metres();
    }

    /** Кончить игру; first — кто добежал первым (−1 — решают метры). */
    void finish(int first) {
        int[] m = new int[SEATS];
        for (int i = 0; i < SEATS; i++) m[i] = metres(i);
        finish(first, m);
    }

    void finish(int first, int[] metres) {
        if (phase == Phase.OVER) return;
        phase = Phase.OVER;
        for (int i = 0; i < SEATS; i++) {
            result[i] = metres[i];
            if (towers[i] != null) towers[i].stopped = true;
        }
        for (int i = 0; i < SEATS; i++) {
            rank[i] = 0;
            for (int k = 0; k < SEATS; k++) if (k != i && towers[k] != null && (k == first || i != first && (result[k] > result[i] || result[k] == result[i] && k < i))) rank[i]++;
            if (towers[i] != null && rank[i] == 0) winner = i;
        }
        ev.over();
    }

    /** Соперник ушёл из сетевой игры: его башня больше не растёт. */
    void leave(int seat) {
        if (towers[seat] != null) towers[seat].stopped = true;
    }
}
