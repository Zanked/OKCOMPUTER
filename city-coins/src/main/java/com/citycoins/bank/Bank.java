package com.citycoins.bank;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Счета игроков: баланс в центах и хэш PIN-кода. Хранится в мире, поэтому деньги нельзя размножить копированием карты. */
public final class Bank extends SavedData {
    public static final long MAX = 1_000_000_000_000L;
    private static final SavedData.Factory<Bank> FACTORY = new SavedData.Factory<>(Bank::new, Bank::load, null);

    /** Операция в истории счёта. kind — K_*, time — время мира (getDayTime). */
    public record Entry(int kind, long cents, String other, long time) {}
    public static final int K_DEPOSIT = 0, K_WITHDRAW = 1, K_SENT = 2, K_RECEIVED = 3, K_PURCHASE = 4, K_SALE = 5, K_TO_SAVINGS = 6, K_FROM_SAVINGS = 7, K_INTEREST = 8;
    public static final int LOG_MAX = 40;

    private static final class Account {
        long cents;
        String pin = "";
        String name = "";
        long logged;                                                  // сколько операций было всего: номер последней
        final ArrayDeque<Entry> log = new ArrayDeque<>();            // новые первыми
    }

    private final Map<UUID, Account> accounts = new HashMap<>();

    public static Bank get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "city_coins_bank");
    }

    private Account acc(UUID id) {
        return accounts.computeIfAbsent(id, k -> new Account());
    }

    public long balance(UUID id) {
        Account a = accounts.get(id);
        return a == null ? 0 : a.cents;
    }

    public boolean hasPin(UUID id) {
        Account a = accounts.get(id);
        return a != null && !a.pin.isEmpty();
    }

    public boolean checkPin(UUID id, String pin) {
        Account a = accounts.get(id);
        return a != null && !a.pin.isEmpty() && a.pin.equals(hash(id, pin));
    }

    public void setPin(UUID id, String pin) {
        acc(id).pin = hash(id, pin);
        setDirty();
    }

    /** Кладёт на счёт; false, если счёт переполнится. */
    public boolean deposit(UUID id, long cents) {
        Account a = acc(id);
        if (cents <= 0 || a.cents + cents > MAX) return false;
        a.cents += cents;
        setDirty();
        return true;
    }

    public boolean withdraw(UUID id, long cents) {
        Account a = acc(id);
        if (cents <= 0 || a.cents < cents) return false;
        a.cents -= cents;
        setDirty();
        return true;
    }

    public void setName(UUID id, String name) {
        Account a = acc(id);
        if (!name.equals(a.name)) {
            a.name = name;
            setDirty();
        }
    }

    /** Самая длинная подпись операции: длиннее пакет истории не пропускает. */
    public static final int NOTE_MAX = 32;

    /** Обрезает строку до max знаков, не разрывая составные символы. */
    public static String cut(String s, int max) {
        if (s.length() <= max) return s;
        int n = Math.max(0, max - 3);
        if (n > 0 && Character.isHighSurrogate(s.charAt(n - 1))) n--;
        return s.substring(0, n).stripTrailing() + "...";
    }

    public void log(UUID id, int kind, long cents, String other, long time) {
        Account a = acc(id);
        a.log.addFirst(new Entry(kind, cents, other == null ? "" : cut(other, NOTE_MAX), time));
        a.logged++;
        while (a.log.size() > LOG_MAX) a.log.removeLast();
        setDirty();
    }

    /** Номер последней операции счёта: растёт на единицу с каждой записью. */
    public long logged(UUID id) {
        Account a = accounts.get(id);
        return a == null ? 0 : a.logged;
    }

    public List<Entry> history(UUID id) {
        Account a = accounts.get(id);
        return a == null ? List.of() : new ArrayList<>(a.log);
    }

    /** Перевод между счетами; false — не хватает денег или счёт получателя переполнится. */
    public boolean transfer(UUID from, UUID to, long cents) {
        if (cents <= 0 || from.equals(to)) return false;
        Account a = acc(from), b = acc(to);
        if (a.cents < cents || b.cents + cents > MAX) return false;
        a.cents -= cents;
        b.cents += cents;
        setDirty();
        return true;
    }

    private static String hash(UUID id, String pin) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest((id + ":city_coins:" + pin).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Account> e : accounts.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.put("id", NbtUtils.createUUID(e.getKey()));
            t.putLong("cents", e.getValue().cents);
            t.putString("pin", e.getValue().pin);
            t.putString("name", e.getValue().name);
            ListTag log = new ListTag();
            for (Entry en : e.getValue().log) {
                CompoundTag l = new CompoundTag();
                l.putInt("k", en.kind());
                l.putLong("c", en.cents());
                l.putString("o", en.other());
                l.putLong("t", en.time());
                log.add(l);
            }
            t.put("log", log);
            t.putLong("logged", e.getValue().logged);
            list.add(t);
        }
        tag.put("accounts", list);
        return tag;
    }

    private static Bank load(CompoundTag tag, HolderLookup.Provider lookup) {
        Bank b = new Bank();
        ListTag list = tag.getList("accounts", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            Account a = new Account();
            a.cents = t.getLong("cents");
            a.pin = t.getString("pin");
            a.name = t.getString("name");
            ListTag log = t.getList("log", Tag.TAG_COMPOUND);
            for (int j = 0; j < log.size() && j < LOG_MAX; j++) {
                CompoundTag l = log.getCompound(j);
                a.log.addLast(new Entry(l.getInt("k"), l.getLong("c"), l.getString("o"), l.getLong("t")));
            }
            a.logged = Math.max(a.log.size(), t.getLong("logged"));
            b.accounts.put(NbtUtils.loadUUID(t.get("id")), a);
        }
        return b;
    }
}
