package com.neonandwood.client;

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

    /** sign — висящая вывеска, которую правим, или null. */
    public static void openStudio(InteractionHand hand, net.minecraft.core.BlockPos sign) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.level == null || mc.player == null) return;
        if (sign != null && mc.level.getBlockEntity(sign) instanceof com.neonandwood.sign.SignPanelBlockEntity be) mc.setScreen(new com.neonandwood.client.studio.StudioScreen(hand, sign, be.design()));
        else mc.setScreen(new com.neonandwood.client.studio.StudioScreen(hand, null, com.neonandwood.sign.SignStudioItem.design(mc.player.getItemInHand(hand))));
    }

    private ClientHooks() {}
}
