package com.retrotech.delivery;

import com.retrotech.money.Dollars;
import com.retrotech.shop.Catalog;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** Один заказ: что куплено, сколько заплачено, где компьютер, на каком он этапе. Живёт в {@link Deliveries}. */
public final class Order {
    public static final int PREPARING = 0, WAITING = 1, EN_ROUTE = 2, ARRIVED = 3, DELIVERED = 4, LEFT = 5;
    /** Магазины. GAMES — служба доставки для аддонов (сам мод ничего в ней не продаёт). */
    public static final int FOOD = 0, TOOLS = 1, GAMES = 2, SHOPS = 3;
    public static final int FURS = 4, NAMES = 8;

    /** Надбавка за экспресс: в центах, а без мода на деньги — один изумруд. */
    private static final int EXPRESS_CENTS = 499, EXPRESS_EMERALDS = 1;

    public int id;
    public UUID owner;
    public String ownerName = "";
    public int shop;
    /** [entryId, qty] */
    public final List<int[]> lines = new ArrayList<>();
    public int[] paid = new int[Catalog.CURRENCIES.size()];
    public ResourceKey<Level> dim = Level.OVERWORLD;
    public BlockPos computer = BlockPos.ZERO;
    public int status = PREPARING;
    public long createdAt, readyAt, doneAt;
    public int fur, name;
    /** Чаевые: индекс валюты или -1. */
    public int tip = -1;
    public int rating;
    /** Экспресс: заказ собирают вне очереди, и котик едет быстрее. */
    public boolean express;
    public UUID courier;
    public float progress;
    /** Посылка от игрока («Чирик»): предметы, отправитель и сообщение в беседе. Пусто — обычный заказ из магазина. */
    public final List<net.minecraft.world.item.ItemStack> gift = new ArrayList<>();
    public UUID sender;
    public String senderName = "";
    public int chatConv = -1;
    public long chatMsg;

    /** Сколько стоит экспресс в валюте {@link #expressCurrency()}. */
    public static int expressPrice() {
        return Dollars.on() ? EXPRESS_CENTS : EXPRESS_EMERALDS;
    }

    public static int expressCurrency() {
        return Dollars.on() ? Catalog.DOLLARS : Catalog.EMERALD;
    }

    /** Сколько секунд собирают заказ из lines разных товаров. */
    public static int seconds(int shop, int lines, boolean express) {
        if (express) return Math.min(12, 7 + lines);
        return Math.min(90, shop == FOOD ? 25 + 4 * lines : shop == GAMES ? 15 + 3 * lines : 40 + 5 * lines);
    }

    public boolean isGift() {
        return sender != null;
    }

    public boolean active() {
        return status < DELIVERED;
    }

    public CompoundTag save(net.minecraft.core.HolderLookup.Provider registries) {
        CompoundTag t = new CompoundTag();
        if (sender != null) {
            t.putUUID("Sender", sender);
            t.putString("SenderName", senderName);
            t.putInt("ChatConv", chatConv);
            t.putLong("ChatMsg", chatMsg);
            net.minecraft.nbt.ListTag g = new net.minecraft.nbt.ListTag();
            for (net.minecraft.world.item.ItemStack st : gift) if (!st.isEmpty()) g.add(st.save(registries));
            t.put("Gift", g);
        }
        t.putInt("Id", id);
        t.putUUID("Owner", owner);
        t.putString("OwnerName", ownerName);
        t.putInt("Shop", shop);
        int[] flat = new int[lines.size() * 2];
        for (int i = 0; i < lines.size(); i++) {
            flat[2 * i] = lines.get(i)[0];
            flat[2 * i + 1] = lines.get(i)[1];
        }
        t.putIntArray("Lines", flat);
        t.putIntArray("Paid", paid);
        t.putString("Dim", dim.location().toString());
        t.putLong("Pos", computer.asLong());
        // курьер не сохраняется вместе с миром: после перезагрузки заказ снова ждёт отправки
        t.putInt("Status", status == EN_ROUTE || status == ARRIVED ? WAITING : status);
        t.putLong("Created", createdAt);
        t.putLong("Ready", readyAt);
        t.putLong("Done", doneAt);
        t.putInt("Fur", fur);
        t.putInt("Name", name);
        t.putInt("Tip", tip);
        t.putInt("Rating", rating);
        if (express) t.putBoolean("Express", true);
        return t;
    }

    public static Order load(CompoundTag t, net.minecraft.core.HolderLookup.Provider registries) {
        Order o = new Order();
        if (t.hasUUID("Sender")) {
            o.sender = t.getUUID("Sender");
            o.senderName = t.getString("SenderName");
            o.chatConv = t.getInt("ChatConv");
            o.chatMsg = t.getLong("ChatMsg");
            net.minecraft.nbt.ListTag g = t.getList("Gift", net.minecraft.nbt.Tag.TAG_COMPOUND);
            for (int i = 0; i < g.size(); i++) {
                net.minecraft.world.item.ItemStack st = net.minecraft.world.item.ItemStack.parseOptional(registries, g.getCompound(i));
                if (!st.isEmpty()) o.gift.add(st);
            }
        }
        o.id = t.getInt("Id");
        o.owner = t.getUUID("Owner");
        o.ownerName = t.getString("OwnerName");
        o.shop = Math.floorMod(t.getInt("Shop"), SHOPS);
        int[] flat = t.getIntArray("Lines");
        for (int i = 0; i + 1 < flat.length; i += 2) o.lines.add(new int[] {flat[i], flat[i + 1]});
        int[] p = t.getIntArray("Paid");
        System.arraycopy(p, 0, o.paid, 0, Math.min(p.length, o.paid.length));
        ResourceLocation d = ResourceLocation.tryParse(t.getString("Dim"));
        if (d != null) o.dim = ResourceKey.create(Registries.DIMENSION, d);
        o.computer = BlockPos.of(t.getLong("Pos"));
        o.status = t.getInt("Status");
        o.createdAt = t.getLong("Created");
        o.readyAt = t.getLong("Ready");
        o.doneAt = t.getLong("Done");
        o.fur = t.getInt("Fur");
        o.name = t.getInt("Name");
        o.tip = t.contains("Tip") ? t.getInt("Tip") : -1;
        o.rating = t.getInt("Rating");
        o.express = t.getBoolean("Express");
        return o;
    }
}
