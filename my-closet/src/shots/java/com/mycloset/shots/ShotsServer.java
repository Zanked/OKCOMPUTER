package com.mycloset.shots;

import com.mycloset.MyCloset;
import com.mycloset.wear.Cloth;
import com.mycloset.wear.Outfit;
import com.mycloset.wear.Wardrobe;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Настоящий сервер: магазин и двое игроков, один одет. */
@Mod(value = "my_closet_shots", dist = Dist.DEDICATED_SERVER)
public class ShotsServer {
    private Shop s;

    public ShotsServer(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            var lv = p.serverLevel();
            if (s == null) {
                lv.setDayTime(4000);
                s = new Shop(lv, new BlockPos(8, lv.getMinBuildHeight() + 4, 8));
                s.build();
            }
            boolean m = p.getGameProfile().getName().equals("Murzik");
            Outfit o = p.getData(MyCloset.OUTFIT);
            for (int i = 0; i < 3; i++) o.worn[i] = new Cloth(m ? 3 : 1, i).stack();
            p.teleportTo(lv, s.o.getX() + (m ? 1.5 : -0.5), s.o.getY(), s.o.getZ() + (m ? 1.5 : 3.2), m ? 45 : 220, m ? 10 : 8);
            Wardrobe.send(p);
        });
    }
}
