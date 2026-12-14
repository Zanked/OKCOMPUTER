package com.retrotech.client.os;

import com.retrotech.config.OsConfig;
import net.minecraft.client.Minecraft;

/**
 * Палитра ParanoidOS: светлая и тёмная тема (или «авто» — по времени суток мира) и цвет акцента.
 * Значения пересчитываются раз в кадр в {@link #update()}; все цвета ARGB.
 */
public final class Theme {
    public static final int[] ACCENTS = {0xFF007AFF, 0xFF9F5FD6, 0xFFF0559E, 0xFFFF4F56, 0xFFF7821B, 0xFFF5B800, 0xFF4FB43F, 0xFF8C8C92};
    public static final String[] ACCENT_KEYS = {"blue", "purple", "pink", "red", "orange", "yellow", "green", "graphite"};

    public static final int RED = 0xFFFF5F57, YELLOW = 0xFFFEBC2E, GREEN = 0xFF28C840;
    public static final int OK = 0xFF34C759, BAD = 0xFFFF3B30;
    public static final int WHITE = 0xFFFFFFFF, BLACK = 0xFF000000;

    public static boolean dark;
    /** Фон окна, сгруппированный фон (настройки), карточки и группы. */
    public static int BG, BG2, CARD;
    /** Полупрозрачная боковая панель (сквозь неё видны обои) и выделение в ней. */
    public static int SIDEBAR, SIDE_SEL;
    /** Текст: основной, вторичный, третичный. */
    public static int TEXT, TEXT2, TEXT3;
    public static int SEP, CONTROL, CONTROL2, HOVER, ZEBRA, BORDER, SHADOW;
    public static int MENUBAR, MENUTEXT, POPOVER, DOCK, DOCK_EDGE, TOOLTIP, TOOLTIP_TEXT;
    public static int ACCENT, ACCENT_SOFT;

    /** Текст поверх прозрачного стекла на рабочем столе: белый (до следующего {@link #update()}). */
    public static void glassText() {
        TEXT = 0xFFFFFFFF;
        TEXT2 = 0xE6FFFFFF;
        TEXT3 = 0xB0FFFFFF;
        CARD = 0x00000000;
        SEP = 0x40FFFFFF;
        CONTROL = 0x40FFFFFF;
        CONTROL2 = 0x60FFFFFF;
        ACCENT = mix(ACCENT, 0xFFFFFFFF, 0.3F);
    }

    public static void update() {
        int mode = OsConfig.APPEARANCE.get();
        boolean d = mode == 1;
        if (mode == 2) {
            var level = Minecraft.getInstance().level;
            if (level != null) {
                long t = Math.floorMod(level.getDayTime(), 24000L);
                d = t >= 12500 && t < 23500;
            }
        }
        set(d, OsConfig.ACCENT.get());
    }

    public static void set(boolean isDark, int accent) {
        dark = isDark;
        ACCENT = ACCENTS[Math.floorMod(accent, ACCENTS.length)];
        if (!dark) {
            BG = 0xFFFBFBFD; BG2 = 0xFFF2F2F6; CARD = 0xFFFFFFFF;
            SIDEBAR = 0xE8E8E8EE; SIDE_SEL = 0x1A000000;
            TEXT = 0xFF1D1D1F; TEXT2 = 0xFF6E6E73; TEXT3 = 0xFFA1A1A6;
            SEP = 0xFFE2E2E7; CONTROL = 0xFFE4E4E9; CONTROL2 = 0xFFD1D1D6; HOVER = 0x10000000; ZEBRA = 0x08000000;
            BORDER = 0x40000000; SHADOW = 0x000000;
            MENUBAR = 0xCCF4F4F8; MENUTEXT = 0xFF1D1D1F; POPOVER = 0xF5F6F6F9;
            DOCK = 0x66FFFFFF; DOCK_EDGE = 0x99FFFFFF; TOOLTIP = 0xF0F4F4F7; TOOLTIP_TEXT = 0xFF1D1D1F;
            ACCENT_SOFT = mix(ACCENT, 0xFFFFFFFF, 0.84F);
        } else {
            BG = 0xFF232326; BG2 = 0xFF1C1C1E; CARD = 0xFF2C2C2F;
            SIDEBAR = 0xE62A2A2E; SIDE_SEL = 0x24FFFFFF;
            TEXT = 0xFFF5F5F7; TEXT2 = 0xFF98989F; TEXT3 = 0xFF66666C;
            SEP = 0xFF3A3A3D; CONTROL = 0xFF3A3A3D; CONTROL2 = 0xFF4A4A4E; HOVER = 0x12FFFFFF; ZEBRA = 0x08FFFFFF;
            BORDER = 0xCC000000; SHADOW = 0x000000;
            MENUBAR = 0xB31C1C20; MENUTEXT = 0xFFF5F5F7; POPOVER = 0xF52B2B2F;
            DOCK = 0x50303036; DOCK_EDGE = 0x40FFFFFF; TOOLTIP = 0xF03A3A3E; TOOLTIP_TEXT = 0xFFF5F5F7;
            ACCENT_SOFT = mix(ACCENT, 0xFF2C2C2F, 0.72F);
        }
    }

    /** Смешение двух ARGB-цветов (t = 0 → a, 1 → b). */
    public static int mix(int a, int b, float t) {
        int r = 0;
        for (int s = 0; s <= 24; s += 8) {
            int ca = a >>> s & 0xFF, cb = b >>> s & 0xFF;
            r |= Math.round(ca + (cb - ca) * t) << s;
        }
        return r;
    }

    public static int alpha(int color, int a) {
        return (a & 0xFF) << 24 | color & 0xFFFFFF;
    }

    static {
        set(false, 0);
    }

    private Theme() {}
}
