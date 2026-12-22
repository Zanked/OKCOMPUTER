package com.retrotech.client.puzzle;

import static com.retrotech.client.os.OsDraw.*;
import static com.retrotech.client.os.gen.PuzzleAtlas.*;

import com.retrotech.client.os.Theme;
import net.minecraft.client.gui.GuiGraphics;

/** Маленькие «снимки экрана» игр для страниц PearStore — из тех же картинок, что и сами игры. */
public final class StoreShots {
    private static final String[] FIELD = {"##1  1#", "#21  1#", "F1   12", "11    1", "  111  ", "112F1  ", "##21111"};
    private static final int[] DIGITS = {5, 0, 3, 0, 7, 1, 0, 0, 6, 8, 0, 1, 9, 2, 0, 4, 9, 0, 0, 3, 7, 0, 8, 0, 6, 2, 0, 5, 0, 1, 0, 4, 0, 9, 0, 3};

    /** Окно: пейзаж темы и поле посередине. v — номер снимка. */
    public static void window(GuiGraphics g, boolean mines, int v, int x, int y, int w, int h) {
        draw(g, mines, new int[] {mines ? 0 : 2, 1, 3}[v % 3], v, x, y, w, h, 12, 6);
    }

    /** Экранчик телефона 32x58. */
    public static void phone(GuiGraphics g, boolean mines, int v, int x, int y, int w, int h) {
        draw(g, mines, new int[] {mines ? 0 : 2, 1, 3}[v % 3], v, x, y, w, h, 12, 2);
    }

    private static void draw(GuiGraphics g, boolean mines, int theme, int v, int x, int y, int w, int h, int s, int pad) {
        if (w <= 0 || h <= 0) return;
        Look k = LOOK[theme];
        blit(g, SCENE[theme], x, y, w, h, 90, 150, Math.min(SCENE_W - 90, w * 2), Math.min(SCENE_H - 150, h * 2), SCENE_W, SCENE_H);
        int cols = Math.min(mines ? 7 : 6, (w - pad) / s), rows = Math.min(mines ? 7 : 6, (h - pad) / s);
        if (cols <= 0 || rows <= 0) return;
        int ox = x + (w - cols * s) / 2, oy = y + (h - rows * s) / 2;
        Pz.box(g, ox - 1, oy - 1, cols * s + 2, rows * s + 2, k.frameLo());
        for (int r = 0; r < rows; r++)
            for (int c = 0; c < cols; c++) {
                int px = ox + c * s, py = oy + r * s;
                if (mines) {
                    char q = FIELD[(r + v * 2) % 7].charAt((c + v) % 7);
                    boolean shut = q == '#' || q == 'F';
                    sprite(g, (shut ? CLOSED : OPEN)[theme][0][r + c & 1], px, py);
                    if (q == 'F') sprite(g, FLAG[0], px + 2, py + 1);
                    else if (q >= '1') glyph(g, NUM_S[q - '0'], px + 4, py + 3, k.num()[q - '1']);
                } else {
                    int d = DIGITS[(r * 6 + c + v * 7) % DIGITS.length];
                    Pz.box(g, px, py, s - (c % 3 == 2 ? 2 : 1), s - (r % 3 == 2 ? 2 : 1), (r / 3 + c / 3 & 1) == 0 ? k.panel() : Theme.mix(k.panel(), k.panel2(), 0.6F));
                    if (d == 0) continue;
                    if (v == 1) sprite(g, TILE[d - 1], px, py);
                    else glyph(g, NUM_S[d], px + 3, py + 2, (r * c + d) % 3 == 0 ? k.accent() : k.ink());
                }
            }
    }

    private StoreShots() {}
}
