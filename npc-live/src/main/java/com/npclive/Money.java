package com.npclive;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.util.UUID;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;

/** Награды деньгами. С модом «Деньги» — на карту или наличными, без него — изумрудами. */
public final class Money {
    private static Method wallet, payCash, giveCash, findCard, bankGet, balance, withdraw, deposit, log, owner;
    private static DataComponentType<?> cardData;
    private static Boolean on;

    public static boolean cash() {
        if (on == null) on = link();
        return on;
    }

    private static boolean link() {
        if (!ModList.get().isLoaded("city_coins")) return false;
        try {
            Class<?> atm = Class.forName("com.citycoins.bank.AtmServer"), bank = Class.forName("com.citycoins.bank.Bank"), card = Class.forName("com.citycoins.bank.CardData"), main = Class.forName("com.citycoins.CityCoins");
            wallet = atm.getMethod("wallet", ServerPlayer.class);
            payCash = atm.getMethod("payCash", ServerPlayer.class, long.class);
            giveCash = atm.getMethod("giveCash", ServerPlayer.class, long.class);
            findCard = atm.getMethod("findCard", ServerPlayer.class);
            bankGet = bank.getMethod("get", MinecraftServer.class);
            balance = bank.getMethod("balance", UUID.class);
            withdraw = bank.getMethod("withdraw", UUID.class, long.class);
            deposit = bank.getMethod("deposit", UUID.class, long.class);
            log = bank.getMethod("log", UUID.class, int.class, long.class, String.class, long.class);
            owner = card.getMethod("owner");
            cardData = (DataComponentType<?>) ((java.util.function.Supplier<?>) main.getField("CARD_DATA").get(null)).get();
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LogUtils.getLogger().warn("NpcLive: cannot link the cash mod, rewards are emeralds", e);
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

    private static boolean card(ServerPlayer p) {
        ItemStack s = (ItemStack) call(findCard, null, p);
        Object d = s.isEmpty() ? null : s.get(cardData);
        return d != null && p.getUUID().equals(call(owner, d));
    }

    /** Сколько у игрока: доллары на карте или в кошельке (что больше), без мода на деньги — изумруды. */
    public static long has(ServerPlayer p) {
        if (!cash()) return p.getInventory().countItem(Items.EMERALD);
        long w = (long) call(wallet, null, p), c = card(p) ? (long) call(balance, call(bankGet, null, p.server), p.getUUID()) : 0;
        return Math.max(w, c) / 100;
    }

    /** Дать (больше нуля) или забрать (меньше). false — не хватило, ничего не тронуто. */
    public static boolean move(ServerPlayer p, int n, String who) {
        if (n == 0) return true;
        if (!cash()) {
            if (n > 0) for (int left = n; left > 0; left -= 64) give(p, new ItemStack(Items.EMERALD, Math.min(64, left)));
            else {
                if (p.getInventory().countItem(Items.EMERALD) < -n) return false;
                p.getInventory().clearOrCountMatchingItems(s -> s.is(Items.EMERALD), -n, p.inventoryMenu.getCraftSlots());
            }
            return true;
        }
        long cents = Math.abs((long) n) * 100;
        Object bank = call(bankGet, null, p.server);
        if (n > 0) {
            if (card(p) && (boolean) call(deposit, bank, p.getUUID(), cents)) call(log, bank, p.getUUID(), 5, cents, who, p.serverLevel().getDayTime());
            else call(giveCash, null, p, cents);
            return true;
        }
        if (card(p) && (long) call(balance, bank, p.getUUID()) >= cents && (boolean) call(withdraw, bank, p.getUUID(), cents)) {
            call(log, bank, p.getUUID(), 4, cents, who, p.serverLevel().getDayTime());
            return true;
        }
        return (boolean) call(payCash, null, p, cents);
    }

    public static void give(ServerPlayer p, ItemStack s) {
        if (!p.getInventory().add(s) || !s.isEmpty()) {
            if (s.isEmpty()) return;
            var e = p.drop(s, false);
            if (e != null) {
                e.setNoPickUpDelay();
                e.setTarget(p.getUUID());
            }
        }
    }

    private Money() {}
}
