package com.retrotech.shop;

import java.util.Map;

/**
 * Цены в долларах, когда стоит мод на деньги: по ценникам США 2026 года (фунт говядины около $6.8, батон $1.9, новая большая
 * игра $79.99), дорогое — алмазы и незерит, но накопить можно. Еда — за столько штук, сколько приходит в заказе. В центах.
 */
final class Prices {
    private static final Map<String, Integer> USD = Map.ofEntries(
            // еда
            e("bread", 499), e("rabbit_stew", 699), e("melon_slice", 399), e("cooked_beef", 1999), e("cooked_porkchop", 1499), e("cooked_chicken", 1199),
            e("cooked_salmon", 1999), e("cooked_cod", 1599), e("dried_kelp", 399), e("cake", 1499), e("pumpkin_pie", 999), e("cookie", 399),
            e("baked_potato", 599), e("mushroom_stew", 599), e("beetroot_soup", 499), e("cooked_mutton", 1999), e("cooked_rabbit", 1799), e("tropical_fish", 1499),
            e("honey_bottle", 999), e("apple", 399), e("sweet_berries", 399), e("golden_apple", 9999), e("golden_carrot", 3999),
            // инструменты, оружие, броня
            e("stone_pickaxe", 1299), e("iron_pickaxe", 3999), e("golden_pickaxe", 9999), e("diamond_pickaxe", 39900), e("netherite_pickaxe", 199900),
            e("stone_axe", 999), e("iron_axe", 3499), e("golden_axe", 8999), e("diamond_axe", 34900), e("netherite_axe", 179900),
            e("stone_sword", 1499), e("iron_sword", 4999), e("golden_sword", 7999), e("diamond_sword", 29900), e("netherite_sword", 149900),
            e("iron_helmet", 6999), e("iron_chestplate", 11999), e("diamond_chestplate", 79900), e("shield", 4999),
            e("bow", 7999), e("crossbow", 11999), e("arrow", 1999), e("fishing_rod", 2499), e("shears", 999), e("flint_and_steel", 799), e("bucket", 799),
            // игры на дисках
            e("disc_race", 7999), e("disc_bombers", 5999), e("disc_courier", 4999), e("disc_tower", 3999), e("disc_cakes", 3999), e("disc_pinball", 2999),
            e("disc_granny", 2499), e("disc_lids", 1999));
    /** Чужой товар без своей цены: сколько стоит единица его валюты. */
    private static final int[] UNIT = {250, 2000, 1000, 15000};

    private static Map.Entry<String, Integer> e(String key, int cents) {
        return Map.entry(key, cents);
    }

    static int cents(String key, int price, int currency) {
        Integer c = USD.get(key);
        return c != null ? c : price * UNIT[Math.max(0, Math.min(3, currency))];
    }

    private Prices() {}
}
