package com.cityvehicles.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Из следов игрока делает дорогу для автобуса: находит место напротив знаков, сглаживает углы, ставит точки через блок. */
public final class Paths {
    /** Короче этого маршрут не бывает: автобусу негде разогнаться. */
    public static final double MIN = 14;

    public static double length(List<Vec3> p) {
        double l = 0;
        for (int i = 1; i < p.size(); i++) l += p.get(i).distanceTo(p.get(i - 1));
        return l;
    }

    public static List<Vec3> resample(List<Vec3> p, double step) {
        List<Vec3> o = new ArrayList<>();
        if (p.isEmpty()) return o;
        double total = length(p);
        int n = Math.max(1, (int) Math.round(total / step));
        double real = total / n, left = 0, next = 0;
        o.add(p.get(0));
        next = real;
        for (int i = 1; i < p.size() && o.size() < n; i++) {
            Vec3 a = p.get(i - 1), b = p.get(i);
            double d = b.distanceTo(a);
            while (left + d >= next - 1e-9 && o.size() < n) {
                o.add(d < 1e-9 ? b : a.lerp(b, Mth.clamp((next - left) / d, 0, 1)));
                next += real;
            }
            left += d;
        }
        o.add(p.get(p.size() - 1));
        return o;
    }

    /**
     * Готовая дорога от знака a до знака b. Последние шаги к знаку (с дороги на тротуар) отрезаются: автобус встаёт
     * на своей полосе дверью напротив него. null — слишком коротко.
     */
    public static List<Vec3> build(List<Vec3> raw, Vec3 a, Vec3 b) {
        if (raw.size() < 4 || length(raw) < MIN) return null;
        List<Vec3> p = resample(raw, 0.5);
        p = trim(p, b);
        Collections.reverse(p);
        p = trim(p, a);
        Collections.reverse(p);
        if (length(p) < MIN) return null;
        return resample(smooth(resample(p, 0.5), 36), 1);
    }

    /** Ближе этого середина автобуса к знаку не подъезжает: иначе он ехал бы сквозь столбик. */
    private static final double CLEAR = 2.5;

    /**
     * Приводит конец дороги к остановке. К знаку игрок подходит вплотную, а автобус должен остаться на своей полосе:
     * ищем последнее место, где игрок ещё шёл по дороге мимо знака, и оттуда ведём прямо, пока знак не окажется сбоку.
     */
    private static List<Vec3> trim(List<Vec3> p, Vec3 sign) {
        int n = p.size(), from = Math.max(12, n - 40);                       // последние 20 блоков
        for (int i = n - 1; i >= from; i--) {
            Vec3 d = heading(p, i, 6), was = heading(p, i - 4, 6), at = p.get(i);
            double dx = sign.x - at.x, dz = sign.z - at.z, along = dx * d.x + dz * d.z, side = Math.abs(dx * d.z - dz * d.x);
            if (along < -0.3 || along > 9 || side < CLEAR || side > 9 || d.x * was.x + d.z * was.z < 0.985) continue;
            List<Vec3> o = new ArrayList<>(p.subList(0, i + 1));
            for (double s = 0.5; s <= along + 0.01; s += 0.5) o.add(at.add(d.x * s, 0, d.z * s));
            return o;
        }
        // всё время шёл вплотную к знаку (или прямо на него): останавливаемся напротив и плавно отодвигаемся
        int near = n - 1;
        for (int i = from; i < n; i++) if (flat(p.get(i), sign) < flat(p.get(near), sign) - 0.05) near = i;
        List<Vec3> o = new ArrayList<>(p.subList(0, near + 1));
        Vec3 d = heading(p, Math.max(12, near - 4), 12), end = o.get(near);
        double lat = (end.x - sign.x) * d.z - (end.z - sign.z) * d.x, push = (lat < 0 ? -1 : 1) * CLEAR - lat;
        if (Math.abs(lat) >= CLEAR) return o;
        for (int i = Math.max(0, near - 24); i <= near; i++) {
            double t = Mth.clamp((i - near + 24) / 18.0, 0, 1), w = t * t * (3 - 2 * t) * push;
            o.set(i, o.get(i).add(d.z * w, 0, -d.x * w));
        }
        return o;
    }

    private static double flat(Vec3 a, Vec3 b) { return Math.hypot(a.x - b.x, a.z - b.z); }

    /** Куда шла дорога в этой точке: по отрезку назад на столько точек. */
    private static Vec3 heading(List<Vec3> p, int i, int back) {
        Vec3 a = p.get(Math.max(0, i - back)), b = p.get(Math.max(0, i)), d = new Vec3(b.x - a.x, 0, b.z - a.z);
        return d.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : d.normalize();
    }

    /** Сглаживает углы; концы на месте. */
    public static List<Vec3> smooth(List<Vec3> p, int times) {
        Vec3[] a = p.toArray(new Vec3[0]), b = a.clone();
        for (int t = 0; t < times; t++) {
            for (int i = 1; i < a.length - 1; i++)
                b[i] = new Vec3((a[i - 1].x + 2 * a[i].x + a[i + 1].x) / 4, (a[i - 1].y + 2 * a[i].y + a[i + 1].y) / 4, (a[i - 1].z + 2 * a[i].z + a[i + 1].z) / 4);
            Vec3[] c = a;
            a = b;
            b = c;
            b[0] = a[0];
            b[b.length - 1] = a[a.length - 1];
        }
        return new ArrayList<>(List.of(a));
    }

    /** Продолжает дорогу прямо, пока автобус там помещается: сначала точка p, дальше — новые (сама p не входит). */
    public static List<Vec3> ahead(ServerLevel lv, Vec3 p, Vec3 dir, int max) {
        List<Vec3> o = new ArrayList<>();
        double y = p.y;
        for (int i = 1; i <= max; i++) {
            double x = p.x + dir.x * i, z = p.z + dir.z * i;
            Double g = ground(lv, x, y + 1.1, z, 2.4);
            if (g == null || !room(lv, x, g, z, dir)) break;
            y = y + Mth.clamp(g - y, -0.5, 0.5);
            o.add(new Vec3(x, y, z));
        }
        return o;
    }

    /** Высота земли под точкой: не выше top и не ниже top − depth; null — земли нет или участок не загружен. */
    public static Double ground(ServerLevel lv, double x, double top, double z, double depth) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int y = Mth.floor(top); y >= Mth.floor(top - depth); y--) {
            m.set(Mth.floor(x), y, Mth.floor(z));
            if (!lv.isLoaded(m)) return null;
            VoxelShape s = lv.getBlockState(m).getCollisionShape(lv, m);
            if (s.isEmpty()) continue;
            double h = y + s.max(Direction.Axis.Y);
            if (h <= top + 1e-6 && h >= top - depth) return h;
        }
        return null;
    }

    private static boolean room(ServerLevel lv, double x, double y, double z, Vec3 dir) {
        for (double side : new double[]{-1.15, 0, 1.15}) {
            double px = x - dir.z * side, pz = z + dir.x * side;
            if (!lv.noCollision(new AABB(px - 0.2, y + 0.75, pz - 0.2, px + 0.2, y + 3, pz + 0.2))) return false;
        }
        return true;
    }

    /** Куда выйти пассажиру: свободное место на твёрдом, ближе всего к двери; taken — места, где уже кто-то вышел. */
    public static Vec3 exit(ServerLevel lv, Vec3 door, Vec3 out, BlockPos sign, List<Vec3> taken) {
        Vec3 want = door.add(out.scale(1.1)), best = null;
        double miss = 1e9;
        BlockPos c = BlockPos.containing(want);
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) for (int dy = 2; dy >= -3; dy--) {
            BlockPos p = c.offset(dx, dy, dz);
            if (!lv.isLoaded(p)) continue;
            BlockState under = lv.getBlockState(p.below());
            VoxelShape s = under.getCollisionShape(lv, p.below());
            if (s.isEmpty() || !under.getFluidState().isEmpty()) continue;
            Vec3 at = new Vec3(p.getX() + 0.5, p.getY() - 1 + s.max(Direction.Axis.Y), p.getZ() + 0.5);
            if ((at.x - door.x) * out.x + (at.z - door.z) * out.z < 0.5) continue;                     // только со стороны двери, не под автобус
            if (!lv.noCollision(new AABB(at.x - 0.31, at.y + 0.01, at.z - 0.31, at.x + 0.31, at.y + 1.85, at.z + 0.31)) || !lv.getFluidState(p).isEmpty()) continue;
            if (taken.stream().anyMatch(t -> t.distanceToSqr(at) < 0.8)) continue;
            double d = at.distanceToSqr(want);
            if (d < miss) {
                miss = d;
                best = at;
            }
        }
        return best != null ? best : Vec3.atBottomCenterOf(sign.above(3));
    }

    private Paths() {}
}
