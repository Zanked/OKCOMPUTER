package com.citygarage.block;

import com.citygarage.Kind;
import com.citygarage.Money;
import com.citygarage.entity.CarEntity;
import com.citygarage.entity.CarSolid;
import com.citygarage.entity.Ground;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Заправка сценкой: сколько стоит, где встанет заправщик и какой дорогой он пойдёт. Дорогу сервер ищет один раз, дальше все
 * считают сценку по времени — пакетов во время неё нет.
 */
public final class Refuel {
    /** Насколько близко к колонке должна стоять машина (от борта), блоки. */
    public static final double REACH = 3.6;
    /** Такты: помахал, снял пистолет, пошёл, шаг, вставил, льёт (не меньше и не больше). */
    public static final int WAVE = 14, TAKE = 44, LEAVE = 52;
    private static final double STEP = 0.1;
    /** Длина руки, высота и сдвиг плеча, расстояние от кончика пистолета до рукоятки. */
    public static final float ARM = 0.586F, SHOULDER = 1.289F, ASIDE = 0.293F, HANDLE = 0.42F;

    /** Дорога: точки от места у колонки до места у машины; side — с какого борта бак. */
    public record Plan(int side, List<Vec3> path) {
        public double length() {
            double l = 0;
            for (int i = 1; i < path.size(); i++) l += path.get(i).distanceTo(path.get(i - 1));
            return l;
        }
    }

    // ---------------------------------------------------------------- время
    public static int walk(double length) { return Math.max(8, (int) Math.ceil(length / STEP)); }
    public static int pouring(float litres) { return (int) Mth.clamp(56 + litres * 1.3F, 60, 120); }

    // ---------------------------------------------------------------- деньги
    /** Центы или изумруды за столько литров. */
    public static int price(float litres, boolean dollars) { return Math.max(1, Mth.ceil(dollars ? litres * Money.LITRE - 0.01F : litres / Money.PER_EMERALD - 0.01F)); }

    // ---------------------------------------------------------------- где машина
    /** От колонки до борта машины. */
    public static double gap(BlockPos pump, CarEntity c) {
        Vec3 p = CarSolid.local(c, Vec3.atBottomCenterOf(pump));
        double x = Math.max(0, Math.abs(p.x) - c.kind().body.wide()), z = Math.max(0, Math.abs(p.z) - c.kind().body.length());
        return Math.abs(p.y) > 2.5 ? 99 : Math.hypot(x, z);
    }

    /** Кому нужен бензин: стоит, никуда не едет, бак не полный. */
    public static boolean wants(CarEntity c) { return !c.isRemoved() && c.kind().tank() > 0 && !c.arrives() && !c.flag(CarEntity.FUELING) && Math.abs(c.speed()) < 0.03F && c.litres() < c.kind().tank() - 0.5F; }

    /** Свободная колонка рядом с машиной. */
    public static PumpBlockEntity near(CarEntity c) {
        PumpBlockEntity best = null;
        double d = REACH;
        int x0 = Mth.floor(c.getX() - 8) >> 4, x1 = Mth.floor(c.getX() + 8) >> 4, z0 = Mth.floor(c.getZ() - 8) >> 4, z1 = Mth.floor(c.getZ() + 8) >> 4;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            if (!c.level().hasChunk(x, z)) continue;
            for (var e : c.level().getChunk(x, z).getBlockEntities().values()) if (e instanceof PumpBlockEntity b && !b.isRemoved()) {
                double g = gap(b.getBlockPos(), c);
                if (g <= d) {
                    d = g;
                    best = b;
                }
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- бак
    /** Крышка бака на этом борту, в мире. */
    public static Vec3 cap(CarEntity c, int side) {
        double[] s = c.kind().cap();
        return CarSolid.world(c, s[0] * side, s[1], s[2]);
    }

    /** Куда смотрит носик, когда вставлен. */
    public static Vec3 into(CarEntity c, int side) {
        Vec3 v = (c.kind() == Kind.MOTORCYCLE ? new Vec3(-side * 0.55, -0.83, 0) : new Vec3(-side, -0.30, 0)).normalize();
        return v.yRot(-c.getYRot() * Mth.DEG_TO_RAD);
    }

    /** Где стоит заправщик, чтобы рука как раз доставала. */
    private static Vec3 stand(CarEntity c, int side) {
        Vec3 h = cap(c, side).add(into(c, side).scale(-HANDLE));
        double dy = h.y - c.getY() - SHOULDER, reach = Math.sqrt(Math.max(0.09, ARM * ARM - dy * dy));
        Vec3 o = new Vec3(side * reach, 0, side * ASIDE).yRot(-c.getYRot() * Mth.DEG_TO_RAD);
        return new Vec3(h.x + o.x, c.getY(), h.z + o.z);
    }

    // ---------------------------------------------------------------- дорога
    private static final double CELL = 0.25;
    private static final int HALF = 34, N = HALF * 2 + 1;
    /** Места у колонки (в её осях: вправо, вперёд): сначала там, где висит пистолет. */
    private static final double[][] HOMES = {{1.0, 0.25}, {0.75, 0.85}, {0.1, 1.0}, {0.95, -0.55}, {-0.8, 0.8}, {-1.0, 0.1}, {0.1, -1.0}, {-0.9, -0.7}};

    /** null — к машине не подойти. */
    public static Plan plan(Level l, BlockPos pump, float yaw, CarEntity car) {
        Plan p = new Search(l, pump, yaw, car, true).run();
        return p != null ? p : new Search(l, pump, yaw, car, false).run();   // людей обходим, но если они всё загородили — идём сквозь
    }

    private static final class Search {
        private final Level level;
        private final Vec3 mid;
        private final float yaw;
        private final CarEntity car;
        private final List<CarEntity> cars = new ArrayList<>();
        private final List<Vec3> people = new ArrayList<>();
        /** Высота земли в клетке; бесконечность — не пройти, NaN — ещё не смотрели. */
        private final double[] floor = new double[N * N];

        Search(Level l, BlockPos pump, float yaw, CarEntity car, boolean polite) {
            level = l;
            mid = Vec3.atBottomCenterOf(pump);
            this.yaw = yaw;
            this.car = car;
            Arrays.fill(floor, Double.NaN);
            if (polite) for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(pump).inflate(9, 3, 9), q -> !q.isPassenger() && !q.isSpectator())) people.add(e.position());
            for (CarEntity c : CarSolid.list(l)) if (c.level() == l && !c.isRemoved() && c.distanceToSqr(mid) < 16 * 16) cars.add(c);
        }

        private Plan run() {
            Vec3 home = null;
            for (double[] h : HOMES) {
                Vec3 p = mid.add(new Vec3(h[0], 0, h[1]).yRot(-yaw * Mth.DEG_TO_RAD));
                if (floor(p.x, p.z) < 1e9) {
                    home = p;
                    break;
                }
            }
            if (home == null) return null;
            Plan best = null;
            double least = 1e9;
            for (int side : new int[]{1, -1}) {
                Vec3 to = stand(car, side);
                List<Vec3> way = floor(to.x, to.z) < 1e9 ? way(home, to) : null;
                if (way == null) continue;
                Plan p = new Plan(side, way);
                double cost = p.length() + (CarSolid.crosses(car, mid.add(0, 0.9, 0), cap(car, side).add(into(car, side).scale(-0.5))) ? 4 : 0);      // шланг лучше не через машину
                if (cost < least) {
                    least = cost;
                    best = p;
                }
            }
            return best;
        }

        private double floor(double x, double z) {
            int i = Mth.floor((x - mid.x) / CELL + 0.5) + HALF, k = Mth.floor((z - mid.z) / CELL + 0.5) + HALF;
            return i < 0 || k < 0 || i >= N || k >= N ? 1e9 : floor(i, k);
        }

        private double floor(int i, int k) {
            double h = floor[k * N + i];
            if (h == h) return h;
            double x = mid.x + (i - HALF) * CELL, z = mid.z + (k - HALF) * CELL;
            return floor[k * N + i] = look(x, z);
        }

        private double look(double x, double z) {
            double dx = x - mid.x, dz = z - mid.z;
            if (dx * dx + dz * dz < 0.62 * 0.62) return 1e9;                     // сама колонка
            for (CarEntity c : cars) {
                Vec3 p = CarSolid.local(c, new Vec3(x, c.getY(), z));
                double r = c.kind().bike == null ? 0.36 : 0.10;
                if (Math.abs(p.x) < c.kind().body.wide() + r && Math.abs(p.z) < c.kind().body.length() + r) return 1e9;
            }
            for (Vec3 p : people) if (Mth.square(p.x - x) + Mth.square(p.z - z) < 0.65 * 0.65) return 1e9;
            double g = Ground.height(level, x, z, mid.y + 1.05, mid.y - 1.6);
            if (g != g) return 1e9;
            for (var s : level.getBlockCollisions(null, new AABB(x - 0.26, g + 0.55, z - 0.26, x + 0.26, g + 1.8, z + 0.26))) if (!s.isEmpty()) return 1e9;
            return g;
        }

        /** Самый короткий путь по клеткам, потом лишние точки убираем. */
        private List<Vec3> way(Vec3 a, Vec3 b) {
            int from = cell(a), to = cell(b);
            double[] cost = new double[N * N];
            int[] back = new int[N * N];
            Arrays.fill(cost, 1e9);
            cost[from] = 0;
            back[from] = -1;
            record Node(int at, double f) {}
            PriorityQueue<Node> open = new PriorityQueue<>((p, q) -> Double.compare(p.f, q.f));
            open.add(new Node(from, 0));
            boolean found = false;
            boolean[] done = new boolean[N * N];
            while (!open.isEmpty()) {
                int at = open.poll().at;
                if (done[at]) continue;
                done[at] = true;
                if (at == to) {
                    found = true;
                    break;
                }
                int i = at % N, k = at / N;
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                    int x = i + dx, z = k + dz;
                    if (dx == 0 && dz == 0 || x < 0 || z < 0 || x >= N || z >= N) continue;
                    double h = floor(x, z);
                    if (h > 1e8 || Math.abs(h - floor(i, k)) > 0.6 || dx != 0 && dz != 0 && (floor(x, k) > 1e8 || floor(i, z) > 1e8)) continue;
                    double c = cost[at] + Math.sqrt(dx * dx + dz * dz) * CELL;
                    int n = z * N + x;
                    if (c >= cost[n]) continue;
                    cost[n] = c;
                    back[n] = at;
                    open.add(new Node(n, c + Math.hypot(x - to % N, z - to / N) * CELL));
                }
            }
            if (!found) return null;
            List<Vec3> all = new ArrayList<>();
            for (int at = to; at >= 0; at = back[at]) all.add(new Vec3(mid.x + (at % N - HALF) * CELL, floor[at], mid.z + (at / N - HALF) * CELL));
            Collections.reverse(all);
            all.set(0, new Vec3(a.x, all.get(0).y, a.z));
            all.set(all.size() - 1, new Vec3(b.x, all.get(all.size() - 1).y, b.z));
            List<Vec3> out = new ArrayList<>();
            int i = 0;
            out.add(all.get(0));
            while (i < all.size() - 1) {
                int k = all.size() - 1;
                while (k > i + 1 && !straight(all.get(i), all.get(k))) k--;
                out.add(all.get(k));
                i = k;
            }
            return out;
        }

        private int cell(Vec3 p) { return (Mth.floor((p.z - mid.z) / CELL + 0.5) + HALF) * N + Mth.floor((p.x - mid.x) / CELL + 0.5) + HALF; }

        private boolean straight(Vec3 a, Vec3 b) {
            double d = Math.hypot(b.x - a.x, b.z - a.z), was = a.y;
            int n = Math.max(1, Mth.ceil(d / 0.12));
            for (int i = 1; i <= n; i++) {
                double t = i / (double) n, h = floor(Mth.lerp(t, a.x, b.x), Mth.lerp(t, a.z, b.z));
                if (h > 1e8 || Math.abs(h - was) > 0.02 && Math.abs(h - Mth.lerp(t, a.y, b.y)) > 0.12) return false;      // на ступеньках точки остаются
                was = h;
            }
            return true;
        }
    }

    private Refuel() {}
}
