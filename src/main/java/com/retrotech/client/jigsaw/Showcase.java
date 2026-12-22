package com.retrotech.client.jigsaw;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import net.minecraft.client.gui.GuiGraphics;

/** «Снимки экрана» для страниц PearStore — из миниатюр самих пазлов. */
public final class Showcase {
    private static final int[] PICS = {0, 15, 25, 33};

    public static void window(GuiGraphics g, int v, int x, int y, int w, int h) {
        if (w < 30 || h < 30) return;
        fill(g, x, y, w, h, Theme.BG2);
        int pw = Math.min(74, w - 34), ph = Math.min(49, h - 8), py = y + (h - ph) / 2;
        picture(g, PICS[v % 4], false, x + 6, py, pw, ph, 0x5A >> v & 63);
        int tx = x + pw + 11, tw = x + w - 5 - tx;
        if (tw < 14) return;
        rect(g, tx, py, tw, ph, 4, Theme.CARD);
        for (int i = 0; i < tw / 13 * (ph / 13); i++) bit(g, PICS[v % 4], false, 7 * i + 3, tx + 2 + i % (tw / 13) * 13, py + 2 + i / (tw / 13) * 13);
    }

    /** Картинка, в которой не хватает нескольких клеток. */
    private static void picture(GuiGraphics g, int n, boolean small, int x, int y, int w, int h, int miss) {
        rect(g, x - 1, y - 1, w + 2, h + 2, 2, Theme.SEP);
        fill(g, x, y, w, h, Theme.CARD);
        Sprite s = JigArt.thumb(Shelf.ALL.get(n).key(), small);
        for (int j = 0; j < 3; j++) for (int i = 0; i < 4; i++) {
            int x0 = i * w / 4, x1 = (i + 1) * w / 4, y0 = j * h / 3, y1 = (j + 1) * h / 3;
            boolean no = (miss >> (i * 5 + j * 3) % 7 & 1) != 0;
            stretch(g, new Sprite(s.u() + x0, s.v() + y0, x1 - x0, y1 - y0, s.tex(), s.size()), x + x0, y + y0, x1 - x0, y1 - y0, no ? 0x48FFFFFF : 0xFFFFFFFF);
        }
    }

    private static void bit(GuiGraphics g, int n, boolean small, int at, int x, int y) {
        Sprite s = JigArt.thumb(Shelf.ALL.get(n).key(), small);
        int u = at * 13 % (s.w() - 10), v = at * 7 % (s.h() - 10);
        rect(g, x + 1, y + 1, 10, 10, 1, 0x30000000);
        stretch(g, new Sprite(s.u() + u, s.v() + v, 10, 10, s.tex(), s.size()), x, y, 10, 10, 0xFFFFFFFF);
    }

    public static void phone(GuiGraphics g, int v, int x, int y, int w, int h) {
        rect(g, x, y, w, h, 4, Theme.BG);
        int pw = w - 6;
        picture(g, PICS[v % 4], true, x + 3, y + 7, pw, 19, 0x2B >> v & 63);
        rect(g, x + 2, y + 30, w - 4, 15, 3, Theme.BG2);
        for (int i = 0; i < 2; i++) bit(g, PICS[v % 4], true, 5 * i + 2 + v, x + 4 + i * 13, y + 32);
        for (int i = 0; i < 3; i++) rect(g, x + 3 + i * 9, y + 49, 7, 5, 2, i == 0 ? Theme.ACCENT_SOFT : Theme.CONTROL);
    }

    private Showcase() {}
}
