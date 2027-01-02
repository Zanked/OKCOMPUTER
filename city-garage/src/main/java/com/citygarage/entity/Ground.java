package com.citygarage.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Высота земли под точкой. */
public final class Ground {
    /** Верх самого высокого блока под точкой между low и high; NaN — пусто. */
    public static double height(Level level, double x, double z, double high, double low) {
        int bx = Mth.floor(x), bz = Mth.floor(z);
        double fx = x - bx, fz = z - bz;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = Mth.floor(high); y >= Mth.floor(low) - 1; y--) {
            BlockState s = level.getBlockState(p.set(bx, y, bz));
            if (s.isAir()) continue;
            VoxelShape shape = s.getCollisionShape(level, p);
            if (shape.isEmpty()) continue;
            double top = Double.NaN;
            for (AABB a : shape.toAabbs()) {
                double t = y + a.maxY;
                if (fx >= a.minX - 1e-4 && fx <= a.maxX + 1e-4 && fz >= a.minZ - 1e-4 && fz <= a.maxZ + 1e-4 && t <= high + 1e-4 && !(t <= top)) top = t;
            }
            if (top == top && top >= low) return top;
        }
        return Double.NaN;
    }

    private Ground() {}
}
