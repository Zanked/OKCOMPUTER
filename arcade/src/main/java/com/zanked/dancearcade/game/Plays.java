package com.zanked.dancearcade.game;

import com.zanked.dancearcade.DanceArcadeMod;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Аркадная карточка: сколько на ней игр, как списать одну и как пополнить. Списывает только сервер, в творческом играют бесплатно. */
public final class Plays {
    /** Квадратиков на карточке; больше игр на ней бывает, но рисуем полную. */
    public static final int FULL = 20;
    private static final int MAX = 99;
    /** Наборы в лавке: сколько игр, цена в центах и в изумрудах (когда мода на деньги нет). */
    public static final int[] PACK = {5, 10, 20}, CENTS = {499, 899, 1499}, EMERALDS = {1, 2, 3};
    /** Столько тиков после конца раунда щелчок не начинает новый: лишний клик не должен стоить игры. */
    public static final int PAUSE = 25;

    private Plays() {}

    public static boolean is(ItemStack s) { return s.is(DanceArcadeMod.ARCADE_CARD.get()); }
    public static int of(ItemStack s) { return Math.max(0, s.getOrDefault(DanceArcadeMod.PLAYS.get(), 0)); }

    public static ItemStack card(int plays) {
        ItemStack s = new ItemStack(DanceArcadeMod.ARCADE_CARD.get());
        s.set(DanceArcadeMod.PLAYS.get(), plays);
        return s;
    }

    /** {карточек, игр на них всех}. */
    public static int[] count(Player player) {
        Inventory inv = player.getInventory();
        int cards = 0, plays = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!is(s)) continue;
            cards++;
            plays += of(s);
        }
        return new int[]{cards, plays};
    }

    /** Есть ли чем заплатить; если нет — говорит игроку, где взять карточку. */
    public static boolean ready(Player player) {
        if (player.hasInfiniteMaterials()) return true;
        int[] c = count(player);
        if (c[1] > 0) return true;
        player.displayClientMessage(Component.translatable(c[0] == 0 ? "message.dancearcade.card_none" : "message.dancearcade.card_empty"), true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.HIT_MISS.get(), SoundSource.PLAYERS, 0.5f, 1f);
        return false;
    }

    /** Списывает одну игру: сначала с карточки, где их меньше. false — платить нечем, игроку уже сказано. */
    public static boolean spend(Player player) {
        if (player.hasInfiniteMaterials()) return true;
        if (!ready(player)) return false;
        Inventory inv = player.getInventory();
        ItemStack best = ItemStack.EMPTY;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (is(s) && of(s) > 0 && (best.isEmpty() || of(s) < of(best))) best = s;
        }
        best.set(DanceArcadeMod.PLAYS.get(), of(best) - 1);
        inv.setChanged();
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.TAMA_BEEP.get(), SoundSource.PLAYERS, 0.5f, 1.35f);
        return true;
    }

    /** Карточка, на которую войдёт ещё столько игр; пусто — такой нет, нужна новая. */
    public static ItemStack toFill(Player player, int plays) {
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (is(s) && of(s) + plays <= MAX) return s;
        }
        return ItemStack.EMPTY;
    }

    /** Кладёт игры на карточку игрока или выдаёт новую. */
    public static void add(Player player, int plays) {
        ItemStack s = toFill(player, plays);
        if (s.isEmpty()) Tickets.give(player, card(plays));
        else {
            s.set(DanceArcadeMod.PLAYS.get(), of(s) + plays);
            player.getInventory().setChanged();
        }
    }
}
