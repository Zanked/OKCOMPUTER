package com.zanked.dancearcade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.item.CottonCandyItem;
import com.zanked.dancearcade.item.GummyBearItem;
import com.zanked.dancearcade.item.SlimeJarItem;
import com.zanked.dancearcade.item.TamagotchiItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class SweetToysItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final ResourceLocation[] TAMA_ATLASES = {
            ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "textures/item/tamagotchi_atlas.png"),
            ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "textures/item/tamagotchi_pink_atlas.png"),
            ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "textures/item/tamagotchi_lavender_atlas.png"),
            ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "textures/item/tamagotchi_mint_atlas.png"),
            ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "textures/item/tamagotchi_yellow_atlas.png")
    };
    public static final ResourceLocation SWEET_ATLAS = ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "textures/item/sweet_toys_atlas.png");

    public SweetToysItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
        Minecraft mc = Minecraft.getInstance();
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(true);
        float time = mc.level != null ? (mc.level.getGameTime() + pt) : 0f;

        boolean inHand = ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        boolean isLeft = (ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND);
        InteractionHand hand = isLeft ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;

        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);

        if (stack.getItem() instanceof TamagotchiItem tama) {
            renderTamagotchi(poseStack, buffer, packedLight, packedOverlay, stack, tama.variant, inHand, hand, time);
        } else if (stack.getItem() instanceof SlimeJarItem) {
            float open = inHand ? SweetToysAnimState.getSlimeOpen(hand, pt) : 0f;
            renderSlimeJar(poseStack, buffer, packedLight, packedOverlay, open, time);
        } else if (stack.getItem() instanceof GummyBearItem gb) {
            float squish = inHand ? SweetToysAnimState.getGummySquish(hand, pt) : 0f;
            renderGummyBear(poseStack, buffer, packedLight, packedOverlay, gb.variant, squish, time);
        } else if (stack.getItem() instanceof CottonCandyItem cc) {
            renderCottonCandy(poseStack, buffer, packedLight, packedOverlay, cc.flavor);
        }

        poseStack.popPose();
    }

    private void renderTamagotchi(PoseStack poseStack, MultiBufferSource buffer, int light, int overlay, ItemStack stack, int variant, boolean inHand, InteractionHand hand, float time) {
        ResourceLocation atlas = TAMA_ATLASES[Math.floorMod(variant, TAMA_ATLASES.length)];
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(atlas));

        // Shell + Bezel + Keychain
        SweetToysMesh.renderPart(SweetToysMesh.TAMA_BODY, vc, poseStack.last(), light, overlay);

        // Live animated retro LCD screen!
        int frame = 0;
        if (inHand) {
            int forced = SweetToysAnimState.getTamaLcdPose(hand);
            if (forced >= 0) frame = forced;
            else frame = ((int) (time / 18.0f)) % 2;
        }
        SweetToysMesh.renderPart(SweetToysMesh.TAMA_LCD[frame], vc, poseStack.last(), LightTexture.FULL_BRIGHT, overlay);

        // 3 Independent Glossy Buttons (selected mode glows slightly; pressed button physically depresses!)
        int mode = TamagotchiItem.getMode(stack);
        int pressed = inHand ? SweetToysAnimState.getPressedTamaBtn(hand) : -1;
        for (int b = 0; b < 3; b++) {
            poseStack.pushPose();
            if (b == pressed) {
                poseStack.translate(0.0, 0.0, -0.015);
            }
            boolean highlight = (b == pressed) || (inHand && b == mode);
            SweetToysMesh.Quad[] q = highlight ? SweetToysMesh.TAMA_BTN_ACTIVE[b] : SweetToysMesh.TAMA_BTN_IDLE[b];
            SweetToysMesh.renderPart(q, vc, poseStack.last(), highlight ? LightTexture.FULL_BRIGHT : light, overlay);
            poseStack.popPose();
        }
    }

    private void renderSlimeJar(PoseStack poseStack, MultiBufferSource buffer, int light, int overlay, float open, float time) {
        // 1. Acquire solid buffer -> finish drawing solid lid completely BEFORE requesting translucent buffer!
        VertexConsumer vcSolid = buffer.getBuffer(RenderType.entityCutoutNoCull(SWEET_ATLAS));
        poseStack.pushPose();
        poseStack.translate(open * 0.10f, open * 0.12f, -open * 0.06f);
        poseStack.mulPose(Axis.ZP.rotationDegrees(-open * 34.0f));
        poseStack.mulPose(Axis.XP.rotationDegrees(-open * 18.0f));
        SweetToysMesh.renderPart(SweetToysMesh.SLIME_JAR_LID, vcSolid, poseStack.last(), light, overlay);
        poseStack.popPose();

        // 2. Now safely acquire translucent jelly buffer -> draw translucent jar & stretching slime!
        VertexConsumer vcJelly = buffer.getBuffer(RenderType.entityTranslucentCull(SWEET_ATLAS));
        float jarSquish = open * 0.06f * Mth.sin(time * 0.9f);
        poseStack.pushPose();
        poseStack.scale(1.0f + jarSquish, 1.0f - jarSquish, 1.0f + jarSquish);
        SweetToysMesh.renderPart(SweetToysMesh.SLIME_JAR_BASE, vcJelly, poseStack.last(), light, overlay);
        poseStack.popPose();

        if (open > 0.04f) {
            float stretch = open * (1.0f + 0.16f * Mth.sin(time * 0.85f));
            poseStack.pushPose();
            poseStack.translate(0.0, 0.02f + open * 0.075f, 0.0);
            poseStack.scale(0.85f + open * 0.18f, 0.40f + stretch * 0.88f, 0.85f + open * 0.18f);
            SweetToysMesh.renderPart(SweetToysMesh.SLIME_JAR_BLOB, vcJelly, poseStack.last(), LightTexture.FULL_BRIGHT, overlay);
            poseStack.popPose();
        }
    }

    private void renderGummyBear(PoseStack poseStack, MultiBufferSource buffer, int light, int overlay, int variant, float squish, float time) {
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentCull(SWEET_ATLAS));

        float sY = 1.0f - squish * 0.28f;
        float sXZ = 1.0f + squish * 0.18f;
        float jelly = squish * Mth.sin(time * 1.55f) * 8.0f;

        poseStack.pushPose();
        poseStack.translate(0.0, -squish * 0.025, 0.0);
        poseStack.mulPose(Axis.ZP.rotationDegrees(jelly));
        poseStack.scale(sXZ, sY, sXZ);
        SweetToysMesh.renderPart(SweetToysMesh.GUMMY_BEARS[Math.floorMod(variant, 4)], vc, poseStack.last(), light, overlay);
        poseStack.popPose();
    }

    private void renderCottonCandy(PoseStack poseStack, MultiBufferSource buffer, int light, int overlay, int flavor) {
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(SWEET_ATLAS));
        SweetToysMesh.renderPart(SweetToysMesh.COTTON_CANDY_STICK, vc, poseStack.last(), light, overlay);
        SweetToysMesh.renderPart(SweetToysMesh.COTTON_CANDY_PUFF[Math.floorMod(flavor, 4)], vc, poseStack.last(), light, overlay);
    }
}
