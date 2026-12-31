package com.retrotech.client.places;

import com.retrotech.places.Place;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Ищет помещение вокруг игрока: воздух растекается, пока не упрётся в стены. Двери считаются стеной, даже открытые. */
final class RoomFinder {
    private static final int FAR = 64, LIMIT = 60_000;

    private static boolean wall(Level lv, BlockPos p, BlockState s) {
        if (s.isAir()) return false;
        if (s.getBlock() instanceof DoorBlock || s.getBlock() instanceof TrapDoorBlock || s.getBlock() instanceof FenceGateBlock) return true;
        return !s.getCollisionShape(lv, p).isEmpty();
    }

    /** false — снаружи или помещение слишком большое. */
    static boolean find(Level lv, BlockPos from, Place to) {
        BlockPos at = from;
        for (int i = 0; i < 3 && wall(lv, at, lv.getBlockState(at)); i++) at = at.above();
        if (wall(lv, at, lv.getBlockState(at))) return false;
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(at);
        seen.add(at);
        int x0 = at.getX(), x1 = x0, y0 = at.getY(), y1 = y0, z0 = at.getZ(), z1 = z0;
        while (!q.isEmpty()) {
            BlockPos p = q.poll();
            x0 = Math.min(x0, p.getX());
            x1 = Math.max(x1, p.getX());
            y0 = Math.min(y0, p.getY());
            y1 = Math.max(y1, p.getY());
            z0 = Math.min(z0, p.getZ());
            z1 = Math.max(z1, p.getZ());
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (seen.contains(n)) continue;
                if (Math.abs(n.getX() - at.getX()) > FAR || Math.abs(n.getZ() - at.getZ()) > FAR || Math.abs(n.getY() - at.getY()) > FAR || seen.size() > LIMIT || !lv.hasChunkAt(n)) return false;
                if (wall(lv, n, lv.getBlockState(n))) continue;
                seen.add(n);
                q.add(n);
            }
        }
        to.room = true;
        to.x = x0;
        to.y = y0;
        to.z = z0;
        to.x2 = x1;
        to.y2 = y1;
        to.z2 = z1;
        to.dim = lv.dimension().location();
        return true;
    }

    /** Потолок над отмеченным полом: до первого блока, но не выше 24. */
    static int ceiling(Level lv, Place p) {
        int top = p.y2;
        int mx = (p.x + p.x2) / 2, mz = (p.z + p.z2) / 2;
        for (int y = Math.max(p.y, p.y2) + 1; y < p.y + 24; y++) {
            BlockPos q = new BlockPos(mx, y, mz);
            if (wall(lv, q, lv.getBlockState(q))) return y - 1;
            top = y;
        }
        return Math.min(top, p.y + 5);                                       // потолка нет: двор или улица
    }

    private RoomFinder() {}
}
