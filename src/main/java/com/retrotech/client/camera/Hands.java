package com.retrotech.client.camera;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Рука игрока от первого лица, которая держит предмет: своя модель руки со скином (и рукавом), ладонь ставится
 * в точку хвата, рука тянется к ней из-за края кадра под заданным направлением. Всего две коробки на руку.
 */
public final class Hands {
    /** Точка в позе предмета: (x, y, z) модели после сдвига, поворота и масштаба — в координаты вида. */
    public static Vector3f at(float x, float y, float z, float rx, float ry, float rz, float sc, float mx, float my, float mz) {
        return new Matrix4f().translation(x, y, z).rotateXYZ(rx, ry, rz).scale(sc).transformPosition(new Vector3f(mx, my, mz));
    }

    /**
     * Нарисовать руку: right — правая, grip — где ладонь касается предмета, dir — направление от плеча к кисти,
     * toward — куда смотрит ладонь (обычно центр предмета).
     */
    public static void arm(PoseStack pose, MultiBufferSource buffers, int light, boolean right, Vector3f grip, Vector3f dir, Vector3f toward) {
        var mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        if (player == null || player.isInvisible()) return;
        if (!(mc.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) return;
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
        ModelPart arm = right ? model.rightArm : model.leftArm;
        ModelPart sleeve = right ? model.rightSleeve : model.leftSleeve;
        // базис руки: +Y модели (к кисти) — по dir, ладонь (+X у правой, −X у левой) — к предмету
        Vector3f y = new Vector3f(dir).normalize();
        Vector3f palm = new Vector3f(toward).sub(grip);
        palm.sub(new Vector3f(y).mul(palm.dot(y)));
        if (palm.lengthSquared() < 1e-6F) palm.set(right ? -1 : 1, 0, 0);
        palm.normalize();
        Vector3f x = right ? palm : palm.negate(new Vector3f());
        Vector3f z = new Vector3f(x).cross(y);
        Matrix3f basis = new Matrix3f(x, y, z);
        // точка ладони в модели руки: край кулака со стороны ладони, чуть выше конца руки
        float px = (right ? 1 : -1) / 16F, py = 8.5F / 16F;
        if (slim && !right) px = -1 / 16F;
        Vector3f local = basis.transform(new Vector3f(px, py, 0));
        pose.pushPose();
        pose.translate(grip.x - local.x, grip.y - local.y, grip.z - local.z);
        pose.mulPose(new Quaternionf().setFromNormalized(basis));
        PartPose armWas = arm.storePose(), sleeveWas = sleeve.storePose();
        boolean armVis = arm.visible, sleeveVis = sleeve.visible;
        try {
            arm.loadPose(PartPose.ZERO);
            sleeve.loadPose(PartPose.ZERO);
            arm.visible = true;
            var skin = player.getSkin().texture();
            arm.render(pose, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
            if (player.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE)) {
                sleeve.visible = true;
                sleeve.render(pose, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
            }
        } finally {
            arm.loadPose(armWas);
            sleeve.loadPose(sleeveWas);
            arm.visible = armVis;
            sleeve.visible = sleeveVis;
            pose.popPose();
        }
    }

    /** Сдвиг от взмаха рукой (как у обычных предметов в руке). */
    public static void swing(PoseStack pose, float side, float swing) {
        if (swing <= 0) return;
        float sq = (float) Math.sqrt(swing);
        pose.translate(side * -0.4F * (float) Math.sin(sq * Math.PI), 0.2F * (float) Math.sin(sq * Math.PI * 2), -0.2F * (float) Math.sin(swing * Math.PI));
    }

    private Hands() {}
}
