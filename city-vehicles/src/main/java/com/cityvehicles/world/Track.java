package com.cityvehicles.world;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Ломаная дороги с точками примерно через блок. За концами продолжается по прямой, поэтому хвосту автобуса всегда есть где стоять. */
public final class Track {
    /** От середины автобуса до передней и задней оси и до двери, в блоках (как в модели). */
    public static final double FRONT = 1.5, REAR = 2.06, DOOR = 2.69;

    private final double[] x, y, z, at;
    /** Оси машины, которая едет по этой дороге: у такси они ближе. */
    private double front = FRONT, rear = REAR;

    public Track axles(double front, double rear) {
        this.front = front;
        this.rear = rear;
        return this;
    }

    public Track(List<Vec3> pts) {
        int n = Math.max(2, pts.size());
        x = new double[n];
        y = new double[n];
        z = new double[n];
        at = new double[n];
        for (int i = 0; i < n; i++) {
            Vec3 p = pts.isEmpty() ? Vec3.ZERO : pts.get(Math.min(i, pts.size() - 1));
            x[i] = p.x + (i >= pts.size() ? 1 : 0);
            y[i] = p.y;
            z[i] = p.z;
        }
        measure();
    }

    private Track(int n) {
        x = new double[n];
        y = new double[n];
        z = new double[n];
        at = new double[n];
    }

    /** Та же дорога в обратную сторону: конечная. */
    public Track reversed() {
        int n = x.length;
        Track t = new Track(n);
        for (int i = 0; i < n; i++) {
            t.x[i] = x[n - 1 - i];
            t.y[i] = y[n - 1 - i];
            t.z[i] = z[n - 1 - i];
        }
        t.measure();
        return t.axles(front, rear);
    }

    public Track copy() { return plus(List.of()); }

    /** Та же дорога с добавкой в конце. */
    public Track plus(List<Vec3> more) {
        int n = x.length;
        Track t = new Track(n + more.size());
        System.arraycopy(x, 0, t.x, 0, n);
        System.arraycopy(y, 0, t.y, 0, n);
        System.arraycopy(z, 0, t.z, 0, n);
        for (int i = 0; i < more.size(); i++) {
            t.x[n + i] = more.get(i).x;
            t.y[n + i] = more.get(i).y;
            t.z[n + i] = more.get(i).z;
        }
        t.measure();
        return t.axles(front, rear);
    }

    private void measure() {
        for (int i = 1; i < x.length; i++) at[i] = at[i - 1] + Math.max(1e-4, Math.sqrt(Mth.square(x[i] - x[i - 1]) + Mth.square(y[i] - y[i - 1]) + Mth.square(z[i] - z[i - 1])));
    }

    public double length() { return at[at.length - 1]; }

    public Vec3 at(double s) {
        int n = x.length, i;
        if (s <= 0) i = 0;
        else if (s >= at[n - 1]) i = n - 2;
        else {
            int lo = 0, hi = n - 1;
            while (hi - lo > 1) {
                int m = (lo + hi) >>> 1;
                if (at[m] <= s) lo = m;
                else hi = m;
            }
            i = lo;
        }
        double t = (s - at[i]) / (at[i + 1] - at[i]);
        boolean out = t < 0 || t > 1;                                        // за концом дороги едем ровно, а не вверх и не вниз
        return new Vec3(Mth.lerp(t, x[i], x[i + 1]), out ? (t < 0 ? y[i] : y[i + 1]) : Mth.lerp(t, y[i], y[i + 1]), Mth.lerp(t, z[i], z[i + 1]));
    }

    /** Положение автобуса: середина между осями, поворот и наклон — по двум осям на дороге. */
    public record Pose(Vec3 pos, float yaw, float pitch) {
        /** Точка автобуса в мире: вправо (к двери) — отрицательный x, вперёд — z. */
        public Vec3 local(double lx, double ly, double lz) {
            double a = Math.toRadians(yaw), b = Math.toRadians(-pitch), c = Math.cos(b), s = Math.sin(b);
            double fz = lz * c - ly * s, fy = lz * s + ly * c;
            return new Vec3(pos.x + lx * Math.cos(a) - fz * Math.sin(a), pos.y + fy, pos.z + lx * Math.sin(a) + fz * Math.cos(a));
        }

        public Vec3 forward() { return new Vec3(-Math.sin(Math.toRadians(yaw)), 0, Math.cos(Math.toRadians(yaw))); }

        /** Направление к двери. */
        public Vec3 right() { return new Vec3(-Math.cos(Math.toRadians(yaw)), 0, -Math.sin(Math.toRadians(yaw))); }
    }

    public Pose pose(double s) {
        Vec3 f = at(s + front), r = at(s - rear), d = f.subtract(r);
        double flat = Math.sqrt(d.x * d.x + d.z * d.z), k = rear / (front + rear);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.max(1e-3, flat)));
        return new Pose(new Vec3(Mth.lerp(k, r.x, f.x), Mth.lerp(k, r.y, f.y), Mth.lerp(k, r.z, f.z)), yaw, Mth.clamp(pitch, -40F, 40F));
    }

    /** Насколько круто поворачивает дорога впереди: 0 — прямо, 1 — под прямым углом. */
    public double bend(double s) {
        Vec3 a = at(s + 1).subtract(at(s - 2)), b = at(s + 7).subtract(at(s + 4));
        double la = Math.hypot(a.x, a.z), lb = Math.hypot(b.x, b.z);
        return la < 1e-6 || lb < 1e-6 ? 0 : Mth.clamp(1 - (a.x * b.x + a.z * b.z) / (la * lb), 0, 1);
    }

    public void write(FriendlyByteBuf b) {
        b.writeVarInt(x.length);
        b.writeDouble(x[0]);
        b.writeDouble(y[0]);
        b.writeDouble(z[0]);
        for (int i = 0; i < x.length; i++) {
            b.writeFloat((float) (x[i] - x[0]));
            b.writeFloat((float) (y[i] - y[0]));
            b.writeFloat((float) (z[i] - z[0]));
        }
    }

    public static Track read(FriendlyByteBuf b) {
        int n = Mth.clamp(b.readVarInt(), 2, 4096);
        double x0 = b.readDouble(), y0 = b.readDouble(), z0 = b.readDouble();
        Track t = new Track(n);
        for (int i = 0; i < n; i++) {
            t.x[i] = x0 + b.readFloat();
            t.y[i] = y0 + b.readFloat();
            t.z[i] = z0 + b.readFloat();
        }
        t.measure();
        return t;
    }
}
