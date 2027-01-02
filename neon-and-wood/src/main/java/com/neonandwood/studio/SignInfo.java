package com.neonandwood.studio;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;

/** Что нужно знать о дизайне при установке: какие клетки не пустые и есть ли в нём свет. Считается один раз на дизайн. */
public record SignInfo(long filled, boolean glows) {
    private static final Cache<Design, SignInfo> CACHE = CacheBuilder.newBuilder().maximumSize(256).build();

    public static SignInfo of(Design d) {
        SignInfo i = CACHE.getIfPresent(d);
        if (i == null) CACHE.put(d, i = compute(d));
        return i;
    }

    public boolean has(Design d, int cx, int cy) {
        return (filled >> (cy * d.w() + cx) & 1) != 0;
    }

    private static SignInfo compute(Design d) {
        Canvas c = Painter.paint(d);
        long f = 0;
        boolean glow = false;
        for (int y = 0; y < c.h; y++) for (int x = 0; x < c.w; x++) {
            if (c.z(x, y) == 0) continue;
            f |= 1L << (y / Canvas.PX * d.w() + x / Canvas.PX);
            glow |= c.at(x, y).glow();
        }
        return new SignInfo(f, glow);
    }
}
