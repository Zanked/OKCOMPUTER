package com.gruppa.client;

import com.gruppa.block.GearBlock;
import com.gruppa.block.GearBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Лучи прожекторов и лазеров. Луч — две вложенные воронки: край гаснет сам, если смотреть на него вскользь. Вдали граней меньше. */
final class Beams {
    private static final int MOST = 16;
    private static final float[] SIN = new float[MOST + 1], COS = new float[MOST + 1];
    private static final float[][] NEAR = new float[2][MOST + 1];

    static {
        for (int i = 0; i <= MOST; i++) {
            SIN[i] = (float) Math.sin(Math.PI * 2 * i / MOST);
            COS[i] = (float) Math.cos(Math.PI * 2 * i / MOST);
        }
    }

    /** Начало координат — середина блока; eye — глаза относительно неё. */
    static void draw(GearBlockEntity e, PoseStack pose, VertexConsumer v, Vector3f eye) {
        if (e.kind() == GearBlock.SPOT && e.show instanceof Lights.Spot s && s.power > 0.02F) {
            float far = eye.length();
            int step = far > 30 ? 2 : 1;
            if (s.side != null) pool(v, pose.last(), s, step);
            pose.mulPose(Axis.YP.rotationDegrees(-s.yaw));
            pose.mulPose(Axis.XP.rotationDegrees(s.pitch));
            Vector3f q = new Vector3f(eye).rotateY(s.yaw * RAD).rotateX(-s.pitch * RAD);
            cone(v, pose.last(), s, q, 1, far > 30 ? 0.30F : 0.20F, step);
            if (far <= 30) cone(v, pose.last(), s, q, 0.5F, 0.16F, step);
        } else if (e.kind() == GearBlock.LASER && e.show instanceof Lights.Laser l && l.power > 0.02F) laser(e, l, pose, v, eye);
    }

    private static final float RAD = (float) Math.PI / 180;

    private static float fade(float z) {
        float t = Math.max(0, 1 - z / ((float) Lights.LENGTH + 1.5F));
        return t * t * 0.75F + t * 0.25F;
    }

    private static float wide(float z) { return 0.16F + z * 0.135F; }

    /** Воронка кусками: яркость каждой точки — по тому, насколько прямо на неё смотрят. */
    private static void cone(VertexConsumer v, PoseStack.Pose p, Lights.Spot s, Vector3f eye, float thick, float glow, int step) {
        float z0 = 0.26F, end = Math.max(0.5F, s.length);
        int rings = 3;
        ring(NEAR[0], s, eye, z0, thick, glow, step);
        float za = z0;
        for (int r = 1; r <= rings; r++) {
            float zb = z0 + (end - z0) * r * r / (rings * rings), ra = wide(za) * thick, rb = wide(zb) * thick;
            float[] near = NEAR[(r - 1) % 2], far = NEAR[r % 2];
            ring(far, s, eye, zb, thick, glow, step);
            for (int i = 0; i < MOST; i += step) {
                int j = i + step;
                put(v, p, COS[i] * ra, SIN[i] * ra, za, s, near[i]);
                put(v, p, COS[j] * ra, SIN[j] * ra, za, s, near[j]);
                put(v, p, COS[j] * rb, SIN[j] * rb, zb, s, far[j]);
                put(v, p, COS[i] * rb, SIN[i] * rb, zb, s, far[i]);
            }
            za = zb;
        }
    }

    private static void ring(float[] a, Lights.Spot s, Vector3f eye, float z, float thick, float glow, int step) {
        float r = wide(z) * thick, k = glow * s.power * s.seen * fade(z);
        for (int i = 0; i <= MOST; i += step) {
            float dx = eye.x - COS[i] * r, dy = eye.y - SIN[i] * r, dz = eye.z - z, d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float face = Math.abs(COS[i] * dx + SIN[i] * dy) / Math.max(0.01F, d);
            a[i] = k * face * face * Math.min(1, d / 1.5F);                 // вплотную к глазам луч не слепит
        }
    }

    private static void put(VertexConsumer v, PoseStack.Pose p, float x, float y, float z, Lights.Spot s, float a) { v.addVertex(p, x, y, z).setColor(s.r, s.g, s.b, Math.min(1, a)); }

    /** Пятно там, куда луч упёрся. */
    private static void pool(VertexConsumer v, PoseStack.Pose p, Lights.Spot s, int step) {
        Vec3 d = s.dir();
        Direction n = s.side;
        Vector3f c = new Vector3f((float) d.x, (float) d.y, (float) d.z).mul(s.length).add(n.step().mul(0.02F));
        Vector3f a = n.getAxis() == Direction.Axis.Y ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), b = n.step().cross(a);
        float r = wide(s.length), k = 0.42F * s.power * (0.3F + 0.7F * s.seen) * (0.35F + 0.65F * fade(s.length));
        for (int i = 0; i < MOST; i += step) for (int q = 0; q < 2; q++) {
            float in = r * (q == 0 ? 0 : 0.62F), out = r * (q == 0 ? 0.62F : 1.15F), ka = q == 0 ? k : k * 0.72F, kb = q == 0 ? k * 0.72F : 0;
            spot(v, p, c, a, b, i, in, s, ka);
            spot(v, p, c, a, b, i + step, in, s, ka);
            spot(v, p, c, a, b, i + step, out, s, kb);
            spot(v, p, c, a, b, i, out, s, kb);
        }
    }

    private static void spot(VertexConsumer v, PoseStack.Pose p, Vector3f c, Vector3f a, Vector3f b, int i, float r, Lights.Spot s, float k) {
        put(v, p, c.x + (a.x * COS[i] + b.x * SIN[i]) * r, c.y + (a.y * COS[i] + b.y * SIN[i]) * r, c.z + (a.z * COS[i] + b.z * SIN[i]) * r, s, k);
    }

    /** Веер лазера: каждый луч — лента, повёрнутая к глазам, яркая нить в мягком ореоле. */
    private static void laser(GearBlockEntity e, Lights.Laser l, PoseStack pose, VertexConsumer v, Vector3f eye) {
        PoseStack.Pose p = pose.last();
        float y = e.getBlockState().getValue(GearBlock.HANGING) ? 0.24F : -0.24F, r = l.r, g = l.g, b = l.b;
        Direction f = e.getBlockState().getValue(GearBlock.FACING);
        Vector3f from = new Vector3f(f.getStepX() * 0.24F, y, f.getStepZ() * 0.24F);
        for (int i = 0; i < Lights.Laser.BEAMS; i++) {
            Vec3 w = l.dir(i);
            Vector3f d = new Vector3f((float) w.x, (float) w.y, (float) w.z), side = new Vector3f(d).cross(new Vector3f(eye).sub(from));
            if (side.lengthSquared() < 1e-6F) continue;
            side.normalize();
            float k = l.power * l.seen, len = l.length[i];
            Vector3f to = new Vector3f(d).mul(len).add(from);
            for (int q = 0; q < 2; q++) {
                float wide = q == 0 ? 0.055F : 0.011F, a = k * (q == 0 ? 0.22F : 0.95F), end = a * (q == 0 ? 0.25F : 0.55F), m = q == 0 ? 0 : 0.55F;
                for (int s = -1; s <= 1; s += 2) {                         // от середины к краю гаснет
                    v.addVertex(p, from.x, from.y, from.z).setColor(r + (1 - r) * m, g + (1 - g) * m, b + (1 - b) * m, a);
                    v.addVertex(p, to.x, to.y, to.z).setColor(r + (1 - r) * m, g + (1 - g) * m, b + (1 - b) * m, end);
                    v.addVertex(p, to.x + side.x * wide * s, to.y + side.y * wide * s, to.z + side.z * wide * s).setColor(r, g, b, q == 0 ? 0 : end * 0.5F);
                    v.addVertex(p, from.x + side.x * wide * s, from.y + side.y * wide * s, from.z + side.z * wide * s).setColor(r, g, b, q == 0 ? 0 : a * 0.5F);
                }
            }
        }
    }

    private Beams() {}
}
