package com.citygarage.net;

import com.citygarage.CityGarage;
import com.citygarage.client.ClientHooks;
import com.citygarage.entity.CarEntity;
import com.citygarage.radio.Radio;
import com.citygarage.radio.Relay;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Пакеты мода. Клиент присылает желания, а сидит ли он в этой машине — проверяет сервер. */
public final class Net {
    /** Действия из машины. */
    public static final int HORN = 0, LIGHTS = 1, CRASH = 2, POWER = 3, VOLUME = 4, TOUCH = 5, STATION = 6, NEXT = 7, PREV = 8, FUEL = 9;
    public static final int UP = 24_000, DOWN = 16_000, MAX_SONG = 32 << 20;

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) { return new CustomPacketPayload.Type<>(CityGarage.id(name)); }
    private static <T> StreamCodec<FriendlyByteBuf, T> codec(BiConsumer<FriendlyByteBuf, T> w, Function<FriendlyByteBuf, T> r) { return StreamCodec.of(w::accept, r::apply); }

    // ---------------------------------------------------------------- водитель → сервер
    public record Drive(int car, double x, double y, double z, float yaw, float pitch, float roll, float speed, float steer, byte flags) implements CustomPacketPayload {
        public static final Type<Drive> TYPE = Net.type("drive");
        public static final StreamCodec<FriendlyByteBuf, Drive> CODEC = codec((b, v) -> {
            b.writeVarInt(v.car);
            b.writeDouble(v.x);
            b.writeDouble(v.y);
            b.writeDouble(v.z);
            b.writeFloat(v.yaw);
            b.writeFloat(v.pitch);
            b.writeFloat(v.roll);
            b.writeFloat(v.speed);
            b.writeFloat(v.steer);
            b.writeByte(v.flags);
        }, b -> new Drive(b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readByte()));
        @Override public Type<Drive> type() { return TYPE; }
    }

    public record Key(int car, int what, int arg, String s) implements CustomPacketPayload {
        public static final Type<Key> TYPE = Net.type("key");
        public static final StreamCodec<FriendlyByteBuf, Key> CODEC = codec((b, v) -> {
            b.writeVarInt(v.car);
            b.writeByte(v.what);
            b.writeVarInt(v.arg);
            b.writeUtf(v.s, 128);
        }, b -> new Key(b.readVarInt(), b.readByte(), b.readVarInt(), b.readUtf(128)));
        @Override public Type<Key> type() { return TYPE; }
    }

    /** Не досматривать сценку у колонки. */
    public record Skip(net.minecraft.core.BlockPos pump) implements CustomPacketPayload {
        public static final Type<Skip> TYPE = Net.type("skip");
        public static final StreamCodec<FriendlyByteBuf, Skip> CODEC = codec((b, v) -> b.writeBlockPos(v.pump), b -> new Skip(b.readBlockPos()));
        @Override public Type<Skip> type() { return TYPE; }
    }

    // ---------------------------------------------------------------- радио
    /** Что играет. kind: 0 — тишина, 1 — запись из мода, 2 — песня игрока, 3 — своя реклама игрока. */
    public record Item(int kind, String key, String title, String artist, int ms, int size) {
        public static final Item NONE = new Item(0, "", "", "", 0, 0);
        static void write(FriendlyByteBuf b, Item v) {
            b.writeByte(v.kind);
            b.writeUtf(v.key, 40);
            b.writeUtf(v.title, 160);
            b.writeUtf(v.artist, 160);
            b.writeVarInt(v.ms);
            b.writeVarInt(v.size);
        }
        static Item read(FriendlyByteBuf b) { return new Item(b.readByte(), b.readUtf(40), b.readUtf(160), b.readUtf(160), b.readVarInt(), b.readVarInt()); }
    }

    public record RadioState(int car, boolean on, int volume, String station, int seq, Item now, int at, Item next, String dj, boolean empty) implements CustomPacketPayload {
        public static final Type<RadioState> TYPE = Net.type("radio");
        public static final StreamCodec<FriendlyByteBuf, RadioState> CODEC = codec((b, v) -> {
            b.writeVarInt(v.car);
            b.writeBoolean(v.on);
            b.writeByte(v.volume);
            b.writeUtf(v.station, 128);
            b.writeVarInt(v.seq);
            Item.write(b, v.now);
            b.writeVarInt(v.at);
            Item.write(b, v.next);
            b.writeUtf(v.dj, 64);
            b.writeBoolean(v.empty);
        }, b -> new RadioState(b.readVarInt(), b.readBoolean(), b.readByte(), b.readUtf(128), b.readVarInt(), Item.read(b), b.readVarInt(), Item.read(b), b.readUtf(64), b.readBoolean()));
        @Override public Type<RadioState> type() { return TYPE; }
    }

    /** Сервер просит у хозяина музыки следующую песню или рекламу. */
    public record Ask(int car, boolean ad, String station, String last, int limit) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = Net.type("ask");
        public static final StreamCodec<FriendlyByteBuf, Ask> CODEC = codec((b, v) -> {
            b.writeVarInt(v.car);
            b.writeBoolean(v.ad);
            b.writeUtf(v.station, 128);
            b.writeUtf(v.last, 40);
            b.writeVarInt(v.limit);
        }, b -> new Ask(b.readVarInt(), b.readBoolean(), b.readUtf(128), b.readUtf(40), b.readVarInt()));
        @Override public Type<Ask> type() { return TYPE; }
    }

    /** Ответ на Ask или песня, выбранная на магнитоле (now). Пустой ключ — ничего нет. */
    public record Song(int car, Item song, boolean ad, boolean now) implements CustomPacketPayload {
        public static final Type<Song> TYPE = Net.type("song");
        public static final StreamCodec<FriendlyByteBuf, Song> CODEC = codec((b, v) -> {
            b.writeVarInt(v.car);
            Item.write(b, v.song);
            b.writeBoolean(v.ad);
            b.writeBoolean(v.now);
        }, b -> new Song(b.readVarInt(), Item.read(b), b.readBoolean(), b.readBoolean()));
        @Override public Type<Song> type() { return TYPE; }
    }

    /** Файл песни: клиент просит (Need), сервер просит у хозяина (Give), куски ходят в обе стороны (Chunk). */
    public record Need(String key) implements CustomPacketPayload {
        public static final Type<Need> TYPE = Net.type("need");
        public static final StreamCodec<FriendlyByteBuf, Need> CODEC = codec((b, v) -> b.writeUtf(v.key, 40), b -> new Need(b.readUtf(40)));
        @Override public Type<Need> type() { return TYPE; }
    }

    public record Give(String key) implements CustomPacketPayload {
        public static final Type<Give> TYPE = Net.type("give");
        public static final StreamCodec<FriendlyByteBuf, Give> CODEC = codec((b, v) -> b.writeUtf(v.key, 40), b -> new Give(b.readUtf(40)));
        @Override public Type<Give> type() { return TYPE; }
    }

    public record Chunk(String key, int size, int off, byte[] data) implements CustomPacketPayload {
        public static final Type<Chunk> TYPE = Net.type("chunk");
        public static final StreamCodec<FriendlyByteBuf, Chunk> CODEC = codec((b, v) -> {
            b.writeUtf(v.key, 40);
            b.writeVarInt(v.size);
            b.writeVarInt(v.off);
            b.writeByteArray(v.data);
        }, b -> new Chunk(b.readUtf(40), b.readVarInt(), b.readVarInt(), b.readByteArray(30_000)));
        @Override public Type<Chunk> type() { return TYPE; }
    }

    // ----------------------------------------------------------------
    public static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("4");
        r.playToServer(Drive.TYPE, Drive.CODEC, (v, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer p && p.getVehicle() instanceof CarEntity car && car.getId() == v.car) car.driven(p, v); }));
        r.playToServer(Key.TYPE, Key.CODEC, (v, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer p && p.getVehicle() instanceof CarEntity car && car.getId() == v.car) key(p, car, v); }));
        r.playToServer(Skip.TYPE, Skip.CODEC, (v, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer p && p.level().isLoaded(v.pump) && p.level().getBlockEntity(v.pump) instanceof com.citygarage.block.PumpBlockEntity b) b.skip(p); }));
        r.playToServer(Song.TYPE, Song.CODEC, (v, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer p) Radio.song(p, v); }));
        r.playToServer(Need.TYPE, Need.CODEC, (v, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer p) Relay.need(p, v.key); }));
        r.playToServer(Chunk.TYPE, Chunk.CODEC, (v, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer p) Relay.chunk(p, v); }));
        r.playToClient(RadioState.TYPE, RadioState.CODEC, (v, c) -> c.enqueueWork(() -> ClientHooks.radio(v)));
        r.playToClient(Ask.TYPE, Ask.CODEC, (v, c) -> c.enqueueWork(() -> ClientHooks.ask(v)));
        r.playToClient(Give.TYPE, Give.CODEC, (v, c) -> c.enqueueWork(() -> ClientHooks.give(v)));
        r.playToClient(Down.TYPE, Down.CODEC, (v, c) -> c.enqueueWork(() -> ClientHooks.chunk(v)));
    }

    /** Кусок файла от сервера слушателю. */
    public record Down(String key, int size, int off, byte[] data) implements CustomPacketPayload {
        public static final Type<Down> TYPE = Net.type("down");
        public static final StreamCodec<FriendlyByteBuf, Down> CODEC = codec((b, v) -> {
            b.writeUtf(v.key, 40);
            b.writeVarInt(v.size);
            b.writeVarInt(v.off);
            b.writeByteArray(v.data);
        }, b -> new Down(b.readUtf(40), b.readVarInt(), b.readVarInt(), b.readByteArray(64_000)));
        @Override public Type<Down> type() { return TYPE; }
    }

    private static void key(ServerPlayer p, CarEntity car, Key v) {
        switch (v.what) {
            case HORN -> {
                if (car.honk()) car.level().playSound(null, car.getX(), car.getY() + 0.8, car.getZ(), car.kind() == com.citygarage.Kind.BICYCLE ? CityGarage.BELL.get() : CityGarage.HORN.get(), SoundSource.NEUTRAL, 1.6F, car.kind().horn);
            }
            case LIGHTS -> {
                car.flag(CarEntity.LIGHTS, !car.flag(CarEntity.LIGHTS));
                car.level().playSound(null, car.getX(), car.getY() + 0.8, car.getZ(), CityGarage.TAP.get(), SoundSource.NEUTRAL, 0.5F, 0.8F);
            }
            case FUEL -> {
                com.citygarage.block.PumpBlockEntity b = car.place(p) == 0 ? com.citygarage.block.Refuel.near(car) : null;
                if (b != null) b.buy(p, car);
            }
            case CRASH -> car.level().playSound(p, car.getX(), car.getY() + 0.7, car.getZ(), CityGarage.CRASH.get(), SoundSource.NEUTRAL, Math.max(0, Math.min(100, v.arg)) / 100F, 1F);
            default -> { if (car.kind().bike == null && car.place(p) < 2) car.radio().key(p, v); }
        }
    }

    private Net() {}
}
