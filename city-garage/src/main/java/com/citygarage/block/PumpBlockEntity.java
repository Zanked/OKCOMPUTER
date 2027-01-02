package com.citygarage.block;

import com.citygarage.CityGarage;
import com.citygarage.Money;
import com.citygarage.entity.CarEntity;
import com.citygarage.entity.CarSolid;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Бензоколонка. Купили бензин — он сразу в баке, а колонка помнит только, когда началась сценка: заправщик, шланг и цифры
 * считаются по времени. Сохранять нечего, а пока никто не заправляется, она ничего не считает.
 */
public final class PumpBlockEntity extends BlockEntity {
    /** Машина и покупатель; -1 — сейчас никого. */
    public int car = -1, buyer = -1;
    /** Когда началась сценка (время мира). */
    public long start;
    public float litres;
    /** Центы или изумруды. */
    public int sum;
    public boolean dollars = true;
    public Refuel.Plan plan;
    /** Такты сценки: подошёл, вставил, льёт, хватит, вынул, пошёл назад, пришёл, повесил, машет, исчезает, всё. */
    public int come, plug, pour, stop, out, back, home, hang, bye, go, end;
    // сервер
    private UUID who;
    private float before;
    private boolean freed;
    /** Кто спросил цену и до какого времени ждём второго нажатия. */
    private UUID asked;
    private long until;
    // клиент
    public Object sound, show;

    public PumpBlockEntity(BlockPos p, BlockState s) { super(CityGarage.PUMP_ENTITY.get(), p, s); }

    public boolean busy() { return car >= 0 && plan != null; }
    /** Такты от начала сценки. */
    public float time(float pt) { return level == null ? 0 : level.getGameTime() - start + pt; }
    public float yaw() { return getBlockState().getValue(PumpBlock.FACING).toYRot(); }
    /** Льётся ли сейчас бензин. */
    public boolean flowing() {
        float t = time(0);
        return busy() && t >= pour && t < stop;
    }

    /** Сколько уже налито к этому времени. */
    public float poured(float pt) { return !busy() ? litres : litres * Mth.clamp((time(pt) - pour) / (stop - pour), 0, 1); }

    private void clock() {
        int walk = Refuel.walk(plan.length());
        come = Refuel.LEAVE + walk;
        plug = come + 10;
        pour = plug + 8;
        stop = pour + Refuel.pouring(litres);
        out = stop + 10;
        back = out + 10;
        home = back + walk;
        hang = home + 8;
        bye = hang + 12;
        go = bye + 32;
        end = go + 24;
    }

    // ---------------------------------------------------------------- покупка
    /** Нажали на саму колонку: первый раз — цена, второй — купить. */
    void use(ServerPlayer p) {
        CarEntity c = p.getVehicle() instanceof CarEntity own ? own : null;
        if (c == null) {
            double d = Refuel.REACH;
            for (CarEntity o : CarSolid.list(p.level())) {
                if (o.level() != level || o.driver() != null || o.kind().tank() <= 0) continue;
                double g = Refuel.gap(worldPosition, o);
                if (g <= d) {
                    d = g;
                    c = o;
                }
            }
        }
        if (c == null) {
            tell(p, "msg.city_garage.pump.near");
            return;
        }
        String no = problem(p, c);
        long now = p.serverLevel().getGameTime();
        if (no.isEmpty() && !(p.getUUID().equals(asked) && now < until)) {
            asked = p.getUUID();
            until = now + 160;
            float n = c.kind().tank() - c.litres();
            p.displayClientMessage(Component.translatable("msg.city_garage.pump.price", number(n), money(Refuel.price(n, Money.dollars()), Money.dollars())), true);
            return;
        }
        buy(p, c);
    }

    private String problem(ServerPlayer p, CarEntity c) {
        if (busy()) return "msg.city_garage.pump.busy";
        if (c.kind().tank() <= 0) return "msg.city_garage.pump.bicycle";
        if (Refuel.gap(worldPosition, c) > Refuel.REACH + 0.3) return "msg.city_garage.pump.near";
        if (Math.abs(c.speed()) > 0.03F) return "msg.city_garage.pump.stop";
        if (!Refuel.wants(c)) return "msg.city_garage.pump.full";
        if (Money.free(p)) return "";
        return Money.dollars() && !Money.card(p) ? "msg.city_garage.pump.card" : "";
    }

    /** Списать деньги, залить бак и начать сценку. */
    public void buy(ServerPlayer p, CarEntity c) {
        if (!(level instanceof ServerLevel l)) return;
        asked = null;
        String no = problem(p, c);
        if (!no.isEmpty()) {
            tell(p, no);
            return;
        }
        Refuel.Plan way = Refuel.plan(l, worldPosition, yaw(), c);
        if (way == null) {
            tell(p, "msg.city_garage.pump.room");
            return;
        }
        boolean usd = Money.dollars();
        float n = c.kind().tank() - c.litres();
        int cost = Refuel.price(n, usd);
        if (!Money.free(p) && Money.have(p) < cost) {                        // на полный бак не хватает — на сколько есть
            cost = (int) Money.have(p);
            n = Math.min(n, usd ? cost / (float) Money.LITRE : cost * Money.PER_EMERALD);
            if (n < 1) {
                tell(p, "msg.city_garage.pump.poor");
                return;
            }
        }
        if (!Money.pay(p, cost)) {
            tell(p, "msg.city_garage.pump.poor");
            return;
        }
        dollars = usd;
        sum = cost;
        litres = n;
        before = c.litres();
        if (usd && !Money.free(p)) Money.note(l.getServer(), p.getUUID(), cost, Component.translatable("msg.city_garage.pump.petrol").getString(), l.getDayTime());
        plan = way;
        car = c.getId();
        buyer = p.getId();
        who = p.getUUID();
        start = l.getGameTime();
        freed = false;
        clock();
        c.litres(before + n);                                                // бензин уже в баке: ничто не пропадёт, даже если мир закроют
        c.showLitres(before);
        c.fuel(end + 40);
        send();
    }

    /** Покупатель не хочет смотреть: пистолет сразу на месте, заправщик прощается. */
    public void skip(ServerPlayer p) {
        if (!busy() || freed || !p.getUUID().equals(who) || time(0) >= hang) return;
        start = level.getGameTime() - hang;
        play(CityGarage.PUMP_TAKE.get(), 0.9F);
        free();
        send();
    }

    /** Машина снова может ехать. */
    private void free() {
        if (freed || !(level instanceof ServerLevel l)) return;
        freed = true;
        if (l.getEntity(car) instanceof CarEntity c) c.fuel(0);
        ServerPlayer p = who == null ? null : l.getServer().getPlayerList().getPlayer(who);
        if (p != null) p.displayClientMessage(Component.translatable("msg.city_garage.pump.done", number(litres), money(sum, dollars)), true);
    }

    @Override
    public void setRemoved() {
        if (busy()) {                                                        // колонку сломали или участок мира выгружается
            free();
            car = -1;
        }
        super.setRemoved();
    }

    // ---------------------------------------------------------------- такт
    static void server(Level lv, BlockPos p, BlockState s, PumpBlockEntity b) {
        if (!b.busy()) return;
        int t = (int) b.time(0);
        if (!(((ServerLevel) lv).getEntity(b.car) instanceof CarEntity c) || c.isRemoved() || t > b.end || t < 0) {
            b.free();
            b.car = b.buyer = -1;
            b.send();
            return;
        }
        if (t == Refuel.TAKE) b.play(CityGarage.PUMP_TAKE.get(), 1.1F);
        if (t == b.plug || t == b.stop) {
            Vec3 at = Refuel.cap(c, b.plan.side());
            lv.playSound(null, at.x, at.y, at.z, t == b.plug ? CityGarage.PUMP_PLUG.get() : CityGarage.PUMP_STOP.get(), SoundSource.BLOCKS, 0.9F, 1);
        }
        if (t == b.hang) b.play(CityGarage.PUMP_TAKE.get(), 0.9F);
        if (b.freed) return;
        if (t >= b.pour && t <= b.stop) c.showLitres(b.before + b.poured(0));
        if (t >= b.go + 12) b.free();
    }

    static void client(Level l, BlockPos p, BlockState s, PumpBlockEntity b) {
        if (b.busy() || b.show != null) com.citygarage.client.ClientHooks.pump(b);
    }

    private void play(SoundEvent s, float pitch) { if (level != null) level.playSound(null, worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, s, SoundSource.BLOCKS, 0.8F, pitch); }
    private static void tell(ServerPlayer p, String key) { p.displayClientMessage(Component.translatable(key), true); }
    public static String number(float n) { return n < 9.95F ? String.format(Locale.ROOT, "%.1f", n) : String.valueOf(Math.round(n)); }
    /** Сумма для глаз: доллары или изумруды. */
    public static Component money(int n, boolean dollars) { return dollars ? Component.literal(String.format(Locale.ROOT, "$%d.%02d", n / 100, n % 100)) : Component.translatable("msg.city_garage.pump.emeralds", n); }

    // ---------------------------------------------------------------- игрокам рядом
    private void send() {
        if (level != null && !level.isClientSide && !isRemoved()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider r) {
        CompoundTag t = new CompoundTag();
        t.putInt("Car", car);
        t.putFloat("Litres", litres);
        t.putInt("Sum", sum);
        t.putBoolean("Dollars", dollars);
        if (!busy()) return t;
        t.putInt("Buyer", buyer);
        t.putLong("Start", start);
        t.putInt("Side", plan.side());
        long[] w = new long[plan.path().size() * 3];
        for (int i = 0; i < w.length; i++) {
            Vec3 v = plan.path().get(i / 3);
            w[i] = Double.doubleToRawLongBits(i % 3 == 0 ? v.x : i % 3 == 1 ? v.y : v.z);
        }
        t.put("Way", new LongArrayTag(w));
        return t;
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        if (!t.contains("Car")) return;
        litres = t.getFloat("Litres");
        sum = t.getInt("Sum");
        dollars = t.getBoolean("Dollars");
        car = t.getInt("Car");
        if (!t.contains("Way", Tag.TAG_LONG_ARRAY)) {
            car = buyer = -1;
            return;
        }
        buyer = t.getInt("Buyer");
        start = t.getLong("Start");
        long[] w = t.getLongArray("Way");
        List<Vec3> l = new ArrayList<>();
        for (int i = 0; i + 2 < w.length; i += 3) l.add(new Vec3(Double.longBitsToDouble(w[i]), Double.longBitsToDouble(w[i + 1]), Double.longBitsToDouble(w[i + 2])));
        plan = new Refuel.Plan(t.getInt("Side"), l);
        clock();
    }
}
