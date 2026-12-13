package com.retrotech.delivery;

import com.retrotech.RetroTech;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Часы доставки (раз в 10 тиков) и синхронизация заказов при входе в игру. */
@EventBusSubscriber(modid = RetroTech.MODID)
public final class DeliveryEvents {
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 10 != 0) return;
        Deliveries.get(event.getServer()).tick(event.getServer());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) Deliveries.get(p.server).sync(p);
    }

    private DeliveryEvents() {}
}
