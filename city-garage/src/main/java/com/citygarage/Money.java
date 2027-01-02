package com.citygarage;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.util.UUID;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;

/**
 * Оплата бензина. С модом «Деньги» (cash) — картой, без него — изумрудами; в творческом режиме бесплатно.
 * Связь мягкая: если в моде на деньги что-то поменяется, колонка просто перейдёт на изумруды.
 */
public final class Money {
    /** Литр, центы. Без мода на деньги изумруда хватает на столько литров. */
    public static final int LITRE = 50, PER_EMERALD = 10;
    private static Method findCard, bankGet, balance, withdraw, log, owner;
    private static DataComponentType<?> cardData;
    private static Boolean on;

    /** Есть ли мод на деньги. */
    public static boolean dollars() {
        if (on == null) on = link();
        return on;
    }

    private static boolean link() {
        if (!ModList.get().isLoaded("city_coins")) return false;
        try {
            Class<?> atm = Class.forName("com.citycoins.bank.AtmServer"), bank = Class.forName("com.citycoins.bank.Bank"), card = Class.forName("com.citycoins.bank.CardData"), main = Class.forName("com.citycoins.CityCoins");
            findCard = atm.getMethod("findCard", ServerPlayer.class);
            bankGet = bank.getMethod("get", MinecraftServer.class);
            balance = bank.getMethod("balance", UUID.class);
            withdraw = bank.getMethod("withdraw", UUID.class, long.class);
            log = bank.getMethod("log", UUID.class, int.class, long.class, String.class, long.class);
            owner = card.getMethod("owner");
            cardData = (DataComponentType<?>) ((java.util.function.Supplier<?>) main.getField("CARD_DATA").get(null)).get();
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LogUtils.getLogger().warn("City Garage: cannot link City Coins, petrol costs emeralds", e);
            return false;
        }
    }

    private static Object call(Method m, Object on, Object... args) {
        try {
            return m.invoke(on, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cash mod: " + m.getName(), e);
        }
    }

    public static boolean free(ServerPlayer p) { return p.getAbilities().instabuild; }

    /** Есть ли у игрока своя карта. */
    public static boolean card(ServerPlayer p) {
        ItemStack s = (ItemStack) call(findCard, null, p);
        Object d = s.isEmpty() ? null : s.get(cardData);
        return d != null && p.getUUID().equals(call(owner, d));
    }

    /** Сколько у игрока центов на карте или изумрудов в карманах. */
    public static long have(ServerPlayer p) {
        if (dollars()) return card(p) ? (long) call(balance, call(bankGet, null, p.server), p.getUUID()) : 0;
        return p.getInventory().countItem(Items.EMERALD);
    }

    /** Списать центы или изумруды; false — не хватило, ничего не тронуто. */
    public static boolean pay(ServerPlayer p, long n) {
        if (free(p) || n <= 0) return true;
        if (have(p) < n) return false;
        if (dollars()) return (boolean) call(withdraw, call(bankGet, null, p.server), p.getUUID(), n);
        Inventory inv = p.getInventory();
        int left = (int) n;
        for (int i = 0; i < inv.getContainerSize() && left > 0; i++) if (inv.getItem(i).is(Items.EMERALD)) {
            int k = Math.min(left, inv.getItem(i).getCount());
            inv.getItem(i).shrink(k);
            left -= k;
        }
        return true;
    }

    /** Одна строка в истории банка на всю заправку. */
    public static void note(MinecraftServer s, UUID who, long cents, String what, long time) {
        if (cents > 0 && dollars()) call(log, call(bankGet, null, s), who, 4, cents, what, time);
    }

    private Money() {}
}
