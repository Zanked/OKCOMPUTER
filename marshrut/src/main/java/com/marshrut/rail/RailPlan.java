package com.marshrut.rail;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Укладка пути между двумя точками: прямая, плавный сдвиг вбок или поворот на 90°. Одинаково считается для подсветки и на сервере. */
public final class RailPlan {
    public static final double TURN = 12, WIDE = 24, MAX = 160;
    private static final double SLOPE = 0.25;

    public final List<RailPiece> pieces = new ArrayList<>();
    /** Почему так не положить; null — всё хорошо. */
    public String error;
    public double length;
    public Vec3 end;
    public Direction endDir;
    /** Где мешают блоки и где поезд заденет стены. */
    public final List<BlockPos> blocked = new ArrayList<>(), tight = new ArrayList<>();

    /** Отрезок будущего пути: прямая (r = 0) или дуга. */
    private record Seg(double x, double z, double dx, double dz, double len, double r, int turn) {}

    public int items() { return (int) Math.ceil(length - 1e-6); }

    /**
     * @param dir куда идёт путь из начала; null — начало свободное, направление можно выбрать
     * @param want куда смотрел игрок, когда ставил начало
     * @param into куда путь должен смотреть в конце; null — как удобнее
     * @param look куда игрок смотрит сейчас
     */
    public static RailPlan make(Vec3 p, Direction dir, Direction want, Vec3 q, Direction into, Direction look) {
        RailPlan best = null;
        if (dir != null) best = one(p, dir, q, into, look);
        else {
            Direction[] all = {want, want.getClockWise(), want.getCounterClockWise(), want.getOpposite()};
            for (Direction d : all) {
                RailPlan r = one(p, d, q, into, look);
                if (r.error == null && (best == null || best.error != null || r.length < best.length - 6)) best = r;
                else if (best == null) best = r;
            }
        }
        return best;
    }

    private static RailPlan fail(RailPlan r, String key) {
        r.error = key;
        return r;
    }

    private static RailPlan one(Vec3 p, Direction d, Vec3 q, Direction into, Direction look) {
        RailPlan r = new RailPlan();
        double dx = d.getStepX(), dz = d.getStepZ(), f = (q.x - p.x) * dx + (q.z - p.z) * dz, l = (q.x - p.x) * -dz + (q.z - p.z) * dx, al = Math.abs(l);
        if (Math.hypot(f, l) < 0.9) return fail(r, "short");
        List<Seg> s = new ArrayList<>();
        int side = l > 0 ? 1 : -1;                                           // 1 — направо
        Direction turned = side > 0 ? d.getClockWise() : d.getCounterClockWise();
        if (al < 0.01) {
            if (f < 0) return fail(r, "behind");
            if (into != null && into != d) return fail(r, "angle");
            s.add(new Seg(p.x, p.z, dx, dz, f, 0, 0));
            r.endDir = d;
        } else {
            double shift = f > 0 ? (f * f + al * al) / (4 * al) : 0, turn = Math.min(Math.min(f, al), WIDE);
            boolean canShift = shift >= TURN && al < f && (into == null || into == d), canTurn = turn >= TURN && (into == null || into == turned);
            if (!canShift && !canTurn) return fail(r, f <= 0 ? "behind" : "tight");
            if (canShift && canTurn) canTurn = look == turned || look != d && al >= 10;
            if (canTurn) {
                double lead = f - turn, tail = al - turn, x = p.x + dx * lead, z = p.z + dz * lead;
                if (lead > 0.01) s.add(new Seg(p.x, p.z, dx, dz, lead, 0, 0));
                s.add(new Seg(x, z, dx, dz, Math.PI / 2 * turn, turn, side));
                if (tail > 0.01) s.add(new Seg(q.x - turned.getStepX() * tail, q.z - turned.getStepZ() * tail, turned.getStepX(), turned.getStepZ(), tail, 0, 0));
                r.endDir = turned;
            } else {
                double rad = Math.min(shift, 30), run = Math.sqrt(Math.max(0, 4 * al * rad - al * al)), lead = (f - run) / 2, a = Math.asin(Mth.clamp(run / (2 * rad), 0, 1)), x = p.x + dx * lead, z = p.z + dz * lead;
                if (lead > 0.01) s.add(new Seg(p.x, p.z, dx, dz, lead, 0, 0));
                s.add(new Seg(x, z, dx, dz, a * rad, rad, side));
                double nx = -dz * side, nz = dx * side, c = Math.cos(a), n = Math.sin(a);
                s.add(new Seg(x + dx * run / 2 + nx * al / 2, z + dz * run / 2 + nz * al / 2, dx * c + nx * n, dz * c + nz * n, a * rad, rad, -side));
                if (lead > 0.01) s.add(new Seg(q.x - dx * lead, q.z - dz * lead, dx, dz, lead, 0, 0));
                r.endDir = d;
            }
        }
        for (Seg g : s) r.length += g.len;
        r.end = q;
        if (r.length > MAX) return fail(r, "long");
        if (Math.abs(q.y - p.y) > r.length * SLOPE + 1e-6) return fail(r, "steep");
        double at = 0;
        for (Seg g : s) {
            if (g.r == 0) straight(r, g, at, p.y, q.y);
            else arc(r, g, at, p.y, q.y);
            at += g.len;
        }
        return r;
    }

    private void add(Vec3 a, double ax, double az, Vec3 b, double bx, double bz, double v0, double v1, double from, double to) {
        pieces.add(new RailPiece(0, a, ax, az, b, bx, bz, (float) v0, (float) v1, (int) Math.ceil(to - 1e-6) - (int) Math.ceil(from - 1e-6)));
    }

    /** Прямая режется по линиям через четыре блока мира: так кусок не вылезает из своего участка, а шпалы сходятся сами. */
    private static void straight(RailPlan r, Seg g, double at, double y0, double y1) {
        boolean alongX = Math.abs(g.dx) > 0.5;
        double c0 = alongX ? g.x : g.z, sign = alongX ? g.dx : g.dz, done = 0;
        while (done < g.len - 1e-4) {
            double c = c0 + sign * done, next = sign > 0 ? Math.floor(c / 4 + 1e-6) * 4 + 4 : Math.ceil(c / 4 - 1e-6) * 4 - 4, step = Math.min(g.len - done, Math.abs(next - c)), base = sign > 0 ? Math.floor(c / 4 + 1e-6) * 4 : Math.ceil(c / 4 - 1e-6) * 4 - 4;
            Vec3 a = new Vec3(g.x + g.dx * done, Mth.lerp((at + done) / r.length, y0, y1), g.z + g.dz * done), b = new Vec3(g.x + g.dx * (done + step), Mth.lerp((at + done + step) / r.length, y0, y1), g.z + g.dz * (done + step));
            r.add(a, g.dx, g.dz, b, g.dx, g.dz, Mth.clamp(c - base, 0, 4), Mth.clamp(c + sign * step - base, 0, 4), at + done, at + done + step);
            done += step;
        }
    }

    private static void arc(RailPlan r, Seg g, double at, double y0, double y1) {
        int n = Math.max(1, (int) Math.round(g.len / 2));
        double nx = -g.dz * g.turn, nz = g.dx * g.turn, cx = g.x + nx * g.r, cz = g.z + nz * g.r;
        Vec3 last = null;
        double lx = 0, lz = 0;
        for (int i = 0; i <= n; i++) {
            double a = g.len / g.r * i / n, c = Math.cos(a), s = Math.sin(a), tx = g.dx * c + nx * s, tz = g.dz * c + nz * s;
            Vec3 p = new Vec3(cx - nx * g.r * c + g.dx * g.r * s, Mth.lerp((at + g.len * i / n) / r.length, y0, y1), cz - nz * g.r * c + g.dz * g.r * s);
            if (last != null) r.add(last, lx, lz, p, tx, tz, 0, 2, at + g.len * (i - 1) / n, at + g.len * i / n);
            last = p;
            lx = tx;
            lz = tz;
        }
    }

    /** Свободна ли клетка для рельс: воздух, трава, снег и сами рельсы. */
    public static boolean free(BlockGetter lv, BlockPos p) {
        BlockState s = lv.getBlockState(p);
        return s.getBlock() instanceof RailBlock || s.canBeReplaced() && s.getFluidState().isEmpty() || weed(lv, p, s);
    }

    /** Цветок или росток: его можно убрать. */
    public static boolean weed(BlockGetter lv, BlockPos p, BlockState s) {
        return !s.isAir() && s.getFluidState().isEmpty() && s.getDestroySpeed(lv, p) == 0 && s.getCollisionShape(lv, p).isEmpty() && !s.hasBlockEntity();
    }

    /** Проверяет место: чужие блоки на пути и тесные стены, которые заденет поезд. */
    public RailPlan check(Level lv) {
        if (error != null) return this;
        java.util.Set<BlockPos> own = new java.util.HashSet<>(), seen = new java.util.HashSet<>();
        for (RailPiece p : pieces) own.addAll(p.cells().keySet());
        for (BlockPos c : own) if (lv.isOutsideBuildHeight(c) || !lv.isLoaded(c) || !free(lv, c)) blocked.add(c);
        if (!blocked.isEmpty()) error = "blocked";
        for (BlockPos c : blocked) if (!lv.isLoaded(c)) error = "away";       // начало так далеко, что мир там уже не загружен
        for (RailPiece p : pieces) {
            double turn = Math.acos(Mth.clamp(p.ax * p.bx + p.az * p.bz, -1, 1)) / p.length, half = 1.4 + 6.8 * turn;
            for (double t = 0; t < 1; t += 0.9 / Math.max(1, p.length)) {
                Vec3 c = p.at(t), d = p.dir(t);
                for (int k = -3; k <= 3; k++) for (int y = 0; y < 4; y++) {
                    BlockPos q = BlockPos.containing(c.x - d.z * half * k / 3, c.y + 0.3 + y * 1.1, c.z + d.x * half * k / 3);
                    if (own.contains(q) || tight.size() > 160 || !seen.add(q)) continue;
                    BlockState s = lv.getBlockState(q);
                    if (!s.getCollisionShape(lv, q).isEmpty() && !(s.getBlock() instanceof RailBlock)) tight.add(q);
                }
            }
        }
        return this;
    }

    private RailPlan() {}
}
