package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.gen.OsAtlas;
import java.io.File;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Экран «Нужна библиотека видео»: PearTube и YouTube Music без мода retrotech-video. */
final class VideoLibPanel {
    private final int accent;
    private int bx, by, bw;

    VideoLibPanel(int accent) {
        this.accent = accent;
    }

    void render(GuiGraphics g, int x, int y, int w, int h, int mx, int my) {
        int cx = x + w / 2, cy = y + h / 2 - 6, tw = w - 16;
        int ty = cy - 64;
        shadow(g, cx - 20, ty, 40, 40, 10, Theme.dark ? 0x60 : 0x2A);
        rect(g, cx - 20, ty, 40, 40, 10, accent);
        rect(g, cx - 20, ty + 20, 40, 20, 10, Theme.mix(accent, 0xFF000000, 0.12F), BL | BR);
        glyph(g, OsAtlas.G_TV, cx - OsAtlas.G_TV.w(), ty + 20 - OsAtlas.G_TV.h(), Theme.WHITE, 2);
        disc(g, cx + 6, ty + 26, 18, Theme.BG);
        disc(g, cx + 8, ty + 28, 14, Theme.CONTROL);
        glyphCentered(g, OsAtlas.G_BOX, cx + 15, ty + 35, Theme.TEXT2);
        textCentered(g, tr("os.retrotech.vlib.title"), cx, cy - 12, Theme.TEXT, true, tw);
        textCentered(g, tr("os.retrotech.vlib.line1"), cx, cy + 2, Theme.TEXT2, false, tw);
        textCentered(g, tr("os.retrotech.vlib.line2"), cx, cy + 12, Theme.TEXT2, false, tw);
        String label = tr("os.retrotech.vlib.open");
        bw = Ui.buttonWidth(label, OsAtlas.G_FOLDER);
        bx = cx - bw / 2;
        by = cy + 28;
        Ui.button(g, bx, by, label, OsAtlas.G_FOLDER, true, accent, in(bx, by, bw, Ui.BTN_H, mx, my));
        textCentered(g, tr("os.retrotech.vlib.hint"), cx, by + 20, Theme.TEXT3, false, tw);
    }

    boolean click(int mx, int my) {
        if (!in(bx, by, bw, Ui.BTN_H, mx, my)) return false;
        try {
            File mods = new File(Minecraft.getInstance().gameDirectory, "mods");
            Util.getPlatform().openFile(mods);
        } catch (Throwable ignored) {
            // нет проводника — ничего страшного
        }
        return true;
    }

    private static boolean in(int x, int y, int w, int h, int mx, int my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
