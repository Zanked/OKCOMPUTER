package com.retrotech.account;

import com.retrotech.RetroTech;
import com.retrotech.client.ClientAccess;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Пакеты аккаунта: список с отпечатками при входе, файл — только если он отличается, изменения — по мере правок. */
public final class AccountNet {
    /** Кусок на сервер и с сервера, байт. */
    public static final int UP = 28_000, DOWN = 400_000;

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, name));
    }

    public record Item(String name, long hash) {}

    /** world — номер мира; born — мир создан уже с аккаунтами (прежних данных у него быть не может). */
    public record Index(long world, boolean born, List<Item> files) implements CustomPacketPayload {
        public static final Type<Index> TYPE = id("account_index");
        public static final StreamCodec<FriendlyByteBuf, Index> CODEC = StreamCodec.of((b, v) -> {
            b.writeLong(v.world);
            b.writeBoolean(v.born);
            b.writeVarInt(v.files.size());
            for (Item i : v.files) {
                b.writeUtf(i.name, 100);
                b.writeLong(i.hash);
            }
        }, b -> {
            long w = b.readLong();
            boolean n = b.readBoolean();
            int k = Math.min(b.readVarInt(), Accounts.MAX_FILES);
            List<Item> l = new ArrayList<>(k);
            for (int i = 0; i < k; i++) l.add(new Item(b.readUtf(100), b.readLong()));
            return new Index(w, n, l);
        });
        @Override public Type<Index> type() { return TYPE; }
    }

    public record Get(String name) implements CustomPacketPayload {
        public static final Type<Get> TYPE = id("account_get");
        public static final StreamCodec<FriendlyByteBuf, Get> CODEC = StreamCodec.of((b, v) -> b.writeUtf(v.name, 100), b -> new Get(b.readUtf(100)));
        @Override public Type<Get> type() { return TYPE; }
    }

    /** size 0 — файла нет или он не читается. */
    public record Data(String name, long hash, int size, int off, byte[] data) implements CustomPacketPayload {
        public static final Type<Data> TYPE = id("account_data");
        public static final StreamCodec<FriendlyByteBuf, Data> CODEC = StreamCodec.of((b, v) -> {
            b.writeUtf(v.name, 100);
            b.writeLong(v.hash);
            b.writeVarInt(v.size);
            b.writeVarInt(v.off);
            b.writeByteArray(v.data);
        }, b -> new Data(b.readUtf(100), b.readLong(), b.readVarInt(), b.readVarInt(), b.readByteArray(DOWN)));
        @Override public Type<Data> type() { return TYPE; }
    }

    public record Put(String name, long hash, int size, int off, byte[] data) implements CustomPacketPayload {
        public static final Type<Put> TYPE = id("account_put");
        public static final StreamCodec<FriendlyByteBuf, Put> CODEC = StreamCodec.of((b, v) -> {
            b.writeUtf(v.name, 100);
            b.writeLong(v.hash);
            b.writeVarInt(v.size);
            b.writeVarInt(v.off);
            b.writeByteArray(v.data);
        }, b -> new Put(b.readUtf(100), b.readLong(), b.readVarInt(), b.readVarInt(), b.readByteArray(UP)));
        @Override public Type<Put> type() { return TYPE; }
    }

    public record Saved(String name, long hash, boolean ok) implements CustomPacketPayload {
        public static final Type<Saved> TYPE = id("account_saved");
        public static final StreamCodec<FriendlyByteBuf, Saved> CODEC = StreamCodec.of((b, v) -> {
            b.writeUtf(v.name, 100);
            b.writeLong(v.hash);
            b.writeBoolean(v.ok);
        }, b -> new Saved(b.readUtf(100), b.readLong(), b.readBoolean()));
        @Override public Type<Saved> type() { return TYPE; }
    }

    public static void register(PayloadRegistrar r) {
        r.playToClient(Index.TYPE, Index.CODEC, (p, c) -> c.enqueueWork(() -> ClientAccess.account(p)));
        r.playToClient(Data.TYPE, Data.CODEC, (p, c) -> c.enqueueWork(() -> ClientAccess.account(p)));
        r.playToClient(Saved.TYPE, Saved.CODEC, (p, c) -> c.enqueueWork(() -> ClientAccess.account(p)));
        r.playToServer(Get.TYPE, Get.CODEC, (p, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer s) Accounts.get(s, p.name()); }));
        r.playToServer(Put.TYPE, Put.CODEC, (p, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer s) Accounts.put(s, p); }));
    }

    private AccountNet() {}
}
