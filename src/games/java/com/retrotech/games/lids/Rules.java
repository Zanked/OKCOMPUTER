package com.retrotech.games.lids;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Правила одного стола: под крышками лежат сладости парами, открывать можно по две за ход. Мешают время и воришка,
 * который меняет крышки местами. Здесь нет графики и звука: только события.
 */
final class Rules {
    /** Номера сладостей — как в списке деталей: обычные, двойняшки (другой цвет) и особые. */
    static final int PLAIN = 14, FISH = 4, GOLD = 18, COFFEE = 19, BELL = 20;
    /** Двойняшка и её пара: кексы, пончики, кусочки торта, макаруны. */
    private static final int[][] TWINS = {{0, 14}, {1, 15}, {5, 16}, {2, 17}};
    /** Сколько видна открытая пара: разная — подольше, одинаковая — сразу уходит. */
    static final float SHOW = 1.0F, JOY = 0.34F, SAD = 0.30F;
    static final float REVEAL = 2.1F, SNEAK = 0.75F, GIGGLE = 1.7F, FLEE = 0.6F, SCARED = 0.8F;
    static final int EXTRA = 12, SHOO = 5, CLEAN = 25;

    static final class Lid {
        final int id, dish;
        int slot;
        boolean open, done;

        Lid(int id, int dish, int slot) {
            this.id = id;
            this.dish = dish;
            this.slot = slot;
        }
    }

    /**
     * Стол: размеры, секунд на игру, секунд посмотреть в начале, через сколько ходов приходит воришка (0 — не приходит) и
     * за сколько секунд меняет крышки; twins — есть двойняшки, bonus — кофе, звонок и золото, dark — погас свет.
     */
    record Table(int no, int cols, int rows, float time, float look, int every, float swap, boolean twins, boolean bonus, boolean dark) {
        static Table of(int n) {
            return switch (n) {
                case 1 -> new Table(n, 3, 2, 50, 2.6F, 0, 1, false, false, false);
                case 2 -> new Table(n, 4, 2, 55, 2.4F, 0, 1, false, false, false);
                case 3 -> new Table(n, 4, 3, 80, 2.6F, 3, 1.25F, false, false, false);
                case 4 -> new Table(n, 6, 3, 125, 2.8F, 5, 1.15F, false, true, false);
                case 5 -> new Table(n, 4, 3, 75, 2.2F, 0, 1, false, true, true);
                case 6 -> new Table(n, 6, 3, 120, 2.6F, 6, 1.05F, true, true, false);
                default -> {                              // дальше особые столы чередуются, а времени всё меньше
                    float k = (float) Math.pow(0.91, n - 7);
                    boolean dark = n % 3 == 2, thief = n % 3 == 1;
                    yield new Table(n, 6, 3, Math.max(20, 105 * k), Math.max(1.4F, 2.6F * k), thief ? 2 : dark ? 0 : 4, Math.max(0.6F, k), !thief, true, dark);
                }
            };
        }

        /** Для заставки: никто никуда не спешит. */
        static Table demo() {
            return new Table(0, 6, 3, 1e6F, 1.2F, 0, 1, false, false, false);
        }

        int pairs() {
            return cols * rows / 2;
        }

        /** Ходов на три звезды и на две. */
        int par() {
            return Math.round(pairs() * 1.75F);
        }

        int fair() {
            return Math.round(pairs() * 2.5F);
        }
    }

    interface Events {
        default void opened(Lid l) {}

        /** Крышка опустилась обратно. */
        default void closed(Lid l) {}

        default void pair(Lid a, Lid b, int coins) {}

        default void miss(Lid a, Lid b) {}

        /** Звоночек: все крышки приподнимутся. */
        default void bell() {}

        default void coffee(int seconds) {}

        default void thief(Thief t) {}

        /** Воришка взял две крышки и меняет их местами. */
        default void swapping(Lid a, Lid b) {}

        default void swapped() {}

        default void started() {}

        default void over(boolean won) {}
    }

    enum State { LOOK, RUN, WON, LOST }

    /** Воришка: далеко, крадётся, хихикает (можно прогнать), меняет крышки, убегает, испугался. */
    enum Thief { AWAY, SNEAK, GIGGLE, SWAP, FLEE, SCARED }

    final Table table;
    private final Events ev;
    private final Random rnd;
    final List<Lid> lids = new ArrayList<>();
    State state = State.LOOK;
    /** Осталось секунд; сколько ещё смотреть в начале; сколько ещё открыты все (звоночек). */
    float time, look, reveal;
    final float total;
    int moves, found, coins, streak, best;
    Lid first, second;
    /** Сколько уже видна открытая пара. */
    float hold;
    private boolean told;
    Thief thief = Thief.AWAY;
    float thiefT;
    private int since;
    Lid swapA, swapB;

    Rules(Table table, int coins, int streak, Random rnd, Events ev) {
        this.table = table;
        this.coins = coins;
        this.streak = streak;
        this.rnd = rnd;
        this.ev = ev;
        total = table.time;
        time = total;
        look = table.look;
        deal();
    }

    // ------------------------------------------------------------------ раскладка
    private void deal() {
        int n = table.pairs();
        List<Integer> dishes = new ArrayList<>();
        if (table.bonus) {
            dishes.add(COFFEE);
            if (n >= 9) dishes.add(BELL);
            if (n >= 9 || rnd.nextInt(2) == 0) dishes.add(GOLD);
        }
        if (table.twins) {
            int[] order = shuffled(TWINS.length);
            for (int i = 0; i < 2; i++) for (int d : TWINS[order[i]]) dishes.add(d);
        }
        for (int d : shuffled(PLAIN)) if (dishes.size() < n && !dishes.contains(d) && !(d == FISH && dishes.contains(GOLD))) dishes.add(d);
        int[] slots = shuffled(n * 2);
        for (int i = 0; i < n * 2; i++) lids.add(new Lid(i, dishes.get(i / 2), slots[i]));
    }

    private int[] shuffled(int n) {
        int[] a = new int[n];
        for (int i = 0; i < n; i++) a[i] = i;
        for (int i = n - 1; i > 0; i--) {
            int j = rnd.nextInt(i + 1), t = a[i];
            a[i] = a[j];
            a[j] = t;
        }
        return a;
    }

    Lid at(int slot) {
        for (Lid l : lids) if (l.slot == slot) return l;
        return null;
    }

    int left() {
        return table.pairs() - found;
    }

    // ------------------------------------------------------------------ игрок
    /** Можно ли сейчас открыть эту крышку. */
    boolean can(int slot) {
        Lid l = at(slot);
        return state == State.RUN && l != null && !l.open && !l.done && reveal <= 0 && !(thief == Thief.SWAP && (l == swapA || l == swapB));
    }

    /** Открыть крышку; false — нельзя (уже открыта, найдена или её несёт воришка). */
    boolean press(int slot) {
        if (!can(slot)) return false;
        if (second != null) settle();                     // не ждём, пока закроется прошлая пара
        if (state != State.RUN || !can(slot)) return false;
        Lid l = at(slot);
        l.open = true;
        ev.opened(l);
        if (first == null) first = l;
        else {
            second = l;
            moves++;
            hold = 0;
            told = false;
        }
        return true;
    }

    /** Прогнать воришку, пока он только хихикает. */
    boolean shoo() {
        if (state != State.RUN || thief != Thief.SNEAK && thief != Thief.GIGGLE) return false;
        coins += SHOO;
        turn(Thief.SCARED);
        return true;
    }

    // ------------------------------------------------------------------ ход времени
    void update(float dt) {
        if (state == State.LOOK) {
            look -= dt;
            if (look <= 0) {
                state = State.RUN;
                ev.started();
            }
            return;
        }
        if (state != State.RUN) return;
        if (reveal > 0) {                                 // пока звенит звоночек, часы стоят
            reveal = Math.max(0, reveal - dt);
            return;
        }
        if (second != null) {
            hold += dt;
            boolean same = first.dish == second.dish;
            if (!same && !told && hold >= SAD) {
                told = true;
                streak = 0;
                ev.miss(first, second);
            }
            if (hold >= (same ? JOY : SHOW)) settle();
            if (state != State.RUN) return;
        }
        prowl(dt);
        time -= dt;
        if (time <= 0) {
            time = 0;
            state = State.LOST;
            ev.over(false);
        }
    }

    /** Чем кончился ход: пара уходит со стола, разные крышки закрываются. */
    private void settle() {
        Lid a = first, b = second;
        first = second = null;
        since++;
        if (a.dish != b.dish) {
            if (!told) {
                streak = 0;
                ev.miss(a, b);
            }
            a.open = b.open = false;
            ev.closed(a);
            ev.closed(b);
            return;
        }
        a.done = b.done = true;
        found++;
        int got = (10 + 5 * Math.min(streak, 4)) * (a.dish == GOLD ? 3 : 1);
        streak++;
        best = Math.max(best, streak);
        coins += got;
        ev.pair(a, b, got);
        if (found >= table.pairs()) {
            state = State.WON;
            ev.over(true);
            return;
        }
        if (a.dish == COFFEE) {
            time += EXTRA;
            ev.coffee(EXTRA);
        } else if (a.dish == BELL) {
            reveal = REVEAL;
            ev.bell();
        }
    }

    // ------------------------------------------------------------------ воришка
    private void turn(Thief t) {
        thief = t;
        thiefT = 0;
        ev.thief(t);
    }

    /** Крышка закрыта и никем не занята. */
    private List<Lid> free() {
        List<Lid> o = new ArrayList<>();
        for (Lid l : lids) if (!l.open && !l.done) o.add(l);
        return o;
    }

    private void prowl(float dt) {
        thiefT += dt;
        switch (thief) {
            case AWAY -> {
                if (table.every > 0 && since >= table.every && first == null && free().size() >= 4) {
                    since = 0;
                    turn(Thief.SNEAK);
                }
            }
            case SNEAK -> {
                if (thiefT >= SNEAK) turn(Thief.GIGGLE);
            }
            case GIGGLE -> {
                if (thiefT < GIGGLE) return;
                List<Lid> f = free();
                if (f.size() < 2) {
                    turn(Thief.FLEE);
                    return;
                }
                swapA = f.remove(rnd.nextInt(f.size()));
                swapB = f.get(rnd.nextInt(f.size()));
                int s = swapA.slot;                       // места меняются сразу, картинка доедет за время обмена
                swapA.slot = swapB.slot;
                swapB.slot = s;
                turn(Thief.SWAP);
                ev.swapping(swapA, swapB);
            }
            case SWAP -> {
                if (thiefT < table.swap) return;
                swapA = swapB = null;
                turn(Thief.FLEE);
                ev.swapped();
            }
            case FLEE -> {
                if (thiefT >= FLEE) turn(Thief.AWAY);
            }
            case SCARED -> {
                if (thiefT >= SCARED) turn(Thief.AWAY);
            }
        }
    }

    // ------------------------------------------------------------------ итоги
    int stars() {
        return moves <= table.par() ? 3 : moves <= table.fair() ? 2 : 1;
    }

    int bonusTime() {
        return Math.min(60, (int) time);
    }

    int bonusClean() {
        return moves <= table.par() ? CLEAN : 0;
    }
}
