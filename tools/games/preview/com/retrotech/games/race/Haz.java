package com.retrotech.games.race;

import com.retrotech.games.engine.*;
import com.retrotech.games.race.Course.Hazard;
import com.retrotech.games.race.Race.*;
import java.io.File;
import java.io.FileInputStream;

/** Каждое препятствие вблизи в нужное мгновение. usage: race.Haz <куда> */
public final class Haz {
    public static void main(String[] a) throws Exception {
        String res = a[0], out = a[1];
        FakeHost h = new FakeHost(new File(res + "/lang"), "bombers", true);
        Model md = Model.read(new FileInputStream(res + "/race/race.bin"));
        SoftStage st = new SoftStage(md, new File(res + "/textures/race/scene.png"), new File(res + "/textures/ui.png"));
        View v = new View(md, h);
        new File(out).mkdirs();
        int[][] want = {{0, 0, 60}, {0, 1, 100}, {1, 2, 40}, {1, 2, 70}, {1, 2, 90}, {2, 3, 120}, {3, 4, 95}, {3, 4, 125}, {4, 5, 40}, {4, 5, 95}, {4, 6, 116}, {5, 7, 50}, {5, 7, 64}, {5, 7, 100}, {3, -1, 60}, {3, -1, 400}, {5, -1, 60}, {5, -1, 400}};
        int n = 0;
        for (int[] q : want) {
            Course c = Course.get(q[0]);
            while (!v.ready(q[0])) Thread.sleep(5);
            v.reset();
            Session.Local s = new Session.Local(new Match.Setup(Mode.RACE, q[0], new byte[] {2, 2, 2, 2, 2, 2}, new int[6], 1, 3, 7), new int[0], new Race.Events() {});
            Hazard z = null;
            for (Hazard y : c.hazards) if (y.kind == q[1] && z == null) z = y;
            int way = z == null ? 1 : z.way;
            Course.Way w = c.ways[way];
            int to = 0;
            if (z != null) {
                while (z.clock(to) != q[2]) to++;
                if (to < 20) to += z.period;
            } else to = q[2] + 540;
            while (s.match.race.tick < to) {
                s.advance(1 / 60F);
                if (s.match.race.tick > to - 60) v.update(1 / 60F, s);
            }
            float at = z == null ? 0 : z.type == Hazard.ROLL ? z.s(to) : z.type == Hazard.WAVE ? z.s + 8 : z.s, back = z == null ? w.a - 6 : at - 8;
            Course.Way m = z == null ? c.main : w;
            float t = m.wrap(back / m.ds);
            Cam cam = new Cam();
            cam.set(m.px(t, 0.4F), m.mix(m.y, t) + 2.4F, m.pz(t, 0.4F), m.yaw(m.wrap(t + 5)), -0.12F).zoom(56, v.world().far);
            v.draw(st, cam, s, new int[6], true);
            st.end();
            st.save(out + String.format("/z_%02d.png", n++), 2);
        }
        System.exit(0);
    }
}
