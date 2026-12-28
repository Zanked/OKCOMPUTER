package com.retrotech.entity;

import com.retrotech.delivery.Deliveries;
import com.retrotech.delivery.Order;
import com.retrotech.delivery.Parcels;
import com.retrotech.registry.ModEntities;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * Курьер — котик на самокате. Появляется в 10–16 блоках от заказчика, едет к нему, спрыгивает и протягивает коробку
 * (ПКМ — забрать). Не сохраняется вместе с миром и неуязвим; если застрял, не может дойти или ждёт слишком долго —
 * оставляет посылку у компьютера. Только заказчик может забрать коробку.
 */
public class CourierCat extends PathfinderMob {
    public static final int RIDING = 0, HOLDING = 1, LEAVING = 2;
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(CourierCat.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(CourierCat.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> TIPPED = SynchedEntityData.defineId(CourierCat.class, EntityDataSerializers.BOOLEAN);
    private static final int MAX_LIFE = 20 * 75, MAX_HOLD = 20 * 25;

    private int orderId = -1;
    private UUID owner;
    private boolean express;
    private int life, hold, leave, stuck;
    private double lastDist = Double.MAX_VALUE, startDist = 1;
    private Vec3 away;
    /** Клиент: 0 — на самокате, 1 — стоит рядом и держит коробку (плавно). */
    private float dismount, dismountO;

    public CourierCat(EntityType<? extends CourierCat> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setInvulnerable(true);
        if (getNavigation() instanceof GroundPathNavigation nav) nav.setCanOpenDoors(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, RIDING);
        builder.define(LOOK, 0);
        builder.define(TIPPED, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new OpenDoorGoal(this, true));
    }

    /** Внешность: магазин (цвет самоката, кепки, сумки) и окрас котика. */
    public int shop() {
        return entityData.get(LOOK) & 3;
    }

    public int fur() {
        return (entityData.get(LOOK) >> 2) & 3;
    }

    public int state() {
        return entityData.get(STATE);
    }

    public boolean tipped() {
        return entityData.get(TIPPED);
    }

    public void setTipped() {
        entityData.set(TIPPED, true);
    }

    public float dismount(float pt) {
        return Mth.lerp(pt, dismountO, dismount);
    }

    // ------------------------------------------------------------------ spawning
    /** Ищет место в 10–16 блоках от игрока, откуда есть путь до него. null — подходящего места нет. */
    public static CourierCat spawnFor(ServerPlayer player, Order order) {
        ServerLevel level = player.serverLevel();
        CourierCat cat = ModEntities.COURIER.get().create(level);
        if (cat == null) return null;
        cat.orderId = order.id;
        cat.owner = order.owner;
        cat.express = order.express;
        cat.entityData.set(LOOK, order.shop | order.fur << 2);
        cat.entityData.set(TIPPED, order.tip >= 0);
        cat.setCustomName(Deliveries.courierName(order).copy().withStyle(order.shop == Order.TOOLS ? ChatFormatting.DARK_AQUA : order.shop == Order.GAMES ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.RED));
        cat.setCustomNameVisible(true);
        var rnd = player.getRandom();
        for (int attempt = 0; attempt < 14; attempt++) {
            double a = rnd.nextDouble() * Math.PI * 2, r = 10 + rnd.nextDouble() * 6;
            int x = Mth.floor(player.getX() + Math.cos(a) * r), z = Mth.floor(player.getZ() + Math.sin(a) * r);
            BlockPos spot = null;
            for (int dy = 3; dy >= -5 && spot == null; dy--) {
                BlockPos p = new BlockPos(x, Mth.floor(player.getY()) + dy, z);
                if (standable(level, p)) spot = p;
            }
            if (spot == null) continue;
            cat.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, (float) Math.toDegrees(-a) + 90, 0);
            cat.setOnGround(true);   // иначе навигация считает, что путь строить рано
            Path path = cat.getNavigation().createPath(player, 1);
            if (path == null || !path.canReach()) continue;
            cat.startDist = Math.max(1, cat.distanceTo(player));
            level.addFreshEntity(cat);
            level.sendParticles(ParticleTypes.POOF, cat.getX(), cat.getY() + 0.4, cat.getZ(), 10, 0.25, 0.2, 0.25, 0.02);
            level.playSound(null, cat.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.NEUTRAL, 0.8F, 1.8F);
            return cat;
        }
        return null;
    }

    private static boolean standable(ServerLevel level, BlockPos p) {
        if (!level.isLoaded(p)) return false;
        BlockPos below = p.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
                && level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getFluidState(p).isEmpty()
                && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty();
    }

    // ------------------------------------------------------------------ behaviour
    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            dismountO = dismount;
            float target = state() == HOLDING ? 1 : 0;
            dismount += Mth.clamp(target - dismount, -0.16F, 0.16F);
            if (tipped() && tickCount % 25 == 0) {
                level().addParticle(ParticleTypes.HEART, getX(), getY() + getBbHeight() + 0.2, getZ(), 0, 0.05, 0);
            }
            return;
        }
        if (orderId < 0 || owner == null) { discard(); return; }   // осиротевший котик (например, после /summon)
        ServerLevel level = (ServerLevel) level();
        Deliveries deliveries = Deliveries.get(level.getServer());
        if (state() == LEAVING) {
            leaveTick(level);
            return;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        if (player == null) {                    // игрок вышел из игры: заказ подождёт его и приедет снова
            deliveries.onOwnerGone(orderId);
            vanish(level);
            return;
        }
        if (player.level() != level || !player.isAlive() || ++life > MAX_LIFE || getY() < level.getMinBuildHeight()) {
            fail(level, deliveries);
            return;
        }
        double d = distanceTo(player);
        if (state() == RIDING) {
            if (d < 2.3 && hasLineOfSight(player)) {
                entityData.set(STATE, HOLDING);
                getNavigation().stop();
                hold = 0;
                level.playSound(null, blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.NEUTRAL, 0.8F, 2.0F);
                level.playSound(null, blockPosition(), SoundEvents.CAT_AMBIENT, SoundSource.NEUTRAL, 0.8F, 1.25F);
                deliveries.onArrived(level.getServer(), orderId);
                return;
            }
            if (tickCount % 10 == 0) getNavigation().moveTo(player, express ? 1.8 : 1.35);
            if (tickCount % 40 == 0) {   // застрял: за 8 секунд не стал ближе
                stuck = d > lastDist - 0.75 ? stuck + 1 : 0;
                lastDist = d;
                if (stuck >= 4) {
                    fail(level, deliveries);
                    return;
                }
                deliveries.onProgress(orderId, (float) Mth.clamp(1 - d / startDist, 0.05, 0.95));
            }
        } else {
            getNavigation().stop();
            faceTo(player);
            if (d > 4.5) {
                entityData.set(STATE, RIDING);
            } else if (++hold > MAX_HOLD) {
                handOver(level, player, deliveries);   // игрок не забрал — кладём прямо в инвентарь
            } else if (hold % 60 == 20) {
                level.playSound(null, blockPosition(), SoundEvents.CAT_AMBIENT, SoundSource.NEUTRAL, 0.6F, 1.35F);
            }
        }
    }

    private void faceTo(Entity e) {
        double dx = e.getX() - getX(), dz = e.getZ() - getZ();
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90F;
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
        getLookControl().setLookAt(e, 30, 30);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || state() == LEAVING) return InteractionResult.PASS;
        if (!player.getUUID().equals(owner)) {
            Order o = Deliveries.get(sp.server).get(orderId);
            sp.displayClientMessage(Component.translatable("msg.retrotech.courier.notyou", o != null ? o.ownerName : "?"), true);
            level().playSound(null, blockPosition(), SoundEvents.CAT_AMBIENT, SoundSource.NEUTRAL, 0.6F, 0.9F);
            return InteractionResult.CONSUME;
        }
        if (state() != HOLDING) return InteractionResult.PASS;
        handOver((ServerLevel) level(), sp, Deliveries.get(sp.server));
        return InteractionResult.CONSUME;
    }

    private void handOver(ServerLevel level, ServerPlayer player, Deliveries deliveries) {
        Order o = deliveries.get(orderId);
        if (o != null) Parcels.give(player, Parcels.make(o));
        deliveries.onHanded(level.getServer(), orderId);
        entityData.set(STATE, LEAVING);
        leave = 0;
        level.playSound(null, blockPosition(), SoundEvents.CAT_PURREOW, SoundSource.NEUTRAL, 0.9F, 1.2F);
        level.playSound(null, blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.6F, 1.4F);
        level.sendParticles(tipped() ? ParticleTypes.HEART : ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 1.0, getZ(), tipped() ? 5 : 6, 0.35, 0.25, 0.35, 0);
        player.displayClientMessage(Component.translatable(tipped() ? "msg.retrotech.courier.thanks" : "msg.retrotech.courier.bye"), true);
        Vec3 from = player.position(), dir = position().subtract(from);
        if (dir.lengthSqr() < 0.01) dir = new Vec3(1, 0, 0);
        away = position().add(dir.normalize().scale(14));
    }

    private void leaveTick(ServerLevel level) {
        if (++leave == 8 && away != null) getNavigation().moveTo(away.x, away.y, away.z, 1.5);
        if (leave > 70 || (leave > 20 && getNavigation().isDone())) vanish(level);
    }

    private void fail(ServerLevel level, Deliveries deliveries) {
        deliveries.onFailed(level.getServer(), orderId);
        vanish(level);
    }

    private void vanish(ServerLevel level) {
        level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.4, getZ(), 12, 0.25, 0.25, 0.25, 0.02);
        discard();
    }

    // ------------------------------------------------------------------ a courier, not a pet
    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {}

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
