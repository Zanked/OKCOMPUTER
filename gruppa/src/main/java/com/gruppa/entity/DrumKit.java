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
    /** Где сидит ударник: назад от середины и вниз (ноги ниже пола стула). */
    public static final double SEAT_BACK = 0.6375, SEAT_DOWN = 0.0375;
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
    }

    public int color() { return Mth.clamp(entityData.get(COLOR), 0, 2); }
    public void setColor(int c) { entityData.set(COLOR, c); }

    @Override protected void readAdditionalSaveData(CompoundTag t) { setColor(t.getInt("color")); }
    @Override protected void addAdditionalSaveData(CompoundTag t) { t.putInt("color", color()); }
    @Override protected Item getDropItem() { return Gruppa.KITS.get(color()).get(); }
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
        move.accept(e, getX() + Mth.sin(r) * SEAT_BACK, getY() - SEAT_DOWN, getZ() - Mth.cos(r) * SEAT_BACK);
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
        for (double[] o : new double[][]{{0, 1.45}, {0.9, 1.3}, {-0.9, 1.3}, {1.4, 0}, {-1.4, 0}, {0, -1.6}}) {
            double x = getX() + Mth.sin(r) * o[1] + Mth.cos(r) * o[0], z = getZ() - Mth.cos(r) * o[1] + Mth.sin(r) * o[0];
            for (double y : new double[]{0.02, 0.6, 1.02, -0.5, -1}) {
                Vec3 v = new Vec3(x, getY() + y, z);
                if (level().noCollision(e, e.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(v))) return v;
            }
        }
        return new Vec3(getX(), getY() + 1.15, getZ());
    }
}
