package com.npclive.talk;

import net.minecraft.util.Mth;

/** Данные приходят от игрока, поэтому всё, что читается, держится в разумных пределах. */
public final class Tags {
    public static <E extends Enum<E>> E of(Class<E> c, String s, E def) {
        for (E e : c.getEnumConstants()) if (e.name().equals(s)) return e;
        return def;
    }

    public static String cut(String s, int max) { return s.length() <= max ? s : s.substring(0, max); }
    public static float num(float f, float a, float b) { return Float.isFinite(f) ? Mth.clamp(f, a, b) : a; }
    public static double num(double f) { return Double.isFinite(f) ? Mth.clamp(f, -3e7, 3e7) : 0; }

    private Tags() {}
}
