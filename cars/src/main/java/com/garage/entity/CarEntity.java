package com.garage.entity;

import com.garage.Garage;
import com.garage.Kind;
import com.garage.client.ClientHooks;
import com.garage.item.CarItem;
import com.garage.item.Paint;
import com.garage.mixin.FloatAccessor;
import com.garage.net.Net;
import com.garage.radio.Radio;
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
import net.minecraft.world.item.DyeItem;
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
    public static final int DOOR_L = 1, DOOR_R = 2, TRUNK = 4, LIGHTS = 8, BRAKE = 16, HAND = 32, GAS = 64;
    /** Событие «рука тянется к магнитоле»: +16 — пассажир, младшие числа — куда. */
    public static final int TOUCH = 64;
    /** Место ног: x, y, z в осях машины. Сиденье низкое, голова помещается под крышу. */
    public static final double SEAT_X = 0.484, SEAT_Y = -0.24, SEAT_Z = -0.19;
    private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.FLOAT), YAW = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.FLOAT),
            PITCH = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.FLOAT), ROLL = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.FLOAT), STEER = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.FLOAT);
    /** Номер того, кто сидит справа; остальные места решает порядок посадки. */
    private static final EntityDataAccessor<Integer> RIGHT = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> PAINT = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> FLAGS = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BYTE);

    /** Без начального значения: нужен уже в конструкторе родителя. */
    private Kind kind;

    public Kind kind() {
        if (kind == null) kind = Kind.of(getType());
        return kind;
    }

    /** Место ног этой машины. */
    public double seatY() { return SEAT_Y + kind().oy; }
    public double seatZ() { return SEAT_Z + kind().oz; }

    // движение (клиент водителя)
    public double run, slip, fall;
    public float steer, steerO, roll, rollO;
    // рисунок (клиент)
    public float doorL, doorLO, doorR, doorRO, trunk, trunkO, spin, spinO, needle, needleO, rpm, rpmO;
    public Object engine;
    /** Рука у магнитолы: 0 — на месте, 1 — на кнопке; [0] — водитель, [1] — пассажир. */
    public final float[] reach = new float[2], reachO = new float[2];
    public final int[] spot = new int[2];
    private final int[] hold = new int[2];
    private int lerpSteps;
    private double lx, ly, lz;
    // сервер
    private int shutL, shutR, damageAt, lostDriver, looking, honked;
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
        b.define(SPEED, 0F).define(YAW, 0F).define(PITCH, 0F).define(ROLL, 0F).define(STEER, 0F).define(FLAGS, (byte) 0).define(RIGHT, -1).define(PAINT, (byte) kind().paint);
    }

    // ---------------------------------------------------------------- состояние
    public int paint() { return Paint.clamp(entityData.get(PAINT)); }
    public void paint(int id) { entityData.set(PAINT, (byte) Paint.clamp(id)); }
    public float speed() { return entityData.get(SPEED); }
    public float yaw() { return entityData.get(YAW); }
    public float steering() { return entityData.get(STEER); }
    public boolean flag(int f) { return (entityData.get(FLAGS) & f) != 0; }

    public void flag(int f, boolean on) {
        byte b = entityData.get(FLAGS), n = (byte) (on ? b | f : b & ~f);
        if (n != b) entityData.set(FLAGS, n);
    }

    @Nullable public Entity driver() {
        for (Entity e : getPassengers()) if (left(e) && e instanceof Player) return e;
        return null;
    }
    /** Игрой управляем сами, поэтому обычного «управляющего пассажира» нет. */
    @Nullable @Override public LivingEntity getControllingPassenger() { return null; }
    /** Слева — за рулём. */
    public boolean left(Entity p) { return p.getId() != entityData.get(RIGHT); }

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
        trunkO = trunk;
        spinO = spin;
        needleO = needle;
        rpmO = rpm;
        super.tick();
        if (level().isClientSide) client();
        else server();
    }

    private void client() {
        if (ClientHooks.drives(this)) {
            ClientHooks.drive(this);
            lerpSteps = 0;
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
            run = speed();
            slip = fall = 0;
            roll += (entityData.get(ROLL) - roll) * 0.4F;
            steer += (entityData.get(STEER) - steer) * 0.5F;
        }
        float v = speed();
        spin += v / (kind().wheels.r() / 32F);
        doorL = to(doorL, flag(DOOR_L), 0.12F, 0.16F);
        doorR = to(doorR, flag(DOOR_R), 0.12F, 0.16F);
        trunk = to(trunk, flag(TRUNK), 0.10F, 0.14F);
        for (int i = 0; i < 2; i++) {
            reachO[i] = reach[i];
            reach[i] = hold[i]-- > 0 ? Math.min(1, reach[i] + 0.25F) : Math.max(0, reach[i] - 0.17F);
            if (hold[i] < 0) hold[i] = 0;
        }
        needle += (Math.min(1F, Math.abs(v) / 1.45F) - needle) * 0.3F;
        ClientHooks.around(this);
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
        if (shutL > 0 && --shutL == 0) door(DOOR_L, false);
        if (shutR > 0 && --shutR == 0) door(DOOR_R, false);
        if (damage > 0 && tickCount - damageAt > 10) damage = Math.max(0, damage - 1);
        if (driver() == null) {
            if (speed() != 0 && ++lostDriver > 1) {
                entityData.set(SPEED, 0F);
                entityData.set(STEER, 0F);
                flag(BRAKE | HAND | GAS, false);
            }
            settle();
        } else lostDriver = 0;
        bump();
        if (tickCount % 10 == 0) for (Player p : level().players()) if (p instanceof ServerPlayer s && !s.isPassenger() && s.distanceToSqr(this) < 16 && CarSolid.onRoof(this, s)) ((FloatAccessor) s.connection).garage$floating(0);
        if (radio != null) radio.tick();
    }

    /** Без водителя машина стоит на земле и падает, если землю убрали. */
    private void settle() {
        if (tickCount % 4 != 0 && fall == 0) return;
        double top = Double.NaN;
        for (int i = -1; i <= 1; i += 2) for (int k = -1; k <= 1; k += 2) {
            Vec3 p = CarSolid.world(this, i * (kind().body.wide() - 0.25), 0, k * kind().wheels.base() / 2);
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
            if (Math.abs(p.x) > kind().body.wide() + 0.5 || p.z * Math.signum(v) < 0.6 || Math.abs(p.z) > kind().body.length() + 0.7 || p.y > 1.3 || p.y < -1.8) continue;
            double a = Math.toRadians(getYRot()), side = p.x < 0 ? -1 : 1, k = Math.min(1.1, Math.abs(v) * 0.9);
            e.setDeltaMovement(-Math.sin(a) * Math.signum(v) * k + Math.cos(a) * side * 0.28, 0.12 + 0.18 * k, Math.cos(a) * Math.signum(v) * k + Math.sin(a) * side * 0.28);
            e.hurtMarked = true;
            e.hasImpulse = true;
        }
    }

    // ---------------------------------------------------------------- водитель прислал новое место
    public void driven(ServerPlayer p, Net.Drive d) {
        if (driver() != p) return;
        if (!Double.isFinite(d.x()) || !Double.isFinite(d.y()) || !Double.isFinite(d.z()) || !Float.isFinite(d.yaw()) || !Float.isFinite(d.pitch()) || !Float.isFinite(d.roll()) || !Float.isFinite(d.speed()) || !Float.isFinite(d.steer())) return;
        if (distanceToSqr(d.x(), d.y(), d.z()) > 36) return;                   // так быстро машина не ездит
        setYRot(d.yaw());
        setXRot(Mth.clamp(d.pitch(), -50, 50));
        entityData.set(YAW, Mth.wrapDegrees(d.yaw()));
        entityData.set(PITCH, getXRot());
        entityData.set(ROLL, Mth.clamp(d.roll(), -30, 30));
        entityData.set(SPEED, Mth.clamp(d.speed(), -2, 2));
        entityData.set(STEER, Mth.clamp(d.steer(), -45, 45));
        flag(BRAKE, (d.flags() & BRAKE) != 0);
        flag(HAND, (d.flags() & HAND) != 0);
        flag(GAS, (d.flags() & GAS) != 0);
        setPos(d.x(), d.y(), d.z());
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        if (ClientHooks.drives(this)) {
            if (distanceToSqr(x, y, z) > 100) setPos(x, y, z);                 // сервер перенёс (команда, портал)
            return;
        }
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
        if (flag(which) == open) return;
        flag(which, open);
        play(open ? Garage.DOOR_OPEN.get() : Garage.DOOR_CLOSE.get(), which == DOOR_L ? 1.0 : -1.0, 0, 0.8F, 0.96F + random.nextFloat() * 0.08F);
    }

    /** Дверь открылась и сама закроется. */
    private void swing(int which) {
        door(which, true);
        if (which == DOOR_L) shutL = 15;
        else shutR = 15;
    }

    @Override
    public InteractionResult interact(Player p, InteractionHand hand) {
        if (p.isPassenger() || p.isSpectator()) return InteractionResult.PASS;
        Vec3 at = CarSolid.aim(this, p.getEyePosition(), p.getLookAngle(), p.entityInteractionRange() + 1);
        if (at == null) return InteractionResult.PASS;
        if (hand == InteractionHand.OFF_HAND) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (p.getItemInHand(hand).getItem() instanceof DyeItem dye && Paint.has(dye.getDyeColor().getId()) && dye.getDyeColor().getId() != paint()) {      // краситель перекрашивает машину
            paint(dye.getDyeColor().getId());
            p.getItemInHand(hand).consume(1, p);
            play(SoundEvents.DYE_USE, at.x, at.z, 1F, 1F);
            return InteractionResult.CONSUME;
        }
        if (at.z < kind().trunkFrom) {                                                    // задняя часть — багажник
            openTrunk(p);
            return InteractionResult.CONSUME;
        }
        int which = at.x > 0 ? DOOR_L : DOOR_R;
        if (p.isSecondaryUseActive()) {
            boolean open = !flag(which);
            door(which, open);
            if (which == DOOR_L) shutL = 0;
            else shutR = 0;
            return InteractionResult.CONSUME;
        }
        if (getPassengers().size() >= 2) {
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.garage.full"), true);
            return InteractionResult.CONSUME;
        }
        boolean right = which == DOOR_R;                                       // в какую дверь зашёл, там и сел; занято — рядом
        for (Entity e : getPassengers()) right = left(e);
        entityData.set(RIGHT, right ? p.getId() : getPassengers().isEmpty() ? -1 : entityData.get(RIGHT));
        if (p.startRiding(this)) {
            swing(right ? DOOR_R : DOOR_L);
            if (!right) play(Garage.START.get(), 0, 2, 0.9F, 1F);
        }
        return InteractionResult.CONSUME;
    }

    private void openTrunk(Player p) {
        if (Math.abs(speed()) > 0.05F) return;
        p.openMenu(new SimpleMenuProvider((id, inv, who) -> new TrunkMenu(id, inv, items), net.minecraft.network.chat.Component.translatable("container.garage.trunk")));
    }

    /** Содержимое багажника; крышка поднята, пока кто-то смотрит. */
    private final class Trunk extends SimpleContainer {
        Trunk() { super(27); }
        @Override public boolean stillValid(Player p) { return !isRemoved() && p.distanceToSqr(CarEntity.this) < 36 && Math.abs(speed()) < 0.05F; }
        @Override public void startOpen(Player p) {
            if (p.isSpectator() || level().isClientSide) return;
            if (looking++ == 0) {
                flag(TRUNK, true);
                play(Garage.TRUNK_OPEN.get(), 0, 0.2 - kind().body.length(), 0.8F, 1F);
            }
        }
        @Override public void stopOpen(Player p) {
            if (p.isSpectator() || level().isClientSide) return;
            if (looking > 0 && --looking == 0) {
                flag(TRUNK, false);
                play(Garage.TRUNK_CLOSE.get(), 0, 0.2 - kind().body.length(), 0.9F, 1F);
            }
        }
    }

    public Container trunkItems() { return items; }

    @Override protected boolean canAddPassenger(Entity e) { return e instanceof Player && getPassengers().size() < 2; }

    @Override
    protected void removePassenger(Entity e) {
        boolean was = left(e);
        super.removePassenger(e);
        if (level().isClientSide || isRemoved()) return;
        if (!was) entityData.set(RIGHT, -1);
        swing(was ? DOOR_L : DOOR_R);
    }

    @Override
    protected void positionRider(Entity e, MoveFunction move) {
        if (!hasPassenger(e)) return;
        Vec3 p = CarSolid.world(this, left(e) ? SEAT_X : -SEAT_X, seatY(), seatZ());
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
        double[] sides = getPassengers().contains(e) && !left(e) ? new double[]{-1, 1} : new double[]{1, -1};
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
        if (isInvulnerableTo(src) || isRemoved() || level().isClientSide) return false;
        if (src.getEntity() != null && hasPassenger(src.getEntity())) return false;
        boolean creative = src.getEntity() instanceof Player p && p.getAbilities().instabuild;
        if (!creative && !(src.getEntity() instanceof Player)) return false;    // мобы и взрывы машину не трогают
        damage += Math.min(amount, 6) * 6;
        damageAt = tickCount;
        play(Garage.CRASH.get(), 0, 0, 0.35F, 1.3F);
        if (creative || damage > 60) {
            ejectPassengers();
            Containers.dropContents(level(), blockPosition(), items);
            if (!creative) spawnAtLocation(CarItem.of(kind(), paint()));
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
        if (radio != null) t.put("Radio", radio.save());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag t) {
        NonNullList<ItemStack> l = NonNullList.withSize(27, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(t, l, registryAccess());
        for (int i = 0; i < 27; i++) items.setItem(i, l.get(i));
        flag(LIGHTS, t.getBoolean("Lights"));
        if (t.contains("Paint")) paint(t.getByte("Paint"));
        if (t.contains("Radio")) radio().load(t.getCompound("Radio"));
        float y = Mth.wrapDegrees(getYRot());
        entityData.set(YAW, y);
        setYRot(y);
        setPos(getX(), getY(), getZ());
    }
}
