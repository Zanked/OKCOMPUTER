package com.citygarage.client;

import com.citygarage.CityGarage;
import com.citygarage.client.mesh.Mesh;
import com.citygarage.entity.CarEntity;
import com.citygarage.entity.CarSolid;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Доставка из автосалона: машина выезжает из светлой рамки, водитель выходит, машет и исчезает в круге света.
 * Водитель — не моб, а рисунок рядом с машиной: сервер знает только два флага, а живёт он несколько секунд.
 */
final class Arrival extends RenderStateShard {
    private static final RenderType FLAT = RenderType.create("garage_gate", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, false,
            RenderType.CompositeState.builder().setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).createCompositeState(false));
    static final RenderType GLOW = RenderType.create("garage_gate_glow", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder().setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(LIGHTNING_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    private static final ResourceLocation SKIN = CityGarage.id("textures/entity/driver.png");
    private static final int COLOR = 0xFF35C4AC, RINGS = 32;
    /** Когда водитель вышел, помахал и начал исчезать, такты. */
    private static final int OUT = 9, WAVE = 14, GO = 50, END = CarEntity.FAREWELL - 2;
    static PlayerModel<AbstractClientPlayer> body;

    /** Время от появления и от выхода водителя; где в мире рамка. */
    private int time = -1, host = -1, passed = -1;
    private Vec3 at;
    private boolean rises, half;

    private Arrival() { super("", () -> {}, () -> {}); }

    static void models(EntityModelSet set) { body = new PlayerModel<>(set.bakeLayer(ModelLayers.PLAYER), false); }

    // ---------------------------------------------------------------- такт (на клиенте, для каждой машины)
    static void tick(CarEntity c) {
        Arrival a = (Arrival) c.show;
        boolean comes = c.arrives(), host = c.flag(CarEntity.HOST);
        if (a == null) {
            if (!comes && !host || c.tickCount > 3 && !comes) return;            // подошли к уже стоящей машине — показывать нечего
            c.show = a = new Arrival();
            a.rises = c.flag(CarEntity.RISES);
            a.half = c.tickCount > 3;
            if (comes && !a.rises && c.gate() != CarEntity.OPEN) {
                a.at = CarSolid.world(c, 0, 0, c.gate());
                a.time = c.gate() > c.kind().body.length() ? 0 : CarEntity.INTRO;
            }
        }
        if (comes) {
            if (a.rises && a.time < 0) a.time = 0;
            if (a.time == 0) sound(c, CityGarage.GATE_ON.get(), 1);
            if (!a.rises && a.time == CarEntity.INTRO) sound(c, CityGarage.GATE_PASS.get(), 1);
        }
        if (a.time >= 0) a.time++;
        if (a.at != null && a.passed < 0 && a.plane(c, 1) < -c.kind().body.length() - 0.2) a.passed = 0;
        if (a.passed >= 0 && a.passed++ == 0) sound(c, CityGarage.GATE_OFF.get(), 1);
        if (host) {
            if (a.host < 0) a.host = 0;
            if (++a.host == GO + 6) sound(c, CityGarage.GONE.get(), 1);
        } else if (!comes && (a.host >= 0 || a.time > 400)) c.show = null;
    }

    private static void sound(CarEntity c, SoundEvent s, float pitch) { c.level().playLocalSound(c.getX(), c.getY() + 1, c.getZ(), s, SoundSource.NEUTRAL, 0.8F, pitch, false); }

    /** Где рамка по оси машины. */
    private double plane(CarEntity c, float pt) {
        double yaw = Math.toRadians(c.getYRot());
        Vec3 d = at.subtract(c.getPosition(pt));
        return -Math.sin(yaw) * d.x + Math.cos(yaw) * d.z;
    }

    static float soft(float v) {
        v = Mth.clamp(v, 0, 1);
        return v * v * (3 - 2 * v);
    }

    // ---------------------------------------------------------------- рисунок; pose — машина уже повёрнута
    /** Срезать машину по рамке; true — её сейчас совсем не видно. */
    static boolean cut(CarEntity c, float pt, PoseStack pose) {
        if (!(c.show instanceof Arrival a) || !c.arrives()) return false;
        float n = (float) c.kind().body.length() + 0.12F;
        Vector3f p, d;
        if (a.rises) {
            float k = soft((a.time - 1 + pt - 8) / (CarEntity.RISE - 12F));
            if (k <= 0) return true;
            if (k >= 1) return false;
            p = new Vector3f(0, k * ((float) c.kind().body.high() + 0.7F), 0);
            d = new Vector3f(0, -1, 0);
        } else {
            if (a.at == null) return false;
            float z = (float) a.plane(c, pt);
            if (z > n) return true;
            if (z < -n) return false;
            p = new Vector3f(0, 0, z);
            d = new Vector3f(0, 0, 1);
        }
        Matrix4f m = pose.last().pose();
        m.transformPosition(p);
        m.transformDirection(d);
        Mesh.cut(d.x, d.y, d.z, -(d.x * p.x + d.y * p.y + d.z * p.z));
        return false;
    }

    /** Рамка или круг на земле. */
    static void light(CarEntity c, float pt, PoseStack pose, MultiBufferSource buf) {
        if (!(c.show instanceof Arrival a) || a.time < 0) return;
        float t = a.time - 1 + pt, w = (float) c.kind().body.wide() + 0.55F, h = (float) c.kind().body.high() + 0.65F;
        if (a.rises) {
            float on = 1 - soft((t - CarEntity.RISE) / 9), r = ((float) c.kind().body.length() + 0.35F) * soft(t / 9);
            if (on > 0.01F) circle(pose.last().pose(), buf, r, on, t);
            return;
        }
        float on = a.passed < 0 ? 1 : 1 - soft((a.passed - 1 + pt) / 9), grow = soft(t / 10);
        if (a.at == null || on <= 0.01F) return;
        pose.pushPose();
        pose.translate(0, 0, a.plane(c, pt));
        arch(pose.last().pose(), buf, w, h, grow, on, t);
        pose.popPose();
    }

    private static void arch(Matrix4f m, MultiBufferSource buf, float w, float h, float grow, float on, float t) {
        float cut = 0.34F;
        float[][] p = {{w, 0}, {w, h - cut}, {w - cut, h}, {0, h}};
        int line = tint(0.4F, on), in = tint(0, 0.5F * on), out = tint(0, 0);
        float full = h - cut + cut * Mth.SQRT_OF_TWO + w - cut, left = grow * full;
        VertexConsumer vc = buf.getBuffer(FLAT);
        for (int i = 0; i < 3 && left > 0; i++) {
            float dx = p[i + 1][0] - p[i][0], dy = p[i + 1][1] - p[i][1], l = Mth.sqrt(dx * dx + dy * dy), k = Math.min(1, left / l);
            for (int s = -1; s <= 1; s += 2) bar(vc, m, s * p[i][0], p[i][1], 0, s * (p[i][0] + dx * k), p[i][1] + dy * k, 0, 0.034F, line);
            left -= l;
        }
        float r = w * Math.min(1, grow * 1.5F);
        flat(vc, m, -r, r, -0.05F, 0.05F, 0.03F, line, line);
        VertexConsumer gl = buf.getBuffer(GLOW);
        left = grow * full;
        for (int i = 0; i < 3 && left > 0; i++) {
            float dx = p[i + 1][0] - p[i][0], dy = p[i + 1][1] - p[i][1], l = Mth.sqrt(dx * dx + dy * dy), k = Math.min(1, left / l), ox = -dy / l * 0.26F, oy = dx / l * 0.26F;
            for (int s = -1; s <= 1; s += 2) halo(gl, m, s * p[i][0], p[i][1], 0, s * (p[i][0] + dx * k), p[i][1] + dy * k, 0, s * ox, oy, 0, in, out);
            left -= l;
        }
        halo(gl, m, -r, 0.03F, 0, r, 0.03F, 0, 0, 0, 0.7F, in, out);
        float veil = soft(grow * 2 - 1) * on;                                 // светлая плёнка: сквозь неё машина и проезжает
        if (veil <= 0.01F) return;
        int a = tint(0.25F, 0.34F * veil), b = tint(0.1F, 0.12F * veil);
        quad(gl, m, -w, 0.02F, w, h - cut, a, b);
        put(gl, m, -w, h - cut, 0, b);
        put(gl, m, w, h - cut, 0, b);
        put(gl, m, w - cut, h, 0, b);
        put(gl, m, -w + cut, h, 0, b);
        for (int i = 0; i < 3; i++) {                                         // волны снизу вверх
            float y = (t * 0.045F + i * 0.72F) % (h - cut);
            int e = tint(0.7F, 0.45F * veil * (1 - y / h));
            quad(gl, m, -w, y, w, y + 0.03F, e, e);
        }
    }

    static void circle(Matrix4f m, MultiBufferSource buf, float r, float on, float t) {
        VertexConsumer vc = buf.getBuffer(FLAT);
        int line = tint(0.4F, on);
        ring(vc, m, r, r + 0.07F, 0.03F, line, line);
        VertexConsumer gl = buf.getBuffer(GLOW);
        int in = tint(0.1F, 0.5F * on), no = tint(0.1F, 0);
        ring(gl, m, r + 0.03F, r + 0.4F, 0.028F, in, no);
        ring(gl, m, Math.max(0, r - 0.4F), r + 0.03F, 0.028F, no, in);
    }

    // ---------------------------------------------------------------- водитель
    static void driver(CarEntity c, float pt, PoseStack pose, MultiBufferSource buf, int light) {
        if (body == null || !(c.show instanceof Arrival a) || a.half && a.host < 0 && !c.arrives()) return;
        boolean sits = c.arrives();
        if (!sits && (a.host < 0 || a.host > END)) return;
        double[] bike = c.kind().bike == null ? null : c.kind().bike.seats()[0];
        double sx = bike == null ? CarEntity.SEAT_X : 0, sy = bike == null ? c.seatY() : bike[0], sz = bike == null ? c.seatZ() : bike[1];
        if (sits && !a.rises && a.at != null && a.plane(c, pt) > sz - 0.1) return;       // ещё не проехал рамку
        if (sits && a.rises && a.time < CarEntity.RISE - 8) return;
        float t = a.host - 1 + pt;
        rest();
        pose.pushPose();
        if (sits) {
            pose.translate(sx, sy, sz);
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.scale(-0.9375F * 0.92F, -0.9375F * 0.92F, 0.9375F * 0.92F);
            pose.translate(0, -1.501F, 0);
            if (bike == null) {
                Hands.pose(c, 0, true, body.rightArm, pt);
                Hands.pose(c, 0, false, body.leftArm, pt);
                body.rightLeg.xRot = body.leftLeg.xRot = -1.42F;
                body.rightLeg.yRot = 0.10F;
                body.leftLeg.yRot = -0.10F;
            } else {
                Hands.arm(c, true, true, body.rightArm, pt);
                Hands.arm(c, true, false, body.leftArm, pt);
                Hands.leg(c, true, true, body.rightLeg, pt);
                Hands.leg(c, true, false, body.leftLeg, pt);
            }
            draw(pose, buf, light, 1);
            pose.popPose();
            return;
        }
        float k = soft(t / OUT), gone = soft((t - GO) / (END - GO)), x = Mth.lerp(k, (float) sx + 0.3F, (float) c.kind().body.wide() + 0.62F), z = Mth.lerp(k, (float) sz, bike == null ? -0.62F : -0.1F);
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = CarSolid.local(c, mc.gameRenderer.getMainCamera().getPosition());       // смотрит на того, кто смотрит
        float yaw = (float) Math.toDegrees(Math.atan2(eye.x - x, eye.z - z));
        pose.translate(x, 0, z);
        if (t > GO - 9) circle(pose.last().pose(), buf, 0.62F * soft((t - GO + 9) / 9), 1 - soft((t - END + 7) / 7), t);
        if (gone < 1) {
            pose.pushPose();
            pose.translate(0, gone * gone * 0.35F, 0);
            pose.mulPose(Axis.YP.rotationDegrees(yaw + 180));
            pose.scale(-0.9375F, -0.9375F, 0.9375F);
            pose.translate(0, -1.501F, 0);
            float walk = Mth.sin(t * 0.75F) * (1 - k) * 0.7F, up = soft((t - WAVE) / 5) * (1 - soft((t - GO + 6) / 6));
            body.rightLeg.xRot = walk;
            body.leftLeg.xRot = -walk;
            body.leftArm.xRot = walk * 0.8F;
            body.leftArm.zRot = -0.06F - Mth.sin(t * 0.09F) * 0.03F;
            body.rightArm.xRot = -walk * 0.8F * (1 - up);
            body.rightArm.zRot = Mth.lerp(up, 0.06F, 2.62F + Mth.sin(t * 0.55F) * 0.30F);
            body.head.zRot = up * 0.10F;
            body.head.xRot = 0.05F * up;
            draw(pose, buf, light, 1 - gone);
            pose.popPose();
        }
        sparks(pose.last().pose(), buf, gone);
        pose.popPose();
    }

    /** Светлые полоски, которые поднимаются вместе с тем, кто исчезает (gone от 0 до 1). */
    static void sparks(Matrix4f m, MultiBufferSource buf, float gone) {
        if (gone <= 0 || gone >= 1) return;
        VertexConsumer gl = buf.getBuffer(GLOW);
        for (int i = 0; i < 9; i++) {
            float q = (gone * 1.7F + i * 0.37F) % 1, an = i * 2.4F, r = 0.30F + 0.16F * ((i * 7) % 3), px = r * Mth.cos(an), pz = r * Mth.sin(an), y = q * 1.9F, s = 0.012F + 0.006F * (i % 3);
            int in = tint(0.5F, 0.9F * Mth.sin(q * Mth.PI) * Mth.sin(gone * Mth.PI)), out = tint(0.5F, 0);
            for (int side = 0; side < 2; side++) {
                float dx = side == 0 ? s : 0, dz = side == 0 ? 0 : s;
                put(gl, m, px - dx, y, pz - dz, out);
                put(gl, m, px + dx, y, pz + dz, out);
                put(gl, m, px + dx, y + 0.42F, pz + dz, in);
                put(gl, m, px - dx, y + 0.42F, pz - dz, in);
            }
        }
    }

    static void rest() {
        for (ModelPart p : new ModelPart[]{body.head, body.body, body.rightArm, body.leftArm, body.rightLeg, body.leftLeg}) {
            p.resetPose();
            p.xScale = p.yScale = p.zScale = 1;
        }
    }

    static void draw(PoseStack pose, MultiBufferSource buf, int light, float alpha) {
        body.young = false;
        body.setAllVisible(true);
        body.hat.copyFrom(body.head);
        body.jacket.copyFrom(body.body);
        body.rightSleeve.copyFrom(body.rightArm);
        body.leftSleeve.copyFrom(body.leftArm);
        body.rightPants.copyFrom(body.rightLeg);
        body.leftPants.copyFrom(body.leftLeg);
        VertexConsumer vc = buf.getBuffer(alpha >= 0.99F ? RenderType.entityCutoutNoCull(SKIN) : RenderType.entityTranslucent(SKIN));
        body.renderToBuffer(pose, vc, light, OverlayTexture.NO_OVERLAY, (int) (alpha * 255) << 24 | 0xFFFFFF);
    }

    // ---------------------------------------------------------------- простые фигуры
    private static int tint(float k, float a) {
        int r = COLOR >> 16 & 255, g = COLOR >> 8 & 255, b = COLOR & 255;
        return (int) (255 * Mth.clamp(a, 0, 1)) << 24 | (int) (r + (255 - r) * k) << 16 | (int) (g + (255 - g) * k) << 8 | (int) (b + (255 - b) * k);
    }

    private static void put(VertexConsumer vc, Matrix4f m, float x, float y, float z, int c) { vc.addVertex(m, x, y, z).setColor(c); }

    private static void quad(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, int low, int top) {
        put(vc, m, x0, y0, 0, low);
        put(vc, m, x1, y0, 0, low);
        put(vc, m, x1, y1, 0, top);
        put(vc, m, x0, y1, 0, top);
    }

    private static void flat(VertexConsumer vc, Matrix4f m, float x0, float x1, float z0, float z1, float y, int a, int b) {
        put(vc, m, x0, y, z0, a);
        put(vc, m, x1, y, z0, a);
        put(vc, m, x1, y, z1, b);
        put(vc, m, x0, y, z1, b);
    }

    private static void ring(VertexConsumer vc, Matrix4f m, float r0, float r1, float y, int c0, int c1) {
        if (r1 < 0.02F) return;
        for (int i = 0; i < RINGS; i++) {
            float a = i * Mth.TWO_PI / RINGS, b = (i + 1) * Mth.TWO_PI / RINGS;
            put(vc, m, r0 * Mth.cos(a), y, r0 * Mth.sin(a), c0);
            put(vc, m, r1 * Mth.cos(a), y, r1 * Mth.sin(a), c1);
            put(vc, m, r1 * Mth.cos(b), y, r1 * Mth.sin(b), c1);
            put(vc, m, r0 * Mth.cos(b), y, r0 * Mth.sin(b), c0);
        }
    }

    private static void bar(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, float r, int c) {
        float dx = x1 - x0, dy = y1 - y0, l = Mth.sqrt(dx * dx + dy * dy);
        if (l < 1e-4F) return;
        dx *= r / l;
        dy *= r / l;
        x0 -= dx;
        y0 -= dy;
        x1 += dx;
        y1 += dy;
        float[][] q = {{-dy, dx, -r}, {dy, -dx, -r}, {dy, -dx, r}, {-dy, dx, r}};
        for (int i = 0; i < 4; i++) {
            float[] a = q[i], b = q[i + 1 & 3];
            put(vc, m, x0 + a[0], y0 + a[1], z0 + a[2], c);
            put(vc, m, x0 + b[0], y0 + b[1], z0 + b[2], c);
            put(vc, m, x1 + b[0], y1 + b[1], z1 + b[2], c);
            put(vc, m, x1 + a[0], y1 + a[1], z1 + a[2], c);
        }
    }

    private static void halo(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, float ox, float oy, float oz, int in, int out) {
        for (int s = -1; s <= 1; s += 2) {
            put(vc, m, x0, y0, z0, in);
            put(vc, m, x1, y1, z1, in);
            put(vc, m, x1 + ox * s, y1 + oy * s, z1 + oz * s, out);
            put(vc, m, x0 + ox * s, y0 + oy * s, z0 + oz * s, out);
        }
    }
}
