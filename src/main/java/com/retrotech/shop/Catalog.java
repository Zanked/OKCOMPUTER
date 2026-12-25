package com.retrotech.shop;

import com.retrotech.money.Dollars;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Товары доставки еды и магазина инструментов. Один и тот же список на клиенте и сервере: сервер считает цену сам. */
public final class Catalog {
    /** Валюты по возрастанию ценности. */
    public static final List<Item> CURRENCIES = List.of(Items.IRON_INGOT, Items.GOLD_INGOT, Items.EMERALD, Items.DIAMOND, Items.AIR);
    /** DOLLARS — не предмет: с модом на деньги все цены в центах и валюта у всех товаров одна. */
    public static final int IRON = 0, GOLD = 1, EMERALD = 2, DIAMOND = 3, DOLLARS = 4;

    /** @param key   ключ названия: os.retrotech.item.&lt;key&gt;
     *  @param count сколько штук приходит за одну покупку
     *  @param price цена в единицах валюты {@code currency} */
    public record Entry(int id, String key, Item item, int count, int price, int currency) {
        /** Цена сейчас: в слитках и камнях или, с модом на деньги, в центах. */
        @Override
        public int price() {
            return Dollars.on() ? Prices.cents(key, price, currency) : price;
        }

        @Override
        public int currency() {
            return Dollars.on() ? DOLLARS : currency;
        }
    }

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
            new Entry(24, "netherite_sword", Items.NETHERITE_SWORD, 1, 8, DIAMOND),
            // ещё еда (id только дописываются: заказы хранят id)
            new Entry(25, "baked_potato", Items.BAKED_POTATO, 6, 1, IRON),
            new Entry(26, "mushroom_stew", Items.MUSHROOM_STEW, 1, 2, IRON),
            new Entry(27, "beetroot_soup", Items.BEETROOT_SOUP, 1, 2, IRON),
            new Entry(28, "cooked_mutton", Items.COOKED_MUTTON, 4, 1, GOLD),
            new Entry(29, "cooked_rabbit", Items.COOKED_RABBIT, 4, 3, IRON),
            new Entry(30, "tropical_fish", Items.TROPICAL_FISH, 6, 2, IRON),
            new Entry(31, "honey_bottle", Items.HONEY_BOTTLE, 2, 2, IRON),
            new Entry(32, "apple", Items.APPLE, 6, 1, IRON),
            new Entry(33, "sweet_berries", Items.SWEET_BERRIES, 10, 1, IRON),
            new Entry(34, "golden_apple", Items.GOLDEN_APPLE, 1, 1, DIAMOND),
            new Entry(35, "golden_carrot", Items.GOLDEN_CARROT, 4, 2, GOLD),
            // ещё инструменты, оружие, броня
            new Entry(36, "netherite_pickaxe", Items.NETHERITE_PICKAXE, 1, 8, DIAMOND),
            new Entry(37, "golden_pickaxe", Items.GOLDEN_PICKAXE, 1, 1, GOLD),
            new Entry(38, "golden_sword", Items.GOLDEN_SWORD, 1, 1, GOLD),
            new Entry(39, "iron_helmet", Items.IRON_HELMET, 1, 2, GOLD),
            new Entry(40, "iron_chestplate", Items.IRON_CHESTPLATE, 1, 3, GOLD),
            new Entry(41, "diamond_chestplate", Items.DIAMOND_CHESTPLATE, 1, 4, DIAMOND),
            new Entry(42, "shield", Items.SHIELD, 1, 2, GOLD),
            new Entry(43, "netherite_axe", Items.NETHERITE_AXE, 1, 8, DIAMOND),
            new Entry(44, "golden_axe", Items.GOLDEN_AXE, 1, 1, GOLD),
            new Entry(45, "fishing_rod", Items.FISHING_ROD, 1, 3, IRON),
            new Entry(46, "shears", Items.SHEARS, 1, 3, IRON),
            new Entry(47, "flint_and_steel", Items.FLINT_AND_STEEL, 1, 3, IRON),
            new Entry(48, "bucket", Items.BUCKET, 1, 3, IRON));

    public static final Shop FOOD = new Shop("os.retrotech.shop.food", "os.retrotech.shop.food.b1", "os.retrotech.shop.food.b2", 9, 3,
            List.of(new Category("lunch", new int[] {0, 25, 26, 27, 1, 2}), new Category("meat", new int[] {3, 4, 5, 28, 29}),
                    new Category("fish", new int[] {6, 7, 8, 30}), new Category("cakes", new int[] {9, 10, 11, 31, 32, 33, 34, 35})),
            new int[] {9, 3, 6, 34, 0, 25, 35, 31});
    public static final Shop TOOLS = new Shop("os.retrotech.shop.tools", "os.retrotech.shop.tools.b1", "os.retrotech.shop.tools.b2", 24, -1,
            List.of(new Category("pickaxes", new int[] {12, 13, 14, 37, 36}), new Category("combat", new int[] {15, 16, 17, 38, 24, 39, 40, 41, 42}),
                    new Category("axes", new int[] {18, 19, 20, 44, 43}), new Category("gear", new int[] {21, 22, 23, 45, 46, 47, 48})),
            new int[] {14, 16, 21, 24, 36, 41, 42, 45});

    public static final int MAX_LINES = 8;
    public static final int MAX_QTY = 9;           // одна цифра в счётчике корзины

    /** Товар магазина инструментов (а не еды): по id, потому что новые товары дописаны в конец списка. */
    public static boolean isTools(int id) {
        return (id >= 12 && id < 25) || (id >= 36 && id < EXTRA_FROM);
    }

    public static Entry get(int id) {
        return id >= 0 && id < ENTRIES.size() ? ENTRIES.get(id) : EXTRA.get(id);
    }

    // ------------------------------------------------------------------ товары аддонов
    /** Номера товаров аддонов — отсюда и выше: свои номера в {@link #ENTRIES} только дописываются. */
    public static final int EXTRA_FROM = 1000;
    private static final java.util.Map<Integer, Entry> EXTRA = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<Integer, Integer> EXTRA_SHOP = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Добавить товар аддона (на клиенте и сервере одинаково, в {@code FMLCommonSetupEvent}). shop — чья доставка его везёт:
     * {@code Order.FOOD}, {@code Order.TOOLS} или {@code Order.GAMES}.
     */
    public static void extend(Entry e, int shop) {
        if (e.id() < EXTRA_FROM) throw new IllegalArgumentException("add-on goods need ids from " + EXTRA_FROM + ": " + e.id());
        EXTRA.put(e.id(), e);
        EXTRA_SHOP.put(e.id(), shop);
    }

    /** Магазин товара: 0 — еда, 1 — инструменты, 2 — игры (см. {@code Order}). */
    public static int shopOf(int id) {
        Integer extra = EXTRA_SHOP.get(id);
        return extra != null ? extra : isTools(id) ? 1 : 0;
    }

    private Catalog() {}
}
