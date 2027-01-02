package com.cityvehicles.entity;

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
 * Автобус твёрдый. Рамки игры не умеют поворачиваться, поэтому столкновение считаем сами: переводим шаг в систему
 * координат автобуса и не пускаем внутрь прямоугольника кузова. По крыше можно ходить; едущий автобус отодвигает в сторону.
 * Пока он стоит с открытой дверью, игрок может войти и ходить по проходу. Когда автобусов нет, вся работа — проверка пустого списка.
 */
public final class BusSolid {
    private static final double PUSH = 0.3;
    /** Где в салоне может стоять середина игрока: x0, x1, z0, z1 (дверь при x меньше нуля). Проход, площадка у водителя, ступенька, дверь. */
    static final double[][] ROOM = {{-0.12, 0.12, -2.38, 1.66}, {-0.46, 0.46, 1.14, 1.66}, {-0.46, 0.07, 1.14, 2.74}, {-0.95, 0.07, 2.41, 2.74}, {-1.9, -0.9, 2.52, 2.86}};
    private static final double EPS = 1e-6;
    private static final List<BusEntity> CLIENT = new CopyOnWriteArrayList<>(), SERVER = new CopyOnWriteArrayList<>();

    static void add(BusEntity b) { list(b.level()).add(b); }
    static void remove(BusEntity b) { list(b.level()).remove(b); }
    private static List<BusEntity> list(Level l) { return l.isClientSide ? CLIENT : SERVER; }

    /** Точка в осях автобуса: x — к левому борту, y — от дороги под автобусом, z — вперёд. */
    static Vec3 local(BusEntity b, Vec3 p) {
        double a = Math.toRadians(b.getYRot()), c = Math.cos(a), s = Math.sin(a), dx = p.x - b.getX(), dz = p.z - b.getZ(), z = -dx * s + dz * c;
        return new Vec3(dx * c + dz * s, p.y - b.getY() - z * Math.tan(Math.toRadians(-b.getXRot())), z);
    }

    /** Кто двигается здесь по-настоящему: свой игрок — у себя, мобы — на сервере. */
    private static boolean ours(Entity e) {
        if (!(e instanceof LivingEntity) || e.noPhysics || e.isSpectator() || e.isPassenger()) return false;
        return e.level().isClientSide ? e.isControlledByLocalInstance() : !(e instanceof Player) && !(e.getControllingPassenger() instanceof Player);
    }

    public static Vec3 clip(Entity e, Vec3 v) {
        List<BusEntity> all = list(e.level());
        if (all.isEmpty() || !ours(e)) return v;
        for (BusEntity b : all) if (b.level() == e.level() && !b.isRemoved() && !b.hidden && b.distanceToSqr(e) < 100 && !b.ghostly() && !e.hasPassenger(b)) v = clip(b, e, v);
        return v;
    }

    private static Vec3 clip(BusEntity b, Entity e, Vec3 v) {
        AABB box = e.getBoundingBox();
        double r = box.getXsize() / 2, w = b.wide() + r, l = b.length() + r, HIGH = b.high();
        Vec3 feet = new Vec3(e.getX(), box.minY, e.getZ()), p = local(b, feet), q = local(b, feet.add(v));
        if (Math.abs(q.x) >= w || Math.abs(q.z) >= l || p.y + box.getYsize() < 0.05 && q.y + box.getYsize() < 0.05) return v;
        if (p.y >= HIGH - 0.4) return q.y < HIGH ? new Vec3(v.x, v.y + HIGH - q.y, v.z) : v;             // крыша
        if (e instanceof Player && b.open() && p.y > b.entry() && r < 0.36 && box.getYsize() < 2.1) return walk(b, e, v, box, p, q, w, l);
        double x = q.x, z = q.z, in = w - Math.abs(p.x), on = l - Math.abs(p.z);
        if (in > 1e-3 && on > 1e-3) {                                        // автобус уже наехал: отодвигаем
            if (b.speed() > 0.02 || in <= on) x = side(p.x, q.x, w);
            else z = side(p.z, q.z, l);
        } else if (in <= 1e-3 && (on > 1e-3 || w - Math.abs(q.x) <= l - Math.abs(q.z))) x = Math.copySign(w, p.x);
        else z = Math.copySign(l, p.z);
        double a = Math.toRadians(b.getYRot()), c = Math.cos(a), s = Math.sin(a), dx = x - q.x, dz = z - q.z;
        Vec3 to = v.add(dx * c - dz * s, 0, dx * s + dz * c);
        return Entity.collideBoundingBox(e, to, box, e.level(), List.of());  // но не в стену
    }

    /** Дверь открыта: вокруг автобуса и внутри него ходим по прямоугольникам, между ними — стенки и кресла. */
    private static Vec3 walk(BusEntity b, Entity e, Vec3 v, AABB box, Vec3 p, Vec3 q, double w, double l) {
        double k = b.mirror() ? -1 : 1, big = 1e4;
        double[][] ROOM = b.rooms(), all = new double[ROOM.length + 4][];
        System.arraycopy(ROOM, 0, all, 4, ROOM.length);
        all[0] = new double[]{-big, -w, -big, big};
        all[1] = new double[]{w, big, -big, big};
        all[2] = new double[]{-big, big, -big, -l};
        all[3] = new double[]{-big, big, l, big};
        double px = p.x * k, x, z;
        if (free(all, px, p.z)) {
            x = slide(all, px, q.x * k, p.z, 0);
            z = slide(all, p.z, q.z, x, 2);
        } else {                                                             // стоял в стенке (двери только что открылись): мягко выводим
            double best = 1e9, tx = px, tz = p.z;
            for (double[] a : all) {
                double cx = Mth.clamp(px, a[0], a[1]), cz = Mth.clamp(p.z, a[2], a[3]), d = Mth.square(cx - px) + Mth.square(cz - p.z);
                if (d < best) {
                    best = d;
                    tx = cx;
                    tz = cz;
                }
            }
            double go = Math.min(1, PUSH / Math.max(EPS, Math.sqrt(best)));
            x = Mth.lerp(go, px, tx);
            z = Mth.lerp(go, p.z, tz);
        }
        double y = q.y;
        if (x > -1.45 && x < w - EPS && Math.abs(z) < l - EPS) {
            y = Math.min(y, b.ceiling() - box.getYsize());
            y = Math.max(y, x < -0.5625 ? b.step() : b.floor());
        }
        double a = Math.toRadians(b.getYRot()), c = Math.cos(a), s = Math.sin(a), dx = x * k - q.x, dz = z - q.z;
        Vec3 to = v.add(dx * c - dz * s, y - q.y, dx * s + dz * c);
        return to.distanceToSqr(v) < 1e-14 ? v : Entity.collideBoundingBox(e, to, box, e.level(), List.of());
    }

    private static boolean free(double[][] all, double x, double z) {
        for (double[] a : all) if (x > a[0] - EPS && x < a[1] + EPS && z > a[2] - EPS && z < a[3] + EPS) return true;
        return false;
    }

    /** Насколько можно продвинуться вдоль одной оси, переходя из прямоугольника в прямоугольник. axis: 0 — x, 2 — z. */
    private static double slide(double[][] all, double from, double to, double other, int axis) {
        double at = from;
        for (int n = 0; n < 8 && Math.abs(to - at) > EPS; n++) {
            double far = at;
            for (double[] a : all) {
                if (other < a[2 - axis] - EPS || other > a[3 - axis] + EPS || at < a[axis] - EPS || at > a[axis + 1] + EPS) continue;
                far = to > at ? Math.max(far, Math.min(to, a[axis + 1])) : Math.min(far, Math.max(to, a[axis]));
            }
            if (Math.abs(far - at) < EPS) break;
            at = far;
        }
        return at;
    }

    /** Высота, выше которой над этой клеткой видно дождь: над машиной он кончается на крыше. ground — если машины здесь нет. */
    public static int roof(Level l, double x, double z, int ground) {
        List<BusEntity> all = list(l);
        if (all.isEmpty()) return ground;
        for (BusEntity b : all) {
            if (b.isRemoved() || b.hidden || b.ghostly() || Math.abs(b.getX() - x) > 5 || Math.abs(b.getZ() - z) > 5) continue;
            Vec3 p = local(b, new Vec3(x, b.getY(), z));
            if (Math.abs(p.x) < b.wide() + 0.35 && Math.abs(p.z) < b.length() + 0.35) return Math.max(ground, Mth.ceil(b.getY() + b.high()));
        }
        return ground;
    }

    /** Точка внутри салона. */
    public static boolean inside(BusEntity b, Vec3 at) {
        Vec3 p = local(b, at);
        return Math.abs(p.x) < 1.4 && Math.abs(p.z) < b.length() - 0.12 && p.y > b.floor() - 0.86 && p.y < b.ceiling();
    }

    /** Автобус с открытой дверью, в котором стоит игрок. */
    public static BusEntity around(Player e) {
        if (!e.isPassenger()) for (BusEntity b : list(e.level())) if (b.level() == e.level() && !b.isRemoved() && b.open() && inside(b, e.position())) return b;
        return null;
    }

    /** Кресло, на которое смотрит игрок в салоне; −1 — не на кресло. */
    static int seat(BusEntity b, Vec3 eye, Vec3 look) {
        Vec3 o = local(b, eye), t = local(b, eye.add(look.scale(2.8)));
        int hit = -1;
        double best = 1e9;
        for (int i = 0; i < b.seatCount(); i++) {
            AABB a = b.seatBox(i);
            double d = a.contains(o) ? 0 : a.clip(o, t).map(h -> h.distanceToSqr(o)).orElse(1e9);
            if (d < best) {
                best = d;
                hit = i;
            }
        }
        return hit;
    }

    private static double side(double from, double to, double edge) {
        double s = from < 0 ? -1 : 1;
        return s * Math.min(edge, Math.max(from * s, to * s) + PUSH);
    }

    /** Стоит на крыше или в салоне: сервер не должен считать это полётом. */
    static boolean onRoof(BusEntity b, Entity e) {
        if (b.open() && inside(b, e.position())) return true;
        Vec3 p = local(b, e.position());
        return Math.abs(p.x) < b.wide() + 0.4 && Math.abs(p.z) < b.length() + 0.4 && Mth.abs((float) (p.y - b.high())) < 0.6F;
    }

    /** Смотрит ли луч на сам автобус, а не на пустой угол его рамки. */
    static boolean aimed(BusEntity b, Vec3 eye, Vec3 look, double reach) {
        Vec3 o = local(b, eye), t = local(b, eye.add(look.scale(reach)));
        double WIDE = b.wide(), LONG = b.length(), HIGH = b.high();
        return new AABB(-WIDE - 0.2, -0.1, -LONG - 0.05, WIDE + 0.2, HIGH + 0.1, LONG + 0.05).clip(o, t).isPresent() || Math.abs(o.x) < WIDE + 0.2 && Math.abs(o.z) < LONG && o.y < HIGH;
    }

    private BusSolid() {}
}
