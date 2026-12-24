package com.marshrut.entity;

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
 * Когда автобусов нет, вся работа — проверка пустого списка.
 */
public final class BusSolid {
    public static final double WIDE = 1.33, LONG = 3.62, HIGH = 3.02;
    private static final double PUSH = 0.3;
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
        for (BusEntity b : all) if (b.level() == e.level() && !b.isRemoved() && !b.hidden && b.distanceToSqr(e) < 100 && !e.hasPassenger(b)) v = clip(b, e, v);
        return v;
    }

    private static Vec3 clip(BusEntity b, Entity e, Vec3 v) {
        AABB box = e.getBoundingBox();
        double r = box.getXsize() / 2, w = WIDE + r, l = LONG + r;
        Vec3 feet = new Vec3(e.getX(), box.minY, e.getZ()), p = local(b, feet), q = local(b, feet.add(v));
        if (Math.abs(q.x) >= w || Math.abs(q.z) >= l || p.y + box.getYsize() < 0.05 && q.y + box.getYsize() < 0.05) return v;
        if (p.y >= HIGH - 0.4) return q.y < HIGH ? new Vec3(v.x, v.y + HIGH - q.y, v.z) : v;             // крыша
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

    private static double side(double from, double to, double edge) {
        double s = from < 0 ? -1 : 1;
        return s * Math.min(edge, Math.max(from * s, to * s) + PUSH);
    }

    /** Стоит на крыше: сервер не должен считать это полётом. */
    static boolean onRoof(BusEntity b, Entity e) {
        Vec3 p = local(b, e.position());
        return Math.abs(p.x) < WIDE + 0.4 && Math.abs(p.z) < LONG + 0.4 && Mth.abs((float) (p.y - HIGH)) < 0.6F;
    }

    /** Смотрит ли луч на сам автобус, а не на пустой угол его рамки. */
    static boolean aimed(BusEntity b, Vec3 eye, Vec3 look, double reach) {
        Vec3 o = local(b, eye), t = local(b, eye.add(look.scale(reach)));
        return new AABB(-WIDE - 0.2, -0.1, -LONG - 0.05, WIDE + 0.2, HIGH + 0.1, LONG + 0.05).clip(o, t).isPresent() || Math.abs(o.x) < WIDE + 0.2 && Math.abs(o.z) < LONG && o.y < HIGH;
    }

    private BusSolid() {}
}
