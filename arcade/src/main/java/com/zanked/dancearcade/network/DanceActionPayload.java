package com.zanked.dancearcade.network;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.block.ArcadeMachineBlockEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record DanceActionPayload(BlockPos pos, int lane) implements CustomPacketPayload {
    public static final Type<DanceActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "dance_action"));

    public static final StreamCodec<ByteBuf, DanceActionPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, DanceActionPayload::pos,
            ByteBufCodecs.VAR_INT, DanceActionPayload::lane,
            DanceActionPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handleOnServer(final DanceActionPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            if (player.level().getBlockEntity(payload.pos()) instanceof ArcadeMachineBlockEntity be) {
                be.handleLanePress(player, payload.lane());
            }
        });
    }
}
