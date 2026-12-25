package com.retrotech.shop;

import java.util.Map;

/**
 * Цены в долларах, когда стоит мод на деньги: по ценникам США 2026 года (еда — за столько штук, сколько приходит в заказе,
 * фунт говядины около $6.8, батон $1.9; новая большая игра $79.99). Алмаз и незерит — роскошь. В центах.
 */
final class Prices {
    private static final Map<String, Integer> USD = Map.ofEntries(
            // еда
            e("bread", 749), e("rabbit_stew", 899), e("melon_slice", 599), e("cooked_beef", 3999), e("cooked_porkchop", 2399), e("cooked_chicken", 1599),
            e("cooked_salmon", 3599), e("cooked_cod", 2799), e("dried_kelp", 599), e("cake", 2999), e("pumpkin_pie", 1799), e("cookie", 599),
            e("baked_potato", 899), e("mushroom_stew", 699), e("beetroot_soup", 599), e("cooked_mutton", 4499), e("cooked_rabbit", 3699), e("tropical_fish", 2999),
            e("honey_bottle", 1599), e("apple", 599), e("sweet_berries", 499), e("golden_apple", 99900), e("golden_carrot", 39900),
            // инструменты, оружие, броня
            e("stone_pickaxe", 1999), e("iron_pickaxe", 4499), e("golden_pickaxe", 299900), e("diamond_pickaxe", 899900), e("netherite_pickaxe", 2999900),
            e("stone_axe", 1499), e("iron_axe", 4999), e("golden_axe", 299900), e("diamond_axe", 849900), e("netherite_axe", 2799900),
            e("stone_sword", 2499), e("iron_sword", 12999), e("golden_sword", 199900), e("diamond_sword", 799900), e("netherite_sword", 2499900),
            e("iron_helmet", 8999), e("iron_chestplate", 24999), e("diamond_chestplate", 1899900), e("shield", 9999),
            e("bow", 17999), e("crossbow", 34999), e("arrow", 5999), e("fishing_rod", 3999), e("shears", 1499), e("flint_and_steel", 1299), e("bucket", 999),
            // игры на дисках
            e("disc_race", 7999), e("disc_bombers", 7999), e("disc_courier", 6999), e("disc_tower", 5999), e("disc_cakes", 5999), e("disc_pinball", 4999),
            e("disc_granny", 4999), e("disc_lids", 3999));
    /** Чужой товар без своей цены: сколько стоит единица его валюты. */
    private static final int[] UNIT = {500, 2500, 2000, 20000};

    private static Map.Entry<String, Integer> e(String key, int cents) {
        return Map.entry(key, cents);
    }

    static int cents(String key, int price, int currency) {
        Integer c = USD.get(key);
        return c != null ? c : price * UNIT[Math.max(0, Math.min(3, currency))];
    }

    private Prices() {}
}
