package com.zanked.dancearcade.network;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.block.WhacAMoleBlockEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * action: 0=START/RESTART, 1=LEAVE, 2=HOVER_HOLE, 3=WHACK_HOLE
 */
public record MoleActionPayload(BlockPos pos, int action, int holeIndex) implements CustomPacketPayload {
    public static final int ACTION_START = 0;
    public static final int ACTION_LEAVE = 1;
    public static final int ACTION_HOVER = 2;
    public static final int ACTION_WHACK = 3;

    public static final Type<MoleActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "mole_action"));

    public static final StreamCodec<ByteBuf, MoleActionPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, MoleActionPayload::pos,
            ByteBufCodecs.VAR_INT, MoleActionPayload::action,
            ByteBufCodecs.VAR_INT, MoleActionPayload::holeIndex,
            MoleActionPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handleOnServer(final MoleActionPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            if (player.distanceToSqr(payload.pos().getX() + 0.5, payload.pos().getY() + 0.5, payload.pos().getZ() + 0.5) > 49.0) {
                return;
            }
            if (player.level().getBlockEntity(payload.pos()) instanceof WhacAMoleBlockEntity be) {
                switch (payload.action()) {
                    case ACTION_START -> { if (!be.isPlaying()) be.startGame(player); }
                    case ACTION_LEAVE -> be.stopIfPlayer(player);
                    case ACTION_HOVER -> be.setHoverHole(player, payload.holeIndex());
                    case ACTION_WHACK -> be.whackHole(player, payload.holeIndex());
                }
            }
        });
    }
}
