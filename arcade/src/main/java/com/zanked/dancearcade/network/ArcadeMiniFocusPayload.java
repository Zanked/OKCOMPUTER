package com.zanked.dancearcade.network;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.client.ClientPacketHandlers;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ArcadeMiniFocusPayload(BlockPos pos, int kind, boolean active) implements CustomPacketPayload {
    public static final int KIND_DUCK      = 1;
    public static final int KIND_HAMMER    = 2;
    public static final int KIND_BOXING    = 3;
    public static final int KIND_CAT_SLAP  = 5;
    public static final int KIND_FEED_CAPY = 7;
    /** Лавка призов: сервер о ней не сообщает, витрину открывает сам клиент. */
    public static final int KIND_SHOP      = 9;

    public static final Type<ArcadeMiniFocusPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "mini_arcade_focus"));

    public static final StreamCodec<ByteBuf, ArcadeMiniFocusPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ArcadeMiniFocusPayload::pos,
            ByteBufCodecs.VAR_INT, ArcadeMiniFocusPayload::kind,
            ByteBufCodecs.BOOL, ArcadeMiniFocusPayload::active,
            ArcadeMiniFocusPayload::new
    );

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handleOnClient(final ArcadeMiniFocusPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> ClientPacketHandlers.handleMiniArcadeFocus(payload));
    }
}
