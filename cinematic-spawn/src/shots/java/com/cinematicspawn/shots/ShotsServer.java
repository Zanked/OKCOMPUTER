package com.cinematicspawn.shots;

import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Настоящий сервер и двое: Барсик появляется, телепортируется и умирает, Мурзик смотрит. */
@Mod(value = "cinematic_spawn_shots", dist = Dist.DEDICATED_SERVER)
public class ShotsServer {
    private int t = -1;

    public ShotsServer(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            var l = e.getServer().getPlayerList();
            ServerPlayer m = l.getPlayerByName("Murzik"), b = l.getPlayerByName("Barsik");
            if (m == null || b == null) return;
            t++;
            ServerLevel lv = e.getServer().overworld();
            BlockPos o = new BlockPos(8, lv.getMinBuildHeight() + 4, 8);
            if (t == 100) {
                lv.setDayTime(5000);
                Street.street(lv, o);
                lv.setDefaultSpawnPos(o.offset(2, 0, 5), 0);
                m.teleportTo(lv, o.getX() + 0.5, o.getY(), o.getZ() - 5.5, 0, 6);
                b.teleportTo(lv, o.getX() + 0.5, o.getY(), o.getZ() + 4.6, 180, 0);
            }
            if (t == 500) b.teleportTo(lv, o.getX() + 14.5, o.getY(), o.getZ() + 4.6, 180, 0);
            if (t == 800) b.teleportTo(lv, o.getX() + 0.5, o.getY(), o.getZ() + 4.6, 180, 0);
            if (t == 1100) b.kill();
        });
    }
}
