package com.citycoins.bank;

import com.citycoins.CityCoins;
import com.citycoins.block.AtmGeo;
import com.citycoins.block.VendingBlock;
import com.citycoins.block.VendingBlockEntity;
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
        if (be == null) return;
        if (be.shelf().isEmpty() && !admin(p)) {                                 // смотреть не на что
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.city_coins.v_empty"), true);
            return;
        }
        send(p, be, VendNet.R_NONE, 0);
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
        VendingBlockEntity.Offer offer = be.shelf().at(a.index());
        boolean aimed = a.kind() == VendNet.BUY_CASH || a.kind() == VendNet.BUY_CARD || a.kind() == VendNet.REMOVE || a.kind() == VendNet.PRICE;
        if (aimed && (offer == null || a.check() != 0 && VendNet.check(offer.stack(), offer.price()) != a.check())) {
            send(p, be, VendNet.R_CHANGED, 0);                                   // витрину поменяли, пока игрок смотрел: не тот товар и не та цена
            return;
        }
        switch (a.kind()) {
            case VendNet.BUY_CASH, VendNet.BUY_CARD -> {
                VendingBlockEntity.Offer o = offer;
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
                int slot = a.index() >= 0 && a.index() < VendingBlockEntity.MAX && offer == null ? a.index() : be.free();
                if (slot < 0) { result = VendNet.R_FULL; break; }
                if (!be.add(hand, a.n() > 0 ? a.n() : 100, p.getUUID(), slot)) break;
                result = VendNet.R_ADDED;
                arg = slot;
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
        CardData d = card.isEmpty() ? null : card.get(CityCoins.CARD_DATA.get());
        return d != null && d.owner().equals(p.getUUID());
    }

    /** Купленное сразу лежит в инвентаре (потерять его нельзя), а падение в лоток — только картинка. Что не влезло, выпадает перед лотком. */
    private static void dispense(ServerPlayer p, ServerLevel level, BlockPos pos, ItemStack proto, int qty, int index) {
        BlockState st = level.getBlockState(pos);
        Direction f = st.hasProperty(VendingBlock.FACING) ? st.getValue(VendingBlock.FACING) : Direction.NORTH;
        BlockPos front = pos.relative(f);
        double z = level.getBlockState(front).getCollisionShape(level, front).isEmpty() ? -2.6 : 1.6;
        Vec3 at = Vec3.atLowerCornerOf(pos).add(AtmGeo.rotatePoint(2.2 / 16, 4 / 16.0, z / 16, f));
        int left = proto.getCount() * qty, max = Math.max(1, proto.getMaxStackSize());
        while (left > 0) {
            ItemStack s = proto.copyWithCount(Math.min(left, max));
            left -= s.getCount();
            p.getInventory().add(s);
            if (s.isEmpty()) continue;
            ItemEntity e = new ItemEntity(level, at.x, at.y, at.z, s);
            e.setDeltaMovement(f.getStepX() * 0.12, 0.05, f.getStepZ() * 0.12);
            e.setPickUpDelay(10);
            level.addFreshEntity(e);
        }
        PacketDistributor.sendToPlayersTrackingChunk(level, new net.minecraft.world.level.ChunkPos(pos), new VendNet.Drop(pos, proto.copyWithCount(1), index, qty));
        Fx.vendBuy(level, pos);
    }

    public static void send(ServerPlayer p, VendingBlockEntity be, int result, long arg) {
        long balance = ownCard(p) ? Bank.get(p.server).balance(p.getUUID()) : -1;
        PacketDistributor.sendToPlayer(p, new VendNet.State(be.getBlockPos(), AtmServer.wallet(p), balance, admin(p), result, arg));
    }

    private VendServer() {}
}
