package com.garage.client;

import com.garage.Garage;
import com.garage.Kind;
import com.garage.block.PumpBlock;
import com.garage.block.PumpBlockEntity;
import com.garage.client.mesh.Mesh;
import com.garage.entity.CarEntity;
import com.garage.entity.CarSolid;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Колонка: корпус, цифры на экране, пистолет — на месте, в руке или в баке — и шланг к нему одной гнутой трубкой. */
final class PumpRenderer implements BlockEntityRenderer<PumpBlockEntity> {
    private static final float U = 1 / 32F, FLY = 7;
    private static final int OV = OverlayTexture.NO_OVERLAY, AMBER = 0xFFFFC24B, WHITE = 0xFFFFF4D6, DIM = 0xFF8C8698;
    private static final int[] HOSE = {0xFF3E3A47, 0xFF55505F, 0xFF3E3A47, 0xFF2B2832};
    private static final int LINKS = 14;
    /** Когда мы сами держали пистолет от первого лица (по этому времени прячется предмет в руке). */
    static long inHand;

    /** Где пистолет: кончик, куда смотрит, где у него верх — от угла блока. */
    private record Grip(Vector3f tip, Vector3f into, Vector3f up) {}

    @Override
    public void render(PumpBlockEntity b, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        double far = b.getBlockPos().getCenter().distanceToSqr(eye);
        float yaw = b.getBlockState().getValue(PumpBlock.FACING).toYRot();
        if (b.getLevel() != null) light = Math.max(light, LevelRenderer.getLightColor(b.getLevel(), b.getBlockPos().above()));
        boolean near = far < 26 * 26 || b.place() != 0;
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        Mesh m = Mesh.get(near ? "azs" : "azs_far");
        int paint = b.getBlockState().getBlock() instanceof PumpBlock p ? p.paint : com.garage.item.Paint.RED;
        Mesh.draw(m.part("body"), pose.last(), vc, light, OV, paint, false, true);
        if (near && far < 16 * 16) screen(b, pt, pose, buf);
        pose.popPose();
        if (!near) return;
        // ---- пистолет перелетает с места на место плавно
        Grip g = grip(b, b.place(), yaw, pt);
        float t = b.movedAt < 0 || b.getLevel() == null ? 1 : (b.getLevel().getGameTime() - b.movedAt + pt) / FLY;
        if (t < 1 && g != null) {
            Grip a = grip(b, b.from, yaw, pt);
            if (a == null) a = grip(b, 0, yaw, pt);
            t = t * t * (3 - 2 * t);
            g = new Grip(new Vector3f(a.tip).lerp(g.tip, t).add(0, Mth.sin(t * Mth.PI) * 0.12F, 0), new Vector3f(a.into).lerp(g.into, t).normalize(), new Vector3f(a.up).lerp(g.up, t));
        }
        if (g == null) g = grip(b, 0, yaw, pt);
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
        hose(b, m, yaw, g, z, y, pose.last().pose(), vc, light, at);
    }

    /** Точка колонки (в 1/32) от угла блока. */
    private static Vector3f own(float yaw, float x, float y, float z) { return new Vector3f(x * U, y * U, z * U).rotateY(-yaw * Mth.DEG_TO_RAD).add(0.5F, 0, 0.5F); }
    private static Vector3f turned(float yaw, float x, float y, float z) { return new Vector3f(x, y, z).rotateY(-yaw * Mth.DEG_TO_RAD); }

    private static Grip grip(PumpBlockEntity b, int place, float yaw, float pt) {
        BlockPos p = b.getBlockPos();
        Minecraft mc = Minecraft.getInstance();
        if (place == 2 && b.getLevel() != null && b.getLevel().getEntity(b.car) instanceof CarEntity c) {
            double[] s = c.kind().socket();
            Vec3 at = c.getPosition(pt).subtract(c.position()).add(CarSolid.world(c, s[0], s[1], s[2]));
            Vector3f tip = new Vector3f((float) (at.x - p.getX()), (float) (at.y - p.getY()), (float) (at.z - p.getZ()));
            float a = c.getYRot();
            Vector3f in = c.kind() == Kind.MOTO ? turned(a, 0.12F, -1, -0.05F).normalize() : turned(a, -1, -0.28F, 0).normalize();
            tip.add(new Vector3f(in).mul(0.12F));                             // носик уходит внутрь горловины
            return new Grip(tip, in, c.kind() == Kind.MOTO ? turned(a, 1, 0, 0) : new Vector3f(0, 1, 0));
        }
        if (place == 1 && b.getLevel() != null && b.getLevel().getEntity(b.hand) instanceof Player who) {
            if (who == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) {
                if (b.place() == 1) inHand = System.nanoTime();
                Vector3f f = who.getViewVector(pt).toVector3f(), r = new Vector3f(-Mth.cos(who.getViewYRot(pt) * Mth.DEG_TO_RAD), 0, -Mth.sin(who.getViewYRot(pt) * Mth.DEG_TO_RAD)), u = new Vector3f(r).cross(f);
                Vec3 eye = who.getEyePosition(pt);
                Vector3f tip = new Vector3f((float) (eye.x - p.getX()), (float) (eye.y - p.getY()), (float) (eye.z - p.getZ())).add(new Vector3f(f).mul(1.02F)).add(new Vector3f(r).mul(0.34F)).add(new Vector3f(u).mul(-0.30F));
                return new Grip(tip, new Vector3f(f).add(new Vector3f(r).mul(-0.22F)).add(new Vector3f(u).mul(0.10F)).normalize(), u);
            }
            float a = Mth.rotLerp(pt, who.yBodyRotO, who.yBodyRot);
            Vec3 at = who.getPosition(pt);
            Vector3f f = turned(a, 0, 0, 1), side = turned(a, -1, 0, 0);
            Vector3f tip = new Vector3f((float) (at.x - p.getX()), (float) (at.y - p.getY()) + (who.isCrouching() ? 0.62F : 0.80F), (float) (at.z - p.getZ())).add(new Vector3f(f).mul(0.58F)).add(side.mul(0.37F));
            return new Grip(tip, f.add(0, -0.25F, 0).normalize(), new Vector3f(0, 1, 0));
        }
        return place != 0 ? null : new Grip(own(yaw, 15.4F, 39.8F, 0), new Vector3f(0, 1, 0), turned(yaw, -1, 0, 0));
    }

    // ---------------------------------------------------------------- шланг
    /** Кривая от выхода из колонки к рукоятке: чем ближе пистолет, тем ниже она провисает, но не под землю. */
    private static void hose(PumpBlockEntity b, Mesh mesh, float yaw, Grip g, Vector3f back, Vector3f top, Matrix4f m, VertexConsumer vc, int l0, int l1) {
        Vector3f p0 = own(yaw, 12, 29.6F, -5), p3 = new Vector3f(g.tip).add(new Vector3f(back).mul(13.4F * U)).add(new Vector3f(top).mul(2.6F * U)), out = turned(yaw, 1, 0, 0);
        float d = p0.distance(p3), sag = b.place() == 0 && d < 1 ? 0.95F : Mth.clamp(1.15F - d * 0.10F, 0.25F, 1.1F), pull = Math.min(0.5F, 0.12F + d * 0.25F);
        Vector3f p1 = new Vector3f(p0).add(new Vector3f(out).mul(pull)).add(0, -sag * 0.9F, 0), p2 = new Vector3f(p3).add(new Vector3f(back).mul(pull * 0.8F)).add(0, -sag * 0.75F, 0);
        if (b.place() == 0 && d < 1) {                                       // висит на месте: петля сбоку, её видно и спереди
            p1.set(p0).add(new Vector3f(out).mul(0.06F)).add(0, -sag * 0.9F, 0);
            p2.set(p3).add(new Vector3f(out).mul(0.2F)).add(0, -sag * 0.8F, 0);
        }
        float[] uv = mesh.white();
        Vector3f was = null, ax = new Vector3f(), ay = new Vector3f(), pa = new Vector3f(), pb = new Vector3f();
        for (int i = 0; i <= LINKS; i++) {
            float t = i / (float) LINKS, s = 1 - t;
            Vector3f p = new Vector3f(p0).mul(s * s * s).add(new Vector3f(p1).mul(3 * s * s * t)).add(new Vector3f(p2).mul(3 * s * t * t)).add(new Vector3f(p3).mul(t * t * t));
            p.y = Math.max(p.y, 0.035F);
            Vector3f dir = new Vector3f(p0).mul(-s * s).add(new Vector3f(p1).mul(s * s - 2 * s * t)).add(new Vector3f(p2).mul(2 * s * t - t * t)).add(new Vector3f(p3).mul(t * t));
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

    // ---------------------------------------------------------------- экран
    /** Три окошка: сумма, литры и мелко цена литра. */
    private static void screen(PumpBlockEntity b, float pt, PoseStack pose, MultiBufferSource buf) {
        boolean idle = b.place() == 0 && b.litres == 0;
        float l = Mth.lerp(pt, b.shownO, b.shown), k = b.litres <= 0 ? 0 : Math.min(1, l / b.litres);
        int cents = b.flowing ? Math.min(b.sum, Math.round(l * com.garage.Money.LITRE)) : Math.round(b.sum * k);        // платится порциями, а счётчик бежит ровно
        String sum = b.dollars ? String.format(java.util.Locale.ROOT, "$%d.%02d", cents / 100, cents % 100) : "\u25C6 " + b.sum;
        boolean cash = ClientHooks.dollars();
        line(pose, buf, idle ? cash ? "$0.00" : "\u25C6 0" : sum, 38.5F, 0.28F, idle ? DIM : WHITE);
        line(pose, buf, idle ? "0.0" : String.format(java.util.Locale.ROOT, "%.1f", l), 34.3F, 0.31F, idle ? DIM : WHITE);
        line(pose, buf, cash ? "$0.50" : "10=\u25C61", 30.55F, 0.185F, AMBER);
    }

    private static void line(PoseStack pose, MultiBufferSource buf, String s, float y, float size, int color) {
        Font f = Minecraft.getInstance().font;
        pose.pushPose();
        pose.translate(0, y * U, 8.82F * U);
        float k = size * U;
        pose.scale(k, -k, k);
        f.drawInBatch(s, -f.width(s) / 2F + 0.5F, -3.5F, color, false, pose.last().pose(), buf, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    @Override public AABB getRenderBoundingBox(PumpBlockEntity b) { return b.place() == 0 && b.movedAt < 0 ? new AABB(b.getBlockPos()).expandTowards(0, 1, 0).inflate(0.5) : new AABB(b.getBlockPos()).inflate(PumpBlockEntity.HOSE + 2); }
    @Override public int getViewDistance() { return 80; }
}
