package com.gruppa.entity;

import com.gruppa.Gruppa;
import com.gruppa.music.Hit;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Барабанная установка: сел — и играешь. Лицом (yRot) смотрит в зал, ударник сидит сзади. */
public class DrumKit extends VehicleEntity {
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(DrumKit.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SOUND = SynchedEntityData.defineId(DrumKit.class, EntityDataSerializers.INT);
    /** Ноги ударника чуть ниже пола стула. */
    private static final double SEAT_DOWN = 0.0375;
    /** Когда по чему били (мс, только у клиента): от этого качаются тарелки. */
    public final long[] struck = new long[Hit.DRUM_KINDS];

    public DrumKit(EntityType<?> t, Level l) {
        super(t, l);
        blocksBuilding = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(COLOR, 0);
        b.define(SOUND, 0);
    }

    public int color() { return Mth.clamp(entityData.get(COLOR), 0, 2); }
    public void setColor(int c) { entityData.set(COLOR, c); }
    public boolean big() { return getType() == Gruppa.DRUM_KIT_BIG.get(); }
    /** 0 — звук сам под песню, 1 — плотный, 2 — сырой. */
    public int sound() { return Mth.clamp(entityData.get(SOUND), 0, 2); }
    public void nextSound() { entityData.set(SOUND, (sound() + 1) % 3); }
    /** Сколько блоков от середины до стула. */
    private double seat() { return big() ? 0.7156 : 0.6375; }

    /** Чем на маленькой установке заменить то, чего на ней нет. */
    public static int fit(int kind) {
        return switch (kind) {
            case Hit.KICK2 -> Hit.KICK;
            case Hit.CRASH2, Hit.CHINA, Hit.SPLASH -> Hit.CRASH;
            case Hit.TOM4 -> Hit.TOM3;
            default -> kind;
        };
    }

    @Override protected void readAdditionalSaveData(CompoundTag t) {
        setColor(t.getInt("color"));
        entityData.set(SOUND, t.getInt("sound"));
    }
    @Override protected void addAdditionalSaveData(CompoundTag t) {
        t.putInt("color", color());
        t.putInt("sound", sound());
    }
    @Override protected Item getDropItem() { return Gruppa.KITS.get(color() + (big() ? 3 : 0)).get(); }
    @Override public ItemStack getPickResult() { return new ItemStack(getDropItem()); }
    @Override protected Entity.MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override protected double getDefaultGravity() { return 0.04; }
    @Override public boolean isPickable() { return !isRemoved(); }
    @Override public boolean canBeCollidedWith() { return true; }
    @Override public boolean isPushable() { return false; }
    @Override public void push(Entity e) {}
    @Override protected boolean canAddPassenger(Entity e) { return getPassengers().isEmpty() && (e instanceof Player || e instanceof Person); }

    @Override
    public void tick() {
        if (getHurtTime() > 0) setHurtTime(getHurtTime() - 1);
        if (getDamage() > 0) setDamage(getDamage() - 1);
        super.tick();
        if (level().isClientSide) return;
        applyGravity();
        if (!onGround() || getDeltaMovement().horizontalDistanceSqr() > 1e-5 || (tickCount + getId()) % 20 == 0) {
            move(MoverType.SELF, new Vec3(0, getDeltaMovement().y, 0));
            setDeltaMovement(0, onGround() ? 0 : getDeltaMovement().y * 0.98, 0);
        } else setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public InteractionResult interact(Player p, InteractionHand hand) {
        Entity in = getFirstPassenger();
        if (p.isSecondaryUseActive()) {
            if (!(in instanceof Person)) return InteractionResult.PASS;
            if (!level().isClientSide) ((Person) in).standUp();            // присел и нажал — музыкант встаёт
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (in != null) return InteractionResult.PASS;
        if (!level().isClientSide) return p.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
        return InteractionResult.SUCCESS;
    }

    // ---------------------------------------------------------------- посадка
    @Override
    protected void positionRider(Entity e, Entity.MoveFunction move) {
        if (!hasPassenger(e)) return;
        float r = getYRot() * Mth.DEG_TO_RAD;
        move.accept(e, getX() + Mth.sin(r) * seat(), getY() - SEAT_DOWN, getZ() - Mth.cos(r) * seat());
        if (e instanceof Person p) {
            p.setYRot(getYRot());
            p.setYBodyRot(getYRot());
            p.setYHeadRot(getYRot());
        } else clamp(e);
    }

    /** Тело смотрит на барабаны, головой можно вертеть. */
    private void clamp(Entity e) {
        e.setYBodyRot(getYRot());
        float d = Mth.wrapDegrees(e.getYRot() - getYRot()), k = Mth.clamp(d, -110, 110);
        e.yRotO += k - d;
        e.setYRot(e.getYRot() + k - d);
        e.setYHeadRot(e.getYRot());
    }

    @Override public void onPassengerTurned(Entity e) { clamp(e); }

    @Override
    protected void addPassenger(Entity e) {
        super.addPassenger(e);
        if (e instanceof Player) {
            e.setYRot(getYRot());
            e.setXRot(12);
        }
    }

    /** Встаёт за стулом, а не в барабаны. */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity e) {
        float r = getYRot() * Mth.DEG_TO_RAD;
        double w = big() ? 0.35 : 0;
        for (double[] o : new double[][]{{0, 1.45 + w}, {0.9, 1.3 + w}, {-0.9, 1.3 + w}, {1.4 + w, 0}, {-1.4 - w, 0}, {0, -1.6 - w}}) {
            double x = getX() + Mth.sin(r) * o[1] + Mth.cos(r) * o[0], z = getZ() - Mth.cos(r) * o[1] + Mth.sin(r) * o[0];
            for (double y : new double[]{0.02, 0.6, 1.02, -0.5, -1}) {
                Vec3 v = new Vec3(x, getY() + y, z);
                if (level().noCollision(e, e.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(v))) return v;
            }
        }
        return new Vec3(getX(), getY() + 1.15, getZ());
    }
}
