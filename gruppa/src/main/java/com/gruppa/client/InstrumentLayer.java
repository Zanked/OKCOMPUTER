package com.gruppa.client;

import com.gruppa.music.Hit;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;

/** Гитара на корпусе и палочки в руках — у игроков и у NPC одинаково. */
final class InstrumentLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    InstrumentLayer(RenderLayerParent<T, M> r) { super(r); }

    @Override
    public void render(PoseStack pose, MultiBufferSource buf, int light, T e, float swing, float amount, float pt, float age, float yaw, float pitch) {
        PlayState s = Band.of(e);
        if (s == null || e.isInvisible()) return;
        M m = getParentModel();
        pose.pushPose();
        if (s.inst == Hit.DRUMS) {
            float r = Poses.BEND[0], l = Poses.BEND[1];
            hand(m.rightArm, -1, r, pose, buf, light);
            hand(m.leftArm, 1, l, pose, buf, light);
        } else if (s.inst == Hit.VOICE) {
            pose.translate(Poses.MIC.x / 16, Poses.MIC.y / 16, Poses.MIC.z / 16);
            Baked.mic(pose, buf, light, Poses.MIC_UP, Poses.MIC_SCALE);
        } else if (s.inst == Hit.KEYS) {
            // клавиатура стоит на полу перед музыкантом; модель игрока смотрит вниз головой, поэтому полоборота
            pose.translate(0, 24 / 16F, Poses.KEYS_Z / 16);
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(180));
            pose.translate(0, 0.5F, 0);
            Minecraft.getInstance().getItemRenderer().renderStatic(e.getMainHandItem(), ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buf, e.level(), e.getId());
        } else {
            m.body.translateAndRotate(pose);
            pose.translate(Poses.GUITAR.x / 16, Poses.GUITAR.y / 16, Poses.GUITAR.z / 16);
            Baked.axes(pose, Poses.FRAME);
            pose.translate(0, Poses.MID * Poses.SCALE / 16, 0);
            Minecraft.getInstance().getItemRenderer().renderStatic(e.getMainHandItem(), ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buf, e.level(), e.getId());
        }
        pose.popPose();
    }

    private static void hand(ModelPart arm, int side, float bend, PoseStack pose, MultiBufferSource buf, int light) {
        pose.pushPose();
        arm.translateAndRotate(pose);
        pose.translate(side / 16F, 8.6F / 16, -0.5F / 16);
        Baked.stick(pose, buf, light, bend);
        pose.popPose();
    }
}
