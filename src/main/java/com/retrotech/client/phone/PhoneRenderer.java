package com.retrotech.client.phone;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;

/**
 * Телефон как предмет: 3D-модель в руке, в инвентаре, на земле и в рамке. Свой телефон, пока он открыт, в виде
 * от третьего лица тоже раскрыт. В виде от первого лица открытый телефон рисует {@link #renderRaised}.
 */
public final class PhoneRenderer extends BlockEntityWithoutLevelRenderer {
    /** Модель в руке: 0.5 блока на единицу Blender. */
    private static final float ITEM_SCALE = 0.5F;

    public PhoneRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        pose.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
        String color = colorOf(stack);
        boolean mine = (ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) && ownOpen(stack);
        if (mine) PhoneMesh.render(pose, buffers, light, overlay, color, Phone.lid(), PhoneView.LAYER.texture(), Phone.glow(), false);
        else PhoneMesh.render(pose, buffers, light, overlay, color, 0, null, 0, ctx == ItemDisplayContext.GUI);
        pose.popPose();
    }

    static String colorOf(ItemStack stack) {
        return stack.getItem() instanceof com.retrotech.item.PhoneItem p ? p.color : "sakura";
    }

    private static boolean ownOpen(ItemStack stack) {
        var p = Minecraft.getInstance().player;
        return Phone.active() && p != null && p.getItemInHand(Phone.hand()) == stack;
    }

    // ------------------------------------------------------------------ у лица (вид от первого лица)
    /** Куда поднимается телефон: дисплей ровно смотрит в камеру и занимает ~70% высоты кадра. */
    private static final float TILT, K = 0.84F;
    private static final float[] TARGET = {0, 0.045F, -0.5F}, P1 = new float[3];

    static {
        float a = -PhoneMesh.OPEN, c = (float) Math.cos(a), s = (float) Math.sin(a);
        // нормаль дисплея после раскрытия (в покое смотрит вниз, −Z): (0, y·cos − z·sin, y·sin + z·cos) при y = 0, z = −1
        float nY = 0 * c - (-1F) * s, nZ = 0 * s + (-1F) * c;
        TILT = (float) Math.atan2(nY, nZ);
        float py = (PhoneMesh.SY_TOP + PhoneMesh.SY_BOTTOM) / 2 - PhoneMesh.HINGE_Y, pz = PhoneMesh.SZ - PhoneMesh.HINGE_Z;
        float cy = PhoneMesh.HINGE_Y + py * c - pz * s, cz = PhoneMesh.HINGE_Z + py * s + pz * c;
        // поворот всего телефона на TILT вокруг X: центр дисплея → (0, ry, rz)
        float ct = (float) Math.cos(TILT), st = (float) Math.sin(TILT);
        float ry = cy * ct - cz * st, rz = cy * st + cz * ct;
        P1[0] = TARGET[0];
        P1[1] = TARGET[1] - K * ry;
        P1[2] = TARGET[2] - K * rz;
    }

    /** Телефон между рукой и лицом (raise 0..1), крышка и экран — по анимации. side: 1 — правая рука, −1 — левая. */
    public static void renderRaised(PoseStack pose, MultiBufferSource buffers, int light, float side) {
        draw(pose, buffers, light, side, Phone.raise(), Phone.lid(), Phone.color(), PhoneView.LAYER.texture(), Phone.glow(), true, 0);
    }

    /** Закрытый телефон в руке (не открыт): как модель предмета, но с рукой, которая его держит. */
    public static void renderIdle(PoseStack pose, MultiBufferSource buffers, int light, float side, String color, float equip) {
        draw(pose, buffers, light, side, 0, 0, color, null, 0, false, equip);
    }

    private static void draw(PoseStack pose, MultiBufferSource buffers, int light, float side, float r, float lid, String color,
                             net.minecraft.resources.ResourceLocation screen, float glow, boolean capture, float equip) {
        // в руке — как в модели предмета (firstperson_*hand): рука, затем сдвиг, наклон и масштаб
        float x0 = side * (0.56F - 2 / 16F - 0.03F), y0 = -0.52F + 3.5F / 16F + 0.09F - 0.6F * equip, z0 = -0.72F - 1 / 16F;
        float rx0 = (float) Math.toRadians(-10), ry0 = (float) Math.toRadians(-15 * side), s0 = 0.8F * ITEM_SCALE;
        float x = lerp(r, x0, P1[0]), y = lerp(r, y0, P1[1]), z = lerp(r, z0, P1[2]);
        float rx = lerp(r, rx0, TILT), ry = lerp(r, ry0, 0), sc = lerp(r, s0, K);
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(new Quaternionf().rotationXYZ(rx, ry, 0));
        pose.scale(sc, sc, sc);
        PhoneMesh.render(pose, buffers, light, OverlayTexture.NO_OVERLAY, color, lid, screen, glow, false);
        if (capture) {
            pose.pushPose();
            PhoneMesh.lidTransform(pose, lid);
            PhoneView.capture(RenderSystem.getProjectionMatrix(), RenderSystem.getModelViewMatrix(), pose.last().pose());
            pose.popPose();
        }
        pose.popPose();
        // ладонь под нижним углом корпуса, рука уходит вниз-вправо по диагонали — как держат телефон
        var grip = com.retrotech.client.camera.Hands.at(x, y, z, rx, ry, 0, sc, 0.2F * side, -0.46F, -0.07F);
        var center = com.retrotech.client.camera.Hands.at(x, y, z, rx, ry, 0, sc, 0, 0.1F, 0.3F);
        var dir = new org.joml.Vector3f(lerp(r, -0.4F, -0.35F) * side, lerp(r, 0.8F, 0.85F), lerp(r, -0.45F, -0.4F));
        com.retrotech.client.camera.Hands.arm(pose, buffers, light, side > 0, grip, dir, center);
    }

    private static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }
}
