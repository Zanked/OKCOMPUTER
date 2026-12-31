package com.retrotech.net;

import com.retrotech.RetroTech;
import com.retrotech.block.ComputerBlock;
import com.retrotech.block.ComputerBlockEntity;
import com.retrotech.client.ClientAccess;
import com.retrotech.delivery.Deliveries;
import com.retrotech.shop.Catalog;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Пакеты ParanoidOS. Всё, что меняет мир, проверяется на сервере: расстояние, блок, цены. */
public final class ModNetwork {
    private static final double MAX_DIST_SQ = 8 * 8;

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, name));
    }

    public record Wallpaper(BlockPos pos, int index) implements CustomPacketPayload {
        public static final Type<Wallpaper> TYPE = id("wallpaper");
        public static final StreamCodec<ByteBuf, Wallpaper> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Wallpaper::pos, ByteBufCodecs.VAR_INT, Wallpaper::index, Wallpaper::new);
        @Override public Type<Wallpaper> type() { return TYPE; }
    }

    /** Вошли в свой аккаунт на этом компьютере (in) или вышли из него: компьютер помнит, кто им пользуется. */
    public record Login(BlockPos pos, boolean in) implements CustomPacketPayload {
        public static final Type<Login> TYPE = id("login");
        public static final StreamCodec<ByteBuf, Login> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Login::pos, ByteBufCodecs.BOOL, Login::in, Login::new);
        @Override public Type<Login> type() { return TYPE; }
    }

    public record Power(BlockPos pos, boolean on) implements CustomPacketPayload {
        public static final Type<Power> TYPE = id("power");
        public static final StreamCodec<ByteBuf, Power> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Power::pos, ByteBufCodecs.BOOL, Power::on, Power::new);
        @Override public Type<Power> type() { return TYPE; }
    }

    /** Вынуть диск из дисковода (кнопка в ОС). */
    public record DiscEject(BlockPos pos) implements CustomPacketPayload {
        public static final Type<DiscEject> TYPE = id("disc_eject");
        public static final StreamCodec<ByteBuf, DiscEject> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, DiscEject::pos, DiscEject::new);
        @Override public Type<DiscEject> type() { return TYPE; }
    }

    /** lines = [id, qty, id, qty, ...]; express — быстрая доставка с надбавкой. */
    public record Checkout(BlockPos pos, List<Integer> lines, boolean express) implements CustomPacketPayload {
        public static final Type<Checkout> TYPE = id("checkout");
        public static final StreamCodec<ByteBuf, Checkout> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Checkout::pos, ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(Catalog.MAX_LINES * 2)), Checkout::lines, ByteBufCodecs.BOOL, Checkout::express, Checkout::new);
        @Override public Type<Checkout> type() { return TYPE; }
    }

    /** code: 0 — заказ принят, 1 — не хватает валюты, 2 — слишком много активных заказов. */
    public record CheckoutResult(int code) implements CustomPacketPayload {
        public static final int OK = 0, POOR = 1, BUSY = 2;
        public static final Type<CheckoutResult> TYPE = id("checkout_result");
        public static final StreamCodec<ByteBuf, CheckoutResult> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, CheckoutResult::code, CheckoutResult::new);
        @Override public Type<CheckoutResult> type() { return TYPE; }
    }

    /** Действие с заказом: отменить, чаевые (arg = валюта), оценка (arg = звёзды). */
    public record OrderAction(int id, int action, int arg) implements CustomPacketPayload {
        public static final int CANCEL = 0, TIP = 1, RATE = 2;
        public static final Type<OrderAction> TYPE = ModNetwork.id("order_action");
        public static final StreamCodec<ByteBuf, OrderAction> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, OrderAction::id, ByteBufCodecs.VAR_INT, OrderAction::action, ByteBufCodecs.VAR_INT, OrderAction::arg, OrderAction::new);
        @Override public Type<OrderAction> type() { return TYPE; }
    }

    /** Состояние заказа для приложения. lines = [id, qty, ...]. */
    public record OrderView(int id, int shop, int status, int secondsLeft, int totalSeconds, float progress,
                            int fur, int name, int tip, int rating, boolean express, List<Integer> lines) {
        void write(FriendlyByteBuf b) {
            b.writeVarInt(id); b.writeVarInt(shop); b.writeVarInt(status); b.writeVarInt(secondsLeft); b.writeVarInt(totalSeconds);
            b.writeFloat(progress); b.writeVarInt(fur); b.writeVarInt(name); b.writeVarInt(tip); b.writeVarInt(rating); b.writeBoolean(express);
            b.writeVarInt(lines.size());
            for (int v : lines) b.writeVarInt(v);
        }

        static OrderView read(FriendlyByteBuf b) {
            int id = b.readVarInt(), shop = b.readVarInt(), status = b.readVarInt(), left = b.readVarInt(), total = b.readVarInt();
            float progress = b.readFloat();
            int fur = b.readVarInt(), name = b.readVarInt(), tip = b.readVarInt(), rating = b.readVarInt();
            boolean express = b.readBoolean();
            int n = Math.min(b.readVarInt(), Catalog.MAX_LINES * 2);
            List<Integer> lines = new ArrayList<>(n);
            for (int i = 0; i < n; i++) lines.add(b.readVarInt());
            return new OrderView(id, shop, status, left, total, progress, fur, name, tip, rating, express, lines);
        }
    }

    public record OrdersSync(List<OrderView> orders) implements CustomPacketPayload {
        public static final Type<OrdersSync> TYPE = id("orders");
        public static final StreamCodec<FriendlyByteBuf, OrdersSync> CODEC = StreamCodec.of(
                (b, p) -> {
                    b.writeVarInt(p.orders.size());
                    for (OrderView v : p.orders) v.write(b);
                },
                b -> {
                    int n = Math.min(b.readVarInt(), 64);
                    List<OrderView> list = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) list.add(OrderView.read(b));
                    return new OrdersSync(list);
                });
        @Override public Type<OrdersSync> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("2");
        r.playToServer(Wallpaper.TYPE, Wallpaper.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onWallpaper(p, ctx)));
        r.playToServer(Power.TYPE, Power.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onPower(p, ctx)));
        r.playToServer(DiscEject.TYPE, DiscEject.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (nearComputer(ctx, p.pos()) != null) ComputerBlock.ejectDisc(ctx.player().level(), p.pos(), ctx.player());
        }));
        r.playToServer(Checkout.TYPE, Checkout.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onCheckout(p, ctx)));
        r.playToClient(CheckoutResult.TYPE, CheckoutResult.CODEC, (p, ctx) -> ctx.enqueueWork(() -> ClientAccess.checkoutResult(p.code())));
        r.playToServer(OrderAction.TYPE, OrderAction.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onOrderAction(p, ctx)));
        r.playToClient(OrdersSync.TYPE, OrdersSync.CODEC, (p, ctx) -> ctx.enqueueWork(() -> ClientAccess.orders(p.orders())));
        com.retrotech.chat.ChatNet.register(r);
        com.retrotech.apps.AppsNet.register(r);
        com.retrotech.calls.CallNet.register(r);
        com.retrotech.jigsaw.JigNetwork.register(r);
        com.retrotech.account.AccountNet.register(r);
        com.retrotech.music.SpeakerNet.register(r);
        com.retrotech.cars.CarNet.register(r);
        com.retrotech.places.PlaceNet.register(r);
        r.playToServer(Login.TYPE, Login.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onLogin(p, ctx)));
    }

    /** Блок компьютера рядом с игроком, иначе null. */
    public static BlockState nearComputer(IPayloadContext ctx, BlockPos pos) {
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

    private static void onLogin(Login p, IPayloadContext ctx) {
        if (nearComputer(ctx, p.pos()) == null) return;
        if (ctx.player().level().getBlockEntity(p.pos()) instanceof ComputerBlockEntity be) be.login(ctx.player().getGameProfile(), p.in());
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
        if (p.express()) cost[com.retrotech.delivery.Order.expressCurrency()] += com.retrotech.delivery.Order.expressPrice();
        Deliveries deliveries = Deliveries.get(player.server);
        if (deliveries.activeCount(player.getUUID()) >= Deliveries.MAX_ACTIVE) {
            PacketDistributor.sendToPlayer(player, new CheckoutResult(CheckoutResult.BUSY));
            return;
        }
        boolean free = player.getAbilities().instabuild;
        if (!free && com.retrotech.money.Dollars.on()) {
            if (!com.retrotech.money.Dollars.pay(player, cost[Catalog.DOLLARS], what(l))) {
                PacketDistributor.sendToPlayer(player, new CheckoutResult(CheckoutResult.POOR));
                return;
            }
            player.containerMenu.broadcastChanges();
            com.retrotech.apps.AppsNet.bankSync(player, -1, -1);
        } else if (!free) {
            // изумрудов в инвентаре не хватает — остаток списывается с карты банка «Изумруд»
            com.retrotech.apps.BankStore bank = com.retrotech.apps.BankStore.get(player.server);
            int fromCard = 0;
            for (int c = 0; c < cost.length; c++) {
                int have = player.getInventory().countItem(Catalog.CURRENCIES.get(c));
                if (have >= cost[c]) continue;
                if (c == Catalog.EMERALD && have + bank.balance(player.server, player.getUUID()) >= cost[c]) {
                    fromCard = cost[c] - have;
                    continue;
                }
                PacketDistributor.sendToPlayer(player, new CheckoutResult(CheckoutResult.POOR));
                return;
            }
            if (fromCard > 0 && !bank.pay(player, fromCard, "delivery")) {
                PacketDistributor.sendToPlayer(player, new CheckoutResult(CheckoutResult.POOR));
                return;
            }
            for (int c = 0; c < cost.length; c++) {
                int take = c == Catalog.EMERALD ? cost[c] - fromCard : cost[c];
                if (take <= 0) continue;
                Item cur = Catalog.CURRENCIES.get(c);
                player.getInventory().clearOrCountMatchingItems(s -> s.is(cur), take, player.inventoryMenu.getCraftSlots());
            }
            player.containerMenu.broadcastChanges();
            if (fromCard > 0) com.retrotech.apps.AppsNet.bankSync(player, -1, -1);
        }
        List<int[]> lines = new ArrayList<>();
        for (int i = 0; i < l.size(); i += 2) lines.add(new int[] {l.get(i), l.get(i + 1)});
        deliveries.place(player, lines, free ? new int[cost.length] : cost, p.pos(), p.express());
        player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 1.2F);
        PacketDistributor.sendToPlayer(player, new CheckoutResult(CheckoutResult.OK));
    }

    /** Подпись покупки для истории счёта: «Хлеб ×4 +2». */
    private static String what(List<Integer> l) {
        Catalog.Entry e = Catalog.get(l.get(0));
        int n = e.count() * l.get(1);
        return e.item().getDescription().getString() + (n > 1 ? " \u00d7" + n : "") + (l.size() > 2 ? " +" + (l.size() / 2 - 1) : "");
    }

    private static void onOrderAction(OrderAction p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        Deliveries d = Deliveries.get(player.server);
        switch (p.action()) {
            case OrderAction.CANCEL -> d.cancel(player, p.id());
            case OrderAction.TIP -> d.tip(player, p.id(), p.arg());
            case OrderAction.RATE -> d.rate(player, p.id(), p.arg());
            default -> {}
        }
    }

    private ModNetwork() {}
}
