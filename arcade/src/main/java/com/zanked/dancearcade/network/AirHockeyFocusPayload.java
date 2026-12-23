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

/**
 * side: 1 = Player 1 (+Z front side), 2 = Player 2 (-Z far side)
 */
public record AirHockeyFocusPayload(BlockPos pos, boolean active, int side) implements CustomPacketPayload {
    public static final Type<AirHockeyFocusPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "air_hockey_focus"));

    public static final StreamCodec<ByteBuf, AirHockeyFocusPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, AirHockeyFocusPayload::pos,
            ByteBufCodecs.BOOL, AirHockeyFocusPayload::active,
            ByteBufCodecs.VAR_INT, AirHockeyFocusPayload::side,
            AirHockeyFocusPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handleOnClient(final AirHockeyFocusPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> ClientPacketHandlers.handleAirHockeyFocus(payload));
    }
}
