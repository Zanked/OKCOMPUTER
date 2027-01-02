package com.npclive.talk;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;

/** Маршрут: точки по порядку и когда по нему ходить. */
public final class Route {
    public static final int MAX = 12, POINTS = 64;
    public enum Mode { LOOP, BACK, ONCE }
    public enum Gait {
        STROLL(0.075F), WALK(0.11F), HURRY(0.155F), RUN(0.21F), SNEAK(0.055F), SKIP(0.13F);
        /** Блоков за такт. */
        public final float speed;
        Gait(float v) { speed = v; }
    }

    public String name = "";
    public Mode mode = Mode.LOOP;
    public Gait gait = Gait.WALK;
    public boolean doors = true;
    /** Часы суток, когда маршрут действует; from = -1 — весь день, -2 — только по событию или ответу. */
    public int from = -1, to = 24;
    public final List<Point> points = new ArrayList<>();

    public static final class Point {
        public double x, y, z;
        /** Куда повернуться на стоянке; NaN — как шёл. */
        public float yaw = Float.NaN;
        public int wait;
        public String anim = "stand";
        public final List<Act> acts = new ArrayList<>();

        public Vec3 at() { return new Vec3(x, y, z); }
        public boolean stop() { return wait > 0 || !acts.isEmpty(); }
    }

    CompoundTag save(HolderLookup.Provider r) {
        CompoundTag t = new CompoundTag();
        t.putString("name", name);
        t.putString("mode", mode.name());
        t.putString("gait", gait.name());
        t.putBoolean("doors", doors);
        t.putInt("from", from);
        t.putInt("to", to);
        ListTag l = new ListTag();
        for (Point p : points) {
            CompoundTag q = new CompoundTag();
            q.putDouble("x", p.x);
            q.putDouble("y", p.y);
            q.putDouble("z", p.z);
            if (!Float.isNaN(p.yaw)) q.putFloat("yaw", p.yaw);
            q.putInt("wait", p.wait);
            q.putString("anim", p.anim);
            q.put("acts", Act.save(p.acts, r));
            l.add(q);
        }
        t.put("points", l);
        return t;
    }

    static Route load(CompoundTag t, HolderLookup.Provider r) {
        Route o = new Route();
        o.name = Tags.cut(t.getString("name"), 32);
        o.mode = Tags.of(Mode.class, t.getString("mode"), Mode.LOOP);
        o.gait = Tags.of(Gait.class, t.getString("gait"), Gait.WALK);
        o.doors = t.getBoolean("doors");
        o.from = Math.max(-2, Math.min(23, t.getInt("from")));
        o.to = Math.max(0, Math.min(24, t.getInt("to")));
        for (Tag e : t.getList("points", Tag.TAG_COMPOUND)) {
            if (o.points.size() >= POINTS) break;
            CompoundTag q = (CompoundTag) e;
            Point p = new Point();
            p.x = Tags.num(q.getDouble("x"));
            p.y = Tags.num(q.getDouble("y"));
            p.z = Tags.num(q.getDouble("z"));
            if (q.contains("yaw")) p.yaw = Tags.num(q.getFloat("yaw"), -720, 720);
            p.wait = Math.max(0, Math.min(3600, q.getInt("wait")));
            p.anim = Tags.cut(q.getString("anim"), 32);
            Act.load(p.acts, q, "acts", r);
            o.points.add(p);
        }
        return o;
    }

    /** Действует ли сейчас: from 22, to 6 — это ночь. */
    public boolean now(int hour) { return from == -1 || from >= 0 && (from <= to ? hour >= from && hour < to : hour >= from || hour < to); }
}
