package com.mycloset.wear;

import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Где стоят прилавки. Рядом с прилавком вешалка и зеркало становятся магазином, без него — домашние. */
public final class Shops {
    public static final int RADIUS = 16;
    private static final Map<Level, Set<BlockPos>> ALL = new WeakHashMap<>();

    private static synchronized Set<BlockPos> of(Level l) { return ALL.computeIfAbsent(l, k -> ConcurrentHashMap.newKeySet()); }
    public static void add(Level l, BlockPos p) { of(l).add(p.immutable()); }
    public static void remove(Level l, BlockPos p) { of(l).remove(p); }

    /** Ближайший прилавок или null. */
    @Nullable
    public static BlockPos near(Level l, BlockPos p) {
        BlockPos best = null;
        double d = RADIUS * RADIUS + 1;
        for (BlockPos q : of(l)) {
            double e = q.distSqr(p);
            if (e < d) {
                d = e;
                best = q;
            }
        }
        return best;
    }

    private Shops() {}
}
