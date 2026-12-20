package com.cash.client;

import com.cash.block.AtmBlock;
import com.cash.block.AtmBlockEntity;
import com.cash.block.AtmGeo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * Живой экран банкомата: пока у него стоит свой игрок, кадр интерфейса натягивается на стекло модели (поверх картинки
 * «вставьте карту»). Остальные банкоматы ничего не рисуют — их экран в покое запечён в модель и анимирован текстурой.
 */
public class AtmRenderer implements BlockEntityRenderer<AtmBlockEntity> {
    public AtmRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(AtmBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var bp = be.getBlockPos();
        boolean live = AtmView.showing(bp) && AtmLayer.ready();
        boolean fx = AtmFx.at(bp);
        if (!live && !fx) return;
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof AtmBlock)) return;
        Direction facing = state.getValue(AtmBlock.FACING);
        int times = Math.floorMod(facing.get2DDataValue() - Direction.NORTH.get2DDataValue(), 4);
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-90F * times));
        pose.translate(-0.5F, 0, -0.5F);
        if (fx) effects(be, pose, buffers, light);
        if (live) {
            pose.pushPose();
            pose.translate(0, AtmGeo.OY / 16F, AtmGeo.OZ / 16F);
            pose.mulPose(Axis.XP.rotationDegrees(AtmGeo.TILT));
            pose.translate(0, -AtmGeo.OY / 16F, -AtmGeo.OZ / 16F);
            float x0 = AtmGeo.GX0 / 16F, x1 = AtmGeo.GX1 / 16F;
            float y0 = (AtmGeo.OY + AtmGeo.GT0) / 16F, y1 = (AtmGeo.OY + AtmGeo.GT1) / 16F, z = (AtmGeo.OZ + AtmGeo.GZ - 0.012F) / 16F;
            quad(buffers.getBuffer(RenderType.text(AtmLayer.ID)), pose.last().pose(), LightTexture.FULL_BRIGHT, x0, x1, y0, y1, z);
            pose.popPose();
        }
        pose.popPose();
    }

    /** Лицом на север (к -z); зритель видит x1 слева. У буфера кадра строки снизу вверх — v переставлены. */
    private static void quad(VertexConsumer vc, Matrix4f m, int light, float x0, float x1, float y0, float y1, float z) {
        vc.addVertex(m, x1, y1, z).setColor(255, 255, 255, 255).setUv(0, 1).setLight(light);
        vc.addVertex(m, x0, y1, z).setColor(255, 255, 255, 255).setUv(1, 1).setLight(light);
        vc.addVertex(m, x0, y0, z).setColor(255, 255, 255, 255).setUv(1, 0).setLight(light);
        vc.addVertex(m, x1, y0, z).setColor(255, 255, 255, 255).setUv(0, 0).setLight(light);
    }

    private static void effects(AtmBlockEntity be, PoseStack pose, MultiBufferSource buffers, int light) {
        var ir = Minecraft.getInstance().getItemRenderer();
        float c = AtmFx.cardOut();
        if (c >= 0) {                                                 // карта лежит плашмя и уходит в щель картридера (+z)
            pose.pushPose();
            float zc = AtmGeo.READER_Z - 0.4F + 0.97F - c * 1.9F;
            pose.translate(AtmGeo.READER_X / 16F, AtmGeo.READER_Y / 16F, zc / 16F);
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.scale(0.36F, 0.36F, 0.36F);
            ir.renderStatic(AtmFx.card, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buffers, be.getLevel(), 0);
            pose.popPose();
        }
        float b = AtmFx.cashOut();
        if (b > 0) {                                                  // купюра высовывается из щели выдачи (-z)
            pose.pushPose();
            float zc = AtmGeo.CASH_Z + 1.06F - b * 2.2F;
            pose.translate(AtmGeo.CASH_X / 16F, AtmGeo.CASH_Y / 16F, zc / 16F);
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.scale(0.33F, 0.33F, 0.33F);
            ir.renderStatic(AtmFx.bill, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buffers, be.getLevel(), 0);
            pose.popPose();
        }
    }

    @Override
    public boolean shouldRenderOffScreen(AtmBlockEntity be) {
        return true;                                                  // экран в верхней половине: не терять его, когда нижний блок вне кадра
    }

    @Override
    public AABB getRenderBoundingBox(AtmBlockEntity be) {
        var p = be.getBlockPos();
        return new AABB(p.getX(), p.getY(), p.getZ(), p.getX() + 1, p.getY() + 2, p.getZ() + 1);
    }
}
