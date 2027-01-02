package com.cinematicspawn;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Сервер замечает момент и рассказывает о нём игроку и всем рядом. Самих телепортов и смертей он не трогает. */
public final class Stage {
    private static final class State {
        Prefs prefs;
        Vec3 was;
        net.minecraft.resources.ResourceKey<Level> world;
        int now, calm, safe;                                                 // такт игрока; до какого такта не считать прыжок телепортом; до какого такта не ранить
        int turn;
        final int[] last = {-99999, -99999, -99999, -99999};
    }

    /** Ближе этого — обычное перемещение. */
    private static final double JUMP = 12, SEEN = 96;
    private static final String SEEN_KEY = "cinematic_spawn_was";
    private static final Map<UUID, State> ALL = new HashMap<>();

    static void listen() {
        var b = NeoForge.EVENT_BUS;
        b.addListener((PlayerTickEvent.Post e) -> { if (e.getEntity() instanceof ServerPlayer p) tick(p); });
        b.addListener((PlayerEvent.PlayerLoggedInEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) ALL.put(p.getUUID(), new State()); });
        b.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> ALL.remove(e.getEntity().getUUID()));
        b.addListener((ServerStoppedEvent e) -> ALL.clear());
        b.addListener((PlayerEvent.PlayerRespawnEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) arrive(p, e.isEndConquered() ? Kind.PORTAL : Kind.RESPAWN, false); });
        b.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) changed(p); });
        b.addListener((PlayerWakeUpEvent e) -> { if (e.getEntity() instanceof ServerPlayer p && !e.wakeImmediately() && !e.updateLevel() && p.isAlive()) arrive(p, Kind.WAKE, false); });
        b.addListener((EntityTeleportEvent.EnderPearl e) -> calm(e.getPlayer()));
        b.addListener((EntityTeleportEvent.ChorusFruit e) -> { if (e.getEntity() instanceof ServerPlayer p) calm(p); });
        b.addListener(EventPriority.LOWEST, (LivingDeathEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) died(p); });
        b.addListener(EventPriority.HIGHEST, (LivingIncomingDamageEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
            State s = ALL.get(p.getUUID());
            if (s != null && s.now < s.safe) e.setCanceled(true);
        });
    }

    private static State state(ServerPlayer p) { return ALL.computeIfAbsent(p.getUUID(), k -> new State()); }
    private static void calm(ServerPlayer p) { state(p).calm = state(p).now + 4; }
    static void done(ServerPlayer p) { state(p).safe = Math.min(state(p).safe, state(p).now + 8); }

    /** Настройки приходят сразу после входа — с них и начинается первая сценка. */
    static void prefs(ServerPlayer p, Prefs v) {
        State s = state(p);
        boolean enter = s.prefs == null;
        s.prefs = v.fixed();
        if (!enter) return;
        CompoundTag root = p.getPersistentData(), keep = root.getCompound(Player.PERSISTED_NBT_TAG);
        Legacy.tag(keep, "poyavlenie_was", SEEN_KEY);
        boolean first = !keep.getBoolean(SEEN_KEY);
        keep.putBoolean(SEEN_KEY, true);
        root.put(Player.PERSISTED_NBT_TAG, keep);
        if (p.isAlive() && !p.isPassenger() && !p.isSleeping()) arrive(p, Kind.JOIN, first);
    }

    // ---------------------------------------------------------------- моменты
    private static void tick(ServerPlayer p) {
        State s = state(p);
        s.now++;
        Vec3 at = p.position();
        if (p.isPassenger() || p.isFallFlying() || p.isSpectator()) s.calm = Math.max(s.calm, s.now + 6);
        boolean same = s.world == p.level().dimension();
        if (same && s.was != null && s.now > s.calm && p.isAlive() && at.distanceToSqr(s.was) > JUMP * JUMP) {
            Vec3 from = s.was;
            leave(p, p.serverLevel(), from, Kind.TELEPORT);
            arrive(p, Kind.TELEPORT, false);
        }
        s.was = at;
        s.world = p.level().dimension();
    }

    private static void changed(ServerPlayer p) {
        State s = state(p);
        if (s.was != null && s.world != null && s.world != p.level().dimension() && p.getServer().getLevel(s.world) != null) leave(p, p.getServer().getLevel(s.world), s.was, Kind.PORTAL);
        arrive(p, Kind.PORTAL, false);
    }

    private static void died(ServerPlayer p) {
        State s = state(p);
        if (s.prefs == null || !s.prefs.on(Kind.DEATH) || p.isSpectator() || p.isInvisible()) return;
        Show v = new Show(p.getUUID(), p.getId(), Kind.DEATH, Style.LIGHT, false, p.position(), p.yBodyRot, 0, color(s.prefs, Kind.DEATH, p.serverLevel()), 0, 0.8F * Math.min(1.2F, s.prefs.rate()), false);
        send(p.serverLevel(), p.position(), p, v, true);
    }

    /** Исчез на старом месте: это видят только остальные, сам игрок уже далеко. */
    private static void leave(ServerPlayer p, ServerLevel lv, Vec3 from, Kind k) {
        State s = state(p);
        if (s.prefs == null || !s.prefs.on(k) || p.isSpectator() || p.isInvisible()) return;
        boolean city = s.prefs.style() == 1 || s.prefs.style() == 2 && (s.turn & 1) == 0;
        Spot.Pick w = city && k == Kind.TELEPORT ? Spot.pick(lv, from, p.getYRot(), k, p) : new Spot.Pick(Style.LIGHT, 0);
        if (w.style() != Style.BOOTH) w = new Spot.Pick(Style.LIGHT, 0);
        send(lv, from, p, new Show(p.getUUID(), p.getId(), k, w.style(), false, from, p.getYRot(), w.plan(), color(s.prefs, k, lv), 0, s.prefs.rate(), false), false);
    }

    private static void arrive(ServerPlayer p, Kind k, boolean first) {
        State s = state(p);
        s.was = p.position();
        s.world = p.level().dimension();
        s.calm = Math.max(s.calm, s.now + 3);
        if (s.prefs == null || !s.prefs.on(k) || p.isSpectator() || p.isInvisible() || p.isPassenger()) return;
        int often = 0;
        for (int t : s.last) if (s.now - t < 2400) often++;
        if (k != Kind.JOIN && k != Kind.WAKE) s.last[Math.floorMod(s.turn, s.last.length)] = s.now;
        float rate = s.prefs.rate() * (k == Kind.JOIN || often < 2 ? 1 : often < 4 ? 1.35F : 1.75F);     // часто — значит короче
        Show v = plan(p.serverLevel(), p, k, s.prefs, (s.turn++ & 1) == 0, rate, first);
        s.safe = s.now + (k == Kind.JOIN ? 380 : 170);
        if (k == Kind.WAKE) PacketDistributor.sendToPlayer(p, v);
        else send(p.serverLevel(), p.position(), p, v, true);
    }

    /** Какая сценка подходит; тем же кодом окно настроек показывает её для примера. */
    public static Show plan(Level lv, Player p, Kind k, Prefs f, boolean turn, float rate, boolean first) {
        boolean city = k != Kind.WAKE && k != Kind.DEATH && (f.style() == 1 || f.style() == 2 && turn);
        Spot.Pick w = city ? Spot.pick(lv, p.position(), p.getYRot(), k, p) : new Spot.Pick(Style.LIGHT, 0);
        return new Show(p.getUUID(), p.getId(), k, w.style(), k != Kind.DEATH, p.position(), p.getYRot(), w.plan(), color(f, k, lv), Show.delay(k, first), rate, first);
    }

    private static int color(Prefs f, Kind k, Level lv) {
        if (f.color() != 0) return Prefs.COLORS[f.color()];
        if (k == Kind.DEATH) return 0xA9C4F0;
        if (k == Kind.PORTAL && lv.dimension() == Level.NETHER) return 0xFF9A5A;
        if (k == Kind.PORTAL && lv.dimension() == Level.END) return 0xC79AF2;
        return Prefs.COLORS[0];
    }

    private static void send(ServerLevel lv, Vec3 at, ServerPlayer who, Show v, boolean self) {
        for (ServerPlayer o : lv.players()) {
            if (o == who ? !self : o.distanceToSqr(at) > SEEN * SEEN) continue;
            if (o.connection.hasChannel(Show.TYPE)) PacketDistributor.sendToPlayer(o, v);
        }
        if (self && who.level() != lv && who.connection.hasChannel(Show.TYPE)) PacketDistributor.sendToPlayer(who, v);
    }

    private Stage() {}
}
