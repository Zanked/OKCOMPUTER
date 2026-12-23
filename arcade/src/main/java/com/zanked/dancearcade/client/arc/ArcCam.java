package com.zanked.dancearcade.client.arc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Камера автомата: где на экране находится точка модели и куда смотрит курсор. */
public final class ArcCam {
    private Vec3 pos = Vec3.ZERO;
    private Vec3 fwd = new Vec3(0, 0, 1), right = new Vec3(-1, 0, 0), up = new Vec3(0, 1, 0);
    private double fov = 70;

    public void setPos(Vec3 p) { pos = p; }
    public void setFov(double f) { fov = f; }

    public void setAngles(float yaw, float pitch) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        fwd = new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
        double l = Math.hypot(fwd.x, fwd.z);
        if (l < 1e-6) return;
        right = new Vec3(-fwd.z / l, 0, fwd.x / l);
        up = right.cross(fwd);
    }

    /** {x, y} в точках интерфейса или null, если точка позади камеры. */
    public double[] project(Vec3 p, int w, int h) {
        Vec3 d = p.subtract(pos);
        double z = d.dot(fwd);
        if (z < 0.05) return null;
        double k = h * 0.5 / (Math.tan(Math.toRadians(fov * 0.5)) * z);
        return new double[]{w * 0.5 + d.dot(right) * k, h * 0.5 - d.dot(up) * k};
    }

    /** Направление луча из курсора. */
    public Vec3 ray(double mx, double my, int w, int h) {
        double t = Math.tan(Math.toRadians(fov * 0.5)), x = (2.0 * mx / w - 1.0) * t * w / h, y = (1.0 - 2.0 * my / h) * t;
        return fwd.add(right.scale(x)).add(up.scale(y));
    }

    /** Точка модели (от середины клетки, лицом к +Z) — в мир. */
    public static Vec3 world(BlockPos p, Direction facing, double x, double y, double z) {
        double wx = x, wz = z;
        switch (facing) {
            case NORTH -> { wx = -x; wz = -z; }
            case EAST -> { wx = z; wz = -x; }
            case WEST -> { wx = -z; wz = x; }
            default -> { }
        }
        return new Vec3(p.getX() + 0.5 + wx, p.getY() + y, p.getZ() + 0.5 + wz);
    }

    /** Направление или сдвиг из мира — в оси модели. */
    public static Vec3 local(Direction facing, Vec3 v) {
        return switch (facing) {
            case NORTH -> new Vec3(-v.x, v.y, -v.z);
            case EAST -> new Vec3(-v.z, v.y, v.x);
            case WEST -> new Vec3(v.z, v.y, -v.x);
            default -> v;
        };
    }

    /**
     * Насколько курсор далеко от отрезка модели: 0 — точно в цель, 1 — на расстоянии radius (в блоках), больше — мимо.
     * Меряем прямо на экране, поэтому попадание не зависит от наклона доски, угла обзора и поворота автомата.
     */
    public double miss(BlockPos p, Direction facing, double x, double y, double z, double tall, double radius, double mx, double my, int w, int h) {
        double[] a = project(world(p, facing, x, y, z), w, h), b = project(world(p, facing, x, y + tall, z), w, h), r = project(world(p, facing, x + radius, y, z), w, h);
        if (a == null || b == null || r == null) return 99;
        double dx = b[0] - a[0], dy = b[1] - a[1], l = dx * dx + dy * dy, t = l < 1e-6 ? 0 : Math.max(0, Math.min(1, ((mx - a[0]) * dx + (my - a[1]) * dy) / l));
        double size = Math.hypot(r[0] - a[0], r[1] - a[1]);
        return Math.hypot(mx - a[0] - dx * t, my - a[1] - dy * t) / Math.max(size, 0.5);
    }

    /** Где луч курсора пересекает плоскость модели y = h; null — не пересекает. */
    public Vec3 onHeight(BlockPos p, Direction facing, double planeY, double mx, double my, int w, int h) {
        Vec3 r = ray(mx, my, w, h);
        if (r.y > -1e-4) return null;
        double t = (p.getY() + planeY - pos.y) / r.y;
        if (t <= 0 || t > 10) return null;
        return local(facing, pos.add(r.scale(t)).subtract(p.getX() + 0.5, p.getY(), p.getZ() + 0.5));
    }

    /** Где луч курсора пересекает вертикальную плоскость модели z = plane; null — не пересекает. */
    public Vec3 onDepth(BlockPos p, Direction facing, double plane, double mx, double my, int w, int h) {
        Vec3 r = local(facing, ray(mx, my, w, h)), o = local(facing, pos.subtract(p.getX() + 0.5, p.getY(), p.getZ() + 0.5));
        if (Math.abs(r.z) < 1e-4) return null;
        double t = (plane - o.z) / r.z;
        return t <= 0 || t > 10 ? null : o.add(r.scale(t));
    }
}
