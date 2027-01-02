package com.neonandwood.sign;

import com.mojang.serialization.Codec;
import com.neonandwood.NeonAndWood;
import com.neonandwood.studio.Design;
import com.neonandwood.studio.SignCode;
import io.netty.buffer.ByteBuf;
import java.nio.ByteBuffer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Дизайн в предмете, в сети и в мире; сообщения редактора серверу. */
@EventBusSubscriber(modid = NeonAndWood.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class StudioNet {
    public static final Codec<Design> CODEC = Codec.BYTE_BUFFER.xmap(b -> {
        byte[] a = new byte[b.remaining()];
        b.duplicate().get(a);
        return SignCode.decodeOrEmpty(a);
    }, d -> ByteBuffer.wrap(SignCode.encode(d)));
    public static final StreamCodec<ByteBuf, Design> STREAM_CODEC = ByteBufCodecs.byteArray(SignCode.MAX_BYTES).map(SignCode::decodeOrEmpty, SignCode::encode);

    /** Записать дизайн в предмет в руке. */
    public record SetDesign(boolean offhand, Design design) implements CustomPacketPayload {
        public static final Type<SetDesign> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(NeonAndWood.MODID, "set_design"));
        public static final StreamCodec<ByteBuf, SetDesign> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, SetDesign::offhand, STREAM_CODEC, SetDesign::design, SetDesign::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Изменить вывеску, которая уже висит. */
    public record EditSign(BlockPos pos, Design design) implements CustomPacketPayload {
        public static final Type<EditSign> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(NeonAndWood.MODID, "edit_sign"));
        public static final StreamCodec<ByteBuf, EditSign> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, EditSign::pos, STREAM_CODEC, EditSign::design, EditSign::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        var r = event.registrar("1");
        r.playToServer(SetDesign.TYPE, SetDesign.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onSet(p, ctx)));
        r.playToServer(EditSign.TYPE, EditSign.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onEdit(p, ctx)));
    }

    private static void onSet(SetDesign p, IPayloadContext ctx) {
        ItemStack stack = ctx.player().getItemInHand(p.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (stack.getItem() instanceof SignStudioItem) stack.set(NeonAndWood.DESIGN.get(), p.design());
    }

    private static void onEdit(EditSign p, IPayloadContext ctx) {
        Player player = ctx.player();
        boolean tool = player.getMainHandItem().getItem() instanceof SignStudioItem || player.getOffhandItem().getItem() instanceof SignStudioItem;
        if (!tool || !player.mayBuild() || !player.level().isLoaded(p.pos()) || !player.canInteractWithBlock(p.pos(), 4.0)
                || !player.level().mayInteract(player, p.pos())) return;                 // мастерская в руке, рядом, место не защищено
        if (!(player.level().getBlockEntity(p.pos()) instanceof SignPanelBlockEntity be)) return;
        if (!SignPlacement.replace(player.level(), player, be, p.design()))
            player.displayClientMessage(Component.translatable("gui.neon_and_wood.studio.noroom").withStyle(ChatFormatting.RED), true);
    }

    private StudioNet() {}
}
