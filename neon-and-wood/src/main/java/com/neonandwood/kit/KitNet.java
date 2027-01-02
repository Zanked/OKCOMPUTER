package com.neonandwood.kit;

import com.neonandwood.NeonAndWood;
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
@EventBusSubscriber(modid = NeonAndWood.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class KitNet {
    public record SetKit(boolean offhand, SignText text) implements CustomPacketPayload {
        public static final Type<SetKit> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(NeonAndWood.MODID, "set_kit"));
        public static final StreamCodec<ByteBuf, SetKit> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, SetKit::offhand, SignText.STREAM_CODEC, SetKit::text, SetKit::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Ящик художника → сервер: выбранная картина. */
    public record SetPainting(boolean offhand, ResourceLocation id) implements CustomPacketPayload {
        public static final Type<SetPainting> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(NeonAndWood.MODID, "set_painting"));
        public static final StreamCodec<ByteBuf, SetPainting> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, SetPainting::offhand, ResourceLocation.STREAM_CODEC, SetPainting::id, SetPainting::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        var r = event.registrar("1");
        r.playToServer(SetKit.TYPE, SetKit.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onSet(p, ctx)));
        r.playToServer(SetPainting.TYPE, SetPainting.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onPainting(p, ctx)));
    }

    private static void onPainting(SetPainting p, IPayloadContext ctx) {
        ItemStack stack = ctx.player().getItemInHand(p.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (stack.getItem() instanceof com.neonandwood.paint.ArtistBoxItem
                && com.neonandwood.paint.ArtistBoxItem.variant(ctx.player().level(), p.id()).isPresent())   // только существующие картины
            stack.set(NeonAndWood.PAINTING_CHOICE.get(), p.id());
    }

    private static void onSet(SetKit p, IPayloadContext ctx) {
        ItemStack stack = ctx.player().getItemInHand(p.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (stack.getItem() instanceof SignKitItem) stack.set(NeonAndWood.SIGN_TEXT.get(), p.text());
    }

    private KitNet() {}
}
