package com.citycoins.bank;

import com.citycoins.CityCoins;
import com.citycoins.block.AtmBlock;
import com.citycoins.item.MoneyItem;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** Вся логика банкомата на сервере: поиск карты, PIN, внесение и выдача наличных. */
public final class AtmServer {
    private static final int MAX_TRIES = 3;
    private static final long LOCK_TICKS = 20L * 60;
    private static final long MAX_WITHDRAW = 1_000_000;                       // $10 000 за операцию
    private static final long MAX_TRANSFER = 10_000_000;                      // $100 000 за перевод
    /** Номиналы для выдачи, по убыванию (в центах). */
    private static final long[] DENOMS = {10000, 5000, 2000, 1000, 500, 100, 25, 10, 5, 1};

    private static final Map<UUID, BlockPos> SESSIONS = new HashMap<>();
    private static final Map<UUID, Integer> FAILS = new HashMap<>();
    private static final Map<UUID, Long> LOCKED_UNTIL = new HashMap<>();

    public static void handle(ServerPlayer p, AtmNet.Action a) {
        ServerLevel level = p.serverLevel();
        BlockPos pos = a.pos();
        if (!level.isLoaded(pos) || !AtmBlock.isLowerAtm(level.getBlockState(pos))
                || p.position().distanceToSqr(Vec3.atCenterOf(pos.above())) > 64) {
            SESSIONS.remove(p.getUUID());
            return;
        }
        UUID id = p.getUUID();
        if (a.kind() == AtmNet.LOGOUT) {
            SESSIONS.remove(id);
            return;
        }
        Bank bank = Bank.get(p.server);
        ItemStack card = findCard(p);
        int result = AtmNet.R_NONE;
        long arg = 0;
        int status = status(p, card);
        boolean session = SESSIONS.containsKey(id) && pos.equals(SESSIONS.get(id)) && status == AtmNet.NEED_PIN;
        if (session) status = AtmNet.OK;

        switch (a.kind()) {
            case AtmNet.ACTIVATE -> {
                if (card.isEmpty() || card.get(CityCoins.CARD_DATA.get()) != null || !validPin(a.s1())) break;
                if (locked(p)) { result = AtmNet.R_LOCKED; break; }
                if (bank.hasPin(id) && !bank.checkPin(id, a.s1())) { result = failPin(p); arg = remaining(p); break; }
                if (!bank.hasPin(id)) bank.setPin(id, a.s1());
                card.set(CityCoins.CARD_DATA.get(), new CardData(id, p.getGameProfile().getName()));
                bank.setName(id, p.getGameProfile().getName());
                FAILS.remove(id);
                SESSIONS.put(id, pos);
                result = AtmNet.R_ACTIVATED;
                Fx.cardIn(level, pos);
            }
            case AtmNet.LOGIN -> {
                if (status != AtmNet.NEED_PIN || !validPin(a.s1())) break;
                if (bank.checkPin(id, a.s1())) {
                    FAILS.remove(id);
                    bank.setName(id, p.getGameProfile().getName());
                    SESSIONS.put(id, pos);
                    Fx.cardIn(level, pos);
                } else {
                    result = failPin(p);
                    arg = remaining(p);
                }
            }
            case AtmNet.DEPOSIT -> {
                if (status != AtmNet.OK) break;
                int idx = (int) a.n();
                if (idx >= CityCoins.MONEY.size()) break;
                long taken = takeCash(p, idx < 0 ? null : CityCoins.MONEY.get(idx).get(), idx >= 0 && a.m() == 0);
                if (taken <= 0) { result = AtmNet.R_NO_CASH; Fx.deny(level, pos); break; }
                if (!bank.deposit(id, taken)) {
                    giveCash(p, taken);
                    result = AtmNet.R_TOO_MUCH;
                    break;
                }
                result = AtmNet.R_DEPOSIT;
                arg = taken;
                bank.log(id, Bank.K_DEPOSIT, taken, "", level.getDayTime());
                play(level, pos, SoundEvents.ITEM_PICKUP, 0.8F);
                Fx.billsCount(level, pos, 4);
            }
            case AtmNet.WITHDRAW -> {
                if (status != AtmNet.OK) break;
                long cents = a.n();
                if (cents <= 0 || cents > MAX_WITHDRAW) { result = AtmNet.R_TOO_MUCH; break; }
                if (!bank.withdraw(id, cents)) { result = AtmNet.R_NO_FUNDS; Fx.deny(level, pos); break; }
                giveCash(p, cents);
                result = AtmNet.R_WITHDRAW;
                arg = cents;
                bank.log(id, Bank.K_WITHDRAW, cents, "", level.getDayTime());
                play(level, pos, SoundEvents.DISPENSER_DISPENSE, 1.0F);
                Fx.billsCount(level, pos, 5);
            }
            case AtmNet.CHANGE_PIN -> {
                if (status != AtmNet.OK || !validPin(a.s1()) || !validPin(a.s2())) break;
                if (!bank.checkPin(id, a.s1())) { result = failPin(p); arg = remaining(p); break; }
                bank.setPin(id, a.s2());
                result = AtmNet.R_PIN_CHANGED;
                play(level, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2F);
            }
            case AtmNet.RESET_PIN -> {
                // забыли PIN: карта привязана к UUID игрока, поэтому владелец подтверждён самой игрой — можно задать новый
                if (card.isEmpty() || !validPin(a.s1())) break;
                CardData d = card.get(CityCoins.CARD_DATA.get());
                if (d != null && !d.owner().equals(id)) break;
                if (d == null) card.set(CityCoins.CARD_DATA.get(), new CardData(id, p.getGameProfile().getName()));
                bank.setPin(id, a.s1());
                bank.setName(id, p.getGameProfile().getName());
                FAILS.remove(id);
                LOCKED_UNTIL.remove(id);
                SESSIONS.put(id, pos);
                result = AtmNet.R_PIN_RESET;
                play(level, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2F);
            }
            case AtmNet.TRANSFER -> {
                if (status != AtmNet.OK) break;
                long cents = a.n();
                ServerPlayer to = p.server.getPlayerList().getPlayerByName(a.s1());
                if (to == null || to == p) { result = AtmNet.R_NO_TARGET; Fx.deny(level, pos); break; }
                if (cents <= 0 || cents > MAX_TRANSFER) { result = AtmNet.R_TOO_MUCH; break; }
                if (!bank.transfer(id, to.getUUID(), cents)) { result = AtmNet.R_NO_FUNDS; Fx.deny(level, pos); break; }
                String me = p.getGameProfile().getName(), them = to.getGameProfile().getName();
                long t = level.getDayTime();
                bank.log(id, Bank.K_SENT, cents, them, t);
                bank.log(to.getUUID(), Bank.K_RECEIVED, cents, me, t);
                to.sendSystemMessage(Component.translatable("chat.city_coins.received", MoneyItem.usd(cents), me).withStyle(ChatFormatting.GREEN));
                to.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 1.4F);
                if (SESSIONS.containsKey(to.getUUID())) send(to, findCard(to), bank, AtmNet.R_NONE, 0);
                result = AtmNet.R_SENT;
                arg = cents;
                play(level, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.5F);
            }
            default -> { }
        }
        send(p, card, bank, result, arg);
    }

    /** Состояние для клиента (также без действия — при открытии и обновлении). */
    public static void send(ServerPlayer p, ItemStack card, Bank bank, int result, long arg) {
        UUID id = p.getUUID();
        int status = status(p, card);
        if (status == AtmNet.NEED_PIN && SESSIONS.containsKey(id)) status = AtmNet.OK;
        CardData d = card.isEmpty() ? null : card.get(CityCoins.CARD_DATA.get());
        int tier = card.getItem() == CityCoins.CARD_GOLD.get() ? 1 : card.getItem() == CityCoins.CARD_BLACK.get() ? 2 : card.getItem() == CityCoins.CARD_SAKURA.get() ? 3 : 0;
        long left = status == AtmNet.LOCKED ? Math.max(1, (LOCKED_UNTIL.getOrDefault(id, 0L) - p.serverLevel().getGameTime() + 19) / 20) : 0;
        PacketDistributor.sendToPlayer(p, new AtmNet.State(status, status == AtmNet.OK ? bank.balance(id) : 0, wallet(p),
                d == null ? "" : d.name(), tier, d == null ? 0 : d.last4(), bank.hasPin(id), result, result == AtmNet.R_NONE && left > 0 ? left : arg, (int) left));
        if (status == AtmNet.OK) PacketDistributor.sendToPlayer(p, new AtmNet.History(bank.history(id)));
    }

    public static void open(ServerPlayer p, BlockPos lower) {
        SESSIONS.remove(p.getUUID());
        PacketDistributor.sendToPlayer(p, new AtmNet.Open(lower));
        send(p, findCard(p), Bank.get(p.server), AtmNet.R_NONE, 0);
    }

    public static void forget(UUID id) {
        SESSIONS.remove(id);
        FAILS.remove(id);
        LOCKED_UNTIL.remove(id);
    }

    private static int status(ServerPlayer p, ItemStack card) {
        if (card.isEmpty()) return AtmNet.NO_CARD;
        CardData d = card.get(CityCoins.CARD_DATA.get());
        if (d == null) return locked(p) ? AtmNet.LOCKED : AtmNet.UNBOUND;
        if (!d.owner().equals(p.getUUID())) return AtmNet.FOREIGN;
        return locked(p) ? AtmNet.LOCKED : AtmNet.NEED_PIN;
    }

    private static boolean locked(ServerPlayer p) {
        Long until = LOCKED_UNTIL.get(p.getUUID());
        if (until == null) return false;
        if (p.serverLevel().getGameTime() >= until) {
            LOCKED_UNTIL.remove(p.getUUID());
            FAILS.remove(p.getUUID());
            return false;
        }
        return true;
    }

    private static int failPin(ServerPlayer p) {
        UUID id = p.getUUID();
        int f = FAILS.merge(id, 1, Integer::sum);
        play(p.serverLevel(), p.blockPosition(), SoundEvents.VILLAGER_NO, 1.0F);
        if (f >= MAX_TRIES) {
            LOCKED_UNTIL.put(id, p.serverLevel().getGameTime() + LOCK_TICKS);
            SESSIONS.remove(id);
            return AtmNet.R_LOCKED;
        }
        return AtmNet.R_BAD_PIN;
    }

    private static int remaining(ServerPlayer p) {
        return Math.max(0, MAX_TRIES - FAILS.getOrDefault(p.getUUID(), 0));
    }

    private static boolean validPin(String s) {
        if (s == null || s.length() != 4) return false;
        for (int i = 0; i < 4; i++) if (s.charAt(i) < '0' || s.charAt(i) > '9') return false;
        return true;
    }

    /** Первая карта: сначала основная рука, потом вторая, потом инвентарь. */
    public static ItemStack findCard(ServerPlayer p) {
        if (isCard(p.getMainHandItem())) return p.getMainHandItem();
        if (isCard(p.getOffhandItem())) return p.getOffhandItem();
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (isCard(inv.getItem(i))) return inv.getItem(i);
        return ItemStack.EMPTY;
    }

    private static boolean isCard(ItemStack s) {
        return !s.isEmpty() && s.getItem() instanceof MoneyItem m && m.isCard();
    }

    public static long wallet(ServerPlayer p) {
        long sum = 0;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && s.getItem() instanceof MoneyItem m && !m.isCard()) sum += m.cents() * s.getCount();
        }
        return sum;
    }

    /**
     * Оплата наличными. Берём купюры и монеты от крупных к мелким, не превышая остатка; если точно набрать не вышло,
     * добавляем одну самую мелкую из оставшихся (она гарантированно больше остатка) и отдаём сдачу.
     * Итог всегда ровно cents: взятое - сдача = цена. false — денег не хватает (инвентарь не тронут).
     */
    public static boolean payCash(ServerPlayer p, long cents) {
        if (cents <= 0) return true;
        if (wallet(p) < cents) return false;
        Inventory inv = p.getInventory();
        int size = inv.getContainerSize();
        java.util.List<Integer> slots = new java.util.ArrayList<>();
        for (int i = 0; i < size; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && s.getItem() instanceof MoneyItem m && !m.isCard()) slots.add(i);
        }
        slots.sort((x, y) -> Long.compare(((MoneyItem) inv.getItem(y).getItem()).cents(), ((MoneyItem) inv.getItem(x).getItem()).cents()));
        int[] take = new int[size];
        long remaining = cents;
        for (int i : slots) {
            long v = ((MoneyItem) inv.getItem(i).getItem()).cents();
            int n = (int) Math.min(inv.getItem(i).getCount(), remaining / v);
            take[i] = n;
            remaining -= n * v;
        }
        long change = 0;
        if (remaining > 0) {
            int best = -1;
            long bestV = Long.MAX_VALUE;
            for (int i : slots) {
                long v = ((MoneyItem) inv.getItem(i).getItem()).cents();
                if (take[i] < inv.getItem(i).getCount() && v >= remaining && v < bestV) { best = i; bestV = v; }
            }
            if (best < 0) return false;                                      // невозможно при wallet >= cents, но на всякий случай
            take[best]++;
            change = bestV - remaining;
        }
        for (int i : slots) if (take[i] > 0) inv.getItem(i).shrink(take[i]);
        inv.setChanged();
        if (change > 0) giveCash(p, change);
        return true;
    }

    /** Забирает наличные из инвентаря. item == null — все; one — только один предмет. Возвращает сумму в центах. */
    private static long takeCash(ServerPlayer p, Item item, boolean one) {
        long sum = 0;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty() || !(s.getItem() instanceof MoneyItem m) || m.isCard()) continue;
            if (item != null && s.getItem() != item) continue;
            int n = one ? 1 : s.getCount();
            sum += m.cents() * n;
            s.shrink(n);
            if (one) break;
        }
        inv.setChanged();
        return sum;
    }

    /** Выдаёт сумму наличными, крупными купюрами вперёд; что не влезло — падает под ноги. */
    public static void giveCash(ServerPlayer p, long cents) {
        List<Item> items = CityCoins.MONEY.stream().map(h -> (Item) h.get()).toList();
        for (long d : DENOMS) {
            long n = cents / d;
            if (n <= 0) continue;
            cents -= n * d;
            Item item = null;
            for (Item it : items) if (((MoneyItem) it).cents() == d) { item = it; break; }
            if (item == null) continue;
            while (n > 0) {
                int take = (int) Math.min(n, 64);
                ItemStack st = new ItemStack(item, take);
                p.getInventory().add(st);
                if (!st.isEmpty()) p.drop(st, false);
                n -= take;
            }
        }
    }

    private static void play(ServerLevel level, BlockPos pos, SoundEvent ev, float pitch) {
        level.playSound(null, pos, ev, SoundSource.BLOCKS, 0.6F, pitch);
    }

    private AtmServer() {}
}
