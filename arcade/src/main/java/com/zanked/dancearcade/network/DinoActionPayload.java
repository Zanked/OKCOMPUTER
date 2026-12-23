package com.zanked.dancearcade.network;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.block.DinoDentistBlockEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * action: 0=JOIN, 1=LEAVE, 2=HOVER_TOOTH, 3=PRESS_TOOTH, 4=RESET
 */
public record DinoActionPayload(BlockPos pos, int action, int toothIndex) implements CustomPacketPayload {
    public static final int ACTION_JOIN = 0;
    public static final int ACTION_LEAVE = 1;
    public static final int ACTION_HOVER = 2;
    public static final int ACTION_PRESS = 3;
    public static final int ACTION_RESET = 4;

    public static final Type<DinoActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "dino_action"));

    public static final StreamCodec<ByteBuf, DinoActionPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, DinoActionPayload::pos,
            ByteBufCodecs.VAR_INT, DinoActionPayload::action,
            ByteBufCodecs.VAR_INT, DinoActionPayload::toothIndex,
            DinoActionPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handleOnServer(final DinoActionPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            if (player.distanceToSqr(payload.pos().getX() + 0.5, payload.pos().getY() + 0.5, payload.pos().getZ() + 0.5) > 49.0) {
                return;
            }
            if (player.level().getBlockEntity(payload.pos()) instanceof DinoDentistBlockEntity be) {
                switch (payload.action()) {
                    case ACTION_JOIN -> be.joinPlayer(player);
                    case ACTION_LEAVE -> be.leavePlayer(player);
                    case ACTION_HOVER -> be.setHoveredTooth(player, payload.toothIndex());
                    case ACTION_PRESS -> be.pressTooth(player, payload.toothIndex());
                    case ACTION_RESET -> be.resetGame(player);
                }
            }
        });
    }
}
