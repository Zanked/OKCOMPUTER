package com.retrotech.chat;

import com.retrotech.RetroTech;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** При входе: запомнить имя игрока и прислать ему список бесед (с непрочитанными). */
@EventBusSubscriber(modid = RetroTech.MODID)
public final class ChatEvents {
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) Chats.get(p.server).sync(p);
    }

    private ChatEvents() {}
}
