package com.cash.bank;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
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

    private static final class Account {
        long cents;
        String pin = "";
    }

    private final Map<UUID, Account> accounts = new HashMap<>();

    public static Bank get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "cash_bank");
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

    private static String hash(UUID id, String pin) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest((id + ":cash:" + pin).getBytes(StandardCharsets.UTF_8));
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
            b.accounts.put(NbtUtils.loadUUID(t.get("id")), a);
        }
        return b;
    }
}
