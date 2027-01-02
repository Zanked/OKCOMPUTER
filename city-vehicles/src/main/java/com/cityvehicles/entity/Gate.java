package com.cityvehicles.entity;

import net.minecraft.util.Mth;

/**
 * Появление и пропадание машины. Автобус и поезд проезжают сквозь светлую рамку поперёк дороги и срезаются по ней; если
 * ехать некуда — рамка сама проходит по стоящей машине. Такси проступает снизу вверх в круге-метке, как в навигаторе.
 * Здесь только время и место: рисует {@code GateFx}, а сервер по тем же числам знает, когда машину отпускать и убирать.
 */
public final class Gate {
    /** Рамка вырастает, гаснет; метка такси: круг, подъём, конец. Всё в тиках. */
    public static final int GROW = 9, FADE = 9, RING = 9, RISE = 23;
    /** Машина целиком видна или целиком спрятана: дальше ничего резать не нужно. */
    public static final int ALL = 0, PART = 1, NONE = 2;

    /** На повороте угол машины проходит рамку раньше середины носа. */
    private static final double SIDE = 0.7;

    /** Место рамки по пути; для такси — высота среза над дорогой, в блоках. */
    public double at;
    /** Насколько рамка выросла и насколько ещё не погасла: 0..1. */
    public float grow, light;
    /** true — видно то, что впереди рамки (появление), false — то, что позади. Для такси всегда видно то, что ниже среза. */
    public boolean ahead;
    public int shown;
    /** Время от начала появления или пропадания — для волн от метки. */
    public float time;
    public boolean out;

    private static int sweep(BusEntity b) { return b.metro() ? 38 : 28; }

    /** Через сколько тиков после появления машина может ехать. */
    public static int moves(BusEntity b) { return b.taxi() ? RING + RISE + 4 : GROW + sweep(b) + 2; }

    /** Сколько тиков длится вся анимация на месте. */
    public static int whole(BusEntity b) { return b.taxi() ? RING + RISE + FADE + 2 : GROW + sweep(b) + FADE + 1; }

    private static float soft(float v) {
        v = Mth.clamp(v, 0, 1);
        return v * v * (3 - 2 * v);
    }

    /** Что сейчас происходит с машиной; null — ничего, она просто едет или стоит. */
    public static Gate of(BusEntity any, float pt) {
        BusEntity b = any.lead();
        boolean in = b.comes() && b.inC <= whole(b) + 1, out = b.goes();
        float gi = b.gateIn(), go = b.gateOut();
        double s = b.s(pt), nose = s + b.front(), tail = s - b.back();
        Gate g = new Gate();
        g.light = 1;
        if (out || in) {                                                     // на месте
            float t = Math.max(0, (out ? b.outC : b.inC) - 1 + pt);
            g.time = t;
            g.out = out;
            if (b.taxi()) {
                float k = soft((t - RING) / RISE);
                if (out) k = 1 - k;
                g.at = k * (b.high() + 0.3);
                g.grow = soft(t / RING);
                g.light = 1 - soft((t - RING - RISE - 1) / FADE);
                g.shown = k >= 1 ? ALL : k <= 0 ? NONE : PART;
                return g;
            }
            float k = soft((t - GROW) / sweep(b));
            g.at = Mth.lerp(k, nose, tail);
            g.ahead = !out;
            g.grow = soft(t / GROW);
            g.light = 1 - soft((t - GROW - sweep(b)) / FADE);
            g.shown = k <= 0 ? out ? ALL : NONE : k >= 1 ? out ? NONE : ALL : PART;
            return g;
        }
        if (!Float.isNaN(go) && b.outNear > 0) {
            g.at = go;
            g.out = true;
            g.grow = soft((b.outNear - 1 + pt) / GROW);
            g.light = b.outDone == 0 ? 1 : 1 - soft((b.outDone - 1 + pt) / FADE);
            g.shown = nose + SIDE < go ? ALL : tail - SIDE > go ? NONE : PART;
            return g;
        }
        if (!Float.isNaN(gi) && b.inDone <= FADE + 1) {
            g.at = gi;
            g.ahead = true;
            g.grow = soft((b.inC - 1 + pt) / GROW);
            g.light = b.inDone == 0 ? 1 : 1 - soft((b.inDone - 1 + pt) / FADE);
            g.shown = nose + SIDE < gi ? NONE : tail - SIDE > gi ? ALL : PART;
            return g;
        }
        return null;
    }

    /** Какая часть машины видна: 0..1 — по ней стихают мотор и тень. */
    public float part(BusEntity any, float pt) {
        if (shown != PART) return shown == ALL ? 1 : 0;
        BusEntity b = any.lead();
        if (b.taxi()) return Mth.clamp((float) (at / b.high()), 0, 1);
        double tail = b.s(pt) - b.back(), k = (at - tail) / (b.front() + b.back());
        return (float) Mth.clamp(ahead ? 1 - k : k, 0, 1);
    }
}
