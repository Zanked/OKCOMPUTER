package com.gruppa.client;

import com.gruppa.block.AmpBlockEntity;
import com.gruppa.entity.DrumKit;
import com.gruppa.music.Hit;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Какая клавиша во что бьёт: буквы прямо на барабанах и ряд клавиш сверху. Под песню клавиша наполняется зелёным к своему удару. */
final class DrumHints {
    static final ModConfigSpec CONFIG;
    private static final ModConfigSpec.IntValue LEVEL;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        LEVEL = b.comment("Подсказки за барабанами: 2 — буквы и ряд клавиш, 1 — только буквы на барабанах, 0 — нет").defineInRange("drumHints", 2, 0, 2);
        CONFIG = b.build();
    }

    private record Cap(String key, int kind, float x, int row, float w) {}

    private static final Cap[] CAPS = {
        new Cap("Q", Hit.CHINA, 0, 0, 1), new Cap("W", Hit.CRASH2, 1, 0, 1), new Cap("E", Hit.SPLASH, 2, 0, 1), new Cap("R", Hit.GHOST, 3, 0, 1),
        new Cap("A", Hit.CRASH, 0.25F, 1, 1), new Cap("S", Hit.OPEN, 1.25F, 1, 1), new Cap("D", Hit.HAT, 2.25F, 1, 1), new Cap("F", Hit.SNARE, 3.25F, 1, 1), new Cap("G", Hit.TOM1, 4.25F, 1, 1),
        new Cap("H", Hit.TOM2, 5.25F, 1, 1), new Cap("J", Hit.TOM3, 6.25F, 1, 1), new Cap("K", Hit.RIDE, 7.25F, 1, 1), new Cap("L", Hit.BELL, 8.25F, 1, 1),
        new Cap("X", Hit.HALF, 1.75F, 2, 1), new Cap("C", Hit.PEDAL, 2.75F, 2, 1), new Cap("V", Hit.KICK2, 3.75F, 2, 1), new Cap("N", Hit.TOM4, 5.75F, 2, 1),
        new Cap("space", Hit.KICK, 6.75F, 2, 2.5F)};
    private static final int W = 31, H = 17, AHEAD = 650, WIDE = 9 * W + W / 4, BG = 0xB0241A1E, CREAM = 0xFFF5E9CE, INK = 0xFF3A2A28, GREEN = 0xFF7FD06A, AMBER = 0xFFFFC44A, DARK = 0xFF2A1C1A;
    private static final float[] NEXT = new float[Hit.DRUM_KINDS];

    /** Следующий вид подсказок по кругу; новый номер. */
    static int next() {
        LEVEL.set((level() + 2) % 3);
        LEVEL.save();
        return level();
    }

    static int level() { return CONFIG.isLoaded() ? LEVEL.get() : 2; }
    static int height() { return level() == 2 ? 3 * (H + 2) + 8 : 0; }

    /** Играет ли этот барабан на такой установке. */
    private static boolean has(boolean big, int kind) { return big || DrumKit.fit(kind) == kind; }

    private static String name(String key) { return key.length() == 1 ? key : Component.translatable("key.gruppa." + key).getString(); }

    static void hud(GuiGraphics g, Minecraft mc) {
        if (level() < 2 || !(mc.player.getVehicle() instanceof DrumKit kit)) return;
        float fit = Math.min(1, (mc.getWindow().getGuiScaledWidth() - 12F) / (WIDE + 8));
        AmpBlockEntity amp = Band.amp(mc.player.position());
        boolean song = Show.ahead(amp, AHEAD, NEXT);
        long now = Util.getMillis();
        Font f = mc.font;
        PoseStack p = g.pose();
        p.pushPose();
        p.translate(mc.getWindow().getGuiScaledWidth() / 2F, 6, 0);
        p.scale(fit, fit, 1);
        p.translate(-WIDE / 2F, 0, 0);
        g.fill(-4, -3, WIDE + 4, 3 * (H + 2) + 1, BG);
        for (Cap c : CAPS) {
            boolean there = has(kit.big(), c.kind);
            int x = Math.round(c.x * W), y = c.row * (H + 2), w = Math.round(c.w * W) - 2;
            if (!there) {
                g.fill(x, y, x + w, y + H, 0x30F5E9CE);
                continue;
            }
            long since = now - kit.struck[c.kind];
            g.fill(x, y + 1, x + w, y + H, 0xFFB7A78C);
            g.fill(x, y, x + w, y + H - 2, since < 130 ? AMBER : CREAM);
            if (song && NEXT[c.kind] >= 0 && since >= 130) {
                float t = 1 - NEXT[c.kind] / AHEAD;
                g.fill(x, y + H - 2 - Math.round((H - 2) * t), x + w, y + H - 2, t > 0.86F ? 0xFF4FB83C : GREEN);
            }
            g.drawString(f, name(c.key), x + 3, y + 2, INK, false);
            String n = Component.translatable("drum.gruppa." + c.kind).getString();
            p.pushPose();
            p.translate(x + w - 2, y + H - 7, 0);
            p.scale(0.5F, 0.5F, 1);
            g.drawString(f, n, -f.width(n), 0, INK, false);
            p.popPose();
        }
        p.popPose();
    }

    /** Буквы на самих барабанах; оси установки, пиксели модели. */
    static void letters(DrumKit kit, float turn, PoseStack pose, MultiBufferSource buf) {
        Minecraft mc = Minecraft.getInstance();
        if (level() == 0 || kit.getFirstPassenger() != mc.player || !mc.options.getCameraType().isFirstPerson() || mc.options.hideGui) return;
        boolean song = Show.ahead(Band.amp(mc.player.position()), AHEAD, NEXT);
        long now = Util.getMillis();
        for (Cap c : CAPS) {
            if (c.key.length() > 1 || !has(kit.big(), c.kind) || c.kind == Hit.PEDAL || c.kind == Hit.KICK2 || c.kind == Hit.GHOST || c.kind == Hit.HALF || c.kind == Hit.OPEN) continue;
            float[] at = PlayState.point(kit.big(), c.kind);
            if (at == null) continue;
            String s = c.kind == Hit.HAT ? "D S" : c.kind == Hit.SNARE ? "F" : c.key;
            float soon = song && NEXT[c.kind] >= 0 ? 1 - NEXT[c.kind] / AHEAD : 0;
            boolean hit = now - kit.struck[c.kind] < 130;
            pose.pushPose();
            pose.translate(at[0] / 16, (at[1] + (c.kind == Hit.BELL ? 3.4F : 1.6F)) / 16, at[2] / 16);
            pose.mulPose(Axis.YP.rotationDegrees(-turn));
            pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
            float k = 0.0105F * (1 + 0.45F * soon);
            pose.scale(k, -k, k);
            mc.font.drawInBatch8xOutline(Component.literal(s).getVisualOrderText(), -mc.font.width(s) / 2F, -4, hit ? AMBER : soon > 0 ? 0xFFA6F08C : CREAM, DARK, pose.last().pose(), buf, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
    }

    private DrumHints() {}
}
