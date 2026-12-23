package com.retrotech.client.camera;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.retrotech.RetroTech;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Геометрия фотоаппарата-лисички (tools/tech, в одном стиле с телефоном): треугольники с UV атласа 256x128 и тенью;
 * мелочи нарисованы на гранях. Единицы модели, центр рамки в нуле; X вправо, Y вверх, объектив смотрит на −Z.
 */
public final class CameraMesh {
    private static final ResourceLocation MESH = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "models/camera/camera.mesh");
    private static final Map<String, ResourceLocation> TEX = new HashMap<>();

    /** Задний экран: x, y от minX/minY до maxX/maxY, плоскость z (смотрит на +Z). */
    public static float scrX0, scrY0, scrX1, scrY1, scrZ;
    private static float[] tris;
    private static boolean failed;

    public static ResourceLocation texture(String color) {
        return TEX.computeIfAbsent(color, c -> ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "textures/item/camera_" + c + ".png"));
    }

    static boolean load() {
        if (tris != null) return true;
        if (failed) return false;
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(MESH)) {
            ByteBuffer b = ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
            if (b.getInt() != 0x4D435452) throw new IOException("bad camera mesh");    // "RTCM"
            if (b.getInt() != 2) throw new IOException("old camera mesh");
            scrX0 = b.getFloat();
            scrY0 = b.getFloat();
            scrX1 = b.getFloat();
            scrY1 = b.getFloat();
            scrZ = b.getFloat();
            b.getFloat();
            float[] f = new float[b.getInt() * 3 * 6];
            for (int i = 0; i < f.length; i++) f[i] = b.getFloat();
            tris = f;
            return true;
        } catch (IOException | RuntimeException e) {
            failed = true;
            System.err.println("[RetroTech] camera mesh failed: " + e);
            return false;
        }
    }

    /** Нарисовать фотоаппарат в текущей позе. alpha &lt; 255 — полупрозрачный (растворяется у глаза). */
    public static void render(PoseStack pose, MultiBufferSource buffers, int light, int overlay, String color, int alpha, boolean gui) {
        if (!load()) return;
        // тень уже нарисована: нормаль у всех граней одна — вверх, чтобы игра не затемнила их второй раз (в инвентаре свет свой)
        org.joml.Vector3f n = new org.joml.Vector3f(0, 1, 0);
        if (gui) pose.last().transformNormal(0, 1, 0, n);
        RenderType type = alpha >= 255 ? RenderType.entityCutoutNoCull(texture(color)) : RenderType.entityTranslucentCull(texture(color));
        VertexConsumer vc = buffers.getBuffer(type);
        PoseStack.Pose p = pose.last();
        float[] f = tris;
        for (int i = 0; i < f.length; i += 18) {
            // режим QUADS: треугольник — четырёхугольник с повторённой последней вершиной
            for (int k = 0; k < 4; k++) {
                int o = i + Math.min(k, 2) * 6, c = (int) (255 * f[o + 5]);
                vc.addVertex(p, f[o], f[o + 1], f[o + 2]).setColor(c, c, c, alpha).setUv(f[o + 3], f[o + 4])
                        .setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            }
        }
    }

    private CameraMesh() {}
}
