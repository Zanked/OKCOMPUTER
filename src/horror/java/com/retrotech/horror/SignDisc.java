package com.retrotech.horror;

import com.retrotech.block.ComputerBlockEntity;
import com.retrotech.net.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Игра пройдена: на диске в этом компьютере появляется имя игрока. */
public record SignDisc(BlockPos pos) implements CustomPacketPayload {
    public static final Type<SignDisc> TYPE = new Type<>(HorrorMod.id("sign"));
    private static final StreamCodec<RegistryFriendlyByteBuf, SignDisc> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, SignDisc::pos, SignDisc::new);

    static void register(PayloadRegistrar r) {
        r.playToServer(TYPE, CODEC, (p, ctx) -> ctx.enqueueWork(() -> p.sign(ctx)));
    }

    private void sign(IPayloadContext ctx) {
        if (ModNetwork.nearComputer(ctx, pos) == null || !(ctx.player().level().getBlockEntity(pos) instanceof ComputerBlockEntity be)) return;
        ItemStack disc = be.disc();
        if (!(disc.getItem() instanceof DiscItem) || !DiscItem.owner(disc).isEmpty()) return;
        ItemStack copy = disc.copy();
        copy.set(HorrorMod.OWNER.get(), ctx.player().getGameProfile().getName());
        be.setDisc(copy);
    }

    @Override
    public Type<SignDisc> type() {
        return TYPE;
    }
}
