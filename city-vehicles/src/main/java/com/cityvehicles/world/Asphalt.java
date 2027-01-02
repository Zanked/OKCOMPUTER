package com.cityvehicles.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Дорога для такси. Ищет асфальт рядом с точкой и строит по нему путь: подъезд, место остановки, выезд. Мир читается
 * понемногу каждый тик, а сам путь считается в фоновом потоке по снятому плану — сервер этого не замечает. Далёкие
 * дороги не нужны и не хранятся.
 */
public final class Asphalt {
    public static final int R = 56, N = 2 * R + 1;
    private static final int[] DX = {0, 1, 1, 1, 0, -1, -1, -1}, DZ = {1, 1, 0, -1, -1, -1, 0, 1};
    /** Клетки вокруг середины по возрастанию расстояния. */
    private static final int[] ORDER = order();

    private static int[] order() {
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < N * N; i++) if (far(i) <= R * R) l.add(i);
        l.sort((a, b) -> Integer.compare(far(a), far(b)));
        return l.stream().mapToInt(i -> i).toArray();
    }

    private static int far(int i) {
        int x = i % N - R, z = i / N - R;
        return x * x + z * z;
    }

    /** Путь: точки дороги, где остановиться, с какой стороны выходить и сколько блоков от остановки до заказанной точки. */
    public record Way(List<Vec3> pts, double length, double stop, boolean left, int walk) {}

    public static final class Job {
        private final ServerLevel lv;
        private final Vec3 at, toward;
        private final Set<Block> blocks;
        private final int cx, cy, cz;
        private final float[] h = new float[N * N];
        private final int[] by = new int[N * N], region = new int[N * N], queue = new int[N * N];
        private final Map<BlockState, Float> tops = new HashMap<>();
        private int phase, seek, head, tail, id, waited;
        private CompletableFuture<Way> way;
        private final BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        private LevelChunk chunk;
        private int chX = Integer.MIN_VALUE, chZ;

        /** @param toward куда потом ехать (или null): выезд выбирается в ту сторону */
        public Job(ServerLevel lv, Vec3 at, Vec3 toward, Set<Block> blocks) {
            this.lv = lv;
            this.at = at;
            this.toward = toward;
            this.blocks = blocks;
            cx = (int) Math.floor(at.x);
            cy = (int) Math.floor(at.y);
            cz = (int) Math.floor(at.z);
            java.util.Arrays.fill(h, Float.NaN);
        }

        public boolean done() { return phase == 4; }

        /** Найденный путь или null, если подходящей дороги рядом нет. */
        public Way way() { return phase == 4 && way != null ? way.getNow(null) : null; }

        private boolean loaded() {
            for (int x = cx - R >> 4; x <= cx + R >> 4; x++) for (int z = cz - R >> 4; z <= cz + R >> 4; z++) if (lv.getChunkSource().getChunkNow(x, z) == null) return false;
            return true;
        }

        private BlockState state(int x, int y, int z) {
            if (x >> 4 != chX || z >> 4 != chZ || chunk == null) {
                chX = x >> 4;
                chZ = z >> 4;
                chunk = lv.getChunkSource().getChunkNow(chX, chZ);
            }
            return chunk == null ? null : chunk.getBlockState(m.set(x, y, z));
        }

        /** Высота верха блока; −1 — пусто. */
        private float top(BlockState s, int x, int y, int z) {
            Float f = tops.get(s);
            if (f == null) {
                VoxelShape v = s.getCollisionShape(lv, m.set(x, y, z));
                tops.put(s, f = v.isEmpty() ? -1F : (float) v.max(Direction.Axis.Y));
            }
            return f;
        }

        /** Сверху свободно на высоту машины; ковёр не мешает. */
        private boolean clear(int x, int y, int z) {
            BlockState a = state(x, y + 1, z), b = state(x, y + 2, z);
            return a != null && b != null && top(a, x, y + 1, z) <= 0.2F && a.getFluidState().isEmpty() && top(b, x, y + 2, z) < 0;
        }

        private boolean road(int x, int y, int z) {
            BlockState s = state(x, y, z);
            return s != null && blocks.contains(s.getBlock()) && clear(x, y, z);
        }

        /** Чужая полоска внутри дороги (разметка из другого блока): ровная и не трава. */
        private boolean stripe(int x, int y, int z) {
            BlockState s = state(x, y, z);
            return s != null && top(s, x, y, z) == 1F && !s.is(BlockTags.DIRT) && !s.is(BlockTags.SAND) && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS) && clear(x, y, z);
        }

        private void add(int i, int x, int y, int z) {
            h[i] = y + Math.max(0, top(state(x, y, z), x, y, z));
            by[i] = y;
            region[i] = id;
            queue[tail++] = i;
        }

        /** Одна порция работы за тик. */
        public void tick() {
            switch (phase) {
                case 0 -> { if (loaded() || ++waited > 200) phase = 1; }
                case 1 -> {
                    chunk = null;
                    for (int n = 0; n < 420 && phase == 1; n++) {
                        if (seek >= ORDER.length) {
                            phase = 4;
                            return;
                        }
                        int i = ORDER[seek++], x = cx + i % N - R, z = cz + i / N - R;
                        if (!Float.isNaN(h[i])) continue;
                        for (int k = 0; k < 21; k++) {
                            int y = cy + ((k & 1) == 0 ? -k / 2 : (k + 1) / 2);
                            if (!road(x, y, z)) continue;
                            id++;
                            head = tail = 0;
                            add(i, x, y, z);
                            phase = 2;
                            break;
                        }
                    }
                }
                case 2 -> {
                    chunk = null;
                    for (int n = 0; n < 700 && head < tail; n++) spread(queue[head++]);
                    if (head < tail) return;
                    if (tail < 24) {                                         // одинокая плитка, а не дорога
                        phase = 1;
                        return;
                    }
                    phase = 3;
                    int size = tail, reg = id;
                    way = CompletableFuture.supplyAsync(() -> new Plan(h, region, reg, queue, size, cx, cz, at, toward).solve(), Util.backgroundExecutor()).exceptionally(e -> {
                        com.mojang.logging.LogUtils.getLogger().error("CityVehicles: taxi road", e);
                        return null;
                    });
                }
                case 3 -> {
                    if (!way.isDone()) return;
                    if (way.getNow(null) == null) phase = 1;                 // по этому куску не проехать — ищем следующий
                    else phase = 4;
                }
                default -> { }
            }
        }

        private void spread(int i) {
            int gx = i % N, gz = i / N, y = by[i];
            for (int d = 0; d < 8; d += 2) {
                int nx = gx + DX[d], nz = gz + DZ[d];
                if (nx < 0 || nz < 0 || nx >= N || nz >= N || !Float.isNaN(h[nz * N + nx])) continue;
                int wx = cx + nx - R, wz = cz + nz - R;
                boolean found = false;
                for (int k = 0; k < 3 && !found; k++) {
                    int yy = y + (k == 2 ? -1 : k);
                    if (road(wx, yy, wz)) {
                        add(nz * N + nx, wx, yy, wz);
                        found = true;
                    }
                }
                if (found || !stripe(wx, y, wz)) continue;
                for (int far = 2; far <= 3; far++) {                         // за полоской снова асфальт — полоска тоже дорога
                    int fx = gx + DX[d] * far, fz = gz + DZ[d] * far;
                    if (fx < 0 || fz < 0 || fx >= N || fz >= N) break;
                    if (road(cx + fx - R, y, cz + fz - R)) {
                        for (int q = 1; q < far; q++) {
                            int j = (gz + DZ[d] * q) * N + gx + DX[d] * q;
                            if (Float.isNaN(h[j])) add(j, cx + gx + DX[d] * q - R, y, cz + gz + DZ[d] * q - R);
                        }
                        break;
                    }
                    if (!stripe(cx + fx - R, y, cz + fz - R)) break;
                }
            }
        }
    }

    /** Расчёт пути по плану дороги. Мира не касается, поэтому может идти в любом потоке. */
    static final class Plan {
        private static final int TURN = 3;
        private final float[] h;
        private final int[] region, cells;
        private final int id, size, cx, cz;
        private final Vec3 at, toward;
        private final boolean[] free = new boolean[N * N];

        Plan(float[] h, int[] region, int id, int[] cells, int size, int cx, int cz, Vec3 at, Vec3 toward) {
            this.h = h;
            this.region = region;
            this.id = id;
            this.cells = cells.clone();
            this.size = size;
            this.cx = cx;
            this.cz = cz;
            this.at = at;
            this.toward = toward;
        }

        private boolean road(int x, int z) { return x >= 0 && z >= 0 && x < N && z < N && region[z * N + x] == id; }

        private int reach(int i, int d, int max) {
            int x = i % N, z = i / N, n = 0;
            while (n < max && road(x + DX[d & 7] * (n + 1), z + DZ[d & 7] * (n + 1))) n++;
            return n;
        }

        /** На сколько клеток машина не на своей полосе. */
        private int lane(int i, int d) {
            int r = reach(i, d + 6, 8), l = reach(i, d + 2, 8), w = r + l + 1;
            return Math.abs(r - (w >= 7 ? 2 : w >= 5 ? 1 : (w - 1) / 2));
        }

        private record Leg(List<Integer> cells, double score) {}

        Way solve() {
            int n = 0;
            for (int k = 0; k < size; k++) {
                int i = cells[k], x = i % N, z = i / N;
                boolean ok = true;
                for (int d = 0; d < 8 && ok; d++) ok = road(x + DX[d], z + DZ[d]) && Math.abs(h[(z + DZ[d]) * N + x + DX[d]] - h[i]) < 1.05F;
                if (free[i] = ok) n++;
            }
            if (n < 8) return null;
            record Spot(int cell, int d, double cost, boolean left) {}
            double near = 1e9;
            for (int k = 0; k < size; k++) if (free[cells[k]]) near = Math.min(near, dist(cells[k]));
            List<Spot> spots = new ArrayList<>();
            for (int k = 0; k < size; k++) {
                int i = cells[k];
                if (!free[i] || dist(i) > near + 5) continue;
                for (int d = 0; d < 8; d++) {
                    double rx = -DZ[d], rz = DX[d], side = (at.x - x(i)) * rx + (at.z - z(i)) * rz;
                    boolean left = side < -0.5;
                    int along = reach(i, d, 12) + reach(i, d + 4, 12);
                    spots.add(new Spot(i, d, dist(i) + 1.2 * lane(i, d) + (left ? 2.5 : 0) - along * 0.3 + ((d & 1) == 1 ? 1.5 : 0), left));
                }
            }
            spots.sort((a, b) -> Double.compare(a.cost, b.cost));
            Way best = null;
            double top = -1e9;
            int tried = 0, heads = 0;
            for (Spot s : spots) {
                if ((heads >> s.d & 1) != 0) continue;                       // по одному лучшему месту на направление
                heads |= 1 << s.d;
                Leg in = run(s.cell, s.d, true), out = run(s.cell, s.d, false);
                double score = Math.min(30, in.score) + Math.min(34, out.score) - 2.2 * s.cost;
                if (in.cells.size() + out.cells.size() > 12 && score > top) {
                    top = score;
                    best = build(in, out, s.cell, s.left);
                }
                if (++tried >= 5) break;
            }
            return best;
        }

        private double x(int i) { return cx + i % N - R + 0.5; }
        private double z(int i) { return cz + i / N - R + 0.5; }
        private double dist(int i) { return Math.hypot(x(i) - at.x, z(i) - at.z) + 1.5 * Math.abs(h[i] - at.y); }

        private Way build(Leg in, Leg out, int cell, boolean left) {
            List<Vec3> p = new ArrayList<>();
            List<Integer> a = new ArrayList<>(in.cells);
            Collections.reverse(a);
            a.addAll(out.cells.subList(Math.min(1, out.cells.size()), out.cells.size()));
            for (int i : a) p.add(new Vec3(x(i), h[i], z(i)));
            p = Paths.resample(Paths.smooth(Paths.resample(p, 0.5), 14), 1);
            Vec3 stop = new Vec3(x(cell), h[cell], z(cell));
            double s = 0, best = 1e9, len = 0;
            for (int i = 0; i < p.size(); i++) {
                if (i > 0) len += p.get(i).distanceTo(p.get(i - 1));
                double d = p.get(i).distanceToSqr(stop);
                if (d < best) {
                    best = d;
                    s = len;
                }
            }
            return new Way(p, len, s, left, (int) Math.round(Math.hypot(stop.x - at.x, stop.z - at.z)));
        }

        /** От остановки вперёд (или назад: откуда приехать), держась правой стороны и не поворачивая круто. */
        private Leg run(int from, int head, boolean back) {
            int states = N * N * 8 * TURN;
            float[] cost = new float[states], len = new float[states];
            int[] prev = new int[states];
            java.util.Arrays.fill(cost, Float.MAX_VALUE);
            PriorityQueue<long[]> q = new PriorityQueue<>((a, b) -> Long.compare(a[0], b[0]));
            int s0 = (from * 8 + head) * TURN, end = s0;
            cost[s0] = 0;
            prev[s0] = -1;
            q.add(new long[]{0, s0});
            double top = 0, tx = 0, tz = 0;
            if (toward != null) {
                double l = Math.max(1, Math.hypot(toward.x - x(from), toward.z - z(from)));
                tx = (toward.x - x(from)) / l;
                tz = (toward.z - z(from)) / l;
            }
            while (!q.isEmpty()) {
                long[] e = q.poll();
                int st = (int) e[1];
                if (e[0] > (long) (cost[st] * 1000) + 1) continue;
                int cool = st % TURN, d = st / TURN % 8, i = st / TURN / 8;
                double ax = x(i) - x(from), az = z(i) - z(from), away = Math.hypot(ax, az);
                double score = Math.min(44, len[st]) * 0.45 + away * 0.6 - cost[st] * 0.12 + (back ? 0 : (ax * tx + az * tz) * 0.25);
                if (score > top) {
                    top = score;
                    end = st;
                }
                if (len[st] > 46) continue;
                for (int t = -1; t <= 1; t++) {
                    if (t != 0 && cool > 0) continue;
                    int nd = d + t & 7, md = back ? nd + 4 & 7 : nd, nx = i % N + DX[md], nz = i / N + DZ[md];
                    if (nx < 0 || nz < 0 || nx >= N || nz >= N) continue;
                    int j = nz * N + nx;
                    if (!free[j] || Math.abs(h[j] - h[i]) > 1.05F) continue;
                    float step = (md & 1) == 1 ? 1.4142F : 1F, c = cost[st] + step * (1 + 0.35F * Math.min(3, lane(j, nd))) + (t != 0 ? 0.9F : 0);
                    int ns = (j * 8 + nd) * TURN + (t != 0 ? TURN - 1 : Math.max(0, cool - 1));
                    if (c >= cost[ns] - 1e-4F) continue;
                    cost[ns] = c;
                    len[ns] = len[st] + step;
                    prev[ns] = st;
                    q.add(new long[]{(long) (c * 1000), ns});
                }
            }
            List<Integer> o = new ArrayList<>();
            for (int st = end; st >= 0; st = prev[st]) o.add(st / TURN / 8);
            Collections.reverse(o);
            return new Leg(o, top);
        }
    }

    private Asphalt() {}
}
