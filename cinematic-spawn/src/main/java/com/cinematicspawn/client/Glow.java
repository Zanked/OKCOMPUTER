package com.cinematicspawn.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Столб света, круг на земле, искры и рамка. Простые светлые грани без картинок и частиц. */
final class Glow extends RenderStateShard {
    static final RenderType TYPE = RenderType.create("cinematic_spawn_glow", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 15, false, true,
            RenderType.CompositeState.builder().setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(LIGHTNING_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    static final RenderType GLASS = RenderType.create("cinematic_spawn_glass", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER).setTextureState(new TextureStateShard(Mesh.TEXTURE, false, false)).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).setWriteMaskState(COLOR_WRITE).createCompositeState(false));

    /** Мягкая тень на земле. */
    static final RenderType SHADE = RenderType.create("cinematic_spawn_shade", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));

    private Glow() { super("", () -> {}, () -> {}); }

    static float soft(float v) {
        v = Mth.clamp(v, 0, 1);
        return v * v * (3 - 2 * v);
    }

    /** white — насколько цвет ближе к белому; a — яркость. */
    static int tint(int c, float white, float a) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        return Mth.clamp((int) (a * 255), 0, 255) << 24 | (int) (r + (255 - r) * white) << 16 | (int) (g + (255 - g) * white) << 8 | (int) (b + (255 - b) * white);
    }

    private static void put(VertexConsumer vc, Matrix4f m, float x, float y, float z, int c) { vc.addVertex(m, x, y, z).setColor(c); }

    /** Кольцо на земле: от r0 до r1, цвет меняется к краю. */
    static void ring(VertexConsumer vc, Matrix4f m, float x, float y, float z, float r0, float r1, int in, int out) {
        int n = 28;
        float s0 = 0, c0 = 1;
        for (int i = 1; i <= n; i++) {
            float a = i * Mth.TWO_PI / n, s = Mth.sin(a), c = Mth.cos(a);
            put(vc, m, x + c0 * r0, y, z + s0 * r0, in);
            put(vc, m, x + c0 * r1, y, z + s0 * r1, out);
            put(vc, m, x + c * r1, y, z + s * r1, out);
            put(vc, m, x + c * r0, y, z + s * r0, in);
            s0 = s;
            c0 = c;
        }
    }

    /** Столб света: всегда повёрнут к камере, края и верх тают. x, y, z — ступни в координатах кадра (камера в нуле). */
    static void shaft(VertexConsumer vc, Matrix4f m, float x, float y, float z, float w, float h, int color, float a) {
        float l = Math.max(0.05F, Mth.sqrt(x * x + z * z)), sx = -z / l * w, sz = x / l * w;
        int no = tint(color, 0.2F, 0);
        for (int i = 0; i < 2; i++) {
            float k = i == 0 ? 1 : 0.30F, y1 = y + h * (i == 0 ? 1 : 0.7F);
            int mid = tint(color, i == 0 ? 0.1F : 0.7F, a * (i == 0 ? 0.26F : 0.30F));
            for (int s = -1; s <= 1; s += 2) {
                put(vc, m, x, y, z, mid);
                put(vc, m, x + sx * k * s, y, z + sz * k * s, no);
                put(vc, m, x + sx * k * s, y1, z + sz * k * s, no);
                put(vc, m, x, y1, z, no);
            }
        }
    }

    /** Искры: маленькие квадратики, поднимаются по спирали и тают. */
    static void motes(VertexConsumer vc, Matrix4f m, float x, float y, float z, float t, float a, int color, float up, int n) {
        float l = Math.max(0.05F, Mth.sqrt(x * x + z * z)), rx = -z / l, rz = x / l;
        for (int i = 0; i < n; i++) {
            float h1 = Shards.hash(i, 11), h2 = Shards.hash(i, 12), h3 = Shards.hash(i, 13), life = 26 + 22 * h1, k = Mth.frac(t / life + h2);
            float r = 0.35F + 1.1F * h3 + 0.4F * k, an = h1 * 6.28F + t * (0.03F + 0.03F * h2), q = (0.018F + 0.026F * h2) * Mth.sin(k * Mth.PI), e = a * Mth.sin(k * Mth.PI);
            if (e < 0.02F) continue;
            float px = x + Mth.cos(an) * r, pz = z + Mth.sin(an) * r, py = y + 0.05F + k * up * (0.6F + h3);
            for (int j = 0; j < 2; j++) {
                float w = j == 0 ? q : q * 2.6F;
                int c = tint(color, j == 0 ? 0.65F : 0.1F, j == 0 ? e : e * 0.28F);
                put(vc, m, px - rx * w, py - w, pz - rz * w, c);
                put(vc, m, px + rx * w, py - w, pz + rz * w, c);
                put(vc, m, px + rx * w, py + w, pz + rz * w, c);
                put(vc, m, px - rx * w, py + w, pz - rz * w, c);
            }
        }
    }

    /** Светлая рамка, из которой выезжает такси; матрица уже стоит в её середине на земле, рамка в плоскости x-y. */
    static void gate(VertexConsumer vc, Matrix4f m, float w, float h, int color, float on, float t) {
        if (on <= 0.01F) return;
        int in = tint(color, 0.6F, 0.95F * on), no = tint(color, 0.1F, 0), half = tint(color, 0.1F, 0.42F * on);
        float top = h * on;
        for (int s = -1; s <= 1; s += 2) {
            bar(vc, m, s * w, 0, s * w, top, 0.035F, 0, in, in);
            bar(vc, m, s * (w - 0.16F), 0, s * (w - 0.16F), top, 0.16F, 0, s > 0 ? no : half, s > 0 ? half : no);
            bar(vc, m, s * (w + 0.16F), 0, s * (w + 0.16F), top, 0.16F, 0, s > 0 ? half : no, s > 0 ? no : half);
        }
        put(vc, m, -w, top - 0.035F, 0, in);
        put(vc, m, w, top - 0.035F, 0, in);
        put(vc, m, w, top + 0.035F, 0, in);
        put(vc, m, -w, top + 0.035F, 0, in);
        int low = tint(color, 0.2F, 0.30F * on), up = tint(color, 0.1F, 0.10F * on);
        put(vc, m, -w, 0, 0, low);
        put(vc, m, w, 0, 0, low);
        put(vc, m, w, top, 0, up);
        put(vc, m, -w, top, 0, up);
        for (int i = 0; i < 3; i++) {
            float y = Mth.frac(t * 0.022F + i / 3F) * top;
            int c = tint(color, 0.7F, 0.35F * on * (1 - y / h));
            put(vc, m, -w, y, 0, c);
            put(vc, m, w, y, 0, c);
            put(vc, m, w, y + 0.03F, 0, c);
            put(vc, m, -w, y + 0.03F, 0, c);
        }
    }

    private static void bar(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, float w, float z, int a, int b) {
        put(vc, m, x0 - w, y0, z, a);
        put(vc, m, x0 + w, y0, z, b);
        put(vc, m, x1 + w, y1, z, b);
        put(vc, m, x1 - w, y1, z, a);
    }
}
