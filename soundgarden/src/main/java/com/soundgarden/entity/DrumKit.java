package com.soundgarden.entity;

import com.soundgarden.Soundgarden;
import com.soundgarden.music.Hit;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** Барабанная установка: сел — и играешь. Лицом (yRot) смотрит в зал, ударник сидит сзади. */
public class DrumKit extends Furniture {
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(DrumKit.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SOUND = SynchedEntityData.defineId(DrumKit.class, EntityDataSerializers.INT);
    /** Когда по чему били (мс, только у клиента): от этого качаются тарелки. */
    public final long[] struck = new long[Hit.DRUM_KINDS];

    public DrumKit(EntityType<?> t, Level l) { super(t, l); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(COLOR, 0);
        b.define(SOUND, 0);
    }

    public int color() { return Mth.clamp(entityData.get(COLOR), 0, 2); }
    public void setColor(int c) { entityData.set(COLOR, c); }
    public boolean big() { return getType() == Soundgarden.DRUM_KIT_BIG.get(); }
    /** 0 — звук сам под песню, 1 — плотный, 2 — сырой. */
    public int sound() { return Mth.clamp(entityData.get(SOUND), 0, 2); }
    public void nextSound() { entityData.set(SOUND, (sound() + 1) % 3); }
    @Override public int inst() { return Hit.DRUMS; }
    @Override protected double seat() { return big() ? 0.7156 : 0.6375; }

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
    @Override protected Item getDropItem() { return Soundgarden.KITS.get(color() + (big() ? 3 : 0)).get(); }
}
