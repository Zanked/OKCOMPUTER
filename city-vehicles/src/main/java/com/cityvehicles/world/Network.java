package com.cityvehicles.world;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.block.StopSignBlockEntity;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/** Все остановки и маршруты мира. Хранится в сохранении, поэтому поездки работают и через незагруженные места. */
public final class Network extends SavedData {
    public static final int NAME_MAX = 24;
    private static final Factory<Network> FACTORY = new Factory<>(Network::new, Network::load, null);

    public static final class Stop {
        public final int id;
        public final ResourceKey<Level> dim;
        public final BlockPos pos;
        public String name;
        public int color;
        /** Станция метро: номер и цвет у неё общие со всей линией. */
        public boolean metro;
        public int number = 1;
        /** Рядом есть рельсы; сколько станций на этой линии. */
        public boolean rails;
        public int line = 1;

        Stop(int id, ResourceKey<Level> dim, BlockPos pos, String name, int color) {
            this.id = id;
            this.dim = dim;
            this.pos = pos.immutable();
            this.name = name;
            this.color = color;
        }
    }

    /** Дорога от остановки a к b; обратно едут по ней же, если нет отдельной записи b → a. */
    public static final class Route {
        public final int id, a, b;
        public int number, color;
        public final List<Vec3> pts;
        public final double length;
        /** Перегон метро: считается по рельсам и не сохраняется. */
        boolean metro;
        public boolean metro() { return metro; }

        Route(int id, int a, int b, int number, int color, List<Vec3> pts) {
            this.id = id;
            this.a = a;
            this.b = b;
            this.number = number;
            this.color = color;
            this.pts = List.copyOf(pts);
            this.length = Paths.length(pts);
        }
    }

    /** Один перегон поездки. */
    public record Leg(Route route, boolean back) {
        public int from() { return back ? route.b : route.a; }
        public int to() { return back ? route.a : route.b; }
    }

    private final Map<Integer, Stop> stops = new LinkedHashMap<>();
    private final Map<Integer, Route> routes = new LinkedHashMap<>();
    private int nextStop = 1, nextRoute = 1;
    /** Меняется при каждой правке: по нему клиентам пересылают дороги. */
    public int version;

    public static Network get(MinecraftServer s) { return s.overworld().getDataStorage().computeIfAbsent(FACTORY, "city_vehicles"); }

    public Stop stop(int id) { return stops.get(id); }
    public Route route(int id) { return routes.get(id); }
    public Collection<Stop> stops() { return stops.values(); }
    public Collection<Route> routes() { return routes.values(); }

    private void changed() {
        version++;
        setDirty();
    }

    /** Знак без записи (новый, скопированный или из старого мира) получает свою остановку. */
    public Stop adopt(ServerLevel lv, StopSignBlockEntity be) {
        Stop s = stops.get(be.stopId());
        if (s == null || !s.pos.equals(be.getBlockPos()) || s.dim != lv.dimension()) {
            s = null;
            for (Stop q : stops.values()) if (q.pos.equals(be.getBlockPos()) && q.dim == lv.dimension()) s = q;
            if (s == null) {
                boolean metro = be.getBlockState().getBlock() instanceof com.cityvehicles.block.MetroSignBlock;
                int id = nextStop++, n = 1;
                if (metro) for (boolean used = true; used && n < 99; ) {
                    used = false;
                    for (Stop q : stops.values()) used |= q.metro && q.number == n;
                    if (used) n++;
                }
                long same = stops.values().stream().filter(q -> q.metro).count() + 1;
                String name = be.name().isBlank() ? metro ? Component.translatable("station.city_vehicles.default", same).getString() : Component.translatable("stop.city_vehicles.default", id).getString() : be.name();
                s = new Stop(id, lv.dimension(), be.getBlockPos(), clean(name), be.name().isBlank() ? ((metro ? n : id) - 1) % CityVehicles.COLORS.length : be.color());
                s.metro = metro;
                s.number = n;
                stops.put(id, s);
                if (metro) com.cityvehicles.rail.Rails.changed();
                changed();
            }
        }
        be.set(s.id, s.name, s.color);
        return s;
    }

    public static String clean(String s) {
        String t = net.minecraft.util.StringUtil.filterText(s).strip().replaceAll("\\s+", " ");
        return t.length() > NAME_MAX ? t.substring(0, NAME_MAX).strip() : t;
    }

    /** Станции, до которых от этой можно доехать в любую сторону. */
    private List<Stop> line(Stop s) {
        List<Stop> o = new ArrayList<>(List.of(s));
        for (int i = 0; i < o.size(); i++) for (Route r : routes.values()) if (r.metro && (r.a == o.get(i).id || r.b == o.get(i).id)) {
            Stop q = stops.get(r.a == o.get(i).id ? r.b : r.a);
            if (q != null && !o.contains(q)) o.add(q);
        }
        return o;
    }

    private void paint(MinecraftServer srv, Stop from, int color, int number) {
        List<Stop> l = line(from);
        for (Stop s : l) {
            s.color = color;
            s.number = Math.clamp(number, 1, 99);
            s.line = l.size();
            ServerLevel lv = srv.getLevel(s.dim);
            if (lv != null && lv.isLoaded(s.pos) && lv.getBlockEntity(s.pos) instanceof StopSignBlockEntity be) be.set(s.id, s.name, s.color);
        }
        for (Route r : routes.values()) if (r.metro && l.contains(stops.get(r.a))) {
            r.number = Math.clamp(number, 1, 99);
            r.color = color;
        }
    }

    /** Перегоны метро одного измерения, заново посчитанные по рельсам. */
    public void metro(ResourceKey<Level> dim, List<Route> made) {
        routes.values().removeIf(r -> r.metro && (stops.get(r.a) == null || stops.get(r.a).dim == dim));
        for (Route r : made) routes.put(r.id, r);
    }

    public Route metroRoute(int a, int b, List<Vec3> pts) {
        Route r = new Route(metroId--, a, b, 1, 0, pts);
        r.metro = true;
        return r;
    }

    private int metroId = -1;

    /** Линия — это все соединённые станции; номер и цвет берутся у самой первой из них. */
    public void metroLines(MinecraftServer srv) {
        java.util.Set<Stop> done = new java.util.HashSet<>();
        for (Stop s : List.copyOf(stops.values())) if (s.metro && !done.contains(s)) {
            done.addAll(line(s));
            paint(srv, s, s.color, s.number);
        }
        changed();
    }

    public void edit(MinecraftServer srv, Stop s, String name, int color, int number) {
        String n = clean(name);
        if (!n.isEmpty()) s.name = n;
        s.color = Math.floorMod(color, CityVehicles.COLORS.length);
        if (s.metro) paint(srv, s, s.color, number);
        changed();
        ServerLevel lv = srv.getLevel(s.dim);
        if (lv != null && lv.isLoaded(s.pos) && lv.getBlockEntity(s.pos) instanceof StopSignBlockEntity be) be.set(s.id, s.name, s.color);
    }

    public void removeStop(ServerLevel lv, int id, BlockPos pos) {
        Stop s = stops.get(id);
        if (s == null || !s.pos.equals(pos) || s.dim != lv.dimension()) return;
        stops.remove(id);
        routes.values().removeIf(r -> r.a == id || r.b == id);
        if (s.metro) com.cityvehicles.rail.Rails.changed();
        changed();
    }

    /** Новая дорога; прежняя между теми же остановками в ту же сторону заменяется, номер и цвет остаются её. */
    public Route addRoute(int a, int b, List<Vec3> pts) {
        Route old = null;
        for (Route r : routes.values()) if (r.a == a && r.b == b) old = r;
        int number = 1, color = 0;
        if (old != null) {
            number = old.number;
            color = old.color;
            routes.remove(old.id);
        } else {
            Route pair = null;
            for (Route r : routes.values()) if (r.a == b && r.b == a) pair = r;
            if (pair != null) {
                number = pair.number;
                color = pair.color;
            } else {
                boolean[] used = new boolean[100];
                for (Route r : routes.values()) if (!r.metro && r.number > 0 && r.number < 100) used[r.number] = true;
                while (number < 99 && used[number]) number++;
                color = (number - 1) % CityVehicles.COLORS.length;
            }
        }
        Route r = new Route(nextRoute++, a, b, number, color, pts);
        routes.put(r.id, r);
        changed();
        return r;
    }

    public void editRoute(Route r, int number, int color) {
        r.number = Math.clamp(number, 1, 99);
        r.color = Math.floorMod(color, CityVehicles.COLORS.length);
        changed();
    }

    public void removeRoute(int id) {
        if (routes.remove(id) != null) changed();
    }

    private Map<Integer, List<Leg>> edges() {
        Map<Integer, List<Leg>> m = new HashMap<>();
        Map<Long, Boolean> own = new HashMap<>();
        for (Route r : routes.values()) own.put((long) r.a << 32 | r.b, true);
        for (Route r : routes.values()) {
            if (!stops.containsKey(r.a) || !stops.containsKey(r.b)) continue;
            m.computeIfAbsent(r.a, k -> new ArrayList<>()).add(new Leg(r, false));
            if (!own.containsKey((long) r.b << 32 | r.a)) m.computeIfAbsent(r.b, k -> new ArrayList<>()).add(new Leg(r, true));
        }
        return m;
    }

    /** Кратчайший путь от остановки до всех, куда можно доехать, с пересадками на ходу. */
    public Map<Integer, List<Leg>> reach(int from) {
        if (stops.get(from) != null && stops.get(from).metro) return metroReach(from);
        Map<Integer, List<Leg>> edges = edges(), out = new LinkedHashMap<>();
        Map<Integer, Double> dist = new HashMap<>();
        Map<Integer, Leg> via = new HashMap<>();
        record Node(int id, double d) {}
        PriorityQueue<Node> q = new PriorityQueue<>((a, b) -> Double.compare(a.d, b.d));
        dist.put(from, 0.0);
        q.add(new Node(from, 0));
        while (!q.isEmpty()) {
            Node n = q.poll();
            if (n.d > dist.get(n.id)) continue;
            if (n.id != from) {
                List<Leg> way = new ArrayList<>();
                for (int at = n.id; at != from; at = via.get(at).from()) way.add(via.get(at));
                Collections.reverse(way);
                out.put(n.id, way);
            }
            for (Leg e : edges.getOrDefault(n.id, List.of())) {
                double d = n.d + e.route.length;
                if (d < dist.getOrDefault(e.to(), Double.MAX_VALUE)) {
                    dist.put(e.to(), d);
                    via.put(e.to(), e);
                    q.add(new Node(e.to(), d));
                }
            }
        }
        return out;
    }

    private static Vec3 heading(Route r, boolean end) {
        int n = r.pts.size(), i = end ? Math.max(0, n - 4) : 0, k = end ? n - 1 : Math.min(3, n - 1);
        Vec3 d = r.pts.get(k).subtract(r.pts.get(i));
        return new Vec3(d.x, 0, d.z).normalize();
    }

    /** В метро поезд посреди пути не разворачивается: следующий перегон продолжает предыдущий. */
    private Map<Integer, List<Leg>> metroReach(int from) {
        record Node(Route r, double d, Node via) {}
        Map<Integer, List<Leg>> out = new LinkedHashMap<>();
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        PriorityQueue<Node> q = new PriorityQueue<>((a, b) -> Double.compare(a.d, b.d));
        for (Route r : routes.values()) if (r.metro && r.a == from) q.add(new Node(r, r.length, null));
        while (!q.isEmpty()) {
            Node n = q.poll();
            if (!seen.add(n.r.id)) continue;
            if (n.r.b != from && stops.containsKey(n.r.b) && !out.containsKey(n.r.b)) {
                List<Leg> way = new ArrayList<>();
                for (Node v = n; v != null; v = v.via) way.add(0, new Leg(v.r, false));
                out.put(n.r.b, way);
            }
            for (Route r : routes.values()) if (r.metro && r.a == n.r.b && r.b != n.r.a && !seen.contains(r.id) && heading(n.r, true).dot(heading(r, false)) > 0.5) q.add(new Node(r, n.d + r.length, n));
        }
        return out;
    }

    /** Дорога целиком: перегоны подряд, стыки сглажены. */
    public static List<Vec3> join(List<Leg> way) {
        List<Vec3> o = new ArrayList<>();
        for (Leg l : way) {
            List<Vec3> p = new ArrayList<>(l.route.pts);
            if (l.back) Collections.reverse(p);
            if (l.route.metro && !o.isEmpty()) p.remove(0);
            o.addAll(p);
        }
        if (way.get(0).route.metro) return o;                                // рельсы и так гладкие
        return way.size() < 2 ? o : Paths.resample(Paths.smooth(Paths.resample(o, 1), 10), 1);
    }

    /** Дороги, которые заканчиваются на остановке: по ним красиво подъезжать. */
    public List<List<Vec3>> arriving(int stop) {
        List<List<Vec3>> o = new ArrayList<>();
        for (List<Leg> l : edges().values()) for (Leg e : l) if (e.to() == stop) o.add(join(List.of(e)));
        return o;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
        ListTag ss = new ListTag(), rs = new ListTag();
        for (Stop s : stops.values()) {
            CompoundTag c = new CompoundTag();
            c.putInt("id", s.id);
            c.putString("dim", s.dim.location().toString());
            c.putLong("pos", s.pos.asLong());
            c.putString("name", s.name);
            c.putInt("color", s.color);
            if (s.metro) {
                c.putBoolean("metro", true);
                c.putInt("number", s.number);
            }
            ss.add(c);
        }
        for (Route q : routes.values()) {
            if (q.metro) continue;
            CompoundTag c = new CompoundTag();
            c.putInt("id", q.id);
            c.putInt("a", q.a);
            c.putInt("b", q.b);
            c.putInt("number", q.number);
            c.putInt("color", q.color);
            int[] p = new int[q.pts.size() * 3];
            for (int i = 0; i < q.pts.size(); i++) {
                Vec3 v = q.pts.get(i);
                p[i * 3] = (int) Math.round(v.x * 64);
                p[i * 3 + 1] = (int) Math.round(v.y * 64);
                p[i * 3 + 2] = (int) Math.round(v.z * 64);
            }
            c.putIntArray("pts", p);
            rs.add(c);
        }
        t.put("stops", ss);
        t.put("routes", rs);
        t.putInt("next_stop", nextStop);
        t.putInt("next_route", nextRoute);
        return t;
    }

    private static Network load(CompoundTag t, HolderLookup.Provider r) {
        Network n = new Network();
        ListTag ss = t.getList("stops", Tag.TAG_COMPOUND), rs = t.getList("routes", Tag.TAG_COMPOUND);
        for (int i = 0; i < ss.size(); i++) {
            CompoundTag c = ss.getCompound(i);
            ResourceLocation dim = ResourceLocation.tryParse(c.getString("dim"));
            if (dim == null) continue;
            Stop s = new Stop(c.getInt("id"), ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(c.getLong("pos")), c.getString("name"), c.getInt("color"));
            s.metro = c.getBoolean("metro");
            if (s.metro) s.number = Math.clamp(c.getInt("number"), 1, 99);
            n.stops.put(s.id, s);
            n.nextStop = Math.max(n.nextStop, s.id + 1);
        }
        for (int i = 0; i < rs.size(); i++) {
            CompoundTag c = rs.getCompound(i);
            int[] p = c.getIntArray("pts");
            if (p.length < 6) continue;
            List<Vec3> v = new ArrayList<>(p.length / 3);
            for (int k = 0; k + 2 < p.length; k += 3) v.add(new Vec3(p[k] / 64.0, p[k + 1] / 64.0, p[k + 2] / 64.0));
            Route q = new Route(c.getInt("id"), c.getInt("a"), c.getInt("b"), c.getInt("number"), c.getInt("color"), v);
            n.routes.put(q.id, q);
            n.nextRoute = Math.max(n.nextRoute, q.id + 1);
        }
        n.nextStop = Math.max(n.nextStop, t.getInt("next_stop"));
        n.nextRoute = Math.max(n.nextRoute, t.getInt("next_route"));
        return n;
    }
}
