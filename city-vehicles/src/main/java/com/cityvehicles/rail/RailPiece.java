package com.cityvehicles.rail;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Кусок пути до четырёх блоков: два конца с направлениями. Рисуется семью гранями, сколько бы блоков ни накрыл.
 * v0, v1 — какая часть картинки со шпалами на него ложится, в блоках.
 */
public final class RailPiece {
    /** Половина ширины полотна. */
    public static final double HALF = 1.5;
    public final int id, items;
    /** Что положено за один раз — один и тот же номер; 0 — рельсы из старой версии. */
    public final int run;
    public final Vec3 a, b;
    public final double ax, az, bx, bz, length;
    public final float v0, v1;
    private Map<BlockPos, Float> cells;
    private List<BlockPos> carriers;

    public RailPiece(int id, int run, Vec3 a, double ax, double az, Vec3 b, double bx, double bz, float v0, float v1, int items) {
        this.id = id;
        this.run = run;
        this.a = a;
        this.b = b;
        this.ax = ax;
        this.az = az;
        this.bx = bx;
        this.bz = bz;
        this.v0 = v0;
        this.v1 = v1;
        this.items = items;
        length = Math.max(1e-3, a.distanceTo(b));
    }

    public RailPiece id(int n, int run) { return new RailPiece(n, run, a, ax, az, b, bx, bz, v0, v1, items); }

    /** Лежит в том же куске, что положили за один раз. У старых рельсов — если номера идут подряд, а концы сходятся. */
    public boolean mate(RailPiece o) { return run != 0 || o.run != 0 ? run == o.run : Math.abs(id - o.id) == 1 && (a.distanceToSqr(o.b) < 1e-3 || b.distanceToSqr(o.a) < 1e-3); }

    /** Точка пути: t от 0 до 1. На повороте — по дуге, а не по хорде. */
    public Vec3 at(double t) {
        double l = Math.hypot(b.x - a.x, b.z - a.z), t2 = t * t, t3 = t2 * t, h0 = 2 * t3 - 3 * t2 + 1, h1 = t3 - 2 * t2 + t, h2 = -2 * t3 + 3 * t2, h3 = t3 - t2;
        return new Vec3(h0 * a.x + h1 * l * ax + h2 * b.x + h3 * l * bx, Mth.lerp(t, a.y, b.y), h0 * a.z + h1 * l * az + h2 * b.z + h3 * l * bz);
    }

    /** Куда смотрит путь в этой точке (без наклона). */
    public Vec3 dir(double t) {
        Vec3 v = new Vec3(Mth.lerp(t, ax, bx), 0, Mth.lerp(t, az, bz));
        return v.lengthSqr() < 1e-9 ? new Vec3(ax, 0, az) : v.normalize();
    }

    /** Клетки под полотном и высота пути в них. */
    public Map<BlockPos, Float> cells() {
        if (cells != null) return cells;
        Map<BlockPos, float[]> m = new LinkedHashMap<>();
        int n = Math.max(2, (int) Math.ceil(length / 0.2));
        for (int i = 0; i <= n; i++) {
            double t = Mth.clamp(i / (double) n, 0.02 / length, 1 - 0.02 / length);
            Vec3 p = at(t), d = dir(t);
            for (int k = -5; k <= 5; k++) {
                double o = k * 0.27;
                float[] v = m.computeIfAbsent(BlockPos.containing(p.x - d.z * o, 0, p.z + d.x * o), q -> new float[2]);
                v[0] += (float) p.y;
                v[1]++;
            }
        }
        Map<BlockPos, Float> out = new LinkedHashMap<>();
        for (Map.Entry<BlockPos, float[]> e : m.entrySet()) {
            float y = e.getValue()[0] / e.getValue()[1];
            out.put(new BlockPos(e.getKey().getX(), Mth.floor(y + 0.13F), e.getKey().getZ()), y);
        }
        return cells = out;
    }

    /** По одной клетке на каждый участок мира 16×16×16, который задевает кусок: она рисует свою долю. */
    public List<BlockPos> carriers() {
        if (carriers != null) return carriers;
        Map<Long, BlockPos> best = new LinkedHashMap<>();
        Vec3 c = at(0.5);
        for (BlockPos p : cells().keySet()) {
            long k = BlockPos.asLong(p.getX() >> 4, 0, p.getZ() >> 4);
            BlockPos q = best.get(k);
            if (q == null || far(p, c) < far(q, c)) best.put(k, p);
        }
        return carriers = new ArrayList<>(best.values());
    }

    private static double far(BlockPos p, Vec3 c) { return Mth.square(p.getX() + 0.5 - c.x) + Mth.square(p.getZ() + 0.5 - c.z); }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("id", id);
        if (run != 0) t.putInt("run", run);
        t.putInt("n", items);
        ListTag l = new ListTag();
        for (double d : new double[]{a.x, a.y, a.z, ax, az, b.x, b.y, b.z, bx, bz, v0, v1}) l.add(net.minecraft.nbt.DoubleTag.valueOf(d));
        t.put("g", l);
        return t;
    }

    public static RailPiece load(CompoundTag t) {
        ListTag l = t.getList("g", net.minecraft.nbt.Tag.TAG_DOUBLE);
        if (l.size() < 12) return null;
        double[] d = new double[12];
        for (int i = 0; i < 12; i++) if (!Double.isFinite(d[i] = l.getDouble(i))) return null;
        RailPiece p = new RailPiece(t.getInt("id"), t.getInt("run"), new Vec3(d[0], d[1], d[2]), d[3], d[4], new Vec3(d[5], d[6], d[7]), d[8], d[9], (float) d[10], (float) d[11], t.getInt("n"));
        return p.length > 8 ? null : p;
    }
}
