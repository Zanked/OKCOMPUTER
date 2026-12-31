package com.gruppa.client;

import com.gruppa.Gruppa;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Готовые модели деталей: установка, тарелки, палочка. */
final class Baked {
    static final List<String> PARTS = List.of("kit_cherry", "kit_mint", "kit_honey", "kit_hat", "kit_crash", "kit_ride", "kit_beater", "kit_china", "kit_splash", "kit_big_graphite", "kit_big_cherry", "kit_big_sky", "stick");

    static ModelResourceLocation id(String n) { return ModelResourceLocation.standalone(Gruppa.id("item/" + n)); }

    static void draw(String name, PoseStack pose, MultiBufferSource buf, int light) {
        Minecraft mc = Minecraft.getInstance();
        mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buf.getBuffer(Sheets.cutoutBlockSheet()), null, mc.getModelManager().getModel(id(name)), 1, 1, 1, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
    }

    /** Повернуть оси: x, y, z — куда смотрят оси модели. */
    static void axes(PoseStack pose, Matrix3f m) { pose.mulPose(new Matrix4f().set(m)); }

    /** Палочка в кисти: начало — у ладони, y — вдоль руки. */
    static void stick(PoseStack pose, MultiBufferSource buf, int light, float bend) {
        pose.mulPose(Axis.XP.rotation(-bend));
        pose.scale(0.9F, 0.9F, 0.9F);
        pose.translate(0, -1.4F / 16, 0);
        draw("stick", pose, buf, light);
    }

    private Baked() {}
}
