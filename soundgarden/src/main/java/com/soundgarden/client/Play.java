package com.soundgarden.client;

import com.soundgarden.music.Hit;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/** Руки оркестра: где кисти, где инструмент и смычок. Одни и те же места видны и со стороны, и глазами игрока. */
final class Play {
    final Vector3f left = new Vector3f(), right = new Vector3f(), at = new Vector3f(), bow = new Vector3f();
    Matrix3f frame, bowFrame;
    Holds.Hold hold;
    private float size, bowSize;
    private static final float[] START = new float[3];

    static Play of(PlayState s, long now) { return of(s, now, false); }

    /** Посчитать места: в осях модели игрока или (own) прямо перед камерой, пиксели. */
    static Play of(PlayState s, long now, boolean own) {
        Play p = new Play();
        Holds.Hold h = p.hold = Holds.of(s.inst);
        float jolt = s.pinch.down();
        if (h == null) {
            p.free(s, now, jolt);
            return p;
        }
        p.frame = h.frame(own);
        p.size = h.size(own);
        p.bowSize = h.bow() * p.size / h.scale();
        p.at.set(h.point(p.frame, START, 0, own));
        p.left.set(h.point(p.frame, h.left(), h.bow() > 0 ? s.neck : 0, own));
        if (h.bow() > 0) {                                                 // смычок идёт поперёк струн, волосом к ним
            float shake = s.blow * Mth.sin(now * 0.034F) * 0.10F;
            p.left.add(shake, shake, 0);
            Vector3f c = h.point(p.frame, new float[]{0, h.touch(), h.top()}, 0, own), x = p.frame.getColumn(0, new Vector3f()), z = p.frame.getColumn(2, new Vector3f());
            if (x.x < 0 != own) x.negate();                                // от правой руки к левой
            float back = s.pluck ? 1.6F : 0;
            p.right.set(c).sub(new Vector3f(x).mul((5 + 12 * (s.pluck ? 0.1F : s.bow)) * p.bowSize)).add(new Vector3f(z).mul(back + (s.pluck ? jolt * 1.2F : 0)));
            p.bow.set(p.right).add(new Vector3f(z).mul(0.8F * p.bowSize));
            z.negate();
            p.bowFrame = new Matrix3f(new Vector3f(x).cross(z), x, z);
        } else {
            float press = (0.14F + 0.14F * Mth.sin(now * 0.034F)) * s.blow;
            float[] r = h.right().clone();
            r[2] += s.slide;
            p.right.set(h.point(p.frame, r, s.inst == Hit.TROMBONE ? 0 : press, own));
            p.left.add(0, press * 0.5F, 0);
        }
        return p;
    }

    /** Без инструмента в руках: арфа, литавры, певец. */
    private void free(PlayState s, long now, float jolt) {
        if (s.inst == Hit.HARP) for (int i = 0; i < 2; i++) {
            float k = s.keyX[i], j = s.dip[i].down();
            (i == 0 ? right : left).set((i == 0 ? -1 : 1) * (2.1F + j * 1.3F), 3.5F + 5.5F * k, -9.2F - 3.4F * (1 - k) + j * 1.2F);
        }
    }

    static void pose(HumanoidModel<?> m, net.minecraft.world.entity.LivingEntity e, PlayState s, long now, double[] b, float nod, float walk, float swing, float slow) {
        if (s.inst == Hit.TIMPANI || s.inst == Hit.PERCUSSION) return;      // это барабанщик, его считает Poses
        Play p = of(s, now);
        boolean npc = e instanceof com.soundgarden.entity.Person;
        if (s.inst == Hit.OPERA) {
            Poses.torso(m, -0.04F * s.mouth, 0.06F * slow, 0.03F * swing);
            opera(m, s, now, b, nod);
            return;
        }
        if (s.inst == Hit.BATON) {
            Poses.torso(m, 0.04F, 0, 0);
            conduct(m, s, b, now);
            return;
        }
        // смычковые ведут корпусом за смычком, духовые дышат
        boolean strings = h(s) && s.inst != Hit.CONTRABASS;
        Poses.torso(m, strings ? 0.02F + 0.03F * s.blow : -0.03F * s.blow, strings ? 0.05F * (s.bow - 0.5F) * s.blow : 0.03F * slow, 0.03F * swing * (s.inst == Hit.CONTRABASS || s.inst == Hit.HARP ? 0.3F : 1));
        Poses.reach(m.rightArm, Poses.lean(p.right));
        Poses.reach(m.leftArm, Poses.lean(p.left));
        boolean blows = s.inst >= Hit.FLUTE && s.inst <= Hit.TUBA;          // мундштук у губ: голова от него не отворачивается
        float near = blows ? 0 : Mth.clamp(Mth.wrapDegrees((m.head.yRot - m.body.yRot) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD, -0.25F, 0.25F);
        m.head.yRot = m.body.yRot + near;
        m.head.xRot = blows ? m.body.xRot : Mth.clamp(m.head.xRot, -0.2F, 0.3F) + nod * 0.05F;
        m.head.zRot = m.body.zRot;
        if (s.inst == Hit.VIOLIN) {
            m.head.zRot += 0.16F;
            m.head.yRot += 0.22F;
            m.head.xRot += 0.08F;
        } else if (s.inst == Hit.CELLO || s.inst == Hit.HARP || s.inst == Hit.CONTRABASS) m.head.xRot += 0.16F;
        if (sits(e, s, walk)) {
            m.rightLeg.xRot = m.leftLeg.xRot = -1.45F;
            m.rightLeg.yRot = s.inst == Hit.CELLO ? 0.42F : 0.20F;
            m.leftLeg.yRot = -m.rightLeg.yRot;
            m.rightLeg.zRot = m.leftLeg.zRot = 0;
            Knees.bend(m, e);
        } else if (walk < 0.12F && !m.riding && !m.crouching) {
            m.rightLeg.xRot = -0.05F;
            m.rightLeg.zRot = 0.07F;
            m.leftLeg.xRot = 0.06F;
            m.leftLeg.zRot = -0.07F;
        }
    }

    private static boolean h(PlayState s) { return s.inst >= Hit.VIOLIN && s.inst <= Hit.CONTRABASS; }

    /** Играет сидя на стуле: виолончель — всегда, остальной оркестр — пока музыкант на месте. Контрабас, певцы и дирижёр стоят. */
    static boolean sits(net.minecraft.world.entity.LivingEntity e, PlayState s, float walk) {
        Holds.Hold h = Holds.of(s.inst);
        if (h == null || walk > 0.05F || e.isPassenger() || s.inst == Hit.CONTRABASS || s.inst == Hit.SAX) return false;
        return e instanceof com.soundgarden.entity.Person p ? p.formal() || h.sits() : s.inst == Hit.CELLO;
    }

    /** На сколько опустить сидящего на стуле, блоки. */
    static float drop(net.minecraft.world.entity.LivingEntity e, float pt) {
        PlayState s = Band.of(e);
        return s != null && Hit.orchestra(s.inst) && sits(e, s, Math.min(1, e.walkAnimation.speed(pt))) ? Knees.DROP * 0.9375F / 16 : 0;
    }

    /** Певец: роза у груди, свободная рука ведёт мелодию. */
    private static void opera(HumanoidModel<?> m, PlayState s, long now, double[] b, float nod) {
        float open = s.mouth, sway = (float) Math.sin(now / 1700.0);
        m.head.zRot = sway * 0.05F;
        m.head.xRot = Mth.clamp(m.head.xRot, -0.3F, 0.25F) - 0.18F * open + nod * 0.04F;
        Poses.aim(m.leftArm, Poses.lean(new Vector3f(1.2F, 6.0F + 0.4F * sway, -5.2F)));
        Poses.aim(m.rightArm, new Vector3f(-9.5F - 2.5F * open, 9.0F - 7.5F * open + sway, -4.5F - 3.5F * open));
        m.rightLeg.xRot *= 0.5F;
        m.leftLeg.xRot *= 0.5F;
    }

    /** Где кончик палочки по долям: вниз, влево, вправо, вверх; на три — вниз, вправо, вверх. */
    private static final float[][][] BEATS = {{{-3.5F, 8.5F}, {-6.5F, 1.5F}}, {{-4, 8.5F}, {-9.5F, 5.5F}, {-5.5F, 0.5F}}, {{-4, 8.5F}, {-0.5F, 5.5F}, {-9.5F, 5}, {-5.5F, 0}}};

    private static Vector3f beat(double beats, int meter) {
        float[][] l = BEATS[Mth.clamp(meter, 2, 4) - 2];
        double at = Math.floor(beats), t = beats - at;
        float[] a = l[Math.floorMod((int) at, l.length)], z = l[Math.floorMod((int) at + 1, l.length)];
        float k = (float) (t * t * (3 - 2 * t)), hop = (float) Math.sin(t * Math.PI) * 1.8F;
        return new Vector3f(Mth.lerp(k, a[0], z[0]), Mth.lerp(k, a[1], z[1]) - hop, -8.2F);
    }

    static Vector3f baton(double[] b) {
        boolean on = b != null && b[1] > 0;
        Vector3f rest = new Vector3f(-5.5F, 9.5F, -6.5F);
        return b == null ? rest : rest.lerp(beat(b[0], b.length > 4 ? (int) b[4] : 4), on ? 1 : 0);
    }

    private static void conduct(HumanoidModel<?> m, PlayState s, double[] b, long now) {
        Vector3f r = baton(b);
        s.soft(0, r, now, 45);
        Poses.aim(m.rightArm, r);
        boolean on = b != null && b[1] > 0;
        float k = on ? (float) Math.min(1, b[1] / 2.6) : 0;
        Vector3f l = on ? new Vector3f(-r.x, r.y, r.z).lerp(new Vector3f(5.5F, 10.5F, -5.5F), 1 - k) : new Vector3f(5.5F, 11.5F, -2);
        s.soft(1, l, now, 120);
        Poses.aim(m.leftArm, l);
        m.head.xRot = Mth.clamp(m.head.xRot, -0.2F, 0.3F) + (on ? 0.06F : 0.16F);
        m.head.zRot = 0;
        m.rightLeg.xRot *= 0.4F;
        m.leftLeg.xRot *= 0.4F;
    }

    /** Инструмент и смычок; начало координат — как у модели игрока. */
    void draw(PlayState s, PoseStack pose, MultiBufferSource buf, int light) {
        if (hold == null) return;
        pose.pushPose();
        pose.translate(at.x / 16, at.y / 16, at.z / 16);
        Baked.axes(pose, frame);
        pose.scale(size, size, size);
        Baked.draw("held_" + Hit.KIND_NAMES[s.inst], pose, buf, light);
        if (s.inst == Hit.TROMBONE) {
            pose.translate(0, 0, s.slide / 16);
            Baked.draw("held_slide", pose, buf, light);
        }
        pose.popPose();
        if (bowFrame == null) return;
        pose.pushPose();
        pose.translate(bow.x / 16, bow.y / 16, bow.z / 16);
        Baked.axes(pose, bowFrame);
        pose.scale(bowSize, bowSize, bowSize);
        Baked.draw("held_bow", pose, buf, light);
        pose.popPose();
    }

    /** Палочка или роза в кисти; up — куда смотрит. */
    static void hand(String what, float scale, ModelPart arm, int side, Vector3f up, PoseStack pose, MultiBufferSource buf, int light) {
        pose.pushPose();
        arm.translateAndRotate(pose);
        pose.translate(side / 16F, 9.4F / 16, -0.6F / 16);
        Vector3f z = Math.abs(up.z) > 0.9F ? new Vector3f(0, 1, 0) : new Vector3f(0, 0, 1);
        Baked.axes(pose, Holds.axes(new Vector3f(up), z));
        pose.scale(scale, scale, scale);
        Baked.draw(what, pose, buf, light);
        pose.popPose();
    }

    private Play() {}
}
