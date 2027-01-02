package com.citygarage.client;

import com.citygarage.CityGarage;
import com.citygarage.Kind;
import com.citygarage.entity.Spot;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Куда привезти машину: игрок смотрит на землю и видит там машину в полный рост. Зелёная площадка — место есть, красная — нет. */
@EventBusSubscriber(modid = CityGarage.ID, value = Dist.CLIENT)
public final class Placing {
    private static final int PLATE = 0xD81B1A22, KEY = 0xFFFFB648, GOOD = 0xFF5FD38A, BAD = 0xFFFF6B5A;
    private static Kind kind;
    private static int paint;
    private static float yaw, shown;
    private static Vec3 at, was;
    private static String why = "";
    private static Level level;
    private static Consumer<double[]> done;
    private static Runnable cancelled;

    public static boolean on() { return kind != null; }

    static void start(Kind k, int color, Consumer<double[]> ok, Runnable no) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        kind = k;
        paint = color;
        yaw = shown = Mth.wrapDegrees(Math.round((mc.player.getYRot() + 90) / 45F) * 45F);
        at = was = null;
        level = mc.level;
        done = ok;
        cancelled = no;
        aim(mc);
    }

    static void stop(boolean tell) {
        Runnable r = cancelled;
        kind = null;
        done = null;
        cancelled = null;
        at = null;
        level = null;
        if (tell && r != null) r.run();
    }

    private static void aim(Minecraft mc) {
        Vec3 eye = mc.player.getEyePosition(), to = eye.add(mc.player.getViewVector(1).scale(26));
        BlockHitResult h = mc.level.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, mc.player));
        was = at;
        if (h.getType() == HitResult.Type.MISS) {                            // смотрит вдаль: земля под концом взгляда
            Vec3 far = eye.add(new Vec3(to.x - eye.x, 0, to.z - eye.z).normalize().scale(14));
            double g = com.citygarage.entity.Ground.height(mc.level, far.x, far.z, mc.player.getY() + 2, mc.player.getY() - 4);
            at = g == g ? new Vec3(far.x, g, far.z) : null;
        } else at = h.getDirection() == Direction.UP ? h.getLocation() : Vec3.atBottomCenterOf(h.getBlockPos().relative(h.getDirection()));
        if (at == null) {
            why = "ground";
            return;
        }
        double g = Spot.stand(mc.level, kind, at.x, at.y, at.z, yaw);
        if (g == g) at = new Vec3(at.x, g, at.z);
        why = Spot.check(mc.level, kind, at.x, at.y, at.z, yaw);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (kind == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level != level || !mc.player.isAlive() || mc.player.isPassenger()) {
            stop(mc.player != null);
            return;
        }
        aim(mc);
    }

    /** Правая кнопка — сюда. Обычное действие в это время не срабатывает. */
    @SubscribeEvent
    public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        if (kind == null) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        if (!e.isUseItem() || e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        if (at == null || !why.isEmpty()) {
            ClientSetup.tap(0.6F);
            return;
        }
        Consumer<double[]> r = done;
        double[] spot = {at.x, at.y, at.z, yaw};
        stop(false);
        ClientSetup.tap(1.4F);
        if (r != null) r.accept(spot);
    }

    @SubscribeEvent
    public static void wheel(InputEvent.MouseScrollingEvent e) {
        if (kind == null || Minecraft.getInstance().screen != null) return;
        yaw = Mth.wrapDegrees(yaw + (e.getScrollDeltaY() > 0 ? 15 : -15));
        e.setCanceled(true);
    }

    /** Esc отменяет выбор, а не открывает меню. */
    @SubscribeEvent
    public static void esc(ScreenEvent.Opening e) {
        if (kind == null || !(e.getNewScreen() instanceof PauseScreen)) return;
        e.setCanceled(true);
        stop(true);
    }

    @SubscribeEvent
    public static void outline(RenderHighlightEvent.Block e) {
        if (kind != null) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void draw(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || kind == null || at == null) return;
        Minecraft mc = Minecraft.getInstance();
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = e.getCamera().getPosition(), p = was == null || was.distanceToSqr(at) > 16 ? at : was.lerp(at, pt);
        shown = Mth.rotLerp(0.3F, shown, yaw);
        boolean ok = why.isEmpty();
        PoseStack pose = e.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(p.x - eye.x, p.y - eye.y, p.z - eye.z);
        pose.mulPose(Axis.YP.rotationDegrees(-shown));
        int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.x, p.y + 1, p.z));
        CarRenderer.still(kind, paint, pose, buf, light, false);
        buf.endBatch();
        VertexConsumer vc = buf.getBuffer(RenderType.debugQuads());
        float w = (float) kind.body.wide() + 0.15F, n = (float) kind.body.length() + 0.15F, y = 0.035F;
        int c = ok ? 0x5FD38A : 0xFF5A4A;
        flat(pose, vc, -w, -n, w, n, y, 0x50000000 | c);
        float b = 0.07F;
        flat(pose, vc, -w - b, -n - b, w + b, -n, y, 0xE0000000 | c);
        flat(pose, vc, -w - b, n, w + b, n + b, y, 0xE0000000 | c);
        flat(pose, vc, -w - b, -n, -w, n, y, 0xE0000000 | c);
        flat(pose, vc, w, -n, w + b, n, y, 0xE0000000 | c);
        for (int i = 0; i < 2; i++) {                                         // стрелки: куда смотрит нос
            float z = n + 0.35F + i * 0.38F, s = 0.34F;
            tip(pose, vc, z, s, y, 0xE0000000 | c);
        }
        buf.endBatch(RenderType.debugQuads());
        pose.popPose();
    }

    private static void flat(PoseStack pose, VertexConsumer vc, float x0, float z0, float x1, float z1, float y, int c) {
        var m = pose.last().pose();
        vc.addVertex(m, x0, y, z0).setColor(c);
        vc.addVertex(m, x0, y, z1).setColor(c);
        vc.addVertex(m, x1, y, z1).setColor(c);
        vc.addVertex(m, x1, y, z0).setColor(c);
    }

    private static void tip(PoseStack pose, VertexConsumer vc, float z, float s, float y, int c) {
        var m = pose.last().pose();
        for (int i = -1; i <= 1; i += 2) {
            vc.addVertex(m, 0, y, z + s).setColor(c);
            vc.addVertex(m, 0, y, z + s - 0.14F).setColor(c);
            vc.addVertex(m, i * s, y, z - 0.14F).setColor(c);
            vc.addVertex(m, i * s, y, z).setColor(c);
        }
    }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (kind == null || mc.options.hideGui || mc.screen != null) return;
        GuiGraphics g = e.getGuiGraphics();
        boolean ok = at != null && why.isEmpty();
        String head = Ui.tr(ok ? "hud.city_garage.place.ok" : "hud.city_garage.place." + why);
        String[] k = {Ui.tr("hud.city_garage.place.rmb"), Ui.tr("hud.city_garage.place.put"), Ui.tr("hud.city_garage.place.wheel"), Ui.tr("hud.city_garage.place.turn"), "ESC", Ui.tr("hud.city_garage.place.no")};
        int row = -6;
        for (int i = 0; i < 6; i += 2) row += Ui.font().width(k[i]) + Ui.font().width(k[i + 1]) + 21;
        int w = Math.max(row, Ui.font().width(head) + 14) + 14, h = 33, x = (g.guiWidth() - w) / 2, y = g.guiHeight() - 66 - h;
        float s = Math.min(1, (g.guiWidth() - 8F) / w);
        g.pose().pushPose();
        g.pose().translate(g.guiWidth() / 2F, y, 0);
        g.pose().scale(s, s, 1);
        g.pose().translate(-w / 2F, 0, 0);
        g.fill(0, 0, w, h, PLATE);
        g.fill(0, 0, w, 2, ok ? GOOD : BAD);
        int tw = Ui.font().width(head) + 10, tx = (w - tw) / 2;
        g.fill(tx, 9, tx + 5, 14, ok ? GOOD : BAD);
        g.drawString(Ui.font(), head, tx + 10, 8, 0xFFFFFFFF, false);
        int cx = (w - row) / 2;
        for (int i = 0; i < 6; i += 2) {
            int kw = Ui.font().width(k[i]) + 6;
            boolean dim = i == 0 && !ok;
            g.fill(cx, 19, cx + kw, 30, dim ? 0xFF6A6672 : KEY);
            g.drawString(Ui.font(), k[i], cx + 3, 21, 0xFF2A1A08, false);
            cx += kw + 5;
            g.drawString(Ui.font(), k[i + 1], cx, 21, dim ? 0xFF8A8694 : 0xFFE8E4EE, false);
            cx += Ui.font().width(k[i + 1]) + 10;
        }
        g.pose().popPose();
    }

    private Placing() {}
}
