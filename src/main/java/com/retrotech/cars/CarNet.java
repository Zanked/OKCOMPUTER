package com.retrotech.cars;

import com.mojang.logging.LogUtils;
import com.retrotech.RetroTech;
import com.retrotech.apps.AppsNet;
import com.retrotech.apps.BankStore;
import com.retrotech.client.ClientAccess;
import com.retrotech.money.Dollars;
import java.lang.reflect.Method;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Автосалон на сервере. Машины знает мод «Гараж» (связь мягкая, по именам методов), а деньги берём здесь: сначала проверяем
 * место, потом снимаем оплату, потом машина выезжает. Не выехала — деньги сразу возвращаются.
 */
public final class CarNet {
    /** Заказ: какая машина, цвет и куда приехать. */
    public record Order(String car, int paint, double x, double y, double z, float yaw) implements CustomPacketPayload {
        public static final Type<Order> TYPE = named("car_order");
        public static final StreamCodec<FriendlyByteBuf, Order> CODEC = StreamCodec.of((b, v) -> {
            b.writeUtf(v.car, 32);
            b.writeVarInt(v.paint);
            b.writeDouble(v.x);
            b.writeDouble(v.y);
            b.writeDouble(v.z);
            b.writeFloat(v.yaw);
        }, b -> new Order(b.readUtf(32), b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat()));
        @Override public Type<Order> type() { return TYPE; }
    }

    /** Перекрасить машину, которая стоит рядом. */
    public record Paint(UUID car, int paint) implements CustomPacketPayload {
        public static final Type<Paint> TYPE = named("car_paint");
        public static final StreamCodec<FriendlyByteBuf, Paint> CODEC = StreamCodec.of((b, v) -> {
            b.writeUUID(v.car);
            b.writeVarInt(v.paint);
        }, b -> new Paint(b.readUUID(), b.readVarInt()));
        @Override public Type<Paint> type() { return TYPE; }
    }

    /** Чем кончилось: coming, painted или причина отказа. */
    public record Result(String code) implements CustomPacketPayload {
        public static final Type<Result> TYPE = named("car_result");
        public static final StreamCodec<FriendlyByteBuf, Result> CODEC = StreamCodec.of((b, v) -> b.writeUtf(v.code, 32), b -> new Result(b.readUtf(32)));
        @Override public Type<Result> type() { return TYPE; }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> named(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, name));
    }

    public static void register(PayloadRegistrar r) {
        r.playToServer(Order.TYPE, Order.CODEC, (v, c) -> c.enqueueWork(() -> {
            if (c.player() instanceof ServerPlayer p) order(p, v);
        }));
        r.playToServer(Paint.TYPE, Paint.CODEC, (v, c) -> c.enqueueWork(() -> {
            if (c.player() instanceof ServerPlayer p) paint(p, v);
        }));
        r.playToClient(Result.TYPE, Result.CODEC, (v, c) -> c.enqueueWork(() -> ClientAccess.carResult(v.code())));
    }

    // ------------------------------------------------------------------ связь с «Гаражом»
    private static volatile Boolean on;
    private static Method price, check, deliver, paintable, paint, catalog;

    public static boolean on() {
        Boolean b = on;
        return b != null ? b : link();
    }

    private static synchronized boolean link() {
        if (on != null) return on;
        if (ModList.get() == null) return false;
        boolean ok = false;
        if (com.retrotech.Neighbours.here(com.retrotech.Neighbours.GARAGE)) try {
            Class<?> c = com.retrotech.Neighbours.type(com.retrotech.Neighbours.GARAGE, "Showroom");
            price = c.getMethod("price", String.class, int.class);
            check = c.getMethod("check", ServerPlayer.class, String.class, double.class, double.class, double.class, float.class);
            deliver = c.getMethod("deliver", ServerPlayer.class, String.class, int.class, double.class, double.class, double.class, float.class);
            paintable = c.getMethod("paintable", ServerPlayer.class, UUID.class, int.class);
            paint = c.getMethod("paint", ServerPlayer.class, UUID.class, int.class);
            catalog = c.getMethod("catalog");
            ok = true;
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().info("OK COMPUTER: this version of the garage mod has no showroom, 1.7.0 is needed");
        }
        on = ok;
        return ok;
    }

    private static Object call(Method m, Object... args) {
        try {
            return m.invoke(null, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("garage mod: " + m.getName(), e);
        }
    }

    // ------------------------------------------------------------------ покупка
    private static void answer(ServerPlayer p, String code) {
        PacketDistributor.sendToPlayer(p, new Result(code));
    }

    private static void order(ServerPlayer p, Order o) {
        if (!on() || !p.isAlive() || p.isSpectator()) return;
        if (!(call(price, o.car(), o.paint()) instanceof int[] cost)) return;
        String why = (String) call(check, p, o.car(), o.x(), o.y(), o.z(), o.yaw());
        if (!why.isEmpty()) {
            answer(p, why);
            return;
        }
        String what = Component.translatable("car." + com.retrotech.Neighbours.id(com.retrotech.Neighbours.GARAGE) + "." + o.car()).getString();
        int[] paid = pay(p, cost, what);
        if (paid == null) {
            answer(p, "poor");
            return;
        }
        boolean sent = false;
        try {
            sent = (boolean) call(deliver, p, o.car(), o.paint(), o.x(), o.y(), o.z(), o.yaw());
        } catch (RuntimeException e) {
            LogUtils.getLogger().error("OK COMPUTER: the car was not delivered", e);
        }
        if (!sent) back(p, paid, what);
        else p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 1.2F);
        answer(p, sent ? "coming" : "room");
    }

    private static void paint(ServerPlayer p, Paint v) {
        if (!on() || !p.isAlive() || p.isSpectator()) return;
        String why = (String) call(paintable, p, v.car(), v.paint());
        if (!why.isEmpty()) {
            answer(p, why);
            return;
        }
        CompoundTag c = (CompoundTag) call(catalog);
        String what = Component.translatable("os.retrotech.cars.paintjob").getString();
        int[] paid = pay(p, new int[] {c.getInt("cents"), c.getInt("emeralds")}, what);
        if (paid == null) {
            answer(p, "poor");
            return;
        }
        boolean done = (boolean) call(paint, p, v.car(), v.paint());
        if (!done) back(p, paid, what);
        answer(p, done ? "painted" : "far");
    }

    /**
     * Снять оплату: доллары — с карты, а без мода на деньги — изумруды из инвентаря и, если не хватило, с карты банка.
     * Возвращает, сколько взяли {центы, изумруды из инвентаря, изумруды с карты}, или null — не хватает.
     */
    private static int[] pay(ServerPlayer p, int[] cost, String what) {
        if (p.getAbilities().instabuild) return new int[3];
        if (Dollars.on()) {
            if (!Dollars.pay(p, cost[0], what)) return null;
            AppsNet.bankSync(p, -1, -1);
            return new int[] {cost[0], 0, 0};
        }
        BankStore bank = BankStore.get(p.server);
        int have = Math.min(cost[1], p.getInventory().countItem(Items.EMERALD)), card = cost[1] - have;
        if (card > 0) {
            if (bank.balance(p.server, p.getUUID()) < card || !bank.pay(p, card, what)) return null;
            AppsNet.bankSync(p, -1, -1);
        }
        if (have > 0) p.getInventory().clearOrCountMatchingItems(s -> s.is(Items.EMERALD), have, p.inventoryMenu.getCraftSlots());
        p.containerMenu.broadcastChanges();
        return new int[] {0, have, card};
    }

    private static void back(ServerPlayer p, int[] paid, String what) {
        if (paid[0] > 0) {
            Dollars.refund(p, paid[0], what);
            AppsNet.bankSync(p, -1, -1);
        }
        for (int n = paid[1] + paid[2]; n > 0; n -= 64) p.getInventory().placeItemBackInInventory(new net.minecraft.world.item.ItemStack(Items.EMERALD, Math.min(64, n)));
    }

    private CarNet() {}
}
