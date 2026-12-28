package com.garage.client;

import com.garage.entity.CarEntity;
import com.garage.net.Net;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** Поверх игры: скорость справа внизу, подсказка по кнопкам, когда сел, и название песни, когда она сменилась. */
final class Hud {
    private static CarEntity last;
    private static long sat;

    static void tick(CarEntity c) {
        if (c != last) {
            sat = Util.getMillis();
            Minecraft mc = Minecraft.getInstance();
            if (c != null && mc.player != null) {                            // сел — смотрит вперёд
                mc.player.setYRot(c.getYRot());
                mc.player.yRotO = mc.player.getYRot();
                mc.player.setXRot(8);
                mc.player.xRotO = 8;
                mc.gui.setOverlayMessage(net.minecraft.network.chat.Component.empty(), false);      // подсказка про Shift уже есть в нашей строке
            }
        }
        last = c;
    }

    static void draw(GuiGraphics g, float pt) {
        Minecraft mc = Minecraft.getInstance();
        CarEntity c = ClientSetup.car();
        if (c == null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) return;
        long t = Util.getMillis();
        int w = g.guiWidth(), h = g.guiHeight();
        if (c.driver() == mc.player) speed(g, c, pt, w - 74, h - 34);
        float a = fade(t - sat, 9000);
        if (a > 0.03F && mc.screen == null) {
            String radio = name(ClientSetup.RADIO), exit = name(mc.options.keyShift), horn = name(ClientSetup.HORN);
            String[] k = c.driver() == mc.player
                    ? new String[]{radio, Ui.tr("hud.garage.radio"), horn, Ui.tr("hud.garage.horn"), name(ClientSetup.LIGHTS), Ui.tr("hud.garage.lights"), name(mc.options.keyJump), Ui.tr("hud.garage.hand"), exit, Ui.tr("hud.garage.exit")}
                    : new String[]{radio, Ui.tr("hud.garage.radio"), horn, Ui.tr("hud.garage.horn"), exit, Ui.tr("hud.garage.exit")};
            int sum = 6;
            for (int i = 0; i < k.length; i += 2) sum += Ui.font().width(k[i]) + 7 + 4 + Ui.font().width(k[i + 1]) + 10;
            float s = Math.min(1, (w - 8) / (float) sum);
            g.pose().pushPose();
            g.pose().translate((w - sum * s) / 2, h - 98, 0);
            g.pose().scale(s, s, 1);
            Ui.rr(g, 0, 0, sum - 4, 18, 5, Ui.alpha(Ui.POPOVER, a));
            for (int i = 0, x = 6; i < k.length; i += 2) {
                int kw = Ui.font().width(k[i]) + 7;
                Ui.rr(g, x, 3, kw, 12, 3, Ui.alpha(Ui.DARK, a));
                g.drawString(Ui.font(), k[i], x + 4, 5, Ui.alpha(0xFFFFFFFF, Math.max(a, 0.05F)), false);
                g.drawString(Ui.font(), k[i + 1], x + kw + 4, 5, Ui.alpha(Ui.INK, Math.max(a, 0.05F)), false);
                x += kw + 14 + Ui.font().width(k[i + 1]);
            }
            g.pose().popPose();
        }
        Deck d = Deck.of(c);
        if (d == null || !d.playing() || mc.screen != null) return;
        a = fade(t - d.changed, 5500);
        if (a <= 0.03F) return;
        Net.Item n = d.state.now();
        String title = n.title(), sub = n.artist().isEmpty() ? Ui.tr("gui.garage.song") : n.artist();
        int tw = Math.min(200, Math.max(Ui.font().width(Ui.bold(title)), Ui.font().width(sub))), pw = tw + 34, x = (w - pw) / 2, y = 6;
        Ui.rr(g, x, y, pw, 26, 6, Ui.alpha(Ui.POPOVER, a));
        Ui.rr(g, x + 5, y + 5, 16, 16, 4, Ui.alpha(n.kind() == 2 ? RadioScreen.AMBER : Ui.DARK, a));
        RadioScreen.note(g, x + 9, y + 8, Ui.alpha(n.kind() == 2 ? Ui.DARK : RadioScreen.AMBER, a));
        Ui.head(g, title, x + 26, y + 4, Ui.alpha(Ui.INK, Math.max(a, 0.05F)), 0, tw + 2);
        Ui.txt(g, sub, x + 26, y + 14, Ui.alpha(Ui.SUB, Math.max(a, 0.05F)), 0, tw + 2);
    }

    private static void speed(GuiGraphics g, CarEntity c, float pt, int x, int y) {
        float v = Math.abs(c.speed()), r = Mth.lerp(pt, c.rpmO, c.rpm);
        Ui.rr(g, x, y, 68, 28, 6, 0xB026242E);
        String s = String.valueOf(Math.round(v * 115));
        g.pose().pushPose();
        g.pose().translate(x + 36, y + 5, 0);
        g.pose().scale(1.5F, 1.5F, 1);
        g.drawString(Ui.font(), s, -Ui.font().width(s), 0, 0xFFFFF4D6, false);
        g.pose().popPose();
        g.drawString(Ui.font(), Ui.tr("hud.garage.kmh"), x + 40, y + 9, 0xFFB9B4C4, false);
        for (int i = 0; i < 14; i++) g.fill(x + 6 + i * 4, y + 21, x + 9 + i * 4, y + 24, i < r * 14 ? i > 10 ? 0xFFFF6B4A : RadioScreen.AMBER : 0x40FFFFFF);
        if (c.flag(CarEntity.LIGHTS)) g.fill(x + 60, y + 4, x + 63, y + 7, 0xFF7FD6A8);
    }

    private static float fade(long age, int life) { return age < 0 || age > life ? 0 : Math.min(1, Math.min(age / 250F, (life - age) / 500F)); }

    private static String name(KeyMapping k) { return k.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT); }

    private Hud() {}
}
