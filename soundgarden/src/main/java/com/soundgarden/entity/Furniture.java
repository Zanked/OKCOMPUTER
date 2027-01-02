package com.soundgarden.entity;

import net.minecraft.nbt.CompoundTag;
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

/** Большой инструмент на полу: сел или встал за него — и играешь. Музыкант смотрит туда же, куда yRot. */
public abstract class Furniture extends VehicleEntity {
    /** Ноги сидящего чуть ниже пола стула. */
    private static final double SEAT_DOWN = 0.0375;

    protected Furniture(EntityType<?> t, Level l) {
        super(t, l);
        blocksBuilding = true;
    }

    /** На чём здесь играют (Hit). */
    public abstract int inst();
    /** Сколько блоков от середины до музыканта. */
    protected abstract double seat();
    /** В какой стороне зал. */
    public float hall() { return getYRot(); }
    /** Играют сидя. */
    public boolean sits() { return true; }
    @Override public boolean shouldRiderSit() { return sits(); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) { super.defineSynchedData(b); }
    @Override protected void readAdditionalSaveData(CompoundTag t) {}
    @Override protected void addAdditionalSaveData(CompoundTag t) {}
    @Override protected abstract Item getDropItem();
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
        move.accept(e, getX() + Mth.sin(r) * seat(), getY() - (sits() ? SEAT_DOWN : 0), getZ() - Mth.cos(r) * seat());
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
        double w = Math.max(0, seat() - 0.55);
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
