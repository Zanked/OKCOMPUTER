package com.garderob.client.mesh;

import com.garderob.wear.Cloth;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/** Из каких частей собрана вещь без хозяина и как они стоят. Одинаково для запечённой в блок и для живой вешалки — поэтому при переходе ничего не прыгает. */
public final class Dress {
    public interface Out { void part(Mesh.Part p, PoseStack.Pose pose); }

    public static final float U = 1 / 16F;

    /** Вещь от плеч вниз (шапка — от низа головы вверх). */
    public static void draw(Cloth c, PoseStack pose, Out out) {
        Mesh m = Mesh.get(Cloth.SETS[c.set()]);
        switch (c.kind()) {
            case Cloth.HEAD -> {
                out.part(m.part("head"), pose.last());
                if (m.has("in")) out.part(m.part("in"), pose.last());
            }
            case Cloth.TOP -> {
                out.part(m.part("body"), pose.last());
                if (m.has("tail")) at(m.part("tail"), pose, 0, 0, 0, 0, out);
                at(m.part("larm"), pose, 5 * U, -2 * U, 0, 3, out);
                at(m.part("rarm"), pose, -5 * U, -2 * U, 0, -3, out);
            }
            default -> {
                at(m.part("hips"), pose, 0, 9.8F * U, 0, 0, out);
                at(m.part("lleg"), pose, 1.95F * U, -2.2F * U, 0, 0, out);
                at(m.part("rleg"), pose, -1.95F * U, -2.2F * U, 0, 0, out);
            }
        }
    }

    private static void at(Mesh.Part p, PoseStack pose, float x, float y, float z, float roll, Out out) {
        pose.pushPose();
        pose.translate(x + p.px, y + p.py, z + p.pz);
        if (roll != 0) pose.mulPose(Axis.ZP.rotationDegrees(roll));
        out.part(p, pose.last());
        pose.popPose();
    }

    // ---------------------------------------------------------------- места на вешалке (в осях мебели, блоки)
    /** Вещь на плечиках: крючок на трубе. */
    public static void hang(Cloth c, PoseStack pose, float scale, Out out) {
        out.part(Mesh.get("rack").part("hanger"), pose.last());
        if (c == null) return;
        pose.pushPose();
        pose.translate(0, -2.6F * U, 0);
        pose.scale(scale, scale, scale);
        draw(c, pose, out);
        pose.popPose();
    }

    public static float hangerX(int slot) { return (-11.5F + slot * 4.6F) * U; }
    public static final float HANGER_Y = 29.9F * U, HANG = 0.78F, SHELF_Y = 3.82F * U;
    public static float hatX(int i) { return (-9.2F + i * 9.2F) * U; }
    /** Вязаная шапка без головы лежит ниже капюшона. */
    public static float sink(Cloth c) { return -low(c) * U * hat(c); }
    /** Во сколько раз уменьшена шапка на полке: шляпы с полями шире, а место одно. */
    public static float hat(Cloth c) { return c.style() == 2 ? 0.78F : 0.92F; }
    private static float low(Cloth c) { return c.style() == 0 ? 4.1F : c.style() == 1 ? -0.36F : Cloth.SETS[c.set()].equals("retro") ? 4.78F : 5.33F; }
    /** Середина шапки по высоте. */
    public static float middle(Cloth c) { return (low(c) + (c.style() == 1 ? 4.6F : 3)) * U; }

    private Dress() {}
}
