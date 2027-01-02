package com.cityvehicles.client;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.client.mesh.Mesh;
import com.cityvehicles.entity.BusEntity;
import com.cityvehicles.entity.Gate;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Автобус: кузов, четыре колеса, две створки двери и живое табло. За рулём сидит водитель. */
public final class BusRenderer extends EntityRenderer<BusEntity> {
    private static final float U = 1 / 32F, WHEEL_R = 15 * U;
    private final Font font;

    public BusRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        font = ctx.getFont();
        shadowRadius = 2.1F;
        shadowStrength = 0.75F;
    }

    @Override
    public ResourceLocation getTextureLocation(BusEntity e) { return TextureAtlas.LOCATION_BLOCKS; }

    /** Свет — над крышей или у двери, где светлее: автобус не темнеет из-за одного блока внутри него. */
    @Override
    protected int getBlockLightLevel(BusEntity e, BlockPos pos) { return Math.max(super.getBlockLightLevel(e, pos), super.getBlockLightLevel(e, BlockPos.containing(e.getX(), e.getY() + 3.3, e.getZ()))); }

    @Override
    protected int getSkyLightLevel(BusEntity e, BlockPos pos) { return Math.max(super.getSkyLightLevel(e, pos), super.getSkyLightLevel(e, BlockPos.containing(e.getX(), e.getY() + 3.3, e.getZ()))); }

    @Override
    public boolean shouldRender(BusEntity e, net.minecraft.client.renderer.culling.Frustum f, double x, double y, double z) { return !e.hidden && e.ready() && super.shouldRender(e, f, x, y, z); }

    @Override
    public void render(BusEntity e, float yaw, float pt, PoseStack pose, MultiBufferSource buf, int light) {
        Gate gate = Gate.of(e, pt);
        shadowStrength = gate == null ? 0.75F : 0.75F * gate.part(e, pt);
        super.render(e, yaw, pt, pose, buf, light);
        GateFx.frame(gate, e, pt, pose, buf);
        if (gate != null && gate.shown == Gate.NONE) return;
        GateFx.cut(gate, e, pt, pose);
        Mesh m = Mesh.get("bus");
        int tint = CityVehicles.color(e.color()), ov = OverlayTexture.NO_OVERLAY;
        double far = entityRenderDispatcher.distanceToSqr(e);
        boolean small = far < 56 * 56;
        double s = e.s(pt);
        float time = e.tickCount + pt, v = (float) e.speed();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(pt, e.yRotO, e.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(pt, e.xRotO, e.getXRot())));
        VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        float turn = Mth.lerp(pt, e.turnO, e.turn), spin = (float) (s / WHEEL_R);
        Mesh.Part wheel = m.part("wheel");
        for (int side = -1; side <= 1; side += 2) for (int z = 0; z < 2; z++) {
            pose.pushPose();
            pose.translate(side * 41.4F * U, WHEEL_R, (z == 0 ? 48 : -66) * U);
            if (z == 0) pose.mulPose(Axis.YP.rotationDegrees(-turn));
            if (side < 0) pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.mulPose(Axis.XP.rotation(side * spin));
            Mesh.draw(wheel, pose.last(), vc, light, ov, tint, false, true);
            pose.popPose();
        }
        // кузов чуть покачивается на ходу и дрожит, когда мотор работает на месте
        pose.pushPose();
        pose.translate(0, v > 0.02F ? Mth.sin((float) s * 1.9F) * 0.010F : Mth.sin(time * 2.4F) * 0.0025F, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(turn * v * 0.10F));
        if (far < 64 * 64) BusCrew.driver(e, pose, vc, lamps(light), time, turn, far < 24 * 24);
        GateFx.film(gate, e, pt, pose, buf);
        if (e.mirror()) pose.scale(-1, 1, 1);                                // дверь с другой стороны
        Mesh.draw(m.part("body"), pose.last(), vc, light, lamps(light), ov, tint, false, small, far < 96 * 96);
        float open = Mth.lerp(pt, e.doorO, e.door);
        open = open * open * (3 - 2 * open);
        for (int i = 0; i < 2; i++) {
            Mesh.Part d = m.part("door" + i);
            pose.pushPose();
            pose.translate(d.px, d.py, d.pz);
            pose.mulPose(Axis.YP.rotationDegrees((i == 0 ? -1 : 1) * open * 86));
            Mesh.draw(d, pose.last(), vc, light, lamps(light), ov, tint, false, true, true);
            pose.popPose();
        }
        if (far < 90 * 90) {
            VertexConsumer glass = buf.getBuffer(Glass.TYPE);
            Mesh.draw(m.part("body"), pose.last(), glass, light, ov, tint, true, true);
            for (int i = 0; i < 2; i++) {
                Mesh.Part d = m.part("door" + i);
                pose.pushPose();
                pose.translate(d.px, d.py, d.pz);
                pose.mulPose(Axis.YP.rotationDegrees((i == 0 ? -1 : 1) * open * 86));
                Mesh.draw(d, pose.last(), glass, light, ov, tint, true, true);
                pose.popPose();
            }
        }
        if (e.mirror()) pose.scale(-1, 1, 1);
        if (far < 64 * 64 && GateFx.seen(pose, 0, 88 * U, 113.7F * U)) text(e, pose, buf);
        if (RideCam.aboard == e && RideCam.aim >= 0) LevelRenderer.renderLineBox(pose, buf.getBuffer(RenderType.lines()), e.seatBox(RideCam.aim).inflate(0.012), 1F, 0.98F, 0.9F, 0.9F);
        pose.popPose();
        pose.popPose();
        Mesh.whole();
    }

    /** В салоне горят лампы: ночью окна светятся тёплым светом. */
    private static int lamps(int light) { return LightTexture.pack(Math.max(LightTexture.block(light), 13), LightTexture.sky(light)); }

    /** Табло: номер и название остановки; длинное название ужимается, но всегда целиком. */
    private void text(BusEntity e, PoseStack pose, MultiBufferSource buf) {
        float k = 0.028F, wide = 60 * U / k;
        String n = String.valueOf(e.number()), t = e.title();
        pose.pushPose();
        pose.translate(-30 * U, 88.7F * U, 113.75F * U);
        pose.scale(k, -k, k);
        float nw = font.width(n);
        font.drawInBatch(n, 3, -4, 0xFFFFC24A, false, pose.last().pose(), buf, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        float x0 = nw + 8, room = wide - x0 - 3, w = font.width(t), q = Math.min(1F, room / Math.max(1F, w));
        pose.translate(x0 + (room - w * q) / 2, 0, 0);
        pose.scale(q, q, 1);
        font.drawInBatch(t, 0, -4, 0xFFFFC24A, false, pose.last().pose(), buf, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
