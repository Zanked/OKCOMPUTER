package com.cityvehicles.client;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.client.mesh.Mesh;
import com.cityvehicles.entity.Gate;
import com.cityvehicles.entity.TrainEntity;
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

/** Вагон метро: кузов, раздвижные двери с одной стороны, фары у головы и красные огни у хвоста. */
public final class TrainRenderer extends EntityRenderer<TrainEntity> {
    private static final float U = 1 / 32F;
    private static final int OV = OverlayTexture.NO_OVERLAY;
    private static final String[] LEAF = {"La", "Lb", "Ra", "Rb"};
    private final Font font;

    public TrainRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        font = ctx.getFont();
        shadowRadius = 0;
    }

    @Override public ResourceLocation getTextureLocation(TrainEntity e) { return TextureAtlas.LOCATION_BLOCKS; }

    /** Самое светлое место вокруг: под крышей туннеля и над платформой, а не только внутри вагона. */
    private static int bright(TrainEntity e, BlockPos pos, java.util.function.ToIntFunction<BlockPos> at) {
        int l = at.applyAsInt(pos);
        for (float z = -3; z <= 3; z += 3) l = Math.max(l, at.applyAsInt(BlockPos.containing(e.getX() - Mth.sin(e.getYRot() * Mth.DEG_TO_RAD) * z, e.getY() + 1.6, e.getZ() + Mth.cos(e.getYRot() * Mth.DEG_TO_RAD) * z)));
        return l;
    }

    @Override protected int getBlockLightLevel(TrainEntity e, BlockPos pos) { return bright(e, pos, p -> super.getBlockLightLevel(e, p)); }
    @Override protected int getSkyLightLevel(TrainEntity e, BlockPos pos) { return bright(e, pos, p -> super.getSkyLightLevel(e, p)); }
    @Override public boolean shouldRender(TrainEntity e, net.minecraft.client.renderer.culling.Frustum f, double x, double y, double z) { return !e.hidden && e.ready() && super.shouldRender(e, f, x, y, z); }

    @Override
    public void render(TrainEntity e, float yaw, float pt, PoseStack pose, MultiBufferSource buf, int light) {
        super.render(e, yaw, pt, pose, buf, light);
        Gate gate = Gate.of(e, pt);
        GateFx.frame(gate, e, pt, pose, buf);
        if (gate != null && gate.shown == Gate.NONE) return;
        GateFx.cut(gate, e, pt, pose);
        Mesh m = Mesh.get("metro");
        int tint = CityVehicles.color(e.color()), room = LightTexture.pack(Math.max(LightTexture.block(light), e.lamps()), LightTexture.sky(light));
        double far = entityRenderDispatcher.distanceToSqr(e), s = e.s(pt);
        float time = e.tickCount + pt, v = (float) e.speed(), open = Mth.lerp(pt, e.doorO, e.door);
        open = open * open * (3 - 2 * open) * 18.5F * U;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(pt, e.yRotO, e.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(pt, e.xRotO, e.getXRot())));
        pose.translate(0, v > 0.02F ? Mth.sin((float) s * 1.4F) * 0.006F : 0, 0);
        float see = Mth.lerp(pt, e.alphaO, e.alpha);
        if (see <= 0.01F) {
            pose.popPose();
            Mesh.whole();
            return;
        }
        GateFx.film(gate, e, pt, pose, buf);
        boolean solid = see > 0.99F;
        VertexConsumer vc = solid ? buf.getBuffer(Sheets.cutoutBlockSheet()) : new Pale(buf.getBuffer(Sheets.translucentCullBlockSheet()), see);
        if (!e.isTail() && far < 64 * 64) BusCrew.driver(e, pose, vc, room, time, 0, far < 24 * 24, 20, 43, 119, 0.92F);
        Mesh.draw(m.part("body"), pose.last(), vc, light, room, OV, tint, false, far < 48 * 48, far < 72 * 72);
        Mesh.draw(m.part(e.isTail() ? "red" : "white"), pose.last(), vc, light, OV, tint, false, true);
        leaves(e, m, pose, vc, light, room, tint, open, false);
        if (far < 72 * 72 && solid) {
            VertexConsumer glass = buf.getBuffer(Glass.TYPE);
            Mesh.draw(m.part("body"), pose.last(), glass, light, OV, tint, true, true);
            leaves(e, m, pose, glass, light, room, tint, open, true);
        }
        if (far < 64 * 64 && see > 0.5F && GateFx.seen(pose, 0, 98 * U, 143 * U)) text(e, pose, buf);
        if (RideCam.aboard == e && RideCam.aim >= 0) LevelRenderer.renderLineBox(pose, buf.getBuffer(RenderType.lines()), e.seatBox(RideCam.aim).inflate(0.012), 1F, 0.98F, 0.9F, 0.9F);
        pose.popPose();
        Mesh.whole();
    }

    /** Полупрозрачный поезд: только если его пришлось переставить рывком. */
    private record Pale(VertexConsumer to, float a) implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) { to.addVertex(x, y, z); return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int al) { to.setColor(r, g, b, (int) (al * a)); return this; }
        @Override public VertexConsumer setUv(float u, float v) { to.setUv(u, v); return this; }
        @Override public VertexConsumer setUv1(int u, int v) { to.setUv1(u, v); return this; }
        @Override public VertexConsumer setUv2(int u, int v) { to.setUv2(u, v); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { to.setNormal(x, y, z); return this; }
    }

    /** Двери открываются только к платформе. */
    private static void leaves(TrainEntity e, Mesh m, PoseStack pose, VertexConsumer vc, int light, int room, int tint, float open, boolean glass) {
        for (int i = 0; i < 4; i++) {
            float z = i < 2 == e.mirror() ? (i & 1) == 0 ? open : -open : 0;
            if (z != 0) {
                pose.pushPose();
                pose.translate(0, 0, z);
            }
            Mesh.draw(m.part(LEAF[i]), pose.last(), vc, light, room, OV, tint, glass, true, true);
            if (z != 0) pose.popPose();
        }
    }

    /** Табло над окном: номер линии и куда едем. */
    private void text(TrainEntity e, PoseStack pose, MultiBufferSource buf) {
        float k = 0.0255F, wide = 53 * U / k;
        String n = String.valueOf(e.number()), t = e.title();
        pose.pushPose();
        pose.translate(-26.5F * U, 97.9F * U, 143.65F * U);
        pose.mulPose(Axis.XP.rotationDegrees(-10.8F));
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
