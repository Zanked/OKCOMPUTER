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

public record ClawFocusPayload(BlockPos pos, boolean active) implements CustomPacketPayload {
    public static final Type<ClawFocusPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "claw_focus"));

    public static final StreamCodec<ByteBuf, ClawFocusPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ClawFocusPayload::pos,
            ByteBufCodecs.BOOL, ClawFocusPayload::active,
            ClawFocusPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handleOnClient(final ClawFocusPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> ClientPacketHandlers.handleClawFocus(payload));
    }
}
