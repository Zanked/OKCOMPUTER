package com.citygarage.client;

import com.citygarage.Kind;
import com.citygarage.client.mesh.Mesh;
import com.citygarage.Showroom;
import com.citygarage.entity.CarEntity;
import com.citygarage.entity.CarSolid;
import com.citygarage.item.CarItem;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;

/** Автосалон на стороне игрока. Приложения компьютера и телефона (другой мод) зовут эти методы по именам: только простые типы. */
public final class ShowroomView {
    public static CompoundTag catalog() {
        warm();
        return Showroom.catalog();
    }

    private static Kind kind(String id) {
        for (Kind k : Kind.values()) if (k.id.equals(id)) return k;
        return Kind.BUMBLEBEE;
    }

    /** Название машины на языке игры. */
    public static String name(String id) { return net.minecraft.network.chat.Component.translatable("car.city_garage." + id).getString(); }
    public static String about(String id) { return net.minecraft.network.chat.Component.translatable("car.city_garage." + id + ".about").getString(); }
    public static String color(String id, int paint) { return net.minecraft.network.chat.Component.translatable("color.city_garage.plain." + com.citygarage.item.Paint.name(paint)).getString(); }
    public static ItemStack icon(String id, int paint) { return CarItem.of(kind(id), paint); }

    private static final org.joml.Vector3f UP = new org.joml.Vector3f(0, 1, 0);

    /** Модели читаются заранее, пока открывается окно: при первом выборе машины картинка не замирает. */
    public static void warm() {
        Kind[] k = Kind.values();
        String[] n = new String[k.length];
        for (int i = 0; i < n.length; i++) n[i] = k[i].mesh;
        Mesh.warm(n);
    }

    /** Машина в окне: середина в (x, y), w и h — сколько места, yaw — поворот, tilt — наклон камеры. */
    public static void draw(GuiGraphics g, String id, int paint, float x, float y, float w, float h, float yaw, float tilt) {
        Kind k = kind(id);
        float len = (float) k.body.length() * 2 + 0.4F, high = (float) k.body.high(), s = Math.min(w / len, h / (high + 1.1F));
        g.flush();
        PoseStack p = g.pose();
        p.pushPose();
        p.translate(x, y, 300);
        p.scale(s, -s, s);
        p.mulPose(Axis.XP.rotationDegrees(tilt));
        p.mulPose(Axis.YP.rotationDegrees(yaw));
        p.translate(0, -high / 2, 0);
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderLights(UP, UP);                                // тени уже в красках модели: свет ровно сверху, как на улице
        CarRenderer.still(k, paint, p, g.bufferSource(), LightTexture.FULL_BRIGHT, true);
        g.flush();
        Lighting.setupFor3DItems();
        p.popPose();
    }

    /** Машины рядом, которые можно перекрасить: {uuid, id, paint, far}, ближние первыми. */
    public static ListTag near() {
        ListTag l = new ListTag();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return l;
        CarSolid.list(mc.level).stream().filter(c -> c.level() == mc.level && !c.isRemoved() && !c.arrives() && c.distanceTo(mc.player) < 32)
                .sorted(java.util.Comparator.comparingDouble((CarEntity c) -> c.distanceToSqr(mc.player))).limit(12).forEach(c -> {
                    CompoundTag t = new CompoundTag();
                    t.putUUID("uuid", c.getUUID());
                    t.putString("id", c.kind().id);
                    t.putInt("paint", c.paint());
                    t.putInt("far", Math.round(c.distanceTo(mc.player)));
                    l.add(t);
                });
        return l;
    }

    /** Выбрать место в мире. ok получает {x, y, z, поворот}, no — если передумал. */
    public static void place(String id, int paint, Consumer<double[]> ok, Runnable no) { Placing.start(kind(id), paint, ok, no); }

    private ShowroomView() {}
}
