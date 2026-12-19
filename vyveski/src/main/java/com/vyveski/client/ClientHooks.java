package com.vyveski.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;

/** Клиентские вызовы из общего кода (класс грузится только на клиенте). */
public final class ClientHooks {
    public static void openKit(InteractionHand hand) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null) mc.setScreen(new SignKitScreen(hand));
    }

    public static void openBox(InteractionHand hand) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null) mc.setScreen(new ArtistBoxScreen(hand));
    }

    private ClientHooks() {}
}
