package com.citycoins.client;

import com.citycoins.bank.AtmNet;
import com.citycoins.bank.Bank;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Точки входа пакетов на клиенте (класс грузится только на клиенте). */
public final class ClientHooks {
    public static void open(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.screen instanceof AtmScreen) return;
        var st = mc.level.getBlockState(pos);
        // у банкомата, поставленного до обновления, блок-сущности могло не быть: создаём и пересобираем секцию
        if (mc.level.getChunkAt(pos).getBlockEntity(pos, net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.CHECK) == null
                && mc.level.getBlockEntity(pos) != null) mc.level.sendBlockUpdated(pos, st, st, 8);
        AtmCamera.open(mc.level, pos);
        mc.setScreen(new AtmScreen(pos));
    }

    public static void state(AtmNet.State s) {
        if (Minecraft.getInstance().screen instanceof AtmScreen a) a.onState(s);
    }

    public static void history(List<Bank.Entry> entries) {
        if (Minecraft.getInstance().screen instanceof AtmScreen a) a.onHistory(entries);
    }

    public static void vend(com.citycoins.bank.VendNet.State s) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof VendingScreen v && v.at(s.pos())) v.onState(s);
        else if (mc.level != null && mc.screen == null && s.result() == com.citycoins.bank.VendNet.R_NONE) {
            var st = mc.level.getBlockState(s.pos());
            if (!(st.getBlock() instanceof com.citycoins.block.VendingBlock)) return;
            VendCamera.open(mc.level, s.pos(), st.getValue(com.citycoins.block.VendingBlock.FACING));
            mc.setScreen(new VendingScreen(s));
        }
    }

    public static void vendDrop(com.citycoins.bank.VendNet.Drop d) {
        VendFx.drop(d.pos(), d.stack(), d.index(), d.count());
    }

    private ClientHooks() {}
}
