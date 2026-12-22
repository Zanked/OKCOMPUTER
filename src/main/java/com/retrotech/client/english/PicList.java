package com.retrotech.client.english;

import com.retrotech.client.os.gen.EnglishArt;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Какому слову какая картинка. */
final class PicList {
    private static final Map<String, Integer> THING = new HashMap<>();
    private static final Map<String, String> ITEM = new HashMap<>();

    static {
        for (int i = 0; i < EnglishArt.THING_IDS.length; i++) THING.put(EnglishArt.THING_IDS[i], i);
        for (String s : "mug=cup flat=house wallet=coin jacket=shirt T-shirt=shirt boots=shoes rubbish=ball".split(" ")) {
            String[] a = s.split("=");
            if (a[0].equals("wallet") || a[0].equals("rubbish") || a[0].equals("jacket") || a[0].equals("flat") || a[0].equals("boots")) continue;
            THING.put(a[0].toLowerCase(Locale.ROOT), THING.get(a[1]));
        }
        String items = "bread=bread;milk=milk_bucket;cake=cake;egg=egg;fish=cod;soup=beetroot_soup;water=water_bucket;menu=writable_book;cow=cow_spawn_egg;chicken=cooked_chicken;clock=clock;carpet=red_carpet;sword=iron_sword;pickaxe=iron_pickaxe;axe=iron_axe;shovel=iron_shovel;torch=torch;"
                + "chest=chest;furnace=furnace;sand=sand;dirt=dirt;stone=cobblestone;wood=oak_log;block=grass_block;map=filled_map;ice=ice;potato=potato;carrot=carrot;sugar=sugar;honey=honey_bottle;chocolate=cookie;biscuit=cookie;cookie=cookie;bowl=bowl;boat=oak_boat;coal=coal;iron=iron_ingot;"
                + "gold=gold_ingot;diamond=diamond;ore=iron_ore;ladder=ladder;rail=rail;minecart=minecart;bucket=bucket;shield=shield;bow=bow;arrow=arrow;armour=iron_chestplate;skeleton=skeleton_skull;zombie=zombie_head;lever=lever;button=stone_button;piston=piston;wheat=wheat;seed=wheat_seeds;"
                + "candle=candle;pan=iron_pickaxe;glasses=spyglass;telescope=spyglass;bone=bone;brick=brick;medicine=potion;newspaper=paper;paper=paper;pumpkin=pumpkin;mushroom=red_mushroom;beef=beef;pork=porkchop;lamb=mutton;noodles=mushroom_stew;firework=firework_rocket;"
                + "leather=leather;feather=feather;compass=compass;notebook=book;dictionary=enchanted_book;lava=lava_bucket;grass=short_grass;leaf=oak_leaves;leaves=oak_leaves;rock=stone;cable=string;magnet=iron_ingot;wool=white_wool;rabbit=rabbit_foot;melon=melon_slice;"
                + "treasure=gold_block;anchor=anvil;brush=brush;painting=painting;poster=painting;saddle=saddle;fire=campfire;bottle=glass_bottle;spider=spider_eye;TNT=tnt;trap=tripwire_hook;album=music_disc_cat;concrete=white_concrete;steel=iron_block;marble=quartz_block;crystal=amethyst_shard";
        java.util.Set<String> skip = java.util.Set.of("cow", "pan", "glasses", "rabbit", "magnet", "chocolate", "cable", "anchor", "lamb", "noodles", "menu", "medicine", "spider", "chicken", "biscuit", "marble");
        for (String s : items.split(";")) {
            String[] a = s.split("=");
            if (!skip.contains(a[0])) ITEM.put(a[0].toLowerCase(Locale.ROOT), a[1]);
        }
    }

    /** Картинки, которые легко спутать: вместе их не показываем. */
    private static final String[] ALIKE = {" water glass bottle bucket ", " book notebook dictionary ", " paper newspaper map ", " fire torch candle ", " stone rock block ore dirt concrete steel brick ", " grass leaf leaves tree wood ", " t-shirt shirt ", " telescope camera ", " iron steel gold treasure coin ",
            " cookie bread cake ", " snow ice ", " train bus ", " cup soup bowl ", " apple ball ", " sword axe pickaxe shovel ", " meat beef pork ", " diamond ice crystal ", " firework rocket ", " skeleton bone ", " suitcase chest ", " poster painting ", " seed wheat "};

    static boolean alike(String a, String b) {
        a = " " + a.toLowerCase(Locale.ROOT) + " ";
        b = " " + b.toLowerCase(Locale.ROOT) + " ";
        for (String s : ALIKE) if (s.contains(a) && s.contains(b)) return true;
        return false;
    }

    static int thing(String en) {
        return THING.getOrDefault(en.toLowerCase(Locale.ROOT), -1);
    }

    static String item(String en) {
        return thing(en) >= 0 ? null : ITEM.get(en.toLowerCase(Locale.ROOT));
    }

    private PicList() {}
}
