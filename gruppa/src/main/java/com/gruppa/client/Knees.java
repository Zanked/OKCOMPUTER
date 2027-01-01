package com.gruppa.client;

import com.gruppa.entity.DrumKit;
import com.gruppa.motion.Leg;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;

/** Ноги с коленями для тех, кто сидит: бедро лежит на стуле, ступня стоит на полу или на педали. Краски — из того же скина, что и у прямых ног. */
final class Knees {
    /** На сколько пикселей садится тот, кто на стуле. */
    static final float DROP = 4;
    /** Спрятаны ли прямые ноги у того, кого рисуют сейчас: значит, слой рисует согнутые. */
    private static boolean bent, pants;
    private static final Leg LEG = new Leg();
    /** Педали ударника в осях его модели: правая бочка, левая бочка, хэт; малая установка и большая. Ступня: x, высота педали, z. */
    private static final float[][][] PEDAL = {{{-0.4F, 23.4F, -11.4F}, {-0.4F, 23.4F, -11.4F}, {10.0F, 23.4F, -7.4F}}, {{-5.3F, 23.4F, -11.6F}, {5.3F, 23.4F, -11.6F}, {11.4F, 23.4F, -6.8F}}};

    static void none() { bent = false; }
    static boolean bent() { return bent; }

    /** Прямые ноги спрятать: вместо них нарисует слой. Поверх доспехов и чужой одежды не рисуем — там ноги остаются прямыми. */
    static void bend(HumanoidModel<?> m, LivingEntity e) {
        if (!e.getItemBySlot(EquipmentSlot.LEGS).isEmpty() || !e.getItemBySlot(EquipmentSlot.FEET).isEmpty()) return;
        pants = !(e instanceof Player p) || p.isModelPartShown(PlayerModelPart.RIGHT_PANTS_LEG);
        if (m instanceof PlayerModel<?> p) {
            if (e instanceof Player && pants && !p.rightPants.visible) return;   // штанину спрятал другой мод: на ногах его одежда
            p.rightPants.visible = p.leftPants.visible = false;
        }
        m.rightLeg.visible = m.leftLeg.visible = false;
        bent = true;
    }

    /** @param floor где пол в осях модели */
    static void draw(HumanoidModel<?> m, LivingEntity e, PlayState s, PoseStack pose, VertexConsumer v, int light, int overlay, float floor) {
        PoseStack.Pose at = pose.last();
        boolean kit = e.getVehicle() instanceof DrumKit;
        for (int i = 0; i < 2; i++) {
            float x = i == 0 ? -1.9F : 1.9F, tx, ty, tz, toe = 0;
            if (kit) {
                float[][] l = PEDAL[s.big ? 1 : 0];
                float[] a = l[i == 0 ? 0 : 2], b = l[i == 0 ? 0 : 1];
                float k = i == 0 ? 0 : s.lefty(), press = i == 0 ? s.kick.now() : Mth.lerp(k, s.hat.now(), s.kick2.now()), up = Math.max(0, -press), down = Math.max(0, press);
                tx = Mth.lerp(k, a[0], b[0]);
                ty = Mth.lerp(k, a[1], b[1]) + floor - 24 - 1.5F * up + 0.35F * down - 2.4F * k * (1 - k) * 2;   // с педали на педаль — по дуге
                tz = Mth.lerp(k, a[2], b[2]) + 0.5F * up - 0.35F * down;
                toe = 0.08F + 0.20F * up - 0.08F * down;                    // пятка поднята, носок на педали
            } else {
                float yaw = (i == 0 ? m.rightLeg : m.leftLeg).yRot, far = floor < 22 ? 6.6F : 8.6F;
                tx = x - Mth.sin(yaw) * far;
                ty = floor;
                tz = 0.5F - Mth.cos(yaw) * far;
            }
            float shin = kit ? 11.8F : floor - 12.3F;
            leg(at, v, light, overlay, x, tx, ty, tz, shin, toe, i, 0);
            if (pants) leg(at, v, light, overlay, x, tx, ty, tz, shin, toe, i, 0.25F);
        }
    }

    /** Кости: бедро и голень складываются так, чтобы ступня попала в цель, колено — вперёд и вверх. */
    private static void leg(PoseStack.Pose at, VertexConsumer v, int light, int overlay, float x, float tx, float ty, float tz, float shin, float toe, int i, float more) {
        float hy = 12, hz = 1.6F, dx = tx - x, dz = tz - hz, flat = Mth.sqrt(dx * dx + dz * dz), dy = ty - hy, d = Mth.sqrt(flat * flat + dy * dy);
        float a = 8, b = Math.max(shin, d - a + 0.15F);
        float c = Mth.clamp((a * a + d * d - b * b) / (2 * a * d), -1, 1), rise = (float) (Math.atan2(dy, flat) - Math.acos(c));
        rise = Mth.clamp(rise, -0.35F, 0.25F);
        float kf = a * Mth.cos(rise), ky = hy + a * Mth.sin(rise), ux = dx / flat, uz = dz / flat;
        LEG.set(x - ux * more, hy, hz - uz * more * 0.8F, x + ux * kf, ky, hz + uz * kf, tx, ty + more * 0.1F, tz, 2 + more, toe);
        int u = i == 0 ? 0 : more > 0 ? 0 : 16, t = i == 0 ? more > 0 ? 32 : 16 : 48;
        float[][] hip = LEG.ring[0], knee = LEG.ring[1], foot = LEG.ring[2];
        for (int f = 0; f < 4; f++) {                                      // четыре стороны, как на развёртке: правая, перёд, левая, зад
            int p = (f + 3) % 4, q = f;
            side(at, v, light, overlay, hip[p], hip[q], knee[q], knee[p], u + f * 4, t + 4, t + 11);
            side(at, v, light, overlay, knee[p], knee[q], foot[q], foot[p], u + f * 4, t + 6, t + 16);
        }
        side(at, v, light, overlay, hip[3], hip[2], hip[1], hip[0], u + 12, t + 4, t + 8);   // торец бедра виден сзади: на нём те же штаны, что на задней стороне
        side(at, v, light, overlay, foot[0], foot[1], foot[2], foot[3], u + 8, t, t + 4);
    }

    private static void side(PoseStack.Pose at, VertexConsumer v, int light, int overlay, float[] a, float[] b, float[] c, float[] d, float u, float top, float low) {
        float x1 = c[0] - a[0], y1 = c[1] - a[1], z1 = c[2] - a[2], x2 = d[0] - b[0], y2 = d[1] - b[1], z2 = d[2] - b[2];
        float nx = y1 * z2 - z1 * y2, ny = z1 * x2 - x1 * z2, nz = x1 * y2 - y1 * x2, n = Math.max(1e-4F, Mth.sqrt(nx * nx + ny * ny + nz * nz));
        nx /= -n;
        ny /= -n;
        nz /= -n;
        put(at, v, light, overlay, a, u, top, nx, ny, nz);
        put(at, v, light, overlay, b, u + 4, top, nx, ny, nz);
        put(at, v, light, overlay, c, u + 4, low, nx, ny, nz);
        put(at, v, light, overlay, d, u, low, nx, ny, nz);
    }

    private static void put(PoseStack.Pose at, VertexConsumer v, int light, int overlay, float[] p, float u, float t, float nx, float ny, float nz) {
        v.addVertex(at, p[0] / 16, p[1] / 16, p[2] / 16).setColor(-1).setUv(u / 64, t / 64).setOverlay(overlay).setLight(light).setNormal(at, nx, ny, nz);
    }

    private Knees() {}
}
