package com.zhiteli.look;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;

/** Внешность: из каких картинок собрать скин и чем их покрасить. */
public final class Look {
    public static final int SKIN = 0, IRIS = 1, HAIR = 2, TOP = 3, BOT = 5, SHOE = 7, HAT = 9, EXT = 11, COLORS = 13;

    public String eye = "calm", brow = "thin", hair = "short", top = "tee", bot = "jeans", shoe = "sneakers", hat = "";
    /** Свой скин из папки игрока; пусто — собранный. */
    public String file = "";
    public final List<String> ext = new ArrayList<>();
    public final int[] c = new int[COLORS];
    public boolean slim;
    private String key;

    public Look() { set(Parts.PRESETS.get(0)); }

    public Look set(Parts.Preset p) {
        eye = p.eye();
        brow = p.brow();
        hair = p.hair();
        top = p.top();
        bot = p.bot();
        shoe = p.shoe();
        hat = p.hat();
        file = "";
        ext.clear();
        ext.addAll(List.of(p.ext()));
        System.arraycopy(p.c(), 0, c, 0, COLORS);
        return changed();
    }

    public Look changed() {
        key = null;
        return this;
    }

    /** Одинаково одетые жители делят одну картинку: это её имя. */
    public String key() {
        if (key == null) {
            StringBuilder b = new StringBuilder(file).append('|').append(eye).append('|').append(brow).append('|').append(hair).append('|').append(top).append('|').append(bot).append('|').append(shoe).append('|').append(hat).append('|').append(slim);
            for (String e : ext) b.append('+').append(e);
            for (int i : c) b.append(',').append(Integer.toHexString(i));
            key = b.toString();
        }
        return key;
    }

    public Look random(RandomSource r) {
        boolean girl = r.nextBoolean();
        String[] tops = girl ? new String[]{"tee", "heart", "stripes", "shirt", "hoodie", "sweater", "cardigan", "denim", "overall", "blouse", "dress", "pinafore", "track", "parka", "kimono"}
                : new String[]{"tee", "stripes", "shirt", "flannel", "hoodie", "sweater", "cardigan", "denim", "suit", "vest", "overall", "leather", "track", "parka", "kimono"};
        String[] bots = girl ? new String[]{"jeans", "skirt", "plaid", "long", "shorts", "sweat"} : new String[]{"jeans", "trousers", "shorts", "cargo", "sweat"};
        String[] hairs = girl ? new String[]{"bob", "long", "tail", "braids", "parted", "bun", "wavy", "curly", "short"} : new String[]{"short", "crop", "side", "curly", "spiky", "mop", "short", "bald"};
        eye = of(r, "calm", "soft", "round", "star", girl ? "lash" : "sharp", girl ? "lash" : "sleepy");
        brow = of(r, Parts.BROWS.get(1), girl ? "thin" : "thick", girl ? "none" : "flat");
        hair = of(r, hairs);
        top = of(r, tops);
        bot = of(r, bots);
        shoe = r.nextInt(8) == 0 ? "galoshes" : of(r, "sneakers", "boots", "loafers", "high");
        hat = r.nextInt(3) > 0 ? "" : girl ? of(r, "beret", "straw", "ribbon", "flowers", "beanie", "scarf") : of(r, "cap", "beanie", "phones", "straw");
        file = "";
        slim = false;
        ext.clear();
        if (r.nextInt(4) == 0) ext.add("glasses");
        if (r.nextInt(5) == 0) ext.add("freckles");
        if (!girl && r.nextInt(4) == 0) ext.add(r.nextBoolean() ? "beard" : "mustache");
        if (r.nextInt(5) == 0) ext.add(of(r, "scarf", "bag", "pack"));
        c[SKIN] = Parts.SKINS[r.nextInt(Parts.SKINS.length)];
        c[IRIS] = Parts.EYE_COLORS[r.nextInt(Parts.EYE_COLORS.length)];
        c[HAIR] = Parts.HAIR_COLORS[r.nextInt(Parts.HAIR_COLORS.length)];
        for (int i = TOP; i < COLORS; i++) c[i] = Parts.CLOTH[r.nextInt(Parts.CLOTH.length)];
        for (int i = TOP + 1; i < COLORS; i += 2) if (r.nextInt(3) > 0) c[i] = Parts.CLOTH[r.nextInt(2)];
        return changed();
    }

    private static String of(RandomSource r, String... a) { return a[r.nextInt(a.length)]; }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("eye", eye);
        t.putString("brow", brow);
        t.putString("hair", hair);
        t.putString("top", top);
        t.putString("bot", bot);
        t.putString("shoe", shoe);
        t.putString("hat", hat);
        t.putString("file", file);
        t.putBoolean("slim", slim);
        ListTag l = new ListTag();
        for (String e : ext) l.add(StringTag.valueOf(e));
        t.put("ext", l);
        t.putIntArray("c", c.clone());
        return t;
    }

    public static Look load(CompoundTag t) {
        Look k = new Look();
        if (t.isEmpty()) return k;
        k.eye = one(t, "eye", Parts.EYES, k.eye);
        k.brow = one(t, "brow", Parts.BROWS, k.brow);
        k.hair = one(t, "hair", Parts.HAIRS, k.hair);
        k.top = one(t, "top", Parts.TOPS, k.top);
        k.bot = one(t, "bot", Parts.BOTS, k.bot);
        k.shoe = one(t, "shoe", Parts.SHOES, k.shoe);
        k.hat = one(t, "hat", Parts.HATS, "");
        String f = t.getString("file");
        k.file = f.length() <= 64 ? f : "";
        k.slim = t.getBoolean("slim");
        k.ext.clear();
        for (Tag e : t.getList("ext", Tag.TAG_STRING)) if (Parts.EXTRAS.contains(e.getAsString()) && !k.ext.contains(e.getAsString())) k.ext.add(e.getAsString());
        int[] c = t.getIntArray("c");
        for (int i = 0; i < Math.min(c.length, COLORS); i++) k.c[i] = c[i] & 0xFFFFFF;
        return k.changed();
    }

    private static String one(CompoundTag t, String n, List<String> all, String def) { return all.contains(t.getString(n)) ? t.getString(n) : def; }

    public Look copy() { return load(save()); }
}
