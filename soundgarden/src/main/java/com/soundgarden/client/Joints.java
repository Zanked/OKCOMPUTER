package com.soundgarden.client;

import com.soundgarden.entity.Person;
import com.soundgarden.motion.Spring;
import net.minecraft.Util;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;

/** Суставы одного зрителя: что бы он ни делал, руки и голова переходят из движения в движение плавно. */
final class Joints {
    private static final float ARM = 62, HEAD = 75;
    private final Spring[] s = new Spring[9];
    private final Spring hop = new Spring();
    private long at, hopAt;

    /** У каждого свой, живёт вместе с человеком. */
    static Joints of(Person p) {
        if (p.joints instanceof Joints j) return j;
        Joints j = new Joints();
        p.joints = j;
        return j;
    }

    /** Насколько высоко он прыгает. */
    float hop(float want) {
        long now = Util.getMillis();
        float dt = hopAt == 0 ? 0 : now - hopAt;
        hopAt = now;
        return hop.to(want, dt, 260);
    }

    /** @return наклон корпуса */
    float smooth(HumanoidModel<?> m, float body) {
        long now = Util.getMillis();
        float dt = at == 0 ? 1000 : now - at;
        at = now;
        arm(m.rightArm, 0, dt);
        arm(m.leftArm, 3, dt);
        m.head.xRot = one(6, m.head.xRot, dt, HEAD);
        m.head.zRot = one(7, m.head.zRot, dt, HEAD);
        return one(8, body, dt, 160);
    }

    private void arm(ModelPart a, int i, float dt) { a.setRotation(one(i, a.xRot, dt, ARM), one(i + 1, a.yRot, dt, ARM), one(i + 2, a.zRot, dt, ARM)); }

    private float one(int i, float want, float dt, float tau) {
        if (s[i] == null) s[i] = new Spring(want);
        return s[i].to(want, dt, tau);
    }
}
