package com.npclive.entity;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Дорога между двумя точками. Ищется один раз, когда маршрут поменяли или путь загородили, а потом житель просто идёт
 * по готовым точкам: каждый такт ничего не ищется.
 */
public final class Paths {
    private static final int LIMIT = 2600, REACH = 72;

    private static final class Node {
        final int x, y, z;
        final double h;
        double g, f;
        Node from;
        boolean done;
        Node(int x, int y, int z, double h) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.h = h;
        }
        Vec3 at() { return new Vec3(x + 0.5, h, z + 0.5); }
    }

    public static boolean door(BlockState s) { return s.getBlock() instanceof DoorBlock || s.getBlock() instanceof FenceGateBlock; }
    public static boolean open(BlockState s) { return s.hasProperty(BlockStateProperties.OPEN) && s.getValue(BlockStateProperties.OPEN); }

    private static boolean free(Level lv, BlockPos p, boolean doors) {
        BlockState s = lv.getBlockState(p);
        return s.isAir() || door(s) && (doors || open(s)) || s.getFluidState().isEmpty() && s.getCollisionShape(lv, p).isEmpty();
    }

    /** На какой высоте стоят в этой клетке; NaN — стоять нельзя. */
    static double floor(Level lv, int x, int y, int z, boolean doors) {
        BlockPos p = new BlockPos(x, y, z);
        if (!free(lv, p.above(), doors)) return Double.NaN;
        BlockState s = lv.getBlockState(p);
        if (!s.getFluidState().isEmpty()) return Double.NaN;
        if (!free(lv, p, doors)) {
            VoxelShape c = s.getCollisionShape(lv, p);
            double m = c.max(Direction.Axis.Y);
            return m <= 0.6 ? y + m : Double.NaN;
        }
        BlockPos b = p.below();
        BlockState u = lv.getBlockState(b);
        if (door(u)) return Double.NaN;
        VoxelShape c = u.getCollisionShape(lv, b);
        if (c.isEmpty()) return Double.NaN;
        double m = c.max(Direction.Axis.Y);
        return m > 0.6 && m <= 1.001 ? y - 1 + m : Double.NaN;
    }

    private static Node near(Level lv, Vec3 v, boolean doors) {
        int x = Mth.floor(v.x), y = Mth.floor(v.y + 0.05), z = Mth.floor(v.z);
        Node best = null;
        double top = 1e9;
        for (int r = 0; r <= 1; r++) {
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) for (int dy = 1; dy >= -2; dy--) {
                double h = floor(lv, x + dx, y + dy, z + dz, doors);
                if (Double.isNaN(h)) continue;
                double d = v.distanceToSqr(x + dx + 0.5, h, z + dz + 0.5);
                if (d < top) {
                    top = d;
                    best = new Node(x + dx, y + dy, z + dz, h);
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    /** Точки от a до b включительно. Если дороги нет — прямая: житель всё равно дойдёт. */
    public static List<Vec3> find(Level lv, Vec3 a, Vec3 b, boolean doors) {
        List<Vec3> line = List.of(a, b);
        if (a.distanceToSqr(b) < 0.04 || a.distanceToSqr(b) > REACH * REACH || !lv.hasChunksAt(BlockPos.containing(a).offset(-1, 0, -1), BlockPos.containing(b).offset(1, 0, 1))) return line;
        Node s = near(lv, a, doors), e = near(lv, b, doors);
        if (s == null || e == null) return line;
        Long2ObjectOpenHashMap<Node> seen = new Long2ObjectOpenHashMap<>();
        PriorityQueue<Node> open = new PriorityQueue<>((p, q) -> Double.compare(p.f, q.f));
        s.f = s.at().distanceTo(e.at());
        seen.put(BlockPos.asLong(s.x, s.y, s.z), s);
        open.add(s);
        Node end = null;
        int n = 0;
        while (!open.isEmpty() && n < LIMIT) {
            Node c = open.poll();
            if (c.done) continue;
            c.done = true;
            n++;
            if (c.x == e.x && c.y == e.y && c.z == e.z) {
                end = c;
                break;
            }
            Node[] side = new Node[4];
            for (int i = 0; i < 8; i++) {
                int dx, dz;
                if (i < 4) {
                    dx = i == 0 ? 1 : i == 1 ? -1 : 0;
                    dz = i == 2 ? 1 : i == 3 ? -1 : 0;
                } else {
                    dx = i < 6 ? 1 : -1;
                    dz = i % 2 == 0 ? 1 : -1;
                    Node p = side[dx > 0 ? 0 : 1], q = side[dz > 0 ? 2 : 3];
                    if (p == null || q == null || Math.abs(p.h - c.h) > 0.01 || Math.abs(q.h - c.h) > 0.01) continue;
                }
                int x = c.x + dx, z = c.z + dz;
                if (!lv.hasChunk(x >> 4, z >> 4)) continue;
                Node to = null;
                for (int dy = 1; dy >= -2 && to == null; dy--) {
                    double h = floor(lv, x, c.y + dy, z, doors);
                    if (Double.isNaN(h) || h - c.h > 1.05 || c.h - h > 2.05) continue;
                    if (h - c.h > 0.6 && !free(lv, new BlockPos(c.x, c.y + 2, c.z), doors)) continue;     // над головой нет места шагнуть
                    if (i >= 4 && Math.abs(h - c.h) > 0.01) break;
                    long k = BlockPos.asLong(x, c.y + dy, z);
                    to = seen.get(k);
                    if (to == null) {
                        to = new Node(x, c.y + dy, z, h);
                        to.g = Double.MAX_VALUE;
                        seen.put(k, to);
                    }
                }
                if (to == null) continue;
                if (i < 4) side[i] = to;
                if (to.done) continue;
                double cost = (i < 4 ? 1 : 1.42) + Math.abs(to.h - c.h) * 0.8 + (door(lv.getBlockState(new BlockPos(to.x, to.y, to.z))) ? 0.6 : 0);
                if (c.g + cost < to.g) {
                    to.g = c.g + cost;
                    to.f = to.g + Math.hypot(to.x - e.x, to.z - e.z) + Math.abs(to.h - e.h) * 0.8;
                    to.from = c;
                    open.add(to);
                }
            }
        }
        if (end == null) return line;
        ArrayDeque<Vec3> way = new ArrayDeque<>();
        for (Node q = end; q != null; q = q.from) way.addFirst(q.at());
        List<Vec3> l = new ArrayList<>(way);
        l.set(0, a);
        l.set(l.size() - 1, b);
        if (l.size() == 1) return line;
        return Collections.unmodifiableList(pull(lv, l, doors));
    }

    /** Убирает лишние повороты: где видно прямо по ровному месту, там и идёт прямо. */
    private static List<Vec3> pull(Level lv, List<Vec3> l, boolean doors) {
        List<Vec3> o = new ArrayList<>();
        int i = 0;
        o.add(l.get(0));
        while (i < l.size() - 1) {
            int j = i + 1;
            for (int k = Math.min(l.size() - 1, i + 24); k > i + 1; k--) if (straight(lv, l.get(i), l.get(k))) {
                j = k;
                break;
            }
            o.add(l.get(j));
            i = j;
        }
        return o;
    }

    private static boolean straight(Level lv, Vec3 a, Vec3 b) {
        if (Math.abs(a.y - b.y) > 0.01) return false;
        double d = a.distanceTo(b), nx = -(b.z - a.z) / d * 0.32, nz = (b.x - a.x) / d * 0.32;
        int n = Math.max(1, Mth.ceil(d / 0.3));
        for (int i = 0; i <= n; i++) for (int s = -1; s <= 1; s += 2) {
            double k = i / (double) n, x = a.x + (b.x - a.x) * k + nx * s, z = a.z + (b.z - a.z) * k + nz * s;
            BlockPos p = BlockPos.containing(x, a.y + 0.05, z);
            if (door(lv.getBlockState(p))) return false;
            double h = floor(lv, p.getX(), p.getY(), p.getZ(), false);
            if (Double.isNaN(h) || Math.abs(h - a.y) > 0.07) return false;
        }
        return true;
    }

    /** Высота на отрезке: по лестнице — ровно в горку, на ступеньку — коротким шагом посередине. */
    static double height(Level lv, Vec3 a, Vec3 b, double k) {
        double dy = b.y - a.y;
        if (Math.abs(dy) < 0.02) return a.y + dy * k;
        BlockPos p = BlockPos.containing(b.x, Math.max(a.y, b.y) - 0.5, b.z), q = BlockPos.containing(a.x, Math.max(a.y, b.y) - 0.5, a.z);
        if (lv.getBlockState(p).getBlock() instanceof StairBlock || lv.getBlockState(q).getBlock() instanceof StairBlock) return a.y + dy * k;
        double t = Mth.clamp((k - (dy > 0 ? 0.22 : 0.40)) / 0.38, 0, 1);
        return a.y + dy * t * t * (3 - 2 * t);
    }

    private Paths() {}
}
