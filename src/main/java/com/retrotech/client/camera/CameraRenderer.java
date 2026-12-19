package com.retrotech.client.camera;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.retrotech.item.CameraItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;

/**
 * Фотоаппарат как предмет: 3D-модель в руке, в инвентаре, на земле и в рамке. Пока игрок смотрит в видоискатель,
 * от третьего лица фотоаппарат развёрнут объективом вперёд (руки подняты к лицу), от первого лица его рисует
 * {@link #renderAimed}: он поднимается к глазу задним экраном к нам, и экран «разворачивается» в видоискатель.
 */
public final class CameraRenderer extends BlockEntityWithoutLevelRenderer {
    /** 0.5 блока на единицу Blender. */
    static final float ITEM_SCALE = 0.5F;
    /** Как в firstperson_righthand модели предмета (tools/gen_camera.py): сдвиг в пикселях, наклон, масштаб. */
    private static final float TX = -1.5F, TY = 4.5F, TZ = -1, RX = 6, RY = -16, DS = 0.8F;
    /** Масштаб у глаза: экран (высота 0.367) почти заполняет кадр руки (вертикальный угол 70°). */
    private static final float K1 = 0.62F;

    public CameraRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        boolean third = ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        if (third && PhotoCam.renderingAimer()) {
            // руки подняты вперёд: без этого объектив смотрел бы в небо; чуть выше — к глазам
            pose.translate(0, 0.05F, -0.2F);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
        }
        pose.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
        CameraMesh.render(pose, buffers, light, overlay, colorOf(stack), 255);
        pose.popPose();
    }

    static String colorOf(ItemStack stack) {
        return stack.getItem() instanceof CameraItem c ? c.color : "sky";
    }

    /**
     * От первого лица: t 0 — в руке (ровно как модель предмета), 1 — экраном к глазу. side: 1 — правая рука, −1 — левая.
     * alpha — растворение в конце подъёма, когда поверх проявляется видоискатель.
     */
    public static void renderAimed(PoseStack pose, MultiBufferSource buffers, int light, float side, float t, String color, int alpha) {
        if (!CameraMesh.load() || alpha <= 4) return;
        float e = t * t * (3 - 2 * t);
        float x0 = side * (0.56F + TX / 16), y0 = -0.52F + TY / 16, z0 = -0.72F + TZ / 16;
        float rx0 = (float) Math.toRadians(RX), ry0 = (float) Math.toRadians(RY * side), s0 = DS * ITEM_SCALE;
        float s1 = K1 * ITEM_SCALE;
        // центр экрана — в центр кадра; глубина такая, чтобы экран занял почти всю высоту
        float cx = (CameraMesh.scrX0 + CameraMesh.scrX1) / 2, cy = (CameraMesh.scrY0 + CameraMesh.scrY1) / 2;
        float hgt = (CameraMesh.scrY1 - CameraMesh.scrY0) * s1;
        float d = hgt / (2 * 0.70F) * 1.08F;
        float x1 = -cx * s1, y1 = -cy * s1, z1 = -d - CameraMesh.scrZ * s1;
        // путь чуть выше прямой — фотоаппарат «подносят», а не тащат
        float arc = (float) Math.sin(Math.PI * e) * 0.05F;
        float x = lerp(e, x0, x1), y = lerp(e, y0, y1) + arc, z = lerp(e, z0, z1);
        float rx = lerp(e, rx0, 0), ry = lerp(e, ry0, 0), rz = (float) Math.sin(Math.PI * e) * 0.12F * side;
        float sc = lerp(e, s0, s1);
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(new Quaternionf().rotationXYZ(rx, ry, rz));
        pose.scale(sc, sc, sc);
        CameraMesh.render(pose, buffers, light, OverlayTexture.NO_OVERLAY, color, alpha);
        pose.popPose();
    }

    private static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }
}
