package com.poyav.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.poyav.mixin.WalkAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Рисует того же игрока, но там, где нужно сценке. Настоящий игрок в это время стоит на своём месте. */
final class Puppet {
    /** Сейчас рисуем мы сами: свою же отмену рисования не слушать. */
    static boolean busy;

    /**
     * @param at где стоят ступни в мире
     * @param yaw куда смотрит; NaN — как у самого игрока
     * @param walked сколько блоков прошёл; speed — размах шага, 0 — стоит
     */
    static void draw(AbstractClientPlayer p, Vec3 at, float yaw, float walked, float speed, float pt, PoseStack pose, MultiBufferSource buf, int light) {
        EntityRenderer<? super AbstractClientPlayer> r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p);
        WalkAccessor w = (WalkAccessor) p.walkAnimation;
        float b0 = p.yBodyRotO, b1 = p.yBodyRot, h0 = p.yHeadRotO, h1 = p.yHeadRot, x0 = p.xRotO, x1 = p.getXRot(), s0 = w.poyavlenie$speedOld(), s1 = w.poyavlenie$speed(), pos = w.poyavlenie$position();
        int dead = p.deathTime, hurt = p.hurtTime;
        busy = true;
        pose.pushPose();
        try {
            p.deathTime = p.hurtTime = 0;
            if (!Float.isNaN(yaw)) {
                p.yBodyRotO = p.yBodyRot = p.yHeadRotO = p.yHeadRot = yaw;
                p.xRotO = 0;
                p.setXRot(0);
                w.poyavlenie$position(walked * 4);
                w.poyavlenie$speedOld(speed);
                w.poyavlenie$speed(speed);
            } else if (dead > 0) {
                p.xRotO = 0;
                p.setXRot(0);
                w.poyavlenie$speedOld(0);
                w.poyavlenie$speed(0);
            }
            Vec3 o = r.getRenderOffset(p, pt), c = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            pose.translate(at.x - c.x + o.x, at.y - c.y + o.y, at.z - c.z + o.z);
            r.render(p, Mth.rotLerp(pt, p.yRotO, p.getYRot()), pt, pose, buf, light);
        } finally {
            pose.popPose();
            busy = false;
            p.deathTime = dead;
            p.hurtTime = hurt;
            p.yBodyRotO = b0;
            p.yBodyRot = b1;
            p.yHeadRotO = h0;
            p.yHeadRot = h1;
            p.xRotO = x0;
            p.setXRot(x1);
            w.poyavlenie$speedOld(s0);
            w.poyavlenie$speed(s1);
            w.poyavlenie$position(pos);
        }
    }

    static int light(AbstractClientPlayer p, Vec3 at) { return LevelRenderer.getLightColor(Minecraft.getInstance().level, BlockPos.containing(at.x, at.y + 1.2, at.z)); }

    private Puppet() {}
}
