package com.marshrut.entity;

import com.marshrut.Marshrut;
import com.marshrut.net.Net;
import com.marshrut.ride.Rides;
import com.marshrut.world.Paths;
import com.marshrut.world.Track;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;

/**
 * Автобус. Едет по {@link Track}: сервер считает пройденный путь и скорость, клиент получает только эти два числа и сам
 * ставит автобус на дорогу — поэтому движение и повороты гладкие, а по сети идёт несколько байт в тик.
 */
public class BusEntity extends Entity implements IEntityWithComplexSpawn {
    private static final EntityDataAccessor<Float> S = SynchedEntityData.defineId(BusEntity.class, EntityDataSerializers.FLOAT), V = SynchedEntityData.defineId(BusEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(BusEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> TITLE = SynchedEntityData.defineId(BusEntity.class, EntityDataSerializers.STRING);
    /** Кто где сидит: номера игроков по местам. */
    private static final EntityDataAccessor<CompoundTag> SIT = SynchedEntityData.defineId(BusEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final int DOOR = 1 << 16, BOARD = 1 << 17, MIRROR = 1 << 18, SOFT = 1 << 19, GONE = 1 << 20;

    public static final double CRUISE = 0.5, ACC = 0.011, DEC = 0.012;
    /**
     * Места: x, высота сиденья, z в единицах модели (1/32 блока); первые два — рядом через проход. На диванчике сидит один
     * игрок посередине: вдвоём руки торчали бы сквозь стенку.
     */
    private static final float[][] SEATS = {{22.5F, 29, -10}, {-22.5F, 29, -10}, {22.5F, 29, 18}, {-22.5F, 29, 18}, {22.5F, 29, -38}, {-22.5F, 29, -38},
            {22.5F, 37.6F, -64}, {-22.5F, 37.6F, -64}, {0, 31, -95}, {21, 31, -95}, {-21, 31, -95}};

    private int[] sit = new int[SEATS.length];
    private int lastSeat;
    protected Track track = new Track(List.of());
    // сервер
    protected double s, v, stopAt = Double.NaN;
    protected boolean ghost;
    protected int leaveIn = -1;
    private int waited, ignore, queue;
    // клиент
    protected double cs, cso;
    private boolean placed;
    public float door, doorO, turn, turnO;
    /** Из этого автобуса мы уже пересели в темноте: он не должен ехать за нами следом. */
    public boolean hidden;

    public BusEntity(EntityType<? extends BusEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(S, 0F);
        b.define(V, 0F);
        b.define(LOOK, 1);
        b.define(TITLE, "");
        b.define(SIT, new CompoundTag());
    }

    // ================================================================ сервер
    public static BusEntity create(ServerLevel lv, Track track, double s, double v, int number, int color, String title) {
        return setup(new BusEntity(Marshrut.BUS.get(), lv), track, s, v, number, color, title);
    }

    protected static <T extends BusEntity> T setup(T made, Track track, double s, double v, int number, int color, String title) {
        BusEntity b = made;
        b.track = track;
        b.s = s;
        b.v = v;
        b.entityData.set(LOOK, Mth.clamp(number, 0, 99) | Math.floorMod(color, Marshrut.COLORS.length) << 8);
        b.entityData.set(TITLE, title);
        b.place(s);
        b.setOldPosAndRot();
        b.share();
        return made;
    }

    // ---------------------------------------------------------------- размеры: у такси свои
    public double wide() { return 1.33; }
    public double length() { return 3.62; }
    public double high() { return 3.02; }
    /** Во сколько раз машина меньше автобуса — для кадров поездки. */
    public double size() { return 1; }
    public boolean taxi() { return false; }
    public boolean metro() { return false; }
    /** Голова поезда; у автобуса и такси — они сами. */
    public BusEntity lead() { return this; }
    /** Все вагоны, голова первой. */
    public List<BusEntity> cars() { return List.of(this); }
    /** Какая точка машины останавливается у конца дороги, от её середины. */
    public double stopZ() { return Track.DOOR; }
    /** Сколько дороги нужно позади середины. */
    public double tail() { return Track.REAR; }
    /** Салон: где можно стоять, высота пола, ступеньки и потолка. */
    protected double[][] rooms() { return BusSolid.ROOM; }
    protected double floor() { return 0.5625; }
    protected double step() { return 0.45; }
    protected double ceiling() { return 2.76; }
    /** С какой высоты можно зайти (в поезд — только с платформы). */
    protected double entry() { return -0.25; }
    /** Куда повёрнуто кресло. */
    public float seatYaw(int i) { return 0; }
    public Track.Pose poseAt(double at) { return track.pose(at); }
    /** Яркость ламп в салоне. */
    public int lamps() { return 13; }
    protected double cruise() { return CRUISE; }
    protected double doorZ() { return Track.DOOR; }
    protected float[][] places() { return SEATS; }
    public int seatCount() { return places().length; }

    protected void share() {
        entityData.set(S, (float) s);
        entityData.set(V, (float) v);
    }

    /** Новая дорога с тем же началом (дорога продолжилась). */
    public void extend(Track t) {
        track = t;
        Net.track(this);
    }

    public Track track() { return track; }
    public double s() { return level().isClientSide ? cs : s; }
    public double speed() { return level().isClientSide ? entityData.get(V) : v; }
    public void stopAt(double at) { stopAt = at; }
    public void go() { stopAt = Double.NaN; }
    /** Сразу с такой скоростью: участок дороги начинается на ходу. */
    public void start(double speed) {
        go();
        v = speed;
    }
    public boolean arrived() { return !Double.isNaN(stopAt) && s >= stopAt - 1e-6 && v == 0; }
    public void doors(boolean open) { flag(DOOR, open); }
    /** Посадка кончилась — кто остался стоять в салоне, выходит на остановку. */
    public void boarding(boolean on) {
        boolean was = isBoarding();
        flag(BOARD, on);
        if (on || !was || taxi() || !(level() instanceof ServerLevel lv)) return;
        List<Vec3> taken = new java.util.ArrayList<>();
        for (ServerPlayer p : List.copyOf(lv.players())) {
            if (p.isPassenger() || p.isSpectator() || !BusSolid.inside(this, p.position())) continue;
            Vec3 at = doorstep(lv, taken);
            taken.add(at);
            p.teleportTo(lv, at.x, at.y, at.z, p.getYRot(), p.getXRot());
            p.resetFallDistance();
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable(metro() ? "msg.marshrut.train.leaving" : "msg.marshrut.bus.leaving"), true);
        }
    }

    /** Место на остановке у двери. */
    private Vec3 doorstep(ServerLevel lv, List<Vec3> taken) {
        Track.Pose p = poseAt(s);
        return Paths.exit(lv, p.local(side() * (wide() + 0.02), 0, doorZ()), p.right().scale(-side()), blockPosition(), taken);
    }

    /** Стоит с открытой дверью: можно войти. */
    public boolean open() { return (entityData.get(LOOK) & (DOOR | BOARD)) == (DOOR | BOARD); }

    /** Дверь слева: знак по ту сторону дороги (обратный рейс по той же полосе). */
    public BusEntity mirror(boolean on) {
        flag(MIRROR, on);
        return this;
    }

    /** Пассажиров больше нет: доезжает по дороге и пропадает. */
    public void leave() {
        ghost = true;
        Rides.ghost(this);
        go();
        doors(false);
        boarding(false);
    }

    /** Уехать через столько тиков: сначала пассажиры отойдут от двери. */
    public void leaveLater(int ticks) {
        leaveIn = ticks;
        Rides.ghost(this);
    }

    /** Появляется плавно, а не выскакивает из воздуха. */
    public void soft() { flag(SOFT, true); }
    protected boolean isSoft() { return (entityData.get(LOOK) & SOFT) != 0; }
    protected void fadeOut() { flag(GONE, true); }
    protected boolean fading() { return (entityData.get(LOOK) & GONE) != 0; }
    /** Насколько виден: 1 — полностью. */
    public float alpha = 1, alphaO = 1;

    private void flag(int f, boolean on) { entityData.set(LOOK, on ? entityData.get(LOOK) | f : entityData.get(LOOK) & ~f); }

    public int number() { return entityData.get(LOOK) & 255; }
    public int color() { return entityData.get(LOOK) >> 8 & 255; }
    public boolean doorsOpen() { return (entityData.get(LOOK) & DOOR) != 0; }
    public boolean isBoarding() { return (entityData.get(LOOK) & BOARD) != 0; }
    public boolean mirror() { return (entityData.get(LOOK) & MIRROR) != 0; }
    /** С какой стороны дверь: −1 — справа по ходу, 1 — слева. */
    public int side() { return mirror() ? 1 : -1; }
    public String title() { return entityData.get(TITLE); }

    /** Один шаг: новая скорость от дороги впереди и от места остановки. Общий для езды и для расчёта времени. */
    private static double step(Track t, double s, double v, double stopAt, boolean brake, double cruise) {
        double want = brake ? 0 : cruise * (1 - 0.6 * t.bend(s));
        if (!Double.isNaN(stopAt)) want = Math.min(want, Math.max(0.02, Math.sqrt(2 * DEC * Math.max(0, stopAt - s))));
        return Math.max(0, v + Mth.clamp(want - v, brake ? -0.06 : -DEC * 2.2, ACC));
    }

    /** Сколько тиков ехать до остановки. */
    public static int estimate(Track t, double s, double v, double stopAt) { return estimate(t, s, v, stopAt, CRUISE); }

    public static int estimate(Track t, double s, double v, double stopAt, double cruise) {
        int n = 0;
        while (s < stopAt - 1e-6 && n < 6000) {
            v = step(t, s, v, stopAt, false, cruise);
            s += Math.max(v, 0.01);
            n++;
        }
        return n;
    }

    @Override
    public void tick() {
        baseTick();
        if (level().isClientSide) {
            clientTick();
            return;
        }
        if (leaveIn >= 0 && leaveIn-- == 0) {
            boolean open = doorsOpen();
            leave();
            if (open) level().playSound(null, getX(), getY() + 1, getZ(), metro() ? Marshrut.SLIDE_CLOSE.get() : Marshrut.DOOR_CLOSE.get(), SoundSource.NEUTRAL, 1F, 1F);
        }
        if (Double.isNaN(stopAt) || s < stopAt) {
            boolean brake = obstacle() || busAhead() || !ghost && Double.isNaN(stopAt) && s > track.length() - 2;
            v = step(track, s, v, stopAt, brake, cruise());
            s += v;
            if (!Double.isNaN(stopAt) && s >= stopAt - 0.012) {
                s = stopAt;
                v = 0;
            }
        } else v = 0;
        if (!ghost && s > track.length() - 2 && Double.isNaN(stopAt)) v = 0;            // дальше дороги нет — ждём, пока пассажиров перенесут
        place(s);
        share();
        for (Player p : level().players()) if (p instanceof ServerPlayer sp && p.distanceToSqr(this) < 40 && BusSolid.onRoof(this, p)) ((com.marshrut.mixin.FloatAccessor) sp.connection).marshrut$floating(0);
        if (ghost && (s > track.length() - (metro() ? 5 : 2) || tickCount > 1200)) {
            if (!metro()) ((ServerLevel) level()).sendParticles(ParticleTypes.CLOUD, getX(), getY() + 1.5, getZ(), 40, 1.4, 0.9, 1.4, 0.02);
            discard();
        }
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        BusSolid.add(this);
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        BusSolid.remove(this);
    }

    /** Впереди в ту же сторону едет или стоит другой автобус: ждём за ним, а не проезжаем насквозь. */
    private boolean busAhead() {
        if (queue < 0) {
            queue++;
            return false;
        }
        Vec3 f = track.pose(s).forward();
        for (BusEntity b : level().getEntitiesOfClass(BusEntity.class, getBoundingBox().inflate(7))) {
            if (b == this || b.isRemoved()) continue;
            Vec3 d = b.position().subtract(position());
            double along = d.x * f.x + d.z * f.z, side = Math.abs(d.x * f.z - d.z * f.x);
            if (along < 2 || along > length() + b.length() + 2.3 + v * 12 || side > 2 || b.speed() > v || track.pose(s).forward().dot(b.track.pose(b.s).forward()) < 0.3) continue;
            if (++queue <= (getPassengers().isEmpty() ? 400 : 80)) return true;
            queue = -100;
            return false;
        }
        queue = 0;
        return false;
    }

    /** Кто-то стоит на дороге: сигналим и ждём четыре секунды, потом едем дальше. */
    private boolean obstacle() {
        if (ignore > 0) ignore--;
        if (v < 0.02 && waited == 0 || ignore > 0) return false;
        Track.Pose p = track.pose(s);
        Vec3 f = p.forward(), c = p.local(0, 1, length() + 2);
        boolean hit = false;
        for (Player q : level().getEntitiesOfClass(Player.class, new AABB(c, c).inflate(2.6))) {
            if (q.isPassengerOfSameVehicle(this) || q.getVehicle() == this || q.isSpectator()) continue;
            Vec3 d = q.position().subtract(p.pos());
            double along = d.x * f.x + d.z * f.z, side = Math.abs(d.x * f.z - d.z * f.x);
            if (along > length() - 0.6 && along < length() + 4.4 && side < wide() + 0.27) hit = true;
        }
        if (!hit) {
            waited = 0;
            return false;
        }
        if (waited++ % 40 == 0) level().playSound(null, getX(), getY() + 1, getZ(), Marshrut.HORN.get(), SoundSource.NEUTRAL, 1.4F, 1F);
        if (waited > 80) {
            waited = 0;
            ignore = 80;
            return false;
        }
        return true;
    }

    protected void place(double at) {
        Track.Pose p = poseAt(at);
        setYRot(p.yaw());
        setXRot(p.pitch());
        setPos(p.pos());
    }

    // ================================================================ клиент
    protected void clientTick() {
        doorO = door;
        turnO = turn;
        if (!placed) {
            cs = clientS(entityData.get(S));
            placed = true;
            door = doorO = doorsOpen() ? 1 : 0;
            alpha = alphaO = (entityData.get(LOOK) & SOFT) != 0 && tickCount < 40 ? 0 : 1;
            place(cs);
            setOldPosAndRot();
            if (lead() == this) com.marshrut.client.BusSound.start(this);
        }
        alphaO = alpha;
        alpha = Mth.clamp(alpha + (fading() ? -0.06F : 0.05F), 0, 1);
        cso = cs;
        double real = entityData.get(S), sp = entityData.get(V), miss = real - cs;
        cs = Math.abs(miss) > 6 ? real : cs + Mth.clamp(sp + (miss - sp) * 0.25, 0, 0.8);
        if (sp == 0 && Math.abs(real - cs) < 0.004) cs = real;
        cs = clientS(cs);
        place(cs);
        if (Math.abs(cs - cso) > 3) {                                    // чанк прогрузился позже машины: не скользить, а сразу стоять где надо и мягко проявиться
            cso = cs;
            setOldPosAndRot();
            if (getPassengers().isEmpty()) alpha = alphaO = 0;
        }
        sameAlpha();
        door = Mth.clamp(door + (doorsOpen() ? 0.075F : -0.075F), 0, 1);
        Vec3 a = track.at(cs + 2.5).subtract(track.at(cs)), f = track.pose(cs).forward();
        double l = Math.hypot(a.x, a.z);
        float want = l < 1e-4 ? 0 : (float) Mth.clamp(Math.toDegrees(Math.asin(Mth.clamp((f.x * a.z - f.z * a.x) / l, -1, 1))), -32, 32);
        turn += (want - turn) * 0.3F;
    }

    protected void sameAlpha() {}

    /** Хвост поезда берёт путь у головы, чтобы вагоны не расходились. */
    protected double clientS(double own) { return own; }

    /** Уже стоит на своём месте. До первого такта игра знает лишь примерную точку, и машина мигнула бы не там. */
    public boolean ready() { return placed; }

    public void clientTrack(Track t) { track = t; }

    /** Пройденный путь с дробной частью тика — для колёс и камеры. */
    public double s(float pt) { return Mth.lerp(pt, cso, cs); }

    /** Плавное положение для кадра. */
    public Track.Pose pose(float pt) {
        return new Track.Pose(new Vec3(Mth.lerp(pt, xo, getX()), Mth.lerp(pt, yo, getY()), Mth.lerp(pt, zo, getZ())), Mth.rotLerp(pt, yRotO, getYRot()), Mth.lerp(pt, xRotO, getXRot()));
    }

    /** Место ставит дорога, а не пакеты движения. */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {}

    @Override public double lerpTargetX() { return getX(); }
    @Override public double lerpTargetY() { return getY(); }
    @Override public double lerpTargetZ() { return getZ(); }
    @Override public float lerpTargetXRot() { return getXRot(); }
    @Override public float lerpTargetYRot() { return getYRot(); }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf b) { track.write(b); }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf b) { track = Track.read(b); }

    // ================================================================ пассажиры
    /** Кресло в осях автобуса, в блоках. */
    public AABB seatBox(int i) {
        float[] t = SEATS[i];
        double x0 = i < 8 ? (t[0] > 0 ? 10 : -38) : t[0] - 10.4, x1 = i < 8 ? (t[0] > 0 ? 38 : -10) : t[0] + 10.4;
        return new AABB(x0 / 32, 0.5625, (t[2] - 11) / 32, x1 / 32, (t[1] + 20) / 32, (t[2] + 9) / 32);
    }

    /** Место игрока; −1 — не сидит. */
    public int seatOf(Entity e) {
        for (int i = 0; i < sit.length; i++) if (sit[i] == e.getId()) return i;
        return -1;
    }

    public boolean taken(int seat) {
        for (Entity e : getPassengers()) if (seatOf(e) == seat) return true;
        return false;
    }

    private int freeSeat() {
        for (int i = 0; i < seatCount(); i++) if (!taken(i)) return i;
        return 0;
    }

    /** Записать игрока на место (до посадки); занятое или неверное место заменяется свободным. */
    public void reserve(Entity e, int seat) {
        int at = seat < 0 || seat >= seatCount() || taken(seat) ? freeSeat() : seat;
        int[] n = sit.clone();
        for (int i = 0; i < n.length; i++) if (n[i] == e.getId()) n[i] = 0;
        n[at] = e.getId();
        share(n);
    }

    private void share(int[] n) {
        sit = n;
        CompoundTag t = new CompoundTag();
        t.putIntArray("s", n);
        entityData.set(SIT, t);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SIT.equals(key) && level().isClientSide) sit = java.util.Arrays.copyOf(entityData.get(SIT).getIntArray("s"), SEATS.length);
    }

    @Override
    protected void removePassenger(Entity e) {
        super.removePassenger(e);
        int at = seatOf(e);
        if (level().isClientSide || at < 0) return;
        lastSeat = at;
        int[] n = sit.clone();
        n[at] = 0;
        share(n);
    }

    @Override protected boolean canAddPassenger(Entity e) { return getPassengers().size() < seatCount(); }
    @Override protected boolean canRide(Entity e) { return false; }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity e, EntityDimensions dim, float scale) {
        float[] t = places()[Math.max(0, Math.min(seatCount() - 1, seatOf(e)))];
        return new Track.Pose(Vec3.ZERO, getYRot(), getXRot()).local(t[0] / 32, t[1] / 32 + 0.02, t[2] / 32);
    }

    /** Сел — смотрит вперёд, а не назад через спинку. */
    @Override
    protected void addPassenger(Entity e) {
        super.addPassenger(e);
        if (!level().isClientSide && seatOf(e) < 0) reserve(e, -1);
        if (!level().isClientSide || !(e instanceof Player p) || !p.isLocalPlayer()) return;
        float y = getYRot() + seatYaw(Math.max(0, seatOf(e)));
        p.setYRot(y);
        p.yRotO = y;
        p.setYHeadRot(y);
        p.setXRot(4);
        p.xRotO = 4;
    }

    /** Голову за спину не вывернуть. */
    @Override
    public void onPassengerTurned(Entity e) {
        float d = Mth.wrapDegrees(e.getYRot() - getYRot() - seatYaw(Math.max(0, seatOf(e)))), c = Mth.clamp(d, -110, 110);
        if (c == d) return;
        e.yRotO += c - d;
        e.setYRot(e.getYRot() + c - d);
        e.setYHeadRot(e.getYRot());
    }

    @Override
    protected void positionRider(Entity e, MoveFunction move) {
        super.positionRider(e, move);
        float d = Mth.wrapDegrees(getYRot() - yRotO);
        if (d != 0 && level().isClientSide == (e instanceof Player q && q.isLocalPlayer())) {     // взгляд поворачивается вместе с автобусом
            e.setYRot(e.getYRot() + d);
            e.setYHeadRot(e.getYHeadRot() + d);
        }
        if (e instanceof LivingEntity l) {
            float base = getYRot() + seatYaw(Math.max(0, seatOf(e))), off = Mth.clamp(Mth.wrapDegrees(l.getYHeadRot() - base), -60, 60);
            l.yBodyRot = l.yBodyRotO = base + off * 0.2F;
        }
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity e) {
        if (!(level() instanceof ServerLevel lv)) return super.getDismountLocationForPassenger(e);
        if (open()) return poseAt(s).local(0, floor() + 0.02, metro() ? places()[lastSeat][2] / 32 : Mth.clamp(SEATS[lastSeat][2] / 32, -2.3, 1.6));    // встал в проходе: можно пересесть или выйти самому
        return doorstep(lv, List.of());
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !isBoarding()) return InteractionResult.PASS;
        if (level().isClientSide) com.marshrut.client.RideCam.sit(this);      // в салоне: сервер узнаёт, какое кресло выбрано
        else if (player instanceof ServerPlayer sp && !BusSolid.inside(this, player.position())) Rides.board(sp, this, -1);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override public boolean isPickable() { return !isRemoved() && isBoarding() && (!level().isClientSide || com.marshrut.client.RideCam.aims(this)); }
    /** Смотрит ли игрок на сам автобус: рамка у повёрнутого автобуса больше его самого и загораживала бы знак и автомат. */
    public boolean aimed(Vec3 eye, Vec3 look) { return BusSolid.aimed(this, eye, look, 8); }
    /** Свободное кресло, на которое смотрят из салона; −1 — такого нет. */
    public int aimedSeat(Vec3 eye, Vec3 look) {
        int i = BusSolid.seat(this, eye, look);
        return i < 0 || taken(i) ? -1 : i;
    }
    @Override public boolean isPushable() { return false; }
    @Override public boolean skipAttackInteraction(Entity e) { return true; }
    @Override public boolean hurt(DamageSource src, float amount) { return false; }
    @Override public boolean isIgnoringBlockTriggers() { return true; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean canUsePortal(boolean passengers) { return false; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override protected void readAdditionalSaveData(CompoundTag t) {}
    @Override protected void addAdditionalSaveData(CompoundTag t) {}

    /** Длинный автобус: рамка захватывает его целиком при любом повороте. */
    @Override
    protected AABB makeBoundingBox() {
        double a = Math.toRadians(getYRot()), c = Math.abs(Math.cos(a)), sn = Math.abs(Math.sin(a)), w = wide() + 0.02, l = length() - 0.12, hx = w * c + l * sn, hz = w * sn + l * c;
        return new AABB(getX() - hx, getY(), getZ() - hz, getX() + hx, getY() + high() + 0.03, getZ() + hz);
    }

    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(0.6, 0.4, 0.6); }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) { return d < 200 * 200; }
}
