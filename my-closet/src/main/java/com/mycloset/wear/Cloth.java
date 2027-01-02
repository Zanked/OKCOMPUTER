package com.mycloset.wear;

import com.mycloset.MyCloset;
import com.mycloset.money.Money;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Одна вещь: из какого она комплекта и куда надевается. */
public record Cloth(int set, int kind) {
    public static final int HEAD = 0, TOP = 1, BOTTOM = 2, BACK = 3;
    /** KINDS — части одного наряда, PLACES — все места на игроке вместе со спиной. */
    public static final int KINDS = 3, PLACES = 4;
    /** Комплекты; так же называются их модели в meshes. */
    public static final String[] SETS = {"sweater", "ginger", "tux", "green", "lilac", "pinstripe", "velvet", "retro",
            "sailor", "gakuran", "prep", "hoodie", "bomber", "denim", "biker", "aviator", "pajama", "gothic", "yukata", "kpanda", "kshark", "kfrog", "kcapy",
            "basic", "noir", "stripes", "flannel", "cozy", "zipper", "forest", "peach",
            "riot", "rose", "doll", "leo", "grunge", "thunder", "parade", "volt"};
    private static final String[] NAMES = {"head", "top", "bottom"};
    /** Рюкзаки: у них своя нумерация комплектов сразу после нарядов. Первые шесть — обычные, дальше зверята. */
    public static final String[] BAGS = {"lilac", "navy", "skull", "sand", "mint", "cherry", "kitty", "shadow", "bear", "panda", "bunny", "frog", "capy"};
    /** Ценовая группа каждого комплекта: 0 — свитер, 1 — звери и пижама, 2 — костюмы, 3 — форма, 4 — каждый день, 5 — кожа, 6 — повседневное. */
    private static final int[] GROUP = {0, 1, 1, 1, 1, 2, 2, 2, 3, 3, 3, 4, 4, 4, 5, 5, 1, 2, 2, 1, 1, 1, 1, 6, 6, 6, 6, 6, 6, 6, 6, 5, 2, 2, 5, 4, 4, 2, 4};
    /** Очки, наушники, маски: волосы под ними остаются видны. */
    private static final java.util.Set<String> LIGHT = java.util.Set.of("denim", "biker", "pajama", "gothic", "yukata", "stripes", "zipper", "riot", "rose", "doll", "leo", "volt");
    /** Цены в центах: шапка или капюшон, верх, низ. И в изумрудах, когда мода на деньги нет. */
    private static final int[][] CENTS = {{999, 2499, 1999}, {1499, 2499, 1499}, {1999, 3999, 2499}, {1499, 2999, 2499}, {1499, 3499, 2499}, {1999, 5999, 2999}, {999, 1999, 2999}}, EMERALDS = {{1, 3, 2}, {2, 3, 2}, {2, 5, 3}, {2, 4, 3}, {2, 4, 3}, {2, 7, 4}, {1, 2, 3}};
    public static final List<Cloth> ALL;

    static {
        List<Cloth> l = new ArrayList<>();
        for (int s = 0; s < SETS.length; s++) for (int k = 0; k < KINDS; k++) l.add(new Cloth(s, k));
        for (int b = 0; b < BAGS.length; b++) l.add(bag(b));
        ALL = List.copyOf(l);
    }

    /** Не прячет причёску. */
    public boolean light() { return kind == HEAD && LIGHT.contains(SETS[set]); }
    public static Cloth bag(int n) { return new Cloth(SETS.length + Math.floorMod(n, BAGS.length), BACK); }
    public int index() { return kind == BACK ? SETS.length * KINDS + set - SETS.length : set * KINDS + kind; }
    /** Имя модели в meshes. */
    public String mesh() { return name(set); }
    private static String name(int set) { return set < SETS.length ? SETS[set] : "bag_" + BAGS[set - SETS.length]; }
    public String id() { return kind == BACK ? mesh() : SETS[set] + "_" + NAMES[kind]; }
    public long price() { return kind == BACK ? Money.cash() ? set - SETS.length < 6 ? 2999 : 3499 : set - SETS.length < 6 ? 3 : 4 : (Money.cash() ? CENTS : EMERALDS)[GROUP[set]][kind]; }
    public Component setName() { return setName(set); }
    public Component partName() { return Component.translatable(kind == BACK ? "part.my_closet.bag" : "part.my_closet." + id()); }
    public ItemStack stack() { return new ItemStack(MyCloset.CLOTHES.get(index()).get()); }

    public static Component setName(int set) { return Component.translatable("set.my_closet." + name(set)); }
    public static Cloth of(int index) { return index >= 0 && index < ALL.size() ? ALL.get(index) : null; }
    public static int index(ItemStack s) { return s.getItem() instanceof ClothItem c ? c.cloth.index() : -1; }

    /** Наряд дня: свой на каждый игровой день. Шаг не делит число комплектов, поэтому очередь доходит до каждого. */
    public static int today(long dayTime) { return (int) Math.floorMod(dayTime / 24000 * 5 + 1, SETS.length); }
}
