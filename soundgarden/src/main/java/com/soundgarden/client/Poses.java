package com.soundgarden.client;

import com.soundgarden.entity.Person;
import com.soundgarden.motion.Act;
import com.soundgarden.motion.Spring;
import com.soundgarden.music.Hit;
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
    /** Как высоко подброшена палочка, пиксели. */
    static final float[] FLY = new float[2];

    /** Куда кисть держит микрофон и куда он смотрит (оси модели, пиксели); читает слой сразу после позы. */
    static final Vector3f MIC = new Vector3f(), MIC_UP = new Vector3f(0, -1, 0);
    static final float MIC_SCALE = 0.62F;

    /** Где гитара сейчас: обычно на своём месте, а в трюке летит вокруг корпуса, за голову или грифом вверх. Читает слой сразу после позы. */
    static final Vector3f AT = new Vector3f(GUITAR);
    static final Matrix3f TURNED = new Matrix3f(FRAME);

    private static Vector3f onGuitar(float x, float y, float z) { return TURNED.transform(new Vector3f(x, y, z).mul(SCALE)).add(AT); }

    private static void hang(Act a) {
        AT.set(GUITAR);
        if (a == null || a.neck == 0 && a.orbit == 0 && a.flip == 0) {
            TURNED.set(FRAME);
            return;
        }
        float n = NECK + 0.75F * a.neck, sin = Mth.sin(n), cos = Mth.cos(n);
        TURNED.rotationY(TURN).mul(new Matrix3f(sin, cos, 0, cos, -sin, 0, 0, 0, -1));
        if (a.flip > 0) {                                                  // над лицом, над макушкой и вниз за шею; на столько же и переворачивается
            float u = a.flip, v = 1 - u, p = v * v * v, q = 3 * v * v * u, r = 3 * v * u * u, o = u * u * u;
            AT.set(GUITAR.x - 2.4F * u, GUITAR.y * p - 2 * q - 30 * r + 0.6F * o, GUITAR.z * p - 13 * q + 3 * r + 5.3F * o);
            TURNED.rotateLocalX(-Mth.PI * u);
        }
        if (a.orbit != 0) {
            float r = Mth.sqrt(AT.x * AT.x + AT.z * AT.z), k = (r + 3.4F * a.out) / r;
            AT.mul(k, 1, k).rotateY(a.orbit);
            TURNED.rotateLocalY(a.orbit);
        }
    }

    /** Кисть отпустила инструмент и ушла на своё место в трюке; место — в осях корпуса. */
    private static Vector3f let(Act a, int hand, Vector3f t) {
        if (a == null || a.free[hand] <= 0) return t;
        float[] h = a.hand[hand];
        return t.lerp(lean(new Vector3f(h[0], h[1], h[2])), a.free[hand]);
    }

    /** Наклон корпуса в тазу: разворот и на сколько ушла шея. Руки, голова и гитара едут вместе с ним. */
    private static final Matrix3f LEAN = new Matrix3f();
    private static final Vector3f NECK_AT = new Vector3f();
    /** Чьи корпуса сдвинуты: модель игрока общая на всех, за собой надо убирать. */
    private static final java.util.Set<HumanoidModel<?>> LEANT = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /** Наклонить корпус: x — вперёд, y — повернуться, z — вбок. Ноги остаются на месте. Звать до рук. */
    static void torso(HumanoidModel<?> m, float x, float y, float z) {
        if (act != null) {
            x += act.tx;
            y += act.ty;
            z += act.tz;
        }
        LEAN.identity();
        NECK_AT.set(0, 0, 0);
        if (!m.crouching) {
            y += m.body.yRot;
            LEAN.rotationZYX(z, y, x);
            NECK_AT.set(0, 12, 0).sub(LEAN.transform(new Vector3f(0, 12, 0)));
            m.body.setRotation(x, y, z);
            m.body.setPos(NECK_AT.x, NECK_AT.y, NECK_AT.z);
            m.head.setPos(NECK_AT.x, NECK_AT.y, NECK_AT.z);
            m.head.yRot += y * 0.5F;
            m.head.zRot += z * 0.5F;
            LEANT.add(m);
        }
        Vector3f r = lean(new Vector3f(-5, 2, 0)), l = lean(new Vector3f(5, 2, 0));
        m.rightArm.setPos(r.x, r.y, r.z);
        m.leftArm.setPos(l.x, l.y, l.z);
    }

    /** Точка на корпусе -> в осях модели. */
    static Vector3f lean(Vector3f p) { return LEAN.transform(p).add(NECK_AT); }

    /** Направить руку из плеча в точку. */
    static float aim(ModelPart arm, Vector3f t) {
        float dx = t.x - arm.x, dy = t.y - arm.y, dz = t.z - arm.z, d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        arm.xRot = -(float) Math.acos(Mth.clamp(dy / d, -1, 1));
        arm.yRot = (float) Mth.atan2(-dx, -dz);
        arm.zRot = 0;
        return d;
    }

    /** Рука гитариста: за головой она согнута, а гнуться не умеет — поэтому короче. */
    private static void limb(ModelPart arm, Vector3f t) {
        float d = aim(arm, t);
        if (act != null && act.flip > 0) arm.yScale = Mth.lerp(act.flip, 1, Mth.clamp((d + 0.6F) / 10, 0.62F, 1.12F));
    }

    /** То же, но рука дотягивается ровно до места: чуть короче или длиннее обычной. */
    static void reach(ModelPart arm, Vector3f t) { arm.yScale = Mth.clamp((aim(arm, t) + 0.6F) / 10, 0.62F, 1.12F); }

    static void apply(HumanoidModel<?> m, LivingEntity e, float walk) {
        m.rightArm.yScale = m.leftArm.yScale = 1;                          // модель одна на всех
        Knees.none();
        if (!LEANT.isEmpty() && LEANT.remove(m)) {
            m.body.x = m.body.z = m.body.zRot = m.head.x = m.head.z = 0;
            if (!m.crouching) m.body.y = m.head.y = 0;
        }
        if (off) return;
        PlayState s = Band.of(e);
        if (s == null) return;
        s.smooth();
        act = e.isPassenger() && s.inst != Hit.DRUMS ? null : Tricks.act(s, Util.getMillis());
        if (act == null) {
            play(m, e, s, walk);
            return;
        }
        float still = Tricks.still(s, walk), lift = Tricks.lift(s, act, still);
        play(m, e, s, walk);
        m.head.xRot += act.hx;
        m.head.zRot += act.hz;
        if (!e.isPassenger()) {
            Knees.trick(m, e, act, lift, still);
            s.knees = Knees.bent();
        }
    }

    /** Трюк того, кого рисуют сейчас; null — просто играет. */
    private static Act act;

    private static void play(HumanoidModel<?> m, LivingEntity e, PlayState s, float walk) {
        if (e.getVehicle() instanceof com.soundgarden.entity.Furniture f && f.sits()) Knees.bend(m, e);
        long now = Util.getMillis();
        double[] b = Show.beat(e.position());
        float nod = b == null || b[1] <= 0 ? 0 : Spring.pulse(b[0]) * s.heat;
        // качается в две доли, у каждого своя фаза; на ходу — нет
        float still = s.heat * Math.max(0, 1 - walk * 8), swing = b == null || b[1] <= 0 ? 0 : (float) Math.sin(b[0] * Math.PI / 2 + e.getId() % 4 * 0.5) * still, slow = b == null || b[1] <= 0 ? 0 : (float) Math.sin(b[0] * Math.PI / 8 + e.getId()) * still;
        if (Hit.orchestra(s.inst) && s.inst != Hit.TIMPANI && s.inst != Hit.PERCUSSION || s.inst == Hit.BATON) {
            Play.pose(m, e, s, now, b, nod, walk, swing, slow);
            return;
        }
        if (s.inst == Hit.DRUMS || s.inst == Hit.TIMPANI || s.inst == Hit.PERCUSSION) {
            torso(m, 0.04F + 0.05F * s.heat + 0.03F * nod, -0.10F * s.side, 0.06F * s.side);
            drums(m, s);
            m.head.xRot += nod * 0.14F;
            return;
        }
        if (s.inst == Hit.VOICE) {
            singer(m, e, s, now, b, nod, walk, swing, slow);
            return;
        }
        if (s.inst == Hit.KEYS) {
            torso(m, (s.stand >= 0 ? 0.05F : 0.03F) + 0.05F * nod, 0, 0.05F * swing);
            keys(m, s, nod);
            return;
        }
        torso(m, 0.02F + 0.05F * nod, 0.10F * slow, 0.055F * swing);
        hang(act);
        limb(m.rightArm, let(act, 0, lean(onGuitar(-1.2F + 2.3F * s.strum, -1.2F, 3.4F))));
        float t = now - s.strumAt, bent = s.bend * 0.55F, shake = s.noteFret >= 0 ? Mth.sin(now * 0.03F) * 0.25F * Spring.ease((t - 120) / 200) * Spring.ease((900 - t) / 300) : 0;
        limb(m.leftArm, let(s.trick != null && s.trick.kind == com.soundgarden.motion.Trick.SPIN ? act : null, 1, lean(onGuitar(-bent, s.neck + shake, 0.9F))));   // гриф отпускает, только когда гитара летит вокруг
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
    static final float KEYS_Z = com.soundgarden.motion.Trick.KEYS_Z, KEYS_Y = com.soundgarden.motion.Trick.KEYS_Y;

    /** Клавишник: кисти стоят над своими клавишами и опускаются на удар. */
    private static void keys(HumanoidModel<?> m, PlayState s, float nod) {
        for (int h = 0; h < 2; h++) {
            ModelPart arm = h == 0 ? m.rightArm : m.leftArm;
            float up = 0.8F * (1 - s.dip[h].now());
            aim(arm, let(act, h, s.stand < 0 ? new Vector3f(s.keyX[h], KEYS_Y - 1.5F - up, KEYS_Z + 2.6F) : new Vector3f(s.keyX[h], 7.2F - up, -7.6F)));
        }
        m.head.xRot += 0.16F + nod * 0.22F;
        m.head.yRot += Mth.clamp(-(s.keyX[0] + s.keyX[1]) * 0.02F, -0.2F, 0.2F);
        if (s.stand >= 0) return;
        m.rightLeg.xRot = -0.04F + nod * 0.10F;
        m.rightLeg.zRot = 0.07F;
        m.leftLeg.xRot = 0.05F;
        m.leftLeg.zRot = -0.07F;
    }

    /** Чем занят вокалист, пока не поёт: слушает, хлопает над головой, показывает на гитариста, протягивает микрофон залу. */
    private static final int LISTEN = 0, CLAP = 1, POINT = 2, CROWD = 3;

    private static int idle(LivingEntity e, PlayState s, double beats, double power) {
        int r = Math.floorMod((int) Math.floor(beats / 8) * 5 + e.getId(), 7);
        if (r == 1 || r == 4) return s.mate != null ? POINT : CLAP;
        return power >= 2 && (r == 2 || r == 5 || r == 6) ? CLAP : r == 3 ? CROWD : LISTEN;
    }

    /** Вокалист: правая рука с микрофоном у рта, левая живёт под музыку, на крике — вперёд, на длинной ноте — вверх. В проигрышах опускает микрофон и заводит зал. */
    private static void singer(HumanoidModel<?> m, LivingEntity e, PlayState s, long now, double[] b, float nod, float walk, float swing, float slow) {
        boolean music = b != null && b[1] > 0;
        float up = s.mic, open = s.mouth, go = Math.max(0, 1 - walk * 8) * (music ? 1 : 0), beat = music ? (float) Math.min(1, b[1] / 2) : 0, sway = music ? (float) Math.sin(b[0] * Math.PI) : 0, pulse = music ? Spring.pulse(b[0]) : 0;
        swing = music ? (float) Math.sin(b[0] * Math.PI / 2) * go : 0;
        torso(m, 0.02F + 0.03F * pulse * beat * (1 - up) - 0.05F * open * up, 0.06F * swing + 0.05F * slow, 0.05F * swing);
        m.head.xRot = Mth.lerp(up, m.head.xRot, Mth.clamp(m.head.xRot, -0.35F, 0.35F)) + pulse * beat * (0.16F - 0.10F * up) - (s.shout ? -0.16F : 0.14F) * open;
        float near = Mth.clamp(m.head.yRot - m.body.yRot, -0.7F, 0.7F);
        int busy = !music || up > 0.5F ? LISTEN : idle(e, s, b[0], b[1]);
        // правая рука: у рта, внизу или протянута к залу
        Vector3f mouth = lean(new Vector3f(0, -1.6F, -4.2F).rotateX(m.head.xRot).rotateY(near)), sing = lean(new Vector3f(-2.7F, 5.0F + m.head.xRot * 2, -8.2F).rotateY(near * 0.6F));
        Vector3f low = lean(busy == CROWD ? new Vector3f(-4.2F, 1.8F + 0.5F * sway, -10) : busy == CLAP ? new Vector3f(-3.2F, 6.2F, -7.4F) : new Vector3f(-5.6F, 10.4F, -3.6F));
        s.soft(0, low, now, 190);
        Act toss = s.trick != null && s.trick.kind == com.soundgarden.motion.Trick.MIC ? act : null;
        Vector3f hand = let(toss, 0, new Vector3f(sing).lerp(low, 1 - up));
        float len = 9.0F / Math.max(1, aim(m.rightArm, hand));
        MIC.set(hand).sub(m.rightArm.x, m.rightArm.y, m.rightArm.z).mul(len).add(m.rightArm.x, m.rightArm.y, m.rightArm.z);
        Vector3f tilt = new Vector3f(busy == CROWD ? 0 : 0.15F, busy == CROWD ? -0.5F : -0.9F, busy == CROWD ? -0.86F : -0.4F);
        s.soft(1, tilt, now, 190);
        MIC_UP.set(mouth).sub(MIC).normalize().lerp(tilt, 1 - up).normalize();
        if (toss != null && act.free[0] > 0) {                             // подброшен: летит вверх и кувыркается
            MIC_UP.lerp(new Vector3f(0.1F, -0.95F, -0.3F), act.free[0]).normalize();
            if (act.fly[0] > 0) {
                MIC_UP.rotateX(act.twirl[0]);
                MIC.y -= act.fly[0];
            }
        }
        // левая: под музыку, над головой или на гитариста
        float high = s.shout ? open * 0.5F : open * beat;
        Vector3f turn = new Vector3f(-0.32F - 0.22F * beat * (0.5F + 0.5F * sway) - 1.9F * high * high, 0.15F * sway, Mth.lerp(high, -0.16F, 0.42F));
        if (busy == CLAP) turn.set(-2.55F - 0.45F * pulse, 0, 0.10F);
        if (busy == CROWD) turn.set(-2.2F - 0.35F * pulse, 0, -0.45F);
        if (busy == POINT) {
            float to = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(s.mate.z - e.getZ(), s.mate.x - e.getX())) - 90 - e.yBodyRot) * Mth.DEG_TO_RAD;
            turn.set(-1.45F - 0.06F * pulse, Mth.clamp(to, -1.9F, 0.9F), 0);
            m.head.yRot += s.soft(3, Mth.clamp(to, -0.9F, 0.9F) * (1 - up), now, 240);
        } else m.head.yRot += s.soft(3, 0, now, 240);
        if (act != null && act.free[1] > 0) {
            float[] h = act.hand[1];
            Vector3f to = lean(new Vector3f(h[0], h[1], h[2]));
            float dx = to.x - m.leftArm.x, dy = to.y - m.leftArm.y, dz = to.z - m.leftArm.z;
            // рука в сторону: угол считаем от свисающей, чтобы из обычного взмаха перейти без переворота
            turn.lerp(new Vector3f((float) Math.atan2(dz, Math.abs(dy) + 2), 0, (float) -Math.atan2(dx, dy)), act.free[1]);
        }
        s.soft(2, turn, now, 110);
        m.leftArm.setRotation(turn.x, turn.y, turn.z);
        if (walk < 0.12F && !m.crouching) {
            m.rightLeg.xRot = -0.06F + pulse * beat * 0.08F;
            m.rightLeg.zRot = 0.09F;
            m.leftLeg.xRot = -0.10F - pulse * beat * 0.10F;
            m.leftLeg.yRot = -0.15F;
            m.leftLeg.zRot = -0.08F;
        }
    }

    private static void drums(HumanoidModel<?> m, PlayState s) {
        for (int h = 0; h < 2; h++) {
            ModelPart arm = h == 0 ? m.rightArm : m.leftArm;
            float d = aim(arm, act == null ? s.tip[h] : let(act, h, new Vector3f(s.tip[h]))), c = Mth.clamp((d * d - 181) / 180, -0.35F, 0.98F);
            BEND[h] = (float) Math.acos(c);
            arm.xRot += (float) Math.atan2(10 * Math.sin(BEND[h]), 9 + 10 * c);
            FLY[h] = act == null ? 0 : act.fly[h];
            if (act != null) BEND[h] += act.twirl[h];
        }
        if (s.inst != Hit.DRUMS) {                                         // литаврист и ударник стоят
            m.rightLeg.xRot = m.leftLeg.xRot = 0;
            m.rightLeg.zRot = 0.06F;
            m.leftLeg.zRot = -0.06F;
            m.head.xRot += 0.18F;
            return;
        }
        m.rightLeg.xRot = -1.32F + s.kick.now() * 0.10F;                   // прямые ноги видны только в доспехах: колени рисует Knees
        m.rightLeg.yRot = 0.30F;
        m.rightLeg.zRot = 0.05F;
        m.leftLeg.xRot = -1.28F + Mth.lerp(s.lefty(), s.hat.now(), s.kick2.now()) * 0.10F;
        m.leftLeg.yRot = Mth.lerp(s.lefty(), -0.42F, -0.20F);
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

    /** Кто на каждом трюке достаёт телефон. */
    static boolean films(Person p) { return own(p) >= 8; }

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
        if (k == CALM) return null;
        // прыжок — дуга от доли до доли; кто только начал прыгать или перестал, делает это не в воздухе, а постепенно
        float s = (float) Math.abs(Math.sin(b[0] * Math.PI)), wow = films(p) ? 0 : Crowd.hype(p), high = Joints.of(p).hop(Math.max(k == 2 ? 0.26F : 0.025F, 0.30F * wow));
        return new Crowd.Move(0, d * high * s, 0, Float.NaN, 0, 0);
    }

    /** Доля, на которой хором кричат «ещё»: два раза в секунду, у всех общая. */
    static double chant(Person p) { return (p.level().getGameTime() % 24000 + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false)) / 10.0; }

    /** Поднят ли у зрителя телефон с фонариком, 0..1. */
    static float phone(Person p, float pt) {
        float d = Mth.lerp(pt, p.danceO, p.dance);
        double[] b = d < 0.3F || p.artist() ? null : Show.beat(p.position());
        if (b == null || b[1] <= 0) return 0;
        int k = move(p, b[0], b[1], b[2]);
        return k == PHONE ? d : k != CALM && k != MOSH && films(p) ? d * Crowd.hype(p) : 0;
    }

    static void fan(HumanoidModel<?> m, Person p, float age, float pt) {
        if (p.dance + p.danceO + p.clap + p.clapO + p.chant + p.chantO < 0.01F && !Crowd.diving(p)) {
            p.joints = null;
            return;
        }
        float body = m.body.xRot;
        dance(m, p, age, pt);
        m.body.xRot = body + Joints.of(p).smooth(m, m.body.xRot - body);
    }

    /** Пружины фильтра отстают на столько: движения считаются чуть наперёд, и хлопок приходится на долю. */
    private static final double LEAD = 62;

    private static void dance(HumanoidModel<?> m, Person p, float age, float pt) {
        float d = Mth.lerp(pt, p.danceO, p.dance), c = Mth.lerp(pt, p.clapO, p.clap), n = Mth.lerp(pt, p.chantO, p.chant), wow = Crowd.hype(p) * d;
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
            float w = Spring.pulse(chant(p) / 2);
            arm(m.rightArm, n, -2.3F - 0.6F * w, 0, 0.08F);
            m.head.xRot += n * (-0.10F + 0.16F * w);
        }
        if (d > 0.01F) {
            double[] b = Show.beat(p.position());
            if (b != null) {
                double x = b[0] + LEAD / Math.max(200, b[3]);
                float sway = (float) Math.sin(x * Math.PI), up = Spring.pulse(x);
                int k = b[1] <= 0 ? 0 : move(p, b[0], b[1], b[2]);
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
                        arm(m.rightArm, d, -2.75F + up * 0.25F, 0, -0.16F);
                        arm(m.leftArm, d, -2.75F + up * 0.25F, 0, 0.16F);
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
                if (wow > 0.01F && k != MOSH) {                            // увидели трюк: руки вверх, снимают на телефон
                    boolean film = films(p);
                    arm(m.rightArm, wow, film ? -2.82F : -2.72F + up * 0.30F, 0, film ? 0.10F : -0.24F);
                    if (k != PHONE) arm(m.leftArm, wow, film ? -0.3F : -2.72F + up * 0.30F, 0, film ? -0.06F : 0.24F);
                    m.head.xRot -= wow * 0.16F;
                }
                m.rightLeg.xRot += d * (0.5F + 0.5F * sway) * -0.10F;
                m.leftLeg.xRot += d * (0.5F - 0.5F * sway) * -0.10F;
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
