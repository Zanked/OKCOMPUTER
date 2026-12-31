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
        Profile.tick();
        Account.tick();
        com.retrotech.client.os.WarmUp.tick();
        MusicPlayer.tick();
        com.retrotech.client.music.Songbook.tick();
        com.retrotech.client.music.Loud.tick();
        com.retrotech.client.places.ClientPlaces.tick();
        com.retrotech.client.phone.TaxiLink.tick();
        com.retrotech.client.cars.CarLink.tick();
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
        if (event.usedConfiguredFov() && com.retrotech.client.camera.PhotoCam.t() > 0) {
            event.setFOV(event.getFOV() * com.retrotech.client.camera.PhotoCam.fovScale());
            return;
        }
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
        // фотоаппарат: кадр мира готов, руки и интерфейса ещё нет — снимок чистый
        if (event.getStage() == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_LEVEL) com.retrotech.client.camera.PhotoCam.capture();
        if (event.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_SKY) return;
        com.retrotech.client.os.MonitorView.capture(event.getProjectionMatrix(), event.getModelViewMatrix(), event.getCamera().getPosition());
    }

    /** Кадр ОС рисуется в начале кадра игры — до мира, поэтому монитор показывает его без отставания. */
    @SubscribeEvent
    public static void onFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        com.retrotech.client.camera.PhotoCam.frame();
        com.retrotech.client.os.WarmUp.frame();
        if (mc.screen instanceof com.retrotech.client.os.OsScreen os && mc.level != null) {
            os.renderMonitor(event.getPartialTick().getGameTimeDeltaPartialTick(false));
        }
        if (mc.screen instanceof com.retrotech.client.phone.PhoneScreen phone && mc.level != null) phone.renderFrame();
    }

    /** За компьютером рамка выделения блока ни к чему: её чёрные линии видны по бокам монитора. */
    @SubscribeEvent
    public static void onOutline(net.neoforged.neoforge.client.event.RenderHighlightEvent.Block event) {
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof com.retrotech.client.os.OsScreen) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (camera()) {
            event.setCanceled(true);
            return;
        }
        // фотоаппарат и телефон рисуем сами — вместе с рукой, которая их держит
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null) return;
        boolean right = (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) == (mc.player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
        float side = right ? 1 : -1;
        float ct = com.retrotech.client.camera.PhotoCam.t();
        boolean aimHand = event.getHand() == com.retrotech.client.camera.PhotoCam.hand();
        if (ct > 0.3F && !aimHand) {                                       // у глаза — вторая рука занята фотоаппаратом
            event.setCanceled(true);
            return;
        }
        var stack = event.getItemStack();
        if (stack.getItem() instanceof com.retrotech.item.CameraItem cam) {
            event.setCanceled(true);
            float t = aimHand ? ct : 0;
            int alpha = Math.round(255 * Math.max(0, Math.min(1, (1 - t) / 0.22F)));
            var pose = event.getPoseStack();
            pose.pushPose();
            com.retrotech.client.camera.Hands.swing(pose, side, t > 0 ? 0 : event.getSwingProgress());
            com.retrotech.client.camera.CameraRenderer.renderAimed(pose, event.getMultiBufferSource(), event.getPackedLight(), side, t, cam.color, alpha,
                    event.getEquipProgress());
            pose.popPose();
            return;
        }
        if (stack.getItem() instanceof com.retrotech.item.PhoneItem phone) {
            event.setCanceled(true);
            if (com.retrotech.client.phone.Phone.active() && event.getHand() == com.retrotech.client.phone.Phone.hand()) {
                com.retrotech.client.phone.PhoneRenderer.renderRaised(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), side);
            } else {
                var pose = event.getPoseStack();
                pose.pushPose();
                com.retrotech.client.camera.Hands.swing(pose, side, event.getSwingProgress());
                com.retrotech.client.phone.PhoneRenderer.renderIdle(pose, event.getMultiBufferSource(), event.getPackedLight(), side, phone.color, event.getEquipProgress());
                pose.popPose();
            }
        }
    }

    /** Пока телефон у лица — без прицела. */
    @SubscribeEvent
    public static void onHudLayer(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        if (com.retrotech.client.camera.PhotoCam.hudHidden()) {                  // видоискатель — на весь экран
            event.setCanceled(true);
            return;
        }
        if (com.retrotech.client.phone.PhoneHint.open() && event.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.OVERLAY_MESSAGE)) event.setCanceled(true);
        if (com.retrotech.client.phone.Phone.active() && event.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHud(RenderGuiEvent.Pre event) {
        if (camera()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onOverlay(net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System event) {
        if (event.isOverlay()) com.retrotech.client.phone.PhoneHint.hear(event.getMessage());
    }

    /** Маршрут из «Чирика» поверх игры. */
    @SubscribeEvent
    public static void onHudPost(RenderGuiEvent.Post event) {
        com.retrotech.client.chat.Waypoint.render(event.getGuiGraphics());
        com.retrotech.client.phone.ClientCalls.hud(event.getGuiGraphics());
        com.retrotech.client.phone.PhoneHint.draw(event.getGuiGraphics());
        com.retrotech.client.camera.PhotoCam.hud(event.getGuiGraphics());
    }

    /** Фотоаппарат: ЛКМ у глаза — снимок (и не ломать блоки), колесо — зум, мышь медленнее при зуме. */
    @SubscribeEvent
    public static void onMouse(net.neoforged.neoforge.client.event.InputEvent.MouseButton.Pre event) {
        if (event.getAction() != 1 || net.minecraft.client.Minecraft.getInstance().screen != null) return;
        if (event.getButton() == 0 && com.retrotech.client.camera.PhotoCam.click()) event.setCanceled(true);
        if (event.getButton() == 2 && com.retrotech.client.camera.PhotoCam.middle()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onScroll(net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent event) {
        if (net.minecraft.client.Minecraft.getInstance().screen == null && com.retrotech.client.camera.PhotoCam.scroll(event.getScrollDeltaY())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTurn(net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent event) {
        if (com.retrotech.client.camera.PhotoCam.t() > 0) event.setMouseSensitivity(com.retrotech.client.camera.PhotoCam.sensitivity(event.getMouseSensitivity()));
    }

    /** Кто сейчас рисуется — чтобы фотоаппарат в его руках развернуть объективом вперёд, когда он целится. */
    @SubscribeEvent
    public static void onLivingPre(net.neoforged.neoforge.client.event.RenderLivingEvent.Pre<?, ?> event) {
        com.retrotech.client.camera.PhotoCam.renderingEntity(event.getEntity());
    }

    @SubscribeEvent
    public static void onLivingPost(net.neoforged.neoforge.client.event.RenderLivingEvent.Post<?, ?> event) {
        com.retrotech.client.camera.PhotoCam.renderingEntity(null);
    }

    @SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        com.retrotech.client.music.Loud.reset();
        com.retrotech.client.places.ClientPlaces.reset();
        Account.leave();
        com.retrotech.client.chat.ClientChat.reset();
        com.retrotech.client.apps.ClientApps.reset();
        com.retrotech.client.phone.ClientCalls.reset();
        com.retrotech.client.os.Notifs.PC.clear();                    // в другом мире — другие компьютер и телефон
        com.retrotech.client.os.Notifs.PHONE.clear();
        com.retrotech.client.chat.Waypoint.clear();
        com.retrotech.client.jigsaw.JigNet.reset();
    }

    private ClientEvents() {}
}
