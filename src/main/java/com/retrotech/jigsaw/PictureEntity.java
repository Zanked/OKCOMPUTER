package com.retrotech.jigsaw;

import com.retrotech.registry.ModEntities;
import com.retrotech.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Собранный пазл на стене: 3 x 2 блока, где тесно — в один блок; присев, правой кнопкой — другой размер. */
public class PictureEntity extends HangingEntity {
    /** Сколько блоков занимает: обычный, большой, маленький. */
    private static final int[][] WALL = {{3, 2}, {6, 4}, {1, 1}};
    private static final EntityDataAccessor<String> PIC = SynchedEntityData.defineId(PictureEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> TITLE = SynchedEntityData.defineId(PictureEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> SIZE = SynchedEntityData.defineId(PictureEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> SEED = SynchedEntityData.defineId(PictureEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> SCALE = SynchedEntityData.defineId(PictureEntity.class, EntityDataSerializers.INT);
    private Picture cached;

    public PictureEntity(EntityType<? extends PictureEntity> type, Level level) {
        super(type, level);
    }

    /** Повесить самым крупным из обычных размеров, который помещается; null — не помещается никак. */
    static PictureEntity place(Level level, BlockPos pos, Direction d, Picture p) {
        for (int k : new int[] {0, 2}) {
            PictureEntity e = new PictureEntity(ModEntities.PICTURE.get(), level);
            e.pos = pos;
            e.entityData.set(PIC, p.pic());
            e.entityData.set(TITLE, p.title());
            e.entityData.set(SIZE, p.size());
            e.entityData.set(SEED, p.seed());
            e.entityData.set(SCALE, k);
            e.setDirection(d);
            if (e.survives()) return e;
        }
        return null;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(PIC, Picture.NONE.pic());
        b.define(TITLE, "");
        b.define(SIZE, 2);
        b.define(SEED, 1L);
        b.define(SCALE, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        cached = null;
        if (SCALE.equals(key) && pos != null) recalculateBoundingBox();
    }

    public Picture picture() {
        if (cached == null) cached = new Picture(entityData.get(PIC), entityData.get(TITLE), entityData.get(SIZE), entityData.get(SEED)).safe();
        return cached;
    }

    private int[] wall() {
        return WALL[Math.floorMod(entityData.get(SCALE), WALL.length)];
    }

    /** Ширина картинки в блоках; высота — две трети от неё. */
    public float wide() {
        return wall()[0];
    }

    public Direction side() {
        return direction;
    }

    @Override
    protected AABB calculateBoundingBox(BlockPos at, Direction d) {
        int[] s = wall();
        Vec3 c = Vec3.atCenterOf(at).relative(d, -0.46875).relative(d.getCounterClockWise(), s[0] % 2 == 0 ? 0.5 : 0).relative(Direction.UP, s[1] % 2 == 0 ? 0.5 : 0);
        boolean x = d.getAxis() == Direction.Axis.X;
        return AABB.ofSize(c, x ? 0.0625 : s[0], s[1] == 1 ? 0.6875 : s[1], x ? s[0] : 0.0625);
    }

    @Override
    public InteractionResult interact(Player who, InteractionHand hand) {
        if (!who.isSecondaryUseActive() || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (!who.mayBuild()) return InteractionResult.PASS;
        int was = entityData.get(SCALE);
        for (int k = 1; k < WALL.length; k++) {
            entityData.set(SCALE, (was + k) % WALL.length);
            recalculateBoundingBox();
            if (survives()) {
                playSound(SoundEvents.PAINTING_PLACE, 1, 1.2F);
                return InteractionResult.CONSUME;
            }
        }
        entityData.set(SCALE, was);
        recalculateBoundingBox();
        return InteractionResult.CONSUME;
    }

    private ItemStack stack() {
        return PictureItem.of(ModItems.PICTURE.get(), picture());
    }

    @Override
    public void dropItem(Entity by) {
        if (!level().getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) return;
        playSound(SoundEvents.PAINTING_BREAK, 1, 1);
        if (by instanceof Player p && p.hasInfiniteMaterials()) return;
        spawnAtLocation(stack());
    }

    @Override
    public void playPlacementSound() {
        playSound(SoundEvents.PAINTING_PLACE, 1, 1);
    }

    @Override
    public ItemStack getPickResult() {
        return stack();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("Pic", entityData.get(PIC));
        tag.putString("Title", entityData.get(TITLE));
        tag.putInt("Size", entityData.get(SIZE));
        tag.putLong("Seed", entityData.get(SEED));
        tag.putByte("Scale", (byte) (int) entityData.get(SCALE));
        tag.putByte("Facing", (byte) direction.get2DDataValue());
        super.addAdditionalSaveData(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(PIC, tag.getString("Pic"));
        entityData.set(TITLE, tag.getString("Title"));
        entityData.set(SIZE, tag.getInt("Size"));
        entityData.set(SEED, tag.getLong("Seed"));
        entityData.set(SCALE, (int) tag.getByte("Scale"));
        direction = Direction.from2DDataValue(tag.getByte("Facing"));
        super.readAdditionalSaveData(tag);
        setDirection(direction);
    }

    // как у обычной картины: стоит на месте, поэтому позицию берём из блока, а не из сетевых поправок
    @Override
    public void moveTo(double x, double y, double z, float yaw, float pitch) {
        setPos(x, y, z);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        setPos(x, y, z);
    }

    @Override
    public Vec3 trackingPosition() {
        return Vec3.atLowerCornerOf(pos);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket(ServerEntity e) {
        return new ClientboundAddEntityPacket(this, direction.get3DDataValue(), getPos());
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket p) {
        super.recreateFromPacket(p);
        setDirection(Direction.from3DDataValue(p.getData()));
    }
}
