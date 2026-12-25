package com.cash.client;

import com.cash.block.VendingBlock;
import com.cash.block.VendingBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Товар падает с полки в лоток. Сам автомат запечён в чанк, поэтому, пока никто ничего не купил, здесь нет никакой работы. */
public class VendingRenderer implements BlockEntityRenderer<VendingBlockEntity> {
    /** Единица модели автомата в блоках. */
    private static final float U = 1F / 32F;

    public VendingRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public boolean shouldRender(VendingBlockEntity be, Vec3 camera) {
        return VendFx.any(be.getBlockPos()) && BlockEntityRenderer.super.shouldRender(be, camera);
    }

    @Override
    public void render(VendingBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof VendingBlock) || !VendFx.any(be.getBlockPos())) return;
        var items = Minecraft.getInstance().getItemRenderer();
        List<VendFx.Fall> all = VendFx.all();
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(VendingBlock.FACING).toYRot()));
        for (VendFx.Fall f : all) {
            if (!f.pos().equals(be.getBlockPos())) continue;
            // на полке четыре места, и товары меню идут по четыре в ряд: сверху вниз, как на витрине
            float x = -15.8F + (f.index() & 3) * 6.7F, top = 13F + (3 - Math.min(3, f.index() >> 2)) * 11F + 4F;
            for (int i = 0; i < f.count(); i++) {
                float t = (VendFx.since(f) - i * VendFx.GAP) / VendFx.FALL;
                if (t <= 0 || t >= 1) continue;
                float y = top + (14.4F - top) * t * t;
                pose.pushPose();
                pose.translate((x + i % 2 * 0.8F) * U, y * U, 10F * U);
                pose.mulPose(Axis.ZP.rotationDegrees(t * 90F + i * 30F));
                pose.scale(0.15F, 0.15F, 0.08F);
                items.renderStatic(f.stack(), ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, be.getLevel(), i);
                pose.popPose();
            }
        }
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(VendingBlockEntity be) {
        return VendFx.any(be.getBlockPos());
    }

    @Override
    public AABB getRenderBoundingBox(VendingBlockEntity be) {
        var p = be.getBlockPos();
        return new AABB(p.getX() - 0.3, p.getY(), p.getZ() - 0.3, p.getX() + 1.3, p.getY() + 2.4, p.getZ() + 1.3);
    }
}
