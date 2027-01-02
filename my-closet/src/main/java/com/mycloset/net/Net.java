package com.mycloset.net;

import com.mycloset.MyCloset;
import com.mycloset.client.ClientHooks;
import com.mycloset.wear.Wardrobe;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class Net {
    public static final int RACK = 0, MIRROR_SET = 1, MIRROR_PART = 2, DAY = 3, PAY = 4, HOOD = 5, STRIP = 6, WEAR = 7, TAKE = 8, OPEN = 9, MOVE = 10, SCROLL = 11;

    /** Нажатие: на что, где стоит и что именно (место на вешалке, номер наряда, часть одежды). */
    public record Act(int what, BlockPos pos, int arg) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(MyCloset.id("act"));
        static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.of((b, v) -> {
            b.writeByte(v.what);
            b.writeBlockPos(v.pos);
            b.writeShort(v.arg);
        }, b -> new Act(b.readByte(), b.readBlockPos(), b.readShort()));
        @Override public Type<Act> type() { return TYPE; }
    }

    /** Что надето на игроке: свои вещи и примерка. */
    public record Wear(int entity, int[] worn, int[] trial, boolean hood) implements CustomPacketPayload {
        public static final Type<Wear> TYPE = new Type<>(MyCloset.id("wear"));
        static final StreamCodec<RegistryFriendlyByteBuf, Wear> CODEC = StreamCodec.of((b, v) -> {
            b.writeVarInt(v.entity);
            for (int i : v.worn) b.writeShort(i);                          // вещей больше, чем влезает в байт
            for (int i : v.trial) b.writeShort(i);
            b.writeBoolean(v.hood);
        }, b -> new Wear(b.readVarInt(), new int[]{b.readShort(), b.readShort(), b.readShort(), b.readShort()}, new int[]{b.readShort(), b.readShort(), b.readShort(), b.readShort()}, b.readBoolean()));
        @Override public Type<Wear> type() { return TYPE; }
    }

    /** Что лежит в своём рюкзаке; получает только хозяин. */
    public record Bag(List<ItemStack> items) implements CustomPacketPayload {
        public static final Type<Bag> TYPE = new Type<>(MyCloset.id("bag"));
        static final StreamCodec<RegistryFriendlyByteBuf, Bag> CODEC = ItemStack.OPTIONAL_LIST_STREAM_CODEC.map(Bag::new, Bag::items);
        @Override public Type<Bag> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("2");
        r.playToServer(Act.TYPE, Act.CODEC, (v, c) -> { if (c.player() instanceof ServerPlayer p) Wardrobe.act(p, v); });
        r.playToClient(Wear.TYPE, Wear.CODEC, (v, c) -> ClientHooks.wear(v));
        r.playToClient(Bag.TYPE, Bag.CODEC, (v, c) -> ClientHooks.bag(v.items()));
    }

    private Net() {}
}
