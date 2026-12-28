package com.garderob.wear;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Что на игроке: свои вещи и то, что он сейчас примеряет в магазине. Примерка не сохраняется. */
public final class Outfit {
    /** Примерки на этом месте нет; место на примерке нарочно пустое. */
    public static final int NONE = -1, BARE = -2;
    public static final Codec<Outfit> CODEC = RecordCodecBuilder.create(i -> i.group(
            ItemStack.OPTIONAL_CODEC.listOf().fieldOf("worn").forGetter(o -> List.of(o.worn)),
            Codec.BOOL.optionalFieldOf("hood", true).forGetter(o -> o.hood)).apply(i, Outfit::new));

    public final ItemStack[] worn = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
    public final int[] trial = {NONE, NONE, NONE, NONE};
    /** Надет ли капюшон или шапка: их можно снять клавишей, не убирая в сумку. */
    public boolean hood = true;
    /** Прилавок магазина, из которого взята примерка. */
    @Nullable public BlockPos shop;

    public Outfit() {}

    private Outfit(List<ItemStack> l, boolean hood) {
        for (int i = 0; i < worn.length && i < l.size(); i++) worn[i] = l.get(i);
        this.hood = hood;
    }

    public int wornIndex(int kind) { return Cloth.index(worn[kind]); }
    public boolean trying() { return trial[0] != NONE || trial[1] != NONE || trial[2] != NONE || trial[Cloth.BACK] != NONE; }

    /** Снять с примерки наряд, а рюкзак оставить. */
    public void clearSuit() { trial[0] = trial[1] = trial[2] = NONE; }

    public void clearTrial() {
        clearSuit();
        trial[Cloth.BACK] = NONE;
        shop = null;
    }

    /** Что видно на этом месте: примерка важнее своего. */
    public static int seen(int[] worn, int[] trial, int kind) { return trial[kind] == NONE ? worn[kind] : trial[kind] == BARE ? -1 : trial[kind]; }

    /** Цена всего, что примеряют; полный наряд дня — на пятую часть дешевле. */
    public static long total(int[] trial, int today) {
        long n = 0;
        boolean day = true;
        for (int k = 0; k < Cloth.KINDS; k++) {
            Cloth c = Cloth.of(trial[k]);
            if (c != null) n += c.price();
            day &= c != null && c.set() == today;
        }
        Cloth bag = Cloth.of(trial[Cloth.BACK]);
        return (day ? sale(n) : n) + (bag == null ? 0 : bag.price());
    }

    public static long sale(long n) { return Math.max(1, n * 4 / 5); }
}
