package com.cityvehicles.client;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.client.mesh.Mesh;
import com.cityvehicles.entity.BusEntity;
import com.cityvehicles.entity.Gate;
import com.cityvehicles.world.Track;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Рисует появление и пропадание: рамку поперёк дороги, плёнку на срезе и круг-метку такси. Всё — плоские светлые
 * полоски без частиц и новых моделей, и только пока анимация идёт; в остальное время здесь одна проверка на машину.
 */
public final class GateFx extends RenderStateShard {
    /** Ровный свет: рамка, плёнка, круг. Пишет глубину, поэтому салон за плёнкой не виден. */
    private static final RenderType FLAT = RenderType.create("city_vehicles_gate", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, false,
            RenderType.CompositeState.builder().setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).createCompositeState(false));
    /** Мягкое сияние вокруг линий. */
    private static final RenderType GLOW = RenderType.create("city_vehicles_gate_glow", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder().setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(LIGHTNING_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    private static final float U = 1 / 32F;
    /** Срез машины поперёк: полуширина и высота, снизу вверх (в точках модели). */
    private static final float[][] BUS = {{42, 11}, {42, 50}, {40, 90}, {36, 96.6F}}, TRAIN = {{44, 12}, {44, 104}, {38, 110}, {28, 113}}, CABIN = {{35, 8}, {35, 37}, {31, 61}, {26, 65}};
    private static final int TAXI = 0xFFFFC846, RINGS = 40;

    private GateFx() { super("", () -> {}, () -> {}); }

    private static int color(BusEntity e) { return e.taxi() ? TAXI : 0xFF000000 | CityVehicles.color(e.color()); }

    /** Цвет, осветлённый на k, с прозрачностью a. */
    private static int light(int c, float k, float a) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        return (int) (255 * Mth.clamp(a, 0, 1)) << 24 | (int) (r + (255 - r) * k) << 16 | (int) (g + (255 - g) * k) << 8 | (int) (b + (255 - b) * k);
    }

    private static int dark(int c, float k) { return 0xFF000000 | (int) ((c >> 16 & 255) * k) << 16 | (int) ((c >> 8 & 255) * k) << 8 | (int) ((c & 255) * k); }

    // ================================================================ срез
    /** Включает срез для всего, что рисуется дальше; pose — начало машины, ещё без поворота. */
    static void cut(Gate g, BusEntity e, float pt, PoseStack pose) {
        if (g == null || g.shown == Gate.ALL) return;
        Vec3 at = e.pose(pt).pos();
        Vector3f p, n;
        if (e.taxi()) {
            Track.Pose q = e.pose(pt);
            Vec3 up = q.local(0, 1, 0).subtract(q.pos());                    // на склоне срез наклонён вместе с машиной
            p = new Vector3f((float) (up.x * g.at), (float) (up.y * g.at), (float) (up.z * g.at));
            n = new Vector3f((float) -up.x, (float) -up.y, (float) -up.z);
        } else {
            Track.Pose q = e.lead().track().pose(g.at);
            Vec3 d = q.pos().subtract(at), f = q.forward().scale(g.ahead ? 1 : -1);
            p = d.toVector3f();
            n = f.toVector3f();
        }
        Matrix4f m = pose.last().pose();
        m.transformPosition(p);
        m.transformDirection(n);
        Mesh.cut(n.x, n.y, n.z, -(n.x * p.x + n.y * p.y + n.z * p.z));
    }

    /** Точка в осях машины видна? Для табло: буквы не режутся, а гаснут целиком. */
    static boolean seen(PoseStack pose, float x, float y, float z) {
        Vector3f p = pose.last().pose().transformPosition(new Vector3f(x, y, z));
        return Mesh.seen(p.x, p.y, p.z);
    }

    // ================================================================ плёнка на срезе (в осях машины)
    static void film(Gate g, BusEntity e, float pt, PoseStack pose, MultiBufferSource buf) {
        if (g == null || g.shown != Gate.PART) return;
        int c = color(e);
        Matrix4f m = pose.last().pose();
        if (e.taxi()) {
            belt(buf, m, (float) g.at, light(c, 0.7F, 1));
            return;
        }
        Track.Pose q = e.lead().track().pose(g.at), me = e.pose(pt);
        Vec3 o = into(me, q.pos()), f = into(me, q.pos().add(q.forward()));
        double nx = f.x - o.x, nz = f.z - o.z;
        if (Math.abs(nz) < 0.3) return;
        float slope = (float) (-nx / nz), z0 = (float) (o.z - o.x * slope), half = (float) e.length() + (e.metro() ? 0.35F : 0);
        float xa = -1.4F, xb = 1.4F;                                        // на повороте срез косой: берём только ту часть, где есть кузов
        if (Math.abs(slope) < 0.02F) {
            if (Math.abs(z0) > half) return;
        } else {
            float u = (-half - z0) / slope, v = (half - z0) / slope;
            xa = Math.max(xa, Math.min(u, v));
            xb = Math.min(xb, Math.max(u, v));
            if (xb - xa < 0.03F) return;
        }
        float[][] p = e.metro() ? TRAIN : BUS;
        float narrow = nose(e, Mth.clamp(z0, -half, half) / U), t = g.time + e.tickCount + pt, shift = g.ahead ? -0.012F : 0.012F;   // чуть в сторону спрятанной половины
        VertexConsumer vc = buf.getBuffer(FLAT);
        int base = dark(c, 0.78F), net = dark(c, 0.93F), rim = light(c, 0.7F, 1);
        for (int i = 0; i < p.length - 1; i++) {
            float x0 = Math.min(p[i][0], narrow) * U, y0 = p[i][1] * U, x1 = Math.min(p[i + 1][0], narrow) * U, y1 = p[i + 1][1] * U;
            face(vc, m, slope, z0 + shift, Mth.clamp(-x0, xa, xb), y0, Mth.clamp(x0, xa, xb), y0, Mth.clamp(x1, xa, xb), y1, Mth.clamp(-x1, xa, xb), y1, base);
        }
        float top = p[p.length - 1][1] * U, low = p[0][1] * U;                 // сетка лежит на плёнке с обеих сторон
        for (int side = 0; side < 2; side++) {
            float z = z0 + shift + (side == 0 ? 0.014F : -0.014F);
            for (float y = low + (t * 0.012F) % 0.25F; y < top; y += 0.25F) {
                float w = width(p, y / U, narrow) * U, l = Mth.clamp(-w, xa, xb), r = Mth.clamp(w, xa, xb);
                face(vc, m, slope, z, l, y, r, y, r, y + 0.028F, l, y + 0.028F, net);
            }
            for (float x = -1.25F; x <= 1.3F; x += 0.25F) {
                float h = height(p, Math.abs(x) / U) * U;
                if (h > low && x > xa && x < xb && Math.abs(x) < narrow * U) face(vc, m, slope, z, x - 0.014F, low, x + 0.014F, low, x + 0.014F, h, x - 0.014F, h, net);
            }
        }
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < p.length - 1; i++) {
            float x0 = Mth.clamp(Math.min(p[i][0], narrow) * U * s, xa, xb), y0 = p[i][1] * U, x1 = Mth.clamp(Math.min(p[i + 1][0], narrow) * U * s, xa, xb), y1 = p[i + 1][1] * U;
            bar(vc, m, x0, y0, z0 + shift + x0 * slope, x1, y1, z0 + shift + x1 * slope, 0.022F, rim);
        }
        for (int i = 0; i < p.length; i += p.length - 1) {
            float w = Math.min(p[i][0], narrow) * U, l = Mth.clamp(-w, xa, xb), r = Mth.clamp(w, xa, xb), y = p[i][1] * U;
            bar(vc, m, l, y, z0 + shift + l * slope, r, y, z0 + shift + r * slope, 0.022F, rim);
        }
    }

    /** К носу и корме кузов уже. */
    private static float nose(BusEntity e, float z) {
        if (e.metro()) return z > 138 ? Math.max(20, 44 - (z - 138)) : 44;
        return Math.abs(z) > 104 ? Math.max(20, 42 - (Math.abs(z) - 104)) : 42;
    }

    private static float width(float[][] p, float y, float narrow) {
        for (int i = 0; i < p.length - 1; i++) if (y <= p[i + 1][1]) return Math.min(narrow, Mth.lerp((y - p[i][1]) / (p[i + 1][1] - p[i][1]), p[i][0], p[i + 1][0]));
        return p[p.length - 1][0];
    }

    private static float height(float[][] p, float x) {
        for (int i = p.length - 1; i > 0; i--) if (x <= p[i][0]) return p[i][1];
            else if (x < p[i - 1][0]) return Mth.lerp((x - p[i][0]) / (p[i - 1][0] - p[i][0]), p[i][1], p[i - 1][1]);
        return 0;
    }

    /** Светлый пояс по кузову такси на высоте среза. */
    private static void belt(MultiBufferSource buf, Matrix4f m, float h, int c) {
        float y = h / U;
        if (y < 9 || y > 64) return;
        float w = width(CABIN, y, 99) * U, k = (y - 37) / 24, a = (y <= 37 ? -70 : -70 + 8 * k) * U, b = (y <= 34 ? 72 : y <= 37 ? 64 : 38 - 16 * k) * U;
        VertexConsumer vc = buf.getBuffer(FLAT);
        bar(vc, m, -w, h, a, w, h, a, 0.02F, c);
        bar(vc, m, -w, h, b, w, h, b, 0.02F, c);
        bar(vc, m, -w, h, a, -w, h, b, 0.02F, c);
        bar(vc, m, w, h, a, w, h, b, 0.02F, c);
    }

    // ================================================================ рамка и метка (на дороге)
    static void frame(Gate g, BusEntity e, float pt, PoseStack pose, MultiBufferSource buf) {
        if (g == null || g.light <= 0.01F || e.lead() != e) return;
        if (e.taxi()) {
            pin(g, e, pt, pose, buf);
            return;
        }
        if (g.grow <= 0.01F) return;
        Track.Pose q = e.track().pose(g.at);
        Vec3 d = q.pos().subtract(e.pose(pt).pos());
        pose.pushPose();
        pose.translate(d.x, d.y, d.z);
        pose.mulPose(Axis.YP.rotationDegrees(-q.yaw()));
        Matrix4f m = pose.last().pose();
        float w = (float) e.wide() + 0.38F, h = (float) e.high() + 0.42F, cut = 0.34F;
        int c = color(e), line = light(c, 0.34F, g.light), in = light(c, 0, 0.5F * g.light), out = light(c, 0, 0);
        float[][] p = {{w, 0}, {w, h - cut}, {w - cut, h}, {0, h}};
        float left = g.grow * (h - cut + cut * Mth.SQRT_OF_TWO + w - cut);
        VertexConsumer vc = buf.getBuffer(FLAT);
        for (int i = 0; i < 3 && left > 0; i++) {
            float dx = p[i + 1][0] - p[i][0], dy = p[i + 1][1] - p[i][1], l = Mth.sqrt(dx * dx + dy * dy), k = Math.min(1, left / l);
            for (int s = -1; s <= 1; s += 2) bar(vc, m, s * p[i][0], p[i][1], 0, s * (p[i][0] + dx * k), p[i][1] + dy * k, 0, 0.034F, line);
            left -= l;
        }
        float r = w * Math.min(1, g.grow * 1.5F);
        flat(vc, m, -r, r, -0.05F, 0.05F, 0.035F, line, line);
        VertexConsumer gl = buf.getBuffer(GLOW);
        left = g.grow * (h - cut + cut * Mth.SQRT_OF_TWO + w - cut);
        for (int i = 0; i < 3 && left > 0; i++) {
            float dx = p[i + 1][0] - p[i][0], dy = p[i + 1][1] - p[i][1], l = Mth.sqrt(dx * dx + dy * dy), k = Math.min(1, left / l), ox = -dy / l * 0.26F, oy = dx / l * 0.26F;
            for (int s = -1; s <= 1; s += 2) {
                float x0 = s * p[i][0], y0 = p[i][1], x1 = s * (p[i][0] + dx * k), y1 = p[i][1] + dy * k;
                halo(gl, m, x0, y0, 0, x1, y1, 0, s * ox, oy, 0, in, out);
                if (i == 0) halo(gl, m, x0, y0, 0, x1, y1, 0, 0, 0, 0.26F, in, out);   // наверху такая полоса снизу слилась бы в пятно
            }
            left -= l;
        }
        halo(gl, m, -r, 0.03F, 0, r, 0.03F, 0, 0, 0, 0.7F, in, out);
        pose.popPose();
    }

    /** Круг на асфальте, волны от него и капля-метка над машиной. */
    private static void pin(Gate g, BusEntity e, float pt, PoseStack pose, MultiBufferSource buf) {
        pose.pushPose();
        Track.Pose q = e.pose(pt);
        pose.mulPose(Axis.YP.rotationDegrees(-q.yaw()));
        pose.pushPose();
        pose.mulPose(Axis.XP.rotationDegrees(q.pitch()));
        Matrix4f m = pose.last().pose();
        VertexConsumer vc = buf.getBuffer(FLAT);
        float r = 2.72F * g.grow;
        ring(vc, m, r, r + 0.12F, 0.035F, light(TAXI, 0.35F, g.light), light(TAXI, 0.35F, g.light));
        for (int i = 0; i < 2; i++) {
            float w = (g.time - 3 - i * 14) / 20;
            if (w > 0 && w < 1) ring(vc, m, 2.8F + 1.5F * w, 2.88F + 1.5F * w, 0.03F, light(TAXI, 0.25F, (1 - w) * g.light), light(TAXI, 0.25F, (1 - w) * g.light));
        }
        VertexConsumer gl = buf.getBuffer(GLOW);
        int in = light(TAXI, 0.1F, 0.5F * g.light), no = light(TAXI, 0.1F, 0);
        ring(gl, m, r + 0.06F, r + 0.55F, 0.03F, in, no);
        ring(gl, m, Math.max(0, r - 0.45F), r + 0.06F, 0.03F, no, in);
        pose.popPose();
        // капля смотрит на игрока и держится над срезом
        float s = 1.05F * g.grow * g.light, y = Math.max(0.35F, (float) g.at + 0.25F) + Mth.sin(g.time * 0.25F) * 0.05F;
        if (s > 0.05F) {
            pose.translate(0, y, 0);
            pose.mulPose(Axis.YP.rotationDegrees(q.yaw() - Minecraft.getInstance().gameRenderer.getMainCamera().getYRot() + 180));
            pose.scale(s, s, s);
            drop(buf.getBuffer(FLAT), pose.last().pose(), light(TAXI, 0.2F, 1));
        }
        pose.popPose();
    }

    private static void drop(VertexConsumer vc, Matrix4f m, int c) {
        float r = 0.36F, cy = 0.95F;
        int n = 14;
        float from = -0.62F, to = Mth.PI + 0.62F;
        for (int i = 0; i < n; i += 2) {                                     // от острия — веером по дуге
            float a = Mth.lerp(i / (float) n, from, to), b = Mth.lerp((i + 1) / (float) n, from, to), d = Mth.lerp((i + 2) / (float) n, from, to);
            put(vc, m, 0, 0, 0, c);
            put(vc, m, r * Mth.cos(a), cy + r * Mth.sin(a), 0, c);
            put(vc, m, r * Mth.cos(b), cy + r * Mth.sin(b), 0, c);
            put(vc, m, r * Mth.cos(d), cy + r * Mth.sin(d), 0, c);
        }
        for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 12; i += 2) {
            float a = i * Mth.TWO_PI / 12, b = (i + 1) * Mth.TWO_PI / 12, d = (i + 2) * Mth.TWO_PI / 12, q = r * 0.42F, z = side * 0.012F;
            put(vc, m, 0, cy, z, -1);
            put(vc, m, q * Mth.cos(a), cy + q * Mth.sin(a), z, -1);
            put(vc, m, q * Mth.cos(b), cy + q * Mth.sin(b), z, -1);
            put(vc, m, q * Mth.cos(d), cy + q * Mth.sin(d), z, -1);
        }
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

    // ================================================================ простые фигуры
    private static void put(VertexConsumer vc, Matrix4f m, float x, float y, float z, int c) { vc.addVertex(m, x, y, z).setColor(c); }

    private static void face(VertexConsumer vc, Matrix4f m, float slope, float z, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, int c) {
        put(vc, m, x0, y0, z + x0 * slope, c);
        put(vc, m, x1, y1, z + x1 * slope, c);
        put(vc, m, x2, y2, z + x2 * slope, c);
        put(vc, m, x3, y3, z + x3 * slope, c);
    }

    private static void flat(VertexConsumer vc, Matrix4f m, float x0, float x1, float z0, float z1, float y, int a, int b) {
        put(vc, m, x0, y, z0, a);
        put(vc, m, x1, y, z0, a);
        put(vc, m, x1, y, z1, b);
        put(vc, m, x0, y, z1, b);
    }

    /** Брусок толщиной 2r между двумя точками. */
    private static void bar(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, float r, int c) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, l = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (l < 1e-4F) return;
        dx /= l;
        dy /= l;
        dz /= l;
        float ax, ay, az;                                                    // первая сторона сечения — поперёк бруска и оси, вдоль которой он не лежит
        if (Math.abs(dy) < 0.9F) {
            float k = Mth.sqrt(dx * dx + dz * dz);
            ax = -dz / k;
            ay = 0;
            az = dx / k;
        } else {
            float k = Mth.sqrt(dy * dy + dx * dx);
            ax = dy / k;
            ay = -dx / k;
            az = 0;
        }
        float bx = dy * az - dz * ay, by = dz * ax - dx * az, bz = dx * ay - dy * ax;
        x0 -= dx * r;                                                        // стыки без зазора
        y0 -= dy * r;
        z0 -= dz * r;
        x1 += dx * r;
        y1 += dy * r;
        z1 += dz * r;
        for (int i = 0; i < 4; i++) {
            float u0 = i == 0 || i == 3 ? r : -r, v0 = i < 2 ? r : -r, u1 = i < 2 ? -r : r, v1 = i == 0 || i == 3 ? r : -r;
            put(vc, m, x0 + ax * u0 + bx * v0, y0 + ay * u0 + by * v0, z0 + az * u0 + bz * v0, c);
            put(vc, m, x0 + ax * u1 + bx * v1, y0 + ay * u1 + by * v1, z0 + az * u1 + bz * v1, c);
            put(vc, m, x1 + ax * u1 + bx * v1, y1 + ay * u1 + by * v1, z1 + az * u1 + bz * v1, c);
            put(vc, m, x1 + ax * u0 + bx * v0, y1 + ay * u0 + by * v0, z1 + az * u0 + bz * v0, c);
        }
    }

    /** Полоса сияния вдоль линии: ярко посередине, прозрачно по краям. */
    private static void halo(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, float ox, float oy, float oz, int in, int out) {
        for (int s = -1; s <= 1; s += 2) {
            put(vc, m, x0, y0, z0, in);
            put(vc, m, x1, y1, z1, in);
            put(vc, m, x1 + ox * s, y1 + oy * s, z1 + oz * s, out);
            put(vc, m, x0 + ox * s, y0 + oy * s, z0 + oz * s, out);
        }
    }

    /** Точка мира в осях машины (наклон не важен: срез почти поперёк). */
    private static Vec3 into(Track.Pose q, Vec3 p) {
        double a = Math.toRadians(q.yaw()), c = Math.cos(a), s = Math.sin(a), dx = p.x - q.pos().x, dz = p.z - q.pos().z;
        return new Vec3(dx * c + dz * s, p.y - q.pos().y, -dx * s + dz * c);
    }

    // ================================================================ звук
    /** Каждый такт у игрока: звуки идут ровно вместе с картинкой. */
    public static void tick(BusEntity e) {
        if (e.hidden) return;
        if (e.taxi()) {
            int t = e.goes() ? e.outC : e.comes() ? e.inC : 0;
            if (t == 1) play(e, e.position(), CityVehicles.PIN_ON.get(), 1);
            if (t == Gate.RING - 2) play(e, e.position(), e.goes() ? CityVehicles.PIN_DOWN.get() : CityVehicles.PIN_UP.get(), 1);
            return;
        }
        boolean still = e.goes() || e.comes();
        int t = e.goes() ? e.outC : e.comes() ? e.inC : e.outNear > 0 ? e.outNear : e.inC;
        double at = still ? e.s() : e.outNear > 0 ? e.gateOut() : e.gateIn();
        if (Double.isNaN(at) || !still && e.outNear == 0 && e.inDone >= 1000) return;
        Vec3 p = e.track().at(at).add(0, 1.4, 0);
        if (t == 1) play(e, p, CityVehicles.GATE_ON.get(), 1);
        if (t == Gate.GROW) play(e, p, CityVehicles.GATE_PASS.get(), e.metro() ? 0.88F : 1);
        if (still ? t == Gate.whole(e) - Gate.FADE : e.outNear > 0 ? e.outDone == 1 : e.inDone == 1) play(e, p, CityVehicles.GATE_OFF.get(), 1);
    }

    private static void play(BusEntity e, Vec3 p, SoundEvent s, float pitch) { e.level().playLocalSound(p.x, p.y, p.z, s, SoundSource.NEUTRAL, 0.9F, pitch, false); }
}
