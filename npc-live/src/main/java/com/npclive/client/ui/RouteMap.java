package com.npclive.client.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.npclive.entity.Resident;
import com.npclive.talk.Route;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import org.joml.Matrix4f;

/** План улицы сверху, как нарисованный карандашом по кальке: крыши срезаны на высоте жителя. */
final class RouteMap {
    private static int N = 96;
    private static ResourceLocation file;
    private static int cx, cz, cy;
    private static long made;
    private static Level level;

    /** Пересобрать, если открыли заново или ушли к другому жителю. */
    private static void make(Resident r, Route o) {
        Minecraft mc = Minecraft.getInstance();
        int x = r.getBlockX(), z = r.getBlockZ(), y = r.getBlockY();
        double far = 14;
        for (Route.Point p : o.points) far = Math.max(far, Math.max(Math.abs(p.x - x), Math.abs(p.z - z)) + 4);
        int n = Mth.clamp((int) Math.ceil(far / 8) * 16, 32, 128);
        if (file != null && n == N && level == mc.level && Math.abs(x - cx) < 3 && Math.abs(z - cz) < 3 && Math.abs(y - cy) < 4 && net.minecraft.Util.getMillis() - made < 60000) return;
        made = net.minecraft.Util.getMillis();
        level = mc.level;
        N = n;
        cx = x;
        cy = y;
        cz = z;
        NativeImage im = new NativeImage(N, N, false);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
            int bx = x - N / 2 + i, bz = z - N / 2 + j, c = 0xEFE4CC, h = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz) - 1;
            boolean roof = h > y + 3;
            int top = roof ? y + 1 : Math.max(h, y - 8);
            BlockState s = null;
            for (int d = 0; d < 10; d++) {
                p.set(bx, top - d, bz);
                s = mc.level.getBlockState(p);
                if (!s.isAir() && s.getMapColor(mc.level, p) != MapColor.NONE) break;
                s = null;
            }
            if (s != null) {
                int m = s.getMapColor(mc.level, p).col, up = p.getY() - y;
                float k = roof && up >= 0 ? 0.62F : 0.42F, light = 1 + Mth.clamp(up, -6, 6) * 0.025F;     // стены темнее, пол светлее
                int cr = (int) Mth.clamp(((m >> 16 & 255) * k + 0xF4 * (1 - k)) * light, 0, 255), cg = (int) Mth.clamp(((m >> 8 & 255) * k + 0xEA * (1 - k)) * light, 0, 255), cb = (int) Mth.clamp(((m & 255) * k + 0xD4 * (1 - k)) * light, 0, 255);
                c = cr << 16 | cg << 8 | cb;
            }
            im.setPixelRGBA(i, j, 0xFF000000 | (c & 0xFF) << 16 | c & 0xFF00 | c >> 16 & 0xFF);
        }
        if (file != null) mc.getTextureManager().release(file);
        file = mc.getTextureManager().register("npc_live_map", new DynamicTexture(im));
    }

    private static float px(int x, int w, double v) { return (float) (x + (v - (cx - N / 2)) / N * w); }
    private static float py(int y, int w, double v) { return (float) (y + (v - (cz - N / 2)) / N * w); }

    static void draw(Paper a, GuiGraphics g, int x, int y, int w, Route r, int sel, Resident who) {
        make(who, r);
        g.fill(x + 3, y + 3, x + w + 3, y + w + 3, 0x30201A20);
        RenderSystem.setShaderTexture(0, file);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        Matrix4f m = g.pose().last().pose();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        b.addVertex(m, x, y, 0).setUv(0, 0);
        b.addVertex(m, x, y + w, 0).setUv(0, 1);
        b.addVertex(m, x + w, y + w, 0).setUv(1, 1);
        b.addVertex(m, x + w, y, 0).setUv(1, 0);
        BufferUploader.drawWithShader(b.buildOrThrow());
        for (int i = 1; i < 6; i++) {
            g.fill(x + w * i / 6, y, x + w * i / 6 + 1, y + w, 0x18604838);
            g.fill(x, y + w * i / 6, x + w, y + w * i / 6 + 1, 0x18604838);
        }
        a.begin(g, "map", x + 2, y, w - 4, w, 1);
        int n = r.points.size();
        for (int i = 0; i < n; i++) {
            if (i == n - 1 && (r.mode != Route.Mode.LOOP || n < 3)) break;
            Route.Point p = r.points.get(i), q = r.points.get((i + 1) % n);
            float x0 = px(x, w, p.x), y0 = py(y, w, p.z), x1 = px(x, w, q.x), y1 = py(y, w, q.z), len = (float) Math.hypot(x1 - x0, y1 - y0);
            for (float t = 2; t < len - 1; t += 4) {
                int ax = Math.round(x0 + (x1 - x0) * t / len), ay = Math.round(y0 + (y1 - y0) * t / len);
                g.fill(ax, ay, ax + 2, ay + 2, 0xFF000000 | Ink.RED);
            }
        }
        Ink.icon(g, "i_face", px(x, w, who.getX()), py(y, w, who.getZ()), 0xE0FFFFFF);
        for (int i = 0; i < n; i++) {
            Route.Point p = r.points.get(i);
            float ax = px(x, w, p.x), ay = py(y, w, p.z);
            Ink.icon(g, i == sel ? "pin_on" : "pin", ax, ay - 5);
            Ink.text(g, String.valueOf(i + 1), ax + 6, ay - 9, Ink.INK, 0);
        }
        a.end(g);
        g.pose().pushPose();
        g.pose().translate(0, 0, 10);
        Ink.pic(g, "photo", x - 4, y - 4, w + 8, w + 8);
        Ink.icon(g, "tape", x + w / 2F, y - 4);
        g.pose().popPose();
    }

    static int hit(Paper a, int x, int y, int w, Route r) {
        int best = -1;
        double top = 9;
        for (int i = 0; i < r.points.size(); i++) {
            double d = Math.hypot(a.mx - px(x, w, r.points.get(i).x), a.my - py(y, w, r.points.get(i).z) + 4);
            if (d < top) {
                top = d;
                best = i;
            }
        }
        return best;
    }

    private RouteMap() {}
}
