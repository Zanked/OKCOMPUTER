package com.cityvehicles.rail;

import com.cityvehicles.world.Network;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/** Все рельсы измерения: поэтому линии метро известны и там, где мир не загружен. */
public final class RailData extends SavedData {
    private static final Factory<RailData> FACTORY = new Factory<>(RailData::new, RailData::load, null);
    /** Знак станции ищет рельсы не дальше этого. */
    private static final double REACH = 5.2;

    private final Map<Integer, RailPiece> all = new LinkedHashMap<>();
    private final Map<Long, Set<RailPiece>> index = new HashMap<>();
    private int next = 1;

    public static RailData get(ServerLevel lv) { return lv.getDataStorage().computeIfAbsent(FACTORY, "city_vehicles_rails"); }

    public Collection<RailPiece> pieces() { return all.values(); }

    private static Set<Long> chunks(RailPiece p) {
        Set<Long> o = new HashSet<>();
        for (BlockPos c : p.cells().keySet()) o.add(ChunkPos.asLong(c));
        return o;
    }

    private void put(RailPiece p) {
        all.put(p.id, p);
        for (long c : chunks(p)) index.computeIfAbsent(c, k -> new LinkedHashSet<>()).add(p);
    }

    int next() { return next; }

    RailPiece add(RailPiece p, int run) {
        RailPiece q = p.id(next++, run);
        put(q);
        setDirty();
        return q;
    }

    void remove(RailPiece p) {
        if (all.remove(p.id) == null) return;
        for (long c : chunks(p)) {
            Set<RailPiece> s = index.get(c);
            if (s != null && s.remove(p) && s.isEmpty()) index.remove(c);
        }
        setDirty();
    }

    /** Всё, что положили вместе с этим куском. */
    java.util.Collection<RailPiece> run(RailPiece p) {
        Set<RailPiece> o = new LinkedHashSet<>();
        o.add(p);
        if (p.run != 0) {
            for (RailPiece q : all.values()) if (q.run == p.run) o.add(q);
            return o;
        }
        for (int s = -1; s <= 1; s += 2) for (RailPiece q = p, n; (n = all.get(q.id + s)) != null && n.mate(q) && o.size() < 100; q = n) o.add(n);
        return o;
    }

    List<RailPiece> at(BlockPos pos) {
        List<RailPiece> o = new ArrayList<>();
        for (RailPiece p : index.getOrDefault(ChunkPos.asLong(pos), Set.of())) if (p.cells().containsKey(pos)) o.add(p);
        return o;
    }

    private Set<RailPiece> near(Vec3 v, int r) {
        Set<RailPiece> o = new LinkedHashSet<>();
        for (int x = Mth.floor(v.x - r) >> 4; x <= Mth.floor(v.x + r) >> 4; x++) for (int z = Mth.floor(v.z - r) >> 4; z <= Mth.floor(v.z + r) >> 4; z++) o.addAll(index.getOrDefault(ChunkPos.asLong(x, z), Set.of()));
        return o;
    }

    // ================================================================ путь по рельсам
    /** Место на рельсах: кусок, доля его длины и в какую сторону едем (true — от начала к концу). */
    public record Spot(RailPiece piece, double t, boolean fwd) {
        Vec3 at() { return piece.at(t); }
        public Vec3 dir() { return fwd ? piece.dir(t) : piece.dir(t).scale(-1); }
        Spot back() { return new Spot(piece, t, !fwd); }
    }

    private static long key(Vec3 v) { return BlockPos.asLong((int) Math.round(v.x * 8), (int) Math.round(v.y * 8), (int) Math.round(v.z * 8)); }

    /** Ближайшее место на рельсах; null — рядом их нет. */
    public Spot spot(Vec3 v, double reach) {
        Spot best = null;
        double d = reach;
        for (RailPiece p : near(v, 8)) for (int i = 0; i <= 16; i++) {
            Vec3 q = p.at(i / 16.0);
            double h = Math.hypot(q.x - v.x, q.z - v.z), y = v.y - q.y;
            if (h < d && y > -1.6 && y < 4.6) {
                d = h;
                best = new Spot(p, i / 16.0, true);
            }
        }
        return best;
    }

    /** Место на рельсах со взглядом в заданную сторону. */
    public Spot spot(Vec3 v, Vec3 dir, double reach) {
        Spot s = spot(v, reach);
        return s == null || s.dir().dot(dir) >= 0 ? s : s.back();
    }

    /** Куда можно проехать дальше без разворота. Самое прямое — первым. */
    private List<Spot> after(RailPiece p, boolean fwd) {
        Vec3 end = fwd ? p.b : p.a, d = fwd ? new Vec3(p.bx, 0, p.bz) : new Vec3(-p.ax, 0, -p.az);
        long k = key(end);
        List<Spot> o = new ArrayList<>();
        for (RailPiece q : near(end, 1)) {
            if (q == p) continue;
            if (key(q.a) == k && q.ax * d.x + q.az * d.z > 0.96) o.add(new Spot(q, 0, true));
            if (key(q.b) == k && -q.bx * d.x - q.bz * d.z > 0.96) o.add(new Spot(q, 1, false));
        }
        o.sort((a, b) -> Double.compare(straight(b, d), straight(a, d)));
        return o;
    }

    private static double straight(Spot s, Vec3 d) { return (s.fwd ? s.piece.dir(1) : s.piece.dir(0).scale(-1)).dot(d); }

    /** Точки примерно через блок на куске от одной доли до другой (без первой). */
    private static void points(List<Vec3> out, RailPiece p, double from, double to) {
        double l = Math.abs(to - from) * p.length;
        int n = Math.max(1, (int) Math.round(l));
        for (int i = 1; i <= n; i++) out.add(p.at(Mth.lerp(i / (double) n, from, to)));
    }

    /** Едем вперёд по самому прямому пути, пока не наберётся длина или не кончатся рельсы. Первая точка — само место. */
    public List<Vec3> trace(Spot s, double len) {
        List<Vec3> o = new ArrayList<>();
        o.add(s.at());
        double left = len, t = s.t;
        RailPiece p = s.piece;
        boolean f = s.fwd;
        for (int guard = 0; guard < 400 && left > 1e-3; guard++) {
            double rest = (f ? 1 - t : t) * p.length, go = Math.min(rest, left), to = f ? t + go / p.length : t - go / p.length;
            if (go > 1e-3) points(o, p, t, to);
            left -= go;
            if (left <= 1e-3) break;
            List<Spot> a = after(p, f);
            if (a.isEmpty()) break;
            p = a.get(0).piece;
            f = a.get(0).fwd;
            t = a.get(0).t;
        }
        return o;
    }

    public double room(Spot s, double len) { return com.cityvehicles.world.Paths.length(trace(s, len)); }

    // ================================================================ линии
    /** Середина поезда — у знака, но оба вагона остаются на рельсах. */
    private double offset(Spot s) {
        double ahead = room(s, 24), behind = room(s.back(), 24), low = 14.4 - behind, high = ahead - 5.2, want = com.cityvehicles.entity.TrainEntity.GAP / 2;
        return low > high ? (low + high) / 2 : Mth.clamp(want, low, high);
    }

    /** Пересчитывает станции и перегоны этого измерения. */
    public void lines(ServerLevel lv, Network net) {
        Map<Integer, Spot> at = new LinkedHashMap<>();
        for (Network.Stop s : net.stops()) if (s.metro && s.dim == lv.dimension()) {
            Spot p = spot(Vec3.atBottomCenterOf(s.pos), REACH);
            s.rails = p != null;
            if (p != null) at.put(s.id, p);
        }
        Map<RailPiece, List<Integer>> on = new HashMap<>();
        at.forEach((id, s) -> on.computeIfAbsent(s.piece, k -> new ArrayList<>()).add(id));
        List<Network.Route> made = new ArrayList<>();
        for (Map.Entry<Integer, Spot> e : at.entrySet()) for (Spot start : new Spot[]{e.getValue(), e.getValue().back()}) walk(net, e.getKey(), start, at, on, made);
        net.metro(lv.dimension(), made);
    }

    private record Step(Spot in, double len, Step from) {}

    /** От станции в одну сторону: до ближайших станций на каждой ветке. */
    private void walk(Network net, int id, Spot start, Map<Integer, Spot> at, Map<RailPiece, List<Integer>> on, List<Network.Route> made) {
        PriorityQueue<Step> q = new PriorityQueue<>((a, b) -> Double.compare(a.len, b.len));
        Set<Long> seen = new HashSet<>();
        Set<Integer> found = new HashSet<>();
        q.add(new Step(start, 0, null));
        while (!q.isEmpty()) {
            Step s = q.poll();
            if (!seen.add((long) s.in.piece.id << 1 | (s.in.fwd ? 1 : 0)) || s.len > 20000) continue;
            int hit = 0;
            double best = 9;
            for (int o : on.getOrDefault(s.in.piece, List.of())) {
                if (o == id) continue;
                double d = (at.get(o).t - s.in.t) * (s.in.fwd ? 1 : -1);
                if (d >= -1e-6 && d < best) {
                    best = d;
                    hit = o;
                }
            }
            if (hit != 0) {
                if (found.add(hit)) route(net, id, hit, start, s, at.get(hit), made);
                continue;
            }
            for (Spot n : after(s.in.piece, s.in.fwd)) q.add(new Step(n, s.len + (s.in.fwd ? 1 - s.in.t : s.in.t) * s.in.piece.length, s));
        }
    }

    private void route(Network net, int a, int b, Spot start, Step last, Spot end, List<Network.Route> made) {
        List<Step> way = new ArrayList<>();
        for (Step s = last; s != null; s = s.from) way.add(0, s);
        List<Vec3> p = new ArrayList<>();
        p.add(start.at());
        for (int i = 0; i < way.size(); i++) {
            Spot s = way.get(i).in;
            double to = i == way.size() - 1 ? end.t : s.fwd ? 1 : 0;
            if (Math.abs(to - s.t) * s.piece.length > 1e-3) points(p, s.piece, s.t, to);
        }
        Spot stop = new Spot(end.piece, end.t, last.in.fwd);
        double oa = offset(start), ob = offset(stop);
        if (com.cityvehicles.world.Paths.length(p) + ob - oa < 24) return;       // станции почти вплотную: поезду негде ехать
        if (ob > 0) {
            List<Vec3> more = trace(stop, ob);
            p.addAll(more.subList(1, more.size()));
        } else p = cut(p, 0, com.cityvehicles.world.Paths.length(p) + ob);
        if (oa > 0) p = cut(p, oa, 1e9);
        else {
            List<Vec3> before = trace(start.back(), -oa);
            for (int i = 1; i < before.size(); i++) p.add(0, before.get(i));
        }
        made.add(net.metroRoute(a, b, p));
    }

    /** Часть ломаной от одной длины до другой. */
    public static List<Vec3> cut(List<Vec3> p, double from, double to) {
        List<Vec3> o = new ArrayList<>();
        double at = 0;
        for (int i = 0; i < p.size(); i++) {
            Vec3 v = p.get(i);
            if (i > 0) {
                Vec3 u = p.get(i - 1);
                double l = v.distanceTo(u);
                if (l < 1e-6) continue;
                if (at < from && at + l > from) o.add(u.lerp(v, (from - at) / l));
                if (at + l > to) {
                    if (at < to) o.add(u.lerp(v, (to - at) / l));
                    break;
                }
                at += l;
            }
            if (at >= from) o.add(v);
        }
        return o;
    }

    // ================================================================ сохранение
    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
        ListTag l = new ListTag();
        for (RailPiece p : all.values()) l.add(p.save());
        t.put("rails", l);
        t.putInt("next", next);
        return t;
    }

    private static RailData load(CompoundTag t, HolderLookup.Provider r) {
        RailData d = new RailData();
        ListTag l = t.getList("rails", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            RailPiece p = RailPiece.load(l.getCompound(i));
            if (p == null) continue;
            d.put(p);
            d.next = Math.max(d.next, p.id + 1);
        }
        d.next = Math.max(d.next, t.getInt("next"));
        return d;
    }
}
