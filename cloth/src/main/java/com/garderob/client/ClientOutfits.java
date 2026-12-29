package com.garderob.client;

import com.garderob.net.Net;
import com.garderob.wear.Cloth;
import com.garderob.wear.Outfit;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/** Кто во что одет, по номеру сущности. */
public final class ClientOutfits {
    private static final Map<Integer, Net.Wear> ALL = new HashMap<>();
    private static final int[] SEEN = new int[Cloth.PLACES];
    /** Чужой наряд для отражения в зеркале; null — как есть. */
    static int[] force;

    static void put(Net.Wear v) { ALL.put(v.entity(), v); }
    static void clear() { ALL.clear(); }
    static Net.Wear get(Entity e) { return ALL.get(e.getId()); }
    static Net.Wear mine() { return Minecraft.getInstance().player == null ? null : ALL.get(Minecraft.getInstance().player.getId()); }

    /** Что видно на игроке: номера вещей на трёх местах; null — одежды нет. */
    public static int[] seen(Entity e) {
        if (force != null) return force;
        Net.Wear v = ALL.get(e.getId());
        if (v == null) return null;
        boolean any = false;
        for (int k = 0; k < Cloth.PLACES; k++) {
            SEEN[k] = k == Cloth.HEAD && !v.hood() ? -1 : Outfit.seen(v.worn(), v.trial(), k);
            any |= SEEN[k] >= 0;
        }
        return any ? SEEN : null;
    }

    public static boolean covers(Entity e, int kind) {
        int[] s = seen(e);
        return s != null && s[kind] >= 0;
    }

    /** Прячет ли шапка волосы второго слоя скина. */
    public static boolean hides(Entity e) {
        int[] s = seen(e);
        Cloth c = s == null ? null : Cloth.of(s[Cloth.HEAD]);
        return c != null && !c.light();
    }

    private ClientOutfits() {}
}
