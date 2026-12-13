package com.retrotech.shop;

import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Товары доставки еды и магазина инструментов. Один и тот же список на клиенте и сервере: сервер считает цену сам. */
public final class Catalog {
    /** Валюты по возрастанию ценности. */
    public static final List<Item> CURRENCIES = List.of(Items.IRON_INGOT, Items.GOLD_INGOT, Items.EMERALD, Items.DIAMOND);
    public static final int IRON = 0, GOLD = 1, EMERALD = 2, DIAMOND = 3;

    /** @param key   ключ названия: os.retrotech.item.&lt;key&gt;
     *  @param count сколько штук приходит за одну покупку
     *  @param price цена в единицах валюты {@code currency} */
    public record Entry(int id, String key, Item item, int count, int price, int currency) {}

    public record Category(String key, int[] entries) {}

    public record Shop(String titleKey, String banner1Key, String banner2Key, int bannerEntry, int bannerCategory,
                       List<Category> categories, int[] popular) {}

    public static final List<Entry> ENTRIES = List.of(
            // еда
            new Entry(0, "bread", Items.BREAD, 4, 1, IRON),
            new Entry(1, "rabbit_stew", Items.RABBIT_STEW, 1, 2, IRON),
            new Entry(2, "melon_slice", Items.MELON_SLICE, 8, 1, IRON),
            new Entry(3, "cooked_beef", Items.COOKED_BEEF, 4, 1, GOLD),
            new Entry(4, "cooked_porkchop", Items.COOKED_PORKCHOP, 4, 1, GOLD),
            new Entry(5, "cooked_chicken", Items.COOKED_CHICKEN, 4, 3, IRON),
            new Entry(6, "cooked_salmon", Items.COOKED_SALMON, 4, 3, IRON),
            new Entry(7, "cooked_cod", Items.COOKED_COD, 4, 2, IRON),
            new Entry(8, "dried_kelp", Items.DRIED_KELP, 16, 1, IRON),
            new Entry(9, "cake", Items.CAKE, 1, 1, EMERALD),
            new Entry(10, "pumpkin_pie", Items.PUMPKIN_PIE, 2, 2, IRON),
            new Entry(11, "cookie", Items.COOKIE, 8, 1, IRON),
            // инструменты и оружие
            new Entry(12, "stone_pickaxe", Items.STONE_PICKAXE, 1, 2, IRON),
            new Entry(13, "iron_pickaxe", Items.IRON_PICKAXE, 1, 2, GOLD),
            new Entry(14, "diamond_pickaxe", Items.DIAMOND_PICKAXE, 1, 2, DIAMOND),
            new Entry(15, "stone_sword", Items.STONE_SWORD, 1, 2, IRON),
            new Entry(16, "iron_sword", Items.IRON_SWORD, 1, 2, GOLD),
            new Entry(17, "diamond_sword", Items.DIAMOND_SWORD, 1, 2, DIAMOND),
            new Entry(18, "stone_axe", Items.STONE_AXE, 1, 2, IRON),
            new Entry(19, "iron_axe", Items.IRON_AXE, 1, 2, GOLD),
            new Entry(20, "diamond_axe", Items.DIAMOND_AXE, 1, 2, DIAMOND),
            new Entry(21, "bow", Items.BOW, 1, 3, IRON),
            new Entry(22, "crossbow", Items.CROSSBOW, 1, 2, GOLD),
            new Entry(23, "arrow", Items.ARROW, 16, 2, IRON),
            new Entry(24, "netherite_sword", Items.NETHERITE_SWORD, 1, 8, DIAMOND));

    public static final Shop FOOD = new Shop("os.retrotech.shop.food", "os.retrotech.shop.food.b1", "os.retrotech.shop.food.b2", 9, 3,
            List.of(new Category("lunch", new int[] {0, 1, 2}), new Category("meat", new int[] {3, 4, 5}),
                    new Category("fish", new int[] {6, 7, 8}), new Category("cakes", new int[] {9, 10, 11})),
            new int[] {9, 3, 6, 0});
    public static final Shop TOOLS = new Shop("os.retrotech.shop.tools", "os.retrotech.shop.tools.b1", "os.retrotech.shop.tools.b2", 24, -1,
            List.of(new Category("pickaxes", new int[] {12, 13, 14}), new Category("swords", new int[] {15, 16, 17}),
                    new Category("axes", new int[] {18, 19, 20}), new Category("bows", new int[] {21, 22, 23})),
            new int[] {14, 16, 21, 24});

    public static final int MAX_LINES = 8;
    public static final int MAX_QTY = 9;           // одна цифра в счётчике корзины

    public static Entry get(int id) {
        return id >= 0 && id < ENTRIES.size() ? ENTRIES.get(id) : null;
    }

    private Catalog() {}
}
