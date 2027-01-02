package com.cityvehicles.ride;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.entity.BusEntity;
import com.cityvehicles.entity.TaxiEntity;
import com.cityvehicles.money.Money;
import com.cityvehicles.net.Net;
import com.cityvehicles.world.Asphalt;
import com.cityvehicles.world.Network;
import com.cityvehicles.world.Paths;
import com.cityvehicles.world.TaxiData;
import com.cityvehicles.world.Track;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Такси. Сначала смета: ищем дорогу рядом с игроком и рядом с местом, считаем цену — и только потом заказ. Машина
 * приезжает по асфальту, немного едет, экран темнеет, и она уже подъезжает к месту. Середину пути никто не грузит.
 */
public final class Taxis {
    /** Машин на весь сервер. */
    public static final int FLEET = 4;
    public static final int NEAREST = 48;
    public static final int WAIT = -2, NONE = -1;
    private static final int FADE = 12;
    private static final double AWAY = 42, LAST = 46;
    private static final String TAG = "city_vehicles_taxi";
    /** Большой участок вокруг места: в нём ищется дорога. */
    private static final TicketType<Long> LOAD = TicketType.create("city_vehicles_taxi", Long::compareTo, 60);

    /** Куда едем. kind: home, place, stop, friend, call (такси за другом). */
    public record Goal(String kind, String id, String name, ResourceKey<Level> dim, BlockPos pos) {}

    /** Дорога у точки: ищется один раз и живёт пару минут. */
    private static final class Spot {
        final ServerLevel lv;
        final BlockPos pos;
        final long born;
        final Asphalt.Job job;
        final boolean load;

        Spot(ServerLevel lv, BlockPos pos, Vec3 toward, boolean load) {
            this.lv = lv;
            this.pos = pos;
            this.load = load;
            born = lv.getServer().getTickCount();
            job = new Asphalt.Job(lv, Vec3.atBottomCenterOf(pos), toward, TaxiData.get(lv.getServer()).blocks());
        }

        int walk() { return !job.done() ? WAIT : job.way() == null ? NONE : job.way().walk(); }
        boolean old() { return job.done() && lv.getServer().getTickCount() - born > (job.way() == null ? 20 * 8 : 20 * 90); }   // «дороги нет» забываем быстро: её могли только что построить
    }

    public static final class Quote {
        final Goal goal;
        final UUID rider;
        final BlockPos from;
        final int blocks;
        final long price;
        Spot near, far;
        String bad = "";
        final long born;

        Quote(Goal goal, UUID rider, BlockPos from, int blocks, long price, long born) {
            this.goal = goal;
            this.rider = rider;
            this.from = from;
            this.blocks = blocks;
            this.price = price;
            this.born = born;
        }
    }

    private record Ask(UUID from, UUID to, boolean fetch, int until, boolean[] yes) {}

    private enum State { QUEUED, COMING, BOARD, CLOSING, DRIVE, FADING, MOVING, SEATING, WAITING, OPENING, SKIP }

    private static final class Ride {
        final ServerLevel lv;
        final UUID payer, main;
        final Goal goal;
        final int blocks, pay;
        final long price;
        final boolean split;
        final Spot near, far;
        State state = State.QUEUED;
        TaxiEntity car;
        int timer, stage, calm;
        double stop, cut;
        boolean paid;
        final int driver;
        final Set<UUID> riders = new LinkedHashSet<>(), go = new HashSet<>(), skip = new HashSet<>(), ready = new HashSet<>(), warned = new HashSet<>();
        long eta;

        Ride(ServerLevel lv, UUID payer, UUID main, Goal goal, int blocks, long price, int pay, boolean split, Spot near, Spot far) {
            this.lv = lv;
            this.payer = payer;
            this.main = main;
            this.goal = goal;
            this.blocks = blocks;
            this.price = price;
            this.pay = pay;
            this.split = split;
            this.near = near;
            this.far = far;
            driver = nextDriver(lv);
        }

        boolean travelling() { return state.ordinal() >= State.CLOSING.ordinal(); }

        ServerPlayer player(UUID id) { return lv.getServer().getPlayerList().getPlayer(id); }

        List<ServerPlayer> players() {
            List<ServerPlayer> o = new ArrayList<>();
            for (UUID id : riders) {
                ServerPlayer p = player(id);
                if (p != null) o.add(p);
            }
            return o;
        }

        void cine(int kind, int a) { for (ServerPlayer p : players()) Net.cine(p, new Net.Cine(kind, car == null ? 0 : car.getId(), a, stop, goal.name, 0, 4, skip.size(), riders.size())); }

        void sound(SoundEvent e, float vol, float pitch) { if (car != null) lv.playSound(null, car.getX(), car.getY() + 1, car.getZ(), e, SoundSource.NEUTRAL, vol, pitch); }

        /** Кому надо знать, что происходит: кто платит и кто едет. */
        void tell(String key, Object... args) {
            for (UUID id : new LinkedHashSet<>(List.of(payer, main))) {
                ServerPlayer p = player(id);
                if (p != null) Taxis.tell(p, key, args);
            }
        }
    }

    /** Закончившаяся поездка: можно поставить оценку и дать чаевые. */
    private record After(String name, long price, int pay, int until, int driver) {}

    /** Водитель, который сейчас никого не везёт и не тот же, что в прошлый раз. */
    private static int nextDriver(ServerLevel lv) {
        int d = lastDriver;
        for (int i = 0; i < 40; i++) {
            d = lv.random.nextInt(TaxiData.DRIVERS);
            int k = d;
            if (d != lastDriver && ALL.stream().noneMatch(r -> r.driver == k)) break;
        }
        return lastDriver = d;
    }

    private static int lastDriver = -1;

    private static final List<Ride> ALL = new ArrayList<>();
    private static final Map<UUID, Quote> QUOTES = new HashMap<>();
    private static final Map<String, Spot> SPOTS = new HashMap<>();
    private static final List<Ask> ASKS = new ArrayList<>();
    private static final Map<UUID, Integer> ASKED = new HashMap<>();
    private static final Map<UUID, After> AFTER = new HashMap<>();
    private static final Map<UUID, String> LAST_ERROR = new HashMap<>();
    private static boolean moving;

    // ================================================================ мелочи
    /** Название места; с собачкой — готовое слово, которое каждый видит на своём языке. */
    public static MutableComponent name(String s) { return s.startsWith("@") ? Component.translatable("taxi.city_vehicles." + s.substring(1)) : Component.literal(s); }

    static void tell(ServerPlayer p, String key, Object... args) { p.displayClientMessage(Component.translatable(key, args), true); }

    private static int now(net.minecraft.server.MinecraftServer s) { return s.getTickCount(); }

    private static Ride of(UUID id) {
        for (Ride r : ALL) if (r.payer.equals(id) || r.main.equals(id) || r.riders.contains(id)) return r;
        return null;
    }

    private static int busy() {
        int n = 0;
        for (Ride r : ALL) if (r.state != State.QUEUED) n++;
        for (BusEntity b : Rides.ghosts()) if (b.taxi() && !b.isRemoved() && b.getPassengers().isEmpty()) n++;
        return n;
    }

    // ================================================================ смета
    private static Goal goal(ServerPlayer p, String kind, String id) {
        TaxiData d = TaxiData.get(p.server);
        switch (kind) {
            case "home" -> {
                BlockPos b = p.getRespawnPosition();
                return b == null ? null : new Goal(kind, "", "@home", p.getRespawnDimension(), b);
            }
            case "place" -> {
                TaxiData.Place t = d.place(number(id));
                return t == null || !t.shared && !t.owner.equals(p.getUUID()) ? null : new Goal(kind, id, t.name, t.dim, t.pos);
            }
            case "stop" -> {
                Network.Stop s = Network.get(p.server).stop(number(id));
                return s == null ? null : new Goal(kind, id, s.name, s.dim, s.pos);
            }
            case "friend" -> {
                ServerPlayer f = friend(p, id, false);
                return f == null ? null : new Goal(kind, id, f.getGameProfile().getName(), f.level().dimension(), f.blockPosition());
            }
            case "call" -> {
                return friend(p, id, true) == null ? null : new Goal(kind, id, p.getGameProfile().getName(), p.level().dimension(), p.blockPosition());
            }
            default -> { return null; }
        }
    }

    private static int number(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static UUID uuid(String s) {
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Друг, который разрешил; иначе null. */
    private static ServerPlayer friend(ServerPlayer p, String id, boolean fetch) {
        UUID u = uuid(id);
        for (Ask a : ASKS) if (a.from.equals(p.getUUID()) && a.to.equals(u) && a.fetch == fetch && a.yes[0]) return p.server.getPlayerList().getPlayer(u);
        return null;
    }

    public static void quote(ServerPlayer p, String kind, String id) {
        LAST_ERROR.remove(p.getUUID());
        Goal g = goal(p, kind, id);
        boolean call = kind.equals("call");
        ServerPlayer rider = call ? friend(p, id, true) : p;
        if (g == null || rider == null) {
            QUOTES.remove(p.getUUID());
            LAST_ERROR.put(p.getUUID(), kind.equals("home") ? "nobed" : "gone");
            return;
        }
        BlockPos from = rider.blockPosition();
        int blocks = (int) Math.round(Math.sqrt(from.distSqr(g.pos)));
        Quote q = new Quote(g, rider.getUUID(), from, blocks, Money.taxi(blocks), now(p.server));
        ServerLevel lv = rider.serverLevel();
        if (g.dim != lv.dimension()) q.bad = "dim";
        else if (blocks < NEAREST) q.bad = "close";
        else {
            TaxiData d = TaxiData.get(p.server);
            d.guess(lv, Network.get(p.server));
            Vec3 to = Vec3.atBottomCenterOf(g.pos), at = Vec3.atBottomCenterOf(from);
            q.near = spot(lv, from, to, false);
            if (kind.equals("home") && !lv.isLoaded(g.pos)) SPOTS.remove(lv.dimension().location() + "/" + g.pos.asLong());   // кровать надо увидеть, а не вспомнить
            q.far = spot(lv, g.pos, at, true);
        }
        QUOTES.put(p.getUUID(), q);
    }

    /** Дорога у точки; если недавно уже искали рядом — готовый ответ. */
    private static Spot spot(ServerLevel lv, BlockPos pos, Vec3 toward, boolean load) {
        String key = lv.dimension().location() + "/" + pos.asLong();
        Spot s = SPOTS.get(key);
        if (s != null && !s.old() && s.lv == lv) return s;
        if (SPOTS.size() > 64) SPOTS.values().removeIf(q -> q.job.done());
        s = new Spot(lv, pos.immutable(), toward, load);
        SPOTS.put(key, s);
        return s;
    }

    /** Асфальт отметили или сняли отметку: прежние поиски больше не верны. */
    public static void forget() {
        SPOTS.clear();
        HERE.clear();
    }

    private static void check(ServerPlayer p, Quote q) {
        if (!q.bad.isEmpty()) return;
        ServerPlayer r = p.server.getPlayerList().getPlayer(q.rider);
        if (r == null || r.level().dimension() != q.goal.dim) {
            q.bad = "gone";
            return;
        }
        if (q.goal.kind.equals("home") && q.far != null && q.far.job.done() && r.serverLevel().isLoaded(q.goal.pos) && !bed(r.serverLevel(), q.goal.pos, p)) q.bad = "bed";
        if (q.goal.kind.equals("place") && q.far != null && q.far.job.done()) {
            TaxiData d = TaxiData.get(p.server);
            TaxiData.Place t = d.place(number(q.goal.id));
            if (t == null) q.bad = "gone";
            else if (t.road != q.far.walk()) {
                t.road = q.far.walk();
                d.setDirty();
            }
        }
    }

    private static boolean bed(ServerLevel lv, BlockPos b, ServerPlayer p) {
        BlockState s = lv.getBlockState(b);
        return p.isRespawnForced() || s.is(BlockTags.BEDS) || s.getBlock() instanceof RespawnAnchorBlock;
    }

    // ================================================================ заказ
    public static void order(ServerPlayer p, int pay, boolean split) {
        Quote q = QUOTES.get(p.getUUID());
        if (q == null) return;
        check(p, q);
        ServerPlayer rider = p.server.getPlayerList().getPlayer(q.rider);
        String err = !q.bad.isEmpty() || rider == null || q.near == null ? "gone" : of(p.getUUID()) != null || of(q.rider) != null ? "busy" : !rider.isAlive() || rider.isSpectator() || rider.isPassenger() && !(rider.getVehicle() instanceof BusEntity b && !b.isBoarding()) ? "now"
                : q.near.walk() < 0 || q.far.walk() == WAIT ? "noroad" : rider.blockPosition().distSqr(q.from) > 20 * 20 ? "moved" : "";
        if (Rides.riding(q.rider)) err = "now";
        if (err.isEmpty() && !Money.pay(p, p.getAbilities().instabuild ? Money.FREE : pay, q.price, Component.translatable("taxi.city_vehicles.log", name(q.goal.name)).getString())) err = "poor";
        if (!err.isEmpty()) {
            LAST_ERROR.put(p.getUUID(), err);
            if (err.equals("moved")) quote(p, q.goal.kind, q.goal.id);
            return;
        }
        LAST_ERROR.remove(p.getUUID());
        QUOTES.remove(p.getUUID());
        AFTER.remove(p.getUUID());
        Ride r = new Ride(rider.serverLevel(), p.getUUID(), q.rider, q.goal, q.blocks, q.price, p.getAbilities().instabuild ? Money.FREE : pay, split, q.near, q.far);
        r.paid = true;
        ALL.add(r);
        if (q.goal.kind.equals("friend") || q.goal.kind.equals("call")) ASKS.removeIf(a -> a.from.equals(p.getUUID()) && a.to.toString().equals(q.goal.id));
        r.tell(busy() >= FLEET ? "msg.city_vehicles.taxi.queue" : "msg.city_vehicles.taxi.coming");
    }

    /** Отменить можно, пока двери не закрылись: деньги возвращаются целиком. */
    public static void cancel(ServerPlayer p) {
        Ride r = of(p.getUUID());
        if (r == null || r.travelling() || !r.payer.equals(p.getUUID()) && !r.main.equals(p.getUUID())) return;
        drop(r, "msg.city_vehicles.taxi.cancelled");
        ALL.remove(r);
    }

    private static void refund(Ride r) {
        if (!r.paid) return;
        r.paid = false;
        if (r.pay == Money.FREE) return;
        ServerPlayer p = r.player(r.payer);
        if (p != null) Money.back(p, r.pay, r.price, Component.translatable("taxi.city_vehicles.refund").getString());
        else TaxiData.get(r.lv.getServer()).owe(r.payer, r.pay, r.price);
    }

    private static boolean drop(Ride r, String why) {
        refund(r);
        r.tell(r.pay == Money.FREE && why.equals("msg.city_vehicles.taxi.late") ? "msg.city_vehicles.taxi.late.free" : why);
        moving = true;
        for (ServerPlayer p : r.players()) Rides.off(p);
        moving = false;
        r.riders.clear();
        if (r.car != null && !r.car.isRemoved()) r.car.leave();
        return false;
    }

    // ================================================================ друзья
    public static void ask(ServerPlayer p, String id, boolean fetch) {
        UUID u = uuid(id);
        ServerPlayer f = u == null ? null : p.server.getPlayerList().getPlayer(u);
        int t = now(p.server);
        if (f == null || f == p) return;
        if (f.level() != p.level()) {
            LAST_ERROR.put(p.getUUID(), "dim");
            return;
        }
        for (Ask a : ASKS) if (a.from.equals(p.getUUID()) && a.to.equals(u) && a.fetch == fetch) return;
        if (t < ASKED.getOrDefault(p.getUUID(), 0)) {
            LAST_ERROR.put(p.getUUID(), "wait");
            return;
        }
        ASKED.put(p.getUUID(), t + 20 * 8);
        ASKS.removeIf(a -> a.from.equals(p.getUUID()) && a.to.equals(u));
        ASKS.add(new Ask(p.getUUID(), u, fetch, t + 20 * 90, new boolean[1]));
        String cmd = "/city_vehicles taxi ", who = p.getGameProfile().getName();
        f.sendSystemMessage(Component.translatable(fetch ? "msg.city_vehicles.taxi.ask.fetch" : "msg.city_vehicles.taxi.ask.visit", who).append(" ").append(link("msg.city_vehicles.taxi.yes", cmd + "yes " + who, net.minecraft.ChatFormatting.GREEN))
                .append(" ").append(link("msg.city_vehicles.taxi.no", cmd + "no " + who, net.minecraft.ChatFormatting.RED)));
        f.playNotifySound(CityVehicles.DING.get(), SoundSource.NEUTRAL, 0.7F, 1.3F);
    }

    private static MutableComponent link(String key, String cmd, net.minecraft.ChatFormatting c) {
        return Component.literal("[").append(Component.translatable(key)).append("]").withStyle(s -> s.withColor(c).withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, cmd)));
    }

    public static void answer(ServerPlayer p, UUID from, boolean yes) {
        for (Ask a : List.copyOf(ASKS)) {
            if (!a.to.equals(p.getUUID()) || !a.from.equals(from) || a.yes[0]) continue;
            ServerPlayer f = p.server.getPlayerList().getPlayer(from);
            ASKS.remove(a);
            if (yes) ASKS.add(new Ask(a.from, a.to, a.fetch, now(p.server) + 20 * 120, new boolean[]{true}));
            if (f != null) {
                f.sendSystemMessage(Component.translatable(yes ? "msg.city_vehicles.taxi.agreed" : "msg.city_vehicles.taxi.refused", p.getGameProfile().getName()));
                f.playNotifySound(CityVehicles.DING.get(), SoundSource.NEUTRAL, 0.7F, yes ? 1.4F : 0.8F);
            }
            tell(p, yes ? "msg.city_vehicles.taxi.answer.yes" : "msg.city_vehicles.taxi.answer.no");
            return;
        }
        tell(p, "msg.city_vehicles.taxi.answer.late");
    }

    // ================================================================ посадка
    /** Первым садится тот, за кем приехали; остальные — если есть место. */
    public static void board(ServerPlayer p, TaxiEntity car) {
        for (Ride r : ALL) {
            if (r.car != car || r.state != State.BOARD || p.isPassenger() || p.isSpectator() || p.distanceToSqr(car) > 80) continue;
            boolean mine = r.main.equals(p.getUUID());
            if (!mine && !r.riders.contains(r.main)) {
                ServerPlayer m = r.player(r.main);
                tell(p, "msg.city_vehicles.taxi.other", m == null ? "?" : m.getGameProfile().getName());
                return;
            }
            if (car.getPassengers().size() >= car.seatCount()) {
                tell(p, "msg.city_vehicles.taxi.full");
                return;
            }
            if (!mine && r.split && r.pay != Money.FREE && share(r, r.riders.size() + 1) > 0 && !p.getAbilities().instabuild && r.warned.add(p.getUUID())) {
                p.displayClientMessage(Component.translatable("msg.city_vehicles.taxi.split", Money.text(share(r, r.riders.size() + 1))), true);
                return;
            }
            car.reserve(p, -1);
            if (!p.startRiding(car, true)) return;
            r.riders.add(p.getUUID());
            r.calm = 0;
            r.sound(CityVehicles.TAP.get(), 0.9F, 1.2F);
            if (mine) say(r, "hello", 3, name(r.goal.name));
            else say(r, "friend", 2);
            return;
        }
    }

    private static long share(Ride r, int n) { return r.price / n; }

    public static boolean key(ServerPlayer p, int kind, int arg) {
        for (Ride r : ALL) {
            if (!r.riders.contains(p.getUUID())) continue;
            if (kind == Net.KEY_GO && r.state == State.BOARD) r.go.add(p.getUUID());
            if (kind == Net.KEY_READY && r.state == State.WAITING && arg == r.stage) r.ready.add(p.getUUID());
            if (kind == Net.KEY_SKIP && r.state == State.DRIVE && r.skip.add(p.getUUID())) r.cine(Net.C_BOARD, -1);
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- что говорит водитель
    private static void say(Ride r, String key, int variants, Object... args) {
        Component c = Component.translatable("say.city_vehicles." + key + "." + (1 + r.lv.random.nextInt(variants)), args);
        for (ServerPlayer p : r.players()) Net.say(p, c);
    }

    /** По дороге: про погоду, ночь, чудищ за окном, дальнюю дорогу. */
    private static void chat(Ride r) {
        AABB round = r.car.getBoundingBox().inflate(24, 8, 24);
        if (r.lv.isThundering()) say(r, "thunder", 2);
        else if (r.lv.isRaining()) say(r, "rain", 3);
        else if (!r.lv.getEntitiesOfClass(Monster.class, round, e -> e instanceof Enemy && e.isAlive()).isEmpty()) say(r, "mobs", 3);
        else if (r.lv.isNight() && r.lv.random.nextInt(3) > 0) say(r, "night", 3);
        else if (r.riders.size() > 1 && r.lv.random.nextBoolean()) say(r, "many", 2);
        else if (r.blocks > 1500 && r.lv.random.nextBoolean()) say(r, "far", 2);
        else say(r, "road", 6);
    }

    // ================================================================ ход поездки
    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        var srv = e.getServer();
        int t = now(srv);
        search();
        if (t % 5 == 0) for (var q : QUOTES.entrySet()) {
            ServerPlayer p = srv.getPlayerList().getPlayer(q.getKey());
            if (p != null) check(p, q.getValue());
        }
        if (t % 20 == 0) {
            ASKS.removeIf(a -> a.until < t);
            AFTER.values().removeIf(a -> a.until < t);
            QUOTES.entrySet().removeIf(q -> t - q.getValue().born > 20 * 180 || srv.getPlayerList().getPlayer(q.getKey()) == null);
            SPOTS.values().removeIf(Spot::old);
        }
        for (int i = 0; i < ALL.size(); i++) {
            Ride r = ALL.get(i);
            boolean on;
            try {
                on = tick(r);
            } catch (RuntimeException ex) {
                LogUtils.getLogger().error("CityVehicles: taxi failed", ex);
                rescue(r);
                on = false;
            }
            if (!on) ALL.remove(i--);
        }
    }

    /** Дороги ищутся по одной-две за тик; место подгружается, только пока его смотрят. */
    private static void search() {
        int n = 0;
        for (Spot s : SPOTS.values()) {
            if (s.job.done()) continue;
            if (s.load && (now(s.lv.getServer()) - s.born) % 20 == 0) {
                ChunkPos c = new ChunkPos(s.pos);
                s.lv.getChunkSource().addRegionTicket(LOAD, c, 4, c.toLong());
            }
            s.job.tick();
            if (++n >= 2) break;
        }
    }

    private static void rescue(Ride r) {
        moving = true;
        for (ServerPlayer p : r.players()) {
            Rides.off(p);
            if (r.travelling()) arrive(p, r.lv, r.goal.pos);
        }
        moving = false;
        if (!r.travelling()) refund(r);
        r.cine(Net.C_END, 0);
        if (r.car != null) r.car.discard();
        r.riders.clear();
    }

    private static void next(Ride r, State s) {
        r.state = s;
        r.timer = 0;
    }

    private static boolean tick(Ride r) {
        r.timer++;
        if (r.travelling()) {
            r.riders.removeIf(id -> r.player(id) == null);
            boolean seated = r.state == State.CLOSING || r.state == State.DRIVE || r.state == State.FADING || r.state == State.OPENING;
            if (seated) for (ServerPlayer p : r.players()) if (p.getVehicle() != r.car) {
                r.riders.remove(p.getUUID());
                p.getPersistentData().remove(TAG);
                Net.cine(p, new Net.Cine(Net.C_END, 0, 0, 0, "", 0, 0, 0, 0));
            }
            if (r.riders.isEmpty()) {
                if (r.car != null && !r.car.isRemoved()) r.car.leave();
                return false;
            }
        } else {
            ServerPlayer m = r.player(r.main);
            if (m == null || m.level() != r.lv) return drop(r, "msg.city_vehicles.taxi.gone");
        }
        if (r.state != State.QUEUED && r.state != State.MOVING && r.state != State.SEATING && r.state != State.SKIP && (r.car == null || r.car.isRemoved())) {
            rescue(r);
            return false;
        }
        switch (r.state) {
            case QUEUED -> {
                if (r.timer > 1 && r.timer % 20 != 1) return true;
                int before = 0;
                for (Ride o : ALL) {
                    if (o == r) break;
                    if (o.state == State.QUEUED) before++;
                }
                if (busy() + before >= FLEET) {
                    if (r.timer % 100 == 1) r.tell("msg.city_vehicles.taxi.line", before + 1);
                    return true;
                }
                return begin(r);
            }
            case COMING -> {
                if (r.car.arrived()) {
                    r.car.doors(true);
                    r.car.boarding(true);
                    r.sound(CityVehicles.CAR_OPEN.get(), 1F, 1F);
                    r.sound(CityVehicles.HONK.get(), 0.8F, 1F);
                    r.tell("msg.city_vehicles.taxi.here");
                    next(r, State.BOARD);
                } else if (r.timer > 20 * 60) return drop(r, "msg.city_vehicles.taxi.stuck");
            }
            case BOARD -> { return boarding(r); }
            case CLOSING -> {
                if (r.timer >= 14) {
                    r.stage = Rides.S_DEPART;
                    r.cut = Math.max(r.stop + 5, Math.min(r.stop + AWAY, r.car.track().length() - 7));
                    r.car.go();
                    r.cine(Net.C_STAGE, r.stage);
                    r.cine(Net.C_GO, r.stage);
                    next(r, State.DRIVE);
                }
            }
            case DRIVE -> {
                load(r.lv, List.of(r.car.position(), r.car.track().at(r.car.s() + 24)), r.timer, false);
                if (r.stage == Rides.S_DEPART) load(r.lv, List.of(Vec3.atCenterOf(r.goal.pos)), r.timer, true);     // место готовится, пока едем
                if (r.timer == 34 && r.stage == Rides.S_DEPART) chat(r);
                if (r.skip.size() >= r.riders.size()) {
                    r.cine(Net.C_FADE, 0);
                    next(r, State.SKIP);
                } else if (r.stage == Rides.S_LAST) {
                    if (r.car.arrived()) {
                        r.car.doors(true);
                        r.sound(CityVehicles.CAR_OPEN.get(), 1F, 1F);
                        say(r, r.goal.kind.equals("home") ? "home" : "end", 3);
                        next(r, State.OPENING);
                    }
                } else if (r.car.s() >= r.cut - Math.max(0.2, r.car.speed()) * FADE || r.timer > 20 * 14) {
                    r.cine(Net.C_FADE, 0);
                    next(r, State.FADING);
                }
                if (r.timer > 20 * 60) {
                    rescue(r);
                    return false;
                }
            }
            case FADING -> {
                if (r.timer >= FADE + 2) {
                    r.stage = Rides.S_LAST;
                    next(r, r.far.job.way() == null ? State.SKIP : State.MOVING);          // асфальта у места нет: просто выходим там
                }
            }
            case MOVING -> {
                Asphalt.Way w = r.far.job.way();
                Track t = new Track(w.pts()).axles(TaxiEntity.FRONT, TaxiEntity.REAR);
                double s = Math.max(TaxiEntity.REAR + 0.3, w.stop() - LAST);
                Vec3 a = t.pose(s).pos(), b = t.at(w.stop());
                load(r.lv, List.of(Vec3.atCenterOf(r.goal.pos)), r.timer, true);
                load(r.lv, List.of(a, b), r.timer, false);
                if (r.timer > 16 && ticking(r.lv, a) && ticking(r.lv, b) || r.timer > 200) hop(r, t, w, s, a);
            }
            case SEATING -> {
                if (r.timer >= 4) {
                    moving = true;
                    for (ServerPlayer p : r.players()) if (p.getVehicle() != r.car) p.startRiding(r.car, true);
                    moving = false;
                    r.ready.clear();
                    r.cine(Net.C_STAGE, r.stage);
                    next(r, State.WAITING);
                }
            }
            case WAITING -> {
                load(r.lv, List.of(r.car.position(), r.car.track().at(r.car.s() + 32)), r.timer, false);
                if (r.timer > 3 && r.ready.containsAll(r.riders) || r.timer > 160) {
                    r.car.start(Math.min(TaxiEntity.CRUISE * 0.94, Math.sqrt(2 * BusEntity.DEC * Math.max(0, r.stop - r.car.s())) * 0.9));
                    r.car.stopAt(r.stop);
                    r.cine(Net.C_GO, r.stage);
                    next(r, State.DRIVE);
                }
            }
            case OPENING -> {
                if (r.timer == 20) r.cine(Net.C_FADE, 0);
                if (r.timer >= 20 + FADE) {
                    unload(r, r.car);
                    return false;
                }
            }
            case SKIP -> {
                load(r.lv, List.of(Vec3.atCenterOf(r.goal.pos)), r.timer, true);
                if (r.timer > FADE && ticking(r.lv, Vec3.atCenterOf(r.goal.pos)) || r.timer > 200) {
                    TaxiEntity old = r.car;
                    unload(r, null);
                    if (old != null && !old.isRemoved()) part(r, old, Set.of());
                    return false;
                }
            }
        }
        return true;
    }

    /** Машина появляется дальше по дороге и подъезжает. */
    private static boolean begin(Ride r) {
        Asphalt.Way w = r.near.job.way();
        if (w == null) return drop(r, "msg.city_vehicles.taxi.stuck");
        Track t = new Track(w.pts());
        double s = Math.min(TaxiEntity.REAR + 0.3, w.stop());
        boolean drive = w.stop() - s > 9;
        r.stop = w.stop();
        r.car = TaxiEntity.create(r.lv, t, drive ? s : w.stop(), drive ? Math.min(TaxiEntity.CRUISE * 0.8, Math.sqrt(2 * BusEntity.DEC * (w.stop() - s)) * 0.8) : 0, r.goal.kind.equals("home") ? "" : r.goal.name);
        r.car.mirror(w.left());
        r.car.stopAt(r.stop);
        r.car.appear();
        r.lv.addFreshEntity(r.car);
        r.eta = r.lv.getGameTime() + r.car.hold() + BusEntity.estimate(t, r.car.s(), r.car.speed(), r.stop, TaxiEntity.CRUISE);
        next(r, State.COMING);
        return true;
    }

    private static boolean boarding(Ride r) {
        for (ServerPlayer p : r.players()) if (p.getVehicle() != r.car) {
            r.riders.remove(p.getUUID());
            r.go.remove(p.getUUID());
        }
        r.riders.removeIf(id -> r.player(id) == null);
        if (!r.riders.contains(r.main)) {
            r.calm = 0;
            if (r.timer == 20 * 40) r.tell("msg.city_vehicles.taxi.waiting");
            return r.timer < 20 * 60 || drop(r, "msg.city_vehicles.taxi.late");
        }
        r.calm++;
        int near = 0;
        for (ServerPlayer p : r.lv.players()) if (!r.riders.contains(p.getUUID()) && !p.isSpectator() && p.distanceToSqr(r.car) < 12 * 12) near++;
        int left = (near > 0 && r.car.getPassengers().size() < r.car.seatCount() ? 20 * 10 : 20 * 3) - r.calm;
        if (r.go.containsAll(r.riders)) left = 0;
        if (r.calm % 10 == 1 || left <= 0) for (ServerPlayer p : r.players()) Net.cine(p, new Net.Cine(Net.C_BOARD, r.car.getId(), Math.max(0, (left + 19) / 20), r.stop, r.goal.name, 0, 4, r.go.size(), r.riders.size()));
        if (left > 0) return true;
        split(r);
        r.car.doors(false);
        r.car.boarding(false);
        r.sound(CityVehicles.CAR_CLOSE.get(), 1F, 1F);
        CompoundTag t = new CompoundTag();
        t.putString("dim", r.lv.dimension().location().toString());
        t.putLong("pos", r.goal.pos.asLong());
        for (ServerPlayer p : r.players()) p.getPersistentData().put(TAG, t.copy());
        next(r, State.CLOSING);
        return true;
    }

    /** Поровну: каждый попутчик платит свою часть, она возвращается тому, кто заказал. */
    private static void split(Ride r) {
        ServerPlayer payer = r.player(r.payer);
        if (!r.split || r.pay == Money.FREE || payer == null || r.riders.size() < 2) return;
        long part = share(r, r.riders.size());
        if (part <= 0) return;                                               // один изумруд пополам не делится
        String what = Component.translatable("taxi.city_vehicles.log", name(r.goal.name)).getString();
        for (ServerPlayer p : r.players()) {
            if (p == payer || p.getAbilities().instabuild) continue;
            int how = Money.cash() ? Money.card(p) >= part ? Money.CARD : Money.CASH : Money.EMERALD;
            if (Money.pay(p, how, part, what)) Money.back(payer, r.pay == Money.CARD && Money.card(payer) < 0 ? Money.CASH : r.pay, part, what);
        }
    }

    private static void hop(Ride r, Track t, Asphalt.Way w, double s, Vec3 at) {
        TaxiEntity old = r.car;
        r.stop = w.stop();
        r.car = TaxiEntity.create(r.lv, t, s, 0.3, r.goal.kind.equals("home") ? "" : r.goal.name);
        r.car.mirror(w.left());
        r.car.stopAt(s);                                                     // ждёт, пока у всех прогрузится
        moving = true;
        for (ServerPlayer p : r.players()) {
            if (old != null && old.seatOf(p) >= 0) r.car.reserve(p, old.seatOf(p));
            Rides.off(p);
            p.teleportTo(r.lv, at.x, at.y + 0.4, at.z, r.car.getYRot(), 0);
            p.resetFallDistance();
        }
        moving = false;
        r.lv.addFreshEntity(r.car);
        if (old != null && !old.isRemoved()) part(r, old, r.riders);
        next(r, State.SEATING);
    }

    /** Старая машина: если её кто-то видит, уезжает сама, иначе сразу пропадает. */
    private static void part(Ride r, TaxiEntity old, Set<UUID> riders) {
        for (ServerPlayer p : r.lv.players()) if (!riders.contains(p.getUUID()) && p.distanceToSqr(old) < 96 * 96) {
            old.leave();
            return;
        }
        old.discard();
    }

    private static void unload(Ride r, TaxiEntity car) {
        List<Vec3> taken = new ArrayList<>();
        List<ServerPlayer> all = r.players();
        Asphalt.Way w = r.far.job.way();
        Vec3 door = null, out = null;
        if (car != null) {
            Track.Pose p = car.track().pose(car.s());
            door = p.local(car.side() * (car.wide() + 0.02), 0, -0.45);
            out = p.right().scale(-car.side());
        }
        moving = true;
        for (ServerPlayer p : all) {
            Vec3 at = door == null ? spot(r.lv, r.goal.pos, taken) : Paths.exit(r.lv, door, out, BlockPos.containing(door).above(-2), taken);
            taken.add(at);
            Rides.off(p);
            Vec3 look = Vec3.atCenterOf(r.goal.pos).subtract(at);
            p.teleportTo(r.lv, at.x, at.y, at.z, look.horizontalDistanceSqr() < 1 ? p.getYRot() : (float) Math.toDegrees(Math.atan2(-look.x, look.z)), 0);   // лицом к месту
            p.resetFallDistance();
            p.getPersistentData().remove(TAG);
        }
        moving = false;
        r.cine(Net.C_END, 0);
        for (ServerPlayer p : all) {
            int walk = car == null ? 0 : (int) Math.round(Math.sqrt(p.distanceToSqr(Vec3.atCenterOf(r.goal.pos))));
            if (walk > 8) tell(p, "msg.city_vehicles.taxi.walk", name(r.goal.name), walk);
            else tell(p, "msg.city_vehicles.arrived", name(r.goal.name));
            AFTER.put(p.getUUID(), new After(r.goal.name, r.pay != Money.FREE && p.getUUID().equals(r.payer) ? r.price : 0, r.pay, now(p.server) + 20 * 300, r.driver));
        }
        TaxiData d = TaxiData.get(r.lv.getServer());
        d.trips++;
        d.setDirty();
        r.riders.clear();
        if (car != null) car.leaveLater(46);
    }

    /** Твёрдое свободное место поближе к точке. */
    static Vec3 spot(ServerLevel lv, BlockPos c, List<Vec3> taken) {
        Vec3 want = Vec3.atBottomCenterOf(c), best = null;
        double miss = 1e9;
        for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) for (int dy = 4; dy >= -4; dy--) {
            BlockPos p = c.offset(dx, dy, dz);
            if (!lv.isLoaded(p)) continue;
            BlockState under = lv.getBlockState(p.below());
            VoxelShape s = under.getCollisionShape(lv, p.below());
            if (s.isEmpty() || !under.getFluidState().isEmpty() || !lv.getFluidState(p).isEmpty() || under.is(BlockTags.CAMPFIRES) || under.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK) || under.is(net.minecraft.world.level.block.Blocks.CACTUS)
                    || lv.getBlockState(p).is(BlockTags.FIRE)) continue;
            Vec3 at = new Vec3(p.getX() + 0.5, p.getY() - 1 + s.max(Direction.Axis.Y), p.getZ() + 0.5);
            double d = at.distanceToSqr(want) + Math.abs(dy) * 2;
            if (d >= miss || taken.stream().anyMatch(t -> t.distanceToSqr(at) < 0.8)) continue;
            if (!lv.noCollision(new AABB(at.x - 0.31, at.y + 0.01, at.z - 0.31, at.x + 0.31, at.y + 1.85, at.z + 0.31))) continue;
            miss = d;
            best = at;
        }
        return best != null ? best : Vec3.atBottomCenterOf(c.atY(lv.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.getX(), c.getZ())));
    }

    private static void arrive(ServerPlayer p, ServerLevel lv, BlockPos pos) {
        p.getPersistentData().remove(TAG);
        lv.getChunk(pos);
        Vec3 at = spot(lv, pos, List.of());
        p.teleportTo(lv, at.x, at.y, at.z, p.getYRot(), 0);
        p.resetFallDistance();
    }

    private static boolean ticking(ServerLevel lv, Vec3 p) { return lv.isPositionEntityTicking(BlockPos.containing(p)); }

    private static void load(ServerLevel lv, List<Vec3> at, int timer, boolean wide) {
        if (timer % 20 != 1) return;
        for (Vec3 v : at) {
            ChunkPos c = new ChunkPos(BlockPos.containing(v));
            lv.getChunkSource().addRegionTicket(LOAD, c, wide ? 5 : 3, c.toLong());
        }
    }

    // ================================================================ оценка
    public static void rate(ServerPlayer p, int stars, int tip, int pay) {
        After a = AFTER.remove(p.getUUID());
        if (a == null) return;
        if (stars >= 1 && stars <= 5) TaxiData.get(p.server).vote(a.driver, stars);
        long sum = tip(a, tip);
        if (sum > 0 && !p.getAbilities().instabuild && !Money.pay(p, Money.cash() ? pay : Money.EMERALD, sum, Component.translatable("taxi.city_vehicles.tip").getString())) {
            LAST_ERROR.put(p.getUUID(), "poor");
            return;
        }
        Net.say(p, Component.translatable("say.city_vehicles." + (sum > 0 ? "tip" : stars >= 4 || stars == 0 ? "bye" : "sorry") + "." + (1 + p.getRandom().nextInt(2))));
    }

    /** Чаевые: около 10% или 20%, но вторая сумма всегда больше первой. */
    private static long tip(After a, int kind) {
        if (kind <= 0 || kind > 2 || a.price <= 0) return 0;
        if (!Money.cash()) return kind;
        long small = Math.max(25, Math.round(a.price * 0.1 / 25) * 25);
        return kind == 1 ? small : Math.max(small + 25, Math.round(a.price * 0.2 / 25) * 25);
    }

    // ================================================================ для телефона
    /** Всё, что показывает приложение. */
    public static CompoundTag state(ServerPlayer p) {
        UUID me = p.getUUID();
        TaxiData d = TaxiData.get(p.server);
        CompoundTag t = new CompoundTag();
        ResourceKey<Level> dim = p.level().dimension();
        BlockPos bed = p.getRespawnPosition();
        t.putInt("home", bed == null ? -1 : p.getRespawnDimension() != dim ? -2 : dist(p, bed));
        net.minecraft.nbt.ListTag places = new net.minecraft.nbt.ListTag(), stops = new net.minecraft.nbt.ListTag(), friends = new net.minecraft.nbt.ListTag(), asks = new net.minecraft.nbt.ListTag();
        for (TaxiData.Place q : d.places()) {
            boolean mine = q.owner.equals(me);
            if (!mine && !q.shared) continue;
            CompoundTag c = new CompoundTag();
            c.putInt("id", q.id);
            c.putString("name", q.name);
            c.putInt("icon", q.icon);
            c.putString("by", q.by);
            c.putBoolean("mine", mine);
            c.putBoolean("edit", (mine || p.hasPermissions(2)) && !q.sign);
            c.putBoolean("shared", q.shared);
            c.putBoolean("sign", q.sign);
            c.putInt("far", q.dim == dim ? dist(p, q.pos) : -2);
            c.putInt("road", q.road);
            places.add(c);
        }
        for (Network.Stop s : Network.get(p.server).stops()) {
            if (s.dim != dim || s.metro || stops.size() >= 100) continue;
            CompoundTag c = new CompoundTag();
            c.putInt("id", s.id);
            c.putString("name", s.name);
            c.putInt("color", CityVehicles.color(s.color));
            c.putInt("far", dist(p, s.pos));
            stops.add(c);
        }
        for (ServerPlayer f : p.server.getPlayerList().getPlayers()) {
            if (f == p || friends.size() >= 60) continue;
            CompoundTag c = new CompoundTag();
            c.putString("id", f.getUUID().toString());
            c.putString("name", f.getGameProfile().getName());
            c.putBoolean("here", f.level() == p.level());
            for (Ask a : ASKS) if (a.from.equals(me) && a.to.equals(f.getUUID())) c.putInt(a.fetch ? "fetch" : "visit", a.yes[0] ? 2 : 1);
            friends.add(c);
        }
        for (Ask a : ASKS) if (a.to.equals(me) && !a.yes[0]) {
            ServerPlayer f = p.server.getPlayerList().getPlayer(a.from);
            if (f == null) continue;
            CompoundTag c = new CompoundTag();
            c.putString("id", a.from.toString());
            c.putString("name", f.getGameProfile().getName());
            c.putBoolean("fetch", a.fetch);
            asks.add(c);
        }
        t.put("places", places);
        t.put("stops", stops);
        t.put("friends", friends);
        t.put("asks", asks);
        t.putLong("wallet", Money.wallet(p));
        t.putLong("card", Money.card(p));
        t.putBoolean("cash", Money.cash());
        t.putBoolean("free", p.getAbilities().instabuild);
        t.putBoolean("marked", d.marked());
        t.putInt("max", TaxiData.MINE);
        String err = LAST_ERROR.remove(me);
        if (err != null) t.putString("err", err);
        Quote q = QUOTES.get(me);
        if (q != null) {
            check(p, q);
            CompoundTag c = new CompoundTag();
            c.putString("kind", q.goal.kind);
            c.putString("id", q.goal.id);
            c.putString("name", q.goal.name);
            c.putInt("blocks", q.blocks);
            c.putLong("price", q.price);
            c.putInt("near", q.near == null ? NONE : q.near.walk());
            c.putInt("far", q.far == null ? NONE : q.far.walk());
            c.putString("bad", q.bad);
            c.putInt("wait", Math.max(0, busy() - FLEET + 1));
            t.put("quote", c);
        }
        Spot here = HERE.get(me);
        if (here != null) t.putInt("here", here.walk());
        Ride r = of(me);
        if (r != null) {
            CompoundTag c = new CompoundTag();
            c.putString("st", switch (r.state) { case QUEUED -> "queue"; case COMING -> "coming"; case BOARD -> "here"; default -> "go"; });
            c.putString("name", r.goal.name);
            c.putInt("eta", r.state == State.COMING ? (int) Math.max(0, (r.eta - r.lv.getGameTime() + 19) / 20) : 0);
            c.putLong("price", r.price);
            c.putBoolean("payer", r.payer.equals(me));
            c.putBoolean("main", r.main.equals(me));
            c.putInt("riders", r.riders.size());
            c.putInt("driver", r.driver);
            c.putInt("stars", d.rating(r.driver));
            ServerPlayer m = r.player(r.main);
            c.putString("who", m == null ? "" : m.getGameProfile().getName());
            if (r.car != null && m == p) c.putInt("dist", (int) Math.sqrt(p.distanceToSqr(r.car)));
            t.put("ride", c);
        }
        After a = AFTER.get(me);
        if (a != null) {
            CompoundTag c = new CompoundTag();
            c.putString("name", a.name);
            c.putInt("driver", a.driver);
            c.putLong("tip1", tip(a, 1));
            c.putLong("tip2", tip(a, 2));
            t.put("after", c);
        }
        return t;
    }

    private static final Map<UUID, Spot> HERE = new HashMap<>();

    private static int dist(ServerPlayer p, BlockPos b) { return (int) Math.round(Math.sqrt(p.blockPosition().distSqr(b))); }

    /** Просьбы из телефона и от таблички. Клиенту не верим: всё проверяется здесь. */
    public static void act(ServerPlayer p, CompoundTag t) {
        TaxiData d = TaxiData.get(p.server);
        String id = t.getString("id");
        switch (t.getString("a")) {
            case "quote" -> quote(p, t.getString("kind"), id);
            case "unquote" -> QUOTES.remove(p.getUUID());
            case "order" -> order(p, t.getInt("pay"), t.getBoolean("split"));
            case "cancel" -> cancel(p);
            case "ask" -> ask(p, id, t.getBoolean("fetch"));
            case "yes", "no" -> {
                UUID u = uuid(id);
                if (u != null) answer(p, u, t.getString("a").equals("yes"));
            }
            case "rate" -> rate(p, t.getInt("stars"), t.getInt("tip"), t.getInt("pay"));
            case "here" -> {
                d.guess(p.serverLevel(), Network.get(p.server));
                HERE.put(p.getUUID(), spot(p.serverLevel(), p.blockPosition(), null, false));
            }
            case "add" -> {
                String n = Network.clean(t.getString("name"));
                if (n.isEmpty() || n.startsWith("@")) return;
                TaxiData.Place q = d.add(p.getUUID(), p.getGameProfile().getName(), p.serverLevel(), p.blockPosition(), false, n, t.getInt("icon"), t.getBoolean("shared"));
                if (q == null) LAST_ERROR.put(p.getUUID(), "full");
                else {
                    Spot s = HERE.get(p.getUUID());
                    if (s != null && s.job.done() && s.pos.distSqr(q.pos) < 9) q.road = s.walk();
                }
            }
            case "edit", "delete" -> {
                TaxiData.Place q = d.place(number(id));
                if (q == null || q.sign || !q.owner.equals(p.getUUID()) && !p.hasPermissions(2)) return;
                if (t.getString("a").equals("delete")) {
                    d.remove(q.id);
                    return;
                }
                String n = Network.clean(t.getString("name"));
                if (!n.isEmpty() && !n.startsWith("@")) q.name = n;
                q.icon = Math.floorMod(t.getInt("icon"), TaxiData.ICONS);
                if (q.owner.equals(p.getUUID()) || !t.getBoolean("shared")) q.shared = t.getBoolean("shared");
                d.setDirty();
            }
            case "sign" -> com.cityvehicles.block.PlaceSignBlock.edit(p, BlockPos.of(t.getLong("pos")), t.getString("name"), t.getInt("icon"));
            default -> { }
        }
    }

    // ================================================================ события
    @SubscribeEvent
    public static void commands(net.neoforged.neoforge.event.RegisterCommandsEvent e) {
        var taxi = net.minecraft.commands.Commands.literal("taxi");
        for (boolean yes : new boolean[]{true, false}) taxi.then(net.minecraft.commands.Commands.literal(yes ? "yes" : "no").then(net.minecraft.commands.Commands.argument("player", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException(), f = c.getSource().getServer().getPlayerList().getPlayerByName(com.mojang.brigadier.arguments.StringArgumentType.getString(c, "player"));
            if (f != null) answer(p, f.getUUID(), yes);
            return 1;
        })));
        e.getDispatcher().register(net.minecraft.commands.Commands.literal("city_vehicles").then(taxi));
    }

    @SubscribeEvent
    public static void mount(EntityMountEvent e) {
        if (e.isMounting() || moving || e.getLevel().isClientSide || !(e.getEntityBeingMounted() instanceof TaxiEntity b) || !(e.getEntityMounting() instanceof ServerPlayer p)) return;
        if (!p.isAlive() || p.hasDisconnected() || b.isRemoved()) return;
        for (Ride r : ALL) if (r.car == b && r.travelling() && r.riders.contains(p.getUUID())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void hurt(LivingIncomingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        for (Ride r : ALL) if (r.travelling() && r.riders.contains(p.getUUID())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void out(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        UUID me = p.getUUID();
        QUOTES.remove(me);
        HERE.remove(me);
        LAST_ERROR.remove(me);
        Net.forget(me);
        ASKS.removeIf(a -> a.from.equals(me) || a.to.equals(me));
        for (Ride r : List.copyOf(ALL)) {
            if (!r.travelling() && r.main.equals(me)) {                      // ждать уже некого
                drop(r, "msg.city_vehicles.taxi.gone");
                ALL.remove(r);
            }
            if (!r.riders.contains(me)) continue;
            moving = true;
            Rides.off(p);
            moving = false;
        }
    }

    @SubscribeEvent
    public static void in(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        TaxiData.get(p.server).settle(p);
        if (!p.getPersistentData().contains(TAG)) return;
        CompoundTag t = p.getPersistentData().getCompound(TAG);
        ResourceLocation id = ResourceLocation.tryParse(t.getString("dim"));
        ServerLevel lv = id == null ? null : p.server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (lv == null) p.getPersistentData().remove(TAG);
        else arrive(p, lv, BlockPos.of(t.getLong("pos")));
    }

    /** Мир закрывают, а такси ещё не выехало: деньги назад. */
    @SubscribeEvent
    public static void stopping(ServerStoppingEvent e) { for (Ride r : ALL) if (!r.travelling()) refund(r); }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        ALL.clear();
        QUOTES.clear();
        SPOTS.clear();
        ASKS.clear();
        ASKED.clear();
        AFTER.clear();
        HERE.clear();
        LAST_ERROR.clear();
        moving = false;
    }

    /** Для проверок. */
    public static String debug() {
        StringBuilder b = new StringBuilder();
        for (Ride r : ALL) b.append(r.state).append(' ').append(r.stage).append(" t ").append(r.timer).append(" riders ").append(r.riders.size()).append(r.car == null ? "" : String.format(java.util.Locale.ROOT, " s %.1f v %.2f stop %.1f;", r.car.s(), r.car.speed(), r.stop));
        return b.toString();
    }

    private Taxis() {}
}
