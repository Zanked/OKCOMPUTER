package com.retrotech.client.phone;

import com.retrotech.client.os.OsDraw;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Строка над панелью предметов («Мурзик приехал!») при открытом телефоне ложилась поперёк его рамки. Пока он открыт, она — плашкой сбоку. */
public final class PhoneHint {
    private static List<FormattedCharSequence> lines = List.of();
    private static int width;
    private static long at;

    public static boolean open() {
        return Minecraft.getInstance().screen instanceof PhoneScreen;
    }

    public static void hear(Component text) {
        var mc = Minecraft.getInstance();
        if (!(mc.screen instanceof PhoneScreen s) || s.os.taxiShown()) return;       // «Такси» пишет то же самое у себя
        lines = mc.font.split(text, 140);
        width = 0;
        for (var l : lines) width = Math.max(width, mc.font.width(l));
        at = System.nanoTime();
    }

    public static void draw(GuiGraphics g) {
        float s = (System.nanoTime() - at) / 1e9F;
        if (lines.isEmpty() || at == 0 || s > 4) return;
        float in = Math.min(ease(s / 0.25F), 1 - ease((s - 3.7F) / 0.3F));
        int w = width + 20, h = lines.size() * 10 + 11, x = g.guiWidth() - Math.round((w + 6) * in);
        OsDraw.rect(g, x, 7, w, h, 7, 0x40000000);
        OsDraw.rect(g, x, 6, w, h, 7, 0xF5F6F6F9);
        for (int i = 0; i < lines.size(); i++) g.drawString(Minecraft.getInstance().font, lines.get(i), x + 10, 12 + i * 10, 0xFF1D1D1F, false);
        OsDraw.sync(g);
    }

    private static float ease(float x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    private PhoneHint() {}
}
