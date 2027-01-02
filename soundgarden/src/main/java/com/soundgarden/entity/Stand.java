package com.soundgarden.entity;

import com.soundgarden.Orchestra;
import com.soundgarden.music.Hit;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** Большие инструменты оркестра: рояль, пианино, арфа, литавры и ударные. */
public class Stand extends Furniture {
    public static final int GRAND = 0, UPRIGHT = 1, HARP = 2, TIMPANI = 3, DRUMS = 4;
    public static final String[] NAMES = {"grand_piano", "upright_piano", "harp", "timpani", "orchestra_drums"};
    /** Ширина и высота для столкновений, блоки. */
    public static final float[][] SIZE = {{1.8F, 1.25F}, {1.45F, 1.5F}, {1.0F, 1.7F}, {1.8F, 0.85F}, {1.8F, 1.1F}};
    /** На сколько модель сдвинута к музыканту и где в ней его место, пиксели. */
    public static final float[] SHIFT = {4.6F, 0, 2.5F, 2, 2}, SEAT = {15.2F, 13.0F, 12.4F, 7.6F, 8.6F};
    private static final int[] INST = {Hit.KEYS, Hit.KEYS, Hit.HARP, Hit.TIMPANI, Hit.PERCUSSION};
    /** Когда по чему били (мс, только у клиента). */
    public final long[] struck = new long[8];

    public Stand(EntityType<?> t, Level l) { super(t, l); }

    public int kind() {
        for (int i = 0; i < NAMES.length; i++) if (getType() == Orchestra.STANDS.get(i).get()) return i;
        return 0;
    }

    public boolean piano() { return kind() <= UPRIGHT; }
    @Override public int inst() { return INST[kind()]; }
    @Override public boolean sits() { return kind() <= HARP; }
    @Override protected double seat() { return (SHIFT[kind()] + SEAT[kind()]) / 16; }
    /** Пианист сидит к залу правым боком: крышка рояля открыта туда же. */
    @Override public float hall() { return piano() ? getYRot() + 90 : getYRot(); }
    @Override protected Item getDropItem() { return Orchestra.STAND_ITEMS.get(kind()).get(); }
}
