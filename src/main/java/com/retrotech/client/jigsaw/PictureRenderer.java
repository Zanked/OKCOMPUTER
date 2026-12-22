package com.retrotech.client.jigsaw;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.retrotech.RetroTech;
import com.retrotech.jigsaw.PictureEntity;
import com.retrotech.jigsaw.PictureItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Собранный пазл на стене и в руке: одна и та же рамка с картинкой ({@link WallArt}). */
public final class PictureRenderer extends EntityRenderer<PictureEntity> {
    private static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "textures/entity/picture_frame.png");

    public PictureRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public ResourceLocation getTextureLocation(PictureEntity e) {
        return TEX;
    }

    @Override
    public void render(PictureEntity e, float yaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-e.side().toYRot()));
        WallArt.render(e.picture(), pose, buffers, light, OverlayTexture.NO_OVERLAY, e.wide(), Math.sqrt(entityRenderDispatcher.distanceToSqr(e)));
        pose.popPose();
        super.render(e, yaw, pt, pose, buffers, light);
    }

    /** Предмет: та же картина размером с клетку. */
    public static final class Hand extends BlockEntityWithoutLevelRenderer {
        public Hand() {
            super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
        }

        @Override
        public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            pose.pushPose();
            pose.translate(0.5F, 0.5F, 0.5F);
            WallArt.render(PictureItem.get(stack), pose, buffers, light, overlay, 1, ctx == ItemDisplayContext.GUI ? 99 : 0);
            pose.popPose();
        }
    }
}
