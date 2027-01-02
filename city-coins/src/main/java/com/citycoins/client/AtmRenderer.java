package com.citycoins.client;

import com.citycoins.block.AtmBlock;
import com.citycoins.block.AtmBlockEntity;
import com.citycoins.block.AtmGeo;
import com.citycoins.client.mesh.CashMesh;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Живой экран банкомата: пока у него стоит свой игрок, кадр интерфейса натягивается на стекло модели, карта въезжает в щель,
 * а купюры выезжают. Остальные банкоматы здесь ничего не рисуют: корпус и экран в покое запечены в чанк.
 */
public class AtmRenderer implements BlockEntityRenderer<AtmBlockEntity> {
    /** Единица модели банкомата в блоках (в ней же числа ниже). */
    private static final float U = AtmGeo.UNIT / 16F;
    /** Во сколько раз карта и купюра в автомате меньше, чем предмет в руке. */
    private static final float CARD_S = 0.46F, BILL_S = 0.37F, CARD_HALF = 2.49F, BILL_HALF = 2.59F;

    public AtmRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public boolean shouldRender(AtmBlockEntity be, Vec3 camera) {
        return AtmView.showing(be.getBlockPos()) || AtmFx.at(be.getBlockPos());
    }

    @Override
    public void render(AtmBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var bp = be.getBlockPos();
        boolean live = AtmView.showing(bp) && AtmLayer.ready(), fx = AtmFx.at(bp);
        BlockState state = be.getBlockState();
        if (!live && !fx || !(state.getBlock() instanceof AtmBlock)) return;
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(AtmBlock.FACING).toYRot()));   // лицо модели — к +z
        if (fx) effects(pose, buffers, light);
        if (live) {
            float x = AtmGeo.HALF_W * U, y0 = AtmGeo.Y0 * U, y1 = (AtmGeo.Y0 + AtmGeo.H) * U, z = 0.34F * U;
            pose.translate(0, AtmGeo.BASE_Y * U, AtmGeo.BASE_Z * U);
            pose.mulPose(Axis.XP.rotationDegrees(-AtmGeo.TILT));
            quad(buffers.getBuffer(RenderType.text(AtmLayer.ID)), pose.last().pose(), -x, x, y0, y1, z);
        }
        pose.popPose();
    }

    /** Экран лицом к +z, обход против часовой; у буфера кадра строки идут снизу вверх. */
    private static void quad(VertexConsumer vc, Matrix4f m, float x0, float x1, float y0, float y1, float z) {
        vc.addVertex(m, x0, y0, z).setColor(255, 255, 255, 255).setUv(0, 0).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(m, x1, y0, z).setColor(255, 255, 255, 255).setUv(1, 0).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(m, x1, y1, z).setColor(255, 255, 255, 255).setUv(1, 1).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(m, x0, y1, z).setColor(255, 255, 255, 255).setUv(0, 1).setLight(LightTexture.FULL_BRIGHT);
    }

    private static void effects(PoseStack pose, MultiBufferSource buffers, int light) {
        TextureAtlasSprite tex = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(CashMesh.TEXTURE);
        float c = AtmFx.cardOut(), b = AtmFx.cashOut();
        if (c >= 0) {                                                 // карта лежит в щели панели и уходит внутрь
            pose.pushPose();
            pose.translate(5.1F * U, 33.6F * U, 8.35F * U);
            pose.mulPose(Axis.XP.rotationDegrees(-102.4F));
            pose.translate(0, (CARD_HALF - 0.4F - (2 * CARD_HALF - 1F) * c) * U, 0);
            item(AtmFx.card, CARD_S, pose, buffers, tex, light);
            pose.popPose();
        }
        if (b > 0) {                                                  // купюры выезжают из щели веером над полочкой
            var bills = AtmFx.bills;
            for (int i = 0; i < bills.size(); i++) {
                float out = Math.min(1F, b * 1.25F - (bills.size() - 1 - i) * 0.12F);
                if (out <= 0) continue;
                pose.pushPose();
                pose.translate((5.6F + (i - 1) * 0.12F) * U, (38.5F + i * 0.35F) * U, 8.2F * U);
                pose.mulPose(Axis.XP.rotationDegrees(-81F));
                pose.mulPose(Axis.ZP.rotationDegrees((i - 1) * 1.5F));
                pose.translate(0, (BILL_HALF + 0.3F - out * (4.6F - i * 0.7F)) * U, 0);
                item(bills.get(i), BILL_S, pose, buffers, tex, light);
                pose.popPose();
            }
        }
    }

    private static void item(ItemStack stack, float s, PoseStack pose, MultiBufferSource buffers, TextureAtlasSprite tex, int light) {
        pose.scale(s, s, s);
        pose.translate(0, -0.5F, 0);                                  // у предметов середина на высоте полблока
        CashMesh.get(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath())
                .draw(pose.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), tex, light, OverlayTexture.NO_OVERLAY);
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
