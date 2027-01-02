package com.citygarage.shots;

import com.citygarage.entity.CarEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Настоящий сервер: улица, машина и двое игроков рядом с ней. */
@Mod(value = "city_garage_shots", dist = Dist.DEDICATED_SERVER)
public class ShotsServer {
    private Street s;
    private int stage, wait;
    private CarEntity car;

    public ShotsServer(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            var lv = p.serverLevel();
            if (s == null) {
                lv.setDayTime(4000);
                s = new Street(lv, new BlockPos(8, lv.getMinBuildHeight() + 4, 8));
                s.build();
                car = s.car(-5, 0, 10, 0);
            }
            boolean m = p.getGameProfile().getName().equals("Murzik");
            p.teleportTo(lv, s.o.getX() + (m ? -2.4 : -2.6), s.o.getY(), s.o.getZ() + (m ? 9.8 : 12.0), m ? 90 : 137, m ? 20 : 12);
        });
        // оба прокатились и Барсик вышел — вместо машины мотоцикл
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (car == null) return;
            if (stage == 0 && car.getPassengers().size() == 2) stage = 1;
            if (stage == 1 && car.getPassengers().size() < 2 && ++wait > 100) {
                stage = 2;
                car.ejectPassengers();
                car.discard();
                car = s.car(com.citygarage.Kind.MOTORCYCLE, 3, 0, 10, 0);
                for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) {
                    boolean m = p.getGameProfile().getName().equals("Murzik");
                    p.stopRiding();
                    p.teleportTo(p.serverLevel(), s.o.getX() + 5.2, s.o.getY(), s.o.getZ() + (m ? 9.8 : 10.4), 90, 25);
                }
            }
            // потом колонка: Мурзик заправляется, Барсик смотрит со стороны
            if (stage == 2 && car.getPassengers().size() == 2) {
                stage = 3;
                wait = 0;
            }
            if (stage == 3 && car.getPassengers().size() < 2 && ++wait > 120) {
                stage = 4;
                car.ejectPassengers();
                car.discard();
                car = s.car(3, 0, 10, 0);
                car.litres(12);
                var st = com.citygarage.CityGarage.PUMPS.get(1).get().defaultBlockState().setValue(com.citygarage.block.PumpBlock.FACING, net.minecraft.core.Direction.WEST);
                car.level().setBlock(s.o.offset(6, 0, 9), st, 3);
                car.level().setBlock(s.o.offset(6, 1, 9), st.setValue(com.citygarage.block.PumpBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 3);
                for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) {
                    p.stopRiding();
                    boolean m = p.getGameProfile().getName().equals("Murzik");
                    p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    p.teleportTo(p.serverLevel(), s.o.getX() + (m ? 5.0 : 8.5), s.o.getY(), s.o.getZ() + (m ? 11.2 : 5.2), m ? 90 : 52, m ? 25 : 14);
                }
            }
        });
    }
}
