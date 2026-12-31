package com.gruppa;

import com.gruppa.block.AmpBlockEntity;
import com.gruppa.entity.DrumKit;
import com.gruppa.item.InstrumentItem;
import com.gruppa.net.Net;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Что происходит на сценах: кто играет прямо сейчас, где включены усилители, на что смотреть публике. Только сервер. */
public final class Stage {
    /** Игрок с инструментом. */
    private static final class Player {
        int inst = -1;
        boolean real;
        long lastHit = -10000;
        int hits;
        long second;
        Focus focus;
    }

    /** Место, вокруг которого собирается публика. */
    public static final class Focus {
        public Vec3 center;
        /** Куда смотрит сцена, градусы. */
        public final float yaw;
        public boolean resting;
        /** Место каждого зрителя. */
        private final Map<UUID, Integer> seats = new HashMap<>();

        public Focus(Vec3 center, float yaw) {
            this.center = center;
            this.yaw = yaw;
        }

        public int seat(UUID who) { return seats.computeIfAbsent(who, w -> free()); }

        private int free() {
            int i = 0;
            while (seats.containsValue(i)) i++;
            return i;
        }

        public int nextSeat(UUID who) {
            int now = seats.getOrDefault(who, -1), i = now + 1;
            while (seats.containsValue(i)) i++;
            seats.put(who, i);
            return i;
        }

        public void leave(UUID who) { seats.remove(who); }
        public int size() { return seats.size(); }

        /** Полукруг перед сценой, рядами; чётные ряды сдвинуты, чтобы никто не стоял в затылок. */
        public Vec3 spot(int seat, UUID who) {
            int row = 0, n = 6;
            while (seat >= n) {
                seat -= n;
                row++;
                n = 6 + row * 2;
            }
            double r = 5 + row * 1.5, step = 1.45 / r, k = seat % 2 == 0 ? seat / 2 : -(seat + 1) / 2, h = who.hashCode();
            double a = Math.toRadians(yaw) + (k + (n % 2 == 0 ? 0.5 : 0) + (row % 2) * 0.5 - 0.25) * step;
            double jx = ((h % 97) / 97) * 0.22, jz = ((h % 89) / 89) * 0.22;
            return new Vec3(center.x - Math.sin(a) * r + jx, center.y, center.z + Math.cos(a) * r + jz);
        }
    }

    private static final Map<UUID, Player> PLAYERS = new HashMap<>();
    private static final Map<ResourceKey<Level>, Set<BlockPos>> AMPS = new HashMap<>();
    private static final Map<BlockPos, Long> CLAPS = new HashMap<>();

    static void listen(IEventBus bus) {
        bus.addListener((ServerStoppedEvent e) -> {
            PLAYERS.clear();
            AMPS.clear();
            CLAPS.clear();
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> PLAYERS.remove(e.getEntity().getUUID()));
        bus.addListener((PlayerEvent.StartTracking e) -> {
            Player p = PLAYERS.get(e.getTarget().getUUID());
            if (p != null && p.inst >= 0 && e.getEntity() instanceof ServerPlayer to) PacketDistributor.sendToPlayer(to, new Net.StanceOf(e.getTarget().getId(), p.inst, p.real));
        });
        bus.addListener((PlayerTickEvent.Post e) -> {
            if (!(e.getEntity() instanceof ServerPlayer sp) || sp.tickCount % 4 != 0) return;
            Player p = PLAYERS.get(sp.getUUID());
            if (p != null && p.inst >= 0 && (InstrumentItem.kind(sp.getMainHandItem()) != p.inst || !sp.isAlive() || sp.isSpectator() || sp.getVehicle() instanceof DrumKit)) stance(sp, false, false);
        });
    }

    // ---------------------------------------------------------------- игроки
    public static void stance(ServerPlayer sp, boolean on, boolean real) {
        Player p = PLAYERS.computeIfAbsent(sp.getUUID(), u -> new Player());
        int inst = on ? InstrumentItem.kind(sp.getMainHandItem()) : -1;
        if (p.inst == inst && p.real == real) return;
        p.inst = inst;
        p.real = real;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(sp, new Net.StanceOf(sp.getId(), inst, real));
    }

    /** Держит гитару или бас наготове. */
    public static boolean strings(ServerPlayer sp) {
        Player p = PLAYERS.get(sp.getUUID());
        return p != null && p.inst >= 0;
    }

    /** Удар игрока: проверить, что ему есть на чём играть, и разослать тем, кто рядом. */
    public static void strike(ServerPlayer sp, Net.Strike s) {
        if (!com.gruppa.music.Hit.ok(s.inst(), s.hit())) return;
        Player p = PLAYERS.computeIfAbsent(sp.getUUID(), u -> new Player());
        if (s.inst() == com.gruppa.music.Hit.DRUMS ? !(sp.getVehicle() instanceof DrumKit) : p.inst != s.inst()) return;
        long now = sp.level().getGameTime();
        if (now / 20 != p.second) {
            p.second = now / 20;
            p.hits = 0;
        }
        if (++p.hits > 60) return;                                         // быстрее шестидесяти нот в секунду не играет никто
        PacketDistributor.sendToPlayersTrackingEntity(sp, new Net.StrikeOf(sp.getId(), s.inst(), s.hit(), s.ms()));
        if (p.focus == null || now - p.lastHit > 120 || p.focus.center.distanceToSqr(sp.position()) > 9) {
            // рядом усилитель — зал с той стороны, куда он смотрит; иначе — куда смотрит сам игрок
            AmpBlockEntity a = amp(sp.serverLevel(), sp.position(), AmpBlockEntity.RANGE, false);
            p.focus = new Focus(sp.position(), sp.getVehicle() instanceof DrumKit k ? k.getYRot() : a != null ? a.getBlockState().getValue(com.gruppa.block.AmpBlock.FACING).toYRot() : sp.getYRot());
        }
        p.lastHit = now;
    }

    // ---------------------------------------------------------------- усилители
    public static void addAmp(Level l, BlockPos p) { AMPS.computeIfAbsent(l.dimension(), k -> new HashSet<>()).add(p.immutable()); }

    public static void removeAmp(Level l, BlockPos p) {
        Set<BlockPos> s = AMPS.get(l.dimension());
        if (s != null) s.remove(p);
    }

    /** Включённый усилитель ближе всего к месту. */
    public static AmpBlockEntity amp(ServerLevel l, Vec3 at, double range, boolean on) {
        AmpBlockEntity best = null;
        double d = range * range;
        for (BlockPos p : AMPS.getOrDefault(l.dimension(), Set.of())) {
            double far = at.distanceToSqr(Vec3.atCenterOf(p));
            if (far >= range * range || !l.isLoaded(p) || !(l.getBlockEntity(p) instanceof AmpBlockEntity a) || on && !a.playing()) continue;
            double q = far * (a.playing() ? 0.25 : 1);                     // включённый важнее — так же считает и клиент
            if (q < d) {
                d = q;
                best = a;
            }
        }
        return best;
    }

    /** На что смотреть зрителю, стоящему здесь; null — концерта нет. */
    public static Focus focus(ServerLevel l, Vec3 at, double range) {
        AmpBlockEntity a = amp(l, at, range, true);
        if (a != null) return a.focus(l);
        Focus best = null;
        double d = range * range;
        for (ServerPlayer sp : l.players()) {
            Player p = PLAYERS.get(sp.getUUID());
            if (p == null || p.focus == null || l.getGameTime() - p.lastHit > 100 || sp.isSpectator()) continue;
            double q = sp.distanceToSqr(at);
            if (q < d) {
                d = q;
                best = p.focus;
            }
        }
        return best;
    }

    /** Аплодисменты: один общий звук на толпу, а не свой у каждого. */
    public static void applaud(ServerLevel l, Vec3 at, int people) {
        long now = l.getGameTime();
        CLAPS.values().removeIf(t -> now - t > 90 || t > now);
        BlockPos p = BlockPos.containing(at);
        for (BlockPos q : CLAPS.keySet()) if (q.closerThan(p, 24)) return;
        CLAPS.put(p, now);
        l.playSound(null, at.x, at.y + 1, at.z, Gruppa.APPLAUSE.get(), SoundSource.NEUTRAL, Math.min(1, 0.35F + people * 0.08F), 1);
    }

    private Stage() {}
}
