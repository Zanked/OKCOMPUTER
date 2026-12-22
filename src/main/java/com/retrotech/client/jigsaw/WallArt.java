package com.retrotech.client.jigsaw;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.retrotech.RetroTech;
import com.retrotech.jigsaw.JigBoard;
import com.retrotech.jigsaw.JigCut;
import com.retrotech.jigsaw.Picture;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Собранные пазлы в мире: картинка со швами в тонкой деревянной рамке. Текстура готовится в фоне один раз на картинку,
 * у неё есть уменьшенная копия — издалека картина не рябит.
 */
final class WallArt {
    private static final ResourceLocation FRAME = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "textures/entity/picture_frame.png");
    private static final int W = JigBoard.W, H = JigBoard.H, MAX = 64;

    private static final class Art {
        ResourceLocation near, far;
        boolean gone;
    }

    private static final Map<Picture, Art> ARTS = new LinkedHashMap<>(32, 0.75F, true);
    private static int serial;

    private static Art art(Picture p) {
        Art a = ARTS.get(p);
        if (a != null) return a;
        Art n = new Art();
        ARTS.put(p, n);
        if (ARTS.size() > MAX) {
            var it = ARTS.entrySet().iterator();
            Art old = it.next().getValue();
            it.remove();
            drop(old);
        }
        JigArt.load(p.pic(), px -> {
            if (px == null || n.gone) return;
            JigArt.run(() -> {
                JigBoard b = new JigBoard(p.size(), p.seed());
                int[] w = new PieceSet(px, b, new JigCut(b), W, H).whole();
                return new NativeImage[] {JigArt.image(w, W, H), JigArt.image(PieceSet.shrink(w, W, H, W / 4, H / 4), W / 4, H / 4)};
            }, m -> {
                if (n.gone) {
                    m[0].close();
                    m[1].close();
                    return;
                }
                n.near = put(m[0]);
                n.far = put(m[1]);
            });
        });
        return n;
    }

    private static ResourceLocation put(NativeImage m) {
        DynamicTexture t = new DynamicTexture(m);
        t.setFilter(false, false);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "picture/" + serial++);
        Minecraft.getInstance().getTextureManager().register(id, t);
        return id;
    }

    private static void drop(Art a) {
        a.gone = true;
        ResourceLocation n = a.near, f = a.far;
        a.near = a.far = null;
        if (n != null) Minecraft.getInstance().tell(() -> {
            Minecraft.getInstance().getTextureManager().release(n);
            Minecraft.getInstance().getTextureManager().release(f);
        });
    }

    static void clear() {
        for (Art a : ARTS.values()) drop(a);
        ARTS.clear();
    }

    /** Картина w блоков шириной по центру начала координат, лицом к +Z. dist — сколько до глаз. */
    static void render(Picture p, PoseStack pose, MultiBufferSource buffers, int light, int overlay, float w, double dist) {
        float h = w * 2 / 3, d = 1 / 32F, f = Math.min(1 / 16F, w / 20), x = w / 2, y = h / 2;
        Art a = art(p);
        ResourceLocation t = dist > w * 9 ? a.far : a.near;
        PoseStack.Pose m = pose.last();
        VertexConsumer c = buffers.getBuffer(RenderType.entitySolid(FRAME));
        // задник и рамка: четыре планки чуть выступают над картинкой
        quad(c, m, x, -y, -d, -x, -y, -d, -x, y, -d, x, y, -d, -1, light, overlay, 0xC9B79C);
        bar(c, m, -x, y - f, -d, x, y, d, light, overlay);
        bar(c, m, -x, -y, -d, x, -y + f, d, light, overlay);
        bar(c, m, -x, -y + f, -d, -x + f, y - f, d, light, overlay);
        bar(c, m, x - f, -y + f, -d, x, y - f, d, light, overlay);
        float z = d * 0.4F, px = x - f, py = y - f;
        if (t == null) {
            quad(c, m, -px, -py, z, px, -py, z, px, py, z, -px, py, z, 1, light, overlay, 0xFFFFFF);
            return;
        }
        VertexConsumer q = buffers.getBuffer(RenderType.entitySolid(t));
        vertex(q, m, -px, -py, z, 0, 1, 0, 0, 1, light, overlay, 0xFFFFFF);
        vertex(q, m, px, -py, z, 1, 1, 0, 0, 1, light, overlay, 0xFFFFFF);
        vertex(q, m, px, py, z, 1, 0, 0, 0, 1, light, overlay, 0xFFFFFF);
        vertex(q, m, -px, py, z, 0, 0, 0, 0, 1, light, overlay, 0xFFFFFF);
    }

    private static void bar(VertexConsumer c, PoseStack.Pose m, float x0, float y0, float z0, float x1, float y1, float z1, int light, int overlay) {
        float w = (x1 - x0) * 16, h = (y1 - y0) * 16;
        boolean up = h > w;
        float a = up ? h : w, b = up ? w : h;
        // вдоль планки — волокна дерева
        if (up) grain(c, m, new float[] {x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1}, a, b, 0, 0, 1, light, overlay);
        else grain(c, m, new float[] {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1}, a, b, 0, 0, 1, light, overlay);
        grain(c, m, new float[] {x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0}, w, 1, 0, 1, 0, light, overlay);
        grain(c, m, new float[] {x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1}, w, 1, 0, -1, 0, light, overlay);
        grain(c, m, new float[] {x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1}, 1, h, 1, 0, 0, light, overlay);
        grain(c, m, new float[] {x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0}, 1, h, -1, 0, 0, light, overlay);
    }

    /** Грань с деревом: длинная сторона — вдоль первых двух точек. Рисунок 16 пикселей повторяется. */
    private static void grain(VertexConsumer c, PoseStack.Pose m, float[] p, float a, float b, float nx, float ny, float nz, int light, int overlay) {
        float u = Math.max(a, 0.5F) / 16, v = Math.min(4, Math.max(1, b)) / 16;
        vertex(c, m, p[0], p[1], p[2], 0, v, nx, ny, nz, light, overlay, 0xFFFFFF);
        vertex(c, m, p[3], p[4], p[5], u, v, nx, ny, nz, light, overlay, 0xFFFFFF);
        vertex(c, m, p[6], p[7], p[8], u, 0, nx, ny, nz, light, overlay, 0xFFFFFF);
        vertex(c, m, p[9], p[10], p[11], 0, 0, nx, ny, nz, light, overlay, 0xFFFFFF);
    }

    private static void quad(VertexConsumer c, PoseStack.Pose m, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
                             float nz, int light, int overlay, int rgb) {
        // ровный картон: берём одну точку рисунка
        vertex(c, m, ax, ay, az, 0.53F, 0.78F, 0, 0, nz, light, overlay, rgb);
        vertex(c, m, bx, by, bz, 0.59F, 0.78F, 0, 0, nz, light, overlay, rgb);
        vertex(c, m, cx, cy, cz, 0.59F, 0.72F, 0, 0, nz, light, overlay, rgb);
        vertex(c, m, dx, dy, dz, 0.53F, 0.72F, 0, 0, nz, light, overlay, rgb);
    }

    private static void vertex(VertexConsumer c, PoseStack.Pose m, float x, float y, float z, float u, float v, float nx, float ny, float nz, int light, int overlay, int rgb) {
        c.addVertex(m, x, y, z).setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, 255).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(m, nx, ny, nz);
    }

    private WallArt() {}
}
