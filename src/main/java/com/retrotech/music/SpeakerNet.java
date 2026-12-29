package com.retrotech.music;

import com.retrotech.RetroTech;
import com.retrotech.client.ClientAccess;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Пакеты «колонки»: что играет, кому слышно и сама песня кусочками — только тем, кто рядом и у кого её нет. */
public final class SpeakerNet {
    public static final int MAX_SONG = 24 << 20, UP = 14_000, DOWN = 24_000;

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, name));
    }

    static boolean goodKey(String k) {
        return k.length() >= 3 && k.length() <= 30 && k.matches("[0-9a-f]+-[0-9a-f]+");
    }

    /** Песня: key — отпечаток файла, seq меняется при новой песне, перемотке и снятии с паузы. */
    public record Song(int seq, String key, int size, String title, String artist, int ms, int seconds, int volume, boolean phone, BlockPos pos) {
        void write(FriendlyByteBuf b) {
            b.writeVarInt(seq);
            b.writeUtf(key, 32);
            b.writeVarInt(size);
            b.writeUtf(title, 100);
            b.writeUtf(artist, 100);
            b.writeVarInt(ms);
            b.writeVarInt(seconds);
            b.writeByte(volume);
            b.writeBoolean(phone);
            b.writeBlockPos(pos);
        }

        static Song read(FriendlyByteBuf b) {
            return new Song(b.readVarInt(), b.readUtf(32), b.readVarInt(), b.readUtf(100), b.readUtf(100), b.readVarInt(), b.readVarInt(), b.readByte(), b.readBoolean(), b.readBlockPos());
        }

        Song at(int now) {
            return new Song(seq, key, size, title, artist, now, seconds, volume, phone, pos);
        }

        boolean ok() {
            return goodKey(key) && size > 0 && size <= MAX_SONG && ms >= 0 && seconds >= 0 && volume >= 0 && volume <= 100;
        }
    }

    /** Хозяин: колонка играет. */
    public record Play(Song song) implements CustomPacketPayload {
        public static final Type<Play> TYPE = id("speaker_play");
        public static final StreamCodec<FriendlyByteBuf, Play> CODEC = StreamCodec.of((b, v) -> v.song.write(b), b -> new Play(Song.read(b)));
        @Override public Type<Play> type() { return TYPE; }
    }

    /** Хозяин: замолчала. */
    public record Stop() implements CustomPacketPayload {
        public static final Type<Stop> TYPE = id("speaker_stop");
        public static final StreamCodec<FriendlyByteBuf, Stop> CODEC = StreamCodec.unit(new Stop());
        @Override public Type<Stop> type() { return TYPE; }
    }

    /** Слушателю: у owner (существо entity) играет песня; ms — где она сейчас. */
    public record Hear(UUID owner, int entity, Song song) implements CustomPacketPayload {
        public static final Type<Hear> TYPE = id("speaker_hear");
        public static final StreamCodec<FriendlyByteBuf, Hear> CODEC = StreamCodec.of((b, v) -> {
            b.writeUUID(v.owner);
            b.writeVarInt(v.entity);
            v.song.write(b);
        }, b -> new Hear(b.readUUID(), b.readVarInt(), Song.read(b)));
        @Override public Type<Hear> type() { return TYPE; }
    }

    public record Hush(UUID owner) implements CustomPacketPayload {
        public static final Type<Hush> TYPE = id("speaker_hush");
        public static final StreamCodec<FriendlyByteBuf, Hush> CODEC = StreamCodec.of((b, v) -> b.writeUUID(v.owner), b -> new Hush(b.readUUID()));
        @Override public Type<Hush> type() { return TYPE; }
    }

    /** Слушатель: у меня нет этого файла. */
    public record Need(String key) implements CustomPacketPayload {
        public static final Type<Need> TYPE = id("speaker_need");
        public static final StreamCodec<FriendlyByteBuf, Need> CODEC = StreamCodec.of((b, v) -> b.writeUtf(v.key, 32), b -> new Need(b.readUtf(32)));
        @Override public Type<Need> type() { return TYPE; }
    }

    /** Хозяину: пришли файл. */
    public record Give(String key) implements CustomPacketPayload {
        public static final Type<Give> TYPE = id("speaker_give");
        public static final StreamCodec<FriendlyByteBuf, Give> CODEC = StreamCodec.of((b, v) -> b.writeUtf(v.key, 32), b -> new Give(b.readUtf(32)));
        @Override public Type<Give> type() { return TYPE; }
    }

    public record Chunk(String key, int off, byte[] data) implements CustomPacketPayload {
        public static final Type<Chunk> TYPE = id("speaker_chunk");
        public static final StreamCodec<FriendlyByteBuf, Chunk> CODEC = StreamCodec.of((b, v) -> {
            b.writeUtf(v.key, 32);
            b.writeVarInt(v.off);
            b.writeByteArray(v.data);
        }, b -> new Chunk(b.readUtf(32), b.readVarInt(), b.readByteArray(UP)));
        @Override public Type<Chunk> type() { return TYPE; }
    }

    public record Down(String key, int size, int off, byte[] data) implements CustomPacketPayload {
        public static final Type<Down> TYPE = id("speaker_down");
        public static final StreamCodec<FriendlyByteBuf, Down> CODEC = StreamCodec.of((b, v) -> {
            b.writeUtf(v.key, 32);
            b.writeVarInt(v.size);
            b.writeVarInt(v.off);
            b.writeByteArray(v.data);
        }, b -> new Down(b.readUtf(32), b.readVarInt(), b.readVarInt(), b.readByteArray(DOWN)));
        @Override public Type<Down> type() { return TYPE; }
    }

    public static void register(PayloadRegistrar r) {
        r.playToServer(Play.TYPE, Play.CODEC, (p, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer s) Speakers.play(s, p.song()); }));
        r.playToServer(Stop.TYPE, Stop.CODEC, (p, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer s) Speakers.stop(s); }));
        r.playToServer(Need.TYPE, Need.CODEC, (p, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer s) Speakers.need(s, p.key()); }));
        r.playToServer(Chunk.TYPE, Chunk.CODEC, (p, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer s) Speakers.chunk(s, p); }));
        r.playToClient(Hear.TYPE, Hear.CODEC, (p, c) -> c.enqueueWork(() -> ClientAccess.speaker(p)));
        r.playToClient(Hush.TYPE, Hush.CODEC, (p, c) -> c.enqueueWork(() -> ClientAccess.speaker(p)));
        r.playToClient(Give.TYPE, Give.CODEC, (p, c) -> c.enqueueWork(() -> ClientAccess.speaker(p)));
        r.playToClient(Down.TYPE, Down.CODEC, (p, c) -> c.enqueueWork(() -> ClientAccess.speaker(p)));
    }

    private SpeakerNet() {}
}
