package com.soundgarden.client;

import com.soundgarden.block.PodiumBlock;
import com.soundgarden.block.PodiumBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Ноты на пульте: слева — что играем, справа — строчки, по которым бежит музыка. */
final class PodiumRenderer implements BlockEntityRenderer<PodiumBlockEntity> {
    private static final int INK = 0xFF4A3A32, RED = 0xFFB04038, PALE = 0xFF9A8A74;

    PodiumRenderer(BlockEntityRendererProvider.Context c) {}

    @Override public int getViewDistance() { return 20; }

    @Override
    public void render(PodiumBlockEntity b, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        Font f = Minecraft.getInstance().font;
        boolean on = b.playing();
        int lit = on ? LightTexture.FULL_BRIGHT : light;
        pose.pushPose();
        pose.translate(0.5, 13.6 / 16, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-b.getBlockState().getValue(PodiumBlock.FACING).toYRot()));
        pose.translate(0, 0, 0.2F / 16);
        pose.mulPose(Axis.XP.rotationDegrees(-36));
        for (int side = -1; side <= 1; side += 2) {
            pose.pushPose();
            pose.translate(0, 0, 0.1F / 16);
            pose.mulPose(Axis.YP.rotationDegrees(-side * 5));
            pose.translate(side * 2.9F / 16, 3.4F / 16, 0.34F / 16);
            float k = 0.0062F;
            pose.scale(k, -k, k);
            if (side < 0) title(b, f, pose, buf, lit);
            else lines(b, f, pose, buf, lit, on);
            pose.popPose();
        }
        pose.popPose();
    }

    private static void text(Font f, FormattedCharSequence s, float y, int color, PoseStack pose, MultiBufferSource buf, int light) { f.drawInBatch(s, -f.width(s) / 2F, y, color, false, pose.last().pose(), buf, Font.DisplayMode.POLYGON_OFFSET, 0, light); }

    private static void title(PodiumBlockEntity b, Font f, PoseStack pose, MultiBufferSource buf, int light) {
        int w = 54;
        for (String s : b.now().getString().split(" ")) w = Math.max(w, f.width(s) + 1);   // длинное слово не рвём, а пишем всё помельче
        pose.pushPose();
        pose.translate(0, 29, 0);
        pose.scale(54F / w, 54F / w, 1);
        List<FormattedCharSequence> l = f.split(b.now(), w);
        int n = Math.min(5, l.size());
        float y = -n * 5;
        for (int i = 0; i < n; i++) text(f, l.get(i), y + i * 10, INK, pose, buf, light);
        pose.popPose();
        text(f, Component.literal((b.choice() + 1) + "/" + b.choices()).getVisualOrderText(), 61, PALE, pose, buf, light);
    }

    /** Пять строк нот; пока играет оркестр, ноты текущей доли краснеют. */
    private static void lines(PodiumBlockEntity b, Font f, PoseStack pose, MultiBufferSource buf, int light, boolean on) {
        double at = on ? Show.place(b) / 4 : -1;
        int seed = b.choice() * 31 + 7;
        for (int r = 0; r < 4; r++) {
            text(f, Component.literal("────").getVisualOrderText(), r * 14 + 3, 0xFFC4B69C, pose, buf, light);
            for (int i = 0; i < 4; i++) {
                int h = Math.floorMod(seed * (r * 4 + i + 3) * 7919, 97);
                boolean now = !Double.isNaN(at) && at >= 0 && Math.floorMod((int) Math.floor(at), 16) == r * 4 + i;
                pose.pushPose();
                pose.translate(-15 + i * 10, r * 14 + 1 - h % 4, 0.02F);
                text(f, Component.literal(h % 3 == 0 ? "♫" : "♪").getVisualOrderText(), 0, now ? RED : INK, pose, buf, light);
                pose.popPose();
            }
        }
        if (!on) text(f, Component.literal("▶").getVisualOrderText(), 60, Util.getMillis() / 700 % 2 == 0 ? RED : PALE, pose, buf, light);
    }
}
