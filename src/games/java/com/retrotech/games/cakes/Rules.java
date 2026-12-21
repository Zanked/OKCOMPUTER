package com.retrotech.games.cakes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Правила смены: конвейер едет шагами, на каждой станции торту нужно выбрать деталь по заказу. Лента трогается, как
 * только обслужены все торты, — темп задаёт игрок, а торопит курьер. Здесь нет графики и звука: только события.
 */
final class Rules {
    static final int STATIONS = 3, MAX_HEARTS = 3;
    /** Сколько секунд работает машина и в какой момент (доля) торт меняется. */
    static final float WORK = 0.55F, HIT = 0.45F;
    /** Доля пути ленты, на которой готовый торт доезжает до коробки. */
    static final float BOX = 0.476F;

    static final class Cake {
        final int no;
        /** Форма, крем, украшение: что заказали и что уже сделано (−1 — ещё нет). */
        final int[] want, got = {-1, -1, -1};
        final boolean gold;
        /** −1 — ещё за кадром, 0..2 — станции, 3 — коробка. */
        int slot = -1;
        boolean boxed;
        float age;

        Cake(int no, int[] want, boolean gold) {
            this.no = no;
            this.want = want;
            this.gold = gold;
        }

        int picture() {
            return want[0] * 9 + want[1] * 3 + want[2];
        }
    }

    /**
     * Смена: сколько тортов, сколько сразу на ленте, сколько вариантов на пульте, секунд на решение, секунд на шаг ленты;
     * gold — бывают золотые заказы, memory — бирки прячутся, shuffle — кот перемешивает пульт.
     */
    record Shift(int no, int quota, int line, int options, float decide, float move, boolean gold, boolean memory, boolean shuffle) {
        static Shift of(int n) {
            return switch (n) {
                case 1 -> new Shift(n, 3, 1, 2, 6.0F, 0.75F, false, false, false);
                case 2 -> new Shift(n, 5, 2, 3, 4.5F, 0.70F, false, false, false);
                case 3 -> new Shift(n, 6, 3, 3, 4.0F, 0.68F, false, false, false);
                case 4 -> new Shift(n, 7, 3, 3, 3.4F, 0.65F, true, false, false);
                case 5 -> new Shift(n, 5, 2, 3, 3.6F, 0.65F, true, true, false);
                case 6 -> new Shift(n, 8, 3, 3, 3.1F, 0.62F, true, false, true);
                case 7 -> new Shift(n, 9, 3, 3, 2.4F, 0.58F, true, false, false);
                default -> {                              // дальше особые смены чередуются, а времени всё меньше
                    boolean memory = n % 3 == 2;
                    yield new Shift(n, memory ? 6 : 9, memory ? 2 : 3, 3, Math.max(1.1F, (memory ? 2.8F : 2.4F) * (float) Math.pow(0.93, n - 7)), 0.55F, true, memory, n % 3 == 0);
                }
            };
        }

        /** Вся смена целиком, с запасом на раздумья. */
        float time() {
            int steps = line == 1 ? quota * 3 + 1 : quota + 2;
            return (float) Math.ceil(steps * (move + WORK + decide));
        }

        /** Для заставки: бесконечная неспешная работа. */
        static Shift demo() {
            return new Shift(0, 1 << 20, 3, 3, 1000, 0.95F, true, false, false);
        }
    }

    /** Что произошло: сцена и интерфейс отвечают на это частицами, звуками и мордочками. */
    interface Events {
        default void spawned(Cake c) {}

        default void moving() {}

        default void started(int station, int choice) {}

        /** Машина приложила деталь; ok — та, что заказали. */
        default void hit(int station, Cake c, boolean ok) {}

        /** Испорченный торт съеден поваром. */
        default void spoiled(int station, Cake c) {}

        default void boxed(Cake c, int coins) {}

        default void shuffled() {}

        /** Терпение курьера кончилось (сердечко минус, если ещё есть). */
        default void late() {}

        /** Нажали не то в учебной смене: ничего не испортилось. */
        default void oops(int station) {}

        default void heart(int left) {}

        default void over(boolean won) {}
    }

    enum State { RUN, WON, LOST }

    final Shift shift;
    final Events ev;
    private final Random rnd;
    State state = State.RUN;
    int hearts, coins, delivered, mistakes, spawned;
    /** Тортов подряд без ошибки. */
    int combo, best;
    float time;
    final float total;
    final List<Cake> line = new ArrayList<>();
    boolean moving;
    /** Доля шага ленты 0..1 и сколько шагов она уже проехала (для стрелок на ленте). */
    float moveT;
    int steps;
    /** Работа станций: −1 — стоит, 0..1 — доля; что выбрано и готово ли. */
    final float[] work = {-1, -1, -1};
    final int[] choice = {-1, -1, -1}, queued = {-1, -1, -1};
    final boolean[] done = new boolean[3];
    /** Клавиша -> деталь (кот умеет их перемешивать). */
    final int[][] keys = {{0, 1, 2}, {0, 1, 2}, {0, 1, 2}};
    private int nextNo;
    private int[] last = {-1, -1, -1};
    private boolean lateNow;

    Rules(Shift shift, int hearts, int coins, int combo, int firstNo, Random rnd, Events ev) {
        this.shift = shift;
        this.hearts = hearts;
        this.coins = coins;
        this.combo = combo;
        this.best = combo;
        this.nextNo = firstNo;
        this.rnd = rnd;
        this.ev = ev;
        total = shift.time();
        time = total;
    }

    boolean soft() {
        return shift.no == 1;
    }

    Cake at(int slot) {
        for (Cake c : line) if (c.slot == slot) return c;
        return null;
    }

    /** Самый новый торт на ленте: его заказ — на большом билете. */
    Cake newest() {
        return line.isEmpty() || line.get(line.size() - 1).slot > 2 ? null : line.get(line.size() - 1);
    }

    /** Станция ждёт решения игрока. */
    boolean waiting(int s) {
        return state == State.RUN && !moving && at(s) != null && work[s] < 0 && !done[s];
    }

    int nextOrder() {
        return nextNo;
    }

    // ------------------------------------------------------------------ ход времени
    void update(float dt) {
        if (state != State.RUN) return;
        for (Cake c : line) c.age += dt;
        if (shift.no > 0) {
            time -= dt;
            if (time <= 0) {
                late();
                if (state != State.RUN) return;
            }
        }
        for (int s = 0; s < STATIONS; s++) {
            if (work[s] < 0) continue;
            float was = work[s];
            work[s] += dt / WORK;
            Cake c = at(s);
            if (was < HIT && work[s] >= HIT && c != null) {
                c.got[s] = choice[s];
                boolean ok = c.want[s] == choice[s];
                ev.hit(s, c, ok);
                if (!ok) {
                    mistakes++;
                    combo = 0;
                    loseHeart();
                }
            }
            if (work[s] >= 1) {
                work[s] = -1;
                if (c != null && c.want[s] != c.got[s]) {
                    line.remove(c);
                    ev.spoiled(s, c);
                } else done[s] = true;
                if (hearts <= 0) {
                    lose();
                    return;
                }
            }
        }
        if (moving) move(dt);
        else if (ready()) start();
    }

    /** Все станции с тортами закончили. */
    private boolean ready() {
        for (int s = 0; s < STATIONS; s++) if (at(s) != null && !done[s]) return false;
        return true;
    }

    private int onLine() {
        int n = 0;
        for (Cake c : line) if (c.slot < 3) n++;
        return n;
    }

    private void start() {
        if (delivered >= shift.quota) {
            state = State.WON;
            ev.over(true);
            return;
        }
        for (Cake c : line) c.slot++;
        int here = onLine();
        if (here < shift.line && delivered + line.size() < shift.quota) {
            Cake c = order();
            c.slot = 0;
            line.add(c);
            spawned++;
            ev.spawned(c);
        }
        Arrays.fill(done, false);
        moving = true;
        moveT = 0;
        steps++;
        ev.moving();
        if (shift.shuffle && spawned > 1 && spawned % 3 == 2 && at(0) != null) shuffle();
    }

    static float ease(float t) {
        return t <= 0 ? 0 : t >= 1 ? 1 : t * t * (3 - 2 * t);
    }

    private void move(float dt) {
        moveT += dt / shift.move;
        Cake c = at(3);
        if (c != null && !c.boxed && ease(moveT) >= BOX) {
            c.boxed = true;
            delivered++;
            int got = (10 + 5 * Math.min(combo, 4)) * (c.gold ? 2 : 1);
            combo++;
            best = Math.max(best, combo);
            coins += got;
            ev.boxed(c, got);
        }
        if (moveT < 1) return;
        moving = false;
        line.removeIf(k -> k.slot >= 3);
        for (int s = 0; s < STATIONS; s++) {
            int q = queued[s];
            queued[s] = -1;
            if (q >= 0 && at(s) != null) begin(s, q);
        }
    }

    private void late() {
        if (hearts <= 0) return;
        time = 0;
        ev.late();
        loseHeart();
        if (hearts <= 0) {
            lateNow = true;
            lose();
        } else time = (float) Math.ceil(total * 0.35F);
    }

    /** Проиграли из-за времени, а не из-за ошибок. */
    boolean byTime() {
        return lateNow;
    }

    private void loseHeart() {
        hearts = Math.max(0, hearts - 1);
        ev.heart(hearts);
    }

    private void lose() {
        if (state != State.RUN) return;
        state = State.LOST;
        ev.over(false);
    }

    // ------------------------------------------------------------------ заказы
    private Cake order() {
        int[] w = new int[3];
        for (int tries = 0; tries < 12; tries++) {
            for (int i = 0; i < 3; i++) w[i] = rnd.nextInt(shift.options);
            int same = 0;
            for (int i = 0; i < 3; i++) if (w[i] == last[i]) same++;
            if (same < 2) break;                          // соседние торты заметно разные
        }
        last = w.clone();
        return new Cake(nextNo++, w, shift.gold && rnd.nextInt(6) == 0);
    }

    private void shuffle() {
        for (int[] k : keys) {
            int[] was = k.clone();
            do {
                for (int i = 2; i > 0; i--) {
                    int j = rnd.nextInt(i + 1), t = k[i];
                    k[i] = k[j];
                    k[j] = t;
                }
            } while (Arrays.equals(k, was));
        }
        ev.shuffled();
    }

    // ------------------------------------------------------------------ игрок
    /** На какой клавише группы сейчас лежит деталь. */
    int keyOf(int station, int what) {
        for (int i = 0; i < 3; i++) if (keys[station][i] == what) return i;
        return 0;
    }

    boolean locked(int station, int key) {
        return keys[station][key] >= shift.options;
    }

    enum Pressed { NOTHING, STARTED, QUEUED, OOPS }

    /** Нажали клавишу пульта: сразу работает или, если лента ещё едет, запоминается до остановки. */
    Pressed press(int station, int key) {
        if (state != State.RUN || locked(station, key)) return Pressed.NOTHING;
        int what = keys[station][key];
        if (moving) {
            if (at(station) == null) return Pressed.NOTHING;
            queued[station] = what;
            return Pressed.QUEUED;
        }
        if (!waiting(station)) return Pressed.NOTHING;
        return begin(station, what) ? Pressed.STARTED : Pressed.OOPS;
    }

    private boolean begin(int s, int what) {
        Cake c = at(s);
        if (soft() && c.want[s] != what) {               // первая смена — учебная: ошибка ничего не портит
            ev.oops(s);
            return false;
        }
        choice[s] = what;
        work[s] = 0;
        ev.started(s, what);
        return true;
    }
}
