package com.retrotech.block;

import com.retrotech.delivery.Parcels;
import com.retrotech.registry.ModBlockEntities;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Содержимое посылки и ход открытия. Таймлайн (в тиках от начала): 0–8 коробка подпрыгивает, 8–16 створки раскрываются
 * и вылетает конфетти, с 14-го каждые 5 тиков выпрыгивает товар, потом коробка складывается и исчезает.
 * Клиент знает только начало и число товаров — анимацию он считает сам, без лишних пакетов.
 */
public class ParcelBlockEntity extends BlockEntity {
    public static final int SHAKE = 8, FIRST_POP = 14, POP_EVERY = 5, FOLD = 10;
    private final NonNullList<ItemStack> items = NonNullList.withSize(Parcels.SLOTS, ItemStack.EMPTY);
    private UUID owner;
    private String ownerName = "";
    private boolean gift;
    private long openedAt = -1;
    private int count;

    public ParcelBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PARCEL.get(), pos, state);
    }

    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    public boolean gift() {
        return gift;
    }

    public long openedAt() {
        return openedAt;
    }

    public int count() {
        return count;
    }

    public static int end(int count) {
        return FIRST_POP + POP_EVERY * Math.max(0, count - 1) + FOLD + 6;
    }

    // ------------------------------------------------------------------ opening
    public void open(BlockState state) {
        if (level == null || openedAt >= 0) return;
        count = 0;
        for (ItemStack s : items) if (!s.isEmpty()) count++;
        openedAt = level.getGameTime();
        level.setBlock(worldPosition, state.setValue(ParcelBlock.OPEN, true), Block.UPDATE_ALL);
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        level.playSound(null, worldPosition, SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.BLOCKS, 0.7F, 1.4F);
    }

    public void tick(Level level, BlockPos pos, BlockState state) {
        if (openedAt < 0) return;
        long t = level.getGameTime() - openedAt;
        if (level.isClientSide) {
            clientEffects(level, pos, t);
            return;
        }
        if (t == SHAKE) {
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, 1.2F);
            level.playSound(null, pos, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.6F, 1.5F);
        }
        if (t >= FIRST_POP && (t - FIRST_POP) % POP_EVERY == 0) pop(level, pos, (int) (t - FIRST_POP) / POP_EVERY);
        if (t >= end(count)) {
            ((ServerLevel) level).sendParticles(ParticleTypes.POOF, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 8, 0.2, 0.1, 0.2, 0.01);
            level.playSound(null, pos, SoundEvents.WOOL_BREAK, SoundSource.BLOCKS, 0.7F, 1.3F);
            level.removeBlock(pos, false);
        }
    }

    /** Следующий товар выпрыгивает из коробки в сторону получателя. */
    private void pop(Level level, BlockPos pos, int index) {
        ItemStack next = ItemStack.EMPTY;
        for (int i = 0; i < items.size() && next.isEmpty(); i++) {
            if (!items.get(i).isEmpty()) {
                next = items.get(i);
                items.set(i, ItemStack.EMPTY);
            }
        }
        if (next.isEmpty()) return;
        setChanged();
        Vec3 c = Vec3.atBottomCenterOf(pos).add(0, 0.55, 0);
        Player to = owner != null ? level.getPlayerByUUID(owner) : level.getNearestPlayer(c.x, c.y, c.z, 8, false);
        Vec3 v = new Vec3((level.random.nextDouble() - 0.5) * 0.12, 0.34, (level.random.nextDouble() - 0.5) * 0.12);
        if (to != null && to.distanceToSqr(c) < 64) {
            Vec3 dir = to.position().subtract(c).multiply(1, 0, 1);
            if (dir.lengthSqr() > 0.01) v = v.add(dir.normalize().scale(Math.min(0.22, dir.length() * 0.05)));
        }
        ItemEntity e = new ItemEntity(level, c.x, c.y, c.z, next, v.x, v.y, v.z);
        e.setPickUpDelay(8);
        if (owner != null) e.setTarget(owner);
        level.addFreshEntity(e);
        level.playSound(null, pos, SoundEvents.CHICKEN_EGG, SoundSource.BLOCKS, 0.5F, 1.6F + 0.1F * (index % 4));
    }

    private static final float[][] CONFETTI = {{0.94F, 0.36F, 0.41F}, {1F, 0.84F, 0.3F}, {0.36F, 0.78F, 0.95F}, {0.55F, 0.86F, 0.5F}, {1F, 1F, 1F}, {0.8F, 0.55F, 1F}};

    private void clientEffects(Level level, BlockPos pos, long t) {
        double x = pos.getX() + 0.5, y = pos.getY() + 0.55, z = pos.getZ() + 0.5;
        var r = level.random;
        if (t == SHAKE + 2) {
            for (int i = 0; i < 26; i++) {
                float[] c = CONFETTI[i % CONFETTI.length];
                level.addParticle(new DustParticleOptions(new Vector3f(c[0], c[1], c[2]), 1.0F), x, y, z,
                        (r.nextDouble() - 0.5) * 0.5, 0.25 + r.nextDouble() * 0.35, (r.nextDouble() - 0.5) * 0.5);
            }
            if (gift) for (int i = 0; i < 4; i++) level.addParticle(ParticleTypes.HEART, x + (r.nextDouble() - 0.5) * 0.6, y + 0.3, z + (r.nextDouble() - 0.5) * 0.6, 0, 0.05, 0);
        }
        if (t >= FIRST_POP && (t - FIRST_POP) % POP_EVERY == 0 && (t - FIRST_POP) / POP_EVERY < count) {
            for (int i = 0; i < 4; i++) level.addParticle(ParticleTypes.END_ROD, x, y, z, (r.nextDouble() - 0.5) * 0.08, 0.06 + r.nextDouble() * 0.06, (r.nextDouble() - 0.5) * 0.08);
        }
    }

    // ------------------------------------------------------------------ item <-> block
    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        input.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
        CustomData data = input.get(DataComponents.CUSTOM_DATA);
        if (data != null) {
            CompoundTag tag = data.copyTag();
            owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
            ownerName = tag.getString("OwnerName");
            gift = tag.getBoolean("Gift");
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        builder.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        CompoundTag tag = new CompoundTag();
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putString("OwnerName", ownerName);
        tag.putBoolean("Gift", gift);
        builder.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove("Items");
        tag.remove("Owner");
        tag.remove("OwnerName");
        tag.remove("Gift");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putString("OwnerName", ownerName);
        tag.putBoolean("Gift", gift);
        tag.putLong("OpenedAt", openedAt);
        tag.putInt("Count", count);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Items")) {
            for (int i = 0; i < items.size(); i++) items.set(i, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(tag, items, registries);
        }
        if (tag.hasUUID("Owner")) owner = tag.getUUID("Owner");
        if (tag.contains("OwnerName")) ownerName = tag.getString("OwnerName");
        gift = tag.getBoolean("Gift");
        openedAt = tag.contains("OpenedAt") ? tag.getLong("OpenedAt") : -1;
        count = tag.getInt("Count");
    }

    /** Клиенту для анимации нужны только начало, число товаров и подарок. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("OpenedAt", openedAt);
        tag.putInt("Count", count);
        tag.putBoolean("Gift", gift);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
