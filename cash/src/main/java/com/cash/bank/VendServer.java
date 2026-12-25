package com.cash.bank;

import com.cash.Cash;
import com.cash.block.AtmGeo;
import com.cash.block.VendingBlock;
import com.cash.block.VendingBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** Логика торгового автомата на сервере: покупка за наличные или картой, настройка витрины админами. */
public final class VendServer {
    public static void open(ServerPlayer p, BlockPos pos) {
        VendingBlockEntity be = be(p, pos);
        if (be != null) send(p, be, VendNet.R_NONE, 0);
    }

    private static VendingBlockEntity be(ServerPlayer p, BlockPos pos) {
        ServerLevel level = p.serverLevel();
        if (!level.isLoaded(pos) || !(level.getBlockState(pos).getBlock() instanceof VendingBlock)) return null;
        if (p.position().distanceToSqr(Vec3.atCenterOf(pos)) > 64) return null;
        return level.getBlockEntity(pos) instanceof VendingBlockEntity v ? v : null;
    }

    public static boolean admin(ServerPlayer p) {
        return p.hasPermissions(2);
    }

    public static void handle(ServerPlayer p, VendNet.Action a) {
        VendingBlockEntity be = be(p, a.pos());
        if (be == null) return;
        ServerLevel level = p.serverLevel();
        int result = VendNet.R_NONE;
        long arg = 0;
        List<VendingBlockEntity.Offer> offers = be.offers();
        boolean aimed = a.kind() == VendNet.BUY_CASH || a.kind() == VendNet.BUY_CARD || a.kind() == VendNet.REMOVE || a.kind() == VendNet.PRICE;
        if (aimed && a.check() != 0 && (a.index() < 0 || a.index() >= offers.size() || VendNet.check(offers.get(a.index()).stack(), offers.get(a.index()).price()) != a.check())) {
            send(p, be, VendNet.R_CHANGED, 0);                                   // витрину поменяли, пока игрок смотрел: не тот товар и не та цена
            return;
        }
        switch (a.kind()) {
            case VendNet.BUY_CASH, VendNet.BUY_CARD -> {
                if (a.index() < 0 || a.index() >= offers.size()) break;
                VendingBlockEntity.Offer o = offers.get(a.index());
                int qty = (int) Math.max(1, Math.min(VendNet.MAX_QTY, a.n()));
                long total = o.price() * qty;                                // цена <= $1 000 000, qty <= 16: без переполнения
                String many = qty * o.stack().getCount() > 1 ? " \u00d7" + qty * o.stack().getCount() : "";
                String what = Bank.cut(o.stack().getHoverName().getString(), Bank.NOTE_MAX - many.length()) + many;
                Bank bank = Bank.get(p.server);
                if (a.kind() == VendNet.BUY_CARD) {
                    if (!ownCard(p)) { result = VendNet.R_NO_CARD; break; }
                    if (!bank.withdraw(p.getUUID(), total)) { result = VendNet.R_NO_FUNDS; break; }
                    bank.log(p.getUUID(), Bank.K_PURCHASE, total, what, level.getDayTime());
                } else if (!AtmServer.payCash(p, total)) {
                    result = VendNet.R_NO_FUNDS;
                    break;
                }
                UUID owner = be.owner();
                if (owner != null && bank.deposit(owner, total)) bank.log(owner, Bank.K_SALE, total, what, level.getDayTime());
                dispense(p, level, a.pos(), o.stack(), qty, a.index());
                result = VendNet.R_BOUGHT;
                arg = total;
            }
            case VendNet.ADD -> {
                if (!admin(p)) { result = VendNet.R_DENIED; break; }
                ItemStack hand = p.getMainHandItem();
                if (hand.isEmpty()) { result = VendNet.R_EMPTY_HAND; break; }
                if (offers.size() >= VendingBlockEntity.MAX) { result = VendNet.R_FULL; break; }
                be.add(hand, a.n() > 0 ? a.n() : 100, p.getUUID());
                result = VendNet.R_ADDED;
            }
            case VendNet.REMOVE -> {
                if (!admin(p)) { result = VendNet.R_DENIED; break; }
                if (be.remove(a.index(), p.getUUID())) result = VendNet.R_REMOVED;
            }
            case VendNet.PRICE -> {
                if (!admin(p)) { result = VendNet.R_DENIED; break; }
                if (be.setPrice(a.index(), a.n(), p.getUUID())) { result = VendNet.R_PRICE; arg = VendingBlockEntity.clampPrice(a.n()); }
            }
            default -> { }
        }
        if (result == VendNet.R_NO_FUNDS || result == VendNet.R_NO_CARD || result == VendNet.R_DENIED)
            Fx.deny(level, a.pos());
        send(p, be, result, arg);
    }

    private static boolean ownCard(ServerPlayer p) {
        ItemStack card = AtmServer.findCard(p);
        CardData d = card.isEmpty() ? null : card.get(Cash.CARD_DATA.get());
        return d != null && d.owner().equals(p.getUUID());
    }

    /** Сколько тиков товар падает за стеклом, прежде чем выкатиться из лотка (0.45 с, как у клиента). */
    private static final int FALL_TICKS = 9;

    /** Товар падает в лоток и выкатывается стопками не больше максимального размера стака. */
    private static void dispense(ServerPlayer p, ServerLevel level, BlockPos pos, ItemStack proto, int qty, int index) {
        BlockState st = level.getBlockState(pos);
        Direction f = st.hasProperty(VendingBlock.FACING) ? st.getValue(VendingBlock.FACING) : Direction.NORTH;
        // перед лотком; если там стоит блок — у самой заслонки, как раньше
        BlockPos front = pos.relative(f);
        double z = level.getBlockState(front).getCollisionShape(level, front).isEmpty() ? -2.6 : 1.6;
        Vec3 at = Vec3.atLowerCornerOf(pos).add(AtmGeo.rotatePoint(2.2 / 16, 4 / 16.0, z / 16, f));
        long left = (long) proto.getCount() * qty;
        int max = Math.max(1, proto.getMaxStackSize());
        List<ItemStack> out = new ArrayList<>();
        while (left > 0) {
            int n = (int) Math.min(left, max);
            left -= n;
            ItemStack s = proto.copyWithCount(n);
            if (out.size() >= 8) {                                           // слишком много — сразу в инвентарь
                if (!p.getInventory().add(s)) p.drop(s, false);
                continue;
            }
            out.add(s);
        }
        Fx.must(level, FALL_TICKS, () -> {
            for (ItemStack s : out) {
                ItemEntity e = new ItemEntity(level, at.x, at.y, at.z, s);
                e.setDeltaMovement(f.getStepX() * 0.12, 0.05, f.getStepZ() * 0.12);
                e.setPickUpDelay(10);
                level.addFreshEntity(e);
            }
        });
        PacketDistributor.sendToPlayersTrackingChunk(level, new net.minecraft.world.level.ChunkPos(pos), new VendNet.Drop(pos, proto.copyWithCount(1), index, qty));
        Fx.vendBuy(level, pos);
    }

    public static void send(ServerPlayer p, VendingBlockEntity be, int result, long arg) {
        List<ItemStack> items = new ArrayList<>();
        List<Long> prices = new ArrayList<>();
        for (VendingBlockEntity.Offer o : be.offers()) {
            items.add(o.stack());
            prices.add(o.price());
        }
        long balance = ownCard(p) ? Bank.get(p.server).balance(p.getUUID()) : -1;
        PacketDistributor.sendToPlayer(p, new VendNet.State(be.getBlockPos(), items, prices, AtmServer.wallet(p), balance, admin(p), result, arg));
    }

    private VendServer() {}
}
