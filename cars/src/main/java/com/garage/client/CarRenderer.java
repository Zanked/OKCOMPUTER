package com.garage.client;

import com.garage.Kind;
import com.garage.client.mesh.Mesh;
import com.garage.item.Paint;
import com.garage.entity.CarEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Машина: вблизи — кузов с дверями, багажником, салоном и стрелками, издалека — одна лёгкая модель. */
public final class CarRenderer extends EntityRenderer<CarEntity> {
    private static final float U = 1 / 32F;
    /** Расцветка машины, которую сейчас рисуем (рисует один поток). */
    private static int set = 4;
    private static final int OV = OverlayTexture.NO_OVERLAY;

    public CarRenderer(EntityRendererProvider.Context ctx, Kind kind) {
        super(ctx);
        shadowRadius = kind.shadow;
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
        if (e.show == null) {
            machine(e, pt, pose, buf, light);
            return;
        }
        pose.pushPose();                                                     // машину привозят: рамка, срез и водитель
        stand(e, pt, pose);
        boolean hidden = Arrival.cut(e, pt, pose);
        pose.popPose();
        try {
            if (!hidden) machine(e, pt, pose, buf, light);
        } finally {
            Mesh.whole();
        }
        pose.pushPose();
        stand(e, pt, pose);
        Arrival.driver(e, pt, pose, buf, light);
        Arrival.light(e, pt, pose, buf);
        pose.popPose();
    }

    private void machine(CarEntity e, float pt, PoseStack pose, MultiBufferSource buf, int light) {
        set = e.paint();
        Matrix4f base = Cam.inside() && e == ClientSetup.car() ? new Matrix4f(pose.last().pose()) : null;
        double far = entityRenderDispatcher.distanceToSqr(e);
        boolean lights = e.flag(CarEntity.LIGHTS), brake = e.flag(CarEntity.BRAKE);
        pose.pushPose();
        stand(e, pt, pose);
        VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        Kind kind = e.kind();
        Mesh m = Mesh.get(kind.mesh);
        if (kind.bike != null) {
            bike(e, m, pt, pose, buf, vc, light, far, lights, brake);
            pose.popPose();
            if (base != null) self(e, base, buf, light, pt);
            return;
        }
        boolean big = kind.rear != null;                                     // в больших машинах граней больше: упрощаем раньше
        if (far > (big ? 34 * 34 : 40 * 40)) {
            draw(Mesh.get(kind.far).part("body"), pose, vc, light, light, false, true, far < 64 * 64);
            lamps(m, pose, vc, lights, brake);
            pose.popPose();
            return;
        }
        float v = e.speed(), turn = Mth.lerp(pt, e.steerO, e.steer), spin = Mth.lerp(pt, e.spinO, e.spin);
        boolean near = far < (big ? 22 * 22 : 26 * 26), room = kind.open() || far < (big ? 28 * 28 : 34 * 34);
        // ---- колёса
        Mesh.Part wheel = m.part("wheel");
        for (int side = -1; side <= 1; side += 2) for (int f = 0; f < 2; f++) {
            pose.pushPose();
            pose.translate(side * (f == 0 ? kind.wheels.front() : kind.wheels.rear()) * U, kind.wheels.r() * U, (f == 0 ? kind.wheels.zf() : kind.wheels.zr()) * U);
            if (f == 0) pose.mulPose(Axis.YP.rotationDegrees(turn));
            if (side < 0) pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.mulPose(Axis.XP.rotation(side * spin));
            draw(wheel, pose, vc, light, light, false, true, true);
            pose.popPose();
        }
        // ---- кузов чуть кренится в поворотах и дрожит от мотора
        sway(e, pt, pose);
        int in = LightTexture.pack(Math.max(LightTexture.block(light), lights ? 6 : 0), LightTexture.sky(light));
        draw(m.part("body"), pose, vc, light, in, false, near, room);
        lamps(m, pose, vc, lights, brake);
        float l = ease(Mth.lerp(pt, e.doorLO, e.doorL)), r = ease(Mth.lerp(pt, e.doorRO, e.doorR)), t = ease(Mth.lerp(pt, e.trunkO, e.trunk));
        hinged(m.part("doorL"), Axis.YP, -62 * l, pose, vc, light, in, false);
        hinged(m.part("doorR"), Axis.YP, 62 * r, pose, vc, light, in, false);
        float bl = big ? ease(Mth.lerp(pt, e.doorLBO, e.doorLB)) : 0, br = big ? ease(Mth.lerp(pt, e.doorRBO, e.doorRB)) : 0;
        if (big) {
            hinged(m.part("doorLB"), Axis.YP, -62 * bl, pose, vc, light, in, false);
            hinged(m.part("doorRB"), Axis.YP, 62 * br, pose, vc, light, in, false);
        }
        hinged(m.part("trunk"), Axis.XP, kind.trunkOpen * t, pose, vc, light, in, false);
        hinged(m.part("flap"), Axis.YP, -105 * ease(Mth.lerp(pt, e.flapO, e.flap)), pose, vc, light, light, false);
        // ---- руль и приборы
        if (room) {
            pose.pushPose();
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
                boolean on = d != null && d.state != null && d.state.on(), live = Dash.live(e);
                if (on && !live) draw(m.part("dial"), pose, vc, light, in, false, true, true);
                needle(m.part("knobL"), d == null ? 0 : d.knob(false), pose, vc, in);
                needle(m.part("knobR"), d == null ? 0 : d.knob(true), pose, vc, in);
                if (live) {
                    face(kind, pose, buf);
                    speed(e, pose, buf);
                }
            }
            if (base != null) self(e, base, buf, in, pt);
            vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        }
        // ---- стекло последним
        VertexConsumer glass = buf.getBuffer(Glass.TYPE);
        draw(m.part("body"), pose, glass, light, light, true, true, true);
        hinged(m.part("doorL"), Axis.YP, -62 * l, pose, glass, light, light, true);
        hinged(m.part("doorR"), Axis.YP, 62 * r, pose, glass, light, light, true);
        if (big) {
            hinged(m.part("doorLB"), Axis.YP, -62 * bl, pose, glass, light, light, true);
            hinged(m.part("doorRB"), Axis.YP, 62 * br, pose, glass, light, light, true);
        }
        hinged(m.part("trunk"), Axis.XP, kind.trunkOpen * t, pose, glass, light, light, true);
        pose.popPose();
    }

    /** Велосипед и мотоцикл: рама, вилка с рулём и передним колесом, заднее колесо, педали, подножка. */
    private void bike(CarEntity e, Mesh m, float pt, PoseStack pose, MultiBufferSource buf, VertexConsumer vc, int light, double far, boolean lights, boolean brake) {
        Kind kind = e.kind();
        boolean near = far < 30 * 30, pedals = kind.bike.pedals(), basket = e.flag(CarEntity.BASKET);
        sway(e, pt, pose);
        if (!near) {
            draw(Mesh.get(kind.far).part("body"), pose, vc, light, light, false, true, true);
            if (lights) hinged(m.part("head"), Axis.XP, 0, pose, vc, 0, 0, false);
            if (lights || brake) hinged(m.part("tail"), Axis.XP, 0, pose, vc, 0, 0, false);
            return;
        }
        float spin = Mth.lerp(pt, e.spinO, e.spin) * Mth.RAD_TO_DEG, tilt = kind.bike.tilt();
        draw(m.part("body"), pose, vc, light, light, false, true, true);
        if (lights || brake) hinged(m.part("tail"), Axis.XP, 0, pose, vc, 0, 0, false);
        hinged(m.part("wr"), Axis.XP, spin, pose, vc, light, light, false);
        hinged(m.part("stand"), Axis.XP, (pedals ? -80 : 72) * (1 - ease(Mth.lerp(pt, e.propO, e.prop))), pose, vc, light, light, false);
        if (pedals) hinged(m.part("crank"), Axis.XP, Mth.lerp(pt, e.crankO, e.crank) * Mth.RAD_TO_DEG, pose, vc, light, light, false);
        Mesh.Part s = m.part("steer"), w = m.part("wf");
        pose.pushPose();
        pose.translate(s.px, s.py, s.pz);
        pose.mulPose(Axis.XP.rotationDegrees(-tilt));
        pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(pt, e.steerO, e.steer)));
        pose.mulPose(Axis.XP.rotationDegrees(tilt));
        draw(s, pose, vc, light, light, false, true, true);
        if (pedals) draw(m.part(basket ? "basket" : "bare"), pose, vc, light, light, false, true, true);
        if (lights) draw(m.part(pedals && !basket ? "head2" : "head"), pose, vc, 0, 0, false, true, true);
        pose.translate(w.px - s.px, w.py - s.py, w.pz - s.pz);
        pose.mulPose(Axis.XP.rotationDegrees(spin));
        draw(w, pose, vc, light, light, false, true, true);
        pose.popPose();
    }

    /** Стоячая машина без водителя: в автосалоне и там, куда её привезут. flat — рисуем в окне, а не в мире. */
    static void still(Kind kind, int paint, PoseStack pose, MultiBufferSource buf, int light, boolean flat) {
        int old = set;
        set = Paint.clamp(kind, paint);
        Mesh.flat = flat;
        try {
            Mesh m = Mesh.get(kind.mesh);
            VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
            String[] parts = kind.bike != null ? new String[]{"body", "wr", "stand", "steer", "wf"} : kind.rear != null ? new String[]{"body", "column", "wheel_s", "doorL", "doorR", "doorLB", "doorRB", "trunk", "flap"} : new String[]{"body", "column", "wheel_s", "doorL", "doorR", "trunk", "flap"};
            for (String n : parts) hinged(m.part(n), Axis.XP, n.equals("wheel_s") ? 22 : 0, pose, vc, light, light, false);
            if (kind.bike != null) {
                if (kind.bike.pedals()) for (String n : new String[]{"crank", "basket"}) hinged(m.part(n), Axis.XP, 0, pose, vc, light, light, false);
                return;
            }
            for (int side = -1; side <= 1; side += 2) for (int f = 0; f < 2; f++) {
                pose.pushPose();
                pose.translate(side * (f == 0 ? kind.wheels.front() : kind.wheels.rear()) * U, kind.wheels.r() * U, (f == 0 ? kind.wheels.zf() : kind.wheels.zr()) * U);
                if (side < 0) pose.mulPose(Axis.YP.rotationDegrees(180));
                draw(m.part("wheel"), pose, vc, light, light, false, true, true);
                pose.popPose();
            }
            VertexConsumer glass = buf.getBuffer(Glass.TYPE);
            for (String n : parts) hinged(m.part(n), Axis.XP, 0, pose, glass, light, light, true);
        } finally {
            Mesh.flat = false;
            set = old;
        }
    }

    /** Как машина стоит на земле. */
    static void stand(CarEntity e, float pt, PoseStack pose) {
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(pt, e.yRotO, e.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(pt, e.xRotO, e.getXRot())));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(pt, e.rollO, e.roll) + Mth.lerp(pt, e.leanO, e.lean)));
    }

    /** Крен и дрожь кузова. */
    static void sway(CarEntity e, float pt, PoseStack pose) {
        if ((e.driver() != null || e.arrives()) && e.kind() != Kind.VELO) pose.translate(0, Mth.sin((e.tickCount + pt) * 2.9F) * 0.0016F, 0);
        if (e.kind().bike != null) return;
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.clamp(Mth.lerp(pt, e.steerO, e.steer) * e.speed() * 0.16F, -2.2F, 2.2F)));
    }

    /** Живой экран магнитолы и огоньки на её кнопках. */
    private static void face(Kind kind, PoseStack pose, MultiBufferSource buf) {
        VertexConsumer vc = buf.getBuffer(RenderType.text(Panel.ID));
        piece(kind, pose, vc, Panel.SX, Panel.SY, Panel.SW, Panel.SH);
        if (Cam.leaning()) for (int i = 0; i < 6; i++) if ((Dash.lit >> i & 1) != 0) piece(kind, pose, vc, Dash.barX(i), Dash.BAR, 20, 3);
    }

    /** Непрозрачный кусок кадра магнитолы на своём месте приборки. */
    private static void piece(Kind kind, PoseStack pose, VertexConsumer vc, float x, float y, float w, float h) {
        for (int k = 0; k < 4; k++) {
            float cx = k == 1 || k == 2 ? x + w : x, cy = k < 2 ? y + h : y;
            Vector3f p = Dash.at(kind, cx / 20 + 26.85F, 10.75F - cy / 20, 0.05F);
            vc.addVertex(pose.last().pose(), p.x, p.y, p.z).setColor(-1).setUv(cx / Panel.W, 1 - cy / Panel.H).setLight(LightTexture.FULL_BRIGHT);
        }
    }

    /** Скорость цифрами — в окошке правого прибора. */
    private static void speed(CarEntity e, PoseStack pose, MultiBufferSource buf) {
        String s = String.valueOf(Hud.kmh(e.speed()));
        Vector3f p = Dash.at(e.kind(), 20.6F, 3.25F, 0.06F);
        float k = 0.078F * U;
        pose.pushPose();
        pose.translate(p.x, p.y, p.z);
        pose.scale(-k, -k, -k);
        Ui.font().drawInBatch(s, -Ui.font().width(s) / 2F + 0.5F, -3.5F, 0xFF0C2A1C, false, pose.last().pose(), buf, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    /** Сам игрок от первого лица — та же фигурка, что видят друзья, с одеждой, но без головы. base — место машины без её поворота. */
    private void self(CarEntity e, Matrix4f base, MultiBufferSource buf, int light, float pt) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || p.isInvisible() || p.isSpectator() || !(entityRenderDispatcher.getRenderer(p) instanceof PlayerRenderer r)) return;
        PoseStack pose = new PoseStack();
        pose.last().pose().set(base);
        base.normal(pose.last().normal());
        pose.translate(Mth.lerp(pt, p.xOld, p.getX()) - Mth.lerp(pt, e.xOld, e.getX()), Mth.lerp(pt, p.yOld, p.getY()) - Mth.lerp(pt, e.yOld, e.getY()), Mth.lerp(pt, p.zOld, p.getZ()) - Mth.lerp(pt, e.zOld, e.getZ()));
        Hands.self = true;
        Hands.low = e.kind().bike == null ? Cam.near() : 0;
        try {
            r.render(p, Mth.rotLerp(pt, p.yRotO, p.getYRot()), pt, pose, buf, light);
        } finally {
            Hands.self = false;
        }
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
