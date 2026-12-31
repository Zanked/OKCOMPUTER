package com.zhiteli.talk;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/** Событие: когда случилось — что сделать. */
public final class Rule {
    public enum When { NEAR, FAR, CLICK, HIT, TALKED, TAKEN, DONE, FAILED, HOUR, EVERY, RAIN, DAWN, DUSK }

    public static final int MAX = 24;
    public When when = When.NEAR;
    /** Радиус, час, секунды или номер задания — смотря по событию. */
    public int n = 4;
    /** Не чаще, чем раз в столько секунд. */
    public int rest = 20;
    public final List<Act> acts = new ArrayList<>();

    CompoundTag save(HolderLookup.Provider r) {
        CompoundTag t = new CompoundTag();
        t.putString("w", when.name());
        t.putInt("n", n);
        t.putInt("rest", rest);
        t.put("acts", Act.save(acts, r));
        return t;
    }

    static Rule load(CompoundTag t, HolderLookup.Provider r) {
        Rule u = new Rule();
        u.when = Tags.of(When.class, t.getString("w"), When.NEAR);
        u.n = Math.max(0, Math.min(3600, t.getInt("n")));
        u.rest = Math.max(0, Math.min(86400, t.getInt("rest")));
        Act.load(u.acts, t, "acts", r);
        return u;
    }
}
