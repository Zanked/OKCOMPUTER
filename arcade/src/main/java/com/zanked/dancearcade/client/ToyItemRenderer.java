package com.zanked.dancearcade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.item.BubbleWandItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class ToyItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final ResourceLocation WAND_ATLAS = ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "textures/item/bubble_wand_atlas.png");

    public ToyItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (!(stack.getItem() instanceof BubbleWandItem wand)) return;

        Minecraft mc = Minecraft.getInstance();
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(true);
        float time = mc.level != null ? (mc.level.getGameTime() + pt) : 0f;

        boolean inHand = ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        boolean isLeft = (ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND);
        InteractionHand hand = isLeft ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        float lift = inHand ? ToyAnimState.getWandLift(hand, pt) : 0f;

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(WAND_ATLAS));
        poseStack.pushPose();
        poseStack.translate(0.5, 0.45 + lift * 0.10, 0.5);
        if (lift > 0.01f) {
            float bob = Mth.sin(time * 0.55f) * 6.0f * lift;
            poseStack.mulPose(Axis.ZP.rotationDegrees(bob));
            poseStack.mulPose(Axis.XP.rotationDegrees(-lift * 22.0f));
        }
        int v = Math.floorMod(wand.variant, ToyLowPolyMesh.BUBBLE_WANDS.length);
        ToyLowPolyMesh.renderPart(ToyLowPolyMesh.BUBBLE_WANDS[v], vc, poseStack.last(), packedLight, packedOverlay);
        poseStack.popPose();
    }
}
