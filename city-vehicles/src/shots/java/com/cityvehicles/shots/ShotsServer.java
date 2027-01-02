package com.cityvehicles.shots;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.item.TicketData;
import com.cityvehicles.ride.Rides;
import com.cityvehicles.world.Paths;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Настоящий сервер: строит улицу, раздаёт билеты двум игрокам и вызывает автобус, когда оба на месте. */
@Mod(value = "city_vehicles_shots", dist = Dist.DEDICATED_SERVER)
public class ShotsServer {
    private Scene s;
    private BlockPos ma, mb;

    /** Прямой путь с двумя станциями. */
    private void metro(net.minecraft.server.level.ServerLevel lv) {
        ma = s.o.offset(0, 1, -31);
        mb = s.o.offset(110, 1, -31);
        for (BlockPos q : new BlockPos[]{ma, mb}) {
            for (int x = -16; x <= 14; x++) for (int z = -1; z < 4; z++) lv.setBlock(q.offset(x, -1, z), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState(), 2);
            s.put(q, CityVehicles.METRO_SIGN.get(), net.minecraft.core.Direction.NORTH);
            s.id(q);
        }
        Vec3 a = Vec3.atBottomCenterOf(s.o.offset(-30, 0, -34)), b = Vec3.atBottomCenterOf(s.o.offset(130, 0, -34));
        var plan = com.cityvehicles.rail.RailPlan.make(a, 6, 6, b, 6, 6).get(0).check(lv);
        if (plan.error != null) LogUtils.getLogger().error("SHOTS FAILED rails: {} {}", plan.error, plan.blocked);
        com.cityvehicles.rail.Rails.place(lv, plan);
        com.cityvehicles.rail.Rails.lines(lv.getServer());
    }

    private int wait = -1, n, calm, trip;

    public ShotsServer(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            var lv = p.serverLevel();
            if (s == null) {
                lv.setDayTime(5000);
                s = new Scene(lv, new BlockPos(8, lv.getMinBuildHeight() + 4, 8), 260);
                s.build();
                s.name(s.a, "Дом", 0);
                s.name(s.b, "Аркады", 2);
                s.name(s.c, "Кафе", 4);
                s.net().addRoute(s.id(s.a), s.id(s.b), Paths.build(s.walkAB(1), Vec3.atBottomCenterOf(s.a), Vec3.atBottomCenterOf(s.b)));
                s.net().addRoute(s.id(s.b), s.id(s.c), Paths.build(s.walkBC(1), Vec3.atBottomCenterOf(s.b), Vec3.atBottomCenterOf(s.c)));
            }
            if (n >= 2) return;                                              // вернулся после выхода из игры
            ItemStack t = new ItemStack(CityVehicles.TICKET.get());
            t.set(CityVehicles.TICKET_DATA.get(), new TicketData(s.id(s.a), s.id(s.c), "Дом", "Кафе", 1, 0, 0, 0));
            p.getInventory().add(t);
            p.teleportTo(s.a.getX() + 1.5 + n++, s.a.getY(), s.a.getZ() + 1.5);
            if (lv.getServer().getPlayerList().getPlayerCount() >= 2) wait = 200;
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (wait >= 0 && wait-- == 0) {
                ServerPlayer p = e.getServer().getPlayerList().getPlayers().get(0);
                Rides.call(p, s.id(s.a), s.id(s.c));
                LogUtils.getLogger().info("SHOTS server called the bus");
                trip = 1;
            }
            if (trip == 1) {
                calm = Rides.debug().isEmpty() ? calm + 1 : 0;
                if (calm > 160) {                                            // все вышли — обратный рейс
                    trip = 2;
                    for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) {
                        ItemStack t = new ItemStack(CityVehicles.TICKET.get());
                        t.set(CityVehicles.TICKET_DATA.get(), new TicketData(s.id(s.c), s.id(s.a), "Кафе", "Дом", 2, 0, 0, 0));
                        p.getInventory().add(t);
                        Rides.call(p, s.id(s.c), s.id(s.a));
                    }
                }
            }
            if (trip == 2) {                                                 // после автобуса — такси
                calm = Rides.debug().isEmpty() && e.getServer().getPlayerList().getPlayerCount() == 2 ? calm + 1 : 0;
                if (calm > 200) {
                    trip = 3;
                    com.cityvehicles.world.TaxiData.get(e.getServer()).toggle(net.minecraft.world.level.block.Blocks.GRAY_CONCRETE);
                    for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) {
                        boolean m = p.getGameProfile().getName().equals("Murzik");
                        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                        p.getInventory().clearContent();
                        p.getInventory().add(new ItemStack(net.minecraft.world.item.Items.EMERALD, 10));
                        BlockPos b = m ? s.a : s.c;
                        p.teleportTo(p.serverLevel(), b.getX() + 0.5, b.getY(), b.getZ() + (m ? 1.5 : 2.5), 180, 10);
                    }
                    LogUtils.getLogger().info("SHOTS server taxi stage");
                }
            }
            if (trip == 3 && e.getServer().getPlayerList().getPlayerCount() == 2 && e.getServer().getPlayerList().getPlayers().stream().allMatch(p -> p.getInventory().selected == 8)) {   // оба доехали — метро
                trip = 4;
                metro(e.getServer().getPlayerList().getPlayers().get(0).serverLevel());
                for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) {
                    p.getInventory().clearContent();
                    p.teleportTo(p.serverLevel(), ma.getX() + 2.5 + 1.2 * (p.getGameProfile().getName().equals("Murzik") ? 0 : 1), ma.getY(), ma.getZ() - 0.4, 180, 5);
                }
                calm = 0;
            }
            if (trip == 4 && ++calm == 100) {
                trip = 5;
                for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) {
                    ItemStack t = new ItemStack(CityVehicles.TICKET.get());
                    t.set(CityVehicles.TICKET_DATA.get(), new TicketData(s.id(ma), s.id(mb), "Парк", "Маяк", 1, 0, 0, 0));
                    p.getInventory().add(t);
                    Rides.call(p, s.id(ma), s.id(mb));
                }
                LogUtils.getLogger().info("SHOTS server metro called: {}", Rides.debug());
            }
            if (s != null && e.getServer().getTickCount() % 40 == 0) {
                String d = Rides.debug() + com.cityvehicles.ride.Taxis.debug();
                if (!d.isEmpty()) LogUtils.getLogger().info("SHOTS server {}", d);
            }
        });
    }
}
