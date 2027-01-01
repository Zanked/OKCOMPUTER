package com.gruppa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gruppa.motion.Leg;
import com.gruppa.motion.Neck;
import com.gruppa.motion.Press;
import com.gruppa.motion.Spring;
import com.gruppa.motion.Sticks;
import com.gruppa.motion.Strum;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Движения: без скачков и ровно в удар. Кадр — 16 мс, как на экране. */
class MotionTest {
    private record Hit(int kind, int usual, float x, float y, float z, int at) {}

    /** Бит: хэт восьмыми, малый, дробь по томам и тарелка в конце. */
    private static List<Hit> beat() {
        List<Hit> l = new ArrayList<>();
        for (int bar = 0; bar < 4; bar++) for (int s = 0; s < 16; s++) {
            int t = 800 + (bar * 16 + s) * 125;
            if (bar == 3 && s >= 8) {
                int k = 2 + (s - 8) / 3;
                l.add(new Hit(k, 1, new float[]{4, -4, -8}[Math.min(2, k - 2)], 8, -12, t));
            } else {
                if (s % 2 == 0) l.add(new Hit(0, 0, 8, 7, -11, t));
                if (s % 8 == 4) l.add(new Hit(1, 1, 5, 11, -10, t));
            }
        }
        l.add(new Hit(9, 1, 6, 0, -16, 800 + 64 * 125));
        return l;
    }

    /** -> {самая большая скорость, самый резкий рывок скорости за кадр, самый большой промах в миг удара} */
    private static double[] play(boolean warned) {
        Sticks s = new Sticks(5.5F);
        s.rest(0, 8, 7, -11);
        s.rest(1, 5, 11, -10);
        List<Hit> l = beat();
        double speed = 0, jerk = 0, miss = 0;
        float[][] was = null, vel = new float[2][3];
        for (int now = 1; now < 9800; now += 16) {
            for (Hit h : l) {
                if (warned && h.at > now && h.at < now + 360) s.soon(h.kind, h.usual, h.kind >= 1 && h.kind < 9, h.x, h.y, h.z, h.at, now);
                if (h.at <= now && h.at > now - 16) s.hit(h.kind, h.usual, h.kind >= 1 && h.kind < 9, h.x, h.y, h.z, now);
            }
            s.step(now);
            float[][] is = {{s.x(0), s.y(0), s.z(0)}, {s.x(1), s.y(1), s.z(1)}};
            if (was != null && now > 300) for (int h = 0; h < 2; h++) {
                double v = 0, a = 0;
                for (int i = 0; i < 3; i++) {
                    float q = is[h][i] - was[h][i];
                    v += q * q;
                    a += (q - vel[h][i]) * (q - vel[h][i]);
                    vel[h][i] = q;
                }
                speed = Math.max(speed, Math.sqrt(v));
                jerk = Math.max(jerk, Math.sqrt(a));
            }
            was = is;
            for (Hit h : l) if (warned && Math.abs(h.at - now) <= 8) {
                double d = 1e9;
                for (int k = 0; k < 2; k++) d = Math.min(d, Math.hypot(Math.hypot(is[k][0] - h.x, is[k][1] - h.y), is[k][2] - h.z));
                miss = Math.max(miss, d);
            }
        }
        return new double[]{speed, jerk, miss};
    }

    @Test
    void sticksAreSmoothAndOnTime() {
        double[] w = play(true), live = play(false);
        System.out.printf("палочки: скорость %.2f, рывок %.2f, промах %.2f; живой игрок: %.2f и %.2f%n", w[0], w[1], w[2], live[0], live[1]);
        assertTrue(w[2] < 1.6, "палочка опаздывает: " + w[2]);
        assertTrue(w[1] < 5.5 && live[0] < 14, "рывок " + w[1] + ", " + live[0]);
    }

    @Test
    void strumPassesTheStringsOnTheBeat() {
        Strum s = new Strum();
        double jump = 0, last = 0;
        int ok = 0, all = 0;
        for (int now = 1; now < 6000; now += 16) {
            for (int k = 0; k < 40; k++) {
                int at = 500 + k * 130, dir = k % 2 == 0 ? 1 : -1;
                if (at > now && at < now + 360) s.soon(dir, 1, at, now);
                if (at <= now && at > now - 16) s.hit(dir, 1, now);
                if (at + 70 <= now && at + 70 > now - 16) {
                    all++;
                    if (s.now() * dir > -0.1) ok++;
                }
            }
            double x = s.step(now);
            if (now > 100) jump = Math.max(jump, Math.abs(x - last));
            last = x;
        }
        assertTrue(ok >= all - 1, ok + " из " + all);
        assertTrue(jump < 0.6, "скачок " + jump);
    }

    @Test
    void springDoesNotDependOnFrames() {
        Spring a = new Spring(), b = new Spring();
        for (int i = 0; i < 60; i++) a.to(1, 5, 100);
        for (int i = 0; i < 10; i++) b.to(1, 30, 100);
        assertEquals(a.x, b.x, 1e-3);
        assertTrue(a.x > 0.9 && a.x <= 1.0001);
        assertEquals(7, new Spring(1).to(7, 9000, 50), 1e-6);
    }

    @Test
    void handStaysInPosition() {
        Neck n = new Neck(17);
        double way = 0, last = 17;
        for (int i = 0; i < 600; i++) {
            n.step(17 + (i / 8 % 2 == 0 ? 1.2F : -1.2F), 1.6F, 16, 90);
            way += Math.abs(n.s.x - last);
            last = n.s.x;
        }
        assertTrue(way / 75 < 1.0, "рука мечется: " + way / 75);
        for (int i = 0; i < 60; i++) n.step(5, 1.6F, 16, 90);
        assertEquals(5, n.s.x, 1.2);
    }

    @Test
    void footLiftsBeforeTheKick() {
        Press p = new Press(90, 1);
        float low = 0, at = 0;
        for (int now = 1; now < 2000; now += 16) {
            if (now < 1000 && now > 640) p.soon(1000, now);
            if (now >= 1000 && now < 1016) p.hit(now);
            p.step(now);
            low = Math.min(low, p.now());
            if (now >= 1010 && at == 0) at = p.now();
        }
        assertTrue(low < -0.6 && at > 0.1 && Math.abs(p.now()) < 0.05, low + " " + at + " " + p.now());
    }

    /** Нога не выворачивается: колено толщиной с ногу, перёд смотрит вперёд. */
    @Test
    void legsAreWhole() {
        Leg g = new Leg();
        float[][] feet = {{0, 22.6F, -11}, {10, 22.6F, -7.4F}, {-5.3F, 22.6F, -11}, {1.9F, 24, -6.5F}, {5.3F, 22, -11}, {1.9F, 24, -2}};
        for (float[] f : feet) for (int s = -1; s < 2; s += 2) {
            float hx = 1.9F * s, dx = f[0] * s - hx, dz = f[2], n = (float) Math.hypot(dx, dz);
            g.set(hx, 12, 1.5F, hx + dx / n * 6.5F, 11.3F, dz / n * 6.5F, f[0] * s, f[1], f[2], 2, 0);
            for (float[] c : g.ring[2]) assertEquals(f[1], c[1], 0.02, "подошва на полу");
            for (int r = 0; r < 3; r++) {
                double w = dist(g.ring[r][0], g.ring[r][1]), d = dist(g.ring[r][0], g.ring[r][3]);
                assertEquals(4, w, 0.02);
                assertTrue(d > 3.9 && d < 6.6, "кольцо " + r + ": " + d);
            }
            assertTrue(g.ring[0][0][1] < g.ring[0][3][1], "верх бедра сверху");
            assertTrue(g.ring[2][0][2] < g.ring[2][3][2], "перёд голени впереди, ступня " + f[0] * s);
            assertTrue(g.ring[1][0][2] < g.ring[1][3][2] && g.ring[1][0][1] < g.ring[1][3][1], "колено");
        }
    }

    private static double dist(float[] a, float[] b) { return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2])); }
}
