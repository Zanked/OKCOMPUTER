package com.retrotech.client.phone;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.retrotech.RetroTech;
import com.retrotech.client.os.SpriteBatch;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

/**
 * Отрисовка кота в кадре телефона: настоящая 3D-модель с буфером глубины (он чистится до и после, чтобы ни плоский
 * интерфейс под котом, ни облачка поверх не мешали глубине) и светом, как у мобов в инвентаре.
 */
final class CatGl {
    private static final ResourceLocation MESH = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "models/phone/cat.bin");
    private static final ResourceLocation[] TEX = {tex("normal"), tex("talk"), tex("happy"), tex("angry")};

    private static ResourceLocation tex(String n) {
        return ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "textures/phone/cat/" + n + ".png");
    }

    static byte[] bytes() throws java.io.IOException {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(MESH)) {
            return in.readAllBytes();
        }
    }

    /** Нарисовать кота в позе pose (матрицы деталей) с выражением expr; alpha — для затухания при открытии. */
    static void draw(GuiGraphics g, CatModel m, float[] pose, int expr, CatModel.View v, float alpha) {
        SpriteBatch.flush();
        g.flush();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        Lighting.setupForEntityInInventory();
        MultiBufferSource.BufferSource buf = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(TEX[Math.max(0, Math.min(3, expr))]));
        PoseStack.Pose p = g.pose().last();
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255)));
        int light = LightTexture.FULL_BRIGHT, overlay = OverlayTexture.NO_OVERLAY;
        for (int part = 0; part < m.parts; part++) {
            float[] t = m.tris[part], nr = m.normals[part];
            int o = part * 12;
            for (int tri = 0; tri < nr.length / 3; tri++) {
                float nx = nr[tri * 3], ny = nr[tri * 3 + 1], nz = nr[tri * 3 + 2];
                float wnx = pose[o] * nx + pose[o + 1] * ny + pose[o + 2] * nz;
                float wny = pose[o + 4] * nx + pose[o + 5] * ny + pose[o + 6] * nz;
                float wnz = pose[o + 8] * nx + pose[o + 9] * ny + pose[o + 10] * nz;
                // режим QUADS: треугольник — четырёхугольник с повторённой последней вершиной
                for (int k = 0; k < 4; k++) {
                    int i = tri * 15 + Math.min(k, 2) * 5;
                    float x = t[i], y = t[i + 1], z = t[i + 2];
                    float wx = pose[o] * x + pose[o + 1] * y + pose[o + 2] * z + pose[o + 3];
                    float wy = pose[o + 4] * x + pose[o + 5] * y + pose[o + 6] * z + pose[o + 7];
                    float wz = pose[o + 8] * x + pose[o + 9] * y + pose[o + 10] * z + pose[o + 11];
                    vc.addVertex(p, v.sx(wx), v.sy(wz), v.sz(wy)).setColor(255, 255, 255, a).setUv(t[i + 3], t[i + 4])
                            .setOverlay(overlay).setLight(light).setNormal(p, wnx, -wnz, -wny);
                }
            }
        }
        buf.endBatch();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        Lighting.setupFor3DItems();
    }

    private CatGl() {}
}
