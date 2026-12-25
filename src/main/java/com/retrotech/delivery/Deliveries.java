package com.retrotech.delivery;

import com.retrotech.entity.CourierCat;
import com.retrotech.net.ModNetwork;
import com.retrotech.money.Dollars;
import com.retrotech.shop.Catalog;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Все заказы сервера (хранятся вместе с миром). Ход заказа: собираем → ждём игрока в сети → котик в пути → у двери →
 * вручил посылку, либо, если дойти не вышло, оставил её у компьютера. Всё решает сервер; клиент только показывает.
 */
public final class Deliveries extends SavedData {
    public static final int MAX_ACTIVE = 3, HISTORY = 5, MAX_GIFTS = 3;
    private static final String NAME = "retrotech_deliveries";

    private final Map<Integer, Order> orders = new LinkedHashMap<>();
    private int nextId = 1;

    public static Deliveries get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Deliveries::new, Deliveries::load, null), NAME);
    }

    private static Deliveries load(CompoundTag tag, HolderLookup.Provider registries) {
        Deliveries d = new Deliveries();
        d.nextId = Math.max(1, tag.getInt("NextId"));
        ListTag list = tag.getList("Orders", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            Order o = Order.load(list.getCompound(i), registries);
            d.orders.put(o.id, o);
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("NextId", nextId);
        ListTag list = new ListTag();
        for (Order o : orders.values()) list.add(o.save(registries));
        tag.put("Orders", list);
        return tag;
    }

    public Order get(int id) {
        return orders.get(id);
    }

    public int activeCount(UUID player) {
        int n = 0;
        for (Order o : orders.values()) if (o.owner.equals(player) && o.active() && !o.isGift()) n++;
        return n;
    }

    /** Сколько посылок игрок отправил и они ещё в пути. */
    public int giftsSent(UUID player) {
        int n = 0;
        for (Order o : orders.values()) if (player.equals(o.sender) && o.active()) n++;
        return n;
    }

    // ------------------------------------------------------------------ посылки игрокам («Чирик»)
    /** Посылка другу: предметы уже списаны у отправителя. Котик соберёт её за ~10 с и отвезёт, когда получатель в игре. */
    public void gift(ServerPlayer from, UUID to, String toName, List<ItemStack> items, int conv, com.retrotech.chat.Chats chats, MinecraftServer server) {
        Order o = new Order();
        o.id = nextId++;
        o.owner = to;
        o.ownerName = toName;
        o.sender = from.getUUID();
        o.senderName = from.getGameProfile().getName();
        o.gift.addAll(items);
        o.shop = Order.FOOD;
        o.dim = from.level().dimension();
        o.computer = from.blockPosition();
        long now = server.overworld().getGameTime();
        o.createdAt = now;
        o.readyAt = now + 20L * 10;
        o.fur = from.getRandom().nextInt(Order.FURS);
        o.name = from.getRandom().nextInt(Order.NAMES);
        o.chatConv = conv;
        orders.put(o.id, o);
        setDirty();
        o.chatMsg = com.retrotech.chat.ChatHooks.parcelPosted(chats, from, conv, o.id, items);
        from.level().playSound(null, from.blockPosition(), SoundEvents.BUNDLE_INSERT, SoundSource.PLAYERS, 0.8F, 1.0F);
    }

    /** Отправитель передумал, пока котик не выехал: предметы возвращаются. */
    public void cancelGift(ServerPlayer p, int id) {
        Order o = orders.get(id);
        if (o == null || !p.getUUID().equals(o.sender) || o.status > Order.WAITING) return;
        for (ItemStack st : o.gift) Parcels.give(p, st.copy());
        orders.remove(id);
        setDirty();
        com.retrotech.chat.ChatHooks.parcelStatus(p.server, o, com.retrotech.chat.ChatData.PARCEL_CANCELLED);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.PLAYERS, 0.8F, 1.0F);
    }

    // ------------------------------------------------------------------ actions from the player
    /** Новый заказ (оплата уже списана). */
    public Order place(ServerPlayer p, List<int[]> lines, int[] paid, BlockPos computer) {
        Order o = new Order();
        o.id = nextId++;
        o.owner = p.getUUID();
        o.ownerName = p.getGameProfile().getName();
        o.lines.addAll(lines);
        o.shop = Catalog.shopOf(lines.get(0)[0]);
        o.paid = paid;
        o.dim = p.level().dimension();
        o.computer = computer.immutable();
        long now = p.server.overworld().getGameTime();
        o.createdAt = now;
        int seconds = o.shop == Order.FOOD ? 25 + 4 * lines.size() : o.shop == Order.GAMES ? 15 + 3 * lines.size() : 40 + 5 * lines.size();
        o.readyAt = now + 20L * Math.min(90, seconds);
        o.fur = p.getRandom().nextInt(Order.FURS);
        o.name = p.getRandom().nextInt(Order.NAMES);
        orders.put(o.id, o);
        setDirty();
        sync(p);
        return o;
    }

    public void cancel(ServerPlayer p, int id) {
        Order o = orders.get(id);
        if (o == null || o.isGift() || !o.owner.equals(p.getUUID()) || o.status > Order.WAITING) return;
        long cents = 0;
        for (int c = 0; c < o.paid.length; c++) {
            if (c == Catalog.DOLLARS) cents += o.paid[c];
            else give(p, Catalog.CURRENCIES.get(c), o.paid[c]);
        }
        if (o.tip >= Catalog.DOLLARS) cents += p.getAbilities().instabuild ? 0 : Dollars.TIPS[Math.min(2, o.tip - Catalog.DOLLARS)];
        else if (o.tip >= 0 && !p.getAbilities().instabuild) give(p, Catalog.CURRENCIES.get(o.tip), 1);
        if (cents > 0 && Dollars.on()) {
            Dollars.refund(p, cents, net.minecraft.network.chat.Component.translatable("msg.retrotech.refund").getString());
            p.containerMenu.broadcastChanges();
            com.retrotech.apps.AppsNet.bankSync(p, -1, -1);
        }
        orders.remove(id);
        setDirty();
        p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.4F, 0.8F);
        sync(p);
    }

    public void tip(ServerPlayer p, int id, int currency) {
        Order o = orders.get(id);
        if (o == null || o.isGift() || !o.owner.equals(p.getUUID()) || !o.active() || o.tip >= 0 || currency < 0 || currency > 2) return;
        Item cur = Catalog.CURRENCIES.get(currency);
        if (Dollars.on()) {                                            // $1, $3 или $5; в заказе хранится DOLLARS + номер
            if (!p.getAbilities().instabuild && !Dollars.pay(p, Dollars.TIPS[currency], courierName(o).getString())) return;
            p.containerMenu.broadcastChanges();
            com.retrotech.apps.AppsNet.bankSync(p, -1, -1);
            currency += Catalog.DOLLARS;
        } else if (!p.getAbilities().instabuild) {
            if (p.getInventory().countItem(cur) < 1) return;
            p.getInventory().clearOrCountMatchingItems(s -> s.is(cur), 1, p.inventoryMenu.getCraftSlots());
            p.containerMenu.broadcastChanges();
        }
        o.tip = currency;
        setDirty();
        if (courier(p.server, o) instanceof CourierCat cat) cat.setTipped();
        p.level().playSound(null, p.blockPosition(), SoundEvents.CAT_PURREOW, SoundSource.PLAYERS, 0.6F, 1.3F);
        sync(p);
    }

    public void rate(ServerPlayer p, int id, int stars) {
        Order o = orders.get(id);
        if (o == null || o.isGift() || !o.owner.equals(p.getUUID()) || o.active() || o.rating != 0 || stars < 1 || stars > 5) return;
        o.rating = stars;
        setDirty();
        sync(p);
    }

    private static void give(ServerPlayer p, Item item, int count) {
        while (count > 0) {
            ItemStack s = new ItemStack(item, Math.min(count, item.getDefaultMaxStackSize()));
            count -= s.getCount();
            if (!p.getInventory().add(s) && !s.isEmpty()) p.drop(s, false);
        }
        p.containerMenu.broadcastChanges();
    }

    // ------------------------------------------------------------------ the clock
    public void tick(MinecraftServer server) {
        if (orders.isEmpty()) return;
        long now = server.overworld().getGameTime();
        List<ServerPlayer> touched = new ArrayList<>();
        for (Order o : List.copyOf(orders.values())) {
            ServerPlayer p = server.getPlayerList().getPlayer(o.owner);
            int before = o.status;
            switch (o.status) {
                case Order.PREPARING -> {
                    if (now >= o.readyAt) o.status = Order.WAITING;
                }
                case Order.WAITING -> {
                    if (p != null && p.isAlive()) dispatch(server, o, p);
                }
                case Order.EN_ROUTE, Order.ARRIVED -> {
                    if (courier(server, o) == null) {
                        if (p != null) leaveAtComputer(server, o);
                        else o.status = Order.WAITING;
                    } else if (p != null && now % 20 == 0) touched.add(p);   // прогресс на карте
                }
                default -> {}
            }
            if (o.status != before) {
                setDirty();
                if (o.isGift()) com.retrotech.chat.ChatHooks.parcelStatus(server, o, o.status);
                if (p != null && !touched.contains(p)) touched.add(p);
            }
        }
        prune();
        for (ServerPlayer p : touched) sync(p);
    }

    /** Старые завершённые заказы: у каждого игрока остаётся не больше HISTORY последних. */
    private void prune() {
        Map<UUID, Integer> seen = new LinkedHashMap<>();
        List<Order> list = new ArrayList<>(orders.values());
        list.sort((a, b) -> Long.compare(b.doneAt, a.doneAt));
        for (Order o : list) {
            if (o.active()) continue;
            int n = seen.merge(o.owner, 1, Integer::sum);
            if (n > HISTORY) {
                orders.remove(o.id);
                setDirty();
            }
        }
    }

    private static Entity courier(MinecraftServer server, Order o) {
        if (o.courier == null) return null;
        ServerLevel level = server.getLevel(o.dim);
        Entity e = level != null ? level.getEntity(o.courier) : null;
        return e != null && e.isAlive() ? e : null;
    }

    private void dispatch(MinecraftServer server, Order o, ServerPlayer p) {
        if (o.isGift()) o.dim = p.level().dimension();     // посылка от друга едет туда, где получатель сейчас
        if (p.level().dimension().equals(o.dim)) {
            CourierCat cat = CourierCat.spawnFor(p, o);
            if (cat != null) {
                o.courier = cat.getUUID();
                o.status = Order.EN_ROUTE;
                o.progress = 0;
                p.displayClientMessage(o.isGift() ? Component.translatable("msg.retrotech.courier.gift", courierName(o), o.senderName)
                        : Component.translatable("msg.retrotech.courier.out", courierName(o)), true);
                p.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.NEUTRAL, 0.7F, 1.6F);
                return;
            }
        }
        leaveAtComputer(server, o);
    }

    public static Component courierName(Order o) {
        return Component.translatable("courier.retrotech.name." + o.name);
    }

    // ------------------------------------------------------------------ reports from the courier
    public void onProgress(int id, float progress) {
        Order o = orders.get(id);
        if (o != null) o.progress = progress;
    }

    public void onArrived(MinecraftServer server, int id) {
        Order o = orders.get(id);
        if (o == null || o.status != Order.EN_ROUTE) return;
        o.status = Order.ARRIVED;
        o.progress = 1;
        setDirty();
        if (o.isGift()) com.retrotech.chat.ChatHooks.parcelStatus(server, o, o.status);
        ServerPlayer p = server.getPlayerList().getPlayer(o.owner);
        if (p != null) {
            p.displayClientMessage(Component.translatable("msg.retrotech.courier.here", courierName(o)), true);
            sync(p);
        }
    }

    /** Заказчик вышел из игры, пока котик ехал: заказ снова ждёт, при входе курьер выедет заново. */
    public void onOwnerGone(int id) {
        Order o = orders.get(id);
        if (o == null || !o.active()) return;
        o.status = Order.WAITING;
        o.courier = null;
        o.progress = 0;
        setDirty();
    }

    /** Котик вручил посылку (или положил её в инвентарь сам, если игрок долго не забирал). */
    public void onHanded(MinecraftServer server, int id) {
        Order o = orders.get(id);
        if (o == null || !o.active()) return;
        o.status = Order.DELIVERED;
        o.doneAt = server.overworld().getGameTime();
        o.courier = null;
        setDirty();
        if (o.isGift()) com.retrotech.chat.ChatHooks.parcelStatus(server, o, o.status);
        ServerPlayer p = server.getPlayerList().getPlayer(o.owner);
        if (p != null) sync(p);
    }

    /** Котик не дошёл (застрял, игрок ушёл в другое измерение, слишком долго) — посылка остаётся у компьютера. */
    public void onFailed(MinecraftServer server, int id) {
        Order o = orders.get(id);
        if (o == null || !o.active()) return;
        leaveAtComputer(server, o);
        ServerPlayer p = server.getPlayerList().getPlayer(o.owner);
        if (p != null) sync(p);
    }

    private void leaveAtComputer(MinecraftServer server, Order o) {
        ServerLevel level = server.getLevel(o.dim);
        ServerPlayer p = server.getPlayerList().getPlayer(o.owner);
        ItemStack parcel = Parcels.make(o);
        if (o.isGift()) {                              // посылке от друга нужен сам получатель: кладём ему в инвентарь
            if (p == null) {
                o.status = Order.WAITING;
                o.courier = null;
                return;
            }
            Parcels.give(p, parcel);
        } else if (level != null) Parcels.placeNear(level, o.computer, parcel);
        else if (p != null) Parcels.give(p, parcel);
        else return;                                   // некуда положить: подождём игрока
        o.status = Order.LEFT;
        o.doneAt = server.overworld().getGameTime();
        o.courier = null;
        setDirty();
        if (o.isGift()) com.retrotech.chat.ChatHooks.parcelStatus(server, o, o.status);
        if (p != null) {
            p.displayClientMessage(Component.translatable("msg.retrotech.courier.left", courierName(o)), true);
            p.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.NEUTRAL, 0.6F, 1.2F);
        }
    }

    // ------------------------------------------------------------------ sync to the owner
    public void sync(ServerPlayer p) {
        long now = p.server.overworld().getGameTime();
        List<ModNetwork.OrderView> views = new ArrayList<>();
        for (Order o : orders.values()) {
            if (!o.owner.equals(p.getUUID()) || o.isGift()) continue;
            List<Integer> flat = new ArrayList<>();
            for (int[] l : o.lines) {
                flat.add(l[0]);
                flat.add(l[1]);
            }
            int left = o.status == Order.PREPARING ? (int) Math.max(0, (o.readyAt - now + 19) / 20) : 0;
            int total = (int) Math.max(1, (o.readyAt - o.createdAt) / 20);
            views.add(new ModNetwork.OrderView(o.id, o.shop, o.status, left, total, o.progress, o.fur, o.name, o.tip, o.rating, flat));
        }
        PacketDistributor.sendToPlayer(p, new ModNetwork.OrdersSync(views));
    }

    /** Для отладки и тестов: все заказы. */
    public Iterator<Order> iterator() {
        return orders.values().iterator();
    }
}
