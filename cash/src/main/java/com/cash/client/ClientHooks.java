package com.cash.client;

import com.cash.bank.AtmNet;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Вход из пакетов в клиентский код (вызывается только на клиенте). */
public final class ClientHooks {
    public static void open(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof AtmScreen) && mc.level != null) {
            AtmCamera.open(mc.level, pos);
            mc.setScreen(new AtmScreen(pos));
        }
    }

    public static void state(AtmNet.State s) {
        if (Minecraft.getInstance().screen instanceof AtmScreen a) a.onState(s);
    }

    private ClientHooks() {}
}
