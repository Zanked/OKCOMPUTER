package com.retrotech.money;

import com.mojang.logging.LogUtils;
import com.retrotech.apps.AppData;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/**
 * Связь с модом «Деньги» (cash). Если он стоит, компьютер и телефон считают в долларах, а их банк — это тот же счёт, что в
 * банкомате. Связь мягкая: без мода всё остаётся на слитках и изумрудах. Суммы — в центах.
 */
public final class Dollars {
    /** Чаевые курьеру. */
    public static final int[] TIPS = {100, 300, 500};
    private static final int K_DEPOSIT = 0, K_WITHDRAW = 1, K_SENT = 2, K_RECEIVED = 3, K_PURCHASE = 4, K_SALE = 5, K_TO = 6, K_FROM = 7, K_INTEREST = 8;

    private static volatile Boolean on;
    private static Method wallet, payCash, giveCash, bankGet, balance, withdraw, deposit, transfer, log, logged, history, kind, cents, other, time, worth, isCard;
    private static Class<?> money;

    /** Стоит ли мод на деньги. Ответ одинаков у сервера и игрока: мод нужен обоим. */
    public static boolean on() {
        Boolean b = on;
        return b != null ? b : link();
    }

    private static synchronized boolean link() {
        if (on != null) return on;
        boolean ok = false;
        if (ModList.get() != null && ModList.get().isLoaded("cash")) try {
            Class<?> atm = Class.forName("com.cash.bank.AtmServer"), bank = Class.forName("com.cash.bank.Bank"), entry = Class.forName("com.cash.bank.Bank$Entry");
            money = Class.forName("com.cash.item.MoneyItem");
            wallet = atm.getMethod("wallet", ServerPlayer.class);
            payCash = atm.getMethod("payCash", ServerPlayer.class, long.class);
            giveCash = atm.getDeclaredMethod("giveCash", ServerPlayer.class, long.class);
            giveCash.setAccessible(true);
            bankGet = bank.getMethod("get", MinecraftServer.class);
            balance = bank.getMethod("balance", UUID.class);
            withdraw = bank.getMethod("withdraw", UUID.class, long.class);
            deposit = bank.getMethod("deposit", UUID.class, long.class);
            transfer = bank.getMethod("transfer", UUID.class, UUID.class, long.class);
            log = bank.getMethod("log", UUID.class, int.class, long.class, String.class, long.class);
            logged = bank.getMethod("logged", UUID.class);
            history = bank.getMethod("history", UUID.class);
            kind = entry.getMethod("kind");
            cents = entry.getMethod("cents");
            other = entry.getMethod("other");
            time = entry.getMethod("time");
            worth = money.getMethod("cents");
            isCard = money.getMethod("isCard");
            ok = true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LogUtils.getLogger().warn("Retrotech: this version of the cash mod is too old for dollars on computers, 3.2.0 is needed", e);
        }
        on = ok;
        return ok;
    }

    private static Object call(Method m, Object on, Object... args) {
        try {
            return m.invoke(on, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cash mod: " + m.getName(), e);
        }
    }

    // ------------------------------------------------------------------ подписи
    /** «$24,999», «$4,144.25», «$0.75»: нули после точки не пишем, тысячи — через запятую, как в США. */
    public static String text(long c) {
        long a = Math.abs(c);
        String s = String.format(Locale.US, "%,d", a / 100);
        if (a % 100 != 0) s += String.format(Locale.US, ".%02d", a % 100);
        return (c < 0 ? "−$" : "$") + s;
    }

    /** Коротко, для узких мест: «$24.9K», «$1.2M». */
    public static String tight(long c) {
        if (c < 1_000_000) return text(c >= 100_000 ? c / 100 * 100 : c);
        if (c < 100_000_000) return String.format(Locale.US, "$%d.%dK", c / 100_000, c / 10_000 % 10);
        return String.format(Locale.US, "$%d.%dM", c / 100_000_000, c / 10_000_000 % 10);
    }

    /** «12.5» -> 1250; пусто или неверно — 0. */
    public static long parse(String s) {
        if (s == null) return 0;
        s = s.replace(',', '.').replaceAll("[^0-9.]", "");
        int dot = s.indexOf('.');
        String d = dot < 0 ? s : s.substring(0, dot), c = dot < 0 ? "" : s.substring(dot + 1).replace(".", "");
        if (d.length() > 9) return 0;
        c = (c + "00").substring(0, 2);
        return (d.isEmpty() ? 0 : Long.parseLong(d) * 100) + Long.parseLong(c);
    }

    /** Сумма для поля ввода: «12.50». */
    public static String plain(long c) {
        return c % 100 == 0 ? Long.toString(c / 100) : String.format(Locale.US, "%d.%02d", c / 100, c % 100);
    }

    // ------------------------------------------------------------------ наличные
    /** Наличные в инвентаре — считается и у игрока на экране. */
    public static long wallet(Player p) {
        if (p == null || !on()) return 0;
        Inventory inv = p.getInventory();
        long n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty() || !money.isInstance(s.getItem()) || (boolean) call(isCard, s.getItem())) continue;
            n += (long) call(worth, s.getItem()) * s.getCount();
        }
        return n;
    }

    // ------------------------------------------------------------------ сервер
    private static Object bank(MinecraftServer s) {
        return call(bankGet, null, s);
    }

    private static long now(ServerPlayer p) {
        return p.server.overworld().getDayTime();
    }

    public static long balance(MinecraftServer s, UUID id) {
        return (long) call(balance, bank(s), id);
    }

    /** Оплатить: сначала со счёта, чего не хватает — наличными. false — денег мало, ничего не тронуто. */
    public static boolean pay(ServerPlayer p, long sum, String what) {
        if (sum <= 0) return true;
        Object b = bank(p.server);
        long has = (long) call(balance, b, p.getUUID()), card = Math.min(has, sum), rest = sum - card;
        if (rest > 0 && ((long) call(wallet, null, p) < rest || !(boolean) call(payCash, null, p, rest))) return false;
        if (card > 0) {
            call(withdraw, b, p.getUUID(), card);
            call(log, b, p.getUUID(), K_PURCHASE, card, what, now(p));
        }
        return true;
    }

    /** Вернуть деньги на счёт. */
    public static void refund(ServerPlayer p, long sum, String what) {
        if (sum <= 0) return;
        Object b = bank(p.server);
        if ((boolean) call(deposit, b, p.getUUID(), sum)) call(log, b, p.getUUID(), K_DEPOSIT, sum, what, now(p));
        else call(giveCash, null, p, sum);
    }

    /** Внести наличные (sum ≤ 0 — все). */
    public static int deposit(ServerPlayer p, long sum) {
        long has = (long) call(wallet, null, p);
        if (has <= 0) return AppData.NO_ITEMS;
        if (sum <= 0) sum = has;
        if (sum > has) return AppData.POOR;
        Object b = bank(p.server);
        if (!(boolean) call(payCash, null, p, sum)) return AppData.POOR;
        if (!(boolean) call(deposit, b, p.getUUID(), sum)) {
            call(giveCash, null, p, sum);
            return AppData.LIMIT;
        }
        call(log, b, p.getUUID(), K_DEPOSIT, sum, "", now(p));
        return AppData.OK;
    }

    public static int withdraw(ServerPlayer p, long sum) {
        if (sum > 1_000_000) return AppData.LIMIT;                     // как в банкомате: не больше $10 000 за раз
        Object b = bank(p.server);
        if (sum <= 0 || !(boolean) call(withdraw, b, p.getUUID(), sum)) return AppData.POOR;
        call(giveCash, null, p, sum);
        call(log, b, p.getUUID(), K_WITHDRAW, sum, "", now(p));
        return AppData.OK;
    }

    public static int send(ServerPlayer p, UUID to, String toName, long sum) {
        if (sum <= 0) return AppData.POOR;
        if (sum > 10_000_000) return AppData.LIMIT;                    // $100 000, как в банкомате
        Object b = bank(p.server);
        if (!(boolean) call(transfer, b, p.getUUID(), to, sum)) return AppData.POOR;
        call(log, b, p.getUUID(), K_SENT, sum, toName, now(p));
        call(log, b, to, K_RECEIVED, sum, p.getGameProfile().getName(), now(p));
        return AppData.OK;
    }

    /** Со счёта в копилку или обратно: саму копилку ведёт {@link com.retrotech.apps.BankStore}. */
    public static boolean toSavings(ServerPlayer p, long sum) {
        Object b = bank(p.server);
        if (sum <= 0 || !(boolean) call(withdraw, b, p.getUUID(), sum)) return false;
        call(log, b, p.getUUID(), K_TO, sum, "", now(p));
        return true;
    }

    public static boolean fromSavings(ServerPlayer p, long sum) {
        Object b = bank(p.server);
        if (sum <= 0 || !(boolean) call(deposit, b, p.getUUID(), sum)) return false;
        call(log, b, p.getUUID(), K_FROM, sum, "", now(p));
        return true;
    }

    public static void interest(MinecraftServer s, UUID id, long sum) {
        call(log, bank(s), id, K_INTEREST, sum, "", s.overworld().getDayTime());
    }

    /** История счёта в виде операций приложения, новые первыми. Остаток после каждой считается назад от нынешнего. */
    public static List<AppData.Txn> history(MinecraftServer s, UUID id) {
        Object b = bank(s);
        List<?> l = (List<?>) call(history, b, id);
        long after = (long) call(balance, b, id), n = (long) call(logged, b, id);
        List<AppData.Txn> out = new ArrayList<>(l.size());
        for (int i = 0; i < l.size() && i < 40; i++) {
            Object e = l.get(i);
            int k = (int) call(kind, e);
            long sum = (long) call(cents, e), t = (long) call(time, e);
            String who = (String) call(other, e);
            boolean person = k == K_SENT || k == K_RECEIVED;
            int kind = switch (k) {
                case K_DEPOSIT -> AppData.DEPOSIT;
                case K_WITHDRAW -> AppData.WITHDRAW;
                case K_SENT -> AppData.SEND;
                case K_RECEIVED -> AppData.RECEIVE;
                case K_SALE -> AppData.SALE;
                case K_TO -> AppData.TO_SAVINGS;
                case K_FROM -> AppData.FROM_SAVINGS;
                case K_INTEREST -> AppData.INTEREST;
                default -> AppData.SHOP;
            };
            out.add(new AppData.Txn(n - i, kind, sum, after, null, person ? who : "", person ? "" : who, Math.floorDiv(t, 24000L) + 1, (int) Math.floorMod(t, 24000L), AppData.ST_DONE));
            if (k == K_DEPOSIT || k == K_RECEIVED || k == K_SALE || k == K_FROM) after -= sum;
            else if (k != K_INTEREST) after += sum;
        }
        return out;
    }

    private Dollars() {}
}
