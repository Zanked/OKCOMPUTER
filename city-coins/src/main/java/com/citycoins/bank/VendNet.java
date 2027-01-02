package com.citycoins.bank;

import com.citycoins.CityCoins;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Пакеты торгового автомата. Все проверки (права, расстояние, деньги) делает сервер. */
public final class VendNet {
    public static final int REFRESH = 0, BUY_CASH = 1, BUY_CARD = 2, ADD = 3, REMOVE = 4, PRICE = 5;
    public static final int R_NONE = 0, R_BOUGHT = 1, R_NO_FUNDS = 2, R_NO_CARD = 3, R_ADDED = 4, R_REMOVED = 5, R_PRICE = 6,
            R_FULL = 7, R_EMPTY_HAND = 8, R_DENIED = 9, R_CHANGED = 10;
    public static final int MAX_QTY = 16;

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(CityCoins.MODID, name));
    }

    /** Сервер -> клиент: деньги игрока и итог действия (сами товары клиент знает из блока). balance = -1 — своей карты нет. */
    public record State(BlockPos pos, long wallet, long balance, boolean admin, int result, long arg) implements CustomPacketPayload {
        public static final Type<State> TYPE = id("vend_state");
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.of((b, v) -> {
            b.writeBlockPos(v.pos); b.writeVarLong(v.wallet); b.writeLong(v.balance); b.writeBoolean(v.admin); b.writeVarInt(v.result); b.writeVarLong(v.arg);
        }, b -> new State(b.readBlockPos(), b.readVarLong(), b.readLong(), b.readBoolean(), b.readVarInt(), b.readVarLong()));
        @Override public Type<State> type() { return TYPE; }
    }

    /** Отпечаток предложения: по нему сервер понимает, что игрок нажал именно на этот товар с этой ценой. 0 не бывает. */
    public static long check(ItemStack s, long price) {
        return price * 1_000_003L + net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(s.getItem()) * 131L + s.getCount() + 1;
    }

    /** Клиент -> сервер: действие. index — место на витрине, n — количество или цена в центах, check — отпечаток товара (0 — без проверки). */
    public record Action(BlockPos pos, int kind, int index, long n, long check) implements CustomPacketPayload {
        public Action(BlockPos pos, int kind, int index, long n) {
            this(pos, kind, index, n, 0);
        }

        public static final Type<Action> TYPE = id("vend_action");
        public static final StreamCodec<FriendlyByteBuf, Action> CODEC = StreamCodec.of((b, v) -> {
            b.writeBlockPos(v.pos); b.writeVarInt(v.kind); b.writeVarInt(v.index); b.writeVarLong(v.n); b.writeLong(v.check);
        }, b -> new Action(b.readBlockPos(), b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readLong()));
        @Override public Type<Action> type() { return TYPE; }
    }

    /** Сервер -> все рядом: товар падает с полки в лоток. index — его место на витрине. */
    public record Drop(BlockPos pos, ItemStack stack, int index, int count) implements CustomPacketPayload {
        public static final Type<Drop> TYPE = id("vend_drop");
        public static final StreamCodec<RegistryFriendlyByteBuf, Drop> CODEC = StreamCodec.of((b, v) -> {
            b.writeBlockPos(v.pos); ItemStack.OPTIONAL_STREAM_CODEC.encode(b, v.stack); b.writeVarInt(v.index); b.writeVarInt(v.count);
        }, b -> new Drop(b.readBlockPos(), ItemStack.OPTIONAL_STREAM_CODEC.decode(b), b.readVarInt(), b.readVarInt()));
        @Override public Type<Drop> type() { return TYPE; }
    }

    public static void register(PayloadRegistrar r) {
        r.playToClient(Drop.TYPE, Drop.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.citycoins.client.ClientHooks.vendDrop(p)));
        r.playToClient(State.TYPE, State.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.citycoins.client.ClientHooks.vend(p)));
        r.playToServer(Action.TYPE, Action.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) VendServer.handle(sp, p);
        }));
    }

    private VendNet() {}
}
