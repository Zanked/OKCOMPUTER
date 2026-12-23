package com.zanked.dancearcade.entity;

import com.zanked.dancearcade.DanceArcadeMod;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class SoapBubbleEntity extends Entity {
    private static final EntityDataAccessor<Float> DATA_SIZE = SynchedEntityData.defineId(SoapBubbleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_TINT = SynchedEntityData.defineId(SoapBubbleEntity.class, EntityDataSerializers.INT);

    private static final DustParticleOptions[] POP_DUST = {
            new DustParticleOptions(new Vector3f(1.00f, 0.72f, 0.90f), 0.75f),
            new DustParticleOptions(new Vector3f(0.55f, 0.96f, 0.88f), 0.75f),
            new DustParticleOptions(new Vector3f(1.00f, 0.92f, 0.56f), 0.75f),
            new DustParticleOptions(new Vector3f(0.62f, 0.86f, 1.00f), 0.75f)
    };

    private int age = 0;
    private int maxAge = 85;
    private float driftSeed = 0f;

    public SoapBubbleEntity(EntityType<? extends SoapBubbleEntity> type, Level level) {
        super(type, level);
        this.noPhysics = false;
        this.driftSeed = level.random.nextFloat() * 6.283f;
        this.maxAge = 65 + level.random.nextInt(45);
    }

    public static SoapBubbleEntity create(Level level, Vec3 pos, Vec3 velocity, float size, int tint) {
        SoapBubbleEntity bubble = new SoapBubbleEntity(DanceArcadeMod.SOAP_BUBBLE.get(), level);
        bubble.setPos(pos.x, pos.y, pos.z);
        bubble.setDeltaMovement(velocity);
        bubble.setBubbleSize(size);
        bubble.setBubbleTint(tint);
        return bubble;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_SIZE, 0.24f);
        builder.define(DATA_TINT, 0);
    }

    public float getBubbleSize() {
        return this.entityData.get(DATA_SIZE);
    }

    public void setBubbleSize(float size) {
        this.entityData.set(DATA_SIZE, Mth.clamp(size, 0.12f, 0.42f));
    }

    public int getBubbleTint() {
        return this.entityData.get(DATA_TINT);
    }

    public void setBubbleTint(int tint) {
        this.entityData.set(DATA_TINT, Math.floorMod(tint, 4));
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide && !this.isRemoved()) {
            popBubble();
        }
        return true;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!this.level().isClientSide && !this.isRemoved()) {
            popBubble();
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide);
    }

    @Override
    public void playerTouch(Player player) {
        if (!this.level().isClientSide && this.age > 10 && !this.isRemoved()) {
            popBubble();
        }
    }

    @Override
    public void tick() {
        super.tick();
        this.age++;

        Vec3 vel = this.getDeltaMovement();
        float t = this.age * 0.14f + this.driftSeed;
        double wx = Mth.sin(t) * 0.0045;
        double wz = Mth.cos(t * 0.85f) * 0.0045;
        // Soft buoyant upward drift with gentle air drag
        Vec3 nextVel = new Vec3(
                vel.x * 0.93 + wx,
                Mth.lerp(0.10, vel.y, 0.032 + Mth.sin(t * 1.2f) * 0.008),
                vel.z * 0.93 + wz
        );
        this.setDeltaMovement(nextVel);
        this.move(MoverType.SELF, nextVel);

        if (!this.level().isClientSide) {
            if (this.horizontalCollision || this.verticalCollision || this.age >= this.maxAge || this.isInWater()) {
                popBubble();
            }
        }
    }

    public void popBubble() {
        if (this.isRemoved()) return;
        if (this.level() instanceof ServerLevel sl) {
            int tint = getBubbleTint();
            sl.sendParticles(ParticleTypes.BUBBLE_POP, this.getX(), this.getY() + 0.14, this.getZ(), 2, 0.06, 0.06, 0.06, 0.02);
            sl.sendParticles(POP_DUST[Math.floorMod(tint, POP_DUST.length)], this.getX(), this.getY() + 0.14, this.getZ(), 4, 0.09, 0.09, 0.09, 0.02);
            sl.playSound(null, this.getX(), this.getY(), this.getZ(), DanceArcadeMod.BUBBLE_POP.get(), SoundSource.PLAYERS, 0.42f, 0.90f + this.random.nextFloat() * 0.35f);
        }
        this.discard();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.age = tag.getInt("Age");
        this.maxAge = tag.contains("MaxAge") ? tag.getInt("MaxAge") : 85;
        if (tag.contains("Size")) setBubbleSize(tag.getFloat("Size"));
        setBubbleTint(tag.getInt("Tint"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Age", this.age);
        tag.putInt("MaxAge", this.maxAge);
        tag.putFloat("Size", getBubbleSize());
        tag.putInt("Tint", getBubbleTint());
    }
}
