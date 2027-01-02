package com.citygarage.entity;

import com.citygarage.CityGarage;
import com.citygarage.Kind;
import com.citygarage.client.ClientHooks;
import com.citygarage.item.CarItem;
import com.citygarage.item.Paint;
import com.citygarage.mixin.FloatAccessor;
import com.citygarage.net.Net;
import com.citygarage.radio.Radio;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Машина (какая — см. Kind). Движение считает клиент водителя (см. client/Drive), сервер проверяет и раздаёт остальным; двери, багажник, фары и радио ведёт сервер.
 * Оси машины: x — к левому борту, z — вперёд; водитель слева.
 */
public final class CarEntity extends Entity {
    public static final int DOOR_L = 1, DOOR_R = 2, TRUNK = 4, LIGHTS = 8, BRAKE = 16, HAND = 32, GAS = 64, BASKET = 128, DOOR_LB = 256, DOOR_RB = 512, ARRIVE = 1024, FUELING = 2048, RISES = 4096, HOST = 8192;
    /** Доставка: рамка вырастает, потом машина едет; водитель стоит у двери и исчезает. Такты. */
    public static final int INTRO = 12, RISE = 40, FAREWELL = 74;
    /** Двери по местам: водитель, рядом с ним, сзади слева, сзади справа. */
    private static final int[] DOORS = {DOOR_L, DOOR_R, DOOR_LB, DOOR_RB};
    /** Событие «рука тянется к магнитоле»: +16 — пассажир, младшие числа — куда. */
    public static final int TOUCH = 64;
    /** Место ног: x, y, z в осях машины. Сиденье низкое, голова помещается под крышу. */
    public static final double SEAT_X = 0.484, SEAT_Y = -0.24, SEAT_Z = -0.19;
    private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.FLOAT), YAW = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.FLOAT),
            PITCH = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.FLOAT), ROLL = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.FLOAT), STEER = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.FLOAT);
    /** Номера тех, кто сидит справа и сзади; остальные — за рулём. */
    private static final EntityDataAccessor<Integer> RIGHT = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.INT),
            BACK_L = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.INT), BACK_R = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> PAINT = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BYTE);
    /** Литры в баке; где рамка, из которой выезжает машина (по оси z машины), OPEN — рамки нет. */
    private static final EntityDataAccessor<Float> FUEL = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.FLOAT), GATE = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.FLOAT);
    public static final float OPEN = -99;
    private static final EntityDataAccessor<Integer> FLAGS = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.INT);

    /** Без начального значения: нужен уже в конструкторе родителя. */
    private Kind kind;

    public Kind kind() {
        if (kind == null) kind = Kind.of(getType());
        return kind;
    }

    /** Место ног этой машины. */
    public double seatY() { return SEAT_Y + kind().lift(); }
    public double seatZ() { return SEAT_Z + kind().oz; }

    /** Где сидит этот пассажир: x, y, z в осях машины. */
    public Vec3 seat(Entity e) {
        int at = place(e);
        boolean first = at == 0;
        if (kind().bike == null) return new Vec3((at & 1) == 0 ? SEAT_X : -SEAT_X, seatY(), at > 1 && kind().rear != null ? kind().rear.seat() : seatZ());
        double[] s = kind().bike.seats()[first || kind().seats() < 2 ? 0 : 1];
        return new Vec3(0, s[0], s[1]);
    }

    // движение (клиент водителя)
    public double run, slip, fall;
    public float steer, steerO, roll, rollO;
    // рисунок (клиент)
    public float doorL, doorLO, doorR, doorRO, doorLB, doorLBO, doorRB, doorRBO, trunk, trunkO, spin, spinO, needle, needleO, rpm, rpmO;
    /** Двухколёсные: наклон (плюс — вправо), подножка (1 — опущена), педали. */
    public float lean, leanO, prop = 1, propO = 1, crank, crankO;
    public Object engine;
    /** Рамка и водитель, который привёз машину (рисует только клиент). */
    public Object show;
    /** Когда мы сами перестали вести: на этом месте машина и стоит. */
    private int parked = -100;
    /** Рука у магнитолы: 0 — на месте, 1 — на кнопке; [0] — водитель, [1] — пассажир. */
    public final float[] reach = new float[2], reachO = new float[2];
    public final int[] spot = new int[2];
    private final int[] hold = new int[2];
    private int lerpSteps;
    private double lx, ly, lz;
    // сервер
    private final int[] shut = new int[4];
    private int damageAt, lostDriver, looking, honked;
    /** Доставка: сколько блоков осталось доехать (меньше нуля — не едет) и сколько тактов пропускает кого-то. */
    private double left = -1;
    private int waited, intro, farewell, fueling;
    private double fuel = -1;
    private float damage;
    private final Trunk items = new Trunk();
    @Nullable private Radio radio;

    public CarEntity(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
        blocksBuilding = false;                                             // рамка больше самой машины и мешала бы строить рядом
    }

    public void place(double x, double y, double z, float yaw) {
        yaw = Mth.wrapDegrees(yaw);
        setYRot(yaw);
        yRotO = yaw;
        entityData.set(YAW, yaw);
        setPos(x, y, z);
        xo = x;
        yo = y;
        zo = z;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(SPEED, 0F).define(YAW, 0F).define(PITCH, 0F).define(ROLL, 0F).define(STEER, 0F).define(FLAGS, kind() == Kind.BICYCLE ? BASKET : 0).define(RIGHT, -1).define(BACK_L, -1).define(BACK_R, -1).define(PAINT, (byte) kind().paint).define(FUEL, (float) kind().tank()).define(GATE, OPEN);
    }

    // ---------------------------------------------------------------- состояние
    public int paint() { return Paint.clamp(kind(), entityData.get(PAINT)); }
    public void paint(int id) { entityData.set(PAINT, (byte) Paint.clamp(kind(), id)); }
    public float litres() { return level().isClientSide || fuel < 0 ? entityData.get(FUEL) : (float) fuel; }
    /** Доля бака; у велосипеда всегда полный. */
    public float tank() { return kind().tank() == 0 ? 1 : litres() / kind().tank(); }
    public boolean dry() { return kind().tank() > 0 && litres() <= 0; }
    public float gate() { return entityData.get(GATE); }

    public void litres(double v) {
        fuel = Mth.clamp(v, 0, kind().tank());
        float s = entityData.get(FUEL);
        if (fuel != s && (fuel == 0 || fuel >= kind().tank() || Math.abs(fuel - s) > kind().tank() * 0.004)) entityData.set(FUEL, (float) fuel);
    }

    /** Что показывают приборы, пока льётся бензин: в баке он уже весь. */
    public void showLitres(float v) { entityData.set(FUEL, v); }

    /** Стоять у колонки столько тактов; 0 — можно ехать. */
    public void fuel(int ticks) {
        fueling = ticks;
        flag(FUELING, ticks > 0);
        if (ticks > 0) halt();
        else entityData.set(FUEL, litres());
    }

    public float speed() { return entityData.get(SPEED); }
    public float yaw() { return entityData.get(YAW); }
    public float steering() { return entityData.get(STEER); }
    public boolean flag(int f) { return (entityData.get(FLAGS) & f) != 0; }

    public void flag(int f, boolean on) {
        int b = entityData.get(FLAGS), n = on ? b | f : b & ~f;
        if (n != b) entityData.set(FLAGS, n);
    }

    @Nullable public Entity driver() {
        for (Entity e : getPassengers()) if (left(e) && e instanceof Player) return e;
        return null;
    }
    /** Игрой управляем сами, поэтому обычного «управляющего пассажира» нет. */
    @Nullable @Override public LivingEntity getControllingPassenger() { return null; }
    /** Слева — за рулём. */
    public boolean left(Entity p) { return place(p) == 0; }
    /** Место: 0 — за рулём, 1 — рядом, 2 и 3 — сзади слева и справа. */
    public int place(Entity p) {
        int id = p.getId();
        return id == entityData.get(RIGHT) ? 1 : id == entityData.get(BACK_L) ? 2 : id == entityData.get(BACK_R) ? 3 : 0;
    }

    private void take(int place, int id) {
        if (place > 0) entityData.set(place == 1 ? RIGHT : place == 2 ? BACK_L : BACK_R, id);
    }

    /** Свободное место поближе к двери, у которой стоит игрок; -1 — всё занято. */
    private int free(int want) {
        int busy = 0;
        for (Entity e : getPassengers()) busy |= 1 << place(e);
        for (int k : new int[]{want, want ^ 1, want ^ 2, want ^ 3}) if (k < kind().seats() && (busy >> k & 1) == 0) return k;
        return -1;
    }

    public Radio radio() {
        if (radio == null) radio = new Radio(this);
        return radio;
    }

    // ---------------------------------------------------------------- такт
    @Override
    public void tick() {
        steerO = steer;
        rollO = roll;
        doorLO = doorL;
        doorRO = doorR;
        doorLBO = doorLB;
        doorRBO = doorRB;
        trunkO = trunk;
        spinO = spin;
        needleO = needle;
        rpmO = rpm;
        leanO = lean;
        propO = prop;
        crankO = crank;
        super.tick();
        if (level().isClientSide) client();
        else server();
    }

    private void client() {
        if (ClientHooks.drives(this)) {
            ClientHooks.drive(this);
            lerpSteps = 0;
            parked = tickCount;
        } else {
            float want = entityData.get(YAW), pitch = entityData.get(PITCH);
            if (lerpSteps > 0) {
                double t = 1.0 / lerpSteps--;
                setYRot(getYRot() + Mth.wrapDegrees(want - getYRot()) * (float) t);
                setXRot(Mth.lerp((float) t, getXRot(), pitch));
                setPos(Mth.lerp(t, getX(), lx), Mth.lerp(t, getY(), ly), Mth.lerp(t, getZ(), lz));
            } else if (Math.abs(Mth.wrapDegrees(want - getYRot())) > 0.05F) {
                setYRot(getYRot() + Mth.wrapDegrees(want - getYRot()) * 0.5F);
                setPos(getX(), getY(), getZ());
            }
            boolean mine = tickCount - parked < 12 && driver() == null;       // только что вышли: старые места с сервера машину не двигают
            run = mine ? 0 : speed();
            slip = fall = 0;
            roll += (entityData.get(ROLL) - roll) * 0.4F;
            steer += (entityData.get(STEER) - steer) * 0.5F;
        }
        float v = driver() == null && !arrives() ? 0 : speed();
        spin += v / (kind().wheels.r() / 32F);
        if (kind().bike != null) balance(v);
        doorL = to(doorL, flag(DOOR_L), 0.12F, 0.16F);
        doorR = to(doorR, flag(DOOR_R), 0.12F, 0.16F);
        doorLB = to(doorLB, flag(DOOR_LB), 0.12F, 0.16F);
        doorRB = to(doorRB, flag(DOOR_RB), 0.12F, 0.16F);
        trunk = to(trunk, flag(TRUNK), 0.10F, 0.14F);
        for (int i = 0; i < 2; i++) {
            reachO[i] = reach[i];
            reach[i] = hold[i]-- > 0 ? Math.min(1, reach[i] + 0.25F) : Math.max(0, reach[i] - 0.17F);
            if (hold[i] < 0) hold[i] = 0;
        }
        needle += (Math.min(1F, Math.abs(v) / 1.45F) - needle) * 0.3F;
        ClientHooks.around(this);
    }

    /** Наклон, подножка и педали: считает каждый клиент сам, по скорости и рулю. */
    private void balance(float v) {
        Kind.Bike b = kind().bike;
        boolean ridden = driver() != null || arrives();
        float want = ridden ? -Mth.clamp(steer * v * 1.9F, -b.lean(), b.lean()) : -b.park();
        lean += (want - lean) * (ridden ? 0.22F : 0.35F);
        prop = to(prop, !ridden, 0.25F, 0.2F);
        if (b.pedals() && ridden && (flag(GAS) || arrives()) && v > 0.01F) crank += v / (kind().wheels.r() / 32F) * 0.36F;
    }

    /** Потянуться к кнопке магнитолы. */
    public void touch(boolean left, int what) {
        int i = left ? 0 : 1;
        spot[i] = what;
        hold[i] = 12;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id < TOUCH || id >= TOUCH + 32) super.handleEntityEvent(id);
        else if (!ClientHooks.mine(this, id < TOUCH + 16)) touch(id < TOUCH + 16, id - TOUCH & 15);
    }

    private static float to(float a, boolean open, float up, float down) { return open ? Math.min(1, a + up) : Math.max(0, a - down); }

    private void server() {
        if (fueling > 0 && --fueling == 0) fuel(0);
        for (int i = 0; i < 4; i++) if (shut[i] > 0 && --shut[i] == 0) door(DOORS[i], false);
        if (damage > 0 && tickCount - damageAt > 10) damage = Math.max(0, damage - 1);
        if (left >= 0) arriving();
        else if (driver() == null) {
            if (speed() != 0 && ++lostDriver > 1) halt();
            if (farewell > 0 && --farewell == 0) flag(HOST, false);
            settle();
        } else lostDriver = 0;
        bump();
        if (tickCount % 10 == 0) for (Player p : level().players()) if (p instanceof ServerPlayer s && !s.isPassenger() && s.distanceToSqr(this) < 16 && CarSolid.onRoof(this, s)) ((FloatAccessor) s.connection).city_garage$floating(0);
        if (radio != null) radio.tick();
    }

    // ---------------------------------------------------------------- доставка из автосалона
    /** Поставить машину в начало дороги: до места она доедет сама. road — сколько ехать, 0 — появиться сразу на месте. */
    public void arrive(double x, double y, double z, float yaw, double road) {
        double a = Math.toRadians(yaw);
        place(x + Math.sin(a) * road, y, z - Math.cos(a) * road, yaw);
        if (road > 0) {                                                      // высота в начале дороги может быть другой
            double h = y;
            for (double d = 1; d <= road; d++) {
                double t = Spot.step(level(), kind(), x + Math.sin(a) * d, h, z - Math.cos(a) * d, yaw);
                if (t == t) h = t;
            }
            setPos(getX(), h, getZ());
        }
        left = road;
        intro = road > 0 ? INTRO : RISE;
        entityData.set(GATE, road > 0 ? (float) kind().body.length() + 0.35F : 0);
        flag(ARRIVE | LIGHTS | (road > 0 ? 0 : RISES), true);
    }

    public boolean arrives() { return flag(ARRIVE); }

    /** Остановиться намертво. */
    private void halt() {
        entityData.set(SPEED, 0F);
        entityData.set(STEER, 0F);
        flag(BRAKE | HAND | GAS, false);
    }

    private void arriving() {
        if (intro > 0) {                                                     // сначала вырастает рамка
            intro--;
            return;
        }
        double a = Math.toRadians(getYRot()), v = Math.min(kind().bike == null ? 0.52 : 0.38, Math.sqrt(2 * 0.014 * left) + 0.02);
        boolean busy = false;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3), q -> q.isAlive() && !q.isSpectator())) {
            Vec3 p = CarSolid.local(this, e.position());
            busy |= Math.abs(p.x) < kind().body.wide() + 0.5 && p.z > 0 && p.z < kind().body.length() + 1 + v * 5 && Math.abs(p.y) < 2.5 && p.z - kind().body.length() < left + 0.6;
        }
        v = Mth.clamp(v, 0, speed() + 0.05);
        if (busy && ++waited < 200) {                                        // кто-то на дороге: тормозит и ждёт, но не вечно
            v = Math.max(0, Math.min(v, speed() - 0.09));
            if (waited % 50 == 30) level().playSound(null, getX(), getY() + 0.8, getZ(), kind() == Kind.BICYCLE ? CityGarage.BELL.get() : CityGarage.HORN.get(), SoundSource.NEUTRAL, 1F, kind().horn);
        }
        v = Math.min(v, left);
        left -= v;
        double x = getX() - Math.sin(a) * v, z = getZ() + Math.cos(a) * v, y = getY();
        double[] h = Spot.axles(level(), kind(), x, y, z, getYRot());
        if (h != null) {
            y = Mth.lerp(0.5, y, (h[0] + h[1]) / 2);
            setXRot(Mth.lerp(0.4F, getXRot(), (float) -Math.toDegrees(Math.atan2(h[0] - h[1], kind().wheels.base()))));
            entityData.set(PITCH, getXRot());
        }
        setPos(x, y, z);
        if (gate() != OPEN) entityData.set(GATE, gate() - v < -kind().body.length() - 1 ? OPEN : (float) (gate() - v));
        flag(BRAKE, v < speed() - 0.004);
        entityData.set(SPEED, (float) v);
        if (left > 0.01) return;
        left = -1;
        entityData.set(SPEED, 0F);
        entityData.set(GATE, OPEN);
        flag(ARRIVE | RISES | LIGHTS | BRAKE, false);
        flag(HOST, true);                                                    // водитель выходит, машет и исчезает
        farewell = FAREWELL;
        if (kind().bike == null) swing(0);
        level().playSound(null, getX(), getY() + 0.8, getZ(), kind() == Kind.BICYCLE ? CityGarage.BELL.get() : CityGarage.HORN.get(), SoundSource.NEUTRAL, 0.9F, kind().horn);
    }

    /** Новая краска из автосалона. */
    public void repaint(int id) {
        paint(id);
        play(SoundEvents.DYE_USE, 0, 0, 1F, 1F);
        if (level() instanceof net.minecraft.server.level.ServerLevel l) l.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, getX(), getY() + 0.7, getZ(), 24, 0.9, 0.35, 0.9, 0.02);
    }

    /** Без водителя машина стоит на земле и падает, если землю убрали. */
    private void settle() {
        if (tickCount % 4 != 0 && fall == 0) return;
        double top = Double.NaN;
        for (int i = -1; i <= 1; i += 2) for (int k = -1; k <= 1; k += 2) {
            Vec3 p = CarSolid.world(this, i * kind().track(), 0, k * kind().wheels.base() / 2);
            double h = Ground.height(level(), p.x, p.z, getY() + 0.6, getY() - 2.2);
            if (h == h && !(h <= top)) top = h;
        }
        double gap = top == top ? top - getY() : -9;
        if (gap > -0.06) {
            fall = 0;
            if (gap > 0.02) setPos(getX(), getY() + gap, getZ());
            return;
        }
        fall = Math.max(fall - 0.08, -1.6);
        setPos(getX(), getY() + Math.max(fall, gap), getZ());
        if (getY() < level().getMinBuildHeight() - 40) discard();
    }

    /** Едущая машина отодвигает тех, кто на дороге: без урона. */
    private void bump() {
        float v = speed();
        if (Math.abs(v) < 0.12F) return;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.4), q -> q.isAlive() && !q.isPassenger() && !q.isSpectator())) {
            Vec3 p = CarSolid.local(this, e.position());
            if (Math.abs(p.x) > kind().body.wide() + 0.5 || p.z * Math.signum(v) < Math.min(0.6, kind().body.length() * 0.4) || Math.abs(p.z) > kind().body.length() + 0.7 || p.y > 1.3 || p.y < -1.8) continue;
            double a = Math.toRadians(getYRot()), side = p.x < 0 ? -1 : 1, k = Math.min(1.1, Math.abs(v) * 0.9);
            e.setDeltaMovement(-Math.sin(a) * Math.signum(v) * k + Math.cos(a) * side * 0.28, 0.12 + 0.18 * k, Math.cos(a) * Math.signum(v) * k + Math.sin(a) * side * 0.28);
            e.hurtMarked = true;
            e.hasImpulse = true;
        }
    }

    // ---------------------------------------------------------------- водитель прислал новое место
    public void driven(ServerPlayer p, Net.Drive d) {
        if (driver() != p || flag(FUELING)) return;
        if (!Double.isFinite(d.x()) || !Double.isFinite(d.y()) || !Double.isFinite(d.z()) || !Float.isFinite(d.yaw()) || !Float.isFinite(d.pitch()) || !Float.isFinite(d.roll()) || !Float.isFinite(d.speed()) || !Float.isFinite(d.steer())) return;
        if (distanceToSqr(d.x(), d.y(), d.z()) > 36) return;                   // так быстро машина не ездит
        setYRot(d.yaw());
        setXRot(Mth.clamp(d.pitch(), -50, 50));
        entityData.set(YAW, Mth.wrapDegrees(d.yaw()));
        entityData.set(PITCH, getXRot());
        entityData.set(ROLL, kind().bike != null ? 0 : Mth.clamp(d.roll(), -30, 30));
        entityData.set(SPEED, Mth.clamp(d.speed(), -2, 2));
        entityData.set(STEER, Mth.clamp(d.steer(), -45, 45));
        flag(BRAKE, (d.flags() & BRAKE) != 0);
        flag(HAND, (d.flags() & HAND) != 0);
        flag(GAS, (d.flags() & GAS) != 0);
        if (kind().tank() > 0 && !p.getAbilities().instabuild) {
            double was = litres(), way = Math.min(2, Math.hypot(d.x() - getX(), d.z() - getZ())) + (flag(GAS) ? 0.05 : 0);
            litres(was - way * kind().tank() / kind().range());
            if (was > 0 && litres() <= 0) p.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.city_garage.dry"), true);
        }
        setPos(d.x(), d.y(), d.z());
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        if (ClientHooks.drives(this)) {
            if (distanceToSqr(x, y, z) > 100) setPos(x, y, z);                 // сервер перенёс (команда, портал)
            return;
        }
        if (driver() == null && tickCount - parked < 12 && distanceToSqr(x, y, z) < 9) return;      // пакеты в пути отстают: иначе машина откатывалась бы
        lx = x;
        ly = y;
        lz = z;
        lerpSteps = 3;
    }

    @Override public double lerpTargetX() { return lerpSteps > 0 ? lx : getX(); }
    @Override public double lerpTargetY() { return lerpSteps > 0 ? ly : getY(); }
    @Override public double lerpTargetZ() { return lerpSteps > 0 ? lz : getZ(); }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (YAW.equals(key) && level().isClientSide && tickCount == 0) {
            setYRot(entityData.get(YAW));
            yRotO = getYRot();
            setPos(getX(), getY(), getZ());
        }
    }

    /** Гудок не чаще двух раз в секунду. */
    public boolean honk() {
        if (tickCount - honked < 9) return false;
        honked = tickCount;
        return true;
    }

    // ---------------------------------------------------------------- двери, багажник, места
    private void play(SoundEvent s, double x, double z, float vol, float pitch) {
        Vec3 p = CarSolid.world(this, x, 0.8, z);
        level().playSound(null, p.x, p.y, p.z, s, SoundSource.NEUTRAL, vol, pitch);
    }

    public void door(int which, boolean open) {
        if (kind().bike != null || flag(which) == open) return;
        flag(which, open);
        play(open ? CityGarage.DOOR_OPEN.get() : CityGarage.DOOR_CLOSE.get(), which == DOOR_L || which == DOOR_LB ? 1.0 : -1.0, which > DOOR_R ? -1 : 0, 0.8F, 0.96F + random.nextFloat() * 0.08F);
    }

    /** Дверь открылась и сама закроется. */
    private void swing(int place) {
        door(DOORS[place], true);
        shut[place] = 15;
    }

    @Override
    public InteractionResult interact(Player p, InteractionHand hand) {
        if (p.isPassenger() || p.isSpectator()) return InteractionResult.PASS;
        Vec3 at = CarSolid.aim(this, p.getEyePosition(), p.getLookAngle(), p.entityInteractionRange() + 1);
        if (at == null) return InteractionResult.PASS;
        if (hand == InteractionHand.OFF_HAND) return InteractionResult.PASS;
        if (arrives()) return InteractionResult.PASS;                        // ещё едет к хозяину
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (kind().bike != null) {
            mount(p, at);
            return InteractionResult.CONSUME;
        }
        if (at.z < kind().trunkFrom) {                                                    // задняя часть — багажник
            openTrunk(p);
            return InteractionResult.CONSUME;
        }
        int want = (at.x > 0 ? 0 : 1) + (kind().rear != null && at.z < kind().rear.from() ? 2 : 0);
        if (p.isSecondaryUseActive()) {
            door(DOORS[want], !flag(DOORS[want]));
            shut[want] = 0;
            return InteractionResult.CONSUME;
        }
        int place = free(want);                                                // в какую дверь зашёл, там и сел; занято — рядом
        if (place < 0) {
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.city_garage.full"), true);
            return InteractionResult.CONSUME;
        }
        take(place, p.getId());
        if (p.startRiding(this)) {
            swing(place);
            if (place == 0) play(CityGarage.START.get(), 0, 2, 0.9F, 1F);
        }
        return InteractionResult.CONSUME;
    }

    /** Велосипед и мотоцикл: спереди корзинка, в остальном месте — сесть; крадучись корзинку можно снять и вернуть. */
    private void mount(Player p, Vec3 at) {
        boolean pedals = kind().bike.pedals();
        if (pedals && at.z > 0.36 && Math.abs(speed()) < 0.05F && (flag(BASKET) || p.isSecondaryUseActive())) {
            if (!p.isSecondaryUseActive()) p.openMenu(new SimpleMenuProvider((id, inv, who) -> TrunkMenu.basket(id, inv, items), net.minecraft.network.chat.Component.translatable("container.city_garage.basket")));
            else if (looking > 0 || !items.isEmpty()) p.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.city_garage.basket"), true);
            else {
                flag(BASKET, !flag(BASKET));
                play(flag(BASKET) ? SoundEvents.ITEM_FRAME_ADD_ITEM : SoundEvents.ITEM_FRAME_REMOVE_ITEM, 0, 0.6, 1F, 1F);
            }
            return;
        }
        if (getPassengers().size() >= kind().seats()) {
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.city_garage.full"), true);
            return;
        }
        boolean behind = driver() != null;
        entityData.set(RIGHT, behind ? p.getId() : getPassengers().isEmpty() ? -1 : entityData.get(RIGHT));
        if (p.startRiding(this) && !behind && !pedals) play(CityGarage.MOTORCYCLE_START.get(), 0, 0, 0.9F, 1F);
    }

    private void openTrunk(Player p) {
        if (Math.abs(speed()) > 0.05F) return;
        p.openMenu(new SimpleMenuProvider((id, inv, who) -> new TrunkMenu(id, inv, items), net.minecraft.network.chat.Component.translatable("container.city_garage.trunk")));
    }

    /** Содержимое багажника; крышка поднята, пока кто-то смотрит. */
    private final class Trunk extends SimpleContainer {
        Trunk() { super(27); }
        @Override public boolean stillValid(Player p) { return !isRemoved() && p.distanceToSqr(CarEntity.this) < 36 && Math.abs(speed()) < 0.05F; }
        @Override public void startOpen(Player p) {
            if (p.isSpectator() || level().isClientSide) return;
            if (looking++ == 0 && kind().bike == null) {
                flag(TRUNK, true);
                play(CityGarage.TRUNK_OPEN.get(), 0, 0.2 - kind().body.length(), 0.8F, 1F);
            }
        }
        @Override public void stopOpen(Player p) {
            if (p.isSpectator() || level().isClientSide) return;
            if (looking > 0 && --looking == 0 && kind().bike == null) {
                flag(TRUNK, false);
                play(CityGarage.TRUNK_CLOSE.get(), 0, 0.2 - kind().body.length(), 0.9F, 1F);
            }
        }
    }

    public Container trunkItems() { return items; }

    @Override protected boolean canAddPassenger(Entity e) { return e instanceof Player && getPassengers().size() < kind().seats(); }

    /** Кто вышел последним и с какого места: игра спрашивает, куда его поставить, уже после выхода. */
    private int gone = -1, goneFrom;

    @Override
    protected void removePassenger(Entity e) {
        int was = place(e);
        gone = e.getId();
        goneFrom = was;
        super.removePassenger(e);
        if (level().isClientSide || isRemoved()) return;
        take(was, -1);
        if (was == 0) halt();
        if (kind().bike == null) swing(was);
    }

    @Override
    protected void positionRider(Entity e, MoveFunction move) {
        if (!hasPassenger(e)) return;
        Vec3 s = seat(e), p = CarSolid.world(this, s.x, s.y, s.z);
        move.accept(e, p.x, p.y, p.z);
        float turn = Mth.wrapDegrees(getYRot() - yRotO);
        e.setYRot(e.getYRot() + turn);
        e.setYHeadRot(e.getYHeadRot() + turn);
        look(e);
    }

    private void look(Entity e) {
        e.setYBodyRot(getYRot());
        float f = Mth.wrapDegrees(e.getYRot() - getYRot()), g = Mth.clamp(f, -115F, 115F);
        e.yRotO += g - f;
        e.setYRot(e.getYRot() + g - f);
        e.setYHeadRot(e.getYRot());
    }

    @Override public void onPassengerTurned(Entity e) { look(e); }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity e) {
        double[] sides = ((e.getId() == gone ? goneFrom : place(e)) & 1) == 1 ? new double[]{-1, 1} : new double[]{1, -1};
        for (double s : sides) for (double z : new double[]{-1.3, -0.2, 1.2}) {
            Vec3 p = CarSolid.world(this, s * (kind().body.wide() + 0.42), 0, z);
            double h = Ground.height(level(), p.x, p.z, getY() + 1.1, getY() - 1.6);
            if (h != h) continue;
            Vec3 to = new Vec3(p.x, h, p.z);
            AABB box = e.getDimensions(Pose.STANDING).makeBoundingBox(to);
            if (level().noCollision(e, box)) return to;
        }
        return new Vec3(getX(), getY() + kind().body.high() + 0.05, getZ());
    }

    // ---------------------------------------------------------------- рамки
    @Override
    protected AABB makeBoundingBox() {
        double a = Math.toRadians(getYRot()), c = Math.abs(Math.cos(a)), s = Math.abs(Math.sin(a)), w = kind().body.wide() + 0.04, n = kind().body.length() + 0.04, hx = c * w + s * n, hz = s * w + c * n;
        return new AABB(getX() - hx, getY(), getZ() - hz, getX() + hx, getY() + Math.max(1.5, kind().body.high()), getZ() + hz);
    }

    /** Рамка прямая, а машина повёрнута: пустые углы не должны мешать ставить блоки. */
    @Override public boolean isPickable() { return !isRemoved() && (!level().isClientSide || ClientHooks.aimed(this)); }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(0.8, 0.6, 0.8); }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canUsePortal(boolean passengers) { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d < 160 * 160; }
    @Override public ItemStack getPickResult() { return CarItem.of(kind(), paint()); }

    // ---------------------------------------------------------------- поломка
    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (isInvulnerableTo(src) || isRemoved() || level().isClientSide || arrives()) return false;
        if (src.getEntity() != null && hasPassenger(src.getEntity())) return false;
        boolean creative = src.getEntity() instanceof Player p && p.getAbilities().instabuild;
        if (!creative && !(src.getEntity() instanceof Player)) return false;    // мобы и взрывы машину не трогают
        damage += Math.min(amount, 6) * 6;
        damageAt = tickCount;
        play(CityGarage.CRASH.get(), 0, 0, 0.35F, 1.3F);
        if (creative || damage > 60) {
            ejectPassengers();
            Containers.dropContents(level(), blockPosition(), items);
            if (!creative) spawnAtLocation(CarItem.of(kind(), paint(), tank()));
            discard();
        }
        return true;
    }

    // ---------------------------------------------------------------- мир
    @Override public void onAddedToLevel() {
        super.onAddedToLevel();
        CarSolid.add(this);
    }

    @Override public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        CarSolid.remove(this);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag t) {
        NonNullList<ItemStack> l = NonNullList.withSize(27, ItemStack.EMPTY);
        for (int i = 0; i < 27; i++) l.set(i, items.getItem(i));
        ContainerHelper.saveAllItems(t, l, registryAccess());
        t.putBoolean("Lights", flag(LIGHTS));
        t.putByte("Paint", (byte) paint());
        if (left >= 0) t.putDouble("Left", left);
        if (kind().tank() > 0) t.putFloat("Fuel", litres());
        if (radio != null) t.put("Radio", radio.save());
        if (kind() == Kind.BICYCLE) t.putBoolean("Basket", flag(BASKET));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag t) {
        NonNullList<ItemStack> l = NonNullList.withSize(27, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(t, l, registryAccess());
        for (int i = 0; i < 27; i++) items.setItem(i, l.get(i));
        flag(LIGHTS, t.getBoolean("Lights"));
        if (t.contains("Paint")) paint(t.getByte("Paint"));
        if (t.contains("Left")) {                                            // мир закрыли, пока машина ехала
            left = Math.max(0, t.getDouble("Left"));
            flag(ARRIVE, true);
        }
        if (t.contains("Fuel")) litres(t.getFloat("Fuel"));                  // у старых машин бак полный
        if (t.contains("Basket")) flag(BASKET, t.getBoolean("Basket"));
        if (t.contains("Radio")) radio().load(t.getCompound("Radio"));
        float y = Mth.wrapDegrees(getYRot());
        entityData.set(YAW, y);
        setYRot(y);
        setPos(getX(), getY(), getZ());
    }
}
