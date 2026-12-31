package com.zhiteli.net;

import com.zhiteli.Zhiteli;
import com.zhiteli.entity.Resident;
import com.zhiteli.look.Parts;
import com.zhiteli.talk.Bio;
import com.zhiteli.talk.Journal;
import com.zhiteli.talk.Talks;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class Net {
    /** Ответ на экране: kind 1 — берёт поручение, 2 — разговор продолжается, 0 — конец. */
    public record Choice(String text, int kind) {}

    /** Фраза жителя; entity = -1 — разговор окончен. */
    public record Talk(int entity, String text, int cam, int voice, float pitch, List<Choice> answers) implements CustomPacketPayload {
        public static final Type<Talk> TYPE = new Type<>(Zhiteli.id("talk"));
        static final StreamCodec<RegistryFriendlyByteBuf, Talk> CODEC = StreamCodec.of((b, v) -> {
            b.writeVarInt(v.entity + 1);
            b.writeUtf(v.text);
            b.writeByte(v.cam);
            b.writeByte(v.voice);
            b.writeFloat(v.pitch);
            b.writeByte(v.answers.size());
            for (Choice c : v.answers) {
                b.writeUtf(c.text);
                b.writeByte(c.kind);
            }
        }, b -> {
            int e = b.readVarInt() - 1;
            String t = b.readUtf();
            int cam = b.readByte(), voice = b.readByte();
            float pitch = b.readFloat();
            int n = b.readByte();
            List<Choice> l = new ArrayList<>();
            for (int i = 0; i < n; i++) l.add(new Choice(b.readUtf(), b.readByte()));
            return new Talk(e, t, cam, voice, pitch, l);
        });
        @Override public Type<Talk> type() { return TYPE; }
    }

    /** Облачко над головой. */
    public record Bubble(int entity, String text, int ticks) implements CustomPacketPayload {
        public static final Type<Bubble> TYPE = new Type<>(Zhiteli.id("bubble"));
        static final StreamCodec<RegistryFriendlyByteBuf, Bubble> CODEC = StreamCodec.of((b, v) -> {
            b.writeVarInt(v.entity);
            b.writeUtf(v.text);
            b.writeVarInt(v.ticks);
        }, b -> new Bubble(b.readVarInt(), b.readUtf(), b.readVarInt()));
        @Override public Type<Bubble> type() { return TYPE; }
    }

    /** Поручения игрока для записки в углу. */
    public record Tasks(CompoundTag data) implements CustomPacketPayload {
        public static final Type<Tasks> TYPE = new Type<>(Zhiteli.id("tasks"));
        static final StreamCodec<RegistryFriendlyByteBuf, Tasks> CODEC = StreamCodec.of((b, v) -> b.writeNbt(v.data), b -> new Tasks(tag(b)));
        @Override public Type<Tasks> type() { return TYPE; }
    }

    /** У кого из жителей рядом есть новое поручение. */
    public record Marks(List<Integer> ids) implements CustomPacketPayload {
        public static final Type<Marks> TYPE = new Type<>(Zhiteli.id("marks"));
        static final StreamCodec<RegistryFriendlyByteBuf, Marks> CODEC = StreamCodec.of((b, v) -> b.writeCollection(v.ids, (c, i) -> c.writeVarInt(i)), b -> new Marks(b.readList(c -> c.readVarInt())));
        @Override public Type<Marks> type() { return TYPE; }
    }

    /** Список всех жителей для альбома. */
    public record Town(CompoundTag data, boolean open) implements CustomPacketPayload {
        public static final Type<Town> TYPE = new Type<>(Zhiteli.id("town"));
        static final StreamCodec<RegistryFriendlyByteBuf, Town> CODEC = StreamCodec.of((b, v) -> {
            b.writeNbt(v.data);
            b.writeBoolean(v.open);
        }, b -> new Town(tag(b), b.readBoolean()));
        @Override public Type<Town> type() { return TYPE; }
    }

    /** Кусок страницы альбома: длинные разговоры не помещаются в одну посылку. */
    public record Page(int entity, int i, int n, byte[] data) implements CustomPacketPayload {
        static final int CUT = 24000, MOST = 80;
        public static final Type<Page> TYPE = new Type<>(Zhiteli.id("page"));
        static final StreamCodec<RegistryFriendlyByteBuf, Page> CODEC = StreamCodec.of((b, v) -> {
            b.writeVarInt(v.entity);
            b.writeVarInt(v.i);
            b.writeVarInt(v.n);
            b.writeByteArray(v.data);
        }, b -> new Page(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readByteArray(CUT + 16)));
        @Override public Type<Page> type() { return TYPE; }
    }

    /** Ответ в разговоре; -1 — уйти. */
    public record Pick(int i) implements CustomPacketPayload {
        public static final Type<Pick> TYPE = new Type<>(Zhiteli.id("pick"));
        static final StreamCodec<RegistryFriendlyByteBuf, Pick> CODEC = StreamCodec.of((b, v) -> b.writeByte(v.i), b -> new Pick(b.readByte()));
        @Override public Type<Pick> type() { return TYPE; }
    }

    public static final int DELETE = 0, HERE = 1, COPY = 2, FORGET = 3, DROP = 4, OPEN = 5, VISIT = 6, TOWN = 7;

    /** Просьба игрока: убрать, поставить сюда, снять копию, забыть, бросить поручение, открыть страницу. */
    public record Order(int what, int entity, String arg) implements CustomPacketPayload {
        public static final Type<Order> TYPE = new Type<>(Zhiteli.id("order"));
        static final StreamCodec<RegistryFriendlyByteBuf, Order> CODEC = StreamCodec.of((b, v) -> {
            b.writeByte(v.what);
            b.writeVarInt(v.entity);
            b.writeUtf(v.arg, 128);
        }, b -> new Order(b.readByte(), b.readVarInt(), b.readUtf(128)));
        @Override public Type<Order> type() { return TYPE; }
    }

    private static CompoundTag tag(RegistryFriendlyByteBuf b) {
        CompoundTag t = b.readNbt();
        return t == null ? new CompoundTag() : t;
    }

    public static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        r.playToClient(Talk.TYPE, Talk.CODEC, (v, c) -> Zhiteli.CLIENT.talk(v));
        r.playToClient(Bubble.TYPE, Bubble.CODEC, (v, c) -> Zhiteli.CLIENT.bubble(v));
        r.playToClient(Tasks.TYPE, Tasks.CODEC, (v, c) -> Zhiteli.CLIENT.tasks(v.data));
        r.playToClient(Marks.TYPE, Marks.CODEC, (v, c) -> Zhiteli.CLIENT.marks(v.ids));
        r.playToClient(Town.TYPE, Town.CODEC, (v, c) -> Zhiteli.CLIENT.town(v));
        r.playToServer(Pick.TYPE, Pick.CODEC, (v, c) -> { if (c.player() instanceof ServerPlayer p) Talks.pick(p, v.i); });
        r.playToServer(Order.TYPE, Order.CODEC, (v, c) -> { if (c.player() instanceof ServerPlayer p) order(p, v); });
        r.playBidirectional(Page.TYPE, Page.CODEC, (v, c) -> {
            if (c.player() instanceof ServerPlayer p) join(p.getUUID(), v, t -> saved(p, v.entity, t));
            else join(new UUID(0, 0), v, t -> Zhiteli.CLIENT.edit(v.entity, t));
        });
    }

    // ---------------------------------------------------------------- страницы
    private static final Map<UUID, byte[][]> PIECES = new HashMap<>();

    public static void send(int entity, CompoundTag t, Consumer<Page> to) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try {
            NbtIo.writeCompressed(t, o);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        byte[] b = o.toByteArray();
        int n = Mth.positiveCeilDiv(b.length, Page.CUT);
        for (int i = 0; i < n; i++) to.accept(new Page(entity, i, n, java.util.Arrays.copyOfRange(b, i * Page.CUT, Math.min(b.length, (i + 1) * Page.CUT))));
    }

    private static void join(UUID who, Page v, Consumer<CompoundTag> done) {
        if (v.n < 1 || v.n > Page.MOST || v.i < 0 || v.i >= v.n) return;
        byte[][] a = PIECES.get(who);
        if (v.i == 0 || a == null || a.length != v.n) PIECES.put(who, a = new byte[v.n][]);
        a[v.i] = v.data;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] b : a) {
            if (b == null) return;
            o.writeBytes(b);
        }
        PIECES.remove(who);
        try {
            done.accept(NbtIo.readCompressed(new ByteArrayInputStream(o.toByteArray()), NbtAccounter.create(16_000_000)));
        } catch (IOException | RuntimeException e) {
            Zhiteli.LOG.warn("Zhiteli: a broken album page", e);
        }
    }

    public static void edit(ServerPlayer p, Resident r) {
        town(p, false);
        send(r.getId(), r.bio.save(p.registryAccess()), v -> PacketDistributor.sendToPlayer(p, v));
    }

    private static void saved(ServerPlayer p, int entity, CompoundTag t) {
        if (!Zhiteli.edits(p) || !(p.level().getEntity(entity) instanceof Resident r)) return;
        Bio b = Bio.load(t, p.registryAccess());
        if (!Zhiteli.commands(p)) b.noCommands();
        r.show(b);
        r.mind.reset();
        Journal.get(p.server).seen(r);
    }

    public static void town(ServerPlayer p, boolean open) {
        CompoundTag t = new CompoundTag();
        ListTag l = new ListTag();
        Journal.get(p.server).town().forEach((id, w) -> {
            CompoundTag q = new CompoundTag();
            q.putUUID("id", id);
            q.putString("name", w.name());
            q.putString("job", w.job());
            q.putString("dim", w.dim());
            q.putInt("x", w.x());
            q.putInt("y", w.y());
            q.putInt("z", w.z());
            l.add(q);
        });
        t.put("all", l);
        PacketDistributor.sendToPlayer(p, new Town(t, open));
    }

    private static void order(ServerPlayer p, Order v) {
        if (v.what == DROP) {
            Journal.get(p.server).drop(p, v.arg);
            return;
        }
        if (!Zhiteli.edits(p)) return;
        if (v.what == TOWN) {
            town(p, true);
            return;
        }
        if (v.what == OPEN || v.what == VISIT) {
            UUID id;
            try {
                id = UUID.fromString(v.arg);
            } catch (IllegalArgumentException e) {
                return;
            }
            if (v.what == OPEN) {
                if (p.serverLevel().getEntity(id) instanceof Resident r) edit(p, r);
                return;
            }
            Journal.Place w = Journal.get(p.server).town().get(id);
            if (w == null) return;
            for (var lv : p.server.getAllLevels()) if (lv.dimension().location().toString().equals(w.dim())) p.teleportTo(lv, w.x() + 0.5, w.y(), w.z() + 1.8, 180, 5);
            return;
        }
        if (!(p.level().getEntity(v.entity) instanceof Resident r)) return;
        switch (v.what) {
            case DELETE -> r.discard();
            case HERE -> r.mind.settle(p.position(), p.getYRot());
            case FORGET -> Journal.get(p.server).forget(p, r);
            case COPY -> {
                Resident n = place(p, p.position(), p.getYRot(), Bio.load(r.bio.save(p.registryAccess()), p.registryAccess()));
                if (n != null) edit(p, n);
            }
            default -> {}
        }
    }

    public static Resident place(ServerPlayer p, Vec3 at, float yaw, Bio b) {
        Resident r = Zhiteli.RESIDENT.get().create(p.serverLevel());
        if (r == null) return null;
        r.show(b);
        r.mind.settle(at, yaw);
        p.serverLevel().addFreshEntity(r);
        return r;
    }

    /** Новый житель: случайный из готовых. */
    public static Bio fresh(ServerPlayer p) {
        Parts.Preset k = Parts.PRESETS.get(p.getRandom().nextInt(Parts.PRESETS.size()));
        return Bio.preset(k, "", "");
    }

    public static void near(Resident r, CustomPacketPayload v) { PacketDistributor.sendToPlayersTrackingEntity(r, v); }

    private Net() {}
}
