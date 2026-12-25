package com.zanked.dancearcade.network;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.block.PrizeShopBlockEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** «Беру вот это». Номер завоза нужен, чтобы не купить другой приз, если полки обновились в тот же миг. */
public record ShopBuyPayload(BlockPos pos, int slot, long turn, boolean dollars) implements CustomPacketPayload {
    public static final Type<ShopBuyPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "shop_buy"));
    public static final StreamCodec<ByteBuf, ShopBuyPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ShopBuyPayload::pos,
            ByteBufCodecs.VAR_INT, ShopBuyPayload::slot,
            ByteBufCodecs.VAR_LONG, ShopBuyPayload::turn,
            ByteBufCodecs.BOOL, ShopBuyPayload::dollars,
            ShopBuyPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handleOnServer(ShopBuyPayload p, IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            if (player.isSpectator() || !player.isAlive() || player.distanceToSqr(p.pos().getX() + 0.5, p.pos().getY() + 0.5, p.pos().getZ() + 0.5) > 64.0) return;
            if (player.level().isLoaded(p.pos()) && player.level().getBlockEntity(p.pos()) instanceof PrizeShopBlockEntity shop) {
                if (p.slot() >= com.zanked.dancearcade.game.PrizeShelf.SIZE) shop.buyPlays(player, p.slot() - com.zanked.dancearcade.game.PrizeShelf.SIZE);
                else shop.buy(player, p.slot(), p.turn(), p.dollars());
            }
        });
    }
}
