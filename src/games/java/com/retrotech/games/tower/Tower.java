package com.retrotech.games.tower;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Одна башня: хватайка качается, котик падает, ложится ровно или криво, башня шатается. Если то, что наверху, перевешивает
 * через край нижнего котика, — верх сползает. О картинке здесь ничего нет.
 */
final class Tower {
    static final int PLAIN = 0, KID = 1, LONG = 2, FAT = 3, KINDS = 4, COATS = 9, GOLD = 8;
    static final float[] LEN = {2.5F, 1.75F, 3.4F, 2.75F}, HIGH = {1.0F, 0.82F, 0.92F, 1.40F}, MASS = {1, 0.6F, 1.25F, 2.1F};
    /** Верх подушки; котики чуть вдавливаются друг в друга; метров в единице. */
    static final float FLOOR = 0.06F, PACK = 0.93F, METRES = 2.2F, EXACT = 0.17F;
    private static final float G = 26, STEP = 1 / 120F, HOOK = 2.35F, PILLOW = 1.45F;
    /** Ниже стольких котиков башня уже слежалась и не шатается. */
    static final int LOOSE = 8;

    static final class Cat {
        final int kind, coat, side;
        float x, y, roll, age;
        /** Лёг точно. */
        boolean exact;

        Cat(int kind, int coat, int side) {
            this.kind = kind;
            this.coat = coat;
            this.side = side;
        }

        float half() {
            return LEN[kind] / 2 * 0.92F;
        }
    }

    interface Events {
        /** Лёг: точно ли, какой по счёту точный подряд. */
        default void landed(Tower t, Cat c, boolean exact, int row) {}

        /** Промахнулся мимо башни. */
        default void missed(Tower t, Cat c, int dir) {}

        /** Верх башни сполз; список — кто полетел. */
        default void toppled(Tower t, List<Cat> fell, int dir) {}

        default void dropped(Tower t) {}
    }

    final List<Cat> cats = new ArrayList<>();
    private final Random rnd;
    private final Events ev;
    /** Чужая башня по сети: сама ничего не решает, только показывает. */
    final boolean remote;
    /** Кто в хватайке и кто следующие. */
    Cat held;
    final Cat[] next = new Cat[3];
    float hookX, hookV, phase, wait, gust;
    /** Падающий котик. */
    Cat falling;
    float fallV;
    /** Раскачка: наклон верха и его скорость; перевес −1..1 (за единицей — сползёт) и сколько секунд он уже за краем. */
    float tilt, spin, balance, over;
    int row, best, lost, placed, score, bestRow;
    boolean stopped;
    private float left;
    private int zone;

    Tower(long seed, Events ev, boolean remote) {
        rnd = new Random(seed);
        this.ev = ev;
        this.remote = remote;
        for (int i = 0; i < next.length; i++) next[i] = make(i);
        take();
        phase = rnd.nextFloat() * 6;
        aim(0);
    }

    // ------------------------------------------------------------------ кто следующий
    private int made;

    private Cat make(int n) {
        made++;
        int r = rnd.nextInt(100), k = made < 4 ? PLAIN : r < 48 ? PLAIN : r < 66 ? KID : r < 86 ? LONG : FAT;
        boolean gold = made > 6 && rnd.nextInt(100) < 5;
        return new Cat(k, gold ? GOLD : rnd.nextInt(8), rnd.nextBoolean() ? 1 : -1);
    }

    private void take() {
        Cat c = next[0];
        next[0] = next[1];
        next[1] = next[2];
        next[2] = make(0);
        // голова — не над головой нижнего: так башня красивее
        Cat t = top();
        held = new Cat(c.kind, c.coat, t == null ? c.side : -t.side);
    }

    Cat top() {
        return cats.isEmpty() ? null : cats.get(cats.size() - 1);
    }

    float height() {
        Cat t = top();
        return t == null ? FLOOR : t.y + HIGH[t.kind] * PACK;
    }

    int metres() {
        return Math.round((height() - FLOOR) * METRES);
    }

    /** Насколько качка сдвигает вбок точку на высоте y: шатаются только верхние котики. */
    float bend(float y) {
        float d = y - root();
        return d <= 0 ? 0 : tilt * d * (0.45F + 0.055F * d);
    }

    /** Откуда начинается шатание. */
    float root() {
        int i = cats.size() - LOOSE;
        return i <= 0 ? FLOOR : cats.get(i).y;
    }

    float hookY() {
        return height() + HOOK;
    }

    // ------------------------------------------------------------------ хватайка
    /** Размах и частота качания: чем выше, тем бойчее. */
    float reach() {
        return Math.min(3.3F, 2.1F + cats.size() * 0.035F);
    }

    float pace() {
        return Math.min(2.75F, 1.35F + cats.size() * 0.035F) * (gust > 0 ? 1.55F : 1);
    }

    /** Где будет крюк через dt секунд (боту и отрисовке). */
    float hookAt(float dt) {
        float p = phase + pace() * dt, c = center();
        return c + reach() * ((float) Math.sin(p) + (cats.size() > 14 ? 0.22F * (float) Math.sin(p * 2.7F) : 0)) / (cats.size() > 14 ? 1.12F : 1);
    }

    /** Середина качания: башня растёт вбок — и хватайка за ней. */
    float center() {
        int n = Math.min(4, cats.size());
        if (n == 0) return 0;
        float s = 0;
        for (int i = cats.size() - n; i < cats.size(); i++) s += cats.get(i).x;
        return s / n;
    }

    private void aim(float dt) {
        float was = hookX;
        hookX = hookAt(0);
        hookV = dt > 0 ? (hookX - was) / dt : 0;
    }

    /** Отпустить котика; false — в лапах никого или рано. */
    boolean drop() {
        if (held == null || stopped || wait > 0 || remote) return false;
        falling = held;
        falling.x = hookX;
        falling.y = hookY() - HIGH[held.kind] * 0.5F;
        fallV = 0;
        held = null;
        ev.dropped(this);
        return true;
    }

    // ------------------------------------------------------------------ ход времени
    void step(float dt) {
        left += Math.min(dt, 0.25F);
        while (left >= STEP) {
            left -= STEP;
            tick();
        }
    }

    private void tick() {
        for (int i = Math.max(0, cats.size() - 12); i < cats.size(); i++) cats.get(i).age += STEP;
        phase += pace() * STEP;
        gust = Math.max(0, gust - STEP);
        aim(STEP);
        float k = 26 / (1 + cats.size() * 0.03F);
        spin += (-tilt * k - spin * 1.9F + balance * 0.22F) * STEP;
        if (gust > 0) spin += 0.55F * (float) Math.sin(phase * 1.7F) * STEP;
        spin = Math.max(-0.7F, Math.min(0.7F, spin));
        tilt += spin * STEP;
        tilt = Math.max(-0.12F, Math.min(0.12F, tilt));
        if (falling != null) {
            fallV += G * STEP;
            falling.y -= fallV * STEP;
            if (falling.y <= height()) land();
        } else if (held == null && !stopped) {
            wait -= STEP;
            if (wait <= 0) {
                wait = 0;
                take();
            }
        }
        weigh();
        if (remote || stopped) return;
        over = Math.abs(balance) > 1 ? over + STEP : Math.max(0, over - STEP * 2);
        if (over > 0.45F) topple();
    }

    private void land() {
        Cat c = falling, t = top();
        falling = null;
        wait = 0.32F;
        float base = height(), tx = (t == null ? 0 : t.x) + bend(base), dx = c.x - tx, edge = t == null ? PILLOW : t.half();
        c.y = base;
        if (Math.abs(dx) >= edge + 0.02F) {
            row = 0;
            lost++;
            spin += Math.signum(dx) * 0.05F;
            ev.missed(this, c, dx > 0 ? 1 : -1);
            return;
        }
        boolean exact = t != null && Math.abs(dx) < EXACT;
        put(c, dx, exact);
    }

    private void put(Cat c, float dx, boolean exact) {
        Cat t = top();
        c.x = (t == null ? 0 : t.x) + (exact ? 0 : dx);
        c.exact = exact;
        c.roll = exact ? 0 : -dx * 0.035F;
        c.age = 0;
        cats.add(c);
        placed++;
        row = exact ? row + 1 : 0;
        bestRow = Math.max(bestRow, row);
        spin += exact ? 0 : dx * 0.13F * MASS[c.kind];
        if (exact) {
            spin *= 0.4F;
            tilt *= 0.6F;
        }
        if (c.coat == GOLD || exact && row % 3 == 0) straighten(c.coat == GOLD ? 0.55F : 0.75F);
        int m = metres();
        best = Math.max(best, m);
        score += 10 + (c.kind == FAT ? 5 : c.kind == KID ? 3 : 0) + (exact ? 10 * Math.min(5, row) : 0) + (c.coat == GOLD ? 50 : 0);
        weigh();
        ev.landed(this, c, exact, row);
    }

    /** Подровнять верх башни: котики подвигаются друг к другу. */
    private void straighten(float k) {
        int from = Math.max(1, cats.size() - LOOSE);
        for (int i = from; i < cats.size(); i++) {
            Cat a = cats.get(i - 1), b = cats.get(i);
            float d = (b.x - a.x) * k;
            for (int j = i; j < cats.size(); j++) cats.get(j).x -= (b.x - a.x) - d;
            b.roll *= k;
        }
    }

    private int weak = -1;

    /** Перевес: насколько центр тяжести верхних близок к краю того, на ком они лежат. */
    private void weigh() {
        int n = cats.size();
        float m = 0, mx = 0, worst = 0;
        weak = -1;
        for (int i = n - 1; i >= Math.max(0, n - LOOSE); i--) {
            if (m > 0) {
                Cat s = cats.get(i);
                float y = s.y + HIGH[s.kind], q = (mx / m - s.x - bend(y)) / s.half();
                if (Math.abs(q) > Math.abs(worst)) {
                    worst = q;
                    weak = i;
                }
            }
            Cat c = cats.get(i);
            float w = MASS[c.kind];
            m += w;
            mx += w * (c.x + bend(c.y + HIGH[c.kind] / 2));
        }
        if (n <= LOOSE && m > 0) {
            float q = mx / m / PILLOW;
            if (Math.abs(q) > Math.abs(worst)) {
                worst = q;
                weak = -1;
            }
        }
        balance = worst;
    }

    private void topple() {
        int dir = balance > 0 ? 1 : -1;
        cut(weak + 1, dir);
    }

    /** Всё от котика номер from и выше падает. */
    private void cut(int from, int dir) {
        List<Cat> fell = new ArrayList<>(cats.subList(from, cats.size()));
        cats.subList(from, cats.size()).clear();
        over = 0;
        row = 0;
        lost += fell.size();
        spin = -dir * 0.12F;
        tilt *= 0.3F;
        weigh();
        if (falling != null) falling.y = Math.max(falling.y, height());
        ev.toppled(this, fell, dir);
    }

    // ------------------------------------------------------------------ чужая башня: повторяет то, что прислали
    void copyPlace(int kind, int coat, int side, float x, boolean exact) {
        Cat c = new Cat(kind, coat, side), t = top();
        c.y = height();
        put(c, x - (t == null ? 0 : t.x), exact);
        c.x = x;
        held = null;
        wait = 0.3F;
    }

    void copyCut(int size, int dir) {
        if (size < cats.size()) cut(Math.max(0, size), dir);
    }

    void copyMiss(int kind, int coat, int dir) {
        Cat c = new Cat(kind, coat, 1);
        Cat t = top();
        c.x = (t == null ? 0 : t.x) + dir * 1.6F;
        c.y = height();
        lost++;
        row = 0;
        held = null;
        wait = 0.3F;
        ev.missed(this, c, dir);
    }

    /** Порыв ветра от соперника. */
    void blow(float seconds) {
        gust = Math.max(gust, seconds);
        spin += 0.10F * (Math.sin(phase) > 0 ? 1 : -1);
    }

    /** Для проверок: всё ли в порядке с числами. */
    boolean sane() {
        for (Cat c : cats) if (!(Math.abs(c.x) < 400) || !(c.y > -1)) return false;
        return Float.isFinite(tilt) && Float.isFinite(spin) && Float.isFinite(balance);
    }
}
