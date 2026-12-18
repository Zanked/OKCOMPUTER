package com.retrotech.client;

import com.retrotech.RetroTech;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.config.OsConfig;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

@EventBusSubscriber(modid = RetroTech.MODID, value = Dist.CLIENT)
public final class ClientEvents {
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        MusicPlayer.tick();
        com.retrotech.client.os.apps.Events.tick();
        com.retrotech.client.phone.ClientCalls.tick();
    }

    private static boolean camera() {
        return OsConfig.CAMERA.get() && CameraAnim.active();
    }

    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!camera()) return;
        float v = CameraAnim.value();
        Camera cam = event.getCamera();
        Vec3 p = cam.getPosition();
        double[] t = CameraAnim.target();
        double dx = t[0] - p.x, dy = t[1] - p.y, dz = t[2] - p.z;
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90F;
        float pitch = (float) (-Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
        event.setYaw(Mth.rotLerp(v, event.getYaw(), yaw));
        event.setPitch(Mth.lerp(v, event.getPitch(), pitch));
        event.setRoll(Mth.lerp(v, event.getRoll(), 0F));
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (!camera() || !event.usedConfiguredFov()) return;
        Vec3 p = event.getCamera().getPosition();
        double[] t = CameraAnim.target();
        double target = CameraAnim.fovFor(Math.sqrt(p.distanceToSqr(t[0], t[1], t[2])));
        double fov = event.getFOV();
        event.setFOV(Mth.lerp(CameraAnim.value(), fov, Math.min(fov, target)));
    }

    /** Матрицы кадра — чтобы переводить мышь в пиксели экрана монитора. */
    @SubscribeEvent
    public static void onLevelStage(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        if (event.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_SKY) return;
        com.retrotech.client.os.MonitorView.capture(event.getProjectionMatrix(), event.getModelViewMatrix(), event.getCamera().getPosition());
    }

    /** Кадр ОС рисуется в начале кадра игры — до мира, поэтому монитор показывает его без отставания. */
    @SubscribeEvent
    public static void onFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.screen instanceof com.retrotech.client.os.OsScreen os && mc.level != null) {
            os.renderMonitor(event.getPartialTick().getGameTimeDeltaPartialTick(false));
        }
        if (mc.screen instanceof com.retrotech.client.phone.PhoneScreen phone && mc.level != null) phone.renderFrame();
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (camera()) {
            event.setCanceled(true);
            return;
        }
        // открытый телефон: рисуем его сами — он поднимается к лицу и раскрывается
        if (com.retrotech.client.phone.Phone.active() && event.getHand() == com.retrotech.client.phone.Phone.hand()
                && event.getItemStack().getItem() instanceof com.retrotech.item.PhoneItem) {
            event.setCanceled(true);
            var mc = net.minecraft.client.Minecraft.getInstance();
            boolean right = (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) == (mc.player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
            com.retrotech.client.phone.PhoneRenderer.renderRaised(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), right ? 1 : -1);
        }
    }

    /** Пока телефон у лица — без прицела. */
    @SubscribeEvent
    public static void onHudLayer(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        if (com.retrotech.client.phone.Phone.active() && event.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHud(RenderGuiEvent.Pre event) {
        if (camera()) event.setCanceled(true);
    }

    /** Маршрут из «Чирика» поверх игры. */
    @SubscribeEvent
    public static void onHudPost(RenderGuiEvent.Post event) {
        com.retrotech.client.chat.Waypoint.render(event.getGuiGraphics());
        com.retrotech.client.phone.ClientCalls.hud(event.getGuiGraphics());
    }

    @SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        com.retrotech.client.chat.ClientChat.reset();
        com.retrotech.client.apps.ClientApps.reset();
        com.retrotech.client.phone.ClientCalls.reset();
        com.retrotech.client.chat.Waypoint.clear();
    }

    private ClientEvents() {}
}
