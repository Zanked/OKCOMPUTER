package com.cityvehicles.rail;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Укладка пути между двумя точками: дуга, прямая, дуга (или три дуги, если места мало). Так получается всё сразу: прямая, сдвиг
 * вбок, поворот на любой угол, разворот и петля. Направления — восемь, через 45°. Одинаково считается для подсветки и на сервере.
 */
public final class RailPlan {
    public static final double MAX = 160;
    private static final double SLOPE = 0.25, FULL = Math.PI * 2;
    /** Радиусы от плавного к крутому; разворот самым крутым занимает 16 блоков в ширину. */
    private static final double[] RADII = {24, 20, 16, 12, 10, 8};

    public final List<RailPiece> pieces = new ArrayList<>();
    /** Почему так не положить; null — всё хорошо. */
    public String error;
    public double length;
    public Vec3 end;
    public int endDir;
    /** Где мешают блоки и где поезд заденет стены. */
    public final List<BlockPos> blocked = new ArrayList<>(), tight = new ArrayList<>();

    /** Отрезок будущего пути: прямая (r = 0) или дуга. */
    private record Seg(double x, double z, double dx, double dz, double len, double r, int turn) {}
    /** Вариант: повороты a и c (со знаком, направо — плюс), между ними прямая b или дуга b. */
    private record Way(int from, int to, double r, double a, double b, double c, boolean arcs, double length, double cost) {}

    public int items() { return (int) Math.ceil(length - 1e-6); }

    /** Направление 0…7: как взгляд игрока, 0 — юг, 2 — запад, 4 — север, 6 — восток. */
    public static int heading(float yaw) { return Math.floorMod(Mth.floor(yaw / 45F + 0.5F), 8); }

    /** Направление ближайшее к вектору; −1 — под другим углом. */
    public static int heading(double x, double z) {
        int h = heading((float) Math.toDegrees(Math.atan2(-x, z)));
        Vec3 d = dir(h);
        return d.x * x + d.z * z > 0.99995 * Math.hypot(x, z) ? h : -1;
    }

    public static Vec3 dir(int h) {
        double k = (h & 1) == 0 ? 1 : Math.sqrt(0.5);
        int x = h == 0 || h == 4 ? 0 : h < 4 ? -1 : 1, z = h == 2 || h == 6 ? 0 : h == 7 || h < 2 ? 1 : -1;
        return new Vec3(x * k, 0, z * k);
    }

    /**
     * Варианты от лучшего к худшему.
     *
     * @param dir куда идёт путь из начала; −1 — начало свободное
     * @param want куда смотрел игрок, когда ставил начало
     * @param into куда путь смотрит в конце; −1 — как удобнее
     * @param look куда игрок смотрит сейчас
     */
    public static List<RailPlan> make(Vec3 p, int dir, int want, Vec3 q, int into, int look) {
        List<RailPlan> out = new ArrayList<>();
        if (Math.hypot(q.x - p.x, q.z - p.z) < 0.9) {
            RailPlan r = new RailPlan();
            r.error = "short";
            r.end = q;
            out.add(r);
            return out;
        }
        List<Way> all = new ArrayList<>();
        for (int f = 0; f < 8; f++) for (int t = 0; t < 8; t++) {
            if (dir >= 0 && f != dir || into >= 0 && t != into) continue;
            double plus = (dir >= 0 ? 0 : (f == want ? 0 : 5) + (f & 1) * 2) + (into >= 0 ? 0 : (t == look ? 0 : 5) + (t & 1) * 2);
            for (double r : RADII) ways(all, p, f, q, t, r, plus + (24 - r) * 0.3);
        }
        all.sort((a, b) -> Double.compare(a.cost, b.cost));
        List<Way> got = new ArrayList<>();
        for (Way w : all) {                                                  // запасные варианты — по-настоящему другие, а не тот же путь чуть круче
            boolean same = false;
            for (Way g : got) same |= g.from == w.from && g.to == w.to && Math.signum(g.a) == Math.signum(w.a) && Math.signum(g.c) == Math.signum(w.c) && Math.abs(g.r - w.r) < 7;
            if (same) continue;
            got.add(w);
            out.add(lay(p, q, w));
            if (got.size() >= 4) break;
        }
        return out;
    }

    private static double arc(double from, double to, int side) {
        double a = side * (to - from) % FULL;
        if (a < 0) a += FULL;
        return a > FULL - 1e-5 || a < 1e-5 ? 0 : a;
    }

    private static void way(List<Way> all, int f, int t, double r, double a, double b, double c, boolean arcs, double plus) {
        double turn = Math.abs(a) + Math.abs(c) + (arcs ? Math.abs(b) : 0), len = r * turn + (arcs ? 0 : b);
        if (turn < 7.6) all.add(new Way(f, t, r, a, b, c, arcs, len, len + turn * 2.5 + plus));
    }

    /** Все способы доехать дугами одного радиуса. */
    private static void ways(List<Way> all, Vec3 p, int f, Vec3 q, int t, double r, double plus) {
        Vec3 d = dir(f), e = dir(t);
        double ad = Math.atan2(d.z, d.x), ae = Math.atan2(e.z, e.x);
        for (int s = -1; s <= 1; s += 2) {
            double x = p.x - d.z * s * r, z = p.z + d.x * s * r;
            for (int k = -1; k <= 1; k += 2) {
                double vx = q.x - e.z * k * r - x, vz = q.z + e.x * k * r - z, far = Math.hypot(vx, vz), to = Math.atan2(vz, vx);
                if (s == k) {
                    double m = far < 1e-6 ? ad : to;
                    way(all, f, t, r, s * arc(ad, m, s), far, s * arc(m, ae, s), false, plus);
                    if (far < 4 * r - 1e-6 && far > 1e-6) for (int i = -1; i <= 1; i += 2) {
                        double u = to + i * Math.acos(far / (4 * r)), cx = x + Math.cos(u) * 2 * r, cz = z + Math.sin(u) * 2 * r, w = Math.atan2(z + vz - cz, x + vx - cx);
                        double m1 = u + s * Math.PI / 2, m2 = w - s * Math.PI / 2;          // куда смотрим на стыках дуг
                        way(all, f, t, r, s * arc(ad, m1, s), -s * arc(m1, m2, -s), s * arc(m2, ae, s), true, plus + 4);
                    }
                } else if (far >= 2 * r - 1e-9) {
                    double b = Math.sqrt(Math.max(0, far * far - 4 * r * r)), m = to + s * Math.atan2(2 * r, b);
                    way(all, f, t, r, s * arc(ad, m, s), b, k * arc(m, ae, k), false, plus);
                }
            }
        }
    }

    private static double clean(double v) { return Math.abs(v) < 1e-7 ? 0 : Math.abs(v) > 1 - 1e-9 ? Math.signum(v) : v; }

    private static RailPlan lay(Vec3 p, Vec3 q, Way w) {
        RailPlan r = new RailPlan();
        r.length = w.length;
        r.end = q;
        r.endDir = w.to;
        if (r.length > MAX) r.error = "long";
        else if (Math.abs(q.y - p.y) > r.length * SLOPE + 1e-6) r.error = "steep";
        if (r.error != null) return r;
        Vec3 d = dir(w.from);
        double x = p.x, z = p.z, h = Math.atan2(d.z, d.x), at = 0;
        double[] part = {w.a, w.b, w.c};
        for (int i = 0; i < 3; i++) {
            double v = part[i], dx = clean(Math.cos(h)), dz = clean(Math.sin(h));
            if (i == 1 && !w.arcs) {
                if (v < 0.01) continue;
                straight(r, new Seg(x, z, dx, dz, v, 0, 0), at, p.y, q.y);
                x += dx * v;
                z += dz * v;
                at += v;
            } else if (v != 0) {
                int side = v > 0 ? 1 : -1;
                double a = Math.abs(v), nx = -dz * side, nz = dx * side;
                arc(r, new Seg(x, z, dx, dz, a * w.r, w.r, side), at, p.y, q.y);
                x += nx * w.r * (1 - Math.cos(a)) + dx * w.r * Math.sin(a);
                z += nz * w.r * (1 - Math.cos(a)) + dz * w.r * Math.sin(a);
                h += v;
                at += a * w.r;
            }
        }
        if (Math.hypot(x - q.x, z - q.z) > 0.02) r.error = "short";
        return r;
    }

    private void add(Vec3 a, double ax, double az, Vec3 b, double bx, double bz, double v0, double v1, double from, double to) {
        pieces.add(new RailPiece(0, 0, a, ax, az, b, bx, bz, (float) v0, (float) v1, (int) Math.ceil(to - 1e-6) - (int) Math.ceil(from - 1e-6)));
    }

    /** Прямая режется по линиям через четыре блока мира: так кусок не вылезает из своего участка, а шпалы сходятся сами. */
    private static void straight(RailPlan r, Seg g, double at, double y0, double y1) {
        if (g.dx != 0 && g.dz != 0) {                                        // наискосок: просто куски до четырёх блоков, шпалы чуть растягиваются
            int n = Math.max(1, (int) Math.ceil(g.len / 4 - 1e-6));
            double l = g.len / n;
            for (int i = 0; i < n; i++) {
                Vec3 a = new Vec3(g.x + g.dx * l * i, Mth.lerp((at + l * i) / r.length, y0, y1), g.z + g.dz * l * i), b = new Vec3(g.x + g.dx * l * (i + 1), Mth.lerp((at + l * (i + 1)) / r.length, y0, y1), g.z + g.dz * l * (i + 1));
                r.add(a, g.dx, g.dz, b, g.dx, g.dz, 0, l < 1 ? l : Math.max(2, Math.round(l / 2) * 2), at + l * i, at + l * (i + 1));
            }
            return;
        }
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
            double a = g.len / g.r * i / n, c = Math.cos(a), s = Math.sin(a), tx = clean(g.dx * c + nx * s), tz = clean(g.dz * c + nz * s);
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
