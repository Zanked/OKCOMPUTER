package com.cityvehicles.client;

import com.cityvehicles.client.mesh.Mesh;
import com.cityvehicles.entity.Gate;
import com.cityvehicles.entity.TaxiEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Такси: кузов, четыре колеса, две двери. Фары и фонарик на крыше светятся сами. */
public final class TaxiRenderer extends EntityRenderer<TaxiEntity> {
    private static final float U = 1 / 32F, WHEEL_R = 11.5F * U;
    private static final int OV = OverlayTexture.NO_OVERLAY;

    public TaxiRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 1.6F;
        shadowStrength = 0.75F;
    }

    @Override public ResourceLocation getTextureLocation(TaxiEntity e) { return TextureAtlas.LOCATION_BLOCKS; }
    private static BlockPos above(TaxiEntity e) { return BlockPos.containing(e.getX(), e.getY() + 2.3, e.getZ()); }
    @Override protected int getBlockLightLevel(TaxiEntity e, BlockPos pos) { return Math.max(super.getBlockLightLevel(e, pos), super.getBlockLightLevel(e, above(e))); }
    @Override protected int getSkyLightLevel(TaxiEntity e, BlockPos pos) { return Math.max(super.getSkyLightLevel(e, pos), super.getSkyLightLevel(e, above(e))); }
    @Override public boolean shouldRender(TaxiEntity e, net.minecraft.client.renderer.culling.Frustum f, double x, double y, double z) { return !e.hidden && e.ready() && super.shouldRender(e, f, x, y, z); }

    @Override
    public void render(TaxiEntity e, float yaw, float pt, PoseStack pose, MultiBufferSource buf, int light) {
        Gate gate = Gate.of(e, pt);
        shadowStrength = gate == null ? 0.75F : 0.75F * gate.part(e, pt);
        super.render(e, yaw, pt, pose, buf, light);
        GateFx.frame(gate, e, pt, pose, buf);
        if (gate != null && gate.shown == Gate.NONE) return;
        GateFx.cut(gate, e, pt, pose);
        Mesh m = Mesh.get("taxi");
        double far = entityRenderDispatcher.distanceToSqr(e), s = e.s(pt);
        float time = e.tickCount + pt, v = (float) e.speed(), turn = Mth.lerp(pt, e.turnO, e.turn), spin = (float) (s / WHEEL_R), open = Mth.lerp(pt, e.doorO, e.door);
        open = open * open * (3 - 2 * open);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(pt, e.yRotO, e.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(pt, e.xRotO, e.getXRot())));
        GateFx.film(gate, e, pt, pose, buf);
        VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        Mesh.Part wheel = m.part("wheel");
        for (int side = -1; side <= 1; side += 2) for (int z = 0; z < 2; z++) {
            pose.pushPose();
            pose.translate(side * 34.6F * U, WHEEL_R, (z == 0 ? 47 : -46) * U);
            if (z == 0) pose.mulPose(Axis.YP.rotationDegrees(-turn));
            if (side < 0) pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.mulPose(Axis.XP.rotation(side * spin));
            Mesh.draw(wheel, pose.last(), vc, light, OV, -1, false, true);
            pose.popPose();
        }
        pose.translate(0, v > 0.02F ? Mth.sin((float) s * 2.1F) * 0.008F : Mth.sin(time * 2.6F) * 0.002F, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(turn * v * 0.12F));
        int room = LightTexture.pack(Math.max(LightTexture.block(light), e.lamps()), LightTexture.sky(light));
        if (far < 64 * 64) BusCrew.driver(e, pose, vc, room, time, turn, far < 24 * 24, 15.5F, 23.6F, 1, 0.92F);
        Mesh.draw(m.part("body"), pose.last(), vc, light, room, OV, -1, false, far < 56 * 56, far < 80 * 80);
        doors(e, m, pose, vc, light, room, open, false);
        if (far < 90 * 90) {
            VertexConsumer glass = buf.getBuffer(Glass.TYPE);
            Mesh.draw(m.part("body"), pose.last(), glass, light, OV, -1, true, true);
            doors(e, m, pose, glass, light, room, open, true);
        }
        pose.popPose();
        Mesh.whole();
    }

    /** Открывается только дверь со стороны тротуара. */
    private static void doors(TaxiEntity e, Mesh m, PoseStack pose, VertexConsumer vc, int light, int room, float open, boolean glass) {
        for (int i = 0; i < 2; i++) {
            Mesh.Part d = m.part("door" + i);
            pose.pushPose();
            pose.translate(d.px, d.py, d.pz);
            if (e.mirror() == (i == 1)) pose.mulPose(Axis.YP.rotationDegrees((i == 0 ? 1 : -1) * open * 62));
            Mesh.draw(d, pose.last(), vc, light, room, OV, -1, glass, true, true);
            pose.popPose();
        }
    }
}
