package com.cinematicspawn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.cinematicspawn.mixin.WalkAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Рисует того же игрока, но там, где нужно сценке. Настоящий игрок в это время стоит на своём месте. */
public final class Puppet {
    /** Сейчас рисуем мы сами: свою же отмену рисования не слушать. */
    static boolean busy;

    /** Насколько сидит (1 — ноги вперёд) и наклонён вперёд, радианы. Ставится перед рисованием и сразу убирается. */
    static float sit, lean;

    public static void pose(HumanoidModel<?> m) {
        if (!busy || sit <= 0 && lean <= 0) return;
        m.rightLeg.xRot = Mth.lerp(sit, m.rightLeg.xRot, -1.42F);
        m.leftLeg.xRot = Mth.lerp(sit, m.leftLeg.xRot, -1.42F);
        m.rightLeg.yRot = Mth.lerp(sit, m.rightLeg.yRot, 0.08F);
        m.leftLeg.yRot = Mth.lerp(sit, m.leftLeg.yRot, -0.08F);
        m.rightArm.xRot = Mth.lerp(sit, m.rightArm.xRot, -0.62F);
        m.leftArm.xRot = Mth.lerp(sit, m.leftArm.xRot, -0.62F);
        float sin = Mth.sin(lean), cos = Mth.cos(lean);                       // вокруг таза: он остаётся на месте
        m.body.xRot += lean;
        m.head.y = m.body.y = 12 - 12 * cos;
        m.head.z = m.body.z = -12 * sin;
        m.rightArm.y = m.leftArm.y = 12 - 10 * cos;
        m.rightArm.z = m.leftArm.z = -10 * sin;
        m.hat.copyFrom(m.head);
    }

    /**
     * @param at где стоят ступни в мире
     * @param yaw куда смотрит; NaN — как у самого игрока
     * @param walked сколько блоков прошёл; speed — размах шага, 0 — стоит
     */
    static void draw(AbstractClientPlayer p, Vec3 at, float yaw, float walked, float speed, float pt, PoseStack pose, MultiBufferSource buf, int light) {
        EntityRenderer<? super AbstractClientPlayer> r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p);
        WalkAccessor w = (WalkAccessor) p.walkAnimation;
        float b0 = p.yBodyRotO, b1 = p.yBodyRot, h0 = p.yHeadRotO, h1 = p.yHeadRot, x0 = p.xRotO, x1 = p.getXRot(), s0 = w.cinematic_spawn$speedOld(), s1 = w.cinematic_spawn$speed(), pos = w.cinematic_spawn$position();
        int dead = p.deathTime, hurt = p.hurtTime;
        busy = true;
        pose.pushPose();
        try {
            p.deathTime = p.hurtTime = 0;
            if (!Float.isNaN(yaw)) {
                p.yBodyRotO = p.yBodyRot = p.yHeadRotO = p.yHeadRot = yaw;
                p.xRotO = 0;
                p.setXRot(0);
                w.cinematic_spawn$position(walked * 4);
                w.cinematic_spawn$speedOld(speed);
                w.cinematic_spawn$speed(speed);
            } else if (dead > 0) {
                p.xRotO = 0;
                p.setXRot(0);
                w.cinematic_spawn$speedOld(0);
                w.cinematic_spawn$speed(0);
            }
            Vec3 o = r.getRenderOffset(p, pt), c = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            pose.translate(at.x - c.x + o.x, at.y - c.y + o.y, at.z - c.z + o.z);
            r.render(p, Mth.rotLerp(pt, p.yRotO, p.getYRot()), pt, pose, buf, light);
        } finally {
            pose.popPose();
            busy = false;
            if (lean > 0 && r instanceof LivingEntityRenderer<?, ?> l && l.getModel() instanceof HumanoidModel<?> m) m.head.z = m.body.z = m.hat.z = 0;   // сама игра это не обнуляет
            p.deathTime = dead;
            p.hurtTime = hurt;
            p.yBodyRotO = b0;
            p.yBodyRot = b1;
            p.yHeadRotO = h0;
            p.yHeadRot = h1;
            p.xRotO = x0;
            p.setXRot(x1);
            w.cinematic_spawn$speedOld(s0);
            w.cinematic_spawn$speed(s1);
            w.cinematic_spawn$position(pos);
        }
    }

    static int light(AbstractClientPlayer p, Vec3 at) { return LevelRenderer.getLightColor(Minecraft.getInstance().level, BlockPos.containing(at.x, at.y + 1.2, at.z)); }

    private Puppet() {}
}
