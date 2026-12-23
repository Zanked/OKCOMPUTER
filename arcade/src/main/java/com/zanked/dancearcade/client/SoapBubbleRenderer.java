package com.zanked.dancearcade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.entity.SoapBubbleEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class SoapBubbleRenderer extends EntityRenderer<SoapBubbleEntity> {
    private static final ResourceLocation BUBBLE_TEX = ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "textures/entity/soap_bubble.png");

    public SoapBubbleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0f;
    }

    @Override
    public ResourceLocation getTextureLocation(SoapBubbleEntity entity) {
        return BUBBLE_TEX;
    }

    @Override
    public void render(SoapBubbleEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        float time = entity.tickCount + partialTick;
        float grow = Mth.clamp(time / 5.0f, 0.25f, 1.0f);
        float base = entity.getBubbleSize() * grow;

        // Organic jelly-like soap bubble wobble!
        float phase = time * 0.26f + entity.getId() * 1.7f;
        float sx = base * (1.0f + Mth.sin(phase) * 0.075f);
        float sy = base * (1.0f + Mth.cos(phase * 1.15f) * 0.075f);
        float sz = base * (1.0f - Mth.sin(phase * 0.9f) * 0.065f);

        // Iridescent pastel shimmer tint
        int tint = entity.getBubbleTint();
        float sh = 0.5f + 0.5f * Mth.sin(time * 0.16f + tint * 1.5f);
        int r = switch (tint) {
            case 0 -> 255;
            case 1 -> (int) Mth.lerp(sh, 190, 235);
            case 2 -> 255;
            default -> (int) Mth.lerp(sh, 195, 240);
        };
        int g = switch (tint) {
            case 0 -> (int) Mth.lerp(sh, 210, 245);
            case 1 -> 255;
            case 2 -> (int) Mth.lerp(sh, 238, 255);
            default -> (int) Mth.lerp(sh, 228, 255);
        };
        int b = switch (tint) {
            case 0 -> (int) Mth.lerp(sh, 238, 255);
            case 1 -> (int) Mth.lerp(sh, 235, 255);
            case 2 -> (int) Mth.lerp(sh, 200, 240);
            default -> 255;
        };

        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(BUBBLE_TEX));
        poseStack.pushPose();
        poseStack.translate(0.0, 0.14, 0.0);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 2.2f));
        poseStack.scale(sx, sy, sz);
        ToyLowPolyMesh.renderPartTinted(ToyLowPolyMesh.SOAP_BUBBLE, vc, poseStack.last(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, r, g, b, 215);
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }
}
