package com.soundgarden;

import com.soundgarden.block.AmpBlockEntity;
import com.soundgarden.block.DeskBlockEntity;
import com.soundgarden.block.PedalBlock;
import com.soundgarden.block.SpeakerBlockEntity;
import com.soundgarden.block.StudioBlockEntity;
import com.soundgarden.entity.Furniture;
import com.soundgarden.entity.Person;
import com.soundgarden.item.InstrumentItem;
import com.soundgarden.net.Files;
import com.soundgarden.net.Net;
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
        long lastHit = -10000, lastTrick = -10000;
        int hits;
        long second;
        Focus focus;
        /** Педаль, на которой стоит: сработает снова, только когда сойдёт. */
        BlockPos pedal;
    }

    /** Место, вокруг которого собирается публика. */
    public static final class Focus {
        public Vec3 center;
        /** Куда смотрит сцена, градусы. */
        public final float yaw;
        public boolean resting;
        /** Серьёзная музыка: в слэм не лезут, «ещё» не кричат. */
        public final boolean classic;
        /** Насколько ближе к залу стоит край оркестра, блоки. */
        private double wide;
        /** Место каждого зрителя. */
        private final Map<UUID, Integer> seats = new HashMap<>();

        public Focus(Vec3 center, float yaw, boolean classic) {
            this.center = center;
            this.yaw = yaw;
            this.classic = classic;
        }

        public void wide(double w) { wide = Math.min(9, Math.max(wide, w)); }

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
            double r = 5 + wide + row * 1.5, step = 1.45 / r, k = seat % 2 == 0 ? seat / 2 : -(seat + 1) / 2, h = who.hashCode();
            double a = Math.toRadians(yaw) + (k + (n % 2 == 0 ? 0.5 : 0) + (row % 2) * 0.5 - 0.25) * step;
            double jx = ((h % 97) / 97) * 0.22, jz = ((h % 89) / 89) * 0.22;
            return new Vec3(center.x - Math.sin(a) * r + jx, center.y, center.z + Math.cos(a) * r + jz);
        }
    }

    private static final Map<UUID, Player> PLAYERS = new HashMap<>();
    private static final Map<ResourceKey<Level>, Set<BlockPos>> DESKS = new HashMap<>();
    private static final Map<ResourceKey<Level>, Set<BlockPos>> STUDIOS = new HashMap<>();
    /** Когда где в последний раз хлопали, кричали «ещё» и радовались: звук один на толпу. */
    private static final Map<BlockPos, Long> CLAPS = new HashMap<>(), CHANTS = new HashMap<>(), CHEERS = new HashMap<>();

    static void listen(IEventBus bus) {
        bus.addListener((ServerStoppedEvent e) -> {
            PLAYERS.clear();
            DESKS.clear();
            Files.clear();
            STUDIOS.clear();
            CLAPS.clear();
            CHANTS.clear();
            CHEERS.clear();
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            PLAYERS.remove(e.getEntity().getUUID());
            Files.gone(e.getEntity().getUUID());
        });
        bus.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> Files.tick(e.getServer()));
        bus.addListener((PlayerEvent.StartTracking e) -> {
            Player p = PLAYERS.get(e.getTarget().getUUID());
            if (p != null && p.inst >= 0 && e.getEntity() instanceof ServerPlayer to) PacketDistributor.sendToPlayer(to, new Net.StanceOf(e.getTarget().getId(), p.inst, p.real));
        });
        bus.addListener((PlayerTickEvent.Post e) -> {
            if (!(e.getEntity() instanceof ServerPlayer sp)) return;
            step(sp);
            if (sp.tickCount % 4 != 0) return;
            Player p = PLAYERS.get(sp.getUUID());
            if (p != null && p.inst >= 0 && (InstrumentItem.kind(sp.getMainHandItem()) != p.inst || !sp.isAlive() || sp.isSpectator() || sp.getVehicle() instanceof Furniture)) stance(sp, false, false);
        });
    }

    // ---------------------------------------------------------------- педали
    /** Игрок наступил на педаль — она переключилась; стоять на ней можно сколько угодно. */
    private static void step(ServerPlayer sp) {
        if (sp.isSpectator() || sp.isPassenger()) return;
        BlockPos at = BlockPos.containing(sp.getX(), sp.getY() + 0.05, sp.getZ());
        Player p = PLAYERS.get(sp.getUUID());
        if (p != null && at.equals(p.pedal)) return;
        net.minecraft.world.level.block.state.BlockState s = sp.onGround() ? sp.level().getBlockState(at) : null;
        boolean on = s != null && s.getBlock() instanceof PedalBlock;
        if (p == null && !on) return;
        if (p == null) PLAYERS.put(sp.getUUID(), p = new Player());
        p.pedal = on ? at : sp.onGround() ? null : p.pedal;                 // подпрыгнул на педали — это ещё не второй раз
        if (on && sp.tickCount > 20) ((PedalBlock) s.getBlock()).toggle(s, sp.level(), at, sp);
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
        if (!com.soundgarden.music.Hit.ok(s.inst(), s.hit())) return;
        Player p = PLAYERS.computeIfAbsent(sp.getUUID(), u -> new Player());
        if (sp.getVehicle() instanceof Furniture f ? f.inst() != s.inst() : p.inst != s.inst()) return;
        long now = sp.level().getGameTime();
        if (now / 20 != p.second) {
            p.second = now / 20;
            p.hits = 0;
        }
        if (++p.hits > 60) return;                                         // быстрее шестидесяти нот в секунду не играет никто
        PacketDistributor.sendToPlayersTrackingEntity(sp, new Net.StrikeOf(sp.getId(), s.inst(), s.hit(), s.ms()));
        if (p.focus == null || now - p.lastHit > 120 || p.focus.center.distanceToSqr(sp.position()) > 9) {
            // рядом усилитель — зал с той стороны, куда он смотрит; иначе — куда смотрит сам игрок
            DeskBlockEntity a = desk(sp.serverLevel(), sp.position(), false, false);
            p.focus = a != null && a.classic() ? a.focus() : new Focus(sp.position(), sp.getVehicle() instanceof Furniture k ? k.hall() : a != null ? a.getBlockState().getValue(com.soundgarden.block.AmpBlock.FACING).toYRot() : sp.getYRot(), com.soundgarden.music.Hit.orchestra(s.inst()) || sp.getVehicle() instanceof com.soundgarden.entity.Stand);
        }
        p.lastHit = now;
    }

    /** Трюк игрока: есть ли у него чем, и не слишком ли часто, — и всем, кто рядом. */
    public static void trick(ServerPlayer sp, Net.Trick m) {
        Player p = PLAYERS.get(sp.getUUID());
        int inst = sp.getVehicle() instanceof Furniture f ? f.inst() : p == null ? -1 : p.inst;
        if (sp.isSpectator() || sp.getVehicle() instanceof com.soundgarden.entity.Stand || !com.soundgarden.motion.Trick.fits(m.what(), inst) || m.pace() < 50 || m.pace() > 200) return;
        if (p == null) PLAYERS.put(sp.getUUID(), p = new Player());
        long now = sp.level().getGameTime();
        if (now - p.lastTrick < 10) return;
        p.lastTrick = now;
        PacketDistributor.sendToPlayersTrackingEntity(sp, new Net.TrickOf(sp.getId(), m.what(), m.pace()));
    }

    // ---------------------------------------------------------------- усилители
    public static void addDesk(Level l, BlockPos p) { DESKS.computeIfAbsent(l.dimension(), k -> new HashSet<>()).add(p.immutable()); }

    public static void removeDesk(Level l, BlockPos p) {
        Set<BlockPos> s = DESKS.get(l.dimension());
        if (s != null) s.remove(p);
    }

    public static void addStudio(Level l, BlockPos p) { STUDIOS.computeIfAbsent(l.dimension(), k -> new HashSet<>()).add(p.immutable()); }

    public static void removeStudio(Level l, BlockPos p) {
        Set<BlockPos> s = STUDIOS.get(l.dimension());
        if (s != null) s.remove(p);
    }

    /** Крутящаяся портастудия ближе всего к месту. */
    private static StudioBlockEntity studio(ServerLevel l, Vec3 at, double range) {
        StudioBlockEntity best = null;
        double d = range * range;
        for (BlockPos p : STUDIOS.getOrDefault(l.dimension(), Set.of())) {
            double q = at.distanceToSqr(Vec3.atCenterOf(p));
            if (q >= d || !l.isLoaded(p) || !(l.getBlockEntity(p) instanceof StudioBlockEntity t) || !t.playing() || t.count() == 0) continue;
            d = q;
            best = t;
        }
        return best;
    }

    /** Играет ли рядом музыка: её ждёт сценический свет. */
    public static boolean music(ServerLevel l, Vec3 at, double range) { return focus(l, at, range) != null; }

    /** Ближний усилитель или пульт, до которого отсюда дотягивается его музыка; podium — только пульт. */
    public static DeskBlockEntity desk(ServerLevel l, Vec3 at, boolean on, boolean podium) { return podium ? find(l, at, 0, on, com.soundgarden.block.PodiumBlockEntity.class) : find(l, at, 0, on, DeskBlockEntity.class); }

    /** Включённый усилитель ближе всего к месту. */
    public static AmpBlockEntity amp(ServerLevel l, Vec3 at, double range, boolean on) { return find(l, at, range, on, AmpBlockEntity.class); }

    /** Все загруженные усилители, пульты и колонки вокруг места. */
    public static java.util.List<DeskBlockEntity> desks(ServerLevel l, Vec3 at, double range) {
        java.util.List<DeskBlockEntity> out = new java.util.ArrayList<>();
        for (BlockPos p : DESKS.getOrDefault(l.dimension(), Set.of())) if (at.distanceToSqr(Vec3.atCenterOf(p)) <= range * range && l.isLoaded(p) && l.getBlockEntity(p) instanceof DeskBlockEntity d) out.add(d);
        return out;
    }

    /** Есть ли рядом колонки. */
    public static boolean speakers(ServerLevel l, Vec3 at, double range) {
        for (DeskBlockEntity d : desks(l, at, range)) if (d instanceof SpeakerBlockEntity) return true;
        return false;
    }

    /** Звучит ли что-нибудь, к чему подключилась бы колонка в этом месте. */
    public static boolean sounding(ServerLevel l, Vec3 at, double range) {
        for (DeskBlockEntity d : desks(l, at, range)) if (d.playing()) return true;
        return studio(l, at, range) != null;
    }

    /** Дотягивается ли игрок до колонки, подключённой к этому месту: через неё управляют усилителем издалека. */
    public static boolean remote(ServerPlayer p, BlockPos desk) {
        for (DeskBlockEntity d : desks(p.serverLevel(), p.position(), 12)) if (d instanceof SpeakerBlockEntity s && s.getBlockPos().closerThan(desk, SpeakerBlockEntity.LINK + 1)) return true;
        return false;
    }

    private static <T extends DeskBlockEntity> T find(ServerLevel l, Vec3 at, double range, boolean on, Class<T> what) {
        T best = null;
        double d = 1e9;
        for (BlockPos p : DESKS.getOrDefault(l.dimension(), Set.of())) {
            double far = at.distanceToSqr(Vec3.atCenterOf(p));
            if (far >= 40 * 40 || !l.isLoaded(p) || !what.isInstance(l.getBlockEntity(p))) continue;
            T a = what.cast(l.getBlockEntity(p));
            double r = range > 0 ? range : a.range();
            if (far >= r * r || (on || a instanceof SpeakerBlockEntity) && !a.playing()) continue;
            double q = far * (a instanceof SpeakerBlockEntity ? 0.5 : a.playing() ? 0.25 : 1);                     // включённый важнее — так же считает и клиент
            if (q < d) {
                d = q;
                best = a;
            }
        }
        return best;
    }

    /** На что смотреть зрителю, стоящему здесь; null — концерта нет. */
    public static Focus focus(ServerLevel l, Vec3 at, double range) {
        DeskBlockEntity a = find(l, at, range, true, DeskBlockEntity.class);
        if (a != null) return a.focus();
        StudioBlockEntity t = studio(l, at, range);
        if (t != null) return t.focus(l);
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
    public static void applaud(ServerLevel l, Vec3 at, int people) { crowd(CLAPS, 90, Soundgarden.APPLAUSE.get(), l, at, people); }

    /** «Ещё! Ещё!» — хором, в ладоши; после оркестра — «браво!». */
    public static void chant(ServerLevel l, Vec3 at, int people, boolean classic) { crowd(CHANTS, 80, classic ? Soundgarden.CHEER.get() : Soundgarden.ENCORE.get(), l, at, people); }

    /** Кричат ли рядом «ещё» прямо сейчас: один начал — остальные подхватывают. */
    public static boolean chanting(ServerLevel l, Vec3 at) {
        BlockPos p = BlockPos.containing(at);
        for (Map.Entry<BlockPos, Long> e : CHANTS.entrySet()) if (l.getGameTime() - e.getValue() >= 0 && l.getGameTime() - e.getValue() < 50 && e.getKey().closerThan(p, 24)) return true;
        return false;
    }

    /** Группа начинает новую песню — зал радуется, если он есть. */
    public static void cheer(ServerLevel l, Vec3 at) {
        java.util.List<Person> who = l.getEntitiesOfClass(Person.class, new net.minecraft.world.phys.AABB(at, at).inflate(16, 6, 16), e -> e.mood() != Person.IDLE);
        if (who.size() < 3) return;
        Vec3 c = Vec3.ZERO;
        for (Person p : who) c = c.add(p.position());
        crowd(CHEERS, 60, Soundgarden.CHEER.get(), l, c.scale(1.0 / who.size()), who.size());
    }

    private static void crowd(Map<BlockPos, Long> last, int pause, net.minecraft.sounds.SoundEvent what, ServerLevel l, Vec3 at, int people) {
        long now = l.getGameTime();
        last.values().removeIf(t -> now - t > pause || t > now);
        BlockPos p = BlockPos.containing(at);
        for (BlockPos q : last.keySet()) if (q.closerThan(p, 24)) return;
        last.put(p, now);
        l.playSound(null, at.x, at.y + 1, at.z, what, SoundSource.NEUTRAL, Math.min(1, 0.35F + people * 0.08F), 1);
    }

    private Stage() {}
}
