package com.neonandwood.studio;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Холст вывески: 32 пикселя на блок. У пикселя есть поверхность (фактура + цвет + светится ли) и толщина
 * от стены в пикселях (0 — пусто). Рисуется один раз на дизайн, дальше живёт только готовая сетка.
 */
public final class Canvas {
    public static final int PX = 32, MAX_Z = 8;

    /** side — цвет боковин: один на букву или рамку, чтобы боковые грани сливались. iconX/iconY — откуда на холсте начинается значок (для ICONS), icon — номер значка, scale — во сколько раз увеличен. */
    public record Surface(Sprite sprite, int rgb, int side, boolean glow, int icon, int iconX, int iconY, int scale) {
        public Surface(Sprite s, int rgb, boolean glow) {
            this(s, rgb & 0xFFFFFF, rgb & 0xFFFFFF, glow, 0, 0, 0, 1);
        }

        /** Тот же материал на несколько тонов светлее или темнее; боковины у всех тонов общие. */
        public static Surface toned(Sprite s, int base, int step) {
            return new Surface(s, tone(base, step), tone(base, -1), false, 0, 0, 0, 1);
        }
    }

    public final int w, h;
    /** Горит ли вывеска: у погасшей трубки и лампочки тусклые и не светятся. */
    public final boolean lit;
    public final short[] surf;
    public final byte[] z;
    public final List<Surface> surfaces = new ArrayList<>();
    private final Map<Surface, Short> index = new HashMap<>();

    public Canvas(int blocksW, int blocksH) {
        this(blocksW, blocksH, true);
    }

    public Canvas(int blocksW, int blocksH, boolean lit) {
        this.lit = lit;
        w = blocksW * PX;
        h = blocksH * PX;
        surf = new short[w * h];
        z = new byte[w * h];
    }

    public short id(Surface s) {
        return index.computeIfAbsent(s, k -> {
            surfaces.add(k);
            return (short) (surfaces.size() - 1);
        });
    }

    public void put(int x, int y, Surface s, int depth) {
        if (x < 0 || y < 0 || x >= w || y >= h) return;
        surf[y * w + x] = id(s);
        z[y * w + x] = (byte) Math.max(1, Math.min(MAX_Z, depth));
    }

    public int z(int x, int y) {
        return x < 0 || y < 0 || x >= w || y >= h ? 0 : z[y * w + x];
    }

    public Surface at(int x, int y) {
        return z(x, y) == 0 ? null : surfaces.get(surf[y * w + x]);
    }

    /** Светящаяся точка: горит или погасла. */
    public Surface light(int rgb, int side) {
        if (lit) return new Surface(Sprite.TUBE, rgb & 0xFFFFFF, side & 0xFFFFFF, true, 0, 0, 0, 1);
        return new Surface(Sprite.TUBE, off(rgb), off(side), false, 0, 0, 0, 1);
    }

    private static int off(int rgb) {
        return mul(mix(rgb, 0xBDB3A6, 0.20), 0.91);                                // днём — цветное и молочное стекло, а не серость
    }

    /** Наибольшая толщина под маской: слой ложится сверху целиком. */
    public int under(Mask m) {
        int best = 0;
        for (int i = 0; i < z.length; i++) if (m.a[i]) best = Math.max(best, z[i]);
        return best;
    }

    // ------------------------------------------------------------------ цвет
    public static int mul(int rgb, double k) {
        return c((rgb >> 16 & 255) * k) << 16 | c((rgb >> 8 & 255) * k) << 8 | c((rgb & 255) * k);
    }

    public static int mix(int a, int b, double t) {
        return c((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t) << 16
                | c((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t) << 8 | c((a & 255) * (1 - t) + (b & 255) * t);
    }

    private static int c(double v) {
        return (int) Math.max(0, Math.min(255, Math.round(v)));
    }

    /** Семь тонов цвета: свет уходит в сливочный, тень — в тёплый тёмный. Те же переходы, что у значков. */
    public static int tone(int rgb, int step) {
        return switch (step) {
            case 2 -> mix(rgb, 0xFFF1D2, 0.40);
            case 1 -> mix(rgb, 0xFFEBC8, 0.17);
            case -1 -> mix(mul(rgb, 0.83), 0x4A2018, 0.12);
            case -2 -> mix(mul(rgb, 0.64), 0x38160F, 0.22);
            case -3 -> mix(mul(rgb, 0.45), 0x26100C, 0.34);
            default -> rgb;
        };
    }
}
