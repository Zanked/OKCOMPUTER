package com.cityvehicles.client;

import com.cityvehicles.client.mesh.Mesh;
import com.cityvehicles.entity.BusEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

/** Водитель за рулём. Это не моб, а часть рисунка автобуса: ни искусственного интеллекта, ни пакетов, ни сохранений. */
final class BusCrew {
    private static final float U = 1 / 32F;

    static void driver(BusEntity e, PoseStack pose, VertexConsumer vc, int light, float time, float turn, boolean small) {
        driver(e, pose, vc, light, time, turn, small, -e.side() * 24, 34.9F, 74.5F, 1);   // место водителя всегда напротив двери
    }

    static void driver(BusEntity e, PoseStack pose, VertexConsumer vc, int light, float time, float turn, boolean small, float x, float y, float z, float size) {
        Mesh m = Mesh.get("driver");
        int seed = e.getId();
        float breath = Mth.sin(time * 0.09F + seed) * 0.012F, w = Mth.clamp(turn, -30, 30) * 0.010F;
        pose.pushPose();
        pose.translate(x * U, y * U, z * U);
        if (size != 1) pose.scale(size, size, size);
        part(m, "legs", pose, vc, light, 0, 0, small);
        part(m, "torso", pose, vc, light, 0, 0, small);
        part(m, "head", pose, vc, light, look(seed, time) * 26 * Mth.DEG_TO_RAD - turn * 0.8F * Mth.DEG_TO_RAD, 0.05F + breath, small);
        part(m, "rarm", pose, vc, light, 0.19F, -1.54F + breath - w, small);
        part(m, "larm", pose, vc, light, -0.19F, -1.54F + breath + w, small);
        pose.popPose();
    }

    private static void part(Mesh m, String name, PoseStack pose, VertexConsumer vc, int light, float yaw, float pitch, boolean small) {
        Mesh.Part p = m.part(name);
        pose.pushPose();
        pose.translate(p.px, p.py, p.pz);
        if (yaw != 0) pose.mulPose(Axis.YP.rotation(yaw));
        if (pitch != 0) pose.mulPose(Axis.XP.rotation(pitch));
        Mesh.draw(p, pose.last(), vc, light, OverlayTexture.NO_OVERLAY, -1, false, small);
        pose.popPose();
    }

    /** Раз в несколько секунд водитель поворачивает голову: чаще смотрит на дорогу, иногда по сторонам. */
    private static float look(int seed, float time) {
        float t = time / 74 + (seed * 0.37F) % 5;
        int n = Mth.floor(t);
        float k = Mth.clamp((t - n) * 6, 0, 1);
        return Mth.lerp(k * k * (3 - 2 * k), aim(seed, n), aim(seed, n + 1));
    }

    private static float aim(int seed, int n) {
        int h = seed * 374761393 + n * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        float v = ((h ^ h >>> 16) & 1023) / 511.5F - 1;
        return Math.abs(v) < 0.45F ? v * 0.15F : v;
    }

    private BusCrew() {}
}
