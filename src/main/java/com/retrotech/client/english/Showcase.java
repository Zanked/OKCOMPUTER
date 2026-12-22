package com.retrotech.client.english;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.EnglishArt;
import net.minecraft.client.gui.GuiGraphics;

/** «Снимки экрана» для страниц PearStore — из тех же картинок, что и само приложение. */
public final class Showcase {
    private static final String[][] ASK = {{"cup", "чашка", "стол"}, {"bridge", "мост", "башня"}, {"fox", "лиса", "медведь"}};

    public static void window(GuiGraphics g, int v, int x, int y, int w, int h) {
        if (w < 30 || h < 30) return;
        fill(g, x, y, w, h, Theme.dark ? 0xFF26324A : 0xFFEAF2FF);
        boolean tall = h >= 72;
        EnglishArt.Fr f = tall ? EnglishArt.LOOKS[Looks.index(new String[] {"cup", "helmet", "gamepad"}[v % 3])][2] : EnglishArt.HEADS[0][2];
        int cx = x + Math.min(34, w / 3), by = y + h - 5;
        if (tall) {
            Ui.shade(g, cx, by, 18);
            Ui.cat(g, f, cx, by);
        } else Ui.cat(g, f, cx, y + h / 2 + 14);
        int px = cx + 32, pw = x + w - 6 - px;
        if (pw < 34) return;
        String[] a = ASK[v % 3];
        text(g, a[0], px, y + 7, Theme.TEXT, false, pw);
        for (int i = 0; i < 2 && 19 + (i + 1) * 15 < h; i++) {
            int oy = y + 19 + i * 15;
            rect(g, px, oy, pw, 13, 4, i == 0 ? Theme.OK : Theme.CONTROL2);
            rect(g, px + 1, oy + 1, pw - 2, 11, 3, i == 0 ? Theme.mix(Theme.OK, Theme.CARD, 0.85F) : Theme.CARD);
            text(g, a[1 + i], px + 4, oy + 3, Theme.TEXT, false, pw - 6);
        }
    }

    public static void phone(GuiGraphics g, int v, int x, int y, int w, int h) {
        rect(g, x, y, w, h, 4, Theme.BG);
        rect(g, x + 2, y + 5, w - 4, 26, 4, Theme.dark ? 0xFF26324A : 0xFFEAF2FF);
        Pages.small(g, v % 4, 2, x + w / 2, y + 19);
        for (int i = 0; i < 3; i++) rect(g, x + 3, y + 34 + i * 7, w - 6, 5, 2, i == v % 3 ? Theme.OK : Theme.CONTROL);
    }

    private Showcase() {}
}
