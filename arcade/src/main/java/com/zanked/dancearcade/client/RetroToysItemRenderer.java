package com.zanked.dancearcade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.item.CroissantSquishyItem;
import com.zanked.dancearcade.item.KeycapClickerItem;
import com.zanked.dancearcade.item.KineticSandItem;
import com.zanked.dancearcade.item.PlushieToyItem;
import com.zanked.dancearcade.item.WaterRingGameItem;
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

public class RetroToysItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final ResourceLocation RETRO_ATLAS = ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "textures/item/retro_toys_atlas.png");

    private static final ArcMesh.Part[] PLUSH = new ArcMesh.Part[9];
    static {
        for (int i = 0; i < PLUSH.length; i++) PLUSH[i] = ArcMesh.get("plush").part("plush" + i);
    }
    private VertexConsumer plushBuffer;

    private static final float[][] GUI_RING_POS = {
            {-0.068f, -0.005f,  12f},
            { 0.000f,  0.012f,  28f},
            {-0.095f, -0.036f, -18f},
            {-0.022f, -0.044f,  20f},
            { 0.032f, -0.040f, -14f},
            { 0.068f, -0.008f, -10f}
    };

    public RetroToysItemRenderer() {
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
        boolean animActive = inHand && mc.player != null && (mc.player.getItemInHand(hand) == stack || mc.player.getItemInHand(hand).is(stack.getItem()));

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutout(RETRO_ATLAS));

        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);

        if (stack.getItem() instanceof WaterRingGameItem) {
            renderWaterGame(poseStack, vc, packedLight, packedOverlay, animActive, hand, pt, time);
        } else if (stack.getItem() instanceof KineticSandItem) {
            float prog = animActive ? RetroToysAnimState.getSandSlice(hand, pt) : 0f;
            renderKineticSand(poseStack, vc, packedLight, packedOverlay, prog);
        } else if (stack.getItem() instanceof CroissantSquishyItem) {
            float sq = animActive ? RetroToysAnimState.getCroissantSquish(hand, pt) : 0f;
            renderCroissant(poseStack, vc, packedLight, packedOverlay, sq);
        } else if (stack.getItem() instanceof KeycapClickerItem kc) {
            renderKeycapClicker(poseStack, vc, packedLight, packedOverlay, kc.isBlack, animActive, hand, pt);
        } else if (stack.getItem() instanceof PlushieToyItem pl) {
            float sq = animActive ? RetroToysAnimState.getPlushSquish(hand, pt) : 0f;
            plushBuffer = buffer.getBuffer(RenderType.entityCutout(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS));
            renderPlushie(poseStack, vc, packedLight, packedOverlay, pl.variant, sq, time);
        }

        poseStack.popPose();
    }

    private void renderWaterGame(PoseStack ps, VertexConsumer vc, int light, int overlay, boolean anim, InteractionHand hand, float pt, float time) {
        RetroToysMesh.renderPart(RetroToysMesh.WATER_CONSOLE_BODY, vc, ps.last(), light, overlay);

        float btn = anim ? RetroToysAnimState.getWaterBtn(hand, pt) : 0f;
        ps.pushPose();
        ps.translate(0.0, 0.0, -btn * 0.015);
        RetroToysMesh.renderPart(RetroToysMesh.WATER_DPAD, vc, ps.last(), light, overlay);
        RetroToysMesh.renderPart(RetroToysMesh.WATER_ROUND_BTN, vc, ps.last(), light, overlay);
        ps.popPose();

        // 6 Colorful 3D Rings floating inside the water chamber!
        for (int i = 0; i < RetroToysAnimState.RING_COUNT; i++) {
            float rx = anim ? RetroToysAnimState.getRingX(i, pt) : GUI_RING_POS[i][0];
            float ry = anim ? RetroToysAnimState.getRingY(i, pt) : GUI_RING_POS[i][1];
            float tilt = anim ? RetroToysAnimState.getRingTilt(i, pt) : GUI_RING_POS[i][2];
            int col = RetroToysAnimState.RING_COLORS[i];

            ps.pushPose();
            // Centered in deep water chamber (zTank=-0.025 .. zf=+0.044): hooked rings sit squarely on peg z=+0.010f, free rings get subtle anti-flicker Z offsets!
            boolean hooked = anim && RetroToysAnimState.isRingHooked(i);
            float ringZ = hooked ? 0.010f : (0.010f + (i - 2.5f) * 0.0012f);
            ps.translate(rx, ry, ringZ);
            ps.mulPose(Axis.XP.rotationDegrees(18f));
            ps.mulPose(Axis.ZP.rotationDegrees(tilt));
            RetroToysMesh.renderPart(RetroToysMesh.WATER_RINGS[col], vc, ps.last(), LightTexture.FULL_BRIGHT, overlay);
            ps.popPose();
        }

        // Animated rising 3D bubbles on water jet burst!
        float burst = anim ? RetroToysAnimState.getBubbleBurst(pt) : 0f;
        if (burst > 0.05f) {
            for (int b = 0; b < 5; b++) {
                float bx = -0.095f + b * 0.048f + Mth.sin(time * 0.8f + b) * 0.008f;
                float by = -0.058f + ((1.0f - burst) * 0.145f + (b % 3) * 0.022f) % 0.145f;
                ps.pushPose();
                ps.translate(bx, by, 0.036);
                RetroToysMesh.renderPart(RetroToysMesh.WATER_BUBBLE, vc, ps.last(), LightTexture.FULL_BRIGHT, overlay);
                ps.popPose();
            }
        }
    }

    private void renderKineticSand(PoseStack ps, VertexConsumer vc, int light, int overlay, float prog) {
        RetroToysMesh.renderPart(RetroToysMesh.SAND_TRAY_AND_MAIN, vc, ps.last(), light, overlay);

        // Front slice peels & tilts outward smoothly during second half of knife cut!
        float peel = Mth.clamp((prog - 0.42f) / 0.58f, 0f, 1f);
        float peelEase = peel * peel;
        ps.pushPose();
        ps.translate(0.065 + peelEase * 0.045, -0.072 - peelEase * 0.010, 0.0);
        ps.mulPose(Axis.ZP.rotationDegrees(-peelEase * 68f));
        RetroToysMesh.renderPart(RetroToysMesh.SAND_SLICE, vc, ps.last(), light, overlay);
        ps.popPose();

        // Pastel mint mini knife glides down cleanly through the sand seam (x = 0.066)
        float knY, knTilt;
        if (prog <= 0.001f) {
            knY = 0.125f;
            knTilt = -12f;
        } else if (prog < 0.55f) {
            float cutT = prog / 0.55f;
            knY = Mth.lerp(cutT, 0.145f, -0.068f);
            knTilt = 0f;
        } else {
            float retT = (prog - 0.55f) / 0.45f;
            knY = Mth.lerp(retT, -0.068f, 0.125f);
            knTilt = -12f * retT;
        }
        ps.pushPose();
        ps.translate(0.066, knY, 0.0);
        ps.mulPose(Axis.XP.rotationDegrees(knTilt));
        RetroToysMesh.renderPart(RetroToysMesh.SAND_KNIFE, vc, ps.last(), light, overlay);
        ps.popPose();
    }

    private void renderCroissant(PoseStack ps, VertexConsumer vc, int light, int overlay, float sq) {
        ps.pushPose();
        ps.translate(0.0, -sq * 0.018, 0.0);
        ps.mulPose(Axis.XP.rotationDegrees(sq * 7.0f));
        RetroToysMesh.renderCroissantSoftBody(sq, vc, ps.last(), light, overlay);
        ps.popPose();
    }

    private void renderKeycapClicker(PoseStack ps, VertexConsumer vc, int light, int overlay, boolean isBlack, boolean anim, InteractionHand hand, float pt) {
        RetroToysMesh.renderPart(isBlack ? RetroToysMesh.KEYCAP_BASE_BLACK : RetroToysMesh.KEYCAP_BASE_WHITE, vc, ps.last(), light, overlay);
        for (int k = 0; k < 4; k++) {
            float dep = anim ? RetroToysAnimState.getKeyDepress(hand, k, pt) : 0f;
            float kx = -0.165f + k * 0.110f;
            ps.pushPose();
            ps.translate(kx, 0.012 - dep * 0.032, 0.0);
            RetroToysMesh.renderPart(RetroToysMesh.CAT_KEYCAPS[k], vc, ps.last(), light, overlay);
            ps.popPose();
        }
    }

    private void renderPlushie(PoseStack ps, VertexConsumer vc, int light, int overlay, int variant, float sq, float time) {
        float sY = 1.0f - sq * 0.28f;
        float sXZ = 1.0f + sq * 0.18f;
        float wob = sq * Mth.sin(time * 1.5f) * 7.0f;
        ps.pushPose();
        ps.translate(0.0, -sq * 0.022, 0.0);
        ps.mulPose(Axis.ZP.rotationDegrees(wob));
        ps.scale(sXZ, sY, sXZ);
        int idx = Math.floorMod(variant, PLUSH.length);
        // та же модель, что лежит в хваталке
        ps.translate(0.0, -0.21, 0.0);
        ps.scale(1.12f, 1.12f, 1.12f);
        ArcMesh.draw(PLUSH[idx], 0, ps.last(), plushBuffer, light, overlay, 0xFFFFFF, false, true);
        ps.popPose();
    }
}
