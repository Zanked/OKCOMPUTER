package com.garage.block;

import com.garage.Garage;
import com.garage.Money;
import com.garage.entity.CarEntity;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Бензоколонка: у кого в руке пистолет, в какую машину он вставлен и сколько налито. Сохранять нечего: после перезахода
 * пистолет висит на месте. Пока колонкой не пользуются, она ничего не считает.
 */
public final class PumpBlockEntity extends BlockEntity {
    /** Длина шланга, блоки. */
    public static final double HOSE = 7.5;
    /** Литров за такт. */
    private static final float FLOW = 0.2F;
    /** Кто сейчас держит пистолет: чтобы машина узнала, что её заправляют. */
    private static final Map<UUID, PumpBlockEntity> HELD = new ConcurrentHashMap<>();

    /** Номер игрока с пистолетом и машины, в которую он вставлен; -1 — никого. */
    public int hand = -1, car = -1;
    public float litres;
    /** Центы или изумруды. */
    public int sum;
    public boolean dollars = true, flowing;
    // сервер
    private UUID who;
    private float paid;
    private int rest;
    // клиент
    /** Плавные цифры на экране и перелёт пистолета с места на место. */
    public float shown, shownO;
    public long movedAt = -1;
    public int from;
    public Object sound;

    public PumpBlockEntity(BlockPos p, BlockState s) { super(Garage.PUMP_ENTITY.get(), p, s); }

    /** Колонка, пистолет от которой у этого игрока в руке. */
    public static PumpBlockEntity held(Entity p) {
        PumpBlockEntity b = HELD.get(p.getUUID());
        return b == null || b.isRemoved() || b.level != p.level() ? null : b;
    }

    // ---------------------------------------------------------------- игрок
    void use(ServerPlayer p) {
        if (who == null) {
            PumpBlockEntity other = held(p);
            if (other != null) other.hang();
            who = p.getUUID();
            HELD.put(who, this);
            hand = p.getId();
            litres = paid = 0;
            sum = 0;
            dollars = Money.dollars();
            play(Garage.PUMP_TAKE.get(), 1.1F);
            tell(p, "msg.garage.pump.take");
            send();
        } else if (who.equals(p.getUUID())) hang();
        else tell(p, "msg.garage.pump.busy");
    }

    /** Нажали на машину с пистолетом в руке. */
    public void plug(ServerPlayer p, CarEntity c) {
        if (car == c.getId()) {
            hang();
            return;
        }
        if (car >= 0) return;
        if (c.kind().tank() <= 0) {
            tell(p, "msg.garage.pump.velo");
            return;
        }
        if (Math.abs(c.speed()) > 0.02F) {
            tell(p, "msg.garage.pump.stop");
            return;
        }
        if (c.socket().distanceToSqr(spot()) > HOSE * HOSE) {
            tell(p, "msg.garage.pump.far");
            return;
        }
        if (c.litres() > c.kind().tank() - 0.5F) {
            tell(p, "msg.garage.pump.full");
            return;
        }
        if (!Money.free(p)) {
            if (dollars && !Money.card(p)) {
                tell(p, "msg.garage.pump.card");
                return;
            }
            if (Money.have(p) < (dollars ? Money.LITRE : 1)) {
                tell(p, "msg.garage.pump.poor");
                return;
            }
        }
        car = c.getId();
        hand = -1;
        flowing = true;
        rest = 12;
        c.flag(CarEntity.FLAP, true);
        play(Garage.PUMP_PLUG.get(), 1);
        send();
    }

    private Vec3 spot() { return Vec3.atBottomCenterOf(worldPosition).add(0, 1.2, 0); }

    /** Повесить пистолет на место. */
    private void hang() {
        if (level instanceof ServerLevel l) {
            if (car >= 0 && l.getEntity(car) instanceof CarEntity c) c.flag(CarEntity.FLAP, false);
            if (sum > 0 && dollars && who != null) Money.note(l.getServer(), who, sum, Component.translatable("msg.garage.pump.petrol").getString(), l.getDayTime());
        }
        if (who != null) HELD.remove(who, this);
        who = null;
        hand = car = -1;
        flowing = false;
        play(Garage.PUMP_TAKE.get(), 0.9F);
        send();
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel l && who != null) {                  // колонку сломали или участок мира выгружается
            if (car >= 0 && l.getEntity(car) instanceof CarEntity c) c.flag(CarEntity.FLAP, false);
            if (sum > 0 && dollars) Money.note(l.getServer(), who, sum, Component.translatable("msg.garage.pump.petrol").getString(), l.getDayTime());
            HELD.remove(who, this);
            who = null;
        }
        super.setRemoved();
    }

    // ---------------------------------------------------------------- такт
    static void server(Level lv, BlockPos p, BlockState s, PumpBlockEntity b) {
        if (b.who == null) return;
        ServerLevel l = (ServerLevel) lv;
        ServerPlayer who = l.getServer().getPlayerList().getPlayer(b.who);
        if (b.car < 0) {
            if (who == null || who.level() != l || !who.isAlive() || who.isSpectator() || who.isPassenger() || who.distanceToSqr(b.spot()) > (HOSE + 1) * (HOSE + 1)) b.hang();
            else if (b.hand != who.getId()) {                                 // игрок возродился
                b.hand = who.getId();
                b.send();
            }
            return;
        }
        if (!(l.getEntity(b.car) instanceof CarEntity c) || c.isRemoved() || Math.abs(c.speed()) > 0.02F || c.socket().distanceToSqr(b.spot()) > (HOSE + 1) * (HOSE + 1)) {
            b.hang();                                                        // машина уехала — шланг возвращается сам
            return;
        }
        if (b.rest > 0) {
            if (--b.rest == 0 && !b.flowing) b.hang();
            return;
        }
        float add = Math.min(FLOW, c.kind().tank() - c.litres());
        if (add > 0 && who != null && b.litres + add > b.paid && !b.buy(who, c.kind().tank() - c.litres())) {
            b.done(who, "msg.garage.pump.poor");
            return;
        }
        if (add <= 0.001F || who == null) {
            b.done(who, "");
            return;
        }
        c.litres(c.litres() + add);
        b.litres += add;
        if (l.getGameTime() % 5 == 0) b.send();
    }

    /** Следующая порция: сначала деньги, потом бензин. */
    private boolean buy(ServerPlayer p, float room) {
        if (dollars) {
            float n = Math.min(2, room);
            int cost = Mth.ceil(n * Money.LITRE - 0.01F);
            if (!Money.pay(p, cost)) return false;
            if (!Money.free(p)) sum += cost;
            paid += n;
        } else {
            if (!Money.pay(p, 1)) return false;
            if (!Money.free(p)) sum++;
            paid += Money.PER_EMERALD;
        }
        return true;
    }

    private void done(ServerPlayer p, String why) {
        flowing = false;
        rest = 24;
        play(Garage.PUMP_STOP.get(), 1);
        if (p != null) p.displayClientMessage(!why.isEmpty() ? Component.translatable(why) : Component.translatable("msg.garage.pump.done", String.format(java.util.Locale.ROOT, "%.1f", litres), money()), true);
        send();
    }

    /** Сумма для глаз: доллары или изумруды. */
    public Component money() { return dollars ? Component.literal(String.format(java.util.Locale.ROOT, "$%d.%02d", sum / 100, sum % 100)) : Component.translatable("msg.garage.pump.emeralds", sum); }

    static void client(Level l, BlockPos p, BlockState s, PumpBlockEntity b) {
        b.shownO = b.shown;
        float d = b.litres - b.shown;
        b.shown = d < 0 || d > 6 ? b.litres : Math.min(b.litres, b.shown + Math.max(0, d) * 0.25F + (b.flowing && b.car >= 0 && d > 0 ? 0.01F : 0));
        if (b.flowing) com.garage.client.ClientHooks.pump(b);
    }

    private void play(SoundEvent s, float pitch) { if (level != null) level.playSound(null, worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, s, SoundSource.BLOCKS, 0.8F, pitch); }
    private static void tell(ServerPlayer p, String key) { p.displayClientMessage(Component.translatable(key), true); }

    // ---------------------------------------------------------------- игрокам рядом
    private void send() {
        if (level != null && !level.isClientSide && !isRemoved()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider r) {
        CompoundTag t = new CompoundTag();
        t.putInt("Hand", hand);
        t.putInt("Car", car);
        t.putFloat("Litres", litres);
        t.putInt("Sum", sum);
        t.putBoolean("Dollars", dollars);
        t.putBoolean("Flowing", flowing);
        return t;
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        if (!t.contains("Hand")) return;
        int was = place();
        hand = t.getInt("Hand");
        car = t.getInt("Car");
        litres = t.getFloat("Litres");
        sum = t.getInt("Sum");
        dollars = t.getBoolean("Dollars");
        flowing = t.getBoolean("Flowing");
        if (place() != was && level != null && level.isClientSide) {
            from = was;
            movedAt = level.getGameTime();
        }
    }

    /** Где пистолет: 0 — на колонке, 1 — в руке, 2 — в машине. */
    public int place() { return car >= 0 ? 2 : hand >= 0 ? 1 : 0; }
}
