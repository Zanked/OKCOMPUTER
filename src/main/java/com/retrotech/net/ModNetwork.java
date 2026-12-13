package com.retrotech.net;

import com.retrotech.RetroTech;
import com.retrotech.block.ComputerBlock;
import com.retrotech.block.ComputerBlockEntity;
import com.retrotech.client.ClientAccess;
import com.retrotech.shop.Catalog;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Пакеты Lagoon OS. Всё, что меняет мир, проверяется на сервере: расстояние, блок, цены. */
public final class ModNetwork {
    private static final double MAX_DIST_SQ = 8 * 8;

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, name));
    }

    public record Wallpaper(BlockPos pos, int index) implements CustomPacketPayload {
        public static final Type<Wallpaper> TYPE = type("wallpaper");
        public static final StreamCodec<ByteBuf, Wallpaper> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Wallpaper::pos, ByteBufCodecs.VAR_INT, Wallpaper::index, Wallpaper::new);
        @Override public Type<Wallpaper> type() { return TYPE; }
    }

    public record Power(BlockPos pos, boolean on) implements CustomPacketPayload {
        public static final Type<Power> TYPE = type("power");
        public static final StreamCodec<ByteBuf, Power> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Power::pos, ByteBufCodecs.BOOL, Power::on, Power::new);
        @Override public Type<Power> type() { return TYPE; }
    }

    /** lines = [id, qty, id, qty, ...] */
    public record Checkout(BlockPos pos, List<Integer> lines) implements CustomPacketPayload {
        public static final Type<Checkout> TYPE = type("checkout");
        public static final StreamCodec<ByteBuf, Checkout> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Checkout::pos, ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(Catalog.MAX_LINES * 2)), Checkout::lines, Checkout::new);
        @Override public Type<Checkout> type() { return TYPE; }
    }

    public record CheckoutResult(boolean ok) implements CustomPacketPayload {
        public static final Type<CheckoutResult> TYPE = type("checkout_result");
        public static final StreamCodec<ByteBuf, CheckoutResult> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, CheckoutResult::ok, CheckoutResult::new);
        @Override public Type<CheckoutResult> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToServer(Wallpaper.TYPE, Wallpaper.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onWallpaper(p, ctx)));
        r.playToServer(Power.TYPE, Power.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onPower(p, ctx)));
        r.playToServer(Checkout.TYPE, Checkout.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onCheckout(p, ctx)));
        r.playToClient(CheckoutResult.TYPE, CheckoutResult.CODEC, (p, ctx) -> ctx.enqueueWork(() -> ClientAccess.checkoutResult(p.ok())));
    }

    /** Блок компьютера рядом с игроком, иначе null. */
    private static BlockState nearComputer(IPayloadContext ctx, BlockPos pos) {
        if (!(ctx.player() instanceof ServerPlayer player)) return null;
        if (!player.level().isLoaded(pos)) return null;
        if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > MAX_DIST_SQ) return null;
        BlockState state = player.level().getBlockState(pos);
        return state.getBlock() instanceof ComputerBlock ? state : null;
    }

    private static void onWallpaper(Wallpaper p, IPayloadContext ctx) {
        if (nearComputer(ctx, p.pos()) == null) return;
        if (ctx.player().level().getBlockEntity(p.pos()) instanceof ComputerBlockEntity be) be.setWallpaper(p.index());
    }

    private static void onPower(Power p, IPayloadContext ctx) {
        BlockState state = nearComputer(ctx, p.pos());
        if (state == null || state.getValue(ComputerBlock.ON) == p.on()) return;
        ctx.player().level().setBlock(p.pos(), state.setValue(ComputerBlock.ON, p.on()), Block.UPDATE_ALL);
    }

    private static void onCheckout(Checkout p, IPayloadContext ctx) {
        if (nearComputer(ctx, p.pos()) == null || !(ctx.player() instanceof ServerPlayer player)) return;
        List<Integer> l = p.lines();
        if (l.isEmpty() || l.size() % 2 != 0) return;
        int[] cost = new int[Catalog.CURRENCIES.size()];
        for (int i = 0; i < l.size(); i += 2) {
            Catalog.Entry e = Catalog.get(l.get(i));
            int qty = l.get(i + 1);
            if (e == null || qty < 1 || qty > Catalog.MAX_QTY) return;
            cost[e.currency()] += e.price() * qty;
        }
        boolean free = player.getAbilities().instabuild;
        if (!free) {
            for (int c = 0; c < cost.length; c++) {
                if (player.getInventory().countItem(Catalog.CURRENCIES.get(c)) < cost[c]) {
                    PacketDistributor.sendToPlayer(player, new CheckoutResult(false));
                    return;
                }
            }
            for (int c = 0; c < cost.length; c++) {
                if (cost[c] == 0) continue;
                Item cur = Catalog.CURRENCIES.get(c);
                player.getInventory().clearOrCountMatchingItems(s -> s.is(cur), cost[c], player.inventoryMenu.getCraftSlots());
            }
        }
        for (int i = 0; i < l.size(); i += 2) {
            Catalog.Entry e = Catalog.get(l.get(i));
            int left = e.count() * l.get(i + 1);
            while (left > 0) {
                ItemStack stack = new ItemStack(e.item());
                int n = Math.min(left, stack.getMaxStackSize());
                stack.setCount(n);
                left -= n;
                if (!player.getInventory().add(stack) && !stack.isEmpty()) player.drop(stack, false);
            }
        }
        player.containerMenu.broadcastChanges();
        player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 1.2F);
        PacketDistributor.sendToPlayer(player, new CheckoutResult(true));
    }

    private ModNetwork() {}
}
