package com.cash.client;

import com.cash.Cash;
import net.minecraft.client.Camera;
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
        if (!AtmCamera.active()) return;
        float v = AtmCamera.value();
        Camera cam = event.getCamera();
        Vec3 p = cam.getPosition(), t = AtmCamera.target();
        cam.setPosition(new Vec3(Mth.lerp(v, p.x, t.x), Mth.lerp(v, p.y, t.y), Mth.lerp(v, p.z, t.z)));
        event.setYaw(Mth.rotLerp(v, event.getYaw(), AtmCamera.yaw()));
        event.setPitch(Mth.lerp(v, event.getPitch(), AtmCamera.pitch()));
        event.setRoll(Mth.lerp(v, event.getRoll(), 0F));
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (!AtmCamera.active()) return;
        event.setFOV(Mth.lerp(AtmCamera.value(), event.getFOV(), AtmCamera.fov()));
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (AtmCamera.active()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHud(RenderGuiEvent.Pre event) {
        if (AtmCamera.active()) event.setCanceled(true);
    }

    /** Если экран закрыли иначе, чем кнопкой (другой экран, выход в меню), камера всё равно возвращается. */
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (!AtmCamera.active() && !AtmCamera.closing()) return;
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof AtmScreen)) {
            if (AtmCamera.finished() || mc.level == null) AtmCamera.reset();
            else AtmCamera.close();
        } else if (AtmCamera.finished()) {
            AtmCamera.reset();
        }
    }
}
