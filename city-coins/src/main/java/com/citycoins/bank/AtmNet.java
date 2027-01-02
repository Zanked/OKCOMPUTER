package com.citycoins.bank;

import com.citycoins.CityCoins;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Пакеты банкомата. Все проверки (расстояние, карта, PIN, суммы) делает сервер. */
public final class AtmNet {
    // действия клиента
    public static final int REFRESH = 0, ACTIVATE = 1, LOGIN = 2, DEPOSIT = 3, WITHDRAW = 4, CHANGE_PIN = 5, LOGOUT = 6, TRANSFER = 7, HISTORY = 8, RESET_PIN = 9;
    // статус карты
    public static final int NO_CARD = 0, UNBOUND = 1, FOREIGN = 2, NEED_PIN = 3, LOCKED = 4, OK = 5;
    // итог последнего действия
    public static final int R_NONE = 0, R_DEPOSIT = 1, R_WITHDRAW = 2, R_BAD_PIN = 3, R_NO_FUNDS = 4, R_NO_CASH = 5, R_PIN_CHANGED = 6,
            R_ACTIVATED = 7, R_LOCKED = 8, R_FAIL = 9, R_TOO_MUCH = 10,
            R_SENT = 11, R_NO_TARGET = 12, R_PIN_RESET = 13;

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(CityCoins.MODID, name));
    }

    /** Сервер -> клиент: открыть экран банкомата. */
    public record Open(BlockPos pos) implements CustomPacketPayload {
        public static final Type<Open> TYPE = id("atm_open");
        public static final StreamCodec<FriendlyByteBuf, Open> CODEC = StreamCodec.of((b, v) -> b.writeBlockPos(v.pos), b -> new Open(b.readBlockPos()));
        @Override public Type<Open> type() { return TYPE; }
    }

    /** Клиент -> сервер: действие. s1/s2 — PIN-коды, n — сумма в центах или номер купюры, m — режим. */
    public record Action(BlockPos pos, int kind, String s1, String s2, long n, int m) implements CustomPacketPayload {
        public static final Type<Action> TYPE = id("atm_action");
        public static final StreamCodec<FriendlyByteBuf, Action> CODEC = StreamCodec.of((b, v) -> {
            b.writeBlockPos(v.pos); b.writeVarInt(v.kind); b.writeUtf(v.s1, 16); b.writeUtf(v.s2, 16); b.writeVarLong(v.n); b.writeVarInt(v.m);
        }, b -> new Action(b.readBlockPos(), b.readVarInt(), b.readUtf(16), b.readUtf(16), b.readVarLong(), b.readVarInt()));
        @Override public Type<Action> type() { return TYPE; }
    }

    /** Сервер -> клиент: состояние карты и счёта. */
    public record State(int status, long balance, long wallet, String owner, int tier, int last4, boolean hasPin, int result, long arg, int extra)
            implements CustomPacketPayload {
        public static final Type<State> TYPE = id("atm_state");
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.of((b, v) -> {
            b.writeVarInt(v.status); b.writeVarLong(v.balance); b.writeVarLong(v.wallet); b.writeUtf(v.owner, 64); b.writeVarInt(v.tier);
            b.writeVarInt(v.last4); b.writeBoolean(v.hasPin); b.writeVarInt(v.result); b.writeVarLong(v.arg); b.writeVarInt(v.extra);
        }, b -> new State(b.readVarInt(), b.readVarLong(), b.readVarLong(), b.readUtf(64), b.readVarInt(), b.readVarInt(), b.readBoolean(),
                b.readVarInt(), b.readVarLong(), b.readVarInt()));
        @Override public Type<State> type() { return TYPE; }
    }

    /** Сервер -> клиент: история операций счёта (новые первыми). */
    public record History(List<Bank.Entry> entries) implements CustomPacketPayload {
        public static final Type<History> TYPE = id("atm_history");
        public static final StreamCodec<FriendlyByteBuf, History> CODEC = StreamCodec.of((b, v) -> {
            int n = Math.min(v.entries.size(), Bank.LOG_MAX);
            b.writeVarInt(n);
            for (int i = 0; i < n; i++) {
                Bank.Entry e = v.entries.get(i);
                b.writeVarInt(e.kind()); b.writeVarLong(e.cents()); b.writeUtf(Bank.cut(e.other(), Bank.NOTE_MAX), 32); b.writeVarLong(e.time());
            }
        }, b -> {
            int n = Math.min(b.readVarInt(), Bank.LOG_MAX);
            List<Bank.Entry> list = new ArrayList<>(n);
            for (int i = 0; i < n; i++) list.add(new Bank.Entry(b.readVarInt(), b.readVarLong(), b.readUtf(32), b.readVarLong()));
            return new History(list);
        });
        @Override public Type<History> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("5");
        r.playToClient(Open.TYPE, Open.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.citycoins.client.ClientHooks.open(p.pos())));
        r.playToClient(State.TYPE, State.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.citycoins.client.ClientHooks.state(p)));
        r.playToClient(History.TYPE, History.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.citycoins.client.ClientHooks.history(p.entries())));
        VendNet.register(r);
        r.playToServer(Action.TYPE, Action.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) AtmServer.handle(sp, p);
        }));
    }

    private AtmNet() {}
}
