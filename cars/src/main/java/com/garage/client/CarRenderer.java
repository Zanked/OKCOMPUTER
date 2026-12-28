package com.garage.client;

import com.garage.client.mesh.Mesh;
import com.garage.entity.CarEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** «Шмель»: вблизи — кузов с дверями, багажником, салоном и стрелками, издалека — одна лёгкая модель. */
public final class CarRenderer extends EntityRenderer<CarEntity> {
    private static final float U = 1 / 32F, R = 13.5F * U;
    /** Расцветка машины, которую сейчас рисуем (рисует один поток). */
    private static int set = 4;
    private static final int OV = OverlayTexture.NO_OVERLAY;

    public CarRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 1.7F;
        shadowStrength = 0.75F;
    }

    @Override public ResourceLocation getTextureLocation(CarEntity e) { return TextureAtlas.LOCATION_BLOCKS; }
    private static BlockPos above(CarEntity e) { return BlockPos.containing(e.getX(), e.getY() + 1.9, e.getZ()); }
    @Override protected int getBlockLightLevel(CarEntity e, BlockPos pos) { return Math.max(super.getBlockLightLevel(e, pos), super.getBlockLightLevel(e, above(e))); }
    @Override protected int getSkyLightLevel(CarEntity e, BlockPos pos) { return Math.max(super.getSkyLightLevel(e, pos), super.getSkyLightLevel(e, above(e))); }
    @Override public boolean shouldRender(CarEntity e, Frustum f, double x, double y, double z) { return super.shouldRender(e, f, x, y, z) || entityRenderDispatcher.camera.getEntity() != null && entityRenderDispatcher.camera.getEntity().getVehicle() == e; }

    @Override
    public void render(CarEntity e, float yaw, float pt, PoseStack pose, MultiBufferSource buf, int light) {
        super.render(e, yaw, pt, pose, buf, light);
        set = e.paint();
        double far = entityRenderDispatcher.distanceToSqr(e);
        boolean lights = e.flag(CarEntity.LIGHTS), brake = e.flag(CarEntity.BRAKE);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(pt, e.yRotO, e.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(pt, e.xRotO, e.getXRot())));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(pt, e.rollO, e.roll)));
        VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        Mesh m = Mesh.get("car");
        if (far > 40 * 40) {
            draw(Mesh.get("far").part("body"), pose, vc, light, light, false, true, far < 64 * 64);
            lamps(m, pose, vc, lights, brake);
            pose.popPose();
            return;
        }
        float v = e.speed(), turn = Mth.lerp(pt, e.steerO, e.steer), spin = Mth.lerp(pt, e.spinO, e.spin);
        boolean near = far < 26 * 26, room = far < 34 * 34;
        // ---- колёса
        Mesh.Part wheel = m.part("wheel");
        for (int side = -1; side <= 1; side += 2) for (int f = 0; f < 2; f++) {
            pose.pushPose();
            pose.translate(side * (f == 0 ? 37.8F : 39F) * U, 14 * U, (f == 0 ? 53 : -51) * U);
            if (f == 0) pose.mulPose(Axis.YP.rotationDegrees(turn));
            if (side > 0) pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.mulPose(Axis.XP.rotation(-side * spin));
            draw(wheel, pose, vc, light, light, false, true, true);
            pose.popPose();
        }
        // ---- кузов чуть кренится в поворотах и дрожит от мотора
        if (e.driver() != null) pose.translate(0, Mth.sin((e.tickCount + pt) * 2.9F) * 0.0016F, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.clamp(turn * v * 0.16F, -2.2F, 2.2F)));
        int in = LightTexture.pack(Math.max(LightTexture.block(light), lights ? 6 : 0), LightTexture.sky(light));
        draw(m.part("body"), pose, vc, light, in, false, near, room);
        lamps(m, pose, vc, lights, brake);
        float l = ease(Mth.lerp(pt, e.doorLO, e.doorL)), r = ease(Mth.lerp(pt, e.doorRO, e.doorR)), t = ease(Mth.lerp(pt, e.trunkO, e.trunk));
        hinged(m.part("doorL"), Axis.YP, -62 * l, pose, vc, light, in, false);
        hinged(m.part("doorR"), Axis.YP, 62 * r, pose, vc, light, in, false);
        hinged(m.part("trunk"), Axis.XP, 56 * t, pose, vc, light, in, false);
        // ---- руль и приборы
        if (room) {
            pose.pushPose();
            pose.translate(0, -2.4F * U, 0);                                 // руль чуть ниже: приборы видно целиком
            draw(m.part("column"), pose, vc, light, in, false, true, true);
            Mesh.Part w = m.part("wheel_s");
            pose.pushPose();
            pose.translate(w.px, w.py, w.pz);
            pose.mulPose(Axis.XP.rotationDegrees(22));
            pose.mulPose(Axis.ZP.rotationDegrees(-turn * 3.2F));
            draw(w, pose, vc, in, in, false, true, true);
            pose.popPose();
            pose.popPose();
            if (near) {
                needle(m.part("needle"), Mth.lerp(pt, e.needleO, e.needle), pose, vc, in);
                needle(m.part("needle2"), Mth.lerp(pt, e.rpmO, e.rpm), pose, vc, in);
                Deck d = Deck.of(e);
                if (d != null && d.state != null && d.state.on()) draw(m.part("dial"), pose, vc, light, in, false, true, true);
            }
        }
        // ---- стекло последним
        VertexConsumer glass = buf.getBuffer(Glass.TYPE);
        draw(m.part("body"), pose, glass, light, light, true, true, true);
        hinged(m.part("doorL"), Axis.YP, -62 * l, pose, glass, light, light, true);
        hinged(m.part("doorR"), Axis.YP, 62 * r, pose, glass, light, light, true);
        pose.popPose();
    }

    private static float ease(float t) { return t * t * (3 - 2 * t); }

    private static void lamps(Mesh m, PoseStack pose, VertexConsumer vc, boolean lights, boolean brake) {
        if (lights) draw(m.part("head"), pose, vc, 0, 0, false, true, true);
        if (lights || brake) draw(m.part("tail"), pose, vc, 0, 0, false, true, true);
    }

    private static void draw(Mesh.Part p, PoseStack pose, VertexConsumer vc, int light, int in, boolean glass, boolean small, boolean room) { Mesh.draw(p, pose.last(), vc, light, in, OV, set, glass, small, room); }

    private static void hinged(Mesh.Part p, Axis axis, float a, PoseStack pose, VertexConsumer vc, int light, int in, boolean glass) {
        pose.pushPose();
        pose.translate(p.px, p.py, p.pz);
        if (a != 0) pose.mulPose(axis.rotationDegrees(a));
        draw(p, pose, vc, light, in, glass, true, true);
        pose.popPose();
    }

    private static void needle(Mesh.Part p, float f, PoseStack pose, VertexConsumer vc, int light) {
        pose.pushPose();
        pose.translate(p.px, p.py, p.pz);
        pose.mulPose(Axis.ZP.rotationDegrees(-130 + 260 * Mth.clamp(f, 0, 1)));
        draw(p, pose, vc, light, light, false, true, true);
        pose.popPose();
    }
}
