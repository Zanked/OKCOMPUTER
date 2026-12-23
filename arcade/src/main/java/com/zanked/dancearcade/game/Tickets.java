package com.zanked.dancearcade.game;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.network.TicketPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Билеты: сколько дать за игру, сколько лежит у игрока, как расплатиться. Всё считает сервер. */
public final class Tickets {
    /** Столько обычных билетов в мотке и столько же стоит золотой. */
    public static final int PACK = 50;
    /** Больше за одну игру не бывает. */
    private static final int MAX = 40;
    /** Золотой — не чаще раза в игровые сутки с каждого вида автоматов. */
    private static final long GOLD_EVERY = 24000;
    private static final String GOLD_KEY = DanceArcadeMod.MODID + "_gold";

    private Tickets() {}

    /** Билеты за очки: сначала растут быстро, потом всё медленнее; half — счёт, за который дают половину предела. */
    public static int forScore(int score, int half) {
        return score <= 0 ? 0 : Math.max(1, Math.round(MAX * score / (float) (score + half)));
    }

    /**
     * Награда за игру: билеты сразу в инвентарь, а рядом все видят ленту, ползущую из автомата.
     *
     * @param game вид автомата — у каждого свой отсчёт до следующего золотого билета
     * @param best отличный результат: за него положен золотой билет
     */
    public static void award(@Nullable Level level, BlockPos pos, @Nullable Player player, String game, int count, boolean best) {
        if (!(level instanceof ServerLevel sl) || player == null || player.isRemoved() || player.isSpectator()) return;
        int n = Math.max(0, Math.min(MAX, count));
        boolean gold = best && takeGold(player, game, sl.getGameTime());
        if (n == 0 && !gold) return;
        if (n > 0) give(player, new ItemStack(DanceArcadeMod.TICKET.get(), n));
        if (gold) give(player, new ItemStack(DanceArcadeMod.GOLDEN_TICKET.get()));
        TicketPayload.send(sl, pos, n, gold, false, player);
    }

    private static boolean takeGold(Player player, String game, long now) {
        CompoundTag all = player.getPersistentData(), keep = all.getCompound(Player.PERSISTED_NBT_TAG), gold = keep.getCompound(GOLD_KEY);
        if (gold.contains(game)) {
            long ago = now - gold.getLong(game);
            if (ago >= 0 && ago < GOLD_EVERY) return false;
        }
        gold.putLong(game, now);
        keep.put(GOLD_KEY, gold);
        all.put(Player.PERSISTED_NBT_TAG, keep);
        return true;
    }

    /** В инвентарь, а если места нет — под ноги. */
    public static void give(Player player, ItemStack stack) {
        int max = stack.getMaxStackSize();
        while (stack.getCount() > max) player.getInventory().placeItemBackInInventory(stack.split(max));
        if (!stack.isEmpty()) player.getInventory().placeItemBackInInventory(stack);
    }

    /** Цена предмета в билетах или 0. */
    public static int worth(ItemStack s) {
        if (s.is(DanceArcadeMod.TICKET.get())) return 1;
        return s.is(DanceArcadeMod.TICKET_ROLL.get()) || s.is(DanceArcadeMod.GOLDEN_TICKET.get()) ? PACK : 0;
    }

    /** Сколько билетов у игрока вместе с мотками и золотыми. */
    public static int count(Player player) {
        Inventory inv = player.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty()) n += worth(s) * s.getCount();
        }
        return n;
    }

    /** Забирает ровно price билетов: сперва простые, потом мотки, золотые — последними; сдачу возвращает простыми. */
    public static boolean pay(Player player, int price) {
        if (price <= 0 || count(player) < price) return false;
        int left = price - take(player, new ItemStack(DanceArcadeMod.TICKET.get()), price);
        if (left > 0) {
            int packs = (left + PACK - 1) / PACK, got = take(player, new ItemStack(DanceArcadeMod.TICKET_ROLL.get()), packs);
            if (got < packs) take(player, new ItemStack(DanceArcadeMod.GOLDEN_TICKET.get()), packs - got);
            int change = packs * PACK - left;
            if (change > 0) give(player, new ItemStack(DanceArcadeMod.TICKET.get(), change));
        }
        return true;
    }

    /** Убирает из инвентаря до n таких предметов, говорит, сколько нашлось. */
    public static int take(Player player, ItemStack like, int n) {
        Inventory inv = player.getInventory();
        int need = n;
        for (int i = 0; i < inv.getContainerSize() && need > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(like.getItem())) continue;
            int k = Math.min(need, s.getCount());
            s.shrink(k);
            need -= k;
            if (s.isEmpty()) inv.setItem(i, ItemStack.EMPTY);
        }
        inv.setChanged();
        return n - need;
    }
}
