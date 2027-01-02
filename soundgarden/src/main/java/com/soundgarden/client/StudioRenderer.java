package com.soundgarden.client;

import com.soundgarden.block.StudioBlock;
import com.soundgarden.block.StudioBlockEntity;
import com.soundgarden.music.Hit;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;

/** Огоньки портастудии: записанные дорожки светятся и моргают, когда звучат; красная кнопка горит, пока идёт запись. */
final class StudioRenderer implements BlockEntityRenderer<StudioBlockEntity> {
    /** Вишня, небо, мёд, сакура, мята — как полоски у дорожек. */
    private static final int[] COLOR = {0xFF6A5C, 0x92D0FF, 0xFFC85A, 0xFFA6C4, 0x9CF0D0};

    StudioRenderer(BlockEntityRendererProvider.Context c) {}

    @Override
    public void render(StudioBlockEntity b, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        boolean rec = Tape.recording(b);
        if (!b.any() && !rec) return;
        long now = Util.getMillis();
        Tape.Reel r = Tape.of(b);
        pose.pushPose();
        pose.translate(0.5, 3.05 / 16, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-b.getBlockState().getValue(StudioBlock.FACING).toYRot()));
        pose.mulPose(Axis.XP.rotationDegrees(11));
        pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
        for (int i = 0; i < Hit.TRACKS; i++) if (b.track(i).length > 0) {
            float hit = r == null ? 0 : Math.max(0, 1 - (now - r.blink[i]) / 160F), k = b.muted(i) ? 0.22F : r != null && r.turning() ? 0.72F + 0.28F * hit : 0.55F;
            dot(pose, buf, (float) StudioBlock.PADS[i], 1.02F, 1.9F, 0.19F + 0.05F * hit, shade(COLOR[i], k));
        }
        if (rec) dot(pose, buf, -4.45F, 1.5F, 2.9F, 0.24F, now / 400 % 2 == 0 ? 0xFFFF5040 : 0xFF90281E);
        pose.popPose();
    }

    private static int shade(int c, float k) { return 0xFF000000 | (int) ((c >> 16 & 255) * k) << 16 | (int) ((c >> 8 & 255) * k) << 8 | (int) ((c & 255) * k); }

    private static void dot(PoseStack pose, MultiBufferSource buf, float x, float y, float z, float size, int color) {
        Font f = Minecraft.getInstance().font;
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.scale(size, -size, size);
        f.drawInBatch(Component.literal("\u25CF"), -f.width("\u25CF") / 2F + 0.5F, -4, color, false, pose.last().pose(), buf, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    @Override public int getViewDistance() { return 32; }
}
