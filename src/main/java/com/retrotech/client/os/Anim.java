package com.retrotech.client.os;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Плавные переходы без состояния в вызывающем коде: значение по ключу каждый кадр стремится к цели
 * (экспоненциально, по реальному времени). Используется для подсветки при наведении, переключателей, дока.
 */
public final class Anim {
    private static final class Entry {
        float v;
        long t;
    }

    private static final Map<Long, Entry> VALUES = new HashMap<>();
    /** Пространство ключей текущего окна, чтобы одинаковые координаты в разных окнах не делили анимацию. */
    public static int scope;
    private static long lastSweep;

    public static long key(int a, int b, int salt) {
        return ((long) scope << 48) ^ ((long) (a & 0xFFFF) << 32) ^ ((long) (b & 0xFFFF) << 16) ^ (salt & 0xFFFF);
    }

    /** 0..1: как далеко «включено». speed — во сколько раз быстрее базовой (≈ 120 мс до 90%). */
    public static float to(long key, boolean on, float speed) {
        return value(key, on ? 1 : 0, speed);
    }

    public static float value(long key, float target, float speed) {
        long now = System.nanoTime();
        Entry e = VALUES.get(key);
        if (e == null) {
            e = new Entry();
            e.v = target;
            VALUES.put(key, e);
        } else {
            float dt = Math.max(0, Math.min(0.1F, (now - e.t) / 1e9F));
            e.v += (target - e.v) * (1 - (float) Math.exp(-dt * 18 * speed));
            if (Math.abs(target - e.v) < 0.002F) e.v = target;
        }
        e.t = now;
        if (now - lastSweep > 2_000_000_000L) sweep(now);
        return e.v;
    }

    public static float hover(int x, int y, int salt, boolean on) {
        return to(key(x, y, salt), on, 1);
    }

    private static void sweep(long now) {
        lastSweep = now;
        for (Iterator<Entry> it = VALUES.values().iterator(); it.hasNext(); ) if (now - it.next().t > 3_000_000_000L) it.remove();
    }

    public static float easeOut(float t) {
        t = Math.max(0, Math.min(1, t));
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    public static float easeInOut(float t) {
        t = Math.max(0, Math.min(1, t));
        return t < 0.5F ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
    }

    public static float easeOutBack(float t) {
        t = Math.max(0, Math.min(1, t));
        float c1 = 1.4F, c3 = c1 + 1;
        return 1 + c3 * (float) Math.pow(t - 1, 3) + c1 * (float) Math.pow(t - 1, 2);
    }

    private Anim() {}
}
