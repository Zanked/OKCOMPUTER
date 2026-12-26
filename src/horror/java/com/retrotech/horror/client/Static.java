package com.retrotech.horror.client;

import com.retrotech.client.os.OsDraw;
import com.retrotech.horror.HorrorMod;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Помехи: снег, полосы и сбитые строки. Одна маленькая картинка, сдвинутая как попало. */
final class Static {
    private static final ResourceLocation NOISE = HorrorMod.id("textures/gui/noise.png");
    private static final int SIZE = 256;

    /** k — сила, 0..1. */
    static void draw(GuiGraphics g, int w, int h, float k, Random r) {
        if (k <= 0.01F) return;
        k = Math.min(1, k);
        OsDraw.tint(1, 1, 1, k);
        int u = r.nextInt(SIZE), v = r.nextInt(SIZE);
        for (int y = -v; y < h; y += SIZE) for (int x = -u; x < w; x += SIZE) {
            int x0 = Math.max(0, x), y0 = Math.max(0, y), x1 = Math.min(w, x + SIZE), y1 = Math.min(h, y + SIZE);
            if (x1 > x0 && y1 > y0) OsDraw.blit(g, NOISE, x0, y0, x1 - x0, y1 - y0, x0 - x, y0 - y, x1 - x0, y1 - y0, SIZE, SIZE);
        }
        OsDraw.untint();
        if (k < 0.15F) return;
        for (int i = 0; i < 2 + (int) (k * 6); i++) {
            int y = r.nextInt(h), n = 1 + r.nextInt(3 + (int) (k * h / 26));
            OsDraw.rawFill(g, 0, y, w, Math.min(h, y + n), (int) (k * (60 + r.nextInt(120))) << 24 | (r.nextInt(3) == 0 ? 0xB8C8C0 : 0x050608));
        }
    }

    private Static() {}
}
