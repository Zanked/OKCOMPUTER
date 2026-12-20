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
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * Живой экран банкомата: пока у него стоит свой игрок, кадр интерфейса натягивается на стекло модели (поверх картинки
 * «вставьте карту»). Остальные банкоматы ничего не рисуют — их экран в покое запечён в модель и анимирован текстурой.
 */
public class AtmRenderer implements BlockEntityRenderer<AtmBlockEntity> {
    private static final float CARD_S = 0.24F;

    public AtmRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(AtmBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var bp = be.getBlockPos();
        boolean live = AtmView.showing(bp) && AtmLayer.ready();
        boolean fx = AtmFx.at(bp);
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof AtmBlock)) return;
        var camPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        boolean near = camPos.distanceToSqr(bp.getX() + 0.5, bp.getY() + 1.4, bp.getZ() + 0.5) < 48 * 48;
        if (!live && !fx && !near) return;
        Direction facing = state.getValue(AtmBlock.FACING);
        int times = Math.floorMod(facing.get2DDataValue() - Direction.NORTH.get2DDataValue(), 4);
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-90F * times));
        pose.translate(-0.5F, 0, -0.5F);
        if (fx) effects(be, pose, buffers, light);
        if (live || near) {
            pose.pushPose();
            pose.translate(0, AtmGeo.OY / 16F, AtmGeo.OZ / 16F);
            pose.mulPose(Axis.XP.rotationDegrees(AtmGeo.TILT));
            pose.translate(0, -AtmGeo.OY / 16F, -AtmGeo.OZ / 16F);
            float x0 = AtmGeo.GX0 / 16F, x1 = AtmGeo.GX1 / 16F;
            float y0 = (AtmGeo.OY + AtmGeo.GT0) / 16F, y1 = (AtmGeo.OY + AtmGeo.GT1) / 16F, z = (AtmGeo.OZ + AtmGeo.GZ - 0.012F) / 16F;
            if (live) {
                quad(buffers.getBuffer(RenderType.text(AtmLayer.ID)), pose.last().pose(), LightTexture.FULL_BRIGHT, x0, x1, y0, y1, z, 0, 1, 1, 0);
            } else {                                                  // экран в покое светится сам, а не темнеет вместе с миром
                TextureAtlasSprite sp = idle(state);
                quad(buffers.getBuffer(RenderType.text(InventoryMenu.BLOCK_ATLAS)), pose.last().pose(), LightTexture.FULL_BRIGHT, x0, x1, y0, y1, z,
                        sp.getU0(), sp.getU1(), sp.getV0(), sp.getV1());
            }
            pose.popPose();
        }
        pose.popPose();
    }

    private static final java.util.Map<net.minecraft.world.level.block.Block, ResourceLocation> IDLE = new java.util.HashMap<>();

    private static TextureAtlasSprite idle(BlockState state) {
        ResourceLocation id = IDLE.computeIfAbsent(state.getBlock(), b -> {
            ResourceLocation k = BuiltInRegistries.BLOCK.getKey(b);
            return ResourceLocation.fromNamespaceAndPath(k.getNamespace(), "block/" + k.getPath() + "_screen");
        });
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(id);
    }

    /**
     * Квад лицом на север (к -z), обход против часовой для зрителя — иначе его отсекает видеокарта. Зритель видит x1 слева:
     * uL/uR — u у левого/правого края, vT/vB — v сверху/снизу (у буфера кадра строки снизу вверх).
     */
    private static void quad(VertexConsumer vc, Matrix4f m, int light, float x0, float x1, float y0, float y1, float z, float uL, float uR, float vT, float vB) {
        vc.addVertex(m, x1, y0, z).setColor(255, 255, 255, 255).setUv(uL, vB).setLight(light);
        vc.addVertex(m, x0, y0, z).setColor(255, 255, 255, 255).setUv(uR, vB).setLight(light);
        vc.addVertex(m, x0, y1, z).setColor(255, 255, 255, 255).setUv(uR, vT).setLight(light);
        vc.addVertex(m, x1, y1, z).setColor(255, 255, 255, 255).setUv(uL, vT).setLight(light);
    }

    private static void effects(AtmBlockEntity be, PoseStack pose, MultiBufferSource buffers, int light) {
        var ir = Minecraft.getInstance().getItemRenderer();
        float c = AtmFx.cardOut();
        if (c >= 0) {                                                 // карта лежит плашмя и уходит в щель картридера (+z)
            pose.pushPose();
            // карта 8.56 x 5.4 px модели, в масштабе 0.24 — 2.05 x 1.3: уже щели (2.1). Вставлена — торчит 0.15 px.
            float half = 5.4F * CARD_S / 2;
            float zc = AtmGeo.READER_Z - 0.15F + half - c * 1.6F;
            pose.translate(AtmGeo.READER_X / 16F, AtmGeo.READER_Y / 16F, zc / 16F);
            pose.mulPose(Axis.XP.rotationDegrees(-90));                // лицом вверх, чипом наружу
            pose.scale(CARD_S, CARD_S, CARD_S);
            ir.renderStatic(AtmFx.card, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buffers, be.getLevel(), 0);
            pose.popPose();
        }
        float b = AtmFx.cashOut();
        if (b > 0) {                                                  // купюра высовывается из щели выдачи (-z)
            pose.pushPose();
            float zc = AtmGeo.CASH_Z + 1.06F - b * 2.2F;
            pose.translate(AtmGeo.CASH_X / 16F, AtmGeo.CASH_Y / 16F, zc / 16F);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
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
