package com.garderob.wear;

import com.garderob.Garderob;
import com.garderob.money.Money;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Одна вещь: из какого она комплекта и куда надевается. */
public record Cloth(int set, int kind) {
    public static final int HEAD = 0, TOP = 1, BOTTOM = 2, KINDS = 3;
    /** Комплекты; так же называются их модели в meshes. */
    public static final String[] SETS = {"sweater", "ginger", "tux", "green", "lilac", "pinstripe", "velvet", "retro"};
    private static final String[] NAMES = {"head", "top", "bottom"};
    /** С этого комплекта начинаются костюмы с пиджаком и шляпой. */
    private static final int SUITS = 5;
    private static final String[] STYLES = {"sweater_", "suit_", "smart_"};
    /** Цены в центах: шапка или капюшон, верх, низ. И в изумрудах, когда мода на деньги нет. */
    private static final int[][] CENTS = {{999, 2499, 1999}, {1499, 2499, 1499}, {1999, 3999, 2499}}, EMERALDS = {{1, 3, 2}, {2, 3, 2}, {2, 5, 3}};
    public static final List<Cloth> ALL;

    static {
        List<Cloth> l = new ArrayList<>();
        for (int s = 0; s < SETS.length; s++) for (int k = 0; k < KINDS; k++) l.add(new Cloth(s, k));
        ALL = List.copyOf(l);
    }

    /** 0 — вязаный свитер, 1 — костюмы зверей, 2 — пиджаки. */
    public int style() { return set == 0 ? 0 : set < SUITS ? 1 : 2; }
    public int index() { return set * KINDS + kind; }
    public String id() { return SETS[set] + "_" + NAMES[kind]; }
    public long price() { return (Money.cash() ? CENTS : EMERALDS)[style()][kind]; }
    public Component setName() { return setName(set); }
    public Component partName() { return Component.translatable("part.garderob." + STYLES[style()] + NAMES[kind]); }
    public ItemStack stack() { return new ItemStack(Garderob.CLOTHES.get(index()).get()); }

    public static Component setName(int set) { return Component.translatable("set.garderob." + SETS[set]); }
    public static Cloth of(int index) { return index >= 0 && index < ALL.size() ? ALL.get(index) : null; }
    public static int index(ItemStack s) { return s.getItem() instanceof ClothItem c ? c.cloth.index() : -1; }

    /** Наряд дня: свой на каждый игровой день. */
    public static int today(long dayTime) { return (int) Math.floorMod(dayTime / 24000 * 3 + 1, SETS.length); }
}
