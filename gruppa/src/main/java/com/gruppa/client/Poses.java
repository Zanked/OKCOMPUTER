package com.gruppa.client;

import com.gruppa.entity.Person;
import com.gruppa.music.Hit;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/** Движения считаются по месту: кисть ставится точно на гриф, на струны или на барабан. Оси модели: y вниз, перёд — -z, единица — пиксель. */
final class Poses {
    /** Гитара на корпусе: середина деки, наклон грифа, масштаб модели. */
    static final Vector3f GUITAR = new Vector3f(-2.0F, 12.0F, -3.4F);
    static final float NECK = 0.44F, TURN = -0.10F, SCALE = 0.56F;
    /** Середина гитары по длине в файле модели. */
    static final float MID = 11.5F;
    static final Matrix3f FRAME = new Matrix3f().rotateY(TURN).mul(new Matrix3f(Mth.sin(NECK), Mth.cos(NECK), 0, Mth.cos(NECK), -Mth.sin(NECK), 0, 0, 0, -1));
    /** Руки рисуются от первого лица: позу не трогать. */
    static boolean off;
    /** На сколько градусов палочка отогнута от руки (0 — правая, 1 — левая); читает слой с палочками. */
    static final float[] BEND = new float[2];

    /** Куда кисть держит микрофон и куда он смотрит (оси модели, пиксели); читает слой сразу после позы. */
    static final Vector3f MIC = new Vector3f(), MIC_UP = new Vector3f(0, -1, 0);
    static final float MIC_SCALE = 0.62F;

    private static Vector3f onGuitar(float x, float y, float z) { return FRAME.transform(new Vector3f(x, y, z).mul(SCALE)).add(GUITAR); }

    /** Направить руку из плеча в точку. */
    private static float aim(ModelPart arm, float sx, Vector3f t) {
        float dx = t.x - sx, dy = t.y - 2, dz = t.z, d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        arm.xRot = -(float) Math.acos(Mth.clamp(dy / d, -1, 1));
        arm.yRot = (float) Mth.atan2(-dx, -dz);
        arm.zRot = 0;
        return d;
    }

    /** Поставить кисть в точку. */
    static void hand(ModelPart arm, float side, Vector3f t) {
        arm.x = side;
        arm.y = 2;
        arm.z = 0;
        aim(arm, side, t);
    }

    /** То же, но рука дотягивается ровно до места: чуть короче или длиннее обычной. */
    static void reach(ModelPart arm, float side, Vector3f t) {
        arm.x = side;
        arm.y = 2;
        arm.z = 0;
        arm.yScale = Mth.clamp((aim(arm, side, t) + 0.6F) / 10, 0.62F, 1.12F);
    }

    static void apply(HumanoidModel<?> m, LivingEntity e, float walk) {
        m.rightArm.yScale = m.leftArm.yScale = 1;                          // модель одна на всех
        if (off) return;
        PlayState s = Band.of(e);
        if (s == null) return;
        s.smooth();
        if (e.getVehicle() instanceof com.gruppa.entity.Furniture f && f.sits()) Knees.bend(m, e);
        long now = Util.getMillis();
        double[] b = Show.beat(e.position());
        float nod = b == null ? 0 : (float) Math.max(0, Math.cos(b[0] * Math.PI * 2)) * s.heat;
        if (Hit.orchestra(s.inst) && s.inst != Hit.TIMPANI && s.inst != Hit.PERCUSSION || s.inst == Hit.BATON) {
            Play.pose(m, e, s, now, b, nod, walk);
            return;
        }
        if (s.inst == Hit.DRUMS || s.inst == Hit.TIMPANI || s.inst == Hit.PERCUSSION) {
            drums(m, s, now);
            m.head.xRot += nod * 0.14F;
            return;
        }
        if (s.inst == Hit.VOICE) {
            singer(m, e, s, now, b, nod, walk);
            return;
        }
        if (s.inst == Hit.KEYS) {
            keys(m, s, now, nod);
            return;
        }
        float t = now - s.strumAt, k = t < 110 ? t / 110 : Math.max(0, 1 - (t - 110) / 260), off = t < 110 ? -2.3F + 4.6F * k : 2.3F * k;
        if (s.strumUp) off = -off;
        if (s.chug || s.inst == Hit.BASS) off *= 0.45F;
        aim(m.rightArm, -5, onGuitar(-1.2F + off, -1.2F, 3.4F));
        float bent = s.bend * 0.55F, shake = s.noteFret >= 0 && now - s.strumAt < 500 ? Mth.sin(now * 0.03F) * 0.25F : 0;
        aim(m.leftArm, 5, onGuitar(-bent, s.neck + shake, 0.9F));
        m.rightArm.x = -5;
        m.leftArm.x = 5;
        m.rightArm.y = m.leftArm.y = 2;
        m.rightArm.z = m.leftArm.z = 0;
        m.head.xRot += 0.10F + nod * 0.24F;
        if (walk < 0.12F && !m.crouching) {
            m.rightLeg.xRot = -0.10F;
            m.rightLeg.yRot = 0.14F;
            m.rightLeg.zRot = 0.09F;
            m.leftLeg.xRot = 0.08F - nod * 0.16F;
            m.leftLeg.yRot = -0.18F;
            m.leftLeg.zRot = -0.09F;
        }
    }

    /** Клавиатура перед игроком: на сколько пикселей впереди её середина и на какой высоте клавиши (оси модели). */
    static final float KEYS_Z = -11.4F, KEYS_Y = 24 - 14.9F;

    /** Клавишник: кисти стоят над своими клавишами и опускаются на удар. */
    private static void keys(HumanoidModel<?> m, PlayState s, long now, float nod) {
        for (int h = 0; h < 2; h++) {
            ModelPart arm = h == 0 ? m.rightArm : m.leftArm;
            float side = h == 0 ? -5 : 5, down = Math.max(0, 1 - (now - s.handAt[h]) / 170F);
            arm.x = side;
            arm.y = 2;
            arm.z = 0;
            aim(arm, side, s.stand < 0 ? new Vector3f(s.keyX[h], KEYS_Y - 1.5F - 0.8F * (1 - down), KEYS_Z + 2.6F) : new Vector3f(s.keyX[h], 7.2F - 0.8F * (1 - down), -7.6F));
        }
        m.head.xRot += 0.16F + nod * 0.22F;
        m.head.yRot += Mth.clamp(-(s.keyX[0] + s.keyX[1]) * 0.02F, -0.2F, 0.2F);
        if (s.stand >= 0) return;
        m.rightLeg.xRot = -0.04F + nod * 0.10F;
        m.rightLeg.zRot = 0.07F;
        m.leftLeg.xRot = 0.05F;
        m.leftLeg.zRot = -0.07F;
    }

    /** Вокалист: правая рука с микрофоном у рта, левая живёт под музыку, на крике — вперёд, на длинной ноте — вверх. */
    private static void singer(HumanoidModel<?> m, LivingEntity e, PlayState s, long now, double[] b, float nod, float walk) {
        float up = s.mic, open = s.mouth, sway = b == null ? 0 : (float) Math.sin(b[0] * Math.PI), beat = b == null ? 0 : (float) Math.min(1, b[1] / 2);
        m.head.zRot = 0;
        m.head.xRot = Mth.lerp(up, m.head.xRot, Mth.clamp(m.head.xRot, -0.35F, 0.35F)) + nod * (0.20F - 0.10F * up) - (s.shout ? -0.16F : 0.14F) * open;
        float near = Mth.clamp(m.head.yRot - m.body.yRot, -0.7F, 0.7F);
        Vector3f mouth = new Vector3f(0, -1.6F, -4.2F).rotateX(m.head.xRot).rotateY(near), hand = new Vector3f(-2.7F, 5.0F + m.head.xRot * 2, -8.2F).rotateY(near * 0.6F);
        hand.lerp(new Vector3f(-4.8F, 9.6F, -5.4F), 1 - up);
        aim(m.rightArm, -5, hand);
        m.rightArm.x = -5;
        m.leftArm.x = 5;
        m.rightArm.y = m.leftArm.y = 2;
        m.rightArm.z = m.leftArm.z = 0;
        float len = 9.0F / Mth.sqrt((hand.x + 5) * (hand.x + 5) + (hand.y - 2) * (hand.y - 2) + hand.z * hand.z);
        MIC.set(-5 + (hand.x + 5) * len, 2 + (hand.y - 2) * len, hand.z * len);
        MIC_UP.set(mouth).sub(MIC).normalize().lerp(new Vector3f(0.15F, -0.9F, -0.4F), 1 - up).normalize();
        float high = s.shout ? open * 0.5F : open * beat;
        arm(m.leftArm, 1, -0.32F - 0.22F * beat * (0.5F + 0.5F * sway) - 1.9F * high * high, 0.15F * sway, Mth.lerp(high, -0.16F, 0.42F));
        if (walk < 0.12F && !m.crouching) {
            m.rightLeg.xRot = -0.06F + nod * 0.10F;
            m.rightLeg.zRot = 0.09F;
            m.leftLeg.xRot = -0.10F - nod * 0.12F;
            m.leftLeg.yRot = -0.15F;
            m.leftLeg.zRot = -0.08F;
        }
    }

    private static void drums(HumanoidModel<?> m, PlayState s, long now) {
        for (int h = 0; h < 2; h++) {
            ModelPart arm = h == 0 ? m.rightArm : m.leftArm;
            float d = aim(arm, h == 0 ? -5 : 5, s.tip[h]), c = Mth.clamp((d * d - 181) / 180, -0.35F, 0.98F);
            BEND[h] = (float) Math.acos(c);
            arm.xRot += (float) Math.atan2(10 * Math.sin(BEND[h]), 9 + 10 * c);
            arm.x = h == 0 ? -5 : 5;
            arm.y = 2;
            arm.z = 0;
        }
        if (s.inst != Hit.DRUMS) {                                         // литаврист и ударник стоят
            m.rightLeg.xRot = m.leftLeg.xRot = 0;
            m.rightLeg.zRot = 0.06F;
            m.leftLeg.zRot = -0.06F;
            m.head.xRot += 0.18F;
            return;
        }
        float kick = Math.max(0, 1 - (now - s.kickAt) / 170F), hat = Math.max(Math.max(0, 1 - (now - s.hatAt) / 200F), Math.max(0, 1 - (now - s.kick2At) / 170F));
        m.rightLeg.xRot = -1.32F + kick * 0.16F;
        m.rightLeg.yRot = 0.30F;
        m.rightLeg.zRot = 0.05F;
        m.leftLeg.xRot = -1.28F + hat * 0.14F;
        m.leftLeg.yRot = s.big && now - s.kick2At < 1500 ? -0.20F : -0.42F;
        m.leftLeg.zRot = -0.05F;
        m.head.xRot += 0.12F;
    }

    // ---------------------------------------------------------------- публика
    /** Что делает зритель под эти доли: движение меняется каждые восемь долей, у каждого своё. */
    static final int MOSH = 5, PHONE = 6, CALM = 7;

    private static int move(Person p, double beats, double power, double mood) {
        int r = Math.floorMod((int) Math.floor(beats / 8) * 31 + p.getId() * 17 + p.getId() / 3, 10), own = own(p);
        if (mood == 3) return CALM;                                        // оркестр слушают
        if (mood == 1 && power > 0.5 && power < 2.8) return own < 6 ? PHONE : 3;       // медленная песня: фонарики
        if (mood == 2 && power >= 2.8 && Crowd.size() >= 4) {                          // тяжёлый припев: слэм
            if (Crowd.carrying() && r < 7) return 2;
            return slams(p) ? MOSH : r < 5 ? 2 : 4;
        }
        if (power < 1.5) return r < 6 ? 0 : 3;                             // спокойно: кивают и качают руками
        if (power < 2.5) return r < 4 ? 0 : r < 7 ? 1 : r < 9 ? 3 : 4;
        return r < 2 ? 0 : r < 4 ? 1 : r < 8 ? 2 : 4;                      // припев: прыгают
    }

    /** Характер человека, 0-9: один всегда лезет в слэм, другой стоит с телефоном. */
    private static int own(Person p) { return Math.floorMod(p.getId() * 7 + p.getId() / 5, 10); }
    private static boolean slams(Person p) { return own(p) < 7; }

    /** Куда сдвинуть зрителя: подпрыгнул, толкается или едет по рукам; null — стоит. */
    static Crowd.Move shift(Person p, float pt) {
        float d = Mth.lerp(pt, p.danceO, p.dance);
        if (Crowd.diving(p)) return Crowd.dive(p, pt);
        float n = Mth.lerp(pt, p.chantO, p.chant);
        if (n > 0.01F) return new Crowd.Move(0, n * 0.10 * Math.abs(Math.sin(chant(p) * Math.PI)), 0, Float.NaN, 0, 0);
        double[] b = d < 0.01F ? null : Show.beat(p.position());
        if (b == null || b[1] <= 0) return null;
        if (p.wild > 0.01F && slams(p)) {
            Crowd.Move v = Crowd.mosh(p, pt, b[0], d * p.wild);
            if (v != null) return v;
        }
        int k = move(p, b[0], b[1], b[2]);
        float s = (float) Math.abs(Math.sin(b[0] * Math.PI));
        return k == CALM ? null : new Crowd.Move(0, d * (k == 2 ? 0.26F * s : 0.025F * s), 0, Float.NaN, 0, 0);
    }

    /** Доля, на которой хором кричат «ещё»: два раза в секунду, у всех общая. */
    static double chant(Person p) { return (p.level().getGameTime() % 24000 + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false)) / 10.0; }

    /** Поднят ли у зрителя телефон с фонариком, 0..1. */
    static float phone(Person p, float pt) {
        float d = Mth.lerp(pt, p.danceO, p.dance);
        double[] b = d < 0.3F || p.artist() ? null : Show.beat(p.position());
        return b != null && b[1] > 0 && move(p, b[0], b[1], b[2]) == PHONE ? d : 0;
    }

    static void fan(HumanoidModel<?> m, Person p, float age, float pt) {
        float d = Mth.lerp(pt, p.danceO, p.dance), c = Mth.lerp(pt, p.clapO, p.clap), n = Mth.lerp(pt, p.chantO, p.chant);
        if (Crowd.diving(p)) {
            Crowd.Move v = Crowd.dive(p, pt);
            if (v != null) {                                               // бежит — ноги работают, лежит — руки в стороны
                float s = Mth.sin(Util.getMillis() * 0.016F);
                arm(m.rightArm, 1, v.run() > 0 ? s * 1.1F : -0.2F, 0, 0.1F + 1.9F * v.lie());
                arm(m.leftArm, 1, v.run() > 0 ? -s * 1.1F : -0.2F, 0, -0.1F - 1.9F * v.lie());
                m.rightLeg.xRot = v.run() > 0 ? -s * 1.1F : v.lie() * (-0.25F + 0.2F * s);
                m.leftLeg.xRot = v.run() > 0 ? s * 1.1F : v.lie() * (-0.25F - 0.2F * s);
                m.head.xRot = -0.3F * v.lie();
                m.head.yRot = 0;
                return;
            }
        }
        if (n > 0.01F) {                                                   // «ещё!» — кулак вверх в такт
            float w = (float) Math.max(0, Math.cos(chant(p) * Math.PI));
            arm(m.rightArm, n, -2.3F - 0.6F * w, 0, 0.08F);
            m.head.xRot += n * (-0.10F + 0.16F * w);
        }
        if (d > 0.01F) {
            double[] b = Show.beat(p.position());
            if (b != null) {
                double x = b[0];
                float w = (float) Math.cos(x * Math.PI * 2), sway = (float) Math.sin(x * Math.PI), up = Math.max(0, w);
                int k = b[1] <= 0 ? 0 : move(p, x, b[1], b[2]);
                if (k == CALM) {                                           // руки сложены, голова чуть покачивается
                    float slow = (float) Math.sin(x * Math.PI / 2 + p.getId());
                    m.head.zRot += d * slow * 0.05F;
                    m.head.xRot += d * 0.04F * up;
                    arm(m.rightArm, d, -0.72F, -0.52F, 0);
                    arm(m.leftArm, d, -0.72F, 0.52F, 0);
                    if (c > 0.01F) clap(m, c, (float) Math.abs(Math.sin((age + p.getId() * 7 % 9) * 0.72F)), 0.35F);
                    return;
                }
                m.head.xRot += d * up * 0.20F;
                m.head.zRot += d * sway * 0.07F;
                switch (k) {
                    case 1 -> clap(m, d, (float) Math.abs(Math.sin(x * Math.PI)), 0.0F);
                    case 2 -> {
                        arm(m.rightArm, d, -2.75F + up * 0.25F, 0, 0.22F);
                        arm(m.leftArm, d, -2.75F + up * 0.25F, 0, -0.22F);
                    }
                    case 3 -> {
                        arm(m.rightArm, d, -2.7F, 0, 0.12F + sway * 0.32F);
                        arm(m.leftArm, d, -2.7F, 0, -0.12F + sway * 0.32F);
                    }
                    case MOSH -> {
                        float q = (float) Math.sin(x * Math.PI * 1.3 + p.getId());
                        arm(m.rightArm, d, -1.15F - 0.9F * Math.max(0, q), -0.35F, 0.35F + 0.3F * q);
                        arm(m.leftArm, d, -1.15F - 0.9F * Math.max(0, -q), 0.35F, -0.35F + 0.3F * q);
                        m.body.xRot += d * 0.16F;
                        m.rightLeg.xRot = d * Mth.sin((float) (x * Math.PI * 2) + p.getId()) * 0.6F;
                        m.leftLeg.xRot = -m.rightLeg.xRot;
                    }
                    case PHONE -> {
                        arm(m.rightArm, d, -2.82F, 0, 0.10F + sway * 0.20F);
                        arm(m.leftArm, d, -0.12F, 0, -0.06F);
                    }
                    case 4 -> arm(m.rightArm, d, -2.35F - up * 0.55F, 0, 0.05F);
                    default -> {
                        arm(m.rightArm, d, -0.28F - up * 0.22F, -0.1F, 0.08F);
                        arm(m.leftArm, d, -0.28F - up * 0.22F, 0.1F, -0.08F);
                    }
                }
                m.rightLeg.xRot += d * Math.max(0, sway) * -0.12F;
                m.leftLeg.xRot += d * Math.max(0, -sway) * -0.12F;
            }
        }
        if (c > 0.01F) clap(m, c, (float) Math.abs(Math.sin((age + p.getId() * 7 % 9) * (0.72F + p.getId() % 5 * 0.05F))), 0.35F);
    }

    private static void arm(ModelPart a, float k, float x, float y, float z) {
        a.xRot = Mth.lerp(k, a.xRot, x);
        a.yRot = Mth.lerp(k, a.yRot, y);
        a.zRot = Mth.lerp(k, a.zRot, z);
    }

    /** Ладони сходятся перед грудью. open: 0 — вместе, 1 — разведены. */
    private static void clap(HumanoidModel<?> m, float k, float open, float higher) {
        float in = 0.62F - open * 0.34F;
        arm(m.rightArm, k, -1.32F - higher, -in, 0);
        arm(m.leftArm, k, -1.32F - higher, in, 0);
    }

    private Poses() {}
}
