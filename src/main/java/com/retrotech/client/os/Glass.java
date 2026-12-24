package com.retrotech.client.os;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.config.OsConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * «Жидкое стекло»: панели показывают сквозь себя размытые обои (заранее размытая копия, кусок под панелью —
 * одним пакетом с атласом), сверху — лёгкий оттенок, блик по верхней кромке и светлый ободок. Иконки — стеклянные
 * плитки с белым символом. Цвет стекла выбирается в «Настройках».
 */
public final class Glass {
    /** Оттенки: прозрачное, синее, фиолетовое, розовое, оранжевое, жёлтое, зелёное, графит. */
    public static final int[] TINTS = {0xFFFFFFFF, 0xFF2F8CFF, 0xFFB15CF0, 0xFFFF4F7A, 0xFFFF9F2A, 0xFFF5C518, 0xFF34C46A, 0xFF2A2A30};
    public static final String[] TINT_KEYS = {"clear", "blue", "purple", "pink", "orange", "yellow", "green", "graphite"};

    /** Включено ли (обновляется раз в кадр). */
    public static boolean ON;
    public static int TINT = TINTS[0];
    private static int tintIndex;
    private static ResourceLocation blur;
    /** Сдвиг текущего холста относительно экрана (окно рисуется в своём слое со своим началом координат). */
    public static int originX, originY;
    private static final ResourceLocation[] BLURS = new ResourceLocation[OsAtlas.WALLPAPERS.length];

    /** Раз в кадр: включено ли стекло, какой оттенок и какие обои под ним. */
    private static boolean warmed;

    public static void update(int wallpaper) {
        if (!warmed) {                 // размытые обои — заранее и в фоне: включение стекла без подвисания
            warmed = true;
            var tm = net.minecraft.client.Minecraft.getInstance().getTextureManager();
            for (int i = 0; i < BLURS.length; i++) {
                BLURS[i] = tex("blur_" + OsAtlas.WALLPAPERS[i]);
                try {
                    tm.preload(BLURS[i], net.minecraft.Util.backgroundExecutor());
                } catch (Throwable ignored) {
                    // подгрузится при первом показе
                }
            }
        }
        ON = OsConfig.GLASS.get();
        sampleScale = 1;
        sampleU = 0;
        tintIndex = Math.floorMod(OsConfig.GLASS_TINT.get(), TINTS.length);
        TINT = TINTS[tintIndex];
        int w = Math.max(0, Math.min(BLURS.length - 1, wallpaper));
        if (BLURS[w] == null) BLURS[w] = tex("blur_" + OsAtlas.WALLPAPERS[w]);
        blur = BLURS[w];
        originX = originY = 0;
    }

    /** Выборка размытых обоев: масштаб и сдвиг по u (телефон берёт середину обоев 248x320 в половинном размере). */
    private static int sampleScale = 1, sampleU;

    /**
     * Стекло телефона: свои настройки (вкл., оттенок, обои), не трогая компьютер. Возвращает прежнее состояние —
     * его отдают в {@link #restore(Object[])} после кадра телефона.
     */
    public static Object[] phone(boolean on, int tint, int wallpaper) {
        Object[] was = {ON, tintIndex, blur, sampleScale, sampleU, originX, originY};
        update(wallpaper);
        ON = on;
        tintIndex = Math.floorMod(tint, TINTS.length);
        TINT = TINTS[tintIndex];
        sampleScale = 2;
        sampleU = 116;
        return was;
    }

    /** Размытые обои с фото вместо обычных (до следующего update). */
    public static void overrideBlur(ResourceLocation r) {
        if (r != null) blur = r;
    }

    public static void restore(Object[] s) {
        ON = (Boolean) s[0];
        tintIndex = (Integer) s[1];
        TINT = TINTS[tintIndex];
        blur = (ResourceLocation) s[2];
        sampleScale = (Integer) s[3];
        sampleU = (Integer) s[4];
        originX = (Integer) s[5];
        originY = (Integer) s[6];
    }

    /** Размытые текущие обои (экран блокировки). */
    static ResourceLocation blurTexture() {
        return blur;
    }

    static boolean batched(ResourceLocation t) {
        return t == blur && t != null;
    }

    private static boolean clearTint() {
        return tintIndex == 0;
    }

    /** Размытый стол под прямоугольником со скруглением (профиль p, углы corners). */
    private static void blurUnder(GuiGraphics g, int x, int y, int w, int h, int[] p, int corners) {
        if (blur == null || w <= 0 || h <= 0) return;
        int sx = originX + x, sy = originY + y;
        int n = Math.min(p.length, h / 2);
        for (int i = 0; i < n; i++) {
            int lt = (corners & TL) != 0 ? p[i] : 0, rt = (corners & TR) != 0 ? p[i] : 0;
            int lb = (corners & BL) != 0 ? p[i] : 0, rb = (corners & BR) != 0 ? p[i] : 0;
            row(g, x + lt, y + i, w - lt - rt, 1, sx + lt, sy + i);
            row(g, x + lb, y + h - 1 - i, w - lb - rb, 1, sx + lb, sy + h - 1 - i);
        }
        row(g, x, y + n, w, h - 2 * n, sx, sy + n);
    }

    private static void row(GuiGraphics g, int x, int y, int w, int h, int u, int v) {
        if (w <= 0 || h <= 0) return;
        // за краем экрана обои не продолжаются — прижимаем выборку
        int sw = Math.min(w * sampleScale, W), sh = Math.min(h * sampleScale, H);
        int cu = Math.max(0, Math.min(W - sw, sampleU + u * sampleScale)), cv = Math.max(0, Math.min(H - sh, v * sampleScale));
        blit(g, blur, x, y, w, h, cu, cv, sw, sh, W, H);
    }

    /** Прозрачное стекло на рабочем столе (виджеты, док, плитки Launchpad): под ним белый текст. */
    public static void clear(GuiGraphics g, int x, int y, int w, int h, int r) {
        int[] p = corner(r);
        blurUnder(g, x, y, w, h, p, ALL);
        int base = clearTint() ? 0x26000000 : Theme.alpha(TINT, tintIndex == 7 ? 0x9A : 0x66);
        rect(g, x, y, w, h, r, base);
        if (clearTint()) rect(g, x, y, w, h, r, 0x1CFFFFFF);
        rim(g, x, y, w, h, r);
    }

    /** Матовое стекло (боковые панели, меню, уведомления): поверх — светлая или тёмная вуаль под обычный текст. */
    public static void frost(GuiGraphics g, int x, int y, int w, int h, int r) {
        frost(g, x, y, w, h, corner(r), ALL);
        rim(g, x, y, w, h, r);
    }

    static void frost(GuiGraphics g, int x, int y, int w, int h, int[] p, int corners) {
        blurUnder(g, x, y, w, h, p, corners);
        int veil = Theme.dark ? 0xA6202024 : 0xA8F6F6FA;
        if (!clearTint()) veil = Theme.mix(veil, TINT, tintIndex == 7 ? 0.5F : 0.18F) & 0xFFFFFF | (veil & 0xFF000000);
        float f = OsDraw.fade;
        boolean was = ON;
        ON = false;                                            // чтобы заливка не ушла снова сюда же
        try {
            OsDraw.fade = f;
            rectP(g, x, y, w, h, p, veil, corners);
            // блик по верхней кромке
            rectP(g, x, y, w, Math.min(h, 1), p, Theme.dark ? 0x30FFFFFF : 0x90FFFFFF, corners & (TL | TR));
        } finally {
            ON = was;
        }
    }

    private static void rectP(GuiGraphics g, int x, int y, int w, int h, int[] p, int color, int corners) {
        int n = Math.min(p.length, h / 2);
        for (int i = 0; i < n; i++) {
            int lt = (corners & TL) != 0 ? p[i] : 0, rt = (corners & TR) != 0 ? p[i] : 0;
            int lb = (corners & BL) != 0 ? p[i] : 0, rb = (corners & BR) != 0 ? p[i] : 0;
            fill(g, x + lt, y + i, w - lt - rt, 1, color);
            if (h - 1 - i != i) fill(g, x + lb, y + h - 1 - i, w - lb - rb, 1, color);
        }
        fill(g, x, y + n, w, h - 2 * n, color);
    }

    /** Ободок «жидкого» стекла: яркий блик сверху и слева, тусклее снизу. */
    public static void rim(GuiGraphics g, int x, int y, int w, int h, int r) {
        outline(g, x, y, w, h, r, 0x40FFFFFF);
        int[] p = corner(r);
        int cut = p.length > 0 ? p[0] : 0;
        fill(g, x + cut + 1, y, w - 2 * cut - 2, 1, 0xB0FFFFFF);
        fill(g, x + 1, y + 1 + (p.length > 1 ? p.length : 1), 1, Math.max(0, h / 2 - p.length - 1), 0x50FFFFFF);
        fill(g, x + cut + 2, y + h - 1, w - 2 * cut - 4, 1, 0x30FFFFFF);
    }

    /** Стеклянная плитка иконки (той же формы, что цветная) и белый символ поверх (glyph — маска 28x28). */
    public static void icon(GuiGraphics g, Sprite glyph, int x, int y, float scale) {
        int base = clearTint() ? 0x40FFFFFF : Theme.alpha(Theme.mix(TINT, 0xFFFFFFFF, 0.15F), tintIndex == 7 ? 0xD0 : 0xB8);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        if (scale != 1) g.pose().scale(scale, scale, 1);
        glyph(g, OsAtlas.GLASS_TILE, 0, 0, base);
        if (glyph != null) {
            if (glyph != OsAtlas.GLASS_CALENDAR) glyph(g, glyph, 0, 1, 0x40000000);      // мягкая тень под символом
            glyph(g, glyph, 0, 0, 0xFFFFFFFF);
        }
        glyph(g, OsAtlas.GLASS_RIM, 0, 0, 0xFFFFFFFF);
        g.pose().popPose();
    }

    private static final Sprite[] DISCS = {OsAtlas.GLASS_DISC_0, OsAtlas.GLASS_DISC_1, OsAtlas.GLASS_DISC_2, OsAtlas.GLASS_DISC_3,
            OsAtlas.GLASS_DISC_4, OsAtlas.GLASS_DISC_5, OsAtlas.GLASS_DISC_6, OsAtlas.GLASS_DISC_7};
    private static final java.util.List<String> DISC_IDS = java.util.List.of("cakes", "lids", "granny", "courier", "bombers", "race", "tower", "pinball");
    /** Значки аддонов: цветной → стеклянный символ. */
    private static final java.util.Map<Sprite, Sprite> EXTRA = new java.util.concurrent.ConcurrentHashMap<>();

    /** Стеклянный символ (маска 28x28) для значка аддона. */
    public static void extra(Sprite icon, Sprite glyph) {
        if (icon != null && glyph != null) EXTRA.put(icon, glyph);
    }

    /** Значок аддона «Игры» по номеру приложения или диска — символы для них уже есть в атласе. */
    public static void known(String id, Sprite icon) {
        int k = DISC_IDS.indexOf(id);
        extra(icon, k >= 0 ? DISCS[k] : id.equals("games") ? OsAtlas.GLASS_PAD : null);
    }

    /** Стеклянный символ для цветной иконки приложения (null — у этой иконки стеклянной версии нет). */
    public static Sprite glyphFor(Sprite appIcon) {
        if (appIcon == OsAtlas.APP_FOOD) return OsAtlas.GLASS_FOOD;
        if (appIcon == OsAtlas.APP_TOOLS) return OsAtlas.GLASS_TOOLS;
        if (appIcon == OsAtlas.APP_MUSIC) return OsAtlas.GLASS_MUSIC;
        if (appIcon == OsAtlas.APP_TUBE) return OsAtlas.GLASS_TUBE;
        if (appIcon == OsAtlas.APP_CHAT) return OsAtlas.GLASS_CHAT;
        if (appIcon == OsAtlas.APP_NOTES) return OsAtlas.GLASS_NOTES;
        if (appIcon == OsAtlas.APP_CALC) return OsAtlas.GLASS_CALC;
        if (appIcon == OsAtlas.APP_CALENDAR) return OsAtlas.GLASS_CALENDAR;
        if (appIcon == OsAtlas.APP_MAIL) return OsAtlas.GLASS_MAIL;
        if (appIcon == OsAtlas.APP_WEATHER) return OsAtlas.GLASS_WEATHER;
        if (appIcon == OsAtlas.APP_BANK) return OsAtlas.GLASS_BANK;
        if (appIcon == OsAtlas.APP_TAXI) return OsAtlas.GLASS_TAXI;
        if (appIcon == OsAtlas.APP_STORE) return OsAtlas.GLASS_STORE;
        if (appIcon == OsAtlas.APP_PHONE) return OsAtlas.GLASS_PHONE;
        if (appIcon == OsAtlas.APP_MSGS) return OsAtlas.GLASS_MSGS;
        if (appIcon == OsAtlas.APP_CAT) return OsAtlas.GLASS_CAT;
        if (appIcon == OsAtlas.APP_BLOCKS) return OsAtlas.GLASS_BLOCKS;
        if (appIcon == OsAtlas.APP_BIRD) return OsAtlas.GLASS_BIRD;
        if (appIcon == OsAtlas.APP_SNAKE) return OsAtlas.GLASS_SNAKE;
        if (appIcon == OsAtlas.APP_PHOTOS) return OsAtlas.GLASS_PHOTOS;
        if (appIcon == OsAtlas.APP_PAINT) return OsAtlas.GLASS_PAINT;
        if (appIcon == OsAtlas.APP_MINES) return OsAtlas.GLASS_MINES;
        if (appIcon == OsAtlas.APP_SUDOKU) return OsAtlas.GLASS_SUDOKU;
        if (appIcon == OsAtlas.APP_TILES) return OsAtlas.GLASS_TILES;
        if (appIcon == OsAtlas.APP_SWEETS) return OsAtlas.GLASS_SWEETS;
        if (appIcon == OsAtlas.APP_CARDS) return OsAtlas.GLASS_CARDS;
        if (appIcon == OsAtlas.APP_JIGSAW) return OsAtlas.GLASS_JIGSAW;
        if (appIcon == OsAtlas.APP_ENGLISH) return OsAtlas.GLASS_ENGLISH;
        if (appIcon == OsAtlas.APP_SETTINGS) return OsAtlas.GLASS_SETTINGS;
        if (appIcon == OsAtlas.APP_LAUNCHPAD) return OsAtlas.GLASS_LAUNCHPAD;
        if (appIcon == OsAtlas.APP_TRASH) return OsAtlas.GLASS_TRASH;
        if (appIcon == OsAtlas.APP_TRASH_FULL) return OsAtlas.GLASS_TRASH_FULL;
        return appIcon == null ? null : EXTRA.get(appIcon);
    }

    /** Иконка приложения: в режиме стекла — стеклянная, иначе обычная цветная. */
    public static void appIcon(GuiGraphics g, Sprite icon, int x, int y, float scale) {
        Sprite gl = ON ? glyphFor(icon) : null;
        if (gl != null) icon(g, gl, x, y, scale);
        else plainIcon(g, icon, x, y, scale);
    }

    /** Всегда цветная иконка — для белых карточек и списков: стекло на них пропадает. */
    public static void plainIcon(GuiGraphics g, Sprite icon, int x, int y, float scale) {
        if (scale == 1) {
            sprite(g, icon, x, y);
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        sprite(g, icon, 0, 0);
        g.pose().popPose();
    }

    private Glass() {}
}
