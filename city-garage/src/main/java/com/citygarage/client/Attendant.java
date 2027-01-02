package com.citygarage.client;

import com.citygarage.CityGarage;
import com.citygarage.block.PumpBlockEntity;
import com.citygarage.block.Refuel;
import com.citygarage.entity.CarEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Заправщик: не моб, а рисунок. Где он и что делает, известно по времени сценки, поэтому у всех игроков он одинаков и ничего не стоит серверу. */
final class Attendant {
    private static final float K = 0.9375F;

    /** Где стоит, куда смотрит (вперёд), сколько прошёл, идёт ли. */
    record Spot(Vec3 at, Vec3 face, double way, float moves) {}

    static float ease(float a, float b, float t) { return Arrival.soft((t - a) / (b - a)); }

    // ---------------------------------------------------------------- где он
    static Spot spot(PumpBlockEntity b, CarEntity c, float t) {
        List<Vec3> p = b.plan.path();
        Vec3 home = p.get(0), last = p.get(p.size() - 1), pump = Vec3.atBottomCenterOf(b.getBlockPos()), into = Refuel.into(c, b.plan.side());
        Vec3 car = flat(c.position().subtract(home)), nozzle = flat(pump.subtract(home)), cap = flat(into);
        double len = b.plan.length();
        if (t < Refuel.LEAVE) {
            Vec3 f = turn(car, nozzle, ease(Refuel.TAKE - 14, Refuel.TAKE - 5, t));
            return new Spot(home, turn(f, ahead(p, 0, true), ease(Refuel.LEAVE - 6, Refuel.LEAVE, t)), 0, 0);
        }
        if (t < b.come) return walk(p, len, (t - Refuel.LEAVE) / (b.come - Refuel.LEAVE), true, cap);
        if (t < b.back) {
            float k = ease(b.come, b.come + 6, t);
            return new Spot(last, turn(turn(ahead(p, len, true), cap, k), ahead(p, len, false), ease(b.back - 7, b.back, t)), len, 0);
        }
        if (t < b.home) return walk(p, len, (t - b.back) / (b.home - b.back), false, nozzle);
        Vec3 eye = Scene.on() ? flat(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(home)) : car;
        return new Spot(home, turn(turn(ahead(p, 0, false), nozzle, ease(b.home, b.home + 5, t)), eye, ease(b.hang + 3, b.bye, t)), 0, 0);
    }

    private static Vec3 flat(Vec3 v) {
        double l = Math.hypot(v.x, v.z);
        return l < 1e-3 ? new Vec3(0, 0, 1) : new Vec3(v.x / l, 0, v.z / l);
    }

    /** Повернуться по короткой дуге. */
    private static Vec3 turn(Vec3 a, Vec3 b, float k) {
        if (k <= 0) return a;
        if (k >= 1) return b;
        double x = Math.atan2(a.x, a.z), y = Math.atan2(b.x, b.z), d = Mth.wrapDegrees(Math.toDegrees(y - x));
        x += Math.toRadians(d) * k;
        return new Vec3(Math.sin(x), 0, Math.cos(x));
    }

    private static Vec3 at(List<Vec3> p, double way) {
        for (int i = 1; i < p.size(); i++) {
            double l = p.get(i).distanceTo(p.get(i - 1));
            if (way <= l) return l < 1e-6 ? p.get(i) : p.get(i - 1).lerp(p.get(i), way / l);
            way -= l;
        }
        return p.get(p.size() - 1);
    }

    /** Куда он идёт в этой точке дороги: углы срезаны, поворачивает плавно. */
    private static Vec3 ahead(List<Vec3> p, double way, boolean there) {
        Vec3 d = at(p, way + 0.45).subtract(at(p, Math.max(0, way - 0.45)));
        return flat(there ? d : d.reverse());
    }

    private static Spot walk(List<Vec3> p, double len, float k, boolean there, Vec3 end) {
        double way = len * (there ? k : 1 - k);
        float near = Arrival.soft(Math.min(k, 1 - k) * (float) len / 0.35F);
        return new Spot(at(p, way), ahead(p, way, there), way, near);
    }

    // ---------------------------------------------------------------- такт
    static void tick(PumpBlockEntity b) {
        if (!b.busy() || !(b.getLevel().getEntity(b.car) instanceof CarEntity c)) return;
        float t = b.time(0);
        if (t == 2 || t == b.go + 5) sound(b, t == 2 ? CityGarage.GATE_PASS.get() : CityGarage.GONE.get(), t == 2 ? 1.25F : 1);
        Spot now = spot(b, c, t), was = spot(b, c, t - 1);
        if (now.moves > 0.2F && Mth.floor(now.way / 0.78) != Mth.floor(was.way / 0.78)) {
            BlockPos q = BlockPos.containing(now.at.x, now.at.y - 0.05, now.at.z);
            SoundType s = b.getLevel().getBlockState(q).getSoundType(b.getLevel(), q, null);
            b.getLevel().playLocalSound(now.at.x, now.at.y, now.at.z, s.getStepSound(), SoundSource.NEUTRAL, s.getVolume() * 0.22F, s.getPitch(), false);
        }
    }

    private static void sound(PumpBlockEntity b, net.minecraft.sounds.SoundEvent s, float pitch) {
        Vec3 p = b.plan.path().get(0);
        b.getLevel().playLocalSound(p.x, p.y + 1, p.z, s, SoundSource.NEUTRAL, 0.6F, pitch, false);
    }

    // ---------------------------------------------------------------- пистолет в руке
    /** Точка мира от угла колонки: далеко от начала мира float уже дрожит, поэтому вычитаем до него. */
    static Vector3f from(BlockPos o, Vec3 p) { return new Vector3f((float) (p.x - o.getX()), (float) (p.y - o.getY()), (float) (p.z - o.getZ())); }

    /** Кончик пистолета, пока он в руке. */
    static Vector3f tip(Spot s, BlockPos o) {
        Vector3f f = s.face.toVector3f(), side = new Vector3f(-f.z, 0, f.x);
        return from(o, s.at).add(new Vector3f(f).mul(0.62F)).add(side.mul(0.36F)).add(0, 0.82F + 0.02F * Mth.sin((float) (s.way / 0.78 * Math.PI)) * s.moves, 0);
    }

    static Vector3f into(Spot s) { return s.face.toVector3f().add(0, -0.25F, 0).normalize(); }

    // ---------------------------------------------------------------- рисунок; pose — в углу блока колонки
    static void draw(PumpBlockEntity b, CarEntity c, float t, PoseStack pose, MultiBufferSource buf, Vector3f tip, Vector3f into) {
        if (Arrival.body == null || t < 0 || t > b.end) return;
        Spot s = spot(b, c, t);
        BlockPos o = b.getBlockPos();
        int light = LevelRenderer.getLightColor(b.getLevel(), BlockPos.containing(s.at.x, s.at.y + 1, s.at.z));
        float in = 1 - ease(3, 15, t), out = ease(b.go, b.end - 2, t), gone = Math.max(in, out);
        pose.pushPose();
        pose.translate(s.at.x - o.getX(), s.at.y - o.getY(), s.at.z - o.getZ());
        if (t < 24) Arrival.circle(pose.last().pose(), buf, 0.62F * ease(0, 7, t), 1 - ease(14, 23, t), t);
        if (t > b.go - 8) Arrival.circle(pose.last().pose(), buf, 0.62F * ease(b.go - 8, b.go, t), 1 - ease(b.end - 7, b.end, t), t);
        if (gone < 1) {
            var m = Arrival.body;
            Arrival.rest();
            // ---- ноги и плечи
            float step = (float) (s.way / 0.78 * Math.PI), sw = Mth.sin(step) * 0.62F * s.moves, idle = Mth.sin(t * 0.11F) * 0.03F;
            m.rightLeg.xRot = sw;
            m.leftLeg.xRot = -sw;
            m.leftArm.xRot = sw * 0.75F;
            m.leftArm.zRot = -0.06F - idle;
            m.rightArm.xRot = -sw * 0.75F;
            m.rightArm.zRot = 0.06F + idle;
            // ---- правая рука: снимает пистолет, несёт, держит в баке, вешает
            Vector3f hold = new Vector3f(tip).add(new Vector3f(into).mul(-Refuel.HANDLE)).sub(from(o, s.at));
            float grab = ease(Refuel.TAKE - 7, Refuel.TAKE, t) * (1 - ease(b.hang + 1, b.hang + 7, t));
            if (grab > 0) arm(m.rightArm, s, hold, true, grab);
            // ---- пока льётся: левая на поясе, смотрит на бак, раз взглянул на хозяина
            float at = ease(b.come + 2, b.plug, t) * (1 - ease(b.out, b.back - 2, t));
            if (at > 0) {
                float look = ease(b.pour + 26, b.pour + 34, t) * (1 - ease(b.pour + 58, b.pour + 66, t));
                m.leftArm.xRot = Mth.lerp(at, m.leftArm.xRot, 0.42F);
                m.leftArm.zRot = Mth.lerp(at, m.leftArm.zRot, -0.62F);
                m.leftArm.yRot = at * 0.55F;
                m.head.xRot = at * Mth.lerp(look, 0.30F, 0.02F);
                m.head.yRot = at * Mth.lerp(look, 0.32F, -0.75F * b.plan.side());
                m.body.yRot = at * 0.05F;
            }
            // ---- здоровается и прощается
            float hi = ease(Refuel.WAVE + 1, Refuel.WAVE + 6, t) * (1 - ease(Refuel.TAKE - 14, Refuel.TAKE - 8, t)), bye = ease(b.bye + 1, b.bye + 6, t) * (1 - ease(b.go - 4, b.go + 3, t)), up = Math.max(hi * 0.9F, bye);
            if (up > 0) {
                boolean left = pumpOnRight(b, s);                             // машет той рукой, что дальше от колонки
                ModelPart a = left ? m.leftArm : m.rightArm;
                a.xRot = Mth.lerp(up, a.xRot, 0);
                a.yRot = Mth.lerp(up, a.yRot, 0);
                a.zRot = Mth.lerp(up, a.zRot, (left ? -1 : 1) * (2.62F + Mth.sin(t * 0.55F) * 0.28F));
                m.head.zRot = up * (left ? -0.09F : 0.09F);
            }
            pose.pushPose();
            pose.translate(0, out * out * 0.35F, 0);
            pose.mulPose(Axis.YP.rotationDegrees((float) Math.toDegrees(Math.atan2(s.face.x, s.face.z)) + 180));
            pose.scale(-K, -K, K);
            pose.translate(0, -1.501F + Math.abs(Mth.cos(step)) * 0.02F * s.moves, 0);
            Arrival.draw(pose, buf, light, 1 - gone);
            pose.popPose();
        }
        Arrival.sparks(pose.last().pose(), buf, in > 0 ? 1 - in : out);
        pose.popPose();
    }

    private static boolean pumpOnRight(PumpBlockEntity b, Spot s) {
        Vec3 d = Vec3.atBottomCenterOf(b.getBlockPos()).subtract(s.at);
        return d.x * -s.face.z + d.z * s.face.x > 0;
    }

    /** Дотянуться рукой до точки (от ног). */
    private static void arm(ModelPart a, Spot s, Vector3f d, boolean right, float k) {
        Vector3f f = s.face.toVector3f();
        float fwd = d.dot(f), side = d.x * -f.z + d.z * f.x, px = right ? -5 : 5;
        float x = -side / K * 16 - px, y = (1.501F - d.y / K) * 16 - 2, z = -fwd / K * 16, len = Math.max(1, Mth.sqrt(x * x + y * y + z * z));
        a.xRot = Mth.lerp(k, a.xRot, -(float) Math.acos(Mth.clamp(y / len, -1, 1)));
        a.yRot = Mth.lerp(k, a.yRot, (float) Math.atan2(-x, -z));
        a.zRot = Mth.lerp(k, a.zRot, 0);
        a.yScale = Mth.lerp(k, 1, Mth.clamp(len / 10, 0.86F, 1.22F));
    }

    private Attendant() {}
}
