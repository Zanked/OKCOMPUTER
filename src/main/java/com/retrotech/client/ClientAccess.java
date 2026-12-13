package com.retrotech.client;

import com.retrotech.client.os.OsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Точка входа из общего кода в клиентский (вызывается только на клиенте). */
public final class ClientAccess {
    public static void openComputer(BlockPos pos, boolean boot) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof OsScreen) return;
        mc.setScreen(new OsScreen(pos, boot));
    }

    public static void checkoutResult(int code) {
        if (Minecraft.getInstance().screen instanceof OsScreen s) s.checkoutResult(code);
    }

    public static void orders(java.util.List<com.retrotech.net.ModNetwork.OrderView> orders) {
        ClientOrders.update(orders);
    }

    private ClientAccess() {}
}
