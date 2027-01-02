package com.cinematicspawn.client;

import com.mojang.math.Axis;
import com.cinematicspawn.Kind;
import com.cinematicspawn.Prefs;
import com.cinematicspawn.client.ui.Ink;
import com.cinematicspawn.client.ui.Paper;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;

/** Настройки — касса кинотеатра. На каждый момент свой билет: оторвал корешок — момент выключен. */
public final class Tickets extends Paper {
    private static final int BW = 604, BH = 326, TW = 226, TH = 56, SW = 58;
    private final Screen parent;
    /** Когда корешок оторвали или приклеили. */
    private final long[] moved = new long[Kind.values().length];

    public Tickets(Screen parent) { this.parent = parent; }

    @Override public void onClose() { minecraft.setScreen(parent); }

    @Override
    protected void paint(GuiGraphics g, float pt) {
        Prefs p = Settings.prefs();
        int x = (W - BW) / 2, y = (H - BH) / 2;
        g.fill(0, 0, W, H, 0x8C140E18);
        g.fill(x + 4, y + 5, x + BW + 4, y + BH + 5, 0x60000000);
        Ink.pic(g, "felt", x, y, BW, BH);
        Ink.big(g, tr("ui.cinematic_spawn.title"), x + 20, y + 27, 0xFFF4DE, 0);
        Ink.text(g, tr("ui.cinematic_spawn.hint"), x + BW - 22, y + 24, 0xC9A9B8, 2);
        // ---- афиши
        for (int i = 0; i < 3; i++) {
            int px = x + 20 + i * 130, py = y + 45;
            boolean on = p.style() == i, o = over(px, py, 118, 84);
            if (on) Ink.pic(g, "lamp", px - 6, py - 6, 130, 82);
            Ink.pic(g, "style" + i, px, py, 118, 70, on || o ? -1 : 0xFFB4A8B4);
            Ink.text(g, tr("ui.cinematic_spawn.style" + i), px + 59, py + 75, on ? 0xFFE2A0 : o ? 0xFFF4DE : 0xC9A9B8, 1);
            if (tap(px, py, 118, 84) && !on) {
                sound("stamp", 1);
                Settings.set(p = new Prefs(i, p.mask(), p.speed(), p.color()));
            }
        }
        // ---- цвет и длина
        int cx = x + 416;
        Ink.text(g, tr("ui.cinematic_spawn.color"), cx, y + 46, 0xF0DCC8, 0);
        for (int i = 0; i < Prefs.COLORS.length; i++) {
            int sx = cx + i * 21, sy = y + 60;
            boolean on = p.color() == i, o = over(sx, sy, 18, 18);
            g.fill(sx - 1, sy - 1, sx + 19, sy + 19, on ? 0xFFFFF4DE : o ? 0xFFC9A9B8 : 0xFF2A1C2C);
            if (i == 0) for (int a = 0; a < 3; a++) g.fill(sx + a * 6, sy, sx + a * 6 + 6, sy + 18, 0xFF000000 | new int[]{0xFFD08A, 0xFF9A5A, 0xC79AF2}[a]);
            else g.fill(sx, sy, sx + 18, sy + 18, 0xFF000000 | Prefs.COLORS[i]);
            g.fill(sx, sy, sx + 18, sy + 1, 0x60FFFFFF);
            g.fill(sx, sy + 17, sx + 18, sy + 18, 0x30000000);
            if (i == 0) tip(tr("ui.cinematic_spawn.auto"), sx, sy, 18, 18);
            if (tap(sx, sy, 18, 18) && !on) {
                sound("tick", 1 + i * 0.04F);
                Settings.set(p = new Prefs(p.style(), p.mask(), p.speed(), i));
            }
        }
        Ink.text(g, tr("ui.cinematic_spawn.length"), cx, y + 88, 0xF0DCC8, 0);
        for (int i = 0; i < 3; i++) if (btn(g, tr("ui.cinematic_spawn.length" + i), cx + i * 56, y + 102, 53, 18, p.speed() == i)) Settings.set(p = new Prefs(p.style(), p.mask(), i, p.color()));
        // ---- билеты
        long now = Util.getMillis();
        for (Kind k : Kind.values()) {
            int i = k.ordinal(), tx = x + 12 + i % 2 * 296, ty = y + 142 + i / 2 * 59;
            boolean on = p.on(k), here = over(tx, ty, TW, TH), stub = on && over(tx + TW, ty, SW, TH);
            String n = k.name().toLowerCase(Locale.ROOT);
            Ink.pic(g, "t_" + n, tx + 2, ty + 3, TW, TH, 0x48000000);
            Ink.pic(g, on ? "t_" + n : "t_" + n + "_off", tx, ty, TW, TH, on ? -1 : here ? 0xFFD8CCD4 : 0xFFB0A2AE);
            Ink.pic(g, "p_" + n, tx + 11, ty + 8, 40, 40, on ? -1 : 0xFF8C8490);
            Ink.title(g, tr("ui.cinematic_spawn." + n), tx + 59, ty + 11, on ? here ? Ink.RED : Ink.INK : 0x6E5F70, 0);
            var l = Ink.wrap(tr("ui.cinematic_spawn." + n + ".about"), TW - 59 - 14);
            for (int j = 0; j < Math.min(2, l.size()); j++) Ink.text(g, l.get(j), tx + 59, ty + 26 + j * 12, on ? Ink.SOFT : 0x7E7080, 0);
            float a = moved[i] == 0 ? 1 : Mth.clamp((now - moved[i]) / 460F, 0, 1);
            if (on || a < 1) {
                float gone = on ? (1 - Glow.soft(a)) * 0.5F : a, show = on ? Glow.soft(a) : 1 - a;
                g.pose().pushPose();
                g.pose().translate(tx + TW + SW / 2F + (stub ? 1 : 0) + gone * 14, ty + TH / 2F + (on ? 0 : gone * gone * 60), 1);
                if (!on) g.pose().mulPose(Axis.ZP.rotationDegrees(gone * 22));
                g.pose().translate(-SW / 2F, -TH / 2F, 0);
                Ink.pic(g, "s_" + n, 2, 3, SW, TH, (int) (show * 72) << 24);
                Ink.pic(g, "s_" + n, 0, 0, SW, TH, (int) (show * 255) << 24 | (stub ? 0xFFFFFF : 0xF2ECF0));
                if (show > 0.1F) {
                    Ink.icon(g, "play", SW / 2F - 1, 22, (int) (show * 255) << 24 | 0xFFFFFF);
                    Ink.text(g, tr("ui.cinematic_spawn.play"), SW / 2F - 2, 33, (int) (show * 255) << 24 | 0xFFFFFF, 1);
                }
                g.pose().popPose();
            }
            if (tap(tx, ty, TW, TH)) {
                moved[i] = now;
                sound(on ? "tear" : "page", on ? 1.15F : 1);
                Settings.set(p = new Prefs(p.style(), p.mask() ^ k.bit(), p.speed(), p.color()));
            } else if (stub && clicked && minecraft.level != null) {
                sound("tick", 1.2F);
                minecraft.setScreen(null);
                Scenes.preview(k);
                ClientSetup.reopen = parent == null;
                return;
            }
        }
    }
}
