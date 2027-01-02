package com.cityvehicles.net;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.block.StopSignBlock;
import com.cityvehicles.block.StopSignBlockEntity;
import com.cityvehicles.client.ClientHooks;
import com.cityvehicles.entity.BusEntity;
import com.cityvehicles.money.Money;
import com.cityvehicles.ride.Rides;
import com.cityvehicles.world.Kiosks;
import com.cityvehicles.world.Network;
import com.cityvehicles.world.Track;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Пакеты мода. Клиент присылает только желания — расстояние, деньги и права проверяет сервер. */
public final class Net {
    public static final int REC_START = 0, REC_POINT = 1, REC_STOP = 2;
    public static final int K_OPEN = 0, K_BOUGHT = 1, K_POOR = 2, K_GONE = 3;
    /** Команды камеры: новый участок, поехали, затемнить, конец, посадка. */
    public static final int C_STAGE = 0, C_GO = 1, C_FADE = 2, C_END = 3, C_BOARD = 4;
    public static final int KEY_GO = 0, KEY_SKIP = 1, KEY_READY = 2, KEY_SEAT = 3, KEY_RAIL = 4;

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) { return new CustomPacketPayload.Type<>(CityVehicles.id(name)); }

    private static void points(FriendlyByteBuf b, List<Vec3> p) {
        b.writeVarInt(p.size());
        if (p.isEmpty()) return;
        Vec3 o = p.get(0);
        b.writeVec3(o);
        for (Vec3 v : p) {
            b.writeFloat((float) (v.x - o.x));
            b.writeFloat((float) (v.y - o.y));
            b.writeFloat((float) (v.z - o.z));
        }
    }

    private static List<Vec3> points(FriendlyByteBuf b) {
        int n = Math.min(b.readVarInt(), 8192);
        List<Vec3> p = new ArrayList<>(n);
        if (n == 0) return p;
        Vec3 o = b.readVec3();
        for (int i = 0; i < n; i++) p.add(o.add(b.readFloat(), b.readFloat(), b.readFloat()));
        return p;
    }

    // ---------------------------------------------------------------- сервер → клиент
    public record Record(int kind, String name, int color, Vec3 at) implements CustomPacketPayload {
        public static final Type<Record> TYPE = Net.type("record");
        public static final StreamCodec<FriendlyByteBuf, Record> CODEC = StreamCodec.of((b, v) -> { b.writeByte(v.kind); b.writeUtf(v.name); b.writeVarInt(v.color); b.writeVec3(v.at); },
                b -> new Record(b.readByte(), b.readUtf(), b.readVarInt(), b.readVec3()));
        @Override public Type<Record> type() { return TYPE; }
    }

    public record Road(int number, int color, List<Vec3> pts) {}

    public record Roads(List<Road> roads) implements CustomPacketPayload {
        public static final Type<Roads> TYPE = Net.type("roads");
        public static final StreamCodec<FriendlyByteBuf, Roads> CODEC = StreamCodec.of((b, v) -> {
            b.writeVarInt(v.roads.size());
            for (Road r : v.roads) { b.writeVarInt(r.number); b.writeVarInt(r.color); points(b, r.pts); }
        }, b -> {
            int n = Math.min(b.readVarInt(), 64);
            List<Road> o = new ArrayList<>(n);
            for (int i = 0; i < n; i++) o.add(new Road(b.readVarInt(), b.readVarInt(), points(b)));
            return new Roads(o);
        });
        @Override public Type<Roads> type() { return TYPE; }
    }

    /** Маршрут остановки в списке: куда, номер, длина. */
    public record Line(int id, String to, int number, int color, int blocks) {}

    public record StopInfo(BlockPos pos, String name, int color, List<Line> lines, int number, int count) implements CustomPacketPayload {
        public static final Type<StopInfo> TYPE = Net.type("stop_info");
        public static final StreamCodec<FriendlyByteBuf, StopInfo> CODEC = StreamCodec.of((b, v) -> {
            b.writeBlockPos(v.pos); b.writeUtf(v.name); b.writeVarInt(v.color); b.writeVarInt(v.number); b.writeVarInt(v.count); b.writeVarInt(v.lines.size());
            for (Line l : v.lines) { b.writeVarInt(l.id); b.writeUtf(l.to); b.writeVarInt(l.number); b.writeVarInt(l.color); b.writeVarInt(l.blocks); }
        }, b -> {
            BlockPos p = b.readBlockPos();
            String name = b.readUtf();
            int color = b.readVarInt(), number = b.readVarInt(), count = b.readVarInt(), n = Math.min(b.readVarInt(), 64);
            List<Line> o = new ArrayList<>(n);
            for (int i = 0; i < n; i++) o.add(new Line(b.readVarInt(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readVarInt()));
            return new StopInfo(p, name, color, o, number, count);
        });
        @Override public Type<StopInfo> type() { return TYPE; }
    }

    public record RouteInfo(int id, String from, String to, int number, int color, int blocks, int seconds) implements CustomPacketPayload {
        public static final Type<RouteInfo> TYPE = Net.type("route_info");
        public static final StreamCodec<FriendlyByteBuf, RouteInfo> CODEC = StreamCodec.of((b, v) -> { b.writeVarInt(v.id); b.writeUtf(v.from); b.writeUtf(v.to); b.writeVarInt(v.number); b.writeVarInt(v.color); b.writeVarInt(v.blocks); b.writeVarInt(v.seconds); },
                b -> new RouteInfo(b.readVarInt(), b.readUtf(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()));
        @Override public Type<RouteInfo> type() { return TYPE; }
    }

    /** Точка на схеме автомата. */
    public record Dot(int id, float x, float z, int color) {}
    public record Wire(int a, int b, int color) {}

    public record KioskState(BlockPos pos, int from, String fromName, List<Kiosks.Dest> dests, List<Dot> dots, List<Wire> wires, long wallet, long card, boolean cash, boolean free, int result, long arg, boolean metro) implements CustomPacketPayload {
        public static final Type<KioskState> TYPE = Net.type("kiosk");
        public static final StreamCodec<FriendlyByteBuf, KioskState> CODEC = StreamCodec.of((b, v) -> {
            b.writeBlockPos(v.pos); b.writeVarInt(v.from); b.writeUtf(v.fromName); b.writeVarInt(v.dests.size());
            for (Kiosks.Dest d : v.dests) { b.writeVarInt(d.id()); b.writeUtf(d.name()); b.writeVarInt(d.number()); b.writeVarInt(d.color()); b.writeVarInt(d.blocks()); b.writeVarInt(d.seconds()); b.writeVarLong(d.price()); b.writeCollection(d.path(), FriendlyByteBuf::writeVarInt); }
            b.writeVarInt(v.dots.size());
            for (Dot d : v.dots) { b.writeVarInt(d.id); b.writeFloat(d.x); b.writeFloat(d.z); b.writeVarInt(d.color); }
            b.writeVarInt(v.wires.size());
            for (Wire w : v.wires) { b.writeVarInt(w.a); b.writeVarInt(w.b); b.writeVarInt(w.color); }
            b.writeVarLong(v.wallet); b.writeLong(v.card); b.writeBoolean(v.cash); b.writeBoolean(v.free); b.writeVarInt(v.result); b.writeVarLong(v.arg); b.writeBoolean(v.metro);
        }, b -> {
            BlockPos pos = b.readBlockPos();
            int from = b.readVarInt();
            String fn = b.readUtf();
            List<Kiosks.Dest> ds = new ArrayList<>();
            for (int i = Math.min(b.readVarInt(), 64); i > 0; i--) ds.add(new Kiosks.Dest(b.readVarInt(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readCollection(ArrayList::new, FriendlyByteBuf::readVarInt)));
            List<Dot> dots = new ArrayList<>();
            for (int i = Math.min(b.readVarInt(), 128); i > 0; i--) dots.add(new Dot(b.readVarInt(), b.readFloat(), b.readFloat(), b.readVarInt()));
            List<Wire> wires = new ArrayList<>();
            for (int i = Math.min(b.readVarInt(), 512); i > 0; i--) wires.add(new Wire(b.readVarInt(), b.readVarInt(), b.readVarInt()));
            return new KioskState(pos, from, fn, ds, dots, wires, b.readVarLong(), b.readLong(), b.readBoolean(), b.readBoolean(), b.readVarInt(), b.readVarLong(), b.readBoolean());
        });
        @Override public Type<KioskState> type() { return TYPE; }
    }

    /** Команда камере. a — номер участка или секунды до отправления, stop — где на дороге остановится середина автобуса. */
    public record Cine(int kind, int bus, int a, double stop, String title, int number, int color, int n, int of) implements CustomPacketPayload {
        public static final Type<Cine> TYPE = Net.type("cine");
        public static final StreamCodec<FriendlyByteBuf, Cine> CODEC = StreamCodec.of((b, v) -> { b.writeByte(v.kind); b.writeVarInt(v.bus); b.writeVarInt(v.a); b.writeDouble(v.stop); b.writeUtf(v.title); b.writeVarInt(v.number); b.writeVarInt(v.color); b.writeVarInt(v.n); b.writeVarInt(v.of); },
                b -> new Cine(b.readByte(), b.readVarInt(), b.readVarInt(), b.readDouble(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()));
        @Override public Type<Cine> type() { return TYPE; }
    }

    public record BusTrack(int bus, Track track) implements CustomPacketPayload {
        public static final Type<BusTrack> TYPE = Net.type("bus_track");
        public static final StreamCodec<FriendlyByteBuf, BusTrack> CODEC = StreamCodec.of((b, v) -> { b.writeVarInt(v.bus); v.track.write(b); }, b -> new BusTrack(b.readVarInt(), Track.read(b)));
        @Override public Type<BusTrack> type() { return TYPE; }
    }

    // ---------------------------------------------------------------- клиент → сервер
    public record Buy(BlockPos pos, int dest, int qty, int pay) implements CustomPacketPayload {
        public static final Type<Buy> TYPE = Net.type("buy");
        public static final StreamCodec<FriendlyByteBuf, Buy> CODEC = StreamCodec.of((b, v) -> { b.writeBlockPos(v.pos); b.writeVarInt(v.dest); b.writeVarInt(v.qty); b.writeVarInt(v.pay); }, b -> new Buy(b.readBlockPos(), b.readVarInt(), b.readVarInt(), b.readVarInt()));
        @Override public Type<Buy> type() { return TYPE; }
    }

    /** Правка остановки; drop > 0 — удалить маршрут с этим номером записи. */
    public record StopEdit(BlockPos pos, String name, int color, int drop, int number) implements CustomPacketPayload {
        public static final Type<StopEdit> TYPE = Net.type("stop_edit");
        public static final StreamCodec<FriendlyByteBuf, StopEdit> CODEC = StreamCodec.of((b, v) -> { b.writeBlockPos(v.pos); b.writeUtf(v.name, 64); b.writeVarInt(v.color); b.writeVarInt(v.drop); b.writeVarInt(v.number); }, b -> new StopEdit(b.readBlockPos(), b.readUtf(64), b.readVarInt(), b.readVarInt(), b.readVarInt()));
        @Override public Type<StopEdit> type() { return TYPE; }
    }

    public record RouteEdit(int id, int number, int color) implements CustomPacketPayload {
        public static final Type<RouteEdit> TYPE = Net.type("route_edit");
        public static final StreamCodec<FriendlyByteBuf, RouteEdit> CODEC = StreamCodec.of((b, v) -> { b.writeVarInt(v.id); b.writeVarInt(v.number); b.writeVarInt(v.color); }, b -> new RouteEdit(b.readVarInt(), b.readVarInt(), b.readVarInt()));
        @Override public Type<RouteEdit> type() { return TYPE; }
    }

    public record Key(int kind, int arg) implements CustomPacketPayload {
        public static final Type<Key> TYPE = Net.type("key");
        public static final StreamCodec<FriendlyByteBuf, Key> CODEC = StreamCodec.of((b, v) -> { b.writeByte(v.kind); b.writeVarInt(v.arg); }, b -> new Key(b.readByte(), b.readVarInt()));
        @Override public Type<Key> type() { return TYPE; }
    }

    /** Такси: просьба из телефона (или правка таблички). */
    public record TaxiUp(net.minecraft.nbt.CompoundTag tag) implements CustomPacketPayload {
        public static final Type<TaxiUp> TYPE = Net.type("taxi_up");
        public static final StreamCodec<FriendlyByteBuf, TaxiUp> CODEC = StreamCodec.of((b, v) -> b.writeNbt(v.tag), b -> new TaxiUp(b.readNbt()));
        @Override public Type<TaxiUp> type() { return TYPE; }
    }

    /** Такси: состояние для телефона или окно таблички. */
    public record TaxiDown(net.minecraft.nbt.CompoundTag tag) implements CustomPacketPayload {
        public static final Type<TaxiDown> TYPE = Net.type("taxi_down");
        public static final StreamCodec<FriendlyByteBuf, TaxiDown> CODEC = StreamCodec.of((b, v) -> b.writeNbt(v.tag), b -> new TaxiDown(b.readNbt()));
        @Override public Type<TaxiDown> type() { return TYPE; }
    }

    /** Реплика водителя. */
    public record Say(net.minecraft.network.chat.Component text) implements CustomPacketPayload {
        public static final Type<Say> TYPE = Net.type("say");
        public static final StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, Say> CODEC = net.minecraft.network.chat.ComponentSerialization.TRUSTED_STREAM_CODEC.map(Say::new, Say::text);
        @Override public Type<Say> type() { return TYPE; }
    }

    private static final java.util.Map<java.util.UUID, net.minecraft.nbt.CompoundTag> SENT = new java.util.HashMap<>();
    private static final java.util.Map<java.util.UUID, int[]> BUSY = new java.util.HashMap<>();

    public static void forget(java.util.UUID id) {
        SENT.remove(id);
        BUSY.remove(id);
    }

    /** Просьба выполнена — отвечаем новым состоянием; если ничего не изменилось, не шлём ничего. Чаще десяти раз в секунду не отвечаем. */
    private static void taxi(ServerPlayer p, net.minecraft.nbt.CompoundTag t) {
        if (t == null) return;
        int now = p.server.getTickCount();
        int[] n = BUSY.computeIfAbsent(p.getUUID(), u -> new int[2]);
        if (now - n[0] >= 20) {
            n[0] = now;
            n[1] = 0;
        }
        if (++n[1] > 10) return;
        com.cityvehicles.ride.Taxis.act(p, t);
        if (t.getString("a").equals("sign")) return;
        net.minecraft.nbt.CompoundTag s = com.cityvehicles.ride.Taxis.state(p);
        if (!t.getBoolean("full") && s.equals(SENT.get(p.getUUID()))) return;
        SENT.put(p.getUUID(), s);
        PacketDistributor.sendToPlayer(p, new TaxiDown(s));
    }

    public static void say(ServerPlayer p, net.minecraft.network.chat.Component c) { PacketDistributor.sendToPlayer(p, new Say(c)); }

    public static void openPlace(ServerPlayer p, BlockPos pos, String name, int icon) {
        net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
        t.putBoolean("sign", true);
        t.putLong("pos", pos.asLong());
        t.putString("name", name);
        t.putInt("icon", icon);
        PacketDistributor.sendToPlayer(p, new TaxiDown(t));
    }

    public static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("2");
        r.playToClient(Record.TYPE, Record.CODEC, (v, c) -> c.enqueueWork(() -> ClientHooks.record(v)));
        r.playToClient(Roads.TYPE, Roads.CODEC, (v, c) -> c.enqueueWork(() -> ClientHooks.roads(v)));
        r.playToClient(StopInfo.TYPE, StopInfo.CODEC, (v, c) -> c.enqueueWork(() -> ClientHooks.stop(v)));
        r.playToClient(RouteInfo.TYPE, RouteInfo.CODEC, (v, c) -> c.enqueueWork(() -> ClientHooks.route(v)));
        r.playToClient(KioskState.TYPE, KioskState.CODEC, (v, c) -> c.enqueueWork(() -> ClientHooks.kiosk(v)));
        r.playToClient(Cine.TYPE, Cine.CODEC, (v, c) -> c.enqueueWork(() -> ClientHooks.cine(v)));
        r.playToClient(BusTrack.TYPE, BusTrack.CODEC, (v, c) -> c.enqueueWork(() -> ClientHooks.track(v)));
        r.playToClient(TaxiDown.TYPE, TaxiDown.CODEC, (v, c) -> c.enqueueWork(() -> ClientHooks.taxi(v.tag())));
        r.playToClient(Say.TYPE, Say.CODEC, (v, c) -> c.enqueueWork(() -> ClientHooks.say(v.text())));
        r.playToServer(TaxiUp.TYPE, TaxiUp.CODEC, (v, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer p) taxi(p, v.tag); }));
        r.playToServer(Buy.TYPE, Buy.CODEC, (v, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer p) Kiosks.buy(p, v.pos, v.dest, v.qty, v.pay); }));
        r.playToServer(StopEdit.TYPE, StopEdit.CODEC, (v, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer p) edit(p, v); }));
        r.playToServer(RouteEdit.TYPE, RouteEdit.CODEC, (v, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer p) edit(p, v); }));
        r.playToServer(Key.TYPE, Key.CODEC, (v, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer p) Rides.key(p, v.kind, v.arg); }));
    }

    // ---------------------------------------------------------------- отправка и правки
    private static StopSignBlockEntity sign(ServerPlayer p, BlockPos pos) {
        return p.mayBuild() && p.level().isLoaded(pos) && p.distanceToSqr(Vec3.atCenterOf(pos)) < 100 && p.level().getBlockState(pos).getBlock() instanceof StopSignBlock
                && p.level().getBlockEntity(pos) instanceof StopSignBlockEntity be ? be : null;
    }

    private static void edit(ServerPlayer p, StopEdit v) {
        StopSignBlockEntity be = sign(p, v.pos);
        if (be == null) return;
        Network net = Network.get(p.server);
        Network.Stop s = net.adopt(p.serverLevel(), be);
        if (v.drop > 0) {
            Network.Route r = net.route(v.drop);
            if (r != null && !r.metro() && (r.a == s.id || r.b == s.id)) net.removeRoute(r.id);
            openStop(p, be);
        } else net.edit(p.server, s, v.name, v.color, v.number);
    }

    /** Номер и цвет меняет тот, кто стоит у одной из остановок маршрута. */
    private static void edit(ServerPlayer p, RouteEdit v) {
        Network net = Network.get(p.server);
        Network.Route r = net.route(v.id);
        if (r == null || r.metro() || !p.mayBuild()) return;
        for (int id : new int[]{r.a, r.b}) {
            Network.Stop s = net.stop(id);
            if (s != null && s.dim == p.level().dimension() && p.distanceToSqr(Vec3.atCenterOf(s.pos)) < 400) {
                net.editRoute(r, v.number, v.color);
                return;
            }
        }
    }

    public static void openStop(ServerPlayer p, StopSignBlockEntity be) {
        Network net = Network.get(p.server);
        Network.Stop s = net.stop(be.stopId());
        if (s == null) return;
        List<Line> l = new ArrayList<>();
        if (s.metro) {                                                       // соседние станции линии
            com.cityvehicles.rail.Rails.lines(p.server);
            for (Network.Route r : net.routes()) if (r.metro() && r.a == s.id && l.size() < 64 && net.stop(r.b) != null && l.stream().noneMatch(q -> q.id == r.b)) l.add(new Line(r.b, net.stop(r.b).name, r.number, r.color, (int) Math.round(r.length)));
            PacketDistributor.sendToPlayer(p, new StopInfo(s.pos, s.name, s.color, l, s.number, s.rails ? s.line : 0));
            return;
        }
        for (Network.Route r : net.routes()) {
            if (r.a != s.id && r.b != s.id || l.size() >= 64) continue;
            Network.Stop o = net.stop(r.a == s.id ? r.b : r.a);
            if (o != null) l.add(new Line(r.id, o.name, r.number, r.color, (int) Math.round(r.length)));
        }
        PacketDistributor.sendToPlayer(p, new StopInfo(s.pos, s.name, s.color, l, 0, -1));
    }

    public static void openRoute(ServerPlayer p, Network.Route r) {
        Network net = Network.get(p.server);
        PacketDistributor.sendToPlayer(p, new RouteInfo(r.id, net.stop(r.a).name, net.stop(r.b).name, r.number, r.color, (int) Math.round(r.length), Rides.seconds(r.length)));
    }

    public static void record(ServerPlayer p, int kind, String name, int color) { PacketDistributor.sendToPlayer(p, new Record(kind, name, color, Vec3.ZERO)); }
    public static void recordPoint(ServerPlayer p, Vec3 v) { PacketDistributor.sendToPlayer(p, new Record(REC_POINT, "", 0, v)); }

    /** Дороги рядом с игроком — чтобы лист показывал их на земле. */
    public static void sendRoads(ServerPlayer p, Network net) {
        List<Road> o = new ArrayList<>();
        for (Network.Route r : net.routes()) {
            Network.Stop a = net.stop(r.a);
            if (a == null || r.metro() || a.dim != p.level().dimension() || o.size() >= 32) continue;
            List<Vec3> near = new ArrayList<>();
            for (Vec3 v : r.pts) if (v.distanceToSqr(p.position()) < 96 * 96) near.add(v);
            else if (near.size() > 1) break;
            else near.clear();
            if (near.size() > 1) o.add(new Road(r.number, r.color, near));
        }
        PacketDistributor.sendToPlayer(p, new Roads(o));
    }

    public static void kiosk(ServerPlayer p, BlockPos pos, Network net, Network.Stop from, List<Kiosks.Dest> dests, int result, long arg) {
        List<Dot> dots = new ArrayList<>();
        List<Wire> wires = new ArrayList<>();
        java.util.Set<Integer> shown = new java.util.HashSet<>();
        if (from != null) shown.add(from.id);
        for (Kiosks.Dest d : dests) shown.addAll(d.path());
        for (int id : shown) {
            Network.Stop s = net.stop(id);
            if (s != null && dots.size() < 128) dots.add(new Dot(id, s.pos.getX(), s.pos.getZ(), s.color));
        }
        for (Network.Route r : net.routes()) if (shown.contains(r.a) && shown.contains(r.b) && wires.size() < 512) wires.add(new Wire(r.a, r.b, r.color));
        PacketDistributor.sendToPlayer(p, new KioskState(pos, from == null ? 0 : from.id, from == null ? "" : from.name, dests, dots, wires, Money.wallet(p), Money.card(p), Money.cash(), p.getAbilities().instabuild, result, arg, Kiosks.metro(p, pos)));
    }

    public static void track(BusEntity b) { PacketDistributor.sendToPlayersTrackingEntity(b, new BusTrack(b.getId(), b.track())); }
    public static void cine(ServerPlayer p, Cine c) { PacketDistributor.sendToPlayer(p, c); }

    private Net() {}
}
