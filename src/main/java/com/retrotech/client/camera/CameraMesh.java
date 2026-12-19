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
 * Геометрия фотоаппарата-лисички из Blender (tools/camera/export_camera.py): треугольники с UV развёртки 256x256
 * и сглаженными нормалями. Единицы Blender, центр рамки в нуле; X вправо, Y вверх, объектив смотрит на −Z.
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
            b.getInt();
            scrX0 = b.getFloat();
            scrY0 = b.getFloat();
            scrX1 = b.getFloat();
            scrY1 = b.getFloat();
            scrZ = b.getFloat();
            b.getFloat();
            float[] f = new float[b.getInt() * 3 * 8];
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
    public static void render(PoseStack pose, MultiBufferSource buffers, int light, int overlay, String color, int alpha) {
        if (!load()) return;
        RenderType type = alpha >= 255 ? RenderType.entityCutoutNoCull(texture(color)) : RenderType.entityTranslucentCull(texture(color));
        VertexConsumer vc = buffers.getBuffer(type);
        PoseStack.Pose p = pose.last();
        float[] f = tris;
        for (int i = 0; i < f.length; i += 24) {
            // режим QUADS: треугольник — четырёхугольник с повторённой последней вершиной
            for (int k = 0; k < 4; k++) {
                int o = i + Math.min(k, 2) * 8;
                vc.addVertex(p, f[o], f[o + 1], f[o + 2]).setColor(255, 255, 255, alpha).setUv(f[o + 3], f[o + 4])
                        .setOverlay(overlay).setLight(light).setNormal(p, f[o + 5], f[o + 6], f[o + 7]);
            }
        }
    }

    private CameraMesh() {}
}
