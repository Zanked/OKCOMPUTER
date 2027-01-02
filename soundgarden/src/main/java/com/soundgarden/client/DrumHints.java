package com.soundgarden.client;

import com.soundgarden.block.DeskBlockEntity;
import com.soundgarden.entity.DrumKit;
import com.soundgarden.music.Hit;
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
    static final ModConfigSpec.ConfigValue<String> LOOP;
    private static final ModConfigSpec.BooleanValue JERKS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        LEVEL = b.comment("Подсказки за барабанами: 2 — буквы и ряд клавиш, 1 — только буквы на барабанах, 0 — нет").defineInRange("drumHints", 2, 0, 2);
        LOOP = b.comment("Свой барабанный круг, записывается в игре").define("drumLoop", "");
        JERKS = b.comment("Ловушка рывков: если кадр завис, записать в soundgarden/jerks.txt, чем была занята игра").define("catchJerks", true);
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

    static boolean jerks() { return CONFIG.isLoaded() && JERKS.get(); }

    static int level() { return CONFIG.isLoaded() ? LEVEL.get() : 2; }
    static int height() { return (level() == 2 ? 3 * (H + 2) + 8 : 0) + (level() > 0 || Loop.on ? 24 : 0); }

    /** Играет ли этот барабан на такой установке. */
    private static boolean has(boolean big, int kind) { return big || DrumKit.fit(kind) == kind; }

    private static String name(String key) { return key.length() == 1 ? key : Component.translatable("key.soundgarden." + key).getString(); }

    static void hud(GuiGraphics g, Minecraft mc) {
        if (!(mc.player.getVehicle() instanceof DrumKit kit)) return;
        if (level() > 0 && mc.options.getCameraType().isFirstPerson()) {       // что под прицелом
            String n = Component.translatable("drum.soundgarden." + Jam.aimed).getString();
            int x = (Jam.wide() - mc.font.width(n)) / 2, y = Jam.high() / 2 + 9;
            g.fill(x - 3, y - 2, x + mc.font.width(n) + 3, y + 9, 0x80241A1E);
            g.drawString(mc.font, n, x, y, now(kit) ? 0xFFFFFFFF : AMBER, false);
        }
        if (level() > 0 || Loop.on) loop(g, mc, 6 + (level() == 2 ? 3 * (H + 2) + 8 : 0));
        if (level() < 2) return;
        float fit = Math.min(1, (Jam.wide() - 12F) / (WIDE + 8));
        DeskBlockEntity amp = Band.desk(mc.player.position());
        boolean song = Show.ahead(amp, AHEAD, NEXT);
        long now = Util.getMillis();
        Font f = mc.font;
        PoseStack p = g.pose();
        p.pushPose();
        p.translate(Jam.wide() / 2F, 6, 0);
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
            String n = Component.translatable("drum.soundgarden." + c.kind).getString();
            p.pushPose();
            p.translate(x + w - 2, y + H - 7, 0);
            p.scale(0.5F, 0.5F, 1);
            g.drawString(f, n, -f.width(n), 0, INK, false);
            p.popPose();
        }
        p.popPose();
    }

    private static boolean now(DrumKit kit) { return Util.getMillis() - kit.struck[Jam.aimed] < 110; }

    /** Барабанный круг: восемь восьмых такта, янтарная черта — бочка (две — двойной удар), светлая — малый; рамка бежит по такту. */
    private static void loop(GuiGraphics g, Minecraft mc, int y) {
        DeskBlockEntity amp = Band.desk(mc.player.position());
        Font f = mc.font;
        int cell = 20, count = Loop.countdown(amp);
        String n = count > 0 ? Component.translatable("loop.soundgarden.count", count).getString() : Loop.recording() ? Component.translatable("loop.soundgarden.rec").getString()
            : Component.translatable("loop.soundgarden." + Loop.name()).getString() + (Show.step(amp) > 0 ? "" : " · " + Component.translatable("mode.soundgarden.tempo", Groove.tempo).getString().toLowerCase(java.util.Locale.ROOT));
        int w = cell * 8 + 8 + f.width(n), x = (Jam.wide() - w) / 2, at = Loop.on ? (int) Math.floorMod((long) Math.floor(Loop.place(amp)), Loop.STEPS) : -1, bar = at < 0 ? 0 : at / 16 * 16;
        g.fill(x - 4, y - 2, x + w + 4, y + 19, Loop.recording() ? 0xC0601820 : BG);
        for (int i = 0; i < 8; i++) {
            int a = x + i * cell;
            boolean here = at >= 0 && at % 16 / 2 == i;
            g.fill(a, y, a + cell - 2, y + 17, here ? 0xFFF5E9CE : 0x50F5E9CE);
            g.fill(a + 1, y + 1, a + cell - 3, y + 16, here ? 0xFF5A464A : 0xFF33262A);
            for (int k = 0; k < 2; k++) if (Loop.on) {
                int s = Loop.steps[bar + i * 2 + k], b = a + 3 + k * 7;
                if ((s >> Hit.KICK & 1) != 0) g.fill(b, y + 11, b + 5, y + 15, AMBER);
                if ((s >> Hit.SNARE & 1) != 0) g.fill(b, y + 7, b + 5, y + 10, CREAM);
            }
            PoseStack p = g.pose();
            p.pushPose();
            p.translate(a + 3, y + 2, 0);
            p.scale(0.5F, 0.5F, 1);
            g.drawString(f, String.valueOf(i + 1), 0, 0, 0xFFBFAF98, false);
            p.popPose();
        }
        g.drawString(f, n, x + cell * 8 + 5, y + 5, Loop.on ? AMBER : 0xFFBFAF98, false);
    }

    /** Размер барабана на глаз, пиксели модели; 0 — взглядом в него не бьют. */
    private static float size(int kind) {
        return switch (kind) {
            case Hit.SNARE, Hit.HAT, Hit.CHINA -> 3.2F;
            case Hit.TOM1, Hit.TOM2, Hit.TOM4 -> 2.6F;
            case Hit.TOM3, Hit.CRASH, Hit.CRASH2, Hit.RIDE -> 3.8F;
            case Hit.SPLASH -> 2;
            default -> 0;
        };
    }

    /** В какой барабан смотрит игрок: ближайший к прицелу. Чуть-чуть держится за прежний, чтобы на стыке не дрожало. */
    static int aim(Minecraft mc, int last) {
        if (!(mc.player.getVehicle() instanceof DrumKit kit)) return last;
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(false), turn = (180 - kit.getViewYRot(pt)) * net.minecraft.util.Mth.DEG_TO_RAD;
        net.minecraft.world.phys.Vec3 eye = mc.player.getEyePosition(pt).subtract(kit.getPosition(pt)), look = mc.player.getViewVector(pt);
        double sin = Math.sin(turn), cos = Math.cos(turn), best = 1e9;
        int out = last;
        for (int k = 0; k < Hit.DRUM_KINDS; k++) {
            float r = size(k);
            float[] p = r == 0 || !has(kit.big(), k) ? null : PlayState.point(kit.big(), k);
            if (p == null) continue;
            double x = p[0] / 16, y = p[1] / 16, z = (p[2] + (kit.big() ? 4.25 : 3)) / 16;
            net.minecraft.world.phys.Vec3 to = new net.minecraft.world.phys.Vec3(x * cos + z * sin, y, z * cos - x * sin).subtract(eye);
            double off = Math.acos(Math.max(-1, Math.min(1, to.normalize().dot(look)))) - Math.atan(r / 16 / to.length()) - (k == last ? 0.035 : 0);
            if (off < best) {
                best = off;
                out = k;
            }
        }
        return out;
    }

    /** Буквы на самих барабанах; оси установки, пиксели модели. */
    static void letters(DrumKit kit, float turn, PoseStack pose, MultiBufferSource buf) {
        Minecraft mc = Minecraft.getInstance();
        if (level() == 0 || kit.getFirstPassenger() != mc.player || !mc.options.getCameraType().isFirstPerson() || mc.options.hideGui) return;
        boolean song = Show.ahead(Band.desk(mc.player.position()), AHEAD, NEXT);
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
            boolean aimed = c.kind == Jam.aimed;
            float k = 0.0105F * (1 + 0.45F * soon) * (aimed ? 1.4F : 1);
            pose.scale(k, -k, k);
            mc.font.drawInBatch8xOutline(Component.literal(s).getVisualOrderText(), -mc.font.width(s) / 2F, -4, hit ? AMBER : aimed && soon == 0 ? 0xFFFFD98A : soon > 0 ? 0xFFA6F08C : CREAM, DARK, pose.last().pose(), buf, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
    }

    private DrumHints() {}
}
