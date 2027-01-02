package com.zanked.dancearcade.game;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

/** Покупка приза за доллары, когда стоит мод City Coins (прежде — cash). Связь мягкая: без него лавка берёт только билеты. */
public final class Dollars {
    private static Boolean on;
    private static Method wallet, payCash, bankGet, balance, withdraw, log;

    private Dollars() {}

    public static boolean on() {
        if (on == null) on = link();
        return on;
    }

    private static boolean link() {
        String pkg = ModList.get().isLoaded("city_coins") ? "com.citycoins." : ModList.get().isLoaded("cash") ? "com.cash." : null;
        if (pkg == null) return false;
        try {
            Class<?> atm = Class.forName(pkg + "bank.AtmServer"), bank = Class.forName(pkg + "bank.Bank");
            wallet = atm.getMethod("wallet", ServerPlayer.class);
            payCash = atm.getMethod("payCash", ServerPlayer.class, long.class);
            bankGet = bank.getMethod("get", MinecraftServer.class);
            balance = bank.getMethod("balance", UUID.class);
            withdraw = bank.getMethod("withdraw", UUID.class, long.class);
            log = bank.getMethod("log", UUID.class, int.class, long.class, String.class, long.class);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LogUtils.getLogger().warn("Dance Arcade: cannot link the cash mod, prizes cost tickets only", e);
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

    /** Билет — около 20 центов: 120 билетов — $23.99. */
    public static long price(int tickets) { return tickets * 20L - 1; }

    public static String text(long cents) { return String.format(Locale.US, "$%,d.%02d", cents / 100, cents % 100); }

    /** Сначала со счёта, чего не хватает — наличными. false — не хватило, ничего не тронуто. */
    public static boolean pay(ServerPlayer p, long sum, String what) {
        if (!on()) return false;
        Object b = call(bankGet, null, p.server);
        long card = Math.min((long) call(balance, b, p.getUUID()), sum), rest = sum - card;
        if (rest > 0 && ((long) call(wallet, null, p) < rest || !(boolean) call(payCash, null, p, rest))) return false;
        if (card > 0) {
            call(withdraw, b, p.getUUID(), card);
            call(log, b, p.getUUID(), 4, card, what, p.server.overworld().getDayTime());
        }
        p.containerMenu.broadcastChanges();
        return true;
    }
}
