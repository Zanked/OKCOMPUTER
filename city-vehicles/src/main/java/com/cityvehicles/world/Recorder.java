package com.cityvehicles.world;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.block.StopSignBlockEntity;
import com.cityvehicles.net.Net;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Запись дороги: пока игрок идёт с маршрутным листом, сервер ставит точки под его ногами. */
public final class Recorder {
    private static final int MAX = 12000;

    private static final class Session {
        final int from;
        final ResourceKey<Level> dim;
        final List<Vec3> pts = new ArrayList<>();
        double length;

        Session(int from, ResourceKey<Level> dim) {
            this.from = from;
            this.dim = dim;
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    /** Какую версию дорог игрок уже видел (−1 — лист не в руке). */
    private static final Map<UUID, Integer> SEEN = new HashMap<>();

    public static boolean recording(ServerPlayer p) { return SESSIONS.containsKey(p.getUUID()); }

    private static void say(ServerPlayer p, String key, Object... args) { p.displayClientMessage(Component.translatable(key, args), true); }

    /** Клик листом по знаку: первый — начать, второй (по другому знаку) — закончить. */
    public static void click(ServerPlayer p, StopSignBlockEntity be) {
        Network net = Network.get(p.server);
        Session s = SESSIONS.get(p.getUUID());
        Network.Stop here = net.stop(be.stopId());
        if (here == null) return;
        if (s == null || s.dim != p.level().dimension() || net.stop(s.from) == null) {
            s = new Session(here.id, p.level().dimension());
            SESSIONS.put(p.getUUID(), s);
            add(p, s);
            Net.record(p, Net.REC_START, here.name, here.color);
            tone(p, 1.0F);
            return;
        }
        if (s.from == here.id) {
            if (s.length < 6) stop(p, "msg.city_vehicles.rec.cancel");
            else say(p, "msg.city_vehicles.rec.same");
            return;
        }
        add(p, s);
        List<Vec3> road = Paths.build(s.pts, Vec3.atBottomCenterOf(net.stop(s.from).pos), Vec3.atBottomCenterOf(here.pos));
        if (road == null) {
            say(p, "msg.city_vehicles.rec.short", (int) Paths.MIN);
            return;
        }
        SESSIONS.remove(p.getUUID());
        Net.record(p, Net.REC_STOP, "", 0);
        Network.Route r = net.addRoute(s.from, here.id, road);
        tone(p, 1.5F);
        Net.openRoute(p, r);
    }

    /** ПКМ листом мимо знака: с Shift запись отменяется, без него — подсказка. */
    public static void inAir(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null) say(p, "msg.city_vehicles.rec.hint");
        else if (p.isShiftKeyDown()) stop(p, "msg.city_vehicles.rec.cancel");
        else say(p, "msg.city_vehicles.rec.go");
    }

    private static void stop(ServerPlayer p, String why) {
        if (SESSIONS.remove(p.getUUID()) == null) return;
        Net.record(p, Net.REC_STOP, "", 0);
        say(p, why);
    }

    private static void tone(ServerPlayer p, float pitch) { p.playNotifySound(CityVehicles.TAP.get(), net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, pitch); }

    private static void add(ServerPlayer p, Session s) {
        Entity e = p.getRootVehicle();
        Double g = Paths.ground((ServerLevel) p.level(), e.getX(), e.getY() + 0.6, e.getZ(), 7);
        Vec3 last = s.pts.isEmpty() ? null : s.pts.get(s.pts.size() - 1);
        Vec3 v = new Vec3(e.getX(), g != null ? g : last != null ? last.y : e.getY(), e.getZ());
        if (last != null) {
            double d = v.distanceTo(last);
            if (d < 0.7) return;
            if (d > 9) {                                                     // телепорт: дорога порвалась
                stop(p, "msg.city_vehicles.rec.broken");
                return;
            }
            s.length += d;
        }
        s.pts.add(v);
        Net.recordPoint(p, v);
        if (s.pts.size() > MAX) stop(p, "msg.city_vehicles.rec.long");
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post ev) {
        if (!(ev.getEntity() instanceof ServerPlayer p)) return;
        Session s = SESSIONS.get(p.getUUID());
        if (s != null) {
            if (!p.isAlive() || p.level().dimension() != s.dim) stop(p, "msg.city_vehicles.rec.broken");
            else add(p, s);
        }
        if (p.tickCount % 10 != 0) return;
        boolean held = p.getMainHandItem().is(CityVehicles.ROUTE_SHEET.get()) || p.getOffhandItem().is(CityVehicles.ROUTE_SHEET.get());
        Network net = Network.get(p.server);
        if (!held) {
            SEEN.remove(p.getUUID());
        } else if (SEEN.getOrDefault(p.getUUID(), -1) != net.version || p.tickCount % 40 == 0) {
            SEEN.put(p.getUUID(), net.version);
            Net.sendRoads(p, net);
        }
    }

    @SubscribeEvent
    public static void out(PlayerEvent.PlayerLoggedOutEvent e) {
        SESSIONS.remove(e.getEntity().getUUID());
        SEEN.remove(e.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        SESSIONS.clear();
        SEEN.clear();
    }

    private Recorder() {}
}
