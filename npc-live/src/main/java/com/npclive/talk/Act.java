package com.npclive.talk;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import java.util.List;

/** Одно действие жителя: из них собирается всё, что происходит после ответа, на точке пути или по событию. */
public final class Act {
    public enum Kind { ANIM, FACE, SAY, SOUND, WAIT, TURN, WALK, HOME, TALK, QUEST, GIVE, TAKE, MONEY, NAME, HIDE, SHOW, COMMAND }

    public static final int MAX = 24;
    public Kind kind = Kind.SAY;
    /** Слово: название движения, текст, звук, команда. */
    public String s = "";
    /** Число: номер маршрута, фразы, задания, сумма, громкость. */
    public int n;
    /** Секунды или высота звука. */
    public float f = 3;
    public ItemStack item = ItemStack.EMPTY;

    public Act() {}

    public Act(Kind k) {
        kind = k;
        switch (k) {
            case ANIM -> s = "wave";
            case FACE -> s = "joy";
            case SOUND -> {
                s = "npc_live:whistle";
                n = 100;
                f = 1;
            }
            case MONEY -> n = 10;
            case WAIT -> f = 2;
            default -> {}
        }
    }

    public static Act of(Kind k, String s, float f) {
        Act a = new Act(k);
        a.s = s;
        a.f = f;
        return a;
    }

    public CompoundTag save(HolderLookup.Provider r) {
        CompoundTag t = new CompoundTag();
        t.putString("k", kind.name());
        if (!s.isEmpty()) t.putString("s", s);
        if (n != 0) t.putInt("n", n);
        t.putFloat("f", f);
        if (!item.isEmpty()) t.put("i", item.save(r));
        return t;
    }

    static Act load(CompoundTag t, HolderLookup.Provider r) {
        Act a = new Act();
        a.kind = Tags.of(Kind.class, t.getString("k"), Kind.WAIT);
        a.s = Tags.cut(t.getString("s"), 256);
        if (a.kind == Kind.SOUND) a.s = com.npclive.Legacy.sound(a.s);
        a.n = t.getInt("n");
        a.f = Tags.num(t.getFloat("f"), 0, 3600);
        if (t.contains("i")) a.item = ItemStack.parseOptional(r, t.getCompound("i"));
        return a;
    }

    public static ListTag save(List<Act> l, HolderLookup.Provider r) {
        ListTag t = new ListTag();
        for (Act a : l) t.add(a.save(r));
        return t;
    }

    public static void load(List<Act> to, CompoundTag t, String name, HolderLookup.Provider r) {
        to.clear();
        for (Tag e : t.getList(name, Tag.TAG_COMPOUND)) if (to.size() < MAX) to.add(load((CompoundTag) e, r));
    }
}
