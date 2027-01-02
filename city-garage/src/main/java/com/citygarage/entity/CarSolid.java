package com.citygarage.entity;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Машина твёрдая. Рамки игры не умеют поворачиваться, поэтому столкновения считаем сами в осях машины: x — к левому борту, z — вперёд. Велосипед и мотоцикл людям не мешают.
 * Пока машин рядом нет, вся работа — проверка пустого списка.
 */
public final class CarSolid {
    private static final double PUSH = 0.3, EPS = 1e-3;
    private static final List<CarEntity> CLIENT = new CopyOnWriteArrayList<>(), SERVER = new CopyOnWriteArrayList<>();

    static void add(CarEntity c) { list(c.level()).add(c); }
    static void remove(CarEntity c) { list(c.level()).remove(c); }
    public static List<CarEntity> list(Level l) { return l.isClientSide ? CLIENT : SERVER; }

    public static Vec3 local(CarEntity b, Vec3 p) {
        double a = Math.toRadians(b.getYRot()), c = Math.cos(a), s = Math.sin(a), dx = p.x - b.getX(), dz = p.z - b.getZ(), z = -dx * s + dz * c;
        return new Vec3(dx * c + dz * s, p.y - b.getY() - z * Math.tan(Math.toRadians(-b.getXRot())), z);
    }

    /** Точка из осей машины в мире. */
    public static Vec3 world(CarEntity b, double x, double y, double z) {
        double a = Math.toRadians(b.getYRot()), c = Math.cos(a), s = Math.sin(a);
        return new Vec3(b.getX() + x * c - z * s, b.getY() + y + z * Math.tan(Math.toRadians(-b.getXRot())), b.getZ() + x * s + z * c);
    }

    // ---------------------------------------------------------------- машина и стены
    /** Упрётся ли машина в стену, если встанет сюда. Ступенька до блока — не стена. */
    public static boolean blocked(CarEntity b, double x, double y, double z, float yaw) {
        double a = Math.toRadians(yaw), c = Math.cos(a), s = Math.sin(a), up = Math.tan(Math.toRadians(-b.getXRot()));
        Level l = b.level();
        for (double[] e : b.kind().edge) {
            double px = x + e[0] * c - e[1] * s, pz = z + e[0] * s + e[1] * c, py = y + Mth.clamp(e[1] * up, -1.2, 1.2);
            if (solid(l, b, new AABB(px - 0.15, py + 1.06, pz - 0.15, px + 0.15, py + b.kind().tall(), pz + 0.15))) return true;
        }
        return false;
    }

    private static boolean solid(Level l, Entity e, AABB box) {
        for (var shape : l.getBlockCollisions(e, box)) if (!shape.isEmpty()) return true;
        return false;
    }

    /** Машина, в которую въехала эта (каждая — три круга вдоль кузова). */
    public static CarEntity touches(CarEntity b) {
        for (CarEntity o : list(b.level())) {
            if (o == b || o.isRemoved() || o.level() != b.level() || Math.abs(o.getY() - b.getY()) > 1.7 || o.distanceToSqr(b) > 36) continue;
            for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) {
                Vec3 p = world(b, 0, 0, i * b.kind().step), q = world(o, 0, 0, k * o.kind().step);
                if (Mth.square(p.x - q.x) + Mth.square(p.z - q.z) < Mth.square(b.kind().round + o.kind().round)) return o;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- игроки и мобы
    private static boolean ours(Entity e) {
        if (!(e instanceof LivingEntity) || e.noPhysics || e.isSpectator() || e.isPassenger()) return false;
        return e.level().isClientSide ? e.isControlledByLocalInstance() : !(e instanceof Player) && !(e.getControllingPassenger() instanceof Player);
    }

    public static Vec3 clip(Entity e, Vec3 v) {
        List<CarEntity> all = list(e.level());
        if (all.isEmpty() || !ours(e)) return v;
        for (CarEntity b : all) if (b.kind().bike == null && b.level() == e.level() && !b.isRemoved() && b.distanceToSqr(e) < 50) v = clip(b, e, v);
        return v;
    }

    private static Vec3 clip(CarEntity b, Entity e, Vec3 v) {
        AABB box = e.getBoundingBox();
        var body = b.kind().body;
        double r = box.getXsize() / 2, w = body.wide() + r, n = body.length() + r;
        Vec3 feet = new Vec3(e.getX(), box.minY, e.getZ()), p = local(b, feet), q = local(b, feet.add(v));
        if (Math.abs(q.x) >= w || Math.abs(q.z) >= n || p.y + box.getYsize() < 0.05 && q.y + box.getYsize() < 0.05) return v;
        double roof = Math.abs(p.z + body.roofAt()) < body.roofHalf() ? body.high() : body.low();                 // над салоном крыша, спереди и сзади ниже
        if (p.y >= roof - 0.45) return q.y < roof ? new Vec3(v.x, v.y + roof - q.y, v.z) : v;
        double x = q.x, z = q.z, in = w - Math.abs(p.x), on = n - Math.abs(p.z);
        if (in > EPS && on > EPS) {                                          // машина уже наехала: отодвигаем
            if (in <= on) x = side(p.x, q.x, w);
            else z = side(p.z, q.z, n);
        } else if (in <= EPS && (on > EPS || w - Math.abs(q.x) <= n - Math.abs(q.z))) x = Math.copySign(w, p.x);
        else z = Math.copySign(n, p.z);
        double a = Math.toRadians(b.getYRot()), c = Math.cos(a), s = Math.sin(a), dx = x - q.x, dz = z - q.z;
        return Entity.collideBoundingBox(e, v.add(dx * c - dz * s, 0, dx * s + dz * c), box, e.level(), List.of());      // но не в стену
    }

    private static double side(double from, double to, double edge) {
        double s = from < 0 ? -1 : 1;
        return s * Math.min(edge, Math.max(from * s, to * s) + PUSH);
    }

    static boolean onRoof(CarEntity b, Entity e) {
        if (b.kind().bike != null) return false;
        Vec3 p = local(b, e.position());
        var body = b.kind().body;
        return Math.abs(p.x) < body.wide() + 0.4 && Math.abs(p.z) < body.length() + 0.4 && p.y > 1.0 && p.y < body.high() + 0.4;
    }

    /** Куда на машине показывает взгляд (в осях машины); null — мимо. */
    public static Vec3 aim(CarEntity b, Vec3 eye, Vec3 look, double reach) {
        Vec3 o = local(b, eye), t = local(b, eye.add(look.scale(reach)));
        double w = b.kind().body.wide() + 0.06, n = b.kind().body.length() + 0.05;
        double[] h = b.kind().top;
        AABB low = new AABB(-w, 0.1, -n, w, h[6], n), top = new AABB(h[0], h[1], h[2], h[3], h[4], h[5]);
        if (low.contains(o) || top.contains(o)) return o;
        Vec3 a = low.clip(o, t).orElse(null), c = top.clip(o, t).orElse(null);
        return a == null ? c : c == null ? a : a.distanceToSqr(o) < c.distanceToSqr(o) ? a : c;
    }

    /** Проходит ли отрезок сквозь эту машину. */
    public static boolean crosses(CarEntity b, Vec3 from, Vec3 to) {
        double d = from.distanceTo(to);
        return d > 1e-3 && aim(b, from, to.subtract(from).scale(1 / d), d) != null;
    }

    /** Высота, выше которой над этой клеткой видно дождь. */
    public static int roof(Level l, double x, double z, int ground) {
        for (CarEntity b : list(l)) {
            double[] d = b.kind().dry;
            if (d == null || b.isRemoved() || Math.abs(b.getX() - x) > 4 || Math.abs(b.getZ() - z) > 4) continue;
            Vec3 p = local(b, new Vec3(x, b.getY(), z));
            if (Math.abs(p.x) < d[0] && p.z > d[1] && p.z < d[2]) return Math.max(ground, Mth.ceil(b.getY() + b.kind().body.high()));
        }
        return ground;
    }

    private CarSolid() {}
}
