package com.marshrut.ride;

import com.marshrut.Marshrut;
import com.marshrut.block.StopSignBlockEntity;
import com.marshrut.entity.BusEntity;
import com.marshrut.entity.BusSolid;
import com.marshrut.entity.TrainEntity;
import com.marshrut.rail.RailData;
import com.marshrut.rail.Rails;
import com.marshrut.item.TicketData;
import com.marshrut.item.TicketItem;
import com.marshrut.net.Net;
import com.marshrut.world.Network;
import com.marshrut.world.Paths;
import com.marshrut.world.Track;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Поездки. Короткий путь автобус едет целиком. Длинный — тремя участками: отъезд, кусочек дороги, приезд; между ними экран
 * темнеет, а пассажиры пересаживаются в такой же автобус дальше по дороге. Поэтому тысяча блоков — это двадцать секунд,
 * и всю дорогу загружать не надо.
 */
public final class Rides {
    /** До такой длины едем без затемнений. */
    private static final double WHOLE = 150, CUT = 58, MID = 48, LAST = 56;
    private static final int FADE = 12;
    public static final int S_WHOLE = 0, S_DEPART = 1, S_MID = 2, S_LAST = 3;
    private static final String TAG = "marshrut_ride";
    private static final TicketType<Long> LOAD = TicketType.create("marshrut", Long::compareTo, 100);

    private enum State { QUEUED, COMING, BOARD, CLOSING, DRIVE, FADING, MOVING, SEATING, WAITING, OPENING, SKIP }

    private static final List<Ride> ALL = new ArrayList<>();
    /** true — пассажиров пересаживаем мы сами, а не игрок нажал Shift. */
    private static boolean moving;

    /** Уезжающие пустые автобусы и время, после которого их точно не должно быть. */
    private static final Map<BusEntity, Long> GHOSTS = new java.util.HashMap<>();

    static Set<BusEntity> ghosts() { return GHOSTS.keySet(); }

    /** Игрок сейчас едет на автобусе. */
    static boolean riding(UUID id) {
        for (Ride r : ALL) if (r.riders.containsKey(id)) return true;
        return false;
    }

    public static void ghost(BusEntity b) { GHOSTS.put(b, b.level().getGameTime() + 20 * 20); }

    /** Без зрителей мир вокруг замирает, и пустой автобус ждал бы там игрока, чтобы поехать следом. Поэтому сразу убираем. */
    private static void sweep() {
        GHOSTS.entrySet().removeIf(g -> {
            BusEntity b = g.getKey();
            if (b.isRemoved()) return true;
            boolean seen = b.level().players().stream().anyMatch(p -> p.distanceToSqr(b) < 128 * 128);
            if (seen && b.level().getGameTime() < g.getValue()) return false;
            b.discard();
            return true;
        });
    }

    private static final class Ride {
        final ServerLevel lv;
        final Network.Stop from, to;
        List<Vec3> road = List.of();
        double length;
        int number = 1, color;
        State state = State.QUEUED;
        BusEntity bus;
        int timer, stage, calm;
        double stop, cut;
        /** Пассажиры и билеты, по которым они сели. */
        final Map<UUID, ItemStack> riders = new LinkedHashMap<>();
        final Set<UUID> go = new HashSet<>(), skip = new HashSet<>(), ready = new HashSet<>();
        Track next;
        double nextS, nextStop;
        boolean extended;
        /** Поезд метро: номер и цвет — у линии, а подъехал он, может быть, с другой стороны. */
        final boolean metro;
        Track turn;
        double turnAt;
        /** Кто где сидел при пересадке: вагон и кресло. */
        final Map<UUID, int[]> seats = new HashMap<>();

        Ride(ServerLevel lv, Network.Stop from, Network.Stop to) {
            this.lv = lv;
            this.from = from;
            this.to = to;
            metro = from.metro;
        }

        /** Игрок сидит в этом автобусе или в любом вагоне этого поезда. */
        boolean holds(ServerPlayer p) { return bus != null && p.getVehicle() instanceof BusEntity b && b.lead() == bus; }
        /** Подпись: у метро свои слова. */
        String key(String s) { return "msg.marshrut." + (metro ? "train." : "bus.") + s; }

        boolean atStop() { return state == State.COMING || state == State.BOARD || state == State.CLOSING; }
        boolean travelling() { return state.ordinal() >= State.CLOSING.ordinal(); }

        List<ServerPlayer> players() {
            List<ServerPlayer> o = new ArrayList<>();
            for (UUID id : riders.keySet()) {
                ServerPlayer p = lv.getServer().getPlayerList().getPlayer(id);
                if (p != null) o.add(p);
            }
            return o;
        }

        void cine(int kind, int a) {
            for (ServerPlayer p : players()) Net.cine(p, new Net.Cine(kind, bus == null ? 0 : bus.getId(), a, stop, to.name, number, color, skip.size(), riders.size()));
        }

        void sound(SoundEvent e, float vol, float pitch) {
            if (bus != null) lv.playSound(null, bus.getX(), bus.getY() + 1, bus.getZ(), e, SoundSource.NEUTRAL, vol, pitch);
        }
    }

    /** Сколько секунд займёт поездка. */
    public static int seconds(double len) { return (int) Math.round(len <= WHOLE ? len / 9 + 5 : 22); }

    // ================================================================ вызов и посадка
    /** Вызвать автобус; если он уже едет или стоит — ничего не меняется. */
    public static void call(ServerPlayer p, int from, int to) {
        for (Ride r : ALL) if (r.from.id == from && r.to.id == to && !r.travelling()) {
            tell(p, r.key(r.state == State.BOARD ? "here" : "coming"));
            return;
        }
        Network net = Network.get(p.server);
        Network.Stop a = net.stop(from), b = net.stop(to);
        ServerLevel lv = a == null || b == null || a.dim != b.dim ? null : p.server.getLevel(a.dim);
        if (lv == null) return;
        Ride made = new Ride(lv, a, b);
        boolean busy = made.metro ? busyLine(made) : fleet() < 0;
        ALL.add(made);
        tell(p, made.key(busy ? "busy" : "coming"));
    }

    /** На линии ездит один поезд за раз, а всего поездов на сервере не больше четырёх. */
    private static boolean busyLine(Ride r) {
        int n = 0;
        for (Ride o : ALL) if (o != r && o.metro && o.state != State.QUEUED) {
            n++;
            if (o.lv == r.lv && o.from.number == r.from.number) return true;
        }
        for (BusEntity b : GHOSTS.keySet()) if (!b.isRemoved() && b.metro()) {
            n++;
            if (b.level() == r.lv && b.number() == r.from.number) return true;
        }
        return n >= MAX_TRAINS;
    }

    public static final int MAX_TRAINS = 4;

    /** Случайный цвет из свободных; −1 — все автобусы заняты. Уезжающий пустой автобус свой цвет ещё держит. */
    private static int fleet() {
        List<Integer> free = new ArrayList<>();
        for (int c : Marshrut.FLEET) {
            boolean used = false;
            for (Ride r : ALL) used |= !r.metro && r.state != State.QUEUED && r.color == c;
            for (BusEntity b : GHOSTS.keySet()) used |= !b.isRemoved() && !b.taxi() && !b.metro() && b.color() == c;
            if (!used) free.add(c);
        }
        return free.isEmpty() ? -1 : free.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(free.size()));
    }

    /** Ждём свободный автобус или свободное место у знака. Очередь по порядку; если с билетом никого рядом нет целую минуту, вызов снимается. */
    private static boolean queue(Ride r, boolean busy) {
        if (r.timer % 20 != 1) return true;
        int before = 1;
        for (Ride o : ALL) {
            if (o == r) break;
            if (o.state == State.QUEUED && o.metro == r.metro) before++;
        }
        boolean waits = false;
        for (ServerPlayer p : r.lv.players()) {
            if (p.distanceToSqr(Vec3.atCenterOf(r.from.pos)) > 48 * 48 || ticket(p, r).isEmpty()) continue;
            waits = true;
            if (busy && !p.isPassenger()) tell(p, r.key("queue"), before);
        }
        r.calm = waits ? 0 : r.calm + 1;
        return r.calm < 60;
    }

    private static void tell(ServerPlayer p, String key, Object... args) { p.displayClientMessage(Component.translatable(key, args), true); }

    public static void callByTicket(ServerPlayer p, ItemStack s, StopSignBlockEntity be) {
        TicketData d = TicketItem.data(s);
        if (d == null) return;
        Network net = Network.get(p.server);
        if (net.stop(d.to()) == null || net.stop(d.from()) == null || !net.reach(d.from()).containsKey(d.to())) tell(p, "msg.marshrut.ticket.gone");
        else if (d.from() != be.stopId()) tell(p, "msg.marshrut.ticket.other", net.stop(d.from()).name);
        else call(p, d.from(), d.to());
    }

    private static boolean fits(ItemStack s, Ride r) {
        TicketData d = s.getItem() instanceof TicketItem ? TicketItem.data(s) : null;
        return d != null && d.from() == r.from.id && d.to() == r.to.id;
    }

    private static ItemStack ticket(ServerPlayer p, Ride r) {
        if (fits(p.getMainHandItem(), r)) return p.getMainHandItem();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (fits(p.getInventory().getItem(i), r)) return p.getInventory().getItem(i);
        return ItemStack.EMPTY;
    }

    /** @param seat место; −1 — любое свободное */
    public static void board(ServerPlayer p, BusEntity bus, int seat) {
        for (Ride r : ALL) {
            if (r.bus != bus.lead() || r.state != State.BOARD || p.isPassenger()) continue;
            if (p.distanceToSqr(bus) > 100) return;
            ItemStack t = ticket(p, r);
            if (t.isEmpty()) {
                tell(p, r.key("ticket"), r.to.name);
                return;
            }
            if (seat < 0) for (BusEntity c : bus.cars()) if (bus.getPassengers().size() >= bus.seatCount()) bus = c;     // этот вагон полный — в другой
            if (bus.getPassengers().size() >= bus.seatCount()) {
                tell(p, r.key("full"));
                return;
            }
            if (seat >= 0 && (seat >= bus.seatCount() || bus.taken(seat))) {
                tell(p, "msg.marshrut.bus.taken");
                return;
            }
            bus.reserve(p, seat);
            if (!p.startRiding(bus, true)) return;
            r.riders.put(p.getUUID(), t.split(1));
            r.calm = 0;
            r.sound(Marshrut.TAP.get(), 0.9F, 1.4F);
            return;
        }
    }

    public static void key(ServerPlayer p, int kind, int arg) {
        if (kind != Net.KEY_SEAT && Taxis.key(p, kind, arg)) return;
        if (kind == Net.KEY_SEAT) {
            BusEntity b = p.isSpectator() || arg < 0 ? null : BusSolid.around(p);
            if (b != null) board(p, b, arg);
            return;
        }
        for (Ride r : ALL) {
            if (!r.riders.containsKey(p.getUUID())) continue;
            if (kind == Net.KEY_GO && r.state == State.BOARD) r.go.add(p.getUUID());
            if (kind == Net.KEY_READY && r.state == State.WAITING && arg == r.stage) r.ready.add(p.getUUID());
            if (kind == Net.KEY_SKIP && r.state == State.DRIVE && r.skip.add(p.getUUID())) r.cine(Net.C_BOARD, -1);
        }
    }

    // ================================================================ ход поездки
    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        Rails.tick(e.getServer());
        if (!GHOSTS.isEmpty()) sweep();
        for (int i = 0; i < ALL.size(); i++) {
            Ride r = ALL.get(i);
            boolean on;
            try {
                on = tick(r);
            } catch (RuntimeException ex) {                                  // поездка не должна ронять сервер: пассажиров высаживаем на месте
                LogUtils.getLogger().error("Marshrut: ride failed", ex);
                rescue(r);
                on = false;
            }
            if (!on) {
                eta(r, 0);
                ALL.remove(i--);
            }
        }
    }

    private static void rescue(Ride r) {
        moving = true;
        for (ServerPlayer p : r.players()) {
            off(p);
            arrive(p, r.lv, r.to);
        }
        moving = false;
        r.cine(Net.C_END, 0);
        if (r.bus != null) r.bus.discard();
        r.riders.clear();
    }

    private static boolean tick(Ride r) {
        r.timer++;
        if (r.travelling()) {
            r.riders.keySet().removeIf(id -> r.lv.getServer().getPlayerList().getPlayer(id) == null);
            boolean seated = r.state == State.CLOSING || r.state == State.DRIVE || r.state == State.FADING || r.state == State.OPENING;
            if (seated) for (ServerPlayer p : r.players()) if (!r.holds(p)) {               // умер, забрали командой и так далее
                r.riders.remove(p.getUUID());
                p.getPersistentData().remove(TAG);
                Net.cine(p, new Net.Cine(Net.C_END, 0, 0, 0, "", 1, 0, 0, 0));
            }
            if (r.riders.isEmpty()) {
                if (r.bus != null && !r.bus.isRemoved()) r.bus.leave();
                return false;
            }
        }
        if (r.state != State.QUEUED && r.state != State.MOVING && r.state != State.SEATING && r.state != State.SKIP && (r.bus == null || r.bus.isRemoved())) {
            if (!r.riders.isEmpty()) rescue(r);
            return false;
        }
        switch (r.state) {
            case QUEUED -> {
                for (Ride o : ALL) if (o != r && o.lv == r.lv && (o.from.id == r.from.id && o.atStop() || o.state == State.OPENING && o.to.id == r.from.id)) return queue(r, false);
                if (r.metro) {
                    if (busyLine(r)) return queue(r, true);
                    Rails.lines(r.lv.getServer());
                    r.color = r.from.color;
                } else {
                    int c = fleet();
                    if (c < 0) return queue(r, true);
                    r.color = c;
                }
                if (r.timer > 20) for (ServerPlayer p : r.lv.players()) if (p.distanceToSqr(Vec3.atCenterOf(r.from.pos)) < 48 * 48 && !ticket(p, r).isEmpty()) tell(p, r.key("coming"));
                r.calm = 0;
                return r.metro ? beginMetro(r) : begin(r);
            }
            case COMING -> {
                if (r.bus.arrived()) {
                    if (r.turn != null) {                                    // конечная: дальше поедет в другую сторону
                        TrainEntity t = ((TrainEntity) r.bus).turned(r.lv, r.turn, r.turnAt);
                        r.bus.discard();
                        r.bus = t;
                        r.stop = r.turnAt;
                        t.stopAt(r.stop);
                        t.spawn(r.lv);
                        t.mirror(left(t.poseAt(t.s()), r.from));
                        r.turn = null;
                        r.timer = 0;
                        return true;
                    }
                    r.bus.doors(true);
                    r.bus.boarding(true);
                    r.sound(r.metro ? Marshrut.SLIDE_OPEN.get() : Marshrut.DOOR_OPEN.get(), 1F, 1F);
                    r.sound(r.metro ? Marshrut.CHIME.get() : Marshrut.DING.get(), 1F, 1F);
                    eta(r, 0);
                    next(r, State.BOARD);
                } else if (r.timer > 20 * 90) return drop(r);
            }
            case BOARD -> { return boardTick(r); }
            case CLOSING -> {
                if (r.timer >= 18) {
                    r.stage = r.length <= WHOLE ? S_WHOLE : S_DEPART;
                    if (r.stage == S_WHOLE) {
                        r.stop = r.stop + r.length;
                        r.bus.stopAt(r.stop);
                    } else {
                        r.cut = r.stop + CUT;
                        r.bus.go();
                    }
                    r.cine(Net.C_STAGE, r.stage);
                    r.cine(Net.C_GO, r.stage);
                    next(r, State.DRIVE);
                }
            }
            case DRIVE -> {
                load(r.lv, List.of(r.bus.position(), r.bus.track().at(r.bus.s() + 24)), r.timer);
                if (r.skip.size() >= r.riders.size()) {
                    r.cine(Net.C_FADE, 0);
                    next(r, State.SKIP);
                } else if (r.stage == S_WHOLE || r.stage == S_LAST) {
                    if (!r.extended && r.stop - r.bus.s() < 40) extend(r);
                    if (r.bus.arrived()) {
                        r.bus.doors(true);
                        r.sound(r.metro ? Marshrut.SLIDE_OPEN.get() : Marshrut.DOOR_OPEN.get(), 1F, 1F);
                        r.sound(r.metro ? Marshrut.CHIME.get() : Marshrut.DING.get(), 1F, 1F);
                        next(r, State.OPENING);
                    }
                } else if (r.bus.s() >= r.cut - BusEntity.CRUISE * FADE) {
                    r.cine(Net.C_FADE, 0);
                    next(r, State.FADING);
                }
                if (r.timer > 20 * 120) {
                    rescue(r);
                    return false;
                }
            }
            case FADING -> {
                if (r.timer >= FADE + 2) {
                    r.stage = r.stage == S_DEPART && r.length > CUT + MID + LAST + 30 ? S_MID : S_LAST;
                    window(r);
                    next(r, State.MOVING);
                }
            }
            case MOVING -> {
                Vec3 a = r.next.pose(r.nextS).pos(), b = r.next.at(r.nextS + 40);
                load(r.lv, List.of(a, b), r.timer);
                if (r.timer > 2 && ticking(r.lv, a) && ticking(r.lv, b) || r.timer > 200) hop(r, a);
            }
            case SEATING -> {
                if (r.timer >= 4) {
                    moving = true;
                    for (ServerPlayer p : r.players()) if (!r.holds(p)) {
                        int[] at = r.seats.getOrDefault(p.getUUID(), new int[]{0, -1});
                        List<BusEntity> cars = r.bus.cars();
                        p.startRiding(cars.get(Math.min(at[0], cars.size() - 1)), true);
                    }
                    moving = false;
                    r.ready.clear();
                    r.cine(Net.C_STAGE, r.stage);
                    next(r, State.WAITING);
                }
            }
            case WAITING -> {
                load(r.lv, List.of(r.bus.position(), r.bus.track().at(r.bus.s() + 32)), r.timer);
                if (r.timer > 3 && r.ready.containsAll(r.riders.keySet()) || r.timer > 160) {
                    r.bus.start(BusEntity.CRUISE * 0.94);
                    if (r.stage == S_LAST) {
                        r.bus.stopAt(r.stop);
                        extend(r);
                    }
                    r.cine(Net.C_GO, r.stage);
                    next(r, State.DRIVE);
                }
            }
            case OPENING -> {
                if (r.timer == 22) r.cine(Net.C_FADE, 0);
                if (r.timer >= 22 + FADE) {
                    unload(r, r.bus);
                    return false;
                }
            }
            case SKIP -> {
                Vec3 sign = Vec3.atBottomCenterOf(r.to.pos);
                load(r.lv, List.of(sign), r.timer);
                if (r.timer > FADE && ticking(r.lv, sign) || r.timer > 200) {
                    BusEntity old = r.bus;
                    Set<UUID> all = Set.copyOf(r.riders.keySet());
                    r.bus = null;
                    unload(r, null);
                    part(r, old, all);
                    return false;
                }
            }
        }
        return true;
    }

    private static void next(Ride r, State s) {
        r.state = s;
        r.timer = 0;
    }

    /** Никто не дождался или дорога не сложилась: автобус уезжает, билеты остаются. */
    private static boolean drop(Ride r) {
        for (ServerPlayer p : r.players()) back(p, r);
        r.riders.clear();
        if (r.bus != null && !r.bus.isRemoved()) r.bus.leave();
        return false;
    }

    private static void back(ServerPlayer p, Ride r) {
        ItemStack t = r.riders.remove(p.getUUID());
        if (p.hasInfiniteMaterials() && !ticket(p, r).isEmpty()) return;       // в творческом билет и не тратился
        if (t != null && !t.isEmpty() && !p.getInventory().add(t)) p.drop(t, false);
    }

    private static Vec3 flat(Vec3 a, Vec3 b) {
        Vec3 d = new Vec3(b.x - a.x, 0, b.z - a.z);
        return d.lengthSqr() < 1e-8 ? new Vec3(0, 0, 1) : d.normalize();
    }

    /** Знак остановки слева по ходу автобуса. */
    private static boolean left(Track.Pose p, Network.Stop s) {
        Vec3 r = p.right();
        return (s.pos.getX() + 0.5 - p.pos().x) * r.x + (s.pos.getZ() + 0.5 - p.pos().z) * r.z < 0;
    }

    /** Автобус появляется дальше по дороге и подъезжает; если места нет — сразу у остановки. */
    private static boolean begin(Ride r) {
        Network net = Network.get(r.lv.getServer());
        List<Network.Leg> way = net.stop(r.from.id) == null ? null : net.reach(r.from.id).get(r.to.id);
        if (way == null || !r.lv.isLoaded(r.from.pos)) return false;
        r.road = Network.join(way);
        r.length = Paths.length(r.road);
        r.number = way.get(0).route().number;
        Vec3 p0 = r.road.get(0), dir = flat(p0, r.road.get(Math.min(3, r.road.size() - 1)));
        List<Vec3> in = new ArrayList<>();
        for (List<Vec3> a : net.arriving(r.from.id)) {                       // красивее всего — по записанной дороге
            int n = a.size();
            Vec3 end = a.get(n - 1), d = flat(a.get(Math.max(0, n - 4)), end);
            if (d.dot(dir) < 0.6 || end.distanceTo(p0) > 3) continue;
            List<Vec3> tail = new ArrayList<>(a.subList(Math.max(0, n - 40), n - 1));
            if (tail.size() > in.size() && tail.stream().allMatch(v -> r.lv.isLoaded(BlockPos.containing(v)))) in = tail;
        }
        if (in.size() < 14) {
            in = Paths.ahead(r.lv, p0, dir.scale(-1), 34);
            Collections.reverse(in);
        }
        boolean drive = in.size() >= 12;
        List<Vec3> pts = drive ? concat(in, r.road) : new ArrayList<>(r.road);
        if (r.length > WHOLE) pts = pts.subList(0, Math.min(pts.size(), (drive ? in.size() : 0) + (int) CUT + 30));
        if (drive) pts = joint(pts, in.size());
        double lead = drive ? Paths.length(pts.subList(0, in.size() + 1)) : 0;
        Track t = new Track(pts);
        r.stop = lead - Track.DOOR;
        double s = drive ? Track.REAR + 0.5 : r.stop;
        r.bus = BusEntity.create(r.lv, t, s, drive ? BusEntity.CRUISE * 0.9 : 0, r.number, r.color, r.to.name);
        r.bus.mirror(left(t.pose(r.stop), r.from));
        r.bus.stopAt(r.stop);
        r.lv.addFreshEntity(r.bus);
        if (!drive) r.lv.sendParticles(ParticleTypes.CLOUD, r.bus.getX(), r.bus.getY() + 1.4, r.bus.getZ(), 50, 1.5, 1, 1.5, 0.02);
        eta(r, r.lv.getGameTime() + BusEntity.estimate(t, s, BusEntity.CRUISE * 0.9, r.stop));
        next(r, State.COMING);
        return true;
    }

    /** Поезд выезжает из туннеля; если станция конечная и сзади рельсов нет — приезжает спереди и там же разворачивается. */
    private static boolean beginMetro(Ride r) {
        Network net = Network.get(r.lv.getServer());
        List<Network.Leg> way = net.stop(r.from.id) == null ? null : net.reach(r.from.id).get(r.to.id);
        if (way == null || !r.lv.isLoaded(r.from.pos)) return false;
        r.road = Network.join(way);
        r.length = Paths.length(r.road);
        r.number = r.from.number;
        RailData rails = RailData.get(r.lv);
        Vec3 p0 = r.road.get(0), dir = flat(p0, r.road.get(Math.min(3, r.road.size() - 1)));
        RailData.Spot at = rails.spot(p0, dir, 2);
        if (at == null) return false;
        List<Vec3> back = new ArrayList<>(rails.trace(new RailData.Spot(at.piece(), at.t(), !at.fwd()), 70));
        back.set(0, p0);
        double behind = Paths.length(back), seen = loaded(r.lv, back);
        List<Vec3> pts = new ArrayList<>(back.subList(1, back.size()));
        Collections.reverse(pts);
        pts.addAll(r.length > WHOLE ? RailData.cut(r.road, 0, CUT + 40) : r.road);
        Track t = new Track(pts);
        double tail = TrainEntity.GAP + TrainEntity.FRONT + 2.2, s = behind;
        r.stop = behind;
        TrainEntity bus;
        if (seen > 34) {
            s = Math.max(tail, behind - Math.min(seen, 62) + tail);
            bus = TrainEntity.create(r.lv, t, s, TrainEntity.CRUISE * 0.9, r.number, r.color, r.to.name);
        } else {
            double ahead = loaded(r.lv, RailData.cut(r.road, 0, 80));
            if (ahead < 34) bus = TrainEntity.create(r.lv, t, s, 0, r.number, r.color, r.to.name);
            else {
                Track rev = new Track(RailData.cut(pts, 0, behind + ahead)).reversed();
                double stop = rev.length() - (behind - TrainEntity.GAP);
                s = tail;
                r.turn = t;
                r.turnAt = behind;
                r.stop = stop;
                bus = TrainEntity.create(r.lv, rev, s, s < stop - 12 ? TrainEntity.CRUISE * 0.9 : 0, r.number, r.color, r.from.name);
                t = rev;
            }
        }
        r.bus = bus;
        bus.mirror(left(t.pose(r.stop), r.from));
        bus.stopAt(r.stop);
        bus.spawn(r.lv);
        eta(r, r.lv.getGameTime() + BusEntity.estimate(t, s, bus.speed(), r.stop, TrainEntity.CRUISE));
        next(r, State.COMING);
        return true;
    }

    /** Сколько пути от начала ломаной лежит в загруженном мире. */
    private static double loaded(ServerLevel lv, List<Vec3> p) {
        double l = 0;
        for (int i = 1; i < p.size() && ticking(lv, p.get(i)); i++) l += p.get(i).distanceTo(p.get(i - 1));
        return l;
    }

    private static List<Vec3> concat(List<Vec3> a, List<Vec3> b) {
        List<Vec3> o = new ArrayList<>(a);
        o.addAll(b);
        return o;
    }

    /** Чуть сглаживает стык подъезда с дорогой, не сдвигая сами точки остановки. */
    private static List<Vec3> joint(List<Vec3> p, int at) {
        int a = Math.max(0, at - 8);
        if (at - a < 3) return p;
        List<Vec3> o = new ArrayList<>(p.subList(0, a));
        o.addAll(Paths.smooth(p.subList(a, at + 1), 4));
        o.addAll(p.subList(at + 1, p.size()));
        return o;
    }

    private static void eta(Ride r, long time) {
        if (r.lv.isLoaded(r.from.pos) && r.lv.getBlockEntity(r.from.pos) instanceof StopSignBlockEntity be) be.setEta(time, r.number);
    }

    private static boolean boardTick(Ride r) {
        for (ServerPlayer p : r.players()) if (!r.holds(p)) {
            back(p, r);
            r.go.remove(p.getUUID());
        }
        r.riders.keySet().removeIf(id -> r.lv.getServer().getPlayerList().getPlayer(id) == null);
        if (r.riders.isEmpty()) {
            r.calm = 0;
            return r.timer < 20 * 60 || drop(r);
        }
        r.calm++;
        int late = 0;                                                        // друг с билетом рядом — подождём его подольше
        for (ServerPlayer p : r.lv.players()) if (!r.riders.containsKey(p.getUUID()) && p.distanceToSqr(r.bus) < 32 * 32 && !ticket(p, r).isEmpty()) late++;
        int left = (late > 0 ? 20 * 20 : 20 * 5) - r.calm;
        if (r.go.containsAll(r.riders.keySet())) left = 0;
        if (r.calm % 10 == 1 || left <= 0) for (ServerPlayer p : r.players())
            Net.cine(p, new Net.Cine(Net.C_BOARD, r.bus.getId(), Math.max(0, (left + 19) / 20), r.stop, r.to.name, r.number, r.color, r.go.size(), r.riders.size()));
        if (left > 0) return true;
        r.bus.doors(false);
        r.bus.boarding(false);
        r.sound(r.metro ? Marshrut.SLIDE_CLOSE.get() : Marshrut.DOOR_CLOSE.get(), 1F, 1F);
        for (ServerPlayer p : r.players()) p.getPersistentData().putInt(TAG, r.to.id);
        next(r, State.CLOSING);
        return true;
    }

    /** Следующий участок: середина пути или последний отрезок перед остановкой. */
    private static void window(Ride r) {
        int n = r.road.size();
        double k = (n - 1) / r.length;                                       // точек на блок
        if (r.stage == S_MID) {
            double mid = (CUT + r.length - LAST) / 2, a = mid - MID / 2;
            int i = Math.max(0, (int) ((a - (r.metro ? 18 : 10)) * k));
            r.next = new Track(r.road.subList(i, Math.min(n, (int) ((a + MID + 34) * k) + 1)));
            r.nextS = r.metro ? Paths.length(r.road.subList(i, Math.min(n, (int) (a * k) + 1))) : a - i / k;
            r.nextStop = Double.NaN;
            r.cut = r.nextS + MID;
        } else {
            int i = Math.max(0, (int) ((r.length - LAST - (r.metro ? 18 : 10)) * k));
            r.next = new Track(r.road.subList(i, n));
            r.nextStop = r.next.length() - r.bus.stopZ();
            r.nextS = Math.max(r.bus.tail(), r.nextStop - LAST);
        }
        r.extended = false;
    }

    /** Старый автобус после пересадки: если рядом есть зрители, уезжает своим ходом, иначе сразу пропадает и не едет следом. */
    private static void part(Ride r, BusEntity old, Set<UUID> riders) {
        if (old == null || old.isRemoved()) return;
        for (ServerPlayer p : r.lv.players()) if (!riders.contains(p.getUUID()) && p.distanceToSqr(old) < 96 * 96) {
            old.leave();
            return;
        }
        old.discard();
    }

    /** Экран тёмный: старый автобус едет дальше сам, пассажиры переносятся к новому. */
    private static void hop(Ride r, Vec3 at) {
        BusEntity old = r.bus;
        r.stop = Double.isNaN(r.nextStop) ? 0 : r.nextStop;
        r.bus = r.metro ? TrainEntity.create(r.lv, r.next, r.nextS, BusEntity.CRUISE * 0.94, r.number, r.color, r.to.name) : BusEntity.create(r.lv, r.next, r.nextS, BusEntity.CRUISE * 0.94, r.number, r.color, r.to.name);
        r.bus.mirror(r.stage == S_LAST ? left(r.next.pose(r.nextStop), r.to) : old != null && old.mirror());
        r.bus.stopAt(r.nextS);                                               // ждёт, пока у всех прогрузится
        r.seats.clear();
        if (old != null) for (ServerPlayer p : r.players()) {               // на то же место
            List<BusEntity> cars = old.cars();
            for (int i = 0; i < cars.size(); i++) if (cars.get(i).seatOf(p) >= 0) r.seats.put(p.getUUID(), new int[]{i, cars.get(i).seatOf(p)});
        }
        moving = true;
        for (ServerPlayer p : r.players()) {
            off(p);
            p.teleportTo(r.lv, at.x, at.y + 0.6, at.z, r.bus.getYRot(), 0);
            p.resetFallDistance();
        }
        moving = false;
        if (r.bus instanceof TrainEntity t) t.spawn(r.lv);
        else r.lv.addFreshEntity(r.bus);
        List<BusEntity> cars = r.bus.cars();
        for (ServerPlayer p : r.players()) if (r.seats.get(p.getUUID()) instanceof int[] q) cars.get(Math.min(q[0], cars.size() - 1)).reserve(p, q[1]);
        part(r, old, r.riders.keySet());
        next(r, State.SEATING);
    }

    /** Дорога за остановкой: чтобы автобус потом красиво уехал. */
    private static void extend(Ride r) {
        r.extended = true;
        Track t = r.bus.track();
        double end = t.length();
        List<Vec3> pts = new ArrayList<>();
        int n = (int) Math.round(end);
        if (n < 4) return;
        Vec3 last = t.at(end), dir = flat(t.at(end - 3), last);
        if (r.metro) {
            RailData rails = RailData.get(r.lv);
            RailData.Spot at = rails.spot(last, dir, 2);
            List<Vec3> on = at == null ? List.of() : rails.trace(at, 60);
            Track longer = on.size() < 2 ? t : t.plus(on.subList(1, on.size()));
            if (longer != t) r.bus.extend(longer);
            if (longer.length() - r.stop < 26) ((TrainEntity) r.bus).home(longer.reversed());       // конечная: обратно по тем же рельсам
            return;
        }
        List<Vec3> more = null;
        for (Network.Route q : Network.get(r.lv.getServer()).routes()) {     // если отсюда есть маршрут в ту же сторону — уедет по нему
            if (q.a != r.to.id || q.pts.size() < 20 || q.pts.get(0).distanceTo(last) > 3 || flat(q.pts.get(0), q.pts.get(3)).dot(dir) < 0.6) continue;
            more = q.pts.subList(1, Math.min(q.pts.size(), 40));
        }
        if (more == null) more = Paths.ahead(r.lv, last, dir, 34);
        if (more.isEmpty()) return;
        r.bus.extend(t.plus(more));
    }

    private static boolean ticking(ServerLevel lv, Vec3 p) { return lv.isPositionEntityTicking(BlockPos.containing(p)); }

    private static void load(ServerLevel lv, List<Vec3> at, int timer) {
        if (timer % 20 != 1) return;
        for (Vec3 v : at) {
            ChunkPos c = new ChunkPos(BlockPos.containing(v));
            lv.getChunkSource().addRegionTicket(LOAD, c, 3, c.toLong());
        }
    }

    /** Приехали: все выходят у двери (или у знака, если поездку пропустили). */
    private static void unload(Ride r, BusEntity bus) {
        Vec3 door, out;
        if (bus != null) {
            Track.Pose p = bus.track().pose(bus.s());
            int side = left(p, r.to) ? 1 : -1;                               // выходим к знаку, а не на дорогу
            door = p.local(side * (r.metro ? 1.45 : 1.35), r.metro ? 1 : 0, r.metro ? -98 / 32.0 : Track.DOOR);
            out = p.right().scale(-side);
        } else {
            Vec3 end = r.road.get(r.road.size() - 1), sign = Vec3.atBottomCenterOf(r.to.pos);
            out = flat(end, sign);
            door = end.add(out.scale(1.35)).add(0, r.metro ? 1 : 0, 0);
        }
        List<Vec3> taken = new ArrayList<>();
        float yaw = (float) Math.toDegrees(Math.atan2(-out.x, out.z));
        moving = true;
        for (ServerPlayer p : r.players()) {
            Vec3 at = Paths.exit(r.lv, door, out, r.to.pos, taken);
            taken.add(at);
            off(p);
            p.teleportTo(r.lv, at.x, at.y, at.z, yaw, 0);
            p.resetFallDistance();
            p.getPersistentData().remove(TAG);
        }
        moving = false;
        r.cine(Net.C_END, 0);
        for (ServerPlayer p : r.players()) tell(p, "msg.marshrut.arrived", r.to.name);
        r.riders.clear();
        if (bus != null) bus.leaveLater(50);
    }

    /**
     * Высаживает и сразу сообщает об этом игре пассажира. Обычно она узнаёт об этом только в конце такта, уже после переноса
     * на новое место, — и если успевала между ними, возвращала игрока туда, где он сошёл.
     */
    static void off(ServerPlayer p) {
        net.minecraft.world.entity.Entity v = p.getVehicle();
        p.stopRiding();
        if (v != null && p.getVehicle() == null && p.connection != null && !p.hasDisconnected()) p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetPassengersPacket(v));
    }

    /** Игрока прямо к остановке: вышел из игры в пути или что-то пошло не так. */
    private static void arrive(ServerPlayer p, ServerLevel lv, Network.Stop s) {
        p.getPersistentData().remove(TAG);
        lv.getChunk(s.pos);
        Vec3 sign = Vec3.atBottomCenterOf(s.pos), best = null;
        for (int i = 0; i < 4 && best == null; i++) {
            Vec3 out = new Vec3(i == 0 ? 1 : i == 1 ? -1 : 0, 0, i == 2 ? 1 : i == 3 ? -1 : 0), at = Paths.exit(lv, sign, out, s.pos, List.of());
            if (at.y < s.pos.getY() + 2.5) best = at;
        }
        if (best == null) best = sign.add(0, 3, 0);
        p.teleportTo(lv, best.x, best.y, best.z, p.getYRot(), 0);
        p.resetFallDistance();
    }

    // ================================================================ события
    /** В пути Shift не высаживает: он пропускает поездку. */
    @SubscribeEvent
    public static void mount(EntityMountEvent e) {
        if (e.isMounting() || moving || e.getLevel().isClientSide || !(e.getEntityBeingMounted() instanceof BusEntity b) || !(e.getEntityMounting() instanceof ServerPlayer p)) return;
        if (!p.isAlive() || p.hasDisconnected() || b.isRemoved()) return;
        for (Ride r : ALL) if (r.bus == b.lead() && r.travelling() && r.riders.containsKey(p.getUUID())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void hurt(LivingIncomingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        for (Ride r : ALL) if (r.travelling() && r.riders.containsKey(p.getUUID())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void out(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        for (Ride r : ALL) {
            if (!r.riders.containsKey(p.getUUID())) continue;
            if (!r.travelling()) back(p, r);
            moving = true;
            off(p);
            moving = false;
        }
    }

    @SubscribeEvent
    public static void in(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !p.getPersistentData().contains(TAG)) return;
        Network.Stop s = Network.get(p.server).stop(p.getPersistentData().getInt(TAG));
        ServerLevel lv = s == null ? null : p.server.getLevel(s.dim);
        if (lv == null) p.getPersistentData().remove(TAG);
        else {
            arrive(p, lv, s);
            tell(p, "msg.marshrut.arrived", s.name);
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        ALL.clear();
        GHOSTS.clear();
        moving = false;
        Rails.clear();
    }

    /** Для проверок: сколько поездок сейчас и в каком они состоянии. */
    public static String debug() {
        StringBuilder b = new StringBuilder();
        for (Ride r : ALL) b.append(r.state).append(' ').append(r.stage).append(" riders ").append(r.riders.size()).append(r.bus == null ? "" : String.format(java.util.Locale.ROOT, " s %.1f v %.2f stop %.1f;", r.bus.s(), r.bus.speed(), r.stop));
        return b.toString();
    }

    private Rides() {}
}
