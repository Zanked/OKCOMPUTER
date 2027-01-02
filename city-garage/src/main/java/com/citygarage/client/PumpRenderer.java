package com.citygarage.client;

import com.citygarage.CityGarage;
import com.citygarage.block.PumpBlock;
import com.citygarage.block.PumpBlockEntity;
import com.citygarage.block.Refuel;
import com.citygarage.client.mesh.Mesh;
import com.citygarage.entity.CarEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Колонка: корпус, цифры на экране, пистолет — на месте, в руке заправщика или в баке — и шланг к нему одной гнутой трубкой. */
final class PumpRenderer implements BlockEntityRenderer<PumpBlockEntity> {
    private static final float U = 1 / 32F, FLY = 8;
    private static final int OV = OverlayTexture.NO_OVERLAY, AMBER = 0xFFFFC24B, WHITE = 0xFFFFF4D6, DIM = 0xFF8C8698;
    private static final int[] HOSE = {0xFF3E3A47, 0xFF55505F, 0xFF3E3A47, 0xFF2B2832};
    private static final int LINKS = 14;
    /** Где пистолет: кончик, куда смотрит, где у него верх — от угла блока. */
    private record Grip(Vector3f tip, Vector3f into, Vector3f up) {}

    @Override
    public void render(PumpBlockEntity b, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        double far = b.getBlockPos().getCenter().distanceToSqr(eye);
        float yaw = b.getBlockState().getValue(PumpBlock.FACING).toYRot();
        if (b.getLevel() != null) light = Math.max(light, LevelRenderer.getLightColor(b.getLevel(), b.getBlockPos().above()));
        boolean busy = b.busy() && b.getLevel() != null, near = far < 26 * 26 || busy;
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        Mesh m = Mesh.get(near ? "azs" : "azs_far");
        int paint = b.getBlockState().getBlock() instanceof PumpBlock p ? p.paint : com.citygarage.item.Paint.RED;
        Mesh.draw(m.part("body"), pose.last(), vc, light, OV, paint, false, true);
        if (near && far < 16 * 16) screen(b, pt, pose, buf);
        pose.popPose();
        if (!near) return;
        // ---- пистолет: на месте, в руке заправщика или в баке; с места на место перелетает плавно
        Grip rest = new Grip(own(yaw, 15.4F, 39.8F, 0), new Vector3f(0, 1, 0), turned(yaw, -1, 0, 0)), g = rest;
        CarEntity c = busy && b.getLevel().getEntity(b.car) instanceof CarEntity e ? e : null;
        float time = b.time(pt);
        double way = 0;
        if (c != null && time < b.end) {
            BlockPos o = b.getBlockPos();
            Attendant.Spot s = Attendant.spot(b, c, time);
            Vector3f in = Refuel.into(c, b.plan.side()).toVector3f();
            Grip hand = new Grip(Attendant.tip(s, o), Attendant.into(s), new Vector3f(0, 1, 0)), tank = new Grip(Attendant.from(o, Refuel.cap(c, b.plan.side())).add(new Vector3f(in).mul(0.035F)), in, new Vector3f(0, 1, 0));
            g = mix(rest, hand, Attendant.ease(Refuel.TAKE, Refuel.TAKE + FLY, time));
            g = mix(g, tank, Attendant.ease(b.plug - FLY, b.plug, time));
            g = mix(g, hand, Attendant.ease(b.out, b.out + FLY, time));
            g = mix(g, rest, Attendant.ease(b.hang - FLY, b.hang, time));
            way = s.way();
            Attendant.draw(b, c, time, pose, buf, g.tip, g.into);
        }
        Vector3f z = new Vector3f(g.into).negate(), x = new Vector3f(g.up).cross(z);
        if (x.lengthSquared() < 1e-4F) x.set(1, 0, 0);
        x.normalize();
        Vector3f y = new Vector3f(z).cross(x);
        Quaternionf q = new Matrix3f(x, y, z).getNormalizedRotation(new Quaternionf());
        int at = b.getLevel() == null ? light : LevelRenderer.getLightColor(b.getLevel(), BlockPos.containing(b.getBlockPos().getX() + g.tip.x + z.x * 0.4, b.getBlockPos().getY() + g.tip.y + 0.35, b.getBlockPos().getZ() + g.tip.z + z.z * 0.4));
        vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        pose.pushPose();
        pose.translate(g.tip.x, g.tip.y, g.tip.z);
        pose.mulPose(q);
        Mesh.draw(m.part("nozzle"), pose.last(), vc, at, OV, paint, false, true);
        pose.popPose();
        hose(b, m, yaw, g, z, y, pose.last().pose(), vc, light, at, way);
    }

    /** Точка колонки (в 1/32) от угла блока. */
    private static Vector3f own(float yaw, float x, float y, float z) { return new Vector3f(x * U, y * U, z * U).rotateY(-yaw * Mth.DEG_TO_RAD).add(0.5F, 0, 0.5F); }
    private static Vector3f turned(float yaw, float x, float y, float z) { return new Vector3f(x, y, z).rotateY(-yaw * Mth.DEG_TO_RAD); }

    private static Grip mix(Grip a, Grip b, float k) {
        if (k <= 0) return a;
        if (k >= 1) return b;
        Vector3f in = new Vector3f(a.into).lerp(b.into, k), up = new Vector3f(a.up).lerp(b.up, k);
        return new Grip(new Vector3f(a.tip).lerp(b.tip, k).add(0, Mth.sin(k * Mth.PI) * 0.06F, 0), in.lengthSquared() < 1e-4F ? new Vector3f(b.into) : in.normalize(), up.lengthSquared() < 1e-4F ? new Vector3f(b.up) : up);
    }

    // ---------------------------------------------------------------- шланг
    /** Кривая от выхода из колонки к рукоятке: чем ближе пистолет, тем ниже она провисает, но не под землю. */
    private static void hose(PumpBlockEntity b, Mesh mesh, float yaw, Grip g, Vector3f back, Vector3f top, Matrix4f m, VertexConsumer vc, int l0, int l1, double way) {
        Vector3f p0 = own(yaw, 12, 29.6F, -5), p3 = new Vector3f(g.tip).add(new Vector3f(back).mul(13.4F * U)).add(new Vector3f(top).mul(2.6F * U)), out = turned(yaw, 1, 0, 0);
        float d = p0.distance(p3), sag = Mth.clamp(1.15F - d * 0.10F, 0.25F, 1.1F), hung = 1 - Attendant.ease(0.45F, 1.3F, d), pull = Math.min(0.5F, 0.12F + d * 0.25F);
        Vector3f p1 = new Vector3f(p0).add(new Vector3f(out).mul(pull)).add(0, -sag * 0.9F, 0), p2 = new Vector3f(p3).add(new Vector3f(back).mul(pull * 0.8F)).add(0, -sag * 0.75F, 0);
        if (hung > 0) {                                                      // висит на месте: петля сбоку, её видно и спереди
            p1.lerp(new Vector3f(p0).add(new Vector3f(out).mul(0.06F)).add(0, -0.855F, 0), hung);
            p2.lerp(new Vector3f(p3).add(new Vector3f(out).mul(0.2F)).add(0, -0.76F, 0), hung);
        }
        float far = way < 0.9 ? 0 : Attendant.ease(0.9F, 2.4F, (float) way);      // ушёл от колонки — шланг лежит на земле там, где он прошёл
        Vector3f[] line = far > 0 ? floor(b, p0, p3, out, way) : null;
        int n = far > 0 ? 30 : LINKS;
        Vector3f[] all = new Vector3f[n + 1];
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n, s = 1 - t;
            all[i] = new Vector3f(p0).mul(s * s * s).add(new Vector3f(p1).mul(3 * s * s * t)).add(new Vector3f(p2).mul(3 * s * t * t)).add(new Vector3f(p3).mul(t * t * t));
            if (line != null) all[i].lerp(line[i], far);
            if (far < 1) all[i].y = Math.max(all[i].y, 0.035F * (1 - far) - 9 * far);
        }
        float[] uv = mesh.white();
        Vector3f was = null, ax = new Vector3f(), ay = new Vector3f(), pa = new Vector3f(), pb = new Vector3f();
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n;
            Vector3f p = all[i], dir = new Vector3f(all[Math.min(n, i + 1)]).sub(all[Math.max(0, i - 1)]);
            if (dir.lengthSquared() < 1e-8F) dir.set(0, 1, 0);
            dir.normalize();
            Vector3f x = i == 0 ? new Vector3f(dir).cross(Math.abs(dir.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0)) : new Vector3f(ax).sub(new Vector3f(dir).mul(ax.dot(dir)));
            x.normalize();
            Vector3f y = new Vector3f(dir).cross(x);
            if (was != null) for (int k = 0; k < 4; k++) {
                int light = t < 0.5F ? l0 : l1, c = HOSE[k];
                for (int v = 0; v < 4; v++) {
                    int e = k + (v == 1 || v == 2 ? 1 : 0) & 3;
                    float a = (e == 0 || e == 3 ? 1 : -1) * 0.024F, h = (e < 2 ? 1 : -1) * 0.024F;
                    Vector3f o = v < 2 ? was : p, xx = v < 2 ? ax : x, yy = v < 2 ? ay : y;
                    pa.set(o).add(xx.x * a + yy.x * h, xx.y * a + yy.y * h, xx.z * a + yy.z * h);
                    m.transformPosition(pa, pb);
                    vc.addVertex(pb.x, pb.y, pb.z, c, uv[0], uv[1], OV, light, 0, 1, 0);
                }
            }
            was = p;
            ax = x;
            ay = y;
        }
    }

    /** Шланг по дороге заправщика: спускается с колонки, лежит на земле, поднимается к руке. Углы сглажены. */
    private static Vector3f[] floor(PumpBlockEntity b, Vector3f p0, Vector3f p3, Vector3f out, double way) {
        BlockPos o = b.getBlockPos();
        java.util.List<Vector3f> l = new java.util.ArrayList<>();
        l.add(p0);
        l.add(new Vector3f(p0).add(new Vector3f(out).mul(0.30F)).add(0, -0.45F, 0));
        l.add(new Vector3f(p0.x + out.x * 0.38F, 0.04F, p0.z + out.z * 0.38F));
        double left = way - 0.75, gone = 0;
        var path = b.plan.path();
        for (int i = 1; i < path.size() && gone < left; i++) {
            double d = path.get(i).distanceTo(path.get(i - 1));
            Vec3 q = gone + d <= left ? path.get(i) : path.get(i - 1).lerp(path.get(i), (left - gone) / d);
            l.add(Attendant.from(o, q).add(0, 0.04F, 0));
            gone += d;
        }
        Vector3f last = l.get(l.size() - 1), low = new Vector3f(p3.x, last.y, p3.z).lerp(last, 0.35F);
        l.add(low);
        l.add(new Vector3f(p3).lerp(low, 0.25F).add(0, -0.18F, 0));
        l.add(p3);
        float[] at = new float[l.size()];
        for (int i = 1; i < at.length; i++) at[i] = at[i - 1] + l.get(i).distance(l.get(i - 1));
        float full = at[at.length - 1];
        Vector3f[] r = new Vector3f[31];
        for (int i = 0; i <= 30; i++) {
            float s = full * i / 30, w = Math.min(0.42F, Math.min(s, full - s));
            Vector3f sum = new Vector3f();
            for (int k = -3; k <= 3; k++) {
                float q = Mth.clamp(s + w * k / 3, 0, full);
                int j = 1;
                while (j < at.length - 1 && at[j] < q) j++;
                sum.add(new Vector3f(l.get(j - 1)).lerp(l.get(j), at[j] - at[j - 1] < 1e-5F ? 0 : (q - at[j - 1]) / (at[j] - at[j - 1])));
            }
            r[i] = sum.div(7);
        }
        return r;
    }

    // ---------------------------------------------------------------- экран
    /** Три окошка: сумма, литры и мелко цена литра. */
    private static void screen(PumpBlockEntity b, float pt, PoseStack pose, MultiBufferSource buf) {
        boolean idle = !b.busy() && b.litres == 0 || b.busy() && b.time(pt) < b.plug;
        float l = b.poured(pt);
        int cents = b.busy() ? Math.min(b.sum, Math.round(b.sum * l / Math.max(0.01F, b.litres))) : b.sum;
        String sum = b.dollars ? String.format(java.util.Locale.ROOT, "$%d.%02d", cents / 100, cents % 100) : "\u25C6 " + cents;
        boolean cash = ClientHooks.dollars();
        line(pose, buf, idle ? cash ? "$0.00" : "\u25C6 0" : sum, 38.5F, 0.28F, idle ? DIM : WHITE);
        line(pose, buf, idle ? "0.0" : String.format(java.util.Locale.ROOT, "%.1f", l), 34.3F, 0.31F, idle ? DIM : WHITE);
        line(pose, buf, cash ? "$0.50" : "10=\u25C61", 30.55F, 0.185F, AMBER);
    }

    private static void line(PoseStack pose, MultiBufferSource buf, String s, float y, float size, int color) {
        Font f = Minecraft.getInstance().font;
        pose.pushPose();
        pose.translate(0, y * U, 8.94F * U);
        float k = size * U;
        pose.scale(k, -k, k);
        f.drawInBatch(s, -f.width(s) / 2F + 0.5F, -3.5F, color, false, pose.last().pose(), buf, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    @Override public AABB getRenderBoundingBox(PumpBlockEntity b) { return !b.busy() ? new AABB(b.getBlockPos()).expandTowards(0, 1, 0).inflate(0.5) : new AABB(b.getBlockPos()).inflate(11); }
    /** Заправщик уходит к машине, когда самой колонки в кадре нет. */
    @Override public boolean shouldRenderOffScreen(PumpBlockEntity b) { return true; }
    @Override public int getViewDistance() { return 80; }
}
