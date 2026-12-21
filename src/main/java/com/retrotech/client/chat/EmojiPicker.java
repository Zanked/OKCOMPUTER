package com.retrotech.client.chat;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.chat.Emoji;
import com.retrotech.client.os.EmojiArt;
import com.retrotech.client.os.Theme;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphics;

/** Сетка эмодзи с разделами внизу — общая для «Чирика» на компьютере и «Сообщений» телефона. Листается целыми рядами. */
public final class EmojiPicker {
    /** Куда складывать кликабельные места (у каждого приложения свой список). */
    public interface Hits {
        void add(int x, int y, int w, int h, Runnable run);
    }

    /** Значки разделов — эмодзи: лица, жесты, сердца и знаки, природа, предметы. */
    private static final int[] ICONS = {6, 1, 0, 5, 4};
    public static final int TABS = 14;
    private final int cell;
    private int category, row, rows = 1, visible = 1;

    public EmojiPicker(int cell) {
        this.cell = cell;
    }

    public void scroll(double delta) {
        row = clampRow(row - (int) Math.signum(delta));
    }

    private int clampRow(int r) {
        return Math.max(0, Math.min(r, rows - visible));
    }

    /** cols колонок и vis рядов от точки (x, y), под ними — разделы. mine — уже выбранная реакция или −1. */
    public void render(GuiGraphics g, int x, int y, int cols, int vis, int mx, int my, int mine, int accent, Hits hits, IntConsumer pick) {
        int[] list = Emoji.category(category);
        rows = (list.length + cols - 1) / cols;
        visible = vis;
        row = clampRow(row);
        int pad = (cell - EmojiArt.SIZE) / 2;
        for (int i = row * cols; i < Math.min(list.length, (row + vis) * cols); i++) {
            int id = list[i], cx = x + (i % cols) * cell, cy = y + (i / cols - row) * cell;
            boolean over = in(cx, cy, cell, cell, mx, my);
            if (id == mine) rect(g, cx, cy, cell, cell, 4, Theme.alpha(accent, 0x50));
            else if (over) rect(g, cx, cy, cell, cell, 4, Theme.CONTROL2);
            EmojiArt.big(g, id, cx + pad, cy + pad, 1);
            hits.add(cx, cy, cell, cell, () -> pick.accept(id));
        }
        int w = cols * cell;
        if (rows > vis) {
            int track = vis * cell - 2, bar = Math.max(6, track * vis / rows);
            fill(g, x + w + 1, y + 1 + (track - bar) * row / (rows - vis), 2, bar, Theme.TEXT3);
        }
        int ty = y + vis * cell + 1, tw = w / ICONS.length;
        for (int c = 0; c < ICONS.length; c++) {
            int tx = x + c * tw;
            if (c == category) pill(g, tx + 1, ty, tw - 2, TABS - 1, Theme.CONTROL2);
            else if (in(tx, ty, tw, TABS, mx, my)) pill(g, tx + 1, ty, tw - 2, TABS - 1, Theme.CONTROL);
            EmojiArt.small(g, ICONS[c], tx + tw / 2 - 4, ty + 3);
            int k = c;
            hits.add(tx, ty, tw, TABS, () -> {
                category = k;
                row = 0;
            });
        }
    }
}
