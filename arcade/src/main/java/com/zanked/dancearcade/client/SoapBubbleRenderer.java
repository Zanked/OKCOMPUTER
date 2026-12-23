package com.zanked.dancearcade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.entity.SoapBubbleEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class SoapBubbleRenderer extends EntityRenderer<SoapBubbleEntity> {
    /** Радиус пузыря в сетке, в блоках. */
    private static final float RADIUS = 20f / 64f;
    private static final org.joml.Vector3f UP = new org.joml.Vector3f(0f, 1f, 0f);
    private static final ArcMesh.Part BUBBLE = ArcMesh.get("toys").part("bubble");

    public SoapBubbleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0f;
    }

    @Override
    public ResourceLocation getTextureLocation(SoapBubbleEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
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

        poseStack.pushPose();
        poseStack.translate(0.0, 0.14, 0.0);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 2.2f));
        float k = 1f / RADIUS;
        poseStack.scale(sx * k, sy * k, sz * k);
        ArcMesh.drawToy(BUBBLE, poseStack.last(), buffer.getBuffer(Sheets.translucentCullBlockSheet()), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, r << 16 | g << 8 | b, UP, ArcMesh.Cull.NONE, null);
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }
}
