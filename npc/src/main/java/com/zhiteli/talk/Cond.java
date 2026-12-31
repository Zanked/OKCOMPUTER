package com.zhiteli.talk;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** Когда фраза или ответ видны. */
public final class Cond {
    public enum Kind { ALWAYS, LINK, FIRST, NEW, ACTIVE, DONE, ITEM, MONEY, DAY, NIGHT, RAIN }

    public Kind kind = Kind.ALWAYS;
    /** Номер задания или сколько нужно. */
    public int n;
    public ItemStack item = ItemStack.EMPTY;

    public Cond() {}
    public Cond(Kind k, int n) {
        kind = k;
        this.n = n;
    }

    CompoundTag save(HolderLookup.Provider r) {
        CompoundTag t = new CompoundTag();
        t.putString("k", kind.name());
        t.putInt("n", n);
        if (!item.isEmpty()) t.put("i", item.save(r));
        return t;
    }

    static Cond load(CompoundTag t, HolderLookup.Provider r) {
        Cond c = new Cond(Tags.of(Kind.class, t.getString("k"), Kind.ALWAYS), t.getInt("n"));
        if (t.contains("i")) c.item = ItemStack.parseOptional(r, t.getCompound("i"));
        return c;
    }
}
