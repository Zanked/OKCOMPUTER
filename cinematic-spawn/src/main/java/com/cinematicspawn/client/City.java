package com.cinematicspawn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.cinematicspawn.Spot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Городские сценки: такси, лифт из-под земли и складная телефонная будка. Это только рисунок — ни блоков, ни мобов в мире не появляется. */
public final class City {
    private static final float U = 1 / 32F, WHEEL = 11.5F * U;
    private static final int OV = OverlayTexture.NO_OVERLAY;
    private static final RenderType SOLID = RenderType.entityCutoutNoCull(Mesh.TEXTURE);

    static float yaw(Vec3 d) { return (float) Math.toDegrees(Math.atan2(-d.x, d.z)); }
    private static float soft(float v) { return Glow.soft(v); }
    private static float part(float t, float a, float b) { return Mth.clamp((t - a) / (b - a), 0, 1); }

    private static Vec3 cam() { return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(); }

    private static int lightAt(Scene q, Vec3 p) {
        BlockPos b = BlockPos.containing(p.x, p.y + 1.3, p.z), up = b.above();
        int x = LevelRenderer.getLightColor(q.level, b), y = LevelRenderer.getLightColor(q.level, up);
        return LightTexture.pack(Math.max(LightTexture.block(x), LightTexture.block(y)), Math.max(LightTexture.sky(x), LightTexture.sky(y)));
    }

    private static void mesh(Mesh m, String part, PoseStack pose, VertexConsumer vc, int light, int inner, boolean glass) { Mesh.draw(m.part(part), pose.last(), vc, light, inner, OV, -1, glass, true, true); }

    private static void shade(PoseStack pose, MultiBufferSource buf, float w, float l, float a) {
        if (a <= 0.01F) return;
        pose.pushPose();
        pose.translate(0, 0.02F, 0);
        pose.scale(w, 1, l);
        Glow.ring(buf.getBuffer(Glow.SHADE), pose.last().pose(), 0, 0, 0, 0, 0.55F, (int) (a * 120) << 24, (int) (a * 100) << 24);
        Glow.ring(buf.getBuffer(Glow.SHADE), pose.last().pose(), 0, 0, 0, 0.55F, 1, (int) (a * 100) << 24, 0);
        pose.popPose();
    }

    private static void foot(PoseStack pose, MultiBufferSource buf, Vec3 p, float a) {
        Vec3 c = cam();
        pose.pushPose();
        pose.translate(p.x - c.x, p.y - c.y, p.z - c.z);
        shade(pose, buf, 0.5F, 0.5F, a);
        pose.popPose();
    }

    // ---------------------------------------------------------------- такси
    static final int STOP = 24, GO = 58;

    /** Где середина такси вдоль улицы: 0 — у игрока. */
    static double road(int plan, float t) {
        if (t < STOP) {
            double u = 1 - Mth.clamp(t / STOP, 0, 1);
            return -(Spot.from(plan) + 3) * Math.pow(u, 1.9);
        }
        double u = part(t, GO, GO + 34);
        return (Spot.to(plan) + 3) * u * u * (1.6 - 0.6 * u);
    }

    public static Vec3 taxiAt(Vec3 p, int plan, double s) {
        Vec3 d = Spot.dir(plan), left = new Vec3(d.z, 0, -d.x);
        return p.add(left.scale(Spot.SIDE)).add(d.scale(Spot.AHEAD + s));
    }

    static void taxi(Scene q, PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 p, float t, float pt, boolean near) {
        int plan = q.s.plan();
        Vec3 d = Spot.dir(plan), left = new Vec3(d.z, 0, -d.x), c = cam();
        float yaw = yaw(d);
        double s = road(plan, t);
        Vec3 car = taxiAt(p, plan, s);
        if (t > 0 && !near && (t < q.length() || q.self && Film.holds(q)) && !(Math.abs(s) > Spot.from(plan) - 1.6 && t < STOP)) passenger(q, pose, buf, p, car, d, left, yaw, t, pt);
        // ---- рамки света на концах пути
        int col = q.s.color();
        for (int i = 0; i < 2; i++) {
            float on = i == 0 ? soft(part(t, -9, 0)) * (1 - soft(part(t, 11, 20))) : soft(part(t, GO + 2, GO + 12)) * (1 - soft(part(t, GO + 31, GO + 39)));
            if (on <= 0.01F) continue;
            Vec3 g = taxiAt(p, plan, i == 0 ? -Spot.from(plan) : Spot.to(plan));
            pose.pushPose();
            pose.translate(g.x - c.x, g.y - c.y + 0.01, g.z - c.z);
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
            Glow.gate(buf.getBuffer(Glow.TYPE), pose.last().pose(), 1.62F, 2.55F, col, on, t);
            pose.popPose();
        }
        if (t <= 0 || t >= GO + 34) return;
        // ---- машина
        Mesh m = Mesh.get("taxi");
        int light = lightAt(q, car), room = LightTexture.pack(Math.max(LightTexture.block(light), 11), LightTexture.sky(light));
        float open = soft(part(t, 20, 27)) * (1 - soft(part(t, 50, 56))), spin = (float) (s / WHEEL), brake = t < STOP + 4 ? Mth.sin(part(t, STOP - 7, STOP + 4) * Mth.PI) * 1.5F : -Mth.sin(part(t, GO, GO + 14) * Mth.PI) * 1.5F;
        pose.pushPose();
        pose.translate(car.x - c.x, car.y - c.y, car.z - c.z);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        boolean half = false;
        double edge = t < STOP ? -Spot.from(plan) - s : Spot.to(plan) - s;    // где рамка относительно машины
        if (Math.abs(edge) < 2.6) {
            Matrix4f f = pose.last().pose();
            Vector3f a = f.transformPosition(new Vector3f(0, 0, (float) edge)), n = f.transformDirection(new Vector3f(0, 0, t < STOP ? 1 : -1));
            Mesh.cut(n.x, n.y, n.z, -(n.x * a.x + n.y * a.y + n.z * a.z));
            half = true;
        }
        boolean all = t < STOP ? edge > 2.6 : edge < -2.6;
        if (!all) {
            if (!half) shade(pose, buf, 1.75F, 3.0F, 1);
            VertexConsumer vc = buf.getBuffer(SOLID);
            for (int side = -1; side <= 1; side += 2) for (int z = 0; z < 2; z++) {
                pose.pushPose();
                pose.translate(side * 34.6F * U, WHEEL, (z == 0 ? 47 : -46) * U);
                if (side < 0) pose.mulPose(Axis.YP.rotationDegrees(180));
                pose.mulPose(Axis.XP.rotation(side * spin));
                mesh(m, "wheel", pose, vc, light, light, false);
                pose.popPose();
            }
            pose.translate(0, Mth.sin((q.age + pt) * 2.6F) * 0.002F, 0);
            pose.mulPose(Axis.XP.rotationDegrees(brake));
            driver(pose, vc, room, q.age + pt);
            mesh(m, "body", pose, vc, light, room, false);
            doors(m, pose, vc, light, room, open, false);
            VertexConsumer glass = buf.getBuffer(Glow.GLASS);
            mesh(m, "body", pose, glass, light, room, true);
            doors(m, pose, glass, light, room, open, true);
        }
        Mesh.whole();
        pose.popPose();
    }

    /**
     * Сидит сзади, поворачивается к открытой двери, пригибается под крышей, ставит ноги на землю и отходит.
     * Числа — место в машине: вбок от середины к двери и вдоль кузова; проём — от -0.95 до 0.05.
     */
    private static void passenger(Scene q, PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 p, Vec3 car, Vec3 d, Vec3 left, float yaw, float t, float pt) {
        float walk = soft(part(t, 34, 51)), side = Mth.lerp(walk, 0.42F + 0.08F * soft(part(t, 28, 35)), (float) Spot.SIDE);
        float along = Mth.lerp(soft(part(t, 28, 36)), -1.25F, -0.48F);
        along = Mth.lerp(soft(part(t, 40, 51)), along, (float) -Spot.AHEAD);
        Vec3 at = car.subtract(left.scale(side)).add(d.scale(along));
        at = new Vec3(at.x, Mth.lerp(soft(part(t, 36, 43)), car.y + 0.04, p.y), at.z);
        float out = yaw(left.scale(-1)), face = t < 46 ? Mth.rotLerp(soft(part(t, 26, 34)), yaw, out) : Mth.rotLerp(soft(part(t, 46, 57)), out, q.actor.getViewYRot(pt));
        float speed = 0.62F * soft(part(t, 40, 43)) * (1 - soft(part(t, 47, 51)));
        if (side > 1.2F) foot(pose, buf, at, soft((side - 1.2F) / 0.5F));
        Puppet.sit = 1 - soft(part(t, 36, 43));
        Puppet.lean = 0.10F * (1 - soft(part(t, 30, 34))) + 0.78F * soft(part(t, 31, 36)) * (1 - soft(part(t, 40, 47)));
        try {
            q.whole(pose, t < 44 ? Shards.empty(buf) : buf, at, t > 57 ? Float.NaN : face, side, speed, pt);
        } finally {
            Puppet.sit = Puppet.lean = 0;
        }
    }

    /** Стоит ли этот прохожий прямо в машине: тогда его пока не видно. */
    static boolean inside(Scene q, net.minecraft.world.entity.Entity e, float pt) {
        float t = q.time(pt) - q.s.delay();
        if (t <= 0 || t >= GO + 34) return false;
        Vec3 d = Spot.dir(q.s.plan()), v = e.position().subtract(taxiAt(q.place(pt), q.s.plan(), road(q.s.plan(), t)));
        return Math.abs(v.y) < 2 && Math.abs(v.x * d.x + v.z * d.z) < 2.6 && Math.abs(v.x * d.z - v.z * d.x) < 1.5;
    }

    private static void doors(Mesh m, PoseStack pose, VertexConsumer vc, int light, int room, float open, boolean glass) {
        for (int i = 0; i < 2; i++) {
            Mesh.Part d = m.part("door" + i);
            pose.pushPose();
            pose.translate(d.px, d.py, d.pz);
            if (i == 0) pose.mulPose(Axis.YP.rotationDegrees(open * 86));
            Mesh.draw(d, pose.last(), vc, light, room, OV, -1, glass, true, true);
            pose.popPose();
        }
    }

    private static void driver(PoseStack pose, VertexConsumer vc, int light, float time) {
        Mesh m = Mesh.get("driver");
        float breath = Mth.sin(time * 0.09F) * 0.012F;
        pose.pushPose();
        pose.translate(15.5F * U, 23.6F * U, U);
        pose.scale(0.92F, 0.92F, 0.92F);
        limb(m, "legs", pose, vc, light, 0, 0);
        limb(m, "torso", pose, vc, light, 0, 0);
        limb(m, "head", pose, vc, light, Mth.sin(time * 0.05F) * 0.25F, 0.05F + breath);
        limb(m, "rarm", pose, vc, light, 0.19F, -1.54F + breath);
        limb(m, "larm", pose, vc, light, -0.19F, -1.54F + breath);
        pose.popPose();
    }

    private static void limb(Mesh m, String name, PoseStack pose, VertexConsumer vc, int light, float yaw, float pitch) {
        Mesh.Part p = m.part(name);
        pose.pushPose();
        pose.translate(p.px, p.py, p.pz);
        if (yaw != 0) pose.mulPose(Axis.YP.rotation(yaw));
        if (pitch != 0) pose.mulPose(Axis.XP.rotation(pitch));
        Mesh.draw(p, pose.last(), vc, light, OV, -1, false, true);
        pose.popPose();
    }

    // ---------------------------------------------------------------- лифт
    static void lift(Scene q, PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 p, float t, float pt, boolean near) {
        Vec3 d = Spot.dir(q.s.plan()), at = p.subtract(d.scale(Spot.LIFT)), c = cam();
        float yaw = yaw(d);
        float up = soft(part(t, 4, 26)) * (1 - soft(part(t, 58, 78))), y = (up - 1) * 3.05F, hatch = soft(part(t, 0, 7)) * (1 - soft(part(t, 77, 85))), open = soft(part(t, 28, 35)) * (1 - soft(part(t, 50, 57)));
        if (t > 4 && !near && (t < q.length() || q.self && Film.holds(q))) {
            float k = part(t, 33, 50), step = soft(k);
            Vec3 in = at.add(0, y + 0.10, 0), way = p.subtract(in), w = in.add(way.x * step, way.y * soft(part(k, 0.35F, 0.5F)), way.z * step);
            float own = q.actor.getViewYRot(pt), face = Mth.rotLerp(soft(part(t, 45, 53)), yaw, own), speed = k > 0 && k < 1 ? 0.75F * Mth.sin(k * Mth.PI) : 0;
            if (k > 0.45F) foot(pose, buf, w, 1);
            q.whole(pose, t < 36 ? Shards.empty(buf) : buf, w, t > 53 ? Float.NaN : face, (float) (way.horizontalDistance() * step), speed, pt);
        }
        if (t <= 0 || hatch <= 0.001F) return;
        Mesh m = Mesh.get("lift");
        int light = lightAt(q, at), room = LightTexture.pack(14, LightTexture.sky(light));
        pose.pushPose();
        pose.translate(at.x - c.x, at.y - c.y + 0.012, at.z - c.z);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        VertexConsumer vc = buf.getBuffer(SOLID);
        mesh(m, "pit", pose, vc, light, light, false);
        for (int i = 0; i < 2; i++) {
            Mesh.Part l = m.part(i == 0 ? "leafL" : "leafR");
            pose.pushPose();
            pose.translate(l.px, l.py, l.pz);
            pose.mulPose(Axis.ZP.rotationDegrees((i == 0 ? 1 : -1) * hatch * 174));
            Mesh.draw(l, pose.last(), vc, light, OV, -1, false, true);
            pose.popPose();
        }
        if (y > -3) {                                                        // всё, что ниже земли, не рисуется: под полом может быть комната
            Matrix4f f = pose.last().pose();
            Vector3f a = f.transformPosition(new Vector3f(0, 0.02F, 0)), n = f.transformDirection(new Vector3f(0, 1, 0));
            if (y < -0.01F) Mesh.cut(n.x, n.y, n.z, -(n.x * a.x + n.y * a.y + n.z * a.z));
            pose.translate(0, y, 0);
            mesh(m, "cab", pose, vc, light, room, false);
            Mesh.Part r = m.part("arrow");
            pose.pushPose();
            pose.translate(r.px, r.py, r.pz);
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(up, 68, -48)));
            Mesh.draw(r, pose.last(), vc, light, OV, -1, false, true);
            pose.popPose();
            for (int i = -1; i <= 1; i += 2) {
                pose.pushPose();
                pose.translate(i * open * 12.4F * U, 0, 0);
                mesh(m, i < 0 ? "left" : "right", pose, vc, light, room, false);
                pose.popPose();
            }
            Mesh.whole();
        }
        pose.popPose();
    }

    // ---------------------------------------------------------------- будка
    private static final String[] WALLS = {"back", "left", "right", "front"};
    private static final float[] TURN = {180, -90, 90, 0};

    /** Чуть перелетает и возвращается: стенка встаёт на место со щелчком. */
    private static float snap(float v) {
        v = Mth.clamp(v, 0, 1) - 1;
        return 1 + 2.1F * v * v * v + 1.1F * v * v;
    }

    static void booth(Scene q, PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 p, float t, float pt, boolean near) {
        Vec3 c = cam();
        boolean in = q.s.in();
        float a = t - 17, n = 18;
        // ---- игрок внутри
        float lift = 0.064F * soft(part(t, 2, 5)) * (1 - soft(part(t, 45, 48)));
        Vec3 at = p.add(0, lift, 0);
        if (in ? a > 0 && a < n : a < n) q.pieces(pose, buf, at, in ? Float.NaN : q.s.yaw(), Math.max(0, a) / n, in, -99, 0.26F, true, pt);
        else if (in && a >= n && !near && (t < q.length() || q.self && Film.holds(q))) q.whole(pose, t < 40 ? Shards.empty(buf) : buf, at, Float.NaN, 0, 0, pt);
        float base = soft(part(t, 0, 3)) * (1 - soft(part(t, 45, 48)));
        if (base <= 0.001F) return;
        Mesh m = Mesh.get("booth");
        int light = lightAt(q, p), room = LightTexture.pack(Math.max(12, LightTexture.block(light)), LightTexture.sky(light));
        pose.pushPose();
        pose.translate(p.x - c.x, p.y - c.y + 0.01, p.z - c.z);
        // светится изнутри, пока игрок собирается
        float on = soft(part(t, 13, 20)) * (1 - soft(part(t, 34, 42)));
        Glow.ring(buf.getBuffer(Glow.TYPE), pose.last().pose(), 0, 0.02F, 0, 0.7F, 1.9F, Glow.tint(q.s.color(), 0.2F, 0.4F * on), Glow.tint(q.s.color(), 0.1F, 0));
        pose.mulPose(Axis.YP.rotationDegrees(-yaw(Spot.dir(q.s.plan()))));
        shade(pose, buf, 1.2F, 1.2F, base);
        pose.pushPose();
        pose.scale(base, 1, base);
        VertexConsumer vc = buf.getBuffer(SOLID);
        mesh(m, "base", pose, vc, light, light, false);
        pose.popPose();
        float hum = t > 13 && t < 34 ? Mth.sin(t * 2.4F) * 0.35F * on : 0;     // звонит — чуть дрожит
        for (int pass = 0; pass < 2; pass++) {
            VertexConsumer v = pass == 0 ? buf.getBuffer(SOLID) : buf.getBuffer(Glow.GLASS);
            for (int i = 0; i < 4; i++) {
                float up = snap((t - 2 - i * 1.6F) / 7.5F) * (1 - soft(part(t, 37 + i * 1.2F, 44 + i * 0.6F)));
                if (up <= 0.01F) continue;
                Mesh.Part w = m.part(WALLS[i]);
                pose.pushPose();
                pose.translate(w.px, w.py, w.pz);
                pose.mulPose(Axis.YP.rotationDegrees(TURN[i]));
                pose.mulPose(Axis.XP.rotationDegrees(90 * (1 - up)));
                Mesh.draw(w, pose.last(), v, room, OV, -1, pass == 1, true);
                pose.popPose();
            }
            float down = part(t, 9.5F, 14), off = soft(part(t, 35, 40));
            if (pass == 0 && down > 0 && off < 1) {
                Mesh.Part r = m.part("roof");
                float hop = down < 1 ? (1 - down * down) * 1.6F : Mth.sin(Math.min(1, (t - 14) / 4) * Mth.PI) * 0.05F, big = Math.min(1, down * 3) * (1 - off);
                pose.pushPose();
                pose.translate(r.px, r.py + hop + off * 1.2F, r.pz);
                pose.mulPose(Axis.YP.rotationDegrees(hum));
                pose.scale(big, big, big);
                Mesh.draw(r, pose.last(), v, room, OV, -1, false, true);
                pose.popPose();
            }
        }
        pose.popPose();
    }

    private City() {}
}
