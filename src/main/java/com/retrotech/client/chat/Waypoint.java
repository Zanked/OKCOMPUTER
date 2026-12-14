package com.retrotech.client.chat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Маршрут к координатам из «Чирика»: плашка вверху экрана со стрелкой, куда идти, и расстоянием.
 * Дошёл (ближе 4 блоков) — звук, и маршрут снимается.
 */
public final class Waypoint {
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
    private static String label, dim;
    private static int x, y, z;
    private static boolean on;

    public static void set(String name, String dimension, int tx, int ty, int tz) {
        label = name;
        dim = dimension;
        x = tx;
        y = ty;
        z = tz;
        on = true;
    }

    public static void clear() {
        on = false;
    }

    public static boolean active(int tx, int ty, int tz) {
        return on && tx == x && ty == y && tz == z;
    }

    public static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!on || mc.player == null || mc.level == null || mc.options.hideGui) return;
        Font font = mc.font;
        boolean here = mc.level.dimension().location().toString().equals(dim);
        String text;
        if (here) {
            double dx = x + 0.5 - mc.player.getX(), dz = z + 0.5 - mc.player.getZ();
            int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
            if (dist < 4 && Math.abs(y - mc.player.getY()) < 6) {
                on = false;
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.6F, 0.6F));
                mc.player.displayClientMessage(Component.translatable("msg.retrotech.chat.arrived", label), true);
                return;
            }
            // угол к цели относительно взгляда: 0 — прямо, по часовой
            double target = Math.toDegrees(Math.atan2(-dx, dz));
            float rel = Mth.wrapDegrees((float) (target - mc.player.getYRot()));
            int k = Math.floorMod(Math.round(rel / 45F), 8);
            String h = y > mc.player.getY() + 4 ? " ▲" : y < mc.player.getY() - 4 ? " ▼" : "";
            text = ARROWS[k] + " " + label + " · " + Component.translatable("msg.retrotech.chat.dist", dist).getString() + h;
        } else {
            text = "⌂ " + label + " · " + Component.translatable("msg.retrotech.chat.otherdim").getString();
        }
        int w = font.width(text) + 12, cx = g.guiWidth() / 2, top = 4;
        g.fill(cx - w / 2, top, cx + w / 2, top + 14, 0xB0101418);
        g.fill(cx - w / 2 + 1, top - 1, cx + w / 2 - 1, top, 0xB0101418);
        g.fill(cx - w / 2 + 1, top + 14, cx + w / 2 - 1, top + 15, 0xB0101418);
        g.drawString(font, text, cx - w / 2 + 6, top + 3, 0xFFFFFFFF, false);
    }

    private Waypoint() {}
}
