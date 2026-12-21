package com.retrotech.client.phone;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.retrotech.RetroTech;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Геометрия телефона (tools/gen_phone_model.py, стиль — как у компьютеров): корпус, крышка и дисплей, треугольники с UV
 * атласа 128x128 и нормалями. Координаты — единицы модели, центр закрытого телефона в нуле; X вправо, Y к шарниру, Z к лицу.
 */
public final class PhoneMesh {
    private static final java.util.Map<String, ResourceLocation> TEX = new java.util.HashMap<>();

    /** Атлас расцветки: sakura, sky, honey, cream. */
    public static ResourceLocation texture(String color) {
        return TEX.computeIfAbsent(color, c -> ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "textures/item/phone_" + c + ".png"));
    }
    private static final ResourceLocation MESH = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "models/phone/phone.mesh");
    /** Ось шарнира крышки (параллельна X) и угол раскрытия, как в анимации модели. */
    public static final float HINGE_Y = 0.48F, HINGE_Z = 0.005F, OPEN = 2.531F;
    /** Дисплей на крышке в покое (крышка закрыта): x ±0.1725, y от −0.2425 (верх экрана) до 0.2025, z = −0.001. */
    public static final float SX = 0.1725F, SY_TOP = -0.2425F, SY_BOTTOM = 0.2025F, SZ = -0.0016F;

    private static float[] base, lid, screen;
    private static boolean failed;

    private static boolean load() {
        if (base != null) return true;
        if (failed) return false;
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(MESH)) {
            ByteBuffer b = ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
            if (b.getInt() != 0x48505452) throw new IOException("bad phone mesh");     // "RTPH"
            b.getInt();
            base = part(b);
            lid = part(b);
            screen = part(b);
            return true;
        } catch (IOException | RuntimeException e) {
            failed = true;
            System.err.println("[RetroTech] phone mesh failed: " + e);
            return false;
        }
    }

    private static float[] part(ByteBuffer b) {
        int tris = b.getInt();
        float[] f = new float[tris * 3 * 8];
        for (int i = 0; i < f.length; i++) f[i] = b.getFloat();
        return f;
    }

    /**
     * Нарисовать телефон в текущей позе (единицы Blender). lid — угол раскрытия (рад), screenTex — живой кадр ОС
     * (null — экран погашен), glow 0..1 — яркость экрана.
     */
    public static void render(PoseStack pose, MultiBufferSource buffers, int light, int overlay, String color, float lid, ResourceLocation screenTex, float glow) {
        if (!load()) return;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(texture(color)));
        tris(vc, pose.last(), base, light, overlay, 255);
        pose.pushPose();
        lidTransform(pose, lid);
        tris(vc, pose.last(), PhoneMesh.lid, light, overlay, 255);
        if (screenTex == null || glow <= 0.01F) {
            tris(vc, pose.last(), screen, light, overlay, 255);                // погасший экран — тёмное стекло (как у монитора)
        } else {
            int c = (int) (255 * Math.min(1, glow));
            int full = 0xF000F0;
            VertexConsumer sv = buffers.getBuffer(RenderType.text(screenTex));
            PoseStack.Pose p = pose.last();
            // верх экрана (дальний от шарнира край) — верх кадра; у буфера кадра строки снизу вверх
            sv.addVertex(p, -SX, SY_TOP, SZ).setColor(c, c, c, 255).setUv(0, 1).setLight(full);
            sv.addVertex(p, -SX, SY_BOTTOM, SZ).setColor(c, c, c, 255).setUv(0, 0).setLight(full);
            sv.addVertex(p, SX, SY_BOTTOM, SZ).setColor(c, c, c, 255).setUv(1, 0).setLight(full);
            sv.addVertex(p, SX, SY_TOP, SZ).setColor(c, c, c, 255).setUv(1, 1).setLight(full);
            sv.addVertex(p, SX, SY_TOP, SZ).setColor(c, c, c, 255).setUv(1, 1).setLight(full);
            sv.addVertex(p, SX, SY_BOTTOM, SZ).setColor(c, c, c, 255).setUv(1, 0).setLight(full);
            sv.addVertex(p, -SX, SY_BOTTOM, SZ).setColor(c, c, c, 255).setUv(0, 0).setLight(full);
            sv.addVertex(p, -SX, SY_TOP, SZ).setColor(c, c, c, 255).setUv(0, 1).setLight(full);
        }
        pose.popPose();
    }

    /** Поворот крышки вокруг шарнира (в анимации модели — минус угол вокруг X). */
    public static void lidTransform(PoseStack pose, float lid) {
        pose.translate(0, HINGE_Y, HINGE_Z);
        pose.mulPose(Axis.XP.rotation(-lid));
        pose.translate(0, -HINGE_Y, -HINGE_Z);
    }

    private static void tris(VertexConsumer vc, PoseStack.Pose p, float[] f, int light, int overlay, int shade) {
        for (int i = 0; i < f.length; i += 24) {
            // режим QUADS: треугольник — четырёхугольник с повторённой последней вершиной
            for (int k = 0; k < 4; k++) {
                int o = i + Math.min(k, 2) * 8;
                vc.addVertex(p, f[o], f[o + 1], f[o + 2]).setColor(shade, shade, shade, 255).setUv(f[o + 3], f[o + 4])
                        .setOverlay(overlay).setLight(light).setNormal(p, f[o + 5], f[o + 6], f[o + 7]);
            }
        }
    }

    private PhoneMesh() {}
}
