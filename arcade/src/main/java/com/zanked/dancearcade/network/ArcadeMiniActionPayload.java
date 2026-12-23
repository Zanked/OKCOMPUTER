package com.zanked.dancearcade.network;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.block.BoxingMachineBlockEntity;
import com.zanked.dancearcade.block.CatSlapBlockEntity;
import com.zanked.dancearcade.block.DuckPartyBlockEntity;
import com.zanked.dancearcade.block.FeedCapybaraBlockEntity;
import com.zanked.dancearcade.block.KingHammerBlockEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ArcadeMiniActionPayload(BlockPos pos, int action, float p1, float p2) implements CustomPacketPayload {
    public static final int ACTION_LEAVE     = 0;
    public static final int ACTION_PRIMARY   = 1;
    public static final int ACTION_RESTART   = 2;
    public static final int ACTION_SECONDARY = 3;

    public static final Type<ArcadeMiniActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "mini_arcade_action"));

    public static final StreamCodec<ByteBuf, ArcadeMiniActionPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ArcadeMiniActionPayload::pos,
            ByteBufCodecs.VAR_INT, ArcadeMiniActionPayload::action,
            ByteBufCodecs.FLOAT, ArcadeMiniActionPayload::p1,
            ByteBufCodecs.FLOAT, ArcadeMiniActionPayload::p2,
            ArcadeMiniActionPayload::new
    );

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handleOnServer(final ArcadeMiniActionPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            if (player.distanceToSqr(payload.pos().getX() + 0.5, payload.pos().getY() + 0.5, payload.pos().getZ() + 0.5) > 64.0) return;
            if (!Float.isFinite(payload.p1()) || !Float.isFinite(payload.p2())) return;
            BlockEntity be = player.level().getBlockEntity(payload.pos());
            if (be instanceof DuckPartyBlockEntity dp) {
                switch (payload.action()) {
                    case ACTION_LEAVE   -> dp.leavePlayer(player);
                    case ACTION_PRIMARY -> dp.shootAt(player, payload.p1(), payload.p2());
                    case ACTION_RESTART -> { if (dp.isSeated(player) && !dp.isPlaying()) dp.startRound(); }
                }
            } else if (be instanceof KingHammerBlockEntity kh) {
                switch (payload.action()) {
                    case ACTION_LEAVE   -> kh.leavePlayer(player);
                    case ACTION_PRIMARY -> kh.triggerSmash(player, payload.p1());
                }
            } else if (be instanceof BoxingMachineBlockEntity bx) {
                switch (payload.action()) {
                    case ACTION_LEAVE   -> bx.leavePlayer(player);
                    case ACTION_PRIMARY -> bx.triggerPunch(player, payload.p1());
                }
            } else if (be instanceof CatSlapBlockEntity cs) {
                switch (payload.action()) {
                    case ACTION_LEAVE   -> cs.leavePlayer(player);
                    case ACTION_PRIMARY -> cs.grabAt(player, payload.p1());
                    case ACTION_RESTART -> { if (cs.isSeated(player) && !cs.isPlaying()) cs.startRound(); }
                }
            } else if (be instanceof FeedCapybaraBlockEntity cp) {
                switch (payload.action()) {
                    case ACTION_LEAVE     -> cp.leavePlayer(player);
                    case ACTION_PRIMARY   -> cp.tossFood(player);
                    case ACTION_SECONDARY -> cp.cycleSnack(player);
                    case ACTION_RESTART   -> { if (cp.isSeated(player) && !cp.isPlaying()) cp.startRound(); }
                }
            }
        });
    }
}
