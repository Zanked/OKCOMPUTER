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
        boolean chair = Hit.orchestra(s.inst) && Play.sits(e, s, amount), ride = e.getVehicle() instanceof com.gruppa.entity.Furniture f && f.sits();
        if ((chair || ride) && Knees.fits(e)) {
            float floor = chair ? 24 - Knees.DROP : 24 + (float) (e.getY(pt) - e.getVehicle().getY(pt)) * 16 / 0.9375F;
            Knees.draw(m, pose, buf.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(getTextureLocation(e))), light, net.minecraft.client.renderer.entity.LivingEntityRenderer.getOverlayCoords(e, 0), floor);
        }
        pose.pushPose();
        if (s.inst == Hit.TIMPANI || s.inst == Hit.PERCUSSION) {
            mallet(m.rightArm, -1, Poses.BEND[0], pose, buf, light);
            mallet(m.leftArm, 1, Poses.BEND[1], pose, buf, light);
        } else if (s.inst == Hit.OPERA) Play.hand("held_opera_rose", 0.62F, m.leftArm, 1, new org.joml.Vector3f(0.1F, 0.25F, -1), pose, buf, light);
        else if (s.inst == Hit.BATON) Play.hand("held_baton", 0.66F, m.rightArm, -1, new org.joml.Vector3f(0.15F, 0.75F, -0.66F), pose, buf, light);
        else if (Hit.orchestra(s.inst) || s.stand >= 0) {
            if (chair) {
                pose.pushPose();
                pose.translate(0, (24 - Knees.DROP) / 16F, 0);
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(180));
                Baked.draw("chair", pose, buf, light);
                pose.popPose();
            }
            Play.of(s, net.minecraft.Util.getMillis()).draw(s, pose, buf, light);
        } else if (s.inst == Hit.DRUMS) {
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

    private static void mallet(ModelPart arm, int side, float bend, PoseStack pose, MultiBufferSource buf, int light) {
        pose.pushPose();
        arm.translateAndRotate(pose);
        pose.translate(side / 16F, 8.6F / 16, -0.5F / 16);
        pose.mulPose(com.mojang.math.Axis.XP.rotation(-bend));
        pose.scale(0.86F, 0.86F, 0.86F);
        Baked.draw("held_mallet", pose, buf, light);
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
