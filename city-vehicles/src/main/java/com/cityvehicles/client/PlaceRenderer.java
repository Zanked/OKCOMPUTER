package com.cityvehicles.client;

import com.cityvehicles.block.PlaceSignBlock;
import com.cityvehicles.block.PlaceSignBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

/** Название места на табличке с двух сторон. */
public final class PlaceRenderer implements BlockEntityRenderer<PlaceSignBlockEntity> {
    private static final float K = 0.024F, WIDE = 0.92F / K;
    private final Font font;

    public PlaceRenderer(BlockEntityRendererProvider.Context ctx) { font = ctx.getFont(); }

    @Override
    public void render(PlaceSignBlockEntity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        String t = be.name();
        if (t.isEmpty()) return;
        int l = be.getLevel() == null ? light : LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above());
        float w = font.width(t), k = Math.min(1F, WIDE / Math.max(1F, w));
        pose.pushPose();
        pose.translate(0.5F, 33F / 32, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-be.getBlockState().getValue(PlaceSignBlock.FACING).toYRot()));
        for (int i = 0; i < 2; i++) {
            pose.pushPose();
            if (i == 1) pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.translate(0, 0, 0.040F);
            pose.scale(K * k, -K * k, K);
            font.drawInBatch(t, -w / 2, -3.5F, 0xFF3A3448, false, pose.last().pose(), buf, Font.DisplayMode.NORMAL, 0, l);
            pose.popPose();
        }
        pose.popPose();
    }

    @Override public int getViewDistance() { return 40; }
    @Override public AABB getRenderBoundingBox(PlaceSignBlockEntity be) { return new AABB(be.getBlockPos()).expandTowards(0, 1, 0); }
}
