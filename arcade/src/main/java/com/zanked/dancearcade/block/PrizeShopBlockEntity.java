package com.zanked.dancearcade.block;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.game.Dollars;
import com.zanked.dancearcade.game.Plays;
import com.zanked.dancearcade.game.PrizeShelf;
import com.zanked.dancearcade.game.Tickets;
import com.zanked.dancearcade.network.TicketPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Лавка призов. Хранить ей нечего: полки зависят от места и времени, билеты лежат у игроков. */
public class PrizeShopBlockEntity extends BlockEntity {
    /** Сколько тиков хомяк несёт приз и через сколько на полке появляется такой же. */
    public static final int SERVE = 34, REFILL = 44;
    private static final int EVENT_SERVE = 1, EVENT_CARD = 2;
    /** Сколько тиков купленная карточка летит к покупателю. */
    public static final int FLY = 14;

    private long turn = Long.MIN_VALUE;
    private PrizeShelf.Offer[] offers;
    private int serveSlot = -1, serveTick = REFILL + 20, cardSlot = -1, cardTick = 99;

    public PrizeShopBlockEntity(BlockPos pos, BlockState state) {
        super(DanceArcadeMod.PRIZE_SHOP_BE.get(), pos, state);
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, PrizeShopBlockEntity be) {
        if (be.serveTick < REFILL + 20) be.serveTick++;
        if (be.cardTick < 99) be.cardTick++;
    }

    public long turn() { return level == null ? 0 : PrizeShelf.turn(level.getGameTime()); }

    public PrizeShelf.Offer[] offers() {
        long now = turn();
        if (offers == null || now != turn) {
            turn = now;
            offers = PrizeShelf.stock(worldPosition, now);
        }
        return offers;
    }

    /** Игры на карточку: за доллары, а без мода на деньги — за изумруды. Пополняет ту, что есть у игрока, или выдаёт новую. */
    public void buyPlays(Player player, int pack) {
        if (!(level instanceof ServerLevel sl) || pack < 0 || pack >= Plays.PACK.length) return;
        if (!player.hasInfiniteMaterials()) {
            if (Dollars.on()) {
                if (!(player instanceof net.minecraft.server.level.ServerPlayer sp)) return;
                if (!Dollars.pay(sp, Plays.CENTS[pack], new net.minecraft.world.item.ItemStack(DanceArcadeMod.ARCADE_CARD.get()).getHoverName().getString())) {
                    TicketPayload.poor(sp, worldPosition);
                    return;
                }
            } else {
                net.minecraft.world.item.ItemStack em = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD);
                if (player.getInventory().countItem(em.getItem()) < Plays.EMERALDS[pack]) return;
                Tickets.take(player, em, Plays.EMERALDS[pack]);
            }
        }
        Plays.add(player, Plays.PACK[pack]);
        sl.blockEvent(worldPosition, getBlockState().getBlock(), EVENT_CARD, pack);
        sl.playSound(null, worldPosition, DanceArcadeMod.PRIZE_BELL.get(), SoundSource.BLOCKS, 0.7f, 1.25f);
    }

    /** Только на сервере: проверяет цену и билеты, забирает их и отдаёт приз. */
    public void buy(Player player, int slot, long seenTurn, boolean dollars) {
        if (!(level instanceof ServerLevel sl) || slot < 0 || slot >= PrizeShelf.SIZE) return;
        if (seenTurn != turn()) {
            player.displayClientMessage(Component.translatable("message.dancearcade.shop_restock"), true);
            return;
        }
        PrizeShelf.Offer offer = offers()[slot];
        boolean free = player.hasInfiniteMaterials();
        if (!free && dollars) {
            if (!(player instanceof net.minecraft.server.level.ServerPlayer sp) || !Dollars.on()) return;
            if (!Dollars.pay(sp, Dollars.price(offer.price()), offer.stack().getHoverName().getString())) {
                TicketPayload.poor(sp, worldPosition);
                return;
            }
        } else if (!free && !Tickets.pay(player, offer.price())) return;
        Tickets.give(player, offer.stack().copy());
        if (!dollars) TicketPayload.send(sl, worldPosition, Mth.clamp(offer.price() / 10, 3, 12), false, true, player);
        sl.blockEvent(worldPosition, getBlockState().getBlock(), EVENT_SERVE, slot);
        double[] o = ArcSeat.turn(getBlockState().getValue(PrizeShopBlock.FACING), 0.5, 0.1);
        double x = worldPosition.getX() + 0.5 + o[0], y = worldPosition.getY() + 0.95, z = worldPosition.getZ() + 0.5 + o[1];
        sl.playSound(null, x, y, z, DanceArcadeMod.PRIZE_BELL.get(), SoundSource.BLOCKS, 0.8f, slot == PrizeShelf.STAR ? 0.8f : 1f);
        if (slot < PrizeShelf.TOP) sl.sendParticles(slot == PrizeShelf.STAR ? ParticleTypes.END_ROD : ParticleTypes.WAX_ON, x, y + 0.5, z, slot == PrizeShelf.STAR ? 18 : 12, 0.5, 0.3, 0.15, 0.03);
    }

    @Override
    public boolean triggerEvent(int id, int param) {
        if (id == EVENT_CARD) {
            cardSlot = param;
            cardTick = 0;
            return true;
        }
        if (id != EVENT_SERVE) return super.triggerEvent(id, param);
        if (level != null && level.isClientSide) {
            serveSlot = param;
            serveTick = 0;
        }
        return true;
    }

    /** Какой приз сейчас несёт хомяк (или только что принёс); -1 — никакой. */
    public int serveSlot() { return serveTick < REFILL + 20 ? serveSlot : -1; }
    /** Сколько прошло с продажи карточки этого набора; большое число — её сейчас не продают. */
    public float cardTime(int pack, float pt) { return pack == cardSlot && cardTick < 99 ? cardTick + pt : 99f; }
    public float serveTime(float pt) { return serveTick + pt; }
}
