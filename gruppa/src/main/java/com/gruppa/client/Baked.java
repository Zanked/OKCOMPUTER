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
    static final List<String> PARTS = java.util.stream.Stream.concat(java.util.stream.Stream.of("violin", "cello", "contrabass", "flute", "oboe", "clarinet", "bassoon", "sax", "trumpet", "horn", "trombone", "tuba", "opera_rose", "baton", "bow", "mallet", "slide").map(n -> "held_" + n), java.util.stream.Stream.of("chair", "big_grand_piano", "big_upright_piano", "big_harp", "big_timpani", "big_orchestra_drums", "kit_cherry", "kit_mint", "kit_honey", "kit_hat", "kit_crash", "kit_ride", "kit_beater", "kit_china", "kit_splash", "kit_big_graphite", "kit_big_cherry", "kit_big_sky", "stick", "mic", "spot_yoke", "spot_clamp", "spot_head", "spot_lens", "phone", "cone_speaker_cream", "cone_speaker_graphite", "cone_speaker_walnut", "cone_subwoofer_cream", "cone_subwoofer_graphite", "cone_speaker_small_cherry", "cone_speaker_small_mint", "cone_speaker_small_walnut")).toList();

    static ModelResourceLocation id(String n) { return ModelResourceLocation.standalone(Gruppa.id("item/" + n)); }

    static void draw(String name, PoseStack pose, MultiBufferSource buf, int light) {
        Minecraft mc = Minecraft.getInstance();
        mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buf.getBuffer(Sheets.cutoutBlockSheet()), null, mc.getModelManager().getModel(id(name)), 1, 1, 1, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
    }

    /** Деталь, подкрашенная цветом. */
    static void draw(String name, PoseStack pose, MultiBufferSource buf, int light, float r, float g, float b) {
        var v = buf.getBuffer(Sheets.cutoutBlockSheet());
        for (var q : Minecraft.getInstance().getModelManager().getModel(id(name)).getQuads(null, null, RANDOM, ModelData.EMPTY, null)) v.putBulkData(pose.last(), q, r, g, b, 1, light, OverlayTexture.NO_OVERLAY);
    }

    private static final net.minecraft.util.RandomSource RANDOM = net.minecraft.util.RandomSource.create();

    /** Повернуть оси: x, y, z — куда смотрят оси модели. */
    static void axes(PoseStack pose, Matrix3f m) { pose.mulPose(new Matrix4f().set(m)); }

    /** Палочка в кисти: начало — у ладони, y — вдоль руки. */
    static void stick(PoseStack pose, MultiBufferSource buf, int light, float bend) {
        pose.mulPose(Axis.XP.rotation(-bend));
        pose.scale(0.9F, 0.9F, 0.9F);
        pose.translate(0, -1.4F / 16, 0);
        draw("stick", pose, buf, light);
    }

    /** Микрофон в кисти: up — куда смотрит головка; начало — там, где его держат. */
    static void mic(PoseStack pose, MultiBufferSource buf, int light, org.joml.Vector3f up, float scale) {
        org.joml.Vector3f y = new org.joml.Vector3f(up), x = new org.joml.Vector3f(1, 0, 0);
        x.sub(new org.joml.Vector3f(y).mul(x.dot(y))).normalize();
        axes(pose, new Matrix3f(x, y, new org.joml.Vector3f(x).cross(y)));
        pose.scale(scale, scale, scale);
        pose.translate(0, -2.2F / 16, 0);
        draw("mic", pose, buf, light);
    }

    private Baked() {}
}
