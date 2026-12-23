package com.zanked.dancearcade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.item.FidgetToyItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class FidgetItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final ResourceLocation FIDGET_ATLAS = ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "textures/item/fidget_atlas.png");

    public FidgetItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (!(stack.getItem() instanceof FidgetToyItem fItem)) return;

        Minecraft mc = Minecraft.getInstance();
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(true);
        float time = mc.level != null ? (mc.level.getGameTime() + pt) : 0f;

        float squish = 0.0f;
        float flip = 0.0f;
        boolean inHand = ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;

        if (inHand && mc.player != null) {
            boolean isLeft = (ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND);
            InteractionHand hand = isLeft ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            if (mc.player.getItemInHand(hand) == stack || mc.player.getItemInHand(hand).is(fItem)) {
                squish = FidgetAnimState.getSquish(hand, pt);
                flip = FidgetAnimState.getFlip(hand, pt);
            }
        }

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(FIDGET_ATLAS));

        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);

        switch (fItem.fidgetType) {
            case MESH_SLIME -> renderMeshSlime(poseStack, buffer, vc, packedLight, packedOverlay, squish, time);
            case POP_IT -> renderPopIt(poseStack, vc, packedLight, packedOverlay, stack, squish, flip);
            case TABA_PAW -> renderTabaPaw(poseStack, buffer, vc, packedLight, packedOverlay, squish, time);
            case BUTTER_SQUISHY -> renderButterSquishy(poseStack, vc, packedLight, packedOverlay, squish);
            case CHOCOLATE_SQUISHY -> renderChocolateSquishy(poseStack, vc, packedLight, packedOverlay, squish);
        }

        poseStack.popPose();
    }

    private void renderMeshSlime(PoseStack poseStack, MultiBufferSource buffer, VertexConsumer vc, int light, int overlay, float squish, float time) {
        float sY = 1.0f - squish * 0.24f;
        float sXZ = 1.0f + squish * 0.16f;
        float wobble = squish * Mth.sin(time * 1.4f) * 4.5f;

        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(wobble));
        poseStack.scale(sXZ, sY, sXZ);
        FidgetLowPolyMesh.renderPart(FidgetLowPolyMesh.MESH_BALL, vc, poseStack.last(), light, overlay);

        float bulge = Mth.clamp(squish, 0.0f, 1.25f);
        if (bulge > 0.03f) {
            VertexConsumer vcJelly = buffer.getBuffer(RenderType.entityTranslucentCull(FIDGET_ATLAS));
            for (int i = 0; i < FidgetLowPolyMesh.SLIME_BULGE_POS.length; i++) {
                float[] bp = FidgetLowPolyMesh.SLIME_BULGE_POS[i];
                float phase = 0.85f + 0.22f * Mth.sin(time * 0.7f + i * 1.3f);
                float bScale = bulge * phase;
                float push = 0.82f + bulge * 0.24f;
                poseStack.pushPose();
                poseStack.translate(bp[0] * push, bp[1] * push, bp[2] * push);
                poseStack.scale(bScale, bScale, bScale);
                FidgetLowPolyMesh.renderPart(FidgetLowPolyMesh.SLIME_BULGE, vcJelly, poseStack.last(), light, overlay);
                poseStack.popPose();
            }
        }
        poseStack.popPose();
    }

    private void renderPopIt(PoseStack poseStack, VertexConsumer vc, int light, int overlay, ItemStack stack, float squish, float flip) {
        int mask = stack.getOrDefault(DanceArcadeMod.POP_MASK.get(), 0);

        poseStack.pushPose();
        poseStack.translate(0.0, -squish * 0.045, 0.0);
        poseStack.mulPose(Axis.XP.rotationDegrees(squish * 8.0f + flip * 180.0f));
        float s = 1.0f + squish * 0.04f;
        poseStack.scale(s, 1.0f - squish * 0.08f, s);

        FidgetLowPolyMesh.renderPart(FidgetLowPolyMesh.POPIT_TRAY, vc, poseStack.last(), light, overlay);

        for (int i = 0; i < 16; i++) {
            int row = i / 4;
            boolean popped = (mask & (1 << i)) != 0;
            float bx = FidgetLowPolyMesh.POPIT_BUBBLE_XZ[i][0];
            float bz = FidgetLowPolyMesh.POPIT_BUBBLE_XZ[i][1];
            poseStack.pushPose();
            poseStack.translate(bx, 0.0, bz);
            FidgetLowPolyMesh.Quad[] dome = popped ? FidgetLowPolyMesh.POPIT_DOME_DOWN[row] : FidgetLowPolyMesh.POPIT_DOME_UP[row];
            FidgetLowPolyMesh.renderPart(dome, vc, poseStack.last(), light, overlay);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    private void renderTabaPaw(PoseStack poseStack, MultiBufferSource buffer, VertexConsumer vc, int light, int overlay, float squish, float time) {
        float sY = 1.0f - squish * 0.34f;
        float sX = 1.0f + squish * 0.18f;
        float sZ = 1.0f + squish * 0.16f;
        float jiggle = squish * Mth.sin(time * 1.6f) * 6.0f;

        poseStack.pushPose();
        poseStack.translate(0.0, -squish * 0.03, 0.0);
        poseStack.mulPose(Axis.ZP.rotationDegrees(jiggle));
        poseStack.mulPose(Axis.XP.rotationDegrees(squish * 10.0f));
        poseStack.scale(sX, sY, sZ);
        FidgetLowPolyMesh.renderPart(FidgetLowPolyMesh.TABA_PAW, vc, poseStack.last(), light, overlay);
        VertexConsumer vcJelly = buffer.getBuffer(RenderType.entityTranslucentCull(FIDGET_ATLAS));
        FidgetLowPolyMesh.renderPart(FidgetLowPolyMesh.TABA_PAW_PADS, vcJelly, poseStack.last(), light, overlay);
        poseStack.popPose();
    }

    private void renderChocolateSquishy(PoseStack poseStack, VertexConsumer vc, int light, int overlay, float squish) {
        float sq = Mth.clamp(squish, 0.0f, 1.15f);
        poseStack.pushPose();
        poseStack.translate(0.0, -sq * 0.020, 0.0);
        poseStack.mulPose(Axis.XP.rotationDegrees(sq * 7.0f));
        FidgetLowPolyMesh.renderChocolateSoftBody(sq, vc, poseStack.last(), light, overlay);
        poseStack.popPose();
    }

    private void renderButterSquishy(PoseStack poseStack, VertexConsumer vc, int light, int overlay, float squish) {
        float sq = Mth.clamp(squish, 0.0f, 1.15f);
        // Smooth, cozy slow-rising memory-foam squeeze: gentle palm dip + watertight thumb-dimple mesh!
        poseStack.pushPose();
        poseStack.translate(0.0, -sq * 0.022, 0.0);
        poseStack.mulPose(Axis.XP.rotationDegrees(sq * 6.5f));
        FidgetLowPolyMesh.renderButterSoftBody(sq, vc, poseStack.last(), light, overlay);
        poseStack.popPose();
    }
}
