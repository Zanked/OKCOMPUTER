package com.vyveski.kit;

import com.vyveski.Vyveski;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Меню набора → сервер: записать слово в предмет в руке. */
@EventBusSubscriber(modid = Vyveski.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class KitNet {
    public record SetKit(boolean offhand, SignText text) implements CustomPacketPayload {
        public static final Type<SetKit> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Vyveski.MODID, "set_kit"));
        public static final StreamCodec<ByteBuf, SetKit> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, SetKit::offhand, SignText.STREAM_CODEC, SetKit::text, SetKit::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(SetKit.TYPE, SetKit.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onSet(p, ctx)));
    }

    private static void onSet(SetKit p, IPayloadContext ctx) {
        ItemStack stack = ctx.player().getItemInHand(p.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (stack.getItem() instanceof SignKitItem) stack.set(Vyveski.SIGN_TEXT.get(), p.text());
    }

    private KitNet() {}
}
