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

public record DanceAudioPayload(BlockPos pos, int songIndex, boolean play) implements CustomPacketPayload {
    public static final Type<DanceAudioPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "dance_audio"));

    public static final StreamCodec<ByteBuf, DanceAudioPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, DanceAudioPayload::pos,
            ByteBufCodecs.VAR_INT, DanceAudioPayload::songIndex,
            ByteBufCodecs.BOOL, DanceAudioPayload::play,
            DanceAudioPayload::new
    );

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handleOnClient(final DanceAudioPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> ClientPacketHandlers.handleDanceAudio(payload));
    }
}
