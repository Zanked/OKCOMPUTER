package com.zanked.dancearcade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.item.DessertSquishyItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class DessertSquishyRenderer extends BlockEntityWithoutLevelRenderer {
    public static final ResourceLocation DESSERT_ATLAS = ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "textures/item/dessert_squishy_atlas.png");

    public DessertSquishyRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        if (!(stack.getItem() instanceof DessertSquishyItem item)) return;
        Minecraft mc = Minecraft.getInstance();
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(true);

        boolean inHand = ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        boolean isLeft = (ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND);
        InteractionHand hand = isLeft ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        boolean anim = inHand && mc.player != null && (mc.player.getItemInHand(hand) == stack || mc.player.getItemInHand(hand).is(stack.getItem()));
        float sq = anim ? RetroToysAnimState.getDessertSquish(hand, pt) : 0f;

        VertexConsumer vc = buf.getBuffer(RenderType.entityCutout(DESSERT_ATLAS));

        ps.pushPose();
        ps.translate(0.5, 0.5, 0.5);
        // Show off the embossed OREO face, plump Macaron dome & 3D Cheese holes clearly in hand & GUI!
        if (item.dessertType == DessertSquishyItem.DessertType.OREO) {
            ps.mulPose(Axis.XP.rotationDegrees(32f + sq * 6f));
            ps.mulPose(Axis.YP.rotationDegrees(6f));
        } else if (item.dessertType == DessertSquishyItem.DessertType.CHEESE) {
            ps.mulPose(Axis.XP.rotationDegrees(18f + sq * 6f));
            ps.mulPose(Axis.YP.rotationDegrees(28f));
        } else {
            ps.mulPose(Axis.XP.rotationDegrees(24f + sq * 8f));
            ps.mulPose(Axis.YP.rotationDegrees(18f));
        }

        switch (item.dessertType) {
            case MACARON_VANILLA, MACARON_MATCHA, MACARON_STRAWBERRY -> {
                int v = item.dessertType.id;
                float sY = 1.0f - sq * 0.34f;
                float sXZ = 1.0f + sq * 0.14f;
                // Bottom & top shells press inward while center cream bulges out deliciously!
                ps.pushPose();
                ps.scale(sXZ, sY, sXZ);
                DessertSquishyMesh.renderPart(DessertSquishyMesh.MACARON_BOTTOM[v], vc, ps.last(), light, overlay);
                DessertSquishyMesh.renderPart(DessertSquishyMesh.MACARON_TOP[v], vc, ps.last(), light, overlay);
                ps.popPose();

                ps.pushPose();
                float creamXZ = 1.0f + sq * 0.24f;
                ps.scale(creamXZ, sY, creamXZ);
                DessertSquishyMesh.renderPart(DessertSquishyMesh.MACARON_CREAM[v], vc, ps.last(), light, overlay);
                ps.popPose();
            }
            case OREO -> {
                float sY = 1.0f - sq * 0.30f;
                float sXZ = 1.0f + sq * 0.10f;
                ps.pushPose();
                ps.scale(sXZ, sY, sXZ);
                DessertSquishyMesh.renderPart(DessertSquishyMesh.OREO_BOTTOM, vc, ps.last(), light, overlay);
                DessertSquishyMesh.renderPart(DessertSquishyMesh.OREO_TOP, vc, ps.last(), light, overlay);
                ps.popPose();

                ps.pushPose();
                float creamXZ = 1.0f + sq * 0.22f;
                ps.scale(creamXZ, sY, creamXZ);
                DessertSquishyMesh.renderPart(DessertSquishyMesh.OREO_CREAM, vc, ps.last(), light, overlay);
                ps.popPose();
            }
            case CHEESE -> {
                float sY = 1.0f - sq * 0.36f;
                float sXZ = 1.0f + sq * 0.22f;
                ps.translate(0.0, -sq * 0.045, 0.0);
                ps.scale(sXZ, sY, sXZ);
                DessertSquishyMesh.renderPart(DessertSquishyMesh.CHEESE_CUBE, vc, ps.last(), light, overlay);
            }
        }
        ps.popPose();
    }
}
