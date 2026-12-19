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

    /** Общая громкость игры (ползунок «Общая» в настройках звука). */
    static float masterVolume() {
        var o = Minecraft.getInstance().options;
        return o == null ? 1 : o.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MASTER);
    }

    static byte[] bytes() throws java.io.IOException {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(MESH)) {
            return in.readAllBytes();
        }
    }

    private static final ResourceLocation ROOM = tex("room");

    /**
     * Комната и кот одним проходом с общей глубиной: room может быть null. pose — матрицы деталей кота, expr — лицо,
     * night — ночные цвета комнаты, alpha — затухание при открытии.
     */
    static void draw(GuiGraphics g, CatRoom room, CatModel m, float[] pose, int expr, CatModel.View v, boolean night, float alpha) {
        SpriteBatch.flush();
        g.flush();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        Lighting.setupForEntityInInventory();
        MultiBufferSource.BufferSource buf = Minecraft.getInstance().renderBuffers().bufferSource();
        PoseStack.Pose p = g.pose().last();
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255)));
        int light = LightTexture.FULL_BRIGHT, overlay = OverlayTexture.NO_OVERLAY;
        float[] s = new float[3], n = new float[3];
        if (room != null) {
            VertexConsumer rc = buf.getBuffer(RenderType.entityTranslucent(ROOM));
            float[] rv = room.verts;
            for (int t = 0; t < room.count; t += 3) {
                int i0 = t * CatRoom.STRIDE;
                if (!CatRoom.visible(rv, i0, night)) continue;          // небо днём и ночью — разное
                boolean glow = CatRoom.glows(rv, i0, night);
                // режим QUADS: треугольник — четырёхугольник с повторённой последней вершиной
                for (int k = 0; k < 4; k++) {
                    int i = (t + Math.min(k, 2)) * CatRoom.STRIDE;
                    v.project(rv[i], rv[i + 1], rv[i + 2], s);
                    if (glow) {                                         // светится сам: нормаль прямо на свет
                        n[0] = 0;
                        n[1] = -0.6F;
                        n[2] = 0.8F;
                    } else v.normal(rv[i + 5], rv[i + 6], rv[i + 7], n);
                    int c = CatRoom.color(rv, i, night);
                    rc.addVertex(p, s[0], s[1], s[2]).setColor(c >> 16 & 255, c >> 8 & 255, c & 255, a).setUv(rv[i + 3], rv[i + 4])
                            .setOverlay(overlay).setLight(light).setNormal(p, n[0], n[1], n[2]);
                }
            }
        }
        if (m != null && pose != null) {
            VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(TEX[Math.max(0, Math.min(3, expr))]));
            int shade = night ? 200 : 255;
            for (int part = 0; part < m.parts; part++) {
                float[] t = m.tris[part], nr = m.normals[part];
                int o = part * 12;
                for (int tri = 0; tri < nr.length / 3; tri++) {
                    float nx = nr[tri * 3], ny = nr[tri * 3 + 1], nz = nr[tri * 3 + 2];
                    v.normal(pose[o] * nx + pose[o + 1] * ny + pose[o + 2] * nz, pose[o + 4] * nx + pose[o + 5] * ny + pose[o + 6] * nz,
                            pose[o + 8] * nx + pose[o + 9] * ny + pose[o + 10] * nz, n);
                    for (int k = 0; k < 4; k++) {
                        int i = tri * 15 + Math.min(k, 2) * 5;
                        float x = t[i], y = t[i + 1], z = t[i + 2];
                        v.project(pose[o] * x + pose[o + 1] * y + pose[o + 2] * z + pose[o + 3],
                                pose[o + 4] * x + pose[o + 5] * y + pose[o + 6] * z + pose[o + 7],
                                pose[o + 8] * x + pose[o + 9] * y + pose[o + 10] * z + pose[o + 11], s);
                        vc.addVertex(p, s[0], s[1], s[2]).setColor(shade, shade, Math.min(255, shade + (night ? 30 : 0)), a).setUv(t[i + 3], t[i + 4])
                                .setOverlay(overlay).setLight(light).setNormal(p, n[0], n[1], n[2]);
                    }
                }
            }
        }
        buf.endBatch();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        Lighting.setupFor3DItems();
    }

    private CatGl() {}
}
