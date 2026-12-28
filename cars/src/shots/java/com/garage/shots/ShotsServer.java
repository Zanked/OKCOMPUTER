package com.garage.shots;

import com.garage.entity.CarEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Настоящий сервер: улица, машина и двое игроков рядом с ней. */
@Mod(value = "garage_shots", dist = Dist.DEDICATED_SERVER)
public class ShotsServer {
    private Street s;
    private int n;

    public ShotsServer(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            var lv = p.serverLevel();
            if (s == null) {
                lv.setDayTime(4000);
                s = new Street(lv, new BlockPos(8, lv.getMinBuildHeight() + 4, 8));
                s.build();
                s.car(-5, 0, 10, 0);
            }
            boolean m = p.getGameProfile().getName().equals("Murzik");
            p.teleportTo(lv, s.o.getX() + (m ? -2.4 : -2.6), s.o.getY(), s.o.getZ() + (m ? 9.8 : 12.0), m ? 90 : 137, m ? 20 : 12);
        });
    }
}
