package com.retrotech.places;

import com.retrotech.RetroTech;
import com.retrotech.client.ClientAccess;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Пакеты музыкальных мест: сами места, файлы песен туда и обратно, кому можно их настраивать. */
public final class PlaceNet {
    public static final int MAX_FILE = 24 << 20, CHUNK = 30_000;

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, name));
    }

    /** Игрок сохранил место (новое или прежнее). */
    public record Save(Place place) implements CustomPacketPayload {
        public static final Type<Save> TYPE = id("place_save");
        public static final StreamCodec<FriendlyByteBuf, Save> CODEC = StreamCodec.of((b, v) -> v.place.write(b), b -> new Save(Place.read(b)));
        @Override public Type<Save> type() { return TYPE; }
    }

    /** what: 0 — удалить, 1 — следующая песня, 2 — предыдущая. */
    public record Act(int place, int what) implements CustomPacketPayload {
        public static final int DELETE = 0, NEXT = 1, PREV = 2;
        public static final Type<Act> TYPE = id("place_act");
        public static final StreamCodec<FriendlyByteBuf, Act> CODEC = StreamCodec.of((b, v) -> {
            b.writeVarInt(v.place);
            b.writeByte(v.what);
        }, b -> new Act(b.readVarInt(), b.readByte()));
        @Override public Type<Act> type() { return TYPE; }
    }

    public record Friend(UUID id, String name) {
        void write(FriendlyByteBuf b) {
            b.writeUUID(id);
            b.writeUtf(name, 32);
        }
        static Friend read(FriendlyByteBuf b) { return new Friend(b.readUUID(), b.readUtf(32)); }
    }

    /** Главный разрешает или запрещает игроку создавать места. */
    public record Allow(Friend who, boolean yes) implements CustomPacketPayload {
        public static final Type<Allow> TYPE = id("place_allow");
        public static final StreamCodec<FriendlyByteBuf, Allow> CODEC = StreamCodec.of((b, v) -> {
            v.who.write(b);
            b.writeBoolean(v.yes);
        }, b -> new Allow(Friend.read(b), b.readBoolean()));
        @Override public Type<Allow> type() { return TYPE; }
    }

    /** Все места сразу — при входе. clock — часы сервера; can — можно создавать; boss — можно всё и раздавать права. */
    public record All(long clock, boolean can, boolean boss, List<Friend> allowed, List<Place> places) implements CustomPacketPayload {
        public static final Type<All> TYPE = id("place_all");
        public static final StreamCodec<FriendlyByteBuf, All> CODEC = StreamCodec.of((b, v) -> {
            b.writeLong(v.clock);
            b.writeBoolean(v.can);
            b.writeBoolean(v.boss);
            b.writeVarInt(v.allowed.size());
            for (Friend f : v.allowed) f.write(b);
            b.writeVarInt(v.places.size());
            for (Place p : v.places) p.write(b);
        }, b -> {
            long c = b.readLong();
            boolean can = b.readBoolean(), boss = b.readBoolean();
            int n = b.readVarInt();
            List<Friend> f = new ArrayList<>();
            for (int i = 0; i < n; i++) f.add(Friend.read(b));
            n = b.readVarInt();
            List<Place> p = new ArrayList<>();
            for (int i = 0; i < n; i++) p.add(Place.read(b));
            return new All(c, can, boss, f, p);
        });
        @Override public Type<All> type() { return TYPE; }
    }

    /** Одно место изменилось. */
    public record One(long clock, Place place) implements CustomPacketPayload {
        public static final Type<One> TYPE = id("place_one");
        public static final StreamCodec<FriendlyByteBuf, One> CODEC = StreamCodec.of((b, v) -> {
            b.writeLong(v.clock);
            v.place.write(b);
        }, b -> new One(b.readLong(), Place.read(b)));
        @Override public Type<One> type() { return TYPE; }
    }

    public record Gone(int place) implements CustomPacketPayload {
        public static final Type<Gone> TYPE = id("place_gone");
        public static final StreamCodec<FriendlyByteBuf, Gone> CODEC = StreamCodec.of((b, v) -> b.writeVarInt(v.place), b -> new Gone(b.readVarInt()));
        @Override public Type<Gone> type() { return TYPE; }
    }

    /** Не вышло: full — на сервере кончилось место под песни, many — слишком много мест. */
    public record Oops(String why) implements CustomPacketPayload {
        public static final Type<Oops> TYPE = id("place_oops");
        public static final StreamCodec<FriendlyByteBuf, Oops> CODEC = StreamCodec.of((b, v) -> b.writeUtf(v.why, 16), b -> new Oops(b.readUtf(16)));
        @Override public Type<Oops> type() { return TYPE; }
    }

    /** Сервер просит файл у того, кто поставил песню; пустой ключ — больше ничего не нужно. */
    public record Want(String key, int size, String title) implements CustomPacketPayload {
        public static final Type<Want> TYPE = id("place_want");
        public static final StreamCodec<FriendlyByteBuf, Want> CODEC = StreamCodec.of((b, v) -> {
            b.writeUtf(v.key, 32);
            b.writeVarInt(v.size);
            b.writeUtf(v.title, 100);
        }, b -> new Want(b.readUtf(32), b.readVarInt(), b.readUtf(100)));
        @Override public Type<Want> type() { return TYPE; }
    }

    /** Кусок файла на сервер; off = -1 — файла у меня нет. */
    public record Up(String key, int off, byte[] data) implements CustomPacketPayload {
        public static final Type<Up> TYPE = id("place_up");
        public static final StreamCodec<FriendlyByteBuf, Up> CODEC = StreamCodec.of((b, v) -> {
            b.writeUtf(v.key, 32);
            b.writeInt(v.off);
            b.writeByteArray(v.data);
        }, b -> new Up(b.readUtf(32), b.readInt(), b.readByteArray(CHUNK)));
        @Override public Type<Up> type() { return TYPE; }
    }

    /** Игроку нужна песня; пустой ключ — уже не нужна. */
    public record Need(String key) implements CustomPacketPayload {
        public static final Type<Need> TYPE = id("place_need");
        public static final StreamCodec<FriendlyByteBuf, Need> CODEC = StreamCodec.of((b, v) -> b.writeUtf(v.key, 32), b -> new Need(b.readUtf(32)));
        @Override public Type<Need> type() { return TYPE; }
    }

    public record Down(String key, int size, int off, byte[] data) implements CustomPacketPayload {
        public static final Type<Down> TYPE = id("place_down");
        public static final StreamCodec<FriendlyByteBuf, Down> CODEC = StreamCodec.of((b, v) -> {
            b.writeUtf(v.key, 32);
            b.writeVarInt(v.size);
            b.writeVarInt(v.off);
            b.writeByteArray(v.data);
        }, b -> new Down(b.readUtf(32), b.readVarInt(), b.readVarInt(), b.readByteArray(CHUNK)));
        @Override public Type<Down> type() { return TYPE; }
    }

    public static void register(PayloadRegistrar r) {
        r.playToServer(Save.TYPE, Save.CODEC, (p, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer s) Places.save(s, p.place()); }));
        r.playToServer(Act.TYPE, Act.CODEC, (p, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer s) Places.act(s, p.place(), p.what()); }));
        r.playToServer(Allow.TYPE, Allow.CODEC, (p, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer s) Places.allow(s, p.who(), p.yes()); }));
        r.playToServer(Up.TYPE, Up.CODEC, (p, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer s) Places.up(s, p); }));
        r.playToServer(Need.TYPE, Need.CODEC, (p, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer s) Places.need(s, p.key()); }));
        r.playToClient(All.TYPE, All.CODEC, (p, c) -> c.enqueueWork(() -> ClientAccess.place(p)));
        r.playToClient(One.TYPE, One.CODEC, (p, c) -> c.enqueueWork(() -> ClientAccess.place(p)));
        r.playToClient(Gone.TYPE, Gone.CODEC, (p, c) -> c.enqueueWork(() -> ClientAccess.place(p)));
        r.playToClient(Oops.TYPE, Oops.CODEC, (p, c) -> c.enqueueWork(() -> ClientAccess.place(p)));
        r.playToClient(Want.TYPE, Want.CODEC, (p, c) -> c.enqueueWork(() -> ClientAccess.place(p)));
        r.playToClient(Down.TYPE, Down.CODEC, (p, c) -> c.enqueueWork(() -> ClientAccess.place(p)));
    }

    private PlaceNet() {}
}
