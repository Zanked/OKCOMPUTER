package com.cinematicspawn.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Кусочки света. Стоит между рисованием игрока и видеокартой: каждую грань режет на клетки по две точки скина и двигает их.
 * Самой модели не касается, поэтому вместе с телом рассыпаются броня, одежда, плащ и то, что в руках, — из любых модов.
 */
final class Shards implements MultiBufferSource {
    static final int FULL = 0xF000F0;
    private static final Map<RenderType, Boolean> SKIP = new IdentityHashMap<>();
    private static final float SPREAD = 1.5F;

    private MultiBufferSource out;
    /** Ступни игрока в координатах кадра. */
    private float bx, by, bz;
    private float p, floor, cell;
    private boolean gather;
    /** Насколько широко разлетаются. */
    float wide = 1;
    private int count;
    private final Map<RenderType, One> open = new IdentityHashMap<>();

    /** Светящиеся накладки: по 4 угла и яркость. */
    private float[] glow = new float[13 * 512];
    private int glows;

    /** @param p ход 0..1; @param floor ниже этого (от ступней) не рисовать; @param cell размер клетки в блоках */
    Shards begin(MultiBufferSource out, double x, double y, double z, boolean gather, float p, float floor, float cell) {
        this.out = out;
        bx = (float) x;
        by = (float) y;
        bz = (float) z;
        this.gather = gather;
        this.p = p * (1 + SPREAD + (gather ? 0.3F : 0));
        this.floor = floor;
        this.cell = cell;
        count = 0;
        glows = 0;
        open.clear();
        return this;
    }

    private static boolean skip(RenderType t) {
        return SKIP.computeIfAbsent(t, k -> {
            String s = k.toString();
            int a = s.indexOf('['), b = s.indexOf(':');
            if (a >= 0 && b > a) s = s.substring(a, b);
            return k.mode() != VertexFormat.Mode.QUADS || s.contains("glint") || s.contains("text") || s.contains("shadow");
        });
    }
    /** Предметы (и блоки) рисуются общей картинкой блоков — так их и узнаём. */
    private static final Map<RenderType, Boolean> ITEM = new IdentityHashMap<>();
    private static boolean item(RenderType t) { return ITEM.computeIfAbsent(t, k -> k.toString().contains("textures/atlas/blocks.png") || k.toString().contains("glint")); }
    /** Рисовать, но без предметов в руках: в машине и в лифте они торчали бы сквозь стенку. */
    static MultiBufferSource empty(MultiBufferSource b) { return t -> item(t) ? new Nothing() : b.getBuffer(t); }
    boolean bare;

    static void forget() {
        SKIP.clear();
        ITEM.clear();
    }

    @Override
    public VertexConsumer getBuffer(RenderType t) {
        flush();
        if (skip(t) || bare && item(t)) return new Nothing();               // каждый раз новый: блеск чар рисует в два места и требует, чтобы они были разные
        One o = open.computeIfAbsent(t, k -> new One());
        o.vc = out.getBuffer(t);
        return o;
    }

    private void flush() { for (One o : open.values()) o.flush(); }

    /** Дорисовать остаток и свет поверх. */
    void end(Matrix4f m, VertexConsumer light, int color) {
        flush();
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        for (int i = 0; i < glows; i++) {
            int o = i * 13, a = (int) (glow[o + 12] * 255);
            for (int k = 0; k < 4; k++) light.addVertex(m, glow[o + k * 3], glow[o + k * 3 + 1], glow[o + k * 3 + 2]).setColor(r, g, b, a);
        }
        open.clear();
        out = null;
    }

    /** Собирает четыре угла, режет и двигает. */
    private final class One implements VertexConsumer {
        private VertexConsumer vc;
        private final float[] x = new float[4], y = new float[4], z = new float[4], u = new float[4], v = new float[4];
        private final int[] c = new int[4], ov = new int[4], li = new int[4];
        private float nx, ny, nz;
        private int n;

        @Override
        public VertexConsumer addVertex(float ax, float ay, float az) {
            if (n == 4) quad();
            x[n] = ax;
            y[n] = ay;
            z[n] = az;
            c[n] = -1;
            ov[n] = 10 << 16;
            li[n] = FULL;
            n++;
            return this;
        }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { c[n - 1] = a << 24 | r << 16 | g << 8 | b; return this; }
        @Override public VertexConsumer setUv(float a, float b) { u[n - 1] = a; v[n - 1] = b; return this; }
        @Override public VertexConsumer setUv1(int a, int b) { ov[n - 1] = a & 65535 | b << 16; return this; }
        @Override public VertexConsumer setUv2(int a, int b) { li[n - 1] = a & 65535 | b << 16; return this; }
        @Override public VertexConsumer setNormal(float a, float b, float d) {
            nx = a;
            ny = b;
            nz = d;
            if (n == 4) quad();
            return this;
        }

        void flush() {
            if (n == 4) quad();
            n = 0;
        }

        private void quad() {
            n = 0;
            float a = len(0, 1), b = len(1, 2);
            int nu = Mth.clamp(Math.round(a / cell), 1, 10), nv = Mth.clamp(Math.round(b / cell), 1, 10);
            for (int j = 0; j < nv; j++) for (int i = 0; i < nu; i++) piece((float) i / nu, (float) j / nv, (i + 1F) / nu, (j + 1F) / nv);
        }

        private float len(int i, int j) { return Mth.sqrt((x[i] - x[j]) * (x[i] - x[j]) + (y[i] - y[j]) * (y[i] - y[j]) + (z[i] - z[j]) * (z[i] - z[j])); }
        private float at(float[] q, float s, float t) { return (q[0] * (1 - s) + q[1] * s) * (1 - t) + (q[3] * (1 - s) + q[2] * s) * t; }

        private void piece(float s0, float t0, float s1, float t1) {
            int id = count++;
            float n1 = hash(id, 1), n2 = hash(id, 2), n3 = hash(id, 3);
            float sm = (s0 + s1) / 2, tm = (t0 + t1) / 2, cx = at(x, sm, tm) - bx, cy = at(y, sm, tm) - by, cz = at(z, sm, tm) - bz;
            if (cy < floor) return;
            float h = Mth.clamp(cy / 1.9F, 0, 1), order = gather ? h * 0.72F + n1 * 0.28F : (1 - h) * 0.55F + n1 * 0.45F, t = p - order * SPREAD;
            float e = gather ? 1 - Mth.clamp(t, 0, 1) : Mth.clamp(t, 0, 1), k = gather ? e * e * (1.6F - 0.6F * e) : e * e * (3 - 2 * e) * 0.5F + e * 0.5F;
            if (e >= 1) return;
            float light = e > 0 ? 0.55F + 0.45F * Math.min(1, e * 1.6F) : gather ? Math.max(0, 1 - (t - 1) / 0.3F) * 0.55F : Math.max(0, 1 + t / 0.25F) * 0.55F;
            float ox = cx, oy = cy, oz = cz, size = 1;
            if (e > 0) {
                if (gather) {
                    float turn = k * (2.6F + n1 * 1.4F), sin = Mth.sin(turn), cos = Mth.cos(turn), away = 1 + k * (0.8F + 2.6F * n2) * wide, px = cx + (n1 - 0.5F) * 0.5F * k, pz = cz + (n3 - 0.5F) * 0.5F * k;
                    ox = (px * cos - pz * sin) * away;
                    oz = (px * sin + pz * cos) * away;
                    oy = cy + k * (0.5F + 2.4F * n3) * (n2 < 0.3F ? -0.35F : 1) * wide;
                    oy = Math.max(oy, 0.03F);
                } else {
                    float turn = k * (0.8F + n2 * 1.8F), sin = Mth.sin(turn), cos = Mth.cos(turn), away = 1 + k * (0.7F + 1.8F * n1) * wide;
                    ox = (cx * cos - cz * sin) * away + k * (n3 - 0.35F) * 0.8F * wide;
                    oz = (cx * sin + cz * cos) * away + k * (n2 - 0.35F) * 0.8F * wide;
                    oy = cy + (k * k * (1.5F + 2.2F * n3) + k * 0.12F) * wide;
                }
                size = Math.min(1, (1 - e) * 4) * (1 - 0.30F * k);
            }
            int white = Math.round(light * light * 7), over = white == 0 ? ov[0] : white | 10 << 16;
            float ax = 0, ay = 1, az = 0, sin = 0, cos = 1;
            if (e > 0) {
                ax = n1 - 0.5F;
                ay = n2 - 0.5F;
                az = n3 - 0.5F;
                float l = Mth.invSqrt(ax * ax + ay * ay + az * az + 1e-4F), an = k * (3 + 5 * n2);
                ax *= l;
                ay *= l;
                az *= l;
                sin = Mth.sin(an);
                cos = Mth.cos(an);
            }
            int g = glows * 13;
            boolean shine = light > 0.06F && size > 0.02F;
            if (shine && g + 13 > glow.length) glow = Arrays.copyOf(glow, glow.length * 2);
            for (int q = 0; q < 4; q++) {
                float s = q == 1 || q == 2 ? s1 : s0, tt = q >= 2 ? t1 : t0, dx = at(x, s, tt) - bx - cx, dy = at(y, s, tt) - by - cy, dz = at(z, s, tt) - bz - cz;
                if (e > 0) {
                    float dot = (ax * dx + ay * dy + az * dz) * (1 - cos), qx = dx * cos + (ay * dz - az * dy) * sin + ax * dot, qy = dy * cos + (az * dx - ax * dz) * sin + ay * dot, qz = dz * cos + (ax * dy - ay * dx) * sin + az * dot;
                    dx = qx * size;
                    dy = qy * size;
                    dz = qz * size;
                }
                int l = li[q];
                if (light > 0) l = (int) Mth.lerp(light, l & 65535, 240) | (int) Mth.lerp(light, l >>> 16, 240) << 16;
                vc.addVertex(bx + ox + dx, by + oy + dy, bz + oz + dz, c[q], at(u, s, tt), at(v, s, tt), over, l, nx, ny, nz);
                if (shine) {                                                 // накладка чуть больше самой клетки и чуть над ней
                    float w = 1.15F + 0.9F * e;
                    glow[g + q * 3] = bx + ox + dx * w + nx * 0.004F;
                    glow[g + q * 3 + 1] = by + oy + dy * w + ny * 0.004F;
                    glow[g + q * 3 + 2] = bz + oz + dz * w + nz * 0.004F;
                }
            }
            if (shine) {
                glow[g + 12] = light * (e > 0 ? (0.07F + 0.20F * Math.min(1, e * 1.4F)) * Math.min(1, size * 1.5F) : 0.13F);
                glows++;
            }
        }
    }

    static float hash(int i, int k) {
        int h = i * 0x9E3779B1 + k * 0x5BD1E995;
        h = (h ^ h >>> 15) * 0x85EBCA6B;
        h = (h ^ h >>> 13) * 0xC2B2AE35;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535F;
    }

    private static final class Nothing implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }
}
