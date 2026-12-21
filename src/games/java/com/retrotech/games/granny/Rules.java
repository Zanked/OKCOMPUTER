package com.retrotech.games.granny;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Правила одного торта: под золотой крышкой спрятаны слои, игрок собирает свой торт, бабушка пробует и отвечает лапками —
 * сколько слоёв на своём месте и сколько есть, но не там. Здесь нет графики и звука: только события.
 */
final class Rules {
    static final int FLAVORS = 6, MOST = 5, SHELF = 6, HEARTS = 3, PEEK = 40;
    /** Бабушка пробует: ложка, первая лапка, шаг между лапками, пауза перед полкой. */
    static final float BITE = 0.55F, PAWS = 1.25F, PAW = 0.22F, REST = 0.75F;
    /** Ответ на слой: нет такого, есть, но не там, на своём месте. */
    static final int NONE = 0, NEAR = 1, RIGHT = 2;

    /** Уровень: сколько слоёв, из скольких вкусов, сколько попыток, бывают ли одинаковые слои. */
    record Level(int no, int layers, int flavors, int tries, boolean repeats) {
        static Level of(int n) {
            return switch (n) {
                case 1 -> new Level(n, 3, 4, 6, false);
                case 2 -> new Level(n, 3, 5, 6, false);
                case 3 -> new Level(n, 4, 5, 6, false);
                case 4 -> new Level(n, 4, 6, 6, false);
                case 5 -> new Level(n, 4, 6, 6, true);
                case 6 -> new Level(n, 5, 6, 6, false);
                case 7 -> new Level(n, 4, 6, 5, true);
                default -> n % 2 == 0 ? new Level(n, 5, 6, 6, true) : new Level(n, 5, 6, 5, false);
            };
        }

        static Level demo() {
            return new Level(0, 4, 6, 6, false);
        }
    }

    /** Попытка на полке: слои снизу вверх и ответ бабушки. */
    record Guess(int[] layers, int right, int near) {
        int paw(int i) {
            return i < right ? RIGHT : i < right + near ? NEAR : NONE;
        }
    }

    interface Events {
        default void added(int at, int flavor) {}

        default void removed(int at, int flavor) {}

        default void given() {}

        default void bite() {}

        default void paw(int i, int kind) {}

        /** Торт уехал на полку. */
        default void shelved(Guess g) {}

        default void solved(int coins) {}

        /** Попытки кончились; hearts — сколько сердечек осталось. */
        default void failed(int hearts) {}

        default void peeked(int flavor) {}
    }

    enum State { BUILD, TASTE, SOLVED, FAILED }

    final Level level;
    private final Events ev;
    final int[] secret;
    final int[] cake = new int[MOST];
    int count, hearts, coins, streak;
    final List<Guess> shelf = new ArrayList<>();
    State state = State.BUILD;
    /** Сколько секунд бабушка пробует и какой ответ готов. */
    float taste;
    Guess answer;
    boolean peeked;

    Rules(Level level, int hearts, int coins, int streak, Random rnd, Events ev) {
        this.level = level;
        this.hearts = hearts;
        this.coins = coins;
        this.streak = streak;
        this.ev = ev;
        secret = new int[level.layers];
        for (int i = 0; i < secret.length; i++) {
            boolean again;
            do {
                secret[i] = rnd.nextInt(level.flavors);
                again = false;
                if (!level.repeats) for (int k = 0; k < i; k++) again |= secret[k] == secret[i];
            } while (again);
        }
    }

    // ------------------------------------------------------------------ ответ
    static Guess compare(int[] secret, int[] cake) {
        int right = 0, near = 0;
        int[] a = new int[FLAVORS], b = new int[FLAVORS];
        for (int i = 0; i < secret.length; i++) {
            if (secret[i] == cake[i]) right++;
            else {
                a[secret[i]]++;
                b[cake[i]]++;
            }
        }
        for (int f = 0; f < FLAVORS; f++) near += Math.min(a[f], b[f]);
        return new Guess(cake.clone(), right, near);
    }

    /** Этого вкуса в торте точно нет: он был в попытке, где не угадано ничего. */
    boolean excluded(int flavor) {
        for (Guess g : shelf) if (g.right + g.near == 0) for (int f : g.layers) if (f == flavor) return true;
        return false;
    }

    boolean locked(int flavor) {
        return flavor >= level.flavors;
    }

    boolean full() {
        return count >= level.layers;
    }

    /** Номер попытки, которую сейчас собирают (с 1). */
    int attempt() {
        return Math.min(level.tries, shelf.size() + (state == State.SOLVED || state == State.FAILED ? 0 : 1));
    }

    // ------------------------------------------------------------------ игрок
    boolean add(int flavor) {
        if (state != State.BUILD || full() || flavor < 0 || locked(flavor)) return false;
        cake[count++] = flavor;
        ev.added(count - 1, flavor);
        return true;
    }

    boolean undo() {
        if (state != State.BUILD || count == 0) return false;
        count--;
        ev.removed(count, cake[count]);
        return true;
    }

    /** Собрать такой же торт, как стоит на полке. */
    boolean copy(int i) {
        if (state != State.BUILD || i < 0 || i >= shelf.size()) return false;
        while (count > 0) undo();
        for (int f : shelf.get(i).layers) add(f);
        return true;
    }

    /** Дать бабушке попробовать; false — торт ещё не собран. */
    boolean give() {
        if (state != State.BUILD || !full()) return false;
        state = State.TASTE;
        taste = 0;
        answer = compare(secret, Arrays.copyOf(cake, level.layers));
        ev.given();
        return true;
    }

    /** Подсмотреть нижний слой за монеты, один раз за торт. */
    boolean peek() {
        if (state != State.BUILD || peeked || coins < PEEK) return false;
        coins -= PEEK;
        peeked = true;
        ev.peeked(secret[0]);
        return true;
    }

    // ------------------------------------------------------------------ ход времени
    float tasteTime() {
        return PAWS + PAW * level.layers + REST;
    }

    void update(float dt) {
        if (state != State.TASTE) return;
        float was = taste;
        taste += dt;
        if (was < BITE && taste >= BITE) ev.bite();
        for (int i = 0; i < level.layers; i++) if (was < PAWS + PAW * i && taste >= PAWS + PAW * i) ev.paw(i, answer.paw(i));
        if (taste < tasteTime()) return;
        Guess g = answer;
        shelf.add(g);
        count = 0;
        state = State.BUILD;
        ev.shelved(g);
        if (g.right == level.layers) {
            state = State.SOLVED;
            int got = prize();
            streak++;
            coins += got;
            ev.solved(got);
        } else if (shelf.size() >= level.tries) {
            state = State.FAILED;
            streak = 0;
            hearts--;
            ev.failed(hearts);
        }
    }

    // ------------------------------------------------------------------ итоги
    int prizeLayers() {
        return 15 * level.layers;
    }

    int prizeTries() {
        return 10 * (level.tries - shelf.size());
    }

    int prizeStreak() {
        return 5 * Math.min(streak, 4);
    }

    private int prize() {
        return prizeLayers() + prizeTries() + prizeStreak();
    }

    int stars() {
        int used = shelf.size();
        return state != State.SOLVED ? 0 : used <= level.tries - 3 ? 3 : used < level.tries ? 2 : 1;
    }
}
