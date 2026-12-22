package com.retrotech.games.race;

import com.retrotech.games.engine.Cam;
import com.retrotech.games.engine.FakeHost;
import com.retrotech.games.engine.Model;
import com.retrotech.games.engine.SoftStage;
import com.retrotech.games.engine.Mat;
import java.io.File;
import java.io.FileInputStream;

/** Только местность: снимки с трассы через равные промежутки — для работы над картами. usage: race.Peek <папка> <трасса> [число снимков] [срезка] */
public final class Peek {
    public static void main(String[] a) throws Exception {
        String res = a[0], out = a[1];
        int c = java.util.Arrays.asList(Course.IDS).indexOf(a[2]), n = a.length > 3 ? Integer.parseInt(a[3]) : 12, way = a.length > 4 ? Integer.parseInt(a[4]) : 0;
        FakeHost h = new FakeHost(new File(res + "/lang"), "bombers", true);
        long t0 = System.nanoTime();
        Scenery s = Scenery.load(h, c);
        System.out.printf("загрузка %.0f мс, вершин %d, кусков %d%n", (System.nanoTime() - t0) / 1e6, s.model.data.length / 5, s.model.first.length / 2);
        SoftStage st = new SoftStage(Model.read(new FileInputStream(res + "/bombers/bombers.bin")), new File(res + "/textures/bombers/scene.png"), new File(res + "/textures/ui.png"));
        st.land(s.model, s.sheet);
        Course co = Course.get(c);
        Course.Way w = co.ways[way];
        new File(out).mkdirs();
        Cam cam = new Cam();
        cam.air = s.air;
        for (int i = 0; i < n; i++) {
            float t = (w.closed ? w.n * (float) i / n : 1 + (w.n - 3) * (float) i / Math.max(1, n - 1)), back = w.closed ? w.wrap(t - 4.3F) : Math.max(0, t - 4.3F);
            float yaw = w.yaw(t), y = co.ground(way, t, 0), yb = co.ground(way, back, 0);
            if (y < -100) y = w.mix(w.y, t);
            if (yb < -100) yb = y;
            cam.set(w.px(back, 0), yb + 2.15F, w.pz(back, 0), yaw, -0.21F + (float) Math.atan2(y - yb, 4.3));
            cam.zoom(56, s.far);
            st.begin(cam);
            s.solid(st, cam);
            if (s.has("sea")) st.part(s.id("sea"), new Mat().at(cam.x - cam.x % 12, -0.55F, cam.z - cam.z % 12).m, -1, false);
            if (s.has("lava")) st.part(s.id("lava"), new Mat().at(cam.x - cam.x % 10, -4.3F, cam.z - cam.z % 10).m, -1, false);
            s.clear(st);
            st.end();
            System.out.printf("%d: s=%.0f кусков %d, треугольников %d%n", i, t * w.ds, s.drawn, st.tris);
            st.save(out + String.format("/%s_%02d.png", a[2], i), 2);
        }
    }
}
