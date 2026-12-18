package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Desk;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.gen.OsAtlas;
import net.minecraft.client.gui.GuiGraphics;

/** Экран «Нет подключения»: Wi-Fi выключен в строке меню. */
final class OfflinePanel {
    private final int accent;
    private int bx, by, bw;

    OfflinePanel(int accent) {
        this.accent = accent;
    }

    void render(GuiGraphics g, int x, int y, int w, int h, int mx, int my) {
        int cx = x + w / 2, cy = y + h / 2 - 6, tw = w - 16;
        int ty = cy - 60;
        disc(g, cx - 20, ty, 40, Theme.CONTROL);
        glyph(g, OsAtlas.G_WIFI, cx - OsAtlas.G_WIFI.w(), ty + 20 - OsAtlas.G_WIFI.h(), Theme.TEXT3, 2);
        // перечёркнуто
        for (int i = 0; i < 22; i++) fill(g, cx - 11 + i, ty + 9 + i, 2, 2, accent);
        textCentered(g, tr("os.retrotech.tube.offline.title"), cx, cy - 8, Theme.TEXT, true, tw);
        textCentered(g, tr("os.retrotech.tube.offline.line"), cx, cy + 6, Theme.TEXT2, false, tw);
        String label = tr("os.retrotech.tube.offline.on");
        bw = Ui.buttonWidth(label, OsAtlas.G_WIFI);
        bx = cx - bw / 2;
        by = cy + 24;
        Ui.button(g, bx, by, label, OsAtlas.G_WIFI, true, accent, in(bx, by, bw, Ui.BTN_H, mx, my));
    }

    boolean click(int mx, int my) {
        if (!in(bx, by, bw, Ui.BTN_H, mx, my)) return true;
        Desk.wifi(true);
        return true;
    }
}
