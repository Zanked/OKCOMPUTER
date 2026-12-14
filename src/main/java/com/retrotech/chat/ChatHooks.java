package com.retrotech.chat;

import com.retrotech.delivery.Order;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Связь доставки с «Чириком»: карточка посылки в беседе и её статус. */
public final class ChatHooks {
    public static long parcelPosted(Chats chats, ServerPlayer from, int conv, int order, List<ItemStack> items) {
        Chats.Conversation cv = chats.conv(conv);
        return cv != null ? chats.parcelPosted(from, cv, order, items) : 0;
    }

    public static void parcelStatus(MinecraftServer server, Order o, int status) {
        if (o.chatConv < 0 || o.chatMsg <= 0) return;
        Chats.get(server).parcelStatus(server, o.chatConv, o.chatMsg, status);
    }

    private ChatHooks() {}
}
