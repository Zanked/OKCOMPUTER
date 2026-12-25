package com.zanked.dancearcade.network;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.client.TicketFeed;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Из автомата поползла лента билетов (или лавка их проглотила). Сами билеты уже выданы, это только зрелище. */
public record TicketPayload(BlockPos pos, int count, boolean gold, boolean eat, int player) implements CustomPacketPayload {
    public static final Type<TicketPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "tickets"));
    public static final StreamCodec<ByteBuf, TicketPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, TicketPayload::pos,
            ByteBufCodecs.VAR_INT, TicketPayload::count,
            ByteBufCodecs.BOOL, TicketPayload::gold,
            ByteBufCodecs.BOOL, TicketPayload::eat,
            ByteBufCodecs.VAR_INT, TicketPayload::player,
            TicketPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void send(ServerLevel level, BlockPos pos, int count, boolean gold, boolean eat, Player player) {
        PacketDistributor.sendToPlayersNear(level, null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 40, new TicketPayload(pos, count, gold, eat, player.getId()));
    }

    /** Долларов на приз не хватило: лавка покажет это на карточке. */
    public static void poor(net.minecraft.server.level.ServerPlayer player, BlockPos pos) {
        PacketDistributor.sendToPlayer(player, new TicketPayload(pos, 0, false, false, POOR));
    }

    public static final int POOR = -1;

    public static void handleOnClient(TicketPayload p, IPayloadContext context) {
        context.enqueueWork(() -> TicketFeed.start(p));
    }
}
