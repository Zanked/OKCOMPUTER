package com.retrotech.client.os;

/**
 * Плавная прокрутка списка: колесо двигает цель, а список мягко её догоняет — по времени, одинаково при любом FPS.
 * Каждый кадр зовут {@link #step}; всё остальное — просто числа, лишней работы в покое нет.
 */
public final class Smooth {
    private float pos, target;
    private long last;

    /** Сдвинуть цель на px. */
    public void by(float px) {
        target = Math.max(0, target + px);
    }

    public void to(float px) {
        target = Math.max(0, px);
    }

    /** В начало и сразу, без анимации (открыли другую страницу). */
    public void reset() {
        pos = target = 0;
    }

    public float target() {
        return target;
    }

    /** Сдвинуть цель, чтобы строка [y0, y1) попала в окно высоты view. */
    public void show(float y0, float y1, float view) {
        if (y1 > target + view) target = y1 - view;
        if (y0 < target) target = Math.max(0, y0);
    }

    /** Шаг анимации: max — на сколько список длиннее окна. Возвращает сдвиг в целых пикселях. */
    public int step(float max) {
        max = Math.max(0, max);
        target = Math.min(max, target);
        pos = Math.min(max, pos);
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - last) / 1e9F);
        last = now;
        pos += (target - pos) * (1 - (float) Math.exp(-dt * 18));
        if (Math.abs(target - pos) < 0.5F) pos = target;
        return Math.round(pos);
    }

    /** Сдвиг последнего кадра: по нему проверяют щелчки. */
    public int now() {
        return Math.round(pos);
    }
}
