package com.zanked.dancearcade.network;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.block.ClawMachineBlockEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ClawActionPayload(BlockPos pos, int action, float targetX, float targetZ) implements CustomPacketPayload {
    public static final int ACTION_LEAVE = 0;
    public static final int ACTION_MOVE  = 1;
    public static final int ACTION_DROP  = 2;

    public static final Type<ClawActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "claw_action"));

    public static final StreamCodec<ByteBuf, ClawActionPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ClawActionPayload::pos,
            ByteBufCodecs.VAR_INT, ClawActionPayload::action,
            ByteBufCodecs.FLOAT, ClawActionPayload::targetX,
            ByteBufCodecs.FLOAT, ClawActionPayload::targetZ,
            ClawActionPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handleOnServer(final ClawActionPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            if (player.distanceToSqr(payload.pos().getX() + 0.5, payload.pos().getY() + 0.5, payload.pos().getZ() + 0.5) > 64.0) {
                return;
            }
            if (!Float.isFinite(payload.targetX()) || !Float.isFinite(payload.targetZ())) return;
            if (player.level().getBlockEntity(payload.pos()) instanceof ClawMachineBlockEntity be) {
                switch (payload.action()) {
                    case ACTION_LEAVE -> be.leavePlayer(player);
                    case ACTION_MOVE  -> be.setClawTarget(player, payload.targetX(), payload.targetZ());
                    case ACTION_DROP  -> be.triggerDrop(player);
                }
            }
        });
    }
}
