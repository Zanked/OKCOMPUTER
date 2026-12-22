package com.retrotech.client.puzzle;

import static com.retrotech.client.os.OsDraw.*;
import static com.retrotech.client.os.gen.PuzzleAtlas.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Рисование «Сапёра» и «Судоку». Прямоугольники здесь — растянутый белый пиксель из листа игры: вместе с картинками
 * всё поле уходит на видеокарту одним вызовом. Цифры — свои картинки, поэтому от шрифта игры не зависят.
 */
public final class Pz {
    static final int WHITE = 0xFFFFFFFF;

    static void box(GuiGraphics g, float x, float y, float w, float h, int color) {
        stretch(g, PX, x, y, w, h, color);
    }

    /** Скруглённый прямоугольник из того же пакета. */
    static void round(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        int[] p = corner(r);
        int n = Math.min(p.length, h / 2);
        for (int i = 0; i < n; i++) {
            box(g, x + p[i], y + i, w - 2 * p[i], 1, color);
            box(g, x + p[i], y + h - 1 - i, w - 2 * p[i], 1, color);
        }
        box(g, x, y + n, w, h - 2 * n, color);
    }

    /** Рамка в t пикселей без скругления. */
    static void frame(GuiGraphics g, int x, int y, int w, int h, int t, int color) {
        box(g, x, y, w, t, color);
        box(g, x, y + h - t, w, t, color);
        box(g, x, y + t, t, h - 2 * t, color);
        box(g, x + w - t, y + t, t, h - 2 * t, color);
    }

    static void centered(GuiGraphics g, Sprite s, int cx, int cy, int color) {
        glyph(g, s, cx - s.w() / 2, cy - s.h() / 2, color);
    }

    /** Картинка, уменьшенная вокруг своей середины (k = 1 — как есть). */
    static void scaled(GuiGraphics g, Sprite s, float x, float y, float k, int color) {
        float w = s.w() * k, h = s.h() * k;
        stretch(g, s, x + (s.w() - w) / 2, y + (s.h() - h) / 2, w, h, color);
    }

    // ------------------------------------------------------------------ числа
    static int numWidth(Sprite[] set, int v) {
        int w = 0;
        String s = Integer.toString(v);
        for (int i = 0; i < s.length(); i++) w += set[s.charAt(i) - '0'].w() + 1;
        return w - 1;
    }

    /** Время «3:07», «75:20», а после ста минут — «1:42:45» цифрами set; возвращает ширину. draw = false — только измерить. */
    static int clock(GuiGraphics g, Sprite[] set, long ms, int x, int y, int color, boolean draw) {
        long t = ms / 1000;
        String s = t >= 6000 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", t / 3600, t / 60 % 60, t % 60)
                : String.format(java.util.Locale.ROOT, "%d:%02d", t / 60, t % 60);
        int cx = x, h = set[0].h();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ':') {
                int d = h >= 9 ? 2 : 1;
                if (draw) {
                    box(g, cx, y + h / 2 - d - (h >= 9 ? 1 : 1), d, d, color);
                    box(g, cx, y + h / 2 + 1 + (h >= 9 ? 1 : 0), d, d, color);
                }
                cx += d + 1;
            } else {
                Sprite n = set[c - '0'];
                if (draw) glyph(g, n, cx, y, color);
                cx += n.w() + 1;
            }
        }
        return cx - 1 - x;
    }

    /** Табло на три знака, как у старых калькуляторов. Ширина 31, высота 17. */
    static void lcd(GuiGraphics g, int x, int y, int v, Look k) {
        round(g, x, y, 31, 17, 2, k.frameLo());
        round(g, x + 1, y + 1, 29, 15, 1, k.lcdBg());
        v = Math.max(-99, Math.min(999, v));
        int a = Math.abs(v);
        int[] d = {a / 100, a / 10 % 10, a % 10};
        for (int i = 0; i < 3; i++) {
            int dx = x + 3 + i * 9;
            glyph(g, LCD[10], dx, y + 3, k.lcd() & 0xFFFFFF | 0x1C000000);
            boolean blank = i == 0 && a < 100 || i == 1 && a < 10;
            if (v < 0 && (i == 0 && a >= 10 || i == 1 && a < 10)) glyph(g, LCD[11], dx, y + 3, k.lcd());
            else if (!blank) glyph(g, LCD[d[i]], dx, y + 3, k.lcd());
        }
    }

    // ------------------------------------------------------------------ карточки и кнопки
    /** Карточка темы: тень, кант и поле. */
    static void card(GuiGraphics g, int x, int y, int w, int h, Look k) {
        round(g, x + 1, y + 3, w, h, 5, 0x38140A28);
        round(g, x - 1, y - 1, w + 2, h + 2, 5, k.frameLo());
        round(g, x, y, w, h, 5, k.panel());
        box(g, x + 4, y, w - 8, 1, Theme.mix(k.panel(), WHITE, 0.6F));
    }

    /** Объёмная кнопка: при наведении светлеет, нажатая — садится на 1 пиксель. Возвращает сдвиг содержимого по y. */
    static int button(GuiGraphics g, int x, int y, int w, int h, int color, boolean over, boolean down) {
        int low = Theme.mix(color, 0xFF1A0E30, 0.34F), top = Theme.mix(color, WHITE, over ? 0.42F : 0.24F);
        int c = over ? Theme.mix(color, WHITE, 0.14F) : color, dy = down ? 1 : 0;
        round(g, x, y + 2, w, h - 1, 3, low);
        round(g, x, y + dy, w, h - 1 - dy, 3, c);
        box(g, x + 2, y + dy, w - 4, 1, top);
        return dy;
    }

    /** Подходящий цвет надписи на цветной кнопке. */
    static int on(int color) {
        int r = color >> 16 & 0xFF, gr = color >> 8 & 0xFF, b = color & 0xFF;
        return r * 3 + gr * 6 + b > 1950 ? 0xFF2A1B3D : WHITE;
    }

    /** Кнопка с подписью (и значком слева). */
    static void textButton(GuiGraphics g, int x, int y, int w, int h, String label, Sprite icon, int color, boolean over) {
        button(g, x, y, w, h, color, over, false);
        int ink = on(color), iw = icon == null ? 0 : icon.w() + 4;
        String s = fit(label, w - 8 - iw, true);
        int tw = width(s, true), tx = x + (w - tw - iw) / 2;
        if (icon != null) glyph(g, icon, tx, y + (h - 1 - icon.h()) / 2, ink);
        text(g, s, tx + iw, y + (h - 1 - 7) / 2, ink, true, w);
    }

    /** Значок-кнопка на полупрозрачной подложке. */
    static void iconButton(GuiGraphics g, Sprite icon, int x, int y, int s, int ink, boolean over, boolean on) {
        float h = Anim.hover(x, y, 71, over);
        int a = on ? 0x38 : (int) (0x22 * h);
        if (a > 0) round(g, x, y, s, s, 3, ink & 0xFFFFFF | a << 24);
        centered(g, icon, x + s / 2, y + s / 2, ink);
    }

    /** Переключатель 20x11 в цветах темы. */
    static void toggle(GuiGraphics g, int x, int y, boolean on, Look k) {
        float t = Anim.to(Anim.key(x, y, 72), on, 1.3F);
        round(g, x, y, 20, 11, 5, Theme.mix(k.ink2(), k.accent(), t));
        round(g, x + 1 + Math.round(9 * t), y + 1, 9, 9, 4, WHITE);
    }

    // ------------------------------------------------------------------ текст
    /** Разбить текст на строки не шире maxW (слова не рвутся, пока влезают). */
    static List<String> wrap(String s, int maxW) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (width(next, false) <= maxW || line.isEmpty()) line = new StringBuilder(next);
            else {
                out.add(line.toString());
                line = new StringBuilder(word);
            }
        }
        if (!line.isEmpty()) out.add(line.toString());
        return out;
    }

    // ------------------------------------------------------------------ пейзаж
    /** Пейзаж темы, прижатый к низу и середине окна, и жизнь в нём: лепестки, искры, светлячки. */
    static void scene(GuiGraphics g, int theme, int w, int h, int dx, float time) {
        int u = Math.max(0, Math.min(SCENE_W - w, (SCENE_W - w) / 2 + dx)), v = Math.max(0, SCENE_H - h);
        blit(g, SCENE[theme], 0, 0, w, h, u, v, Math.min(w, SCENE_W), Math.min(h, SCENE_H), SCENE_W, SCENE_H);
        if (theme == 4) return;
        int n = Math.max(5, w * h / 6500);
        for (int i = 0; i < n; i++) {
            float seed = frac(i * 0.6180339F), sp = 0.6F + frac(i * 0.37F) * 0.8F;
            switch (theme) {
                case 0 -> {                                          // бабочки-искорки над лугом
                    float x = frac(seed + time * 0.011F * sp) * (w + 20) - 10, y = h * (0.45F + 0.45F * frac(i * 0.271F)) + (float) Math.sin(time * 2.2 * sp + i) * 5;
                    int c = new int[] {0xFFFFFFFF, 0xFFFFE05C, 0xFFFF9EC4}[i % 3];
                    boolean flap = ((int) (time * 9 + i * 3) & 1) == 0;
                    int px = Math.round(x), py = Math.round(y);
                    if (i % 2 == 0) {
                        box(g, px, py + (flap ? 0 : 1), 1, flap ? 2 : 1, c);
                        box(g, px + 2, py + (flap ? 0 : 1), 1, flap ? 2 : 1, c);
                        box(g, px + 1, py + 1, 1, 1, 0xFF5A4636);
                    } else box(g, px, py, 1, 1, 0xB0FFFFFF);
                }
                case 1 -> {                                          // блики на воде и пузырьки
                    float a = (float) Math.sin(time * 1.7 * sp + i * 2.4);
                    if (a > 0.2F) box(g, Math.round(seed * w), h - 160 + 74 * frac(i * 0.271F), 3 + i % 4, 1, (int) (a * 200) << 24 | 0xFFFFFF);
                }
                case 2 -> {                                          // лепестки
                    float t = frac(seed + time * 0.05F * sp), y = t * (h + 16) - 8, x = frac(frac(i * 0.271F) + time * 0.012F) * (w + 40) - 20 + (float) Math.sin(time * 1.3 * sp + i) * 9;
                    glyph(g, G_PETAL, Math.round(x), Math.round(y), i % 3 == 0 ? 0xFFFFD5E3 : i % 3 == 1 ? 0xFFFFA9C6 : 0xFFF28FB4);
                }
                default -> {                                         // мерцают звёзды, изредка падает одна
                    float a = 0.5F + 0.5F * (float) Math.sin(time * 2.1 * sp + i * 1.9);
                    int px = Math.round(seed * w), py = Math.round(frac(i * 0.271F) * h * 0.42F);
                    if (i % 4 == 0) glyph(g, G_SPARK, px, py, (int) (a * 170) << 24 | 0xFFF3C4);
                    else box(g, px, py, 1, 1, (int) (a * 255) << 24 | 0xFFFFFF);
                }
            }
        }
        if (theme == 3) {
            float t = time % 11;
            if (t < 0.7F) for (int k = 0; k < 14; k++) box(g, w * 0.2F + t * 260 - k * 3, h * 0.08F + t * 70 - k, 2, 1, Math.max(0, 220 - k * 16) << 24 | 0xFFFFFF);
        }
    }

    static float frac(float v) {
        return v - (float) Math.floor(v);
    }

    static float ease(float t) {
        return Anim.easeOut(Math.max(0, Math.min(1, t)));
    }

    /** Название игры буквами на клетках поля темы; клетки по очереди подпрыгивают. size — номер размера клетки. */
    static void logo(GuiGraphics g, Sprite[] word, int x, int y, int theme, int size, float time) {
        int s = CELL[size], k = 0;
        for (Sprite c : word) {
            float t = time * 0.9F - k * 0.09F, hop = Math.max(0, (float) Math.sin(Math.min(1, frac(t / 3.6F) * 3.6F / 0.5F) * Math.PI));
            int cx = x + k * (s + 1), cy = y - Math.round(hop * 4) + (k % 2 == 0 ? 0 : 2);
            box(g, cx + 1, y + s + 1, s - 1, 2, 0x30140A28);
            sprite(g, CLOSED[theme][size][k % 2], cx, cy);
            int lx = cx + (s - c.w() + 1) / 2, ly = cy + (s - c.h()) / 2;
            glyph(g, c, lx, ly + 1, 0x50140A28);
            glyph(g, c, lx, ly, theme == 4 ? 0xFF000084 : WHITE);
            k++;
        }
    }

    private Pz() {}
}
