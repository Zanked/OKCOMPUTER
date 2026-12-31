package com.zhiteli.client;

import com.zhiteli.entity.Resident;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;

/** Обычная фигурка игрока, но углы берёт из Poses и плавно переходит от движения к движению. */
final class ResidentModel extends PlayerModel<Resident> {
    private static final float[] A = new float[Poses.SIZE], B = new float[Poses.SIZE];
    private final float shoulder;

    ResidentModel(ModelPart root, boolean slim) {
        super(root, slim);
        shoulder = slim ? 2.5F : 2;
    }

    /** Углы жителя на этот миг. */
    static float[] pose(Resident e, float swing, float amount, float age) {
        boolean item = !e.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty();
        float t = age + e.getId() * 37 % 400, k = Mth.clamp((age - e.show.since) / 7F, 0, 1);
        Poses.fill(B, e.show.to, e.show.to.sit || e.show.doll ? t : Math.max(0, age - e.show.since) + e.getId() % 7, item);
        if (k < 1) {
            Poses.fill(A, e.show.from, t, item);
            k = k * k * (3 - 2 * k);
            for (int i = 0; i < Poses.SIZE; i++) B[i] = Mth.lerp(k, A[i], B[i]);
        }
        if (amount > 0.01F && !e.show.to.sit) Poses.walk(B, e.gait(), swing, Math.min(1, amount * 1.15F), item);
        return B;
    }

    @Override
    public void setupAnim(Resident e, float swing, float amount, float age, float headYaw, float headPitch) {
        float pt = e.show.doll ? 1 : Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        float[] p = pose(e, swing, amount, age);
        float bend = p[Poses.BEND], down = p[Poses.DOWN], dy = 12 * (1 - Mth.cos(bend)) + down, dz = -12 * Mth.sin(bend), tw = p[Poses.TWIST], g = p[Poses.GAZE];
        head.setPos(0, dy, dz);
        head.setRotation(p[0] + Mth.lerp(pt, e.show.headPitchO, e.show.headPitch) * Mth.DEG_TO_RAD * g, p[1] + Mth.lerp(pt, e.show.headYawO, e.show.headYaw) * Mth.DEG_TO_RAD * g, p[2]);
        body.setPos(0, dy, dz);
        body.setRotation(bend, tw, 0);
        float c = Mth.cos(tw), s = Mth.sin(tw), y = shoulder * Mth.cos(bend) + dy, z = shoulder * Mth.sin(bend) + dz;
        rightArm.setPos(-5 * c, y, z + 5 * s);
        leftArm.setPos(5 * c, y, z - 5 * s);
        rightArm.setRotation(p[Poses.RA], p[Poses.RA + 1] + tw, p[Poses.RA + 2]);
        leftArm.setRotation(p[Poses.LA], p[Poses.LA + 1] + tw, p[Poses.LA + 2]);
        rightLeg.setPos(-1.9F, 12 + Math.max(0, down), 0);
        leftLeg.setPos(1.9F, 12 + Math.max(0, down), 0);
        if (down < 0) {
            rightLeg.y += down;
            leftLeg.y += down;
        }
        rightLeg.setRotation(p[Poses.RL], p[Poses.RL + 1], p[Poses.RL + 2]);
        leftLeg.setRotation(p[Poses.LL], p[Poses.LL + 1], p[Poses.LL + 2]);
        hat.copyFrom(head);
        jacket.copyFrom(body);
        rightSleeve.copyFrom(rightArm);
        leftSleeve.copyFrom(leftArm);
        rightPants.copyFrom(rightLeg);
        leftPants.copyFrom(leftLeg);
    }

    void overlays(boolean on) { hat.visible = jacket.visible = rightSleeve.visible = leftSleeve.visible = rightPants.visible = leftPants.visible = on; }
}
