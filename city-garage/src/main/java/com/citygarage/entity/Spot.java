package com.citygarage.entity;

import com.citygarage.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;

/** Место для машины: ровная ли земля, хватает ли места и откуда к нему можно подъехать. Считают одинаково игрок и сервер. */
public final class Spot {
    /** Дальше этого от игрока машину не привозят. */
    public static final double REACH = 40;
    /** Откуда машина подъезжает, блоки. */
    private static final int ROAD = 26;

    /** Почему здесь нельзя: "" — можно, ground — земля неровная или пусто, water — вода, room — мешают блоки, car — мешает машина. */
    public static String check(Level l, Kind k, double x, double y, double z, float yaw) {
        double h = stand(l, k, x, y, z, yaw);
        if (h != h) return wet(l, x, y, z) ? "water" : "ground";
        if (Math.abs(h - y) > 0.6) return "ground";
        String s = body(l, k, x, h, z, yaw, 0.15);
        if (!s.isEmpty()) return s;
        CarEntity c = new CarEntity(k.type(), l);
        c.place(x, h, z, yaw);
        return CarSolid.touches(c) != null ? "car" : "";
    }

    /** На какой высоте встанет машина; NaN — под колёсами обрыв или ступенька выше полублока. */
    public static double stand(Level l, Kind k, double x, double y, double z, float yaw) {
        double a = Math.toRadians(yaw), c = Math.cos(a), s = Math.sin(a), top = Double.NaN, low = Double.NaN, w = k.track(), n = k.wheels.base() / 2, m = (k.wheels.f() + k.wheels.b()) / 2;
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            if (i == 0 && k.bike == null && j != 0) continue;
            double u = i * w, v = m + j * n, h = Ground.height(l, x + u * c - v * s, z + u * s + v * c, y + 1.05, y - 1.05);
            if (h != h) return Double.NaN;
            if (!(h <= top)) top = h;
            if (!(h >= low)) low = h;
        }
        return top - low > 0.55 ? Double.NaN : top;
    }

    /** Мешают ли блоки кузову, который стоит на высоте y. Плитка, ковёр и снег не мешают. */
    private static String body(Level l, Kind k, double x, double y, double z, float yaw, double gap) {
        double a = Math.toRadians(yaw), c = Math.cos(a), s = Math.sin(a), w = k.body.wide() + gap, n = k.body.length() + gap;
        int p = Math.max(1, Mth.ceil(w * 2 / 0.7)), q = Math.max(2, Mth.ceil(n * 2 / 0.7));
        for (int i = 0; i <= p; i++) for (int j = 0; j <= q; j++) {
            double u = -w + 2 * w * i / p, v = -n + 2 * n * j / q, px = x + u * c - v * s, pz = z + u * s + v * c;
            for (var shape : l.getBlockCollisions(null, new AABB(px - 0.05, y + 0.58, pz - 0.05, px + 0.05, y + Math.max(k.body.high(), k.tall()) + 0.05, pz + 0.05))) if (!shape.isEmpty()) return "room";
            FluidState f = l.getFluidState(BlockPos.containing(px, y + 0.3, pz));
            if (!f.isEmpty()) return "water";
        }
        return "";
    }

    private static boolean wet(Level l, double x, double y, double z) {
        return !l.getFluidState(BlockPos.containing(x, y - 0.2, z)).isEmpty() || !l.getFluidState(BlockPos.containing(x, y + 0.3, z)).isEmpty();
    }

    /** С какого расстояния позади машина доедет сюда по прямой, ни во что не упираясь: 0 — никак. */
    public static double road(Level l, Kind k, double x, double y, double z, float yaw) {
        double a = Math.toRadians(yaw), fx = -Math.sin(a), fz = Math.cos(a), h = y;
        double far = 0;
        for (int i = 1; i <= ROAD; i++) {
            double px = x - fx * i, pz = z - fz * i;
            if (!l.isLoaded(BlockPos.containing(px - fx * 3, h, pz - fz * 3))) break;
            double t = step(l, k, px, h, pz, yaw);
            if (t != t || Math.abs(t - h) > 0.62 || !body(l, k, px, t, pz, yaw, 0.05).isEmpty()) break;
            CarEntity c = new CarEntity(k.type(), l);
            c.place(px, t, pz, yaw);
            if (CarSolid.touches(c) != null) break;
            h = t;
            far = i;
        }
        return far < 4 ? 0 : far;
    }

    /** Высота земли под едущей машиной: на горке колёса стоят по-разному, это не мешает. */
    static double step(Level l, Kind k, double x, double y, double z, float yaw) {
        double[] h = axles(l, k, x, y, z, yaw);
        return h == null ? Double.NaN : (h[0] + h[1]) / 2;
    }

    /** Высота земли у передних и задних колёс; null — пусто. */
    static double[] axles(Level l, Kind k, double x, double y, double z, float yaw) {
        double a = Math.toRadians(yaw), c = Math.cos(a), s = Math.sin(a), w = k.track();
        double[] r = new double[2];
        for (int j = 0; j < 2; j++) {
            double v = j == 0 ? k.wheels.f() : k.wheels.b(), top = Double.NaN;
            for (int i = -1; i <= 1; i += 2) {
                double u = i * w, h = Ground.height(l, x + u * c - v * s, z + u * s + v * c, y + 1.1, y - 1.6);
                if (h == h && !(h <= top)) top = h;
            }
            if (top != top) return null;
            r[j] = top;
        }
        return r;
    }

    private Spot() {}
}
