package com.retrotech.games.race;

import com.retrotech.games.engine.*;
import com.retrotech.games.race.Race.*;
import java.io.File;
import java.io.FileInputStream;

/** Кадры заезда без интерфейса: шесть ботов, камера за одним из них. usage: race.Field <куда> <трасса> <режим> <место> <секунды…> */
public final class Field {
    public static void main(String[] a) throws Exception {
        String res = a[0], out = a[1];
        int c = java.util.Arrays.asList(Course.IDS).indexOf(a[2]), seat = Integer.parseInt(a[4]);
        FakeHost h = new FakeHost(new File(res + "/lang"), "bombers", true);
        Model md = Model.read(new FileInputStream(res + "/race/race.bin"));
        SoftStage st = new SoftStage(md, new File(res + "/textures/race/scene.png"), new File(res + "/textures/ui.png"));
        View v = new View(md, h);
        int[] looks = {Look.of(0, 0, 0, 0, 0), Look.of(1, 1, 1, 0, 1), Look.of(2, 2, 2, 0, 2), Look.of(3, 3, 3, 0, 3), Look.of(4, 4, 4, 0, 4), Look.of(5, 5, 5, 0, 5)};
        Race.Events ev = new Race.Events() {
            public void hop(Kart k) { v.hop(k); }
            public void land(Kart k, float f) { v.land(k, f); }
            public void trick(Kart k) { v.trick(k); }
            public void spark(Kart k, int l) { v.spark(k, l); }
            public void boost(Kart k, int w) { v.boost(k, w); }
            public void bump(Kart x, Kart y, float f) { v.bump(x, y, f); }
            public void wall(Kart k, float f) { v.wall(k, f); }
            public void hurt(Kart k, int t, int by, boolean b) { v.hurt(k, t, b); }
            public void fish(Kart k, int i) { v.took(k); }
            public void lost(Kart k, int n) { v.lost(k, n); }
            public void back(Kart k) { v.back(k); }
            public void use(Kart k, Item i) { if (i == Item.MEOW) v.meow(k); System.out.println("  предмет " + i + " у " + k.seat); }
            public void boom(Kart k) { v.boom(k); }
        };
        Session.Local s = new Session.Local(new Match.Setup(Mode.valueOf(a[3]), c, new byte[] {2, 2, 2, 2, 2, 2}, looks, 2, 3, 5), new int[0], ev);
        while (!v.ready(c)) Thread.sleep(5);
        new File(out).mkdirs();
        Cam cam = new Cam();
        Chase ch = new Chase();
        Session.Pose p = new Session.Pose();
        double t = -5.5 - 3.5;
        for (int i = 5; i < a.length; i++) {
            boolean seek = a[i].startsWith("h");                                  // h3 — дождаться, пока препятствие вида 3 окажется впереди в деле
            int kind = seek ? Integer.parseInt(a[i].substring(1)) : 0, quiet = 90;
            double to = seek ? t + 200 : Double.parseDouble(a[i]);
            while (t < to) {
                if (seek && s.match.phase == Match.Phase.RACE && --quiet < 0) {
                    boolean ok = false;
                    for (Course.Hazard z : s.match.race.course.hazards) {
                        Course.Way w = s.match.race.course.ways[z.way];
                        float d = z.s(s.match.race.tick) - s.kart(seat).t * w.ds;
                        int q = z.clock(s.match.race.tick);
                        if (z.kind == kind && z.way == s.kart(seat).way && d > 5 && d < 11 && z.here(s.match.race.tick) && (z.type != Course.Hazard.SLAM || q > Course.Hazard.WARN - 8 && q < Course.Hazard.WARN + 30) && (z.type != Course.Hazard.CROSS || Math.abs(z.lat(s.match.race.tick)) < 5 + z.len) && (z.type != Course.Hazard.WAVE || z.wave(s.match.race.tick) > 0.7F)) ok = true;
                    }
                    if (ok) break;
                }
                t += 1 / 60.0;
                s.advance(1 / 60F);
                v.update(1 / 60F, s);
                s.pose(seat, p);
                if (s.match.phase == Match.Phase.INTRO) ch.intro(cam, s.match.race.course, p, 1 - s.match.t / 330F, v.world().far);
                else ch.follow(cam, p, s.kart(seat), s.match.race.course, v.world().far, 1 / 60F, (float) t);
            }
            long t0 = System.nanoTime();
            v.draw(st, cam, s, looks, true);
            st.end();
            System.out.printf("%s: %.1f с, деталей %d, треугольников %d, квадратов %d, %.0f мс; место %d, скорость %.1f%n", a[i], t, st.parts, st.tris, st.quads, (System.nanoTime() - t0) / 1e6, s.kart(seat).place, s.kart(seat).v);
            st.save(out + String.format("/%s_%02d.png", a[2], i - 5), 2);
        }
        System.exit(0);
    }
}
