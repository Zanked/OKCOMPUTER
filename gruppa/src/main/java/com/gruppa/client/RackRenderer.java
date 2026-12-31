package com.gruppa.client;

import com.gruppa.block.RackBlock;
import com.gruppa.block.RackBlockEntity;
import com.gruppa.item.InstrumentItem;
import com.gruppa.music.Hit;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;

/** Гитара на стойке, чуть откинута назад. */
final class RackRenderer implements BlockEntityRenderer<RackBlockEntity> {
    RackRenderer(BlockEntityRendererProvider.Context c) {}

    @Override
    public void render(RackBlockEntity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        if (be.get().isEmpty()) return;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-be.getBlockState().getValue(RackBlock.FACING).toYRot()));
        float y = InstrumentItem.kind(be.get()) == Hit.BASS ? 8.9F : 8.6F;
        pose.translate(0, y / 16, 3.4F / 16);
        pose.mulPose(Axis.XP.rotationDegrees(-11));
        pose.translate(0, Poses.MID * Poses.SCALE / 16, 0);
        Minecraft.getInstance().getItemRenderer().renderStatic(be.get(), ItemDisplayContext.NONE, light, overlay, pose, buf, be.getLevel(), 0);
        pose.popPose();
    }

    @Override public AABB getRenderBoundingBox(RackBlockEntity be) { return new AABB(be.getBlockPos()).inflate(0.5).expandTowards(0, 1.2, 0); }
}
