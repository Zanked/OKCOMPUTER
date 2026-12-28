package com.garderob.net;

import com.garderob.Garderob;
import com.garderob.client.ClientHooks;
import com.garderob.wear.Wardrobe;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class Net {
    public static final int RACK = 0, MIRROR_SET = 1, MIRROR_PART = 2, DAY = 3, PAY = 4, HOOD = 5, STRIP = 6, WEAR = 7, TAKE = 8;

    /** Нажатие: на что, где стоит и что именно (место на вешалке, номер наряда, часть одежды). */
    public record Act(int what, BlockPos pos, int arg) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(Garderob.id("act"));
        static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.of((b, v) -> {
            b.writeByte(v.what);
            b.writeBlockPos(v.pos);
            b.writeByte(v.arg);
        }, b -> new Act(b.readByte(), b.readBlockPos(), b.readByte()));
        @Override public Type<Act> type() { return TYPE; }
    }

    /** Что надето на игроке: свои вещи и примерка. */
    public record Wear(int entity, int[] worn, int[] trial, boolean hood) implements CustomPacketPayload {
        public static final Type<Wear> TYPE = new Type<>(Garderob.id("wear"));
        static final StreamCodec<RegistryFriendlyByteBuf, Wear> CODEC = StreamCodec.of((b, v) -> {
            b.writeVarInt(v.entity);
            for (int i : v.worn) b.writeByte(i);
            for (int i : v.trial) b.writeByte(i);
            b.writeBoolean(v.hood);
        }, b -> new Wear(b.readVarInt(), new int[]{b.readByte(), b.readByte(), b.readByte()}, new int[]{b.readByte(), b.readByte(), b.readByte()}, b.readBoolean()));
        @Override public Type<Wear> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        r.playToServer(Act.TYPE, Act.CODEC, (v, c) -> { if (c.player() instanceof ServerPlayer p) Wardrobe.act(p, v); });
        r.playToClient(Wear.TYPE, Wear.CODEC, (v, c) -> ClientHooks.wear(v));
    }

    private Net() {}
}
