package com.cinematicspawn;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Сценка досмотрена или пропущена: защита от урона больше не нужна. */
public record Done() implements CustomPacketPayload {
    public static final Type<Done> TYPE = new Type<>(CinematicSpawn.id("done"));
    public static final StreamCodec<FriendlyByteBuf, Done> CODEC = StreamCodec.unit(new Done());
    @Override public Type<Done> type() { return TYPE; }
}
