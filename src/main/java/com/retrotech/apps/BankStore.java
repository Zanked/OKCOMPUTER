package com.retrotech.apps;

import com.retrotech.apps.AppData.Txn;
import com.retrotech.chat.Chats;
import com.retrotech.money.Dollars;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Банк «Изумруд» (хранится вместе с миром). Валюта — изумруды: внести из инвентаря, снять обратно, перевести
 * другому игроку, отложить в копилку под процент. Переводы идут несколько секунд со стадиями
 * «отправлен → в пути → зачислен». Всё считает сервер; клиент только показывает.
 * С модом на деньги счёт общий с банкоматом ({@link Dollars}), здесь остаётся только копилка.
 */
public final class BankStore extends SavedData {
    private static final String NAME = "retrotech_bank";
    private static final int KEEP = 60;
    /** Через сколько тиков перевод «в пути» и когда зачисляется. */
    private static final int PENDING_AT = 20, DONE_AT = 100;
    public static final long MAX_SEND = 100_000;

    static final class Account {
        long balance, savings, earned, since, lastDay, nextTxn = 1;
        /** Копилка в центах — когда стоит мод на деньги (сам счёт тогда общий с банкоматом). */
        long centsSaved, centsEarned;
        int card;
        final ArrayDeque<Txn> txns = new ArrayDeque<>();
    }

    private static final class Transfer {
        UUID from, to;
        long amount, fromTxn, startedAt;
        String note = "";
        boolean pendingShown;
    }

    private final Map<UUID, Account> accounts = new HashMap<>();
    private final List<Transfer> transfers = new ArrayList<>();
    private final Map<UUID, Long> rate = new HashMap<>();

    public static BankStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(BankStore::new, BankStore::load, null), NAME);
    }

    // ------------------------------------------------------------------ сохранение
    private static BankStore load(CompoundTag tag, HolderLookup.Provider registries) {
        BankStore b = new BankStore();
        CompoundTag acc = tag.getCompound("Accounts");
        for (String k : acc.getAllKeys()) {
            UUID id;
            try {
                id = UUID.fromString(k);
            } catch (IllegalArgumentException e) {
                continue;
            }
            CompoundTag t = acc.getCompound(k);
            Account a = new Account();
            a.balance = Math.max(0, t.getLong("Balance"));
            a.savings = Math.max(0, t.getLong("Savings"));
            a.earned = t.getLong("Earned");
            a.centsSaved = Math.max(0, t.getLong("CentsSaved"));
            a.centsEarned = t.getLong("CentsEarned");
            a.since = t.getLong("Since");
            a.lastDay = t.getLong("LastDay");
            a.nextTxn = Math.max(1, t.getLong("NextTxn"));
            a.card = t.getInt("Card");
            ListTag l = t.getList("Txns", Tag.TAG_COMPOUND);
            for (int i = 0; i < l.size(); i++) a.txns.add(loadTxn(l.getCompound(i)));
            b.accounts.put(id, a);
        }
        ListTag tr = tag.getList("Transfers", Tag.TAG_COMPOUND);
        for (int i = 0; i < tr.size(); i++) {
            CompoundTag t = tr.getCompound(i);
            if (!t.hasUUID("From") || !t.hasUUID("To")) continue;
            Transfer x = new Transfer();
            x.from = t.getUUID("From");
            x.to = t.getUUID("To");
            x.amount = t.getLong("Amount");
            x.fromTxn = t.getLong("FromTxn");
            x.note = t.getString("Note");
            x.startedAt = Long.MIN_VALUE;           // после загрузки зачисляем сразу
            b.transfers.add(x);
        }
        return b;
    }

    private static Txn loadTxn(CompoundTag t) {
        return new Txn(t.getLong("Id"), t.getInt("Kind"), t.getLong("Amount"), t.getLong("Bal"), t.hasUUID("Other") ? t.getUUID("Other") : null,
                t.getString("OtherName"), t.getString("Note"), t.getLong("Day"), t.getInt("Tod"), t.getInt("Stage"));
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag acc = new CompoundTag();
        accounts.forEach((id, a) -> {
            CompoundTag t = new CompoundTag();
            t.putLong("Balance", a.balance);
            t.putLong("Savings", a.savings);
            t.putLong("Earned", a.earned);
            t.putLong("CentsSaved", a.centsSaved);
            t.putLong("CentsEarned", a.centsEarned);
            t.putLong("Since", a.since);
            t.putLong("LastDay", a.lastDay);
            t.putLong("NextTxn", a.nextTxn);
            t.putInt("Card", a.card);
            ListTag l = new ListTag();
            for (Txn x : a.txns) {
                CompoundTag c = new CompoundTag();
                c.putLong("Id", x.id());
                c.putInt("Kind", x.kind());
                c.putLong("Amount", x.amount());
                c.putLong("Bal", x.balance());
                if (x.other() != null) c.putUUID("Other", x.other());
                c.putString("OtherName", x.otherName() != null ? x.otherName() : "");
                c.putString("Note", x.note() != null ? x.note() : "");
                c.putLong("Day", x.day());
                c.putInt("Tod", x.tod());
                c.putInt("Stage", x.stage());
                l.add(c);
            }
            t.put("Txns", l);
            acc.put(id.toString(), t);
        });
        tag.put("Accounts", acc);
        ListTag tr = new ListTag();
        for (Transfer x : transfers) {
            CompoundTag t = new CompoundTag();
            t.putUUID("From", x.from);
            t.putUUID("To", x.to);
            t.putLong("Amount", x.amount);
            t.putLong("FromTxn", x.fromTxn);
            t.putString("Note", x.note);
            tr.add(t);
        }
        tag.put("Transfers", tr);
        return tag;
    }

    // ------------------------------------------------------------------ счёт
    private static long day(MinecraftServer s) {
        return s.overworld().getDayTime() / 24000L + 1;
    }

    private static int tod(MinecraftServer s) {
        return (int) Math.floorMod(s.overworld().getDayTime(), 24000L);
    }

    private Account account(MinecraftServer s, UUID id) {
        Account a = accounts.get(id);
        if (a == null) {
            a = new Account();
            a.since = a.lastDay = day(s);
            a.card = 1000 + Math.floorMod(id.hashCode() * 31 + (int) s.overworld().getGameTime(), 9000);
            accounts.put(id, a);
            setDirty();
        }
        interest(s, id, a);
        return a;
    }

    /** Проценты копилки за прошедшие игровые дни (не больше чем за неделю разом). */
    private void interest(MinecraftServer s, UUID id, Account a) {
        long today = day(s);
        if (a.lastDay >= today) return;
        long days = Math.min(7, today - a.lastDay);
        long total = 0;
        if (Dollars.on()) {
            for (int i = 0; i < days && a.centsSaved >= AppData.interestFrom(); i++) {
                long add = Math.max(1, Math.min(AppData.interestCap(), a.centsSaved * AppData.INTEREST_PCT / 100));
                a.centsSaved += add;
                total += add;
            }
            a.lastDay = today;
            a.centsEarned += total;
            if (total > 0) Dollars.interest(s, id, total);
            setDirty();
            return;
        }
        for (int i = 0; i < days; i++) {
            if (a.savings < 10) break;
            long add = Math.max(1, Math.min(AppData.INTEREST_CAP, a.savings * AppData.INTEREST_PCT / 100));
            a.savings += add;
            total += add;
        }
        a.lastDay = today;
        if (total > 0) {
            a.earned += total;
            add(s, a, AppData.INTEREST, total, a.savings, null, "", "", AppData.ST_DONE);
        }
        setDirty();
    }

    private Txn add(MinecraftServer s, Account a, int kind, long amount, long balance, UUID other, String otherName, String note, int stage) {
        Txn t = new Txn(a.nextTxn++, kind, amount, balance, other, otherName, note, day(s), tod(s), stage);
        a.txns.addFirst(t);
        while (a.txns.size() > KEEP) a.txns.removeLast();
        setDirty();
        return t;
    }

    private void restage(Account a, long txnId, int stage) {
        List<Txn> l = new ArrayList<>(a.txns);
        for (int i = 0; i < l.size(); i++) {
            Txn t = l.get(i);
            if (t.id() != txnId) continue;
            l.set(i, new Txn(t.id(), t.kind(), t.amount(), t.balance(), t.other(), t.otherName(), t.note(), t.day(), t.tod(), stage));
            a.txns.clear();
            a.txns.addAll(l);
            setDirty();
            return;
        }
    }

    public AppData.Bank view(MinecraftServer s, UUID id) {
        Account a = account(s, id);
        if (Dollars.on()) return new AppData.Bank(Dollars.balance(s, id), a.centsSaved, a.centsEarned, a.card, a.since, day(s), Dollars.history(s, id));
        List<Txn> l = new ArrayList<>(Math.min(40, a.txns.size()));
        for (Txn t : a.txns) {
            if (l.size() >= 40) break;
            l.add(t);
        }
        return new AppData.Bank(a.balance, a.savings, a.earned, a.card, a.since, day(s), l);
    }

    // ------------------------------------------------------------------ действия
    private boolean tooFast(ServerPlayer p) {
        long now = p.server.getTickCount();
        Long last = rate.get(p.getUUID());
        if (last != null && now - last < 4) return true;
        rate.put(p.getUUID(), now);
        return false;
    }

    /** Внести изумруды из инвентаря (amount ≤ 0 — все). */
    public int deposit(ServerPlayer p, long amount) {
        if (tooFast(p)) return AppData.LIMIT;
        if (Dollars.on()) return sound(p, Dollars.deposit(p, amount), SoundEvents.EXPERIENCE_ORB_PICKUP, 1.4F);
        var inv = p.getInventory();
        int have = inv.countItem(Items.EMERALD);
        if (have <= 0) return AppData.NO_ITEMS;
        int n = (int) (amount <= 0 ? have : Math.min(amount, have));
        int took = inv.clearOrCountMatchingItems(st -> st.is(Items.EMERALD), n, p.inventoryMenu.getCraftSlots());
        if (took <= 0) return AppData.NO_ITEMS;
        p.containerMenu.broadcastChanges();
        Account a = account(p.server, p.getUUID());
        a.balance += took;
        add(p.server, a, AppData.DEPOSIT, took, a.balance, null, "", "", AppData.ST_DONE);
        p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.4F, 1.4F);
        return AppData.OK;
    }

    /** Снять изумруды в инвентарь (что не влезло — падает рядом). */
    public int withdraw(ServerPlayer p, long amount) {
        if (tooFast(p)) return AppData.LIMIT;
        if (Dollars.on()) return sound(p, Dollars.withdraw(p, amount), SoundEvents.ITEM_PICKUP, 1.1F);
        Account a = account(p.server, p.getUUID());
        if (amount <= 0 || amount > a.balance) return AppData.POOR;
        if (amount > 64L * 36) return AppData.LIMIT;
        a.balance -= amount;
        long left = amount;
        while (left > 0) {
            ItemStack st = new ItemStack(Items.EMERALD, (int) Math.min(64, left));
            left -= st.getCount();
            if (!p.getInventory().add(st) && !st.isEmpty()) p.drop(st, false);
        }
        p.containerMenu.broadcastChanges();
        add(p.server, a, AppData.WITHDRAW, amount, a.balance, null, "", "", AppData.ST_DONE);
        p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5F, 1.1F);
        return AppData.OK;
    }

    /** Перевод другому игроку: деньги списываются сразу, зачисляются через несколько секунд. */
    public int send(ServerPlayer p, UUID to, long amount, String note) {
        if (tooFast(p)) return AppData.LIMIT;
        if (to == null) return AppData.NO_PLAYER;
        if (to.equals(p.getUUID())) return AppData.SELF;
        Chats chats = Chats.get(p.server);
        if (!chats.known(to)) return AppData.NO_PLAYER;
        if (Dollars.on()) {
            int r = Dollars.send(p, to, chats.name(to), amount);
            ServerPlayer rp = r == AppData.OK ? p.server.getPlayerList().getPlayer(to) : null;
            if (rp != null) {
                rp.level().playSound(null, rp.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.4F, 1.6F);
                AppsNet.bankSync(rp, -1, -1);
            }
            return r;
        }
        Account a = account(p.server, p.getUUID());
        if (amount <= 0 || amount > a.balance) return AppData.POOR;
        if (amount > MAX_SEND) return AppData.LIMIT;
        int mine = 0;
        for (Transfer x : transfers) if (x.from.equals(p.getUUID())) mine++;
        if (mine >= 5) return AppData.LIMIT;
        String clean = com.retrotech.chat.ChatData.clean(note, AppData.MAX_NOTE);
        a.balance -= amount;
        Txn t = add(p.server, a, AppData.SEND, amount, a.balance, to, chats.name(to), clean, AppData.ST_SENT);
        Transfer x = new Transfer();
        x.from = p.getUUID();
        x.to = to;
        x.amount = amount;
        x.note = clean;
        x.fromTxn = t.id();
        x.startedAt = p.server.getTickCount();
        transfers.add(x);
        setDirty();
        return AppData.OK;
    }

    private static int sound(ServerPlayer p, int result, net.minecraft.sounds.SoundEvent ev, float pitch) {
        if (result == AppData.OK) {
            p.containerMenu.broadcastChanges();
            p.level().playSound(null, p.blockPosition(), ev, SoundSource.PLAYERS, 0.4F, pitch);
        }
        return result;
    }

    /**
     * Старый счёт в изумрудах: с модом на деньги банк считает в долларах, поэтому изумруды возвращаются игроку в свободные
     * ячейки. Что не влезло, ждёт на счёте до следующего раза. Возвращает, сколько отдано.
     */
    public int returnOld(ServerPlayer p) {
        Account a = Dollars.on() ? accounts.get(p.getUUID()) : null;
        if (a == null || a.balance + a.savings <= 0) return 0;
        int gave = 0;
        while (a.balance + a.savings > 0) {
            int n = (int) Math.min(64, a.balance + a.savings);
            ItemStack st = new ItemStack(Items.EMERALD, n);
            if (p.getInventory().getFreeSlot() < 0) break;             // только в пустую ячейку: ничего не падает на землю
            p.getInventory().add(st);
            long fromBalance = Math.min(a.balance, n);
            a.balance -= fromBalance;
            a.savings -= n - fromBalance;
            gave += n;
        }
        if (gave > 0) {
            setDirty();
            p.containerMenu.broadcastChanges();
        }
        return gave;
    }

    public int toSavings(ServerPlayer p, long amount) {
        if (tooFast(p)) return AppData.LIMIT;
        Account a = account(p.server, p.getUUID());
        if (Dollars.on()) {
            if (!Dollars.toSavings(p, amount)) return AppData.POOR;
            a.centsSaved += amount;
            setDirty();
            return AppData.OK;
        }
        if (amount <= 0 || amount > a.balance) return AppData.POOR;
        a.balance -= amount;
        a.savings += amount;
        add(p.server, a, AppData.TO_SAVINGS, amount, a.balance, null, "", "", AppData.ST_DONE);
        return AppData.OK;
    }

    public int fromSavings(ServerPlayer p, long amount) {
        if (tooFast(p)) return AppData.LIMIT;
        Account a = account(p.server, p.getUUID());
        if (Dollars.on()) {
            if (amount <= 0 || amount > a.centsSaved || !Dollars.fromSavings(p, amount)) return AppData.POOR;
            a.centsSaved -= amount;
            setDirty();
            return AppData.OK;
        }
        if (amount <= 0 || amount > a.savings) return AppData.POOR;
        a.savings -= amount;
        a.balance += amount;
        add(p.server, a, AppData.FROM_SAVINGS, amount, a.balance, null, "", "", AppData.ST_DONE);
        return AppData.OK;
    }

    /** Оплата доставки с карты: списать изумруды со счёта, если хватает. */
    public boolean pay(ServerPlayer p, long amount, String what) {
        if (amount <= 0) return true;
        Account a = account(p.server, p.getUUID());
        if (a.balance < amount) return false;
        a.balance -= amount;
        add(p.server, a, AppData.SHOP, amount, a.balance, null, "", what, AppData.ST_DONE);
        return true;
    }

    public long balance(MinecraftServer s, UUID id) {
        Account a = accounts.get(id);
        return a == null ? 0 : a.balance;
    }

    // ------------------------------------------------------------------ переводы в пути
    /** Каждый тик сервера: стадии переводов, зачисление. */
    public void tick(MinecraftServer s) {
        if (transfers.isEmpty()) return;
        long now = s.getTickCount();
        Iterator<Transfer> it = transfers.iterator();
        List<UUID> touched = new ArrayList<>();
        while (it.hasNext()) {
            Transfer x = it.next();
            long age = x.startedAt == Long.MIN_VALUE ? DONE_AT : now - x.startedAt;
            if (age < 0) {                         // счётчик тиков сбросился после перезапуска
                x.startedAt = now;
                continue;
            }
            Account from = account(s, x.from);
            if (!x.pendingShown && age >= PENDING_AT) {
                x.pendingShown = true;
                restage(from, x.fromTxn, AppData.ST_PENDING);
                touched.add(x.from);
            }
            if (age < DONE_AT) continue;
            it.remove();
            Account to = account(s, x.to);
            to.balance += x.amount;
            Chats chats = Chats.get(s);
            add(s, to, AppData.RECEIVE, x.amount, to.balance, x.from, chats.name(x.from), x.note, AppData.ST_DONE);
            restage(from, x.fromTxn, AppData.ST_DONE);
            touched.add(x.from);
            touched.add(x.to);
            ServerPlayer rp = s.getPlayerList().getPlayer(x.to);
            if (rp != null) rp.level().playSound(null, rp.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.4F, 1.6F);
        }
        for (UUID u : touched) {
            ServerPlayer sp = s.getPlayerList().getPlayer(u);
            if (sp != null) AppsNet.bankSync(sp, -1, -1);
        }
    }
}
