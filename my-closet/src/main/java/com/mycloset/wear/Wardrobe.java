package com.mycloset.wear;

import com.mycloset.MyCloset;
import com.mycloset.block.CounterBlock;
import com.mycloset.block.CounterBlockEntity;
import com.mycloset.block.MirrorBlockEntity;
import com.mycloset.block.RackBlockEntity;
import com.mycloset.money.Money;
import com.mycloset.net.Net;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Всё, что решает сервер: надеть, снять, примерить, купить. */
public final class Wardrobe {
    public static Outfit of(ServerPlayer p) { return p.getData(MyCloset.OUTFIT); }

    // ---------------------------------------------------------------- рассылка
    private static Net.Wear packet(ServerPlayer p) {
        Outfit o = of(p);
        return new Net.Wear(p.getId(), new int[]{o.wornIndex(0), o.wornIndex(1), o.wornIndex(2), o.wornIndex(Cloth.BACK)}, o.trial.clone(), o.hood);
    }

    public static void send(ServerPlayer p) { PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, packet(p)); }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e) { if (e.getEntity() instanceof ServerPlayer p) send(p); }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) { if (e.getEntity() instanceof ServerPlayer p) send(p); }
    @SubscribeEvent public static void travel(PlayerEvent.PlayerChangedDimensionEvent e) { if (e.getEntity() instanceof ServerPlayer p) send(p); }

    @SubscribeEvent
    public static void track(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof ServerPlayer seen && e.getEntity() instanceof ServerPlayer p) PacketDistributor.sendToPlayer(p, packet(seen));
    }

    /** Ушёл из магазина не заплатив — примерка возвращается на вешалку. */
    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post e) {
        if (e.getEntity().tickCount % 10 != 0 || !(e.getEntity() instanceof ServerPlayer p)) return;
        Outfit o = of(p);
        if (!o.trying()) return;
        if (o.shop != null && o.shop.closerToCenterThan(p.position(), Shops.RADIUS + 8) && p.level().getBlockState(o.shop).getBlock() instanceof CounterBlock) return;
        o.clearTrial();
        send(p);
        say(p, "msg.my_closet.left");
        play(p, MyCloset.HANGER.get(), 0.8F);
    }

    static void say(ServerPlayer p, String key, Object... args) { p.displayClientMessage(Component.translatable(key, args), true); }
    static void play(ServerPlayer p, SoundEvent s, float pitch) { p.level().playSound(null, p.getX(), p.getY() + 1, p.getZ(), s, SoundSource.PLAYERS, 0.6F, pitch); }

    // ---------------------------------------------------------------- своё
    /** Надеть вещь из руки; возвращает то, что останется в руке. */
    static ItemStack put(ServerPlayer p, ItemStack s) {
        Outfit o = of(p);
        int k = ((ClothItem) s.getItem()).cloth.kind();
        ItemStack one = s.split(1), old = o.worn[k];
        o.worn[k] = one;
        o.trial[k] = Outfit.NONE;
        if (k == Cloth.HEAD) o.hood = true;
        send(p);
        play(p, MyCloset.RUSTLE.get(), 1);
        if (s.isEmpty()) return old;
        give(p, old);
        return s;
    }

    static void give(ServerPlayer p, ItemStack s) { if (!s.isEmpty() && !p.getInventory().add(s)) p.drop(s, false); }

    private static void strip(ServerPlayer p, int kind) {
        Outfit o = of(p);
        boolean any = false;
        for (int k = 0; k < Cloth.PLACES; k++) if ((kind < 0 || kind == k) && !o.worn[k].isEmpty()) {
            ItemStack s = o.worn[k];
            o.worn[k] = ItemStack.EMPTY;
            give(p, s);
            any = true;
        }
        if (!any) return;
        send(p);
        play(p, MyCloset.RUSTLE.get(), 0.85F);
    }

    // ---------------------------------------------------------------- нажатия
    public static void act(ServerPlayer p, Net.Act a) {
        if (p.isSpectator()) return;
        Outfit o = of(p);
        if (a.what() == Net.HOOD) {
            if (o.wornIndex(Cloth.HEAD) < 0) return;
            o.hood = !o.hood;
            send(p);
            play(p, MyCloset.RUSTLE.get(), o.hood ? 1.1F : 0.9F);
            return;
        }
        if (a.what() == Net.STRIP) {
            strip(p, -1);
            return;
        }
        if (a.what() == Net.WEAR) {                                          // вещь из сумки, прямо с её места
            var inv = p.getInventory();
            if (a.arg() < 0 || a.arg() >= inv.getContainerSize() || !(inv.getItem(a.arg()).getItem() instanceof ClothItem)) return;
            inv.setItem(a.arg(), put(p, inv.getItem(a.arg())));
            return;
        }
        if (a.what() == Net.OPEN) {
            Satchels.send(p);
            return;
        }
        if (a.what() == Net.MOVE) {
            Satchels.move(p, a.arg(), a.pos().getX() == 1);
            return;
        }
        if (a.what() == Net.TAKE) {
            int k = a.arg();
            if (k < 0 || k >= Cloth.PLACES) return;
            if (o.trial[k] < 0) {
                strip(p, k);
                return;
            }
            o.trial[k] = Outfit.NONE;
            send(p);
            play(p, MyCloset.RUSTLE.get(), 0.85F);
            return;
        }
        BlockPos pos = a.pos();
        if (!p.level().isLoaded(pos) || !pos.closerToCenterThan(p.position(), 9)) return;
        BlockPos shop = Shops.near(p.level(), pos);
        if (a.what() == Net.SCROLL) {
            if (shop == null || !(p.level().getBlockEntity(pos) instanceof com.mycloset.block.RackBlockEntity r)) return;
            r.scroll(a.arg() > 0 ? 1 : -1);
            play(p, MyCloset.HANGER.get(), 1.25F);
            return;
        }
        switch (a.what()) {
            case Net.RACK -> { if (p.level().getBlockEntity(pos) instanceof RackBlockEntity r && a.arg() >= 0 && a.arg() < RackBlockEntity.SLOTS) rack(p, o, r, a.arg(), shop); }
            case Net.MIRROR_SET -> {
                if (!(p.level().getBlockEntity(pos) instanceof MirrorBlockEntity) || shop == null || a.arg() < 0 || a.arg() > Cloth.SETS.length) return;
                o.clearSuit();
                if (a.arg() > 0) for (int k = 0; k < Cloth.KINDS; k++) attempt(o, new Cloth(a.arg() - 1, k), shop);
                send(p);
                play(p, MyCloset.RUSTLE.get(), 1.05F);
            }
            case Net.MIRROR_PART -> {
                if (!(p.level().getBlockEntity(pos) instanceof MirrorBlockEntity) || a.arg() < 0 || a.arg() >= Cloth.KINDS) return;
                int k = a.arg();
                if (shop == null) {
                    strip(p, k);
                    return;
                }
                o.trial[k] = o.trial[k] != Outfit.NONE ? Outfit.NONE : o.wornIndex(k) >= 0 ? Outfit.BARE : Outfit.NONE;
                o.shop = shop;
                send(p);
                play(p, MyCloset.RUSTLE.get(), 0.95F);
            }
            case Net.DAY -> {
                if (!(p.level().getBlockEntity(pos) instanceof CounterBlockEntity)) return;
                o.clearSuit();
                for (int k = 0; k < Cloth.KINDS; k++) attempt(o, new Cloth(Cloth.today(p.level().getDayTime()), k), pos);
                send(p);
                play(p, MyCloset.RUSTLE.get(), 1.05F);
            }
            case Net.PAY -> { if (p.level().getBlockEntity(pos) instanceof CounterBlockEntity) pay(p, o, pos); }
            default -> {}
        }
    }

    /** Надеть на примерку; своё такое же заново не продаём. */
    private static void attempt(Outfit o, Cloth c, BlockPos shop) {
        o.trial[c.kind()] = o.wornIndex(c.kind()) == c.index() ? Outfit.NONE : c.index();
        o.shop = shop;
        if (c.kind() == Cloth.HEAD) o.hood = true;
    }

    private static void rack(ServerPlayer p, Outfit o, RackBlockEntity r, int slot, BlockPos shop) {
        ItemStack hand = p.getMainHandItem();
        if (shop != null && !p.isSecondaryUseActive()) {                      // магазин: взял — примеряешь, нажал ещё раз — вернул
            Cloth c = Cloth.of(r.view(slot));
            if (c == null) return;
            if (Money.tap(hand)) {                                           // приложил карту прямо к бирке
                if (buy(p, c.price(), c.partName().getString())) {
                    give(p, o.worn[c.kind()]);
                    o.worn[c.kind()] = c.stack();
                    o.trial[c.kind()] = Outfit.NONE;
                    if (c.kind() == Cloth.HEAD) o.hood = true;
                    send(p);
                    play(p, MyCloset.TEAR.get(), 1);
                }
                return;
            }
            if (o.trial[c.kind()] == c.index()) o.trial[c.kind()] = Outfit.NONE;
            else attempt(o, c, shop);
            send(p);
            play(p, MyCloset.HANGER.get(), 1);
            return;
        }
        ItemStack in = r.own(slot);
        boolean shelf = slot >= RackBlockEntity.HANGERS;
        if (hand.getItem() instanceof ClothItem c && in.isEmpty() && c.cloth.kind() == Cloth.HEAD == shelf) {
            r.put(slot, hand.split(1));                                      // повесить из руки
        } else if (!in.isEmpty()) {                                          // дома: надел с вешалки, а своё повесил на её место
            int k = Cloth.of(Cloth.index(in)).kind();
            if (shop != null) {                                              // в магазине с шифтом — просто забрать образец
                r.put(slot, ItemStack.EMPTY);
                give(p, in);
            } else {
                r.put(slot, o.worn[k]);
                o.worn[k] = in;
                if (k == Cloth.HEAD) o.hood = true;
                send(p);
            }
        } else if (shop == null) {
            int k = shelf ? Cloth.HEAD : o.worn[Cloth.TOP].isEmpty() ? Cloth.BOTTOM : Cloth.TOP;
            if (o.worn[k].isEmpty()) return;
            r.put(slot, o.worn[k]);
            o.worn[k] = ItemStack.EMPTY;
            send(p);
        } else return;
        play(p, MyCloset.HANGER.get(), 1);
    }

    private static boolean buy(ServerPlayer p, long n, String what) {
        boolean ok = p.getAbilities().instabuild || (Money.cash() ? Money.card(p) >= n && Money.pay(p, Money.CARD, n, what) || Money.wallet(p) >= n && Money.pay(p, Money.CASH, n, what) : Money.pay(p, Money.EMERALD, n, what));
        if (ok) {
            say(p, "msg.my_closet.bought", Money.text(n));
            play(p, MyCloset.DING.get(), 1);
        } else {
            say(p, Money.cash() && Money.card(p) < 0 ? "msg.my_closet.no_card" : "msg.my_closet.poor", Money.text(n));
            play(p, MyCloset.NO.get(), 1);
        }
        return ok;
    }

    private static void pay(ServerPlayer p, Outfit o, BlockPos pos) {
        long n = Outfit.total(o.trial, Cloth.today(p.level().getDayTime()));
        if (n <= 0) return;
        if (!buy(p, n, Component.translatable("itemGroup.my_closet").getString())) return;
        for (int k = 0; k < Cloth.PLACES; k++) {
            Cloth c = Cloth.of(o.trial[k]);
            if (c == null) continue;
            give(p, o.worn[k]);
            o.worn[k] = c.stack();
        }
        o.clearTrial();
        send(p);
        play(p, MyCloset.TEAR.get(), 1);
        p.level().blockEvent(pos, p.level().getBlockState(pos).getBlock(), 1, 0);
        p.swing(InteractionHand.MAIN_HAND, true);
    }

    private Wardrobe() {}
}
