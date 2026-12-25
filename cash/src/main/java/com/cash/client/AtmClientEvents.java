package com.cash.client;

import com.cash.Cash;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

@EventBusSubscriber(modid = Cash.MODID, value = Dist.CLIENT)
public final class AtmClientEvents {
    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        boolean vend = VendCamera.active();
        if (!vend && !AtmCamera.active()) return;
        float v = vend ? VendCamera.value() : AtmCamera.value();
        if (vend) {                                                    // к автомату камера подъезжает сама, игрок стоит на месте
            Vec3 at = event.getCamera().getPosition().lerp(VendCamera.eye(), v);
            event.getCamera().setPosition(at.x, at.y, at.z);
        }
        Vec3 p = event.getCamera().getPosition(), t = vend ? VendCamera.target() : AtmCamera.target();
        double dx = t.x - p.x, dy = t.y - p.y, dz = t.z - p.z;
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90F;
        float pitch = (float) (-Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
        event.setYaw(Mth.rotLerp(v, event.getYaw(), yaw));
        event.setPitch(Mth.lerp(v, event.getPitch(), pitch));
        event.setRoll(Mth.lerp(v, event.getRoll(), 0F));
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) return;
        if (VendCamera.active()) event.setFOV(Mth.lerp(VendCamera.value(), event.getFOV(), VendCamera.fov()));
        if (!AtmCamera.active()) return;
        Vec3 p = event.getCamera().getPosition();
        double target = AtmCamera.fovFor(p.distanceTo(AtmCamera.target()));
        double fov = event.getFOV();
        event.setFOV(Mth.lerp(AtmCamera.value(), fov, Math.min(fov, target)));
    }

    /** Матрицы кадра — чтобы переводить мышь в пиксели экрана банкомата. */
    @SubscribeEvent
    public static void onLevelStage(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        if (event.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_SKY) return;
        AtmView.capture(event.getProjectionMatrix(), event.getModelViewMatrix(), event.getCamera().getPosition());
    }

    /** Кадр интерфейса рисуется в начале кадра игры — до мира, поэтому стекло показывает его без отставания. */
    @SubscribeEvent
    public static void onFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof AtmScreen s && mc.level != null) s.renderLayer();
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (AtmCamera.active() || VendCamera.active()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHud(RenderGuiEvent.Pre event) {
        if (AtmCamera.active() || VendCamera.active()) event.setCanceled(true);
    }

    /** Рамка выделения блока не мешает смотреть на экран. */
    @SubscribeEvent
    public static void onOutline(net.neoforged.neoforge.client.event.RenderHighlightEvent.Block event) {
        if (AtmCamera.active() || VendCamera.active()) event.setCanceled(true);
    }

    /** Если экран закрыли иначе, чем кнопкой (другой экран, выход в меню), камера всё равно возвращается. */
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (VendCamera.active() || VendCamera.closing()) {
            if (VendCamera.finished() || VendCamera.closing() && mc.level == null) VendCamera.reset();
            else if (!(mc.screen instanceof VendingScreen)) VendCamera.close();
        }
        if (!AtmCamera.active() && !AtmCamera.closing()) return;
        if (!(mc.screen instanceof AtmScreen)) {
            if (AtmCamera.finished() || mc.level == null) AtmCamera.reset();
            else AtmCamera.close();
        } else if (AtmCamera.finished()) {
            AtmCamera.reset();
        }
    }
}
