package com.cityvehicles.world;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.block.KioskBlock;
import com.cityvehicles.item.TicketData;
import com.cityvehicles.item.TicketItem;
import com.cityvehicles.money.Money;
import com.cityvehicles.net.Net;
import com.cityvehicles.ride.Rides;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Билетный автомат на сервере: ближайшая остановка, куда можно доехать, цены, продажа и возврат. */
public final class Kiosks {
    /** Дальше этого от знака автомат не работает: иначе непонятно, откуда поедет автобус. */
    public static final double NEAR = 32;
    public static final int MAX_QTY = 8;

    /** Остановка в списке. path — номера остановок пути для схемы. */
    public record Dest(int id, String name, int number, int color, int blocks, int seconds, long price, List<Integer> path) {}

    private static boolean ok(ServerPlayer p, BlockPos pos) {
        return p.level().isLoaded(pos) && p.level().getBlockState(pos).getBlock() instanceof KioskBlock && p.distanceToSqr(Vec3.atCenterOf(pos)) < 81;
    }

    public static boolean metro(ServerPlayer p, BlockPos pos) { return p.level().getBlockState(pos).getBlock() instanceof com.cityvehicles.block.MetroKioskBlock; }

    public static Network.Stop nearest(ServerPlayer p, BlockPos pos) {
        boolean metro = metro(p, pos);
        Network.Stop best = null;
        double d = NEAR * NEAR;
        for (Network.Stop s : Network.get(p.server).stops()) {
            if (s.dim != p.level().dimension() || s.metro != metro) continue;
            double q = s.pos.distSqr(pos);
            if (q <= d) {
                d = q;
                best = s;
            }
        }
        return best;
    }

    public static List<Dest> dests(Network net, Network.Stop from) {
        List<Dest> o = new ArrayList<>();
        if (from == null) return o;
        for (Map.Entry<Integer, List<Network.Leg>> e : net.reach(from.id).entrySet()) {
            Network.Stop s = net.stop(e.getKey());
            double len = 0;
            List<Integer> path = new ArrayList<>();
            path.add(from.id);
            for (Network.Leg l : e.getValue()) {
                len += l.route().length;
                path.add(l.to());
            }
            Network.Route first = e.getValue().get(0).route();
            o.add(new Dest(s.id, s.name, first.number, first.color, (int) Math.round(len), Rides.seconds(len), from.metro ? Money.metro(len) : Money.price(len), path));
            if (o.size() >= 60) break;
        }
        return o;
    }

    public static void open(ServerPlayer p, BlockPos pos) { if (ok(p, pos)) send(p, pos, Net.K_OPEN, 0); }

    private static void send(ServerPlayer p, BlockPos pos, int result, long arg) {
        Network net = Network.get(p.server);
        if (metro(p, pos)) com.cityvehicles.rail.Rails.lines(p.server);
        Network.Stop from = nearest(p, pos);
        Net.kiosk(p, pos, net, from, dests(net, from), result, arg);
    }

    public static void buy(ServerPlayer p, BlockPos pos, int dest, int qty, int pay) {
        if (!ok(p, pos)) return;
        Network net = Network.get(p.server);
        Network.Stop from = nearest(p, pos);
        Dest d = null;
        for (Dest q : dests(net, from)) if (q.id == dest) d = q;
        if (d == null) {
            send(p, pos, Net.K_GONE, 0);
            return;
        }
        int n = Math.clamp(qty, 1, MAX_QTY);
        int kind = p.getAbilities().instabuild ? Money.FREE : pay == Money.CARD || pay == Money.CASH ? pay : Money.EMERALD;
        ServerLevel lv = p.serverLevel();
        if (!Money.pay(p, kind, d.price * n, Component.translatable("item.city_vehicles.ticket.to", d.name).getString())) {
            lv.playSound(null, pos, CityVehicles.TAP.get(), SoundSource.BLOCKS, 0.8F, 0.6F);
            send(p, pos, Net.K_POOR, 0);
            return;
        }
        ItemStack t = new ItemStack(CityVehicles.TICKET.get(), n);
        t.set(CityVehicles.TICKET_DATA.get(), new TicketData(from.id, d.id, from.name, d.name, d.number, d.color, kind == Money.FREE ? 0 : d.price, kind));
        lv.blockEvent(pos, lv.getBlockState(pos).getBlock(), 1, d.color);
        lv.playSound(null, pos, CityVehicles.PRINT.get(), SoundSource.BLOCKS, 0.8F, 1F);
        if (!p.getInventory().add(t)) drop(lv, pos, t);
        Rides.call(p, from.id, d.id);
        send(p, pos, Net.K_BOUGHT, n);
    }

    private static void drop(ServerLevel lv, BlockPos pos, ItemStack s) {
        BlockState st = lv.getBlockState(pos);
        Direction f = st.hasProperty(KioskBlock.FACING) ? st.getValue(KioskBlock.FACING) : Direction.NORTH;
        ItemEntity e = new ItemEntity(lv, pos.getX() + 0.5 + f.getStepX() * 0.6, pos.getY() + 0.5, pos.getZ() + 0.5 + f.getStepZ() * 0.6, s);
        e.setDeltaMovement(f.getStepX() * 0.08, 0.05, f.getStepZ() * 0.08);
        lv.addFreshEntity(e);
    }

    /** Shift + ПКМ билетом: автомат забирает его и отдаёт деньги. */
    public static void refund(ServerPlayer p, BlockPos pos, ItemStack stack) {
        TicketData d = TicketItem.data(stack);
        if (d == null || !ok(p, pos)) return;
        Money.back(p, d.pay(), d.paid(), Component.translatable("msg.city_vehicles.refund.log", d.toName()).getString());
        stack.shrink(1);
        p.serverLevel().playSound(null, pos, CityVehicles.PRINT.get(), SoundSource.BLOCKS, 0.7F, 1.25F);
        p.displayClientMessage(Component.translatable("msg.city_vehicles.refund"), true);
    }

    private Kiosks() {}
}
