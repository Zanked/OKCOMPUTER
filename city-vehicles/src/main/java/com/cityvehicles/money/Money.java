package com.cityvehicles.money;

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
 * Оплата. С модом «Деньги» (cash) — наличными или картой, без него — изумрудами; в творческом режиме бесплатно.
 * С cash связь мягкая: мод работает и без него, а если там что-то поменяется, просто перейдёт на изумруды.
 */
public final class Money {
    public static final int FREE = 0, CASH = 1, CARD = 2, EMERALD = 3;

    private static Method wallet, payCash, giveCash, findCard, bankGet, balance, withdraw, deposit, log, owner;
    private static DataComponentType<?> cardData;
    private static Boolean on;

    /** Есть ли мод на деньги. */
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
            findCard = atm.getMethod("findCard", ServerPlayer.class);
            giveCash = atm.getDeclaredMethod("giveCash", ServerPlayer.class, long.class);
            giveCash.setAccessible(true);
            bankGet = bank.getMethod("get", MinecraftServer.class);
            balance = bank.getMethod("balance", UUID.class);
            withdraw = bank.getMethod("withdraw", UUID.class, long.class);
            deposit = bank.getMethod("deposit", UUID.class, long.class);
            log = bank.getMethod("log", UUID.class, int.class, long.class, String.class, long.class);
            owner = card.getMethod("owner");
            cardData = (DataComponentType<?>) ((java.util.function.Supplier<?>) main.getField("CARD_DATA").get(null)).get();
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LogUtils.getLogger().warn("CityVehicles: cannot link City Coins, tickets cost emeralds", e);
            return false;
        }
    }

    private static Object call(Method m, Object on, Object... args) {
        try {
            return m.invoke(on, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("City Coins: " + m.getName(), e);
        }
    }

    public static long wallet(ServerPlayer p) {
        if (cash()) return (long) call(wallet, null, p);
        long n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(Items.EMERALD)) n += p.getInventory().getItem(i).getCount();
        return n;
    }

    /** Деньги на своей карте; -1 — карты нет. */
    public static long card(ServerPlayer p) {
        if (!cash()) return -1;
        ItemStack s = (ItemStack) call(findCard, null, p);
        Object d = s.isEmpty() ? null : s.get(cardData);
        return d != null && p.getUUID().equals(call(owner, d)) ? (long) call(balance, call(bankGet, null, p.server), p.getUUID()) : -1;
    }

    /** Списать; false — не хватило, ничего не тронуто. */
    public static boolean pay(ServerPlayer p, int kind, long amount, String what) {
        return switch (kind) {
            case FREE -> p.getAbilities().instabuild;
            case CASH -> cash() && (boolean) call(payCash, null, p, amount);
            case CARD -> {
                if (card(p) < amount) yield false;
                Object bank = call(bankGet, null, p.server);
                if (!(boolean) call(withdraw, bank, p.getUUID(), amount)) yield false;
                call(log, bank, p.getUUID(), 4, amount, what, p.serverLevel().getDayTime());
                yield true;
            }
            case EMERALD -> {
                if (cash() || wallet(p) < amount) yield false;
                Inventory inv = p.getInventory();
                int left = (int) amount;
                for (int i = 0; i < inv.getContainerSize() && left > 0; i++) if (inv.getItem(i).is(Items.EMERALD)) {
                    int n = Math.min(left, inv.getItem(i).getCount());
                    inv.getItem(i).shrink(n);
                    left -= n;
                }
                yield true;
            }
            default -> false;
        };
    }

    /** Вернуть деньги за билет тем же способом. */
    public static void back(ServerPlayer p, int kind, long amount, String what) {
        if (amount <= 0) return;
        if (kind == EMERALD) {
            ItemStack s = new ItemStack(Items.EMERALD, (int) Math.min(64, amount));
            if (!p.getInventory().add(s)) p.drop(s, false);
        } else if (cash() && kind == CARD) {
            Object bank = call(bankGet, null, p.server);
            if ((boolean) call(deposit, bank, p.getUUID(), amount)) call(log, bank, p.getUUID(), 0, amount, what, p.serverLevel().getDayTime());
        } else if (cash() && kind == CASH) call(giveCash, null, p, amount);
    }

    /** Цена поездки: с деньгами — центы, без них — изумруды. */
    public static long price(double blocks) {
        if (!cash()) return blocks < 400 ? 1 : 2;
        return Math.clamp(Math.round((150 + blocks * 0.3) / 25) * 25, 150, 1000);
    }

    /** Метро: билет от $2 и чуть больше за расстояние. */
    public static long metro(double blocks) {
        if (!cash()) return price(blocks);
        return Math.clamp(Math.round((200 + blocks * 0.3) / 25) * 25, 200, 1200);
    }

    /** Такси: $3 за посадку и цент за каждый блок — чем дальше, тем дороже. */
    public static long taxi(double blocks) {
        if (!cash()) return blocks < 400 ? 1 : blocks < 1500 ? 2 : 3;
        return Math.max(300, Math.round((300 + blocks) / 25) * 25);
    }

    /** Сумма словами игры: «$3.25» или «2 изумруда». */
    public static net.minecraft.network.chat.Component text(long n) {
        return cash() ? net.minecraft.network.chat.Component.literal(String.format(java.util.Locale.ROOT, "$%d.%02d", n / 100, n % 100)) : net.minecraft.network.chat.Component.translatable("taxi.city_vehicles.emerald", n);
    }

    private Money() {}
}
