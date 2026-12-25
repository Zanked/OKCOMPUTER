package com.retrotech.client.os;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.gen.OsAtlas;
import net.minecraft.client.gui.GuiGraphics;

/** Элементы интерфейса в стиле настольной ОС: кнопки, переключатели, слайдеры, группы, строки боковой панели. */
public final class Ui {
    /** Высота стандартной кнопки и строки боковой панели. */
    public static final int BTN_H = 13, SIDE_ROW = 14;

    /** Верх текста, отцентрованного по высоте h (заглавные — 7 px). */
    public static int ty(int y, int h) {
        return y + (h - 7) / 2;
    }

    // ------------------------------------------------------------------ buttons
    public static int buttonWidth(String label, Sprite icon) {
        return width(label, false) + 16 + (icon != null ? icon.w() + 4 : 0);
    }

    /** Кнопка-таблетка. primary — залита цветом fill (обычно акцент), иначе серая. Возвращает ширину. */
    public static int button(GuiGraphics g, int x, int y, String label, Sprite icon, boolean primary, int fill, boolean hover) {
        int w = buttonWidth(label, icon);
        int bg = primary ? fill : Theme.CONTROL;
        float h = Anim.hover(x, y, 1, hover);
        bg = Theme.mix(bg, primary ? 0xFF000000 : Theme.dark ? 0xFFFFFFFF : 0xFF000000, 0.1F * h);
        int fg = primary ? Theme.WHITE : Theme.TEXT;
        pill(g, x, y, w, BTN_H, bg);
        int cx = x + 8;
        if (icon != null) {
            glyph(g, icon, cx, y + (BTN_H - icon.h()) / 2, fg);
            cx += icon.w() + 4;
        }
        text(g, label, cx, ty(y, BTN_H), fg, false, 999);
        return w;
    }

    /** Квадратная кнопка-значок h x h (прозрачная, подсветка при наведении). */
    public static void iconButton(GuiGraphics g, Sprite icon, int x, int y, int size, int color, boolean hover) {
        float h = Anim.hover(x, y, 2, hover);
        if (h > 0.02F) rect(g, x, y, size, size, 2, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * h)));
        glyph(g, icon, x + (size - icon.w()) / 2, y + (size - icon.h()) / 2, color);
    }

    /** Переключатель 18x10. */
    public static void toggle(GuiGraphics g, int x, int y, boolean on) {
        float k = Anim.to(Anim.key(x, y, 3), on, 1.2F);
        pill(g, x, y, 18, 10, Theme.mix(Theme.CONTROL2, Theme.ACCENT, k));
        disc(g, x + 1 + Math.round(8 * k), y + 1, 8, Theme.WHITE);
    }

    /** Слайдер высотой 9: дорожка 3 px, ручка 9 px. */
    public static void slider(GuiGraphics g, int x, int y, int w, float f) {
        f = Math.max(0, Math.min(1, f));
        int kx = x + Math.round((w - 9) * f);
        pill(g, x, y + 3, w, 3, Theme.CONTROL2);
        pill(g, x, y + 3, kx - x + 5, 3, Theme.ACCENT);
        disc(g, kx, y, 9, Theme.dark ? 0xFF8E8E93 : 0xFFC4C4C9);
        disc(g, kx + 1, y + 1, 7, Theme.WHITE);
    }

    /** Значение слайдера по x мыши. */
    public static float sliderValue(int x, int w, int mx) {
        return Math.max(0, Math.min(1, (mx - x - 4) / (float) (w - 9)));
    }

    /** Сегментированный переключатель; возвращает индекс сегмента под мышью или -1. */
    public static int segmented(GuiGraphics g, int x, int y, int w, int h, String[] labels, int sel, int mx, int my) {
        rect(g, x, y, w, h, 2, Theme.CONTROL);
        int n = labels.length, hit = -1;
        for (int i = 0; i < n; i++) {
            int sx = x + w * i / n, sw = x + w * (i + 1) / n - sx;
            boolean over = in(sx, y, sw, h, mx, my);
            if (over) hit = i;
            float on = Anim.to(Anim.key(sx, y, 6), i == sel, 1.4F), hv = Anim.hover(sx, y, 7, over && i != sel);
            if (on > 0.02F) rect(g, sx + 1, y + 1, sw - 2, h - 2, 2, Theme.alpha(Theme.dark ? 0xFF636366 : Theme.WHITE, (int) (255 * on)));
            if (hv > 0.02F) rect(g, sx + 1, y + 1, sw - 2, h - 2, 2, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * hv)));
            if (i > 0 && i != sel && i != sel + 1) fill(g, sx, y + 3, 1, h - 6, Theme.CONTROL2);
            textCentered(g, labels[i], sx + sw / 2, ty(y, h), Theme.TEXT, i == sel, sw - 4);
        }
        return hit;
    }

    public static int segmentAt(int x, int y, int w, int h, int n, int mx, int my) {
        if (!in(x, y, w, h, mx, my)) return -1;
        return Math.min(n - 1, (mx - x) * n / w);
    }

    // ------------------------------------------------------------------ sidebar
    public static void sideHeader(GuiGraphics g, String label, int x, int y) {
        text(g, label, x, y, Theme.TEXT3, true, 200);
    }

    /** Строка боковой панели: значок цвета акцента и подпись; выбранная — серая подложка. */
    public static void sideItem(GuiGraphics g, int x, int y, int w, Sprite icon, String label, boolean selected, boolean hover) {
        float h = Anim.hover(x, y, 4, hover && !selected), s = Anim.to(Anim.key(x, y, 5), selected, 1.4F);
        if (s > 0.02F) rect(g, x, y, w, SIDE_ROW, 2, Theme.alpha(Theme.SIDE_SEL, (int) ((Theme.SIDE_SEL >>> 24) * s)));
        if (h > 0.02F) rect(g, x, y, w, SIDE_ROW, 2, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * h)));
        if (icon != null) glyph(g, icon, x + 4 + (9 - icon.w()) / 2, y + (SIDE_ROW - icon.h()) / 2, Theme.ACCENT);
        text(g, label, x + 17, ty(y, SIDE_ROW), Theme.TEXT, false, w - 20);
    }

    /** Цветной квадратный значок 12x12 со скруглением и белым глифом (как в системных настройках). */
    public static void badgeIcon(GuiGraphics g, Sprite glyph, int x, int y, int color) {
        rect(g, x, y, 12, 12, 2, color);
        fill(g, x + 2, y, 8, 1, Theme.mix(color, Theme.WHITE, 0.25F));
        glyph(g, glyph, x + (12 - glyph.w() + 1) / 2, y + (12 - glyph.h() + 1) / 2, Theme.WHITE);
    }

    // ------------------------------------------------------------------ groups and rows
    public static void group(GuiGraphics g, int x, int y, int w, int h) {
        rect(g, x, y, w, h, 3, Theme.CARD);
        outline(g, x, y, w, h, 3, Theme.dark ? 0x14FFFFFF : 0x12000000);
    }

    public static void separator(GuiGraphics g, int x, int y, int w) {
        fill(g, x, y, w, 1, Theme.SEP);
    }

    /** Счётчик-«пузырёк» (корзина, уведомления). */
    public static void counter(GuiGraphics g, int cx, int y, int n, int bg, int fg) {
        String s = n > 99 ? "99+" : String.valueOf(n);
        int w = Math.max(9, width(s, false) + 4);
        pill(g, cx - w / 2, y, w, 9, bg);
        textCentered(g, s, cx, y + 1, fg, false, 40);
    }

    /**
     * Плавная смена страницы: поверх нового содержимого гаснет заливка цветом фона (160 мс).
     * since — System.nanoTime() момента смены.
     */
    public static void fadeIn(GuiGraphics g, int x, int y, int w, int h, long since, int bg) {
        float t = (System.nanoTime() - since) / 1e9F / 0.16F;
        if (t >= 1 || since == 0) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        fill(g, x, y, w, h, Theme.alpha(bg, (int) (255 * (1 - Anim.easeOut(t)))));
        g.pose().popPose();
    }

    /** Подсказка над точкой (cx, bottom). */
    public static void tooltip(GuiGraphics g, String s, int cx, int bottom) {
        int w = width(s, false) + 10, x = Math.max(2, Math.min(W - w - 2, cx - w / 2));
        rect(g, x, bottom - 13, w, 13, 2, Theme.TOOLTIP);
        outline(g, x, bottom - 13, w, 13, 2, Theme.dark ? 0x30FFFFFF : 0x1A000000);
        text(g, s, x + 5, bottom - 10, Theme.TOOLTIP_TEXT);
    }

    /** Значок валюты 9x9 и число справа. Возвращает ширину. */
    public static int price(GuiGraphics g, int amount, int currency, int x, int y, int color, boolean bold) {
        if (currency == com.retrotech.shop.Catalog.DOLLARS) return text(g, com.retrotech.money.Dollars.text(amount), x, y + 1, color, bold, 90);
        sprite(g, currency(currency), x, y);
        String n = amount > 999 ? "999+" : String.valueOf(amount);
        return 11 + text(g, n, x + 11, y + 1, color, bold, 60);
    }

    public static int priceWidth(int amount, boolean bold) {
        if (com.retrotech.money.Dollars.on()) return width(com.retrotech.money.Dollars.text(amount), bold);
        return 11 + width(amount > 999 ? "999+" : String.valueOf(amount), bold);
    }

    /** Крупная сумма: если не влезает, шрифт становится на ступень меньше. Возвращает ширину. */
    public static int sum(GuiGraphics g, String s, int x, int y, int color, int scale, boolean bold, int maxPx) {
        int k = scale;
        while (k > 1 && width(s, bold) * k + 1 > maxPx) k--;
        return textBig(g, s, x, y + (scale - k) * 4, color, k, bold, maxPx);
    }

    /** Столбики по дням: последний — сегодня. Пустые дни — бледная черта. */
    public static void days(GuiGraphics g, int x, int y, int w, int h, long[] v, int color) {
        long top = 1;
        for (long n : v) top = Math.max(top, n);
        int bw = Math.max(2, (w - 2 * (v.length - 1)) / v.length);
        for (int i = 0; i < v.length; i++) {
            int bh = v[i] <= 0 ? 2 : Math.max(3, (int) (h * v[i] / top));
            rect(g, x + i * (bw + 2), y + h - bh, bw, bh, 1, v[i] <= 0 ? Theme.CONTROL : i == v.length - 1 ? color : Theme.alpha(color, 0x80));
        }
    }

    /** Знак денег: изумруд или, с модом на деньги, зелёный значок доллара. Место 9x9. */
    public static void coin(GuiGraphics g, int x, int y) {
        if (!com.retrotech.money.Dollars.on()) {
            sprite(g, currency(2), x, y);
            return;
        }
        rect(g, x - 1, y - 1, 11, 11, 3, 0xFF10B26C);
        textCentered(g, "$", x + 5, y + 1, 0xFFFFFFFF, true, 11);
    }

    public static Sprite currency(int k) {
        return switch (k) {
            case 0 -> OsAtlas.CUR_IRON;
            case 1 -> OsAtlas.CUR_GOLD;
            case 2 -> OsAtlas.CUR_EMERALD;
            default -> OsAtlas.CUR_DIAMOND;
        };
    }

    private Ui() {}
}
